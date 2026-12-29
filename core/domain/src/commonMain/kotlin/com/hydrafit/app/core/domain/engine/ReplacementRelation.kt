package com.hydrafit.app.core.domain.engine

/**
 * How a replacement candidate relates to the slot's original exercise. The picker shows same-pattern
 * candidates first, then close alternatives (same work class and shared primary muscles), then the
 * rest of the equipment-available library for explicit browsing.
 */
enum class ReplacementRelation {
    SAME_PATTERN,
    CLOSE,
    OTHER
}

fun replacementRelation(
    originalPattern: com.hydrafit.app.core.domain.equipment.MovementPattern,
    originalInvolvements: Map<com.hydrafit.app.core.domain.fatigue.MuscleGroup, Double>,
    candidate: com.hydrafit.app.core.domain.equipment.Exercise
): ReplacementRelation {
    if (candidate.movementPattern == originalPattern) return ReplacementRelation.SAME_PATTERN
    if (candidate.movementPattern.isCompound != originalPattern.isCompound) {
        return ReplacementRelation.OTHER
    }
    val originalMain = originalInvolvements.filterValues { it >= 0.5 }.keys
    val candidateMain = candidate.effectiveInvolvements.filterValues { it >= 0.5 }.keys
    return if (originalMain.any { it in candidateMain }) {
        ReplacementRelation.CLOSE
    } else {
        ReplacementRelation.OTHER
    }
}
