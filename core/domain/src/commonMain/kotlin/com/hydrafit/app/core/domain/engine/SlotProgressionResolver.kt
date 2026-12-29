package com.hydrafit.app.core.domain.engine

import com.hydrafit.app.core.domain.equipment.EquipmentStationGrid
import com.hydrafit.app.core.domain.equipment.EquipmentTag
import com.hydrafit.app.core.domain.equipment.LOADING_SCALE
import com.hydrafit.app.core.domain.equipment.LoadingInventory
import com.hydrafit.app.core.domain.equipment.calculateDumbbellLoading
import com.hydrafit.app.core.domain.equipment.calculatePlateLoading
import com.hydrafit.app.core.domain.workout.LoadKind
import kotlin.math.round

/** What an approved policy proposes for a slot's next prescription. */
enum class SlotProgressionAction {
    /** Stay inside the rep range: one more repetition at the same load. */
    ADVANCE_REPS,

    /** The range's top was reached: take the chosen load step and return to the range's floor. */
    ADVANCE_LOAD,

    /** No change is proposed; [SlotProgressionSuggestion.reason] explains why. */
    HOLD,

    /** Repeated comparable misses: the user reviews the slot instead of an automatic reduction. */
    REVIEW
}

/** Why a suggestion holds, advances or asks for review. Recorded so the rule, not a guess, explains. */
enum class SlotProgressionReason {
    SUCCESS_STREAK,
    MISS_STREAK,
    INSUFFICIENT_COMPARABLE_WORK,
    NOT_ELIGIBLE,
    PAUSED_DELOAD,
    LOAD_CEILING_REACHED,
    NO_REACHABLE_INCREMENT,
    EQUIPMENT_UNRESOLVED
}

/** One slot's evaluated suggestion. A hold/review carries no target change. */
data class SlotProgressionSuggestion(
    val action: SlotProgressionAction,
    val reason: SlotProgressionReason,
    val currentReps: Int?,
    val currentLoadKg: Double?,
    val suggestedReps: Int?,
    val suggestedLoadKg: Double?,
    val comparableSuccesses: Int,
    val comparableMisses: Int
) {
    /** True only when the suggestion would move the slot's prescription. */
    val changesTarget: Boolean
        get() = suggestedReps != null &&
            suggestedLoadKg != null &&
            (suggestedReps != currentReps || suggestedLoadKg != currentLoadKg)
}

/** One slot's current prescription, its approved policy and the context that bounds a step. */
data class SlotProgressionRequest(
    val exerciseId: String,
    val policy: SlotProgressionPolicy,
    val sets: Int,
    val reps: Int?,
    val loadKind: LoadKind,
    val loadKg: Double?,
    /** The exercise's heaviest reachable load, or null when this caller has no ceiling context. */
    val equipmentCeilingKg: Double? = null,
    /** The active profile's loading inventory, used only when the policy names an equipment id. */
    val loadingInventory: LoadingInventory? = null,
    /** The slot's required equipment, used to resolve a colliding bar/dumbbell identity by kind. */
    val requiredEquipment: Set<EquipmentTag> = emptySet(),
    /** Active machine/station grids; used when no named bar/dumbbell identity is supplied. */
    val stationGrids: Map<EquipmentTag, List<EquipmentStationGrid>> = emptyMap(),
    /** A deload week pauses advances; recorded deload targets are never eligible history. */
    val isDeload: Boolean = false
)

/** One ordered prescription and the policy that governs how it advances. */
data class OrderedSlotProgressionRequest(
    val exerciseId: String,
    val targets: SlotSetTargets,
    val policy: SlotProgressionPolicy,
    /** A deload week pauses advances; recorded deload targets are never eligible history. */
    val isDeload: Boolean = false
)

/** An ordered prescription's evaluated suggestion. A hold or review carries no replacement. */
data class OrderedSlotProgressionSuggestion(
    val action: SlotProgressionAction,
    val reason: SlotProgressionReason,
    val suggested: SlotSetTargets?,
    val comparableSuccesses: Int,
    val comparableMisses: Int
)

/**
 * Streak thresholds for one slot. The defaults mirror the existing load-progression rule and remain
 * product defaults, not physiological findings.
 */
data class SlotProgressionConfig(
    val successStreak: Int = DEFAULT_SUCCESS_STREAK,
    val failureStreak: Int = DEFAULT_FAILURE_STREAK
) {
    init {
        require(successStreak >= 1) { "successStreak must be at least 1" }
        require(failureStreak >= 1) { "failureStreak must be at least 1" }
    }

    companion object {
        const val DEFAULT_SUCCESS_STREAK: Int = 3
        const val DEFAULT_FAILURE_STREAK: Int = 3
    }
}

/**
 * Evaluates one slot's approved policy against its own recorded, comparable history.
 *
 * Comparability is the slot's current prescription: an exposure counts only when its recorded target
 * names the same exercise, set count, rep count, load and load kind, is a typed external or added-load
 * rep target, and is not a deload. Any other exposure — a changed prescription, a legacy row with no
 * target, a bodyweight, timed, distance or force target, or an unjudgeable session — breaks the run
 * without counting as a miss, so missing evidence never becomes demonstrated failure.
 *
 * A run of comparable successes advances the prescription; a run of comparable misses asks for review
 * and never removes load automatically. The load step is the user's own number, snapped to the named
 * equipment's real grid when the policy provides one; the grid is solved in the inventory's native
 * unit and converted back.
 */
class ResolveSlotProgressionUseCase(
    private val config: SlotProgressionConfig = SlotProgressionConfig()
) {

    operator fun invoke(
        request: SlotProgressionRequest,
        history: ProgressionHistory,
        nowMillis: Long
    ): SlotProgressionSuggestion {
        val current = request.currentPrescriptionOrNull()
            ?: return hold(request, SlotProgressionReason.NOT_ELIGIBLE)
        if (request.isDeload) return hold(request, SlotProgressionReason.PAUSED_DELOAD)

        val run = trailingRun(request, current, history, nowMillis)
        return when {
            run.successes >= config.successStreak -> advance(request, current, run)
            run.misses >= config.failureStreak -> hold(request, SlotProgressionReason.MISS_STREAK)
                .copy(
                    action = SlotProgressionAction.REVIEW,
                    comparableSuccesses = run.successes,
                    comparableMisses = run.misses
                )

            else -> hold(request, SlotProgressionReason.INSUFFICIENT_COMPARABLE_WORK).copy(
                comparableSuccesses = run.successes,
                comparableMisses = run.misses
            )
        }
    }

    /**
     * Evaluates an ordered prescription: a session counts as a success only when every prescribed slot
     * satisfied its own target, so a surplus set can never substitute for a missed one. The advance
     * mirrors the scalar rule — one more repetition on every set while the whole prescription stays
     * inside the policy's range, then the chosen load step with reps back at the range floor.
     * Only external-load slots are scoreable; an ordered added-load or timed prescription holds
     * [SlotProgressionReason.NOT_ELIGIBLE] rather than being judged as repeated misses.
     */
    fun resolveOrdered(
        request: OrderedSlotProgressionRequest,
        history: ProgressionHistory,
        nowMillis: Long
    ): OrderedSlotProgressionSuggestion {
        if (request.isDeload) return orderedHold(request, SlotProgressionReason.PAUSED_DELOAD)
        if (request.targets.targets.any { it.reps == null }) {
            // Timed or duration-only ordered work has no rep-derived target to advance.
            return orderedHold(request, SlotProgressionReason.NOT_ELIGIBLE)
        }
        if (request.targets.targets.any { it.loadKind != LoadKind.EXTERNAL }) {
            // An ordered prescription is a fixed set of external-load slots. Added-load work is
            // scalar progression's business; scored here it could only ever register as a miss and
            // ask for review, so it is ineligible instead.
            return orderedHold(request, SlotProgressionReason.NOT_ELIGIBLE)
        }
        val run = trailingOrderedRun(request, history, nowMillis)
        return when {
            run.successes >= config.successStreak -> advanceOrdered(request, run)
            run.misses >= config.failureStreak -> orderedHold(
                request,
                SlotProgressionReason.MISS_STREAK
            ).copy(
                action = SlotProgressionAction.REVIEW,
                comparableSuccesses = run.successes,
                comparableMisses = run.misses
            )

            else -> orderedHold(request, SlotProgressionReason.INSUFFICIENT_COMPARABLE_WORK).copy(
                comparableSuccesses = run.successes,
                comparableMisses = run.misses
            )
        }
    }

    /** The trailing comparable run over ordered sessions, reset by any unjudgeable exposure. */
    private fun trailingOrderedRun(
        request: OrderedSlotProgressionRequest,
        history: ProgressionHistory,
        nowMillis: Long
    ): Run {
        var successes = 0
        var misses = 0
        val exposures = history.orderedExposures(request.exerciseId, request.targets, nowMillis)
        for (exposure in exposures) {
            when (exposure.outcome) {
                ProgressionExposureOutcome.SUCCESS -> {
                    successes++
                    misses = 0
                }

                ProgressionExposureOutcome.MISS -> {
                    misses++
                    successes = 0
                }

                ProgressionExposureOutcome.UNKNOWN -> {
                    successes = 0
                    misses = 0
                }
            }
        }
        return Run(successes, misses)
    }

    private fun advanceOrdered(
        request: OrderedSlotProgressionRequest,
        run: Run
    ): OrderedSlotProgressionSuggestion {
        val targets = request.targets.targets
        val atTop = targets.all { requireNotNull(it.reps) >= request.policy.maxReps }
        if (atTop && targets.any { it.weightKg == null }) {
            // The step needs a numeric load on every set; a blank load has nothing to step from.
            return orderedHold(request, SlotProgressionReason.NOT_ELIGIBLE).copy(
                comparableSuccesses = run.successes,
                comparableMisses = run.misses
            )
        }
        val advanced = if (atTop) {
            targets.map { target ->
                target.copy(
                    reps = request.policy.minReps,
                    weightKg = roundToGram(
                        requireNotNull(target.weightKg) + request.policy.incrementKg
                    )
                )
            }
        } else {
            targets.map { target -> target.copy(reps = requireNotNull(target.reps) + 1) }
        }
        return OrderedSlotProgressionSuggestion(
            action = if (atTop) {
                SlotProgressionAction.ADVANCE_LOAD
            } else {
                SlotProgressionAction.ADVANCE_REPS
            },
            reason = SlotProgressionReason.SUCCESS_STREAK,
            suggested = SlotSetTargets.of(advanced),
            comparableSuccesses = run.successes,
            comparableMisses = run.misses
        )
    }

    private fun orderedHold(
        request: OrderedSlotProgressionRequest,
        reason: SlotProgressionReason
    ): OrderedSlotProgressionSuggestion = OrderedSlotProgressionSuggestion(
        action = SlotProgressionAction.HOLD,
        reason = reason,
        suggested = null,
        comparableSuccesses = 0,
        comparableMisses = 0
    )

    /** The trailing comparable run, reset by any non-comparable or unjudgeable exposure. */
    private fun trailingRun(
        request: SlotProgressionRequest,
        current: CurrentPrescription,
        history: ProgressionHistory,
        nowMillis: Long
    ): Run {
        var successes = 0
        var misses = 0
        for (exposure in history.exposures(request.exerciseId, nowMillis, request.loadKind)) {
            if (!exposure.isComparableWith(current, request)) {
                successes = 0
                misses = 0
                continue
            }
            when (exposure.outcome) {
                ProgressionExposureOutcome.SUCCESS -> {
                    successes++
                    misses = 0
                }

                ProgressionExposureOutcome.MISS -> {
                    misses++
                    successes = 0
                }

                ProgressionExposureOutcome.UNKNOWN -> {
                    successes = 0
                    misses = 0
                }
            }
        }
        return Run(successes, misses)
    }

    /** Inside the range: one more repetition. At its top: the load step, back to the range floor. */
    private fun advance(
        request: SlotProgressionRequest,
        current: CurrentPrescription,
        run: Run
    ): SlotProgressionSuggestion {
        if (current.reps < request.policy.maxReps) {
            return suggestion(
                request = request,
                action = SlotProgressionAction.ADVANCE_REPS,
                reason = SlotProgressionReason.SUCCESS_STREAK,
                current = current,
                reps = current.reps + 1,
                loadKg = current.loadKg,
                run = run
            )
        }
        val next = nextLoad(request, current.loadKg)
        return when (next.outcome) {
            LoadStepOutcome.REACHABLE -> suggestion(
                request = request,
                action = SlotProgressionAction.ADVANCE_LOAD,
                reason = SlotProgressionReason.SUCCESS_STREAK,
                current = current,
                reps = request.policy.minReps,
                loadKg = requireNotNull(next.loadKg),
                run = run
            )

            LoadStepOutcome.CEILING_BLOCKED ->
                hold(request, SlotProgressionReason.LOAD_CEILING_REACHED).copy(run = run)

            LoadStepOutcome.EQUIPMENT_UNRESOLVED ->
                hold(request, SlotProgressionReason.EQUIPMENT_UNRESOLVED).copy(run = run)

            LoadStepOutcome.NO_REACHABLE_VALUE ->
                hold(request, SlotProgressionReason.NO_REACHABLE_INCREMENT).copy(run = run)
        }
    }

    /**
     * The next loadable weight for the policy's step. A named equipment identity is resolved against
     * the active inventory's own grid; without one the user's numeric step applies directly. Either way
     * a known ceiling blocks an increase the equipment cannot provide.
     */
    private fun nextLoad(request: SlotProgressionRequest, currentLoadKg: Double): LoadStep {
        val target = roundToGram(currentLoadKg + request.policy.incrementKg)
        val equipmentId = request.policy.equipmentId
        val resolved = if (equipmentId == null) {
            val grids = request.requiredEquipment
                .flatMap { tag -> request.stationGrids[tag].orEmpty() }
                .distinct()
            if (grids.isEmpty()) {
                LoadStep(LoadStepOutcome.REACHABLE, target)
            } else {
                val reachable = grids.mapNotNull { grid ->
                    if (target > grid.maxWeightKg) return@mapNotNull null
                    val first = if (target <= grid.minWeightKg) {
                        grid.minWeightKg
                    } else {
                        val steps = kotlin.math.ceil(
                            (target - grid.minWeightKg) / grid.incrementKg - 1e-9
                        ).toLong()
                        grid.minWeightKg + steps * grid.incrementKg
                    }
                    roundToGram(first).takeIf { it <= grid.maxWeightKg + 1e-9 }
                }.minOrNull()
                if (reachable == null || reachable <= currentLoadKg) {
                    LoadStep(LoadStepOutcome.NO_REACHABLE_VALUE, null)
                } else {
                    LoadStep(LoadStepOutcome.REACHABLE, reachable)
                }
            }
        } else {
            resolveOnEquipmentGrid(request, equipmentId, target)
        }
        if (resolved.outcome != LoadStepOutcome.REACHABLE) return resolved
        val next = requireNotNull(resolved.loadKg)
        return when {
            next <= currentLoadKg -> LoadStep(LoadStepOutcome.NO_REACHABLE_VALUE, null)
            request.equipmentCeilingKg != null && next > request.equipmentCeilingKg ->
                LoadStep(LoadStepOutcome.CEILING_BLOCKED, null)

            else -> LoadStep(LoadStepOutcome.REACHABLE, next)
        }
    }

    /**
     * Snaps [targetKg] onto the named bar's or dumbbell's real grid: the exact weight when it is
     * loadable, otherwise the nearest loadable weight above it. Inventory ticks are native to the
     * profile's unit, so a pound grid converts the kilogram target before solving and converts the
     * result back; a kilogram is never compared against raw pound ticks. An identity absent from the
     * inventory, or an inventory with no supported unit, is [LoadStepOutcome.EQUIPMENT_UNRESOLVED].
     * A grid that simply offers no value at or above the target is
     * [LoadStepOutcome.NO_REACHABLE_VALUE] instead, so the recorded reason names the real cause.
     */
    private fun resolveOnEquipmentGrid(
        request: SlotProgressionRequest,
        equipmentId: String,
        targetKg: Double
    ): LoadStep {
        val inventory = request.loadingInventory
            ?: return LoadStep(LoadStepOutcome.EQUIPMENT_UNRESOLVED, null)
        val unit = unitFor(inventory)
            ?: return LoadStep(LoadStepOutcome.EQUIPMENT_UNRESOLVED, null)
        val hasBar = inventory.bars.any { it.id == equipmentId }
        val hasDumbbell = inventory.dumbbells.any { it.id == equipmentId }
        if (!hasBar && !hasDumbbell) return LoadStep(LoadStepOutcome.EQUIPMENT_UNRESOLVED, null)
        // A bar and dumbbell may share an id. Prefer the slot's own equipment kind when it names
        // one, falling back to whichever implement actually exists for legacy empty contexts.
        val slotUsesDumbbell = EquipmentTag.DUMBBELL in request.requiredEquipment
        val slotUsesBar = request.requiredEquipment.any { it in BAR_EQUIPMENT }
        val isBar = when {
            slotUsesDumbbell && !slotUsesBar -> false
            slotUsesBar && !slotUsesDumbbell -> true
            else -> hasBar
        }
        if ((isBar && !hasBar) || (!isBar && !hasDumbbell)) {
            return LoadStep(LoadStepOutcome.EQUIPMENT_UNRESOLVED, null)
        }
        val targetTicks = round(unit.kilogramsToDisplay(targetKg) * LOADING_SCALE)
        if (!targetTicks.isFinite() || targetTicks < 0.0 || targetTicks > MAX_TICKS.toDouble()) {
            return LoadStep(LoadStepOutcome.NO_REACHABLE_VALUE, null)
        }
        val ticks = if (isBar) {
            calculatePlateLoading(inventory, equipmentId, targetTicks.toInt())
                .let { it.exact?.totalTicks ?: it.upper?.totalTicks }
        } else {
            calculateDumbbellLoading(inventory, equipmentId, targetTicks.toInt())
                .let { it.exact?.perDumbbellTicks ?: it.upper?.perDumbbellTicks }
        }
        return ticks
            ?.let { nativeTicks ->
                val kg = unit.displayToKilograms(nativeTicks.toDouble() / LOADING_SCALE)
                LoadStep(LoadStepOutcome.REACHABLE, roundToGram(kg))
            }
            ?: LoadStep(LoadStepOutcome.NO_REACHABLE_VALUE, null)
    }

    private fun suggestion(
        request: SlotProgressionRequest,
        action: SlotProgressionAction,
        reason: SlotProgressionReason,
        current: CurrentPrescription,
        reps: Int,
        loadKg: Double,
        run: Run
    ): SlotProgressionSuggestion = SlotProgressionSuggestion(
        action = action,
        reason = reason,
        currentReps = current.reps,
        currentLoadKg = current.loadKg,
        suggestedReps = reps,
        suggestedLoadKg = loadKg,
        comparableSuccesses = run.successes,
        comparableMisses = run.misses
    )

    private fun hold(
        request: SlotProgressionRequest,
        reason: SlotProgressionReason
    ): SlotProgressionSuggestion = SlotProgressionSuggestion(
        action = SlotProgressionAction.HOLD,
        reason = reason,
        currentReps = request.reps,
        currentLoadKg = request.loadKg,
        suggestedReps = null,
        suggestedLoadKg = null,
        comparableSuccesses = 0,
        comparableMisses = 0
    )

    /** Restates the observed run on a hold/review suggestion, so the reason carries its evidence. */
    private fun SlotProgressionSuggestion.copy(run: Run): SlotProgressionSuggestion =
        copy(comparableSuccesses = run.successes, comparableMisses = run.misses)

    /**
     * The slot's judgeable current prescription, or null when the policy cannot apply: a timed or
     * distance slot, a bodyweight/legacy load kind, or a blank/explicit-zero load that cannot
     * establish weighted success. External and added load use the same rule; the load kind only has
     * to match between the recorded target and today's prescription.
     */
    private fun SlotProgressionRequest.currentPrescriptionOrNull(): CurrentPrescription? {
        if (reps == null || sets < 1) return null
        if (loadKind != LoadKind.EXTERNAL && loadKind != LoadKind.ADDED) return null
        val load = loadKg ?: return null
        if (!load.isFinite() || load <= 0.0) return null
        return CurrentPrescription(reps = reps, loadKg = roundToGram(load))
    }

    private fun ProgressionExposure.isComparableWith(
        current: CurrentPrescription,
        request: SlotProgressionRequest
    ): Boolean {
        val recorded = target ?: return false
        return recorded.exerciseId == request.exerciseId &&
            recorded.sets == request.sets &&
            recorded.reps == current.reps &&
            recorded.durationSeconds == null &&
            recorded.distanceMeters == null &&
            recorded.forceNewtons == null &&
            recorded.loadKind == request.loadKind &&
            !recorded.isDeload &&
            recorded.weightKg != null &&
            // A different approved rule is a different prescription context: work earned under
            // another policy is never stitched into this one's streak.
            recorded.progressionPolicy == request.policy &&
            roundToGram(requireNotNull(recorded.weightKg)) == current.loadKg
    }

    private data class CurrentPrescription(val reps: Int, val loadKg: Double)

    private data class Run(val successes: Int, val misses: Int)

    private data class LoadStep(val outcome: LoadStepOutcome, val loadKg: Double?)

    private enum class LoadStepOutcome {
        REACHABLE,
        CEILING_BLOCKED,
        NO_REACHABLE_VALUE,
        EQUIPMENT_UNRESOLVED
    }

    private companion object {
        const val MAX_TICKS = 2_000 * LOADING_SCALE
        val BAR_EQUIPMENT = setOf(EquipmentTag.BARBELL, EquipmentTag.EZ_BAR, EquipmentTag.TRAP_BAR)

        /** Keeps decimal steps free of binary-float noise without changing the user's number. */
        fun roundToGram(value: Double): Double = round(value * 1_000.0) / 1_000.0
    }
}
