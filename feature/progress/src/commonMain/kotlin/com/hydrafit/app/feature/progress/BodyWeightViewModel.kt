package com.hydrafit.app.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hydrafit.app.core.domain.time.TimeProvider
import com.hydrafit.app.core.domain.time.localEpochDay
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.domain.workout.BuildBodyweightPullEvidenceUseCase
import com.hydrafit.app.core.userdata.measurements.BodyWeightException
import com.hydrafit.app.core.userdata.measurements.BodyWeightFailureReason
import com.hydrafit.app.core.userdata.measurements.BodyWeightMeasurement
import com.hydrafit.app.core.userdata.measurements.BodyWeightRepository
import com.hydrafit.app.core.userdata.presentation.PresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.currentPresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.exactLocalizedDecimalText
import com.hydrafit.app.core.userdata.presentation.parseLocalizedDecimal
import com.hydrafit.app.core.userdata.settings.WeightUnitRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Presentation state for the pushed Body weight destination. Measurements are canonical kilograms and
 * days are local epoch days; the display unit is applied only at the edges, so switching it never
 * writes to the repository.
 *
 * Submission safety: a single in-flight guard ignores a repeated submit while a write is running, and
 * each write captures a revision so a completion that lands after the draft was replaced or cancelled
 * cannot close or mutate the newer draft.
 */
class BodyWeightViewModel(
    private val bodyWeightRepository: BodyWeightRepository,
    weightUnitRepository: WeightUnitRepository,
    private val timeProvider: TimeProvider,
    /**
     * Compares recent chin-up and pulldown levels for the information section. Null leaves the
     * section hidden; it never influences a plan.
     */
    private val pullEvidence: BuildBodyweightPullEvidenceUseCase? = null,
    /**
     * Supplies the number format for weights. Koin's explicit constructor call uses the default, so
     * no binding is added; tests pass a fixed format to exercise a comma locale.
     */
    private val numberFormatProvider: () -> PresentationNumberFormat = {
        currentPresentationNumberFormat()
    }
) : ViewModel() {

    private val _state = MutableStateFlow(
        BodyWeightUiState(
            todayLocalEpochDay = today()
        )
    )
    val state: StateFlow<BodyWeightUiState> = _state.asStateFlow()

    private var measurementsLoaded = false
    private var goalLoaded = false
    private var measurementsJob: Job? = null
    private var pullEvidenceJob: Job? = null
    private var pullEvidenceGeneration = 0L
    private var goalJob: Job? = null

    /** Invalidates in-flight write completions; a newer draft or a cancel bumps it. */
    private var writeRevision = 0L

    init {
        startObserving()
        viewModelScope.launch {
            weightUnitRepository.unitFlow().collect { unit ->
                _state.update { it.copy(weightUnit = unit) }
            }
        }
    }

    /** Re-samples the local civil day, e.g. when the screen returns to the foreground. */
    fun onResume() {
        _state.update { it.copy(todayLocalEpochDay = today()) }
        // A screen left open across midnight or new sets must not keep a stale comparison.
        refreshPullEvidence(_state.value.measurements)
    }

    fun onRangeSelected(range: ProgressRange) {
        _state.update { it.copy(range = range) }
    }

    fun onRetryLoad() {
        startObserving()
    }

    // ── Editor ────────────────────────────────────────────────────────────

    fun onAddMeasurement() {
        val day = today()
        val format = numberFormatProvider()
        val unit = _state.value.weightUnit
        _state.update {
            it.copy(
                todayLocalEpochDay = day,
                editor = BodyWeightEditorState(
                    previousLocalEpochDay = null,
                    initialDateText = progressDayLabel(day),
                    initialWeightText = "",
                    numberFormat = format,
                    weightUnit = unit
                ),
                pendingDuplicate = null,
                pendingDeleteDay = null
            )
        }
    }

    fun onEditMeasurement(localEpochDay: Long) {
        val current = _state.value
        val measurement =
            current.measurements.firstOrNull { it.localEpochDay == localEpochDay } ?: return
        val format = numberFormatProvider()
        val unit = current.weightUnit
        val weightText = exactLocalizedDecimalText(
            unit.kilogramsToDisplay(measurement.weightKg),
            format
        )
        _state.update {
            it.copy(
                editor = BodyWeightEditorState(
                    previousLocalEpochDay = localEpochDay,
                    initialDateText = progressDayLabel(localEpochDay),
                    initialWeightText = weightText,
                    numberFormat = format,
                    weightUnit = unit
                ),
                pendingDuplicate = null,
                pendingDeleteDay = null
            )
        }
    }

    fun onEditorDateChanged(value: String) {
        _state.update { current ->
            current.copy(editor = current.editor?.copy(dateText = value, error = null))
        }
    }

    fun onEditorWeightChanged(value: String) {
        _state.update { current ->
            current.copy(editor = current.editor?.copy(weightText = value, error = null))
        }
    }

    /** Discards the open draft without writing; a newer draft invalidates any in-flight completion. */
    fun onEditorCancel() {
        writeRevision++
        _state.update {
            it.copy(
                editor = null,
                pendingDuplicate = null,
                pendingDeleteDay = null,
                goalError = false
            )
        }
    }

    fun onEditorSubmit() {
        val current = _state.value
        val editor = current.editor ?: return
        if (current.submitting) return
        val day = editor.parsedLocalEpochDay
        if (day == null) {
            setEditorError(BodyWeightEditorError.INVALID_DATE)
            return
        }
        val displayWeight = editor.parsedDisplayWeight
        if (displayWeight == null || !displayWeight.isFinite() || displayWeight <= 0.0) {
            setEditorError(BodyWeightEditorError.INVALID_WEIGHT)
            return
        }
        if (day > current.todayLocalEpochDay) {
            setEditorError(BodyWeightEditorError.FUTURE_DATE)
            return
        }
        val weightKg = kilogramsToWrite(editor, editor.weightUnit, displayWeight)
        val previous = editor.previousLocalEpochDay
        val revision = beginWrite()
        viewModelScope.launch {
            try {
                if (previous == null) {
                    bodyWeightRepository.add(day, weightKg)
                } else {
                    bodyWeightRepository.update(previous, day, weightKg)
                }
                completeSuccess(revision)
            } catch (failure: BodyWeightException) {
                completeFailure(revision) { state ->
                    if (failure.reason == BodyWeightFailureReason.DUPLICATE_DATE &&
                        previous == null
                    ) {
                        state.copy(pendingDuplicate = PendingBodyWeightAdd(day, weightKg))
                    } else {
                        state.copy(
                            editor = state.editor?.copy(error = failure.reason.toEditorError())
                        )
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                completeFailure(revision) { it }
            }
        }
    }

    /** Applies the explicit replacement after a duplicate-day confirmation; never a silent overwrite. */
    fun onReplaceConfirmed() {
        val current = _state.value
        val pending = current.pendingDuplicate ?: return
        if (current.submitting) return
        val revision = beginWrite()
        _state.update { it.copy(pendingDuplicate = null) }
        viewModelScope.launch {
            try {
                bodyWeightRepository.add(pending.localEpochDay, pending.weightKg, replace = true)
                completeSuccess(revision)
            } catch (failure: BodyWeightException) {
                completeFailure(revision) { state ->
                    state.copy(editor = state.editor?.copy(error = failure.reason.toEditorError()))
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                completeFailure(revision) { it }
            }
        }
    }

    fun onDuplicateDismissed() {
        _state.update { it.copy(pendingDuplicate = null) }
    }

    fun onDeleteRequested() {
        val previous = _state.value.editor?.previousLocalEpochDay ?: return
        _state.update { it.copy(pendingDeleteDay = previous) }
    }

    fun onDeleteDismissed() {
        _state.update { it.copy(pendingDeleteDay = null) }
    }

    fun onDeleteConfirmed() {
        val current = _state.value
        val day = current.pendingDeleteDay ?: return
        if (current.submitting) return
        val revision = beginWrite()
        _state.update { it.copy(pendingDeleteDay = null) }
        viewModelScope.launch {
            try {
                bodyWeightRepository.delete(day)
                completeSuccess(revision)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                completeFailure(revision) { it }
            }
        }
    }

    // ── Goal ──────────────────────────────────────────────────────────────

    fun onGoalInputChanged(value: String) {
        val current = _state.value
        val format = if (current.goalInput.isEmpty() && value.isNotEmpty()) {
            numberFormatProvider()
        } else {
            current.goalNumberFormat
        }
        _state.update {
            it.copy(goalInput = value, goalNumberFormat = format, goalError = false)
        }
    }

    fun onSaveGoal() {
        val current = _state.value
        val display = parseLocalizedDecimal(current.goalInput, current.goalNumberFormat)
        if (display == null || !display.isFinite() || display <= 0.0) {
            _state.update { it.copy(goalError = true) }
            return
        }
        if (current.submitting) return
        val kilograms = current.weightUnit.displayToKilograms(display)
        val revision = beginWrite()
        viewModelScope.launch {
            try {
                bodyWeightRepository.setGoal(kilograms)
                completeGoal(revision)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                completeFailure(revision) { it.copy(goalError = true) }
            }
        }
    }

    fun onClearGoal() {
        if (_state.value.submitting) return
        val revision = beginWrite()
        viewModelScope.launch {
            try {
                bodyWeightRepository.setGoal(null)
                completeGoal(revision)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                completeFailure(revision) { it }
            }
        }
    }

    // ── Internals ─────────────────────────────────────────────────────────

    private fun startObserving() {
        measurementsLoaded = false
        goalLoaded = false
        measurementsJob?.cancel()
        goalJob?.cancel()
        _state.update { it.copy(loading = true, loadFailed = false) }
        measurementsJob = viewModelScope.launch {
            try {
                bodyWeightRepository.observeMeasurements().collect { list ->
                    measurementsLoaded = true
                    publishMeasurements(list)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, loadFailed = true) }
            }
        }
        goalJob = viewModelScope.launch {
            try {
                bodyWeightRepository.observeGoal().collect { goal ->
                    goalLoaded = true
                    publishGoal(goal)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                _state.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    private fun publishMeasurements(list: List<BodyWeightMeasurement>) {
        _state.update { current ->
            current.copy(
                measurements = list.sortedBy { it.localEpochDay },
                loading = !(measurementsLoaded && goalLoaded) && !current.loadFailed
            )
        }
        refreshPullEvidence(list)
    }

    /**
     * Recomputes the read-only chin-up versus pulldown comparison from the latest weight recorded
     * in the evidence window. A failed or superseded read leaves no comparison rather than a stale
     * one, and the section simply stays hidden; nothing here writes or affects a plan.
     */
    private fun refreshPullEvidence(list: List<BodyWeightMeasurement>) {
        val useCase = pullEvidence ?: return
        val generation = ++pullEvidenceGeneration
        val today = today()
        val latest = list
            .filter { it.localEpochDay in (today - EVIDENCE_WINDOW_DAYS)..today }
            .maxByOrNull { it.localEpochDay }
        pullEvidenceJob?.cancel()
        pullEvidenceJob = viewModelScope.launch {
            val evidence = try {
                useCase(latest?.weightKg, timeProvider.nowMillis())
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (generation == pullEvidenceGeneration) {
                _state.update { it.copy(pullEvidence = evidence) }
            }
        }
    }

    private fun publishGoal(goal: Double?) {
        _state.update { current ->
            current.copy(
                goalKg = goal,
                loading = !(measurementsLoaded && goalLoaded) && !current.loadFailed
            )
        }
    }

    private fun today(): Long =
        localEpochDay(timeProvider.nowMillis(), timeProvider.utcOffsetMillis())

    private fun setEditorError(error: BodyWeightEditorError) {
        _state.update { current -> current.copy(editor = current.editor?.copy(error = error)) }
    }

    /**
     * The kilograms a submit writes. An untouched weight field on an existing entry reuses the exact
     * stored kilograms, so a rounded pound display is never re-encoded; any other value converts from
     * the display unit at the edge.
     */
    private fun kilogramsToWrite(
        editor: BodyWeightEditorState,
        unit: WeightUnit,
        displayWeight: Double
    ): Double {
        val previous = editor.previousLocalEpochDay
        if (previous != null && editor.weightText == editor.initialWeightText) {
            val stored = _state.value.measurements.firstOrNull { it.localEpochDay == previous }
            if (stored != null) return stored.weightKg
        }
        return unit.displayToKilograms(displayWeight)
    }

    /** Claims the single in-flight guard and bumps the revision that invalidates older completions. */
    private fun beginWrite(): Long {
        val revision = ++writeRevision
        _state.update { current ->
            current.copy(submitting = true, editor = current.editor?.copy(error = null))
        }
        return revision
    }

    private fun completeSuccess(revision: Long) {
        if (revision == writeRevision) {
            _state.update { it.copy(submitting = false, editor = null, pendingDuplicate = null) }
        } else {
            clearSubmitting()
        }
    }

    private fun completeGoal(revision: Long) {
        if (revision == writeRevision) {
            _state.update { it.copy(submitting = false, goalInput = "", goalError = false) }
        } else {
            clearSubmitting()
        }
    }

    private fun completeFailure(
        revision: Long,
        transform: (BodyWeightUiState) -> BodyWeightUiState
    ) {
        if (revision == writeRevision) {
            _state.update { transform(it).copy(submitting = false) }
        } else {
            clearSubmitting()
        }
    }

    private fun clearSubmitting() {
        _state.update { it.copy(submitting = false) }
    }

    private companion object {
        /** The same recent window the planner uses for its load evidence. */
        const val EVIDENCE_WINDOW_DAYS = 42L
    }
}

private fun BodyWeightFailureReason.toEditorError(): BodyWeightEditorError = when (this) {
    BodyWeightFailureReason.INVALID_WEIGHT -> BodyWeightEditorError.INVALID_WEIGHT
    BodyWeightFailureReason.FUTURE_DATE -> BodyWeightEditorError.FUTURE_DATE
    BodyWeightFailureReason.DUPLICATE_DATE -> BodyWeightEditorError.INVALID_DATE
    BodyWeightFailureReason.DATE_OCCUPIED -> BodyWeightEditorError.DATE_OCCUPIED
    BodyWeightFailureReason.MISSING_MEASUREMENT -> BodyWeightEditorError.MISSING_MEASUREMENT
}
