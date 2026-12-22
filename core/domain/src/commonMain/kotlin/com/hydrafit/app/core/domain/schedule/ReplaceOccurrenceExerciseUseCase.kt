package com.hydrafit.app.core.domain.schedule

import com.hydrafit.app.core.domain.engine.DeterministicWorkoutPlannerEngine
import com.hydrafit.app.core.domain.engine.EquipmentWeightLimit
import com.hydrafit.app.core.domain.engine.ExerciseCatalog
import com.hydrafit.app.core.domain.engine.ExerciseMeasure
import com.hydrafit.app.core.domain.engine.ExerciseMeasureDefaults
import com.hydrafit.app.core.domain.engine.ExerciseTargetExplanation
import com.hydrafit.app.core.domain.engine.PeriodizationConfig
import com.hydrafit.app.core.domain.engine.PlanRequest
import com.hydrafit.app.core.domain.engine.RepProgression
import com.hydrafit.app.core.domain.engine.ReplacementRelation
import com.hydrafit.app.core.domain.engine.SlotProgressionPolicy
import com.hydrafit.app.core.domain.engine.SuggestedWeightConfig
import com.hydrafit.app.core.domain.engine.recalculatedOrderedTargets
import com.hydrafit.app.core.domain.engine.replacementRelation
import com.hydrafit.app.core.domain.engine.resolveCandidatePrescribedLoad
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.workout.WorkoutLoadPolicy
import com.hydrafit.app.core.domain.workout.WorkoutLogRepository
import com.hydrafit.app.core.domain.workout.WorkoutSet

enum class OccurrenceReplacementFailure {
    RECORDED_SLOT,
    CLUSTERED_SLOT,
    STALE_CONTEXT,
    UNAVAILABLE
}

/**
 * True when [set] is recorded work that freezes an occurrence slot.
 *
 * A slot is frozen by any set attributed to that entry - working or warm-up - so a swap can never
 * discard or reinterpret logged work. The entry id is the authoritative attribution: a set that
 * names the entry freezes it even when its derived occurrence id is missing or disagrees, so an
 * entry-linked row is never mistaken for an unrelated one. A set the occurrence recorded without a
 * resolved entry also freezes the slot, but only when its exercise matches: that is the same
 * prescribed exercise whose link was lost, so the swap would orphan it. An unplanned extra exercise
 * is deliberately not attributed to this slot, and freezing it would block every replacement in the
 * occurrence.
 */
fun WorkoutSet.freezesOccurrenceSlot(
    occurrenceId: Long,
    entryId: Long,
    entryExerciseId: String
): Boolean {
    if (occurrenceEntryId != null) return occurrenceEntryId == entryId
    if (this.occurrenceId != occurrenceId) return false
    return exerciseId == entryExerciseId
}

class OccurrenceReplacementException(val reason: OccurrenceReplacementFailure) :
    IllegalStateException(reason.name)

data class OccurrenceReplacementChoices(
    val occurrenceId: Long,
    val revision: Int,
    val original: OccurrenceEntry,
    val alternatives: List<OccurrenceEntry>,
    val relations: Map<String, ReplacementRelation> = emptyMap()
)

/** Manual, occurrence-only replacement with the candidate's own load baseline, never the old load. */
class ReplaceOccurrenceExerciseUseCase(
    private val schedule: WorkoutScheduleRepository,
    private val log: WorkoutLogRepository,
    private val catalog: ExerciseCatalog,
    private val replacements: OccurrenceReplacementRepository,
    private val ranking: DeterministicWorkoutPlannerEngine,
    private val weights: SuggestedWeightConfig,
    private val periodization: PeriodizationConfig
) {
    suspend fun candidates(
        occurrenceId: Long,
        entryId: Long,
        request: PlanRequest
    ): OccurrenceReplacementChoices {
        val occurrence = schedule.getOccurrence(occurrenceId)
            ?: throw OccurrenceReplacementException(OccurrenceReplacementFailure.STALE_CONTEXT)
        val state = schedule.scheduleState()
        if (occurrence.isResolved ||
            state.activeActivationId != occurrence.activationId ||
            (state.selectedOccurrenceId != null && state.selectedOccurrenceId != occurrenceId)
        ) {
            throw OccurrenceReplacementException(OccurrenceReplacementFailure.STALE_CONTEXT)
        }
        val original = occurrence.entries.firstOrNull { it.id == entryId }
            ?: throw OccurrenceReplacementException(OccurrenceReplacementFailure.STALE_CONTEXT)
        val recorded = log.setsForOccurrence(occurrenceId)
        if (recorded.any { it.freezesOccurrenceSlot(occurrenceId, entryId, original.exerciseId) }) {
            throw OccurrenceReplacementException(OccurrenceReplacementFailure.RECORDED_SLOT)
        }
        // A cluster prescription is user-authored rest/segment structure tied to the original
        // exercise's reps and external load; replacing the exercise cannot keep it valid.
        if (original.cluster != null) {
            throw OccurrenceReplacementException(OccurrenceReplacementFailure.CLUSTERED_SLOT)
        }
        val otherIds = occurrence.entries.filter { it.id != entryId }.map { it.exerciseId }.toSet()
        val week = schedule.getActivation(occurrence.activationId)?.weekNumber
        val deload = week?.let { periodization.isDeload(it) } == true
        val relationByExercise = mutableMapOf<String, ReplacementRelation>()
        val alternatives = catalog.all()
            .filter {
                it.id != original.exerciseId &&
                    it.id !in otherIds &&
                    it.id !in request.excludedExerciseIds &&
                    it.isAvailableWith(request.availableEquipment)
            }
            .map { candidate ->
                val relation = replacementRelation(
                    original.movementPattern,
                    original.involvements.orEmpty(),
                    candidate
                )
                relationByExercise[candidate.id] = relation
                relation to replacementOccurrenceEntry(
                    original = original,
                    candidate = candidate,
                    request = request,
                    intensityScale = if (deload) periodization.deloadIntensityScale else 1.0,
                    weights = weights,
                    holdForDeload = deload
                )
            }
            .sortedWith(
                compareBy<Pair<ReplacementRelation, OccurrenceEntry>> { it.first.ordinal }
                    .thenBy { it.second.exerciseName }
                    .thenBy { it.second.exerciseId }
            )
            .map { it.second }
        return OccurrenceReplacementChoices(
            occurrenceId,
            occurrence.revision,
            original,
            alternatives,
            relationByExercise
        )
    }

    suspend operator fun invoke(
        choices: OccurrenceReplacementChoices,
        selectedExerciseId: String,
        request: PlanRequest
    ) {
        val fresh = candidates(choices.occurrenceId, choices.original.id, request)
        if (fresh.revision != choices.revision || fresh.original != choices.original) {
            throw OccurrenceReplacementException(OccurrenceReplacementFailure.STALE_CONTEXT)
        }
        val replacement = fresh.alternatives.firstOrNull { it.exerciseId == selectedExerciseId }
            ?: throw OccurrenceReplacementException(OccurrenceReplacementFailure.UNAVAILABLE)
        val preview = choices.alternatives.firstOrNull { it.exerciseId == selectedExerciseId }
        if (replacement != preview) {
            throw OccurrenceReplacementException(OccurrenceReplacementFailure.STALE_CONTEXT)
        }
        replacements.replaceUntouchedEntry(
            choices.occurrenceId,
            choices.revision,
            replacement,
            request.nowMillis
        )
    }
}

/**
 * One replacement entry: the candidate's own natural measure, converted load and recalculated
 * ordered targets, with no inherited reasoning. [original] supplies only slot configuration (sets
 * and, for an unchanged rep-based swap, its reps/policy), never its old measure or numeric load:
 * a built-in timed candidate takes the app's timed default and every other candidate is counted
 * reps, so replacing a plank with a crunch never leaves the crunch timed.
 */
internal fun replacementOccurrenceEntry(
    original: OccurrenceEntry,
    candidate: Exercise,
    request: PlanRequest,
    intensityScale: Double,
    weights: SuggestedWeightConfig,
    holdForDeload: Boolean = false
): OccurrenceEntry {
    val timed = ExerciseMeasureDefaults.preferredMeasure(candidate.id) as? ExerciseMeasure.Timed
    if (timed != null) {
        return original.copy(
            exerciseId = candidate.id,
            exerciseName = candidate.name,
            movementPattern = candidate.movementPattern,
            requiredEquipment = candidate.requiredEquipment,
            involvements = candidate.effectiveInvolvements,
            isUnilateral = candidate.isUnilateral,
            sets = original.sets,
            reps = null,
            durationSeconds = timed.durationSeconds,
            distanceMeters = null,
            forceNewtons = null,
            weightKg = null,
            loadCapability = candidate.loadCapability,
            loadKind = WorkoutLoadPolicy.defaultKind(candidate.loadCapability),
            explanation = ExerciseTargetExplanation(),
            progressionPolicy = null,
            setTargets = null,
            cluster = null,
            guidedTargets = null
        )
    }
    val keepsReps = original.reps != null
    val repRange = request.goal.repRange(
        candidate.movementPattern.isCompound,
        candidate.isUnilateral
    )
    val reps = original.reps ?: RepProgression.next(
        last = request.repProgressions[candidate.id],
        range = repRange,
        loadStepKg = weights.roundToKg,
        holdForDeload = holdForDeload
    ).reps
    val ceiling = EquipmentWeightLimit.ceilingFor(candidate, request.equipmentMaxWeights)
    val load = resolveCandidatePrescribedLoad(
        candidateId = candidate.id,
        capability = candidate.loadCapability,
        reps = reps,
        request = request,
        equipmentCeilingKg = ceiling,
        intensityScale = intensityScale,
        weightConfig = weights,
        requiredEquipment = candidate.requiredEquipment,
        equipmentId = original.progressionPolicy?.equipmentId
    )
    return original.copy(
        exerciseId = candidate.id,
        exerciseName = candidate.name,
        movementPattern = candidate.movementPattern,
        requiredEquipment = candidate.requiredEquipment,
        involvements = candidate.effectiveInvolvements,
        isUnilateral = candidate.isUnilateral,
        sets = original.sets,
        reps = reps,
        durationSeconds = null,
        distanceMeters = null,
        forceNewtons = null,
        weightKg = load.weightKg,
        loadCapability = candidate.loadCapability,
        loadKind = load.loadKind,
        progressionPolicy = if (keepsReps) {
            original.progressionPolicy
        } else {
            SlotProgressionPolicy(
                minReps = repRange.first,
                maxReps = repRange.last,
                incrementKg = weights.roundToKg
            )
        },
        // The candidate's own conversion reasoning replaces the old slot's; the replaced exercise's
        // reasons are never inherited.
        explanation = load.explanation,
        setTargets = if (keepsReps) {
            recalculatedOrderedTargets(
                targets = original.setTargets,
                capability = candidate.loadCapability,
                candidateId = candidate.id,
                request = request,
                equipmentCeilingKg = ceiling,
                intensityScale = intensityScale,
                weightConfig = weights,
                requiredEquipment = candidate.requiredEquipment,
                equipmentId = original.progressionPolicy?.equipmentId
            )
        } else {
            null
        },
        cluster = null,
        guidedTargets = null
    )
}
