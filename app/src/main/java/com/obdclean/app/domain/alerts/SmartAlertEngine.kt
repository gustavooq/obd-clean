package com.obdclean.app.domain.alerts

import com.obdclean.app.domain.model.ActiveAlert
import com.obdclean.app.domain.model.AlertSeverity
import com.obdclean.app.domain.model.AlertType
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.ObdSnapshot
import java.util.Locale

data class AlertEvaluationResult(
    val activeAlerts: List<ActiveAlert>,
    val newlyTriggered: List<ActiveAlert>
)

/**
 * Pure stateful alert engine with temporal debounce, hysteresis clearing, and per-trip silencing.
 */
class SmartAlertEngine {
    private val conditionSinceMs = mutableMapOf<AlertType, Long>()
    private val activeMap = linkedMapOf<AlertType, ActiveAlert>()
    private val silencedTypes = mutableSetOf<AlertType>()

    fun resetTripSilences() {
        silencedTypes.clear()
        activeMap.replaceAll { _, alert -> alert.copy(isSilenced = false) }
    }

    fun clearAll() {
        conditionSinceMs.clear()
        activeMap.clear()
        silencedTypes.clear()
    }

    fun silence(type: AlertType): List<ActiveAlert> {
        silencedTypes.add(type)
        activeMap[type]?.let { current ->
            activeMap[type] = current.copy(isSilenced = true)
        }
        return sortedActiveAlerts()
    }

    fun evaluate(snapshot: ObdSnapshot, profile: VehicleProfile, nowMs: Long): AlertEvaluationResult {
        val newlyTriggered = mutableListOf<ActiveAlert>()
        val coolant = snapshot.coolantTempC
        val rpm = snapshot.rpm
        val voltage = snapshot.batteryVoltage
        val milOn = snapshot.milStatus?.milOn == true

        // 1. Coolant Critical (supersedes Coolant High visually while active)
        val critLimit = profile.coolantCriticalC.toDouble()
        evaluateRule(
            type = AlertType.COOLANT_CRITICAL,
            conditionActive = coolant != null && coolant >= critLimit,
            clearCondition = coolant != null && coolant < (critLimit - 6.0),
            debounceMs = 3_000L,
            nowMs = nowMs,
            newlyTriggered = newlyTriggered
        ) {
            ActiveAlert(
                type = AlertType.COOLANT_CRITICAL,
                severity = AlertSeverity.CRITICAL,
                title = "SUPERAQUECIMENTO CRÍTICO",
                message = "Temperatura do motor em ${coolant!!.toInt()} °C. Pare o veículo em local seguro imediatamente.",
                metricBadge = "${coolant.toInt()} °C",
                triggeredAtMs = nowMs,
                isSilenced = AlertType.COOLANT_CRITICAL in silencedTypes
            )
        }

        // 2. Coolant High Warning (only when critical isn't active)
        val warnLimit = profile.coolantWarningC.toDouble()
        val isCriticalActive = AlertType.COOLANT_CRITICAL in activeMap
        evaluateRule(
            type = AlertType.COOLANT_HIGH,
            conditionActive = !isCriticalActive && coolant != null && coolant >= warnLimit,
            clearCondition = isCriticalActive || (coolant != null && coolant < (warnLimit - 5.0)),
            debounceMs = 5_000L,
            nowMs = nowMs,
            newlyTriggered = newlyTriggered
        ) {
            ActiveAlert(
                type = AlertType.COOLANT_HIGH,
                severity = AlertSeverity.WARNING,
                title = "Temperatura do motor alta",
                message = "Arrefecimento em ${coolant!!.toInt()} °C. Evite forçar o motor e observe a ventoinha.",
                metricBadge = "${coolant.toInt()} °C",
                triggeredAtMs = nowMs,
                isSilenced = AlertType.COOLANT_HIGH in silencedTypes
            )
        }

        // 3. Alternator / Charging Failure (engine running > 500 rpm and voltage < 13.0 V for 10s)
        evaluateRule(
            type = AlertType.ALTERNATOR_FAILURE,
            conditionActive = rpm != null && rpm > 500.0 && voltage != null && voltage < 13.0,
            clearCondition = voltage != null && voltage >= 13.4,
            debounceMs = 10_000L,
            nowMs = nowMs,
            newlyTriggered = newlyTriggered
        ) {
            val vStr = formatVolt(voltage!!)
            ActiveAlert(
                type = AlertType.ALTERNATOR_FAILURE,
                severity = AlertSeverity.CRITICAL,
                title = "Falha de carga (Alternador)",
                message = "Motor ligado mas tensão em $vStr. A bateria não está carregando.",
                metricBadge = vStr,
                triggeredAtMs = nowMs,
                isSilenced = AlertType.ALTERNATOR_FAILURE in silencedTypes
            )
        }

        // 4. Overvoltage (> 15.0 V for 5s)
        evaluateRule(
            type = AlertType.OVERVOLTAGE,
            conditionActive = voltage != null && voltage > 15.0,
            clearCondition = voltage != null && voltage <= 14.6,
            debounceMs = 5_000L,
            nowMs = nowMs,
            newlyTriggered = newlyTriggered
        ) {
            val vStr = formatVolt(voltage!!)
            ActiveAlert(
                type = AlertType.OVERVOLTAGE,
                severity = AlertSeverity.CRITICAL,
                title = "Sobrecarga elétrica",
                message = "Tensão acima do seguro ($vStr). Possível falha no regulador de voltagem.",
                metricBadge = vStr,
                triggeredAtMs = nowMs,
                isSilenced = AlertType.OVERVOLTAGE in silencedTypes
            )
        }

        // 5. Low Battery with Engine Off (rpm == 0 and voltage < 11.8 V for 5s)
        evaluateRule(
            type = AlertType.LOW_BATTERY_OFF,
            conditionActive = (rpm == null || rpm < 100.0) && voltage != null && voltage < 11.8,
            clearCondition = (rpm != null && rpm >= 400.0) || (voltage != null && voltage >= 12.1),
            debounceMs = 5_000L,
            nowMs = nowMs,
            newlyTriggered = newlyTriggered
        ) {
            val vStr = formatVolt(voltage!!)
            ActiveAlert(
                type = AlertType.LOW_BATTERY_OFF,
                severity = AlertSeverity.WARNING,
                title = "Bateria fraca",
                message = "Tensão em $vStr com motor desligado. Evite deixar som/central ligados sem dar partida.",
                metricBadge = vStr,
                triggeredAtMs = nowMs,
                isSilenced = AlertType.LOW_BATTERY_OFF in silencedTypes
            )
        }

        // 6. Cold Engine High RPM (coolant < 60 °C and RPM > limit for 2s)
        val coldRpmLimit = profile.coldEngineRpmLimit.toDouble()
        evaluateRule(
            type = AlertType.COLD_ENGINE_HIGH_RPM,
            conditionActive = coolant != null && coolant < 60.0 && rpm != null && rpm > coldRpmLimit,
            clearCondition = (coolant != null && coolant >= 60.0) || (rpm != null && rpm < (coldRpmLimit - 500.0)),
            debounceMs = 2_000L,
            nowMs = nowMs,
            newlyTriggered = newlyTriggered
        ) {
            ActiveAlert(
                type = AlertType.COLD_ENGINE_HIGH_RPM,
                severity = AlertSeverity.WARNING,
                title = "Motor frio em giro alto",
                message = "Água a ${coolant!!.toInt()} °C e rotação em ${rpm!!.toInt()} rpm. Aguarde aquecer antes de acelerar forte.",
                metricBadge = "${rpm.toInt()} rpm",
                triggeredAtMs = nowMs,
                isSilenced = AlertType.COLD_ENGINE_HIGH_RPM in silencedTypes
            )
        }

        // 7. MIL / Check Engine Light Active
        evaluateRule(
            type = AlertType.MIL_ACTIVE,
            conditionActive = milOn,
            clearCondition = snapshot.milStatus != null && !milOn,
            debounceMs = 0L,
            nowMs = nowMs,
            newlyTriggered = newlyTriggered
        ) {
            val count = snapshot.milStatus?.dtcCount ?: 0
            val countText = if (count > 0) "$count falha(s) registrada(s)" else "Falha registrada na ECU"
            ActiveAlert(
                type = AlertType.MIL_ACTIVE,
                severity = AlertSeverity.WARNING,
                title = "Luz da injeção acesa (MIL)",
                message = "$countText. Abra a aba Diagnóstico para ver detalhes offline.",
                metricBadge = if (count > 0) "$count DTC" else "MIL",
                triggeredAtMs = nowMs,
                isSilenced = AlertType.MIL_ACTIVE in silencedTypes
            )
        }

        return AlertEvaluationResult(
            activeAlerts = sortedActiveAlerts(),
            newlyTriggered = newlyTriggered
        )
    }

    private fun evaluateRule(
        type: AlertType,
        conditionActive: Boolean,
        clearCondition: Boolean,
        debounceMs: Long,
        nowMs: Long,
        newlyTriggered: MutableList<ActiveAlert>,
        builder: () -> ActiveAlert
    ) {
        val currentlyActive = activeMap[type]
        if (currentlyActive != null) {
            if (clearCondition) {
                activeMap.remove(type)
                conditionSinceMs.remove(type)
            } else if (conditionActive) {
                // Refresh live badge/message while keeping original triggeredAtMs and silence state
                val updated = builder()
                activeMap[type] = updated.copy(
                    triggeredAtMs = currentlyActive.triggeredAtMs,
                    isSilenced = type in silencedTypes
                )
            }
            return
        }

        if (conditionActive) {
            val start = conditionSinceMs.getOrPut(type) { nowMs }
            if ((nowMs - start) >= debounceMs) {
                val created = builder()
                activeMap[type] = created
                if (!created.isSilenced) {
                    newlyTriggered.add(created)
                }
            }
        } else {
            conditionSinceMs.remove(type)
        }
    }

    private fun sortedActiveAlerts(): List<ActiveAlert> {
        return activeMap.values.sortedWith(
            compareByDescending<ActiveAlert> { it.severity == AlertSeverity.CRITICAL }
                .thenBy { it.isSilenced }
                .thenByDescending { it.triggeredAtMs }
        )
    }

    private fun formatVolt(v: Double): String {
        return String.format(Locale.US, "%.1f V", v).replace('.', ',')
    }
}
