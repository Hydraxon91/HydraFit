package com.hydrafit.app.feature.logger

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.compose.navigation
import com.hydrafit.app.core.domain.engine.ExerciseTargetExplanation
import com.hydrafit.app.core.domain.engine.LoadUnavailableReason
import com.hydrafit.app.core.domain.engine.SlotSetTargets
import com.hydrafit.app.core.domain.engine.SplitFocus
import com.hydrafit.app.core.domain.equipment.EquipmentStation
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.routine.ClusterKind
import com.hydrafit.app.core.domain.time.isoLocalDateTime
import com.hydrafit.app.core.domain.unit.DistanceUnit
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.domain.unit.formatDistance
import com.hydrafit.app.core.domain.workout.DeviceAttribution
import com.hydrafit.app.core.domain.workout.GuidedExerciseProgress
import com.hydrafit.app.core.domain.workout.GuidedWorkoutProgress
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.domain.workout.NOTE_MAX_LENGTH
import com.hydrafit.app.core.domain.workout.WarmupAction
import com.hydrafit.app.core.exercisecontent.exerciseDisplayName
import com.hydrafit.app.core.navigation.AppTab
import com.hydrafit.app.core.navigation.FeatureDestination
import com.hydrafit.app.core.navigation.LocalAppTabNavigator
import com.hydrafit.app.core.navigation.LocalCardioNavigator
import com.hydrafit.app.core.navigation.LocalProgressNavigator
import hydrafit.feature.logger.generated.resources.Res
import hydrafit.feature.logger.generated.resources.focus_full_body
import hydrafit.feature.logger.generated.resources.focus_legs
import hydrafit.feature.logger.generated.resources.focus_lower
import hydrafit.feature.logger.generated.resources.focus_pull
import hydrafit.feature.logger.generated.resources.focus_push
import hydrafit.feature.logger.generated.resources.focus_upper
import hydrafit.feature.logger.generated.resources.logger_active_progress
import hydrafit.feature.logger.generated.resources.logger_active_workout
import hydrafit.feature.logger.generated.resources.logger_add_weight
import hydrafit.feature.logger.generated.resources.logger_backdated_at
import hydrafit.feature.logger.generated.resources.logger_cancel
import hydrafit.feature.logger.generated.resources.logger_cardio_open
import hydrafit.feature.logger.generated.resources.logger_cluster_draft_error_invalid_cluster
import hydrafit.feature.logger.generated.resources.logger_cluster_draft_error_missing_segment
import hydrafit.feature.logger.generated.resources.logger_cluster_draft_error_non_positive_segment
import hydrafit.feature.logger.generated.resources.logger_cluster_kind_drop_set
import hydrafit.feature.logger.generated.resources.logger_cluster_kind_rest_pause
import hydrafit.feature.logger.generated.resources.logger_cluster_log_failed
import hydrafit.feature.logger.generated.resources.logger_cluster_log_note
import hydrafit.feature.logger.generated.resources.logger_cluster_log_open
import hydrafit.feature.logger.generated.resources.logger_cluster_log_pause
import hydrafit.feature.logger.generated.resources.logger_cluster_log_position
import hydrafit.feature.logger.generated.resources.logger_cluster_log_save
import hydrafit.feature.logger.generated.resources.logger_cluster_segment_count
import hydrafit.feature.logger.generated.resources.logger_confirm
import hydrafit.feature.logger.generated.resources.logger_confirm_all
import hydrafit.feature.logger.generated.resources.logger_delete_set
import hydrafit.feature.logger.generated.resources.logger_delete_set_confirm
import hydrafit.feature.logger.generated.resources.logger_delete_set_message
import hydrafit.feature.logger.generated.resources.logger_delete_set_title
import hydrafit.feature.logger.generated.resources.logger_device_attributed
import hydrafit.feature.logger.generated.resources.logger_device_attributed_rated
import hydrafit.feature.logger.generated.resources.logger_device_name_label
import hydrafit.feature.logger.generated.resources.logger_device_rating_label
import hydrafit.feature.logger.generated.resources.logger_dismiss
import hydrafit.feature.logger.generated.resources.logger_distance_input_label
import hydrafit.feature.logger.generated.resources.logger_distance_label
import hydrafit.feature.logger.generated.resources.logger_draft_cluster_segment_reps
import hydrafit.feature.logger.generated.resources.logger_draft_cluster_segment_weight
import hydrafit.feature.logger.generated.resources.logger_draft_cluster_segments_title
import hydrafit.feature.logger.generated.resources.logger_draft_distance_line
import hydrafit.feature.logger.generated.resources.logger_draft_edit
import hydrafit.feature.logger.generated.resources.logger_draft_edit_apply
import hydrafit.feature.logger.generated.resources.logger_draft_edit_title
import hydrafit.feature.logger.generated.resources.logger_draft_force_line
import hydrafit.feature.logger.generated.resources.logger_draft_load_enter
import hydrafit.feature.logger.generated.resources.logger_draft_load_prompt_body
import hydrafit.feature.logger.generated.resources.logger_draft_load_prompt_title
import hydrafit.feature.logger.generated.resources.logger_draft_load_use_last
import hydrafit.feature.logger.generated.resources.logger_draft_load_without
import hydrafit.feature.logger.generated.resources.logger_draft_more_options
import hydrafit.feature.logger.generated.resources.logger_draft_prescribed_effort
import hydrafit.feature.logger.generated.resources.logger_draft_prescribed_effort_varies
import hydrafit.feature.logger.generated.resources.logger_draft_reset
import hydrafit.feature.logger.generated.resources.logger_draft_set_target
import hydrafit.feature.logger.generated.resources.logger_draft_set_target_rir
import hydrafit.feature.logger.generated.resources.logger_draft_set_targets_summary
import hydrafit.feature.logger.generated.resources.logger_draft_timed_line
import hydrafit.feature.logger.generated.resources.logger_draft_write_none
import hydrafit.feature.logger.generated.resources.logger_draft_write_partial
import hydrafit.feature.logger.generated.resources.logger_edit_set
import hydrafit.feature.logger.generated.resources.logger_end_session
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_accepted
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_bounded_by_progression
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_capped_by_equipment
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_ceiling_not_binding
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_deload_scale
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_deload_scaled
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_equipment_ceiling
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_not_accepted
import hydrafit.feature.logger.generated.resources.logger_explanation_ai_proposed
import hydrafit.feature.logger.generated.resources.logger_explanation_baseline_effective
import hydrafit.feature.logger.generated.resources.logger_explanation_baseline_manual_floor
import hydrafit.feature.logger.generated.resources.logger_explanation_baseline_qualifying_sets
import hydrafit.feature.logger.generated.resources.logger_explanation_baseline_recent_estimate
import hydrafit.feature.logger.generated.resources.logger_explanation_conversion_before_ceiling
import hydrafit.feature.logger.generated.resources.logger_explanation_conversion_ceiling
import hydrafit.feature.logger.generated.resources.logger_explanation_conversion_ceiling_binds
import hydrafit.feature.logger.generated.resources.logger_explanation_conversion_deload_scale
import hydrafit.feature.logger.generated.resources.logger_explanation_conversion_intensity
import hydrafit.feature.logger.generated.resources.logger_explanation_conversion_reps
import hydrafit.feature.logger.generated.resources.logger_explanation_conversion_rounded_to
import hydrafit.feature.logger.generated.resources.logger_explanation_details
import hydrafit.feature.logger.generated.resources.logger_explanation_hide_details
import hydrafit.feature.logger.generated.resources.logger_explanation_kilograms
import hydrafit.feature.logger.generated.resources.logger_explanation_line
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_applied
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_delta
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_failure_streak_size
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_held_after_misses
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_none_no_prescription
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_none_no_streak
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_paused_deload
import hydrafit.feature.logger.generated.resources.logger_explanation_progression_success_streak_size
import hydrafit.feature.logger.generated.resources.logger_explanation_sets_base
import hydrafit.feature.logger.generated.resources.logger_explanation_sets_deload_scale
import hydrafit.feature.logger.generated.resources.logger_explanation_sets_final
import hydrafit.feature.logger.generated.resources.logger_explanation_sets_reduced_for_fatigue
import hydrafit.feature.logger.generated.resources.logger_explanation_summary_ai
import hydrafit.feature.logger.generated.resources.logger_explanation_summary_calculated
import hydrafit.feature.logger.generated.resources.logger_explanation_summary_sets_only
import hydrafit.feature.logger.generated.resources.logger_explanation_unavailable_ai_not_shared
import hydrafit.feature.logger.generated.resources.logger_explanation_unavailable_ai_omitted
import hydrafit.feature.logger.generated.resources.logger_explanation_unavailable_ai_rejected
import hydrafit.feature.logger.generated.resources.logger_explanation_unavailable_insufficient_evidence
import hydrafit.feature.logger.generated.resources.logger_explanation_unavailable_not_load_tracked
import hydrafit.feature.logger.generated.resources.logger_finish
import hydrafit.feature.logger.generated.resources.logger_finish_partial
import hydrafit.feature.logger.generated.resources.logger_force_input_label
import hydrafit.feature.logger.generated.resources.logger_force_label
import hydrafit.feature.logger.generated.resources.logger_force_value
import hydrafit.feature.logger.generated.resources.logger_future_time_error
import hydrafit.feature.logger.generated.resources.logger_guided_actions
import hydrafit.feature.logger.generated.resources.logger_guided_actions_for
import hydrafit.feature.logger.generated.resources.logger_guided_all_done
import hydrafit.feature.logger.generated.resources.logger_guided_collapse_sets
import hydrafit.feature.logger.generated.resources.logger_guided_edit_failed
import hydrafit.feature.logger.generated.resources.logger_guided_edit_remaining_note
import hydrafit.feature.logger.generated.resources.logger_guided_expand_sets
import hydrafit.feature.logger.generated.resources.logger_guided_log_completed_now
import hydrafit.feature.logger.generated.resources.logger_guided_set_failed
import hydrafit.feature.logger.generated.resources.logger_guided_set_started
import hydrafit.feature.logger.generated.resources.logger_guided_start_set
import hydrafit.feature.logger.generated.resources.logger_guided_target
import hydrafit.feature.logger.generated.resources.logger_guided_target_distance
import hydrafit.feature.logger.generated.resources.logger_guided_target_force
import hydrafit.feature.logger.generated.resources.logger_guided_target_range
import hydrafit.feature.logger.generated.resources.logger_guided_target_timed
import hydrafit.feature.logger.generated.resources.logger_guided_title
import hydrafit.feature.logger.generated.resources.logger_history_open
import hydrafit.feature.logger.generated.resources.logger_history_set_distance_line
import hydrafit.feature.logger.generated.resources.logger_history_set_duration_line
import hydrafit.feature.logger.generated.resources.logger_history_set_force_line
import hydrafit.feature.logger.generated.resources.logger_history_set_line
import hydrafit.feature.logger.generated.resources.logger_instructions
import hydrafit.feature.logger.generated.resources.logger_last_session_hide
import hydrafit.feature.logger.generated.resources.logger_last_session_show
import hydrafit.feature.logger.generated.resources.logger_live_set_note
import hydrafit.feature.logger.generated.resources.logger_live_set_title
import hydrafit.feature.logger.generated.resources.logger_load_added
import hydrafit.feature.logger.generated.resources.logger_load_added_none
import hydrafit.feature.logger.generated.resources.logger_load_basis
import hydrafit.feature.logger.generated.resources.logger_load_basis_per_dumbbell
import hydrafit.feature.logger.generated.resources.logger_load_basis_per_hand
import hydrafit.feature.logger.generated.resources.logger_load_bodyweight
import hydrafit.feature.logger.generated.resources.logger_load_confirm_body
import hydrafit.feature.logger.generated.resources.logger_load_confirm_title
import hydrafit.feature.logger.generated.resources.logger_load_legacy
import hydrafit.feature.logger.generated.resources.logger_load_use_bodyweight
import hydrafit.feature.logger.generated.resources.logger_load_use_external
import hydrafit.feature.logger.generated.resources.logger_loading_calculator_action
import hydrafit.feature.logger.generated.resources.logger_loading_calculator_open
import hydrafit.feature.logger.generated.resources.logger_log_button
import hydrafit.feature.logger.generated.resources.logger_log_failed
import hydrafit.feature.logger.generated.resources.logger_log_refresh_failed
import hydrafit.feature.logger.generated.resources.logger_manual_title
import hydrafit.feature.logger.generated.resources.logger_measure_change_action
import hydrafit.feature.logger.generated.resources.logger_measure_change_explanation
import hydrafit.feature.logger.generated.resources.logger_measure_change_for
import hydrafit.feature.logger.generated.resources.logger_measure_change_invalid
import hydrafit.feature.logger.generated.resources.logger_new_session
import hydrafit.feature.logger.generated.resources.logger_no_load_history
import hydrafit.feature.logger.generated.resources.logger_no_load_inventory
import hydrafit.feature.logger.generated.resources.logger_note_clear
import hydrafit.feature.logger.generated.resources.logger_note_failed
import hydrafit.feature.logger.generated.resources.logger_note_label
import hydrafit.feature.logger.generated.resources.logger_note_load_failed
import hydrafit.feature.logger.generated.resources.logger_note_retry
import hydrafit.feature.logger.generated.resources.logger_note_save
import hydrafit.feature.logger.generated.resources.logger_note_saved
import hydrafit.feature.logger.generated.resources.logger_per_hand
import hydrafit.feature.logger.generated.resources.logger_pick_time_title
import hydrafit.feature.logger.generated.resources.logger_plan_open
import hydrafit.feature.logger.generated.resources.logger_planned_today
import hydrafit.feature.logger.generated.resources.logger_progress_open
import hydrafit.feature.logger.generated.resources.logger_progression_apply
import hydrafit.feature.logger.generated.resources.logger_progression_apply_failed
import hydrafit.feature.logger.generated.resources.logger_progression_apply_for
import hydrafit.feature.logger.generated.resources.logger_progression_suggested
import hydrafit.feature.logger.generated.resources.logger_progression_suggested_ordered
import hydrafit.feature.logger.generated.resources.logger_progression_suggested_ordered_load
import hydrafit.feature.logger.generated.resources.logger_recent
import hydrafit.feature.logger.generated.resources.logger_recent_none_this_session
import hydrafit.feature.logger.generated.resources.logger_recent_see_all
import hydrafit.feature.logger.generated.resources.logger_replace
import hydrafit.feature.logger.generated.resources.logger_reps_label
import hydrafit.feature.logger.generated.resources.logger_rest_timer_cancel
import hydrafit.feature.logger.generated.resources.logger_rest_timer_duration
import hydrafit.feature.logger.generated.resources.logger_rest_timer_finished
import hydrafit.feature.logger.generated.resources.logger_rest_timer_note
import hydrafit.feature.logger.generated.resources.logger_rest_timer_pair_duration
import hydrafit.feature.logger.generated.resources.logger_rest_timer_pair_note
import hydrafit.feature.logger.generated.resources.logger_rest_timer_remaining
import hydrafit.feature.logger.generated.resources.logger_rest_timer_transition_duration
import hydrafit.feature.logger.generated.resources.logger_rest_timer_transition_note
import hydrafit.feature.logger.generated.resources.logger_rest_timer_use_default
import hydrafit.feature.logger.generated.resources.logger_seconds_label
import hydrafit.feature.logger.generated.resources.logger_session_active
import hydrafit.feature.logger.generated.resources.logger_session_none
import hydrafit.feature.logger.generated.resources.logger_session_note_failed
import hydrafit.feature.logger.generated.resources.logger_session_note_label
import hydrafit.feature.logger.generated.resources.logger_session_note_load_failed
import hydrafit.feature.logger.generated.resources.logger_session_note_loading
import hydrafit.feature.logger.generated.resources.logger_session_note_none
import hydrafit.feature.logger.generated.resources.logger_session_note_open
import hydrafit.feature.logger.generated.resources.logger_session_note_saved
import hydrafit.feature.logger.generated.resources.logger_set_time
import hydrafit.feature.logger.generated.resources.logger_set_timer_cancel
import hydrafit.feature.logger.generated.resources.logger_set_timer_confirm_measured
import hydrafit.feature.logger.generated.resources.logger_set_timer_confirm_note
import hydrafit.feature.logger.generated.resources.logger_set_timer_confirm_prescribed
import hydrafit.feature.logger.generated.resources.logger_set_timer_confirm_title
import hydrafit.feature.logger.generated.resources.logger_set_timer_discard
import hydrafit.feature.logger.generated.resources.logger_set_timer_failed
import hydrafit.feature.logger.generated.resources.logger_set_timer_gate_took_over
import hydrafit.feature.logger.generated.resources.logger_set_timer_log_set
import hydrafit.feature.logger.generated.resources.logger_set_timer_preparing
import hydrafit.feature.logger.generated.resources.logger_set_timer_remaining
import hydrafit.feature.logger.generated.resources.logger_set_timer_start
import hydrafit.feature.logger.generated.resources.logger_set_timer_stop_early
import hydrafit.feature.logger.generated.resources.logger_set_week_day
import hydrafit.feature.logger.generated.resources.logger_short_rest_coaching
import hydrafit.feature.logger.generated.resources.logger_short_rest_dismiss
import hydrafit.feature.logger.generated.resources.logger_skip
import hydrafit.feature.logger.generated.resources.logger_station_attributed
import hydrafit.feature.logger.generated.resources.logger_station_choose
import hydrafit.feature.logger.generated.resources.logger_station_none
import hydrafit.feature.logger.generated.resources.logger_superset_next
import hydrafit.feature.logger.generated.resources.logger_superset_pair_note
import hydrafit.feature.logger.generated.resources.logger_superset_resume_turn
import hydrafit.feature.logger.generated.resources.logger_superset_skip_turn
import hydrafit.feature.logger.generated.resources.logger_superset_unpair
import hydrafit.feature.logger.generated.resources.logger_target_current_session
import hydrafit.feature.logger.generated.resources.logger_target_label
import hydrafit.feature.logger.generated.resources.logger_technique_considerations
import hydrafit.feature.logger.generated.resources.logger_time_live
import hydrafit.feature.logger.generated.resources.logger_title
import hydrafit.feature.logger.generated.resources.logger_today
import hydrafit.feature.logger.generated.resources.logger_training_tools
import hydrafit.feature.logger.generated.resources.logger_use_now
import hydrafit.feature.logger.generated.resources.logger_warmup
import hydrafit.feature.logger.generated.resources.logger_warmup_action_easy_general
import hydrafit.feature.logger.generated.resources.logger_warmup_action_light_pull
import hydrafit.feature.logger.generated.resources.logger_warmup_action_light_push
import hydrafit.feature.logger.generated.resources.logger_warmup_action_lower_body
import hydrafit.feature.logger.generated.resources.logger_warmup_action_shoulder_circles
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_edit
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_edited_suffix
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_editor_minutes
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_editor_reset
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_editor_title
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_editor_weight_exceeds
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_hide
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_item_reps
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_item_timed
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_lock_note
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_log_ramp
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_note
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_preparation
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_ramp_failed
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_ramp_line
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_ramp_line_edited
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_ramp_line_limited
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_ramps_title
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_restore_skipped
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_show
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_skip
import hydrafit.feature.logger.generated.resources.logger_warmup_guidance_title
import hydrafit.feature.logger.generated.resources.logger_warmup_suffix
import hydrafit.feature.logger.generated.resources.logger_weight_label
import hydrafit.feature.logger.generated.resources.logger_weight_none
import hydrafit.feature.logger.generated.resources.logger_workout_actions
import hydrafit.feature.logger.generated.resources.logger_workout_overview_complete
import hydrafit.feature.logger.generated.resources.logger_workout_overview_open
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target_distance
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target_force
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target_load
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target_range
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target_range_load
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target_sets
import hydrafit.feature.logger.generated.resources.logger_workout_overview_target_timed
import hydrafit.feature.logger.generated.resources.logger_workout_replace
import hydrafit.feature.logger.generated.resources.logger_workout_resume
import hydrafit.feature.logger.generated.resources.logger_workout_start
import hydrafit.feature.logger.generated.resources.nav_label
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

val loggerRoute: String = "log"

/** The Logger's own screen; the tab route [loggerRoute] is its parent graph. */
private val loggerHomeRoute: String = "log/home"

/** The dedicated manual-entry form and its own exercise picker. */
internal val manualLogRoute: String = "log/manual"

internal val exercisePickerRoute: String = "log/manual/exercises"

// Short aliases keep deeply nested resource references inside the 100-column limit.
private val draftEffortLabel = Res.string.logger_draft_prescribed_effort
private val draftEffortVariesLabel = Res.string.logger_draft_prescribed_effort_varies
private val progressionOrderedLabel = Res.string.logger_progression_suggested_ordered
private val progressionOrderedLoadLabel = Res.string.logger_progression_suggested_ordered_load

val loggerDestination: FeatureDestination = FeatureDestination(
    route = loggerRoute,
    label = Res.string.nav_label,
    graph = { navController -> { loggerGraph(navController) } }
)

/**
 * A real nested graph keeps the Log tab selected on the history sub-screens, which the shell matches
 * by destination hierarchy.
 */
fun NavGraphBuilder.loggerGraph(navController: NavController) {
    navigation(startDestination = loggerHomeRoute, route = loggerRoute) {
        composable(loggerHomeRoute) {
            val viewModel = sharedLoggerViewModel(navController) ?: return@composable
            val openProgress = LocalProgressNavigator.current
            val openCardio = LocalCardioNavigator.current
            val openTab = LocalAppTabNavigator.current
            WorkoutLoggerRoute(
                viewModel = viewModel,
                presentation = LoggerPresentation.HOME,
                onOpenManual = { navController.navigate(manualLogRoute) },
                onOpenHistory = { navController.navigate(historyGraphRoute) },
                onOpenProgress = openProgress,
                onOpenCardio = openCardio,
                onOpenSummary = { navController.navigate(summaryRoute) },
                onOpenPlan = { openTab(AppTab.PLAN) }
            )
        }
        composable(manualLogRoute) {
            val viewModel = sharedLoggerViewModel(navController) ?: return@composable
            WorkoutLoggerRoute(
                viewModel = viewModel,
                presentation = LoggerPresentation.MANUAL,
                onBack = { navController.popBackStack() },
                onOpenExercisePicker = { navController.navigate(exercisePickerRoute) },
                onOpenSummary = { navController.navigate(summaryRoute) }
            )
        }
        composable(exercisePickerRoute) {
            val viewModel = sharedLoggerViewModel(navController) ?: return@composable
            WorkoutLoggerRoute(
                viewModel = viewModel,
                presentation = LoggerPresentation.EXERCISE_PICKER,
                onBack = { navController.popBackStack() },
                onExercisePickerDone = { navController.popBackStack() },
                onOpenSummary = { navController.navigate(summaryRoute) }
            )
        }
        composable(summaryRoute) {
            val viewModel = sharedLoggerViewModel(navController) ?: return@composable
            val state by viewModel.state.collectAsStateWithLifecycle()
            // The records section is route-owned: a new summary occurrence re-points it, and popping
            // the route disposes the ViewModel with its observation.
            val recordsViewModel: WorkoutSummaryRecordsViewModel = koinViewModel()
            val recordsState by recordsViewModel.state.collectAsStateWithLifecycle()
            val summaryOccurrenceId =
                (state.summary as? WorkoutSummaryScreen.Ready)?.summary?.occurrenceId
            LaunchedEffect(summaryOccurrenceId) {
                recordsViewModel.onOccurrenceChanged(summaryOccurrenceId)
            }
            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { recordsViewModel.onResume() }
            // The route exists only while a summary is open, so it must clear the state that opened
            // it whenever it leaves (Done, system Back or the history handoff). Without this, Back
            // pops the route while the state stays open and the Logger immediately reopens it.
            DisposableEffect(Unit) { onDispose { viewModel.onWorkoutSummaryShown() } }
            WorkoutSummaryRoute(
                screen = state.summary,
                records = recordsState,
                weightUnit = state.weightUnit,
                distanceUnit = state.distanceUnit,
                utcOffsetMillis = state.utcOffsetMillis,
                onRetry = viewModel::retryWorkoutSummary,
                onRecordsRetry = recordsViewModel::onRetry,
                onDone = {
                    viewModel.onWorkoutSummaryShown()
                    navController.popBackStack()
                },
                onViewInHistory = { summary ->
                    // Leave the transient summary before entering the browser, so returning from
                    // history lands on the Logger instead of a dismissed summary.
                    navController.popBackStack()
                    navController.navigate(historyGraphRoute)
                    viewModel.onWorkoutSummaryHistoryRequested(summary)
                },
                onEditSet = viewModel::editSummarySet
            )
            // The same correction editor the Logger's recent sets use; it is graph-scoped state, so
            // it has to be rendered on this route too.
            state.loggedSetEdit?.let { edit ->
                LoggedSetEditDialog(
                    edit = edit,
                    saving = state.savingLoggedSet,
                    failed = state.loggedSetEditFailed,
                    utcOffsetMillis = state.utcOffsetMillis,
                    nowMillis = viewModel::currentTimeMillis,
                    onRepsChanged = viewModel::onLoggedSetRepsChanged,
                    onDurationChanged = viewModel::onLoggedSetDurationChanged,
                    onDistanceChanged = viewModel::onLoggedSetDistanceChanged,
                    onForceChanged = viewModel::onLoggedSetForceChanged,
                    onDeviceNameChanged = viewModel::onLoggedSetDeviceNameChanged,
                    onDeviceRatingChanged = viewModel::onLoggedSetDeviceRatingChanged,
                    onMetricChanged = viewModel::onLoggedSetMetricChanged,
                    onWeightChanged = viewModel::onLoggedSetWeightChanged,
                    onRirChanged = viewModel::onLoggedSetRirChanged,
                    onClusterRepsChanged = viewModel::onLoggedSetClusterRepsChanged,
                    onClusterWeightChanged = viewModel::onLoggedSetClusterWeightChanged,
                    onClusterRirChanged = viewModel::onLoggedSetClusterRirChanged,
                    onTimeChanged = viewModel::onLoggedSetTimeChanged,
                    onCancel = viewModel::cancelLoggedSetEdit,
                    onSave = viewModel::saveLoggedSetEdit
                )
            }
        }
        historyDestinations(navController)
    }
}

@Composable
fun WorkoutLoggerRoute(
    modifier: Modifier = Modifier,
    viewModel: WorkoutLoggerViewModel,
    presentation: LoggerPresentation = LoggerPresentation.HOME,
    replacementViewModel: OccurrenceReplacementViewModel = koinViewModel(),
    loadingCalculatorViewModel: LoggerLoadingCalculatorViewModel = koinViewModel(),
    onBack: () -> Unit = {},
    onOpenManual: () -> Unit = {},
    onOpenExercisePicker: () -> Unit = {},
    onExercisePickerDone: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenProgress: () -> Unit = {},
    onOpenCardio: () -> Unit = {},
    onOpenSummary: () -> Unit = {},
    onOpenPlan: () -> Unit = {}
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    state.clusterLog?.let { edit ->
        AlertDialog(
            onDismissRequest = viewModel::closeClusterLog,
            title = {
                Text(
                    stringResource(
                        Res.string.logger_cluster_log_open,
                        exerciseDisplayName(edit.draft.exerciseId, edit.draft.name)
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(
                            Res.string.logger_cluster_log_position,
                            edit.position + 1,
                            requireNotNull(edit.draft.cluster).segments.size,
                            edit.position
                        )
                    )
                    Text(stringResource(Res.string.logger_cluster_log_note))
                    OutlinedTextField(
                        value = edit.reps,
                        onValueChange = viewModel::onClusterLogRepsChanged,
                        label = {
                            Text(
                                stringResource(
                                    Res.string.logger_draft_cluster_segment_reps,
                                    edit.position + 1
                                )
                            )
                        },
                        enabled = !state.draftWriteInProgress
                    )
                    OutlinedTextField(
                        value = edit.weightInput,
                        onValueChange = viewModel::onClusterLogWeightChanged,
                        label = {
                            Text(
                                stringResource(
                                    Res.string.logger_draft_cluster_segment_weight,
                                    edit.position + 1,
                                    edit.weightUnit.label
                                )
                            )
                        },
                        enabled = !state.draftWriteInProgress
                    )
                    RirInput(
                        edit.rir,
                        viewModel::onClusterLogRirChanged,
                        enabled = !state.draftWriteInProgress
                    )
                    if (edit.failed) Text(stringResource(Res.string.logger_cluster_log_failed))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = viewModel::saveClusterSegment,
                    enabled =
                    edit.canSave && !edit.failed && !state.draftWriteInProgress
                ) {
                    Text(stringResource(Res.string.logger_cluster_log_save))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = viewModel::closeClusterLog,
                    enabled = !state.draftWriteInProgress
                ) {
                    Text(stringResource(Res.string.logger_cluster_log_pause))
                }
            }
        )
    }
    val replacementState by replacementViewModel.state.collectAsStateWithLifecycle()
    val loadingCalculator by loadingCalculatorViewModel.state.collectAsStateWithLifecycle()
    // The graph-scoped ViewModel owns one lifecycle observer for the retained Log graph. Child
    // destinations only resolve the shared ViewModel; they never install their own pause/resume
    // policy, so internal navigation cannot cancel a foreground timer or re-run resume work.
    // The helper's own Logger context: a moved exercise/session, occurrence or draft/guided source
    // closes it instead of reinterpreting the target it captured.
    val loadingSourceIds = buildSet {
        state.draftSets.forEach { add(it.occurrenceEntryId?.toString() ?: it.exerciseId) }
        state.guidedProgress?.exercises?.forEach { add(it.occurrenceEntryId.toString()) }
    }
    LaunchedEffect(
        state.selectedExerciseId,
        state.activeSession?.id,
        state.activeOccurrence?.occurrenceId,
        loadingSourceIds
    ) {
        loadingCalculatorViewModel.onSourceContextChanged(
            LoggerLoadingSourceContext(
                selectedExerciseId = state.selectedExerciseId,
                sessionId = state.activeSession?.id,
                occurrenceId = state.activeOccurrence?.occurrenceId,
                availableSourceIds = loadingSourceIds
            )
        )
    }
    // A finished workout opens its summary once; the route keeps the Log tab selected.
    val summaryOpen = state.summary != null
    LaunchedEffect(summaryOpen) { if (summaryOpen) onOpenSummary() }
    WorkoutLoggerScreen(
        state = state,
        presentation = presentation,
        onBack = onBack,
        onOpenManual = onOpenManual,
        onOpenExercisePicker = onOpenExercisePicker,
        onOpenClusterLog = viewModel::openClusterLog,
        onExerciseSelected = if (presentation == LoggerPresentation.EXERCISE_PICKER) {
            { exerciseId ->
                viewModel.onExerciseSelected(exerciseId)
                onExercisePickerDone()
            }
        } else {
            viewModel::onExerciseSelected
        },
        onManualInstructions = viewModel::openManualInstructions,
        onDraftInstructions = viewModel::openDraftInstructions,
        onGuidedInstructions = viewModel::openGuidedInstructions,
        onDismissInstructions = viewModel::dismissInstructions,
        onExerciseSearchChanged = viewModel::onExerciseSearchChanged,
        onRepsChanged = viewModel::onRepsChanged,
        onDurationSecondsChanged = viewModel::onDurationSecondsChanged,
        onDistanceChanged = viewModel::onDistanceChanged,
        onForceChanged = viewModel::onForceChanged,
        onDeviceNameChanged = viewModel::onDeviceNameChanged,
        onDeviceRatingChanged = viewModel::onDeviceRatingChanged,
        onMetricChanged = viewModel::onMetricChanged,
        onWeightChanged = viewModel::onWeightChanged,
        onStationSelected = viewModel::onStationSelected,
        onRirChanged = viewModel::onRirChanged,
        onWarmupToggled = viewModel::onWarmupToggled,
        onLog = viewModel::log,
        onDeleteSet = viewModel::deleteSet,
        onRecentSetSelected = { row ->
            viewModel.onRecentSetSelected(row)
            onOpenManual()
        },
        onEditLoggedSet = viewModel::editLoggedSet,
        onLoggedSetRepsChanged = viewModel::onLoggedSetRepsChanged,
        onLoggedSetDurationChanged = viewModel::onLoggedSetDurationChanged,
        onLoggedSetDistanceChanged = viewModel::onLoggedSetDistanceChanged,
        onLoggedSetForceChanged = viewModel::onLoggedSetForceChanged,
        onLoggedSetDeviceNameChanged = viewModel::onLoggedSetDeviceNameChanged,
        onLoggedSetDeviceRatingChanged = viewModel::onLoggedSetDeviceRatingChanged,
        onLoggedSetMetricChanged = viewModel::onLoggedSetMetricChanged,
        onLoggedSetWeightChanged = viewModel::onLoggedSetWeightChanged,
        onLoggedSetRirChanged = viewModel::onLoggedSetRirChanged,
        onLoggedSetClusterRepsChanged = viewModel::onLoggedSetClusterRepsChanged,
        onLoggedSetClusterWeightChanged = viewModel::onLoggedSetClusterWeightChanged,
        onLoggedSetClusterRirChanged = viewModel::onLoggedSetClusterRirChanged,
        onLoggedSetTimeChanged = viewModel::onLoggedSetTimeChanged,
        onCancelLoggedSetEdit = viewModel::cancelLoggedSetEdit,
        onSaveLoggedSetEdit = viewModel::saveLoggedSetEdit,
        onRevealWeight = viewModel::onRevealWeight,
        onConfirmDraft = viewModel::confirmDraft,
        onEditDraft = viewModel::editDraft,
        onDraftRepsChanged = viewModel::onDraftRepsChanged,
        onDraftDurationSecondsChanged = viewModel::onDraftDurationSecondsChanged,
        onDraftDistanceChanged = viewModel::onDraftDistanceChanged,
        onDraftForceChanged = viewModel::onDraftForceChanged,
        onDraftDeviceNameChanged = viewModel::onDraftDeviceNameChanged,
        onDraftDeviceRatingChanged = viewModel::onDraftDeviceRatingChanged,
        onDraftWeightChanged = viewModel::onDraftWeightChanged,
        onDraftRirChanged = viewModel::onDraftRirChanged,
        onDraftSegmentRepsChanged = viewModel::onDraftSegmentRepsChanged,
        onDraftSegmentWeightChanged = viewModel::onDraftSegmentWeightChanged,
        onDraftWeightRevealed = viewModel::onDraftWeightRevealed,
        onDraftPerformedAtChanged = viewModel::onDraftPerformedAtChanged,
        onCancelDraftEdit = viewModel::cancelDraftEdit,
        onResetDraftEdit = viewModel::resetDraftEdit,
        onConfirmDraftEdit = viewModel::confirmDraftEdit,
        onCancelMissingLoadPrompt = viewModel::cancelMissingLoadPrompt,
        onUseLastLoggedLoad = viewModel::useLastLoggedLoad,
        onEnterMissingLoad = viewModel::enterMissingLoad,
        onLogMissingLoadWithoutWeight = viewModel::logMissingLoadWithoutWeight,
        onConfirmAllDrafts = viewModel::confirmAllDrafts,
        onDismissDraft = viewModel::dismissDraft,
        onApplyProgressionSuggestion = viewModel::applyProgressionSuggestion,
        onChangeMeasure = viewModel::openMeasureChange,
        onMeasureMetricSelected = viewModel::onMeasureChangeMetricSelected,
        onMeasureValueChanged = viewModel::onMeasureChangeValueChanged,
        onApplyMeasureChange = viewModel::applyMeasureChange,
        onDismissMeasureChange = viewModel::dismissMeasureChange,
        onResolveLegacyAsBodyweight = viewModel::resolveLegacyAsBodyweight,
        onResolveLegacyAsExternal = viewModel::resolveLegacyAsExternal,
        onDismissLegacyResolution = viewModel::dismissLegacyResolution,
        onEndSession = viewModel::endSession,
        onNewSession = viewModel::newSession,
        onFinishWorkout = viewModel::finishWorkout,
        onFinishWorkoutPartially = viewModel::finishWorkoutPartially,
        onSkipWorkout = viewModel::skipWorkout,
        onOccurrenceMessageShown = viewModel::onOccurrenceMessageShown,
        onConfirmGuidedSet = viewModel::confirmGuidedSet,
        // "Set completed now" asks for the performed values before anything is written.
        onConfirmGuidedSetNow = viewModel::beginGuidedSetCompletion,
        onStartGuidedSet = viewModel::startGuidedSet,
        onEditGuidedSet = viewModel::editGuidedSet,
        onSkipSupersetTurn = viewModel::skipSupersetTurn,
        onResumeSupersetTurn = viewModel::resumeSupersetTurn,
        onUnpairSuperset = viewModel::unpairSuperset,
        onToggleGuidedExpanded = viewModel::toggleGuidedEntryExpanded,
        nextGuidedEntryId = state.nextGuidedEntryId,
        supersetSkippedEntryId = state.supersetSkippedEntryId,
        onRestDurationChanged = viewModel::onRestDurationChanged,
        onResetRestDuration = viewModel::resetExerciseRestDuration,
        onCancelRestTimer = viewModel::cancelRestTimer,
        onStartSetTimer = viewModel::startSetTimer,
        onStopSetTimer = viewModel::stopSetTimerEarly,
        onCancelSetTimer = viewModel::cancelSetTimer,
        onLogSetFromTimer = viewModel::logSetFromTimer,
        onDismissSetTimerNotice = viewModel::dismissSetTimerNotice,
        onDismissShortRestCoaching = viewModel::dismissShortRestCoaching,
        onWarmupPreparationToggled = viewModel::onWarmupPreparationToggled,
        onToggleWarmupGuidance = viewModel::onToggleWarmupGuidance,
        onLogWarmupRamp = viewModel::logWarmupRamp,
        onEditWarmupPreparation = viewModel::editWarmupPreparation,
        onSkipWarmupPreparation = viewModel::toggleWarmupPreparationSkipped,
        onRestoreSkippedWarmupPreparation = viewModel::restoreSkippedWarmupPreparation,
        onEditWarmupRamp = viewModel::editWarmupRamp,
        onWarmupEditorRepsChanged = viewModel::onWarmupEditorRepsChanged,
        onWarmupEditorDurationChanged = viewModel::onWarmupEditorDurationChanged,
        onWarmupEditorWeightChanged = viewModel::onWarmupEditorWeightChanged,
        onResetWarmupEditor = viewModel::resetWarmupEditor,
        onCancelWarmupEditor = viewModel::cancelWarmupEditor,
        onSaveWarmupEditor = viewModel::saveWarmupEditor,
        onReplaceOccurrenceEntry = { entryId ->
            state.activeOccurrence?.occurrenceId?.let { replacementViewModel.open(it, entryId) }
        },
        onBackdatedDateTimePicked = viewModel::onBackdatedDateTimePicked,
        onClearBackdated = { viewModel.onPerformedAtChanged(null) },
        onForceNewSessionChanged = viewModel::onForceNewSessionChanged,
        onNoteExerciseSelected = viewModel::onNoteExerciseSelected,
        onNoteTextChanged = viewModel::onNoteTextChanged,
        onSaveNote = viewModel::saveNote,
        onClearNote = viewModel::clearNote,
        onCancelNote = viewModel::cancelNote,
        onRetryNoteLoad = viewModel::retryNoteLoad,
        onSessionNoteOpen = viewModel::openSessionNote,
        onSessionNoteTextChanged = viewModel::onSessionNoteTextChanged,
        onSessionNoteSave = viewModel::saveSessionNote,
        onSessionNoteClear = viewModel::clearSessionNote,
        onSessionNoteCancel = viewModel::cancelSessionNote,
        onSessionNoteRetry = viewModel::retrySessionNoteLoad,
        onOpenHistory = onOpenHistory,
        onOpenProgress = onOpenProgress,
        onOpenCardio = onOpenCardio,
        nowMillis = viewModel::currentTimeMillis,
        loadingCalculator = loadingCalculator,
        onManualLoadingCalculator = {
            loadingCalculatorViewModel.openManual(
                selectedExerciseId = state.selectedExerciseId,
                sessionId = state.activeSession?.id
            )
        },
        onDraftLoadingCalculator = { draft ->
            loadingCalculatorViewModel.openTarget(
                loggerLoadingRequest(
                    source = LoggerLoadingTargetSource.DRAFT,
                    sourceId = draft.occurrenceEntryId?.toString() ?: draft.exerciseId,
                    sourceName = draft.name,
                    loadKind = draft.loadKind,
                    weightKg = draft.weightKg,
                    occurrenceId = draft.occurrenceId
                )
            )
        },
        onGuidedLoadingCalculator = { exercise ->
            loadingCalculatorViewModel.openTarget(
                loggerLoadingRequest(
                    source = LoggerLoadingTargetSource.GUIDED,
                    sourceId = exercise.occurrenceEntryId.toString(),
                    sourceName = exercise.exerciseName,
                    loadKind = exercise.loadKind,
                    weightKg = exercise.weightKg,
                    occurrenceId = state.guidedProgress?.occurrenceId
                        ?: state.activeOccurrence?.occurrenceId
                )
            )
        },
        onLoadingCalculatorKindChanged = loadingCalculatorViewModel::onKindChanged,
        onLoadingCalculatorEquipmentSelected = loadingCalculatorViewModel::onEquipmentSelected,
        onLoadingCalculatorTargetChanged = loadingCalculatorViewModel::onTargetChanged,
        onRunLoadingCalculator = loadingCalculatorViewModel::onRun,
        onDismissLoadingCalculator = loadingCalculatorViewModel::dismiss,
        onStartTraining = viewModel::showWorkoutTraining,
        onShowOverview = viewModel::showWorkoutOverview,
        onOpenPlan = onOpenPlan,
        modifier = modifier
    )
    OccurrenceReplacementDialog(
        replacementState,
        state.weightUnit,
        state.distanceUnit,
        replacementViewModel::confirm,
        replacementViewModel::dismiss
    )
}

/** The helper request one Logger source produces; the source identity stays stable. */
private fun loggerLoadingRequest(
    source: LoggerLoadingTargetSource,
    sourceId: String,
    sourceName: String,
    loadKind: LoadKind,
    weightKg: Double?,
    occurrenceId: Long?
): LoggerLoadingCalculatorRequest = LoggerLoadingCalculatorRequest(
    source = source,
    sourceId = sourceId,
    sourceName = sourceName,
    loadKind = loadKind,
    weightKg = weightKg,
    occurrenceId = occurrenceId
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutLoggerScreen(
    state: WorkoutLoggerUiState,
    presentation: LoggerPresentation = LoggerPresentation.HOME,
    onBack: () -> Unit = {},
    onOpenManual: () -> Unit = {},
    onOpenExercisePicker: () -> Unit = {},
    onExerciseSelected: (String) -> Unit,
    onManualInstructions: () -> Unit,
    onDraftInstructions: (DraftSet) -> Unit,
    onGuidedInstructions: (Long) -> Unit,
    onDismissInstructions: () -> Unit,
    onExerciseSearchChanged: (String) -> Unit,
    onRepsChanged: (String) -> Unit,
    onDurationSecondsChanged: (String) -> Unit,
    onDistanceChanged: (String) -> Unit,
    onForceChanged: (String) -> Unit,
    onDeviceNameChanged: (String) -> Unit,
    onDeviceRatingChanged: (String) -> Unit,
    onMetricChanged: (SetMetric) -> Unit,
    onWeightChanged: (String) -> Unit,
    onStationSelected: (Long?) -> Unit,
    onRirChanged: (String) -> Unit,
    onWarmupToggled: (Boolean) -> Unit,
    onLog: () -> Unit,
    onDeleteSet: (Long) -> Unit,
    onRecentSetSelected: (LoggedSetRow) -> Unit,
    onEditLoggedSet: (LoggedSetRow) -> Unit,
    onLoggedSetRepsChanged: (String) -> Unit,
    onLoggedSetDurationChanged: (String) -> Unit,
    onLoggedSetDistanceChanged: (String) -> Unit,
    onLoggedSetForceChanged: (String) -> Unit,
    onLoggedSetDeviceNameChanged: (String) -> Unit,
    onLoggedSetDeviceRatingChanged: (String) -> Unit,
    onLoggedSetMetricChanged: (SetMetric) -> Unit,
    onLoggedSetWeightChanged: (String) -> Unit,
    onLoggedSetRirChanged: (String) -> Unit,
    onLoggedSetClusterRepsChanged: (Int, String) -> Unit,
    onLoggedSetClusterWeightChanged: (Int, String) -> Unit,
    onLoggedSetClusterRirChanged: (Int, String) -> Unit,
    onLoggedSetTimeChanged: (Long) -> Boolean,
    onCancelLoggedSetEdit: () -> Unit,
    onSaveLoggedSetEdit: () -> Unit,
    onRevealWeight: () -> Unit,
    onConfirmDraft: (DraftSet) -> Unit,
    onEditDraft: (DraftSet) -> Unit,
    onDraftRepsChanged: (String) -> Unit,
    onDraftDurationSecondsChanged: (String) -> Unit,
    onDraftDistanceChanged: (String) -> Unit,
    onDraftForceChanged: (String) -> Unit,
    onDraftDeviceNameChanged: (String) -> Unit,
    onDraftDeviceRatingChanged: (String) -> Unit,
    onDraftWeightChanged: (String) -> Unit,
    onDraftRirChanged: (String) -> Unit,
    onDraftSegmentRepsChanged: (Int, String) -> Unit,
    onDraftSegmentWeightChanged: (Int, String) -> Unit,
    onDraftWeightRevealed: () -> Unit,
    onDraftPerformedAtChanged: (Long?) -> Boolean,
    onCancelDraftEdit: () -> Unit,
    onResetDraftEdit: () -> Unit,
    onConfirmDraftEdit: () -> Unit,
    onCancelMissingLoadPrompt: () -> Unit,
    onUseLastLoggedLoad: () -> Unit,
    onEnterMissingLoad: () -> Unit,
    onLogMissingLoadWithoutWeight: () -> Unit,
    onConfirmAllDrafts: () -> Unit,
    onDismissDraft: (DraftSet) -> Unit,
    onApplyProgressionSuggestion: (Long) -> Unit,
    onChangeMeasure: (Long) -> Unit,
    onMeasureMetricSelected: (SetMetric) -> Unit,
    onMeasureValueChanged: (String) -> Unit,
    onApplyMeasureChange: () -> Unit,
    onDismissMeasureChange: () -> Unit,
    onResolveLegacyAsBodyweight: () -> Unit,
    onResolveLegacyAsExternal: () -> Unit,
    onDismissLegacyResolution: () -> Unit,
    onEndSession: () -> Unit,
    onNewSession: () -> Unit,
    onFinishWorkout: () -> Unit,
    onFinishWorkoutPartially: () -> Unit,
    onSkipWorkout: () -> Unit,
    onOccurrenceMessageShown: () -> Unit,
    onConfirmGuidedSet: (Long) -> Unit,
    onConfirmGuidedSetNow: (Long) -> Unit,
    onStartGuidedSet: (Long) -> Unit,
    onEditGuidedSet: (Long) -> Unit,
    onSkipSupersetTurn: (Long) -> Unit = {},
    onResumeSupersetTurn: () -> Unit = {},
    onUnpairSuperset: (Long) -> Unit = {},
    onToggleGuidedExpanded: (Long) -> Unit = {},
    nextGuidedEntryId: Long? = null,
    supersetSkippedEntryId: Long? = null,
    onRestDurationChanged: (String) -> Unit,
    onResetRestDuration: () -> Unit,
    onCancelRestTimer: () -> Unit,
    onStartSetTimer: (DraftSet) -> Unit,
    onStopSetTimer: () -> Unit,
    onCancelSetTimer: () -> Unit,
    onLogSetFromTimer: () -> Unit,
    onDismissSetTimerNotice: () -> Unit,
    onDismissShortRestCoaching: () -> Unit,
    onWarmupPreparationToggled: (WarmupAction) -> Unit,
    onToggleWarmupGuidance: () -> Unit,
    onLogWarmupRamp: (Long, Int) -> Unit,
    onEditWarmupPreparation: (WarmupAction) -> Unit,
    onSkipWarmupPreparation: (WarmupAction) -> Unit,
    onRestoreSkippedWarmupPreparation: () -> Unit,
    onEditWarmupRamp: (Long, Int) -> Unit,
    onWarmupEditorRepsChanged: (String) -> Unit,
    onWarmupEditorDurationChanged: (String) -> Unit,
    onWarmupEditorWeightChanged: (String) -> Unit,
    onResetWarmupEditor: () -> Unit,
    onCancelWarmupEditor: () -> Unit,
    onSaveWarmupEditor: () -> Unit,
    onReplaceOccurrenceEntry: (Long) -> Unit,
    onBackdatedDateTimePicked: (Long, Int, Int) -> Boolean,
    onClearBackdated: () -> Unit,
    onForceNewSessionChanged: (Boolean) -> Unit,
    onNoteExerciseSelected: (String) -> Unit,
    onNoteTextChanged: (String) -> Unit,
    onSaveNote: () -> Unit,
    onClearNote: () -> Unit,
    onCancelNote: () -> Unit,
    onRetryNoteLoad: () -> Unit,
    onSessionNoteOpen: () -> Unit,
    onSessionNoteTextChanged: (String) -> Unit,
    onSessionNoteSave: () -> Unit,
    onSessionNoteClear: () -> Unit,
    onSessionNoteCancel: () -> Unit,
    onSessionNoteRetry: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenProgress: () -> Unit,
    onOpenCardio: () -> Unit = {},
    nowMillis: () -> Long,
    loadingCalculator: LoggerLoadingCalculatorState = LoggerLoadingCalculatorState(),
    onManualLoadingCalculator: () -> Unit = {},
    onDraftLoadingCalculator: (DraftSet) -> Unit = {},
    onGuidedLoadingCalculator: (GuidedExerciseProgress) -> Unit = {},
    onOpenClusterLog: (DraftSet) -> Unit = {},
    onLoadingCalculatorKindChanged: (LoggerLoadingCalculatorKind) -> Unit = {},
    onLoadingCalculatorEquipmentSelected: (String) -> Unit = {},
    onLoadingCalculatorTargetChanged: (String) -> Unit = {},
    onRunLoadingCalculator: () -> Unit = {},
    onDismissLoadingCalculator: () -> Unit = {},
    onStartTraining: () -> Unit = {},
    onShowOverview: () -> Unit = {},
    onOpenPlan: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val focusManager = LocalFocusManager.current
    val weightFocusRequester = remember { FocusRequester() }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showTimePicker by rememberSaveable { mutableStateOf(false) }
    var pendingDateUtcMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    var futureTimeError by rememberSaveable { mutableStateOf(false) }
    // Deleting recorded work is permanent, so a tap only asks; the row is looked up again when the
    // dialog shows, which closes it if the set is already gone (for example after a recreation).
    var pendingDeleteSetId by rememberSaveable { mutableStateOf<Long?>(null) }
    // The previous session's sets stay folded until asked for, so Train stays short.
    var lastSessionExpanded by rememberSaveable { mutableStateOf(false) }
    val trainingScrollState = rememberLazyListState()
    val overviewScrollState = rememberLazyListState()
    val measureChangeLabel = stringResource(Res.string.logger_measure_change_action)

    state.exerciseInstructions?.let { instructions ->
        LoggerExerciseDetailsDialog(
            instructions = instructions,
            weightUnit = state.weightUnit,
            utcOffsetMillis = state.utcOffsetMillis,
            onDismiss = onDismissInstructions
        )
    }

    state.setTimer?.takeIf { it.phase == SetTimerPhase.CONFIRMING }?.let { timer ->
        val prescribed = timer.draft.durationSeconds ?: timer.measuredSeconds
        AlertDialog(
            onDismissRequest = onCancelSetTimer,
            // A measured set is only discarded by its explicit button, never by a stray tap or back.
            properties = DialogProperties(
                dismissOnBackPress = false,
                dismissOnClickOutside = false
            ),
            title = { Text(stringResource(Res.string.logger_set_timer_confirm_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(
                            Res.string.logger_set_timer_confirm_measured,
                            timer.measuredSeconds
                        )
                    )
                    Text(
                        stringResource(
                            Res.string.logger_set_timer_confirm_prescribed,
                            prescribed
                        )
                    )
                    Text(stringResource(Res.string.logger_set_timer_confirm_note))
                    if (timer.writeFailed) {
                        Text(
                            text = stringResource(Res.string.logger_set_timer_failed),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = onLogSetFromTimer,
                    enabled = !timer.logInProgress
                ) {
                    Text(stringResource(Res.string.logger_set_timer_log_set))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = onCancelSetTimer,
                    enabled = !timer.logInProgress
                ) {
                    Text(stringResource(Res.string.logger_set_timer_discard))
                }
            }
        )
    }

    // Row ids are never reused, so a stale id simply shows no dialog.
    pendingDeleteSetId?.let { id -> state.recentSets.firstOrNull { it.id == id } }?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDeleteSetId = null },
            title = { Text(stringResource(Res.string.logger_delete_set_title)) },
            text = {
                Text(
                    stringResource(
                        Res.string.logger_delete_set_message,
                        exerciseDisplayName(row.exerciseId, row.exerciseName)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDeleteSetId = null
                        onDeleteSet(row.id)
                    }
                ) {
                    Text(stringResource(Res.string.logger_delete_set_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteSetId = null }) {
                    Text(stringResource(Res.string.logger_cancel))
                }
            }
        )
    }

    if (presentation == LoggerPresentation.EXERCISE_PICKER) {
        ExercisePickerScreen(
            state = state,
            onBack = onBack,
            onSearchChanged = onExerciseSearchChanged,
            onExerciseSelected = onExerciseSelected,
            modifier = modifier
        )
    } else {
        // The training list stays at one composition site when the overview pane appears. Both scroll
        // states live above the layout decision, and resizing never invokes a workout action.
        BoxWithConstraints(modifier = modifier.fillMaxSize()) {
            val twoPane = presentation == LoggerPresentation.HOME &&
                loggerUsesTwoPane(
                    maxWidth,
                    maxHeight,
                    state.hasActiveWorkout,
                    state.showsTrainingStage
                )
            Row(modifier = Modifier.fillMaxSize()) {
                if (twoPane) {
                    LazyColumn(
                        state = overviewScrollState,
                        modifier = Modifier.weight(0.4f).fillMaxHeight(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        item {
                            WorkoutOverviewSection(
                                drafts = state.draftSets,
                                frozenEntryIds = state.frozenEntryIds,
                                weightUnit = state.weightUnit,
                                distanceUnit = state.distanceUnit,
                                onReplace = onReplaceOccurrenceEntry,
                                onInstructions = onDraftInstructions
                            )
                        }
                    }
                }
                LazyColumn(
                    state = trainingScrollState,
                    modifier = Modifier
                        .weight(if (twoPane) 0.6f else 1f)
                        .fillMaxHeight()
                        .loggerTestTagsAsResourceId()
                        .testTag(LoggerTestTags.LIST),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (presentation == LoggerPresentation.HOME) {
                        item(
                            key = "logger_title"
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = stringResource(Res.string.logger_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    modifier = Modifier.weight(1f)
                                )
                                // Plan is its own feature and route; the shell's tab navigator opens it, so the
                                // Logger never depends on the planning feature.
                                TextButton(onClick = onOpenPlan) {
                                    Text(stringResource(Res.string.logger_plan_open))
                                }
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        state.activeOccurrence
                            ?.let { occurrence ->
                                item(key = "workout_header") {
                                    WorkoutHeaderSection(
                                        occurrence = occurrence,
                                        message = state.occurrenceMessage,
                                        trainingStage = state.showsTrainingStage,
                                        onStartTraining = onStartTraining,
                                        onShowOverview = onShowOverview,
                                        onFinish = onFinishWorkout,
                                        onFinishPartially = onFinishWorkoutPartially,
                                        onSkip = onSkipWorkout,
                                        onMessageShown = onOccurrenceMessageShown
                                    )
                                }
                                if (!state.showsTrainingStage) {
                                    if (state.restTimer != null || state.setTimer != null) {
                                        item(key = "workout_overview_timer") {
                                            WorkoutOverviewTimerLine(
                                                restTimer = state.restTimer,
                                                setTimer = state.setTimer
                                            )
                                        }
                                    }
                                    item(key = "workout_overview") {
                                        WorkoutOverviewSection(
                                            drafts = state.draftSets,
                                            frozenEntryIds = state.frozenEntryIds,
                                            weightUnit = state.weightUnit,
                                            distanceUnit = state.distanceUnit,
                                            onReplace = onReplaceOccurrenceEntry,
                                            onInstructions = onDraftInstructions
                                        )
                                    }
                                }
                            }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        items(
                            state.draftSets.filter {
                                it.cluster != null && it.occurrenceId != null
                            }
                        ) { draft ->
                            TextButton(onClick = {
                                onOpenClusterLog(draft)
                            }, enabled = !state.draftWriteInProgress) {
                                Text(
                                    stringResource(
                                        Res.string.logger_cluster_log_open,
                                        exerciseDisplayName(draft.exerciseId, draft.name)
                                    )
                                )
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = stringResource(
                                        if (state.activeSession != null) {
                                            Res.string.logger_session_active
                                        } else {
                                            Res.string.logger_session_none
                                        }
                                    )
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = onEndSession,
                                        enabled =
                                        state.activeSession != null
                                    ) {
                                        Text(stringResource(Res.string.logger_end_session))
                                    }
                                    TextButton(onClick = onNewSession) {
                                        Text(stringResource(Res.string.logger_new_session))
                                    }
                                }
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        item {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                when {
                                    state.activeSession == null -> {
                                        // A session note needs an explicit session identity; the entry point is inert
                                        // and explains why rather than creating a session.
                                        Text(
                                            text = stringResource(
                                                Res.string.logger_session_note_none
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        TextButton(onClick = onSessionNoteOpen, enabled = false) {
                                            Text(
                                                stringResource(Res.string.logger_session_note_open)
                                            )
                                        }
                                    }

                                    state.sessionNoteSessionId != null -> {
                                        if (state.sessionNoteLoadFailed) {
                                            // The note could not be read, so an empty field would falsely read as "no
                                            // note". Offer a retry instead of an editable draft.
                                            Row(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Text(
                                                    text = stringResource(
                                                        Res.string.logger_session_note_load_failed
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                TextButton(
                                                    onClick = onSessionNoteRetry,
                                                    enabled = !state.sessionNoteSaving
                                                ) {
                                                    Text(
                                                        stringResource(Res.string.logger_note_retry)
                                                    )
                                                }
                                                TextButton(
                                                    onClick = onSessionNoteCancel,
                                                    enabled = !state.sessionNoteSaving
                                                ) {
                                                    Text(stringResource(Res.string.logger_cancel))
                                                }
                                            }
                                        } else {
                                            OutlinedTextField(
                                                value = state.sessionNoteText,
                                                onValueChange = onSessionNoteTextChanged,
                                                label = {
                                                    Text(
                                                        stringResource(
                                                            Res.string.logger_session_note_label
                                                        )
                                                    )
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                maxLines = 4,
                                                enabled = !state.sessionNoteSaving,
                                                supportingText = {
                                                    Text(
                                                        "${state.sessionNoteText.length}/$NOTE_MAX_LENGTH"
                                                    )
                                                }
                                            )
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Button(
                                                    onClick = onSessionNoteSave,
                                                    enabled = !state.sessionNoteSaving
                                                ) {
                                                    Text(
                                                        stringResource(Res.string.logger_note_save)
                                                    )
                                                }
                                                Button(
                                                    onClick = onSessionNoteClear,
                                                    enabled = !state.sessionNoteSaving
                                                ) {
                                                    Text(
                                                        stringResource(Res.string.logger_note_clear)
                                                    )
                                                }
                                                TextButton(
                                                    onClick = onSessionNoteCancel,
                                                    enabled = !state.sessionNoteSaving
                                                ) {
                                                    Text(stringResource(Res.string.logger_cancel))
                                                }
                                            }
                                            if (state.sessionNoteFailed) {
                                                Text(
                                                    text = stringResource(
                                                        Res.string.logger_session_note_failed
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.error
                                                )
                                            }
                                        }
                                    }

                                    state.sessionNoteLoading -> {
                                        Text(
                                            text = stringResource(
                                                Res.string.logger_session_note_loading
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    else -> {
                                        TextButton(onClick = onSessionNoteOpen) {
                                            Text(
                                                stringResource(Res.string.logger_session_note_open)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        item {
                            // Shown independently of the editor so a successful save/clear is still confirmed after
                            // the editor closes.
                            if (state.sessionNoteSaved) {
                                Text(
                                    text = stringResource(Res.string.logger_session_note_saved),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (presentation ==
                        LoggerPresentation.HOME
                    ) {
                        state.todayFocus?.let { focus ->
                            item {
                                Text(
                                    text = stringResource(
                                        Res.string.logger_today,
                                        stringResource(focus.labelResource())
                                    ),
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                        }
                        item(key = "weekly_summary") { WeeklySummaryCard() }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item(key = "manual_header") {
                            LoggerPageHeader(
                                title = stringResource(Res.string.logger_manual_title),
                                onBack = onBack
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item(key = "manual_exercise") {
                            SelectedExerciseRow(
                                selectedName = state.exercises
                                    .firstOrNull { it.id == state.selectedExerciseId }
                                    ?.let { exerciseDisplayName(it.id, it.name) }
                                    ?: state.selectedExerciseId,
                                onClick = onOpenExercisePicker
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            if (state.noteExerciseId != null) {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (state.noteLoadFailed) {
                                        // The note could not be read, so an empty field would falsely read as "no
                                        // note". Offer a retry instead of an editable draft.
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = stringResource(
                                                    Res.string.logger_note_load_failed
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.weight(1f)
                                            )
                                            TextButton(
                                                onClick = onRetryNoteLoad,
                                                enabled = !state.noteSaving
                                            ) {
                                                Text(stringResource(Res.string.logger_note_retry))
                                            }
                                            TextButton(
                                                onClick = onCancelNote,
                                                enabled = !state.noteSaving
                                            ) {
                                                Text(stringResource(Res.string.logger_cancel))
                                            }
                                        }
                                    } else {
                                        OutlinedTextField(
                                            value = state.noteText,
                                            onValueChange = onNoteTextChanged,
                                            label = {
                                                Text(stringResource(Res.string.logger_note_label))
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            maxLines = 4,
                                            supportingText = {
                                                Text(
                                                    text = state.noteText.length.toString() +
                                                        "/$NOTE_MAX_LENGTH"
                                                )
                                            }
                                        )
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Button(
                                                onClick = onSaveNote,
                                                enabled = !state.noteSaving
                                            ) {
                                                Text(stringResource(Res.string.logger_note_save))
                                            }
                                            Button(
                                                onClick = onClearNote,
                                                enabled = !state.noteSaving
                                            ) {
                                                Text(stringResource(Res.string.logger_note_clear))
                                            }
                                            TextButton(
                                                onClick = onCancelNote,
                                                enabled = !state.noteSaving
                                            ) {
                                                Text(stringResource(Res.string.logger_cancel))
                                            }
                                        }
                                        if (state.noteFailed) {
                                            Text(
                                                text = stringResource(
                                                    Res.string.logger_note_failed
                                                ),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            // Shown independently of the editor so a successful save/clear is still confirmed after
                            // the editor closes.
                            if (state.noteSaved) {
                                Text(
                                    text = stringResource(Res.string.logger_note_saved),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL &&
                        state.selectedExerciseId != null
                    ) {
                        item {
                            Column {
                                if (showsTechniqueConsiderations(state.selectedExerciseId)) {
                                    Text(
                                        text = stringResource(
                                            Res.string.logger_technique_considerations
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                FlowRow {
                                    TextButton(
                                        onClick = onManualInstructions,
                                        modifier = Modifier.testTag(
                                            LoggerTestTags.MANUAL_INSTRUCTIONS
                                        )
                                    ) {
                                        Text(stringResource(Res.string.logger_instructions))
                                    }
                                }
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = state.metric == SetMetric.REPETITIONS,
                                    onClick = { onMetricChanged(SetMetric.REPETITIONS) },
                                    label = { Text(stringResource(Res.string.logger_reps_label)) }
                                )
                                FilterChip(
                                    selected = state.metric == SetMetric.DURATION,
                                    onClick = { onMetricChanged(SetMetric.DURATION) },
                                    label = {
                                        Text(stringResource(Res.string.logger_seconds_label))
                                    }
                                )
                                FilterChip(
                                    selected = state.metric == SetMetric.DISTANCE,
                                    onClick = { onMetricChanged(SetMetric.DISTANCE) },
                                    label = {
                                        Text(stringResource(Res.string.logger_distance_label))
                                    }
                                )
                                FilterChip(
                                    selected = state.metric == SetMetric.FORCE,
                                    onClick = { onMetricChanged(SetMetric.FORCE) },
                                    label = { Text(stringResource(Res.string.logger_force_label)) }
                                )
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            // Only the selected metric's field is shown, and only its value is ever submitted, so a
                            // manual set can never record two measurements at once.
                            when (state.metric) {
                                SetMetric.FORCE -> OutlinedTextField(
                                    value = state.forceNewtons,
                                    onValueChange = onForceChanged,
                                    label = {
                                        Text(stringResource(Res.string.logger_force_input_label))
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                SetMetric.DISTANCE -> OutlinedTextField(
                                    value = state.distanceMeters,
                                    onValueChange = onDistanceChanged,
                                    label = {
                                        Text(
                                            stringResource(
                                                Res.string.logger_distance_input_label,
                                                state.distanceUnit.label
                                            )
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag(LoggerTestTags.DISTANCE_INPUT)
                                )
                                SetMetric.DURATION -> OutlinedTextField(
                                    value = state.durationSeconds,
                                    onValueChange = onDurationSecondsChanged,
                                    label = {
                                        Text(stringResource(Res.string.logger_seconds_label))
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                SetMetric.REPETITIONS -> OutlinedTextField(
                                    value = state.reps,
                                    onValueChange = onRepsChanged,
                                    label = { Text(stringResource(Res.string.logger_reps_label)) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL &&
                        state.metric == SetMetric.FORCE
                    ) {
                        item {
                            OutlinedTextField(
                                value = state.deviceName,
                                onValueChange = onDeviceNameChanged,
                                label = {
                                    Text(stringResource(Res.string.logger_device_name_label))
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        item {
                            OutlinedTextField(
                                value = state.deviceRatingKg,
                                onValueChange = onDeviceRatingChanged,
                                label = {
                                    Text(stringResource(Res.string.logger_device_rating_label))
                                },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal,
                                    imeAction = ImeAction.Next
                                ),
                                keyboardActions = KeyboardActions(
                                    onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            if (state.showWeightField) {
                                OutlinedTextField(
                                    value = state.weightInput,
                                    onValueChange = onWeightChanged,
                                    label = {
                                        Text(
                                            stringResource(
                                                Res.string.logger_weight_label,
                                                state.weightUnit.label
                                            )
                                        )
                                    },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Decimal,
                                        imeAction = ImeAction.Next
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onNext = { focusManager.moveFocus(FocusDirection.Down) }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .focusRequester(weightFocusRequester)
                                )
                            } else {
                                TextButton(onClick = onRevealWeight) {
                                    Text(stringResource(Res.string.logger_add_weight))
                                }
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL &&
                        state.availableStations.isNotEmpty()
                    ) {
                        item {
                            StationSelector(
                                stations = state.availableStations,
                                selectedStationId = state.selectedStationId,
                                onStationSelected = onStationSelected
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            TextButton(
                                onClick = onManualLoadingCalculator,
                                modifier = Modifier.testTag(
                                    LoggerLoadingCalculatorTestTags.MANUAL_ACTION
                                )
                            ) {
                                Text(stringResource(Res.string.logger_loading_calculator_open))
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            RirInput(
                                value = state.rir,
                                onValueChange = onRirChanged,
                                onDone = { focusManager.clearFocus() }
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL &&
                        state.selectedExerciseIsUnilateral
                    ) {
                        item {
                            Text(
                                text = stringResource(Res.string.logger_per_hand),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Switch(checked = state.isWarmup, onCheckedChange = onWarmupToggled)
                                Text(stringResource(Res.string.logger_warmup))
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            BackdatedTimeControl(
                                isBackdated = state.isBackdated,
                                performedAtMillis = state.performedAtMillis,
                                utcOffsetMillis = state.utcOffsetMillis,
                                attachesToOpenSession = state.backdatedTargetSession != null,
                                forceNewSession = state.forceNewSession,
                                showFutureError = futureTimeError,
                                onSetTime = {
                                    futureTimeError = false
                                    pendingDateUtcMillis = null
                                    showDatePicker = true
                                },
                                onUseNow = {
                                    futureTimeError = false
                                    onClearBackdated()
                                },
                                onForceNewSessionChanged = onForceNewSessionChanged
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL) {
                        item {
                            Button(
                                onClick = onLog,
                                enabled = state.canLog && !state.manualLogInProgress,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(Res.string.logger_log_button))
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL && state.manualLogFailed) {
                        item {
                            Text(
                                text = stringResource(Res.string.logger_log_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.MANUAL &&
                        state.manualLogRefreshFailed
                    ) {
                        item {
                            Text(
                                text = stringResource(Res.string.logger_log_refresh_failed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.HOME &&
                        (!state.hasActiveWorkout || state.showsTrainingStage)
                    ) {
                        if (state.isGuidedActive) {
                            state.shortRestCoachingExerciseName?.let { storedName ->
                                item {
                                    val name = exerciseDisplayName(
                                        state.shortRestCoachingExerciseId.orEmpty(),
                                        storedName
                                    )
                                    Column {
                                        Text(
                                            stringResource(
                                                Res.string.logger_short_rest_coaching,
                                                name
                                            )
                                        )
                                        TextButton(onClick = onDismissShortRestCoaching) {
                                            Text(
                                                stringResource(
                                                    Res.string.logger_short_rest_dismiss
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            val warmup = state.visibleWarmupView
                            if (warmup != null) {
                                item {
                                    WarmupGuidanceSection(
                                        view = warmup,
                                        checked = state.warmupPreparationChecked,
                                        weightUnit = state.weightUnit,
                                        writeInProgress = state.draftWriteInProgress,
                                        rampWriteFailed = state.warmupRampWriteFailed,
                                        onPreparationToggled = onWarmupPreparationToggled,
                                        onEditPreparation = onEditWarmupPreparation,
                                        onSkipPreparation = onSkipWarmupPreparation,
                                        onRestoreSkipped = onRestoreSkippedWarmupPreparation,
                                        onLogRamp = onLogWarmupRamp,
                                        onEditRamp = onEditWarmupRamp,
                                        onHide = onToggleWarmupGuidance
                                    )
                                }
                            } else if (state.warmupGuidanceHidden &&
                                state.warmupGuidance?.isEmpty == false
                            ) {
                                item {
                                    TextButton(onClick = onToggleWarmupGuidance) {
                                        Text(
                                            stringResource(
                                                Res.string.logger_warmup_guidance_show
                                            )
                                        )
                                    }
                                }
                            }
                            state.guidedProgress?.let { guided ->
                                item {
                                    GuidedWorkoutSection(
                                        guided = guided,
                                        weightUnit = state.weightUnit,
                                        distanceUnit = state.distanceUnit,
                                        exerciseLoadBasis = state.exerciseLoadBasis,
                                        writeFailed = state.guidedSetWriteFailed,
                                        clusterDraftError = state.clusterDraftError,
                                        writeInProgress = state.draftWriteInProgress,
                                        restTimer = state.restTimer,
                                        setTimer = state.setTimer,
                                        setTimerNotice = state.setTimerNotice,
                                        timedEntryIds = state.draftSets
                                            .filter { it.durationSeconds != null }
                                            .mapNotNull { it.occurrenceEntryId }
                                            .toSet(),
                                        onStartSetTimer = { entryId ->
                                            state.draftSets
                                                .firstOrNull { it.occurrenceEntryId == entryId }
                                                ?.let(onStartSetTimer)
                                        },
                                        onStopSetTimer = onStopSetTimer,
                                        onCancelSetTimer = onCancelSetTimer,
                                        onDismissSetTimerNotice = onDismissSetTimerNotice,
                                        restDurationSeconds = state.restDurationSeconds,
                                        restDurationIsOverride = state.restDurationIsOverride,
                                        restDurationIsPairRest = state.restDurationIsPairRest,
                                        restDurationIsSupersetTransition =
                                        state.restDurationIsSupersetTransition,
                                        onRestDurationChanged = onRestDurationChanged,
                                        onResetRestDuration = onResetRestDuration,
                                        onCancelRestTimer = onCancelRestTimer,
                                        onLogSet = onConfirmGuidedSet,
                                        onLogSetNow = onConfirmGuidedSetNow,
                                        startedSetEntryId = state.startedSetEntryId,
                                        frozenEntryIds = state.frozenEntryIds,
                                        onStartSet = onStartGuidedSet,
                                        onEditSet = onEditGuidedSet,
                                        onReplace = onReplaceOccurrenceEntry,
                                        onInstructions = onGuidedInstructions,
                                        onChangeMeasure = onChangeMeasure,
                                        measureChangeEntryIds = state.measureChangeEntryIds,
                                        onLoadingCalculator = onGuidedLoadingCalculator,
                                        expandedEntryIds = guided.exercises
                                            .filter(state::isGuidedEntryExpanded)
                                            .map { it.occurrenceEntryId }
                                            .toSet(),
                                        actionEntryIds = guided.exercises
                                            .filter(state::showsGuidedActions)
                                            .map { it.occurrenceEntryId }
                                            .toSet(),
                                        supersetControlEntryIds = guided.exercises
                                            .filter(state::showsSupersetControls)
                                            .map { it.occurrenceEntryId }
                                            .toSet(),
                                        onToggleExpanded = onToggleGuidedExpanded,
                                        nextEntryId = nextGuidedEntryId,
                                        skippedEntryId = supersetSkippedEntryId,
                                        onSkipTurn = onSkipSupersetTurn,
                                        onResumeTurn = onResumeSupersetTurn,
                                        onUnpair = onUnpairSuperset
                                    )
                                }
                            }
                        } else if (state.draftSets.isNotEmpty()) {
                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = stringResource(Res.string.logger_planned_today),
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    TextButton(
                                        onClick = onConfirmAllDrafts,
                                        enabled = !state.draftWriteInProgress
                                    ) {
                                        Text(stringResource(Res.string.logger_confirm_all))
                                    }
                                }
                                if (state.progressionApplyFailed) {
                                    Text(
                                        text = stringResource(
                                            Res.string.logger_progression_apply_failed
                                        ),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                state.setTimerNotice?.let {
                                    SetTimerNoticeRow(onDismiss = onDismissSetTimerNotice)
                                }
                            }
                            items(state.draftSets) { draft ->
                                val weight = loadWeightText(
                                    draft.loadKind,
                                    draft.weightKg,
                                    state.weightUnit,
                                    state.exerciseLoadBasis[draft.exerciseId]
                                )
                                var expanded by remember(draft) { mutableStateOf(false) }
                                val draftName = exerciseDisplayName(draft.exerciseId, draft.name)
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.fillMaxWidth()) {
                                        Text(
                                            text = when {
                                                draft.forceNewtons != null -> stringResource(
                                                    Res.string.logger_draft_force_line,
                                                    draftName,
                                                    draft.sets,
                                                    stringResource(
                                                        Res.string.logger_force_value,
                                                        formatWeightForDisplay(
                                                            draft.forceNewtons
                                                        )
                                                    )
                                                )

                                                draft.distanceMeters != null -> stringResource(
                                                    Res.string.logger_draft_distance_line,
                                                    draftName,
                                                    draft.sets,
                                                    formatDistance(
                                                        draft.distanceMeters,
                                                        state.distanceUnit
                                                    ),
                                                    weight
                                                )

                                                draft.durationSeconds != null -> stringResource(
                                                    Res.string.logger_draft_timed_line,
                                                    draftName,
                                                    draft.sets,
                                                    draft.durationSeconds,
                                                    weight
                                                )

                                                else -> {
                                                    "$draftName  ${draft.sets} x ${draft.reps} · ~$weight"
                                                }
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            modifier = Modifier
                                                .clickable(
                                                    onClickLabel = stringResource(
                                                        Res.string.logger_instructions
                                                    ),
                                                    role = Role.Button
                                                ) { onDraftInstructions(draft) }
                                                .padding(bottom = 2.dp)
                                        )
                                        draft.device?.takeIf {
                                            draft.forceNewtons != null
                                        }?.let { device ->
                                            Text(
                                                text = deviceAttributionText(device),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        draft.setTargets?.let { targets ->
                                            val rirs = targets.targets.mapNotNull {
                                                it.targetRir
                                            }.distinct()
                                            if (rirs.size == 1) {
                                                val representative = targets.targets.first {
                                                    it.targetRir == rirs.single()
                                                }
                                                representative.equivalentRpe?.let { rpe ->
                                                    Text(
                                                        text = stringResource(
                                                            draftEffortLabel,
                                                            rirs.single(),
                                                            rpe
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall
                                                    )
                                                }
                                            } else if (rirs.size > 1) {
                                                Text(
                                                    text = stringResource(
                                                        draftEffortVariesLabel
                                                    ),
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                            Text(
                                                text = setTargetsSummaryLine(
                                                    targets,
                                                    state.weightUnit,
                                                    state.exerciseLoadBasis[draft.exerciseId]
                                                ),
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        val progression = draft.occurrenceEntryId?.let { entryId ->
                                            state.progressionSuggestions[entryId]
                                        }
                                        if (progression?.canApply == true) {
                                            val ordered = progression.ordered
                                            val suggestionText = if (ordered != null) {
                                                val copy = orderedProgressionCopy(
                                                    suggested = ordered.suggested,
                                                    current = progression.currentOrdered,
                                                    unit = state.weightUnit
                                                )
                                                val loads = copy.loads
                                                if (loads == null) {
                                                    stringResource(
                                                        progressionOrderedLabel,
                                                        copy.sets,
                                                        copy.reps
                                                    )
                                                } else {
                                                    stringResource(
                                                        progressionOrderedLoadLabel,
                                                        copy.sets,
                                                        copy.reps,
                                                        loads
                                                    )
                                                }
                                            } else {
                                                stringResource(
                                                    Res.string.logger_progression_suggested,
                                                    draft.sets,
                                                    progression.suggestedReps ?: draft.reps ?: 0,
                                                    loadWeightText(
                                                        draft.loadKind,
                                                        progression.suggestedLoadKg
                                                            ?: draft.weightKg,
                                                        state.weightUnit,
                                                        state.exerciseLoadBasis[draft.exerciseId]
                                                    )
                                                )
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = suggestionText,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                val entryId = draft.occurrenceEntryId
                                                if (entryId != null) {
                                                    val applyFor = stringResource(
                                                        Res.string.logger_progression_apply_for,
                                                        draftName
                                                    )
                                                    TextButton(
                                                        onClick = {
                                                            onApplyProgressionSuggestion(
                                                                entryId
                                                            )
                                                        },
                                                        enabled =
                                                        state.progressionApplyEntryId ==
                                                            null,
                                                        modifier = Modifier.semantics {
                                                            contentDescription = applyFor
                                                        }
                                                    ) {
                                                        Text(
                                                            stringResource(
                                                                Res.string.logger_progression_apply
                                                            )
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        TargetExplanationDisclosure(
                                            key = draft.occurrenceEntryId ?: draft.exerciseId,
                                            explanation = draft.explanation,
                                            weightUnit = state.weightUnit
                                        )
                                        if (draft.cluster != null) {
                                            state.clusterDraftError?.let { error ->
                                                Text(
                                                    text = clusterDraftErrorMessage(error),
                                                    color = MaterialTheme.colorScheme.error,
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                            }
                                        }
                                    }
                                    if (showsTechniqueConsiderations(draft.exerciseId)) {
                                        Text(
                                            text = stringResource(
                                                Res.string.logger_technique_considerations
                                            ),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    state.setTimer
                                        ?.takeIf { timer ->
                                            timer.phase != SetTimerPhase.CONFIRMING &&
                                                timer.draft.sameSlotAs(draft)
                                        }
                                        ?.let { timer ->
                                            SetTimerControls(
                                                timer = timer,
                                                onStop = onStopSetTimer,
                                                onCancel = onCancelSetTimer
                                            )
                                        }
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Button(
                                            onClick = { onConfirmDraft(draft) },
                                            enabled = !state.draftWriteInProgress
                                        ) {
                                            Text(stringResource(Res.string.logger_confirm))
                                        }
                                        if (draft.durationSeconds != null &&
                                            state.setTimer?.draft?.sameSlotAs(draft) != true
                                        ) {
                                            TextButton(
                                                onClick = { onStartSetTimer(draft) },
                                                enabled = !state.draftWriteInProgress
                                            ) {
                                                Text(
                                                    stringResource(
                                                        Res.string.logger_set_timer_start
                                                    )
                                                )
                                            }
                                        }
                                        TextButton(onClick = { onDismissDraft(draft) }) {
                                            Text(stringResource(Res.string.logger_dismiss))
                                        }
                                        TextButton(
                                            onClick = { onDraftInstructions(draft) },
                                            modifier = Modifier.testTag(
                                                LoggerTestTags.draftInstructions(draft)
                                            )
                                        ) {
                                            Text(stringResource(Res.string.logger_instructions))
                                        }
                                        if (loggerLoadingTargetEligible(
                                                draft.loadKind,
                                                draft.weightKg
                                            )
                                        ) {
                                            TextButton(
                                                onClick = { onDraftLoadingCalculator(draft) },
                                                modifier = Modifier.testTag(
                                                    LoggerLoadingCalculatorTestTags.draftAction(
                                                        draft.occurrenceEntryId?.toString()
                                                            ?: draft.exerciseId
                                                    )
                                                )
                                            ) {
                                                Text(
                                                    stringResource(
                                                        Res.string.logger_loading_calculator_action
                                                    )
                                                )
                                            }
                                        }
                                        Box {
                                            TextButton(onClick = { expanded = true }) {
                                                Text(
                                                    stringResource(
                                                        Res.string.logger_draft_more_options
                                                    )
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = expanded,
                                                onDismissRequest = { expanded = false }
                                            ) {
                                                draft.occurrenceEntryId?.let { entryId ->
                                                    if (state.canReplaceEntry(entryId)) {
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(
                                                                    stringResource(
                                                                        Res.string.logger_replace
                                                                    )
                                                                )
                                                            },
                                                            enabled = !state.draftWriteInProgress,
                                                            onClick = {
                                                                expanded = false
                                                                onReplaceOccurrenceEntry(
                                                                    entryId
                                                                )
                                                            }
                                                        )
                                                    }
                                                }
                                                DropdownMenuItem(
                                                    text = {
                                                        Text(
                                                            stringResource(
                                                                Res.string.logger_draft_edit
                                                            )
                                                        )
                                                    },
                                                    onClick = {
                                                        expanded = false
                                                        onEditDraft(draft)
                                                    }
                                                )
                                                draft.occurrenceEntryId?.let { entryId ->
                                                    if (entryId in
                                                        state.measureChangeEntryIds
                                                    ) {
                                                        DropdownMenuItem(
                                                            text = {
                                                                Text(measureChangeLabel)
                                                            },
                                                            enabled = !state.draftWriteInProgress,
                                                            onClick = {
                                                                expanded = false
                                                                onChangeMeasure(entryId)
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (state.draftWriteRetries.isNotEmpty()) {
                            item {
                                Text(
                                    text = stringResource(
                                        if (state.draftWriteRetries.any { it.anyRecorded }) {
                                            Res.string.logger_draft_write_partial
                                        } else {
                                            Res.string.logger_draft_write_none
                                        }
                                    ),
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        item(key = "training_tools") {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = stringResource(Res.string.logger_training_tools),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                TextButton(onClick = onOpenManual) {
                                    Text(stringResource(Res.string.logger_manual_title))
                                }
                                TextButton(onClick = onOpenHistory) {
                                    Text(stringResource(Res.string.logger_history_open))
                                }
                                TextButton(onClick = onOpenProgress) {
                                    Text(stringResource(Res.string.logger_progress_open))
                                }
                                TextButton(onClick = onOpenCardio) {
                                    Text(stringResource(Res.string.logger_cardio_open))
                                }
                            }
                        }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        item {
                            Text(
                                text = stringResource(Res.string.logger_recent),
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                    }
                    if (presentation == LoggerPresentation.HOME) {
                        val groups = groupRecentSets(state.recentSets, state.activeSession?.id)
                        val recentRow: @Composable (LoggedSetRow) -> Unit = { row ->
                            Column {
                                val unit = state.weightUnit
                                val weight = loadWeightText(row.loadKind, row.weightKg, unit)
                                val warmupSuffix = if (row.isWarmup) {
                                    " " + stringResource(Res.string.logger_warmup_suffix)
                                } else {
                                    ""
                                }
                                // A cluster row shows the parent's own measurement plus the cluster's kind and
                                // segment count. Its segments are never listed as extra sets or compared to them.
                                val clusterSuffix = row.cluster?.let { cluster ->
                                    " · " + clusterKindLabel(cluster.kind) + " · " +
                                        pluralStringResource(
                                            Res.plurals.logger_cluster_segment_count,
                                            cluster.performedSegments,
                                            cluster.performedSegments
                                        )
                                } ?: ""
                                val weekDay = if (row.weekNumber != null && row.dayIndex != null) {
                                    " · " + stringResource(
                                        Res.string.logger_set_week_day,
                                        row.weekNumber,
                                        row.dayIndex + 1
                                    )
                                } else {
                                    ""
                                }
                                val measurement = when {
                                    row.forceNewtons != null -> stringResource(
                                        Res.string.logger_history_set_force_line,
                                        stringResource(
                                            Res.string.logger_force_value,
                                            formatWeightForDisplay(row.forceNewtons)
                                        )
                                    )

                                    row.distanceMeters != null -> stringResource(
                                        Res.string.logger_history_set_distance_line,
                                        formatDistance(row.distanceMeters, state.distanceUnit),
                                        weight
                                    )

                                    row.durationSeconds != null -> stringResource(
                                        Res.string.logger_history_set_duration_line,
                                        row.durationSeconds,
                                        weight
                                    )

                                    row.reps != null -> stringResource(
                                        Res.string.logger_history_set_line,
                                        row.reps,
                                        weight
                                    )

                                    else -> weight
                                }
                                val line =
                                    "${exerciseDisplayName(row.exerciseId, row.exerciseName)}  " +
                                        "$measurement$warmupSuffix$weekDay$clusterSuffix"
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable(role = Role.Button) {
                                        onRecentSetSelected(row)
                                    }
                                ) {
                                    Text(
                                        text = line,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { onEditLoggedSet(row) }
                                    ) {
                                        Text(stringResource(Res.string.logger_edit_set))
                                    }
                                    TextButton(onClick = { pendingDeleteSetId = row.id }) {
                                        Text(stringResource(Res.string.logger_delete_set))
                                    }
                                }
                                row.device?.takeIf { row.forceNewtons != null }?.let { device ->
                                    Text(
                                        text = deviceAttributionText(device),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        if (groups.current.isEmpty()) {
                            item {
                                Text(
                                    text = stringResource(
                                        Res.string.logger_recent_none_this_session
                                    ),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        items(groups.current, key = { it.id }) { row -> recentRow(row) }
                        if (groups.last.isNotEmpty()) {
                            item {
                                TextButton(
                                    onClick = { lastSessionExpanded = !lastSessionExpanded }
                                ) {
                                    Text(
                                        stringResource(
                                            if (lastSessionExpanded) {
                                                Res.string.logger_last_session_hide
                                            } else {
                                                Res.string.logger_last_session_show
                                            },
                                            isoLocalDateTime(
                                                groups.last.first().performedAtMillis,
                                                state.utcOffsetMillis
                                            ).substringBefore(' '),
                                            groups.last.size
                                        )
                                    )
                                }
                            }
                            if (lastSessionExpanded) {
                                items(groups.last, key = { it.id }) { row -> recentRow(row) }
                            }
                        }
                        item {
                            TextButton(onClick = onOpenHistory) {
                                Text(stringResource(Res.string.logger_recent_see_all))
                            }
                        }
                    }
                }
            }
        }
    }

    val backdatedAnchor = state.performedAtMillis ?: nowMillis()
    val pickerAnchor = backdatedAnchor
    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = pendingDateUtcMillis
                ?: localDateStartOfDayUtcMillis(pickerAnchor, state.utcOffsetMillis)
        )
        DatePickerDialog(
            onDismissRequest = {
                showDatePicker = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selected ->
                            pendingDateUtcMillis = selected
                            showDatePicker = false
                            showTimePicker = true
                        }
                    }
                ) {
                    Text(stringResource(Res.string.logger_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDatePicker = false
                    }
                ) {
                    Text(stringResource(Res.string.logger_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
    if (showTimePicker) {
        val anchorParts = localDateTimeParts(pickerAnchor, state.utcOffsetMillis)
        val timePickerState = rememberTimePickerState(
            initialHour = anchorParts.hour,
            initialMinute = anchorParts.minute,
            is24Hour = true
        )
        TimePickerDialog(
            onDismissRequest = {
                showTimePicker = false
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingDateUtcMillis?.let { date ->
                            futureTimeError = !onBackdatedDateTimePicked(
                                date,
                                timePickerState.hour,
                                timePickerState.minute
                            )
                        }
                        showTimePicker = false
                    }
                ) {
                    Text(stringResource(Res.string.logger_confirm))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showTimePicker = false
                    }
                ) {
                    Text(stringResource(Res.string.logger_cancel))
                }
            },
            title = { Text(stringResource(Res.string.logger_pick_time_title)) }
        ) {
            TimePicker(state = timePickerState)
        }
    }
    state.loggedSetEdit?.let { edit ->
        LoggedSetEditDialog(
            edit = edit,
            saving = state.savingLoggedSet,
            failed = state.loggedSetEditFailed,
            utcOffsetMillis = state.utcOffsetMillis,
            nowMillis = nowMillis,
            onRepsChanged = onLoggedSetRepsChanged,
            onDurationChanged = onLoggedSetDurationChanged,
            onDistanceChanged = onLoggedSetDistanceChanged,
            onForceChanged = onLoggedSetForceChanged,
            onDeviceNameChanged = onLoggedSetDeviceNameChanged,
            onDeviceRatingChanged = onLoggedSetDeviceRatingChanged,
            onMetricChanged = onLoggedSetMetricChanged,
            onWeightChanged = onLoggedSetWeightChanged,
            onRirChanged = onLoggedSetRirChanged,
            onClusterRepsChanged = onLoggedSetClusterRepsChanged,
            onClusterWeightChanged = onLoggedSetClusterWeightChanged,
            onClusterRirChanged = onLoggedSetClusterRirChanged,
            onTimeChanged = onLoggedSetTimeChanged,
            onCancel = onCancelLoggedSetEdit,
            onSave = onSaveLoggedSetEdit
        )
    }
    state.warmupEditor?.let { editor ->
        WarmupGuidanceEditorDialog(
            editor = editor,
            // The editor's frozen unit keeps the label, the typed value and the ceiling consistent.
            weightUnit = editor.weightUnit,
            onRepsChanged = onWarmupEditorRepsChanged,
            onDurationChanged = onWarmupEditorDurationChanged,
            onWeightChanged = onWarmupEditorWeightChanged,
            onReset = onResetWarmupEditor,
            onCancel = onCancelWarmupEditor,
            onSave = onSaveWarmupEditor
        )
    }
    state.measureChange?.let { dialog ->
        AlertDialog(
            onDismissRequest = onDismissMeasureChange,
            title = {
                Text(
                    stringResource(
                        Res.string.logger_measure_change_for,
                        exerciseDisplayName(dialog.exerciseId, dialog.exerciseName)
                    )
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.logger_measure_change_explanation))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = dialog.metric == SetMetric.REPETITIONS,
                            onClick = { onMeasureMetricSelected(SetMetric.REPETITIONS) },
                            label = { Text(stringResource(Res.string.logger_reps_label)) },
                            enabled = !dialog.applying
                        )
                        FilterChip(
                            selected = dialog.metric == SetMetric.DURATION,
                            onClick = { onMeasureMetricSelected(SetMetric.DURATION) },
                            label = { Text(stringResource(Res.string.logger_seconds_label)) },
                            enabled = !dialog.applying
                        )
                        FilterChip(
                            selected = dialog.metric == SetMetric.DISTANCE,
                            onClick = { onMeasureMetricSelected(SetMetric.DISTANCE) },
                            label = { Text(stringResource(Res.string.logger_distance_label)) },
                            enabled = !dialog.applying
                        )
                        FilterChip(
                            selected = dialog.metric == SetMetric.FORCE,
                            onClick = { onMeasureMetricSelected(SetMetric.FORCE) },
                            label = { Text(stringResource(Res.string.logger_force_label)) },
                            enabled = !dialog.applying
                        )
                    }
                    OutlinedTextField(
                        value = dialog.value,
                        onValueChange = onMeasureValueChanged,
                        label = { Text(stringResource(dialog.metric.measureLabel())) },
                        singleLine = true,
                        enabled = !dialog.applying,
                        isError = dialog.invalidValue || dialog.error != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = if (dialog.metric == SetMetric.FORCE) {
                                KeyboardType.Decimal
                            } else {
                                KeyboardType.Number
                            }
                        )
                    )
                    if (dialog.invalidValue) {
                        Text(
                            text = stringResource(Res.string.logger_measure_change_invalid),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    dialog.error?.let { message ->
                        Text(
                            text = message.text(),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onApplyMeasureChange, enabled = !dialog.applying) {
                    Text(stringResource(Res.string.logger_progression_apply))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissMeasureChange, enabled = !dialog.applying) {
                    Text(stringResource(Res.string.logger_cancel))
                }
            }
        )
    }
    state.legacyResolution?.let { resolution ->
        val draft = resolution.current.draft
        val recorded = draft.weightKg
            ?.let {
                formatWeightForDisplay(state.weightUnit.kilogramsToDisplay(it)) +
                    " " + state.weightUnit.label
            }
            ?: stringResource(Res.string.logger_weight_none)
        AlertDialog(
            onDismissRequest = onDismissLegacyResolution,
            title = { Text(stringResource(Res.string.logger_load_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        Res.string.logger_load_confirm_body,
                        exerciseDisplayName(draft.exerciseId, draft.name),
                        recorded
                    )
                )
            },
            confirmButton = {
                if (resolution.current.canBeExternal) {
                    TextButton(onClick = onResolveLegacyAsExternal) {
                        Text(stringResource(Res.string.logger_load_use_external))
                    }
                } else {
                    TextButton(onClick = onResolveLegacyAsBodyweight) {
                        Text(stringResource(Res.string.logger_load_use_bodyweight))
                    }
                }
            },
            dismissButton = {
                Row {
                    if (resolution.current.canBeExternal) {
                        TextButton(onClick = onResolveLegacyAsBodyweight) {
                            Text(stringResource(Res.string.logger_load_use_bodyweight))
                        }
                    }
                    TextButton(onClick = onDismissLegacyResolution) {
                        Text(stringResource(Res.string.logger_cancel))
                    }
                }
            }
        )
    }

    if (state.legacyResolution == null) {
        state.draftEdit?.let { edit ->
            val capability = edit.draft.loadCapability
            DraftEditDialog(
                edit = edit,
                // The label follows the unit the editor captured, exactly as its parser does, so a
                // preference change never relabels the same digits as another unit.
                weightUnit = edit.weightUnit,
                utcOffsetMillis = state.utcOffsetMillis,
                nowMillis = nowMillis(),
                canRevealWeight = capability == ExerciseLoadCapability.BODYWEIGHT_ADDABLE,
                // A force reading is load-free, so its editor never offers a weight field.
                showWeight = !edit.isForce &&
                    when (capability) {
                        ExerciseLoadCapability.BODYWEIGHT_ONLY -> false
                        ExerciseLoadCapability.BODYWEIGHT_ADDABLE -> edit.weightRevealed
                        else -> true
                    },
                // A guided draft's editor only applies values to the pending set; logging is separate.
                // The completion sheet is the exception: it logs the started set with these values.
                appliesOnly = state.isGuidedActive &&
                    edit.draft.occurrenceEntryId != null &&
                    !edit.logsLiveSet,
                saving = if (edit.logsLiveSet) {
                    state.draftWriteInProgress
                } else {
                    state.guidedTargetsSaving
                },
                failed = state.guidedTargetsFailed && !edit.logsLiveSet,
                liveSetFailed = state.guidedSetWriteFailed && edit.logsLiveSet,
                clusterDraftError = state.clusterDraftError,
                onRepsChanged = onDraftRepsChanged,
                onDurationSecondsChanged = onDraftDurationSecondsChanged,
                onDraftDistanceChanged = onDraftDistanceChanged,
                onDraftForceChanged = onDraftForceChanged,
                onDraftDeviceNameChanged = onDraftDeviceNameChanged,
                onDraftDeviceRatingChanged = onDraftDeviceRatingChanged,
                onWeightChanged = onDraftWeightChanged,
                onRirChanged = onDraftRirChanged,
                onSegmentRepsChanged = onDraftSegmentRepsChanged,
                onSegmentWeightChanged = onDraftSegmentWeightChanged,
                onRevealWeight = onDraftWeightRevealed,
                onTimeChanged = onDraftPerformedAtChanged,
                onCancel = onCancelDraftEdit,
                onReset = onResetDraftEdit,
                onConfirm = onConfirmDraftEdit
            )
        }
    }
    state.missingLoadPrompt?.let { draft ->
        AlertDialog(
            onDismissRequest = onCancelMissingLoadPrompt,
            title = { Text(stringResource(Res.string.logger_draft_load_prompt_title)) },
            text = {
                Text(
                    stringResource(
                        Res.string.logger_draft_load_prompt_body,
                        exerciseDisplayName(draft.exerciseId, draft.name)
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = onUseLastLoggedLoad) {
                    Text(stringResource(Res.string.logger_draft_load_use_last))
                }
            },
            dismissButton = {
                Column {
                    TextButton(onClick = onEnterMissingLoad) {
                        Text(stringResource(Res.string.logger_draft_load_enter))
                    }
                    TextButton(onClick = onLogMissingLoadWithoutWeight) {
                        Text(stringResource(Res.string.logger_draft_load_without))
                    }
                    TextButton(onClick = onCancelMissingLoadPrompt) {
                        Text(stringResource(Res.string.logger_cancel))
                    }
                }
            }
        )
    }
    if (loadingCalculator.open) {
        LoggerLoadingCalculatorDialog(
            state = loadingCalculator,
            onKindChanged = onLoadingCalculatorKindChanged,
            onEquipmentSelected = onLoadingCalculatorEquipmentSelected,
            onTargetChanged = onLoadingCalculatorTargetChanged,
            onRun = onRunLoadingCalculator,
            onDismiss = onDismissLoadingCalculator
        )
    }
}

/** The shared label for a performed cluster's training form. */
@Composable
internal fun clusterKindLabel(kind: ClusterKind): String = stringResource(
    when (kind) {
        ClusterKind.DROP_SET -> Res.string.logger_cluster_kind_drop_set
        ClusterKind.REST_PAUSE -> Res.string.logger_cluster_kind_rest_pause
    }
)

/** One message per refused cluster draft, so the reason is never a generic write failure. */
@Composable
internal fun clusterDraftErrorMessage(error: ClusterDraftError): String = stringResource(
    when (error) {
        ClusterDraftError.MISSING_SEGMENT -> Res.string.logger_cluster_draft_error_missing_segment
        ClusterDraftError.NON_POSITIVE_SEGMENT ->
            Res.string.logger_cluster_draft_error_non_positive_segment
        ClusterDraftError.INVALID_CLUSTER -> Res.string.logger_cluster_draft_error_invalid_cluster
    }
)

/** A force set's descriptive device identity; its rating is never shown as load or force. */
@Composable
internal fun deviceAttributionText(device: DeviceAttribution): String =
    device.ratingKg?.let { rating ->
        stringResource(
            Res.string.logger_device_attributed_rated,
            device.name,
            formatWeightForDisplay(rating)
        )
    } ?: stringResource(Res.string.logger_device_attributed, device.name)

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun DraftEditDialog(
    edit: DraftEdit,
    weightUnit: WeightUnit,
    utcOffsetMillis: Long,
    nowMillis: Long,
    canRevealWeight: Boolean,
    showWeight: Boolean,
    appliesOnly: Boolean,
    saving: Boolean,
    failed: Boolean,
    liveSetFailed: Boolean,
    clusterDraftError: ClusterDraftError?,
    onRepsChanged: (String) -> Unit,
    onDurationSecondsChanged: (String) -> Unit,
    onDraftDistanceChanged: (String) -> Unit,
    onDraftForceChanged: (String) -> Unit,
    onDraftDeviceNameChanged: (String) -> Unit,
    onDraftDeviceRatingChanged: (String) -> Unit,
    onWeightChanged: (String) -> Unit,
    onRirChanged: (String) -> Unit,
    onSegmentRepsChanged: (Int, String) -> Unit,
    onSegmentWeightChanged: (Int, String) -> Unit,
    onRevealWeight: () -> Unit,
    onTimeChanged: (Long?) -> Boolean,
    onCancel: () -> Unit,
    onReset: () -> Unit,
    onConfirm: () -> Unit
) {
    var showDate by rememberSaveable { mutableStateOf(false) }
    var showTime by rememberSaveable { mutableStateOf(false) }
    var date by rememberSaveable { mutableStateOf<Long?>(null) }
    var timeError by rememberSaveable { mutableStateOf(false) }
    val anchor = edit.performedAtMillis ?: nowMillis
    AlertDialog(
        onDismissRequest = { if (!saving) onCancel() },
        // A tap outside must not throw away typed values; Cancel and back stay explicit.
        properties = DialogProperties(dismissOnClickOutside = false),
        title = {
            Text(
                stringResource(
                    if (edit.logsLiveSet) {
                        Res.string.logger_live_set_title
                    } else {
                        Res.string.logger_draft_edit_title
                    },
                    exerciseDisplayName(edit.draft.exerciseId, edit.draft.name)
                )
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (appliesOnly) {
                    Text(stringResource(Res.string.logger_guided_edit_remaining_note))
                }
                if (edit.logsLiveSet) {
                    Text(stringResource(Res.string.logger_live_set_note))
                }
                if (failed) {
                    Text(
                        stringResource(Res.string.logger_guided_edit_failed),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (liveSetFailed) {
                    Text(
                        stringResource(Res.string.logger_guided_set_failed),
                        color = MaterialTheme.colorScheme.error
                    )
                }
                // Only the draft's frozen measure is shown and submitted, so a force draft edits its
                // newtons, a distance draft its distance, a timed draft its seconds and a counted
                // draft its repetitions.
                when {
                    edit.isForce -> OutlinedTextField(
                        value = edit.forceNewtons,
                        onValueChange = onDraftForceChanged,
                        label = { Text(stringResource(Res.string.logger_force_input_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    edit.isDistance -> OutlinedTextField(
                        value = edit.distanceMeters,
                        onValueChange = onDraftDistanceChanged,
                        label = {
                            Text(
                                stringResource(
                                    Res.string.logger_distance_input_label,
                                    edit.distanceUnit.label
                                )
                            )
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                    edit.isTimed -> OutlinedTextField(
                        value = edit.durationSeconds,
                        onValueChange = onDurationSecondsChanged,
                        label = { Text(stringResource(Res.string.logger_seconds_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    else -> OutlinedTextField(
                        value = edit.reps,
                        onValueChange = onRepsChanged,
                        label = { Text(stringResource(Res.string.logger_reps_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                }
                if (edit.isForce) {
                    // A force reading is load-free; its optional device is descriptive identity only.
                    OutlinedTextField(
                        value = edit.deviceName,
                        onValueChange = onDraftDeviceNameChanged,
                        label = { Text(stringResource(Res.string.logger_device_name_label)) },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = edit.deviceRatingKg,
                        onValueChange = onDraftDeviceRatingChanged,
                        label = { Text(stringResource(Res.string.logger_device_rating_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                } else if (showWeight) {
                    OutlinedTextField(
                        value = edit.weightInput,
                        onValueChange = onWeightChanged,
                        label = {
                            Text(stringResource(Res.string.logger_weight_label, weightUnit.label))
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true
                    )
                } else {
                    Text(stringResource(Res.string.logger_load_bodyweight))
                    if (canRevealWeight) {
                        TextButton(onClick = onRevealWeight) {
                            Text(stringResource(Res.string.logger_add_weight))
                        }
                    }
                }
                RirInput(
                    value = edit.rir,
                    onValueChange = onRirChanged
                )
                edit.draft.cluster?.let {
                    // Segment 1 is the fields above; a cluster's later segments are recorded beside
                    // this set, never as extra drafts or extra sets.
                    Text(
                        text = stringResource(Res.string.logger_draft_cluster_segments_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    edit.laterSegments.forEachIndexed { index, segment ->
                        val position = index + 2
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = segment.reps,
                                onValueChange = { value -> onSegmentRepsChanged(index, value) },
                                label = {
                                    Text(
                                        stringResource(
                                            Res.string.logger_draft_cluster_segment_reps,
                                            position
                                        )
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Number
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = segment.weightInput,
                                onValueChange = { value -> onSegmentWeightChanged(index, value) },
                                label = {
                                    Text(
                                        stringResource(
                                            Res.string.logger_draft_cluster_segment_weight,
                                            position,
                                            weightUnit.label
                                        )
                                    )
                                },
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Decimal
                                ),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    clusterDraftError?.let { error ->
                        Text(
                            text = clusterDraftErrorMessage(error),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                // The completion sheet logs at the moment the set was marked complete.
                if (!edit.logsLiveSet) {
                    TextButton(onClick = {
                        showDate = true
                        timeError = false
                    }) {
                        Text(stringResource(Res.string.logger_set_time))
                    }
                    TextButton(onClick = {
                        timeError = false
                        onTimeChanged(null)
                    }) {
                        Text(stringResource(Res.string.logger_use_now))
                    }
                    if (timeError) Text(stringResource(Res.string.logger_future_time_error))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                enabled = edit.enteredMetricIsPositive && edit.deviceIsValid && !saving
            ) {
                Text(
                    stringResource(
                        when {
                            edit.logsLiveSet -> Res.string.logger_set_timer_log_set
                            appliesOnly -> Res.string.logger_draft_edit_apply
                            else -> Res.string.logger_confirm
                        }
                    )
                )
            }
        },
        dismissButton = {
            Row {
                if (!edit.logsLiveSet) {
                    TextButton(onClick = onReset, enabled = !saving) {
                        Text(stringResource(Res.string.logger_draft_reset))
                    }
                }
                TextButton(onClick = onCancel, enabled = !saving) {
                    Text(stringResource(Res.string.logger_cancel))
                }
            }
        }
    )
    if (showDate) {
        val picker = rememberDatePickerState(
            initialSelectedDateMillis =
            date ?: localDateStartOfDayUtcMillis(anchor, utcOffsetMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    date = picker.selectedDateMillis
                    showDate = false
                    showTime =
                        true
                }) {
                    Text(stringResource(Res.string.logger_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDate = false
                }) { Text(stringResource(Res.string.logger_cancel)) }
            }
        ) { DatePicker(state = picker) }
    }
    if (showTime) {
        val parts = localDateTimeParts(anchor, utcOffsetMillis)
        val picker =
            rememberTimePickerState(
                initialHour = parts.hour,
                initialMinute = parts.minute,
                is24Hour = true
            )
        TimePickerDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = {
                    val selectedDate = date
                    if (selectedDate != null) {
                        val picked =
                            pickedLocalDateTimeToEpochMillis(
                                selectedDate,
                                picker.hour,
                                picker.minute,
                                utcOffsetMillis
                            )
                        timeError = !onTimeChanged(picked)
                    }
                    showTime = false
                }) { Text(stringResource(Res.string.logger_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    showTime = false
                }) { Text(stringResource(Res.string.logger_cancel)) }
            },
            title = { Text(stringResource(Res.string.logger_pick_time_title)) }
        ) { TimePicker(state = picker) }
    }
}

/**
 * What produced this frozen target, with the recorded facts behind a disclosure. A slot with no
 * record — a replacement, an edit, or a manual routine — says nothing rather than implying a reason
 * was lost.
 */
@Composable
private fun TargetExplanationDisclosure(
    key: Any,
    explanation: ExerciseTargetExplanation?,
    weightUnit: WeightUnit
) {
    val view = explanation?.toExplanationView() ?: return
    var expanded by remember(key) { mutableStateOf(false) }
    Text(
        text = stringResource(view.summary.labelResource()),
        style = MaterialTheme.typography.bodySmall
    )
    if (view.lines.isNotEmpty()) {
        TextButton(onClick = { expanded = !expanded }) {
            Text(
                stringResource(
                    if (expanded) {
                        Res.string.logger_explanation_hide_details
                    } else {
                        Res.string.logger_explanation_details
                    }
                )
            )
        }
    }
    if (expanded) {
        view.lines.forEach { line ->
            Text(
                text = explanationLineText(line, weightUnit),
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** The label alone for a qualitative fact, or "label: value" when the fact recorded a number. */
@Composable
private fun explanationLineText(line: TargetExplanationLine, weightUnit: WeightUnit): String {
    val label = stringResource(line.reason.labelResource())
    val value = line.value
    if (value == null) return label
    val rendered = when (line.valueKind) {
        TargetExplanationValueKind.KILOGRAMS -> stringResource(
            Res.string.logger_explanation_kilograms,
            formatWeightForDisplay(weightUnit.kilogramsToDisplay(value)),
            weightUnit.label
        )
        TargetExplanationValueKind.PERCENT -> formatWeightForDisplay(value * 100.0) + "%"
        else -> formatWeightForDisplay(value)
    }
    return stringResource(Res.string.logger_explanation_line, label, rendered)
}

private fun TargetExplanationReason.labelResource(): StringResource = when (this) {
    TargetExplanationReason.SUMMARY_AI_PROPOSAL -> Res.string.logger_explanation_summary_ai
    TargetExplanationReason.SUMMARY_CALCULATED -> Res.string.logger_explanation_summary_calculated
    TargetExplanationReason.SUMMARY_SETS_ONLY -> Res.string.logger_explanation_summary_sets_only
    TargetExplanationReason.SUMMARY_UNAVAILABLE_NOT_LOAD_TRACKED ->
        Res.string.logger_explanation_unavailable_not_load_tracked
    TargetExplanationReason.SUMMARY_UNAVAILABLE_INSUFFICIENT_EVIDENCE ->
        Res.string.logger_explanation_unavailable_insufficient_evidence
    TargetExplanationReason.SUMMARY_UNAVAILABLE_AI_NOT_SHARED ->
        Res.string.logger_explanation_unavailable_ai_not_shared
    TargetExplanationReason.SUMMARY_UNAVAILABLE_AI_OMITTED ->
        Res.string.logger_explanation_unavailable_ai_omitted
    TargetExplanationReason.SUMMARY_UNAVAILABLE_AI_REJECTED ->
        Res.string.logger_explanation_unavailable_ai_rejected
    TargetExplanationReason.BASELINE_RECENT_ESTIMATE ->
        Res.string.logger_explanation_baseline_recent_estimate
    TargetExplanationReason.BASELINE_MANUAL_FLOOR ->
        Res.string.logger_explanation_baseline_manual_floor
    TargetExplanationReason.BASELINE_QUALIFYING_SETS ->
        Res.string.logger_explanation_baseline_qualifying_sets
    TargetExplanationReason.BASELINE_EFFECTIVE -> Res.string.logger_explanation_baseline_effective
    TargetExplanationReason.PROGRESSION_APPLIED ->
        Res.string.logger_explanation_progression_applied
    TargetExplanationReason.PROGRESSION_DELTA -> Res.string.logger_explanation_progression_delta
    TargetExplanationReason.PROGRESSION_SUCCESS_STREAK_SIZE ->
        Res.string.logger_explanation_progression_success_streak_size
    TargetExplanationReason.PROGRESSION_FAILURE_STREAK_SIZE ->
        Res.string.logger_explanation_progression_failure_streak_size
    TargetExplanationReason.PROGRESSION_NONE_NO_STREAK ->
        Res.string.logger_explanation_progression_none_no_streak
    TargetExplanationReason.PROGRESSION_HELD_AFTER_MISSES ->
        Res.string.logger_explanation_progression_held_after_misses
    TargetExplanationReason.PROGRESSION_NONE_NO_PRESCRIPTION ->
        Res.string.logger_explanation_progression_none_no_prescription
    TargetExplanationReason.PROGRESSION_PAUSED_DELOAD ->
        Res.string.logger_explanation_progression_paused_deload
    TargetExplanationReason.CONVERSION_REPS -> Res.string.logger_explanation_conversion_reps
    TargetExplanationReason.CONVERSION_DELOAD_SCALE ->
        Res.string.logger_explanation_conversion_deload_scale
    TargetExplanationReason.CONVERSION_INTENSITY ->
        Res.string.logger_explanation_conversion_intensity
    TargetExplanationReason.CONVERSION_ROUNDED_TO ->
        Res.string.logger_explanation_conversion_rounded_to
    TargetExplanationReason.CONVERSION_BEFORE_CEILING ->
        Res.string.logger_explanation_conversion_before_ceiling
    TargetExplanationReason.CONVERSION_CEILING -> Res.string.logger_explanation_conversion_ceiling
    TargetExplanationReason.CONVERSION_CEILING_BINDS ->
        Res.string.logger_explanation_conversion_ceiling_binds
    TargetExplanationReason.AI_PROPOSED -> Res.string.logger_explanation_ai_proposed
    TargetExplanationReason.AI_ACCEPTED -> Res.string.logger_explanation_ai_accepted
    TargetExplanationReason.AI_NOT_ACCEPTED -> Res.string.logger_explanation_ai_not_accepted
    TargetExplanationReason.AI_BOUNDED_BY_PROGRESSION ->
        Res.string.logger_explanation_ai_bounded_by_progression
    TargetExplanationReason.AI_CAPPED_BY_EQUIPMENT ->
        Res.string.logger_explanation_ai_capped_by_equipment
    TargetExplanationReason.AI_EQUIPMENT_CEILING ->
        Res.string.logger_explanation_ai_equipment_ceiling
    TargetExplanationReason.AI_CEILING_NOT_BINDING ->
        Res.string.logger_explanation_ai_ceiling_not_binding
    TargetExplanationReason.AI_DELOAD_SCALE -> Res.string.logger_explanation_ai_deload_scale
    TargetExplanationReason.AI_DELOAD_SCALED -> Res.string.logger_explanation_ai_deload_scaled
    TargetExplanationReason.SETS_BASE -> Res.string.logger_explanation_sets_base
    TargetExplanationReason.SETS_DELOAD_SCALE -> Res.string.logger_explanation_sets_deload_scale
    TargetExplanationReason.SETS_REDUCED_FOR_FATIGUE ->
        Res.string.logger_explanation_sets_reduced_for_fatigue
    TargetExplanationReason.SETS_FINAL -> Res.string.logger_explanation_sets_final
}

/**
 * An ordered slot's proposal as shown: the proposed set count, each set's reps joined by "/", and —
 * only when at least one proposed load differs from the current one — every proposed load joined by
 * "/" with the display unit appended once. [loads] is null when the loads are unchanged.
 */
internal data class OrderedProgressionCopy(val sets: Int, val reps: String, val loads: String?)

/** Builds the ordered proposal copy from the proposed and current targets; pure, so it is testable. */
internal fun orderedProgressionCopy(
    suggested: SlotSetTargets?,
    current: SlotSetTargets?,
    unit: WeightUnit
): OrderedProgressionCopy {
    val targets = suggested?.targets.orEmpty()
    val reps = targets.joinToString("/") { (it.reps ?: 0).toString() }
    val suggestedLoads = targets.map { it.weightKg }
    val currentLoads = current?.targets.orEmpty().map { it.weightKg }
    val loads = if (suggestedLoads == currentLoads) {
        null
    } else {
        suggestedLoads.joinToString("/") { load ->
            load?.let { formatWeightForDisplay(unit.kilogramsToDisplay(it)) } ?: "-"
        } + " " + unit.label
    }
    return OrderedProgressionCopy(sets = targets.size, reps = reps, loads = loads)
}

/**
 * A compact read-only summary of a draft's frozen ordered targets, one entry per set. It only reads
 * the draft the screen already renders; a prescribed target is never written back as actual effort.
 */
@Composable
private fun setTargetsSummaryLine(
    targets: SlotSetTargets,
    unit: WeightUnit,
    basis: LoadBasis? = null
): String {
    val list = targets.targets
    val parts = mutableListOf<String>()
    for (index in list.indices) {
        val target = list[index]
        val load = loadWeightText(target.loadKind, target.weightKg, unit, basis)
        val rir = target.targetRir
        parts.add(
            if (rir == null) {
                stringResource(
                    Res.string.logger_draft_set_target,
                    index + 1,
                    target.reps ?: 0,
                    load
                )
            } else {
                stringResource(
                    Res.string.logger_draft_set_target_rir,
                    index + 1,
                    target.reps ?: 0,
                    load,
                    rir
                )
            }
        )
    }
    return stringResource(Res.string.logger_draft_set_targets_summary, parts.joinToString(", "))
}

/** Renders a recorded weight with honest load semantics (external vs added vs bodyweight vs legacy). */
@Composable
internal fun loadWeightText(
    loadKind: LoadKind,
    weightKg: Double?,
    unit: WeightUnit,
    basis: LoadBasis? = null
): String = when (val display = loadDisplayFor(loadKind, weightKg)) {
    LoadDisplay.None -> stringResource(Res.string.logger_weight_none)
    is LoadDisplay.External -> {
        val weight =
            formatWeightForDisplay(unit.kilogramsToDisplay(display.weightKg)) + " " + unit.label
        basis?.let { label ->
            stringResource(Res.string.logger_load_basis, weight, basisLabel(label))
        } ?: weight
    }
    is LoadDisplay.Added -> display.weightKg?.let {
        stringResource(
            Res.string.logger_load_added,
            formatWeightForDisplay(unit.kilogramsToDisplay(it)),
            unit.label
        )
    } ?: stringResource(Res.string.logger_load_added_none)
    LoadDisplay.Bodyweight -> stringResource(Res.string.logger_load_bodyweight)
    is LoadDisplay.LegacyUnconfirmed -> display.weightKg?.let {
        stringResource(
            Res.string.logger_load_legacy,
            formatWeightForDisplay(unit.kilogramsToDisplay(it)),
            unit.label
        )
    } ?: stringResource(Res.string.logger_weight_none)
}

@Composable
private fun basisLabel(basis: LoadBasis): String = stringResource(
    when (basis) {
        LoadBasis.PER_HAND -> Res.string.logger_load_basis_per_hand
        LoadBasis.PER_DUMBBELL -> Res.string.logger_load_basis_per_dumbbell
    }
)

/**
 * The known reason a numeric target is absent, or null when the recorded explanation does not
 * distinguish one. Absence alone never becomes a claim about inventory or history.
 */
internal enum class NoLoadReason { INVENTORY, INSUFFICIENT_HISTORY }

/**
 * Classifies [explanation] for the missing-load line. A converted working number and a sanitized
 * AI number that was accepted and then withheld by the saved implement are both the inventory's
 * limit; missing history stays its own reason, and everything else stays silent.
 */
internal fun noLoadReason(explanation: ExerciseTargetExplanation?): NoLoadReason? = when {
    explanation == null -> null
    explanation.unavailableReason == LoadUnavailableReason.INSUFFICIENT_RECENT_EVIDENCE ->
        NoLoadReason.INSUFFICIENT_HISTORY

    explanation.conversion != null || explanation.aiAdjustment?.proposedAccepted == true ->
        NoLoadReason.INVENTORY

    else -> null
}

@Composable
internal fun noLoadReasonText(explanation: ExerciseTargetExplanation?): String? =
    when (noLoadReason(explanation)) {
        NoLoadReason.INVENTORY -> stringResource(Res.string.logger_no_load_inventory)
        NoLoadReason.INSUFFICIENT_HISTORY -> stringResource(Res.string.logger_no_load_history)
        null -> null
    }

@Composable
private fun BackdatedTimeControl(
    isBackdated: Boolean,
    performedAtMillis: Long?,
    utcOffsetMillis: Long,
    attachesToOpenSession: Boolean,
    forceNewSession: Boolean,
    showFutureError: Boolean,
    onSetTime: () -> Unit,
    onUseNow: () -> Unit,
    onForceNewSessionChanged: (Boolean) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = if (isBackdated && performedAtMillis != null) {
                    val parts = localDateTimeParts(performedAtMillis, utcOffsetMillis)
                    stringResource(
                        Res.string.logger_backdated_at,
                        localDateLabel(parts),
                        localTimeLabel(parts)
                    )
                } else {
                    stringResource(Res.string.logger_time_live)
                },
                style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = onSetTime) {
                    Text(stringResource(Res.string.logger_set_time))
                }
                if (isBackdated) {
                    TextButton(onClick = onUseNow) {
                        Text(stringResource(Res.string.logger_use_now))
                    }
                }
            }
        }
        if (isBackdated) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(
                        Res.string.logger_target_label,
                        stringResource(
                            if (attachesToOpenSession) {
                                Res.string.logger_target_current_session
                            } else {
                                Res.string.logger_new_session
                            }
                        )
                    ),
                    style = MaterialTheme.typography.bodyMedium
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(stringResource(Res.string.logger_new_session))
                    Switch(checked = forceNewSession, onCheckedChange = onForceNewSessionChanged)
                }
            }
        }
        if (showFutureError) {
            Text(
                text = stringResource(Res.string.logger_future_time_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

/** The input label for the metric the measurement dialog records. */
private fun SetMetric.measureLabel(): StringResource = when (this) {
    SetMetric.REPETITIONS -> Res.string.logger_reps_label
    SetMetric.DURATION -> Res.string.logger_seconds_label
    SetMetric.DISTANCE -> Res.string.logger_distance_label
    SetMetric.FORCE -> Res.string.logger_force_label
}

internal fun localDateLabel(parts: LocalDateTimeParts): String =
    "${parts.year}-${twoDigits(parts.month)}-${twoDigits(parts.day)}"

internal fun localTimeLabel(parts: LocalDateTimeParts): String =
    "${twoDigits(parts.hour)}:${twoDigits(parts.minute)}"

private fun twoDigits(value: Int): String = value.toString().padStart(2, '0')

private fun SplitFocus.labelResource(): StringResource = when (this) {
    SplitFocus.PUSH -> Res.string.focus_push
    SplitFocus.PULL -> Res.string.focus_pull
    SplitFocus.LEGS -> Res.string.focus_legs
    SplitFocus.UPPER -> Res.string.focus_upper
    SplitFocus.LOWER -> Res.string.focus_lower
    SplitFocus.FULL_BODY -> Res.string.focus_full_body
}

@Composable
private fun WorkoutHeaderSection(
    occurrence: ActiveOccurrence,
    message: LoggerFailure?,
    trainingStage: Boolean,
    onStartTraining: () -> Unit,
    onShowOverview: () -> Unit,
    onFinish: () -> Unit,
    onFinishPartially: () -> Unit,
    onSkip: () -> Unit,
    onMessageShown: () -> Unit
) {
    var actionsExpanded by remember { mutableStateOf(false) }
    Card(
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(Res.string.logger_active_workout, occurrence.workoutName),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .weight(1f)
                        .semantics { heading() }
                )
                Text(
                    text = stringResource(
                        Res.string.logger_active_progress,
                        occurrence.performedSets,
                        occurrence.prescribedSets
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (trainingStage) {
                    TextButton(
                        onClick = onShowOverview,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(stringResource(Res.string.logger_workout_overview_open))
                    }
                } else {
                    Button(
                        onClick = onStartTraining,
                        shape = MaterialTheme.shapes.medium,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.onPrimary,
                            contentColor = MaterialTheme.colorScheme.primary
                        )
                    ) {
                        Text(
                            stringResource(
                                if (occurrence.performedSets > 0) {
                                    Res.string.logger_workout_resume
                                } else {
                                    Res.string.logger_workout_start
                                }
                            )
                        )
                    }
                }
                // Finishing, partial finishing and skipping are secondary to starting or reviewing
                // the workout, so they share one labeled menu.
                Box {
                    TextButton(
                        onClick = { actionsExpanded = true },
                        modifier = Modifier.testTag(LoggerTestTags.WORKOUT_ACTIONS),
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(stringResource(Res.string.logger_workout_actions))
                    }
                    DropdownMenu(
                        expanded = actionsExpanded,
                        onDismissRequest = { actionsExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.logger_finish)) },
                            onClick = {
                                actionsExpanded = false
                                onFinish()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.logger_finish_partial)) },
                            onClick = {
                                actionsExpanded = false
                                onFinishPartially()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.logger_skip)) },
                            onClick = {
                                actionsExpanded = false
                                onSkip()
                            }
                        )
                    }
                }
            }
            message?.let { error ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = error.text(),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onMessageShown,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Text(stringResource(Res.string.logger_dismiss))
                    }
                }
            }
        }
    }
}

/**
 * The live rest prompt or timed-set countdown, kept visible above the overview so leaving the
 * training presentation never hides a running timer. Its controls stay on the training presentation,
 * which the header's Resume action returns to. A timed set awaiting confirmation shows its own dialog.
 */
@Composable
private fun WorkoutOverviewTimerLine(restTimer: RestTimerState?, setTimer: SetTimerState?) {
    val text = when {
        setTimer?.phase == SetTimerPhase.PREPARING ->
            stringResource(Res.string.logger_set_timer_preparing, setTimer.remainingSeconds)
        setTimer?.phase == SetTimerPhase.WORKING ->
            stringResource(Res.string.logger_set_timer_remaining, setTimer.remainingSeconds)
        restTimer?.isFinished == true -> stringResource(Res.string.logger_rest_timer_finished)
        restTimer != null -> {
            val seconds = (restTimer.remainingMillis + 999L) / 1_000L
            stringResource(Res.string.logger_rest_timer_remaining, seconds / 60L, seconds % 60L)
        }
        else -> return
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.titleMedium
        )
    }
}

/**
 * The active workout's overview: what the workout asks for, in exercise order, before any set is
 * recorded. Each untouched exercise can be replaced for this workout only; a slot that already holds
 * recorded work hides the action, because the replacement would be refused.
 */
@Composable
private fun WorkoutOverviewSection(
    drafts: List<DraftSet>,
    frozenEntryIds: Set<Long>,
    weightUnit: WeightUnit,
    distanceUnit: DistanceUnit,
    onReplace: (Long) -> Unit,
    onInstructions: (DraftSet) -> Unit
) {
    val instructionsLabel = stringResource(Res.string.logger_instructions)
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
                .padding(16.dp)
        ) {
            if (drafts.isEmpty()) {
                Text(
                    text = stringResource(Res.string.logger_workout_overview_complete),
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }
            drafts.forEachIndexed { index, draft ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = exerciseDisplayName(draft.exerciseId, draft.name),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.clickable(
                                onClickLabel = instructionsLabel,
                                role = Role.Button
                            ) { onInstructions(draft) }
                        )
                        Text(
                            text = workoutOverviewTarget(draft, weightUnit, distanceUnit),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    val entryId = draft.occurrenceEntryId
                    if (entryId != null && entryId !in frozenEntryIds) {
                        OutlinedButton(
                            onClick = { onReplace(entryId) },
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Text(stringResource(Res.string.logger_workout_replace))
                        }
                    }
                }
            }
        }
    }
}

/** One exercise's remaining prescription, using the same measure the draft would log. */
@Composable
private fun workoutOverviewTarget(
    draft: DraftSet,
    weightUnit: WeightUnit,
    distanceUnit: DistanceUnit
): String {
    val sets = draft.sets
    return when {
        draft.durationSeconds != null -> stringResource(
            Res.string.logger_workout_overview_target_timed,
            sets,
            draft.durationSeconds
        )

        draft.distanceMeters != null -> stringResource(
            Res.string.logger_workout_overview_target_distance,
            sets,
            formatDistance(draft.distanceMeters, distanceUnit)
        )

        draft.forceNewtons != null -> stringResource(
            Res.string.logger_workout_overview_target_force,
            sets,
            stringResource(
                Res.string.logger_force_value,
                formatWeightForDisplay(draft.forceNewtons)
            )
        )

        draft.reps != null -> {
            val load = draft.weightKg?.let { loadWeightText(draft.loadKind, it, weightUnit) }
            val range = draft.repRange
            if (range != null) {
                if (load == null) {
                    stringResource(
                        Res.string.logger_workout_overview_target_range,
                        sets,
                        draft.reps,
                        range.first,
                        range.last
                    )
                } else {
                    stringResource(
                        Res.string.logger_workout_overview_target_range_load,
                        sets,
                        draft.reps,
                        range.first,
                        range.last,
                        load
                    )
                }
            } else if (load == null) {
                stringResource(Res.string.logger_workout_overview_target, sets, draft.reps)
            } else {
                stringResource(
                    Res.string.logger_workout_overview_target_load,
                    sets,
                    draft.reps,
                    load
                )
            }
        }

        else -> pluralStringResource(Res.plurals.logger_workout_overview_target_sets, sets, sets)
    }
}

/**
 * The optional warm-up guidance for the active guided workout: a preparation check-list and the
 * suggested ramp sets per movement pattern. It suggests only and never edits the frozen
 * prescription; transient edits live in the Logger's in-memory state.
 */
@Composable
private fun WarmupGuidanceSection(
    view: WarmupGuidanceView,
    checked: Set<WarmupAction>,
    weightUnit: WeightUnit,
    writeInProgress: Boolean,
    rampWriteFailed: Boolean,
    onPreparationToggled: (WarmupAction) -> Unit,
    onEditPreparation: (WarmupAction) -> Unit,
    onSkipPreparation: (WarmupAction) -> Unit,
    onRestoreSkipped: () -> Unit,
    onLogRamp: (Long, Int) -> Unit,
    onEditRamp: (Long, Int) -> Unit,
    onHide: () -> Unit
) {
    Card(
        modifier = Modifier.testTag(LoggerTestTags.WARMUP_CARD),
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
                    text = stringResource(Res.string.logger_warmup_guidance_title),
                    style = MaterialTheme.typography.titleMedium
                )
                TextButton(onClick = onHide) {
                    Text(stringResource(Res.string.logger_warmup_guidance_hide))
                }
            }
            Text(
                text = stringResource(Res.string.logger_warmup_guidance_note),
                style = MaterialTheme.typography.bodySmall
            )
            Text(
                text = stringResource(Res.string.logger_warmup_guidance_lock_note),
                style = MaterialTheme.typography.bodySmall
            )
            if (rampWriteFailed) {
                Text(
                    text = stringResource(Res.string.logger_warmup_guidance_ramp_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            if (view.preparation.isNotEmpty()) {
                Text(
                    text = stringResource(Res.string.logger_warmup_guidance_preparation),
                    style = MaterialTheme.typography.titleSmall
                )
                view.preparation.forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        // The checkbox and its line form one labeled toggle, so the preparation action
                        // is announced together with its checked state; Edit and Skip stay separate.
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .testTag(LoggerTestTags.preparationToggle(row.action))
                                .toggleable(
                                    value = row.action in checked,
                                    role = Role.Checkbox,
                                    onValueChange = { onPreparationToggled(row.action) }
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Checkbox(checked = row.action in checked, onCheckedChange = null)
                            Text(text = warmupPreparationText(row))
                        }
                        TextButton(
                            onClick = { onEditPreparation(row.action) },
                            modifier = Modifier.testTag(LoggerTestTags.preparationEdit(row.action))
                        ) {
                            Text(stringResource(Res.string.logger_warmup_guidance_edit))
                        }
                        TextButton(
                            onClick = { onSkipPreparation(row.action) },
                            modifier = Modifier.testTag(LoggerTestTags.preparationSkip(row.action))
                        ) {
                            Text(stringResource(Res.string.logger_warmup_guidance_skip))
                        }
                    }
                }
            }
            // Restore stays reachable even when every preparation row is currently skipped.
            if (view.skippedPreparationCount > 0) {
                TextButton(onClick = onRestoreSkipped) {
                    Text(stringResource(Res.string.logger_warmup_guidance_restore_skipped))
                }
            }
            if (view.ramps.isNotEmpty()) {
                Text(
                    text = stringResource(Res.string.logger_warmup_guidance_ramps_title),
                    style = MaterialTheme.typography.titleSmall
                )
                view.ramps.forEach { plan ->
                    Column {
                        Text(exerciseDisplayName(plan.exerciseId, plan.exerciseName))
                        plan.rows.forEach { row ->
                            val entryId = plan.occurrenceEntryId
                            val rampIndex = row.key.rampIndex
                            Column(
                                modifier = Modifier.testTag(
                                    LoggerTestTags.rampRow(entryId, rampIndex)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = warmupRampText(row, weightUnit),
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { onEditRamp(entryId, rampIndex) },
                                        modifier = Modifier.testTag(
                                            LoggerTestTags.rampEdit(entryId, rampIndex)
                                        )
                                    ) {
                                        Text(stringResource(Res.string.logger_warmup_guidance_edit))
                                    }
                                    TextButton(
                                        onClick = { onLogRamp(entryId, rampIndex) },
                                        enabled = !writeInProgress && !row.exceedsCeiling,
                                        modifier = Modifier.testTag(
                                            LoggerTestTags.rampLog(entryId, rampIndex)
                                        )
                                    ) {
                                        Text(
                                            stringResource(
                                                Res.string.logger_warmup_guidance_log_ramp
                                            )
                                        )
                                    }
                                }
                                if (row.exceedsCeiling) {
                                    Text(
                                        text = stringResource(
                                            Res.string.logger_warmup_guidance_editor_weight_exceeds,
                                            loadWeightText(
                                                LoadKind.EXTERNAL,
                                                row.ceilingKg,
                                                weightUnit
                                            )
                                        ),
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The localized preparation line: a timed item shows minutes, a practice item shows reps. */
@Composable
private fun warmupPreparationText(row: WarmupPreparationRow): String {
    val label = stringResource(row.action.labelResource())
    val reps = row.reps
    val durationSeconds = row.durationSeconds
    val base = when {
        durationSeconds != null -> stringResource(
            Res.string.logger_warmup_guidance_item_timed,
            label,
            durationSeconds / 60
        )
        reps != null -> stringResource(Res.string.logger_warmup_guidance_item_reps, label, reps)
        else -> label
    }
    return if (row.edited) {
        base + stringResource(Res.string.logger_warmup_guidance_edited_suffix)
    } else {
        base
    }
}

/**
 * A ramp line keeps its default percentage until it is edited or the equipment ceiling lowered its
 * load, then shows only its actual values.
 */
@Composable
private fun warmupRampText(row: WarmupRampRow, weightUnit: WeightUnit): String {
    val load = loadWeightText(LoadKind.EXTERNAL, row.weightKg, weightUnit)
    val percent = row.percentOfWorkingWeight
    return when {
        percent == null -> stringResource(
            Res.string.logger_warmup_guidance_ramp_line_edited,
            row.reps,
            load
        )
        row.isEquipmentLimited -> stringResource(
            Res.string.logger_warmup_guidance_ramp_line_limited,
            row.reps,
            load
        )
        else -> stringResource(
            Res.string.logger_warmup_guidance_ramp_line,
            "$percent%",
            row.reps,
            load
        )
    }
}

/** The transient editor for one preparation or ramp value; Save changes only the in-memory guidance. */
@Composable
private fun WarmupGuidanceEditorDialog(
    editor: WarmupGuidanceEditor,
    weightUnit: WeightUnit,
    onRepsChanged: (String) -> Unit,
    onDurationChanged: (String) -> Unit,
    onWeightChanged: (String) -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onCancel,
        modifier = Modifier
            .loggerTestTagsAsResourceId()
            .testTag(LoggerTestTags.WARMUP_EDITOR),
        title = { Text(stringResource(Res.string.logger_warmup_guidance_editor_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (editor.timed) {
                    OutlinedTextField(
                        value = editor.durationInput,
                        onValueChange = onDurationChanged,
                        label = {
                            Text(stringResource(Res.string.logger_warmup_guidance_editor_minutes))
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.testTag(LoggerTestTags.WARMUP_EDITOR_DURATION)
                    )
                } else {
                    OutlinedTextField(
                        value = editor.repsInput,
                        onValueChange = onRepsChanged,
                        label = { Text(stringResource(Res.string.logger_reps_label)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.testTag(LoggerTestTags.WARMUP_EDITOR_REPS)
                    )
                }
                if (editor.hasWeight) {
                    OutlinedTextField(
                        value = editor.weightInput,
                        onValueChange = onWeightChanged,
                        label = {
                            Text(stringResource(Res.string.logger_weight_label, weightUnit.label))
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.testTag(LoggerTestTags.WARMUP_EDITOR_WEIGHT)
                    )
                    if (editor.weightExceedsCeiling) {
                        Text(
                            text = stringResource(
                                Res.string.logger_warmup_guidance_editor_weight_exceeds,
                                loadWeightText(LoadKind.EXTERNAL, editor.ceilingKg, weightUnit)
                            ),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                TextButton(onClick = onReset) {
                    Text(stringResource(Res.string.logger_warmup_guidance_editor_reset))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onSave,
                enabled = editor.canSave,
                modifier = Modifier.testTag(LoggerTestTags.WARMUP_EDITOR_SAVE)
            ) {
                Text(stringResource(Res.string.logger_note_save))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onCancel,
                modifier = Modifier.testTag(LoggerTestTags.WARMUP_EDITOR_CANCEL)
            ) {
                Text(stringResource(Res.string.logger_cancel))
            }
        }
    )
}

/** The localized label for a suggested preparation action. */
private fun WarmupAction.labelResource(): StringResource = when (this) {
    WarmupAction.EASY_GENERAL_MOVEMENT -> Res.string.logger_warmup_action_easy_general
    WarmupAction.LOWER_BODY_PRACTICE -> Res.string.logger_warmup_action_lower_body
    WarmupAction.SHOULDER_CIRCLES -> Res.string.logger_warmup_action_shoulder_circles
    WarmupAction.LIGHT_PUSH_PRACTICE -> Res.string.logger_warmup_action_light_push
    WarmupAction.LIGHT_PULL_PRACTICE -> Res.string.logger_warmup_action_light_pull
}

/**
 * The ordered guided view of the active workout: each prescribed exercise with its frozen target
 * and recorded progress. One set is confirmed per action; the remaining sets stay pending. A
 * completed exercise collapses to its summary until the user expands it, and a superset shows one
 * control set on the member whose turn it is.
 */
@Composable
private fun GuidedWorkoutSection(
    guided: GuidedWorkoutProgress,
    weightUnit: WeightUnit,
    distanceUnit: DistanceUnit,
    exerciseLoadBasis: Map<String, LoadBasis>,
    writeFailed: Boolean,
    clusterDraftError: ClusterDraftError?,
    writeInProgress: Boolean,
    restTimer: RestTimerState?,
    setTimer: SetTimerState?,
    setTimerNotice: SetTimerNotice?,
    timedEntryIds: Set<Long>,
    onStartSetTimer: (Long) -> Unit,
    onStopSetTimer: () -> Unit,
    onCancelSetTimer: () -> Unit,
    onDismissSetTimerNotice: () -> Unit,
    restDurationSeconds: String,
    restDurationIsOverride: Boolean,
    restDurationIsPairRest: Boolean,
    restDurationIsSupersetTransition: Boolean,
    onRestDurationChanged: (String) -> Unit,
    onResetRestDuration: () -> Unit,
    onCancelRestTimer: () -> Unit,
    onLogSet: (Long) -> Unit,
    onLogSetNow: (Long) -> Unit,
    startedSetEntryId: Long?,
    frozenEntryIds: Set<Long>,
    onStartSet: (Long) -> Unit,
    onEditSet: (Long) -> Unit,
    onReplace: (Long) -> Unit,
    onInstructions: (Long) -> Unit,
    onChangeMeasure: (Long) -> Unit,
    measureChangeEntryIds: Set<Long>,
    onLoadingCalculator: (GuidedExerciseProgress) -> Unit,
    expandedEntryIds: Set<Long>,
    actionEntryIds: Set<Long>,
    supersetControlEntryIds: Set<Long>,
    onToggleExpanded: (Long) -> Unit,
    nextEntryId: Long?,
    skippedEntryId: Long?,
    onSkipTurn: (Long) -> Unit,
    onResumeTurn: () -> Unit,
    onUnpair: (Long) -> Unit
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(Res.string.logger_guided_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(
                        Res.string.logger_active_progress,
                        guided.performedSets,
                        guided.prescribedSets
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (writeFailed) {
                Text(
                    text = stringResource(Res.string.logger_guided_set_failed),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            clusterDraftError?.let { error ->
                Text(
                    text = clusterDraftErrorMessage(error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            setTimerNotice?.let { SetTimerNoticeRow(onDismiss = onDismissSetTimerNotice) }
            restTimer?.let { timer ->
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (timer.isFinished) {
                                stringResource(Res.string.logger_rest_timer_finished)
                            } else {
                                val seconds = (timer.remainingMillis + 999L) / 1_000L
                                stringResource(
                                    Res.string.logger_rest_timer_remaining,
                                    seconds / 60L,
                                    seconds % 60L
                                )
                            },
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.displaySmall
                        )
                        TextButton(onClick = onCancelRestTimer) {
                            Text(stringResource(Res.string.logger_rest_timer_cancel))
                        }
                    }
                }
                Text(
                    text = when {
                        restDurationIsSupersetTransition ->
                            stringResource(Res.string.logger_rest_timer_transition_note)
                        restDurationIsPairRest ->
                            stringResource(Res.string.logger_rest_timer_pair_note)
                        else -> stringResource(Res.string.logger_rest_timer_note)
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                val supersetRest = restDurationIsPairRest || restDurationIsSupersetTransition
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = restDurationSeconds,
                        onValueChange = onRestDurationChanged,
                        label = {
                            Text(
                                stringResource(
                                    when {
                                        restDurationIsSupersetTransition ->
                                            Res.string.logger_rest_timer_transition_duration
                                        restDurationIsPairRest ->
                                            Res.string.logger_rest_timer_pair_duration
                                        else -> Res.string.logger_rest_timer_duration
                                    }
                                )
                            )
                        },
                        singleLine = true,
                        readOnly = supersetRest,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }
                if (restDurationIsOverride && !supersetRest) {
                    TextButton(onClick = onResetRestDuration) {
                        Text(stringResource(Res.string.logger_rest_timer_use_default))
                    }
                }
            }
            if (guided.allComplete) {
                Text(
                    text = stringResource(Res.string.logger_guided_all_done),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            guided.exercises.forEachIndexed { index, exercise ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
                // A complete exercise collapses to its name and completion summary until the user
                // expands it; unfinished work always keeps its rows visible.
                val entryId = exercise.occurrenceEntryId
                val collapsed = exercise.isComplete && entryId !in expandedEntryIds
                val isStartedSlot = startedSetEntryId == entryId
                var explanationExpanded by remember(entryId) { mutableStateOf(false) }
                val explanationView = exercise.explanation?.toExplanationView()
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = exerciseDisplayName(exercise.exerciseId, exercise.exerciseName),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier
                                .weight(1f)
                                .clickable(
                                    onClickLabel = stringResource(Res.string.logger_instructions),
                                    role = Role.Button
                                ) { onInstructions(entryId) }
                        )
                        Text(
                            text = stringResource(
                                Res.string.logger_active_progress,
                                exercise.performedWorkingSets.coerceAtMost(
                                    exercise.prescribedSets
                                ),
                                exercise.prescribedSets
                            ),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (showsTechniqueConsiderations(exercise.exerciseId)) {
                        Text(
                            text = stringResource(Res.string.logger_technique_considerations),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (collapsed) {
                        TextButton(onClick = { onToggleExpanded(entryId) }) {
                            Text(stringResource(Res.string.logger_guided_expand_sets))
                        }
                    } else {
                        val targetSeconds = exercise.durationSeconds
                        val targetDistance = exercise.distanceMeters
                        val targetForce = exercise.forceNewtons
                        val repRange = exercise.repRange
                        val loadText = loadWeightText(
                            exercise.loadKind,
                            exercise.weightKg,
                            weightUnit,
                            exerciseLoadBasis[exercise.exerciseId]
                        )
                        Text(
                            text = when {
                                targetForce != null -> stringResource(
                                    Res.string.logger_guided_target_force,
                                    stringResource(
                                        Res.string.logger_force_value,
                                        formatWeightForDisplay(targetForce)
                                    )
                                )

                                targetDistance != null -> stringResource(
                                    Res.string.logger_guided_target_distance,
                                    formatDistance(targetDistance, distanceUnit),
                                    loadText
                                )

                                targetSeconds != null -> stringResource(
                                    Res.string.logger_guided_target_timed,
                                    targetSeconds,
                                    loadText
                                )

                                repRange != null -> stringResource(
                                    Res.string.logger_guided_target_range,
                                    exercise.reps ?: 0,
                                    loadText,
                                    repRange.first,
                                    repRange.last
                                )

                                else -> stringResource(
                                    Res.string.logger_guided_target,
                                    exercise.reps ?: 0,
                                    loadText
                                )
                            },
                            style = MaterialTheme.typography.bodyLarge
                        )
                        // A force reading is load-free by design, so it never asks for a load reason.
                        if (exercise.forceNewtons == null &&
                            exercise.loadKind == LoadKind.EXTERNAL &&
                            exercise.weightKg == null
                        ) {
                            noLoadReasonText(exercise.explanation)?.let { reason ->
                                Text(
                                    text = reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        explanationView?.let { view ->
                            Text(
                                text = stringResource(view.summary.labelResource()),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (explanationExpanded) {
                                view.lines.forEach { line ->
                                    Text(
                                        text = explanationLineText(line, weightUnit),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                        if (isStartedSlot) {
                            Text(
                                text = stringResource(Res.string.logger_guided_set_started),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        exercise.superset?.let { group ->
                            Text(
                                text = stringResource(
                                    Res.string.logger_superset_pair_note,
                                    group.transitionSeconds,
                                    group.pairRestSeconds
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (entryId == nextEntryId) {
                                Text(
                                    text = stringResource(Res.string.logger_superset_next),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            if (entryId in supersetControlEntryIds) {
                                // The pair owns one control set. Resume appears here when any
                                // member is skipped, so it stays reachable from the active one.
                                val pairSkipped = skippedEntryId != null &&
                                    guided.exercises.any {
                                        it.occurrenceEntryId == skippedEntryId &&
                                            it.superset?.key == group.key
                                    }
                                Row {
                                    if (pairSkipped) {
                                        TextButton(onClick = onResumeTurn) {
                                            Text(
                                                stringResource(
                                                    Res.string.logger_superset_resume_turn
                                                )
                                            )
                                        }
                                    } else {
                                        TextButton(
                                            onClick = { onSkipTurn(entryId) },
                                            enabled = !writeInProgress
                                        ) {
                                            Text(
                                                stringResource(
                                                    Res.string.logger_superset_skip_turn
                                                )
                                            )
                                        }
                                    }
                                    TextButton(
                                        onClick = { onUnpair(entryId) },
                                        enabled = !writeInProgress
                                    ) {
                                        Text(stringResource(Res.string.logger_superset_unpair))
                                    }
                                }
                            }
                        }
                        if (exercise.isComplete) {
                            TextButton(onClick = { onToggleExpanded(entryId) }) {
                                Text(stringResource(Res.string.logger_guided_collapse_sets))
                            }
                        }
                    }
                    // Only the paired member whose turn it is gets set controls, so the same round
                    // cannot be logged twice from the group. A single exercise keeps its controls.
                    if (entryId in actionEntryIds) {
                        val timer = setTimer?.takeIf { current ->
                            current.draft.occurrenceEntryId == entryId
                        }
                        if (timer != null && timer.phase != SetTimerPhase.CONFIRMING) {
                            SetTimerControls(
                                timer = timer,
                                onStop = onStopSetTimer,
                                onCancel = onCancelSetTimer
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FlowRow(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                // One primary action that follows the set: Start set, then Set
                                // completed once this slot's set is started, so a disabled button
                                // never sits beside it.
                                if (isStartedSlot) {
                                    Button(
                                        onClick = { onLogSetNow(entryId) },
                                        enabled = !writeInProgress,
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Text(
                                            stringResource(
                                                Res.string.logger_guided_log_completed_now
                                            )
                                        )
                                    }
                                } else {
                                    Button(
                                        onClick = { onStartSet(entryId) },
                                        enabled = !writeInProgress,
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Text(stringResource(Res.string.logger_guided_start_set))
                                    }
                                }
                                // A live start owns the completion: an ordinary log is only
                                // offered when no guided set is started.
                                if (startedSetEntryId == null) {
                                    OutlinedButton(
                                        onClick = { onLogSet(entryId) },
                                        enabled = !writeInProgress,
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Text(stringResource(Res.string.logger_log_button))
                                    }
                                }
                                if (timer == null &&
                                    setTimer == null &&
                                    entryId in timedEntryIds &&
                                    startedSetEntryId == null
                                ) {
                                    TextButton(
                                        onClick = { onStartSetTimer(entryId) },
                                        enabled = !writeInProgress
                                    ) {
                                        Text(stringResource(Res.string.logger_set_timer_start))
                                    }
                                }
                            }
                            GuidedMoreMenu(
                                exerciseName = exerciseDisplayName(
                                    exercise.exerciseId,
                                    exercise.exerciseName
                                ),
                                entryId = entryId,
                                writeInProgress = writeInProgress,
                                // A slot that already holds recorded work, or the slot currently
                                // started, cannot be swapped: hide the action instead of offering a
                                // refused one.
                                canReplace = !collapsed &&
                                    entryId !in frozenEntryIds &&
                                    entryId != startedSetEntryId,
                                canCalculateLoading = !collapsed &&
                                    loggerLoadingTargetEligible(
                                        exercise.loadKind,
                                        exercise.weightKg
                                    ),
                                canChangeMeasure = entryId in measureChangeEntryIds,
                                hasExplanationLines = !explanationView?.lines.isNullOrEmpty(),
                                explanationExpanded = explanationExpanded,
                                onInstructions = { onInstructions(entryId) },
                                onReplace = { onReplace(entryId) },
                                onCalculateLoading = { onLoadingCalculator(exercise) },
                                onEditSet = { onEditSet(entryId) },
                                onChangeMeasure = { onChangeMeasure(entryId) },
                                onToggleExplanation = { explanationExpanded = !explanationExpanded }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The guided exercise's secondary actions, kept behind one menu so the set controls stay the only
 * visible buttons. Editing the pending draft or changing the slot's measure never writes on its
 * own. Each action that does not apply to the slot is left out instead of shown disabled.
 */
@Composable
private fun GuidedMoreMenu(
    exerciseName: String,
    entryId: Long,
    writeInProgress: Boolean,
    canReplace: Boolean,
    canCalculateLoading: Boolean,
    canChangeMeasure: Boolean,
    hasExplanationLines: Boolean,
    explanationExpanded: Boolean,
    onInstructions: () -> Unit,
    onReplace: () -> Unit,
    onCalculateLoading: () -> Unit,
    onEditSet: () -> Unit,
    onChangeMeasure: () -> Unit,
    onToggleExplanation: () -> Unit
) {
    var expanded by remember(entryId) { mutableStateOf(false) }
    Box {
        val label = stringResource(Res.string.logger_guided_actions_for, exerciseName)
        TextButton(
            onClick = { expanded = true },
            modifier = Modifier
                .testTag(LoggerTestTags.guidedActions(entryId))
                .semantics { contentDescription = label }
        ) {
            Text(stringResource(Res.string.logger_guided_actions))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.logger_instructions)) },
                modifier = Modifier.testTag(LoggerTestTags.guidedInstructions(entryId)),
                onClick = {
                    expanded = false
                    onInstructions()
                }
            )
            if (canReplace) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.logger_replace)) },
                    enabled = !writeInProgress,
                    onClick = {
                        expanded = false
                        onReplace()
                    }
                )
            }
            if (canCalculateLoading) {
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.logger_loading_calculator_action)) },
                    modifier = Modifier.testTag(
                        LoggerLoadingCalculatorTestTags.guidedAction(entryId)
                    ),
                    onClick = {
                        expanded = false
                        onCalculateLoading()
                    }
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.logger_draft_edit)) },
                enabled = !writeInProgress,
                onClick = {
                    expanded = false
                    onEditSet()
                }
            )
            if (canChangeMeasure) {
                DropdownMenuItem(
                    text = {
                        // The menu is a popup, so the measure action names its exercise here.
                        Text(
                            stringResource(
                                Res.string.logger_measure_change_for,
                                exerciseName
                            )
                        )
                    },
                    enabled = !writeInProgress,
                    onClick = {
                        expanded = false
                        onChangeMeasure()
                    }
                )
            }
            if (hasExplanationLines) {
                DropdownMenuItem(
                    text = {
                        Text(
                            stringResource(
                                if (explanationExpanded) {
                                    Res.string.logger_explanation_hide_details
                                } else {
                                    Res.string.logger_explanation_details
                                }
                            )
                        )
                    },
                    onClick = {
                        expanded = false
                        onToggleExplanation()
                    }
                )
            }
        }
    }
}

@Composable
private fun SetTimerNoticeRow(onDismiss: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = stringResource(Res.string.logger_set_timer_gate_took_over),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onDismiss) {
            Text(stringResource(Res.string.logger_dismiss))
        }
    }
}

@Composable
private fun SetTimerControls(timer: SetTimerState, onStop: () -> Unit, onCancel: () -> Unit) {
    // Only the preparation and work phases render controls; the confirmation is a dialog.
    // FlowRow moves the action under the countdown rather than measuring it to zero width when a
    // narrow column or a large font scale leaves no room beside the text.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        itemVerticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = if (timer.phase == SetTimerPhase.PREPARING) {
                stringResource(Res.string.logger_set_timer_preparing, timer.remainingSeconds)
            } else {
                stringResource(Res.string.logger_set_timer_remaining, timer.remainingSeconds)
            },
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        if (timer.phase == SetTimerPhase.WORKING) {
            TextButton(onClick = onStop) {
                Text(stringResource(Res.string.logger_set_timer_stop_early))
            }
        } else {
            TextButton(onClick = onCancel) {
                Text(stringResource(Res.string.logger_set_timer_cancel))
            }
        }
    }
}

@Composable
private fun StationSelector(
    stations: List<EquipmentStation>,
    selectedStationId: Long?,
    onStationSelected: (Long?) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = stations.firstOrNull { it.id == selectedStationId }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text(
                text = selected?.let {
                    stringResource(Res.string.logger_station_attributed, it.name)
                } ?: stringResource(Res.string.logger_station_choose)
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.logger_station_none)) },
                onClick = {
                    expanded = false
                    onStationSelected(null)
                }
            )
            stations.forEach { station ->
                DropdownMenuItem(
                    text = { Text(station.name) },
                    onClick = {
                        expanded = false
                        onStationSelected(station.id)
                    }
                )
            }
        }
    }
}
