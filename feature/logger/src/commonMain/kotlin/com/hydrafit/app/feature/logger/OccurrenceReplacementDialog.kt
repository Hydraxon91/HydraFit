package com.hydrafit.app.feature.logger

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.hydrafit.app.core.domain.engine.ReplacementRelation
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.schedule.OccurrenceEntry
import com.hydrafit.app.core.domain.schedule.OccurrenceReplacementFailure
import com.hydrafit.app.core.domain.unit.DistanceUnit
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.domain.unit.formatDistance
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.exercisecontent.exerciseDisplayName
import hydrafit.feature.logger.generated.resources.Res
import hydrafit.feature.logger.generated.resources.logger_cancel
import hydrafit.feature.logger.generated.resources.logger_replace
import hydrafit.feature.logger.generated.resources.logger_replace_clustered
import hydrafit.feature.logger.generated.resources.logger_replace_empty
import hydrafit.feature.logger.generated.resources.logger_replace_group_all
import hydrafit.feature.logger.generated.resources.logger_replace_group_close
import hydrafit.feature.logger.generated.resources.logger_replace_group_same
import hydrafit.feature.logger.generated.resources.logger_replace_loading
import hydrafit.feature.logger.generated.resources.logger_replace_no_matches
import hydrafit.feature.logger.generated.resources.logger_replace_note
import hydrafit.feature.logger.generated.resources.logger_replace_recorded
import hydrafit.feature.logger.generated.resources.logger_replace_search
import hydrafit.feature.logger.generated.resources.logger_replace_stale
import hydrafit.feature.logger.generated.resources.logger_replace_target
import hydrafit.feature.logger.generated.resources.logger_replace_target_distance
import hydrafit.feature.logger.generated.resources.logger_replace_target_force
import hydrafit.feature.logger.generated.resources.logger_replace_target_timed
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

@Composable
fun OccurrenceReplacementDialog(
    state: OccurrenceReplacementUiState,
    unit: WeightUnit,
    distanceUnit: DistanceUnit,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    if (!state.open) return
    var query by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.logger_replace)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(Res.string.logger_replace_note))
                when {
                    state.loading -> Text(stringResource(Res.string.logger_replace_loading))
                    state.failure != null -> Text(
                        stringResource(
                            when (state.failure) {
                                OccurrenceReplacementFailure.RECORDED_SLOT ->
                                    Res.string.logger_replace_recorded

                                OccurrenceReplacementFailure.CLUSTERED_SLOT ->
                                    Res.string.logger_replace_clustered

                                else -> Res.string.logger_replace_stale
                            }
                        )
                    )
                    state.choices?.alternatives?.isEmpty() == true ->
                        Text(stringResource(Res.string.logger_replace_empty))
                    else -> {
                        val alternatives = state.choices?.alternatives.orEmpty()
                        val visible = alternatives.filter {
                            exerciseDisplayName(it.exerciseId, it.exerciseName)
                                .contains(query.trim(), ignoreCase = true)
                        }
                        OutlinedTextField(
                            value = query,
                            onValueChange = { query = it },
                            label = { Text(stringResource(Res.string.logger_replace_search)) },
                            singleLine = true,
                            modifier = Modifier
                        )
                        if (visible.isEmpty()) {
                            Text(stringResource(Res.string.logger_replace_no_matches))
                        } else {
                            ReplacementRelation.entries.forEach { relation ->
                                val group = visible.filter {
                                    (
                                        state.choices?.relations?.get(it.exerciseId)
                                            ?: ReplacementRelation.SAME_PATTERN
                                        ) == relation
                                }
                                if (group.isNotEmpty()) {
                                    Text(
                                        text = stringResource(relation.label()),
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    group.forEach { entry ->
                                        OccurrenceReplacementButton(
                                            entry = entry,
                                            enabled = !state.saving,
                                            unit = unit,
                                            distanceUnit = distanceUnit,
                                            onClick = { onConfirm(entry.exerciseId) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !state.saving) {
                Text(stringResource(Res.string.logger_cancel))
            }
        }
    )
}

@Composable
private fun OccurrenceReplacementButton(
    entry: OccurrenceEntry,
    enabled: Boolean,
    unit: WeightUnit,
    distanceUnit: DistanceUnit,
    onClick: () -> Unit
) {
    TextButton(onClick = onClick, enabled = enabled) {
        val seconds = entry.durationSeconds
        val distance = entry.distanceMeters?.let { formatDistance(it, distanceUnit) }
        val newtons = entry.forceNewtons?.let { formatWeightForDisplay(it) }
        val basis = loadBasisFor(
            requiresDumbbell = EquipmentTag.DUMBBELL in entry.requiredEquipment,
            isUnilateral = entry.isUnilateral
        )
        val shownName = exerciseDisplayName(entry.exerciseId, entry.exerciseName)
        val weight = loadWeightText(entry.loadKind, entry.weightKg, unit, basis)
        val noLoadReason = if (entry.loadKind == LoadKind.EXTERNAL &&
            entry.weightKg == null &&
            newtons == null
        ) {
            noLoadReasonText(entry.explanation)
        } else {
            null
        }
        val target = when {
            newtons != null -> pluralStringResource(
                Res.plurals.logger_replace_target_force,
                entry.sets,
                shownName,
                entry.sets,
                newtons
            )

            distance != null -> pluralStringResource(
                Res.plurals.logger_replace_target_distance,
                entry.sets,
                shownName,
                entry.sets,
                distance,
                weight
            )

            seconds != null -> pluralStringResource(
                Res.plurals.logger_replace_target_timed,
                entry.sets,
                shownName,
                entry.sets,
                seconds,
                weight
            )

            else -> pluralStringResource(
                Res.plurals.logger_replace_target,
                entry.sets,
                shownName,
                entry.sets,
                entry.reps ?: 0,
                weight
            )
        }
        Text(text = noLoadReason?.let { "$target\n$it" } ?: target)
    }
}

private fun ReplacementRelation.label(): StringResource = when (this) {
    ReplacementRelation.SAME_PATTERN -> Res.string.logger_replace_group_same
    ReplacementRelation.CLOSE -> Res.string.logger_replace_group_close
    ReplacementRelation.OTHER -> Res.string.logger_replace_group_all
}
