package com.obdclean.app.obd.model

import java.util.Locale

enum class PidPriority(val intervalMs: Long) {
    FAST(0L),      // Every cycle
    MEDIUM(1_000L), // ~1 Hz
    SLOW(4_000L)    // ~0.25 Hz
}

enum class ObdPidId {
    RPM,
    SPEED,
    COOLANT_TEMP,
    BATTERY_VOLTAGE,
    ENGINE_LOAD,
    THROTTLE_POS,
    INTAKE_TEMP,
    MAP_PRESSURE,
    BOOST_PRESSURE,
    MAF_RATE,
    FUEL_LEVEL,
    STFT_B1,
    LTFT_B1,
    TIMING_ADVANCE,
    OIL_TEMP,
    RUN_TIME,
    BARO_PRESSURE,
    FUEL_RATE,
    AMBIENT_TEMP,
    INSTANT_FUEL,
    AVG_FUEL
}

data class ObdPidDefinition(
    val id: ObdPidId,
    val mode01Pid: Int?, // null for virtual/derived PIDs
    val label: String,
    val shortLabel: String,
    val unit: String,
    val minValue: Double,
    val maxValue: Double,
    val decimals: Int,
    val priority: PidPriority,
    val expectedDataBytes: Int = 1,
    val isDerived: Boolean = false,
    val decoder: (List<Int>) -> Double? = { null }
) {
    val command: String?
        get() = mode01Pid?.let { String.format(Locale.US, "01%02X", it) }

    fun formatValue(value: Double?): String {
        if (value == null || value.isNaN() || value.isInfinite()) return "--"
        return when (decimals) {
            0 -> String.format(Locale.US, "%.0f", value)
            1 -> String.format(Locale.US, "%.1f", value).replace('.', ',')
            else -> String.format(Locale.US, "%.2f", value).replace('.', ',')
        }
    }

    fun progressFraction(value: Double?): Float {
        if (value == null || value.isNaN() || maxValue <= minValue) return 0f
        return ((value - minValue) / (maxValue - minValue)).toFloat().coerceIn(0f, 1f)
    }
}

object ObdPidCatalog {
    val all: List<ObdPidDefinition> = listOf(
        ObdPidDefinition(
            id = ObdPidId.RPM,
            mode01Pid = 0x0C,
            label = "Rotação do Motor",
            shortLabel = "RPM",
            unit = "rpm",
            minValue = 0.0,
            maxValue = 7000.0,
            decimals = 0,
            priority = PidPriority.FAST,
            expectedDataBytes = 2,
            decoder = { b -> if (b.size >= 2) ((b[0] * 256) + b[1]) / 4.0 else null }
        ),
        ObdPidDefinition(
            id = ObdPidId.SPEED,
            mode01Pid = 0x0D,
            label = "Velocidade",
            shortLabel = "Velocidade",
            unit = "km/h",
            minValue = 0.0,
            maxValue = 220.0,
            decimals = 0,
            priority = PidPriority.FAST,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.toDouble() }
        ),
        ObdPidDefinition(
            id = ObdPidId.COOLANT_TEMP,
            mode01Pid = 0x05,
            label = "Temp. Arrefecimento",
            shortLabel = "Água",
            unit = "°C",
            minValue = 0.0,
            maxValue = 130.0,
            decimals = 0,
            priority = PidPriority.SLOW,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { it - 40.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.BATTERY_VOLTAGE,
            mode01Pid = 0x42,
            label = "Tensão da Bateria",
            shortLabel = "Bateria",
            unit = "V",
            minValue = 10.0,
            maxValue = 16.0,
            decimals = 1,
            priority = PidPriority.SLOW,
            expectedDataBytes = 2,
            decoder = { b -> if (b.size >= 2) ((b[0] * 256) + b[1]) / 1000.0 else null }
        ),
        ObdPidDefinition(
            id = ObdPidId.ENGINE_LOAD,
            mode01Pid = 0x04,
            label = "Carga do Motor",
            shortLabel = "Carga",
            unit = "%",
            minValue = 0.0,
            maxValue = 100.0,
            decimals = 0,
            priority = PidPriority.MEDIUM,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { it * 100.0 / 255.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.THROTTLE_POS,
            mode01Pid = 0x11,
            label = "Borboleta (Acelerador)",
            shortLabel = "TPS",
            unit = "%",
            minValue = 0.0,
            maxValue = 100.0,
            decimals = 0,
            priority = PidPriority.FAST,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { it * 100.0 / 255.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.INTAKE_TEMP,
            mode01Pid = 0x0F,
            label = "Temp. Admissão (IAT)",
            shortLabel = "Admissão",
            unit = "°C",
            minValue = -10.0,
            maxValue = 90.0,
            decimals = 0,
            priority = PidPriority.SLOW,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { it - 40.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.MAP_PRESSURE,
            mode01Pid = 0x0B,
            label = "Pressão Coletor (MAP)",
            shortLabel = "MAP",
            unit = "kPa",
            minValue = 10.0,
            maxValue = 250.0,
            decimals = 0,
            priority = PidPriority.FAST,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.toDouble() }
        ),
        ObdPidDefinition(
            id = ObdPidId.BOOST_PRESSURE,
            mode01Pid = null,
            label = "Pressão Turbo / Vácuo",
            shortLabel = "Boost",
            unit = "bar",
            minValue = -0.9,
            maxValue = 1.8,
            decimals = 2,
            priority = PidPriority.FAST,
            isDerived = true
        ),
        ObdPidDefinition(
            id = ObdPidId.MAF_RATE,
            mode01Pid = 0x10,
            label = "Fluxo de Ar (MAF)",
            shortLabel = "MAF",
            unit = "g/s",
            minValue = 0.0,
            maxValue = 150.0,
            decimals = 1,
            priority = PidPriority.FAST,
            expectedDataBytes = 2,
            decoder = { b -> if (b.size >= 2) ((b[0] * 256) + b[1]) / 100.0 else null }
        ),
        ObdPidDefinition(
            id = ObdPidId.FUEL_LEVEL,
            mode01Pid = 0x2F,
            label = "Nível de Combustível",
            shortLabel = "Tanque",
            unit = "%",
            minValue = 0.0,
            maxValue = 100.0,
            decimals = 0,
            priority = PidPriority.SLOW,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { it * 100.0 / 255.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.STFT_B1,
            mode01Pid = 0x06,
            label = "Ajuste Curto (STFT)",
            shortLabel = "STFT",
            unit = "%",
            minValue = -25.0,
            maxValue = 25.0,
            decimals = 1,
            priority = PidPriority.MEDIUM,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { (it - 128.0) * 100.0 / 128.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.LTFT_B1,
            mode01Pid = 0x07,
            label = "Ajuste Longo (LTFT)",
            shortLabel = "LTFT",
            unit = "%",
            minValue = -25.0,
            maxValue = 25.0,
            decimals = 1,
            priority = PidPriority.MEDIUM,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { (it - 128.0) * 100.0 / 128.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.TIMING_ADVANCE,
            mode01Pid = 0x0E,
            label = "Avanço de Ignição",
            shortLabel = "Ignição",
            unit = "°",
            minValue = -20.0,
            maxValue = 50.0,
            decimals = 1,
            priority = PidPriority.MEDIUM,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { (it / 2.0) - 64.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.OIL_TEMP,
            mode01Pid = 0x5C,
            label = "Temp. do Óleo",
            shortLabel = "Óleo",
            unit = "°C",
            minValue = 0.0,
            maxValue = 150.0,
            decimals = 0,
            priority = PidPriority.SLOW,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { it - 40.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.RUN_TIME,
            mode01Pid = 0x1F,
            label = "Tempo Motor Ligado",
            shortLabel = "Motor ON",
            unit = "min",
            minValue = 0.0,
            maxValue = 240.0,
            decimals = 0,
            priority = PidPriority.SLOW,
            expectedDataBytes = 2,
            decoder = { b -> if (b.size >= 2) ((b[0] * 256) + b[1]) / 60.0 else null }
        ),
        ObdPidDefinition(
            id = ObdPidId.BARO_PRESSURE,
            mode01Pid = 0x33,
            label = "Pressão Barométrica",
            shortLabel = "Baro",
            unit = "kPa",
            minValue = 70.0,
            maxValue = 110.0,
            decimals = 0,
            priority = PidPriority.SLOW,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.toDouble() }
        ),
        ObdPidDefinition(
            id = ObdPidId.FUEL_RATE,
            mode01Pid = 0x5E,
            label = "Taxa de Combustível",
            shortLabel = "Fluxo Comb.",
            unit = "L/h",
            minValue = 0.0,
            maxValue = 30.0,
            decimals = 1,
            priority = PidPriority.MEDIUM,
            expectedDataBytes = 2,
            decoder = { b -> if (b.size >= 2) ((b[0] * 256) + b[1]) * 0.05 else null }
        ),
        ObdPidDefinition(
            id = ObdPidId.AMBIENT_TEMP,
            mode01Pid = 0x46,
            label = "Temp. Externa",
            shortLabel = "Externa",
            unit = "°C",
            minValue = -10.0,
            maxValue = 55.0,
            decimals = 0,
            priority = PidPriority.SLOW,
            expectedDataBytes = 1,
            decoder = { b -> b.firstOrNull()?.let { it - 40.0 } }
        ),
        ObdPidDefinition(
            id = ObdPidId.INSTANT_FUEL,
            mode01Pid = null,
            label = "Consumo Instantâneo",
            shortLabel = "Consumo",
            unit = "km/L",
            minValue = 0.0,
            maxValue = 30.0,
            decimals = 1,
            priority = PidPriority.FAST,
            isDerived = true
        ),
        ObdPidDefinition(
            id = ObdPidId.AVG_FUEL,
            mode01Pid = null,
            label = "Consumo Médio",
            shortLabel = "Média",
            unit = "km/L",
            minValue = 0.0,
            maxValue = 25.0,
            decimals = 1,
            priority = PidPriority.MEDIUM,
            isDerived = true
        )
    )

    private val byId: Map<ObdPidId, ObdPidDefinition> = all.associateBy { it.id }

    fun get(id: ObdPidId): ObdPidDefinition = byId.getValue(id)

    fun byNameOrNull(name: String): ObdPidId? = runCatching { ObdPidId.valueOf(name) }.getOrNull()
}
