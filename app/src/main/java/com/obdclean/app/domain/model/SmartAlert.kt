package com.obdclean.app.domain.model

enum class AlertSeverity(val label: String) {
    WARNING("Atenção"),
    CRITICAL("Crítico")
}

enum class AlertType {
    COOLANT_HIGH,
    COOLANT_CRITICAL,
    ALTERNATOR_FAILURE,
    OVERVOLTAGE,
    LOW_BATTERY_OFF,
    COLD_ENGINE_HIGH_RPM,
    MIL_ACTIVE
}

data class ActiveAlert(
    val type: AlertType,
    val severity: AlertSeverity,
    val title: String,
    val message: String,
    val metricBadge: String,
    val triggeredAtMs: Long,
    val isSilenced: Boolean = false
)
