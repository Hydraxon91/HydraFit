package com.hydrafit.app.core.domain.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class RepProgressionTest {
    private val range = 8..12
    private val step = 2.5

    private fun last(reps: Int, outcome: ProgressionExposureOutcome, weight: Double? = 60.0) =
        RepProgressionHistory(reps = reps, weightKg = weight, outcome = outcome)

    @Test
    fun noHistoryOrATargetOutsideTheRangeStartsAtTheBottomWithoutAHeldLoad() {
        val expected = RepProgressionTarget(8, null, RepProgressionStep.FIRST)
        assertEquals(expected, RepProgression.next(null, range, step))
        assertEquals(
            expected,
            RepProgression.next(last(5, ProgressionExposureOutcome.SUCCESS), range, step)
        )
    }

    @Test
    fun aMetTargetBelowTheTopGainsARepAtTheSameLoad() {
        assertEquals(
            RepProgressionTarget(10, 60.0, RepProgressionStep.ADD_REP),
            RepProgression.next(last(9, ProgressionExposureOutcome.SUCCESS), range, step)
        )
    }

    @Test
    fun aMetTargetAtTheTopStepsTheLoadAndReturnsToTheBottom() {
        assertEquals(
            RepProgressionTarget(8, 62.5, RepProgressionStep.STEP_LOAD),
            RepProgression.next(last(12, ProgressionExposureOutcome.SUCCESS), range, step)
        )
    }

    @Test
    fun aMissAimsForTheWeakestSetAtTheSameLoad() {
        // 10-15 range, target 15: sets of 15, 13, 12 and 10 at the target load.
        assertEquals(
            RepProgressionTarget(10, 52.5, RepProgressionStep.MATCH_WEAKEST),
            RepProgression.next(
                last(15, ProgressionExposureOutcome.MISS, 52.5).copy(weakestReps = 10),
                10..15,
                step
            )
        )
    }

    @Test
    fun aMissWithTheWeakestSetBelowTheRangeStepsTheLoadDownToTheBottom() {
        assertEquals(
            RepProgressionTarget(8, 57.5, RepProgressionStep.STEP_DOWN_LOAD),
            RepProgression.next(
                last(10, ProgressionExposureOutcome.MISS).copy(weakestReps = 6),
                range,
                step
            )
        )
        // A step down that would reach no load repeats the target instead.
        assertEquals(
            RepProgressionTarget(10, 2.5, RepProgressionStep.REPEAT),
            RepProgression.next(
                last(10, ProgressionExposureOutcome.MISS, 2.5).copy(weakestReps = 6),
                range,
                step
            )
        )
    }

    @Test
    fun aDeloadWeekRepeatsEvenAfterAMissWithAWeakestSet() {
        assertEquals(
            RepProgressionTarget(10, 60.0, RepProgressionStep.REPEAT),
            RepProgression.next(
                last(10, ProgressionExposureOutcome.MISS).copy(weakestReps = 8),
                range,
                step,
                holdForDeload = true
            )
        )
    }

    @Test
    fun aMissWithoutAUsableWeakestSetAnUnjudgedSessionOrADeloadRepeatsTheLastTarget() {
        val repeat = RepProgressionTarget(10, 60.0, RepProgressionStep.REPEAT)
        assertEquals(
            repeat,
            RepProgression.next(last(10, ProgressionExposureOutcome.MISS), range, step)
        )
        // No set at the target load reached fewer reps than the target, e.g. a lighter set missed.
        assertEquals(
            repeat,
            RepProgression.next(
                last(10, ProgressionExposureOutcome.MISS).copy(weakestReps = 10),
                range,
                step
            )
        )
        assertEquals(
            repeat,
            RepProgression.next(
                last(10, ProgressionExposureOutcome.UNKNOWN).copy(weakestReps = 8),
                range,
                step
            )
        )
        assertEquals(
            repeat,
            RepProgression.next(last(10, ProgressionExposureOutcome.UNKNOWN), range, step)
        )
        assertEquals(
            repeat,
            RepProgression.next(
                last(10, ProgressionExposureOutcome.SUCCESS),
                range,
                step,
                holdForDeload = true
            )
        )
    }
}
