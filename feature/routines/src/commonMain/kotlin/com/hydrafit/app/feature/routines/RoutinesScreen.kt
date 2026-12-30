package com.hydrafit.app.feature.routines

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hydrafit.app.core.domain.engine.SetPrescriptionShape
import com.hydrafit.app.core.domain.engine.SetTarget
import com.hydrafit.app.core.domain.engine.SlotProgressionPolicy
import com.hydrafit.app.core.domain.engine.SlotSetTargets
import com.hydrafit.app.core.domain.engine.SplitFocus
import com.hydrafit.app.core.domain.routine.ClusterPrescription
import com.hydrafit.app.core.domain.routine.PrescriptionBounds
import com.hydrafit.app.core.domain.routine.RoutineTemplate
import com.hydrafit.app.core.domain.routine.Superset
import com.hydrafit.app.core.domain.schedule.OccurrenceDateChange
import com.hydrafit.app.core.domain.schedule.OccurrenceStatus
import com.hydrafit.app.core.domain.schedule.ScheduleMode
import com.hydrafit.app.core.domain.schedule.WorkoutOccurrence
import com.hydrafit.app.core.domain.time.DayOfWeek
import com.hydrafit.app.core.domain.time.isoDateUtc
import com.hydrafit.app.core.domain.transfer.PrescriptionFailure
import com.hydrafit.app.core.domain.transfer.PrescriptionIdentityChoice
import com.hydrafit.app.core.domain.transfer.PrescriptionIdentityOption
import com.hydrafit.app.core.domain.transfer.PrescriptionImportCommitFailure
import com.hydrafit.app.core.domain.transfer.PrescriptionImportIssue
import com.hydrafit.app.core.domain.transfer.PrescriptionImportProblem
import com.hydrafit.app.core.domain.transfer.PrescriptionResolution
import com.hydrafit.app.core.domain.unit.DistanceUnit
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.exercisecontent.LocalExerciseNames
import com.hydrafit.app.core.exercisecontent.equipmentDisplayName
import com.hydrafit.app.core.exercisecontent.exerciseDisplayName
import com.hydrafit.app.core.ui.ScreenHeader
import hydrafit.feature.routines.generated.resources.Res
import hydrafit.feature.routines.generated.resources.focus_full_body
import hydrafit.feature.routines.generated.resources.focus_legs
import hydrafit.feature.routines.generated.resources.focus_lower
import hydrafit.feature.routines.generated.resources.focus_none
import hydrafit.feature.routines.generated.resources.focus_pull
import hydrafit.feature.routines.generated.resources.focus_push
import hydrafit.feature.routines.generated.resources.focus_upper
import hydrafit.feature.routines.generated.resources.routines_activate
import hydrafit.feature.routines.generated.resources.routines_activation_choose_date
import hydrafit.feature.routines.generated.resources.routines_activation_load_failed
import hydrafit.feature.routines.generated.resources.routines_activation_mode_sequence
import hydrafit.feature.routines.generated.resources.routines_activation_mode_weekday
import hydrafit.feature.routines.generated.resources.routines_activation_preview
import hydrafit.feature.routines.generated.resources.routines_activation_replace
import hydrafit.feature.routines.generated.resources.routines_activation_start_today
import hydrafit.feature.routines.generated.resources.routines_activation_title
import hydrafit.feature.routines.generated.resources.routines_activation_weekdays_label
import hydrafit.feature.routines.generated.resources.routines_active_progress
import hydrafit.feature.routines.generated.resources.routines_active_title
import hydrafit.feature.routines.generated.resources.routines_add_exercise
import hydrafit.feature.routines.generated.resources.routines_add_workout
import hydrafit.feature.routines.generated.resources.routines_advanced_hide
import hydrafit.feature.routines.generated.resources.routines_advanced_show
import hydrafit.feature.routines.generated.resources.routines_archive
import hydrafit.feature.routines.generated.resources.routines_archived_badge
import hydrafit.feature.routines.generated.resources.routines_archived_empty
import hydrafit.feature.routines.generated.resources.routines_archived_filter
import hydrafit.feature.routines.generated.resources.routines_back
import hydrafit.feature.routines.generated.resources.routines_cancel
import hydrafit.feature.routines.generated.resources.routines_cancel_block
import hydrafit.feature.routines.generated.resources.routines_cancel_block_confirm
import hydrafit.feature.routines.generated.resources.routines_cancel_block_message
import hydrafit.feature.routines.generated.resources.routines_cancel_block_title
import hydrafit.feature.routines.generated.resources.routines_cluster_action
import hydrafit.feature.routines.generated.resources.routines_cluster_summary
import hydrafit.feature.routines.generated.resources.routines_cluster_summary_load
import hydrafit.feature.routines.generated.resources.routines_confirm
import hydrafit.feature.routines.generated.resources.routines_delete
import hydrafit.feature.routines.generated.resources.routines_delete_message
import hydrafit.feature.routines.generated.resources.routines_delete_title
import hydrafit.feature.routines.generated.resources.routines_distance_input_label
import hydrafit.feature.routines.generated.resources.routines_distance_label
import hydrafit.feature.routines.generated.resources.routines_duplicate
import hydrafit.feature.routines.generated.resources.routines_edit
import hydrafit.feature.routines.generated.resources.routines_editor_edit_title
import hydrafit.feature.routines.generated.resources.routines_editor_new_title
import hydrafit.feature.routines.generated.resources.routines_empty
import hydrafit.feature.routines.generated.resources.routines_entry_excluded
import hydrafit.feature.routines.generated.resources.routines_finish_block
import hydrafit.feature.routines.generated.resources.routines_focus_label
import hydrafit.feature.routines.generated.resources.routines_force_label
import hydrafit.feature.routines.generated.resources.routines_force_unit
import hydrafit.feature.routines.generated.resources.routines_load_failed
import hydrafit.feature.routines.generated.resources.routines_load_retry
import hydrafit.feature.routines.generated.resources.routines_more_actions
import hydrafit.feature.routines.generated.resources.routines_move_down
import hydrafit.feature.routines.generated.resources.routines_move_up
import hydrafit.feature.routines.generated.resources.routines_name_label
import hydrafit.feature.routines.generated.resources.routines_new
import hydrafit.feature.routines.generated.resources.routines_no_active
import hydrafit.feature.routines.generated.resources.routines_occurrence_finished
import hydrafit.feature.routines.generated.resources.routines_occurrence_in_progress
import hydrafit.feature.routines.generated.resources.routines_occurrence_not_before
import hydrafit.feature.routines.generated.resources.routines_occurrence_partial
import hydrafit.feature.routines.generated.resources.routines_occurrence_pending
import hydrafit.feature.routines.generated.resources.routines_occurrence_scheduled
import hydrafit.feature.routines.generated.resources.routines_occurrence_skipped
import hydrafit.feature.routines.generated.resources.routines_occurrence_unscheduled
import hydrafit.feature.routines.generated.resources.routines_occurrences_load_failed
import hydrafit.feature.routines.generated.resources.routines_picker_empty
import hydrafit.feature.routines.generated.resources.routines_picker_excluded
import hydrafit.feature.routines.generated.resources.routines_picker_title
import hydrafit.feature.routines.generated.resources.routines_postpone
import hydrafit.feature.routines.generated.resources.routines_postpone_title
import hydrafit.feature.routines.generated.resources.routines_prescription_commit_exists
import hydrafit.feature.routines.generated.resources.routines_prescription_commit_not_importable
import hydrafit.feature.routines.generated.resources.routines_prescription_commit_nothing
import hydrafit.feature.routines.generated.resources.routines_prescription_error_duplicate_id
import hydrafit.feature.routines.generated.resources.routines_prescription_error_invalid_value
import hydrafit.feature.routines.generated.resources.routines_prescription_error_malformed
import hydrafit.feature.routines.generated.resources.routines_prescription_error_over_limit
import hydrafit.feature.routines.generated.resources.routines_prescription_error_read
import hydrafit.feature.routines.generated.resources.routines_prescription_error_too_large
import hydrafit.feature.routines.generated.resources.routines_prescription_error_unsupported_version
import hydrafit.feature.routines.generated.resources.routines_prescription_export_action
import hydrafit.feature.routines.generated.resources.routines_prescription_import_cancel
import hydrafit.feature.routines.generated.resources.routines_prescription_import_choice_accept_equipment
import hydrafit.feature.routines.generated.resources.routines_prescription_import_choice_create
import hydrafit.feature.routines.generated.resources.routines_prescription_import_choice_map
import hydrafit.feature.routines.generated.resources.routines_prescription_import_close
import hydrafit.feature.routines.generated.resources.routines_prescription_import_confirm
import hydrafit.feature.routines.generated.resources.routines_prescription_import_description
import hydrafit.feature.routines.generated.resources.routines_prescription_import_missing_equipment
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_equipment
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_identity_conflict
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_invalid_choice
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_invalid_routine
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_name_collision
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_no_routines
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_reconciled_cluster
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_reconciled_ordered
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_undecided
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problem_unknown
import hydrafit.feature.routines.generated.resources.routines_prescription_import_problems_title
import hydrafit.feature.routines.generated.resources.routines_prescription_import_resolution_collision
import hydrafit.feature.routines.generated.resources.routines_prescription_import_resolution_create
import hydrafit.feature.routines.generated.resources.routines_prescription_import_resolution_existing
import hydrafit.feature.routines.generated.resources.routines_prescription_import_resolution_id_conflict
import hydrafit.feature.routines.generated.resources.routines_prescription_import_resolution_unknown
import hydrafit.feature.routines.generated.resources.routines_prescription_import_summary
import hydrafit.feature.routines.generated.resources.routines_prescription_import_title
import hydrafit.feature.routines.generated.resources.routines_prescription_import_unsupported
import hydrafit.feature.routines.generated.resources.routines_prescription_import_used_by
import hydrafit.feature.routines.generated.resources.routines_prescription_section
import hydrafit.feature.routines.generated.resources.routines_progression_action
import hydrafit.feature.routines.generated.resources.routines_progression_clear
import hydrafit.feature.routines.generated.resources.routines_progression_equipment_label
import hydrafit.feature.routines.generated.resources.routines_progression_error_equipment
import hydrafit.feature.routines.generated.resources.routines_progression_error_increment
import hydrafit.feature.routines.generated.resources.routines_progression_error_reps_range
import hydrafit.feature.routines.generated.resources.routines_progression_increment_label
import hydrafit.feature.routines.generated.resources.routines_progression_max_reps_label
import hydrafit.feature.routines.generated.resources.routines_progression_min_reps_label
import hydrafit.feature.routines.generated.resources.routines_progression_summary
import hydrafit.feature.routines.generated.resources.routines_progression_summary_equipment
import hydrafit.feature.routines.generated.resources.routines_progression_title
import hydrafit.feature.routines.generated.resources.routines_remove
import hydrafit.feature.routines.generated.resources.routines_repeat_block
import hydrafit.feature.routines.generated.resources.routines_reps_label
import hydrafit.feature.routines.generated.resources.routines_save
import hydrafit.feature.routines.generated.resources.routines_saved_title
import hydrafit.feature.routines.generated.resources.routines_schedule_hide
import hydrafit.feature.routines.generated.resources.routines_schedule_show
import hydrafit.feature.routines.generated.resources.routines_search_label
import hydrafit.feature.routines.generated.resources.routines_seconds_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_action
import hydrafit.feature.routines.generated.resources.routines_set_targets_apply
import hydrafit.feature.routines.generated.resources.routines_set_targets_end_load_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_end_reps_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_error_load
import hydrafit.feature.routines.generated.resources.routines_set_targets_error_reps
import hydrafit.feature.routines.generated.resources.routines_set_targets_error_rir
import hydrafit.feature.routines.generated.resources.routines_set_targets_error_rounding
import hydrafit.feature.routines.generated.resources.routines_set_targets_error_sets
import hydrafit.feature.routines.generated.resources.routines_set_targets_load_single
import hydrafit.feature.routines.generated.resources.routines_set_targets_load_span
import hydrafit.feature.routines.generated.resources.routines_set_targets_preview_no_load
import hydrafit.feature.routines.generated.resources.routines_set_targets_preview_set
import hydrafit.feature.routines.generated.resources.routines_set_targets_preview_title
import hydrafit.feature.routines.generated.resources.routines_set_targets_reps_single
import hydrafit.feature.routines.generated.resources.routines_set_targets_reps_span
import hydrafit.feature.routines.generated.resources.routines_set_targets_rir
import hydrafit.feature.routines.generated.resources.routines_set_targets_rir_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_round_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_sets_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_shape_ascending_load
import hydrafit.feature.routines.generated.resources.routines_set_targets_shape_descending_load
import hydrafit.feature.routines.generated.resources.routines_set_targets_shape_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_shape_pyramid
import hydrafit.feature.routines.generated.resources.routines_set_targets_shape_straight
import hydrafit.feature.routines.generated.resources.routines_set_targets_start_load_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_start_reps_label
import hydrafit.feature.routines.generated.resources.routines_set_targets_summary
import hydrafit.feature.routines.generated.resources.routines_set_targets_title
import hydrafit.feature.routines.generated.resources.routines_sets_label
import hydrafit.feature.routines.generated.resources.routines_superset_action
import hydrafit.feature.routines.generated.resources.routines_superset_error_pair_rest
import hydrafit.feature.routines.generated.resources.routines_superset_error_same_exercise
import hydrafit.feature.routines.generated.resources.routines_superset_error_transition
import hydrafit.feature.routines.generated.resources.routines_superset_note
import hydrafit.feature.routines.generated.resources.routines_superset_pair_rest_label
import hydrafit.feature.routines.generated.resources.routines_superset_remove
import hydrafit.feature.routines.generated.resources.routines_superset_summary
import hydrafit.feature.routines.generated.resources.routines_superset_title
import hydrafit.feature.routines.generated.resources.routines_superset_transition_label
import hydrafit.feature.routines.generated.resources.routines_switch_mode
import hydrafit.feature.routines.generated.resources.routines_title
import hydrafit.feature.routines.generated.resources.routines_unarchive
import hydrafit.feature.routines.generated.resources.routines_weight_label
import hydrafit.feature.routines.generated.resources.routines_weight_optional
import hydrafit.feature.routines.generated.resources.routines_workout_count
import hydrafit.feature.routines.generated.resources.routines_workout_name_label
import hydrafit.feature.routines.generated.resources.weekday_friday
import hydrafit.feature.routines.generated.resources.weekday_monday
import hydrafit.feature.routines.generated.resources.weekday_saturday
import hydrafit.feature.routines.generated.resources.weekday_sunday
import hydrafit.feature.routines.generated.resources.weekday_thursday
import hydrafit.feature.routines.generated.resources.weekday_tuesday
import hydrafit.feature.routines.generated.resources.weekday_wednesday
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

/** Both the routine list and the editor keep a readable measure and center on wide windows. */
private val routinesContentMaxWidth = 800.dp

@Composable
fun RoutinesRoute(
    viewModel: RoutinesViewModel = koinViewModel(),
    shareViewModel: PrescriptionShareViewModel = koinViewModel(),
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val shareState by shareViewModel.state.collectAsStateWithLifecycle()
    // A save made elsewhere (e.g. SplitBuilder) may have landed after the long-lived collection
    // already ran; re-read on resume so the list is never stale.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    // An import appends routines through another repository, so re-read once it lands.
    LaunchedEffect(shareState.importPhase) {
        if (shareState.importPhase is PrescriptionImportPhase.Imported) viewModel.refresh()
    }
    RoutinesScreen(
        state = state,
        viewModel = viewModel,
        shareState = shareState,
        shareViewModel = shareViewModel,
        onBack = onBack
    )
}

@Composable
fun RoutinesScreen(
    state: RoutinesUiState,
    viewModel: RoutinesViewModel,
    shareState: PrescriptionShareUiState,
    shareViewModel: PrescriptionShareViewModel,
    onBack: () -> Unit = {}
) {
    if (state.editor != null) {
        RoutineEditor(
            editor = state.editor,
            message = state.message,
            excludedExerciseIds = state.excludedExerciseIds,
            viewModel = viewModel
        )
    } else {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .widthIn(max = routinesContentMaxWidth)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                ScreenHeader(
                    title = stringResource(Res.string.routines_title),
                    onBack = onBack,
                    backLabel = stringResource(Res.string.routines_back)
                )
                state.message?.let { message ->
                    MessageBanner(message = message.text(), onDismiss = viewModel::onMessageShown)
                }
                ActiveBlockSection(state = state, viewModel = viewModel)
                if (state.activationLoadFailed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(Res.string.routines_activation_load_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::refresh) {
                            Text(stringResource(Res.string.routines_load_retry))
                        }
                    }
                }
                var showArchived by rememberSaveable { mutableStateOf(false) }
                val listedTemplates = visibleRoutines(state.templates, showArchived)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.routines_saved_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = viewModel::onNewRoutine) {
                        Text(stringResource(Res.string.routines_new))
                    }
                }
                FilterChip(
                    selected = showArchived,
                    onClick = { showArchived = !showArchived },
                    label = { Text(stringResource(Res.string.routines_archived_filter)) }
                )
                if (state.templatesLoadFailed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(Res.string.routines_load_failed),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = viewModel::refresh) {
                            Text(stringResource(Res.string.routines_load_retry))
                        }
                    }
                }
                when {
                    state.isLoading -> CircularProgressIndicator()
                    listedTemplates.isNotEmpty() -> listedTemplates.forEach { template ->
                        TemplateRow(
                            template = template,
                            viewModel = viewModel,
                            canExport = shareState.isSupported,
                            onExportRequested = shareViewModel::onExportRequested
                        )
                    }
                    // A failed read already shows its own message; claiming "no routines yet"
                    // would assert an empty success the read never established.
                    state.templatesLoadFailed -> Unit
                    else -> Text(
                        stringResource(
                            if (showArchived) {
                                Res.string.routines_archived_empty
                            } else {
                                Res.string.routines_empty
                            }
                        )
                    )
                }
                PrescriptionTransferSection(
                    shareState = shareState,
                    shareViewModel = shareViewModel
                )
            }
        }
    }

    state.picker?.let { picker ->
        ExercisePickerDialog(
            exercises = state.exercises,
            query = picker.query,
            onQueryChanged = viewModel::onPickerQueryChanged,
            onSelected = viewModel::onPickerExerciseSelected,
            onDismiss = viewModel::onPickerDismissed
        )
    }
    state.progressionPolicyEditor?.let { policyEditor ->
        val hasExistingPolicy = state.editor
            ?.workouts?.getOrNull(policyEditor.workoutIndex)
            ?.entries?.getOrNull(policyEditor.entryIndex)
            ?.progressionPolicy != null
        ProgressionPolicyDialog(
            state = policyEditor,
            hasExistingPolicy = hasExistingPolicy,
            onMinRepsChanged = viewModel::onProgressionPolicyMinRepsChanged,
            onMaxRepsChanged = viewModel::onProgressionPolicyMaxRepsChanged,
            onIncrementChanged = viewModel::onProgressionPolicyIncrementChanged,
            onEquipmentIdChanged = viewModel::onProgressionPolicyEquipmentIdChanged,
            onSave = viewModel::onProgressionPolicySave,
            onClear = viewModel::onProgressionPolicyClear,
            onDismiss = viewModel::onProgressionPolicyDismissed
        )
    }
    state.setTargetsEditor?.let { setTargetsEditor ->
        val hasExistingTargets = state.editor
            ?.workouts?.getOrNull(setTargetsEditor.workoutIndex)
            ?.entries?.getOrNull(setTargetsEditor.entryIndex)
            ?.setTargets != null
        SetTargetsDialog(
            state = setTargetsEditor,
            hasExistingTargets = hasExistingTargets,
            onShapeChanged = viewModel::onSetTargetsShapeChanged,
            onSetsChanged = viewModel::onSetTargetsSetsChanged,
            onStartRepsChanged = viewModel::onSetTargetsStartRepsChanged,
            onEndRepsChanged = viewModel::onSetTargetsEndRepsChanged,
            onStartLoadChanged = viewModel::onSetTargetsStartLoadChanged,
            onEndLoadChanged = viewModel::onSetTargetsEndLoadChanged,
            onRoundToChanged = viewModel::onSetTargetsRoundToChanged,
            onRirChanged = viewModel::onSetTargetsRirChanged,
            onApply = viewModel::onSetTargetsApply,
            onClear = viewModel::onSetTargetsClear,
            onDismiss = viewModel::onSetTargetsDismissed
        )
    }
    state.supersetEditor?.let { supersetEditor ->
        SupersetDialog(
            state = supersetEditor,
            onTransitionChanged = viewModel::onSupersetTransitionChanged,
            onPairRestChanged = viewModel::onSupersetPairRestChanged,
            onApply = viewModel::onSupersetApply,
            onDismiss = viewModel::onSupersetDismissed
        )
    }
    state.clusterEditor?.let { clusterEditor ->
        val hasExistingCluster = state.editor
            ?.workouts?.getOrNull(clusterEditor.workoutIndex)
            ?.entries?.getOrNull(clusterEditor.entryIndex)
            ?.cluster != null
        ClusterPrescriptionDialog(
            state = clusterEditor,
            hasExistingCluster = hasExistingCluster,
            onKindChanged = viewModel::onClusterKindChanged,
            onSegmentRepsChanged = viewModel::onClusterSegmentRepsChanged,
            onSegmentLoadChanged = viewModel::onClusterSegmentLoadChanged,
            onSegmentRirChanged = viewModel::onClusterSegmentRirChanged,
            onRestChanged = viewModel::onClusterRestChanged,
            onAddSegment = viewModel::onClusterAddSegment,
            onRemoveSegment = viewModel::onClusterRemoveSegment,
            onApply = viewModel::onClusterApply,
            onClear = viewModel::onClusterClear,
            onDismiss = viewModel::onClusterDismissed
        )
    }
    state.activation?.let { activation ->
        ActivationDialog(
            activation = activation,
            onModeChanged = viewModel::onActivationModeChanged,
            onWeekdayToggled = viewModel::onActivationWeekdayToggled,
            onStartTodayChanged = viewModel::onActivationStartTodayChanged,
            onStartDateChosen = viewModel::onActivationStartDateChosen,
            onReplaceActiveChanged = viewModel::onActivationReplaceActiveChanged,
            onConfirm = viewModel::onConfirmActivation,
            onDismiss = viewModel::onActivationDismissed
        )
    }
    val occurrenceNames = occurrenceNames(state)
    state.pendingPostpone?.let { pending ->
        ScheduleChangeDialog(
            title = stringResource(Res.string.routines_postpone_title),
            changes = pending.changes,
            occurrenceNames = occurrenceNames,
            onConfirm = viewModel::onConfirmPostpone,
            onDismiss = viewModel::onPendingDismissed
        )
    }
    state.pendingSwitchMode?.let { pending ->
        ScheduleChangeDialog(
            title = stringResource(Res.string.routines_switch_mode),
            changes = pending.changes,
            occurrenceNames = occurrenceNames,
            onConfirm = viewModel::onConfirmSwitchMode,
            onDismiss = viewModel::onPendingDismissed
        )
    }
    (shareState.importPhase as? PrescriptionImportPhase.Reviewing)?.let { reviewing ->
        PrescriptionImportDialog(
            review = reviewing.review,
            exercises = shareState.exercises,
            busy = shareState.importInProgress,
            onChoiceChanged = shareViewModel::onIdentityChoiceChanged,
            onGapChanged = shareViewModel::onEquipmentGapChanged,
            onConfirm = shareViewModel::onImportConfirmed,
            onDismiss = shareViewModel::onImportDismissed
        )
    }
}

private fun occurrenceNames(state: RoutinesUiState): Map<Long, String> {
    val activation = state.activeActivation ?: return emptyMap()
    val workoutNames = activation.workouts.associate { it.id to it.name }
    return state.occurrences.associate { it.id to workoutNames[it.activationWorkoutId].orEmpty() }
}

/**
 * Selects the saved routines shown for the active filter. Archived routines are hidden by default
 * and are never mixed into the ordinary list; input order is preserved.
 */
internal fun visibleRoutines(
    templates: List<RoutineTemplate>,
    showArchived: Boolean
): List<RoutineTemplate> = templates.filter { it.isArchived == showArchived }

@Composable
private fun ScheduleChangeDialog(
    title: String,
    changes: List<OccurrenceDateChange>,
    occurrenceNames: Map<Long, String>,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                changes.forEach { change ->
                    val date = change.scheduledEpochDay ?: change.notBeforeEpochDay
                    Text(
                        text = occurrenceNames[change.occurrenceId].orEmpty() +
                            " → " + (date?.let(::epochDayLabel) ?: ""),
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(Res.string.routines_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.routines_cancel))
            }
        }
    )
}

@Composable
private fun MessageBanner(message: String, onDismiss: () -> Unit) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(text = message, modifier = Modifier.weight(1f))
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.routines_cancel))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveBlockSection(state: RoutinesUiState, viewModel: RoutinesViewModel) {
    var showSchedule by rememberSaveable { mutableStateOf(false) }
    var confirmCancelBlock by rememberSaveable { mutableStateOf(false) }
    if (confirmCancelBlock) {
        AlertDialog(
            onDismissRequest = { confirmCancelBlock = false },
            title = { Text(stringResource(Res.string.routines_cancel_block_title)) },
            text = { Text(stringResource(Res.string.routines_cancel_block_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCancelBlock = false
                        viewModel.onCancelBlock()
                    }
                ) {
                    Text(stringResource(Res.string.routines_cancel_block_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancelBlock = false }) {
                    Text(stringResource(Res.string.routines_cancel))
                }
            }
        )
    }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(Res.string.routines_active_title),
                style = MaterialTheme.typography.titleMedium
            )
            val activation = state.activeActivation
            if (activation == null) {
                // A failed read already shows its own banner; never also claim there is no block.
                if (!state.activationLoadFailed) {
                    Text(
                        text = stringResource(Res.string.routines_no_active),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                return@Column
            }
            Text(
                text = activation.name,
                style = MaterialTheme.typography.titleLarge
            )
            if (state.occurrencesLoadFailed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.routines_occurrences_load_failed),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = viewModel::refresh) {
                        Text(stringResource(Res.string.routines_load_retry))
                    }
                }
            }
            val resolved = state.occurrences.count { it.isResolved }
            Text(
                text = stringResource(
                    Res.string.routines_active_progress,
                    resolved,
                    state.occurrences.size
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            TextButton(onClick = { showSchedule = !showSchedule }) {
                Text(
                    stringResource(
                        if (showSchedule) {
                            Res.string.routines_schedule_hide
                        } else {
                            Res.string.routines_schedule_show
                        }
                    )
                )
            }
            if (showSchedule) {
                val workoutNames = activation.workouts.associate { it.id to it.name }
                state.occurrences.sortedBy { it.queuePosition }.forEach { occurrence ->
                    OccurrenceRow(
                        occurrence = occurrence,
                        workoutName = workoutNames[occurrence.activationWorkoutId].orEmpty(),
                        onPostpone = viewModel::onPostpone
                    )
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = viewModel::onSwitchScheduleMode) {
                    Text(stringResource(Res.string.routines_switch_mode))
                }
                TextButton(onClick = viewModel::onRepeatBlock) {
                    Text(stringResource(Res.string.routines_repeat_block))
                }
                TextButton(onClick = viewModel::onFinishBlock) {
                    Text(stringResource(Res.string.routines_finish_block))
                }
                TextButton(onClick = { confirmCancelBlock = true }) {
                    Text(stringResource(Res.string.routines_cancel_block))
                }
            }
        }
    }
}

@Composable
private fun OccurrenceRow(
    occurrence: WorkoutOccurrence,
    workoutName: String,
    onPostpone: (Long, Long) -> Unit
) {
    var showPostpone by rememberSaveable(occurrence.id) { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = workoutName, style = MaterialTheme.typography.titleSmall)
            Text(
                text = occurrenceScheduleText(occurrence),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = occurrenceStatusText(occurrence.status),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!occurrence.isResolved) {
            TextButton(onClick = { showPostpone = true }) {
                Text(stringResource(Res.string.routines_postpone))
            }
        }
    }
    if (showPostpone) {
        DatePickerSheet(
            title = stringResource(Res.string.routines_postpone_title),
            initialEpochDay = occurrence.scheduledEpochDay,
            onConfirm = { epochDay ->
                showPostpone = false
                onPostpone(occurrence.id, epochDay)
            },
            onDismiss = { showPostpone = false }
        )
    }
}

@Composable
private fun occurrenceStatusText(status: OccurrenceStatus): String = when (status) {
    OccurrenceStatus.PENDING -> stringResource(Res.string.routines_occurrence_pending)
    OccurrenceStatus.IN_PROGRESS -> stringResource(Res.string.routines_occurrence_in_progress)
    OccurrenceStatus.FINISHED -> stringResource(Res.string.routines_occurrence_finished)
    OccurrenceStatus.FINISHED_PARTIAL -> stringResource(Res.string.routines_occurrence_partial)
    OccurrenceStatus.SKIPPED -> stringResource(Res.string.routines_occurrence_skipped)
}

@Composable
private fun occurrenceScheduleText(occurrence: WorkoutOccurrence): String {
    val scheduled = occurrence.scheduledEpochDay
    val notBefore = occurrence.notBeforeEpochDay
    return when {
        scheduled != null ->
            stringResource(Res.string.routines_occurrence_scheduled, epochDayLabel(scheduled))
        notBefore != null ->
            stringResource(Res.string.routines_occurrence_not_before, epochDayLabel(notBefore))
        else -> stringResource(Res.string.routines_occurrence_unscheduled)
    }
}

private fun epochDayLabel(epochDay: Long): String = isoDateUtc(epochDay * MILLIS_PER_DAY)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateRow(
    template: RoutineTemplate,
    viewModel: RoutinesViewModel,
    canExport: Boolean,
    onExportRequested: (RoutineTemplate) -> Unit
) {
    var confirmDelete by rememberSaveable(template.id) { mutableStateOf(false) }
    var showActions by remember { mutableStateOf(false) }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = template.name,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                if (template.isArchived) {
                    Text(
                        text = stringResource(Res.string.routines_archived_badge),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Text(
                text = stringResource(Res.string.routines_workout_count, template.workouts.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val archiveLabel = if (template.isArchived) {
                Res.string.routines_unarchive
            } else {
                Res.string.routines_archive
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { viewModel.onEditRoutine(template) },
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(stringResource(Res.string.routines_edit))
                }
                if (!template.isArchived) {
                    Button(
                        onClick = { viewModel.onActivateRequested(template) },
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Text(stringResource(Res.string.routines_activate))
                    }
                }
                Box {
                    TextButton(onClick = { showActions = true }) {
                        Text(stringResource(Res.string.routines_more_actions))
                    }
                    DropdownMenu(
                        expanded = showActions,
                        onDismissRequest = { showActions = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.routines_duplicate)) },
                            onClick = {
                                showActions = false
                                viewModel.onDuplicate(template)
                            }
                        )
                        if (canExport) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            Res.string.routines_prescription_export_action
                                        )
                                    )
                                },
                                onClick = {
                                    showActions = false
                                    onExportRequested(template)
                                },
                                modifier = Modifier.testTag(
                                    PrescriptionShareTestTags.EXPORT_ROUTINE
                                )
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(archiveLabel)) },
                            onClick = {
                                showActions = false
                                viewModel.onToggleArchive(template)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.routines_delete)) },
                            onClick = {
                                showActions = false
                                confirmDelete = true
                            }
                        )
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(Res.string.routines_delete_title)) },
            text = { Text(stringResource(Res.string.routines_delete_message, template.name)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDelete = false
                        viewModel.onDelete(template)
                    }
                ) {
                    Text(stringResource(Res.string.routines_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) {
                    Text(stringResource(Res.string.routines_cancel))
                }
            }
        )
    }
}

@Composable
private fun RoutineEditor(
    editor: RoutineEditorState,
    message: RoutinesFailure?,
    excludedExerciseIds: Set<String>,
    viewModel: RoutinesViewModel
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = routinesContentMaxWidth)
                .fillMaxWidth()
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(
                    if (editor.id == 0L) {
                        Res.string.routines_editor_new_title
                    } else {
                        Res.string.routines_editor_edit_title
                    }
                ),
                style = MaterialTheme.typography.headlineSmall
            )
            message?.let {
                MessageBanner(message = it.text(), onDismiss = viewModel::onMessageShown)
            }
            OutlinedTextField(
                value = editor.name,
                onValueChange = viewModel::onEditorNameChanged,
                label = { Text(stringResource(Res.string.routines_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            editor.workouts.forEachIndexed { index, workout ->
                WorkoutCard(
                    index = index,
                    workout = workout,
                    weightUnit = editor.unit,
                    distanceUnit = editor.distanceUnit,
                    excludedExerciseIds = excludedExerciseIds,
                    viewModel = viewModel
                )
            }
            OutlinedButton(
                onClick = viewModel::onAddWorkout,
                shape = MaterialTheme.shapes.medium
            ) {
                Text(stringResource(Res.string.routines_add_workout))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = viewModel::onSaveEditor,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(stringResource(Res.string.routines_save))
                }
                OutlinedButton(
                    onClick = viewModel::onEditorDismissed,
                    shape = MaterialTheme.shapes.medium
                ) {
                    Text(stringResource(Res.string.routines_cancel))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkoutCard(
    index: Int,
    workout: EditorWorkout,
    weightUnit: WeightUnit,
    distanceUnit: DistanceUnit,
    excludedExerciseIds: Set<String>,
    viewModel: RoutinesViewModel
) {
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = workout.name,
                onValueChange = { viewModel.onWorkoutNameChanged(index, it) },
                label = { Text(stringResource(Res.string.routines_workout_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(stringResource(Res.string.routines_focus_label))
                FocusSelector(
                    focus = workout.focus,
                    onSelected = { viewModel.onWorkoutFocusChanged(index, it) }
                )
            }
            workout.entries.forEachIndexed { entryIndex, entry ->
                val next = workout.entries.getOrNull(entryIndex + 1)
                EntryRow(
                    workoutIndex = index,
                    entryIndex = entryIndex,
                    entry = entry,
                    weightUnit = weightUnit,
                    distanceUnit = distanceUnit,
                    isExcluded = entry.exerciseId in excludedExerciseIds,
                    canPairWithNext = entry.superset == null &&
                        next != null &&
                        next.superset == null,
                    canMoveUp = workout.canMoveEntry(entryIndex, -1),
                    canMoveDown = workout.canMoveEntry(entryIndex, 1),
                    viewModel = viewModel
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = { viewModel.onAddExercise(index) }) {
                    Text(stringResource(Res.string.routines_add_exercise))
                }
                TextButton(onClick = { viewModel.onMoveWorkout(index, -1) }) {
                    Text(stringResource(Res.string.routines_move_up))
                }
                TextButton(onClick = { viewModel.onMoveWorkout(index, 1) }) {
                    Text(stringResource(Res.string.routines_move_down))
                }
                TextButton(onClick = { viewModel.onRemoveWorkout(index) }) {
                    Text(stringResource(Res.string.routines_remove))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EntryRow(
    workoutIndex: Int,
    entryIndex: Int,
    entry: EditorEntry,
    weightUnit: WeightUnit,
    distanceUnit: DistanceUnit,
    isExcluded: Boolean,
    /** The slot is unpaired and the slot after it exists and is unpaired too, so it can be paired. */
    canPairWithNext: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    viewModel: RoutinesViewModel
) {
    var showAdvanced by rememberSaveable(entry.id) { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val shownName = exerciseDisplayName(entry.exerciseId, entry.name)
            Text(
                text = if (isExcluded) {
                    stringResource(Res.string.routines_entry_excluded, shownName)
                } else {
                    shownName
                },
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = { viewModel.onReplaceExercise(workoutIndex, entryIndex) }) {
                Text(stringResource(Res.string.routines_edit))
            }
            TextButton(onClick = { viewModel.onRemoveEntry(workoutIndex, entryIndex) }) {
                Text(stringResource(Res.string.routines_remove))
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            FilterChip(
                selected = entry.metric == EntryMetric.REPETITIONS,
                onClick = {
                    viewModel.onEntryMetricChanged(
                        workoutIndex,
                        entryIndex,
                        EntryMetric.REPETITIONS
                    )
                },
                label = { Text(stringResource(Res.string.routines_reps_label)) }
            )
            FilterChip(
                selected = entry.metric == EntryMetric.DURATION,
                onClick = {
                    viewModel.onEntryMetricChanged(workoutIndex, entryIndex, EntryMetric.DURATION)
                },
                label = { Text(stringResource(Res.string.routines_seconds_label)) }
            )
            FilterChip(
                selected = entry.metric == EntryMetric.DISTANCE,
                onClick = {
                    viewModel.onEntryMetricChanged(workoutIndex, entryIndex, EntryMetric.DISTANCE)
                },
                label = { Text(stringResource(Res.string.routines_distance_label)) }
            )
            FilterChip(
                selected = entry.metric == EntryMetric.FORCE,
                onClick = {
                    viewModel.onEntryMetricChanged(workoutIndex, entryIndex, EntryMetric.FORCE)
                },
                label = { Text(stringResource(Res.string.routines_force_label)) }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = entry.sets,
                onValueChange = { viewModel.onEntrySetsChanged(workoutIndex, entryIndex, it) },
                label = { Text(stringResource(Res.string.routines_sets_label)) },
                singleLine = true,
                modifier = Modifier.width(88.dp)
            )
            // Only the selected measurement is shown, so a slot can never carry two at once.
            when (entry.metric) {
                EntryMetric.DURATION -> OutlinedTextField(
                    value = entry.durationSeconds,
                    onValueChange = {
                        viewModel.onEntryDurationChanged(workoutIndex, entryIndex, it)
                    },
                    label = { Text(stringResource(Res.string.routines_seconds_label)) },
                    singleLine = true,
                    modifier = Modifier.width(88.dp)
                )
                EntryMetric.DISTANCE -> OutlinedTextField(
                    value = entry.distance,
                    onValueChange = {
                        viewModel.onEntryDistanceChanged(workoutIndex, entryIndex, it)
                    },
                    label = {
                        Text(
                            stringResource(
                                Res.string.routines_distance_input_label,
                                distanceUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.width(88.dp)
                )
                EntryMetric.REPETITIONS -> OutlinedTextField(
                    value = entry.reps,
                    onValueChange = { viewModel.onEntryRepsChanged(workoutIndex, entryIndex, it) },
                    label = { Text(stringResource(Res.string.routines_reps_label)) },
                    singleLine = true,
                    modifier = Modifier.width(88.dp)
                )
                EntryMetric.FORCE -> OutlinedTextField(
                    value = entry.forceNewtons,
                    onValueChange = {
                        viewModel.onEntryForceChanged(workoutIndex, entryIndex, it)
                    },
                    label = { Text(stringResource(Res.string.routines_force_label)) },
                    suffix = { Text(stringResource(Res.string.routines_force_unit)) },
                    singleLine = true,
                    modifier = Modifier.width(120.dp)
                )
            }
            // A force slot is load-free, so no load field is offered for it.
            if (entry.metric != EntryMetric.FORCE) {
                OutlinedTextField(
                    value = entry.weight,
                    onValueChange = {
                        viewModel.onEntryWeightChanged(workoutIndex, entryIndex, it)
                    },
                    label = {
                        Text(stringResource(Res.string.routines_weight_label, weightUnit.label))
                    },
                    placeholder = { Text(stringResource(Res.string.routines_weight_optional)) },
                    singleLine = true,
                    modifier = Modifier.width(120.dp)
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            TextButton(
                onClick = { viewModel.onMoveEntry(workoutIndex, entryIndex, -1) },
                enabled = canMoveUp
            ) {
                Text(stringResource(Res.string.routines_move_up))
            }
            TextButton(
                onClick = { viewModel.onMoveEntry(workoutIndex, entryIndex, 1) },
                enabled = canMoveDown
            ) {
                Text(stringResource(Res.string.routines_move_down))
            }
            TextButton(onClick = { showAdvanced = !showAdvanced }) {
                Text(
                    stringResource(
                        if (showAdvanced) {
                            Res.string.routines_advanced_hide
                        } else {
                            Res.string.routines_advanced_show
                        }
                    )
                )
            }
        }
        if (showAdvanced) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Progression applies to counted slots; a timed slot works to seconds, not reps.
                if (entry.metric == EntryMetric.REPETITIONS) {
                    TextButton(
                        onClick = { viewModel.onEditProgressionPolicy(workoutIndex, entryIndex) }
                    ) {
                        Text(
                            text = stringResource(Res.string.routines_progression_action),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                    // Ordered per-set targets need a numeric load; bodyweight and added-load slots
                    // have no per-set numeric target to prescribe.
                    if (entry.loadKind == LoadKind.EXTERNAL) {
                        TextButton(
                            onClick = { viewModel.onEditSetTargets(workoutIndex, entryIndex) }
                        ) {
                            Text(
                                text = stringResource(Res.string.routines_set_targets_action),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        // A cluster is rep-based external-load work, so only this slot can carry one.
                        TextButton(
                            onClick = { viewModel.onEditCluster(workoutIndex, entryIndex) }
                        ) {
                            Text(
                                text = stringResource(Res.string.routines_cluster_action),
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                // Pairing only groups the two slots' rest; a timed slot can be paired too.
                if (entry.superset != null) {
                    TextButton(onClick = { viewModel.onRemoveSuperset(workoutIndex, entryIndex) }) {
                        Text(
                            text = stringResource(Res.string.routines_superset_remove),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                } else if (canPairWithNext) {
                    TextButton(onClick = { viewModel.onEditSuperset(workoutIndex, entryIndex) }) {
                        Text(
                            text = stringResource(Res.string.routines_superset_action),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        entry.superset?.let { pair ->
            Text(
                text = supersetSummary(pair),
                style = MaterialTheme.typography.bodySmall
            )
        }
        entry.progressionPolicy?.let { policy ->
            Text(
                text = progressionSummary(policy, weightUnit),
                style = MaterialTheme.typography.bodySmall
            )
        }
        entry.setTargets?.let { targets ->
            Text(
                text = setTargetsSummary(targets, weightUnit),
                style = MaterialTheme.typography.bodySmall
            )
        }
        entry.cluster?.let { cluster ->
            Text(
                text = clusterSummary(cluster, weightUnit),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun progressionSummary(policy: SlotProgressionPolicy, weightUnit: WeightUnit): String {
    val equipmentId = policy.equipmentId
    val step = formatRoutineWeightForDisplay(
        weightUnit.kilogramsToDisplay(policy.incrementKg)
    )
    return if (equipmentId == null) {
        stringResource(
            Res.string.routines_progression_summary,
            policy.minReps,
            policy.maxReps,
            step,
            weightUnit.label
        )
    } else {
        stringResource(
            Res.string.routines_progression_summary_equipment,
            policy.minReps,
            policy.maxReps,
            step,
            weightUnit.label,
            equipmentId
        )
    }
}

@Composable
private fun FocusSelector(focus: SplitFocus?, onSelected: (SplitFocus?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) {
            Text(focusLabel(focus))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.focus_none)) },
                onClick = {
                    expanded = false
                    onSelected(null)
                }
            )
            SplitFocus.entries.forEach { option ->
                DropdownMenuItem(
                    text = { Text(focusLabel(option)) },
                    onClick = {
                        expanded = false
                        onSelected(option)
                    }
                )
            }
        }
    }
}

@Composable
private fun ExercisePickerDialog(
    exercises: List<RoutineExerciseOption>,
    query: String,
    onQueryChanged: (String) -> Unit,
    onSelected: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val names = LocalExerciseNames.current
    val matches = exercises
        .filter { query.isBlank() || names.matches(it.id, it.name, query) }
        .sortedBy { names.sortKey(it.id, it.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.routines_picker_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChanged,
                    label = { Text(stringResource(Res.string.routines_search_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (matches.isEmpty()) {
                    Text(stringResource(Res.string.routines_picker_empty))
                } else {
                    matches.forEach { exercise ->
                        TextButton(onClick = { onSelected(exercise.id, exercise.name) }) {
                            val shownName = names.display(exercise.id, exercise.name)
                            Text(
                                if (exercise.isExcluded) {
                                    stringResource(
                                        Res.string.routines_picker_excluded,
                                        shownName
                                    )
                                } else {
                                    shownName
                                }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.routines_cancel))
            }
        }
    )
}

@Composable
private fun ProgressionPolicyDialog(
    state: ProgressionPolicyEditorState,
    hasExistingPolicy: Boolean,
    onMinRepsChanged: (String) -> Unit,
    onMaxRepsChanged: (String) -> Unit,
    onIncrementChanged: (String) -> Unit,
    onEquipmentIdChanged: (String) -> Unit,
    onSave: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.routines_progression_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.minReps,
                    onValueChange = onMinRepsChanged,
                    label = {
                        Text(stringResource(Res.string.routines_progression_min_reps_label))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.maxReps,
                    onValueChange = onMaxRepsChanged,
                    label = {
                        Text(stringResource(Res.string.routines_progression_max_reps_label))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.incrementKg,
                    onValueChange = onIncrementChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.routines_progression_increment_label,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.equipmentId,
                    onValueChange = onEquipmentIdChanged,
                    label = {
                        Text(stringResource(Res.string.routines_progression_equipment_label))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                state.error?.let { error ->
                    Text(
                        text = progressionPolicyErrorText(error, state.weightUnit.label),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onSave) {
                Text(stringResource(Res.string.routines_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasExistingPolicy) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(Res.string.routines_progression_clear))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.routines_cancel))
                }
            }
        }
    )
}

@Composable
private fun progressionPolicyErrorText(error: ProgressionPolicyError, unitLabel: String): String =
    when (error) {
        ProgressionPolicyError.REPS_RANGE -> stringResource(
            Res.string.routines_progression_error_reps_range,
            SlotProgressionPolicy.MIN_REPS,
            SlotProgressionPolicy.MAX_REPS
        )
        ProgressionPolicyError.INCREMENT ->
            stringResource(Res.string.routines_progression_error_increment, unitLabel)
        ProgressionPolicyError.EQUIPMENT_ID -> stringResource(
            Res.string.routines_progression_error_equipment,
            SlotProgressionPolicy.MAX_ID_LENGTH
        )
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetTargetsDialog(
    state: SetTargetsEditorState,
    hasExistingTargets: Boolean,
    onShapeChanged: (SetPrescriptionShape) -> Unit,
    onSetsChanged: (String) -> Unit,
    onStartRepsChanged: (String) -> Unit,
    onEndRepsChanged: (String) -> Unit,
    onStartLoadChanged: (String) -> Unit,
    onEndLoadChanged: (String) -> Unit,
    onRoundToChanged: (String) -> Unit,
    onRirChanged: (String) -> Unit,
    onApply: () -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.routines_set_targets_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(Res.string.routines_set_targets_shape_label),
                    style = MaterialTheme.typography.labelLarge
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    SetPrescriptionShape.entries.forEach { shape ->
                        FilterChip(
                            selected = state.shape == shape,
                            onClick = { onShapeChanged(shape) },
                            label = { Text(setTargetsShapeLabel(shape)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = state.sets,
                    onValueChange = onSetsChanged,
                    label = { Text(stringResource(Res.string.routines_set_targets_sets_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.startReps,
                    onValueChange = onStartRepsChanged,
                    label = {
                        Text(stringResource(Res.string.routines_set_targets_start_reps_label))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.endReps,
                    onValueChange = onEndRepsChanged,
                    label = {
                        Text(stringResource(Res.string.routines_set_targets_end_reps_label))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.startLoadKg,
                    onValueChange = onStartLoadChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.routines_set_targets_start_load_label,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.endLoadKg,
                    onValueChange = onEndLoadChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.routines_set_targets_end_load_label,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.roundToKg,
                    onValueChange = onRoundToChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.routines_set_targets_round_label,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.targetRir,
                    onValueChange = onRirChanged,
                    label = { Text(stringResource(Res.string.routines_set_targets_rir_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                state.error?.let { error ->
                    Text(
                        text = setTargetsErrorText(error, state.weightUnit.label),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Text(
                    text = stringResource(Res.string.routines_set_targets_preview_title),
                    style = MaterialTheme.typography.labelLarge
                )
                // The live inputs win; otherwise the stored targets stay visible so a slot's
                // prescription is never hidden just because its recipe fields are not filled in.
                (state.preview ?: state.storedTargets)?.let { preview ->
                    preview.targets.forEachIndexed { index, target ->
                        Text(
                            text = setTargetsPreviewLine(index, target, state.weightUnit),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onApply) {
                Text(stringResource(Res.string.routines_set_targets_apply))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasExistingTargets) {
                    TextButton(onClick = onClear) {
                        Text(stringResource(Res.string.routines_progression_clear))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.routines_cancel))
                }
            }
        }
    )
}

@Composable
private fun setTargetsShapeLabel(shape: SetPrescriptionShape): String = when (shape) {
    SetPrescriptionShape.STRAIGHT -> stringResource(Res.string.routines_set_targets_shape_straight)
    SetPrescriptionShape.ASCENDING_LOAD ->
        stringResource(Res.string.routines_set_targets_shape_ascending_load)
    SetPrescriptionShape.DESCENDING_LOAD ->
        stringResource(Res.string.routines_set_targets_shape_descending_load)
    SetPrescriptionShape.PYRAMID -> stringResource(Res.string.routines_set_targets_shape_pyramid)
}

@Composable
private fun setTargetsPreviewLine(index: Int, target: SetTarget, weightUnit: WeightUnit): String {
    val load = target.weightKg?.let {
        stringResource(
            Res.string.routines_set_targets_load_single,
            formatRoutineWeightForDisplay(
                weightUnit.kilogramsToDisplay(it)
            ),
            weightUnit.label
        )
    } ?: stringResource(Res.string.routines_set_targets_preview_no_load)
    return stringResource(
        Res.string.routines_set_targets_preview_set,
        index + 1,
        target.reps ?: 0,
        load
    )
}

@Composable
private fun setTargetsErrorText(error: SetTargetsError, unitLabel: String): String = when (error) {
    SetTargetsError.SETS_RANGE -> stringResource(
        Res.string.routines_set_targets_error_sets,
        PrescriptionBounds.MIN_SETS,
        PrescriptionBounds.MAX_SETS
    )
    SetTargetsError.REPS_RANGE -> stringResource(
        Res.string.routines_set_targets_error_reps,
        PrescriptionBounds.MIN_REPS,
        PrescriptionBounds.MAX_REPS
    )
    SetTargetsError.LOAD ->
        stringResource(Res.string.routines_set_targets_error_load, unitLabel)
    SetTargetsError.ROUNDING ->
        stringResource(Res.string.routines_set_targets_error_rounding, unitLabel)
    SetTargetsError.RIR_RANGE -> stringResource(
        Res.string.routines_set_targets_error_rir,
        SetTarget.MIN_RIR,
        SetTarget.MAX_RIR
    )
}

/** A compact one-line description of an ordered prescription, built from localized fragments. */
@Composable
private fun setTargetsSummary(targets: SlotSetTargets, weightUnit: WeightUnit): String {
    val list = targets.targets
    val first = list.first()
    val last = list.last()
    val parts = mutableListOf<String>()
    if (first.reps == last.reps) {
        parts.add(stringResource(Res.string.routines_set_targets_reps_single, first.reps ?: 0))
    } else {
        parts.add(
            stringResource(
                Res.string.routines_set_targets_reps_span,
                first.reps ?: 0,
                last.reps ?: 0
            )
        )
    }
    val firstLoad = first.weightKg
    if (firstLoad != null) {
        val lastLoad = last.weightKg
        val firstDisplay = formatRoutineWeightForDisplay(
            weightUnit.kilogramsToDisplay(firstLoad)
        )
        parts.add(
            if (lastLoad != null && lastLoad != firstLoad) {
                stringResource(
                    Res.string.routines_set_targets_load_span,
                    firstDisplay,
                    formatRoutineWeightForDisplay(weightUnit.kilogramsToDisplay(lastLoad)),
                    weightUnit.label
                )
            } else {
                stringResource(
                    Res.string.routines_set_targets_load_single,
                    firstDisplay,
                    weightUnit.label
                )
            }
        )
    }
    val rir = list.mapNotNull { it.targetRir }.distinct().singleOrNull()
    if (rir != null) {
        parts.add(stringResource(Res.string.routines_set_targets_rir, rir))
    }
    return stringResource(
        Res.string.routines_set_targets_summary,
        targets.sets,
        parts.joinToString(" · ")
    )
}

/** A compact one-line description of a pair's two rest values. */
@Composable
private fun supersetSummary(pair: Superset): String = stringResource(
    Res.string.routines_superset_summary,
    pair.transitionSeconds,
    pair.pairRestSeconds
)

/** A compact one-line description of a cluster: kind, segment count and the load sequence. */
@Composable
private fun clusterSummary(cluster: ClusterPrescription, weightUnit: WeightUnit): String =
    stringResource(
        Res.string.routines_cluster_summary,
        clusterSummaryKindLabel(cluster.kind),
        clusterSummarySegmentCount(cluster),
        stringResource(
            Res.string.routines_cluster_summary_load,
            clusterSummaryLoads(cluster, weightUnit),
            weightUnit.label
        )
    )

@Composable
private fun SupersetDialog(
    state: SupersetEditorState,
    onTransitionChanged: (String) -> Unit,
    onPairRestChanged: (String) -> Unit,
    onApply: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.routines_superset_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.routines_superset_note))
                OutlinedTextField(
                    value = state.transitionSeconds,
                    onValueChange = onTransitionChanged,
                    label = {
                        Text(stringResource(Res.string.routines_superset_transition_label))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = state.pairRestSeconds,
                    onValueChange = onPairRestChanged,
                    label = {
                        Text(stringResource(Res.string.routines_superset_pair_rest_label))
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                state.error?.let { error ->
                    Text(
                        text = supersetErrorText(error),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onApply) {
                Text(stringResource(Res.string.routines_set_targets_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.routines_cancel))
            }
        }
    )
}

@Composable
private fun supersetErrorText(error: SupersetError): String = when (error) {
    SupersetError.TRANSITION_RANGE -> stringResource(
        Res.string.routines_superset_error_transition,
        Superset.MAX_REST_SECONDS
    )
    SupersetError.PAIR_REST_RANGE -> stringResource(
        Res.string.routines_superset_error_pair_rest,
        Superset.MAX_REST_SECONDS
    )
    SupersetError.SAME_EXERCISE ->
        stringResource(Res.string.routines_superset_error_same_exercise)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActivationDialog(
    activation: ActivationUiState,
    onModeChanged: (ScheduleMode) -> Unit,
    onWeekdayToggled: (DayOfWeek) -> Unit,
    onStartTodayChanged: (Boolean) -> Unit,
    onStartDateChosen: (Long) -> Unit,
    onReplaceActiveChanged: (Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    var showStartDatePicker by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.routines_activation_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(activation.templateName, style = MaterialTheme.typography.bodyLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = activation.mode == ScheduleMode.WEEKDAY,
                        onClick = { onModeChanged(ScheduleMode.WEEKDAY) },
                        label = {
                            Text(stringResource(Res.string.routines_activation_mode_weekday))
                        }
                    )
                    FilterChip(
                        selected = activation.mode == ScheduleMode.SEQUENCE,
                        onClick = { onModeChanged(ScheduleMode.SEQUENCE) },
                        label = {
                            Text(stringResource(Res.string.routines_activation_mode_sequence))
                        }
                    )
                }
                if (activation.mode == ScheduleMode.WEEKDAY) {
                    Text(stringResource(Res.string.routines_activation_weekdays_label))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            FilterChip(
                                selected = day in activation.weekdays,
                                onClick = { onWeekdayToggled(day) },
                                label = { Text(weekdayLabel(day)) }
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(stringResource(Res.string.routines_activation_start_today))
                        Switch(
                            checked = activation.startToday,
                            onCheckedChange = onStartTodayChanged
                        )
                        TextButton(onClick = { showStartDatePicker = true }) {
                            Text(stringResource(Res.string.routines_activation_choose_date))
                        }
                    }
                    Text(
                        stringResource(
                            Res.string.routines_occurrence_scheduled,
                            epochDayLabel(activation.startEpochDay)
                        ),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        stringResource(Res.string.routines_activation_preview),
                        style = MaterialTheme.typography.labelMedium
                    )
                    activation.preview.forEach { day ->
                        Text(
                            text =
                            day?.let(::epochDayLabel)
                                ?: stringResource(Res.string.routines_occurrence_unscheduled),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                if (activation.hasActiveBlock) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = stringResource(Res.string.routines_activation_replace),
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = activation.replaceActive,
                            onCheckedChange = onReplaceActiveChanged
                        )
                    }
                }
                activation.error?.let { error ->
                    Text(
                        text = error.text(),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(Res.string.routines_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.routines_cancel))
            }
        }
    )
    if (showStartDatePicker) {
        DatePickerSheet(
            title = stringResource(Res.string.routines_activation_choose_date),
            initialEpochDay = activation.startEpochDay,
            onConfirm = { epochDay ->
                showStartDatePicker = false
                onStartDateChosen(epochDay)
            },
            onDismiss = { showStartDatePicker = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerSheet(
    title: String,
    initialEpochDay: Long?,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (initialEpochDay ?: 0L) * MILLIS_PER_DAY
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onConfirm(millis / MILLIS_PER_DAY)
                    }
                }
            ) {
                Text(stringResource(Res.string.routines_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.routines_cancel))
            }
        }
    ) {
        Text(title)
        DatePicker(state = state)
    }
}

@Composable
private fun focusLabel(focus: SplitFocus?): String = when (focus) {
    SplitFocus.PUSH -> stringResource(Res.string.focus_push)
    SplitFocus.PULL -> stringResource(Res.string.focus_pull)
    SplitFocus.LEGS -> stringResource(Res.string.focus_legs)
    SplitFocus.UPPER -> stringResource(Res.string.focus_upper)
    SplitFocus.LOWER -> stringResource(Res.string.focus_lower)
    SplitFocus.FULL_BODY -> stringResource(Res.string.focus_full_body)
    null -> stringResource(Res.string.focus_none)
}

@Composable
private fun weekdayLabel(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> stringResource(Res.string.weekday_monday)
    DayOfWeek.TUESDAY -> stringResource(Res.string.weekday_tuesday)
    DayOfWeek.WEDNESDAY -> stringResource(Res.string.weekday_wednesday)
    DayOfWeek.THURSDAY -> stringResource(Res.string.weekday_thursday)
    DayOfWeek.FRIDAY -> stringResource(Res.string.weekday_friday)
    DayOfWeek.SATURDAY -> stringResource(Res.string.weekday_saturday)
    DayOfWeek.SUNDAY -> stringResource(Res.string.weekday_sunday)
}

/** The routine interchange actions: per-routine export, document import, and their status. */
@Composable
private fun PrescriptionTransferSection(
    shareState: PrescriptionShareUiState,
    shareViewModel: PrescriptionShareViewModel
) {
    Column(
        modifier = Modifier.routinesTestTagsAsResourceId(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = stringResource(Res.string.routines_prescription_section),
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            text = stringResource(Res.string.routines_prescription_import_description),
            style = MaterialTheme.typography.bodySmall
        )
        if (shareState.isSupported) {
            PrescriptionExportSection(
                export = shareState.export,
                busy = shareState.importInProgress,
                onExportWeightsChanged = shareViewModel::onExportWeightsChanged,
                onExportConfirmed = shareViewModel::exportRoutine,
                onExportDismissed = shareViewModel::onExportDismissed,
                onImportChosen = shareViewModel::onImportChosen
            )
        } else {
            Text(
                text = stringResource(Res.string.routines_prescription_import_unsupported),
                style = MaterialTheme.typography.bodySmall
            )
        }
        when (val phase = shareState.importPhase) {
            is PrescriptionImportPhase.Imported -> {
                Text(
                    text = stringResource(
                        Res.string.routines_prescription_import_summary,
                        phase.importedRoutines,
                        phase.createdExercises
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag(PrescriptionShareTestTags.IMPORT_SUMMARY)
                )
                TextButton(onClick = shareViewModel::onImportDismissed) {
                    Text(stringResource(Res.string.routines_prescription_import_close))
                }
            }

            is PrescriptionImportPhase.Failed -> Text(
                text = phase.failure.importMessageResource(),
                style = MaterialTheme.typography.bodySmall
            )

            else -> Unit
        }
    }
}

@Composable
private fun PrescriptionImportDialog(
    review: PrescriptionImportReview,
    exercises: List<PrescriptionExerciseOption>,
    busy: Boolean,
    onChoiceChanged: (String, PrescriptionIdentityChoice?) -> Unit,
    onGapChanged: (String, Boolean) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.routines_prescription_import_title)) },
        text = {
            Column(
                modifier = Modifier
                    .routinesTestTagsAsResourceId()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(Res.string.routines_prescription_import_description),
                    style = MaterialTheme.typography.bodySmall
                )
                review.preview.identities.forEach { identity ->
                    PrescriptionIdentityRow(
                        identity = identity,
                        exercises = exercises,
                        busy = busy,
                        onChoiceChanged = onChoiceChanged,
                        onGapChanged = onGapChanged
                    )
                }
                if (review.preview.problems.isNotEmpty()) {
                    Column(
                        modifier = Modifier.testTag(PrescriptionShareTestTags.IMPORT_PROBLEMS),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = stringResource(
                                Res.string.routines_prescription_import_problems_title
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                        review.preview.problems.forEach { problem ->
                            Text(
                                text = problem.messageResource(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
                review.commitFailure?.let { failure ->
                    Text(
                        text = failure.messageResource(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                enabled = review.preview.canImport && !busy,
                modifier = Modifier.testTag(PrescriptionShareTestTags.IMPORT_CONFIRM)
            ) {
                Text(stringResource(Res.string.routines_prescription_import_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag(PrescriptionShareTestTags.IMPORT_CANCEL)
            ) {
                Text(stringResource(Res.string.routines_prescription_import_cancel))
            }
        }
    )
}

/**
 * One referenced identity with the state the user is deciding about. A choice is only offered where
 * the resolution allows it: create-or-map for a declared definition, map for a collision or unknown
 * identity. The equipment gap is a separate toggle, so it can be accepted for a definition that is
 * about to be created as well as for one that is already local.
 */
@Composable
private fun PrescriptionIdentityRow(
    identity: PrescriptionIdentityOption,
    exercises: List<PrescriptionExerciseOption>,
    busy: Boolean,
    onChoiceChanged: (String, PrescriptionIdentityChoice?) -> Unit,
    onGapChanged: (String, Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(identity.sourceName, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = identity.resolution.messageResource(),
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            text = pluralStringResource(
                Res.plurals.routines_prescription_import_used_by,
                identity.usedByRoutineCount,
                identity.usedByRoutineCount
            ),
            style = MaterialTheme.typography.bodySmall
        )
        if (identity.missingEquipment.isNotEmpty()) {
            Text(
                text = stringResource(
                    Res.string.routines_prescription_import_missing_equipment,
                    identity.missingEquipment.map {
                        equipmentDisplayName(it)
                    }.sorted().joinToString(", ")
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        when (identity.resolution) {
            is PrescriptionResolution.Create -> {
                TextButton(
                    onClick = {
                        onChoiceChanged(
                            identity.sourceExerciseId,
                            PrescriptionIdentityChoice.Create
                        )
                    },
                    enabled = !busy,
                    modifier = Modifier.testTag(PrescriptionShareTestTags.IMPORT_CREATE_CHOICE)
                ) {
                    Text(stringResource(Res.string.routines_prescription_import_choice_create))
                }
                MapTargetButton(
                    sourceExerciseId = identity.sourceExerciseId,
                    exercises = exercises,
                    busy = busy,
                    onChoiceChanged = onChoiceChanged
                )
            }

            is PrescriptionResolution.NameCollision,
            is PrescriptionResolution.IdCollision,
            PrescriptionResolution.Unknown ->
                MapTargetButton(
                    sourceExerciseId = identity.sourceExerciseId,
                    exercises = exercises,
                    busy = busy,
                    onChoiceChanged = onChoiceChanged
                )

            // An identity the catalog already holds needs no decision of its own.
            is PrescriptionResolution.Existing -> Unit
        }
        if (identity.missingEquipment.isNotEmpty()) {
            FilterChip(
                selected = identity.acceptedEquipmentGap,
                onClick = {
                    onGapChanged(identity.sourceExerciseId, !identity.acceptedEquipmentGap)
                },
                enabled = !busy,
                label = {
                    Text(
                        stringResource(
                            Res.string.routines_prescription_import_choice_accept_equipment
                        )
                    )
                },
                modifier = Modifier.testTag(PrescriptionShareTestTags.IMPORT_ACCEPT_EQUIPMENT)
            )
        }
    }
}

/** Offers the catalog as mapping targets for one unresolved identity. */
@Composable
private fun MapTargetButton(
    sourceExerciseId: String,
    exercises: List<PrescriptionExerciseOption>,
    busy: Boolean,
    onChoiceChanged: (String, PrescriptionIdentityChoice?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(
            onClick = { expanded = true },
            enabled = !busy,
            modifier = Modifier.testTag(PrescriptionShareTestTags.IMPORT_MAP_CHOICE)
        ) {
            Text(stringResource(Res.string.routines_prescription_import_choice_map))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            val names = LocalExerciseNames.current
            exercises.sortedBy { names.sortKey(it.id, it.name) }.forEach { exercise ->
                DropdownMenuItem(
                    text = { Text(names.display(exercise.id, exercise.name)) },
                    onClick = {
                        expanded = false
                        onChoiceChanged(
                            sourceExerciseId,
                            PrescriptionIdentityChoice.MapTo(exercise.id)
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun PrescriptionResolution.messageResource(): String = when (this) {
    is PrescriptionResolution.Existing ->
        stringResource(Res.string.routines_prescription_import_resolution_existing)

    is PrescriptionResolution.Create ->
        stringResource(Res.string.routines_prescription_import_resolution_create)

    is PrescriptionResolution.NameCollision ->
        stringResource(
            Res.string.routines_prescription_import_resolution_collision,
            local.name
        )

    is PrescriptionResolution.IdCollision ->
        stringResource(
            Res.string.routines_prescription_import_resolution_id_conflict,
            local.name
        )

    PrescriptionResolution.Unknown ->
        stringResource(Res.string.routines_prescription_import_resolution_unknown)
}

@Composable
private fun PrescriptionImportProblem.messageResource(): String = when (issue) {
    PrescriptionImportIssue.NO_ROUTINES ->
        stringResource(Res.string.routines_prescription_import_problem_no_routines)

    PrescriptionImportIssue.UNDECIDED_IDENTITY ->
        stringResource(Res.string.routines_prescription_import_problem_undecided)

    PrescriptionImportIssue.NAME_COLLISION ->
        stringResource(Res.string.routines_prescription_import_problem_name_collision)

    PrescriptionImportIssue.IDENTITY_CONFLICT ->
        stringResource(Res.string.routines_prescription_import_problem_identity_conflict)

    PrescriptionImportIssue.UNKNOWN_IDENTITY ->
        stringResource(Res.string.routines_prescription_import_problem_unknown)

    PrescriptionImportIssue.EQUIPMENT_GAP ->
        stringResource(Res.string.routines_prescription_import_problem_equipment)

    PrescriptionImportIssue.INVALID_CHOICE ->
        stringResource(Res.string.routines_prescription_import_problem_invalid_choice)

    PrescriptionImportIssue.INVALID_ROUTINE ->
        stringResource(Res.string.routines_prescription_import_problem_invalid_routine)

    PrescriptionImportIssue.RECONCILED_CLUSTER_LOAD ->
        stringResource(
            Res.string.routines_prescription_import_problem_reconciled_cluster,
            routineName.orEmpty(),
            workoutName.orEmpty(),
            exerciseName.orEmpty(),
            slotNumber ?: 0
        )

    PrescriptionImportIssue.RECONCILED_ORDERED_TARGETS_LOAD ->
        stringResource(
            Res.string.routines_prescription_import_problem_reconciled_ordered,
            routineName.orEmpty(),
            workoutName.orEmpty(),
            exerciseName.orEmpty(),
            slotNumber ?: 0
        )
}

@Composable
private fun PrescriptionImportCommitFailure.messageResource(): String = when (this) {
    PrescriptionImportCommitFailure.NOTHING_TO_IMPORT ->
        stringResource(Res.string.routines_prescription_commit_nothing)

    PrescriptionImportCommitFailure.IDENTITY_ALREADY_EXISTS ->
        stringResource(Res.string.routines_prescription_commit_exists)

    PrescriptionImportCommitFailure.PREVIEW_NOT_IMPORTABLE ->
        stringResource(Res.string.routines_prescription_commit_not_importable)
}

@Composable
private fun PrescriptionFailure?.importMessageResource(): String = when (this) {
    PrescriptionFailure.UNSUPPORTED_VERSION ->
        stringResource(Res.string.routines_prescription_error_unsupported_version)

    PrescriptionFailure.MALFORMED ->
        stringResource(Res.string.routines_prescription_error_malformed)

    PrescriptionFailure.TOO_LARGE ->
        stringResource(Res.string.routines_prescription_error_too_large)

    PrescriptionFailure.OVER_LIMIT ->
        stringResource(Res.string.routines_prescription_error_over_limit)

    PrescriptionFailure.INVALID_VALUE ->
        stringResource(Res.string.routines_prescription_error_invalid_value)

    PrescriptionFailure.DUPLICATE_ID ->
        stringResource(Res.string.routines_prescription_error_duplicate_id)

    null -> stringResource(Res.string.routines_prescription_error_read)
}
