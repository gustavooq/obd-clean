package com.obdclean.app.obd.transport

import com.obdclean.app.obd.model.SimulatorScenario
import com.obdclean.app.obd.protocol.ObdTransport
import com.obdclean.app.obd.protocol.ObdTransportException
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Virtual ELM327 + car ECU transport that responds with authentic hex frames to AT and OBD-II commands.
 * Allows developing, testing and demonstrating every feature without a physical car or adapter.
 */
class SimulatedObdTransport(
    initialScenario: SimulatorScenario = SimulatorScenario.NORMAL_DRIVE,
    private val simulateQuirkyCloneV21: Boolean = false,
    private val latencyMs: Long = 22L,
    private val clockMs: () -> Long = { System.currentTimeMillis() }
) : ObdTransport {

    @Volatile
    var scenario: SimulatorScenario = initialScenario
        set(value) {
            field = value
            scenarioStartedAtMs = clockMs()
            if (value == SimulatorScenario.WITH_DTCS) {
                confirmedDtcs = mutableListOf("P0300", "P0171")
                pendingDtcs = mutableListOf("P0420", "U0100")
            } else {
                confirmedDtcs = mutableListOf()
                pendingDtcs = mutableListOf()
            }
        }

    private var connected = false
    private var scenarioStartedAtMs = clockMs()
    private var confirmedDtcs = mutableListOf<String>()
    private var pendingDtcs = mutableListOf<String>()

    init {
        this.scenario = initialScenario
    }

    override val transportName: String = "Simulador OBD-II"
    override val isSimulator: Boolean = true
    override val isConnected: Boolean get() = connected

    override suspend fun connect() {
        if (latencyMs > 0) delay(latencyMs * 4)
        connected = true
        scenarioStartedAtMs = clockMs()
    }

    override suspend fun disconnect() {
        connected = false
    }

    override suspend fun sendCommand(command: String, timeoutMs: Long): String {
        if (!connected) throw ObdTransportException("Simulador desconectado.")
        if (latencyMs > 0) delay(latencyMs)

        val cmd = command.trim().uppercase()
        if (cmd.startsWith("AT")) {
            return handleAtCommand(cmd)
        }

        // In IGNITION_OFF scenario, ELM327 is alive (AT works) but ECU does not respond
        if (scenario == SimulatorScenario.IGNITION_OFF) {
            return "NO DATA"
        }

        // Simulate cheap clone v2.1 rejecting CAN single-frame suffix (`010C1`)
        if (simulateQuirkyCloneV21 && cmd.length == 5 && cmd.startsWith("01") && cmd.endsWith("1")) {
            return "?"
        }

        val normalizedCmd = if (cmd.length == 5 && cmd.startsWith("01") && cmd.endsWith("1")) {
            cmd.substring(0, 4)
        } else {
            cmd
        }

        return when (normalizedCmd) {
            "0100" -> "4100BE3FB813" // Supports 01,04,05,06,07,0B,0C,0D,0E,0F,10,11,1F,20
            "0120" -> "412000022001" // Supports 2F, 33, 40
            "0140" -> "414044000010" // Supports 42, 46, 5C (no 5E -> exercises MAF/MAP!)
            "0101" -> encodeMilStatus()
            "03" -> encodeDtcs(0x43, confirmedDtcs)
            "07" -> encodeDtcs(0x47, pendingDtcs)
            "04" -> {
                confirmedDtcs.clear()
                pendingDtcs.clear()
                "44"
            }
            else -> handleMode01Pid(normalizedCmd)
        }
    }

    private fun handleAtCommand(cmd: String): String {
        return when (cmd) {
            "ATZ", "ATWS" -> if (simulateQuirkyCloneV21) "ELM327 v2.1" else "ELM327 v1.5"
            "ATE0", "ATL0", "ATS0", "ATH0", "ATSP0" -> "OK"
            "ATAT1" -> if (simulateQuirkyCloneV21) "?" else "OK"
            "ATDPN" -> "A6" // ISO 15765-4 CAN 11-bit 500k
            "ATRV" -> String.format("%.1fV", currentVoltage())
            else -> "?"
        }
    }

    private fun handleMode01Pid(cmd: String): String {
        val elapsedSec = ((clockMs() - scenarioStartedAtMs).coerceAtLeast(0L)) / 1000.0
        val wave = sin(elapsedSec * 0.45)
        val waveSlow = sin(elapsedSec * 0.18 + PI / 3.0)

        return when (cmd) {
            "010C" -> { // RPM
                val rpm = when (scenario) {
                    SimulatorScenario.COLD_HIGH_RPM -> 3900.0 + 450.0 * sin(elapsedSec * 0.9)
                    SimulatorScenario.ALTERNATOR_FAILURE -> 2150.0 + 250.0 * wave
                    SimulatorScenario.OVERHEATING -> 2600.0 + 400.0 * wave
                    else -> 2100.0 + 1100.0 * (0.5 + 0.5 * wave)
                }.coerceIn(750.0, 6200.0)
                val raw = (rpm * 4.0).roundToInt()
                String.format("410C%02X%02X", (raw ushr 8) and 0xFF, raw and 0xFF)
            }
            "010D" -> { // Speed km/h
                val speed = when (scenario) {
                    SimulatorScenario.COLD_HIGH_RPM -> 45.0 + 15.0 * wave
                    SimulatorScenario.ALTERNATOR_FAILURE -> 62.0 + 12.0 * wave
                    else -> (58.0 + 36.0 * waveSlow).coerceAtLeast(0.0)
                }.roundToInt().coerceIn(0, 160)
                String.format("410D%02X", speed)
            }
            "0105" -> { // Coolant Temp °C
                val temp = when (scenario) {
                    SimulatorScenario.COLD_HIGH_RPM -> 42.0
                    SimulatorScenario.OVERHEATING -> (103.0 + elapsedSec * 1.1).coerceAtMost(116.0)
                    else -> 89.0 + 2.0 * waveSlow
                }.roundToInt().coerceIn(-40, 215)
                String.format("4105%02X", temp + 40)
            }
            "0142" -> { // Control Module Voltage mV
                val mv = (currentVoltage() * 1000.0).roundToInt().coerceIn(8000, 18000)
                String.format("4142%02X%02X", (mv ushr 8) and 0xFF, mv and 0xFF)
            }
            "0104" -> { // Engine Load %
                val load = (38.0 + 28.0 * (0.5 + 0.5 * wave)).coerceIn(12.0, 95.0)
                String.format("4104%02X", (load * 255.0 / 100.0).roundToInt())
            }
            "0111" -> { // Throttle %
                // Periodically dip to 0% to showcase cut-off (DFCO) in normal drive
                val isCoasting = scenario == SimulatorScenario.NORMAL_DRIVE && (elapsedSec.toInt() % 24 in 19..22)
                val tps = if (isCoasting) 1.0 else (18.0 + 26.0 * (0.5 + 0.5 * wave))
                String.format("4111%02X", (tps * 255.0 / 100.0).roundToInt().coerceIn(0, 255))
            }
            "010B" -> { // MAP kPa
                val isCoasting = scenario == SimulatorScenario.NORMAL_DRIVE && (elapsedSec.toInt() % 24 in 19..22)
                val map = if (isCoasting) 21 else (52.0 + 38.0 * (0.5 + 0.5 * wave)).roundToInt().coerceIn(20, 195)
                String.format("410B%02X", map)
            }
            "010F" -> { // Intake Air Temp °C
                val iat = (34.0 + 4.0 * waveSlow).roundToInt()
                String.format("410F%02X", iat + 40)
            }
            "0110" -> { // MAF g/s
                val isCoasting = scenario == SimulatorScenario.NORMAL_DRIVE && (elapsedSec.toInt() % 24 in 19..22)
                val maf = if (isCoasting) 1.5 else (11.0 + 14.0 * (0.5 + 0.5 * wave))
                val raw = (maf * 100.0).roundToInt()
                String.format("4110%02X%02X", (raw ushr 8) and 0xFF, raw and 0xFF)
            }
            "012F" -> { // Fuel level %
                val level = 64.0
                String.format("412F%02X", (level * 255.0 / 100.0).roundToInt())
            }
            "0106" -> { // STFT %
                val stft = if (scenario == SimulatorScenario.WITH_DTCS) 14.5 else (1.5 * wave)
                val raw = ((stft * 128.0 / 100.0) + 128.0).roundToInt().coerceIn(0, 255)
                String.format("4106%02X", raw)
            }
            "0107" -> { // LTFT %
                val ltft = if (scenario == SimulatorScenario.WITH_DTCS) 18.2 else 2.3
                val raw = ((ltft * 128.0 / 100.0) + 128.0).roundToInt().coerceIn(0, 255)
                String.format("4107%02X", raw)
            }
            "010E" -> { // Timing advance
                val adv = 14.0 + 8.0 * wave
                val raw = ((adv + 64.0) * 2.0).roundToInt().coerceIn(0, 255)
                String.format("410E%02X", raw)
            }
            "011F" -> { // Engine run time s
                val runSec = (360 + elapsedSec.toInt()).coerceAtMost(65535)
                String.format("411F%02X%02X", (runSec ushr 8) and 0xFF, runSec and 0xFF)
            }
            "0133" -> String.format("4133%02X", 99) // Baro kPa
            "0146" -> String.format("4146%02X", 27 + 40) // Ambient 27 °C
            "015C" -> { // Oil temp
                val oil = if (scenario == SimulatorScenario.OVERHEATING) 118 else 96
                String.format("415C%02X", oil + 40)
            }
            else -> "NO DATA"
        }
    }

    private fun currentVoltage(): Double {
        return when (scenario) {
            SimulatorScenario.ALTERNATOR_FAILURE -> 12.0
            SimulatorScenario.IGNITION_OFF -> 12.3
            else -> 14.1
        }
    }

    private fun encodeMilStatus(): String {
        val count = confirmedDtcs.size
        val byteA = (if (count > 0) 0x80 else 0x00) or (count and 0x7F)
        return String.format("4101%02X076504", byteA)
    }

    private fun encodeDtcs(modeRespByte: Int, codes: List<String>): String {
        if (codes.isEmpty()) return String.format("%02X00", modeRespByte)
        val sb = StringBuilder()
        sb.append(String.format("%02X%02X", modeRespByte, codes.size))
        codes.forEach { code ->
            val (b1, b2) = encodeSingleDtc(code)
            sb.append(String.format("%02X%02X", b1, b2))
        }
        return sb.toString()
    }

    private fun encodeSingleDtc(code: String): Pair<Int, Int> {
        val prefixBits = when (code.firstOrNull()?.uppercaseChar()) {
            'C' -> 1
            'B' -> 2
            'U' -> 3
            else -> 0
        }
        val d1 = code.getOrNull(1)?.digitToIntOrNull() ?: 0
        val d2 = code.getOrNull(2)?.toString()?.toIntOrNull(16) ?: 0
        val d3 = code.getOrNull(3)?.toString()?.toIntOrNull(16) ?: 0
        val d4 = code.getOrNull(4)?.toString()?.toIntOrNull(16) ?: 0
        val b1 = (prefixBits shl 6) or ((d1 and 0x03) shl 4) or (d2 and 0x0F)
        val b2 = ((d3 and 0x0F) shl 4) or (d4 and 0x0F)
        return b1 to b2
    }
}
