package com.hydrafit.app.feature.routines

import com.hydrafit.app.core.domain.engine.AcceptedPlan
import com.hydrafit.app.core.domain.engine.BuildSetPrescriptionUseCase
import com.hydrafit.app.core.domain.engine.ExerciseCatalog
import com.hydrafit.app.core.domain.engine.SetPrescriptionRequest
import com.hydrafit.app.core.domain.engine.SetPrescriptionShape
import com.hydrafit.app.core.domain.engine.SetTarget
import com.hydrafit.app.core.domain.engine.SlotProgressionPolicy
import com.hydrafit.app.core.domain.engine.SlotSetTargets
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.ExerciseExclusion
import com.hydrafit.app.core.domain.fatigue.LoggedSet
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.routine.ArchiveRoutineTemplateUseCase
import com.hydrafit.app.core.domain.routine.ClusterKind
import com.hydrafit.app.core.domain.routine.ClusterPrescription
import com.hydrafit.app.core.domain.routine.ClusterSegmentTarget
import com.hydrafit.app.core.domain.routine.DeleteRoutineTemplateUseCase
import com.hydrafit.app.core.domain.routine.DuplicateRoutineTemplateUseCase
import com.hydrafit.app.core.domain.routine.ObserveRoutineTemplatesUseCase
import com.hydrafit.app.core.domain.routine.RoutineEntry
import com.hydrafit.app.core.domain.routine.RoutineTemplate
import com.hydrafit.app.core.domain.routine.RoutineTemplateActions
import com.hydrafit.app.core.domain.routine.RoutineTemplateFailure
import com.hydrafit.app.core.domain.routine.RoutineTemplateRepository
import com.hydrafit.app.core.domain.routine.RoutineWorkout
import com.hydrafit.app.core.domain.routine.SaveRoutineTemplateUseCase
import com.hydrafit.app.core.domain.schedule.ActivateRoutineUseCase
import com.hydrafit.app.core.domain.schedule.ActivationStatus
import com.hydrafit.app.core.domain.schedule.CancelTrainingActivationUseCase
import com.hydrafit.app.core.domain.schedule.CreateTrainingActivationUseCase
import com.hydrafit.app.core.domain.schedule.EditUnstartedOccurrenceUseCase
import com.hydrafit.app.core.domain.schedule.FinishTrainingBlockUseCase
import com.hydrafit.app.core.domain.schedule.MoveWorkoutOccurrenceUseCase
import com.hydrafit.app.core.domain.schedule.OccurrenceEntry
import com.hydrafit.app.core.domain.schedule.OccurrenceStatus
import com.hydrafit.app.core.domain.schedule.PreviewWorkoutScheduleUseCase
import com.hydrafit.app.core.domain.schedule.RepeatTrainingBlockUseCase
import com.hydrafit.app.core.domain.schedule.ScheduleException
import com.hydrafit.app.core.domain.schedule.ScheduleFailure
import com.hydrafit.app.core.domain.schedule.ScheduleMode
import com.hydrafit.app.core.domain.schedule.SelectWorkoutOccurrenceUseCase
import com.hydrafit.app.core.domain.schedule.StartWorkoutOccurrenceUseCase
import com.hydrafit.app.core.domain.schedule.SwitchScheduleModeUseCase
import com.hydrafit.app.core.domain.schedule.TrainingActivation
import com.hydrafit.app.core.domain.schedule.WorkoutOccurrence
import com.hydrafit.app.core.domain.schedule.WorkoutScheduleActions
import com.hydrafit.app.core.domain.schedule.WorkoutScheduleRepository
import com.hydrafit.app.core.domain.schedule.WorkoutScheduleState
import com.hydrafit.app.core.domain.time.DayOfWeek
import com.hydrafit.app.core.domain.time.TimeProvider
import com.hydrafit.app.core.domain.unit.DistanceUnit
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.domain.workout.PerformedClusterSegment
import com.hydrafit.app.core.domain.workout.WorkoutCluster
import com.hydrafit.app.core.domain.workout.WorkoutLogRepository
import com.hydrafit.app.core.domain.workout.WorkoutSet
import com.hydrafit.app.core.userdata.equipment.ExerciseExclusionRepository
import com.hydrafit.app.core.userdata.presentation.PresentationNumberFormat
import com.hydrafit.app.core.userdata.settings.DistanceUnitRepository
import com.hydrafit.app.core.userdata.settings.PreferredWeekdaysRepository
import com.hydrafit.app.core.userdata.settings.WeightUnitRepository
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class RoutinesViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    private lateinit var routines: FakeRoutineTemplateRepository
    private lateinit var schedule: FakeWorkoutScheduleRepository
    private lateinit var logs: FakeWorkoutLogRepository
    private val catalog = FakeCatalog()
    private val timeProvider = TimeProvider { 0L }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        routines = FakeRoutineTemplateRepository()
        schedule = FakeWorkoutScheduleRepository()
        logs = FakeWorkoutLogRepository()
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun aCommaWeightIsAcceptedAndStoredAsCanonicalKilograms() = runTest(dispatcher) {
        val viewModel = viewModel(numberFormat = PresentationNumberFormat(','))
        advanceUntilIdle()

        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Upper")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerQueryChanged("bench")
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntrySetsChanged(0, 0, "4")
        viewModel.onEntryRepsChanged(0, 0, "6")
        viewModel.onEntryWeightChanged(0, 0, "72,5")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        val entry = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(72.5, entry.weightKg!!, 1e-9)
    }

    @Test
    fun aNewProgressionDialogUsesTheLiveFormatWhileTheOpenRoutineKeepsItsOwn() =
        runTest(dispatcher) {
            routines.seed(templateWithProgressionPolicy())
            var format = PresentationNumberFormat('.')
            val viewModel = viewModel(numberFormatProvider = { format })
            advanceUntilIdle()
            viewModel.onEditRoutine(viewModel.state.value.templates.single())
            viewModel.onEntryWeightChanged(0, 0, "72.5")

            format = PresentationNumberFormat(',')
            viewModel.onEditProgressionPolicy(0, 0)
            val dialog = assertNotNull(viewModel.state.value.progressionPolicyEditor)
            assertEquals(',', dialog.numberFormat.decimalSeparator)
            assertEquals("2,5", dialog.incrementKg)
            viewModel.onProgressionPolicyIncrementChanged("3,5")
            viewModel.onProgressionPolicySave()
            assertEquals(3.5, assertNotNull(editorEntry(viewModel).progressionPolicy).incrementKg)

            viewModel.onSaveEditor()
            advanceUntilIdle()
            val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
            assertEquals(72.5, saved.weightKg)
        }

    @Test
    fun setTargetsAndClusterDialogsCaptureTheLiveFormatWhenOpened() = runTest(dispatcher) {
        routines.seed(templateWithProgressionPolicy())
        var format = PresentationNumberFormat('.')
        val viewModel = viewModel(numberFormatProvider = { format })
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        format = PresentationNumberFormat(',')
        viewModel.onEditSetTargets(0, 0)
        val setTargets = assertNotNull(viewModel.state.value.setTargetsEditor)
        assertEquals(',', setTargets.numberFormat.decimalSeparator)
        assertEquals("2,5", setTargets.roundToKg)
        viewModel.onSetTargetsSetsChanged("2")
        viewModel.onSetTargetsStartRepsChanged("8")
        viewModel.onSetTargetsEndRepsChanged("8")
        viewModel.onSetTargetsStartLoadChanged("12,5")
        viewModel.onSetTargetsEndLoadChanged("12,5")
        viewModel.onSetTargetsApply()
        assertEquals(
            12.5,
            assertNotNull(editorEntry(viewModel).setTargets).targets.first().weightKg
        )

        viewModel.onEditCluster(0, 0)
        val cluster = assertNotNull(viewModel.state.value.clusterEditor)
        assertEquals(',', cluster.numberFormat.decimalSeparator)
        viewModel.onClusterSegmentRepsChanged(0, "5")
        viewModel.onClusterSegmentRepsChanged(1, "5")
        viewModel.onClusterSegmentLoadChanged(0, "20,5")
        viewModel.onClusterSegmentLoadChanged(1, "15,5")
        viewModel.onClusterRestChanged("60")
        viewModel.onClusterApply()
        val prescription = assertNotNull(editorEntry(viewModel).cluster)
        assertEquals(20.5, prescription.segments.first().weightKg)
    }

    @Test
    fun savingANewRoutinePersistsItAndClosesTheEditor() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Upper")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerQueryChanged("bench")
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntrySetsChanged(0, 0, "4")
        viewModel.onEntryRepsChanged(0, 0, "6")
        viewModel.onEntryWeightChanged(0, 0, "80")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val saved = viewModel.state.value.templates.single()
        assertEquals("Upper", saved.name)
        val entry = saved.workouts.single().entries.single()
        assertEquals("bench-press", entry.exerciseId)
        assertEquals(4, entry.sets)
        assertEquals(6, entry.reps)
        assertEquals(80.0, entry.weightKg)
        assertEquals(1, saved.revision)
    }

    @Test
    fun authoringATimedSlotSavesSecondsAndReloadsItAsATimedSlot() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Core")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerQueryChanged("bench")
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntrySetsChanged(0, 0, "3")
        viewModel.onEntryMetricChanged(0, 0, EntryMetric.DURATION)
        viewModel.onEntryDurationChanged(0, 0, "90")
        viewModel.onEntryWeightChanged(0, 0, "60")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertNull(saved.reps)
        assertEquals(90, saved.durationSeconds)
        assertEquals(3, saved.sets)
        assertEquals(60.0, saved.weightKg)

        // Reopening the stored slot shows its seconds, not a rep count it never had.
        viewModel.onEditRoutine(viewModel.state.value.templates.single())
        val edited = requireNotNull(viewModel.state.value.editor)
            .workouts.single().entries.single()
        assertEquals(EntryMetric.DURATION, edited.metric)
        assertEquals("90", edited.durationSeconds)
        assertEquals("", edited.reps)
        assertEquals("3", edited.sets)

        // Switching back to repetitions saves reps and clears the seconds.
        viewModel.onEntryMetricChanged(0, 0, EntryMetric.REPETITIONS)
        viewModel.onEntryRepsChanged(0, 0, "12")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        val counted = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(12, counted.reps)
        assertNull(counted.durationSeconds)
    }

    @Test
    fun authoringADistanceSlotConvertsTheDisplayUnitAndReloadsItInThatUnit() = runTest(dispatcher) {
        val viewModel = viewModel(
            distanceUnitRepository = FakeDistanceUnitRepository(DistanceUnit.FEET)
        )
        advanceUntilIdle()

        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Cardio")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerQueryChanged("bench")
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntrySetsChanged(0, 0, "1")
        viewModel.onEntryMetricChanged(0, 0, EntryMetric.DISTANCE)
        viewModel.onEntryDistanceChanged(0, 0, "3281")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertNull(saved.reps)
        assertNull(saved.durationSeconds)
        // 3281 ft is 1000.05 m: the slot stores canonical whole metres whatever unit was typed.
        assertEquals(1000, saved.distanceMeters)

        // Reopening the stored slot shows its distance in the selected unit, not as metres.
        viewModel.onEditRoutine(viewModel.state.value.templates.single())
        val edited = requireNotNull(viewModel.state.value.editor)
            .workouts.single().entries.single()
        assertEquals(EntryMetric.DISTANCE, edited.metric)
        assertEquals("3281", edited.distance)
        assertEquals("", edited.reps)
        assertEquals("", edited.durationSeconds)
    }

    @Test
    fun aForceSlotReloadsAsForceAndSavesBackUnchanged() = runTest(dispatcher) {
        routines.seed(
            RoutineTemplate(
                name = "Grip",
                workouts = listOf(
                    RoutineWorkout(
                        name = "Day 1",
                        entries = listOf(
                            RoutineEntry(
                                exerciseId = "bench-press",
                                sets = 3,
                                forceNewtons = 250.0,
                                loadKind = LoadKind.ADDED
                            )
                        )
                    )
                )
            )
        )
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onEditRoutine(viewModel.state.value.templates.single())
        val edited = requireNotNull(viewModel.state.value.editor)
            .workouts.single().entries.single()
        assertEquals(EntryMetric.FORCE, edited.metric)
        assertEquals("250", edited.forceNewtons)
        assertEquals("", edited.weight)
        assertEquals("", edited.reps)
        assertEquals("", edited.durationSeconds)
        assertEquals("", edited.distance)

        viewModel.onSaveEditor()
        advanceUntilIdle()

        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(250.0, saved.forceNewtons)
        assertNull(saved.weightKg)
        // A force slot is load-free, but its existing load identity is not rewritten.
        assertEquals(LoadKind.ADDED, saved.loadKind)
        assertNull(saved.reps)
        assertNull(saved.durationSeconds)
        assertNull(saved.distanceMeters)
    }

    @Test
    fun authoringAForceSlotDropsATypedLoad() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Grip")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerQueryChanged("bench")
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntryMetricChanged(0, 0, EntryMetric.FORCE)
        viewModel.onEntryForceChanged(0, 0, "120")
        viewModel.onEntryWeightChanged(0, 0, "60")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(120.0, saved.forceNewtons)
        assertNull(saved.weightKg)
        assertEquals(LoadKind.EXTERNAL, saved.loadKind)
        assertNull(saved.reps)
        assertNull(saved.durationSeconds)
        assertNull(saved.distanceMeters)
    }

    @Test
    fun invalidForceKeepsTheEditorAndShowsTheSpecificError() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Grip")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerQueryChanged("bench")
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntryMetricChanged(0, 0, EntryMetric.FORCE)

        val invalidInputs = listOf(
            "abc" to RoutinesFailure(
                template = RoutineTemplateFailure.FORCE_NOT_A_NUMBER,
                detail = "Force must be a number"
            ),
            "0" to RoutinesFailure(
                template = RoutineTemplateFailure.FORCE_NOT_POSITIVE,
                detail = "Force must be greater than zero"
            ),
            // Non-finite text is refused as non-numeric by the locale-aware parser, rather than
            // parsed as an infinite number and then rejected by the range check.
            "Infinity" to RoutinesFailure(
                template = RoutineTemplateFailure.FORCE_NOT_A_NUMBER,
                detail = "Force must be a number"
            ),
            "5001" to RoutinesFailure(
                template = RoutineTemplateFailure.FORCE_OUT_OF_RANGE,
                detail = "Force must be between 0.1 and 5000.0 newtons"
            )
        )
        invalidInputs.forEach { (input, message) ->
            viewModel.onEntryForceChanged(0, 0, input)
            viewModel.onSaveEditor()
            advanceUntilIdle()

            assertNotNull(viewModel.state.value.editor)
            assertEquals(message, viewModel.state.value.message)
            assertTrue(viewModel.state.value.templates.isEmpty())
        }

        // The recorded upper bound is still accepted, with no clamp applied.
        viewModel.onEntryForceChanged(0, 0, "5000")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNull(viewModel.state.value.editor)
        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(5000.0, saved.forceNewtons)
        assertNull(saved.weightKg)
    }

    @Test
    fun anInvalidDraftKeepsTheEditorAndShowsAMessage() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onNewRoutine()
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.editor)
        assertNotNull(viewModel.state.value.message)
        assertTrue(viewModel.state.value.templates.isEmpty())
    }

    @Test
    fun editingRoutinesPreservesTheIdAndBumpsTheRevision() = runTest(dispatcher) {
        val id = routines.seed(template(name = "Upper"))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onEditRoutine(viewModel.state.value.templates.single())
        viewModel.onEditorNameChanged("Upper v2")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        val saved = viewModel.state.value.templates.single()
        assertEquals(id, saved.id)
        assertEquals(2, saved.revision)
        assertEquals("Upper v2", saved.name)
    }

    @Test
    fun duplicatingAndArchivingUpdateTheLibrary() = runTest(dispatcher) {
        routines.seed(template(name = "Upper"))
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onDuplicate(viewModel.state.value.templates.single())
        advanceUntilIdle()
        assertEquals(2, viewModel.state.value.templates.size)

        val original = viewModel.state.value.templates.first { it.name == "Upper" }
        viewModel.onToggleArchive(original)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.templates.first { it.id == original.id }.isArchived)
    }

    @Test
    fun deletingAReferencedTemplateShowsAMessage() = runTest(dispatcher) {
        val id = routines.seed(template(name = "Upper"))
        routines.referencedTemplates = setOf(id)
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onDelete(viewModel.state.value.templates.single())
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.message)
        assertEquals(1, viewModel.state.value.templates.size)
    }

    @Test
    fun activatingPreviewsDatesAndCreatesOccurrences() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel()
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()
        val activation = assertNotNull(viewModel.state.value.activation)
        assertEquals(2, activation.preview.size)
        assertEquals(0L, activation.startEpochDay)

        viewModel.onConfirmActivation()
        advanceUntilIdle()

        assertNull(viewModel.state.value.activation)
        val active = assertNotNull(viewModel.state.value.activeActivation)
        assertEquals(2, viewModel.state.value.occurrences.size)
        assertEquals(ActivationStatus.ACTIVE, active.status)
        assertEquals(ScheduleMode.WEEKDAY, active.mode)
    }

    @Test
    fun activatingOpensTheDialogWithTheSavedPreferredWeekdays() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val saved = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY)
        val viewModel = viewModel(
            preferredWeekdaysRepository = FakePreferredWeekdaysRepository(saved)
        )
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()

        assertEquals(saved, assertNotNull(viewModel.state.value.activation).weekdays)
    }

    @Test
    fun activatingUsesTheSavedWeekdaysWhenTheReadResolvesSlowly() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val saved = setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY)
        val repository = FakePreferredWeekdaysRepository(saved, gated = true)
        val viewModel = viewModel(preferredWeekdaysRepository = repository)
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()

        // The dialog is not constructed until the read returns, so it never opens on a placeholder.
        assertNull(viewModel.state.value.activation)
        repository.gates.single().complete(Unit)
        advanceUntilIdle()
        assertEquals(saved, assertNotNull(viewModel.state.value.activation).weekdays)
    }

    @Test
    fun activatingFallsBackToTheDefaultWeekdaysWhenPreferencesAreUndecided() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel(
            preferredWeekdaysRepository = FakePreferredWeekdaysRepository(null)
        )
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()

        assertEquals(DefaultWeekdays, assertNotNull(viewModel.state.value.activation).weekdays)
    }

    @Test
    fun aFailingPreferenceReadStillOpensTheDialogWithTheDefaultWeekdays() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel(
            preferredWeekdaysRepository = FakePreferredWeekdaysRepository(
                failure = IllegalStateException("read failed")
            )
        )
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()

        assertEquals(DefaultWeekdays, assertNotNull(viewModel.state.value.activation).weekdays)
    }

    @Test
    fun aSupersededOpeningDoesNotOverwriteTheNewerOne() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        routines.seed(template(name = "Second"))
        val repository = FakePreferredWeekdaysRepository(gated = true)
        val viewModel = viewModel(preferredWeekdaysRepository = repository)
        advanceUntilIdle()

        val first = viewModel.state.value.templates.first { it.name == "Upper/Lower" }
        val second = viewModel.state.value.templates.first { it.name == "Second" }
        viewModel.onActivateRequested(first)
        advanceUntilIdle()
        assertEquals(1, repository.gates.size)

        val saved = setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY)
        repository.set(saved)
        viewModel.onActivateRequested(second)
        advanceUntilIdle()
        assertEquals(2, repository.gates.size)

        // The superseded read resolves first; it must not publish anything.
        repository.gates[0].complete(Unit)
        advanceUntilIdle()
        assertNull(viewModel.state.value.activation)

        repository.gates[1].complete(Unit)
        advanceUntilIdle()
        val activation = assertNotNull(viewModel.state.value.activation)
        assertEquals(second.id, activation.templateId)
        assertEquals(saved, activation.weekdays)
    }

    @Test
    fun dismissingWhileThePreferenceReadIsInFlightLeavesTheDialogClosed() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val repository = FakePreferredWeekdaysRepository(
            setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY),
            gated = true
        )
        val viewModel = viewModel(preferredWeekdaysRepository = repository)
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()
        viewModel.onActivationDismissed()
        repository.gates.single().complete(Unit)
        advanceUntilIdle()

        // The cancelled resolution must not reopen a dismissed dialog.
        assertNull(viewModel.state.value.activation)
    }

    @Test
    fun aPreferenceSavedBeforeOpeningIsTheOneTheDialogUses() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val repository = FakePreferredWeekdaysRepository(
            setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
        )
        val viewModel = viewModel(preferredWeekdaysRepository = repository)
        advanceUntilIdle()

        val updated = setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY)
        repository.set(updated)
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()

        assertEquals(updated, assertNotNull(viewModel.state.value.activation).weekdays)
    }

    @Test
    fun openingTheActivationDialogWritesNothing() = runTest(dispatcher) {
        val templateId = routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel(
            preferredWeekdaysRepository = FakePreferredWeekdaysRepository(
                setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY)
            )
        )
        advanceUntilIdle()

        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.activation)
        assertNull(viewModel.state.value.activeActivation)
        assertTrue(viewModel.state.value.occurrences.isEmpty())
        assertFalse(schedule.isTemplateReferenced(templateId))
    }

    @Test
    fun postponingMovesAnOccurrence() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()
        viewModel.onConfirmActivation()
        advanceUntilIdle()

        val occurrence = viewModel.state.value.occurrences.first()
        viewModel.onPostpone(occurrence.id, 999L)
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.pendingPostpone)

        viewModel.onConfirmPostpone()
        advanceUntilIdle()

        assertEquals(
            999L,
            viewModel.state.value.occurrences.first { it.id == occurrence.id }.scheduledEpochDay
        )
    }

    @Test
    fun switchingScheduleModeTogglesWeekdayAndSequence() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()
        viewModel.onConfirmActivation()
        advanceUntilIdle()

        viewModel.onSwitchScheduleMode()
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.pendingSwitchMode)
        viewModel.onConfirmSwitchMode()
        advanceUntilIdle()
        assertEquals(ScheduleMode.SEQUENCE, viewModel.state.value.activeActivation?.mode)

        viewModel.onSwitchScheduleMode()
        advanceUntilIdle()
        viewModel.onConfirmSwitchMode()
        advanceUntilIdle()
        assertEquals(ScheduleMode.WEEKDAY, viewModel.state.value.activeActivation?.mode)
    }

    @Test
    fun savingTheEditorTwiceWhileTheWriteIsInFlightSavesOneRoutine() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Upper")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")

        val gate = CompletableDeferred<Unit>()
        routines.saveGate = gate
        viewModel.onSaveEditor()
        advanceUntilIdle()
        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertEquals(1, routines.saveCalls)
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, viewModel.state.value.templates.size)
        assertNull(viewModel.state.value.editor)
    }

    @Test
    fun confirmingActivationTwiceWhileTheWriteIsInFlightStartsOneBlock() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()

        val gate = CompletableDeferred<Unit>()
        schedule.acceptGate = gate
        viewModel.onConfirmActivation()
        advanceUntilIdle()
        viewModel.onConfirmActivation()
        advanceUntilIdle()

        assertEquals(1, schedule.acceptCalls)
        gate.complete(Unit)
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.activeActivation)
        assertEquals(2, viewModel.state.value.occurrences.size)
    }

    @Test
    fun aFailedBlockActionSurfacesItsMessageInsteadOfCrashing() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()
        viewModel.onConfirmActivation()
        advanceUntilIdle()

        viewModel.onFinishBlock()
        advanceUntilIdle()

        assertEquals(
            ScheduleFailure.WORKOUTS_STILL_PENDING,
            viewModel.state.value.message?.schedule
        )
        assertNotNull(viewModel.state.value.activeActivation)
    }

    @Test
    fun replacingOneUnsavedSlotLeavesItsSiblingUntouched() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Upper")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onAddExercise(0)
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")

        viewModel.onReplaceExercise(0, 1)
        viewModel.onPickerExerciseSelected("overhead-press", "Overhead Press")

        val entries = requireNotNull(viewModel.state.value.editor).workouts[0].entries
        assertEquals(2, entries.size)
        assertEquals("bench-press", entries[0].exerciseId)
        assertEquals("overhead-press", entries[1].exerciseId)
    }

    @Test
    fun anInvalidWeightIsRejectedInsteadOfSilentlyCleared() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Upper")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntryWeightChanged(0, 0, "abc")

        viewModel.onSaveEditor()
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.editor)
        assertNotNull(viewModel.state.value.message)
        assertTrue(viewModel.state.value.templates.isEmpty())
    }

    @Test
    fun theEditorFreezesTheUnitItWasOpenedWith() = runTest(dispatcher) {
        val unitRepository = FakeWeightUnitRepository()
        val viewModel = viewModel(unitRepository)
        advanceUntilIdle()
        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Upper")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
        viewModel.onEntryWeightChanged(0, 0, "100")

        unitRepository.setUnit(WeightUnit.LB)
        advanceUntilIdle()

        viewModel.onSaveEditor()
        advanceUntilIdle()

        val entry = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(100.0, entry.weightKg)
    }

    @Test
    fun progressionTargetsAndClusterLoadsUseTheEditorDisplayUnit() = runTest(dispatcher) {
        val units = FakeWeightUnitRepository()
        units.setUnit(WeightUnit.LB)
        val viewModel = viewModel(units)
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        assertEquals(WeightUnit.LB, viewModel.state.value.editor?.unit)

        viewModel.onEditProgressionPolicy(0, 0)
        assertEquals(
            WeightUnit.LB,
            assertNotNull(viewModel.state.value.progressionPolicyEditor).weightUnit
        )
        viewModel.onProgressionPolicyMinRepsChanged("5")
        viewModel.onProgressionPolicyMaxRepsChanged("8")
        viewModel.onProgressionPolicyIncrementChanged("5")
        viewModel.onProgressionPolicySave()
        val incrementKg = assertNotNull(editorEntry(viewModel).progressionPolicy).incrementKg
        assertEquals(WeightUnit.LB.displayToKilograms(5.0), incrementKg, 1e-9)
        viewModel.onEditProgressionPolicy(0, 0)
        assertEquals(
            "5",
            assertNotNull(viewModel.state.value.progressionPolicyEditor).incrementKg
        )
        viewModel.onProgressionPolicyDismissed()

        viewModel.onEditSetTargets(0, 0)
        val setTargets = assertNotNull(viewModel.state.value.setTargetsEditor)
        assertEquals(WeightUnit.LB, setTargets.weightUnit)
        assertEquals("5", setTargets.roundToKg)
        viewModel.onSetTargetsShapeChanged(SetPrescriptionShape.ASCENDING_LOAD)
        viewModel.onSetTargetsSetsChanged("2")
        viewModel.onSetTargetsStartRepsChanged("8")
        viewModel.onSetTargetsEndRepsChanged("8")
        viewModel.onSetTargetsStartLoadChanged("100")
        viewModel.onSetTargetsEndLoadChanged("105")
        viewModel.onSetTargetsApply()
        val targets = assertNotNull(editorEntry(viewModel).setTargets)
        assertEquals(
            WeightUnit.LB.displayToKilograms(100.0),
            assertNotNull(targets.targets.first().weightKg),
            0.001
        )
        assertEquals(
            WeightUnit.LB.displayToKilograms(105.0),
            assertNotNull(targets.targets.last().weightKg),
            0.001
        )

        viewModel.onEditCluster(0, 0)
        assertEquals(
            WeightUnit.LB,
            assertNotNull(viewModel.state.value.clusterEditor).weightUnit
        )
        setClusterSegment(viewModel, 0, "5", "100")
        setClusterSegment(viewModel, 1, "5", "90")
        viewModel.onClusterRestChanged("60")
        viewModel.onClusterApply()
        val cluster = assertNotNull(editorEntry(viewModel).cluster)
        assertEquals(
            WeightUnit.LB.displayToKilograms(100.0),
            cluster.segments[0].weightKg,
            1e-9
        )
        assertEquals(
            WeightUnit.LB.displayToKilograms(90.0),
            cluster.segments[1].weightKg,
            1e-9
        )
        viewModel.onEditCluster(0, 0)
        assertEquals(
            "100",
            assertNotNull(viewModel.state.value.clusterEditor).segments[0].loadKg
        )
    }

    @Test
    fun aFailedRefreshKeepsLoadedRoutinesAndARetryRecovers() = runTest(dispatcher) {
        val snapshot = SnapshotRoutineTemplateRepository()
        snapshot.add(template("Existing"))
        val viewModel = viewModel(routineRepository = snapshot)
        advanceUntilIdle()
        assertEquals(listOf("Existing"), viewModel.state.value.templates.map { it.name })

        snapshot.failReads = true
        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.templatesLoadFailed)
        assertFalse(viewModel.state.value.isLoading)
        // The loaded list and the rest of the screen state survive a failed read.
        assertEquals(listOf("Existing"), viewModel.state.value.templates.map { it.name })

        snapshot.failReads = false
        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.templatesLoadFailed)
        assertEquals(listOf("Existing"), viewModel.state.value.templates.map { it.name })
    }

    @Test
    fun aFailedScheduleReadKeepsTheBlocksRowsAndARetryRecovers() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()
        viewModel.onConfirmActivation()
        advanceUntilIdle()
        val loaded = viewModel.state.value.occurrences
        assertTrue(loaded.isNotEmpty())

        schedule.failOccurrences = true
        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.occurrencesLoadFailed)
        assertEquals(loaded, viewModel.state.value.occurrences)

        schedule.failOccurrences = false
        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.occurrencesLoadFailed)
        assertEquals(loaded, viewModel.state.value.occurrences)
    }

    @Test
    fun aFailedActivationReadIsRetryableAndKeepsTheLastBlock() = runTest(dispatcher) {
        routines.seed(twoWorkoutTemplate())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onActivateRequested(viewModel.state.value.templates.single())
        advanceUntilIdle()
        viewModel.onConfirmActivation()
        advanceUntilIdle()
        val blockId = assertNotNull(viewModel.state.value.activeActivation).id

        schedule.failActivation = true
        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.activationLoadFailed)
        assertEquals(blockId, viewModel.state.value.activeActivation?.id)

        schedule.failActivation = false
        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.activationLoadFailed)
        assertEquals(blockId, viewModel.state.value.activeActivation?.id)
    }

    @Test
    fun aFailedFirstLoadEndsLoadingAndLeavesARetryableFailure() = runTest(dispatcher) {
        val snapshot = SnapshotRoutineTemplateRepository()
        snapshot.failReads = true
        val viewModel = viewModel(routineRepository = snapshot)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.templatesLoadFailed)
        assertTrue(viewModel.state.value.templates.isEmpty())

        snapshot.failReads = false
        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.templatesLoadFailed)
    }

    @Test
    fun refreshPicksUpARoutineSavedElsewhere() = runTest(dispatcher) {
        val snapshot = SnapshotRoutineTemplateRepository()
        snapshot.add(template("Existing"))
        val viewModel = viewModel(routineRepository = snapshot)
        advanceUntilIdle()
        assertEquals(listOf("Existing"), viewModel.state.value.templates.map { it.name })

        // A save from another screen lands in storage, but this one-shot flow does not re-emit.
        snapshot.add(template("Generated routine"))
        advanceUntilIdle()
        assertEquals(listOf("Existing"), viewModel.state.value.templates.map { it.name })

        viewModel.refresh()
        advanceUntilIdle()
        assertEquals(
            listOf("Existing", "Generated routine"),
            viewModel.state.value.templates.map { it.name }
        )
    }

    @Test
    fun resumeAndPickerOpeningRefreshExpiredExclusionsWithoutAnEmission() = runTest(dispatcher) {
        var now = 99L
        val model = viewModel(
            exclusionRepository = FakeExerciseExclusionRepository(
                listOf(ExerciseExclusion("bench-press", 100L))
            ),
            timeProvider = TimeProvider { now }
        )
        advanceUntilIdle()
        assertTrue(model.state.value.exercises.first { it.id == "bench-press" }.isExcluded)
        assertTrue("bench-press" in model.state.value.excludedExerciseIds)
        now = 100L
        model.refresh()
        advanceUntilIdle()
        assertFalse(model.state.value.exercises.first { it.id == "bench-press" }.isExcluded)
        assertFalse("bench-press" in model.state.value.excludedExerciseIds)
        now = 99L
        model.onAddExercise(0)
        assertTrue(model.state.value.exercises.first { it.id == "bench-press" }.isExcluded)
        now = 100L
        model.onReplaceExercise(0, 0)
        assertFalse(model.state.value.exercises.first { it.id == "bench-press" }.isExcluded)
    }

    @Test
    fun openingTheProgressionDialogIsEmptyForASlotWithoutAPolicy() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)

        viewModel.onEditProgressionPolicy(0, 0)

        val dialog = assertNotNull(viewModel.state.value.progressionPolicyEditor)
        assertEquals("", dialog.minReps)
        assertEquals("", dialog.maxReps)
        assertEquals("", dialog.incrementKg)
        assertEquals("", dialog.equipmentId)
        assertNull(dialog.error)
    }

    @Test
    fun openingTheProgressionDialogPrefillsAnExistingPolicy() = runTest(dispatcher) {
        routines.seed(templateWithProgressionPolicy())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        viewModel.onEditProgressionPolicy(0, 0)

        val dialog = assertNotNull(viewModel.state.value.progressionPolicyEditor)
        assertEquals("5", dialog.minReps)
        assertEquals("8", dialog.maxReps)
        assertEquals("2.5", dialog.incrementKg)
        assertEquals("barbell", dialog.equipmentId)
    }

    @Test
    fun aStoredFractionalIncrementReopensAndResavesWithoutBeingRounded() = runTest(dispatcher) {
        routines.seed(templateWithFractionalIncrementPolicy())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        viewModel.onEditProgressionPolicy(0, 0)
        assertEquals(
            "1.25",
            assertNotNull(viewModel.state.value.progressionPolicyEditor).incrementKg
        )

        viewModel.onProgressionPolicySave()

        // Reopening and saving without an edit must not rewrite the user's stored step.
        assertEquals(1.25, assertNotNull(editorEntry(viewModel).progressionPolicy).incrementKg)
    }

    @Test
    fun savingAValidProgressionPolicyWritesItAndClosesTheDialog() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)

        viewModel.onEditProgressionPolicy(0, 0)
        viewModel.onProgressionPolicyMinRepsChanged("5")
        viewModel.onProgressionPolicyMaxRepsChanged("8")
        viewModel.onProgressionPolicyIncrementChanged("2.5")
        viewModel.onProgressionPolicyEquipmentIdChanged("barbell")
        viewModel.onProgressionPolicySave()

        assertNull(viewModel.state.value.progressionPolicyEditor)
        val policy = assertNotNull(editorEntry(viewModel).progressionPolicy)
        assertEquals(5, policy.minReps)
        assertEquals(8, policy.maxReps)
        assertEquals(2.5, policy.incrementKg)
        assertEquals("barbell", policy.equipmentId)
    }

    @Test
    fun anInvalidRepRangeKeepsTheProgressionDialogOpenAndWritesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditProgressionPolicy(0, 0)

        viewModel.onProgressionPolicyMinRepsChanged("10")
        viewModel.onProgressionPolicyMaxRepsChanged("5")
        viewModel.onProgressionPolicyIncrementChanged("2.5")
        viewModel.onProgressionPolicySave()

        assertEquals(
            ProgressionPolicyError.REPS_RANGE,
            assertNotNull(viewModel.state.value.progressionPolicyEditor).error
        )
        assertNull(editorEntry(viewModel).progressionPolicy)

        // A non-numeric bound fails the same way rather than writing a partial policy.
        viewModel.onProgressionPolicyMinRepsChanged("abc")
        viewModel.onProgressionPolicySave()

        assertEquals(
            ProgressionPolicyError.REPS_RANGE,
            assertNotNull(viewModel.state.value.progressionPolicyEditor).error
        )
        assertNull(editorEntry(viewModel).progressionPolicy)
    }

    @Test
    fun aNonPositiveIncrementKeepsTheProgressionDialogOpenAndWritesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditProgressionPolicy(0, 0)

        viewModel.onProgressionPolicyMinRepsChanged("5")
        viewModel.onProgressionPolicyMaxRepsChanged("8")
        viewModel.onProgressionPolicyIncrementChanged("0")
        viewModel.onProgressionPolicySave()

        assertEquals(
            ProgressionPolicyError.INCREMENT,
            assertNotNull(viewModel.state.value.progressionPolicyEditor).error
        )
        assertNull(editorEntry(viewModel).progressionPolicy)
    }

    @Test
    fun anInvalidEquipmentIdKeepsTheProgressionDialogOpenAndWritesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditProgressionPolicy(0, 0)

        viewModel.onProgressionPolicyMinRepsChanged("5")
        viewModel.onProgressionPolicyMaxRepsChanged("8")
        viewModel.onProgressionPolicyIncrementChanged("2.5")
        viewModel.onProgressionPolicyEquipmentIdChanged("   ")
        viewModel.onProgressionPolicySave()

        assertEquals(
            ProgressionPolicyError.EQUIPMENT_ID,
            assertNotNull(viewModel.state.value.progressionPolicyEditor).error
        )
        assertNull(editorEntry(viewModel).progressionPolicy)

        viewModel.onProgressionPolicyEquipmentIdChanged("x".repeat(81))
        viewModel.onProgressionPolicySave()

        assertEquals(
            ProgressionPolicyError.EQUIPMENT_ID,
            assertNotNull(viewModel.state.value.progressionPolicyEditor).error
        )
        assertNull(editorEntry(viewModel).progressionPolicy)
    }

    @Test
    fun clearingRemovesTheProgressionPolicyAndClosesTheDialog() = runTest(dispatcher) {
        routines.seed(templateWithProgressionPolicy())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        viewModel.onEditProgressionPolicy(0, 0)
        viewModel.onProgressionPolicyClear()

        assertNull(viewModel.state.value.progressionPolicyEditor)
        assertNull(editorEntry(viewModel).progressionPolicy)
    }

    @Test
    fun dismissingTheProgressionDialogWritesNothing() = runTest(dispatcher) {
        routines.seed(templateWithProgressionPolicy())
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        viewModel.onEditProgressionPolicy(0, 0)
        viewModel.onProgressionPolicyMinRepsChanged("6")
        viewModel.onProgressionPolicyDismissed()

        assertNull(viewModel.state.value.progressionPolicyEditor)
        assertEquals(5, assertNotNull(editorEntry(viewModel).progressionPolicy).minReps)
    }

    @Test
    fun aSavedProgressionPolicyRoundTripsThroughRoutineSave() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)

        viewModel.onEditProgressionPolicy(0, 0)
        viewModel.onProgressionPolicyMinRepsChanged("5")
        viewModel.onProgressionPolicyMaxRepsChanged("8")
        viewModel.onProgressionPolicyIncrementChanged("2.5")
        viewModel.onProgressionPolicyEquipmentIdChanged("barbell")
        viewModel.onProgressionPolicySave()
        viewModel.onSaveEditor()
        advanceUntilIdle()

        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(
            SlotProgressionPolicy(
                minReps = 5,
                maxReps = 8,
                incrementKg = 2.5,
                equipmentId = "barbell"
            ),
            saved.progressionPolicy
        )
    }

    @Test
    fun openingTheSetTargetsDialogIsEmptyForASlotWithoutTargets() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)

        viewModel.onEditSetTargets(0, 0)

        val dialog = assertNotNull(viewModel.state.value.setTargetsEditor)
        assertEquals(SetPrescriptionShape.STRAIGHT, dialog.shape)
        assertEquals("", dialog.sets)
        assertEquals("", dialog.startReps)
        assertEquals("", dialog.endReps)
        assertEquals("", dialog.startLoadKg)
        assertEquals("", dialog.endLoadKg)
        assertEquals("2.5", dialog.roundToKg)
        assertEquals("", dialog.targetRir)
        assertNull(dialog.error)
        assertNull(dialog.preview)
    }

    @Test
    fun savingValidSetTargetsStoresThemAndClosesTheDialog() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsShapeChanged(SetPrescriptionShape.ASCENDING_LOAD)
        viewModel.onSetTargetsSetsChanged("3")
        viewModel.onSetTargetsStartRepsChanged("8")
        viewModel.onSetTargetsEndRepsChanged("6")
        viewModel.onSetTargetsStartLoadChanged("60")
        viewModel.onSetTargetsEndLoadChanged("70")
        viewModel.onSetTargetsRirChanged("2")

        viewModel.onSetTargetsApply()

        assertNull(viewModel.state.value.setTargetsEditor)
        assertEquals(
            BuildSetPrescriptionUseCase()(
                SetPrescriptionRequest(
                    shape = SetPrescriptionShape.ASCENDING_LOAD,
                    sets = 3,
                    startReps = 8,
                    endReps = 6,
                    startLoadKg = 60.0,
                    endLoadKg = 70.0,
                    roundToKg = 2.5,
                    targetRir = 2
                )
            ),
            assertNotNull(editorEntry(viewModel).setTargets)
        )
    }

    @Test
    fun aForceMeasureDropsTheOrderedTargetsAndTheTypedLoadOnSave() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsSetsChanged("3")
        viewModel.onSetTargetsStartRepsChanged("8")
        viewModel.onSetTargetsEndRepsChanged("8")
        viewModel.onSetTargetsStartLoadChanged("60")
        viewModel.onSetTargetsEndLoadChanged("60")
        viewModel.onSetTargetsApply()
        assertNotNull(editorEntry(viewModel).setTargets)

        viewModel.onEntryMetricChanged(0, 0, EntryMetric.FORCE)
        viewModel.onEntryForceChanged(0, 0, "150")
        viewModel.onSaveEditor()
        advanceUntilIdle()

        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(150.0, saved.forceNewtons)
        // Ordered per-set targets describe rep work and a force slot is load-free, so neither is
        // saved against a measure that cannot perform them.
        assertNull(saved.setTargets)
        assertNull(saved.weightKg)
    }

    @Test
    fun theSetTargetsPreviewMatchesTheBuilderForAKnownRequest() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsShapeChanged(SetPrescriptionShape.PYRAMID)
        viewModel.onSetTargetsSetsChanged("5")
        viewModel.onSetTargetsStartRepsChanged("10")
        viewModel.onSetTargetsEndRepsChanged("4")
        viewModel.onSetTargetsStartLoadChanged("50")
        viewModel.onSetTargetsEndLoadChanged("80")
        viewModel.onSetTargetsRoundToChanged("1")

        val preview = assertNotNull(viewModel.state.value.setTargetsEditor?.preview)

        assertEquals(
            BuildSetPrescriptionUseCase()(
                SetPrescriptionRequest(
                    shape = SetPrescriptionShape.PYRAMID,
                    sets = 5,
                    startReps = 10,
                    endReps = 4,
                    startLoadKg = 50.0,
                    endLoadKg = 80.0,
                    roundToKg = 1.0,
                    targetRir = null
                )
            ),
            preview
        )
    }

    @Test
    fun anUnparsableSetCountKeepsTheDialogOpenAndShowsTheSetsError() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        openValidSetTargetsDialog(viewModel)

        viewModel.onSetTargetsSetsChanged("")
        viewModel.onSetTargetsApply()

        assertEquals(
            SetTargetsError.SETS_RANGE,
            assertNotNull(viewModel.state.value.setTargetsEditor).error
        )
        assertNull(editorEntry(viewModel).setTargets)

        viewModel.onSetTargetsSetsChanged("0")
        viewModel.onSetTargetsApply()

        assertEquals(
            SetTargetsError.SETS_RANGE,
            assertNotNull(viewModel.state.value.setTargetsEditor).error
        )
        assertNull(editorEntry(viewModel).setTargets)
    }

    @Test
    fun anOutOfRangeRepCountKeepsTheDialogOpenAndShowsTheRepsError() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        openValidSetTargetsDialog(viewModel)

        viewModel.onSetTargetsStartRepsChanged("abc")
        viewModel.onSetTargetsApply()

        assertEquals(
            SetTargetsError.REPS_RANGE,
            assertNotNull(viewModel.state.value.setTargetsEditor).error
        )
        assertNull(editorEntry(viewModel).setTargets)

        viewModel.onSetTargetsStartRepsChanged("0")
        viewModel.onSetTargetsApply()

        assertEquals(
            SetTargetsError.REPS_RANGE,
            assertNotNull(viewModel.state.value.setTargetsEditor).error
        )
        assertNull(editorEntry(viewModel).setTargets)
    }

    @Test
    fun aNegativeLoadKeepsTheDialogOpenAndShowsTheLoadError() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        openValidSetTargetsDialog(viewModel)

        viewModel.onSetTargetsStartLoadChanged("-5")
        viewModel.onSetTargetsApply()

        assertEquals(
            SetTargetsError.LOAD,
            assertNotNull(viewModel.state.value.setTargetsEditor).error
        )
        assertNull(editorEntry(viewModel).setTargets)
    }

    @Test
    fun aNonPositiveRoundingStepKeepsTheDialogOpenAndShowsTheRoundingError() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        openValidSetTargetsDialog(viewModel)

        viewModel.onSetTargetsRoundToChanged("0")
        viewModel.onSetTargetsApply()

        assertEquals(
            SetTargetsError.ROUNDING,
            assertNotNull(viewModel.state.value.setTargetsEditor).error
        )
        assertNull(editorEntry(viewModel).setTargets)
    }

    @Test
    fun anOutOfRangeRirKeepsTheDialogOpenAndShowsTheRirError() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        openValidSetTargetsDialog(viewModel)

        viewModel.onSetTargetsRirChanged("9")
        viewModel.onSetTargetsApply()

        assertEquals(
            SetTargetsError.RIR_RANGE,
            assertNotNull(viewModel.state.value.setTargetsEditor).error
        )
        assertNull(editorEntry(viewModel).setTargets)
    }

    @Test
    fun clearingRemovesTheSetTargetsAndClosesTheDialog() = runTest(dispatcher) {
        routines.seed(templateWithSetTargets(orderedAscendingSetTargets()))
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsClear()

        assertNull(viewModel.state.value.setTargetsEditor)
        assertNull(editorEntry(viewModel).setTargets)
    }

    @Test
    fun dismissingTheSetTargetsDialogWritesNothing() = runTest(dispatcher) {
        val stored = orderedAscendingSetTargets()
        routines.seed(templateWithSetTargets(stored))
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsSetsChanged("5")
        viewModel.onSetTargetsDismissed()

        assertNull(viewModel.state.value.setTargetsEditor)
        assertEquals(stored, editorEntry(viewModel).setTargets)
    }

    @Test
    fun reopeningASlotSeedsTheDialogFromItsRecipe() = runTest(dispatcher) {
        val stored = orderedAscendingSetTargets()
        assertNotNull(stored.recipe)
        routines.seed(templateWithSetTargets(stored))
        val viewModel = viewModel()
        advanceUntilIdle()
        viewModel.onEditRoutine(viewModel.state.value.templates.single())

        viewModel.onEditSetTargets(0, 0)

        val dialog = assertNotNull(viewModel.state.value.setTargetsEditor)
        assertEquals(SetPrescriptionShape.ASCENDING_LOAD, dialog.shape)
        assertEquals("3", dialog.sets)
        assertEquals("8", dialog.startReps)
        assertEquals("6", dialog.endReps)
        assertEquals("60", dialog.startLoadKg)
        assertEquals("70", dialog.endLoadKg)
        assertEquals("2.5", dialog.roundToKg)
        assertEquals("", dialog.targetRir)
        assertEquals(stored, dialog.storedTargets)
        assertEquals(stored, dialog.preview)
    }

    @Test
    fun reopeningARecipeLessSlotKeepsTheFieldsEmptyAndShowsTheStoredTargets() =
        runTest(dispatcher) {
            val stored = SlotSetTargets.of(
                listOf(SetTarget(reps = 8, weightKg = 60.0, targetRir = 2))
            )
            assertNull(stored.recipe)
            routines.seed(templateWithSetTargets(stored))
            val viewModel = viewModel()
            advanceUntilIdle()
            viewModel.onEditRoutine(viewModel.state.value.templates.single())

            viewModel.onEditSetTargets(0, 0)

            val dialog = assertNotNull(viewModel.state.value.setTargetsEditor)
            assertEquals("", dialog.sets)
            assertEquals("", dialog.startReps)
            assertEquals("", dialog.endReps)
            assertEquals("", dialog.startLoadKg)
            assertEquals("", dialog.endLoadKg)
            assertEquals("", dialog.roundToKg)
            assertEquals("", dialog.targetRir)
            assertNull(dialog.preview)
            assertEquals(stored, dialog.storedTargets)

            // Apply is refused while the recipe fields are empty and writes nothing.
            viewModel.onSetTargetsApply()
            assertEquals(
                SetTargetsError.SETS_RANGE,
                assertNotNull(viewModel.state.value.setTargetsEditor).error
            )
            assertEquals(stored, editorEntry(viewModel).setTargets)

            // Entering valid inputs builds a preview that can then be applied.
            viewModel.onSetTargetsSetsChanged("1")
            viewModel.onSetTargetsStartRepsChanged("8")
            viewModel.onSetTargetsEndRepsChanged("8")
            viewModel.onSetTargetsStartLoadChanged("60")
            viewModel.onSetTargetsEndLoadChanged("60")
            viewModel.onSetTargetsRoundToChanged("2.5")
            assertNotNull(viewModel.state.value.setTargetsEditor?.preview)
        }

    @Test
    fun savedSetTargetsRoundTripThroughRoutineSave() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsSetsChanged("2")
        viewModel.onSetTargetsStartRepsChanged("8")
        viewModel.onSetTargetsEndRepsChanged("8")
        viewModel.onSetTargetsStartLoadChanged("60")
        viewModel.onSetTargetsEndLoadChanged("60")
        viewModel.onSetTargetsApply()
        viewModel.onSaveEditor()
        advanceUntilIdle()

        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(
            BuildSetPrescriptionUseCase()(
                SetPrescriptionRequest(
                    shape = SetPrescriptionShape.STRAIGHT,
                    sets = 2,
                    startReps = 8,
                    endReps = 8,
                    startLoadKg = 60.0,
                    endLoadKg = 60.0
                )
            ),
            saved.setTargets
        )
        // The slot's own set count is one value with the ordered list; the save proved it validates.
        assertEquals(2, saved.sets)
        assertEquals(saved.sets, assertNotNull(saved.setTargets).sets)
    }

    @Test
    fun applyingOrderedTargetsKeepsTheSlotSetCountInSyncAndSaves() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        // The slot opens at three sets; the ordered prescription will have two.
        assertEquals("3", editorEntry(viewModel).sets)

        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsSetsChanged("2")
        viewModel.onSetTargetsStartRepsChanged("8")
        viewModel.onSetTargetsEndRepsChanged("8")
        viewModel.onSetTargetsStartLoadChanged("60")
        viewModel.onSetTargetsEndLoadChanged("60")
        viewModel.onSetTargetsApply()

        // Apply rewrites the slot's own set count to match its ordered list.
        assertEquals("2", editorEntry(viewModel).sets)
        assertEquals(2, assertNotNull(editorEntry(viewModel).setTargets).sets)

        viewModel.onSaveEditor()
        advanceUntilIdle()

        // Saving runs SaveRoutineTemplateUseCase, whose RoutineTemplateValidator rejects a slot whose
        // ordered-list size disagrees with its set count. A persisted entry here is the proof it
        // passed; RoutineTemplateValidator is internal to :core:domain, so this real save path — not a
        // direct call — is what the feature test can exercise.
        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        val targets = assertNotNull(saved.setTargets)
        assertEquals(saved.sets, targets.sets)
        assertEquals(2, saved.sets)
    }

    @Test
    fun theClusterDialogOpensOnlyForRepBasedExternalSlots() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)

        viewModel.onEditCluster(0, 0)
        assertNotNull(viewModel.state.value.clusterEditor)
        viewModel.onClusterDismissed()

        listOf(EntryMetric.DURATION, EntryMetric.DISTANCE, EntryMetric.FORCE).forEach { metric ->
            viewModel.onEntryMetricChanged(0, 0, metric)
            viewModel.onEditCluster(0, 0)
            assertNull(viewModel.state.value.clusterEditor)
        }
    }

    @Test
    fun applyingAValidDropSetStoresItAndKeepsTheSlotPrescription() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEntrySetsChanged(0, 0, "4")
        viewModel.onEntryRepsChanged(0, 0, "6")
        viewModel.onEntryWeightChanged(0, 0, "80")

        viewModel.onEditCluster(0, 0)
        assertEquals(2, assertNotNull(viewModel.state.value.clusterEditor).segments.size)
        setClusterSegment(viewModel, 0, reps = "8", load = "100")
        setClusterSegment(viewModel, 1, reps = "8", load = "80")
        viewModel.onClusterAddSegment()
        setClusterSegment(viewModel, 2, reps = "6", load = "60", rir = "1")
        viewModel.onClusterApply()

        assertNull(viewModel.state.value.clusterEditor)
        val entry = editorEntry(viewModel)
        assertEquals(
            ClusterPrescription(
                kind = ClusterKind.DROP_SET,
                segments = listOf(
                    ClusterSegmentTarget(reps = 8, weightKg = 100.0),
                    ClusterSegmentTarget(reps = 8, weightKg = 80.0),
                    ClusterSegmentTarget(reps = 6, weightKg = 60.0, rir = 1)
                )
            ),
            entry.cluster
        )
        assertEquals("4", entry.sets)
        assertEquals("6", entry.reps)
        assertEquals("80", entry.weight)

        viewModel.onSaveEditor()
        advanceUntilIdle()

        val saved = viewModel.state.value.templates.single().workouts.single().entries.single()
        assertEquals(entry.cluster, saved.cluster)
        assertEquals(4, saved.sets)
        assertEquals(6, saved.reps)
        assertEquals(80.0, saved.weightKg)
    }

    @Test
    fun applyingAValidRestPauseStoresOneRepeatedLoadAndItsRest() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)

        viewModel.onEditCluster(0, 0)
        viewModel.onClusterKindChanged(ClusterKind.REST_PAUSE)
        setClusterSegment(viewModel, 0, reps = "8", load = "60")
        setClusterSegment(viewModel, 1, reps = "8", load = "60")
        viewModel.onClusterRestChanged("20")
        viewModel.onClusterApply()

        val entry = editorEntry(viewModel)
        assertEquals(
            ClusterPrescription(
                kind = ClusterKind.REST_PAUSE,
                segments = listOf(
                    ClusterSegmentTarget(reps = 8, weightKg = 60.0),
                    ClusterSegmentTarget(reps = 8, weightKg = 60.0)
                ),
                restSeconds = 20
            ),
            entry.cluster
        )

        viewModel.onSaveEditor()
        advanceUntilIdle()
        assertEquals(
            entry.cluster,
            viewModel.state.value.templates.single().workouts.single().entries.single().cluster
        )
    }

    @Test
    fun anInvalidClusterKeepsTheDialogOpenAndWritesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)

        viewModel.onEditCluster(0, 0)
        setClusterSegment(viewModel, 0, reps = "8", load = "100")
        setClusterSegment(viewModel, 1, reps = "8", load = "100")
        viewModel.onClusterApply()
        assertEquals(
            ClusterError.DROP_LOAD_NOT_DECREASING,
            assertNotNull(viewModel.state.value.clusterEditor).error
        )
        assertNull(editorEntry(viewModel).cluster)
        viewModel.onClusterDismissed()

        viewModel.onEditCluster(0, 0)
        viewModel.onClusterKindChanged(ClusterKind.REST_PAUSE)
        setClusterSegment(viewModel, 0, reps = "8", load = "60")
        setClusterSegment(viewModel, 1, reps = "8", load = "60")
        viewModel.onClusterApply()
        assertEquals(
            ClusterError.REST_PAUSE_NO_REST,
            assertNotNull(viewModel.state.value.clusterEditor).error
        )
        assertNull(editorEntry(viewModel).cluster)

        viewModel.onClusterRestChanged("20")
        viewModel.onClusterApply()
        assertNull(viewModel.state.value.clusterEditor)
        assertNotNull(editorEntry(viewModel).cluster)
    }

    @Test
    fun aNonPositiveClusterNumberKeepsTheDialogOpenAndWritesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditCluster(0, 0)

        setClusterSegment(viewModel, 0, reps = "0", load = "100")
        setClusterSegment(viewModel, 1, reps = "8", load = "80")
        viewModel.onClusterApply()
        assertEquals(
            ClusterError.REPS_RANGE,
            assertNotNull(viewModel.state.value.clusterEditor).error
        )

        setClusterSegment(viewModel, 0, reps = "8", load = "0")
        viewModel.onClusterApply()
        assertEquals(
            ClusterError.LOAD,
            assertNotNull(viewModel.state.value.clusterEditor).error
        )

        setClusterSegment(viewModel, 0, reps = "8", load = "100", rir = "5")
        viewModel.onClusterApply()
        assertEquals(
            ClusterError.RIR_RANGE,
            assertNotNull(viewModel.state.value.clusterEditor).error
        )
        assertNull(editorEntry(viewModel).cluster)
    }

    @Test
    fun clearingRemovesTheClusterAndKeepsTheSlotPrescription() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditCluster(0, 0)
        setClusterSegment(viewModel, 0, reps = "8", load = "100")
        setClusterSegment(viewModel, 1, reps = "8", load = "80")
        viewModel.onClusterApply()
        assertNotNull(editorEntry(viewModel).cluster)

        viewModel.onEditCluster(0, 0)
        viewModel.onClusterClear()

        assertNull(viewModel.state.value.clusterEditor)
        assertNull(editorEntry(viewModel).cluster)
        assertEquals("3", editorEntry(viewModel).sets)
        assertEquals("8", editorEntry(viewModel).reps)

        viewModel.onSaveEditor()
        advanceUntilIdle()
        assertNull(
            viewModel.state.value.templates.single().workouts.single().entries.single().cluster
        )
    }

    @Test
    fun theClusterSegmentListStaysWithinTwoToEight() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditCluster(0, 0)

        repeat(3) { viewModel.onClusterRemoveSegment() }
        assertEquals(2, assertNotNull(viewModel.state.value.clusterEditor).segments.size)

        repeat(10) { viewModel.onClusterAddSegment() }
        assertEquals(8, assertNotNull(viewModel.state.value.clusterEditor).segments.size)
    }

    @Test
    fun dismissingTheClusterDialogWritesNothing() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditCluster(0, 0)
        setClusterSegment(viewModel, 0, reps = "8", load = "100")
        setClusterSegment(viewModel, 1, reps = "8", load = "80")

        viewModel.onClusterDismissed()

        assertNull(viewModel.state.value.clusterEditor)
        assertNull(editorEntry(viewModel).cluster)
    }

    @Test
    fun reopeningASlotSeedsTheClusterDialogFromItsStoredValue() = runTest(dispatcher) {
        val viewModel = viewModel()
        advanceUntilIdle()
        openNewRoutineWithBenchSlot(viewModel)
        viewModel.onEditCluster(0, 0)
        setClusterSegment(viewModel, 0, reps = "8", load = "100")
        setClusterSegment(viewModel, 1, reps = "8", load = "80")
        viewModel.onClusterApply()

        viewModel.onEditCluster(0, 0)
        val dialog = assertNotNull(viewModel.state.value.clusterEditor)
        assertEquals(ClusterKind.DROP_SET, dialog.kind)
        assertEquals(listOf("8", "8"), dialog.segments.map { it.reps })
        assertEquals(listOf("100", "80"), dialog.segments.map { it.loadKg })
        assertEquals(listOf("", ""), dialog.segments.map { it.rir })
        assertEquals("", dialog.restSeconds)
    }

    private fun setClusterSegment(
        viewModel: RoutinesViewModel,
        index: Int,
        reps: String,
        load: String,
        rir: String = ""
    ) {
        viewModel.onClusterSegmentRepsChanged(index, reps)
        viewModel.onClusterSegmentLoadChanged(index, load)
        viewModel.onClusterSegmentRirChanged(index, rir)
    }

    private fun openValidSetTargetsDialog(viewModel: RoutinesViewModel) {
        viewModel.onEditSetTargets(0, 0)
        viewModel.onSetTargetsSetsChanged("3")
        viewModel.onSetTargetsStartRepsChanged("8")
        viewModel.onSetTargetsEndRepsChanged("6")
        viewModel.onSetTargetsStartLoadChanged("60")
        viewModel.onSetTargetsEndLoadChanged("70")
    }

    private fun orderedAscendingSetTargets(): SlotSetTargets = BuildSetPrescriptionUseCase()(
        SetPrescriptionRequest(
            shape = SetPrescriptionShape.ASCENDING_LOAD,
            sets = 3,
            startReps = 8,
            endReps = 6,
            startLoadKg = 60.0,
            endLoadKg = 70.0
        )
    )

    private fun templateWithSetTargets(targets: SlotSetTargets) = RoutineTemplate(
        name = "Upper",
        revision = 1,
        workouts = listOf(
            RoutineWorkout(
                name = "Day 1",
                entries = listOf(
                    RoutineEntry(
                        exerciseId = "bench-press",
                        sets = targets.sets,
                        reps = targets.targets.first().reps,
                        setTargets = targets
                    )
                )
            )
        )
    )

    private fun openNewRoutineWithBenchSlot(viewModel: RoutinesViewModel) {
        viewModel.onNewRoutine()
        viewModel.onEditorNameChanged("Upper")
        viewModel.onAddWorkout()
        viewModel.onWorkoutNameChanged(0, "Day 1")
        viewModel.onAddExercise(0)
        viewModel.onPickerQueryChanged("bench")
        viewModel.onPickerExerciseSelected("bench-press", "Barbell Bench Press")
    }

    private fun editorEntry(viewModel: RoutinesViewModel): EditorEntry = requireNotNull(
        viewModel.state.value.editor
    ).workouts.single().entries.single()

    private fun templateWithProgressionPolicy() = RoutineTemplate(
        name = "Upper",
        revision = 1,
        workouts = listOf(
            RoutineWorkout(
                name = "Day 1",
                entries = listOf(
                    RoutineEntry(
                        exerciseId = "bench-press",
                        sets = 3,
                        reps = 8,
                        progressionPolicy = SlotProgressionPolicy(
                            minReps = 5,
                            maxReps = 8,
                            incrementKg = 2.5,
                            equipmentId = "barbell"
                        )
                    )
                )
            )
        )
    )

    private fun templateWithFractionalIncrementPolicy() = RoutineTemplate(
        name = "Fractional",
        revision = 1,
        workouts = listOf(
            RoutineWorkout(
                name = "Day 1",
                entries = listOf(
                    RoutineEntry(
                        exerciseId = "bench-press",
                        sets = 3,
                        reps = 5,
                        progressionPolicy = SlotProgressionPolicy(
                            minReps = 5,
                            maxReps = 8,
                            incrementKg = 1.25
                        )
                    )
                )
            )
        )
    )

    private fun viewModel(
        weightUnitRepository: FakeWeightUnitRepository = FakeWeightUnitRepository(),
        routineRepository: RoutineTemplateRepository = routines,
        exclusionRepository: ExerciseExclusionRepository = FakeExerciseExclusionRepository(),
        preferredWeekdaysRepository: PreferredWeekdaysRepository =
            FakePreferredWeekdaysRepository(),
        timeProvider: TimeProvider = this.timeProvider,
        distanceUnitRepository: DistanceUnitRepository? = null,
        numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
        numberFormatProvider: () -> PresentationNumberFormat = { numberFormat }
    ): RoutinesViewModel {
        val preview = PreviewWorkoutScheduleUseCase()
        val createActivation = CreateTrainingActivationUseCase(schedule, preview, timeProvider)
        val routineActions = RoutineTemplateActions(
            observeTemplates = ObserveRoutineTemplatesUseCase(routineRepository),
            saveTemplate = SaveRoutineTemplateUseCase(routineRepository, timeProvider),
            duplicateTemplate = DuplicateRoutineTemplateUseCase(
                routineRepository,
                SaveRoutineTemplateUseCase(routineRepository, timeProvider)
            ),
            archiveTemplate = ArchiveRoutineTemplateUseCase(routineRepository, timeProvider),
            deleteTemplate = DeleteRoutineTemplateUseCase(routineRepository)
        )
        val scheduleActions = WorkoutScheduleActions(
            repository = schedule,
            previewSchedule = preview,
            activateRoutine = ActivateRoutineUseCase(catalog, createActivation),
            repeatBlock = RepeatTrainingBlockUseCase(schedule, createActivation),
            cancelActivation = CancelTrainingActivationUseCase(schedule, timeProvider),
            finishTrainingBlock = FinishTrainingBlockUseCase(schedule, timeProvider),
            moveOccurrence = MoveWorkoutOccurrenceUseCase(schedule, preview),
            switchScheduleMode = SwitchScheduleModeUseCase(schedule, preview),
            selectOccurrence = SelectWorkoutOccurrenceUseCase(schedule),
            startOccurrence = StartWorkoutOccurrenceUseCase(schedule, timeProvider),
            editOccurrence = EditUnstartedOccurrenceUseCase(schedule, logs, catalog)
        )
        return RoutinesViewModel(
            routineActions = routineActions,
            scheduleActions = scheduleActions,
            exerciseCatalog = catalog,
            timeProvider = timeProvider,
            weightUnitRepository = weightUnitRepository,
            exclusionRepository = exclusionRepository,
            preferredWeekdaysRepository = preferredWeekdaysRepository,
            distanceUnitRepository = distanceUnitRepository,
            numberFormatProvider = numberFormatProvider
        )
    }

    private fun template(name: String) = RoutineTemplate(
        name = name,
        revision = 1,
        workouts = listOf(
            RoutineWorkout(
                name = "Day 1",
                entries = listOf(RoutineEntry(exerciseId = "bench-press", sets = 3, reps = 8))
            )
        )
    )

    private fun twoWorkoutTemplate() = RoutineTemplate(
        name = "Upper/Lower",
        workouts = listOf(
            RoutineWorkout(
                name = "Upper",
                entries = listOf(RoutineEntry(exerciseId = "bench-press", sets = 3, reps = 8))
            ),
            RoutineWorkout(
                name = "Lower",
                entries = listOf(RoutineEntry(exerciseId = "barbell-squat", sets = 3, reps = 5))
            )
        )
    )
}

private class FakeExerciseExclusionRepository(
    private val exclusions: List<ExerciseExclusion> = emptyList()
) : ExerciseExclusionRepository {
    override fun observe(): Flow<List<ExerciseExclusion>> = flowOf(exclusions)

    override suspend fun exclusion(exerciseId: String): ExerciseExclusion? = null

    override suspend fun set(exclusion: ExerciseExclusion) = Unit

    override suspend fun clear(exerciseId: String) = Unit
}

private class FakeCatalog : ExerciseCatalog {
    override suspend fun all(): List<Exercise> = listOf(
        Exercise(
            id = "bench-press",
            name = "Barbell Bench Press",
            requiredEquipment = setOf(EquipmentTag("barbell")),
            primaryMuscles = emptySet(),
            involvements = mapOf(MuscleGroup.CHEST_UPPER to 0.6)
        ),
        Exercise(
            id = "barbell-squat",
            name = "Barbell Squat",
            requiredEquipment = setOf(EquipmentTag("barbell")),
            primaryMuscles = emptySet(),
            involvements = mapOf(MuscleGroup.QUADS to 0.7)
        )
    )
}

private class FakeWeightUnitRepository : WeightUnitRepository {
    private val unit = MutableStateFlow(WeightUnit.KG)

    override suspend fun selectedUnit(): WeightUnit = unit.value

    override fun unitFlow(): Flow<WeightUnit> = unit

    override suspend fun setUnit(unit: WeightUnit) {
        this.unit.value = unit
    }
}

private class FakeDistanceUnitRepository(private val unit: DistanceUnit = DistanceUnit.METERS) :
    DistanceUnitRepository {
    override suspend fun selectedUnit(): DistanceUnit = unit

    override fun unitFlow(): Flow<DistanceUnit> = flowOf(unit)

    override suspend fun setUnit(unit: DistanceUnit) = Unit
}

/**
 * A preferred-weekdays store. [gated] makes each [observe] wait for a gate the test completes, so a
 * slow read can be resolved in a chosen order; each call snapshots the value present when it was made,
 * like the one-shot read it stands in for. [failure] makes [observe] throw.
 */
private class FakePreferredWeekdaysRepository(
    initial: Set<DayOfWeek>? = null,
    private val gated: Boolean = false,
    private val failure: Exception? = null
) : PreferredWeekdaysRepository {
    private val weekdays = MutableStateFlow(initial)

    /** One gate per gated [observe] call, in call order. */
    val gates = mutableListOf<CompletableDeferred<Unit>>()

    override suspend fun current(): Set<DayOfWeek>? = weekdays.value

    override fun observe(): Flow<Set<DayOfWeek>?> {
        val snapshot = weekdays.value
        failure?.let { error -> return flow { throw error } }
        if (!gated) return weekdays
        val gate = CompletableDeferred<Unit>()
        gates += gate
        return flow {
            gate.await()
            emit(snapshot)
        }
    }

    override suspend fun set(weekdays: Set<DayOfWeek>?) {
        this.weekdays.value = weekdays
    }
}

private class FakeRoutineTemplateRepository : RoutineTemplateRepository {
    private val templates = MutableStateFlow<List<RoutineTemplate>>(emptyList())
    var referencedTemplates: Set<Long> = emptySet()
    var saveCalls = 0
    var saveGate: CompletableDeferred<Unit>? = null
    private var nextTemplateId = 1L
    private var nextWorkoutId = 1L
    private var nextEntryId = 1L

    fun seed(template: RoutineTemplate): Long {
        val id = nextTemplateId++
        val stored = assign(template.copy(id = id))
        templates.value = templates.value + stored
        return id
    }

    override fun observeAll(): Flow<List<RoutineTemplate>> = templates.map { it }

    override suspend fun get(id: Long): RoutineTemplate? = templates.value.firstOrNull {
        it.id == id
    }

    override suspend fun save(template: RoutineTemplate): Long {
        saveCalls++
        saveGate?.let { gate ->
            saveGate = null
            gate.await()
        }
        val id = if (template.id == 0L) nextTemplateId++ else template.id
        val stored = assign(template.copy(id = id))
        templates.value = templates.value.filterNot { it.id == id } + stored
        return id
    }

    override suspend fun setArchived(id: Long, archivedAtMillis: Long?) {
        templates.value = templates.value.map {
            if (it.id == id) it.copy(archivedAtMillis = archivedAtMillis) else it
        }
    }

    override suspend fun isReferencedByActivation(id: Long): Boolean = id in referencedTemplates

    override suspend fun delete(id: Long) {
        templates.value = templates.value.filterNot { it.id == id }
    }

    private fun assign(template: RoutineTemplate): RoutineTemplate = template.copy(
        workouts = template.workouts.map { workout ->
            workout.copy(
                id = if (workout.id == 0L) nextWorkoutId++ else workout.id,
                entries = workout.entries.map { entry ->
                    entry.copy(id = if (entry.id == 0L) nextEntryId++ else entry.id)
                }
            )
        }
    )
}

/** A repository whose observe flow is a one-shot snapshot, modelling a flow that already passed an
 *  emission; [RoutinesViewModel.refresh] must re-read to see a later write. */
private class SnapshotRoutineTemplateRepository : RoutineTemplateRepository {
    private val stored = mutableListOf<RoutineTemplate>()
    private var nextId = 1L

    /** When true, the next read fails; the stored list is untouched. */
    var failReads = false

    fun add(template: RoutineTemplate): Long {
        val id = nextId++
        stored += template.copy(id = id)
        return id
    }

    override fun observeAll(): Flow<List<RoutineTemplate>> = flow {
        if (failReads) throw IllegalStateException("template read failed")
        emit(stored.toList())
    }

    override suspend fun get(id: Long): RoutineTemplate? = stored.firstOrNull { it.id == id }

    override suspend fun save(template: RoutineTemplate): Long = add(template)

    override suspend fun setArchived(id: Long, archivedAtMillis: Long?) = Unit

    override suspend fun isReferencedByActivation(id: Long): Boolean = false

    override suspend fun delete(id: Long) {
        stored.removeAll { it.id == id }
    }
}

private class FakeWorkoutScheduleRepository : WorkoutScheduleRepository {
    private val activationState = MutableStateFlow<List<TrainingActivation>>(emptyList())
    private val occurrenceState = MutableStateFlow<List<WorkoutOccurrence>>(emptyList())
    private val state = MutableStateFlow(WorkoutScheduleState())

    /** When true, schedule reads throw; nothing is written or cleared. */
    var failOccurrences = false

    /** When true, the activation read throws; the last published block is retained. */
    var failActivation = false
    var acceptCalls = 0
    var acceptGate: CompletableDeferred<Unit>? = null
    private var nextActivationId = 1L
    private var nextWorkoutId = 1L
    private var nextActivationEntryId = 1L
    private var nextOccurrenceId = 1L
    private var nextOccurrenceEntryId = 1L

    override fun observeScheduleState(): Flow<WorkoutScheduleState> = state.map { it }

    override fun observeActiveActivation(): Flow<TrainingActivation?> = flow {
        if (failActivation) throw IllegalStateException("activation read failed")
        activationState.collect { list ->
            emit(list.lastOrNull { it.status == ActivationStatus.ACTIVE })
        }
    }

    override fun observeOccurrences(activationId: Long): Flow<List<WorkoutOccurrence>> = flow {
        if (failOccurrences) throw IllegalStateException("occurrence read failed")
        occurrenceState.collect { list ->
            emit(
                list.filter { it.activationId == activationId }.sortedBy { it.queuePosition }
            )
        }
    }

    override suspend fun scheduleState(): WorkoutScheduleState = state.value

    override suspend fun setScheduleState(state: WorkoutScheduleState) {
        this.state.value = state
    }

    override suspend fun activeActivation(): TrainingActivation? =
        activationState.value.lastOrNull { it.status == ActivationStatus.ACTIVE }

    override suspend fun getActivation(id: Long): TrainingActivation? =
        activationState.value.firstOrNull { it.id == id }

    override suspend fun occurrences(activationId: Long): List<WorkoutOccurrence> =
        occurrenceState.value.filter {
            it.activationId == activationId
        }.sortedBy { it.queuePosition }

    override suspend fun getOccurrence(id: Long): WorkoutOccurrence? =
        occurrenceState.value.firstOrNull { it.id == id }

    override suspend fun acceptAndActivate(
        acceptedPlan: AcceptedPlan?,
        activation: TrainingActivation,
        scheduledEpochDays: List<Long?>,
        replaceActive: Boolean
    ): Long {
        acceptCalls++
        acceptGate?.let { gate ->
            acceptGate = null
            gate.await()
        }
        val active = activationState.value.lastOrNull { it.status == ActivationStatus.ACTIVE }
        if (active != null) {
            if (!replaceActive) throw ScheduleException("A training block is already active")
            activationState.value = activationState.value.map {
                if (it.id == active.id) {
                    it.copy(
                        status = ActivationStatus.CANCELLED,
                        endedAtMillis = activation.createdAtMillis,
                        revision = it.revision + 1
                    )
                } else {
                    it
                }
            }
        }
        val id = nextActivationId++
        val stored = activation.copy(
            id = id,
            workouts = activation.workouts.map { workout ->
                workout.copy(
                    id = nextWorkoutId++,
                    entries = workout.entries.map { it.copy(id = nextActivationEntryId++) }
                )
            }
        )
        activationState.value = activationState.value + stored
        val created = stored.workouts.mapIndexed { index, workout ->
            WorkoutOccurrence(
                id = nextOccurrenceId++,
                activationId = id,
                activationWorkoutId = workout.id,
                queuePosition = index,
                scheduledEpochDay = scheduledEpochDays.getOrNull(index),
                status = OccurrenceStatus.PENDING,
                revision = 1,
                entries = workout.entries.mapIndexed { entryIndex, entry ->
                    OccurrenceEntry(
                        id = nextOccurrenceEntryId++,
                        sourceActivationEntryId = entry.id,
                        position = entryIndex,
                        exerciseId = entry.exerciseId,
                        exerciseName = entry.exerciseName,
                        movementPattern = entry.movementPattern,
                        requiredEquipment = entry.requiredEquipment,
                        involvements = entry.involvements,
                        isUnilateral = entry.isUnilateral,
                        sets = entry.sets,
                        reps = entry.reps,
                        weightKg = entry.weightKg
                    )
                }
            )
        }
        occurrenceState.value = occurrenceState.value + created
        state.value = WorkoutScheduleState(
            activeActivationId = id,
            selectedOccurrenceId = created.firstOrNull()?.id,
            legacyFallbackEnabled = false
        )
        return id
    }

    override suspend fun resolveOccurrence(
        occurrenceId: Long,
        expectedRevision: Int,
        status: OccurrenceStatus,
        resolvedAtMillis: Long,
        entries: List<OccurrenceEntry>
    ): WorkoutScheduleState {
        val occurrence = occurrenceState.value.firstOrNull { it.id == occurrenceId }
            ?: throw ScheduleException("That workout no longer exists")
        if (state.value.activeActivationId != occurrence.activationId) {
            throw ScheduleException("That workout is not in the active block")
        }
        if (occurrence.revision != expectedRevision) {
            throw ScheduleException("That workout changed; refresh and try again")
        }
        occurrenceState.value = occurrenceState.value.map {
            if (it.id != occurrenceId) {
                it
            } else {
                it.copy(
                    entries = entries.map { entry ->
                        entry.copy(id = if (entry.id == 0L) nextOccurrenceEntryId++ else entry.id)
                    },
                    status = status,
                    startedAtMillis = it.startedAtMillis ?: resolvedAtMillis,
                    resolvedAtMillis = resolvedAtMillis,
                    revision = it.revision + 1
                )
            }
        }
        val next = occurrenceState.value
            .filter { it.activationId == occurrence.activationId && !it.isResolved }
            .minByOrNull { it.queuePosition }
        val updated = state.value.copy(selectedOccurrenceId = next?.id)
        state.value = updated
        return updated
    }

    override suspend fun updateActivationHeader(activation: TrainingActivation) {
        activationState.value =
            activationState.value.map { if (it.id == activation.id) activation else it }
    }

    override suspend fun updateOccurrence(occurrence: WorkoutOccurrence) {
        occurrenceState.value = occurrenceState.value.map {
            if (it.id != occurrence.id) {
                it
            } else {
                it.copy(
                    queuePosition = occurrence.queuePosition,
                    scheduledEpochDay = occurrence.scheduledEpochDay,
                    notBeforeEpochDay = occurrence.notBeforeEpochDay,
                    startedAtMillis = occurrence.startedAtMillis,
                    resolvedAtMillis = occurrence.resolvedAtMillis,
                    status = occurrence.status,
                    revision = occurrence.revision
                )
            }
        }
    }

    override suspend fun replaceOccurrenceEntries(
        occurrenceId: Long,
        entries: List<OccurrenceEntry>
    ) {
        occurrenceState.value = occurrenceState.value.map { occurrence ->
            if (occurrence.id != occurrenceId) {
                occurrence
            } else {
                occurrence.copy(
                    entries = entries.map {
                        it.copy(
                            id = if (it.id ==
                                0L
                            ) {
                                nextOccurrenceEntryId++
                            } else {
                                it.id
                            }
                        )
                    }
                )
            }
        }
    }

    override suspend fun deleteOccurrencesForActivation(activationId: Long) {
        occurrenceState.value = occurrenceState.value.filterNot { it.activationId == activationId }
    }

    override suspend fun isTemplateReferenced(templateId: Long): Boolean =
        activationState.value.any { it.templateId == templateId }
}

private class FakeWorkoutLogRepository : WorkoutLogRepository {
    override suspend fun add(set: WorkoutSet) = Unit

    override suspend fun addCluster(set: WorkoutSet, cluster: WorkoutCluster) = Unit

    override suspend fun appendClusterSegments(
        setId: Long,
        segments: List<PerformedClusterSegment>
    ) = Unit

    override suspend fun assignSession(setId: Long, sessionId: String) = Unit

    override suspend fun delete(id: Long) = Unit

    override suspend fun updateSetPerformedAt(setId: Long, performedAtMillis: Long) = Unit

    override suspend fun all(): List<WorkoutSet> = emptyList()

    override suspend fun lastSetBySession(sessionId: String): WorkoutSet? = null

    override suspend fun setsForOccurrence(occurrenceId: Long): List<WorkoutSet> = emptyList()

    override fun setsFlow(): Flow<List<WorkoutSet>> = flowOf(emptyList())

    override suspend fun loggedSets(): List<LoggedSet> = emptyList()

    override fun loggedSetsFlow(): Flow<List<LoggedSet>> = flowOf(emptyList())

    override suspend fun clear() = Unit
}
