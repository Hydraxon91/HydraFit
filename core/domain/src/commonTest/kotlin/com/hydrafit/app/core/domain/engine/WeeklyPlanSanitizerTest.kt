package com.hydrafit.app.core.domain.engine

import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.equipment.MovementPattern
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.routine.PrescriptionBounds
import com.hydrafit.app.core.domain.workout.LoadKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class WeeklyPlanSanitizerTest {

    private val sanitizer = WeeklyPlanSanitizer(FakeCatalog)

    @Test
    fun dropsExcludedExercisesBeforeAssessing() = runTest {
        val plan = planOf(listOf("bench-press", "overhead-press", "barbell-row"))

        val sanitized = sanitizer.sanitize(
            plan,
            request(excludedExerciseIds = setOf("overhead-press"))
        )!!

        val ids = sanitized.days.single().exercises.map { it.exerciseId }
        assertTrue("overhead-press" !in ids)
        assertTrue("bench-press" in ids)
    }

    @Test
    fun sanitizesTheP7UnilateralCableCrossoverWhenItsEquipmentIsAvailable() = runTest {
        val sanitized = sanitizer.sanitize(
            planOf(listOf("bench-press", "single-arm-cable-crossover", "barbell-row")),
            request(availableEquipment = setOf(EquipmentTag.BARBELL, EquipmentTag.CABLE_MACHINE))
        )!!

        assertTrue(
            sanitized.days.single().exercises.any { it.exerciseId == "single-arm-cable-crossover" }
        )
    }

    @Test
    fun appliesRequestedSetsAndVolumeAwareReps() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise"))

        val sanitized = sanitizer.sanitize(
            plan,
            request(setsPerExercise = 5, accessorySetsPerExercise = 2)
        )!!

        val compound = sanitized.days.single().exercises.first { it.exerciseId == "bench-press" }
        val isolation = sanitized.days.single().exercises.first { it.exerciseId == "lateral-raise" }
        assertEquals(5, compound.sets)
        // The set override carries volume; reps stay at the goal's compound band.
        assertEquals(TrainingGoal.BALANCED.compoundReps, compound.reps)
        assertEquals(2, isolation.sets)
        assertEquals(TrainingGoal.BALANCED.isolationReps, isolation.reps)
        assertEquals(2, sanitized.armCoverage.size)
        assertTrue(
            sanitized.armCoverage.all {
                it.unmetReason == ArmCoverageUnmetReason.NO_COMPATIBLE_AVAILABLE_CANDIDATE
            }
        )
    }

    @Test
    fun rewritesAPreferredTimedExerciseToTheAppDuration() = runTest {
        val timedCatalog = object : ExerciseCatalog {
            override suspend fun all(): List<Exercise> = listOf(
                Exercise(
                    id = "bench-press",
                    name = "Barbell Bench Press",
                    requiredEquipment = setOf(EquipmentTag.BARBELL),
                    primaryMuscles = setOf(MuscleGroup.CHEST_UPPER),
                    movementPattern = MovementPattern.HORIZONTAL_PUSH
                ),
                Exercise(
                    id = "plank",
                    name = "Plank",
                    requiredEquipment = emptySet(),
                    primaryMuscles = setOf(MuscleGroup.ABS),
                    movementPattern = MovementPattern.CORE,
                    loadCapability = ExerciseLoadCapability.BODYWEIGHT_ONLY
                )
            )
        }
        val modelPlan = WeeklyPlan(
            engine = PlannerEngineId.GEMINI_API,
            days = listOf(
                dayOf(0, listOf("bench-press", "plank")).copy(
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 60.0
                        ),
                        PlannedExercise(
                            exerciseId = "plank",
                            sets = 3,
                            reps = 20,
                            suggestedWeightKg = 10.0
                        )
                    )
                )
            )
        )

        val sanitized = WeeklyPlanSanitizer(timedCatalog).sanitize(
            modelPlan,
            request(includeWorkoutData = true).copy(
                recentWeightCaps = mapOf("bench-press" to 100.0),
                automaticSetPrescription = AutomaticSetPrescription(
                    shape = SetPrescriptionShape.STRAIGHT,
                    minReps = 8,
                    maxReps = 10
                )
            )
        )!!

        val exercises = sanitized.days.single().exercises.associateBy { it.exerciseId }
        val plank = exercises.getValue("plank")
        assertEquals(TrainingGoal.BALANCED.accessorySets, plank.sets)
        assertEquals(30, plank.durationSeconds)
        assertNull(plank.reps)
        assertNull(plank.suggestedWeightKg)
        assertEquals(LoadKind.BODYWEIGHT, plank.loadKind)
        assertNull(plank.setTargets)
        PrescriptionBounds.validate(
            sets = plank.sets,
            reps = plank.reps,
            durationSeconds = plank.durationSeconds,
            weightKg = plank.suggestedWeightKg
        )

        // A counted exercise keeps the app's own sets and rep scheme, and still receives its
        // ordered targets from the app's recipe.
        val benchPress = exercises.getValue("bench-press")
        assertEquals(TrainingGoal.BALANCED.defaultSets, benchPress.sets)
        assertEquals(TrainingGoal.BALANCED.compoundReps, benchPress.reps)
        assertNull(benchPress.durationSeconds)
        assertEquals(benchPress.sets, benchPress.setTargets?.sets)
    }

    @Test
    fun appliesTheSelectedGoalsTargetsToModelPlans() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise"))

        val sanitized = sanitizer.sanitize(plan, request(goal = TrainingGoal.STRENGTH))!!
        val exercises = sanitized.days.single().exercises.associateBy { it.exerciseId }

        assertEquals(TrainingGoal.STRENGTH.defaultSets, exercises.getValue("bench-press").sets)
        assertEquals(TrainingGoal.STRENGTH.compoundReps, exercises.getValue("bench-press").reps)
        assertEquals(TrainingGoal.STRENGTH.accessorySets, exercises.getValue("lateral-raise").sets)
        assertEquals(TrainingGoal.STRENGTH.isolationReps, exercises.getValue("lateral-raise").reps)
    }

    @Test
    fun deloadWeekScalesSetsAndModelWeights() = runTest {
        val plan = WeeklyPlan(
            engine = PlannerEngineId.GEMINI_API,
            days = listOf(
                WorkoutDay(
                    dayIndex = 0,
                    focus = SplitFocus.FULL_BODY,
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 100.0
                        ),
                        PlannedExercise("lateral-raise", sets = 3, reps = 8)
                    )
                )
            )
        )

        val sanitized = sanitizer.sanitize(
            plan,
            request(setsPerExercise = 4, includeWorkoutData = true, isDeload = true)
        )!!

        val compound = sanitized.days.single().exercises.first { it.exerciseId == "bench-press" }
        // 4 sets x 0.7 = 2.8 -> 3 sets
        assertEquals(3, compound.sets)
        // model weight 100 x 0.8 = 80
        assertEquals(80.0, compound.suggestedWeightKg)
        assertTrue(sanitized.armCoverage.none { it.isTargetEnforced })
    }

    @Test
    fun carriesTheWeekAndCycleOntoThePlan() = runTest {
        val sanitized = sanitizer.sanitize(
            planOf(listOf("bench-press", "lateral-raise")),
            request().copy(weekNumber = 3, cycleNumber = 2)
        )!!

        assertEquals(3, sanitized.weekNumber)
        assertEquals(2, sanitized.cycleNumber)
    }

    @Test
    fun rejectsAccessorySetsOutsideSupportedRange() = runTest {
        assertFailsWith<IllegalArgumentException> {
            sanitizer.sanitize(
                planOf(listOf("bench-press", "lateral-raise")),
                request(accessorySetsPerExercise = 0)
            )
        }
        assertFailsWith<IllegalArgumentException> {
            sanitizer.sanitize(
                planOf(listOf("bench-press", "lateral-raise")),
                request(accessorySetsPerExercise = 9)
            )
        }
    }

    @Test
    fun keepsABelowBoundModelProposalWhenTheExerciseHasAnActiveCap() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise")).copy(
            days = listOf(
                dayOf(0, listOf("bench-press", "lateral-raise")).copy(
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 50.0
                        ),
                        PlannedExercise("lateral-raise", sets = 3, reps = 8)
                    )
                )
            )
        )

        val sanitized = sanitizer.sanitize(
            plan,
            request(includeWorkoutData = true).copy(
                recentWeightCaps = mapOf("bench-press" to 126.6666666667)
            )
        )!!

        // The converted bound is 97.5 kg; a model proposal under it is neither raised nor rounded.
        assertEquals(50.0, sanitized.days.single().exercises.first().suggestedWeightKg)
    }

    @Test
    fun capsModelWeightByRecentPerformance() = runTest {
        val plan = WeeklyPlan(
            engine = PlannerEngineId.GEMINI_API,
            days = listOf(
                WorkoutDay(
                    dayIndex = 0,
                    focus = SplitFocus.FULL_BODY,
                    exercises = listOf(
                        PlannedExercise(
                            "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 100.0
                        ),
                        PlannedExercise(
                            "lateral-raise",
                            sets = 3,
                            reps = 12,
                            suggestedWeightKg = 50.0
                        )
                    )
                )
            )
        )

        val sanitized = sanitizer.sanitize(
            plan,
            request(includeWorkoutData = true)
                .copy(recentWeightCaps = mapOf("bench-press" to 60.0))
        )!!

        val exercises = sanitized.days.single().exercises.associateBy { it.exerciseId }
        // Cap 60kg at BALANCED compound reps (6) = 60 x 0.85 x 0.9 = 45.9 -> 45.0, below the model's 100.
        assertEquals(45.0, exercises.getValue("bench-press").suggestedWeightKg)
        // No cap for the lateral raise, so the model's number stands.
        assertEquals(50.0, exercises.getValue("lateral-raise").suggestedWeightKg)
    }

    @Test
    fun appliesTheSameProgressionAdjustedBoundWithoutRoundingDownModelSuggestions() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise")).copy(
            engine = PlannerEngineId.GEMINI_API,
            days = listOf(
                dayOf(0, listOf("bench-press", "lateral-raise")).copy(
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 120.0
                        ),
                        PlannedExercise(
                            exerciseId = "lateral-raise",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 10.0
                        )
                    )
                )
            )
        )

        val sanitized = sanitizer.sanitize(
            plan,
            request(includeWorkoutData = true).copy(
                recentWeightCaps = mapOf("bench-press" to 129.1666666667)
            )
        )!!
        val weights = sanitized.days.single().exercises.associate {
            it.exerciseId to it.suggestedWeightKg
        }

        assertEquals(100.0, weights.getValue("bench-press"))
        assertEquals(10.0, weights.getValue("lateral-raise"))
    }

    @Test
    fun withholdsModelWeightWhenEvidenceIsInsufficient() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise")).copy(
            days = listOf(
                dayOf(0, listOf("bench-press", "lateral-raise")).copy(
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 100.0
                        ),
                        PlannedExercise("lateral-raise", sets = 3, reps = 8)
                    )
                )
            )
        )

        val sanitized = sanitizer.sanitize(
            plan,
            request(includeWorkoutData = true).copy(
                withheldWeightExerciseIds = setOf("bench-press")
            )
        )!!

        assertNull(sanitized.days.single().exercises.first().suggestedWeightKg)
    }

    @Test
    fun appliesDeloadScaleAndEquipmentCeilingAfterTheSharedRecentBound() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise")).copy(
            days = listOf(
                dayOf(0, listOf("bench-press", "lateral-raise")).copy(
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 100.0
                        ),
                        PlannedExercise("lateral-raise", sets = 3, reps = 8)
                    )
                )
            )
        )

        val belowBoundEquipment = sanitizer.sanitize(
            plan,
            request(includeWorkoutData = true, isDeload = true).copy(
                recentWeightCaps = mapOf("bench-press" to 126.6666666667),
                equipmentMaxWeights = mapOf(EquipmentTag.BARBELL to 30.0)
            )
        )!!
        val aboveBoundEquipment = sanitizer.sanitize(
            plan,
            request(includeWorkoutData = true, isDeload = true).copy(
                recentWeightCaps = mapOf("bench-press" to 126.6666666667),
                equipmentMaxWeights = mapOf(EquipmentTag.BARBELL to 200.0)
            )
        )!!

        assertEquals(30.0, belowBoundEquipment.days.single().exercises.first().suggestedWeightKg)
        assertEquals(77.5, aboveBoundEquipment.days.single().exercises.first().suggestedWeightKg)
    }

    @Test
    fun dropsUnknownExercises() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise", "not-a-real-id"))

        val sanitized = sanitizer.sanitize(plan, request())!!

        assertEquals(
            listOf("bench-press", "lateral-raise"),
            sanitized.days.single().exercises.map { it.exerciseId }
        )
    }

    @Test
    fun dropsExercisesWhoseEquipmentIsNotAvailable() = runTest {
        val plan = planOf(listOf("bench-press", "lateral-raise", "dumbbell-curl"))

        val sanitized = sanitizer.sanitize(plan, request())!!

        assertEquals(
            listOf("bench-press", "lateral-raise"),
            sanitized.days.single().exercises.map { it.exerciseId }
        )
    }

    @Test
    fun rejectsAPlanWithTooFewDays() = runTest {
        val plan = WeeklyPlan(
            engine = PlannerEngineId.LOCAL_LLM,
            days = listOf(dayOf(0, listOf("bench-press", "lateral-raise")))
        )

        assertNull(sanitizer.sanitize(plan, request(daysPerWeek = 3)))
    }

    @Test
    fun rejectsADayWithTooFewUsableExercises() = runTest {
        val plan = planOf(listOf("bench-press", "not-a-real-id"))

        assertNull(sanitizer.sanitize(plan, request()))
    }

    @Test
    fun trimsExtraDaysAndReindexes() = runTest {
        val plan = WeeklyPlan(
            engine = PlannerEngineId.GEMINI_API,
            days = listOf(
                dayOf(0, listOf("bench-press", "lateral-raise"), SplitFocus.PUSH),
                dayOf(1, listOf("overhead-press", "lateral-raise"), SplitFocus.PULL),
                dayOf(2, listOf("barbell-row", "lateral-raise"), SplitFocus.LEGS),
                dayOf(3, listOf("bench-press", "lateral-raise"), SplitFocus.UPPER)
            )
        )

        val sanitized = sanitizer.sanitize(plan, request(daysPerWeek = 3))!!

        assertEquals(3, sanitized.days.size)
        assertEquals(listOf(0, 1, 2), sanitized.days.map { it.dayIndex })
    }

    @Test
    fun carriesAValidatedSuggestedWeightOnlyWhenSharingIsOn() = runTest {
        val plan = WeeklyPlan(
            engine = PlannerEngineId.GEMINI_API,
            days = listOf(
                WorkoutDay(
                    dayIndex = 0,
                    focus = SplitFocus.FULL_BODY,
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 82.5
                        ),
                        PlannedExercise(
                            exerciseId = "lateral-raise",
                            sets = 3,
                            reps = 12,
                            suggestedWeightKg = 99_999.0
                        )
                    )
                )
            )
        )

        val off = sanitizer.sanitize(plan, request())!!
        assertTrue(off.days.single().exercises.all { it.suggestedWeightKg == null })

        val on = sanitizer.sanitize(plan, request(includeWorkoutData = true))!!
        val byId = on.days.single().exercises.associateBy { it.exerciseId }
        assertEquals(82.5, byId.getValue("bench-press").suggestedWeightKg)
        assertNull(byId.getValue("lateral-raise").suggestedWeightKg)
    }

    @Test
    fun stripsAModelWeightForABodyweightOnlyExercise() = runTest {
        val plan = WeeklyPlan(
            engine = PlannerEngineId.GEMINI_API,
            days = listOf(
                WorkoutDay(
                    dayIndex = 0,
                    focus = SplitFocus.FULL_BODY,
                    exercises = listOf(
                        PlannedExercise(
                            exerciseId = "ab-roll",
                            sets = 3,
                            reps = 10,
                            suggestedWeightKg = 32.5
                        ),
                        PlannedExercise(
                            exerciseId = "bench-press",
                            sets = 3,
                            reps = 8,
                            suggestedWeightKg = 82.5
                        )
                    )
                )
            )
        )

        // Both an app progression bound and an equipment ceiling are available, so a discarded
        // proposal must not report either as applied.
        val sanitized = sanitizer.sanitize(
            plan,
            request(
                includeWorkoutData = true,
                equipmentMaxWeights = mapOf(EquipmentTag.BODYWEIGHT to 5.0)
            ).copy(recentWeightCaps = mapOf("ab-roll" to 20.0))
        )!!

        val entry = sanitized.days.single().exercises
            .first { it.exerciseId == "ab-roll" }
        assertNull(entry.suggestedWeightKg)
        assertEquals(LoadKind.BODYWEIGHT, entry.loadKind)
        assertEquals(ExerciseLoadCapability.BODYWEIGHT_ONLY, entry.loadCapability)

        // The discarded number is still recorded as the model's proposal, but the app did not accept
        // it, applied neither bound, and reports why.
        val explanation = requireNotNull(entry.explanation)
        val ai = requireNotNull(explanation.aiAdjustment)
        assertEquals(32.5, ai.proposedKg)
        assertFalse(ai.proposedAccepted)
        assertNull(ai.progressionBoundKg)
        assertNull(ai.equipmentCeilingKg)
        assertFalse(ai.boundedByProgression)
        assertFalse(ai.cappedByEquipment)
        assertFalse(ai.deloadScaled)
        assertEquals(LoadUnavailableReason.NOT_LOAD_TRACKED, explanation.unavailableReason)
    }

    @Test
    fun appliesTheEnginesArmSetRuleAndCutsASetForSoreMuscles() = runTest {
        val armCatalog = object : ExerciseCatalog {
            override suspend fun all(): List<Exercise> = listOf(
                Exercise(
                    id = "bench-press",
                    name = "Bench Press",
                    requiredEquipment = setOf(EquipmentTag.BARBELL),
                    primaryMuscles = setOf(MuscleGroup.CHEST_UPPER),
                    movementPattern = MovementPattern.HORIZONTAL_PUSH
                ),
                Exercise(
                    id = "barbell-row",
                    name = "Barbell Row",
                    requiredEquipment = setOf(EquipmentTag.BARBELL),
                    primaryMuscles = setOf(MuscleGroup.UPPER_BACK),
                    movementPattern = MovementPattern.HORIZONTAL_PULL
                ),
                Exercise(
                    id = "curl",
                    name = "Curl",
                    requiredEquipment = setOf(EquipmentTag.BARBELL),
                    primaryMuscles = setOf(MuscleGroup.BICEPS),
                    movementPattern = MovementPattern.BICEPS_ISOLATION
                )
            )
        }
        val plan = WeeklyPlan(
            engine = PlannerEngineId.LOCAL_LLM,
            days = listOf(
                dayOf(0, listOf("bench-press", "curl")),
                dayOf(1, listOf("barbell-row", "curl"))
            )
        )
        // Two full-body days hold one arm slot each, so a selection of 1 accessory set is raised to
        // 2 to reach the 4-set arm target, exactly as the deterministic engine's shared rule says.
        val expectedCurlSets = DirectArmCoverage.setsPerArmExercise(
            MuscleGroup.BICEPS,
            listOf(SplitFocus.FULL_BODY, SplitFocus.FULL_BODY),
            DirectArmCoverage.targetSetsPerMuscle(2, TrainingGoal.BALANCED),
            1
        )
        assertEquals(2, expectedCurlSets)
        val twoDays = request(daysPerWeek = 2, accessorySetsPerExercise = 1)

        val fresh = assertNotNullPlan(WeeklyPlanSanitizer(armCatalog).sanitize(plan, twoDays))
        val freshCurl = fresh.days.first().exercises.single { it.exerciseId == "curl" }
        assertEquals(expectedCurlSets, freshCurl.sets)

        val soreRequest = twoDays.copy(muscleFatigue = mapOf(MuscleGroup.BICEPS to 0.9))
        val sore = assertNotNullPlan(WeeklyPlanSanitizer(armCatalog).sanitize(plan, soreRequest))
        val soreCurl = sore.days.first().exercises.single { it.exerciseId == "curl" }
        assertEquals(expectedCurlSets - 1, soreCurl.sets)
        assertEquals(
            FatigueSetEffect.REDUCED,
            soreCurl.explanation?.setCount?.fatigueEffect
        )
        val bench = sore.days.first().exercises.single { it.exerciseId == "bench-press" }
        assertEquals(TrainingGoal.BALANCED.defaultSets, bench.sets)
    }

    @Test
    fun groqPlansGetTheSameDoubleProgressionRepsHeldLoadAndRange() = runTest {
        val request = request().copy(
            repProgressions = mapOf(
                "bench-press" to RepProgressionHistory(7, 60.0, ProgressionExposureOutcome.SUCCESS)
            )
        )
        val sanitized = assertNotNullPlan(
            sanitizer.sanitize(planOf(listOf("bench-press", "barbell-row")), request)
        )
        val bench = sanitized.days.single().exercises.single { it.exerciseId == "bench-press" }
        assertEquals(8, bench.reps)
        // The held load is the app's own number, so it applies without workout-data sharing.
        assertEquals(60.0, bench.suggestedWeightKg)
        assertEquals(
            SlotProgressionPolicy(minReps = 6, maxReps = 8, incrementKg = 2.5),
            bench.progressionPolicy
        )
        val row = sanitized.days.single().exercises.single { it.exerciseId == "barbell-row" }
        assertEquals(TrainingGoal.BALANCED.compoundReps, row.reps)
    }

    @Test
    fun aSingleSideCompoundGetsTheShorterPerSideRange() = runTest {
        val legCatalog = object : ExerciseCatalog {
            override suspend fun all(): List<Exercise> = listOf(
                Exercise(
                    id = "back-squat",
                    name = "Back Squat",
                    requiredEquipment = setOf(EquipmentTag.BARBELL),
                    primaryMuscles = setOf(MuscleGroup.QUADS),
                    movementPattern = MovementPattern.SQUAT
                ),
                Exercise(
                    id = "barbell-lunge",
                    name = "Barbell Lunge",
                    requiredEquipment = setOf(EquipmentTag.BARBELL),
                    primaryMuscles = setOf(MuscleGroup.QUADS),
                    movementPattern = MovementPattern.LUNGE,
                    isUnilateral = true
                )
            )
        }
        val sanitized = assertNotNullPlan(
            WeeklyPlanSanitizer(legCatalog).sanitize(
                planOf(listOf("back-squat", "barbell-lunge")),
                request(goal = TrainingGoal.HYPERTROPHY)
            )
        )
        val byId = sanitized.days.single().exercises.associateBy { it.exerciseId }
        val squat = byId.getValue("back-squat")
        assertEquals(8, squat.reps)
        assertEquals(
            SlotProgressionPolicy(minReps = 8, maxReps = 12, incrementKg = 2.5),
            squat.progressionPolicy
        )
        val lunge = byId.getValue("barbell-lunge")
        assertEquals(6, lunge.reps)
        assertEquals(
            SlotProgressionPolicy(minReps = 6, maxReps = 10, incrementKg = 2.5),
            lunge.progressionPolicy
        )
    }

    private fun assertNotNullPlan(plan: WeeklyPlan?): WeeklyPlan {
        assertTrue(plan != null, "the plan should survive sanitizing")
        return plan!!
    }

    private fun planOf(exerciseIds: List<String>) = WeeklyPlan(
        engine = PlannerEngineId.LOCAL_LLM,
        days = listOf(dayOf(0, exerciseIds))
    )

    @Test
    fun prescribesRecordedAddedLoadAndIgnoresTheModelsNumber() = runTest {
        val addableCatalog = object : ExerciseCatalog {
            override suspend fun all(): List<Exercise> = listOf(
                Exercise(
                    id = "weighted-pull-up",
                    name = "Weighted Pull-Up",
                    requiredEquipment = setOf(EquipmentTag.BODYWEIGHT),
                    primaryMuscles = setOf(MuscleGroup.LATS),
                    movementPattern = MovementPattern.VERTICAL_PULL,
                    loadCapability = ExerciseLoadCapability.BODYWEIGHT_ADDABLE
                ),
                Exercise(
                    id = "weighted-dip",
                    name = "Weighted Dip",
                    requiredEquipment = setOf(EquipmentTag.BODYWEIGHT),
                    primaryMuscles = setOf(MuscleGroup.CHEST_LOWER),
                    movementPattern = MovementPattern.VERTICAL_PUSH,
                    loadCapability = ExerciseLoadCapability.BODYWEIGHT_ADDABLE
                )
            )
        }
        val sanitized = WeeklyPlanSanitizer(addableCatalog).sanitize(
            WeeklyPlan(
                engine = PlannerEngineId.GEMINI_API,
                days = listOf(
                    dayOf(0, listOf("weighted-pull-up")).copy(
                        exercises = listOf(
                            PlannedExercise(
                                exerciseId = "weighted-pull-up",
                                sets = 3,
                                reps = 8,
                                suggestedWeightKg = 80.0
                            ),
                            PlannedExercise(
                                exerciseId = "weighted-dip",
                                sets = 3,
                                reps = 8,
                                suggestedWeightKg = 80.0
                            )
                        )
                    )
                )
            ),
            request(
                includeWorkoutData = true,
                suggestedAddedLoadsKg = mapOf("weighted-pull-up" to 10.0),
                availableEquipment = setOf(EquipmentTag.BODYWEIGHT)
            )
        )!!

        val entry = sanitized.days.single().exercises
            .first { it.exerciseId == "weighted-pull-up" }
        assertEquals(10.0, entry.suggestedWeightKg)
        assertEquals(LoadKind.ADDED, entry.loadKind)
        // The model's 80 kg is recorded but not accepted; the app's recorded added load wins.
        assertFalse(requireNotNull(entry.explanation?.aiAdjustment).proposedAccepted)
        assertNull(entry.explanation?.unavailableReason)
    }

    @Test
    fun recordsTheModelProposalAndTheAppBoundItApplied() = runTest {
        val sanitized = sanitizer.sanitize(
            modelPlan("bench-press", suggestedWeightKg = 200.0),
            request(includeWorkoutData = true).copy(
                recentWeightCaps = mapOf("bench-press" to 100.0)
            )
        )!!

        val explanation = requireNotNull(
            sanitized.days.single().exercises.first { it.exerciseId == "bench-press" }.explanation
        )
        val ai = requireNotNull(explanation.aiAdjustment)

        // The model's raw proposal is retained, and the app's bound is a separate operation.
        assertEquals(200.0, ai.proposedKg)
        assertTrue(ai.proposedAccepted)
        assertTrue(ai.boundedByProgression)
        assertFalse(ai.cappedByEquipment)
        assertEquals(77.5, requireNotNull(ai.progressionBoundKg), 1e-9)
        // No rep-intensity conversion ran, so none is claimed and no bound is attributed to it.
        assertNull(explanation.conversion)
        assertNull(explanation.unavailableReason)
    }

    @Test
    fun recordsADeloadScaledModelProposal() = runTest {
        val sanitized = sanitizer.sanitize(
            modelPlan("bench-press", suggestedWeightKg = 100.0),
            request(includeWorkoutData = true, isDeload = true)
        )!!

        val entry = sanitized.days.single().exercises.first { it.exerciseId == "bench-press" }
        val ai = requireNotNull(requireNotNull(entry.explanation).aiAdjustment)

        assertEquals(100.0, ai.proposedKg)
        assertTrue(ai.deloadScaled)
        assertEquals(PeriodizationConfig.DEFAULT_DELOAD_INTENSITY_SCALE, ai.deloadIntensityScale)
        // 100 x 0.8 = 80, with neither an app bound nor an equipment ceiling.
        assertEquals(80.0, entry.suggestedWeightKg)
        assertFalse(ai.boundedByProgression)
        assertFalse(ai.cappedByEquipment)
    }

    @Test
    fun recordsProgressionAndEquipmentBoundsIndependently() = runTest {
        val sanitized = sanitizer.sanitize(
            modelPlan("bench-press", suggestedWeightKg = 300.0),
            request(
                includeWorkoutData = true,
                equipmentMaxWeights = mapOf(EquipmentTag.BARBELL to 60.0)
            ).copy(recentWeightCaps = mapOf("bench-press" to 100.0))
        )!!

        val entry = sanitized.days.single().exercises.first { it.exerciseId == "bench-press" }
        val ai = requireNotNull(requireNotNull(entry.explanation).aiAdjustment)

        // Both the progression bound and the equipment ceiling constrained the value.
        assertTrue(ai.boundedByProgression)
        assertTrue(ai.cappedByEquipment)
        assertEquals(60.0, entry.suggestedWeightKg)
    }

    @Test
    fun recordsAnEquipmentCeilingThatDidNotBind() = runTest {
        val sanitized = sanitizer.sanitize(
            modelPlan("bench-press", suggestedWeightKg = 40.0),
            request(
                includeWorkoutData = true,
                equipmentMaxWeights = mapOf(EquipmentTag.BARBELL to 200.0)
            )
        )!!

        val entry = sanitized.days.single().exercises.first { it.exerciseId == "bench-press" }
        val ai = requireNotNull(requireNotNull(entry.explanation).aiAdjustment)

        assertEquals(200.0, ai.equipmentCeilingKg)
        assertFalse(ai.cappedByEquipment)
        assertEquals(40.0, entry.suggestedWeightKg)
    }

    @Test
    fun recordsAnEquipmentCeilingAppliedToAModelNumber() = runTest {
        val sanitized = sanitizer.sanitize(
            modelPlan("bench-press", suggestedWeightKg = 100.0),
            request(
                includeWorkoutData = true,
                equipmentMaxWeights = mapOf(EquipmentTag.BARBELL to 60.0)
            )
        )!!

        val entry = sanitized.days.single().exercises.first { it.exerciseId == "bench-press" }
        val explanation = requireNotNull(entry.explanation)
        val ai = requireNotNull(explanation.aiAdjustment)

        assertEquals(60.0, entry.suggestedWeightKg)
        assertTrue(ai.cappedByEquipment)
        assertFalse(ai.boundedByProgression)
        assertNull(explanation.conversion)
    }

    @Test
    fun recordsWhyAModelNumberWasNotKept() = runTest {
        val bodyweight = sanitizer.sanitize(
            WeeklyPlan(
                engine = PlannerEngineId.GEMINI_API,
                days = listOf(dayOf(0, listOf("ab-roll", "bench-press")))
            ),
            request(includeWorkoutData = true)
        )!!
        assertEquals(
            LoadUnavailableReason.NOT_LOAD_TRACKED,
            bodyweight.days.single().exercises
                .first { it.exerciseId == "ab-roll" }.explanation!!.unavailableReason
        )

        val notShared = sanitizer.sanitize(
            modelPlan("bench-press", suggestedWeightKg = 80.0),
            request()
        )!!
        assertEquals(
            LoadUnavailableReason.AI_DATA_NOT_SHARED,
            notShared.days.single().exercises
                .first { it.exerciseId == "bench-press" }.explanation!!.unavailableReason
        )

        val omitted = sanitizer.sanitize(
            planOf(listOf("bench-press", "lateral-raise")),
            request(includeWorkoutData = true)
        )!!
        assertEquals(
            LoadUnavailableReason.AI_PROPOSAL_OMITTED,
            omitted.days.single().exercises
                .first { it.exerciseId == "bench-press" }.explanation!!.unavailableReason
        )

        val rejected = sanitizer.sanitize(
            modelPlan("bench-press", suggestedWeightKg = 2_000.0),
            request(includeWorkoutData = true)
        )!!
        val rejectedEntry = rejected.days.single().exercises
            .first { it.exerciseId == "bench-press" }
        val rejectedExplanation = requireNotNull(rejectedEntry.explanation)
        assertEquals(
            LoadUnavailableReason.AI_PROPOSAL_REJECTED,
            rejectedExplanation.unavailableReason
        )
        // The rejected number is still recorded as the model's raw proposal.
        val rejectedAi = requireNotNull(rejectedExplanation.aiAdjustment)
        assertEquals(2_000.0, rejectedAi.proposedKg)
        assertFalse(rejectedAi.proposedAccepted)
    }

    @Test
    fun marksTheSanitizedPlanAsAiGenerated() = runTest {
        val sanitized = sanitizer.sanitize(
            planOf(listOf("bench-press", "lateral-raise")),
            request()
        )!!

        assertEquals(PlanAttribution.AI_GENERATED, sanitized.explanation?.attribution)
        assertEquals(PlannerEngineId.LOCAL_LLM, sanitized.explanation?.engine)
    }

    /** A one-day model plan with a proposed weight on one exercise and a second to meet the floor. */
    private fun modelPlan(exerciseId: String, suggestedWeightKg: Double) = WeeklyPlan(
        engine = PlannerEngineId.GEMINI_API,
        days = listOf(
            WorkoutDay(
                dayIndex = 0,
                focus = SplitFocus.FULL_BODY,
                exercises = listOf(
                    PlannedExercise(
                        exerciseId = exerciseId,
                        sets = 3,
                        reps = 8,
                        suggestedWeightKg = suggestedWeightKg
                    ),
                    PlannedExercise("lateral-raise", sets = 3, reps = 8)
                )
            )
        )
    )

    private fun dayOf(
        index: Int,
        exerciseIds: List<String>,
        focus: SplitFocus = SplitFocus.FULL_BODY
    ) = WorkoutDay(
        dayIndex = index,
        focus = focus,
        exercises = exerciseIds.map { PlannedExercise(it, sets = 3, reps = 8) }
    )

    private fun request(
        daysPerWeek: Int = 1,
        goal: TrainingGoal = TrainingGoal.BALANCED,
        setsPerExercise: Int = goal.defaultSets,
        accessorySetsPerExercise: Int = goal.accessorySets,
        includeWorkoutData: Boolean = false,
        isDeload: Boolean = false,
        suggestedAddedLoadsKg: Map<String, Double> = emptyMap(),
        availableEquipment: Set<EquipmentTag> = setOf(EquipmentTag.BARBELL),
        equipmentMaxWeights: Map<EquipmentTag, Double> = emptyMap(),
        excludedExerciseIds: Set<String> = emptySet()
    ) = PlanRequest(
        daysPerWeek = daysPerWeek,
        availableEquipment = availableEquipment,
        muscleFatigue = emptyMap(),
        nowMillis = 0L,
        goal = goal,
        setsPerExercise = setsPerExercise,
        accessorySetsPerExercise = accessorySetsPerExercise,
        equipmentMaxWeights = equipmentMaxWeights,
        includeWorkoutData = includeWorkoutData,
        isDeload = isDeload,
        suggestedAddedLoadsKg = suggestedAddedLoadsKg,
        excludedExerciseIds = excludedExerciseIds
    )

    private object FakeCatalog : ExerciseCatalog {
        override suspend fun all(): List<Exercise> = listOf(
            exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, EquipmentTag.BARBELL),
            exercise("overhead-press", MovementPattern.VERTICAL_PUSH, EquipmentTag.BARBELL),
            exercise("barbell-row", MovementPattern.HORIZONTAL_PULL, EquipmentTag.BARBELL),
            Exercise(
                id = "single-arm-cable-crossover",
                name = "Single-Arm Cable Crossover",
                requiredEquipment = setOf(EquipmentTag.CABLE_MACHINE),
                primaryMuscles = setOf(MuscleGroup.CHEST_UPPER, MuscleGroup.CHEST_LOWER),
                movementPattern = MovementPattern.CHEST_FLY,
                isUnilateral = true,
                involvements = mapOf(
                    MuscleGroup.CHEST_UPPER to 0.7,
                    MuscleGroup.CHEST_LOWER to 0.7
                )
            ),
            exercise("lateral-raise", MovementPattern.SHOULDER_ISOLATION, EquipmentTag.BARBELL),
            exercise("dumbbell-curl", MovementPattern.BICEPS_ISOLATION, EquipmentTag.DUMBBELL),
            exercise(
                "ab-roll",
                MovementPattern.CORE,
                EquipmentTag.BODYWEIGHT,
                loadCapability = ExerciseLoadCapability.BODYWEIGHT_ONLY
            )
        )

        private fun exercise(
            id: String,
            pattern: MovementPattern,
            equipment: EquipmentTag,
            loadCapability: ExerciseLoadCapability = ExerciseLoadCapability.EXTERNAL
        ) = Exercise(
            id = id,
            name = id,
            requiredEquipment = setOf(equipment),
            primaryMuscles = setOf(MuscleGroup.CHEST_UPPER),
            movementPattern = pattern,
            loadCapability = loadCapability
        )
    }
}
