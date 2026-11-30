package com.hydrafit.app.core.domain.engine

import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.equipment.ExercisePreference
import com.hydrafit.app.core.domain.equipment.MovementPattern
import com.hydrafit.app.core.domain.fatigue.FatigueCalculator
import com.hydrafit.app.core.domain.fatigue.FatigueReplayFixture
import com.hydrafit.app.core.domain.fatigue.LoggedSet
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.fatigue.MuscleTarget
import com.hydrafit.app.core.domain.routine.PrescriptionBounds
import com.hydrafit.app.core.domain.workout.LoadKind
import kotlin.math.nextDown
import kotlin.math.nextUp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeterministicWorkoutPlannerEngineTest {

    private val engine = DeterministicWorkoutPlannerEngine(EmptyCatalog)
    private val everything = setOf(
        EquipmentTag.BARBELL,
        EquipmentTag.DUMBBELL,
        EquipmentTag.BENCH,
        EquipmentTag.PULL_UP_BAR
    )

    @Test
    fun reportsDeterministicEngineId() {
        val plan = engine.plan(request(daysPerWeek = 2), catalog())

        assertEquals(PlannerEngineId.DETERMINISTIC, plan.engine)
    }

    @Test
    fun producesRequestedNumberOfDays() {
        val plan = engine.plan(request(daysPerWeek = 4, equipment = everything), catalog())

        assertEquals(4, plan.days.size)
        assertEquals(listOf(0, 1, 2, 3), plan.days.map { it.dayIndex })
    }

    @Test
    fun rejectsDaysOutsideSupportedRange() {
        assertFailsWith<IllegalArgumentException> {
            engine.plan(request(daysPerWeek = 1), catalog())
        }
        assertFailsWith<IllegalArgumentException> {
            engine.plan(request(daysPerWeek = 7), catalog())
        }
    }

    @Test
    fun rejectsSetsOutsideSupportedRange() {
        assertFailsWith<IllegalArgumentException> {
            engine.plan(request(daysPerWeek = 2, setsPerExercise = 0), catalog())
        }
        assertFailsWith<IllegalArgumentException> {
            engine.plan(request(daysPerWeek = 2, setsPerExercise = 9), catalog())
        }
    }

    @Test
    fun rejectsAccessorySetsOutsideSupportedRange() {
        assertFailsWith<IllegalArgumentException> {
            engine.plan(request(daysPerWeek = 2, accessorySetsPerExercise = 0), catalog())
        }
        assertFailsWith<IllegalArgumentException> {
            engine.plan(request(daysPerWeek = 2, accessorySetsPerExercise = 9), catalog())
        }
    }

    @Test
    fun autoSelectsFullBodyForTwoOrThreeDays() {
        val focuses = engine.plan(request(daysPerWeek = 2), catalog()).days.map { it.focus }

        assertEquals(listOf(SplitFocus.FULL_BODY, SplitFocus.FULL_BODY), focuses)
    }

    @Test
    fun autoSelectsUpperLowerForFourDays() {
        val focuses = engine.plan(request(daysPerWeek = 4), catalog()).days.map { it.focus }

        assertEquals(
            listOf(SplitFocus.UPPER, SplitFocus.LOWER, SplitFocus.UPPER, SplitFocus.LOWER),
            focuses
        )
    }

    @Test
    fun autoSelectsUpperLowerThenPushPullLegsForFiveDays() {
        val focuses = engine.plan(request(daysPerWeek = 5), catalog()).days.map { it.focus }

        assertEquals(
            listOf(
                SplitFocus.UPPER,
                SplitFocus.LOWER,
                SplitFocus.PUSH,
                SplitFocus.PULL,
                SplitFocus.LEGS
            ),
            focuses
        )
    }

    @Test
    fun explicitPreferenceOverridesAutoSelection() {
        val focuses = engine
            .plan(request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS), catalog())
            .days
            .map { it.focus }

        assertEquals(listOf(SplitFocus.PUSH, SplitFocus.PULL, SplitFocus.LEGS), focuses)
    }

    @Test
    fun excludesExercisesWhoseEquipmentIsUnavailable() {
        val exercises = listOf(
            exercise("squat", MovementPattern.SQUAT, required = setOf(EquipmentTag.BARBELL)),
            exercise("goblet-squat", MovementPattern.SQUAT, required = setOf(EquipmentTag.DUMBBELL))
        )

        val plan = engine.plan(
            request(daysPerWeek = 2, equipment = setOf(EquipmentTag.DUMBBELL)),
            exercises
        )

        val plannedIds = plan.days.flatMap { day -> day.exercises.map { it.exerciseId } }.toSet()
        assertEquals(setOf("goblet-squat"), plannedIds)
    }

    @Test
    fun prefersBarbellBenchWhenAvailable() {
        val exercises = listOf(
            exercise(
                "barbell-bench-press",
                MovementPattern.HORIZONTAL_PUSH,
                MuscleGroup.CHEST_UPPER,
                setOf(EquipmentTag.BARBELL, EquipmentTag.BENCH)
            ),
            exercise(
                "dumbbell-bench-press",
                MovementPattern.HORIZONTAL_PUSH,
                MuscleGroup.CHEST_UPPER,
                setOf(EquipmentTag.DUMBBELL, EquipmentTag.BENCH)
            ),
            exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        )

        val plan = engine.plan(request(daysPerWeek = 2, equipment = everything), exercises)

        val pushIds = plan.days.flatMap { it.exercises.map { it.exerciseId } }
        assertTrue("barbell-bench-press" in pushIds)
    }

    @Test
    fun prefersDumbbellBenchWhenBarbellIsUnavailable() {
        val exercises = listOf(
            exercise(
                "barbell-bench-press",
                MovementPattern.HORIZONTAL_PUSH,
                MuscleGroup.CHEST_UPPER,
                setOf(EquipmentTag.BARBELL, EquipmentTag.BENCH)
            ),
            exercise(
                "dumbbell-bench-press",
                MovementPattern.HORIZONTAL_PUSH,
                MuscleGroup.CHEST_UPPER,
                setOf(EquipmentTag.DUMBBELL, EquipmentTag.BENCH)
            )
        )

        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                equipment = setOf(EquipmentTag.DUMBBELL, EquipmentTag.BENCH)
            ),
            exercises
        )

        val pushIds = plan.days.flatMap { it.exercises.map { it.exerciseId } }
        assertTrue("dumbbell-bench-press" in pushIds)
    }

    @Test
    fun fallsBackToBodyweightWhenNothingElseIsAvailable() {
        val exercises = listOf(
            exercise(
                "barbell-bench-press",
                MovementPattern.HORIZONTAL_PUSH,
                MuscleGroup.CHEST_UPPER,
                setOf(EquipmentTag.BARBELL, EquipmentTag.BENCH)
            ),
            exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        )

        val plan = engine.plan(request(daysPerWeek = 2, equipment = emptySet()), exercises)

        // The only available compound is repeated on the second day rather than dropping the slot.
        val pushIds = plan.days.flatMap { it.exercises.map { it.exerciseId } }
        assertEquals(listOf("push-up", "push-up"), pushIds)
    }

    @Test
    fun defersTrapsFromWeeklyVolumeDeficitTargeting() {
        // A trapezius-only accessory has no weekly-volume deficit of its own (TRAPS is excluded from
        // planner targeting, since it overlaps UPPER_BACK), so it is not pulled in to chase volume.
        val trapsOnly = Exercise(
            id = "shrug",
            name = "shrug",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.TRAPS),
            movementPattern = MovementPattern.SHOULDER_ISOLATION,
            involvements = mapOf(MuscleGroup.TRAPS to 1.0)
        )

        val plan = engine.plan(
            request(daysPerWeek = 2, equipment = everything),
            richCatalog() + trapsOnly
        )
        val ids = plan.days.flatMap { it.exercises.map { it.exerciseId } }

        assertFalse("shrug" in ids)
    }

    @Test
    fun chestFlyIsSelectableOnAPushDay() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS, equipment = everything),
            listOf(exercise("fly", MovementPattern.CHEST_FLY, MuscleGroup.CHEST_UPPER))
        )

        val pushIds = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.map { it.exerciseId }
        assertTrue("fly" in pushIds, "pushIds=$pushIds")
    }

    @Test
    fun p7FlatBenchCableFlyIsReachableWithItsRequiredEquipment() {
        val p7Fly = Exercise(
            id = "flat-bench-cable-fly",
            name = "Flat Bench Cable Fly",
            requiredEquipment = setOf(EquipmentTag.CABLE_MACHINE, EquipmentTag.BENCH),
            primaryMuscles = setOf(MuscleGroup.CHEST_UPPER, MuscleGroup.CHEST_LOWER),
            movementPattern = MovementPattern.CHEST_FLY,
            involvements = mapOf(
                MuscleGroup.CHEST_UPPER to 0.7,
                MuscleGroup.CHEST_LOWER to 0.7
            )
        )
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                equipment = setOf(EquipmentTag.CABLE_MACHINE, EquipmentTag.BENCH)
            ),
            listOf(p7Fly)
        )

        val pushIds = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.map { it.exerciseId }
        assertTrue("flat-bench-cable-fly" in pushIds, "pushIds=$pushIds")
    }

    @Test
    fun lungeIsSelectableOnALegsDay() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS, equipment = everything),
            listOf(exercise("lunge", MovementPattern.LUNGE, MuscleGroup.QUADS))
        )

        val legsIds = plan.days.first { it.focus == SplitFocus.LEGS }
            .exercises.map { it.exerciseId }
        assertTrue("lunge" in legsIds, "legsIds=$legsIds")
    }

    @Test
    fun shoulderIsolationIsSelectableOnAnUpperDay() {
        val plan = engine.plan(
            request(daysPerWeek = 4, split = SplitType.UPPER_LOWER, equipment = everything),
            listOf(exercise("lateral", MovementPattern.SHOULDER_ISOLATION, MuscleGroup.SIDE_DELTS))
        )

        val upperIds = plan.days.first { it.focus == SplitFocus.UPPER }
            .exercises.map { it.exerciseId }
        assertTrue("lateral" in upperIds, "upperIds=$upperIds")
    }

    @Test
    fun neverRepeatsAPatternWithinADay() {
        val exercises = listOf(
            exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
            exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        )

        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS, equipment = everything),
            exercises
        )

        val pushDay = plan.days.first { it.focus == SplitFocus.PUSH }
        assertEquals(listOf("bench-press"), pushDay.exercises.map { it.exerciseId })
    }

    @Test
    fun fullBodyDaysUseDifferentTemplates() {
        val plan = engine.plan(
            request(daysPerWeek = 3, equipment = everything),
            catalog()
        )

        val idsByDay = plan.days.map { day -> day.exercises.map { it.exerciseId } }
        assertTrue(idsByDay[0].isNotEmpty())
        assertTrue(idsByDay[0] != idsByDay[1])
        assertTrue(idsByDay[1] != idsByDay[2])
    }

    @Test
    fun prefersExercisesWhosePrimaryMusclesAreLessFatigued() {
        val exercises = listOf(
            exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
            exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_LOWER)
        )

        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.6)
            ),
            exercises
        )

        val pushIds = plan.days.first {
            it.focus == SplitFocus.PUSH
        }.exercises.map { it.exerciseId }
        assertEquals(listOf("push-up"), pushIds)
    }

    @Test
    fun prefersAFreshAlternativeOverASorePreferredEquipment() {
        val exercises = listOf(
            exercise(
                "barbell-bench-press",
                MovementPattern.HORIZONTAL_PUSH,
                MuscleGroup.CHEST_UPPER,
                setOf(EquipmentTag.BARBELL, EquipmentTag.BENCH)
            ),
            exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_LOWER)
        )

        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                equipment = everything,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.6)
            ),
            exercises
        )

        val pushIds = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.map { it.exerciseId }
        assertEquals(listOf("push-up"), pushIds)
    }

    @Test
    fun rotatesAwayFromThePreviousAcceptedExerciseWhenAnEquivalentExists() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                recentExerciseIdsByPattern = mapOf(
                    MovementPattern.HORIZONTAL_PUSH to setOf("bench-press")
                )
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
                exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val pushIds = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.map { it.exerciseId }
        assertEquals(listOf("push-up"), pushIds)
    }

    @Test
    fun repeatsThePreviousExerciseWhenNoEquivalentAlternativeExists() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                recentExerciseIdsByPattern = mapOf(
                    MovementPattern.HORIZONTAL_PUSH to setOf("bench-press")
                )
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val pushIds = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.map { it.exerciseId }
        assertEquals(listOf("bench-press"), pushIds)
    }

    @Test
    fun prefersFreshCompoundsAcrossDaysBeforeRepeatingOne() {
        val plan = engine.plan(
            request(daysPerWeek = 3),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
                exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val horizontalPushes = plan.days
            .flatMap { day -> day.exercises.map { it.exerciseId } }
            .filter { it == "bench-press" || it == "push-up" }
        // Fresh alternatives are exhausted before any compound repeats.
        assertEquals(3, horizontalPushes.size)
        assertEquals(setOf("bench-press", "push-up"), horizontalPushes.distinct().toSet())
    }

    @Test
    fun repeatsACompoundWhenNoAlternativeExists() {
        val plan = engine.plan(
            request(daysPerWeek = 3),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val appearances = plan.days.sumOf { day ->
            day.exercises.count { it.exerciseId == "bench-press" }
        }
        assertEquals(3, appearances)
    }

    @Test
    fun skipsExercisesAboveTheFatigueSkipThreshold() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.9)
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val pushDay = plan.days.first { it.focus == SplitFocus.PUSH }
        assertTrue(pushDay.exercises.isEmpty())
    }

    @Test
    fun picksTheNextCandidateWhenTheTopRankedOneIsSore() {
        // "sore" has the lower weighted fatigue (0.7 x 0.85 = 0.595) so it sorts first, but its raw
        // targeted fatigue (0.85) is above the skip threshold. "fresh" is heavier-weighted (1.0 x 0.7
        // = 0.70) but its raw targeted fatigue (0.70) is below the threshold, so it must be picked.
        val sore = Exercise(
            id = "sore-push",
            name = "sore-push",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.CHEST_UPPER),
            movementPattern = MovementPattern.HORIZONTAL_PUSH,
            involvements = mapOf(MuscleGroup.CHEST_UPPER to 0.7)
        )
        val fresh = Exercise(
            id = "fresh-push",
            name = "fresh-push",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.TRICEPS),
            movementPattern = MovementPattern.HORIZONTAL_PUSH,
            involvements = mapOf(MuscleGroup.TRICEPS to 1.0)
        )
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.85, MuscleGroup.TRICEPS to 0.7)
            ),
            listOf(sore, fresh)
        )

        val push = plan.days.first { it.focus == SplitFocus.PUSH }

        assertEquals("fresh-push", push.exercises.singleOrNull()?.exerciseId)
    }

    @Test
    fun reducesSetsWhenAPrimaryMuscleIsFatigued() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.7),
                setsPerExercise = 4
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val planned = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()
        assertEquals(3, planned.sets)
    }

    @Test
    fun reductionAndSkipBoundariesUseUnroundedScores() {
        for ((fatigue, expectedSets) in listOf(
            0.65.nextDown() to 4,
            0.65 to 3,
            0.65.nextUp() to 3,
            0.80.nextDown() to 3,
            0.80 to null,
            0.80.nextUp() to null
        )) {
            val plan = engine.plan(
                request(
                    daysPerWeek = 3,
                    split = SplitType.PUSH_PULL_LEGS,
                    fatigue = mapOf(MuscleGroup.CHEST_UPPER to fatigue),
                    setsPerExercise = 4
                ),
                listOf(
                    exercise(
                        "bench-press",
                        MovementPattern.HORIZONTAL_PUSH,
                        MuscleGroup.CHEST_UPPER
                    )
                )
            )
            val picks = plan.days.first { it.focus == SplitFocus.PUSH }.exercises
            assertEquals(expectedSets, picks.singleOrNull()?.sets, "fatigue=$fatigue")
        }
    }

    @Test
    fun targetedInvolvementBoundaryUsesRawMaximumFatigue() {
        for ((weight, fatigue, expectedSets) in listOf(
            Triple(0.7.nextDown(), 0.8, 4),
            Triple(0.7, 0.65, 3),
            Triple(0.7, 0.8, null)
        )) {
            val candidate = exercise(
                "bench",
                MovementPattern.HORIZONTAL_PUSH,
                MuscleGroup.CHEST_UPPER
            )
                .copy(
                    involvements = mapOf(
                        MuscleGroup.CHEST_UPPER to 1.0,
                        MuscleGroup.SIDE_DELTS to weight
                    )
                )
            val plan = engine.plan(
                request(
                    daysPerWeek = 3,
                    split = SplitType.PUSH_PULL_LEGS,
                    fatigue = mapOf(
                        MuscleGroup.CHEST_UPPER to 0.1,
                        MuscleGroup.SIDE_DELTS to fatigue
                    ),
                    setsPerExercise = 4
                ),
                listOf(candidate)
            )
            val picks = plan.days.first { it.focus == SplitFocus.PUSH }.exercises
            assertEquals(expectedSets, picks.singleOrNull()?.sets)
        }
    }

    @Test
    fun replayBackExerciseIsReducedAtPeakButNotAtEvaluationAfterTheSplitReBaseline() {
        val calculator = FatigueCalculator()
        // With BACK split (LATS 0.50 / UPPER_BACK 0.35 / LOWER_BACK 0.15) the LATS peak is
        // ~0.6938 (>= 0.65 reduce, < 0.80 skip) and the evaluation is ~0.5487 (no reduction), so
        // this fixture no longer demonstrates the skip threshold.
        for ((instant, expectedSets) in listOf(
            FatigueReplayFixture.EVALUATION_MILLIS to 4,
            FatigueReplayFixture.PEAK_MILLIS to 3
        )) {
            val plan = engine.plan(
                request(
                    daysPerWeek = 3,
                    split = SplitType.PUSH_PULL_LEGS,
                    fatigue = calculator.calculate(FatigueReplayFixture.sets, instant),
                    setsPerExercise = 4
                ),
                listOf(exercise("row", MovementPattern.HORIZONTAL_PULL, MuscleGroup.LATS))
            )
            val picks = plan.days.first { it.focus == SplitFocus.PULL }.exercises
            assertEquals(expectedSets, picks.singleOrNull()?.sets)
        }
    }

    @Test
    fun candidateOrderingUsesTheNewNonlinearScoresAndMaximumWeightedInvolvement() {
        val sets = List(12) {
            LoggedSet(0L, listOf(MuscleTarget(MuscleGroup.CHEST_UPPER, 1.0)), reps = 8)
        } + List(8) {
            LoggedSet(0L, listOf(MuscleTarget(MuscleGroup.SIDE_DELTS, 1.0)), reps = 8)
        }
        val chest = exercise(
            "chest",
            MovementPattern.HORIZONTAL_PUSH,
            MuscleGroup.CHEST_UPPER
        ).copy(
            involvements = mapOf(MuscleGroup.CHEST_UPPER to 0.7, MuscleGroup.SIDE_DELTS to 0.3)
        )
        val shoulders = exercise(
            "shoulders",
            MovementPattern.HORIZONTAL_PUSH,
            MuscleGroup.SIDE_DELTS
        ).copy(involvements = mapOf(MuscleGroup.SIDE_DELTS to 1.0))
        val target = WeeklyVolumeTargets.forGoal(TrainingGoal.BALANCED)
        // Both muscles at target so the deficits tie and the maximum weighted involvement decides.
        val atTarget = MuscleGroup.entries.associateWith { target.targetSets }
        for (candidates in listOf(listOf(chest, shoulders), listOf(shoulders, chest))) {
            val ranked = engine.rankCandidates(
                candidates = candidates,
                fatigue = FatigueCalculator().calculate(sets, 0L),
                weekUsed = emptySet(),
                recentExerciseIdsByPattern = emptyMap(),
                weeklyVolume = atTarget,
                target = target
            )
            // max(0.7 × 2/3, 0.3 × 4/7) < 4/7, so chest outranks shoulders on weighted fatigue.
            assertEquals("chest", ranked.first().id)
        }
    }

    @Test
    fun honorsRequestedSetsCount() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS, setsPerExercise = 5),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val planned = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()
        assertEquals(5, planned.sets)
    }

    @Test
    fun usesCompoundRepsForCompoundPatternsAndHigherRepsForIsolation() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
                exercise("pushdown", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
            )
        )

        val push = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.associateBy {
            it.exerciseId
        }
        assertEquals(
            DeterministicWorkoutPlannerEngine.COMPOUND_REPS,
            push.getValue("bench-press").reps
        )
        assertEquals(
            DeterministicWorkoutPlannerEngine.ISOLATION_REPS,
            push.getValue("pushdown").reps
        )
    }

    @Test
    fun appliesGoalSpecificRepTargetsAndDefaultSets() {
        TrainingGoal.entries.forEach { goal ->
            val plan = engine.plan(
                request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS, goal = goal),
                listOf(
                    exercise(
                        "bench-press",
                        MovementPattern.HORIZONTAL_PUSH,
                        MuscleGroup.CHEST_UPPER
                    ),
                    exercise("pushdown", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
                )
            )
            val push = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.associateBy {
                it.exerciseId
            }

            assertEquals(goal.defaultSets, push.getValue("bench-press").sets)
            assertEquals(goal.compoundReps, push.getValue("bench-press").reps)
            // Direct arm work uses the accessory count, raised only as far as the split's arm slots
            // need to reach the weekly arm target.
            val focuses = listOf(SplitFocus.PUSH, SplitFocus.PULL, SplitFocus.LEGS)
            assertEquals(
                DirectArmCoverage.setsPerArmExercise(
                    MuscleGroup.TRICEPS,
                    focuses,
                    DirectArmCoverage.targetSetsPerMuscle(3, goal),
                    goal.accessorySets
                ),
                push.getValue("pushdown").sets
            )
            assertEquals(goal.isolationReps, push.getValue("pushdown").reps)
        }
    }

    @Test
    fun usesTheAccessorySetCountForAccessorySlotsOnly() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                setsPerExercise = 5,
                accessorySetsPerExercise = 2
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
                exercise("lateral", MovementPattern.SHOULDER_ISOLATION, MuscleGroup.SIDE_DELTS)
            )
        )
        val push = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.associateBy {
            it.exerciseId
        }

        assertEquals(5, push.getValue("bench-press").sets)
        assertEquals(2, push.getValue("lateral").sets)
    }

    @Test
    fun doubleProgressionSetsTheWeeksRepsHoldsTheLoadAndAttachesTheGoalRange() {
        val exercises = listOf(
            exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
            exercise("pushdown", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
        )
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS).copy(
                // Last week: the bench target was met at 7 reps, the pushdown at the top of 10-12.
                repProgressions = mapOf(
                    "bench-press" to
                        RepProgressionHistory(7, 60.0, ProgressionExposureOutcome.SUCCESS),
                    "pushdown" to
                        RepProgressionHistory(12, 20.0, ProgressionExposureOutcome.SUCCESS)
                )
            ),
            exercises
        )
        val push = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.associateBy {
            it.exerciseId
        }
        val bench = push.getValue("bench-press")
        assertEquals(8, bench.reps)
        assertEquals(60.0, bench.suggestedWeightKg)
        assertEquals(
            SlotProgressionPolicy(minReps = 6, maxReps = 8, incrementKg = 2.5),
            bench.progressionPolicy
        )
        assertEquals(RepProgressionStep.ADD_REP, bench.explanation?.repProgression?.step)
        val pushdown = push.getValue("pushdown")
        assertEquals(10, pushdown.reps)
        assertEquals(22.5, pushdown.suggestedWeightKg)
        assertEquals(RepProgressionStep.STEP_LOAD, pushdown.explanation?.repProgression?.step)
    }

    @Test
    fun aSingleSideCompoundUsesThePerSideRangeAndRestartsAnOldTargetOutsideIt() {
        val lunge = exercise("barbell-lunge", MovementPattern.LUNGE, MuscleGroup.QUADS)
            .copy(isUnilateral = true)
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                goal = TrainingGoal.HYPERTROPHY
            ).copy(
                // A target from the old 8-12 range sits above the new per-side 6-10 range.
                repProgressions = mapOf(
                    "barbell-lunge" to
                        RepProgressionHistory(12, 40.0, ProgressionExposureOutcome.SUCCESS)
                )
            ),
            listOf(lunge)
        )
        val slot = plan.days.flatMap { it.exercises }.first { it.exerciseId == "barbell-lunge" }
        assertEquals(6, slot.reps)
        assertEquals(
            SlotProgressionPolicy(minReps = 6, maxReps = 10, incrementKg = 2.5),
            slot.progressionPolicy
        )
        assertEquals(RepProgressionStep.FIRST, slot.explanation?.repProgression?.step)
    }

    @Test
    fun aDirectArmExerciseGetsOnlyTheSetsItsSplitNeedsForTheArmTarget() {
        val exercises = listOf(
            exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
            exercise("pushdown", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
        )
        fun pushdownSets(goal: TrainingGoal, accessory: Int, days: Int = 3) = engine.plan(
            request(
                daysPerWeek = days,
                split = SplitType.PUSH_PULL_LEGS,
                goal = goal,
                accessorySetsPerExercise = accessory
            ),
            exercises
        ).days.first { it.focus == SplitFocus.PUSH }.exercises
            .first { it.exerciseId == "pushdown" }.sets

        // One push day holds two triceps slots: a 6-set target needs 3 sets each at a selection of 2.
        assertEquals(3, pushdownSets(TrainingGoal.HYPERTROPHY, accessory = 2))
        // A higher selection is never lowered.
        assertEquals(4, pushdownSets(TrainingGoal.STRENGTH, accessory = 4))
        // Endurance's 4-set target needs 2 sets across those two slots.
        assertEquals(2, pushdownSets(TrainingGoal.ENDURANCE, accessory = 1))
        // Two push days hold four slots, so an 8-set target keeps the selected 2 sets.
        assertEquals(2, pushdownSets(TrainingGoal.HYPERTROPHY, accessory = 2, days = 6))
    }

    @Test
    fun everyIsolationExerciseIsUsedBeforeAnyIsRepeatedDuringTheWeek() {
        val lowerIsolations = listOf(
            exercise("adduct-1", MovementPattern.LEG_ISOLATION, MuscleGroup.ADDUCTORS),
            exercise("adduct-2", MovementPattern.LEG_ISOLATION, MuscleGroup.ADDUCTORS),
            exercise("adduct-3", MovementPattern.LEG_ISOLATION, MuscleGroup.ADDUCTORS),
            exercise("calf", MovementPattern.CALF_RAISE, MuscleGroup.CALVES),
            exercise("plank", MovementPattern.CORE, MuscleGroup.ABS),
            exercise("leg-curl", MovementPattern.LEG_ISOLATION, MuscleGroup.HAMSTRINGS)
        )
        val exercises = richCatalog().filter { it.movementPattern.isCompound } + lowerIsolations

        val plan = engine.plan(request(daysPerWeek = 4, equipment = everything), exercises)

        val lowerIds = plan.days.filter { it.focus == SplitFocus.LOWER }
            .flatMap { day -> day.exercises.map { it.exerciseId } }
            .filter { it in lowerIsolations.map { exercise -> exercise.id } }
        // An exercise repeats only when no unused exercise trains the same muscle: the sole leg
        // curl, calf raise and plank may come back, but a second adductor exercise is used before
        // the first one repeats.
        val muscleOf = lowerIsolations.associate { it.id to it.primaryMuscles.single() }
        val repeated = lowerIds.groupingBy { it }.eachCount().filterValues { it > 1 }.keys
        val unused = lowerIsolations.map { it.id }.toSet() - lowerIds.toSet()
        repeated.forEach { id ->
            assertTrue(
                unused.none { muscleOf.getValue(it) == muscleOf.getValue(id) },
                "ids=$lowerIds repeated=$id unused=$unused"
            )
        }
        assertTrue(lowerIds.contains("leg-curl"), "ids=$lowerIds")
    }

    @Test
    fun anIsolationExerciseRepeatsWhenItIsTheOnlyOneLeft() {
        val plan = engine.plan(request(daysPerWeek = 4, equipment = everything), richCatalog())

        val curlDays = plan.days.count { day -> day.exercises.any { it.exerciseId == "curl" } }
        assertTrue(curlDays >= 2, "the only biceps exercise should still fill both upper days")
    }

    @Test
    fun aPreferredIsolationExerciseIsNotTreatedAsStaleWhenItRepeats() {
        val exercises = richCatalog() + exercise(
            "pushdown-2",
            MovementPattern.TRICEPS_ISOLATION,
            MuscleGroup.TRICEPS
        )

        val plan = engine.plan(
            request(
                daysPerWeek = 4,
                equipment = everything,
                exercisePreferences = mapOf("pushdown" to ExercisePreference.PREFER)
            ),
            exercises
        )

        val pushdownDays = plan.days.count { day ->
            day.exercises.any { it.exerciseId == "pushdown" }
        }
        assertEquals(2, pushdownDays)
    }

    @Test
    fun aPressIsChosenForItsChestWorkNotForOneHighTricepsWeight() {
        val closeGrip = exercise("close-grip", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.TRICEPS)
            .copy(
                involvements = mapOf(
                    MuscleGroup.TRICEPS to 1.0,
                    MuscleGroup.CHEST_UPPER to 0.5,
                    MuscleGroup.CHEST_LOWER to 0.5
                )
            )
        val bench = exercise("a-bench", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            .copy(
                involvements = mapOf(
                    MuscleGroup.CHEST_UPPER to 0.7,
                    MuscleGroup.CHEST_LOWER to 0.7,
                    MuscleGroup.TRICEPS to 0.5
                )
            )
        // Listed after the bench alphabetically as well, so an ordinary tie would still pick the bench;
        // the close-grip press only wins under a single-muscle maximum, which is what this guards.
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS),
            listOf(closeGrip, bench)
        )

        val push = plan.days.first { it.focus == SplitFocus.PUSH }
        assertEquals("a-bench", push.exercises.first().exerciseId)
    }

    @Test
    fun aPullDayCanUseARearDeltIsolationInsteadOfOnlyRepeatingArms() {
        val exercises = richCatalog() + listOf(
            exercise("rear-delt", MovementPattern.SHOULDER_ISOLATION, MuscleGroup.REAR_DELTS),
            exercise("curl-2", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS)
        )

        val plan = engine.plan(
            request(daysPerWeek = 6, split = SplitType.PUSH_PULL_LEGS, equipment = everything),
            exercises
        )

        val pullIds = plan.days.filter { it.focus == SplitFocus.PULL }
            .flatMap { day -> day.exercises.map { it.exerciseId } }
        assertTrue("rear-delt" in pullIds, "pull ids=$pullIds")
    }

    @Test
    fun theDirectArmTargetGrowsWithTrainingFrequencyAndStaysLowForEndurance() {
        fun target(days: Int, goal: TrainingGoal) =
            DirectArmCoverage.targetSetsPerMuscle(days, goal)

        assertEquals(listOf(4, 6, 6, 8, 8), (2..6).map { target(it, TrainingGoal.HYPERTROPHY) })
        assertEquals(listOf(4, 6, 6, 8, 8), (2..6).map { target(it, TrainingGoal.STRENGTH) })
        assertEquals(listOf(4, 4, 4, 4, 4), (2..6).map { target(it, TrainingGoal.ENDURANCE) })
    }

    @Test
    fun derivesTheWorkingWeightFromTheOneRepMaxAtThePlannedReps() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                suggestedWeightsKg = mapOf("bench-press" to 82.5)
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
                exercise("push-up", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.single { it.exerciseId == "bench-press" }

        // Balanced compound at the default 3 sets -> 6 reps -> NSCA 85% x 0.9 buffer = 76.5%
        // 82.5 x 0.765 = 63.1125 -> nearest 2.5 = 62.5
        assertEquals(6, benchPress.reps)
        assertEquals(62.5, benchPress.suggestedWeightKg)
    }

    @Test
    fun usesTheProgressionAdjustedBoundForTheSameWorkingLoadConversionAsModelSanitization() {
        val progressedEstimate = 129.16666666666667
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                suggestedWeightsKg = mapOf("bench-press" to 150.0)
            ).copy(recentWeightCaps = mapOf("bench-press" to progressedEstimate)),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()

        // Balanced compound at six reps: 129.1667 × 0.765 = 98.8125 -> nearest 2.5 kg = 100 kg.
        assertEquals(100.0, benchPress.suggestedWeightKg)
    }

    @Test
    fun omitsAutomaticLoadWhenRecentEvidenceIsWithheld() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                suggestedWeightsKg = mapOf("bench-press" to 150.0)
            ).copy(withheldWeightExerciseIds = setOf("bench-press")),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()
        assertNull(benchPress.suggestedWeightKg)
    }

    @Test
    fun setOverrideChangesVolumeNotTheRepBand() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                setsPerExercise = 6,
                suggestedWeightsKg = mapOf("bench-press" to 100.0)
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()

        // The 6 sets carry the volume; reps stay at the goal's compound band (6).
        // 100 x intensity(6 reps) = 100 x 0.765 = 76.5 -> nearest 2.5 = 77.5
        assertEquals(6, benchPress.sets)
        assertEquals(TrainingGoal.BALANCED.compoundReps, benchPress.reps)
        assertEquals(77.5, benchPress.suggestedWeightKg)
    }

    @Test
    fun clampsTheSuggestedWeightToTheEquipmentMaximum() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                equipment = setOf(EquipmentTag.CABLE_MACHINE),
                suggestedWeightsKg = mapOf("cable-press" to 200.0),
                equipmentMaxWeights = mapOf(EquipmentTag.CABLE_MACHINE to 100.0)
            ),
            listOf(
                exercise(
                    "cable-press",
                    MovementPattern.HORIZONTAL_PUSH,
                    MuscleGroup.CHEST_UPPER,
                    setOf(EquipmentTag.CABLE_MACHINE)
                )
            )
        )

        val press = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.single { it.exerciseId == "cable-press" }

        // 200 -> 152.5 before the cap; the machine maxes at 100 kg.
        assertEquals(100.0, press.suggestedWeightKg)
    }

    @Test
    fun ordersCandidatesByWeightedFatigueWhenDeficitsTie() {
        val chestLeaning = Exercise(
            id = "chest",
            name = "chest",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.CHEST_UPPER),
            movementPattern = MovementPattern.HORIZONTAL_PUSH,
            involvements = mapOf(MuscleGroup.CHEST_UPPER to 0.7, MuscleGroup.SIDE_DELTS to 0.3)
        )
        val deltLeaning = Exercise(
            id = "delt",
            name = "delt",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.SIDE_DELTS),
            movementPattern = MovementPattern.HORIZONTAL_PUSH,
            involvements = mapOf(MuscleGroup.CHEST_LOWER to 0.7, MuscleGroup.SIDE_DELTS to 0.3)
        )
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.4, MuscleGroup.SIDE_DELTS to 0.1)
            ),
            listOf(chestLeaning, deltLeaning)
        )

        // Both presses train one chest muscle at 0.7, so their slot scores tie and weighted fatigue
        // breaks it: chest = max(0.7 x 0.4, 0.3 x 0.1) = 0.28; delt = max(0.3 x 0.1, 0) = 0.03.
        val push = plan.days.first { it.focus == SplitFocus.PUSH }
        assertEquals("delt", push.exercises.first().exerciseId)
    }

    @Test
    fun aLowWeightMuscleDoesNotTriggerTheSorenessSkip() {
        val exercise = Exercise(
            id = "bench",
            name = "bench",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.SIDE_DELTS),
            movementPattern = MovementPattern.HORIZONTAL_PUSH,
            involvements = mapOf(MuscleGroup.CHEST_UPPER to 1.0, MuscleGroup.SIDE_DELTS to 0.3)
        )
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                fatigue = mapOf(MuscleGroup.SIDE_DELTS to 0.9)
            ),
            listOf(exercise)
        )

        val push = plan.days.first { it.focus == SplitFocus.PUSH }

        // A 0.3-weight shoulder is below the 0.7 "targeted" threshold, so the sore shoulder does
        // not skip the exercise (only its 1.0 chest matters, and that is fresh).
        assertTrue(push.exercises.any { it.exerciseId == "bench" })
    }

    @Test
    fun omitsTheWeightWhenTheRequestHasNoOneRepMax() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()
        assertEquals(null, benchPress.suggestedWeightKg)
    }

    @Test
    fun doesNotGenerateLoadForABodyweightOnlyExerciseEvenWithABaseline() {
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                suggestedWeightsKg = mapOf("ab-roll" to 32.5)
            ),
            listOf(
                exercise(
                    "ab-roll",
                    MovementPattern.CORE,
                    MuscleGroup.ABS,
                    loadCapability = ExerciseLoadCapability.BODYWEIGHT_ONLY
                )
            )
        )

        val entry = plan.days.flatMap { it.exercises }.first { it.exerciseId == "ab-roll" }
        assertNull(entry.suggestedWeightKg)
        assertEquals(LoadKind.BODYWEIGHT, entry.loadKind)
        assertEquals(ExerciseLoadCapability.BODYWEIGHT_ONLY, entry.loadCapability)
    }

    @Test
    fun prescribesRecordedAddedLoadForABodyweightAddableExercise() {
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                suggestedAddedLoadsKg = mapOf("weighted-pull-up" to 10.0)
            ),
            listOf(
                exercise(
                    "weighted-pull-up",
                    MovementPattern.VERTICAL_PULL,
                    MuscleGroup.LATS,
                    loadCapability = ExerciseLoadCapability.BODYWEIGHT_ADDABLE
                )
            )
        )

        val entry = plan.days.flatMap { it.exercises }
            .first { it.exerciseId == "weighted-pull-up" }
        assertEquals(10.0, entry.suggestedWeightKg)
        assertEquals(LoadKind.ADDED, entry.loadKind)
        assertEquals(ExerciseLoadCapability.BODYWEIGHT_ADDABLE, entry.loadCapability)
    }

    @Test
    fun aBodyweightAddableExerciseWithoutRecordedAddedLoadStaysBodyweight() {
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                suggestedWeightsKg = mapOf("weighted-pull-up" to 100.0)
            ),
            listOf(
                exercise(
                    "weighted-pull-up",
                    MovementPattern.VERTICAL_PULL,
                    MuscleGroup.LATS,
                    loadCapability = ExerciseLoadCapability.BODYWEIGHT_ADDABLE
                )
            )
        )

        val entry = plan.days.flatMap { it.exercises }
            .first { it.exerciseId == "weighted-pull-up" }
        assertNull(entry.suggestedWeightKg)
        assertEquals(LoadKind.BODYWEIGHT, entry.loadKind)
    }

    @Test
    fun keepsTheGeneratedLoadForAnExternalExercise() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                suggestedWeightsKg = mapOf("bench-press" to 100.0)
            ),
            listOf(
                exercise(
                    "bench-press",
                    MovementPattern.HORIZONTAL_PUSH,
                    MuscleGroup.CHEST_UPPER,
                    loadCapability = ExerciseLoadCapability.EXTERNAL
                )
            )
        )

        val entry = plan.days.flatMap { it.exercises }.first { it.exerciseId == "bench-press" }
        assertTrue((entry.suggestedWeightKg ?: 0.0) > 0.0)
        assertEquals(LoadKind.EXTERNAL, entry.loadKind)
    }

    @Test
    fun deloadWeekReducesSetsAndWeight() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                setsPerExercise = 4,
                suggestedWeightsKg = mapOf("bench-press" to 100.0),
                isDeload = true
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()

        // 4 sets x 0.7 = 2.8 -> 3 sets; reps via volume-aware for 3 sets -> 6 (compound volume 18/3)
        assertEquals(3, benchPress.sets)
        // 100 x intensity(6 reps) x 0.8 = 100 x 0.765 x 0.8 = 61.2 -> nearest 2.5 = 60.0
        assertEquals(60.0, benchPress.suggestedWeightKg)
    }

    @Test
    fun aDeloadWeekStopsAddingExercisesOnceItsScaledVolumeTargetIsMet() {
        // Every exercise loads only the biceps, so the week's ledger reaches the scaled deload
        // target (0.7 x 11 = 7.7) well before the unscaled one (11). Without the scaling the
        // deload day keeps chasing the full target and fills to the six-exercise ceiling.
        val catalog = listOf(
            exercise("squat", MovementPattern.SQUAT, MuscleGroup.BICEPS),
            exercise("press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.BICEPS),
            exercise("row", MovementPattern.HORIZONTAL_PULL, MuscleGroup.BICEPS)
        ) + (1..8).map {
            exercise("curl-$it", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS)
        }
        fun firstDay(isDeload: Boolean) = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                isDeload = isDeload
            ),
            catalog
        ).days.first().exercises

        val normal = firstDay(isDeload = false)
        val deload = firstDay(isDeload = true)

        assertTrue(normal.size < PlannerExerciseCounts.TARGET_MAX_PER_DAY, "normal ${normal.size}")
        assertTrue(deload.size <= normal.size, "deload ${deload.size} vs normal ${normal.size}")
        assertTrue(deload.sumOf { it.sets } < normal.sumOf { it.sets })
    }

    @Test
    fun nonDeloadWeekIsUnchanged() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                setsPerExercise = 4,
                suggestedWeightsKg = mapOf("bench-press" to 100.0)
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.first { it.focus == SplitFocus.PUSH }.exercises.single()
        assertEquals(4, benchPress.sets)
        // 100 x intensity(6 reps) = 100 x 0.765 = 76.5 -> nearest 2.5 = 77.5
        assertEquals(77.5, benchPress.suggestedWeightKg)
    }

    @Test
    fun isDeterministicForTheSameInput() {
        val exercises = catalog()
        val request = request(
            daysPerWeek = 4,
            equipment = everything,
            recentExerciseIdsByPattern = mapOf(
                MovementPattern.HORIZONTAL_PUSH to setOf("bench-press")
            )
        )

        assertEquals(engine.plan(request, exercises), engine.plan(request, exercises))
    }

    @Test
    fun returnsDaysWithNoExercisesWhenNothingMatchesTheFocus() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS),
            listOf(exercise("plank", MovementPattern.CORE))
        )

        val byFocus = plan.days.associateBy { it.focus }
        assertTrue(byFocus.getValue(SplitFocus.PUSH).exercises.isEmpty())
        assertTrue(byFocus.getValue(SplitFocus.PULL).exercises.isEmpty())
        assertEquals(
            listOf("plank"),
            byFocus.getValue(SplitFocus.LEGS).exercises.map {
                it.exerciseId
            }
        )
    }

    @Test
    fun prescribesAPreferredTimedExerciseInItsDefaultSeconds() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS).copy(
                automaticSetPrescription = AutomaticSetPrescription(
                    shape = SetPrescriptionShape.STRAIGHT,
                    minReps = 8,
                    maxReps = 10
                ),
                recentWeightCaps = mapOf("plank" to 50.0)
            ),
            listOf(exercise("plank", MovementPattern.CORE))
        )

        val plank = plan.days.flatMap { it.exercises }.single { it.exerciseId == "plank" }
        assertEquals(30, plank.durationSeconds)
        assertNull(plank.reps)
        assertNull(plank.suggestedWeightKg)
        assertNull(plank.setTargets)
        // The timed slot still satisfies the shared prescription-shape rule.
        PrescriptionBounds.validate(
            sets = plank.sets,
            reps = plank.reps,
            durationSeconds = plank.durationSeconds,
            weightKg = plank.suggestedWeightKg
        )
    }

    @Test
    fun keepsCountedExercisesOnTheRepScheme() {
        val plan = engine.plan(
            request(daysPerWeek = 3, split = SplitType.PUSH_PULL_LEGS),
            listOf(
                exercise("plank", MovementPattern.CORE),
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        val benchPress = plan.days.flatMap { it.exercises }
            .single { it.exerciseId == "bench-press" }
        assertEquals(TrainingGoal.BALANCED.compoundReps, benchPress.reps)
        assertNull(benchPress.durationSeconds)
    }

    @Test
    fun keepsEveryDayWithinTheTargetExerciseCountRange() {
        val plan = engine.plan(request(daysPerWeek = 3, equipment = everything), richCatalog())

        // No forced minimum beyond the validators' floor; must-haves may go past the ordinary six.
        val minimum = PlannerExerciseCounts.FLOOR_PER_DAY
        val maximum = PlannerExerciseCounts.MUST_HAVE_MAX_PER_DAY
        val sizes = plan.days.map { it.exercises.size }
        assertTrue(sizes.all { it in minimum..maximum }, "sizes=$sizes")
    }

    @Test
    fun neverExceedsTheTargetMaximumPerDayEvenWithAPlentifulCatalog() {
        val plan = engine.plan(request(daysPerWeek = 6, equipment = everything), richCatalog())

        assertTrue(
            plan.days.all { it.exercises.size <= PlannerExerciseCounts.TARGET_MAX_PER_DAY }
        )
    }

    @Test
    fun placesCompoundsBeforeIsolationsInEveryDay() {
        val catalog = richCatalog()
        val plan = engine.plan(request(daysPerWeek = 3, equipment = everything), catalog)

        val byId = catalog.associateBy { it.id }
        plan.days.forEach { day ->
            val patterns = day.exercises.mapNotNull { byId[it.exerciseId]?.movementPattern }
            val firstIsolation = patterns.indexOfFirst { !it.isCompound }
            if (firstIsolation >= 0) {
                assertTrue(
                    patterns.drop(firstIsolation).none { it.isCompound },
                    "day ${day.dayIndex} ordering=$patterns"
                )
            }
        }
    }

    @Test
    fun directArmPriorityTakesPrecedenceOverADiscretionaryIsolation() {
        val bench = exercise("bench", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            .copy(involvements = mapOf(MuscleGroup.CHEST_UPPER to 1.0, MuscleGroup.TRICEPS to 0.5))
        val pushdown = exercise(
            "a-pushdown",
            MovementPattern.TRICEPS_ISOLATION,
            MuscleGroup.TRICEPS,
            setOf(EquipmentTag.BARBELL)
        )
        val shoulderFly = exercise(
            "z-fly",
            MovementPattern.SHOULDER_ISOLATION,
            MuscleGroup.SIDE_DELTS
        )
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                equipment = setOf(EquipmentTag.BARBELL)
            ),
            listOf(bench, pushdown, shoulderFly)
        )

        // Unmet direct triceps coverage takes precedence over discretionary shoulder isolation.
        val day0 = plan.days.first().exercises.map { it.exerciseId }
        assertTrue(
            day0.indexOf("a-pushdown") in 0 until day0.indexOf("z-fly"),
            "day0=$day0"
        )
    }

    @Test
    fun providesDirectArmCoverageAcrossAllGoalsEvenWhenCompoundCreditsAreHigh() {
        val exercises = listOf(
            exercise("squat", MovementPattern.SQUAT, MuscleGroup.QUADS),
            exercise("press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER).copy(
                involvements = mapOf(
                    MuscleGroup.CHEST_UPPER to 1.0,
                    MuscleGroup.TRICEPS to 1.0
                )
            ),
            exercise("row", MovementPattern.HORIZONTAL_PULL, MuscleGroup.UPPER_BACK).copy(
                involvements = mapOf(
                    MuscleGroup.UPPER_BACK to 1.0,
                    MuscleGroup.BICEPS to 1.0
                )
            ),
            exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
            exercise("extension", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
        )

        TrainingGoal.entries.forEach { goal ->
            val plan = engine.plan(
                request(
                    daysPerWeek = 2,
                    split = SplitType.FULL_BODY,
                    equipment = everything,
                    goal = goal,
                    setsPerExercise = 8,
                    accessorySetsPerExercise = 2
                ),
                exercises
            )

            val biceps = plan.armCoverage.single { it.muscle == MuscleGroup.BICEPS }
            val triceps = plan.armCoverage.single { it.muscle == MuscleGroup.TRICEPS }
            // Two days, one arm exercise per day at the selected two sets: the 4-set target is met
            // without raising the set count.
            val expectedDirectSets = 4
            assertEquals(
                expectedDirectSets,
                biceps.directIsolationSets,
                "goal=$goal biceps=$biceps"
            )
            assertEquals(
                expectedDirectSets,
                triceps.directIsolationSets,
                "goal=$goal triceps=$triceps"
            )
            // The press and row repeat across both full-body days, so compound credits double.
            assertEquals(16.0, biceps.estimatedOtherInvolvementCredits, "goal=$goal")
            assertEquals(16.0, triceps.estimatedOtherInvolvementCredits, "goal=$goal")
        }
    }

    @Test
    fun providesDirectArmCoverageAcrossSupportedTrainingFrequencies() {
        (2..6).forEach { daysPerWeek ->
            // Two exercises per arm: a week above four days needs a third arm slot, which a repeat fills.
            val plan = engine.plan(
                request(daysPerWeek = daysPerWeek, equipment = everything),
                richCatalog() + listOf(
                    exercise("curl-2", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
                    exercise("pushdown-2", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
                )
            )

            assertTrue(
                plan.armCoverage.all { it.directIsolationSets >= it.targetSets },
                "daysPerWeek=$daysPerWeek coverage=${plan.armCoverage}"
            )
        }
    }

    @Test
    fun selectedAccessorySetCountDeterminesWhetherCoverageFitsAvailableDays() {
        val exercises = listOf(
            exercise("squat", MovementPattern.SQUAT, MuscleGroup.QUADS),
            exercise("press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
            exercise("row", MovementPattern.HORIZONTAL_PULL, MuscleGroup.UPPER_BACK),
            exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
            exercise("extension", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
        )

        val lowSets = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                equipment = everything,
                goal = TrainingGoal.ENDURANCE,
                accessorySetsPerExercise = 1
            ),
            exercises
        )
        val normalSets = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                equipment = everything,
                goal = TrainingGoal.ENDURANCE,
                accessorySetsPerExercise = 2
            ),
            exercises
        )

        // One arm slot per full-body day cannot reach the 4-set target at 1 set, so the arm sets
        // are raised to 2; the selection of 2 already fits and is kept.
        fun armSets(plan: WeeklyPlan) = plan.days.flatMap { it.exercises }
            .filter { it.exerciseId == "curl" || it.exerciseId == "extension" }
            .map { it.sets }
            .toSet()
        assertEquals(setOf(2), armSets(lowSets))
        assertEquals(setOf(2), armSets(normalSets))
        assertTrue(lowSets.armCoverage.all { it.directIsolationSets >= it.targetSets })
        assertTrue(normalSets.armCoverage.all { it.directIsolationSets >= it.targetSets })
        assertTrue(
            lowSets.days.all {
                it.exercises.size <= PlannerExerciseCounts.TARGET_MAX_PER_DAY
            }
        )
    }

    @Test
    fun balancesDirectArmCoverageWhenOneArmIsFresher() {
        // Four compounds fill the upper days, leaving only two isolation slots each. Without
        // fairness the much-fresher biceps would take all four slots and starve the triceps.
        val exercises = listOf(
            exercise("bench", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
            exercise("ohp", MovementPattern.VERTICAL_PUSH, MuscleGroup.SIDE_DELTS),
            exercise("row", MovementPattern.HORIZONTAL_PULL, MuscleGroup.UPPER_BACK),
            exercise("pullup", MovementPattern.VERTICAL_PULL, MuscleGroup.LATS),
            exercise("curl-a", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
            exercise("curl-b", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
            exercise("extension", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
        )

        val plan = engine.plan(
            request(
                daysPerWeek = 4,
                split = SplitType.UPPER_LOWER,
                equipment = everything,
                accessorySetsPerExercise = 1,
                fatigue = mapOf(MuscleGroup.BICEPS to 0.0, MuscleGroup.TRICEPS to 0.5)
            ),
            exercises
        )

        val biceps = plan.armCoverage.single { it.muscle == MuscleGroup.BICEPS }
        val triceps = plan.armCoverage.single { it.muscle == MuscleGroup.TRICEPS }
        // Fairness means neither arm is starved: both reach the weekly target. Once both have,
        // a spare slot may add the fresher arm's second curl, since the triceps has no second
        // exercise in this catalog.
        assertTrue(
            biceps.directIsolationSets >= biceps.targetSets &&
                triceps.directIsolationSets >= triceps.targetSets,
            "triceps=$triceps biceps=$biceps"
        )
    }

    @Test
    fun customIsolationPatternMustInvolveTheMatchingArmMuscleToCount() {
        val mismatchedCurl = exercise(
            "misclassified-curl",
            MovementPattern.BICEPS_ISOLATION,
            MuscleGroup.TRICEPS
        )

        val plan = engine.plan(
            request(daysPerWeek = 2, split = SplitType.FULL_BODY, equipment = everything),
            listOf(mismatchedCurl)
        )

        assertEquals(
            0,
            plan.armCoverage.single { it.muscle == MuscleGroup.BICEPS }.directIsolationSets
        )
    }

    @Test
    fun aSkippedArmPoolCannotStarveTheOtherArmForEitherCatalogOrder() {
        val arms = listOf(
            exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
            exercise("extension", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
        )
        for (soreMuscle in listOf(MuscleGroup.BICEPS, MuscleGroup.TRICEPS)) {
            for (candidates in listOf(arms, arms.reversed())) {
                val plan = engine.plan(
                    request(
                        daysPerWeek = 2,
                        fatigue = mapOf(soreMuscle to 0.9),
                        accessorySetsPerExercise = 2
                    ),
                    candidates
                )
                val sore = plan.armCoverage.single { it.muscle == soreMuscle }
                val fresh = plan.armCoverage.single { it.muscle != soreMuscle }
                assertEquals(0, sore.directIsolationSets)
                // One arm exercise on each of the two days still meets the fresh arm's target.
                assertEquals(fresh.targetSets, fresh.directIsolationSets)
                assertEquals(
                    ArmCoverageUnmetReason.ALL_COMPATIBLE_CANDIDATES_SKIPPED_FOR_FATIGUE,
                    sore.unmetReason
                )
            }
        }
    }

    @Test
    fun reportsWhenEquipmentLeavesNoCompatibleDirectArmCandidate() {
        val plan = engine.plan(
            request(daysPerWeek = 2, split = SplitType.FULL_BODY, equipment = emptySet()),
            listOf(
                exercise(
                    "curl",
                    MovementPattern.BICEPS_ISOLATION,
                    MuscleGroup.BICEPS,
                    setOf(EquipmentTag.DUMBBELL)
                ),
                exercise(
                    "extension",
                    MovementPattern.TRICEPS_ISOLATION,
                    MuscleGroup.TRICEPS,
                    setOf(EquipmentTag.CABLE_MACHINE)
                )
            )
        )

        assertTrue(
            plan.armCoverage.all {
                it.unmetReason == ArmCoverageUnmetReason.NO_COMPATIBLE_AVAILABLE_CANDIDATE
            }
        )
    }

    @Test
    fun doesNotForceSoreCandidatesToMeetDirectArmCoverage() {
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                equipment = everything,
                fatigue = mapOf(MuscleGroup.BICEPS to 0.9, MuscleGroup.TRICEPS to 0.9)
            ),
            listOf(
                exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
                exercise("extension", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
            )
        )

        assertTrue(
            plan.armCoverage.all {
                it.unmetReason ==
                    ArmCoverageUnmetReason.ALL_COMPATIBLE_CANDIDATES_SKIPPED_FOR_FATIGUE
            }
        )
        assertTrue(plan.days.flatMap { it.exercises }.isEmpty())
    }

    @Test
    fun deloadKeepsEligibleDirectArmIsolationSelectableWithoutEnforcingTheTarget() {
        // Disabling the normal four-set priority must not make arm isolation unselectable: on a
        // deload an eligible curl is an ordinary accessory and stays available to the deficit chase.
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                equipment = everything,
                isDeload = true
            ),
            listOf(exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS))
        )

        assertEquals(
            listOf("curl"),
            plan.days.first().exercises.map { it.exerciseId },
            "a fresh compatible arm isolation must remain selectable on a deload day"
        )
        val biceps = plan.armCoverage.single { it.muscle == MuscleGroup.BICEPS }
        assertTrue(biceps.directIsolationSets > 0)
        assertFalse(biceps.isTargetEnforced)
        assertNull(biceps.unmetReason)
    }

    @Test
    fun stopsAddingAnExerciseOnceItsMusclesReachTheirWeeklyTarget() {
        val plan = engine.plan(
            request(
                daysPerWeek = 6,
                split = SplitType.FULL_BODY,
                goal = TrainingGoal.STRENGTH,
                accessorySetsPerExercise = 3
            ),
            listOf(exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS))
        )

        val bicepsSets = plan.days.sumOf { day ->
            day.exercises.filter { it.exerciseId == "curl" }.sumOf { it.sets }
        }
        // The 8-set direct arm target is met exactly: each curl is sized to the paced share still
        // owed (at least two sets), which also clears the biceps volume target, far below the old
        // soft ceiling of 15.
        assertEquals(DirectArmCoverage.targetSetsPerMuscle(6, TrainingGoal.STRENGTH), 8)
        assertEquals(8, bicepsSets)
        assertTrue(
            bicepsSets < WeeklyVolumeTargets.forGoal(TrainingGoal.STRENGTH).maxSets,
            "sets=$bicepsSets"
        )
    }

    @Test
    fun rankCandidatesOrdersByDeficitThenFatigueThenFreshness() {
        val target = WeeklyVolumeTargets.forGoal(TrainingGoal.BALANCED)
        val noVolume = MuscleGroup.entries.associateWith { 0.0 }

        // Coverage dominates: a larger deficit outranks a lower fatigue estimate.
        val deficit = exercise("deficit", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.SIDE_DELTS)
        val satisfied =
            exercise("satisfied", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        val satisfiedVolume = noVolume.toMutableMap().apply {
            this[MuscleGroup.CHEST_UPPER] = target.targetSets
        }
        val byDeficit = engine.rankCandidates(
            candidates = listOf(deficit, satisfied),
            fatigue = mapOf(MuscleGroup.SIDE_DELTS to 0.5, MuscleGroup.CHEST_UPPER to 0.0),
            weekUsed = emptySet(),
            recentExerciseIdsByPattern = emptyMap(),
            weeklyVolume = satisfiedVolume,
            target = target
        )
        assertEquals(listOf("deficit", "satisfied"), byDeficit.map { it.id })

        // With deficits tied (two muscles with the same-sized target), the lower weighted fatigue
        // sorts first.
        val highFatigue = exercise("high", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        val lowFatigue = exercise("low", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_LOWER)
        val byFatigue = engine.rankCandidates(
            candidates = listOf(highFatigue, lowFatigue),
            fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.6, MuscleGroup.CHEST_LOWER to 0.1),
            weekUsed = emptySet(),
            recentExerciseIdsByPattern = emptyMap(),
            weeklyVolume = noVolume,
            target = target
        )
        assertEquals(listOf("low", "high"), byFatigue.map { it.id })

        // With deficit and fatigue tied, an exercise not yet used this week sorts first.
        val used = exercise("used", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        val fresh = exercise("fresh", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        val byFreshness = engine.rankCandidates(
            candidates = listOf(used, fresh),
            fatigue = emptyMap(),
            weekUsed = setOf("used"),
            recentExerciseIdsByPattern = emptyMap(),
            weeklyVolume = noVolume,
            target = target
        )
        assertEquals(listOf("fresh", "used"), byFreshness.map { it.id })
    }

    @Test
    fun expandedMusclesParticipateInDeficitAndFatigueRanking() {
        val target = WeeklyVolumeTargets.forGoal(TrainingGoal.BALANCED)
        listOf(
            MuscleGroup.TIBIALIS_ANTERIOR,
            MuscleGroup.SERRATUS_ANTERIOR,
            MuscleGroup.HIP_FLEXORS
        ).forEach { muscle ->
            val expanded = exercise("expanded", MovementPattern.CORE, muscle)
            val original = exercise("original", MovementPattern.CORE, MuscleGroup.ABS)
            fun rank(volume: Map<MuscleGroup, Double>, fatigue: Map<MuscleGroup, Double>) =
                engine.rankCandidates(
                    listOf(original, expanded),
                    fatigue,
                    emptySet(),
                    emptyMap(),
                    volume,
                    target
                ).map { it.id }
            val volume = MuscleGroup.entries.associateWith { target.targetSets }
            assertEquals(
                listOf("expanded", "original"),
                rank(volume + (muscle to 0.0), mapOf(muscle to 0.5))
            )
            assertEquals(
                listOf("original", "expanded"),
                rank(MuscleGroup.entries.associateWith { 0.0 }, mapOf(muscle to 0.5))
            )
        }
    }

    @Test
    fun preferenceRanksAheadOfDeficitAndFatigueAndPreferLessStaysSelectable() {
        val target = WeeklyVolumeTargets.forGoal(TrainingGoal.BALANCED)
        val noVolume = MuscleGroup.entries.associateWith { 0.0 }
        val preferred =
            exercise("preferred", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
        val neutral = exercise("neutral", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.SIDE_DELTS)
        // Chest is already at target, so the neutral shoulder exercise has the larger deficit.
        val volume = noVolume.toMutableMap().apply {
            this[MuscleGroup.CHEST_UPPER] = target.targetSets
        }

        fun rank(vararg preferences: Pair<String, ExercisePreference>) = engine.rankCandidates(
            candidates = listOf(preferred, neutral),
            fatigue = emptyMap(),
            weekUsed = emptySet(),
            recentExerciseIdsByPattern = emptyMap(),
            weeklyVolume = volume,
            target = target,
            exercisePreferences = preferences.toMap()
        ).map { it.id }

        // Without a preference, the larger deficit wins.
        assertEquals(listOf("neutral", "preferred"), rank())
        // Prefer outranks the deficit/fatigue heuristic.
        assertEquals(
            listOf("preferred", "neutral"),
            rank("preferred" to ExercisePreference.PREFER)
        )
        // Prefer-less is soft: it orders below neutral but is never removed.
        assertEquals(
            listOf("preferred", "neutral"),
            rank("neutral" to ExercisePreference.PREFER_LESS)
        )
        // Ties within one level fall back to the existing deficit order.
        assertEquals(
            listOf("neutral", "preferred"),
            rank(
                "neutral" to ExercisePreference.PREFER,
                "preferred" to ExercisePreference.PREFER
            )
        )
    }

    @Test
    fun preferLessNeverExcludesAnExerciseFromGeneration() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                exercisePreferences = mapOf("pushdown" to ExercisePreference.PREFER_LESS)
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
                exercise("pushdown", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
            )
        )

        assertTrue(
            plan.days.first { it.focus == SplitFocus.PUSH }
                .exercises.any { it.exerciseId == "pushdown" }
        )
    }

    @Test
    fun preferenceDoesNotBypassTheSorenessSkip() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.9, MuscleGroup.SIDE_DELTS to 0.0),
                exercisePreferences = mapOf("preferred-sore" to ExercisePreference.PREFER)
            ),
            listOf(
                exercise(
                    "preferred-sore",
                    MovementPattern.HORIZONTAL_PUSH,
                    MuscleGroup.CHEST_UPPER
                ),
                exercise("fresh", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.SIDE_DELTS)
            )
        )

        val horizontalPush = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.single()
        assertEquals("fresh", horizontalPush.exerciseId)
    }

    @Test
    fun preferenceDoesNotBypassTheEquipmentGate() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                equipment = emptySet(),
                exercisePreferences = mapOf("preferred" to ExercisePreference.PREFER)
            ),
            listOf(
                exercise(
                    "preferred",
                    MovementPattern.HORIZONTAL_PUSH,
                    MuscleGroup.CHEST_UPPER,
                    required = setOf(EquipmentTag.BARBELL)
                ),
                exercise("available", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.SIDE_DELTS)
            )
        )

        val horizontalPush = plan.days.first { it.focus == SplitFocus.PUSH }
            .exercises.single()
        assertEquals("available", horizontalPush.exerciseId)
    }

    @Test
    fun excludedExerciseIsUnavailableToDeterministicGeneration() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                split = SplitType.PUSH_PULL_LEGS,
                excludedExerciseIds = setOf("ohp"),
                exercisePreferences = mapOf("ohp" to ExercisePreference.PREFER)
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
                exercise("ohp", MovementPattern.VERTICAL_PUSH, MuscleGroup.SIDE_DELTS),
                exercise("pushdown", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS)
            )
        )

        // Exclusion is a hard gate that even a PREFER preference cannot override.
        assertTrue(
            plan.days.flatMap { it.exercises }.none { it.exerciseId == "ohp" }
        )
    }

    @Test
    fun pickFirstNonSoreSkipsTargetedOverSkipThreshold() {
        val sore = Exercise(
            id = "sore",
            name = "sore",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.CHEST_UPPER),
            movementPattern = MovementPattern.HORIZONTAL_PUSH,
            involvements = mapOf(MuscleGroup.CHEST_UPPER to 1.0)
        )
        val fresh = Exercise(
            id = "fresh",
            name = "fresh",
            requiredEquipment = emptySet(),
            primaryMuscles = setOf(MuscleGroup.SIDE_DELTS),
            movementPattern = MovementPattern.HORIZONTAL_PUSH,
            involvements = mapOf(MuscleGroup.SIDE_DELTS to 1.0)
        )
        val fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.85, MuscleGroup.SIDE_DELTS to 0.5)

        assertEquals("fresh", engine.pickFirstNonSore(listOf(sore, fresh), fatigue)?.id)
        assertNull(engine.pickFirstNonSore(listOf(sore), fatigue))
    }

    @Test
    fun twoDayPlanOutputIsUnchangedAfterTheRankingExtraction() {
        val plan = engine.plan(request(daysPerWeek = 2, equipment = everything), catalog())

        // Two full-body days with one curl each reach the 4-set arm target at the selected 2 sets.
        assertEquals(
            "FULL_BODY[back-squat:3:6:null,bench-press:3:6:null,pull-up:3:6:null," +
                "curl:2:10:null,calf-raise:2:10:null,plank:2:null:null];" +
                "FULL_BODY[rdl:3:6:null,ohp:3:6:null,barbell-row:3:6:null," +
                "curl:2:10:null,calf-raise:2:10:null,plank:2:null:null]",
            render(plan)
        )
    }

    @Test
    fun fourDayPlanOutputMatchesTheCurrentSelectionPolicy() {
        val plan = engine.plan(request(daysPerWeek = 4, equipment = everything), catalog())

        // The second upper day repeats its compounds (no alternative exists) instead of being
        // accessory-only; the second lower day similarly repeats the hinge and the lunge. A lower
        // day has three compound slots: squat, hinge, then the lunge as extra quad work.
        assertEquals(
            "UPPER[bench-press:3:6:null,ohp:3:6:null,barbell-row:3:6:null,pull-up:3:6:null," +
                "curl:3:10:null];" +
                "LOWER[back-squat:3:6:null,rdl:3:6:null,lunge:3:6:null,calf-raise:2:10:null," +
                "plank:2:null:null];" +
                "UPPER[bench-press:3:6:null,ohp:3:6:null,barbell-row:3:6:null,pull-up:3:6:null," +
                "curl:3:10:null];" +
                "LOWER[goblet-squat:3:6:null,rdl:3:6:null,lunge:3:6:null,calf-raise:2:10:null," +
                "plank:2:null:null]",
            render(plan)
        )
    }

    private fun render(plan: WeeklyPlan): String = plan.days.joinToString(";") { day ->
        day.focus.name + "[" + day.exercises.joinToString(",") { exercise ->
            "${exercise.exerciseId}:${exercise.sets}:${exercise.reps}:${exercise.suggestedWeightKg}"
        } + "]"
    }

    @Test
    fun recordsAPlanExplanationAndPerExerciseReasoningForEveryPick() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                equipment = everything,
                suggestedWeightsKg = mapOf("bench-press" to 100.0, "back-squat" to 150.0)
            ),
            catalog()
        )

        val planExplanation = requireNotNull(plan.explanation)
        assertEquals(PlannerEngineId.DETERMINISTIC, planExplanation.engine)
        assertEquals(PlanAttribution.DETERMINISTIC, planExplanation.attribution)
        assertFalse(planExplanation.isDeload)

        val selected = plan.days.flatMap { it.exercises }
        assertTrue(selected.isNotEmpty())
        assertTrue(selected.any { it.suggestedWeightKg != null })
        selected.forEach { exercise ->
            val explanation = requireNotNull(exercise.explanation)
            assertEquals(exercise.sets, requireNotNull(explanation.setCount).finalSets)
            val conversion = explanation.conversion
            if (exercise.durationSeconds != null) {
                // A timed slot prescribes no load, so there is no load suggestion to explain.
                assertNull(conversion)
                assertNull(exercise.suggestedWeightKg)
            } else if (exercise.suggestedWeightKg == null) {
                assertNull(conversion)
                assertTrue(explanation.unavailableReason != null)
            } else {
                assertEquals(exercise.reps, requireNotNull(conversion).reps)
                assertEquals(
                    exercise.suggestedWeightKg,
                    requireNotNull(conversion).uncappedWorkingKg
                )
                assertNull(explanation.unavailableReason)
                // A deterministic target is not a model proposal.
                assertNull(explanation.aiAdjustment)
            }
        }
    }

    @Test
    fun recordsTheEquipmentCeilingOnlyWhenItBinds() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                equipment = everything,
                suggestedWeightsKg = mapOf("back-squat" to 200.0, "bench-press" to 200.0),
                equipmentMaxWeights = mapOf(EquipmentTag.BARBELL to 60.0)
            ),
            catalog()
        )

        val squat = plan.days.flatMap { it.exercises }.first { it.exerciseId == "back-squat" }
        val conversion = requireNotNull(requireNotNull(squat.explanation).conversion)

        assertEquals(60.0, squat.suggestedWeightKg)
        assertEquals(60.0, conversion.equipmentCeilingKg)
        assertTrue(conversion.equipmentCeilingBinds)
        assertTrue(requireNotNull(conversion.uncappedWorkingKg) > 60.0)
    }

    @Test
    fun aDeloadRecordsTheAppliedVolumeAndIntensityScales() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                equipment = everything,
                suggestedWeightsKg = mapOf("bench-press" to 100.0),
                isDeload = true
            ),
            catalog()
        )

        assertTrue(requireNotNull(plan.explanation).isDeload)

        val bench = plan.days.flatMap { it.exercises }.first { it.exerciseId == "bench-press" }
        val explanation = requireNotNull(bench.explanation)
        val setCount = requireNotNull(explanation.setCount)

        assertTrue(setCount.deloadApplied)
        assertEquals(PeriodizationConfig.DEFAULT_DELOAD_VOLUME_SCALE, setCount.deloadVolumeScale)
        assertEquals(
            PeriodizationConfig.DEFAULT_DELOAD_INTENSITY_SCALE,
            requireNotNull(explanation.conversion).deloadIntensityScale
        )
    }

    @Test
    fun recordsAFatigueSetReductionInsteadOfInferringIt() {
        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                equipment = everything,
                fatigue = mapOf(MuscleGroup.CHEST_UPPER to 0.7)
            ),
            catalog()
        )

        val bench = plan.days.flatMap { it.exercises }.first { it.exerciseId == "bench-press" }
        val setCount = requireNotNull(requireNotNull(bench.explanation).setCount)

        assertEquals(FatigueSetEffect.REDUCED, setCount.fatigueEffect)
        assertTrue(setCount.finalSets < setCount.baseSets)
    }

    @Test
    fun carriesTheRecordedBaselineAndProgressionOntoTheSelectedSlot() {
        val origin = LoadOriginExplanation(
            baseline = LoadBaselineExplanation(
                source = LoadBaselineSource.RECENT_PERFORMANCE,
                recentEstimateKg = 100.0,
                qualifyingSetCount = 3,
                baselineKg = 100.0
            ),
            progression = LoadProgressionExplanation(
                outcome = ProgressionOutcome.APPLIED,
                increments = 1,
                deltaKg = 2.5
            )
        )

        val plan = engine.plan(
            request(
                daysPerWeek = 3,
                equipment = everything,
                suggestedWeightsKg = mapOf("bench-press" to 102.5),
                loadExplanations = mapOf("bench-press" to origin)
            ),
            catalog()
        )

        val bench = plan.days.flatMap { it.exercises }.first { it.exerciseId == "bench-press" }
        val explanation = requireNotNull(bench.explanation)

        assertEquals(origin.baseline, explanation.baseline)
        assertEquals(origin.progression, explanation.progression)
    }

    @Test
    fun usesEachDatesDecayedFatigueForThatDaysPrescription() {
        val plan = engine.plan(
            request(
                daysPerWeek = 2,
                split = SplitType.FULL_BODY,
                setsPerExercise = 4,
                workoutEpochDays = listOf(0L, 7L),
                fatigueByWorkout = listOf(
                    mapOf(MuscleGroup.CHEST_UPPER to 0.7),
                    mapOf(MuscleGroup.CHEST_UPPER to 0.0)
                )
            ),
            listOf(
                exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER)
            )
        )

        // The first date carries the recorded fatigue; a week later it has decayed away.
        assertEquals(listOf(3, 4), plan.days.map { day -> day.exercises.single().sets })
    }

    private fun request(
        daysPerWeek: Int,
        equipment: Set<EquipmentTag> = emptySet(),
        fatigue: Map<MuscleGroup, Double> = emptyMap(),
        split: SplitType = SplitType.AUTO,
        goal: TrainingGoal = TrainingGoal.BALANCED,
        setsPerExercise: Int = goal.defaultSets,
        accessorySetsPerExercise: Int = goal.accessorySets,
        recentExerciseIdsByPattern: Map<MovementPattern, Set<String>> = emptyMap(),
        suggestedWeightsKg: Map<String, Double> = emptyMap(),
        suggestedAddedLoadsKg: Map<String, Double> = emptyMap(),
        equipmentMaxWeights: Map<EquipmentTag, Double> = emptyMap(),
        exercisePreferences: Map<String, ExercisePreference> = emptyMap(),
        excludedExerciseIds: Set<String> = emptySet(),
        isDeload: Boolean = false,
        loadExplanations: Map<String, LoadOriginExplanation> = emptyMap(),
        workoutEpochDays: List<Long> = emptyList(),
        fatigueByWorkout: List<Map<MuscleGroup, Double>> = emptyList()
    ) = PlanRequest(
        daysPerWeek = daysPerWeek,
        availableEquipment = equipment,
        muscleFatigue = fatigue,
        splitPreference = split,
        nowMillis = 0L,
        goal = goal,
        setsPerExercise = setsPerExercise,
        accessorySetsPerExercise = accessorySetsPerExercise,
        recentExerciseIdsByPattern = recentExerciseIdsByPattern,
        suggestedWeightsKg = suggestedWeightsKg,
        suggestedAddedLoadsKg = suggestedAddedLoadsKg,
        equipmentMaxWeights = equipmentMaxWeights,
        exercisePreferences = exercisePreferences,
        excludedExerciseIds = excludedExerciseIds,
        isDeload = isDeload,
        loadExplanations = loadExplanations,
        workoutEpochDays = workoutEpochDays,
        fatigueByWorkout = fatigueByWorkout
    )

    private fun exercise(
        id: String,
        pattern: MovementPattern,
        primary: MuscleGroup = MuscleGroup.ABS,
        required: Set<EquipmentTag> = emptySet(),
        loadCapability: ExerciseLoadCapability = ExerciseLoadCapability.EXTERNAL
    ) = Exercise(
        id = id,
        name = id,
        requiredEquipment = required,
        primaryMuscles = setOf(primary),
        movementPattern = pattern,
        loadCapability = loadCapability
    )

    private fun catalog(): List<Exercise> = listOf(
        exercise(
            "back-squat",
            MovementPattern.SQUAT,
            MuscleGroup.QUADS,
            setOf(EquipmentTag.BARBELL)
        ),
        exercise(
            "goblet-squat",
            MovementPattern.SQUAT,
            MuscleGroup.QUADS,
            setOf(EquipmentTag.DUMBBELL)
        ),
        exercise("bench-press", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
        exercise("barbell-row", MovementPattern.HORIZONTAL_PULL, MuscleGroup.LATS),
        exercise("plank", MovementPattern.CORE),
        exercise("rdl", MovementPattern.HINGE, MuscleGroup.HAMSTRINGS),
        exercise("ohp", MovementPattern.VERTICAL_PUSH, MuscleGroup.SIDE_DELTS),
        exercise(
            "pull-up",
            MovementPattern.VERTICAL_PULL,
            MuscleGroup.LATS,
            setOf(EquipmentTag.PULL_UP_BAR)
        ),
        exercise("calf-raise", MovementPattern.CALF_RAISE, MuscleGroup.CALVES),
        exercise("lunge", MovementPattern.LUNGE, MuscleGroup.QUADS),
        exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS)
    )

    /** One exercise per major pattern (plus every isolation family) so a week can fill each day. */
    private fun richCatalog(): List<Exercise> = listOf(
        exercise("squat", MovementPattern.SQUAT, MuscleGroup.QUADS),
        exercise("hinge", MovementPattern.HINGE, MuscleGroup.HAMSTRINGS),
        exercise("hpush", MovementPattern.HORIZONTAL_PUSH, MuscleGroup.CHEST_UPPER),
        exercise("vpush", MovementPattern.VERTICAL_PUSH, MuscleGroup.SIDE_DELTS),
        exercise("hpull", MovementPattern.HORIZONTAL_PULL, MuscleGroup.LATS),
        exercise("vpull", MovementPattern.VERTICAL_PULL, MuscleGroup.LATS),
        exercise("curl", MovementPattern.BICEPS_ISOLATION, MuscleGroup.BICEPS),
        exercise("pushdown", MovementPattern.TRICEPS_ISOLATION, MuscleGroup.TRICEPS),
        exercise("lateral", MovementPattern.SHOULDER_ISOLATION, MuscleGroup.SIDE_DELTS),
        exercise("leg-curl", MovementPattern.LEG_ISOLATION, MuscleGroup.HAMSTRINGS),
        exercise("calf", MovementPattern.CALF_RAISE, MuscleGroup.CALVES),
        exercise("plank", MovementPattern.CORE, MuscleGroup.ABS)
    )

    private object EmptyCatalog : ExerciseCatalog {
        override suspend fun all(): List<Exercise> = emptyList()
    }
}
