package com.hydrafit.app.core.domain.equipment

/**
 * A machine or station's reachable load grid: the load range and step a physical machine offers.
 * It keeps planner suggestions on the machine's real weights instead of the generic increment.
 */
data class EquipmentStationGrid(
    val minWeightKg: Double,
    val maxWeightKg: Double,
    val incrementKg: Double
) {
    init {
        require(
            minWeightKg.isFinite() &&
                maxWeightKg.isFinite() &&
                incrementKg.isFinite() &&
                minWeightKg >= 0.0 &&
                maxWeightKg >= minWeightKg &&
                incrementKg > 0.0 &&
                maxWeightKg <= EquipmentStation.MAX_STATION_WEIGHT_KG
        ) {
            "A station grid needs finite 0 <= min <= max <= " +
                "${EquipmentStation.MAX_STATION_WEIGHT_KG} and a positive increment"
        }
    }

    companion object {
        fun fromStation(station: EquipmentStation): EquipmentStationGrid? =
            if (station.retired || !station.hasGrid) {
                null
            } else {
                EquipmentStationGrid(
                    minWeightKg = requireNotNull(station.minWeightKg),
                    maxWeightKg = requireNotNull(station.maxWeightKg),
                    incrementKg = requireNotNull(station.incrementKg)
                )
            }
    }
}
