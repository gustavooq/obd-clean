package com.obdclean.app.obd.model

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data class Connecting(val deviceName: String) : ConnectionState
    data class InitializingElm(val deviceName: String) : ConnectionState
    data class DiscoveringPids(val deviceName: String) : ConnectionState
    data class Streaming(
        val deviceName: String,
        val isSimulator: Boolean,
        val protocolLabel: String,
        val fastCanMode: Boolean,
        val pollHz: Double
    ) : ConnectionState

    data class WaitingIgnition(
        val deviceName: String,
        val voltageVolts: Double? = null,
        val probeIntervalSec: Int = 5
    ) : ConnectionState

    data class Reconnecting(
        val deviceName: String,
        val attempt: Int,
        val nextRetrySec: Int
    ) : ConnectionState

    data class Error(val message: String) : ConnectionState
}

data class ElmDeviceInfo(
    val elmVersion: String = "Desconhecido",
    val protocolCode: String = "",
    val protocolName: String = "Auto",
    val isCanProtocol: Boolean = false,
    val fastCanSuffixEnabled: Boolean = false,
    val cloneCompatMode: Boolean = false,
    val usesAtrvFallback: Boolean = false
)

data class MilStatus(
    val milOn: Boolean,
    val dtcCount: Int
)

data class ObdSnapshot(
    val values: Map<ObdPidId, Double> = emptyMap(),
    val milStatus: MilStatus? = null,
    val timestampMs: Long = 0L
) {
    val rpm: Double? get() = values[ObdPidId.RPM]
    val speedKmh: Double? get() = values[ObdPidId.SPEED]
    val coolantTempC: Double? get() = values[ObdPidId.COOLANT_TEMP]
    val batteryVoltage: Double? get() = values[ObdPidId.BATTERY_VOLTAGE]
    val throttlePos: Double? get() = values[ObdPidId.THROTTLE_POS]
    val mapKpa: Double? get() = values[ObdPidId.MAP_PRESSURE]
    val intakeTempC: Double? get() = values[ObdPidId.INTAKE_TEMP]
    val mafGramsPerSec: Double? get() = values[ObdPidId.MAF_RATE]
    val ecuFuelRateLph: Double? get() = values[ObdPidId.FUEL_RATE]
    val baroKpa: Double? get() = values[ObdPidId.BARO_PRESSURE]
}

data class ElmLogEntry(
    val timestampMs: Long,
    val direction: String, // "TX", "RX", "INFO", "WARN"
    val message: String
)

data class BluetoothDeviceItem(
    val name: String,
    val address: String,
    val isLikelyObd: Boolean
)

enum class SimulatorScenario(
    val label: String,
    val description: String
) {
    NORMAL_DRIVE(
        label = "Rodagem Normal",
        description = "Motor aquecido (89 °C), alternador 14,1 V, aceleração suave em cidade/estrada."
    ),
    COLD_HIGH_RPM(
        label = "Motor Frio em Giro Alto",
        description = "Água a 42 °C com picos de 4.200 rpm — dispara alerta de proteção de motor frio."
    ),
    OVERHEATING(
        label = "Superaquecimento",
        description = "Temperatura sobe de 103 °C até 115 °C — testa alertas âmbar e crítico."
    ),
    ALTERNATOR_FAILURE(
        label = "Falha de Alternador",
        description = "Motor ligado em 2.100 rpm com tensão caindo para 12,0 V — alerta elétrico crítico."
    ),
    WITH_DTCS(
        label = "Com Códigos de Erro (DTC)",
        description = "Luz MIL acesa com P0300, P0171 (confirmados) e P0420, U0100 (pendentes)."
    ),
    IGNITION_OFF(
        label = "Ignição Desligada",
        description = "ELM327 energizado (12,3 V) mas ECU dormindo (NO DATA) — testa Aguardando Ignição."
    )
}
