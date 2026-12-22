package com.hydrafit.app.core.domain.engine

import com.hydrafit.app.core.domain.equipment.Exercise
import com.hydrafit.app.core.domain.equipment.ExerciseLoadCapability
import com.hydrafit.app.core.domain.fatigue.FatigueConfig
import com.hydrafit.app.core.domain.fatigue.MuscleGroup
import com.hydrafit.app.core.domain.workout.LoadKind
import com.hydrafit.app.core.domain.workout.WorkoutLoadPolicy
import kotlin.math.roundToInt

/**
 * Shared guard for model-backed plans. It drops exercises that are unknown or need unselected
 * equipment, applies the requested set count and the compound/isolation rep scheme (or the app's
 * preferred timed measure for a timed exercise), and rejects a plan that is not a complete week.
 * Returns null when the plan should be discarded.
 */
class WeeklyPlanSanitizer(
    private val catalog: ExerciseCatalog,
    private val volumeAwareReps: VolumeAwareReps = VolumeAwareReps(),
    private val varietyEnforcer: PlanVarietyEnforcer = PlanVarietyEnforcer(),
    private val periodization: PeriodizationConfig = PeriodizationConfig(),
    private val weightConfig: SuggestedWeightConfig = SuggestedWeightConfig(),
    private val applySetPrescription: ApplySetPrescriptionRecipeUseCase =
        ApplySetPrescriptionRecipeUseCase(),
    private val fatigueConfig: FatigueConfig = FatigueConfig()
) {

    suspend fun sanitize(plan: WeeklyPlan, request: PlanRequest): WeeklyPlan? {
        val minSets = DeterministicWorkoutPlannerEngine.MIN_SETS
        val maxSets = DeterministicWorkoutPlannerEngine.MAX_SETS
        require(request.setsPerExercise in minSets..maxSets) {
            "setsPerExercise must be between $minSets and $maxSets"
        }
        require(request.accessorySetsPerExercise in minSets..maxSets) {
            "accessorySetsPerExercise must be between $minSets and $maxSets"
        }
        val usable = PlannerCandidateEligibility.candidates(catalog.all(), request)
            .associateBy { it.id }
        val isDeload = request.isDeload
        // The same arm set rule the deterministic engine uses, from the requested focus schedule.
        val scheduledFocuses = SplitResolver.focusSequence(
            request.splitPreference,
            request.daysPerWeek
        )
        val armSetsPerExercise = if (isDeload) {
            emptyMap()
        } else {
            val armTarget = DirectArmCoverage.targetSetsPerMuscle(
                request.daysPerWeek,
                request.goal,
                request.sessionLength
            )
            listOf(MuscleGroup.BICEPS, MuscleGroup.TRICEPS).associateWith { muscle ->
                DirectArmCoverage.setsPerArmExercise(
                    muscle,
                    scheduledFocuses,
                    armTarget,
                    request.accessorySetsPerExercise,
                    request.sessionLength
                )
            }
        }

        val days = plan.days.mapIndexed { dayIndex, day ->
            val fatigue = request.fatigueForWorkout(dayIndex)
            day.copy(
                exercises = day.exercises.mapNotNull { planned ->
                    val exercise = usable[planned.exerciseId] ?: return@mapNotNull null
                    val setDecision =
                        setsFor(exercise, request, isDeload, armSetsPerExercise, fatigue)
                    val sets = setDecision.finalSets
                    val preferredMeasure =
                        ExerciseMeasureDefaults.preferredMeasure(exercise.id)
                    if (preferredMeasure is ExerciseMeasure.Timed) {
                        return@mapNotNull timedExercise(
                            planned = planned,
                            exercise = exercise,
                            setDecision = setDecision,
                            durationSeconds = preferredMeasure.durationSeconds,
                            isDeload = isDeload
                        )
                    }
                    // The deterministic engine's double progression decides reps here too.
                    val isCompound = exercise.movementPattern.isCompound
                    val range = request.goal.repRange(isCompound, exercise.isUnilateral)
                    val repTarget =
                        request.repTargetFor(exercise.id, isCompound, exercise.isUnilateral)
                    val reps = repTarget.reps
                    val capability = exercise.loadCapability
                    val intensityScale = if (isDeload) periodization.deloadIntensityScale else 1.0
                    // The model may propose a number, but the app decides its meaning: only external
                    // resistance keeps one. A bodyweight or added-load exercise is sanitized to a
                    // typed no-number prescription without discarding the selection.
                    val allowed = WorkoutLoadPolicy.allowsAutomaticLoad(capability)
                    val lowRepFloor = if (allowed &&
                        reps < BuildPlannerLoadInputsUseCase.MIN_MANUAL_PR_REPS_FOR_FLOOR
                    ) {
                        request.lowRepManualFloorsKg[exercise.id]
                    } else {
                        null
                    }
                    // A low-rep PR supplies evidence for a short prescription, so it lifts the
                    // evidence gate only there; it never becomes a rep-range prescription's floor.
                    val withheldForEvidence = exercise.id in request.withheldWeightExerciseIds &&
                        lowRepFloor == null
                    val proposed = planned.suggestedWeightKg
                        ?.takeIf {
                            request.includeWorkoutData &&
                                !withheldForEvidence &&
                                it > 0.0 &&
                                it <= MAX_SUGGESTED_WEIGHT_KG
                        }
                        ?.let { weight -> weight * intensityScale }
                    // A held load from double progression is the app's own number from recorded
                    // history, so it replaces the model's proposal like the deterministic engine's
                    // conversion would, independent of workout-data sharing.
                    val heldLoad = repTarget.heldLoadKg
                        ?.takeIf {
                            allowed && it > 0.0 && exercise.id !in request.withheldWeightExerciseIds
                        }
                        ?.let { it * intensityScale }
                    val progressedCap = request.recentWeightCaps[exercise.id]
                    val effectiveOneRepMax = when {
                        !allowed -> null
                        lowRepFloor != null &&
                            (progressedCap == null || lowRepFloor > progressedCap) -> lowRepFloor
                        else -> progressedCap
                    }
                    val rawBound = effectiveOneRepMax?.let {
                        it * weightConfig.intensityForReps(reps) * intensityScale
                    }
                    val bound = rawBound?.let(weightConfig::roundToIncrement)
                    val ceiling = EquipmentWeightLimit.ceilingFor(
                        exercise,
                        request.equipmentMaxWeights
                    )
                    val uncapped = if (proposed == null) {
                        null
                    } else if (bound == null) {
                        proposed
                    } else {
                        minOf(proposed, bound)
                    }
                    // Inventory parity needs the raw bound: re-rounding an already-rounded value
                    // could keep 27.5 kg on a grid whose reachable load is 25 kg.
                    val rawUncapped = if (proposed == null) {
                        null
                    } else if (rawBound == null) {
                        proposed
                    } else {
                        minOf(proposed, rawBound)
                    }
                    // A saved implement re-rounds the accepted bound down onto a real load; without
                    // one the model's own value keeps its existing treatment.
                    val externalSuggestedWeightKg = if (allowed && heldLoad != null) {
                        when (
                            val resolution = resolvePlannedLoad(
                                inventory = request.loadingInventory,
                                equipmentId = null,
                                requiredEquipment = exercise.requiredEquipment,
                                stationGrids = request.stationGrids,
                                boundKg = heldLoad,
                                ceilingKg = ceiling
                            )
                        ) {
                            InventoryLoadResolution.NoApplicableInventory ->
                                EquipmentWeightLimit.clamp(
                                    weightConfig.roundToIncrement(heldLoad),
                                    ceiling
                                )
                            is InventoryLoadResolution.Reachable -> resolution.weightKg
                            InventoryLoadResolution.NoReachableLoad -> null
                        }
                    } else if (allowed) {
                        rawUncapped?.let { bound ->
                            when (
                                val resolution = resolvePlannedLoad(
                                    inventory = request.loadingInventory,
                                    equipmentId = null,
                                    requiredEquipment = exercise.requiredEquipment,
                                    stationGrids = request.stationGrids,
                                    boundKg = bound,
                                    ceilingKg = ceiling
                                )
                            ) {
                                InventoryLoadResolution.NoApplicableInventory ->
                                    uncapped?.let { EquipmentWeightLimit.clamp(it, ceiling) }

                                is InventoryLoadResolution.Reachable -> resolution.weightKg
                                InventoryLoadResolution.NoReachableLoad -> null
                            }
                        }
                    } else {
                        null
                    }
                    // A model number never becomes added load: EX-02-A prescribes the recorded number
                    // advanced by the app's own streak rule, or nothing at all.
                    val addedSuggestedWeightKg =
                        if (!allowed && capability == ExerciseLoadCapability.BODYWEIGHT_ADDABLE) {
                            request.suggestedAddedLoadsKg[exercise.id]
                                ?.takeIf { it.isFinite() && it > 0.0 }
                                ?.let(weightConfig::roundToIncrement)
                        } else {
                            null
                        }
                    val suggestedWeightKg = externalSuggestedWeightKg ?: addedSuggestedWeightKg
                    val ceilingBinds = ceiling != null && uncapped != null && uncapped > ceiling
                    // A model number is only "accepted" when the app keeps a numeric load for this
                    // exercise; a discarded proposal must not also claim an applied bound or ceiling.
                    val retained = allowed && proposed != null && heldLoad == null
                    val boundedByProgression = retained && bound != null && bound < proposed
                    val cappedByEquipment = retained && ceilingBinds
                    val unavailableReason = when {
                        // Added load is the app's own recorded value, so it never depends on a model
                        // proposal or on workout-data sharing.
                        addedSuggestedWeightKg != null -> null
                        heldLoad != null && externalSuggestedWeightKg != null -> null
                        capability == ExerciseLoadCapability.BODYWEIGHT_ADDABLE ->
                            LoadUnavailableReason.INSUFFICIENT_RECENT_EVIDENCE
                        !allowed -> LoadUnavailableReason.NOT_LOAD_TRACKED
                        !request.includeWorkoutData -> LoadUnavailableReason.AI_DATA_NOT_SHARED
                        exercise.id in request.withheldWeightExerciseIds && lowRepFloor == null ->
                            LoadUnavailableReason.INSUFFICIENT_RECENT_EVIDENCE
                        planned.suggestedWeightKg == null ->
                            LoadUnavailableReason.AI_PROPOSAL_OMITTED
                        proposed == null -> LoadUnavailableReason.AI_PROPOSAL_REJECTED
                        else -> null
                    }
                    val slotKind = when {
                        externalSuggestedWeightKg != null -> LoadKind.EXTERNAL
                        addedSuggestedWeightKg != null -> LoadKind.ADDED
                        else -> WorkoutLoadPolicy.defaultKind(capability)
                    }
                    // The app's own ordered-prescription stage runs after the model's numbers are
                    // settled, so every engine reaches the same shape and a model cannot bypass it.
                    // A manual low-rep PR can supply the short targets even when the slot-level
                    // bound is absent; each target's eligibility is decided by its own reps.
                    val orderedFloor = if (allowed) {
                        request.lowRepManualFloorsKg[exercise.id]
                    } else {
                        null
                    }
                    val orderedGenerationBound = effectiveOneRepMax ?: orderedFloor
                    val setTargets = request.automaticSetPrescription?.let { automatic ->
                        roundOrderedTargetsToInventory(
                            targets = applySetPrescription(
                                AutomaticSetPrescriptionRequest(
                                    automatic = automatic,
                                    sets = sets,
                                    reps = reps,
                                    loadKind = slotKind,
                                    estimatedOneRepMaxKg = orderedGenerationBound,
                                    intensityScale = intensityScale
                                )
                            ),
                            inventory = request.loadingInventory,
                            equipmentId = null,
                            requiredEquipment = exercise.requiredEquipment,
                            estimatedOneRepMaxKg = progressedCap ?: 0.0,
                            intensityScale = intensityScale,
                            ceilingKg = ceiling,
                            weightConfig = weightConfig,
                            stationGrids = request.stationGrids,
                            lowRepOneRepMaxKg = orderedFloor,
                            generatedFromOneRepMaxKg = orderedGenerationBound
                        )
                    }
                    PlannedExercise(
                        exerciseId = exercise.id,
                        sets = sets,
                        reps = reps,
                        suggestedWeightKg = suggestedWeightKg,
                        loadKind = slotKind,
                        loadCapability = capability,
                        setTargets = setTargets,
                        progressionPolicy = SlotProgressionPolicy(
                            minReps = range.first,
                            maxReps = range.last,
                            incrementKg = weightConfig.roundToKg
                        ),
                        explanation = ExerciseTargetExplanation(
                            // The model chose the number; the app only scaled and bounded it, so the
                            // app's adjustments are recorded as separate operations rather than as a
                            // rep-intensity conversion the sanitizer never ran.
                            aiAdjustment = AiLoadExplanation(
                                proposedKg = planned.suggestedWeightKg,
                                proposedAccepted = retained,
                                deloadScaled = isDeload && retained,
                                deloadIntensityScale = intensityScale,
                                progressionBoundKg = if (retained) bound else null,
                                boundedByProgression = boundedByProgression,
                                equipmentCeilingKg = if (retained) ceiling else null,
                                cappedByEquipment = cappedByEquipment
                            ),
                            setCount = setDecision.explanation(isDeload),
                            unavailableReason = unavailableReason,
                            repProgression = RepProgressionExplanation(
                                step = repTarget.step,
                                minReps = range.first,
                                maxReps = range.last,
                                previousReps = request.repProgressions[exercise.id]?.reps,
                                previousWeightKg = request.repProgressions[exercise.id]?.weightKg
                            )
                        )
                    )
                }
            )
        }

        if (days.size < request.daysPerWeek) return null
        if (days.any { it.exercises.size < PlannerExerciseCounts.FLOOR_PER_DAY }) return null
        val trimmed = plan.copy(
            days = days.take(request.daysPerWeek)
                .mapIndexed { index, day -> day.copy(dayIndex = index) },
            weekNumber = request.weekNumber,
            cycleNumber = request.cycleNumber
        )
        val enforced = varietyEnforcer.enforce(trimmed, request) { id ->
            usable[id]?.movementPattern?.isCompound ?: true
        } ?: return null
        val focuses = SplitResolver.focusSequence(request.splitPreference, request.daysPerWeek)
        return enforced.copy(
            armCoverage = DirectArmCoverage.assess(
                days = enforced.days,
                exercisesById = usable,
                compatibleCandidatesByMuscle = DirectArmCoverage.compatibleCandidates(
                    usable.values.toList(),
                    focuses
                ),
                fatigue = request.muscleFatigue,
                isDeload = isDeload,
                targetSets = DirectArmCoverage.targetSetsPerMuscle(
                    request.daysPerWeek,
                    request.goal,
                    request.sessionLength
                ),
                attribution = PlanAttribution.AI_GENERATED
            ),
            explanation = PlanExplanation(
                engine = enforced.engine,
                attribution = PlanAttribution.AI_GENERATED,
                isDeload = isDeload,
                deloadVolumeScale = periodization.deloadVolumeScale,
                deloadIntensityScale = periodization.deloadIntensityScale
            )
        )
    }

    /**
     * Applies the app's preferred measure to a model slot. The model's reps and load are discarded:
     * the duration is the app's product default, never the model's number, and ordered rep targets
     * are not fabricated for a timed slot. Sets keep the same rule as counted work.
     */
    private fun timedExercise(
        planned: PlannedExercise,
        exercise: Exercise,
        setDecision: SetDecision,
        durationSeconds: Int,
        isDeload: Boolean
    ): PlannedExercise {
        val intensityScale = if (isDeload) periodization.deloadIntensityScale else 1.0
        return PlannedExercise(
            exerciseId = exercise.id,
            sets = setDecision.finalSets,
            durationSeconds = durationSeconds,
            loadKind = WorkoutLoadPolicy.defaultKind(exercise.loadCapability),
            loadCapability = exercise.loadCapability,
            explanation = ExerciseTargetExplanation(
                aiAdjustment = AiLoadExplanation(
                    proposedKg = planned.suggestedWeightKg,
                    proposedAccepted = false,
                    deloadScaled = false,
                    deloadIntensityScale = intensityScale,
                    progressionBoundKg = null,
                    boundedByProgression = false,
                    equipmentCeilingKg = null,
                    cappedByEquipment = false
                ),
                setCount = setDecision.explanation(isDeload)
            )
        )
    }

    /** A slot's set count and how it was reached, for the plan and its explanation. */
    private inner class SetDecision(val baseSets: Int, val deloadedSets: Int, val finalSets: Int) {
        fun explanation(isDeload: Boolean) = SetCountExplanation(
            baseSets = baseSets,
            deloadApplied = isDeload,
            deloadVolumeScale = periodization.deloadVolumeScale,
            fatigueEffect = if (finalSets < deloadedSets) {
                FatigueSetEffect.REDUCED
            } else {
                FatigueSetEffect.NONE
            },
            finalSets = finalSets
        )
    }

    /**
     * The deterministic engine's set rule: the compound or accessory count (direct arm work by the
     * split's arm slots), scaled for a deload, and one fewer when the exercise's main muscles are sore.
     */
    private fun setsFor(
        exercise: Exercise,
        request: PlanRequest,
        isDeload: Boolean,
        armSetsPerExercise: Map<MuscleGroup, Int>,
        fatigue: Map<MuscleGroup, Double>
    ): SetDecision {
        val baseSets = when {
            exercise.movementPattern.isCompound -> request.setsPerExercise
            else -> DirectArmCoverage.muscleFor(exercise)?.let { armSetsPerExercise[it] }
                ?: request.accessorySetsPerExercise
        }
        val deloadedSets = if (isDeload) {
            (baseSets * periodization.deloadVolumeScale).roundToInt().coerceAtLeast(1)
        } else {
            baseSets
        }
        val sore = DirectArmCoverage.targetedFatigue(exercise, fatigue, fatigueConfig) >=
            fatigueConfig.reduceThreshold
        val finalSets = (deloadedSets - if (sore) 1 else 0).coerceAtLeast(1)
        return SetDecision(baseSets, deloadedSets, finalSets)
    }

    companion object {
        const val MAX_SUGGESTED_WEIGHT_KG = 1_000.0
    }
}
