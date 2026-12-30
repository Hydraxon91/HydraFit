package com.hydrafit.app.feature.equipment

import com.hydrafit.app.core.domain.equipment.CatalogExerciseProfile
import com.hydrafit.app.core.domain.equipment.Equipment
import com.hydrafit.app.core.domain.equipment.EquipmentStation
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.equipment.MovementPattern
import com.hydrafit.app.core.domain.equipment.MovementPatternGuardrail
import com.hydrafit.app.core.domain.equipment.StationLoadBasis
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.unit.WeightUnit
import com.hydrafit.app.core.exercisecontent.ExerciseCautions
import com.hydrafit.app.core.exercisecontent.ExerciseNameTable
import com.hydrafit.app.core.userdata.equipment.CustomExerciseFailureReason
import com.hydrafit.app.core.userdata.presentation.PresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.currentPresentationNumberFormat
import com.hydrafit.app.core.userdata.presentation.formatLocalizedDecimal
import com.hydrafit.app.core.userdata.presentation.parseLocalizedDecimal

/**
 * Renders a weight for display with the live presentation format: at most one decimal place, the
 * locale decimal separator, and a trailing `.0` dropped. Stored kilograms are not rounded through
 * this text; editable prefills use the exact text helper instead.
 */
internal fun formatEquipmentWeightForDisplay(
    value: Double,
    format: PresentationNumberFormat = currentPresentationNumberFormat()
): String = formatLocalizedDecimal(value, format)

/** Keeps digits, the ASCII dot and the locale separator; duplicates are rejected by the parser. */
internal fun decimalEquipmentInput(value: String, format: PresentationNumberFormat): String =
    value.filter { it.isDigit() || it == '.' || it == format.decimalSeparator }

/** The exercise currently open in the editor dialog, and its in-progress edits. */
data class ExerciseEditorState(
    val exerciseId: String? = null,
    val isCustom: Boolean = false,
    val isNew: Boolean = false,
    val name: String = "",
    val movementPattern: MovementPattern = MovementPattern.CORE,
    val equipment: Set<EquipmentTag> = emptySet(),
    /** Per-muscle involvement weights in (0.0, 1.0]; a muscle absent here is not involved. */
    val involvements: Map<MuscleGroup, Double> = emptyMap(),
    val isUnilateral: Boolean = false,
    /** What external load this exercise can carry; drives generation, logging and display. */
    val loadCapability: ExerciseLoadCapability = ExerciseLoadCapability.EXTERNAL,
    val error: String? = null,
    val errorReason: CustomExerciseFailureReason? = null,
    val nameConflict: Boolean = false,
    /** Sticky manual interaction/Apply protection, not a comparison with the initial values. */
    val touchedGroups: Set<ExerciseProfileGroup> = emptySet(),
    val suggestion: ExerciseProfileSuggestionState = ExerciseProfileSuggestionState(),
    /**
     * The open per-muscle numeric editor, or null when none is open. Ephemeral and never persisted.
     */
    val involvementEditor: InvolvementEditorState? = null
) {
    val isOpen: Boolean
        get() = isNew || exerciseId != null

    /** Save also waits on an open numeric draft, so an invalid value cannot be bypassed. */
    val canSave: Boolean
        get() = name.isNotBlank() &&
            involvements.isNotEmpty() &&
            involvementEditor?.isValid != false

    /** Advisory: the chosen pattern does not match the involvement profile. */
    val patternMismatch: Boolean
        get() = MovementPatternGuardrail.conflicts(movementPattern, involvements)

    /** Muscles at the "primary" tier or above, kept in sync for the legacy tag columns. */
    val primaryMuscles: Set<MuscleGroup>
        get() = involvements.filterValues { it >= PRIMARY_THRESHOLD }.keys

    val secondaryMuscles: Set<MuscleGroup>
        get() = involvements.filterValues { it < PRIMARY_THRESHOLD }.keys

    fun previewProfile(candidate: CatalogExerciseProfile): ExerciseEditorState = copy(
        suggestion = ExerciseProfileSuggestionState(
            preview = candidate,
            selectedGroups = ExerciseProfileGroup.entries.toSet() - touchedGroups
        )
    )

    fun applySelectedProfile(): ExerciseEditorState {
        val proposed = suggestion.preview?.profile ?: return this
        val selected = suggestion.selectedGroups
        if (!isNew || !isCustom || selected.isEmpty()) return this
        return copy(
            equipment =
            if (ExerciseProfileGroup.EQUIPMENT in selected) proposed.equipment else equipment,
            movementPattern = if (ExerciseProfileGroup.PATTERN in selected) {
                proposed.movementPattern
            } else {
                movementPattern
            },
            involvements = if (ExerciseProfileGroup.INVOLVEMENTS in selected) {
                proposed.involvements
            } else {
                involvements
            },
            loadCapability =
            if (ExerciseProfileGroup.LOAD in selected) proposed.loadCapability else loadCapability,
            isUnilateral = if (ExerciseProfileGroup.UNILATERAL in selected) {
                proposed.isUnilateral
            } else {
                isUnilateral
            },
            touchedGroups = touchedGroups + selected,
            suggestion = ExerciseProfileSuggestionState()
        )
    }

    companion object {
        const val PRIMARY_THRESHOLD = 0.7
    }
}

enum class ExerciseProfileGroup {
    EQUIPMENT,
    PATTERN,
    INVOLVEMENTS,
    LOAD,
    UNILATERAL
}

/** All suggestion state is unsaved and belongs to one creation editor/name association. */
data class ExerciseProfileSuggestionState(
    val isFinding: Boolean = false,
    val candidates: List<CatalogExerciseProfile> = emptyList(),
    val preview: CatalogExerciseProfile? = null,
    val selectedGroups: Set<ExerciseProfileGroup> = emptySet(),
    val noMatch: Boolean = false,
    val failed: Boolean = false
)

/** A saved best set shown in the Personal records list (name resolved for display). */
data class PersonalRecordRow(
    val exerciseId: String,
    val exerciseName: String,
    val weightKg: Double,
    val reps: Int
)

/** The personal-record dialog: which exercise, and the entered best set. */
data class PersonalRecordEditorState(
    val open: Boolean = false,
    val exerciseId: String? = null,
    val weightInput: String = "",
    val repsInput: String = "",
    val error: String? = null,
    /** The number format frozen when the editor opened. */
    val numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
    /** The display weight unit frozen when the editor opened. */
    val weightUnit: WeightUnit = WeightUnit.KG
) {
    val isOpen: Boolean
        get() = open
}

/** The equipment item currently open in the manage dialog (rename/delete + max weight). */
data class EquipmentEditorState(
    val tag: EquipmentTag? = null,
    val name: String = "",
    val isBuiltIn: Boolean = false,
    val maxWeightInput: String = "",
    val error: String? = null,
    /** The number format frozen when the editor opened. */
    val numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
    /** The display weight unit frozen when the editor opened. */
    val weightUnit: WeightUnit = WeightUnit.KG
) {
    val isOpen: Boolean
        get() = tag != null
}

/** Draft for one profile-scoped station. A blank grid means the station has no saved step range. */
data class StationEditorState(
    val stationId: Long = 0L,
    val equipmentId: EquipmentTag? = null,
    val name: String = "",
    val loadBasis: StationLoadBasis = StationLoadBasis.TOTAL,
    val minInput: String = "",
    val maxInput: String = "",
    val incrementInput: String = "",
    val saving: Boolean = false,
    val error: String? = null,
    /** The number format frozen when the editor opened. */
    val numberFormat: PresentationNumberFormat = PresentationNumberFormat('.'),
    /** The display weight unit frozen when the editor opened. */
    val weightUnit: WeightUnit = WeightUnit.KG
) {
    val isOpen: Boolean get() = equipmentId != null

    val isNew: Boolean get() = stationId == 0L

    private val gridInputs = listOf(minInput, maxInput, incrementInput)

    val hasGridInput: Boolean get() = gridInputs.any { it.isNotBlank() }

    val canSave: Boolean
        get() = !saving &&
            name.isNotBlank() &&
            (
                !hasGridInput ||
                    (
                        gridInputs.all { it.isNotBlank() } &&
                            parseLocalizedDecimal(maxInput, numberFormat)?.let { maxDisplay ->
                                val max = weightUnit.displayToKilograms(maxDisplay)
                                val min = parseLocalizedDecimal(minInput, numberFormat)
                                    ?.let(weightUnit::displayToKilograms)
                                    ?: return@let false
                                max.isFinite() &&
                                    min.isFinite() &&
                                    min >= 0.0 &&
                                    max >= min &&
                                    max <= EquipmentStation.MAX_STATION_WEIGHT_KG
                            } == true &&
                            parseLocalizedDecimal(incrementInput, numberFormat)
                                ?.let(weightUnit::displayToKilograms)
                                ?.let { it.isFinite() && it > 0.0 } == true
                        )
                )
}

data class EquipmentProfilerUiState(
    val equipment: List<Equipment> = emptyList(),
    val selectedTags: Set<EquipmentTag> = emptySet(),
    /** The live display weight unit used by rows and newly opened editors. */
    val weightUnit: WeightUnit = WeightUnit.KG,
    val newEquipmentName: String = "",
    val newEquipmentError: String? = null,
    val exercises: List<Exercise> = emptyList(),
    val search: String = "",
    val instructionExerciseId: String? = null,
    val exerciseEditor: ExerciseEditorState = ExerciseEditorState(),
    val equipmentEditor: EquipmentEditorState = EquipmentEditorState(),
    val personalRecords: List<PersonalRecordRow> = emptyList(),
    val personalRecordEditor: PersonalRecordEditorState = PersonalRecordEditorState(),
    /**
     * The observed active equipment profile and its configuration. Null until the first coherent
     * snapshot arrives; every profile-owned value is projected from that one snapshot.
     */
    val profile: EquipmentProfileSummary? = null,
    val profileEditor: EquipmentProfileEditorState = EquipmentProfileEditorState(),
    val profileDelete: EquipmentProfileDeleteState? = null,
    /** A failed profile-owned write that has no dialog of its own (switch or selection). */
    val profileFailure: EquipmentProfileFailure? = null,
    val stationEditor: StationEditorState = StationEditorState(),
    val loadingEditor: LoadingInventoryEditorState = LoadingInventoryEditorState(),
    val calculator: LoadingCalculatorState = LoadingCalculatorState(),
    val isLoading: Boolean = true
) {
    val instructionExercise: Exercise?
        get() = exercises.firstOrNull { it.id == instructionExerciseId }

    val canAdd: Boolean
        get() = newEquipmentName.isNotBlank()

    /** Exercises matching the search in [names]' language, or all of them, by shown name. */
    fun visibleExercises(names: ExerciseNameTable = ExerciseNameTable.Stored): List<Exercise> =
        exercises
            .filter { search.isBlank() || names.matches(it.id, it.name, search) }
            .sortedBy { names.sortKey(it.id, it.name) }

    fun builtInExercises(names: ExerciseNameTable = ExerciseNameTable.Stored): List<Exercise> =
        visibleExercises(names).filterNot { it.isCustom }

    fun customExercises(names: ExerciseNameTable = ExerciseNameTable.Stored): List<Exercise> =
        visibleExercises(names).filter { it.isCustom }

    val activeStations: List<EquipmentStation>
        get() = profile?.stations.orEmpty().filterNot { it.retired }
}

/**
 * True when this catalog row's instruction action should also indicate bundled technique
 * considerations. A custom exercise has no seeded identity, so it never inherits them; the check is
 * by stable ID only, never by name, which is why the row's displayed title is irrelevant here.
 */
internal fun Exercise.showsTechniqueConsiderations(): Boolean =
    !isCustom && ExerciseCautions.hasTechniqueConsiderations(id)
