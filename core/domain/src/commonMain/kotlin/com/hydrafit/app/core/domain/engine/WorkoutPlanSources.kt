package com.hydrafit.app.core.domain.engine

import com.hydrafit.app.core.domain.equipment.EquipmentStationGrid
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.ExerciseExclusion
import com.hydrafit.app.core.domain.equipment.ExercisePreference
import com.hydrafit.app.core.domain.equipment.LoadingInventory
import com.hydrafit.app.core.domain.fatigue.LoggedSet
import com.hydrafit.app.core.domain.workout.WorkoutSet
import kotlinx.coroutines.flow.Flow

data class WorkoutPlanSources(
    val availableEquipment: Set<EquipmentTag>,
    val selectedEngine: PlannerEngineId,
    val daysPerWeek: Int,
    val loggedSets: List<LoggedSet>,
    val goal: TrainingGoal = TrainingGoal.BALANCED,
    val loggedWorkoutSets: List<WorkoutSet> = emptyList(),
    val workoutDataSharingEnabled: Boolean = false,
    val equipmentMaxWeights: Map<EquipmentTag, Double> = emptyMap(),
    /** Active machine/station reachable grids per equipment tag, if configured. */
    val stationGrids: Map<EquipmentTag, List<EquipmentStationGrid>> = emptyMap(),
    /** The active profile's saved loading inventory, or null when no profile state is available. */
    val loadingInventory: LoadingInventory? = null,
    val personalRecords: List<PersonalRecord> = emptyList(),
    /** Explicit user preference per exercise id; absence means [ExercisePreference.NEUTRAL]. */
    val exercisePreferences: Map<String, ExercisePreference> = emptyMap(),
    /** EX-01 exclusions with their expiry; the observer keeps only the currently active ones. */
    val exerciseExclusions: List<ExerciseExclusion> = emptyList(),
    /** Profile/revision identity is presentation context, never a historical prescription field. */
    val equipmentContext: String? = null,
    /** Coherent recorded targets/session closure; never reconstructed from the latest plan. */
    val progressionHistory: ProgressionHistory = ProgressionHistory()
)

interface WorkoutPlanSourcesRepository {
    fun observe(): Flow<WorkoutPlanSources>
}

data class WorkoutPlanInputs(
    val request: PlanRequest,
    val requestedEngine: PlannerEngineId,
    /**
     * Standing exercise settings snapshots. A change limited to these never triggers generation, so
     * the displayed draft/accepted plan is preserved; it is distinct from the derived
     * [PlanRequest.exercisePreferences]/[PlanRequest.excludedExerciseIds], which may not change when
     * an exclusion's expiry is renewed or an expired row is removed.
     */
    val exercisePreferences: Map<String, ExercisePreference> = emptyMap(),
    val exerciseExclusions: List<ExerciseExclusion> = emptyList(),
    val equipmentContext: String? = null
)
