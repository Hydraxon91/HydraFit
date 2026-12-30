package com.hydrafit.app.feature.equipment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hydrafit.app.core.domain.equipment.Equipment
import com.hydrafit.app.core.domain.equipment.EquipmentStation
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.ExerciseExclusion
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.equipment.ExercisePreference
import com.hydrafit.app.core.domain.equipment.LoadingInventory
import com.hydrafit.app.core.domain.equipment.MovementPattern
import com.hydrafit.app.core.domain.equipment.StationLoadBasis
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.time.isoLocalDateTime
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.exercisecontent.ExerciseInstructionDialog
import com.hydrafit.app.core.exercisecontent.LocalExerciseNames
import com.hydrafit.app.core.exercisecontent.equipmentDisplayName
import com.hydrafit.app.core.exercisecontent.exerciseDisplayName
import com.hydrafit.app.core.ui.ScreenHeader
import com.hydrafit.app.core.userdata.equipment.CustomExerciseFailureReason
import com.hydrafit.app.core.userdata.presentation.currentPresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.formatLocalizedDecimal
import com.hydrafit.app.core.userdata.presentation.parseLocalizedDecimal
import hydrafit.feature.equipment.generated.resources.Res
import hydrafit.feature.equipment.generated.resources.equipment_add_button
import hydrafit.feature.equipment.generated.resources.equipment_add_exercise
import hydrafit.feature.equipment.generated.resources.equipment_add_label
import hydrafit.feature.equipment.generated.resources.equipment_back
import hydrafit.feature.equipment.generated.resources.equipment_bodyweight
import hydrafit.feature.equipment.generated.resources.equipment_cancel
import hydrafit.feature.equipment.generated.resources.equipment_custom_section
import hydrafit.feature.equipment.generated.resources.equipment_delete
import hydrafit.feature.equipment.generated.resources.equipment_delete_exercise_confirm
import hydrafit.feature.equipment.generated.resources.equipment_delete_exercise_message
import hydrafit.feature.equipment.generated.resources.equipment_delete_exercise_title
import hydrafit.feature.equipment.generated.resources.equipment_delete_in_use_blocked
import hydrafit.feature.equipment.generated.resources.equipment_delete_logged_sets_blocked
import hydrafit.feature.equipment.generated.resources.equipment_delete_personal_record_blocked
import hydrafit.feature.equipment.generated.resources.equipment_delete_tag_confirm
import hydrafit.feature.equipment.generated.resources.equipment_delete_tag_message
import hydrafit.feature.equipment.generated.resources.equipment_delete_tag_title
import hydrafit.feature.equipment.generated.resources.equipment_edit
import hydrafit.feature.equipment.generated.resources.equipment_edit_reset
import hydrafit.feature.equipment.generated.resources.equipment_edit_save
import hydrafit.feature.equipment.generated.resources.equipment_equipment_section
import hydrafit.feature.equipment.generated.resources.equipment_exclude_expired
import hydrafit.feature.equipment.generated.resources.equipment_exclude_indefinite
import hydrafit.feature.equipment.generated.resources.equipment_exclude_indefinitely
import hydrafit.feature.equipment.generated.resources.equipment_exclude_until
import hydrafit.feature.equipment.generated.resources.equipment_exclude_window
import hydrafit.feature.equipment.generated.resources.equipment_exclusion_section
import hydrafit.feature.equipment.generated.resources.equipment_exclusions_empty
import hydrafit.feature.equipment.generated.resources.equipment_exclusions_title
import hydrafit.feature.equipment.generated.resources.equipment_exercise_error_muscle_required
import hydrafit.feature.equipment.generated.resources.equipment_exercise_error_name_blank
import hydrafit.feature.equipment.generated.resources.equipment_exercise_section
import hydrafit.feature.equipment.generated.resources.equipment_find_profile
import hydrafit.feature.equipment.generated.resources.equipment_include
import hydrafit.feature.equipment.generated.resources.equipment_instructions
import hydrafit.feature.equipment.generated.resources.equipment_inventory_selected_heading
import hydrafit.feature.equipment.generated.resources.equipment_inventory_unselected_heading
import hydrafit.feature.equipment.generated.resources.equipment_involvement_edit
import hydrafit.feature.equipment.generated.resources.equipment_involvement_edit_description
import hydrafit.feature.equipment.generated.resources.equipment_keep_editing
import hydrafit.feature.equipment.generated.resources.equipment_load_bodyweight
import hydrafit.feature.equipment.generated.resources.equipment_load_bodyweight_added
import hydrafit.feature.equipment.generated.resources.equipment_load_external
import hydrafit.feature.equipment.generated.resources.equipment_load_section
import hydrafit.feature.equipment.generated.resources.equipment_load_unspecified
import hydrafit.feature.equipment.generated.resources.equipment_loading
import hydrafit.feature.equipment.generated.resources.equipment_manage
import hydrafit.feature.equipment.generated.resources.equipment_manage_baselines_note
import hydrafit.feature.equipment.generated.resources.equipment_max_weight
import hydrafit.feature.equipment.generated.resources.equipment_movement_pattern
import hydrafit.feature.equipment.generated.resources.equipment_movement_pattern_hint
import hydrafit.feature.equipment.generated.resources.equipment_muscles
import hydrafit.feature.equipment.generated.resources.equipment_name_conflict
import hydrafit.feature.equipment.generated.resources.equipment_name_conflict_title
import hydrafit.feature.equipment.generated.resources.equipment_name_label
import hydrafit.feature.equipment.generated.resources.equipment_pattern_accessory_group
import hydrafit.feature.equipment.generated.resources.equipment_pattern_compound_group
import hydrafit.feature.equipment.generated.resources.equipment_pattern_mismatch
import hydrafit.feature.equipment.generated.resources.equipment_personal_records
import hydrafit.feature.equipment.generated.resources.equipment_pr_exercise
import hydrafit.feature.equipment.generated.resources.equipment_pr_reps
import hydrafit.feature.equipment.generated.resources.equipment_pr_row
import hydrafit.feature.equipment.generated.resources.equipment_pr_weight
import hydrafit.feature.equipment.generated.resources.equipment_preference_less
import hydrafit.feature.equipment.generated.resources.equipment_preference_neutral
import hydrafit.feature.equipment.generated.resources.equipment_preference_prefer
import hydrafit.feature.equipment.generated.resources.equipment_preference_section
import hydrafit.feature.equipment.generated.resources.equipment_profile_failed
import hydrafit.feature.equipment.generated.resources.equipment_profile_finding
import hydrafit.feature.equipment.generated.resources.equipment_profile_unknown
import hydrafit.feature.equipment.generated.resources.equipment_remove
import hydrafit.feature.equipment.generated.resources.equipment_remove_record_confirm
import hydrafit.feature.equipment.generated.resources.equipment_remove_record_message
import hydrafit.feature.equipment.generated.resources.equipment_remove_record_title
import hydrafit.feature.equipment.generated.resources.equipment_reset_exercise_message
import hydrafit.feature.equipment.generated.resources.equipment_reset_exercise_title
import hydrafit.feature.equipment.generated.resources.equipment_save_error
import hydrafit.feature.equipment.generated.resources.equipment_search_label
import hydrafit.feature.equipment.generated.resources.equipment_station_add
import hydrafit.feature.equipment.generated.resources.equipment_station_basis
import hydrafit.feature.equipment.generated.resources.equipment_station_basis_per_hand
import hydrafit.feature.equipment.generated.resources.equipment_station_basis_per_side
import hydrafit.feature.equipment.generated.resources.equipment_station_basis_total
import hydrafit.feature.equipment.generated.resources.equipment_station_edit_title
import hydrafit.feature.equipment.generated.resources.equipment_station_equipment
import hydrafit.feature.equipment.generated.resources.equipment_station_grid
import hydrafit.feature.equipment.generated.resources.equipment_station_grid_summary
import hydrafit.feature.equipment.generated.resources.equipment_station_increment
import hydrafit.feature.equipment.generated.resources.equipment_station_max
import hydrafit.feature.equipment.generated.resources.equipment_station_min
import hydrafit.feature.equipment.generated.resources.equipment_station_name
import hydrafit.feature.equipment.generated.resources.equipment_station_no_grid
import hydrafit.feature.equipment.generated.resources.equipment_station_none
import hydrafit.feature.equipment.generated.resources.equipment_station_retire
import hydrafit.feature.equipment.generated.resources.equipment_station_retire_confirm
import hydrafit.feature.equipment.generated.resources.equipment_station_retire_message
import hydrafit.feature.equipment.generated.resources.equipment_station_retire_title
import hydrafit.feature.equipment.generated.resources.equipment_station_save_error
import hydrafit.feature.equipment.generated.resources.equipment_stations_section
import hydrafit.feature.equipment.generated.resources.equipment_technique_considerations
import hydrafit.feature.equipment.generated.resources.equipment_tier_high
import hydrafit.feature.equipment.generated.resources.equipment_tier_low
import hydrafit.feature.equipment.generated.resources.equipment_tier_mid
import hydrafit.feature.equipment.generated.resources.equipment_tier_primary
import hydrafit.feature.equipment.generated.resources.equipment_unilateral
import hydrafit.feature.equipment.generated.resources.muscle_abs
import hydrafit.feature.equipment.generated.resources.muscle_adductors
import hydrafit.feature.equipment.generated.resources.muscle_biceps
import hydrafit.feature.equipment.generated.resources.muscle_calves
import hydrafit.feature.equipment.generated.resources.muscle_chest_lower
import hydrafit.feature.equipment.generated.resources.muscle_chest_upper
import hydrafit.feature.equipment.generated.resources.muscle_forearms
import hydrafit.feature.equipment.generated.resources.muscle_front_delts
import hydrafit.feature.equipment.generated.resources.muscle_glutes
import hydrafit.feature.equipment.generated.resources.muscle_hamstrings
import hydrafit.feature.equipment.generated.resources.muscle_hip_abductors
import hydrafit.feature.equipment.generated.resources.muscle_hip_flexors
import hydrafit.feature.equipment.generated.resources.muscle_lats
import hydrafit.feature.equipment.generated.resources.muscle_lower_back
import hydrafit.feature.equipment.generated.resources.muscle_neck
import hydrafit.feature.equipment.generated.resources.muscle_obliques
import hydrafit.feature.equipment.generated.resources.muscle_quads
import hydrafit.feature.equipment.generated.resources.muscle_rear_delts
import hydrafit.feature.equipment.generated.resources.muscle_serratus_anterior
import hydrafit.feature.equipment.generated.resources.muscle_side_delts
import hydrafit.feature.equipment.generated.resources.muscle_tibialis_anterior
import hydrafit.feature.equipment.generated.resources.muscle_traps
import hydrafit.feature.equipment.generated.resources.muscle_triceps
import hydrafit.feature.equipment.generated.resources.muscle_upper_back
import hydrafit.feature.equipment.generated.resources.pattern_biceps_isolation
import hydrafit.feature.equipment.generated.resources.pattern_calf_raise
import hydrafit.feature.equipment.generated.resources.pattern_chest_fly
import hydrafit.feature.equipment.generated.resources.pattern_core
import hydrafit.feature.equipment.generated.resources.pattern_forearm_isolation
import hydrafit.feature.equipment.generated.resources.pattern_hinge
import hydrafit.feature.equipment.generated.resources.pattern_horizontal_pull
import hydrafit.feature.equipment.generated.resources.pattern_horizontal_push
import hydrafit.feature.equipment.generated.resources.pattern_leg_isolation
import hydrafit.feature.equipment.generated.resources.pattern_lunge
import hydrafit.feature.equipment.generated.resources.pattern_neck_isolation
import hydrafit.feature.equipment.generated.resources.pattern_shoulder_isolation
import hydrafit.feature.equipment.generated.resources.pattern_squat
import hydrafit.feature.equipment.generated.resources.pattern_trap_isolation
import hydrafit.feature.equipment.generated.resources.pattern_triceps_isolation
import hydrafit.feature.equipment.generated.resources.pattern_vertical_pull
import hydrafit.feature.equipment.generated.resources.pattern_vertical_push
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun EquipmentProfilerRoute(
    section: EquipmentSection,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EquipmentProfilerViewModel = koinViewModel(),
    planningSettings: ExercisePlanningSettingsViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val exercisePreferences by planningSettings.preferences.collectAsStateWithLifecycle()
    val exclusions by planningSettings.exclusions.collectAsStateWithLifecycle()
    val nowMillis = planningSettings.nowMillis()
    val utcOffsetMillis = planningSettings.utcOffsetMillis()
    EquipmentProfilerScreen(
        state = state,
        section = section,
        onBack = onBack,
        exercisePreferences = exercisePreferences,
        exclusions = exclusions,
        nowMillis = nowMillis,
        utcOffsetMillis = utcOffsetMillis,
        onExercisePreferenceChanged = planningSettings::onPreferenceChanged,
        onExcludeExercise = planningSettings::onExclude,
        onIncludeExercise = planningSettings::onInclude,
        onTagToggled = viewModel::onTagToggled,
        onNewEquipmentNameChanged = viewModel::onNewEquipmentNameChanged,
        onAddEquipment = viewModel::onAddEquipment,
        onManageEquipment = viewModel::onManageEquipment,
        onRenameEquipmentNameChanged = viewModel::onRenameEquipmentNameChanged,
        onMaxWeightChanged = viewModel::onMaxWeightChanged,
        onSaveEquipmentRenamed = viewModel::onSaveEquipmentRenamed,
        onDeleteEquipment = viewModel::onDeleteEquipment,
        onDismissEquipmentEditor = viewModel::onDismissEquipmentEditor,
        onAddStation = viewModel::onAddStation,
        onEditStation = viewModel::onEditStation,
        onStationEquipmentChanged = viewModel::onStationEquipmentChanged,
        onStationNameChanged = viewModel::onStationNameChanged,
        onStationLoadBasisChanged = viewModel::onStationLoadBasisChanged,
        onStationMinChanged = viewModel::onStationMinChanged,
        onStationMaxChanged = viewModel::onStationMaxChanged,
        onStationIncrementChanged = viewModel::onStationIncrementChanged,
        onSaveStation = viewModel::onSaveStation,
        onRetireStation = viewModel::onRetireStation,
        onDismissStationEditor = viewModel::onDismissStationEditor,
        onSearchChanged = viewModel::onSearchChanged,
        onEditExercise = viewModel::onEditExercise,
        onOpenInstructions = viewModel::onOpenInstructions,
        onDismissInstructions = viewModel::onDismissInstructions,
        onNewCustomExercise = viewModel::onNewCustomExercise,
        onEditorNameChanged = viewModel::onEditorNameChanged,
        onEditorPatternChanged = viewModel::onEditorPatternChanged,
        onEditorEquipmentToggled = viewModel::onEditorEquipmentToggled,
        onEditorUnilateralToggled = viewModel::onEditorUnilateralToggled,
        onEditorLoadCapabilityChanged = viewModel::onEditorLoadCapabilityChanged,
        onEditorMuscleInvolvementChanged = viewModel::onEditorMuscleInvolvementChanged,
        onEditMuscleInvolvement = viewModel::onEditMuscleInvolvement,
        onInvolvementInputChanged = viewModel::onInvolvementInputChanged,
        onInvolvementTierSelected = viewModel::onInvolvementTierSelected,
        onApplyInvolvement = viewModel::onApplyInvolvement,
        onCancelInvolvement = viewModel::onCancelInvolvement,
        profileActions = ExerciseProfileSuggestionActions(
            find = viewModel::onFindProfile,
            choose = viewModel::onProfileCandidateSelected,
            toggle = viewModel::onProfileGroupToggled,
            apply = viewModel::onApplyProfile,
            dismiss = viewModel::onDismissProfileSuggestion
        ),
        onDismissNameConflict = viewModel::onDismissNameConflict,
        onSaveExercise = viewModel::onSaveExercise,
        onResetExercise = viewModel::onResetExercise,
        onDeleteCustomExercise = viewModel::onDeleteCustomExercise,
        onDismissExerciseEditor = viewModel::onDismissExerciseEditor,
        onNewPersonalRecord = viewModel::onNewPersonalRecord,
        onPersonalRecordExerciseSelected = viewModel::onPersonalRecordExerciseSelected,
        onPersonalRecordWeightChanged = viewModel::onPersonalRecordWeightChanged,
        onPersonalRecordRepsChanged = viewModel::onPersonalRecordRepsChanged,
        onSavePersonalRecord = viewModel::onSavePersonalRecord,
        onClearPersonalRecord = viewModel::onClearPersonalRecord,
        onDismissPersonalRecordEditor = viewModel::onDismissPersonalRecordEditor,
        equipmentProfileActions = EquipmentProfileActions(
            onNew = viewModel::onNewProfile,
            onCopy = viewModel::onCopyActiveProfile,
            onRename = viewModel::onRenameActiveProfile,
            onActivate = viewModel::onActivateProfile,
            onDelete = viewModel::onRequestDeleteProfile,
            onOpenLoading = viewModel::onOpenLoadingEditor,
            onOpenCalculator = viewModel::onOpenLoadingCalculator
        ),
        onProfileNameChanged = viewModel::onProfileNameChanged,
        onSaveProfile = viewModel::onSaveProfile,
        onCancelProfileEditor = viewModel::onCancelProfileEditor,
        onSelectReplacementProfile = viewModel::onSelectReplacementProfile,
        onConfirmDeleteProfile = viewModel::onConfirmDeleteProfile,
        onCancelProfileDelete = viewModel::onCancelProfileDelete,
        loadingActions = LoadingInventoryActions(
            onUnitSelected = viewModel::onLoadingUnitSelected,
            onPlateChanged = viewModel::onLoadingPlateChanged,
            onPlateAdded = viewModel::onLoadingPlateAdded,
            onPlateRemoved = viewModel::onLoadingPlateRemoved,
            onBarChanged = viewModel::onLoadingBarChanged,
            onBarAdded = viewModel::onLoadingBarAdded,
            onBarRemoved = viewModel::onLoadingBarRemoved,
            onDumbbellChanged = viewModel::onLoadingDumbbellChanged,
            onDumbbellAdded = viewModel::onLoadingDumbbellAdded,
            onDumbbellRemoved = viewModel::onLoadingDumbbellRemoved,
            onSave = viewModel::onSaveLoadingInventory,
            onCancel = viewModel::onCancelLoadingEditor
        ),
        calculatorActions = LoadingCalculatorActions(
            onKindChanged = viewModel::onCalculatorKindChanged,
            onEquipmentSelected = viewModel::onCalculatorEquipmentSelected,
            onTargetChanged = viewModel::onCalculatorTargetChanged,
            onCalculate = viewModel::onRunLoadingCalculator,
            onDismiss = viewModel::onDismissLoadingCalculator
        ),
        modifier = modifier
    )
}

@Composable
fun EquipmentProfilerScreen(
    state: EquipmentProfilerUiState,
    section: EquipmentSection,
    onBack: () -> Unit,
    exercisePreferences: Map<String, ExercisePreference>,
    exclusions: List<ExerciseExclusion>,
    nowMillis: Long,
    utcOffsetMillis: Long,
    onExercisePreferenceChanged: (String, ExercisePreference) -> Unit,
    onExcludeExercise: (String, Boolean) -> Unit,
    onIncludeExercise: (String) -> Unit,
    onTagToggled: (EquipmentTag) -> Unit,
    onNewEquipmentNameChanged: (String) -> Unit,
    onAddEquipment: () -> Unit,
    onManageEquipment: (EquipmentTag) -> Unit,
    onRenameEquipmentNameChanged: (String) -> Unit,
    onMaxWeightChanged: (String) -> Unit,
    onSaveEquipmentRenamed: () -> Unit,
    onDeleteEquipment: () -> Unit,
    onDismissEquipmentEditor: () -> Unit,
    onAddStation: () -> Unit,
    onEditStation: (EquipmentStation) -> Unit,
    onStationEquipmentChanged: (EquipmentTag) -> Unit,
    onStationNameChanged: (String) -> Unit,
    onStationLoadBasisChanged: (StationLoadBasis) -> Unit,
    onStationMinChanged: (String) -> Unit,
    onStationMaxChanged: (String) -> Unit,
    onStationIncrementChanged: (String) -> Unit,
    onSaveStation: () -> Unit,
    onRetireStation: (Long) -> Unit,
    onDismissStationEditor: () -> Unit,
    onSearchChanged: (String) -> Unit,
    onEditExercise: (String) -> Unit,
    onOpenInstructions: (String) -> Unit,
    onDismissInstructions: () -> Unit,
    onNewCustomExercise: () -> Unit,
    onEditorNameChanged: (String) -> Unit,
    onEditorPatternChanged: (MovementPattern) -> Unit,
    onEditorEquipmentToggled: (EquipmentTag) -> Unit,
    onEditorUnilateralToggled: (Boolean) -> Unit,
    onEditorLoadCapabilityChanged: (ExerciseLoadCapability) -> Unit,
    onEditorMuscleInvolvementChanged: (MuscleGroup, Double?) -> Unit,
    onEditMuscleInvolvement: (MuscleGroup) -> Unit,
    onInvolvementInputChanged: (String) -> Unit,
    onInvolvementTierSelected: (Double?) -> Unit,
    onApplyInvolvement: () -> Unit,
    onCancelInvolvement: () -> Unit,
    profileActions: ExerciseProfileSuggestionActions,
    onDismissNameConflict: () -> Unit,
    onSaveExercise: () -> Unit,
    onResetExercise: () -> Unit,
    onDeleteCustomExercise: () -> Unit,
    onDismissExerciseEditor: () -> Unit,
    onNewPersonalRecord: () -> Unit,
    onPersonalRecordExerciseSelected: (String) -> Unit,
    onPersonalRecordWeightChanged: (String) -> Unit,
    onPersonalRecordRepsChanged: (String) -> Unit,
    onSavePersonalRecord: () -> Unit,
    onClearPersonalRecord: (String) -> Unit,
    onDismissPersonalRecordEditor: () -> Unit,
    equipmentProfileActions: EquipmentProfileActions,
    onProfileNameChanged: (String) -> Unit,
    onSaveProfile: () -> Unit,
    onCancelProfileEditor: () -> Unit,
    onSelectReplacementProfile: (Long) -> Unit,
    onConfirmDeleteProfile: () -> Unit,
    onCancelProfileDelete: () -> Unit,
    loadingActions: LoadingInventoryActions,
    calculatorActions: LoadingCalculatorActions,
    modifier: Modifier = Modifier
) {
    state.instructionExercise?.let { exercise ->
        ExerciseInstructionDialog(
            exerciseName = exercise.name,
            exerciseId = exercise.id.takeUnless { exercise.isCustom },
            onDismiss = onDismissInstructions
        )
    }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag(section.contentTag),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScreenHeader(
            title = stringResource(section.title),
            onBack = onBack,
            backLabel = stringResource(Res.string.equipment_back)
        )
        // The profile arrives asynchronously; until it does, a section would read as having no
        // equipment, exclusions or records.
        if (state.isLoading) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                Text(
                    text = stringResource(Res.string.equipment_loading),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            return@Column
        }
        when (section) {
            EquipmentSection.PROFILE_LOADING -> {
                EquipmentProfilesSection(
                    summary = state.profile,
                    failure = state.profileFailure,
                    actions = equipmentProfileActions
                )
                state.profile?.let { summary ->
                    LoadingConfigurationRow(
                        summary = summary,
                        onOpenLoading = equipmentProfileActions.onOpenLoading,
                        onOpenCalculator = equipmentProfileActions.onOpenCalculator
                    )
                }
            }

            EquipmentSection.INVENTORY_STATIONS -> {
                InventorySection(
                    state = state,
                    onTagToggled = onTagToggled,
                    onManageEquipment = onManageEquipment,
                    onNewEquipmentNameChanged = onNewEquipmentNameChanged,
                    onAddEquipment = onAddEquipment
                )
                StationsSection(
                    stations = state.activeStations,
                    weightUnit = state.weightUnit,
                    onAdd = onAddStation,
                    onEdit = onEditStation
                )
            }

            EquipmentSection.EXERCISE_CATALOG -> {
                OutlinedTextField(
                    value = state.search,
                    onValueChange = onSearchChanged,
                    label = { Text(stringResource(Res.string.equipment_search_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                val names = LocalExerciseNames.current
                val customExercises = state.customExercises(names)
                if (customExercises.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.equipment_custom_section),
                        style = MaterialTheme.typography.titleMedium
                    )
                    customExercises.forEach { exercise ->
                        ExerciseSummaryRow(exercise, onEditExercise, onOpenInstructions)
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.equipment_exercise_section),
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onNewCustomExercise) {
                        Text(stringResource(Res.string.equipment_add_exercise))
                    }
                }
                state.builtInExercises(names).forEach { exercise ->
                    ExerciseSummaryRow(exercise, onEditExercise, onOpenInstructions)
                }
            }

            EquipmentSection.EXCLUSIONS -> {
                if (exclusions.isNotEmpty()) {
                    Text(
                        text = stringResource(Res.string.equipment_exclusions_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    val stored = state.exercises.associate { it.id to it.name }
                    val names = LocalExerciseNames.current
                    exclusions
                        .sortedBy {
                            names.sortKey(it.exerciseId, stored[it.exerciseId] ?: it.exerciseId)
                        }
                        .forEach { exclusion ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = names.display(
                                            exclusion.exerciseId,
                                            stored[exclusion.exerciseId] ?: exclusion.exerciseId
                                        ),
                                        style = MaterialTheme.typography.bodyLarge
                                    )
                                    Text(
                                        text = exclusionSummary(
                                            exclusion,
                                            nowMillis,
                                            utcOffsetMillis
                                        ),
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                TextButton(
                                    onClick = { onIncludeExercise(exclusion.exerciseId) }
                                ) {
                                    Text(stringResource(Res.string.equipment_include))
                                }
                            }
                        }
                } else {
                    Text(
                        text = stringResource(Res.string.equipment_exclusions_empty),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            EquipmentSection.BASELINE_RECORDS -> {
                Text(
                    text = stringResource(Res.string.equipment_manage_baselines_note),
                    style = MaterialTheme.typography.bodySmall
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(Res.string.equipment_personal_records),
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(onClick = onNewPersonalRecord) {
                        Text(stringResource(Res.string.equipment_add_button))
                    }
                }
                var pendingClearRecord by remember { mutableStateOf<PersonalRecordRow?>(null) }
                pendingClearRecord?.let { record ->
                    ConfirmRemovalDialog(
                        title = stringResource(Res.string.equipment_remove_record_title),
                        message = stringResource(
                            Res.string.equipment_remove_record_message,
                            exerciseDisplayName(record.exerciseId, record.exerciseName)
                        ),
                        confirmLabel = stringResource(Res.string.equipment_remove_record_confirm),
                        onConfirm = {
                            pendingClearRecord = null
                            onClearPersonalRecord(record.exerciseId)
                        },
                        onDismiss = { pendingClearRecord = null }
                    )
                }
                val recordNames = LocalExerciseNames.current
                state.personalRecords.sortedBy {
                    recordNames.sortKey(it.exerciseId, it.exerciseName)
                }.forEach { record ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = recordNames.display(record.exerciseId, record.exerciseName),
                                style = MaterialTheme.typography.bodyLarge
                            )
                            Text(
                                text = stringResource(
                                    Res.string.equipment_pr_row,
                                    formatEquipmentWeightForDisplay(
                                        state.weightUnit.kilogramsToDisplay(record.weightKg)
                                    ),
                                    state.weightUnit.label,
                                    record.reps
                                ),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        TextButton(onClick = { pendingClearRecord = record }) {
                            Text(stringResource(Res.string.equipment_remove))
                        }
                    }
                }
            }
        }
    }

    if (state.equipmentEditor.isOpen) {
        EquipmentEditorDialog(
            state = state.equipmentEditor,
            onNameChanged = onRenameEquipmentNameChanged,
            onMaxWeightChanged = onMaxWeightChanged,
            onSave = onSaveEquipmentRenamed,
            onDelete = onDeleteEquipment,
            onDismiss = onDismissEquipmentEditor
        )
    }
    if (state.stationEditor.isOpen) {
        StationEditorDialog(
            state = state.stationEditor,
            equipment = state.equipment,
            onEquipmentChanged = onStationEquipmentChanged,
            onNameChanged = onStationNameChanged,
            onLoadBasisChanged = onStationLoadBasisChanged,
            onMinChanged = onStationMinChanged,
            onMaxChanged = onStationMaxChanged,
            onIncrementChanged = onStationIncrementChanged,
            onSave = onSaveStation,
            onRetire = onRetireStation,
            onDismiss = onDismissStationEditor
        )
    }
    val suggestion = state.exerciseEditor.suggestion
    if (state.exerciseEditor.isOpen &&
        (suggestion.preview != null || suggestion.candidates.isNotEmpty())
    ) {
        ExerciseProfileSuggestionDialog(state.exerciseEditor, state.equipment, profileActions)
    } else if (state.exerciseEditor.isOpen) {
        val editorExerciseId = state.exerciseEditor.exerciseId
        ExerciseEditorDialog(
            state = state.exerciseEditor,
            equipment = state.equipment,
            preference = editorExerciseId
                ?.let { exercisePreferences[it] }
                ?: ExercisePreference.NEUTRAL,
            exclusion = editorExerciseId
                ?.let { id -> exclusions.firstOrNull { it.exerciseId == id } },
            nowMillis = nowMillis,
            utcOffsetMillis = utcOffsetMillis,
            onPreferenceChanged = onExercisePreferenceChanged,
            onExclude = onExcludeExercise,
            onInclude = onIncludeExercise,
            onNameChanged = onEditorNameChanged,
            onFindProfile = profileActions.find,
            onPatternChanged = onEditorPatternChanged,
            onEquipmentToggled = onEditorEquipmentToggled,
            onUnilateralToggled = onEditorUnilateralToggled,
            onLoadCapabilityChanged = onEditorLoadCapabilityChanged,
            onCycleMuscleInvolvement = onEditorMuscleInvolvementChanged,
            onEditMuscleInvolvement = onEditMuscleInvolvement,
            onSave = onSaveExercise,
            onReset = onResetExercise,
            onDelete = onDeleteCustomExercise,
            onDismiss = onDismissExerciseEditor
        )
    }
    val involvementEditor = state.exerciseEditor.involvementEditor
    if (state.exerciseEditor.isOpen && involvementEditor != null) {
        InvolvementEditorDialog(
            state = involvementEditor,
            onInputChanged = onInvolvementInputChanged,
            onTierSelected = onInvolvementTierSelected,
            onApply = onApplyInvolvement,
            onCancel = onCancelInvolvement
        )
    }
    if (state.exerciseEditor.isOpen && state.exerciseEditor.nameConflict) {
        NameConflictDialog(onKeepEditing = onDismissNameConflict)
    }
    if (state.personalRecordEditor.isOpen) {
        PersonalRecordDialog(
            state = state.personalRecordEditor,
            exercises = state.exercises,
            onExerciseSelected = onPersonalRecordExerciseSelected,
            onWeightChanged = onPersonalRecordWeightChanged,
            onRepsChanged = onPersonalRecordRepsChanged,
            onSave = onSavePersonalRecord,
            onDismiss = onDismissPersonalRecordEditor
        )
    }
    if (state.profileEditor.isOpen) {
        EquipmentProfileEditorDialog(
            state = state.profileEditor,
            onNameChanged = onProfileNameChanged,
            onSave = onSaveProfile,
            onCancel = onCancelProfileEditor
        )
    }
    state.profileDelete?.let { draft ->
        EquipmentProfileDeleteDialog(
            state = draft,
            onSelectReplacement = onSelectReplacementProfile,
            onConfirm = onConfirmDeleteProfile,
            onCancel = onCancelProfileDelete
        )
    }
    if (state.loadingEditor.isOpen) {
        LoadingInventoryDialog(state = state.loadingEditor, actions = loadingActions)
    }
    if (state.calculator.isOpen) {
        LoadingCalculatorDialog(
            state = state.calculator,
            inventory = state.profile?.loadingInventory ?: LoadingInventory(),
            unit = LoadingUnitOption.fromStorage(
                state.profile?.loadingInventory?.unit ?: LoadingUnitOption.KG.storageId
            ),
            actions = calculatorActions
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PersonalRecordDialog(
    state: PersonalRecordEditorState,
    exercises: List<Exercise>,
    onExerciseSelected: (String) -> Unit,
    onWeightChanged: (String) -> Unit,
    onRepsChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selected = exercises.firstOrNull { it.id == state.exerciseId }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = state.exerciseId != null &&
                    (parseLocalizedDecimal(state.weightInput, state.numberFormat) ?: 0.0) > 0.0 &&
                    (state.repsInput.toIntOrNull() ?: 0) > 0
            ) {
                Text(stringResource(Res.string.equipment_edit_save))
            }
        },
        title = { Text(stringResource(Res.string.equipment_personal_records)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExposedDropdownMenuBox(
                    expanded = expanded,
                    onExpandedChange = { expanded = it }
                ) {
                    OutlinedTextField(
                        value = selected?.let { exerciseDisplayName(it.id, it.name) }.orEmpty(),
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(stringResource(Res.string.equipment_pr_exercise)) },
                        trailingIcon = {
                            ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
                    )
                    ExposedDropdownMenu(
                        expanded = expanded,
                        onDismissRequest = { expanded = false }
                    ) {
                        val names = LocalExerciseNames.current
                        exercises.sortedBy { names.sortKey(it.id, it.name) }.forEach { exercise ->
                            DropdownMenuItem(
                                text = { Text(names.display(exercise.id, exercise.name)) },
                                onClick = {
                                    onExerciseSelected(exercise.id)
                                    expanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = state.weightInput,
                    onValueChange = onWeightChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.equipment_pr_weight,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true
                )
                OutlinedTextField(
                    value = state.repsInput,
                    onValueChange = onRepsChanged,
                    label = { Text(stringResource(Res.string.equipment_pr_reps)) },
                    singleLine = true
                )
                if (state.error != null) {
                    Text(
                        text = stringResource(Res.string.equipment_save_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InventorySection(
    state: EquipmentProfilerUiState,
    onTagToggled: (EquipmentTag) -> Unit,
    onManageEquipment: (EquipmentTag) -> Unit,
    onNewEquipmentNameChanged: (String) -> Unit,
    onAddEquipment: () -> Unit
) {
    val (selectedEquipment, otherEquipment) =
        state.equipment.partition { it.id in state.selectedTags }
    InventoryGroup(
        heading = Res.string.equipment_inventory_selected_heading,
        equipment = selectedEquipment,
        selected = true,
        onTagToggled = onTagToggled,
        onManageEquipment = onManageEquipment
    )
    InventoryGroup(
        heading = Res.string.equipment_inventory_unselected_heading,
        equipment = otherEquipment,
        selected = false,
        onTagToggled = onTagToggled,
        onManageEquipment = onManageEquipment
    )
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.newEquipmentName,
                onValueChange = onNewEquipmentNameChanged,
                label = { Text(stringResource(Res.string.equipment_add_label)) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Button(onClick = onAddEquipment, enabled = state.canAdd) {
                Text(stringResource(Res.string.equipment_add_button))
            }
        }
        if (state.newEquipmentError != null) {
            Text(
                text = stringResource(Res.string.equipment_save_error),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}

@Composable
private fun InventoryGroup(
    heading: StringResource,
    equipment: List<Equipment>,
    selected: Boolean,
    onTagToggled: (EquipmentTag) -> Unit,
    onManageEquipment: (EquipmentTag) -> Unit
) {
    if (equipment.isEmpty()) return
    Text(
        text = stringResource(heading),
        style = MaterialTheme.typography.titleSmall
    )
    equipment.forEach { item ->
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = selected,
                    role = Role.Checkbox,
                    onValueChange = { onTagToggled(item.id) }
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = selected, onCheckedChange = null)
            Text(
                text = equipmentDisplayName(item),
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            )
            TextButton(onClick = { onManageEquipment(item.id) }) {
                Text(stringResource(Res.string.equipment_manage))
            }
        }
    }
}

@Composable
private fun StationsSection(
    stations: List<EquipmentStation>,
    weightUnit: WeightUnit,
    onAdd: () -> Unit,
    onEdit: (EquipmentStation) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = stringResource(Res.string.equipment_stations_section),
            style = MaterialTheme.typography.titleMedium
        )
        TextButton(onClick = onAdd) {
            Text(stringResource(Res.string.equipment_station_add))
        }
    }
    if (stations.isEmpty()) {
        Text(
            text = stringResource(Res.string.equipment_station_none),
            style = MaterialTheme.typography.bodySmall
        )
    } else {
        stations.forEach { station ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = station.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = equipmentDisplayName(station.equipmentId),
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        text = if (station.hasGrid) {
                            stringResource(
                                Res.string.equipment_station_grid_summary,
                                formatEquipmentWeightForDisplay(
                                    weightUnit.kilogramsToDisplay(
                                        requireNotNull(station.minWeightKg)
                                    )
                                ),
                                formatEquipmentWeightForDisplay(
                                    weightUnit.kilogramsToDisplay(
                                        requireNotNull(station.maxWeightKg)
                                    )
                                ),
                                weightUnit.label,
                                formatEquipmentWeightForDisplay(
                                    weightUnit.kilogramsToDisplay(
                                        requireNotNull(station.incrementKg)
                                    )
                                )
                            )
                        } else {
                            stringResource(Res.string.equipment_station_no_grid)
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = { onEdit(station) }) {
                    Text(stringResource(Res.string.equipment_edit))
                }
            }
        }
    }
}

@Composable
private fun StationEditorDialog(
    state: StationEditorState,
    equipment: List<Equipment>,
    onEquipmentChanged: (EquipmentTag) -> Unit,
    onNameChanged: (String) -> Unit,
    onLoadBasisChanged: (StationLoadBasis) -> Unit,
    onMinChanged: (String) -> Unit,
    onMaxChanged: (String) -> Unit,
    onIncrementChanged: (String) -> Unit,
    onSave: () -> Unit,
    onRetire: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var basisExpanded by remember { mutableStateOf(false) }
    var equipmentExpanded by remember { mutableStateOf(false) }
    var confirmRetire by remember { mutableStateOf(false) }
    val equipmentName = equipment.firstOrNull { it.id == state.equipmentId }
        ?.let { equipmentDisplayName(it) }
        ?: state.equipmentId?.let { equipmentDisplayName(it) }.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = onSave, enabled = state.canSave) {
                Text(stringResource(Res.string.equipment_edit_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.isNew) {
                    TextButton(onClick = { confirmRetire = true }) {
                        Text(stringResource(Res.string.equipment_station_retire))
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.equipment_cancel))
                }
            }
        },
        title = {
            Text(
                stringResource(
                    if (state.isNew) {
                        Res.string.equipment_station_add
                    } else {
                        Res.string.equipment_station_edit_title
                    }
                )
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box {
                    TextButton(onClick = { equipmentExpanded = true }) {
                        Text(
                            text = stringResource(Res.string.equipment_station_equipment) +
                                ": " + equipmentName
                        )
                    }
                    DropdownMenu(
                        expanded = equipmentExpanded,
                        onDismissRequest = { equipmentExpanded = false }
                    ) {
                        equipment.forEach { item ->
                            DropdownMenuItem(
                                text = { Text(equipmentDisplayName(item)) },
                                onClick = {
                                    equipmentExpanded = false
                                    onEquipmentChanged(item.id)
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChanged,
                    label = { Text(stringResource(Res.string.equipment_station_name)) },
                    singleLine = true
                )
                Box {
                    TextButton(onClick = { basisExpanded = true }) {
                        Text(
                            text = stringResource(Res.string.equipment_station_basis) + ": " +
                                state.loadBasis.label()
                        )
                    }
                    DropdownMenu(
                        expanded = basisExpanded,
                        onDismissRequest = { basisExpanded = false }
                    ) {
                        StationLoadBasis.entries.forEach { basis ->
                            DropdownMenuItem(
                                text = { Text(basis.label()) },
                                onClick = {
                                    basisExpanded = false
                                    onLoadBasisChanged(basis)
                                }
                            )
                        }
                    }
                }
                Text(
                    text = stringResource(Res.string.equipment_station_grid),
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = state.minInput,
                    onValueChange = onMinChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.equipment_station_min,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = state.maxInput,
                    onValueChange = onMaxChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.equipment_station_max,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                OutlinedTextField(
                    value = state.incrementInput,
                    onValueChange = onIncrementChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.equipment_station_increment,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                )
                if (state.error != null) {
                    Text(
                        text = stringResource(Res.string.equipment_station_save_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    )
    if (confirmRetire) {
        AlertDialog(
            onDismissRequest = { confirmRetire = false },
            confirmButton = {
                Button(
                    onClick = {
                        confirmRetire = false
                        onRetire(state.stationId)
                    }
                ) {
                    Text(stringResource(Res.string.equipment_station_retire_confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRetire = false }) {
                    Text(stringResource(Res.string.equipment_cancel))
                }
            },
            title = { Text(stringResource(Res.string.equipment_station_retire_title)) },
            text = { Text(stringResource(Res.string.equipment_station_retire_message)) }
        )
    }
}

@Composable
private fun StationLoadBasis.label(): String = when (this) {
    StationLoadBasis.TOTAL -> stringResource(Res.string.equipment_station_basis_total)
    StationLoadBasis.PER_HAND -> stringResource(Res.string.equipment_station_basis_per_hand)
    StationLoadBasis.PER_SIDE -> stringResource(Res.string.equipment_station_basis_per_side)
}

@Composable
private fun ExerciseSummaryRow(
    exercise: Exercise,
    onEdit: (String) -> Unit,
    onInstructions: (String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = exerciseDisplayName(exercise.id, exercise.name),
                style = MaterialTheme.typography.bodyLarge
            )
            Text(
                text = listOf(equipmentSummary(exercise), muscleNames(exercise.primaryMuscles))
                    .filter { it.isNotEmpty() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.bodySmall
            )
        }
        Column {
            if (exercise.showsTechniqueConsiderations()) {
                Text(
                    text = stringResource(Res.string.equipment_technique_considerations),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            TextButton(onClick = { onInstructions(exercise.id) }) {
                Text(stringResource(Res.string.equipment_instructions))
            }
            TextButton(onClick = { onEdit(exercise.id) }) {
                Text(stringResource(Res.string.equipment_edit))
            }
        }
    }
}

@Composable
private fun EquipmentEditorDialog(
    state: EquipmentEditorState,
    onNameChanged: (String) -> Unit,
    onMaxWeightChanged: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) {
        ConfirmRemovalDialog(
            title = stringResource(Res.string.equipment_delete_tag_title),
            message = stringResource(Res.string.equipment_delete_tag_message),
            confirmLabel = stringResource(Res.string.equipment_delete_tag_confirm),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(
                onClick = onSave,
                enabled = state.isBuiltIn || state.name.isNotBlank()
            ) {
                Text(stringResource(Res.string.equipment_edit_save))
            }
        },
        dismissButton = {
            if (!state.isBuiltIn) {
                TextButton(onClick = { confirmDelete = true }) {
                    Text(stringResource(Res.string.equipment_delete))
                }
            }
        },
        title = { Text(stringResource(Res.string.equipment_manage)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!state.isBuiltIn) {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = onNameChanged,
                        label = { Text(stringResource(Res.string.equipment_name_label)) },
                        singleLine = true
                    )
                }
                OutlinedTextField(
                    value = state.maxWeightInput,
                    onValueChange = onMaxWeightChanged,
                    label = {
                        Text(
                            stringResource(
                                Res.string.equipment_max_weight,
                                state.weightUnit.label
                            )
                        )
                    },
                    singleLine = true
                )
                if (state.error != null) {
                    Text(
                        text = stringResource(Res.string.equipment_save_error),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(Res.string.equipment_cancel))
                }
            }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExerciseEditorDialog(
    state: ExerciseEditorState,
    equipment: List<Equipment>,
    preference: ExercisePreference,
    exclusion: ExerciseExclusion?,
    nowMillis: Long,
    utcOffsetMillis: Long,
    onPreferenceChanged: (String, ExercisePreference) -> Unit,
    onExclude: (String, Boolean) -> Unit,
    onInclude: (String) -> Unit,
    onNameChanged: (String) -> Unit,
    onPatternChanged: (MovementPattern) -> Unit,
    onFindProfile: () -> Unit,
    onEquipmentToggled: (EquipmentTag) -> Unit,
    onUnilateralToggled: (Boolean) -> Unit,
    onLoadCapabilityChanged: (ExerciseLoadCapability) -> Unit,
    onCycleMuscleInvolvement: (MuscleGroup, Double?) -> Unit,
    onEditMuscleInvolvement: (MuscleGroup) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmReset by remember { mutableStateOf(false) }
    if (confirmDelete) {
        ConfirmRemovalDialog(
            title = stringResource(Res.string.equipment_delete_exercise_title),
            message = stringResource(Res.string.equipment_delete_exercise_message),
            confirmLabel = stringResource(Res.string.equipment_delete_exercise_confirm),
            onConfirm = {
                confirmDelete = false
                onDelete()
            },
            onDismiss = { confirmDelete = false }
        )
    }
    if (confirmReset) {
        ConfirmRemovalDialog(
            title = stringResource(Res.string.equipment_reset_exercise_title),
            message = stringResource(Res.string.equipment_reset_exercise_message),
            confirmLabel = stringResource(Res.string.equipment_edit_reset),
            onConfirm = {
                confirmReset = false
                onReset()
            },
            onDismiss = { confirmReset = false }
        )
    }
    // A built-in's untouched English name is shown translated; it stays English in the state, so
    // saving without editing the field keeps the stored name. Any edit replaces it as typed.
    val shownName = state.exerciseId?.let { exerciseDisplayName(it, state.name) } ?: state.name
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            Button(onClick = onSave, enabled = state.canSave) {
                Text(stringResource(Res.string.equipment_edit_save))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.isNew) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(Res.string.equipment_cancel))
                    }
                }
                if (state.isCustom && !state.isNew) {
                    TextButton(onClick = { confirmDelete = true }) {
                        Text(stringResource(Res.string.equipment_delete))
                    }
                } else if (!state.isCustom) {
                    TextButton(onClick = { confirmReset = true }) {
                        Text(stringResource(Res.string.equipment_edit_reset))
                    }
                }
            }
        },
        title = {
            Text(
                if (state.isNew) {
                    stringResource(Res.string.equipment_add_exercise)
                } else {
                    shownName
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = shownName,
                    onValueChange = onNameChanged,
                    label = { Text(stringResource(Res.string.equipment_name_label)) },
                    singleLine = true
                )
                if (state.isNew && state.isCustom) {
                    TextButton(
                        onClick = onFindProfile,
                        enabled = state.name.isNotBlank() && !state.suggestion.isFinding
                    ) {
                        Text(stringResource(Res.string.equipment_find_profile))
                    }
                    if (state.suggestion.isFinding) {
                        Text(stringResource(Res.string.equipment_profile_finding))
                    }
                    if (state.suggestion.noMatch) {
                        Text(stringResource(Res.string.equipment_profile_unknown))
                    }
                    if (state.suggestion.failed) {
                        Text(stringResource(Res.string.equipment_profile_failed))
                    }
                }
                MovementPatternPicker(state.movementPattern, onPatternChanged)
                if (state.patternMismatch) {
                    Text(
                        text = stringResource(Res.string.equipment_pattern_mismatch),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    text = stringResource(Res.string.equipment_muscles),
                    style = MaterialTheme.typography.labelMedium
                )
                MuscleTierRow(
                    involvements = state.involvements,
                    onCycle = onCycleMuscleInvolvement,
                    onEditMuscle = onEditMuscleInvolvement
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = state.isUnilateral,
                        onCheckedChange = onUnilateralToggled
                    )
                    Text(stringResource(Res.string.equipment_unilateral))
                }
                Text(
                    text = stringResource(Res.string.equipment_load_section),
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.loadCapability == ExerciseLoadCapability.UNSPECIFIED) {
                        Text(stringResource(Res.string.equipment_load_unspecified))
                    }
                    FilterChip(
                        selected = state.loadCapability == ExerciseLoadCapability.EXTERNAL,
                        onClick = { onLoadCapabilityChanged(ExerciseLoadCapability.EXTERNAL) },
                        label = { Text(stringResource(Res.string.equipment_load_external)) }
                    )
                    FilterChip(
                        selected = state.loadCapability == ExerciseLoadCapability.BODYWEIGHT_ONLY,
                        onClick = {
                            onLoadCapabilityChanged(ExerciseLoadCapability.BODYWEIGHT_ONLY)
                        },
                        label = { Text(stringResource(Res.string.equipment_load_bodyweight)) }
                    )
                    FilterChip(
                        selected = state.loadCapability ==
                            ExerciseLoadCapability.BODYWEIGHT_ADDABLE,
                        onClick = {
                            onLoadCapabilityChanged(ExerciseLoadCapability.BODYWEIGHT_ADDABLE)
                        },
                        label = {
                            Text(stringResource(Res.string.equipment_load_bodyweight_added))
                        }
                    )
                }
                Text(
                    text = stringResource(Res.string.equipment_equipment_section),
                    style = MaterialTheme.typography.labelMedium
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    equipment.forEach { item ->
                        FilterChip(
                            selected = item.id in state.equipment,
                            onClick = { onEquipmentToggled(item.id) },
                            label = { Text(equipmentDisplayName(item)) }
                        )
                    }
                }
                state.exerciseId?.let { exerciseId ->
                    Text(
                        text = stringResource(Res.string.equipment_preference_section),
                        style = MaterialTheme.typography.labelMedium
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = preference == ExercisePreference.PREFER,
                            onClick = {
                                onPreferenceChanged(exerciseId, ExercisePreference.PREFER)
                            },
                            label = {
                                Text(stringResource(Res.string.equipment_preference_prefer))
                            }
                        )
                        FilterChip(
                            selected = preference == ExercisePreference.NEUTRAL,
                            onClick = {
                                onPreferenceChanged(exerciseId, ExercisePreference.NEUTRAL)
                            },
                            label = {
                                Text(stringResource(Res.string.equipment_preference_neutral))
                            }
                        )
                        FilterChip(
                            selected = preference == ExercisePreference.PREFER_LESS,
                            onClick = {
                                onPreferenceChanged(exerciseId, ExercisePreference.PREFER_LESS)
                            },
                            label = {
                                Text(stringResource(Res.string.equipment_preference_less))
                            }
                        )
                    }
                }
                state.exerciseId?.let { exerciseId ->
                    Text(
                        text = stringResource(Res.string.equipment_exclusion_section),
                        style = MaterialTheme.typography.labelMedium
                    )
                    val exclusionActive = exclusion?.isActive(nowMillis) == true
                    if (exclusion != null) {
                        Text(
                            text = exclusionSummary(exclusion, nowMillis, utcOffsetMillis),
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { onInclude(exerciseId) }) {
                            Text(stringResource(Res.string.equipment_include))
                        }
                    }
                    if (!exclusionActive) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = false,
                                onClick = { onExclude(exerciseId, false) },
                                label = {
                                    Text(stringResource(Res.string.equipment_exclude_window))
                                }
                            )
                            FilterChip(
                                selected = false,
                                onClick = { onExclude(exerciseId, true) },
                                label = {
                                    Text(stringResource(Res.string.equipment_exclude_indefinite))
                                }
                            )
                        }
                    }
                }
                val errorMessage = state.error
                if (errorMessage != null && !state.nameConflict) {
                    Text(
                        text = when (state.errorReason) {
                            CustomExerciseFailureReason.PERSONAL_RECORD_REFERENCE ->
                                stringResource(Res.string.equipment_delete_personal_record_blocked)
                            CustomExerciseFailureReason.NAME_BLANK ->
                                stringResource(Res.string.equipment_exercise_error_name_blank)
                            CustomExerciseFailureReason.MUSCLE_REQUIRED ->
                                stringResource(Res.string.equipment_exercise_error_muscle_required)
                            CustomExerciseFailureReason.HAS_LOGGED_SETS ->
                                stringResource(Res.string.equipment_delete_logged_sets_blocked)
                            CustomExerciseFailureReason.USED_BY_PLAN_OR_ROUTINE ->
                                stringResource(Res.string.equipment_delete_in_use_blocked)
                            CustomExerciseFailureReason.NAME_CONFLICT, null -> errorMessage
                        },
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    )
}

@Composable
private fun NameConflictDialog(onKeepEditing: () -> Unit) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        confirmButton = {
            Button(onClick = onKeepEditing) {
                Text(stringResource(Res.string.equipment_keep_editing))
            }
        },
        title = { Text(stringResource(Res.string.equipment_name_conflict_title)) },
        text = { Text(stringResource(Res.string.equipment_name_conflict)) }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MovementPatternPicker(selected: MovementPattern, onChange: (MovementPattern) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth()
    ) {
        OutlinedTextField(
            value = stringResource(selected.labelResource()),
            onValueChange = {},
            readOnly = true,
            label = { Text(stringResource(Res.string.equipment_movement_pattern)) },
            supportingText = { Text(stringResource(Res.string.equipment_movement_pattern_hint)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable)
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            MovementPatternGroupLabel(Res.string.equipment_pattern_compound_group)
            MovementPattern.entries.filter { it.isCompound }.forEach { pattern ->
                DropdownMenuItem(
                    text = { Text(stringResource(pattern.labelResource())) },
                    onClick = {
                        onChange(pattern)
                        expanded = false
                    }
                )
            }
            MovementPatternGroupLabel(Res.string.equipment_pattern_accessory_group)
            MovementPattern.entries.filterNot { it.isCompound }.forEach { pattern ->
                DropdownMenuItem(
                    text = { Text(stringResource(pattern.labelResource())) },
                    onClick = {
                        onChange(pattern)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun MovementPatternGroupLabel(resource: StringResource) {
    Text(
        text = stringResource(resource),
        style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp)
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MuscleTierRow(
    involvements: Map<MuscleGroup, Double>,
    onCycle: (MuscleGroup, Double?) -> Unit,
    onEditMuscle: (MuscleGroup) -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MuscleGroup.entries.forEach { muscle ->
            val weight = involvements[muscle]
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = weight != null,
                    onClick = { onCycle(muscle, nextInvolvementTier(weight)) },
                    label = {
                        val name = stringResource(muscle.labelResource())
                        Text(
                            if (weight == null) {
                                name
                            } else {
                                "$name · ${involvementValueLabel(weight)}"
                            }
                        )
                    }
                )
                val editDescription = stringResource(
                    Res.string.equipment_involvement_edit_description,
                    stringResource(muscle.labelResource())
                )
                TextButton(
                    onClick = { onEditMuscle(muscle) },
                    modifier = Modifier.semantics { contentDescription = editDescription }
                ) {
                    Text(stringResource(Res.string.equipment_involvement_edit))
                }
            }
        }
    }
}

@Composable
private fun involvementValueLabel(weight: Double): String = when (involvementTierOf(weight)) {
    InvolvementTier.LOW -> stringResource(Res.string.equipment_tier_low)
    InvolvementTier.MID -> stringResource(Res.string.equipment_tier_mid)
    InvolvementTier.HIGH -> stringResource(Res.string.equipment_tier_high)
    InvolvementTier.PRIMARY -> stringResource(Res.string.equipment_tier_primary)
    null -> formatLocalizedDecimal(weight, currentPresentationNumberFormat())
}

internal fun InvolvementTier.labelResource(): StringResource = when (this) {
    InvolvementTier.LOW -> Res.string.equipment_tier_low
    InvolvementTier.MID -> Res.string.equipment_tier_mid
    InvolvementTier.HIGH -> Res.string.equipment_tier_high
    InvolvementTier.PRIMARY -> Res.string.equipment_tier_primary
}

@Composable
private fun exclusionSummary(
    exclusion: ExerciseExclusion,
    nowMillis: Long,
    utcOffsetMillis: Long
): String {
    val expiresAt = exclusion.expiresAtMillis
    return when {
        expiresAt == null -> stringResource(Res.string.equipment_exclude_indefinitely)
        !exclusion.isActive(nowMillis) -> stringResource(Res.string.equipment_exclude_expired)
        else -> stringResource(
            Res.string.equipment_exclude_until,
            isoLocalDateTime(expiresAt, utcOffsetMillis).substringBefore(' ')
        )
    }
}

/** Asks before an action that permanently removes data; only [confirmLabel] runs [onConfirm]. */
@Composable
private fun ConfirmRemovalDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(Res.string.equipment_cancel))
            }
        }
    )
}

@Composable
private fun equipmentSummary(exercise: Exercise): String =
    exercise.requiredEquipment.map { equipmentDisplayName(it) }.joinToString()
        .ifEmpty { stringResource(Res.string.equipment_bodyweight) }

@Composable
private fun muscleNames(muscles: Set<MuscleGroup>): String {
    val labels = mutableListOf<String>()
    muscles.forEach { muscle -> labels += stringResource(muscle.labelResource()) }
    return labels.joinToString(", ")
}

internal fun MuscleGroup.labelResource(): StringResource = when (this) {
    MuscleGroup.CHEST_UPPER -> Res.string.muscle_chest_upper
    MuscleGroup.CHEST_LOWER -> Res.string.muscle_chest_lower
    MuscleGroup.LATS -> Res.string.muscle_lats
    MuscleGroup.UPPER_BACK -> Res.string.muscle_upper_back
    MuscleGroup.LOWER_BACK -> Res.string.muscle_lower_back
    MuscleGroup.FRONT_DELTS -> Res.string.muscle_front_delts
    MuscleGroup.SIDE_DELTS -> Res.string.muscle_side_delts
    MuscleGroup.REAR_DELTS -> Res.string.muscle_rear_delts
    MuscleGroup.BICEPS -> Res.string.muscle_biceps
    MuscleGroup.TRICEPS -> Res.string.muscle_triceps
    MuscleGroup.FOREARMS -> Res.string.muscle_forearms
    MuscleGroup.ABS -> Res.string.muscle_abs
    MuscleGroup.OBLIQUES -> Res.string.muscle_obliques
    MuscleGroup.QUADS -> Res.string.muscle_quads
    MuscleGroup.HAMSTRINGS -> Res.string.muscle_hamstrings
    MuscleGroup.GLUTES -> Res.string.muscle_glutes
    MuscleGroup.CALVES -> Res.string.muscle_calves
    MuscleGroup.ADDUCTORS -> Res.string.muscle_adductors
    MuscleGroup.HIP_ABDUCTORS -> Res.string.muscle_hip_abductors
    MuscleGroup.TRAPS -> Res.string.muscle_traps
    MuscleGroup.NECK -> Res.string.muscle_neck
    MuscleGroup.TIBIALIS_ANTERIOR -> Res.string.muscle_tibialis_anterior
    MuscleGroup.SERRATUS_ANTERIOR -> Res.string.muscle_serratus_anterior
    MuscleGroup.HIP_FLEXORS -> Res.string.muscle_hip_flexors
}

internal fun MovementPattern.labelResource(): StringResource = when (this) {
    MovementPattern.HORIZONTAL_PUSH -> Res.string.pattern_horizontal_push
    MovementPattern.VERTICAL_PUSH -> Res.string.pattern_vertical_push
    MovementPattern.HORIZONTAL_PULL -> Res.string.pattern_horizontal_pull
    MovementPattern.VERTICAL_PULL -> Res.string.pattern_vertical_pull
    MovementPattern.SQUAT -> Res.string.pattern_squat
    MovementPattern.HINGE -> Res.string.pattern_hinge
    MovementPattern.LUNGE -> Res.string.pattern_lunge
    MovementPattern.CALF_RAISE -> Res.string.pattern_calf_raise
    MovementPattern.CHEST_FLY -> Res.string.pattern_chest_fly
    MovementPattern.BICEPS_ISOLATION -> Res.string.pattern_biceps_isolation
    MovementPattern.TRICEPS_ISOLATION -> Res.string.pattern_triceps_isolation
    MovementPattern.SHOULDER_ISOLATION -> Res.string.pattern_shoulder_isolation
    MovementPattern.LEG_ISOLATION -> Res.string.pattern_leg_isolation
    MovementPattern.CORE -> Res.string.pattern_core
    MovementPattern.FOREARM_ISOLATION -> Res.string.pattern_forearm_isolation
    MovementPattern.TRAP_ISOLATION -> Res.string.pattern_trap_isolation
    MovementPattern.NECK_ISOLATION -> Res.string.pattern_neck_isolation
}
