package com.obdclean.app.domain.model

enum class FuelType(
    val label: String,
    val shortLabel: String,
    val stoichiometricAfr: Double,
    val densityGramsPerLiter: Double
) {
    GASOLINE_E27(
        label = "Gasolina E27",
        shortLabel = "Gasolina",
        stoichiometricAfr = 13.2,
        densityGramsPerLiter = 748.0
    ),
    ETHANOL_E100(
        label = "Etanol E100",
        shortLabel = "Etanol",
        stoichiometricAfr = 9.0,
        densityGramsPerLiter = 789.0
    ),
    DIESEL(
        label = "Diesel",
        shortLabel = "Diesel",
        stoichiometricAfr = 14.5,
        densityGramsPerLiter = 835.0
    )
}

data class VehicleProfile(
    val name: String = "Meu Carro",
    val displacementLiters: Double = 1.6,
    val fuelType: FuelType = FuelType.GASOLINE_E27,
    val fuelCalibrationPercent: Int = 100,
    val volumetricEfficiency: Double = 0.82,
    val coolantWarningC: Int = 105,
    val coolantCriticalC: Int = 112,
    val coldEngineRpmLimit: Int = 3500,
    val redlineRpm: Int = 6500
)

enum class DashboardLayoutPreset(
    val label: String,
    val description: String,
    val slotCount: Int
) {
    CLUSTER(
        label = "Cluster Principal",
        description = "2 mostradores hero + 4 cartões de telemetria",
        slotCount = 6
    ),
    TECH_GRID(
        label = "Grade Técnica",
        description = "8 cartões limpos de leitura rápida",
        slotCount = 8
    ),
    MINIMAL_ROAD(
        label = "Minimalista Estrada",
        description = "4 métricas essenciais com fonte gigante",
        slotCount = 4
    )
}
