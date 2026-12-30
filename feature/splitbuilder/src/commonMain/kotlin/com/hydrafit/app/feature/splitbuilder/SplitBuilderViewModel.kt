package com.hydrafit.app.feature.splitbuilder

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hydrafit.app.core.domain.engine.AcceptedExercise
import com.hydrafit.app.core.domain.engine.AcceptedPlan
import com.hydrafit.app.core.domain.engine.AutomaticSetPrescription
import com.hydrafit.app.core.domain.engine.ExerciseCatalog
import com.hydrafit.app.core.domain.engine.GenerateWeeklySplitUseCase
import com.hydrafit.app.core.domain.engine.LoadInventoryOutcome
import com.hydrafit.app.core.domain.engine.LoadUnavailableReason
import com.hydrafit.app.core.domain.engine.ObserveWorkoutPlanInputsUseCase
import com.hydrafit.app.core.domain.engine.PlanBuilderActions
import com.hydrafit.app.core.domain.engine.PlanFailureReason
import com.hydrafit.app.core.domain.engine.PlanGenerationException
import com.hydrafit.app.core.domain.engine.PlanHistoryRepository
import com.hydrafit.app.core.domain.engine.PlanRequest
import com.hydrafit.app.core.domain.engine.PlannerEngineId
import com.hydrafit.app.core.domain.engine.PlannerSupersetPreference
import com.hydrafit.app.core.domain.engine.SessionLength
import com.hydrafit.app.core.domain.engine.SetPrescriptionShape
import com.hydrafit.app.core.domain.engine.VolumeExplanationStatus
import com.hydrafit.app.core.domain.engine.WeeklyPlan
import com.hydrafit.app.core.domain.engine.WorkoutPlanInputs
import com.hydrafit.app.core.domain.engine.hasApplicableLoadingInventory
import com.hydrafit.app.core.domain.engine.loadInventoryOutcome
import com.hydrafit.app.core.domain.engine.toWeeklyPlan
import com.hydrafit.app.core.domain.equipment.EquipmentStationGrid
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.LoadingInventory
import com.hydrafit.app.core.domain.routine.PrescriptionBounds
import com.hydrafit.app.core.domain.schedule.ActivationRequest
import com.hydrafit.app.core.domain.schedule.ScheduleException
import com.hydrafit.app.core.domain.schedule.ScheduleMode
import com.hydrafit.app.core.domain.time.DayOfWeek
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.userdata.presentation.PresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.currentPresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.exactLocalizedDecimalText
import com.hydrafit.app.core.userdata.presentation.parseLocalizedDecimal
import com.hydrafit.app.core.userdata.settings.DistanceUnitRepository
import com.hydrafit.app.core.userdata.settings.EnginePreferenceRepository
import com.hydrafit.app.core.userdata.settings.PlanParameterPreferenceRepository
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class SplitBuilderViewModel(
    private val observeWorkoutPlanInputs: ObserveWorkoutPlanInputsUseCase,
    private val generateWeeklySplit: GenerateWeeklySplitUseCase,
    private val planBuilderActions: PlanBuilderActions,
    private val planHistory: PlanHistoryRepository,
    private val exerciseCatalog: ExerciseCatalog,
    private val enginePreference: EnginePreferenceRepository,
    /**
     * The user's distance display unit. Null keeps the measure dialog on metres; the plan stores
     * whole metres either way, so only the field and slot line change.
     */
    private val distanceUnitRepository: DistanceUnitRepository? = null,
    /**
     * Keeps the chosen sets, accessory sets and automatic per-set targets between launches. Null
     * (tests) keeps them for the ViewModel's lifetime only.
     */
    private val planParameterPreferences: PlanParameterPreferenceRepository? = null,
    /**
     * Supplies the number format for human-facing decimals. Koin's explicit constructor call uses
     * the default; tests pass a fixed format to exercise a comma locale.
     */
    private val numberFormatProvider: () -> PresentationNumberFormat = {
        currentPresentationNumberFormat()
    }
) : ViewModel() {

    private val _state = MutableStateFlow(SplitBuilderUiState())
    val state: StateFlow<SplitBuilderUiState> = _state.asStateFlow()

    private val setsPerExercise = MutableStateFlow<Int?>(null)
    private val accessorySetsPerExercise = MutableStateFlow<Int?>(null)

    /** The chosen session length; null means "not chosen", which plans the standard session. */
    private val sessionLength = MutableStateFlow<SessionLength?>(null)

    /** The confirmed planning dates; empty keeps the undated planning behavior. */
    private val planningDates = MutableStateFlow<List<Long>>(emptyList())

    /** The applied automatic per-set opt-in; null means no automatic ordered prescription. */
    private val automaticSetPrescription = MutableStateFlow<AutomaticSetPrescription?>(null)
    private var generationJob: Job? = null
    private var acceptingPlan = false
    private var schedulingPlan = false

    /** Fingerprint of the request that produced the currently shown plan; null until one exists. */
    private var lastGeneratedFingerprint: Int? = null

    /** The accepted plan currently rendered, so a swap can target its exact id and slot. */
    private var shownPlan: AcceptedPlan? = null

    /** The latest plan-generation request, reused as the ranking context for a swap. */
    private var lastRequest: PlanRequest? = null

    init {
        viewModelScope.launch {
            planHistory.observeHistory().collectLatest { history ->
                _state.update { it.copy(history = history) }
            }
        }
        viewModelScope.launch {
            planBuilderActions.observeActiveActivation().collectLatest { active ->
                _state.update { it.copy(hasActiveBlock = active != null) }
            }
        }
        viewModelScope.launch {
            distanceUnitRepository?.unitFlow()?.collectLatest { unit ->
                _state.update { it.copy(distanceUnit = unit) }
            }
        }
        viewModelScope.launch {
            exerciseCatalog.observeAll().collect { catalog ->
                val names = catalog.associate { it.id to it.name }
                val bases = catalog.loadBases()
                _state.update { current ->
                    val request = lastRequest
                    val generated = lastGeneratedFingerprint
                    val canRegenerate = when {
                        current.isPlanAccepted -> true
                        current.plan == null ||
                            current.requestedEngine != PlannerEngineId.DETERMINISTIC ->
                            current.canRegenerate

                        request != null && generated != null ->
                            fingerprintOf(request, catalog) != generated

                        else -> current.canRegenerate
                    }
                    current.copy(
                        exerciseNames = current.exerciseNames + names,
                        exerciseLoadBasis = bases,
                        canRegenerate = canRegenerate
                    )
                }
            }
        }
        viewModelScope.launch {
            // The saved parameters are loaded before the first request is built, so a plan is
            // never generated with the defaults and then again with the saved values.
            planParameterPreferences?.current()?.let { saved ->
                setsPerExercise.value = saved.setsPerExercise
                accessorySetsPerExercise.value = saved.accessorySetsPerExercise
                sessionLength.value = saved.sessionLength
                automaticSetPrescription.value = saved.automaticSetPrescription
                _state.update { it.copy(automaticSetPrescription = saved.automaticSetPrescription) }
            }
            val accepted = planHistory.latest()
            if (accepted != null) showAccepted(accepted)
            var previous: WorkoutPlanInputs? = null
            observeWorkoutPlanInputs(
                setsPerExercise = setsPerExercise,
                accessorySetsPerExercise = accessorySetsPerExercise,
                workoutEpochDays = planningDates,
                automaticSetPrescription = automaticSetPrescription,
                sessionLength = sessionLength
            ).collect { inputs ->
                val prior = previous
                previous = inputs
                lastRequest = inputs.request
                // The chips always show the counts the planner will actually use: the saved
                // choice, or the training goal's default when none was chosen.
                _state.update {
                    it.copy(
                        setsPerExercise = inputs.request.setsPerExercise,
                        accessorySetsPerExercise = inputs.request.accessorySetsPerExercise,
                        sessionLength = inputs.request.sessionLength
                    )
                }
                val settingsChanged = prior != null &&
                    (
                        prior.exercisePreferences != inputs.exercisePreferences ||
                            prior.exerciseExclusions != inputs.exerciseExclusions
                        )
                val equipmentChanged = prior != null &&
                    prior.equipmentContext != inputs.equipmentContext
                // A confirmed set the planner could not use reads as "no dates", so this also covers
                // a frequency or clock change that invalidated the confirmed dates.
                val datesChanged = prior != null &&
                    prior.request.workoutEpochDays != inputs.request.workoutEpochDays
                // The parameters the user sets explicitly, as opposed to a source-data refresh (a
                // logged set moves fatigue and load inputs without touching these).
                val planParametersChanged = prior != null &&
                    (
                        prior.request.daysPerWeek != inputs.request.daysPerWeek ||
                            prior.request.setsPerExercise != inputs.request.setsPerExercise ||
                            prior.request.accessorySetsPerExercise !=
                            inputs.request.accessorySetsPerExercise ||
                            prior.request.sessionLength != inputs.request.sessionLength ||
                            prior.request.automaticSetPrescription !=
                            inputs.request.automaticSetPrescription
                        )
                if (equipmentChanged) {
                    generationJob?.cancel()
                    lastGeneratedFingerprint = null
                    _state.update {
                        it.copy(
                            canRegenerate = true,
                            isLoading = false,
                            appliedPlanningDates = inputs.request.workoutEpochDays
                        )
                    }
                } else if (settingsChanged) {
                    // Standing exercise settings affect future picks, never the displayed plan.
                    // An in-flight generation also retains the request it started with.
                    _state.update {
                        it.copy(
                            canRegenerate = true,
                            appliedPlanningDates = inputs.request.workoutEpochDays
                        )
                    }
                } else if (datesChanged) {
                    // The date context moved: keep the displayed plan, cancel any stale in-flight
                    // generation and let the explicit Regenerate apply the new dates.
                    generationJob?.cancel()
                    _state.update {
                        it.copy(
                            canRegenerate = true,
                            isLoading = false,
                            appliedPlanningDates = inputs.request.workoutEpochDays
                        )
                    }
                } else if (_state.value.isPlanAccepted && !planParametersChanged) {
                    // An accepted plan is frozen: an ordinary source refresh (a logged set moves
                    // fatigue and load inputs) keeps it displayed and accepted, and Regenerate
                    // applies the new inputs explicitly.
                    _state.update {
                        it.copy(
                            canRegenerate = true,
                            appliedPlanningDates = inputs.request.workoutEpochDays
                        )
                    }
                } else if (prior != null || accepted == null) {
                    startGeneration(inputs)
                } else {
                    _state.update {
                        it.copy(appliedPlanningDates = inputs.request.workoutEpochDays)
                    }
                }
            }
        }
    }

    fun onDaysPerWeekSelected(daysPerWeek: Int) {
        _state.update { it.copy(daysPerWeek = daysPerWeek) }
        viewModelScope.launch { enginePreference.setDaysPerWeek(daysPerWeek) }
    }

    fun onSetsPerExerciseChanged(setsPerExercise: Int) {
        this.setsPerExercise.value = setsPerExercise
        _state.update { it.copy(setsPerExercise = setsPerExercise) }
        viewModelScope.launch { planParameterPreferences?.setSetsPerExercise(setsPerExercise) }
    }

    fun onAccessorySetsPerExerciseChanged(setsPerExercise: Int) {
        this.accessorySetsPerExercise.value = setsPerExercise
        _state.update { it.copy(accessorySetsPerExercise = setsPerExercise) }
        viewModelScope.launch {
            planParameterPreferences?.setAccessorySetsPerExercise(setsPerExercise)
        }
    }

    /** The session length chip; remembered, and the next generation uses its exercise caps. */
    fun onSessionLengthChanged(length: SessionLength) {
        sessionLength.value = length
        _state.update { it.copy(sessionLength = length) }
        viewModelScope.launch { planParameterPreferences?.setSessionLength(length) }
    }

    // --- Curated planner superset pairing ---

    fun onPlannerSupersetEnabledChanged(enabled: Boolean) {
        _state.update { it.copy(plannerSupersetEnabled = enabled, canRegenerate = true) }
    }

    fun onPlannerSupersetTransitionChanged(seconds: String) {
        _state.update {
            it.copy(
                plannerSupersetTransitionSeconds = seconds.filterDigits(),
                canRegenerate = true
            )
        }
    }

    fun onPlannerSupersetPairRestChanged(seconds: String) {
        _state.update {
            it.copy(
                plannerSupersetPairRestSeconds = seconds.filterDigits(),
                canRegenerate = true
            )
        }
    }

    // --- Automatic per-set opt-in ---

    /** Opens the automatic-prescription dialog, seeded from the applied opt-in when one exists. */
    fun onAutomaticSetPrescriptionRequested() {
        _state.update { current ->
            val applied = current.automaticSetPrescription
            current.copy(
                automaticSetPrescriptionDialog = AutomaticSetPrescriptionState(
                    shape = applied?.shape ?: SetPrescriptionShape.STRAIGHT,
                    minReps = applied?.minReps?.toString() ?: "",
                    maxReps = applied?.maxReps?.toString() ?: "",
                    targetRir = applied?.targetRir?.toString() ?: ""
                )
            )
        }
    }

    fun onAutomaticSetPrescriptionShapeChanged(shape: SetPrescriptionShape) =
        updateAutomaticSetPrescriptionDialog { it.copy(shape = shape, error = null) }

    fun onAutomaticSetPrescriptionMinRepsChanged(value: String) =
        updateAutomaticSetPrescriptionDialog { it.copy(minReps = value, error = null) }

    fun onAutomaticSetPrescriptionMaxRepsChanged(value: String) =
        updateAutomaticSetPrescriptionDialog { it.copy(maxReps = value, error = null) }

    fun onAutomaticSetPrescriptionRirChanged(value: String) =
        updateAutomaticSetPrescriptionDialog { it.copy(targetRir = value, error = null) }

    /** Applies the opt-in, or keeps the dialog open with the offending field; nothing else changes. */
    fun onAutomaticSetPrescriptionApply() {
        val dialog = _state.value.automaticSetPrescriptionDialog ?: return
        val minReps = dialog.minReps.trim().toIntOrNull()
        val maxReps = dialog.maxReps.trim().toIntOrNull()
        if (minReps == null || maxReps == null) {
            rejectAutomaticSetPrescription(AutomaticSetPrescriptionError.REPS_RANGE)
            return
        }
        val rirText = dialog.targetRir.trim()
        val rir = if (rirText.isEmpty()) null else rirText.toIntOrNull()
        if (rirText.isNotEmpty() && rir == null) {
            rejectAutomaticSetPrescription(AutomaticSetPrescriptionError.RIR_RANGE)
            return
        }
        val candidate = AutomaticSetPrescription(
            shape = dialog.shape,
            minReps = minReps,
            maxReps = maxReps,
            targetRir = rir
        )
        val error = automaticSetPrescriptionFieldError(candidate)
        if (error != null) {
            rejectAutomaticSetPrescription(error)
            return
        }
        automaticSetPrescription.value = candidate
        viewModelScope.launch { planParameterPreferences?.setAutomaticSetPrescription(candidate) }
        _state.update {
            it.copy(
                automaticSetPrescription = candidate,
                automaticSetPrescriptionDialog = null
            )
        }
    }

    /** Turns automatic generation off; the next generation carries no automatic prescription. */
    fun onAutomaticSetPrescriptionCleared() {
        automaticSetPrescription.value = null
        viewModelScope.launch { planParameterPreferences?.setAutomaticSetPrescription(null) }
        _state.update {
            it.copy(automaticSetPrescription = null, automaticSetPrescriptionDialog = null)
        }
    }

    fun onAutomaticSetPrescriptionDismissed() =
        _state.update { it.copy(automaticSetPrescriptionDialog = null) }

    private fun updateAutomaticSetPrescriptionDialog(
        transform: (AutomaticSetPrescriptionState) -> AutomaticSetPrescriptionState
    ) {
        _state.update { current ->
            val dialog = current.automaticSetPrescriptionDialog ?: return@update current
            current.copy(automaticSetPrescriptionDialog = transform(dialog))
        }
    }

    private fun rejectAutomaticSetPrescription(error: AutomaticSetPrescriptionError) =
        updateAutomaticSetPrescriptionDialog { it.copy(error = error) }

    /**
     * Maps a rejected candidate back to its offending field by probing each field against
     * [AutomaticSetPrescription.requireValid] with the others replaced by known-valid values, so no
     * numeric bound is duplicated here. Only called after a candidate was rejected.
     */
    private fun automaticSetPrescriptionFieldError(
        candidate: AutomaticSetPrescription
    ): AutomaticSetPrescriptionError? {
        if (isValidAutomaticSetPrescription(candidate)) return null
        val validReps = AutomaticSetPrescription(
            shape = candidate.shape,
            minReps = VALID_AUTOMATIC_MIN_REPS,
            maxReps = VALID_AUTOMATIC_MAX_REPS,
            targetRir = null
        )
        return when {
            !isValidAutomaticSetPrescription(
                validReps.copy(minReps = candidate.minReps, maxReps = candidate.maxReps)
            ) -> AutomaticSetPrescriptionError.REPS_RANGE
            else -> AutomaticSetPrescriptionError.RIR_RANGE
        }
    }

    private fun isValidAutomaticSetPrescription(prescription: AutomaticSetPrescription): Boolean =
        try {
            prescription.requireValid()
            true
        } catch (_: IllegalArgumentException) {
            false
        }

    /** Opens the planning-date editor, seeded from the confirmed dates or today's weekday pattern. */
    fun onPlanningDatesRequested() {
        _state.update { current ->
            val confirmed = current.planningDates
            val seeded = if (confirmed.dates.isNotEmpty()) {
                confirmed
            } else {
                PlanningDatesState(
                    weekdays = DayOfWeek.entries.take(current.daysPerWeek).toSet(),
                    startEpochDay = planBuilderActions.todayEpochDay()
                )
            }
            current.copy(
                planningDatesDialog = seeded.copy(error = null)
                    .withPlanningPreview(planBuilderActions, current.daysPerWeek)
            )
        }
    }

    fun onPlanningDatesWeekdayToggled(day: DayOfWeek) = updatePlanningDatesDialog { dialog ->
        dialog.copy(
            weekdays = if (day in dialog.weekdays) dialog.weekdays - day else dialog.weekdays + day
        )
    }

    fun onPlanningDatesStartTodayChanged(startToday: Boolean) =
        updatePlanningDatesDialog { it.copy(startToday = startToday) }

    fun onPlanningDatesStartDateChosen(epochDay: Long) =
        updatePlanningDatesDialog { it.copy(startEpochDay = epochDay, startToday = false) }

    /** Moves the whole planned window one week later, keeping the chosen weekdays. */
    fun onPlanningDatesShiftedOneWeek() =
        updatePlanningDatesDialog { it.copy(startEpochDay = it.startEpochDay + 7) }

    fun onPlanningDatesDialogDismissed() = _state.update { it.copy(planningDatesDialog = null) }

    /** Returns to the undated planning behavior; the displayed plan is kept until Regenerate. */
    fun onPlanningDatesCleared() {
        planningDates.value = emptyList()
        _state.update {
            it.copy(planningDates = PlanningDatesState(), planningDatesDialog = null)
        }
    }

    /** Confirms one date per workout; an unusable set stays in the editor with its reason. */
    fun onPlanningDatesConfirmed() {
        val current = _state.value
        val dialog = current.planningDatesDialog ?: return
        val dates = dialog.preview.filterNotNull()
        val error = when {
            dialog.weekdays.size != current.daysPerWeek || dates.size != current.daysPerWeek ->
                "frequency"
            dates.firstOrNull()?.let { it < planBuilderActions.todayEpochDay() } == true -> "past"
            else -> null
        }
        if (error != null) {
            _state.update { it.copy(planningDatesDialog = dialog.copy(error = error)) }
            return
        }
        planningDates.value = dates
        _state.update {
            it.copy(
                planningDates = dialog.copy(dates = dates, preview = dates, error = null),
                planningDatesDialog = null,
                appliedPlanningDates = dates
            )
        }
    }

    private fun updatePlanningDatesDialog(transform: (PlanningDatesState) -> PlanningDatesState) {
        _state.update { current ->
            val dialog = current.planningDatesDialog ?: return@update current
            current.copy(
                planningDatesDialog = transform(dialog)
                    .withPlanningPreview(planBuilderActions, current.daysPerWeek)
            )
        }
    }

    fun refresh() {
        viewModelScope.launch { startGeneration(currentInputs()) }
    }

    /** Re-read expiry and ranking context on resume without generating or replacing a plan. */
    fun refreshContext() {
        viewModelScope.launch {
            val current = currentInputs()
            val previous = lastRequest
            lastRequest = current.request
            val datesChanged = previous != null &&
                previous.workoutEpochDays != current.request.workoutEpochDays
            if (datesChanged) {
                // A confirmed date may have passed, or the frequency may have changed: an in-flight
                // result would be planned for a date context that no longer exists.
                generationJob?.cancel()
            }
            if (previous != current.request) {
                _state.update {
                    it.copy(
                        canRegenerate = true,
                        isLoading = if (datesChanged) false else it.isLoading,
                        appliedPlanningDates = current.request.workoutEpochDays
                    )
                }
            }
        }
    }

    private suspend fun currentInputs(): WorkoutPlanInputs = observeWorkoutPlanInputs(
        setsPerExercise = setsPerExercise,
        accessorySetsPerExercise = accessorySetsPerExercise,
        workoutEpochDays = planningDates,
        automaticSetPrescription = automaticSetPrescription,
        sessionLength = sessionLength
    ).first()

    private fun startGeneration(inputs: WorkoutPlanInputs) {
        // An enabled pairing opt-in with invalid rest must not become a request with pairing dropped:
        // the screen already shows the field error, and Generate simply waits for valid values.
        if (
            plannerSupersetGenerationBlocked(
                enabled = _state.value.plannerSupersetEnabled,
                transitionSeconds = _state.value.plannerSupersetTransitionSeconds,
                pairRestSeconds = _state.value.plannerSupersetPairRestSeconds
            )
        ) {
            return
        }
        lastRequest = inputs.request
        generationJob?.cancel()
        generationJob = viewModelScope.launch { generate(inputs) }
    }

    fun onAcceptPlan() {
        val plan = _state.value.plan ?: return
        // A draft planned for other dates than the ones now in force must be regenerated first.
        if (_state.value.draftContextStale) return
        if (acceptingPlan) return
        acceptingPlan = true
        viewModelScope.launch {
            try {
                planBuilderActions.accept(plan)
                lastGeneratedFingerprint = null
                // The just-accepted plan is the persisted latest; remember it so a swap can target it.
                shownPlan = planHistory.latest()
                _state.update {
                    it.copy(isPlanAccepted = true, canRegenerate = true, draftDates = null)
                }
            } finally {
                acceptingPlan = false
            }
        }
    }

    /** Opens the schedule dialog so the generated plan can be started as a training block. */
    fun onScheduleRequested() {
        val plan = _state.value.plan ?: return
        _state.update { current ->
            val dates = current.planningDates
            // Seed the block schedule from the same configuration that shaped the plan's dates, so
            // the two do not silently disagree; a plan whose weekday count differs keeps the default.
            val seed = dates.takeIf { it.dates.isNotEmpty() && it.weekdays.size == plan.days.size }
            current.copy(
                scheduleDialog = SplitScheduleDialogState(
                    weekdays = seed?.weekdays ?: DayOfWeek.entries.take(plan.days.size).toSet(),
                    startEpochDay = seed?.startEpochDay ?: planBuilderActions.todayEpochDay(),
                    startToday = seed?.startToday ?: true,
                    hasActiveBlock = current.hasActiveBlock,
                    replaceActive = current.hasActiveBlock
                ).withPreview(planBuilderActions, plan.days.size)
            )
        }
    }

    fun onScheduleModeChanged(mode: ScheduleMode) = updateScheduleDialog { it.copy(mode = mode) }

    fun onScheduleWeekdayToggled(day: DayOfWeek) = updateScheduleDialog { dialog ->
        val weekdays = if (day in dialog.weekdays) {
            dialog.weekdays - day
        } else {
            dialog.weekdays + day
        }
        dialog.copy(weekdays = weekdays)
    }

    fun onScheduleStartTodayChanged(startToday: Boolean) =
        updateScheduleDialog { it.copy(startToday = startToday) }

    fun onScheduleStartDateChosen(epochDay: Long) =
        updateScheduleDialog { it.copy(startEpochDay = epochDay, startToday = false) }

    fun onScheduleReplaceActiveChanged(replaceActive: Boolean) =
        updateScheduleDialog { it.copy(replaceActive = replaceActive) }

    fun onScheduleDismissed() = _state.update { it.copy(scheduleDialog = null) }

    /** Accepts (if needed) and starts the shown plan as an active block with the chosen schedule. */
    fun onConfirmSchedule() {
        val plan = _state.value.plan ?: return
        val dialog = _state.value.scheduleDialog ?: return
        if (dialog.mode == ScheduleMode.WEEKDAY && dialog.weekdays.size != plan.days.size) {
            _state.update {
                it.copy(scheduleDialog = dialog.copy(error = SplitScheduleError.Frequency))
            }
            return
        }
        // A context refresh may have invalidated the confirmed dates since the dialog opened;
        // re-check against the current request so Confirm cannot activate a stale date context.
        if (_state.value.draftContextStale || blockDatesDifferFromTheDraft(dialog)) {
            _state.update {
                it.copy(scheduleDialog = dialog.copy(error = SplitScheduleError.DatesStale))
            }
            return
        }
        val request = ActivationRequest(
            name = "Generated plan",
            startEpochDay = dialog.startEpochDay,
            mode = dialog.mode,
            weekdays = dialog.weekdays,
            startToday = dialog.startToday,
            replaceActive = dialog.replaceActive
        )
        if (schedulingPlan) return
        schedulingPlan = true
        viewModelScope.launch {
            try {
                val accepted = shownPlan
                if (_state.value.isPlanAccepted && accepted != null) {
                    planBuilderActions.scheduleAcceptedPlan(accepted, request)
                } else {
                    planBuilderActions.acceptAndSchedule(plan, request)
                }
                lastGeneratedFingerprint = null
                shownPlan = planHistory.latest()
                _state.update {
                    it.copy(
                        isPlanAccepted = true,
                        canRegenerate = true,
                        scheduleDialog = null,
                        draftDates = null
                    )
                }
            } catch (error: ScheduleException) {
                _state.update { state ->
                    state.copy(
                        scheduleDialog = state.scheduleDialog?.copy(
                            error = SplitScheduleError.Rejected(error.reason, error.message)
                        )
                    )
                }
            } finally {
                schedulingPlan = false
            }
        }
    }

    /**
     * A draft planned for confirmed dates must be scheduled on those same dates; otherwise the block
     * would claim a date context the plan was never generated for. An accepted plan keeps its own
     * frozen context, and an undated draft keeps the existing undated scheduling behavior.
     */
    private fun blockDatesDifferFromTheDraft(dialog: SplitScheduleDialogState): Boolean {
        val state = _state.value
        val draftDates = state.draftDates ?: return false
        if (state.isPlanAccepted || draftDates.isEmpty()) return false
        return dialog.mode != ScheduleMode.WEEKDAY || dialog.preview.filterNotNull() != draftDates
    }

    /** Copies the shown plan into a new editable routine without accepting the plan. */
    fun onSaveAsRoutine(name: String) {
        val plan = _state.value.plan ?: return
        viewModelScope.launch {
            val accepted = shownPlan?.takeIf { _state.value.isPlanAccepted }
            if (accepted != null) {
                planBuilderActions.saveAcceptedPlanAsRoutine(accepted, name)
            } else {
                // Saving a routine is not accepting a plan: no accepted-plan history is written.
                planBuilderActions.saveDraftPlanAsRoutine(plan, name)
            }
            // Signal the confirmation; the screen shows it and offers to open the Routines tab.
            _state.update { it.copy(routineSaved = true) }
        }
    }

    /** Clears the one-shot save confirmation after the screen has shown it. */
    fun onRoutineSavedShown() {
        _state.update { it.copy(routineSaved = false) }
    }

    private fun updateScheduleDialog(
        transform: (SplitScheduleDialogState) -> SplitScheduleDialogState
    ) {
        _state.update { current ->
            val dialog = current.scheduleDialog ?: return@update current
            val plan = current.plan ?: return@update current
            current.copy(
                scheduleDialog = transform(dialog).withPreview(planBuilderActions, plan.days.size)
            )
        }
    }

    /** Opens the candidate dialog for one slot of the shown accepted plan. */
    fun onSwapRequested(dayIndex: Int, position: Int) {
        val plan = shownPlan ?: return
        viewModelScope.launch {
            val request = currentInputs().request
            lastRequest = request
            val candidates = planBuilderActions.swapCandidates(plan, dayIndex, position, request)
            _state.update {
                it.copy(
                    swapDialogOpen = true,
                    swapTargetDayIndex = dayIndex,
                    swapTargetPosition = position,
                    swapCandidates = candidates,
                    swapNoCandidates = false
                )
            }
        }
    }

    /** Applies a chosen replacement, or flags the slot when the candidate is no longer valid. */
    fun onSwapCandidateSelected(exerciseId: String) {
        val plan = shownPlan ?: return
        val dayIndex = _state.value.swapTargetDayIndex ?: return
        val position = _state.value.swapTargetPosition ?: return
        viewModelScope.launch {
            val request = currentInputs().request
            lastRequest = request
            val updated = planBuilderActions.substitute(
                plan,
                dayIndex,
                position,
                request,
                exerciseId
            )
            if (updated == null) {
                _state.update { it.copy(swapNoCandidates = true) }
                return@launch
            }
            val swapped = plan.replacingExercise(dayIndex, position, updated)
            shownPlan = swapped
            _state.update {
                it.copy(
                    plan = swapped.toWeeklyPlan(),
                    exerciseNames = it.exerciseNames + (updated.exerciseId to updated.name),
                    exerciseLoadBasis = it.swapCandidates
                        .firstOrNull { candidate -> candidate.exerciseId == updated.exerciseId }
                        ?.let { candidate ->
                            loadBasis(candidate.requiresDumbbell, candidate.isUnilateral)
                        }
                        ?.let { basis -> it.exerciseLoadBasis + (updated.exerciseId to basis) }
                        ?: it.exerciseLoadBasis,
                    swapDialogOpen = false,
                    swapTargetDayIndex = null,
                    swapTargetPosition = null,
                    swapCandidates = emptyList(),
                    swapNoCandidates = false,
                    volumeExplanationInvalidated = true
                )
            }
        }
    }

    /** Closes the swap dialog without changing the plan. */
    fun onSwapDialogDismissed() {
        _state.update {
            it.copy(
                swapDialogOpen = false,
                swapTargetDayIndex = null,
                swapTargetPosition = null,
                swapCandidates = emptyList(),
                swapNoCandidates = false
            )
        }
    }

    /** Opens the measure dialog for one slot of the shown plan, seeded from its current measure. */
    fun onMeasureRequested(dayIndex: Int, position: Int) {
        val current = _state.value
        val slot = current.plan?.days
            ?.firstOrNull { it.dayIndex == dayIndex }
            ?.exercises
            ?.getOrNull(position) ?: return
        val format = numberFormatProvider()
        val unit = current.distanceUnit
        val metric = when {
            slot.forceNewtons != null -> MeasureMetric.FORCE
            slot.durationSeconds != null -> MeasureMetric.SECONDS
            slot.distanceMeters != null -> MeasureMetric.DISTANCE
            else -> MeasureMetric.REPS
        }
        // A distance field is seeded in the display unit, so reopening an edit never reinterprets it.
        val value = when (metric) {
            MeasureMetric.REPS -> slot.reps
            MeasureMetric.SECONDS -> slot.durationSeconds
            MeasureMetric.DISTANCE -> slot.distanceMeters?.let(unit::displayWhole)
            MeasureMetric.FORCE ->
                slot.forceNewtons
                    ?.let { exactLocalizedDecimalText(it, format) }
        }
        _state.update {
            it.copy(
                measureDialog = MeasureDialogState(
                    dayIndex = dayIndex,
                    position = position,
                    metric = metric,
                    value = value?.toString().orEmpty(),
                    numberFormat = format,
                    distanceUnit = unit
                )
            )
        }
    }

    fun onMeasureMetricChanged(metric: MeasureMetric) {
        _state.update { current ->
            val dialog = current.measureDialog ?: return@update current
            current.copy(
                measureDialog = dialog.copy(metric = metric, value = "", error = null)
            )
        }
    }

    /**
     * Keeps only digits for a count, duration or distance; a force value additionally allows one
     * decimal point, because canonical newtons are fractional (0.1 N is the recorded minimum).
     */
    fun onMeasureValueChanged(value: String) {
        _state.update { current ->
            val dialog = current.measureDialog ?: return@update current
            val filtered = if (dialog.metric == MeasureMetric.FORCE) {
                forceInput(value, dialog.numberFormat)
            } else {
                value.filter(Char::isDigit)
            }
            current.copy(measureDialog = dialog.copy(value = filtered, error = null))
        }
    }

    /** Keeps digits and at most one decimal separator, so the field can never carry a sign. */
    private fun forceInput(value: String, format: PresentationNumberFormat): String {
        val filtered = StringBuilder()
        var seenDecimal = false
        value.forEach { character ->
            when {
                character.isDigit() -> filtered.append(character)
                (character == '.' || character == format.decimalSeparator) &&
                    !seenDecimal -> {
                    seenDecimal = true
                    filtered.append(character)
                }
            }
        }
        return filtered.toString()
    }

    fun onMeasureDialogDismissed() {
        _state.update { it.copy(measureDialog = null) }
    }

    /**
     * Applies the dialog's measure. Invalid input writes nothing and shows a specific reason. A draft
     * edit is state-only and carries into acceptance; an accepted-plan edit persists in place, like a
     * swap, and keeps the plan's id and acceptance time.
     */
    fun onMeasureConfirmed() {
        val current = _state.value
        val dialog = current.measureDialog ?: return
        val entered = dialog.value.toIntOrNull()
        val repBounds = PrescriptionBounds.MIN_REPS..PrescriptionBounds.MAX_REPS
        val distanceBounds =
            PrescriptionBounds.MIN_DISTANCE_METERS..PrescriptionBounds.MAX_DISTANCE_METERS
        val forceBounds =
            PrescriptionBounds.MIN_FORCE_NEWTONS..PrescriptionBounds.MAX_FORCE_NEWTONS
        // The field is in the dialog's captured display unit; storage is always whole metres.
        val distanceMetres = if (dialog.metric == MeasureMetric.DISTANCE) {
            entered?.let { dialog.distanceUnit.displayToMetres(it.toDouble()) }
        } else {
            null
        }
        // Force is unitless canonical newtons, so the typed value is the stored value.
        val forceNewtons = if (dialog.metric == MeasureMetric.FORCE) {
            parseLocalizedDecimal(dialog.value, dialog.numberFormat)
        } else {
            null
        }
        val valid = when (dialog.metric) {
            MeasureMetric.REPS -> entered != null && entered in repBounds
            MeasureMetric.SECONDS -> entered != null && entered > 0
            MeasureMetric.DISTANCE -> distanceMetres != null && distanceMetres in distanceBounds
            MeasureMetric.FORCE ->
                forceNewtons != null && forceNewtons.isFinite() && forceNewtons in forceBounds
        }
        if (!valid) {
            // A digits-only field that cannot be parsed as an Int is a value beyond the recordable
            // range, not a missing one; an empty field is simply not a positive count yet.
            val error = when (dialog.metric) {
                MeasureMetric.REPS -> MeasureError.REPS_RANGE
                MeasureMetric.SECONDS -> if (dialog.value.isNotEmpty() && entered == null) {
                    MeasureError.SECONDS_TOO_LARGE
                } else {
                    MeasureError.SECONDS_RANGE
                }
                MeasureMetric.DISTANCE -> if (dialog.value.isNotEmpty() && entered == null) {
                    MeasureError.DISTANCE_TOO_LARGE
                } else {
                    MeasureError.DISTANCE_RANGE
                }
                MeasureMetric.FORCE -> if (forceNewtons != null &&
                    forceNewtons > PrescriptionBounds.MAX_FORCE_NEWTONS
                ) {
                    MeasureError.FORCE_TOO_LARGE
                } else {
                    MeasureError.FORCE_RANGE
                }
            }
            _state.update { it.copy(measureDialog = dialog.copy(error = error)) }
            return
        }
        val reps = if (dialog.metric == MeasureMetric.REPS) requireNotNull(entered) else null
        val durationSeconds = if (dialog.metric == MeasureMetric.SECONDS) entered else null
        val accepted = shownPlan?.takeIf { current.isPlanAccepted }
        if (accepted == null) {
            _state.update { state ->
                state.copy(
                    plan = state.plan?.withMeasure(
                        dialog.dayIndex,
                        dialog.position,
                        reps,
                        durationSeconds,
                        distanceMetres,
                        forceNewtons
                    ),
                    measureDialog = null
                )
            }
            return
        }
        viewModelScope.launch {
            val updated = planBuilderActions.setMeasure(
                accepted,
                dialog.dayIndex,
                dialog.position,
                reps,
                durationSeconds,
                distanceMetres,
                forceNewtons
            )
            if (updated == null) {
                // The slot no longer exists: nothing was written, so close without a change.
                _state.update { it.copy(measureDialog = null) }
                return@launch
            }
            val edited = accepted.withMeasure(dialog.dayIndex, dialog.position, updated)
            shownPlan = edited
            _state.update { it.copy(plan = edited.toWeeklyPlan(), measureDialog = null) }
        }
    }

    fun onViewAcceptedPlan(accepted: AcceptedPlan) {
        // Viewing history wins over an in-flight generation; its result must not replace the
        // selected accepted plan when it finishes.
        generationJob?.cancel()
        generationJob = null
        viewModelScope.launch { showAccepted(accepted) }
    }

    fun onDeletePlan(accepted: AcceptedPlan) {
        viewModelScope.launch {
            val wasLatest = _state.value.history.firstOrNull()?.id == accepted.id
            val wasShown = shownPlan?.id == accepted.id ||
                _state.value.isPlanAccepted &&
                _state.value.history.firstOrNull()?.id == accepted.id
            planHistory.delete(accepted.id)
            if (wasShown) {
                shownPlan = null
                _state.update { it.copy(plan = null, isPlanAccepted = false) }
            }
            if (wasLatest) {
                // The deleted plan was the active week; clear the shown plan and regenerate so the
                // screen reflects the rewound week instead of a plan that no longer exists.
                _state.update { it.copy(plan = null, isPlanAccepted = false) }
                refresh()
            }
        }
    }

    private suspend fun showAccepted(accepted: AcceptedPlan) {
        val snapshotNames = accepted.days
            .flatMap { day -> day.exercises }
            .associate { it.exerciseId to it.name }
        val catalog = exerciseCatalog.all()
        val catalogNames = catalog.associate { it.id to it.name }
        val catalogBases = catalog.loadBases()
        lastGeneratedFingerprint = null
        shownPlan = accepted
        _state.update {
            it.copy(
                plan = accepted.toWeeklyPlan(),
                // A persisted plan carries no date provenance: never claim it used the dates now in force.
                draftDates = null,
                exerciseNames = snapshotNames + catalogNames,
                exerciseLoadBasis = catalogBases,
                // A persisted plan records no inventory provenance, so a reopened plan claims none.
                loadInventoryDisclosure = null,
                isLoading = false,
                isPlanAccepted = true,
                canRegenerate = true,
                hasError = false,
                isTransientError = false,
                errorDetail = null,
                volumeExplanationInvalidated = accepted.volumeExplanationStatus ==
                    VolumeExplanationStatus.INVALIDATED_BY_SUBSTITUTION,
                requestedEngine = accepted.engine,
                daysPerWeek = accepted.days.size
            )
        }
    }

    private suspend fun generate(inputs: WorkoutPlanInputs) {
        val request = inputs.request.copy(
            plannerSupersetPreference = plannerSupersetPreference(
                enabled = _state.value.plannerSupersetEnabled,
                transitionSeconds = _state.value.plannerSupersetTransitionSeconds,
                pairRestSeconds = _state.value.plannerSupersetPairRestSeconds
            )
        )
        val fingerprint = fingerprintOf(request, exerciseCatalog.all())
        currentCoroutineContext().ensureActive()
        val canRegenerate = inputs.requestedEngine != PlannerEngineId.DETERMINISTIC ||
            fingerprint != lastGeneratedFingerprint
        shownPlan = null
        _state.update {
            it.copy(
                plan = null,
                isLoading = true,
                isPlanAccepted = false,
                canRegenerate = canRegenerate,
                hasError = false,
                isTransientError = false,
                errorDetail = null,
                failureReason = null,
                volumeExplanationInvalidated = false,
                daysPerWeek = request.daysPerWeek,
                setsPerExercise = request.setsPerExercise,
                accessorySetsPerExercise = request.accessorySetsPerExercise,
                sessionLength = request.sessionLength,
                requestedEngine = inputs.requestedEngine,
                appliedPlanningDates = request.workoutEpochDays,
                draftDates = null
            )
        }
        try {
            val plan = generateWeeklySplit(request)
            currentCoroutineContext().ensureActive()
            // Engine preflight diagnoses hard eligibility. Empty output after that check does not
            // prove an exclusion/equipment cause (e.g. every candidate may be sore).
            if (plan.days.all { it.exercises.isEmpty() }) {
                _state.update {
                    it.copy(
                        plan = null,
                        isLoading = false,
                        hasError = true,
                        isTransientError = false,
                        errorDetail = null,
                        failureReason = PlanFailureReason.NO_USABLE_EXERCISES
                    )
                }
                return
            }
            val catalog = exerciseCatalog.all()
            currentCoroutineContext().ensureActive()
            val names = catalog.associate { it.id to it.name }
            val bases = catalog.loadBases()
            lastGeneratedFingerprint = fingerprint
            // The plan now matches the current inputs, so a repeat tap would produce the same
            // result: re-lock the button for the deterministic engine.
            _state.update {
                it.copy(
                    plan = plan,
                    exerciseNames = names,
                    exerciseLoadBasis = bases,
                    loadInventoryDisclosure = loadInventoryDisclosure(
                        plan = plan,
                        catalog = catalog,
                        inventory = request.loadingInventory,
                        stationGrids = request.stationGrids
                    ),
                    isLoading = false,
                    // Provenance for the draft: these are the dates its per-day fatigue was built for.
                    draftDates = request.workoutEpochDays,
                    canRegenerate = inputs.requestedEngine != PlannerEngineId.DETERMINISTIC ||
                        lastRequest?.let { fingerprintOf(it, catalog) != fingerprint } == true,
                    volumeExplanationInvalidated = false
                )
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (failure: PlanGenerationException) {
            currentCoroutineContext().ensureActive()
            _state.update {
                it.copy(
                    plan = null,
                    isLoading = false,
                    hasError = true,
                    isTransientError = failure.transient,
                    errorDetail = failure.message,
                    failureReason = failure.reason
                )
            }
        } catch (failure: Exception) {
            currentCoroutineContext().ensureActive()
            _state.update {
                it.copy(
                    plan = null,
                    isLoading = false,
                    hasError = true,
                    isTransientError = false,
                    errorDetail = failure.message,
                    failureReason = PlanFailureReason.UNKNOWN
                )
            }
        }
    }

    /** Returns a copy of this plan with one slot's exercise replaced. */
    private fun AcceptedPlan.replacingExercise(
        dayIndex: Int,
        position: Int,
        replacement: AcceptedExercise
    ): AcceptedPlan = copy(
        armCoverage = emptyList(),
        volumeAttribution = null,
        volumeExplanationInvalidated = true,
        days = days.map { day ->
            if (day.dayIndex != dayIndex) {
                day
            } else {
                day.copy(
                    exercises = day.exercises.mapIndexed { index, exercise ->
                        if (index == position) replacement else exercise
                    }
                )
            }
        }
    )

    /** Returns a copy of this draft with one slot's measure replaced; every other slot is untouched. */
    private fun WeeklyPlan.withMeasure(
        dayIndex: Int,
        position: Int,
        reps: Int?,
        durationSeconds: Int?,
        distanceMeters: Int?,
        forceNewtons: Double?
    ): WeeklyPlan = copy(
        days = days.map { day ->
            if (day.dayIndex != dayIndex) {
                day
            } else {
                day.copy(
                    exercises = day.exercises.mapIndexed { index, exercise ->
                        if (index == position) {
                            exercise.copy(
                                reps = reps,
                                durationSeconds = durationSeconds,
                                distanceMeters = distanceMeters,
                                forceNewtons = forceNewtons,
                                // Force is load-free and ordered targets describe rep work, so an
                                // edit that changes the measure drops the load or the targets that
                                // the new measure can no longer carry.
                                suggestedWeightKg = if (forceNewtons != null) {
                                    null
                                } else {
                                    exercise.suggestedWeightKg
                                },
                                setTargets = if (reps != null) exercise.setTargets else null
                            )
                        } else {
                            exercise
                        }
                    }
                )
            }
        }
    )

    /**
     * Returns a copy of this accepted plan with one slot's measure replaced. A measure edit changes
     * only how the work is measured, so the frozen volume assessment and the slot's recorded reasons
     * are deliberately left in place, unlike [replacingExercise], which replaces the exercise.
     */
    private fun AcceptedPlan.withMeasure(
        dayIndex: Int,
        position: Int,
        replacement: AcceptedExercise
    ): AcceptedPlan = copy(
        days = days.map { day ->
            if (day.dayIndex != dayIndex) {
                day
            } else {
                day.copy(
                    exercises = day.exercises.mapIndexed { index, exercise ->
                        if (index == position) replacement else exercise
                    }
                )
            }
        }
    )

    /**
     * Whether the plan's automatic loads sit on a saved implement's grid, keep the generic estimate,
     * are withheld because no reachable load exists, or are withheld for lack of evidence. Null when
     * the plan carries no automatic external load at all. Ordered-only and scalar slots are both
     * classified; the banner is derived here because a persisted plan records no provenance.
     */
    private fun loadInventoryDisclosure(
        plan: WeeklyPlan,
        catalog: List<Exercise>,
        inventory: LoadingInventory?,
        stationGrids: Map<EquipmentTag, List<EquipmentStationGrid>>
    ): LoadInventoryDisclosure? {
        val catalogById = catalog.associateBy { it.id }
        val outcomes = plan.days
            .flatMap { day -> day.exercises }
            .mapNotNull { planned ->
                val exercise = catalogById[planned.exerciseId] ?: return@mapNotNull null
                val applicable = hasApplicableLoadingInventory(
                    inventory,
                    exercise.requiredEquipment,
                    stationGrids
                )
                val orderedTargets = planned.setTargets?.targets
                    ?.filter { it.loadKind == LoadKind.EXTERNAL }
                    .orEmpty()
                val hasOrderedNumber = orderedTargets.any { it.weightKg != null }
                val hasWithheldOrdered = orderedTargets.any { it.weightKg == null }
                val converted = planned.explanation?.conversion != null ||
                    planned.explanation?.aiAdjustment?.proposedAccepted == true
                val orderedOutcome = when {
                    orderedTargets.isEmpty() -> null
                    // Numeric ordered targets prove the conversion reached a load; the slot is not
                    // unreachable just because its scalar suggestion is absent.
                    hasOrderedNumber && !hasWithheldOrdered ->
                        if (applicable) {
                            LoadInventoryOutcome.INVENTORY_ROUNDED
                        } else {
                            LoadInventoryOutcome.ESTIMATE_WITHOUT_INVENTORY
                        }

                    !applicable -> if (hasOrderedNumber) {
                        LoadInventoryOutcome.ESTIMATE_WITHOUT_INVENTORY
                    } else {
                        LoadInventoryOutcome.INSUFFICIENT_RECENT_EVIDENCE
                    }

                    planned.explanation?.unavailableReason ==
                        LoadUnavailableReason.INSUFFICIENT_RECENT_EVIDENCE &&
                        !converted ->
                        LoadInventoryOutcome.INSUFFICIENT_RECENT_EVIDENCE

                    converted -> LoadInventoryOutcome.NO_REACHABLE_LOAD
                    // A mixed prescription with no recorded per-target reason is unknown here, so
                    // neither a limit nor missing history is claimed from an absent number.
                    else -> null
                }
                (
                    orderedOutcome ?: loadInventoryOutcome(
                        suggestedWeightKg = planned.suggestedWeightKg,
                        unavailableReason = planned.explanation?.unavailableReason,
                        // A sanitized AI number that was accepted and then withheld is the same
                        // inventory limit as a converted working number; it records aiAdjustment
                        // rather than a conversion.
                        hasConvertedWorkingLoad = converted,
                        applicableInventory = applicable
                    )
                    )?.toDisclosure()
            }
        if (outcomes.isEmpty()) return null
        return when {
            LoadInventoryDisclosure.NO_REACHABLE_LOAD in outcomes ->
                LoadInventoryDisclosure.NO_REACHABLE_LOAD

            LoadInventoryDisclosure.ESTIMATE_WITHOUT_INVENTORY in outcomes ->
                LoadInventoryDisclosure.ESTIMATE_WITHOUT_INVENTORY

            LoadInventoryDisclosure.INSUFFICIENT_RECENT_EVIDENCE in outcomes ->
                LoadInventoryDisclosure.INSUFFICIENT_RECENT_EVIDENCE

            else -> LoadInventoryDisclosure.INVENTORY_ROUNDED
        }
    }

    private fun LoadInventoryOutcome.toDisclosure(): LoadInventoryDisclosure = when (this) {
        LoadInventoryOutcome.INVENTORY_ROUNDED -> LoadInventoryDisclosure.INVENTORY_ROUNDED
        LoadInventoryOutcome.ESTIMATE_WITHOUT_INVENTORY ->
            LoadInventoryDisclosure.ESTIMATE_WITHOUT_INVENTORY

        LoadInventoryOutcome.NO_REACHABLE_LOAD -> LoadInventoryDisclosure.NO_REACHABLE_LOAD
        LoadInventoryOutcome.INSUFFICIENT_RECENT_EVIDENCE ->
            LoadInventoryDisclosure.INSUFFICIENT_RECENT_EVIDENCE
    }

    /** Catalog load-basis facts for display; non-dumbbell and unknown ids stay unlabeled. */
    private fun List<Exercise>.loadBases(): Map<String, LoadBasis> =
        mapNotNull { exercise -> exercise.loadBasis()?.let { basis -> exercise.id to basis } }
            .toMap()

    /**
     * Fingerprint of the inputs that shape a deterministic plan. `nowMillis` is excluded because the
     * engine never reads it directly, and fatigue is quantized because it decays with wall-clock time
     * — a raw comparison would report "changed" on every tap. The catalog is observed and folded in
     * with its name, equipment, muscles, involvement weights, pattern, custom flag, unilateral flag
     * and load capability so editing an exercise re-enables Regenerate even though the plan sources
     * do not observe the catalog.
     */
    private fun fingerprintOf(request: PlanRequest, catalog: List<Exercise>): Int {
        val fatigue = request.muscleFatigue.entries
            .sortedBy { it.key.name }
            .map { it.key to (it.value * 1000).toInt() }
        val catalogSignature = catalog
            .map { exercise ->
                listOf(
                    exercise.id,
                    exercise.name,
                    exercise.requiredEquipment.map { it.id }.sorted().joinToString(","),
                    exercise.primaryMuscles.map { it.name }.sorted().joinToString(","),
                    exercise.secondaryMuscles.map { it.name }.sorted().joinToString(","),
                    exercise.movementPattern.name,
                    exercise.isCustom.toString(),
                    exercise.isUnilateral.toString(),
                    exercise.loadCapability.name,
                    exercise.involvements.entries
                        .sortedBy { it.key.name }
                        .joinToString(",") { entry -> "${entry.key.name}:${entry.value}" }
                ).joinToString("|")
            }
            .sorted()
        return listOf(
            request.daysPerWeek,
            request.availableEquipment.map { it.id }.sorted(),
            request.splitPreference,
            request.goal,
            request.setsPerExercise,
            request.accessorySetsPerExercise,
            request.sessionLength,
            request.automaticSetPrescription,
            request.plannerSupersetPreference,
            request.recentExerciseIdsByPattern.entries
                .sortedBy { it.key.name }
                .map { it.key to it.value.sorted() },
            request.suggestedWeightsKg.entries.sortedBy { it.key }.map { it.key to it.value },
            request.exercisePreferences.entries.sortedBy { it.key }.map { it.key to it.value },
            request.excludedExerciseIds.sorted(),
            fatigue,
            // Dates and their projected fatigue are generation inputs: a changed date context must
            // unlock Regenerate even though the catalog and muscle fatigue map are unchanged.
            request.workoutEpochDays,
            request.fatigueByWorkout.map { perDate ->
                perDate.entries.sortedBy { it.key.name }.map { it.key to (it.value * 1000).toInt() }
            },
            catalogSignature
        ).hashCode()
    }
}

private fun SplitScheduleDialogState.withPreview(
    actions: PlanBuilderActions,
    count: Int
): SplitScheduleDialogState {
    if (count <= 0) return copy(preview = emptyList())
    val dates = try {
        actions.previewSchedule(count, startEpochDay, mode, weekdays, startToday)
    } catch (_: ScheduleException) {
        emptyList()
    }
    return copy(preview = dates)
}

/** Recomputes the planned civil dates for the editor's chosen weekdays and start date. */
private fun PlanningDatesState.withPlanningPreview(
    actions: PlanBuilderActions,
    count: Int
): PlanningDatesState {
    if (count <= 0) return copy(preview = emptyList())
    val dates = try {
        actions.previewSchedule(count, startEpochDay, ScheduleMode.WEEKDAY, weekdays, startToday)
    } catch (_: ScheduleException) {
        emptyList()
    }
    return copy(preview = dates)
}

/** Values known to satisfy the automatic-prescription rule, used only to isolate one failing field. */
private const val VALID_AUTOMATIC_MIN_REPS = 8
private const val VALID_AUTOMATIC_MAX_REPS = 12

/**
 * The pairing preference to send with a request, or null to leave the generated days untouched.
 *
 * A non-numeric, negative or out-of-range value disables pairing rather than sending a guess: the
 * user's own numbers are the only acceptable rest values, and the screen surfaces the invalid field.
 */
internal fun plannerSupersetPreference(
    enabled: Boolean,
    transitionSeconds: String,
    pairRestSeconds: String
): PlannerSupersetPreference? {
    if (!enabled) return null
    val transition = transitionSeconds.trim().toIntOrNull() ?: return null
    val pairRest = pairRestSeconds.trim().toIntOrNull() ?: return null
    return runCatching {
        PlannerSupersetPreference(transition, pairRest).also { it.requireValid() }
    }.getOrNull()
}

/** Keeps a rest field numeric and bounded in length; invalid input is never silently coerced. */
internal fun String.filterDigits(): String = filter { it.isDigit() }.take(5)

/**
 * True when an enabled pairing opt-in still holds invalid rest, so Generate must not start a
 * request that silently sends pairing disabled. The screen already shows the localized field error.
 */
internal fun plannerSupersetGenerationBlocked(
    enabled: Boolean,
    transitionSeconds: String,
    pairRestSeconds: String
): Boolean =
    enabled && plannerSupersetPreference(enabled, transitionSeconds, pairRestSeconds) == null
