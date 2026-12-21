package com.obdclean.app.domain.model

enum class FuelEstimationMethod(val label: String) {
    ECU_FUEL_RATE("ECU (015E)"),
    MAF("Sensor MAF"),
    MAP_SPEED_DENSITY("MAP Estimado"),
    UNAVAILABLE("Indisponível")
}

data class TripState(
    val distanceKm: Double = 0.0,
    val elapsedSeconds: Double = 0.0,
    val movingSeconds: Double = 0.0,
    val fuelUsedLiters: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val maxCoolantC: Double? = null,
    val instantLitersPerHour: Double? = null,
    val instantKmPerL: Double? = null,
    val fuelMethod: FuelEstimationMethod = FuelEstimationMethod.UNAVAILABLE,
    val isCutOffActive: Boolean = false,
    val lastUpdatedEpochMs: Long = 0L
) {
    val averageSpeedKmh: Double
        get() = if (elapsedSeconds > 1.0) (distanceKm / (elapsedSeconds / 3600.0)) else 0.0

    val averageKmPerL: Double?
        get() = if (fuelUsedLiters > 0.005 && distanceKm > 0.05) {
            (distanceKm / fuelUsedLiters).coerceIn(0.1, 99.9)
        } else {
            null
        }
}

data class TripSnapshot(
    val distanceKm: Double = 0.0,
    val elapsedSeconds: Double = 0.0,
    val movingSeconds: Double = 0.0,
    val fuelUsedLiters: Double = 0.0,
    val maxSpeedKmh: Double = 0.0,
    val maxCoolantC: Double? = null,
    val lastUpdatedEpochMs: Long = 0L
)
