package com.hydrafit.app.feature.routines

import com.hydrafit.app.core.domain.engine.SetPrescriptionShape
import com.hydrafit.app.core.domain.engine.SlotProgressionPolicy
import com.hydrafit.app.core.domain.engine.SlotSetTargets
import com.hydrafit.app.core.domain.engine.SplitFocus
import com.hydrafit.app.core.domain.routine.ClusterKind
import com.hydrafit.app.core.domain.routine.ClusterPrescription
import com.hydrafit.app.core.domain.routine.RoutineTemplate
import com.hydrafit.app.core.domain.routine.RoutineTemplateFailure
import com.hydrafit.app.core.domain.routine.Superset
import com.hydrafit.app.core.domain.schedule.OccurrenceDateChange
import com.hydrafit.app.core.domain.schedule.ScheduleFailure
import com.hydrafit.app.core.domain.schedule.ScheduleMode
import com.hydrafit.app.core.domain.schedule.TrainingActivation
import com.hydrafit.app.core.domain.schedule.WorkoutOccurrence
import com.hydrafit.app.core.domain.time.DayOfWeek
import com.hydrafit.app.core.domain.unit.DistanceUnit
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.userdata.presentation.PresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.currentPresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.formatLocalizedDecimal

/**
 * Renders a weight for display with the live presentation format: at most one decimal place, the
 * locale decimal separator, and a trailing `.0` dropped. Stored kilograms are never rounded through
 * this text; editable prefills use the exact text helper instead.
 */
internal fun formatRoutineWeightForDisplay(
    value: Double,
    format: PresentationNumberFormat = currentPresentationNumberFormat()
): String = formatLocalizedDecimal(value, format)

/** A catalog exercise the routine editor can pick; [isExcluded] marks an EX-01 exclusion. */
data class RoutineExerciseOption(val id: String, val name: String, val isExcluded: Boolean = false)

/** Which measurement a slot is prescribed in; they are exclusive, never two and never none. */
enum class EntryMetric { REPETITIONS, DURATION, DISTANCE, FORCE }

/** One editable prescription slot; numbers stay as text until save so partial input is allowed. */
data class EditorEntry(
    val id: Long = 0,
    val exerciseId: String,
    val name: String,
    val sets: String,
    val reps: String,
    val weight: String,
    /** What the weight means under the exercise's capability; drives save and display. */
    val loadKind: LoadKind = LoadKind.EXTERNAL,
    /** The selected measurement; only its field is shown and only its value is saved. */
    val metric: EntryMetric = EntryMetric.REPETITIONS,
    /** Whole seconds as text, used when [metric] is [EntryMetric.DURATION]. */
    val durationSeconds: String = "",
    /** Distance as text in [RoutineEditorState.distanceUnit], used when [metric] is DISTANCE. */
    val distance: String = "",
    /** Measured force in canonical newtons as text, used when [metric] is [EntryMetric.FORCE]. */
    val forceNewtons: String = "",
    /** The approved progression policy for this slot, or null when the user has not set one. */
    val progressionPolicy: SlotProgressionPolicy? = null,
    /** The slot's ordered per-set targets, or null when its sets share one repeated prescription. */
    val setTargets: SlotSetTargets? = null,
    /** The pair this slot belongs to with its next slot, or null when the slot is unpaired. */
    val superset: Superset? = null,
    /** The slot's ordered cluster prescription, or null for ordinary work. */
    val cluster: ClusterPrescription? = null
) {
    /** The prescribed rep count, or null when the slot is timed. */
    val repsValue: Int?
        get() = if (metric == EntryMetric.REPETITIONS) reps.toIntOrNull() else null

    /** The prescribed whole seconds, or null when the slot is counted or measured by force. */
    val durationValue: Int?
        get() = if (metric == EntryMetric.DURATION) durationSeconds.toIntOrNull() else null

    /** True when the slot can carry a cluster: rep-based work with an external load. */
    val canCarryCluster: Boolean
        get() = metric == EntryMetric.REPETITIONS && loadKind == LoadKind.EXTERNAL
}

data class EditorWorkout(
    val id: Long = 0,
    val name: String,
    val focus: SplitFocus?,
    val entries: List<EditorEntry> = emptyList()
)

/** The full editor draft; [id] == 0 is a new routine, and [unit] is frozen at open time. */
data class RoutineEditorState(
    val id: Long,
    val revision: Int,
    val sourcePlanId: Long?,
    val name: String,
    val unit: WeightUnit,
    /** The distance unit frozen at open time, so a mid-edit preference change cannot rewrite rows. */
    val distanceUnit: DistanceUnit = DistanceUnit.METERS,
    val workouts: List<EditorWorkout> = emptyList(),
    /** The number format frozen at open time, so a locale change cannot reinterpret typed values. */
    val numberFormat: PresentationNumberFormat = PresentationNumberFormat('.')
)

/** Which progression-policy field is invalid; the dialog shows the matching localized message. */
enum class ProgressionPolicyError { REPS_RANGE, INCREMENT, EQUIPMENT_ID }

/** The progression-policy dialog draft for one slot; numbers stay as text until save. */
data class ProgressionPolicyEditorState(
    val workoutIndex: Int,
    val entryIndex: Int,
    val minReps: String,
    val maxReps: String,
    val incrementKg: String,
    val equipmentId: String,
    val error: ProgressionPolicyError? = null,
    /** The number format frozen when the dialog opened. */
    val numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
    /** The display weight unit frozen when the dialog opened. */
    val weightUnit: WeightUnit = WeightUnit.KG
)

/** Which per-set-prescription input is invalid; the dialog shows the matching localized message. */
enum class SetTargetsError { SETS_RANGE, REPS_RANGE, LOAD, ROUNDING, RIR_RANGE }

/**
 * The ordered-prescription dialog draft for one slot; numbers stay as text until apply so partial
 * input is allowed. [preview] is the result the current inputs would build, or null while they are
 * not yet a valid request, so the dialog can show the targets before anything is applied.
 */
data class SetTargetsEditorState(
    val workoutIndex: Int,
    val entryIndex: Int,
    val shape: SetPrescriptionShape = SetPrescriptionShape.STRAIGHT,
    val sets: String,
    val startReps: String,
    val endReps: String,
    val startLoadKg: String,
    val endLoadKg: String,
    val roundToKg: String,
    val targetRir: String,
    val error: SetTargetsError? = null,
    val preview: SlotSetTargets? = null,
    /** The slot's current prescription, shown when the inputs do not yet build a valid one. */
    val storedTargets: SlotSetTargets? = null,
    /** The number format frozen when the dialog opened. */
    val numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
    /** The display weight unit frozen when the dialog opened. */
    val weightUnit: WeightUnit = WeightUnit.KG
)

/** Which pair input is invalid; the dialog shows the matching localized message. */
enum class SupersetError { TRANSITION_RANGE, PAIR_REST_RANGE, SAME_EXERCISE }

/**
 * The pair dialog draft for one slot and the slot after it; numbers stay as text until apply so
 * partial input is allowed. Nothing is written until the user applies.
 */
data class SupersetEditorState(
    val workoutIndex: Int,
    val entryIndex: Int,
    val transitionSeconds: String,
    val pairRestSeconds: String,
    val error: SupersetError? = null
)

/** One editable cluster segment; numbers stay as text until apply so partial input is allowed. */
data class ClusterSegmentEditorState(
    val reps: String = "",
    val loadKg: String = "",
    val rir: String = ""
)

/** Which cluster input is invalid; the dialog shows the matching localized message. */
enum class ClusterError {
    TOO_FEW_SEGMENTS,
    TOO_MANY_SEGMENTS,
    DROP_LOAD_NOT_DECREASING,
    REST_PAUSE_LOAD_NOT_REPEATED,
    REST_PAUSE_NO_REST,
    REPS_RANGE,
    LOAD,
    RIR_RANGE,
    REST_RANGE
}

/**
 * The cluster dialog draft for one slot. A new cluster opens with the minimum two empty segment
 * rows and no invented numbers; a stored cluster seeds every field from its value. Adding and
 * removing segments stays within the domain's segment bounds.
 */
data class ClusterEditorState(
    val workoutIndex: Int,
    val entryIndex: Int,
    val kind: ClusterKind = ClusterKind.DROP_SET,
    val segments: List<ClusterSegmentEditorState> =
        List(ClusterPrescription.MIN_SEGMENTS) { ClusterSegmentEditorState() },
    val restSeconds: String = "",
    val error: ClusterError? = null,
    /** The number format frozen when the dialog opened. */
    val numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
    /** The display weight unit frozen when the dialog opened. */
    val weightUnit: WeightUnit = WeightUnit.KG
)

/** Which workout/entry the exercise picker is filling; [replaceEntryIndex] null means "add". */
data class ExercisePickerState(
    val workoutIndex: Int,
    val replaceEntryIndex: Int? = null,
    val query: String = ""
)

data class ActivationUiState(
    val templateId: Long,
    val templateName: String,
    val workoutCount: Int,
    val mode: ScheduleMode = ScheduleMode.WEEKDAY,
    val weekdays: Set<DayOfWeek> = DefaultWeekdays,
    val startToday: Boolean = true,
    val startEpochDay: Long,
    val preview: List<Long?> = emptyList(),
    /** True when a block is already active, so the replacement choice is worth showing. */
    val hasActiveBlock: Boolean = false,
    val replaceActive: Boolean = false,
    val error: RoutinesFailure? = null
)

/**
 * A failure the screen shows. The reason selects localized text; [detail] is the English message,
 * shown only for a failure that has no reason (or none this screen has text for).
 */
data class RoutinesFailure(
    val template: RoutineTemplateFailure? = null,
    val schedule: ScheduleFailure? = null,
    val detail: String? = null
)

val DefaultWeekdays: Set<DayOfWeek> = setOf(
    DayOfWeek.MONDAY,
    DayOfWeek.WEDNESDAY,
    DayOfWeek.FRIDAY
)

/** A postponement awaiting confirmation, with the dates the pending suffix would move to. */
data class PendingPostpone(
    val occurrenceId: Long,
    val newEpochDay: Long,
    val changes: List<OccurrenceDateChange>
)

/** A schedule-mode change awaiting confirmation, with the dates pending workouts would take. */
data class PendingSwitchMode(
    val mode: ScheduleMode,
    val weekdays: Set<DayOfWeek>,
    val startEpochDay: Long,
    val changes: List<OccurrenceDateChange>
)

data class RoutinesUiState(
    val templates: List<RoutineTemplate> = emptyList(),
    val isLoading: Boolean = true,
    /** True when the template read failed; loaded templates and any open editor are kept. */
    val templatesLoadFailed: Boolean = false,
    val exercises: List<RoutineExerciseOption> = emptyList(),
    val editor: RoutineEditorState? = null,
    val picker: ExercisePickerState? = null,
    val progressionPolicyEditor: ProgressionPolicyEditorState? = null,
    val setTargetsEditor: SetTargetsEditorState? = null,
    val supersetEditor: SupersetEditorState? = null,
    val clusterEditor: ClusterEditorState? = null,
    /** Active EX-01 exclusions, so routine entries can be marked in place. */
    val excludedExerciseIds: Set<String> = emptySet(),
    val activation: ActivationUiState? = null,
    val activeActivation: TrainingActivation? = null,
    val occurrences: List<WorkoutOccurrence> = emptyList(),
    /** True when the active block itself could not be read. */
    val activationLoadFailed: Boolean = false,
    /** True when the active block's schedule read failed; loaded occurrences are kept. */
    val occurrencesLoadFailed: Boolean = false,
    val pendingPostpone: PendingPostpone? = null,
    val pendingSwitchMode: PendingSwitchMode? = null,
    val weightUnit: WeightUnit = WeightUnit.KG,
    val message: RoutinesFailure? = null
)
