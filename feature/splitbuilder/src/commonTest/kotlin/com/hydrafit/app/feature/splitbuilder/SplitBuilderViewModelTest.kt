package com.hydrafit.app.feature.splitbuilder

import com.hydrafit.app.core.domain.engine.AcceptWeeklyPlanUseCase
import com.hydrafit.app.core.domain.engine.AcceptedDay
import com.hydrafit.app.core.domain.engine.AcceptedExercise
import com.hydrafit.app.core.domain.engine.AcceptedPlan
import com.hydrafit.app.core.domain.engine.AiLoadExplanation
import com.hydrafit.app.core.domain.engine.ArmMuscleCoverage
import com.hydrafit.app.core.domain.engine.AutomaticSetPrescription
import com.hydrafit.app.core.domain.engine.BuildPlannerLoadInputsUseCase
import com.hydrafit.app.core.domain.engine.BuildRecentWeightsUseCase
import com.hydrafit.app.core.domain.engine.DeterministicWorkoutPlannerEngine
import com.hydrafit.app.core.domain.engine.ExerciseCatalog
import com.hydrafit.app.core.domain.engine.ExerciseTargetExplanation
import com.hydrafit.app.core.domain.engine.GenerateWeeklySplitUseCase
import com.hydrafit.app.core.domain.engine.LoadConversionExplanation
import com.hydrafit.app.core.domain.engine.LoadUnavailableReason
import com.hydrafit.app.core.domain.engine.ObserveWorkoutPlanInputsUseCase
import com.hydrafit.app.core.domain.engine.PeriodizationConfig
import com.hydrafit.app.core.domain.engine.PlanAttribution
import com.hydrafit.app.core.domain.engine.PlanBuilderActions
import com.hydrafit.app.core.domain.engine.PlanFailureReason
import com.hydrafit.app.core.domain.engine.PlanGenerationException
import com.hydrafit.app.core.domain.engine.PlanHistoryRepository
import com.hydrafit.app.core.domain.engine.PlanRequest
import com.hydrafit.app.core.domain.engine.PlannerEngineId
import com.hydrafit.app.core.domain.engine.ProgressWeightsUseCase
import com.hydrafit.app.core.domain.engine.ReplacementRelation
import com.hydrafit.app.core.domain.engine.SessionLength
import com.hydrafit.app.core.domain.engine.SetAcceptedExerciseMeasureUseCase
import com.hydrafit.app.core.domain.engine.SetPrescriptionShape
import com.hydrafit.app.core.domain.engine.SetTarget
import com.hydrafit.app.core.domain.engine.SlotProgressionPolicy
import com.hydrafit.app.core.domain.engine.SlotSetTargets
import com.hydrafit.app.core.domain.engine.SplitFocus
import com.hydrafit.app.core.domain.engine.SubstituteExerciseUseCase
import com.hydrafit.app.core.domain.engine.SuggestedWeightConfig
import com.hydrafit.app.core.domain.engine.TrainingGoal
import com.hydrafit.app.core.domain.engine.WeeklyPlan
import com.hydrafit.app.core.domain.engine.WorkoutPlanSources
import com.hydrafit.app.core.domain.engine.WorkoutPlanSourcesRepository
import com.hydrafit.app.core.domain.engine.WorkoutPlannerEngine
import com.hydrafit.app.core.domain.engine.WorkoutPlannerEngineProvider
import com.hydrafit.app.core.domain.engine.toWeeklyPlan
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.ExerciseExclusion
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.equipment.ExercisePreference
import com.hydrafit.app.core.domain.equipment.LoadingDumbbell
import com.hydrafit.app.core.domain.equipment.LoadingInventory
import com.hydrafit.app.core.domain.equipment.MovementPattern
import com.hydrafit.app.core.domain.fatigue.CalculateMuscleFatigueUseCase
import com.hydrafit.app.core.domain.fatigue.LoggedSet
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.fatigue.MuscleInvolvement
import com.hydrafit.app.core.domain.fatigue.MuscleTarget
import com.hydrafit.app.core.domain.routine.ConvertPlanToTemplateUseCase
import com.hydrafit.app.core.domain.routine.RoutineTemplate
import com.hydrafit.app.core.domain.routine.RoutineTemplateRepository
import com.hydrafit.app.core.domain.routine.SaveRoutineTemplateUseCase
import com.hydrafit.app.core.domain.schedule.ActivateRoutineUseCase
import com.hydrafit.app.core.domain.schedule.ActivationEntry
import com.hydrafit.app.core.domain.schedule.ApplyPlanEditToActiveBlockUseCase
import com.hydrafit.app.core.domain.schedule.CreateTrainingActivationUseCase
import com.hydrafit.app.core.domain.schedule.OccurrenceEntry
import com.hydrafit.app.core.domain.schedule.PlanSlotBlockRepository
import com.hydrafit.app.core.domain.schedule.PreviewWorkoutScheduleUseCase
import com.hydrafit.app.core.domain.schedule.TrainingActivation
import com.hydrafit.app.core.domain.schedule.WorkoutOccurrence
import com.hydrafit.app.core.domain.schedule.WorkoutScheduleRepository
import com.hydrafit.app.core.domain.schedule.WorkoutScheduleState
import com.hydrafit.app.core.domain.time.TimeProvider
import com.hydrafit.app.core.domain.unit.DistanceUnit
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.domain.workout.PerformedClusterSegment
import com.hydrafit.app.core.domain.workout.WorkoutCluster
import com.hydrafit.app.core.domain.workout.WorkoutLogRepository
import com.hydrafit.app.core.domain.workout.WorkoutSet
import com.hydrafit.app.core.userdata.equipment.EquipmentSelectionRepository
import com.hydrafit.app.core.userdata.presentation.PresentationNumberFormat
import com.hydrafit.app.core.userdata.settings.DistanceUnitRepository
import com.hydrafit.app.core.userdata.settings.EnginePreferenceRepository
import com.hydrafit.app.core.userdata.settings.PlanParameterPreferenceRepository
import com.hydrafit.app.core.userdata.settings.PlanParameterPreferences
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
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class SplitBuilderViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun buildsPlanOnlyFromSelectedEquipment() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        val plan = viewModel.state.value.plan
        assertEquals(4, plan?.days?.size)
        val ids = plan!!.days.flatMap { day -> day.exercises.map { it.exerciseId } }.toSet()
        assertEquals(setOf("goblet-squat", "dumbbell-press", "dumbbell-row"), ids)
        assertEquals("Goblet Squat", viewModel.state.value.exerciseNames["goblet-squat"])
    }

    @Test
    fun disclosesWhetherNumericLoadsUseSavedInventoryOrTheStandardEstimate() = runTest(dispatcher) {
        val inventory = LoadingInventory(
            dumbbells = listOf(
                LoadingDumbbell(id = "db", name = "Dumbbells", fixedTicks = listOf(25_000))
            )
        )
        val weightedPlan = acceptedPlan().let { plan ->
            plan.copy(
                days = plan.days.map { day ->
                    day.copy(
                        exercises = day.exercises.map { it.copy(suggestedWeightKg = 25.0) }
                    )
                }
            )
        }
        val engine = object : WorkoutPlannerEngine {
            override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC

            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan =
                weightedPlan.toWeeklyPlan()
        }
        fun viewModelWith(inventory: LoadingInventory?): SplitBuilderViewModel {
            val source = MutableStateFlow(
                WorkoutPlanSources(
                    availableEquipment = setOf(EquipmentTag.DUMBBELL),
                    selectedEngine = PlannerEngineId.DETERMINISTIC,
                    daysPerWeek = 4,
                    loggedSets = emptyList(),
                    loadingInventory = inventory
                )
            )
            return viewModel(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                engine = engine,
                sourcesRepository = object : WorkoutPlanSourcesRepository {
                    override fun observe() = source
                }
            )
        }

        val rounded = viewModelWith(inventory)
        advanceUntilIdle()
        assertEquals(
            LoadInventoryDisclosure.INVENTORY_ROUNDED,
            rounded.state.value.loadInventoryDisclosure
        )

        val estimated = viewModelWith(inventory = null)
        advanceUntilIdle()
        assertEquals(
            LoadInventoryDisclosure.ESTIMATE_WITHOUT_INVENTORY,
            estimated.state.value.loadInventoryDisclosure
        )
    }

    @Test
    fun disclosesUnreachableInventoryAndInsufficientHistorySeparately() = runTest(dispatcher) {
        val inventory = LoadingInventory(
            dumbbells = listOf(
                LoadingDumbbell(id = "db", name = "Dumbbells", fixedTicks = listOf(25_000))
            )
        )
        fun viewModelFor(explanation: ExerciseTargetExplanation): SplitBuilderViewModel {
            val plan = acceptedPlan().toWeeklyPlan().let { base ->
                base.copy(
                    days = base.days.map { day ->
                        day.copy(
                            exercises = day.exercises.map {
                                it.copy(suggestedWeightKg = null, explanation = explanation)
                            }
                        )
                    }
                )
            }
            val engine = object : WorkoutPlannerEngine {
                override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC

                override suspend fun generatePlan(request: PlanRequest): WeeklyPlan = plan
            }
            val source = MutableStateFlow(
                WorkoutPlanSources(
                    availableEquipment = setOf(EquipmentTag.DUMBBELL),
                    selectedEngine = PlannerEngineId.DETERMINISTIC,
                    daysPerWeek = 4,
                    loggedSets = emptyList(),
                    loadingInventory = inventory
                )
            )
            return viewModel(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                engine = engine,
                sourcesRepository = object : WorkoutPlanSourcesRepository {
                    override fun observe() = source
                }
            )
        }

        val unreachable = viewModelFor(
            ExerciseTargetExplanation(
                conversion = LoadConversionExplanation(
                    reps = 6,
                    intensityFraction = 0.7,
                    uncappedWorkingKg = 27.5
                )
            )
        )
        advanceUntilIdle()
        assertEquals(
            LoadInventoryDisclosure.NO_REACHABLE_LOAD,
            unreachable.state.value.loadInventoryDisclosure
        )

        val noHistory = viewModelFor(
            ExerciseTargetExplanation(
                unavailableReason = LoadUnavailableReason.INSUFFICIENT_RECENT_EVIDENCE
            )
        )
        advanceUntilIdle()
        assertEquals(
            LoadInventoryDisclosure.INSUFFICIENT_RECENT_EVIDENCE,
            noHistory.state.value.loadInventoryDisclosure
        )
    }

    @Test
    fun orderedNumbersAndAnAcceptedAiNoMatchAreClassifiedByTheirActualCause() =
        runTest(dispatcher) {
            val inventory = LoadingInventory(
                dumbbells = listOf(
                    LoadingDumbbell(id = "db", name = "Dumbbells", fixedTicks = listOf(25_000))
                )
            )
            fun viewModelFor(
                setTargets: SlotSetTargets?,
                explanation: ExerciseTargetExplanation
            ): SplitBuilderViewModel {
                val plan = acceptedPlan().toWeeklyPlan().let { base ->
                    base.copy(
                        days = base.days.map { day ->
                            day.copy(
                                exercises = day.exercises.map {
                                    it.copy(
                                        suggestedWeightKg = null,
                                        setTargets = setTargets,
                                        explanation = explanation
                                    )
                                }
                            )
                        }
                    )
                }
                val engine = object : WorkoutPlannerEngine {
                    override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC

                    override suspend fun generatePlan(request: PlanRequest): WeeklyPlan = plan
                }
                val source = MutableStateFlow(
                    WorkoutPlanSources(
                        availableEquipment = setOf(EquipmentTag.DUMBBELL),
                        selectedEngine = PlannerEngineId.DETERMINISTIC,
                        daysPerWeek = 4,
                        loggedSets = emptyList(),
                        loadingInventory = inventory
                    )
                )
                return viewModel(
                    availableEquipment = setOf(EquipmentTag.DUMBBELL),
                    engine = engine,
                    sourcesRepository = object : WorkoutPlanSourcesRepository {
                        override fun observe() = source
                    }
                )
            }

            // A numeric ordered target is a reachable load; the missing scalar must not hide it.
            val ordered = viewModelFor(
                setTargets = SlotSetTargets.of(
                    listOf(
                        SetTarget(
                            reps = 8,
                            loadKind = LoadKind.EXTERNAL,
                            weightKg = 25.0
                        )
                    )
                ),
                explanation = ExerciseTargetExplanation()
            )
            advanceUntilIdle()
            assertEquals(
                LoadInventoryDisclosure.INVENTORY_ROUNDED,
                ordered.state.value.loadInventoryDisclosure
            )

            // A sanitized AI number that was accepted and withheld records aiAdjustment, not conversion.
            val aiNoMatch = viewModelFor(
                setTargets = null,
                explanation = ExerciseTargetExplanation(
                    aiAdjustment = AiLoadExplanation(
                        proposedKg = 80.0,
                        proposedAccepted = true,
                        deloadScaled = false,
                        deloadIntensityScale = 1.0,
                        progressionBoundKg = null,
                        boundedByProgression = false,
                        equipmentCeilingKg = null,
                        cappedByEquipment = false
                    )
                )
            )
            advanceUntilIdle()
            assertEquals(
                LoadInventoryDisclosure.NO_REACHABLE_LOAD,
                aiNoMatch.state.value.loadInventoryDisclosure
            )
        }

    @Test
    fun changingDaysPerWeekRegeneratesThePlan() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        viewModel.onDaysPerWeekSelected(5)
        advanceUntilIdle()

        val focuses = viewModel.state.value.plan!!.days.map { it.focus }
        assertEquals(5, focuses.size)
        // A five-day Auto week is Upper, Lower, Push, Pull, Legs.
        assertEquals(SplitFocus.UPPER, focuses.first())
        assertEquals(SplitFocus.LOWER, focuses[1])
        assertEquals(SplitFocus.PUSH, focuses[2])
        assertEquals(SplitFocus.PULL, focuses[3])
        assertEquals(SplitFocus.LEGS, focuses[4])
    }

    @Test
    fun noEquipmentShowsAnActionableEligibilityFailure() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = emptySet())
        advanceUntilIdle()

        assertNull(viewModel.state.value.plan)
        assertEquals(PlanFailureReason.NO_ELIGIBLE_EXERCISES, viewModel.state.value.failureReason)
    }

    @Test
    fun reportsErrorInsteadOfCrashingWhenTheEngineFails() = runTest(dispatcher) {
        val equipment = FakeEquipmentSelectionRepository(emptySet())
        val preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        val workoutLog = FakeWorkoutLogRepository()
        val sources = FakeWorkoutPlanSourcesRepository(equipment, preference, workoutLog)
        val viewModel = SplitBuilderViewModel(
            observeWorkoutPlanInputs = observeInputs(sources = sources),
            generateWeeklySplit = GenerateWeeklySplitUseCase(
                WorkoutPlannerEngineProvider { throw IllegalStateException("engine boom") }
            ),
            planBuilderActions = planBuilderActions(
                history = FakePlanHistoryRepository(),
                catalog = FakeExerciseCatalog()
            ),
            planHistory = EmptyPlanHistoryRepository,
            exerciseCatalog = FakeExerciseCatalog(),
            enginePreference = preference
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.hasError)
        assertFalse(viewModel.state.value.isLoading)
        assertNull(viewModel.state.value.plan)
    }

    @Test
    fun flagsTransientErrorsSoTheUserCanRetry() = runTest(dispatcher) {
        val equipment = FakeEquipmentSelectionRepository(emptySet())
        val preference = FakeEnginePreferenceRepository(PlannerEngineId.GEMINI_API)
        val workoutLog = FakeWorkoutLogRepository()
        val viewModel = SplitBuilderViewModel(
            observeWorkoutPlanInputs = observeInputs(
                sources = FakeWorkoutPlanSourcesRepository(equipment, preference, workoutLog)
            ),
            generateWeeklySplit = GenerateWeeklySplitUseCase(
                WorkoutPlannerEngineProvider {
                    throw PlanGenerationException(transient = true, message = "503")
                }
            ),
            planBuilderActions = planBuilderActions(
                history = FakePlanHistoryRepository(),
                catalog = FakeExerciseCatalog()
            ),
            planHistory = EmptyPlanHistoryRepository,
            exerciseCatalog = FakeExerciseCatalog(),
            enginePreference = preference
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.hasError)
        assertTrue(viewModel.state.value.isTransientError)
    }

    @Test
    fun flagsWhenTheRequestedEngineFellBack() = runTest(dispatcher) {
        val catalog = FakeExerciseCatalog()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(catalog),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.LOCAL_LLM)
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertEquals(PlannerEngineId.LOCAL_LLM, state.requestedEngine)
        assertEquals(PlannerEngineId.DETERMINISTIC, state.plan?.engine)
        assertTrue(state.usedFallbackEngine)
    }

    @Test
    fun startingThePlanOpensAScheduleDialogWithOneDatePerWorkout() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(FakeExerciseCatalog()),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        )
        advanceUntilIdle()
        val plan = assertNotNull(viewModel.state.value.plan)

        viewModel.onScheduleRequested()

        val dialog = assertNotNull(viewModel.state.value.scheduleDialog)
        assertEquals(plan.days.size, dialog.preview.size)
        assertFalse(dialog.replaceActive)
    }

    @Test
    fun dismissingTheScheduleDialogLeavesThePlanUntouched() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(FakeExerciseCatalog()),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        )
        advanceUntilIdle()
        viewModel.onScheduleRequested()
        assertNotNull(viewModel.state.value.scheduleDialog)

        viewModel.onScheduleDismissed()

        assertNull(viewModel.state.value.scheduleDialog)
        assertFalse(viewModel.state.value.isPlanAccepted)
    }

    @Test
    fun savingThePlanAsARoutineDoesNotAcceptIt() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(FakeExerciseCatalog()),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC),
            planHistory = history
        )
        advanceUntilIdle()
        assertNotNull(viewModel.state.value.plan)

        viewModel.onSaveAsRoutine("Test routine")
        advanceUntilIdle()

        assertNull(history.latest())
        assertFalse(viewModel.state.value.isPlanAccepted)
        // Saving signals the confirmation; it is cleared once the screen has shown it.
        assertTrue(viewModel.state.value.routineSaved)
        viewModel.onRoutineSavedShown()
        assertFalse(viewModel.state.value.routineSaved)
    }

    @Test
    fun startingAGeneratedPlanUsesOneWeekdayPerWorkout() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(FakeExerciseCatalog()),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        )
        advanceUntilIdle()
        val plan = assertNotNull(viewModel.state.value.plan)

        viewModel.onScheduleRequested()

        val dialog = assertNotNull(viewModel.state.value.scheduleDialog)
        assertEquals(plan.days.size, dialog.weekdays.size)
        assertEquals(plan.days.size, dialog.preview.size)
    }

    @Test
    fun aGeneratedPlanCannotDropToFewerWeekdays() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(FakeExerciseCatalog()),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        )
        advanceUntilIdle()
        viewModel.onScheduleRequested()
        val dialog = assertNotNull(viewModel.state.value.scheduleDialog)

        viewModel.onScheduleWeekdayToggled(dialog.weekdays.first())
        viewModel.onConfirmSchedule()
        advanceUntilIdle()

        assertNotNull(viewModel.state.value.scheduleDialog)
        assertFalse(viewModel.state.value.isPlanAccepted)
    }

    @Test
    fun loadsDaysPerWeekFromPreference() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            preference = FakeEnginePreferenceRepository(
                PlannerEngineId.DETERMINISTIC,
                storedDaysPerWeek = 5
            )
        )
        advanceUntilIdle()

        assertEquals(5, viewModel.state.value.daysPerWeek)
        assertEquals(5, viewModel.state.value.plan?.days?.size)
    }

    @Test
    fun persistsDaysPerWeekWhenChanged() = runTest(dispatcher) {
        val preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            preference = preference
        )
        advanceUntilIdle()

        viewModel.onDaysPerWeekSelected(3)
        advanceUntilIdle()

        assertEquals(3, preference.storedDaysPerWeek)
    }

    @Test
    fun appliesSelectedSetCountToThePlan() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        viewModel.onSetsPerExerciseChanged(5)
        advanceUntilIdle()

        val sets = viewModel.state.value.plan!!.days
            .flatMap { it.exercises }
            .map { it.sets }
        assertTrue(sets.isNotEmpty())
        assertTrue(sets.all { it == 5 })
    }

    @Test
    fun savedSetCountsAreUsedFromTheFirstPlanAndNewChoicesAreSaved() = runTest(dispatcher) {
        val saved = FakePlanParameterPreferences(
            PlanParameterPreferences(setsPerExercise = 5, accessorySetsPerExercise = 4)
        )
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planParameterPreferences = saved
        )
        advanceUntilIdle()

        assertEquals(5, viewModel.state.value.setsPerExercise)
        assertEquals(4, viewModel.state.value.accessorySetsPerExercise)
        val sets = viewModel.state.value.plan!!.days.flatMap { it.exercises }.map { it.sets }
        assertTrue(sets.isNotEmpty() && sets.all { it == 5 }, "sets=$sets")

        viewModel.onSetsPerExerciseChanged(3)
        viewModel.onAccessorySetsPerExerciseChanged(2)
        advanceUntilIdle()
        assertEquals(PlanParameterPreferences(3, 2, null), saved.current())
    }

    @Test
    fun aSavedLongerSessionIsUsedFromTheFirstPlanAndAChangeIsSaved() = runTest(dispatcher) {
        val saved = FakePlanParameterPreferences(
            PlanParameterPreferences(sessionLength = SessionLength.LONGER)
        )
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planParameterPreferences = saved
        )
        advanceUntilIdle()

        assertEquals(SessionLength.LONGER, viewModel.state.value.sessionLength)

        viewModel.onSessionLengthChanged(SessionLength.STANDARD)
        advanceUntilIdle()

        assertEquals(SessionLength.STANDARD, viewModel.state.value.sessionLength)
        assertEquals(SessionLength.STANDARD, saved.current().sessionLength)
    }

    @Test
    fun withNothingSavedTheSessionLengthIsStandard() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planParameterPreferences = FakePlanParameterPreferences()
        )
        advanceUntilIdle()

        assertEquals(SessionLength.STANDARD, viewModel.state.value.sessionLength)
    }

    @Test
    fun withNothingSavedTheChipsShowTheGoalDefaultsThePlannerUses() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planParameterPreferences = FakePlanParameterPreferences()
        )
        advanceUntilIdle()

        assertEquals(TrainingGoal.BALANCED.defaultSets, viewModel.state.value.setsPerExercise)
        assertEquals(
            TrainingGoal.BALANCED.accessorySets,
            viewModel.state.value.accessorySetsPerExercise
        )
    }

    @Test
    fun regeneratesWhenEquipmentChanges() = runTest(dispatcher) {
        val equipment = FakeEquipmentSelectionRepository(emptySet())
        val viewModel = viewModel(availableEquipment = emptySet(), equipmentRepository = equipment)
        advanceUntilIdle()

        assertNull(viewModel.state.value.plan)
        assertEquals(PlanFailureReason.NO_ELIGIBLE_EXERCISES, viewModel.state.value.failureReason)

        equipment.setSelected(setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        val ids = viewModel.state.value.plan!!.days
            .flatMap { day -> day.exercises.map { it.exerciseId } }
            .toSet()
        assertEquals(setOf("goblet-squat", "dumbbell-press", "dumbbell-row"), ids)
    }

    @Test
    fun regeneratesWhenEnginePreferenceChanges() = runTest(dispatcher) {
        val preference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            preference = preference
        )
        advanceUntilIdle()

        preference.setEngine(PlannerEngineId.LOCAL_LLM)
        advanceUntilIdle()

        assertEquals(PlannerEngineId.LOCAL_LLM, viewModel.state.value.requestedEngine)
        assertTrue(viewModel.state.value.usedFallbackEngine)
    }

    @Test
    fun profileSwitchPreservesTheDisplayedPlanUntilExplicitRegeneration() = runTest(dispatcher) {
        val source = MutableStateFlow(
            WorkoutPlanSources(
                setOf(EquipmentTag.DUMBBELL),
                PlannerEngineId.DETERMINISTIC,
                4,
                emptyList(),
                equipmentContext = "1:0"
            )
        )
        var calls = 0
        val engine = object : WorkoutPlannerEngine {
            override val id = PlannerEngineId.DETERMINISTIC
            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                calls++
                return acceptedPlan().toWeeklyPlan()
            }
        }
        val model = viewModel(
            source.value.availableEquipment,
            engine = engine,
            sourcesRepository = object : WorkoutPlanSourcesRepository {
                override fun observe() = source
            }
        )
        advanceUntilIdle()
        val shown = model.state.value.plan
        source.value = source.value.copy(
            availableEquipment = setOf(EquipmentTag.BARBELL),
            equipmentContext = "2:1"
        )
        advanceUntilIdle()
        assertEquals(shown, model.state.value.plan)
        assertEquals(1, calls)
        assertTrue(model.state.value.canRegenerate)
        model.refresh()
        advanceUntilIdle()
        assertEquals(2, calls)
    }

    @Test
    fun profileSwitchCancelsAndRejectsLateGeneration() = runTest(dispatcher) {
        val source = MutableStateFlow(
            WorkoutPlanSources(
                setOf(EquipmentTag.DUMBBELL),
                PlannerEngineId.DETERMINISTIC,
                4,
                emptyList(),
                equipmentContext = "1:0"
            )
        )
        val gate = CompletableDeferred<Unit>()
        val engine = object : WorkoutPlannerEngine {
            override val id = PlannerEngineId.DETERMINISTIC
            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan =
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) {
                    gate.await()
                    acceptedPlan().toWeeklyPlan()
                }
        }
        val model = viewModel(
            source.value.availableEquipment,
            engine = engine,
            sourcesRepository = object : WorkoutPlanSourcesRepository {
                override fun observe() = source
            }
        )
        runCurrent()
        assertTrue(model.state.value.isLoading)
        source.value = source.value.copy(equipmentContext = "2:1")
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()
        assertNull(model.state.value.plan)
        assertFalse(model.state.value.isLoading)
        assertTrue(model.state.value.canRegenerate)
    }

    @Test
    fun regeneratesWhenLoggedSetsChange() = runTest(dispatcher) {
        val workoutLog = FakeWorkoutLogRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            workoutLogRepository = workoutLog
        )
        advanceUntilIdle()

        val initialSets = viewModel.state.value.plan!!.days
            .flatMap { it.exercises }
            .filter { it.exerciseId == "goblet-squat" }
            .map { it.sets }
        assertTrue(initialSets.isNotEmpty())
        assertTrue(initialSets.all { it == 3 })

        workoutLog.setLoggedSets(
            List(12) {
                LoggedSet(
                    timestampMillis = 0L,
                    targets = listOf(
                        MuscleTarget(MuscleGroup.QUADS, MuscleInvolvement.PRIMARY.volumeWeight)
                    ),
                    isWarmup = false
                )
            }
        )
        advanceUntilIdle()

        val fatiguedSets = viewModel.state.value.plan!!.days
            .flatMap { it.exercises }
            .filter { it.exerciseId == "goblet-squat" }
            .map { it.sets }
        assertTrue(fatiguedSets.isNotEmpty())
        assertTrue(fatiguedSets.all { it == 2 })
    }

    @Test
    fun acceptedPlanIsPreservedWhenLoggedSetsChange() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val workoutLog = FakeWorkoutLogRepository()
        val history = FakePlanHistoryRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests),
            workoutLogRepository = workoutLog,
            planHistory = history
        )
        advanceUntilIdle()
        viewModel.onAcceptPlan()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isPlanAccepted)
        val accepted = assertNotNull(viewModel.state.value.plan)
        val generated = requests.size

        workoutLog.setLoggedSets(
            List(12) {
                LoggedSet(
                    timestampMillis = 0L,
                    targets = listOf(
                        MuscleTarget(MuscleGroup.QUADS, MuscleInvolvement.PRIMARY.volumeWeight)
                    ),
                    isWarmup = false
                )
            }
        )
        advanceUntilIdle()

        // A source refresh must not replace a displayed accepted plan: Regenerate stays explicit.
        assertEquals(accepted, viewModel.state.value.plan)
        assertTrue(viewModel.state.value.isPlanAccepted)
        assertEquals(generated, requests.size)
        assertTrue(viewModel.state.value.canRegenerate)

        viewModel.refresh()
        advanceUntilIdle()
        assertTrue(requests.size > generated)
        assertFalse(viewModel.state.value.isPlanAccepted)
    }

    @Test
    fun anOlderAcceptedPlanIsPreservedWhenLoggedSetsChange() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val workoutLog = FakeWorkoutLogRepository()
        val history = FakePlanHistoryRepository()
        // History holds a newer plan while the user is browsing an older persisted one.
        history.accept(acceptedPlan().copy(id = 2L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests),
            // The stored accepted plans have one day, so the frequency preference matches them.
            preference = FakeEnginePreferenceRepository(
                PlannerEngineId.DETERMINISTIC,
                storedDaysPerWeek = 1
            ),
            workoutLogRepository = workoutLog,
            planHistory = history
        )
        advanceUntilIdle()
        assertEquals(2L, history.latest()?.id)
        val generated = requests.size

        viewModel.onViewAcceptedPlan(acceptedPlan().copy(id = 1L))
        advanceUntilIdle()
        val displayed = assertNotNull(viewModel.state.value.plan)
        assertTrue(viewModel.state.value.isPlanAccepted)

        workoutLog.setLoggedSets(
            List(12) {
                LoggedSet(
                    timestampMillis = 0L,
                    targets = listOf(
                        MuscleTarget(MuscleGroup.QUADS, MuscleInvolvement.PRIMARY.volumeWeight)
                    ),
                    isWarmup = false
                )
            }
        )
        advanceUntilIdle()

        // A source refresh keeps the older plan the user is viewing, and never touches history.
        assertEquals(displayed, viewModel.state.value.plan)
        assertTrue(viewModel.state.value.isPlanAccepted)
        assertEquals(generated, requests.size)
        assertTrue(viewModel.state.value.canRegenerate)
        assertEquals(2L, history.latest()?.id)
    }

    @Test
    fun acceptingThePlanPersistsIt() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isPlanAccepted)

        viewModel.onAcceptPlan()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.isPlanAccepted)
        val accepted = requireNotNull(history.latest())
        assertEquals(viewModel.state.value.plan?.engine, accepted.engine)
        assertEquals(viewModel.state.value.plan?.days?.size, accepted.days.size)
    }

    @Test
    fun acceptanceResetsWhenThePlanRegenerates() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()
        viewModel.onAcceptPlan()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isPlanAccepted)

        viewModel.onSetsPerExerciseChanged(5)
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isPlanAccepted)
    }

    @Test
    fun doesNotFlagFallbackWhenRequestedEngineIsUsed() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        assertFalse(viewModel.state.value.usedFallbackEngine)
    }

    @Test
    fun reportsAMissingKeyWhenGroqIsSelectedWithoutOne() = runTest(dispatcher) {
        val preference = FakeEnginePreferenceRepository(PlannerEngineId.GROQ_API)
        val sources = FakeWorkoutPlanSourcesRepository(
            FakeEquipmentSelectionRepository(emptySet()),
            preference,
            FakeWorkoutLogRepository()
        )
        val viewModel = SplitBuilderViewModel(
            observeWorkoutPlanInputs = observeInputs(sources = sources),
            generateWeeklySplit = GenerateWeeklySplitUseCase(
                WorkoutPlannerEngineProvider {
                    throw PlanGenerationException(
                        transient = false,
                        reason = PlanFailureReason.MISSING_API_KEY,
                        message = "No Groq API key is saved on this device"
                    )
                }
            ),
            planBuilderActions = planBuilderActions(
                history = FakePlanHistoryRepository(),
                catalog = FakeExerciseCatalog()
            ),
            planHistory = EmptyPlanHistoryRepository,
            exerciseCatalog = FakeExerciseCatalog(),
            enginePreference = preference
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.hasError)
        assertNull(viewModel.state.value.plan)
        assertEquals(PlanFailureReason.MISSING_API_KEY, viewModel.state.value.failureReason)
    }

    @Test
    fun flagsTheGenericFallbackNoteForARetiredEngineSelection() = runTest(dispatcher) {
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(FakeExerciseCatalog()),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.LOCAL_LLM)
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.usedFallbackEngine)
    }

    @Test
    fun clearsThePreviousFallbackPlanWhileRegenerating() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val engine = object : WorkoutPlannerEngine {
            override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC

            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                calls++
                if (calls > 1) gate.await()
                return DeterministicWorkoutPlannerEngine(FakeExerciseCatalog())
                    .generatePlan(request)
            }
        }
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = engine,
            preference = FakeEnginePreferenceRepository(PlannerEngineId.LOCAL_LLM)
        )
        advanceUntilIdle()
        assertTrue(viewModel.state.value.usedFallbackEngine)

        viewModel.onSetsPerExerciseChanged(4)
        runCurrent()

        assertTrue(viewModel.state.value.isLoading)
        assertNull(viewModel.state.value.plan)
        assertFalse(viewModel.state.value.usedFallbackEngine)

        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isLoading)
    }

    @Test
    fun showsTheAcceptedPlanOnLaunchInsteadOfGeneratingADraft() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan())
        var generated = 0
        val engine = object : WorkoutPlannerEngine {
            override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC

            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                generated++
                return DeterministicWorkoutPlannerEngine(FakeExerciseCatalog())
                    .generatePlan(request)
            }
        }

        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = engine,
            planHistory = history
        )
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.isPlanAccepted)
        assertEquals(listOf(acceptedPlan().days.size), listOf(state.plan?.days?.size))
        assertEquals(0, generated)
        assertEquals(1, state.history.size)
    }

    @Test
    fun regeneratingAfterAnAcceptedPlanProducesADraft() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan())
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isPlanAccepted)

        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.isPlanAccepted)
        assertTrue(viewModel.state.value.plan != null)
    }

    @Test
    fun appliesTheAccessorySetCountToAccessorySlots() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        viewModel.onAccessorySetsPerExerciseChanged(6)
        advanceUntilIdle()

        // The fake catalog only has compound squat variants, so the picker value still reaches the
        // plan for compound slots; this verifies the second picker is wired end to end.
        assertEquals(6, viewModel.state.value.accessorySetsPerExercise)
        val sets = viewModel.state.value.plan!!.days
            .flatMap { it.exercises }
            .map { it.sets }
        assertTrue(sets.all { it == 3 })
    }

    @Test
    fun disablesRegenerateWhenTheDeterministicInputsAreUnchanged() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.canRegenerate)
    }

    @Test
    fun relocksRegenerateAfterAnInputChangeRegenerates() = runTest(dispatcher) {
        val viewModel = viewModel(availableEquipment = setOf(EquipmentTag.DUMBBELL))
        advanceUntilIdle()

        viewModel.onSetsPerExerciseChanged(5)
        advanceUntilIdle()

        // The input change regenerated the plan, which now matches the inputs again.
        assertFalse(viewModel.state.value.canRegenerate)
    }

    @Test
    fun enablesRegenerateWhileShowingAnAcceptedPlan() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan())
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        // The shown accepted plan came from a past generation, so a fresh draft is possible.
        assertTrue(viewModel.state.value.canRegenerate)
    }

    @Test
    fun locksRegenerateAfterProducingADraftFromAnAcceptedPlan() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan())
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()

        assertFalse(viewModel.state.value.canRegenerate)
    }

    @Test
    fun keepsRegenerateEnabledForNonDeterministicEngines() = runTest(dispatcher) {
        val catalog = FakeExerciseCatalog()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(catalog),
            preference = FakeEnginePreferenceRepository(PlannerEngineId.LOCAL_LLM)
        )
        advanceUntilIdle()

        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(viewModel.state.value.canRegenerate)
    }

    @Test
    fun catalogInvolvementWeightEditUnlocksRegenerateWithoutChangingMuscleTags() =
        runTest(dispatcher) {
            val catalog = FakeExerciseCatalog()
            val viewModel = viewModel(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                engine = DeterministicWorkoutPlannerEngine(catalog),
                catalog = catalog
            )
            advanceUntilIdle()
            assertFalse(viewModel.state.value.canRegenerate)
            val displayed = assertNotNull(viewModel.state.value.plan)

            catalog.edit("goblet-squat") {
                it.copy(involvements = mapOf(MuscleGroup.QUADS to 0.8))
            }
            advanceUntilIdle()

            assertEquals(displayed, viewModel.state.value.plan)
            assertTrue(viewModel.state.value.canRegenerate)

            catalog.edit("goblet-squat") { it.copy(involvements = emptyMap()) }
            advanceUntilIdle()

            assertFalse(viewModel.state.value.canRegenerate)
        }

    @Test
    fun catalogUnilateralEditRefreshesLoadBasisAndUnlocksRegenerate() = runTest(dispatcher) {
        val catalog = FakeExerciseCatalog()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(catalog),
            catalog = catalog
        )
        advanceUntilIdle()
        assertEquals(
            LoadBasis.PER_DUMBBELL,
            viewModel.state.value.exerciseLoadBasis["goblet-squat"]
        )
        assertFalse(viewModel.state.value.canRegenerate)

        catalog.edit("goblet-squat") { it.copy(isUnilateral = true) }
        advanceUntilIdle()

        assertEquals(
            LoadBasis.PER_HAND,
            viewModel.state.value.exerciseLoadBasis["goblet-squat"]
        )
        assertTrue(viewModel.state.value.canRegenerate)
    }

    @Test
    fun catalogCustomExerciseEditUnlocksRegenerate() = runTest(dispatcher) {
        val catalog = FakeExerciseCatalog()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = DeterministicWorkoutPlannerEngine(catalog),
            catalog = catalog
        )
        advanceUntilIdle()
        assertFalse(viewModel.state.value.canRegenerate)

        catalog.add(
            Exercise(
                id = "custom-squat",
                name = "Custom Squat",
                requiredEquipment = setOf(EquipmentTag.DUMBBELL),
                primaryMuscles = setOf(MuscleGroup.QUADS),
                movementPattern = MovementPattern.SQUAT,
                isCustom = true
            )
        )
        advanceUntilIdle()

        assertTrue(viewModel.state.value.canRegenerate)
        assertEquals("Custom Squat", viewModel.state.value.exerciseNames["custom-squat"])
    }

    @Test
    fun catalogRenameRefreshesDisplayAndUnlocksRegenerateWithoutRegenerating() =
        runTest(dispatcher) {
            val catalog = FakeExerciseCatalog()
            var calls = 0
            val planner = DeterministicWorkoutPlannerEngine(catalog)
            val engine = object : WorkoutPlannerEngine {
                override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC

                override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                    calls++
                    return planner.generatePlan(request)
                }
            }
            val viewModel = viewModel(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                engine = engine,
                catalog = catalog
            )
            advanceUntilIdle()
            val displayed = assertNotNull(viewModel.state.value.plan)
            assertEquals(1, calls)
            assertFalse(viewModel.state.value.canRegenerate)

            catalog.edit("goblet-squat") { it.copy(name = "Renamed Goblet Squat") }
            advanceUntilIdle()

            assertEquals(
                "Renamed Goblet Squat",
                viewModel.state.value.exerciseNames["goblet-squat"]
            )
            assertEquals(displayed, viewModel.state.value.plan)
            assertEquals(1, calls)
            assertTrue(viewModel.state.value.canRegenerate)
        }

    @Test
    fun catalogEditDoesNotReplaceAnAcceptedPlan() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val catalog = FakeExerciseCatalog()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history,
            catalog = catalog
        )
        advanceUntilIdle()
        val displayed = assertNotNull(viewModel.state.value.plan)
        assertTrue(viewModel.state.value.isPlanAccepted)

        catalog.edit("goblet-squat") { it.copy(name = "Renamed Goblet Squat") }
        advanceUntilIdle()

        assertEquals(displayed, viewModel.state.value.plan)
        assertTrue(viewModel.state.value.isPlanAccepted)
        assertTrue(viewModel.state.value.canRegenerate)
        assertEquals("Renamed Goblet Squat", viewModel.state.value.exerciseNames["goblet-squat"])
    }

    @Test
    fun deletesAPlanFromHistory() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        val viewModel = viewModel(availableEquipment = emptySet(), planHistory = history)
        val plan = acceptedPlan().copy(id = 5L)
        history.accept(plan)
        advanceUntilIdle()

        viewModel.onDeletePlan(plan)
        advanceUntilIdle()

        assertTrue(viewModel.state.value.history.isEmpty())
    }

    @Test
    fun deletingADisplayedNonLatestPlanClearsTheShownPlan() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 2L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()
        val older = acceptedPlan().copy(id = 1L)
        viewModel.onViewAcceptedPlan(older)
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isPlanAccepted)

        viewModel.onDeletePlan(older)
        advanceUntilIdle()

        assertNull(viewModel.state.value.plan)
        assertFalse(viewModel.state.value.isPlanAccepted)
        assertEquals(2L, history.latest()?.id)
    }

    @Test
    fun changingMeasureMetricClearsTheOldDigitValue() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()
        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        viewModel.onMeasureValueChanged("42")

        viewModel.onMeasureMetricChanged(MeasureMetric.SECONDS)

        assertEquals("", viewModel.state.value.measureDialog?.value)
        assertNull(viewModel.state.value.measureDialog?.error)
    }

    @Test
    fun swapReplacesTheExerciseAtPosition() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BARBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onSwapRequested(0, 0)
        advanceUntilIdle()
        assertEquals("back-squat", viewModel.state.value.swapCandidates.first().exerciseId)
        assertEquals(
            ReplacementRelation.SAME_PATTERN,
            viewModel.state.value.swapCandidates.first().relation
        )

        viewModel.onSwapCandidateSelected("back-squat")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.swapDialogOpen)
        assertEquals("back-squat", state.plan!!.days.single().exercises.single().exerciseId)
        assertEquals("Back Squat", state.exerciseNames["back-squat"])
        assertEquals(
            "back-squat",
            history.latest()!!.days.single().exercises.single().exerciseId
        )
    }

    @Test
    fun aConfirmedSwapIsCarriedIntoTheActiveBlock() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val blockEdits = RecordingPlanSlotBlockRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BARBELL),
            planHistory = history,
            blockEdits = blockEdits
        )
        advanceUntilIdle()
        val previous = viewModel.state.value.plan!!.days.single().exercises.single().exerciseId

        viewModel.onSwapRequested(0, 0)
        advanceUntilIdle()
        viewModel.onSwapCandidateSelected("back-squat")
        advanceUntilIdle()

        val edit = blockEdits.edits.single()
        assertEquals(1L, edit.sourcePlanId)
        assertEquals(0, edit.workoutPosition)
        assertEquals(previous, edit.previousExerciseId)
        assertEquals("back-squat", edit.prescription.exerciseId)
        assertEquals(0, edit.prescription.position)
    }

    @Test
    fun confirmedSwapInvalidatesTheVolumeExplanation() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(
            acceptedPlan().copy(
                id = 1L,
                armCoverage = listOf(
                    ArmMuscleCoverage(
                        muscle = MuscleGroup.BICEPS,
                        targetSets = 4,
                        isTargetEnforced = true,
                        directIsolationSets = 4,
                        estimatedOtherInvolvementCredits = 1.0,
                        unmetReason = null
                    )
                ),
                volumeAttribution = PlanAttribution.DETERMINISTIC
            )
        )
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BARBELL),
            planHistory = history
        )
        advanceUntilIdle()

        assertFalse(viewModel.state.value.volumeExplanationInvalidated)
        assertEquals(1, viewModel.state.value.plan!!.armCoverage.size)

        viewModel.onSwapRequested(0, 0)
        advanceUntilIdle()
        viewModel.onSwapCandidateSelected("back-squat")
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.volumeExplanationInvalidated)
        assertTrue(state.plan!!.armCoverage.isEmpty())
    }

    @Test
    fun swapShowsErrorWhenNoCandidates() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = emptySet(),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onSwapRequested(0, 0)
        advanceUntilIdle()

        val state = viewModel.state.value
        assertTrue(state.swapDialogOpen)
        assertTrue(state.swapCandidates.isEmpty())
    }

    @Test
    fun swapLeavesThePlanIntactWhenDialogDismissed() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BARBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onSwapRequested(0, 0)
        advanceUntilIdle()
        viewModel.onSwapDialogDismissed()
        advanceUntilIdle()

        val state = viewModel.state.value
        assertFalse(state.swapDialogOpen)
        assertEquals("goblet-squat", state.plan!!.days.single().exercises.single().exerciseId)
        assertEquals(
            "goblet-squat",
            history.latest()!!.days.single().exercises.single().exerciseId
        )
    }

    @Test
    fun draftMeasureEditIsStateOnlyAndCarriesIntoAcceptance() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        viewModel.onMeasureMetricChanged(MeasureMetric.SECONDS)
        viewModel.onMeasureValueChanged("45")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        val draftSlot = viewModel.state.value.plan!!.days.first().exercises.first()
        assertNull(draftSlot.reps)
        assertEquals(45, draftSlot.durationSeconds)
        // A draft edit is state-only: nothing is written until the plan is accepted.
        assertNull(history.latest())

        viewModel.onAcceptPlan()
        advanceUntilIdle()

        val acceptedSlot = history.latest()!!.days.first().exercises.first()
        assertEquals(45, acceptedSlot.durationSeconds)
        assertNull(acceptedSlot.reps)
    }

    @Test
    fun distanceMeasureIsEnteredInTheSelectedUnitAndStoredInMetres() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history,
            distanceUnitRepository = FakeDistanceUnitRepository(DistanceUnit.FEET)
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        viewModel.onMeasureMetricChanged(MeasureMetric.DISTANCE)
        viewModel.onMeasureValueChanged("16")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        val draftSlot = viewModel.state.value.plan!!.days.first().exercises.first()
        assertNull(draftSlot.reps)
        assertNull(draftSlot.durationSeconds)
        // The field is feet; storage stays canonical whole metres (16 ft is 4.8768 m).
        assertEquals(5, draftSlot.distanceMeters)
        assertNull(history.latest())

        // Reopening seeds the field from the stored metres in the display unit, not as raw metres.
        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        assertEquals(MeasureMetric.DISTANCE, viewModel.state.value.measureDialog?.metric)
        assertEquals("16", viewModel.state.value.measureDialog?.value)
    }

    @Test
    fun anOpenDistanceMeasureDialogKeepsItsUnitWhenTheDisplayUnitChanges() = runTest(dispatcher) {
        val units = FakeDistanceUnitRepository(DistanceUnit.FEET)
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            distanceUnitRepository = units
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        viewModel.onMeasureMetricChanged(MeasureMetric.DISTANCE)
        assertEquals(DistanceUnit.FEET, viewModel.state.value.measureDialog?.distanceUnit)
        viewModel.onMeasureValueChanged("16")
        units.units.value = DistanceUnit.METERS
        advanceUntilIdle()
        assertEquals(DistanceUnit.METERS, viewModel.state.value.distanceUnit)
        assertEquals(DistanceUnit.FEET, viewModel.state.value.measureDialog?.distanceUnit)

        viewModel.onMeasureConfirmed()
        advanceUntilIdle()
        val slot = viewModel.state.value.plan!!.days.first().exercises.first()
        assertEquals(5, slot.distanceMeters)

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        assertEquals(MeasureMetric.DISTANCE, viewModel.state.value.measureDialog?.metric)
        assertEquals(
            DistanceUnit.METERS,
            viewModel.state.value.measureDialog?.distanceUnit
        )
        assertEquals("5", viewModel.state.value.measureDialog?.value)
    }

    @Test
    fun acceptedForceMeasureOpensOnForceAndPersistsTheTypedValue() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(forceAcceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        // Reopening a force slot seeds its canonical value, and nothing else is offered as a measure.
        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        assertEquals(MeasureMetric.FORCE, viewModel.state.value.measureDialog?.metric)
        assertEquals("250", viewModel.state.value.measureDialog?.value)

        viewModel.onMeasureValueChanged("312.5")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        val shownSlot = viewModel.state.value.plan!!.days.single().exercises.single()
        assertEquals(312.5, shownSlot.forceNewtons)
        assertNull(shownSlot.reps)
        assertNull(shownSlot.durationSeconds)
        assertNull(shownSlot.distanceMeters)
        assertNull(viewModel.state.value.measureDialog)

        val persisted = history.latest()!!.days.single().exercises.single()
        assertEquals(312.5, persisted.forceNewtons)
        // The plan keeps its identity; only the slot's measure is updated in place.
        assertEquals(1L, history.latest()!!.id)
        assertEquals(0L, history.latest()!!.acceptedAtMillis)
    }

    @Test
    fun aCommaForceEntryIsAcceptedAndPrefillsAsComma() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(forceAcceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history,
            numberFormat = PresentationNumberFormat(',')
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        assertEquals("250", viewModel.state.value.measureDialog?.value)

        viewModel.onMeasureValueChanged("312,5")
        assertEquals("312,5", viewModel.state.value.measureDialog?.value)
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        // The force field keeps its plain-newton value; the locale only changes the separator.
        assertEquals(
            312.5,
            history.latest()!!.days.single().exercises.single().forceNewtons
        )

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        assertEquals("312,5", viewModel.state.value.measureDialog?.value)
    }

    @Test
    fun aNewMeasureDialogUsesTheLiveFormatWhileAnOpenDialogKeepsItsCapturedFormat() =
        runTest(dispatcher) {
            val history = FakePlanHistoryRepository()
            history.accept(forceAcceptedPlan().copy(id = 1L))
            var format = PresentationNumberFormat('.')
            val viewModel = viewModel(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                planHistory = history,
                numberFormatProvider = { format }
            )
            advanceUntilIdle()

            viewModel.onMeasureRequested(dayIndex = 0, position = 0)
            format = PresentationNumberFormat(',')
            viewModel.onMeasureValueChanged("312.5")
            assertEquals("312.5", viewModel.state.value.measureDialog?.value)
            viewModel.onMeasureConfirmed()
            advanceUntilIdle()
            assertEquals(
                312.5,
                history.latest()!!.days.single().exercises.single().forceNewtons
            )

            viewModel.onMeasureRequested(dayIndex = 0, position = 0)
            assertEquals("312,5", viewModel.state.value.measureDialog?.value)
            viewModel.onMeasureValueChanged("313,5")
            viewModel.onMeasureConfirmed()
            advanceUntilIdle()
            assertEquals(
                313.5,
                history.latest()!!.days.single().exercises.single().forceNewtons
            )
        }

    @Test
    fun switchingAWeightedSlotToForceClearsTheShownLoadAndOrderedTargets() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        val targets = SlotSetTargets.of(listOf(SetTarget(reps = 8, weightKg = 30.0)))
        val base = forceAcceptedPlan()
        history.accept(
            base.copy(
                id = 1L,
                days = listOf(
                    base.days.single().copy(
                        exercises = listOf(
                            base.days.single().exercises.single().copy(
                                reps = 8,
                                forceNewtons = null,
                                suggestedWeightKg = 30.0,
                                setTargets = targets
                            )
                        )
                    )
                )
            )
        )
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        viewModel.onMeasureMetricChanged(MeasureMetric.FORCE)
        viewModel.onMeasureValueChanged("250")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        val slot = viewModel.state.value.plan!!.days.single().exercises.single()
        assertEquals(250.0, slot.forceNewtons)
        // Force is load-free and ordered targets are rep work, so neither survives the change.
        assertNull(slot.suggestedWeightKg)
        assertNull(slot.setTargets)
    }

    @Test
    fun forceMeasureEditWritesNothingOnInvalidInput() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(forceAcceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)

        // A parsed value above the recorded maximum is too large to record.
        viewModel.onMeasureValueChanged("6000")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        assertEquals(MeasureError.FORCE_TOO_LARGE, viewModel.state.value.measureDialog?.error)
        assertEquals(
            250.0,
            viewModel.state.value.plan!!.days.single().exercises.single().forceNewtons
        )
        assertEquals(250.0, history.latest()!!.days.single().exercises.single().forceNewtons)

        // Values below the 0.1 N minimum and unparseable input stay on the range message.
        for (invalid in listOf("0", "0.05", ".")) {
            viewModel.onMeasureValueChanged(invalid)
            viewModel.onMeasureConfirmed()
            advanceUntilIdle()

            assertEquals(MeasureError.FORCE_RANGE, viewModel.state.value.measureDialog?.error)
            assertEquals(
                250.0,
                viewModel.state.value.plan!!.days.single().exercises.single().forceNewtons
            )
            assertEquals(250.0, history.latest()!!.days.single().exercises.single().forceNewtons)
        }
    }

    @Test
    fun acceptedPlanMeasureEditPersistsInPlace() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        viewModel.onMeasureMetricChanged(MeasureMetric.SECONDS)
        viewModel.onMeasureValueChanged("45")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        val shownSlot = viewModel.state.value.plan!!.days.single().exercises.single()
        assertNull(shownSlot.reps)
        assertEquals(45, shownSlot.durationSeconds)
        // The persisted plan is updated in place: same id and acceptance time, new measure.
        val persisted = history.latest()!!
        assertEquals(1L, persisted.id)
        assertEquals(0L, persisted.acceptedAtMillis)
        assertEquals(45, persisted.days.single().exercises.single().durationSeconds)
        assertNull(persisted.days.single().exercises.single().reps)
    }

    @Test
    fun measureEditWritesNothingOnInvalidInput() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onMeasureRequested(dayIndex = 0, position = 0)
        viewModel.onMeasureMetricChanged(MeasureMetric.REPS)
        viewModel.onMeasureValueChanged("0")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        assertEquals(MeasureError.REPS_RANGE, viewModel.state.value.measureDialog?.error)
        assertEquals(8, viewModel.state.value.plan!!.days.single().exercises.single().reps)
        assertEquals(8, history.latest()!!.days.single().exercises.single().reps)

        viewModel.onMeasureMetricChanged(MeasureMetric.SECONDS)
        viewModel.onMeasureValueChanged("0")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        assertEquals(MeasureError.SECONDS_RANGE, viewModel.state.value.measureDialog?.error)
        assertEquals(8, viewModel.state.value.plan!!.days.single().exercises.single().reps)
        assertEquals(8, history.latest()!!.days.single().exercises.single().reps)

        // A digits-only value beyond the recordable range is rejected as too large, not as missing.
        viewModel.onMeasureValueChanged("99999999999")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        assertEquals(MeasureError.SECONDS_TOO_LARGE, viewModel.state.value.measureDialog?.error)
        assertEquals(8, viewModel.state.value.plan!!.days.single().exercises.single().reps)
        assertEquals(8, history.latest()!!.days.single().exercises.single().reps)

        // A distance is bounded in metres after the entered display unit is converted.
        viewModel.onMeasureMetricChanged(MeasureMetric.DISTANCE)
        viewModel.onMeasureValueChanged("99999999999")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        assertEquals(MeasureError.DISTANCE_TOO_LARGE, viewModel.state.value.measureDialog?.error)

        viewModel.onMeasureValueChanged("0")
        viewModel.onMeasureConfirmed()
        advanceUntilIdle()

        assertEquals(MeasureError.DISTANCE_RANGE, viewModel.state.value.measureDialog?.error)
        assertEquals(8, viewModel.state.value.plan!!.days.single().exercises.single().reps)
        assertEquals(8, history.latest()!!.days.single().exercises.single().reps)
    }

    @Test
    fun swapAdoptsTheCandidatesNaturalMeasure() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(timedAcceptedPlan().copy(id = 1L))
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BARBELL),
            planHistory = history
        )
        advanceUntilIdle()

        viewModel.onSwapRequested(dayIndex = 0, position = 0)
        advanceUntilIdle()
        viewModel.onSwapCandidateSelected("back-squat")
        advanceUntilIdle()

        val shownSlot = viewModel.state.value.plan!!.days.single().exercises.single()
        assertEquals("back-squat", shownSlot.exerciseId)
        assertEquals(6, shownSlot.reps)
        assertNull(shownSlot.durationSeconds)
        assertEquals(6, shownSlot.progressionPolicy?.minReps)
        assertEquals(8, shownSlot.progressionPolicy?.maxReps)
    }

    private fun timedAcceptedPlan() = AcceptedPlan(
        engine = PlannerEngineId.DETERMINISTIC,
        acceptedAtMillis = 0L,
        days = listOf(
            AcceptedDay(
                dayIndex = 0,
                focus = SplitFocus.PUSH,
                exercises = listOf(
                    AcceptedExercise(
                        exerciseId = "goblet-squat",
                        sets = 3,
                        reps = null,
                        durationSeconds = 45,
                        name = "Goblet Squat",
                        movementPattern = MovementPattern.SQUAT
                    )
                )
            )
        )
    )

    private fun forceAcceptedPlan() = AcceptedPlan(
        engine = PlannerEngineId.DETERMINISTIC,
        acceptedAtMillis = 0L,
        days = listOf(
            AcceptedDay(
                dayIndex = 0,
                focus = SplitFocus.PUSH,
                exercises = listOf(
                    AcceptedExercise(
                        exerciseId = "goblet-squat",
                        sets = 3,
                        reps = null,
                        name = "Goblet Squat",
                        movementPattern = MovementPattern.SQUAT,
                        forceNewtons = 250.0
                    )
                )
            )
        )
    )

    private fun acceptedPlan() = AcceptedPlan(
        engine = PlannerEngineId.DETERMINISTIC,
        acceptedAtMillis = 0L,
        days = listOf(
            AcceptedDay(
                dayIndex = 0,
                focus = SplitFocus.PUSH,
                exercises = listOf(
                    AcceptedExercise(
                        exerciseId = "goblet-squat",
                        sets = 3,
                        reps = 8,
                        name = "Goblet Squat",
                        movementPattern = MovementPattern.SQUAT
                    )
                )
            )
        )
    )

    @Test
    fun emptyOutputDoesNotAttributeAnUnrelatedExclusionAsTheCause() = runTest(dispatcher) {
        val emptyEngine = object : WorkoutPlannerEngine {
            override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC
            override suspend fun generatePlan(request: PlanRequest) =
                WeeklyPlan(PlannerEngineId.DETERMINISTIC, emptyList())
        }
        val history = FakePlanHistoryRepository()
        val sources = FakeWorkoutPlanSourcesRepository(
            FakeEquipmentSelectionRepository(emptySet()),
            FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC),
            FakeWorkoutLogRepository(),
            exclusions = listOf(ExerciseExclusion("back-squat"))
        )
        val viewModel = SplitBuilderViewModel(
            observeWorkoutPlanInputs = observeInputs(sources = sources),
            generateWeeklySplit = GenerateWeeklySplitUseCase(
                WorkoutPlannerEngineProvider { emptyEngine }
            ),
            planBuilderActions = planBuilderActions(
                history = history,
                catalog = FakeExerciseCatalog()
            ),
            planHistory = history,
            exerciseCatalog = FakeExerciseCatalog(),
            enginePreference = FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC)
        )

        advanceUntilIdle()

        assertTrue(viewModel.state.value.hasError)
        assertEquals(
            PlanFailureReason.NO_USABLE_EXERCISES,
            viewModel.state.value.failureReason
        )
    }

    @Test
    fun standingSettingsPreserveDraftAndAcceptedPlansUntilExplicitGeneration() =
        runTest(dispatcher) {
            for (accepted in listOf(false, true)) {
                val history = FakePlanHistoryRepository()
                if (accepted) history.accept(acceptedPlan().copy(id = 1L))
                val source = MutableStateFlow(
                    WorkoutPlanSources(
                        availableEquipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BARBELL),
                        selectedEngine = PlannerEngineId.GEMINI_API,
                        daysPerWeek = 4,
                        loggedSets = emptyList()
                    )
                )
                val requests = mutableListOf<PlanRequest>()
                val engine = object : WorkoutPlannerEngine {
                    override val id = PlannerEngineId.GEMINI_API
                    override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                        requests += request
                        return acceptedPlan().toWeeklyPlan()
                    }
                }
                val model = viewModel(
                    availableEquipment = source.value.availableEquipment,
                    engine = engine,
                    planHistory = history,
                    sourcesRepository = object : WorkoutPlanSourcesRepository {
                        override fun observe(): Flow<WorkoutPlanSources> = source
                    }
                )
                advanceUntilIdle()
                val shown = model.state.value.plan
                val initialRequests = requests.size
                source.value = source.value.copy(
                    exercisePreferences = mapOf("back-squat" to ExercisePreference.PREFER)
                )
                advanceUntilIdle()
                source.value = source.value.copy(
                    exerciseExclusions = listOf(ExerciseExclusion("back-squat"))
                )
                advanceUntilIdle()
                // Metadata-only edits (renewing the window, then making it indefinite) keep the same
                // active id but must still never regenerate the displayed plan.
                source.value = source.value.copy(
                    exerciseExclusions = listOf(
                        ExerciseExclusion("back-squat", expiresAtMillis = 1_000L)
                    )
                )
                advanceUntilIdle()
                source.value = source.value.copy(
                    exerciseExclusions = listOf(
                        ExerciseExclusion("back-squat", expiresAtMillis = null)
                    )
                )
                advanceUntilIdle()
                model.refreshContext()
                advanceUntilIdle()
                assertEquals(shown, model.state.value.plan)
                assertEquals(accepted, model.state.value.isPlanAccepted)
                assertEquals(initialRequests, requests.size)
                assertTrue(model.state.value.canRegenerate)
                model.refresh()
                advanceUntilIdle()
                assertEquals(initialRequests + 1, requests.size)
                assertEquals(setOf("back-squat"), requests.last().excludedExerciseIds)
                assertEquals(
                    ExercisePreference.PREFER,
                    requests.last().exercisePreferences["back-squat"]
                )
            }
        }

    @Test
    fun removingAnExpiredExclusionDoesNotRegenerateTheDisplayedPlan() = runTest(dispatcher) {
        val source = MutableStateFlow(
            WorkoutPlanSources(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                selectedEngine = PlannerEngineId.GEMINI_API,
                daysPerWeek = 4,
                loggedSets = emptyList(),
                exerciseExclusions = listOf(
                    ExerciseExclusion("back-squat", expiresAtMillis = 100L)
                )
            )
        )
        val requests = mutableListOf<PlanRequest>()
        val engine = object : WorkoutPlannerEngine {
            override val id = PlannerEngineId.GEMINI_API
            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                requests += request
                return acceptedPlan().toWeeklyPlan()
            }
        }
        val model = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = engine,
            sourcesRepository = object : WorkoutPlanSourcesRepository {
                override fun observe(): Flow<WorkoutPlanSources> = source
            }
        )
        advanceUntilIdle()
        val shown = model.state.value.plan
        val initialRequests = requests.size

        // The expired row was filter-irrelevant; removing it is a settings edit, not a generation one.
        source.value = source.value.copy(exerciseExclusions = emptyList())
        advanceUntilIdle()
        model.refreshContext()
        advanceUntilIdle()

        assertEquals(shown, model.state.value.plan)
        assertEquals(initialRequests, requests.size)
    }

    @Test
    fun swapsRefreshExpiryWithoutARepositoryEmissionAndRevalidateAtConfirmation() =
        runTest(dispatcher) {
            var now = 99L
            val history = FakePlanHistoryRepository()
            history.accept(acceptedPlan().copy(id = 1L))
            val source = MutableStateFlow(
                WorkoutPlanSources(
                    availableEquipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BARBELL),
                    selectedEngine = PlannerEngineId.DETERMINISTIC,
                    daysPerWeek = 4,
                    loggedSets = emptyList(),
                    exerciseExclusions = listOf(ExerciseExclusion("back-squat", 100L))
                )
            )
            val model = viewModel(
                availableEquipment = source.value.availableEquipment,
                planHistory = history,
                timeProvider = TimeProvider { now },
                sourcesRepository = object : WorkoutPlanSourcesRepository {
                    override fun observe(): Flow<WorkoutPlanSources> = source
                }
            )
            advanceUntilIdle()
            model.onSwapRequested(0, 0)
            advanceUntilIdle()
            assertTrue(model.state.value.swapCandidates.none { it.exerciseId == "back-squat" })
            now = 100L
            model.onSwapRequested(0, 0)
            advanceUntilIdle()
            assertEquals(
                "back-squat",
                model.state.value.swapCandidates.first().exerciseId
            )
            // No flow emission: moving the clock before expiry must still reject confirmation.
            now = 99L
            model.onSwapCandidateSelected("back-squat")
            advanceUntilIdle()
            assertTrue(model.state.value.swapNoCandidates)
            assertEquals(
                "goblet-squat",
                history.latest()!!.days.single().exercises.single().exerciseId
            )
            now = 100L
            model.onSwapCandidateSelected("back-squat")
            advanceUntilIdle()
            assertEquals(
                "back-squat",
                history.latest()!!.days.single().exercises.single().exerciseId
            )
        }

    @Test
    fun confirmedPlanDatesReachTheRequestAndDecayPerDate() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val workoutLog = FakeWorkoutLogRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests),
            workoutLogRepository = workoutLog
        )
        advanceUntilIdle()
        assertTrue(requests.last().workoutEpochDays.isEmpty())
        assertTrue(requests.last().fatigueByWorkout.isEmpty())

        workoutLog.setLoggedSets(
            List(12) {
                LoggedSet(
                    timestampMillis = 0L,
                    targets = listOf(
                        MuscleTarget(MuscleGroup.QUADS, MuscleInvolvement.PRIMARY.volumeWeight)
                    ),
                    isWarmup = false
                )
            }
        )
        advanceUntilIdle()

        viewModel.onPlanningDatesRequested()
        viewModel.onPlanningDatesConfirmed()
        advanceUntilIdle()
        // Confirming dates never replaces the displayed plan: Regenerate stays the explicit step.
        assertTrue(viewModel.state.value.canRegenerate)

        viewModel.refresh()
        advanceUntilIdle()

        // Today is epoch day 0 for the fake clock: today plus the next three chosen weekdays.
        val request = requests.last()
        assertEquals(listOf(0L, 4L, 5L, 6L), request.workoutEpochDays)
        assertEquals(request.workoutEpochDays, viewModel.state.value.draftDates)
        val perDate = request.fatigueByWorkout
        assertEquals(request.workoutEpochDays.size, perDate.size)
        assertTrue(perDate.first().getValue(MuscleGroup.QUADS) >= 0.65)
        assertTrue(
            perDate.last().getValue(MuscleGroup.QUADS) <
                perDate.first().getValue(MuscleGroup.QUADS)
        )
    }

    @Test
    fun shiftingThePlanWeekUnlocksRegenerationWithoutReplacingThePlan() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests)
        )
        advanceUntilIdle()
        val draft = assertNotNull(viewModel.state.value.plan)
        assertFalse(viewModel.state.value.canRegenerate)
        val generated = requests.size

        viewModel.onPlanningDatesRequested()
        viewModel.onPlanningDatesShiftedOneWeek()
        viewModel.onPlanningDatesConfirmed()
        advanceUntilIdle()

        assertEquals(draft, viewModel.state.value.plan)
        assertEquals(generated, requests.size)
        assertTrue(viewModel.state.value.canRegenerate)
        assertTrue(viewModel.state.value.draftContextStale)

        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.draftContextStale)
        assertEquals(listOf(7L, 11L, 12L, 13L), requests.last().workoutEpochDays)

        viewModel.onAcceptPlan()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isPlanAccepted)
    }

    @Test
    fun aStaleDraftCannotBeAcceptedUntilItIsRegenerated() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests)
        )
        advanceUntilIdle()
        assertFalse(viewModel.state.value.draftContextStale)

        viewModel.onPlanningDatesRequested()
        viewModel.onPlanningDatesConfirmed()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.draftContextStale)

        viewModel.onAcceptPlan()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.isPlanAccepted)

        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.draftContextStale)
        viewModel.onAcceptPlan()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.isPlanAccepted)
    }

    @Test
    fun dateChangesPreserveAFrozenAcceptedPlanUntilExplicitRegeneration() = runTest(dispatcher) {
        val history = FakePlanHistoryRepository()
        history.accept(acceptedPlan().copy(id = 1L))
        val requests = mutableListOf<PlanRequest>()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests),
            // The stored accepted plan has one day, so the frequency preference matches it.
            preference = FakeEnginePreferenceRepository(
                PlannerEngineId.DETERMINISTIC,
                storedDaysPerWeek = 1
            ),
            planHistory = history
        )
        advanceUntilIdle()
        val shown = assertNotNull(viewModel.state.value.plan)
        assertTrue(viewModel.state.value.isPlanAccepted)
        assertEquals(0, requests.size)

        viewModel.onPlanningDatesRequested()
        viewModel.onPlanningDatesConfirmed()
        advanceUntilIdle()
        viewModel.refreshContext()
        advanceUntilIdle()

        assertEquals(shown, viewModel.state.value.plan)
        assertTrue(viewModel.state.value.isPlanAccepted)
        assertEquals(0, requests.size)
        assertTrue(viewModel.state.value.canRegenerate)
        // A persisted plan never claims the dates now in force as its own.
        assertNull(viewModel.state.value.draftDates)
        assertFalse(viewModel.state.value.draftContextStale)
    }

    @Test
    fun unknownPlanDatesKeepTheUndatedPlanningBehavior() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests)
        )
        advanceUntilIdle()
        assertTrue(requests.last().workoutEpochDays.isEmpty())
        assertFalse(viewModel.state.value.planningDatesRejected)
        assertFalse(viewModel.state.value.draftContextStale)

        // A frequency change with unknown dates keeps regenerating immediately, as before.
        val generated = requests.size
        viewModel.onDaysPerWeekSelected(5)
        advanceUntilIdle()
        assertTrue(requests.size > generated)
        assertTrue(requests.last().workoutEpochDays.isEmpty())

        viewModel.onPlanningDatesRequested()
        viewModel.onPlanningDatesConfirmed()
        advanceUntilIdle()
        viewModel.onPlanningDatesCleared()
        advanceUntilIdle()
        viewModel.refresh()
        advanceUntilIdle()

        assertTrue(requests.last().workoutEpochDays.isEmpty())
        assertEquals(PlanningDatesState(), viewModel.state.value.planningDates)
    }

    @Test
    fun aFrequencyChangeThatInvalidatesTheDatesCancelsAnInFlightGeneration() = runTest(dispatcher) {
        val gate = CompletableDeferred<Unit>()
        var calls = 0
        val engine = object : WorkoutPlannerEngine {
            override val id = PlannerEngineId.DETERMINISTIC
            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                calls++
                if (calls > 1) gate.await()
                return DeterministicWorkoutPlannerEngine(FakeExerciseCatalog())
                    .generatePlan(request)
            }
        }
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = engine
        )
        advanceUntilIdle()
        viewModel.onPlanningDatesRequested()
        viewModel.onPlanningDatesConfirmed()
        advanceUntilIdle()

        viewModel.refresh()
        runCurrent()
        assertTrue(viewModel.state.value.isLoading)
        val inFlight = calls

        // Five days per week no longer matches the four confirmed dates, so they are dropped and
        // the in-flight generation planned for them is cancelled rather than shown.
        viewModel.onDaysPerWeekSelected(5)
        runCurrent()
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(inFlight, calls)
        assertNull(viewModel.state.value.plan)
        assertFalse(viewModel.state.value.isLoading)
        assertTrue(viewModel.state.value.canRegenerate)
        assertTrue(viewModel.state.value.planningDatesRejected)
    }

    @Test
    fun theScheduleDialogIsSeededFromThePlanDatesAndRefusesAnotherBlockSchedule() =
        runTest(dispatcher) {
            val requests = mutableListOf<PlanRequest>()
            val history = FakePlanHistoryRepository()
            val viewModel = viewModel(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                engine = recordingEngine(requests),
                planHistory = history
            )
            advanceUntilIdle()
            viewModel.onPlanningDatesRequested()
            viewModel.onPlanningDatesConfirmed()
            advanceUntilIdle()
            viewModel.refresh()
            advanceUntilIdle()
            val dates = assertNotNull(viewModel.state.value.draftDates)

            viewModel.onScheduleRequested()
            val dialog = assertNotNull(viewModel.state.value.scheduleDialog)
            assertEquals(dates, dialog.preview.filterNotNull())
            assertEquals(dates.size, dialog.weekdays.size)

            // A block on other dates would claim a date context this draft was never planned for.
            viewModel.onScheduleStartDateChosen(20L)
            viewModel.onConfirmSchedule()
            advanceUntilIdle()

            assertEquals(SplitScheduleError.DatesStale, viewModel.state.value.scheduleDialog?.error)
            assertFalse(viewModel.state.value.isPlanAccepted)
            assertNull(history.latest())
        }

    @Test
    fun aStaleDraftCannotBeScheduledUntilItIsRegenerated() = runTest(dispatcher) {
        var now = 0L
        var activations = 0
        val requests = mutableListOf<PlanRequest>()
        val history = FakePlanHistoryRepository()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests),
            planHistory = history,
            timeProvider = TimeProvider { now },
            onActivation = { activations++ }
        )
        advanceUntilIdle()
        viewModel.onPlanningDatesRequested()
        viewModel.onPlanningDatesConfirmed()
        advanceUntilIdle()
        viewModel.refresh()
        advanceUntilIdle()
        val draftDates = assertNotNull(viewModel.state.value.draftDates)

        viewModel.onScheduleRequested()
        val dialog = assertNotNull(viewModel.state.value.scheduleDialog)
        assertEquals(draftDates, dialog.preview.filterNotNull())

        // The first confirmed date passes, so the observer can no longer use the dates and the
        // dialog no longer matches the context the shown draft was planned for.
        now = 86_400_000L
        viewModel.refreshContext()
        advanceUntilIdle()
        assertTrue(viewModel.state.value.draftContextStale)
        assertEquals(0, activations)

        viewModel.onConfirmSchedule()
        advanceUntilIdle()

        assertEquals(SplitScheduleError.DatesStale, viewModel.state.value.scheduleDialog?.error)
        assertFalse(viewModel.state.value.isPlanAccepted)
        assertNull(history.latest())
        // The rejected Confirm must not have reached the schedule repository at all.
        assertEquals(0, activations)

        // Regenerating for the current context makes the same schedule valid again.
        viewModel.refresh()
        advanceUntilIdle()
        assertFalse(viewModel.state.value.draftContextStale)

        viewModel.onScheduleRequested()
        viewModel.onConfirmSchedule()
        advanceUntilIdle()

        assertNull(viewModel.state.value.scheduleDialog)
        assertTrue(viewModel.state.value.isPlanAccepted)
        // Only the regenerated, valid Confirm activates the block, exactly once.
        assertEquals(1, activations)
    }

    @Test
    fun automaticSetPrescriptionIsOffByDefault() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests)
        )
        advanceUntilIdle()

        assertNull(viewModel.state.value.automaticSetPrescription)
        assertTrue(requests.isNotEmpty())
        assertTrue(requests.all { it.automaticSetPrescription == null })
    }

    @Test
    fun enablingAutomaticSetPrescriptionPutsItOnTheRequest() = runTest(dispatcher) {
        val requests = mutableListOf<PlanRequest>()
        val viewModel = viewModel(
            availableEquipment = setOf(EquipmentTag.DUMBBELL),
            engine = recordingEngine(requests)
        )
        advanceUntilIdle()

        viewModel.onAutomaticSetPrescriptionRequested()
        viewModel.onAutomaticSetPrescriptionShapeChanged(SetPrescriptionShape.ASCENDING_LOAD)
        viewModel.onAutomaticSetPrescriptionMinRepsChanged("8")
        viewModel.onAutomaticSetPrescriptionMaxRepsChanged("12")
        viewModel.onAutomaticSetPrescriptionRirChanged("2")
        viewModel.onAutomaticSetPrescriptionApply()
        advanceUntilIdle()

        val expected = AutomaticSetPrescription(
            shape = SetPrescriptionShape.ASCENDING_LOAD,
            minReps = 8,
            maxReps = 12,
            targetRir = 2
        )
        assertEquals(expected, viewModel.state.value.automaticSetPrescription)
        assertEquals(expected, requests.last().automaticSetPrescription)
    }

    @Test
    fun invalidAutomaticSetPrescriptionIsRefusedAndLeavesGenerationUnchanged() =
        runTest(dispatcher) {
            val requests = mutableListOf<PlanRequest>()
            val viewModel = viewModel(
                availableEquipment = setOf(EquipmentTag.DUMBBELL),
                engine = recordingEngine(requests)
            )
            advanceUntilIdle()
            val requestsBefore = requests.size

            viewModel.onAutomaticSetPrescriptionRequested()
            viewModel.onAutomaticSetPrescriptionShapeChanged(SetPrescriptionShape.PYRAMID)

            // Highest below lowest.
            viewModel.onAutomaticSetPrescriptionMinRepsChanged("12")
            viewModel.onAutomaticSetPrescriptionMaxRepsChanged("8")
            viewModel.onAutomaticSetPrescriptionApply()
            assertEquals(
                AutomaticSetPrescriptionError.REPS_RANGE,
                assertNotNull(viewModel.state.value.automaticSetPrescriptionDialog).error
            )
            assertNull(viewModel.state.value.automaticSetPrescription)

            // Lowest below the shared floor is refused the same way.
            viewModel.onAutomaticSetPrescriptionMinRepsChanged("0")
            viewModel.onAutomaticSetPrescriptionMaxRepsChanged("8")
            viewModel.onAutomaticSetPrescriptionApply()
            assertEquals(
                AutomaticSetPrescriptionError.REPS_RANGE,
                assertNotNull(viewModel.state.value.automaticSetPrescriptionDialog).error
            )

            // A prescribed RIR outside 0–4 has its own message.
            viewModel.onAutomaticSetPrescriptionMinRepsChanged("8")
            viewModel.onAutomaticSetPrescriptionMaxRepsChanged("12")
            viewModel.onAutomaticSetPrescriptionRirChanged("9")
            viewModel.onAutomaticSetPrescriptionApply()
            assertEquals(
                AutomaticSetPrescriptionError.RIR_RANGE,
                assertNotNull(viewModel.state.value.automaticSetPrescriptionDialog).error
            )
            assertNull(viewModel.state.value.automaticSetPrescription)

            advanceUntilIdle()
            // Nothing was applied, so no new generation ran and no request carries a prescription.
            assertEquals(requestsBefore, requests.size)
            assertTrue(requests.all { it.automaticSetPrescription == null })
        }

    @Test
    fun dumbbellLoadBasisIsPerImplementAndOtherEquipmentIsUnlabeled() {
        val perHand = Exercise(
            id = "dumbbell-curl",
            name = "Dumbbell Curl",
            requiredEquipment = setOf(EquipmentTag.DUMBBELL),
            primaryMuscles = emptySet(),
            isUnilateral = true
        )

        assertEquals(LoadBasis.PER_HAND, perHand.loadBasis())
        assertEquals(LoadBasis.PER_DUMBBELL, perHand.copy(isUnilateral = false).loadBasis())
        assertNull(
            perHand.copy(requiredEquipment = setOf(EquipmentTag.CABLE_MACHINE)).loadBasis()
        )
        assertNull(
            perHand.copy(requiredEquipment = setOf(EquipmentTag.BARBELL)).loadBasis()
        )
        // A replacement candidate carries the same facts before it is applied.
        assertEquals(LoadBasis.PER_HAND, loadBasis(requiresDumbbell = true, isUnilateral = true))
        assertEquals(
            LoadBasis.PER_DUMBBELL,
            loadBasis(requiresDumbbell = true, isUnilateral = false)
        )
        assertNull(loadBasis(requiresDumbbell = false, isUnilateral = true))
    }

    private fun recordingEngine(requests: MutableList<PlanRequest>): WorkoutPlannerEngine =
        object : WorkoutPlannerEngine {
            override val id: PlannerEngineId = PlannerEngineId.DETERMINISTIC

            override suspend fun generatePlan(request: PlanRequest): WeeklyPlan {
                requests += request
                val planner = DeterministicWorkoutPlannerEngine(FakeExerciseCatalog())
                return planner.generatePlan(request)
            }
        }

    private fun viewModel(
        availableEquipment: Set<EquipmentTag>,
        engine: WorkoutPlannerEngine? = null,
        preference: FakeEnginePreferenceRepository =
            FakeEnginePreferenceRepository(PlannerEngineId.DETERMINISTIC),
        equipmentRepository: EquipmentSelectionRepository =
            FakeEquipmentSelectionRepository(availableEquipment),
        workoutLogRepository: FakeWorkoutLogRepository = FakeWorkoutLogRepository(),
        planHistory: FakePlanHistoryRepository = FakePlanHistoryRepository(),
        sourcesRepository: WorkoutPlanSourcesRepository? = null,
        timeProvider: TimeProvider = TimeProvider { 0L },
        distanceUnitRepository: DistanceUnitRepository? = null,
        numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
        numberFormatProvider: () -> PresentationNumberFormat = { numberFormat },
        planParameterPreferences: PlanParameterPreferenceRepository? = null,
        onActivation: () -> Unit = {},
        blockEdits: PlanSlotBlockRepository = RecordingPlanSlotBlockRepository(),
        catalog: FakeExerciseCatalog = FakeExerciseCatalog()
    ): SplitBuilderViewModel {
        val sources = sourcesRepository ?: FakeWorkoutPlanSourcesRepository(
            equipment = equipmentRepository,
            preference = preference,
            workoutLog = workoutLogRepository
        )
        return SplitBuilderViewModel(
            observeWorkoutPlanInputs = observeInputs(
                sources = sources,
                timeProvider = timeProvider
            ),
            generateWeeklySplit = GenerateWeeklySplitUseCase(
                WorkoutPlannerEngineProvider {
                    engine ?: DeterministicWorkoutPlannerEngine(catalog)
                }
            ),
            planBuilderActions = planBuilderActions(
                history = planHistory,
                catalog = catalog,
                onActivation = onActivation,
                blockEdits = blockEdits
            ),
            planHistory = planHistory,
            exerciseCatalog = catalog,
            enginePreference = preference,
            distanceUnitRepository = distanceUnitRepository,
            planParameterPreferences = planParameterPreferences,
            numberFormatProvider = numberFormatProvider
        )
    }

    private class FakePlanParameterPreferences(
        private var saved: PlanParameterPreferences = PlanParameterPreferences()
    ) : PlanParameterPreferenceRepository {
        override suspend fun current(): PlanParameterPreferences = saved

        override suspend fun setSetsPerExercise(sets: Int?) {
            saved = saved.copy(setsPerExercise = sets)
        }

        override suspend fun setAccessorySetsPerExercise(sets: Int?) {
            saved = saved.copy(accessorySetsPerExercise = sets)
        }

        override suspend fun setAutomaticSetPrescription(prescription: AutomaticSetPrescription?) {
            saved = saved.copy(automaticSetPrescription = prescription)
        }

        override suspend fun setSessionLength(length: SessionLength?) {
            saved = saved.copy(sessionLength = length)
        }
    }

    private fun planBuilderActions(
        history: PlanHistoryRepository,
        catalog: ExerciseCatalog,
        onActivation: () -> Unit = {},
        blockEdits: PlanSlotBlockRepository = RecordingPlanSlotBlockRepository()
    ): PlanBuilderActions {
        val time = TimeProvider { 0L }
        val preview = PreviewWorkoutScheduleUseCase()
        val scheduleRepository = object : WorkoutScheduleRepository {
            override fun observeScheduleState(): Flow<WorkoutScheduleState> =
                flowOf(WorkoutScheduleState())

            override fun observeActiveActivation(): Flow<TrainingActivation?> = flowOf(null)

            override fun observeOccurrences(activationId: Long): Flow<List<WorkoutOccurrence>> =
                flowOf(emptyList())

            override suspend fun scheduleState(): WorkoutScheduleState = WorkoutScheduleState()

            override suspend fun setScheduleState(state: WorkoutScheduleState) = Unit

            override suspend fun activeActivation(): TrainingActivation? = null

            override suspend fun getActivation(id: Long): TrainingActivation? = null

            override suspend fun occurrences(activationId: Long): List<WorkoutOccurrence> =
                emptyList()

            override suspend fun getOccurrence(id: Long): WorkoutOccurrence? = null

            override suspend fun acceptAndActivate(
                acceptedPlan: AcceptedPlan?,
                activation: TrainingActivation,
                scheduledEpochDays: List<Long?>,
                replaceActive: Boolean
            ): Long {
                onActivation()
                return 1L
            }

            override suspend fun resolveOccurrence(
                occurrenceId: Long,
                expectedRevision: Int,
                status: com.hydrafit.app.core.domain.schedule.OccurrenceStatus,
                resolvedAtMillis: Long,
                entries: List<OccurrenceEntry>
            ): WorkoutScheduleState = WorkoutScheduleState()

            override suspend fun updateActivationHeader(activation: TrainingActivation) = Unit

            override suspend fun updateOccurrence(occurrence: WorkoutOccurrence) = Unit

            override suspend fun replaceOccurrenceEntries(
                occurrenceId: Long,
                entries: List<OccurrenceEntry>
            ) = Unit

            override suspend fun deleteOccurrencesForActivation(activationId: Long) = Unit

            override suspend fun isTemplateReferenced(templateId: Long): Boolean = false
        }
        val routineRepository = object : RoutineTemplateRepository {
            private var stored: RoutineTemplate? = null

            override fun observeAll(): Flow<List<RoutineTemplate>> = flowOf(listOfNotNull(stored))

            override suspend fun get(id: Long): RoutineTemplate? = stored?.takeIf { it.id == id }

            override suspend fun save(template: RoutineTemplate): Long {
                val id = if (template.id == 0L) 1L else template.id
                stored = template.copy(id = id)
                return id
            }

            override suspend fun setArchived(id: Long, archivedAtMillis: Long?) = Unit

            override suspend fun isReferencedByActivation(id: Long): Boolean = false

            override suspend fun delete(id: Long) {
                stored = null
            }
        }
        return PlanBuilderActions(
            acceptWeeklyPlan = AcceptWeeklyPlanUseCase(history, catalog, time),
            substituteExercise = SubstituteExerciseUseCase(
                catalog,
                history,
                DeterministicWorkoutPlannerEngine(catalog),
                SuggestedWeightConfig()
            ),
            setAcceptedExerciseMeasure = SetAcceptedExerciseMeasureUseCase(history),
            applyPlanEditToActiveBlock = ApplyPlanEditToActiveBlockUseCase(catalog, blockEdits),
            convertPlanToTemplate = ConvertPlanToTemplateUseCase(),
            saveRoutineTemplate = SaveRoutineTemplateUseCase(routineRepository, time),
            activateRoutine = ActivateRoutineUseCase(
                catalog,
                CreateTrainingActivationUseCase(scheduleRepository, preview, time)
            ),
            previewWorkoutSchedule = preview,
            scheduleRepository = scheduleRepository,
            timeProvider = time
        )
    }

    private fun observeInputs(
        sources: WorkoutPlanSourcesRepository,
        planHistoryRepository: PlanHistoryRepository = EmptyPlanHistoryRepository,
        timeProvider: TimeProvider = TimeProvider { 0L }
    ) = ObserveWorkoutPlanInputsUseCase(
        sources = sources,
        calculateMuscleFatigue = CalculateMuscleFatigueUseCase(),
        timeProvider = timeProvider,
        planHistoryRepository = planHistoryRepository,
        buildPlannerLoadInputs = BuildPlannerLoadInputsUseCase(
            catalog = FakeExerciseCatalog(),
            buildRecentWeights = BuildRecentWeightsUseCase(),
            progressWeights = ProgressWeightsUseCase()
        ),
        periodization = PeriodizationConfig()
    )

    private class FakePlanHistoryRepository : PlanHistoryRepository {
        private val state = MutableStateFlow<AcceptedPlan?>(null)

        override fun observeLatest(): Flow<AcceptedPlan?> = state.asStateFlow()

        override fun observeHistory(): Flow<List<AcceptedPlan>> =
            state.asStateFlow().map { listOfNotNull(it) }

        override suspend fun latest(): AcceptedPlan? = state.value

        override suspend fun accept(plan: AcceptedPlan) {
            state.value = plan
        }

        override suspend fun substitute(
            planId: Long,
            dayIndex: Int,
            position: Int,
            newExerciseId: String,
            newExerciseName: String,
            newWeightKg: Double?,
            newLoadCapability: ExerciseLoadCapability,
            newLoadKind: LoadKind
        ) {
            val plan = state.value ?: return
            if (plan.id != planId) return
            state.value = plan.copy(
                days = plan.days.map { day ->
                    if (day.dayIndex != dayIndex) {
                        day
                    } else {
                        day.copy(
                            exercises = day.exercises.mapIndexed { index, exercise ->
                                if (index != position) {
                                    exercise
                                } else {
                                    exercise.copy(
                                        exerciseId = newExerciseId,
                                        name = newExerciseName,
                                        suggestedWeightKg = newWeightKg,
                                        loadCapability = newLoadCapability,
                                        loadKind = newLoadKind
                                    )
                                }
                            }
                        )
                    }
                }
            )
        }

        override suspend fun substituteWithProvenance(
            planId: Long,
            dayIndex: Int,
            position: Int,
            newExerciseId: String,
            newExerciseName: String,
            newWeightKg: Double?,
            newLoadCapability: ExerciseLoadCapability,
            newLoadKind: LoadKind,
            newReps: Int?,
            newDurationSeconds: Int?,
            newDistanceMeters: Int?,
            newForceNewtons: Double?,
            newProgressionPolicy: SlotProgressionPolicy?,
            setTargets: SlotSetTargets?,
            explanation: ExerciseTargetExplanation?
        ) {
            val plan = state.value ?: return
            if (plan.id != planId) return
            state.value = plan.copy(
                days = plan.days.map { day ->
                    if (day.dayIndex != dayIndex) {
                        day
                    } else {
                        day.copy(
                            exercises = day.exercises.mapIndexed { index, exercise ->
                                if (index != position) {
                                    exercise
                                } else {
                                    exercise.copy(
                                        exerciseId = newExerciseId,
                                        name = newExerciseName,
                                        suggestedWeightKg = newWeightKg,
                                        loadCapability = newLoadCapability,
                                        loadKind = newLoadKind,
                                        reps = newReps,
                                        durationSeconds = newDurationSeconds,
                                        distanceMeters = newDistanceMeters,
                                        forceNewtons = newForceNewtons,
                                        progressionPolicy = newProgressionPolicy,
                                        setTargets = setTargets,
                                        explanation = explanation
                                    )
                                }
                            }
                        )
                    }
                }
            )
        }

        override suspend fun setMeasure(
            planId: Long,
            dayIndex: Int,
            position: Int,
            reps: Int?,
            durationSeconds: Int?,
            distanceMeters: Int?,
            forceNewtons: Double?
        ) {
            val plan = state.value ?: return
            if (plan.id != planId) return
            state.value = plan.copy(
                days = plan.days.map { day ->
                    if (day.dayIndex != dayIndex) {
                        day
                    } else {
                        day.copy(
                            exercises = day.exercises.mapIndexed { index, exercise ->
                                if (index != position) {
                                    exercise
                                } else {
                                    exercise.copy(
                                        reps = reps,
                                        durationSeconds = durationSeconds,
                                        distanceMeters = distanceMeters,
                                        forceNewtons = forceNewtons
                                    )
                                }
                            }
                        )
                    }
                }
            )
        }

        override suspend fun delete(planId: Long) {
            if (state.value?.id == planId) state.value = null
        }

        override suspend fun clear() {
            state.value = null
        }
    }

    private class FakeWorkoutPlanSourcesRepository(
        private val equipment: EquipmentSelectionRepository,
        private val preference: EnginePreferenceRepository,
        private val workoutLog: WorkoutLogRepository,
        private val exclusions: List<ExerciseExclusion> = emptyList()
    ) : WorkoutPlanSourcesRepository {
        override fun observe(): Flow<WorkoutPlanSources> = combine(
            equipment.selectedFlow(),
            preference.engineFlow(),
            preference.daysPerWeekFlow(),
            workoutLog.loggedSetsFlow()
        ) { availableEquipment, selectedEngine, daysPerWeek, loggedSets ->
            WorkoutPlanSources(
                availableEquipment = availableEquipment,
                selectedEngine = selectedEngine,
                daysPerWeek = daysPerWeek,
                loggedSets = loggedSets,
                exerciseExclusions = exclusions
            )
        }
    }

    private object EmptyPlanHistoryRepository : PlanHistoryRepository {
        private val state = MutableStateFlow<AcceptedPlan?>(null)

        override fun observeLatest(): Flow<AcceptedPlan?> = state.asStateFlow()

        override fun observeHistory(): Flow<List<AcceptedPlan>> = flowOf(emptyList())

        override suspend fun latest(): AcceptedPlan? = null

        override suspend fun accept(plan: AcceptedPlan) = Unit

        override suspend fun substitute(
            planId: Long,
            dayIndex: Int,
            position: Int,
            newExerciseId: String,
            newExerciseName: String,
            newWeightKg: Double?,
            newLoadCapability: ExerciseLoadCapability,
            newLoadKind: LoadKind
        ) = Unit

        override suspend fun setMeasure(
            planId: Long,
            dayIndex: Int,
            position: Int,
            reps: Int?,
            durationSeconds: Int?,
            distanceMeters: Int?,
            forceNewtons: Double?
        ) = Unit

        override suspend fun delete(planId: Long) = Unit

        override suspend fun clear() = Unit
    }

    private class FakeExerciseCatalog : ExerciseCatalog {
        private val state = MutableStateFlow(
            listOf(
                Exercise(
                    id = "goblet-squat",
                    name = "Goblet Squat",
                    requiredEquipment = setOf(EquipmentTag.DUMBBELL),
                    primaryMuscles = setOf(MuscleGroup.QUADS),
                    movementPattern = MovementPattern.SQUAT
                ),
                Exercise(
                    id = "back-squat",
                    name = "Back Squat",
                    requiredEquipment = setOf(EquipmentTag.BARBELL),
                    primaryMuscles = setOf(MuscleGroup.QUADS),
                    movementPattern = MovementPattern.SQUAT
                ),
                Exercise(
                    id = "dumbbell-press",
                    name = "Dumbbell Press",
                    requiredEquipment = setOf(EquipmentTag.DUMBBELL),
                    primaryMuscles = setOf(MuscleGroup.CHEST_UPPER),
                    movementPattern = MovementPattern.HORIZONTAL_PUSH
                ),
                Exercise(
                    id = "dumbbell-row",
                    name = "Dumbbell Row",
                    requiredEquipment = setOf(EquipmentTag.DUMBBELL),
                    primaryMuscles = setOf(MuscleGroup.LATS),
                    movementPattern = MovementPattern.HORIZONTAL_PULL
                )
            )
        )

        fun edit(id: String, transform: (Exercise) -> Exercise) {
            state.value = state.value.map { if (it.id == id) transform(it) else it }
        }

        fun add(exercise: Exercise) {
            state.value = state.value + exercise
        }

        override suspend fun all(): List<Exercise> = state.value

        override fun observeAll(): Flow<List<Exercise>> = state.asStateFlow()
    }

    private class FakeEnginePreferenceRepository(
        private val engine: PlannerEngineId,
        var storedDaysPerWeek: Int = 4
    ) : EnginePreferenceRepository {
        private val engineState = MutableStateFlow(engine)
        private val daysState = MutableStateFlow(storedDaysPerWeek)

        override suspend fun selectedEngine(): PlannerEngineId = engineState.value

        override fun engineFlow(): Flow<PlannerEngineId> = engineState.asStateFlow()

        override suspend fun setEngine(engine: PlannerEngineId) {
            engineState.value = engine
        }

        override suspend fun selectedDaysPerWeek(): Int = storedDaysPerWeek

        override fun daysPerWeekFlow(): Flow<Int> = daysState.asStateFlow()

        override suspend fun setDaysPerWeek(daysPerWeek: Int) {
            storedDaysPerWeek = daysPerWeek
            daysState.value = daysPerWeek
        }

        override suspend fun isWorkoutDataSharingEnabled(): Boolean = false

        override fun workoutDataSharingFlow(): Flow<Boolean> = flowOf(false)

        override suspend fun setWorkoutDataSharingEnabled(enabled: Boolean) = Unit
    }

    private class FakeEquipmentSelectionRepository(selected: Set<EquipmentTag>) :
        EquipmentSelectionRepository {
        private val state = MutableStateFlow(selected)

        override suspend fun selected(): Set<EquipmentTag> = state.value

        override fun selectedFlow(): Flow<Set<EquipmentTag>> = state.asStateFlow()

        override suspend fun setSelected(tags: Set<EquipmentTag>) {
            state.value = tags
        }
    }

    private class FakeDistanceUnitRepository(initial: DistanceUnit = DistanceUnit.METERS) :
        DistanceUnitRepository {
        val units = MutableStateFlow(initial)
        override suspend fun selectedUnit(): DistanceUnit = units.value

        override fun unitFlow(): Flow<DistanceUnit> = units

        override suspend fun setUnit(unit: DistanceUnit) {
            units.value = unit
        }
    }

    private class FakeWorkoutLogRepository : WorkoutLogRepository {
        private val loggedState = MutableStateFlow(emptyList<LoggedSet>())

        fun setLoggedSets(sets: List<LoggedSet>) {
            loggedState.value = sets
        }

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

        override suspend fun loggedSets(): List<LoggedSet> = loggedState.value

        override fun loggedSetsFlow(): Flow<List<LoggedSet>> = loggedState.asStateFlow()

        override suspend fun clear() = Unit
    }

    private class RecordingPlanSlotBlockRepository : PlanSlotBlockRepository {
        data class Edit(
            val sourcePlanId: Long,
            val workoutPosition: Int,
            val previousExerciseId: String,
            val prescription: ActivationEntry
        )

        val edits = mutableListOf<Edit>()

        override suspend fun applyPlanSlotEdit(
            sourcePlanId: Long,
            workoutPosition: Int,
            previousExerciseId: String,
            prescription: ActivationEntry
        ): Int {
            edits += Edit(sourcePlanId, workoutPosition, previousExerciseId, prescription)
            return 0
        }
    }
}
