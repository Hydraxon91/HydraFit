package com.hydrafit.app.core.domain.schedule

import com.hydrafit.app.core.domain.engine.ExerciseCatalog
import com.hydrafit.app.core.domain.routine.PrescriptionBounds
import com.hydrafit.app.core.domain.routine.RoutineTemplateException
import com.hydrafit.app.core.domain.routine.validateSupersets
import com.hydrafit.app.core.domain.time.DayOfWeek
import com.hydrafit.app.core.domain.time.TimeProvider
import com.hydrafit.app.core.domain.workout.WorkoutLoadPolicy
import com.hydrafit.app.core.domain.workout.WorkoutLogRepository

/** Closes an active block once every occurrence is resolved, and clears the cursor. */
class FinishTrainingBlockUseCase(
    private val scheduleRepository: WorkoutScheduleRepository,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke(activationId: Long) {
        val activation = scheduleRepository.getActivation(activationId)
            ?: throw ScheduleException(
                "That training block no longer exists",
                ScheduleFailure.BLOCK_NOT_FOUND
            )
        if (activation.status != ActivationStatus.ACTIVE) {
            throw ScheduleException(
                "Only the active block can be finished",
                ScheduleFailure.ONLY_ACTIVE_BLOCK_CAN_FINISH
            )
        }
        if (scheduleRepository.occurrences(activationId).any { !it.isResolved }) {
            throw ScheduleException(
                "Some workouts are still pending",
                ScheduleFailure.WORKOUTS_STILL_PENDING
            )
        }
        val now = timeProvider.nowMillis()
        scheduleRepository.updateActivationHeader(
            activation.copy(
                status = ActivationStatus.FINISHED,
                endedAtMillis = now,
                revision = activation.revision + 1
            )
        )
        clearCursorIfActive(activationId)
    }

    private suspend fun clearCursorIfActive(activationId: Long) {
        val state = scheduleRepository.scheduleState()
        if (state.activeActivationId == activationId) {
            scheduleRepository.setScheduleState(
                state.copy(activeActivationId = null, selectedOccurrenceId = null)
            )
        }
    }
}

/** Cancels the active block, keeping all recorded work and occurrence history. */
class CancelTrainingActivationUseCase(
    private val scheduleRepository: WorkoutScheduleRepository,
    private val timeProvider: TimeProvider
) {
    suspend operator fun invoke(activationId: Long) {
        val activation = scheduleRepository.getActivation(activationId)
            ?: throw ScheduleException(
                "That training block no longer exists",
                ScheduleFailure.BLOCK_NOT_FOUND
            )
        if (activation.status != ActivationStatus.ACTIVE) return
        scheduleRepository.updateActivationHeader(
            activation.copy(
                status = ActivationStatus.CANCELLED,
                endedAtMillis = timeProvider.nowMillis(),
                revision = activation.revision + 1
            )
        )
        val state = scheduleRepository.scheduleState()
        if (state.activeActivationId == activationId) {
            scheduleRepository.setScheduleState(
                state.copy(activeActivationId = null, selectedOccurrenceId = null)
            )
        }
    }
}

/** One occurrence's resulting schedule after a move or mode switch (read-only preview). */
data class OccurrenceDateChange(
    val occurrenceId: Long,
    val scheduledEpochDay: Long?,
    val notBeforeEpochDay: Long? = null
)

/**
 * Moves one pending occurrence. In chosen-weekday mode its scheduled day and every later **pending**
 * occurrence are reflowed from the new date so the block keeps its chosen weekdays without
 * compressing; started (`IN_PROGRESS`) and resolved occurrences are never touched. In sequence mode
 * it only sets a "not before" hint and queue order is untouched.
 */
class MoveWorkoutOccurrenceUseCase(
    private val scheduleRepository: WorkoutScheduleRepository,
    private val previewSchedule: PreviewWorkoutScheduleUseCase
) {
    suspend operator fun invoke(occurrenceId: Long, newEpochDay: Long) {
        val occurrence = requireMoved(occurrenceId)
        val activation = requireActive(occurrence.activationId)

        if (activation.mode == ScheduleMode.SEQUENCE) {
            scheduleRepository.updateOccurrence(
                occurrence.copy(notBeforeEpochDay = newEpochDay, revision = occurrence.revision + 1)
            )
            return
        }
        pendingSuffix(occurrence, activation, newEpochDay).forEach { (pending, date) ->
            scheduleRepository.updateOccurrence(
                pending.copy(scheduledEpochDay = date, revision = pending.revision + 1)
            )
        }
    }

    /** The resulting dates for the moved occurrence and its pending suffix, without writing. */
    suspend fun preview(occurrenceId: Long, newEpochDay: Long): List<OccurrenceDateChange> {
        val occurrence = requireMoved(occurrenceId)
        val activation = requireActive(occurrence.activationId)
        if (activation.mode == ScheduleMode.SEQUENCE) {
            return listOf(
                OccurrenceDateChange(occurrence.id, null, notBeforeEpochDay = newEpochDay)
            )
        }
        return pendingSuffix(occurrence, activation, newEpochDay).map { (pending, date) ->
            OccurrenceDateChange(pending.id, scheduledEpochDay = date)
        }
    }

    private suspend fun requireActive(activationId: Long): TrainingActivation {
        val activation = scheduleRepository.getActivation(activationId)
            ?: throw ScheduleException(
                "That training block no longer exists",
                ScheduleFailure.BLOCK_NOT_FOUND
            )
        if (activation.status != ActivationStatus.ACTIVE) {
            throw ScheduleException(
                "Only the active block can be rescheduled",
                ScheduleFailure.ONLY_ACTIVE_BLOCK_CAN_RESCHEDULE
            )
        }
        return activation
    }

    private suspend fun requireMoved(occurrenceId: Long): WorkoutOccurrence {
        val occurrence = scheduleRepository.getOccurrence(occurrenceId)
            ?: throw ScheduleException(
                "That workout no longer exists",
                ScheduleFailure.WORKOUT_NOT_FOUND
            )
        if (occurrence.status != OccurrenceStatus.PENDING) {
            throw ScheduleException(
                "Only a pending workout can be moved",
                ScheduleFailure.ONLY_PENDING_WORKOUT_CAN_MOVE
            )
        }
        return occurrence
    }

    private suspend fun pendingSuffix(
        occurrence: WorkoutOccurrence,
        activation: TrainingActivation,
        newEpochDay: Long
    ): List<Pair<WorkoutOccurrence, Long?>> {
        val occurrences = scheduleRepository.occurrences(activation.id)
            .sortedBy { it.queuePosition }
        val index = occurrences.indexOfFirst { it.id == occurrence.id }
        val suffix = occurrences.drop(index).filter { it.status == OccurrenceStatus.PENDING }
        val dates = previewSchedule(
            count = suffix.size,
            startEpochDay = newEpochDay,
            mode = ScheduleMode.WEEKDAY,
            weekdays = activation.weekdays,
            startToday = true
        )
        return suffix.mapIndexed { position, pending -> pending to dates.getOrNull(position) }
    }
}

/**
 * Switches the active block between chosen-weekday and next-workout-sequence scheduling. The new
 * schedule is validated before anything is written; queued ids and recorded work are preserved, and
 * only **pending** occurrences' dates change (started/resolved occurrences keep their dates).
 */
class SwitchScheduleModeUseCase(
    private val scheduleRepository: WorkoutScheduleRepository,
    private val previewSchedule: PreviewWorkoutScheduleUseCase
) {
    suspend operator fun invoke(
        activationId: Long,
        mode: ScheduleMode,
        weekdays: Set<DayOfWeek>,
        startEpochDay: Long
    ) {
        val activation = requireActive(activationId)
        val pending = pendingOccurrences(activationId)
        val dates = datesFor(mode, weekdays, pending.size, startEpochDay)
        scheduleRepository.updateActivationHeader(
            activation.copy(mode = mode, weekdays = weekdays, revision = activation.revision + 1)
        )
        pending.forEachIndexed { position, occurrence ->
            scheduleRepository.updateOccurrence(
                occurrence.copy(
                    scheduledEpochDay = if (mode == ScheduleMode.WEEKDAY) {
                        dates?.getOrNull(position)
                    } else {
                        null
                    },
                    notBeforeEpochDay = if (mode == ScheduleMode.WEEKDAY) {
                        null
                    } else {
                        occurrence.notBeforeEpochDay
                    },
                    revision = occurrence.revision + 1
                )
            )
        }
    }

    /** The resulting dates for each pending occurrence under the new mode, without writing. */
    suspend fun preview(
        activationId: Long,
        mode: ScheduleMode,
        weekdays: Set<DayOfWeek>,
        startEpochDay: Long
    ): List<OccurrenceDateChange> {
        requireActive(activationId)
        val pending = pendingOccurrences(activationId)
        val dates = datesFor(mode, weekdays, pending.size, startEpochDay)
        return pending.mapIndexed { position, occurrence ->
            OccurrenceDateChange(
                occurrenceId = occurrence.id,
                scheduledEpochDay = if (mode == ScheduleMode.WEEKDAY) {
                    dates?.getOrNull(position)
                } else {
                    null
                }
            )
        }
    }

    private suspend fun requireActive(activationId: Long): TrainingActivation {
        val activation = scheduleRepository.getActivation(activationId)
            ?: throw ScheduleException(
                "That training block no longer exists",
                ScheduleFailure.BLOCK_NOT_FOUND
            )
        if (activation.status != ActivationStatus.ACTIVE) {
            throw ScheduleException(
                "Only the active block can be rescheduled",
                ScheduleFailure.ONLY_ACTIVE_BLOCK_CAN_RESCHEDULE
            )
        }
        return activation
    }

    private suspend fun pendingOccurrences(activationId: Long): List<WorkoutOccurrence> =
        scheduleRepository.occurrences(activationId)
            .sortedBy { it.queuePosition }
            .filter { it.status == OccurrenceStatus.PENDING }

    private fun datesFor(
        mode: ScheduleMode,
        weekdays: Set<DayOfWeek>,
        count: Int,
        startEpochDay: Long
    ): List<Long?>? = if (mode == ScheduleMode.WEEKDAY) {
        previewSchedule(count, startEpochDay, ScheduleMode.WEEKDAY, weekdays)
    } else {
        null
    }
}

/**
 * Re-prescribes a workout that has not started. Once any set is logged the prescription is frozen;
 * general later changes must be template edits. The separate occurrence-replacement action may
 * replace only an untouched slot, never a slot with attributed sets.
 */
class EditUnstartedOccurrenceUseCase(
    private val scheduleRepository: WorkoutScheduleRepository,
    private val workoutLogRepository: WorkoutLogRepository,
    private val catalog: ExerciseCatalog
) {
    suspend operator fun invoke(occurrenceId: Long, drafts: List<OccurrenceEntryDraft>) {
        val occurrence = scheduleRepository.getOccurrence(occurrenceId)
            ?: throw ScheduleException(
                "That workout no longer exists",
                ScheduleFailure.WORKOUT_NOT_FOUND
            )
        if (occurrence.status != OccurrenceStatus.PENDING) {
            throw ScheduleException(
                "A workout can only be edited before it starts",
                ScheduleFailure.ONLY_BEFORE_START_CAN_EDIT
            )
        }
        if (workoutLogRepository.setsForOccurrence(occurrenceId).isNotEmpty()) {
            throw ScheduleException(
                "A workout with logged sets can no longer be edited",
                ScheduleFailure.WORKOUT_HAS_RECORDED_SETS
            )
        }
        if (drafts.isEmpty()) {
            throw ScheduleException(
                "A workout needs at least one exercise",
                ScheduleFailure.WORKOUT_NEEDS_EXERCISE
            )
        }

        val byId = catalog.all().associateBy { it.id }
        val entries = preserveUnchangedSupersets(
            existing = occurrence.entries,
            rebuilt = drafts.mapIndexed { index, draft ->
                try {
                    PrescriptionBounds.validate(
                        draft.sets,
                        draft.reps,
                        draft.durationSeconds,
                        draft.weightKg,
                        draft.distanceMeters,
                        draft.forceNewtons
                    )
                } catch (error: RoutineTemplateException) {
                    throw ScheduleException(
                        error.message ?: "Invalid prescription",
                        ScheduleFailure.PRESCRIPTION_NOT_VALID
                    )
                }
                val exercise = byId[draft.exerciseId]
                    ?: throw ScheduleException(
                        "That exercise no longer exists",
                        ScheduleFailure.EXERCISE_NOT_FOUND
                    )
                val (kind, weightKg) = WorkoutLoadPolicy.reconcile(
                    exercise.loadCapability,
                    draft.loadKind,
                    draft.weightKg
                )
                // An edit re-prescribes the slot; the approved rule and the ordered targets travel with
                // the same exercise rather than being silently discarded by a sets/reps change. Ordered
                // targets are kept only when the slot still prescribes the same number of sets AND is
                // still measured by reps, because the list is rep work and the count is one value.
                // Pairing is restored below, and only when both members are unchanged and still
                // adjacent.
                val matchingEntries = occurrence.entries.filter {
                    it.exerciseId == draft.exerciseId
                }
                if (matchingEntries.size > 1) {
                    throw ScheduleException(
                        "An exercise slot cannot be matched unambiguously",
                        ScheduleFailure.SLOT_NOT_UNIQUE
                    )
                }
                val existing = matchingEntries.singleOrNull()
                val existingCluster = existing?.cluster
                val compatibleCluster = existingCluster?.takeIf {
                    draft.reps != null &&
                        draft.durationSeconds == null &&
                        draft.distanceMeters == null &&
                        draft.forceNewtons == null &&
                        kind == com.hydrafit.app.core.domain.workout.LoadKind.EXTERNAL &&
                        weightKg != null &&
                        weightKg > 0.0 &&
                        draft.reps == it.openingSegment.reps &&
                        weightKg == it.openingSegment.weightKg
                }
                if (existingCluster != null && compatibleCluster == null) {
                    throw ScheduleException(
                        "A cluster prescription requires compatible reps and external load",
                        ScheduleFailure.CLUSTER_NEEDS_REPS_AND_LOAD
                    )
                }
                val preservedTargets = existing?.setTargets
                    ?.takeIf { it.sets == draft.sets && draft.reps != null }
                OccurrenceEntry(
                    sourceActivationEntryId = null,
                    position = index,
                    exerciseId = draft.exerciseId,
                    exerciseName = exercise.name,
                    movementPattern = exercise.movementPattern,
                    requiredEquipment = exercise.requiredEquipment,
                    involvements = exercise.effectiveInvolvements,
                    isUnilateral = exercise.isUnilateral,
                    sets = draft.sets,
                    reps = draft.reps,
                    durationSeconds = draft.durationSeconds,
                    distanceMeters = draft.distanceMeters,
                    forceNewtons = draft.forceNewtons,
                    weightKg = weightKg,
                    loadCapability = exercise.loadCapability,
                    loadKind = kind,
                    progressionPolicy = existing?.progressionPolicy,
                    setTargets = preservedTargets,
                    cluster = compatibleCluster
                )
            }
        )
        try {
            validateSupersets(entries.map { it.exerciseId to it.superset })
        } catch (error: IllegalArgumentException) {
            throw ScheduleException(
                error.message ?: "A superset would no longer be valid",
                ScheduleFailure.SUPERSET_NOT_VALID
            )
        }
        scheduleRepository.replaceOccurrenceEntries(occurrenceId, entries)
        scheduleRepository.updateOccurrence(occurrence.copy(revision = occurrence.revision + 1))
    }
}

/**
 * Restores a stored pair onto the rebuilt entries only when both of its members are still present,
 * unchanged, and adjacent. A replaced or moved member drops the whole pair rather than leaving one
 * slot paired with nothing, which the routine and activation validators would reject.
 *
 * Duplicate exercise ids make membership ambiguous, so such a workout keeps no pairs; the user can
 * re-pair explicitly.
 */
internal fun preserveUnchangedSupersets(
    existing: List<OccurrenceEntry>,
    rebuilt: List<OccurrenceEntry>
): List<OccurrenceEntry> {
    if (rebuilt.map { it.exerciseId }.toSet().size != rebuilt.size) return rebuilt
    val result = rebuilt.toMutableList()
    val groups = existing.mapNotNull { it.superset }.distinctBy { it.key }
    groups.forEach { group ->
        val memberIds = existing.filter { it.superset?.key == group.key }
            .map { it.exerciseId }
            .distinct()
        if (memberIds.size != 2) return@forEach
        val first = rebuilt.indexOfFirst { it.exerciseId == memberIds[0] }
        val second = rebuilt.indexOfFirst { it.exerciseId == memberIds[1] }
        if (first < 0 || second < 0 || kotlin.math.abs(first - second) != 1) return@forEach
        result[first] = result[first].copy(superset = group)
        result[second] = result[second].copy(superset = group)
    }
    return result
}
