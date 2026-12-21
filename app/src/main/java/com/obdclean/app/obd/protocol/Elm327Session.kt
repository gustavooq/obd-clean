package com.obdclean.app.obd.protocol

import com.obdclean.app.obd.model.ElmDeviceInfo
import com.obdclean.app.obd.model.ElmLogEntry
import com.obdclean.app.obd.model.MilStatus
import com.obdclean.app.obd.model.ObdPidCatalog
import com.obdclean.app.obd.model.ObdPidId
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PidReadOutcome(
    val value: Double?,
    val error: ElmErrorKind = ElmErrorKind.NONE
)

data class RawDtcScanOutcome(
    val milStatus: MilStatus?,
    val confirmedCodes: List<String>,
    val pendingCodes: List<String>,
    val error: ElmErrorKind = ElmErrorKind.NONE
)

class Elm327Session(
    private val transport: ObdTransport,
    private val cloneCompatMode: Boolean = false,
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val onLogEntry: ((ElmLogEntry) -> Unit)? = null
) {
    private val commandMutex = Mutex()
    private val logBuffer = ArrayDeque<ElmLogEntry>(MAX_LOG_ENTRIES + 1)

    @Volatile
    var deviceInfo: ElmDeviceInfo = ElmDeviceInfo(cloneCompatMode = cloneCompatMode)
        private set

    @Volatile
    var supportedMode01Pids: Set<Int> = emptySet()
        private set

    private var useFastCanSuffix: Boolean = false
    private var usesAtrvForBattery: Boolean = false

    fun getLogsSnapshot(): List<ElmLogEntry> = synchronized(logBuffer) { logBuffer.toList() }

    fun exportLogText(): String {
        val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
        val header = buildString {
            appendLine("=== OBD Clean — Log ELM327 ===")
            appendLine("Transporte: ${transport.transportName}")
            appendLine("Versão ELM: ${deviceInfo.elmVersion}")
            appendLine("Protocolo: ${deviceInfo.protocolName} (${deviceInfo.protocolCode})")
            appendLine("Modo Rápido CAN (+1): ${deviceInfo.fastCanSuffixEnabled}")
            appendLine("Modo Compatibilidade Clones: ${deviceInfo.cloneCompatMode}")
            appendLine("Tensão via ATRV: ${deviceInfo.usesAtrvFallback}")
            appendLine("PIDs suportados: ${supportedMode01Pids.sorted().joinToString(", ") { String.format("01%02X", it) }}")
            appendLine("------------------------------")
        }
        val entries = getLogsSnapshot()
        return buildString {
            append(header)
            entries.forEach { entry ->
                val ts = fmt.format(Date(entry.timestampMs))
                appendLine("[$ts] ${entry.direction.padEnd(4)} | ${entry.message}")
            }
        }
    }

    /**
     * Defensive initialization resilient to cheap ELM327 v1.5 and fake v2.1 clones.
     */
    suspend fun initialize(): ElmDeviceInfo = commandMutex.withLock {
        log("INFO", "Iniciando ELM327 (compatClones=$cloneCompatMode)")

        // Step 1: ATZ reset (fallback to ATWS warm start if clone times out on ATZ)
        val versionRaw = try {
            sendRawLocked("ATZ", timeoutMs = 2_800L)
        } catch (_: ObdTransportException) {
            log("WARN", "ATZ sem resposta, tentando fallback ATWS")
            sendRawLocked("ATWS", timeoutMs = 2_000L)
        }
        val detectedVersion = extractElmVersion(versionRaw)
        log("INFO", "Versão detectada: $detectedVersion")

        // Step 2: Essential formatting commands (tolerating '?' on flaky clones)
        sendOptionalAtLocked("ATE0") // Echo off
        sendOptionalAtLocked("ATL0") // Linefeeds off
        sendOptionalAtLocked("ATS0") // Spaces off (parser still handles spaces if ignored)
        sendOptionalAtLocked("ATH0") // Headers off

        // Step 3: Auto protocol & adaptive timing (optional on fake v2.1 clones)
        sendOptionalAtLocked("ATSP0")
        if (!cloneCompatMode) {
            sendOptionalAtLocked("ATAT1")
        }

        deviceInfo = ElmDeviceInfo(
            elmVersion = detectedVersion,
            cloneCompatMode = cloneCompatMode
        )
        deviceInfo
    }

    /**
     * Discovers supported Mode 01 PIDs (0100, 0120, 0140, 0160), detects active protocol via ATDPN,
     * and probes CAN single-response fast mode (`010C1`) when not in cloneCompatMode.
     */
    suspend fun discoverVehicleCapabilities(): Set<Int> = commandMutex.withLock {
        val discovered = linkedSetOf<Int>()
        val probe0100 = sendRawLocked("0100", timeoutMs = 5_000L)
        val err = Elm327Parser.classifyError(probe0100)
        if (err != ElmErrorKind.NONE) {
            log("WARN", "0100 retornou $err — ECU pode estar desligada")
            supportedMode01Pids = emptySet()
            return@withLock emptySet()
        }

        val range00 = Elm327Parser.parseSupportedPidsBitmask(probe0100, 0x00)
        discovered.addAll(range00)

        if (0x20 in discovered) {
            val raw20 = sendSafeCommandLocked("0120", timeoutMs = 2_500L)
            discovered.addAll(Elm327Parser.parseSupportedPidsBitmask(raw20, 0x20))
        }
        if (0x40 in discovered) {
            val raw40 = sendSafeCommandLocked("0140", timeoutMs = 2_500L)
            discovered.addAll(Elm327Parser.parseSupportedPidsBitmask(raw40, 0x40))
        }
        if (0x60 in discovered) {
            val raw60 = sendSafeCommandLocked("0160", timeoutMs = 2_500L)
            discovered.addAll(Elm327Parser.parseSupportedPidsBitmask(raw60, 0x60))
        }

        // Detect active protocol (ATDPN)
        val dpnRaw = sendSafeCommandLocked("ATDPN", timeoutMs = 1_500L)
        val (protoCode, isCan) = Elm327Parser.parseProtocolNumber(dpnRaw)
        val protoName = Elm327Parser.protocolFriendlyName(protoCode)

        // Probe CAN fast suffix (+1) once unless cloneCompatMode is forced
        var fastSuffix = false
        if (isCan && !cloneCompatMode && 0x0C in discovered) {
            val probeFast = sendSafeCommandLocked("010C1", timeoutMs = 1_800L)
            val bytes = Elm327Parser.extractMode01Bytes(probeFast, 0x0C)
            if (bytes != null && bytes.size >= 2) {
                fastSuffix = true
                log("INFO", "Modo rápido CAN (+1) validado com sucesso")
            } else {
                log("WARN", "Clone/ECU rejeitou 010C1 — mantendo modo compatível padrão")
            }
        }

        // Decide whether battery voltage uses PID 0142 or ATRV fallback
        usesAtrvForBattery = 0x42 !in discovered
        useFastCanSuffix = fastSuffix
        supportedMode01Pids = discovered

        deviceInfo = deviceInfo.copy(
            protocolCode = protoCode,
            protocolName = protoName,
            isCanProtocol = isCan,
            fastCanSuffixEnabled = fastSuffix,
            usesAtrvFallback = usesAtrvForBattery
        )
        log(
            "INFO",
            "Autodescoberta concluída: ${discovered.size} PIDs | $protoName | FastCAN=$fastSuffix | ATRV=$usesAtrvForBattery"
        )
        discovered
    }

    suspend fun readPid(pidId: ObdPidId): PidReadOutcome = commandMutex.withLock {
        if (pidId == ObdPidId.BATTERY_VOLTAGE && usesAtrvForBattery) {
            return@withLock readAtrvLocked()
        }
        val def = ObdPidCatalog.get(pidId)
        val mode01Pid = def.mode01Pid ?: return@withLock PidReadOutcome(null)
        val baseCmd = def.command ?: return@withLock PidReadOutcome(null)
        val cmd = if (useFastCanSuffix) "${baseCmd}1" else baseCmd

        val raw = sendRawLocked(cmd, timeoutMs = 2_000L)
        val err = Elm327Parser.classifyError(raw)
        if (err != ElmErrorKind.NONE) {
            // If fast CAN suffix suddenly causes UNKNOWN_COMMAND, auto-downgrade once
            if (useFastCanSuffix && err == ElmErrorKind.UNKNOWN_COMMAND) {
                useFastCanSuffix = false
                deviceInfo = deviceInfo.copy(fastCanSuffixEnabled = false)
                log("WARN", "Desativando sufixo +1 após '?' inesperado")
            }
            // Battery PID 0142 fallback to ATRV if unsupported at runtime
            if (pidId == ObdPidId.BATTERY_VOLTAGE && err == ElmErrorKind.NO_DATA) {
                usesAtrvForBattery = true
                deviceInfo = deviceInfo.copy(usesAtrvFallback = true)
                return@withLock readAtrvLocked()
            }
            return@withLock PidReadOutcome(null, err)
        }

        val bytes = Elm327Parser.extractMode01Bytes(raw, mode01Pid)
        val decoded = bytes?.let { def.decoder(it) }
        PidReadOutcome(decoded, ElmErrorKind.NONE)
    }

    suspend fun readBatteryAtrvOnly(): Double? = commandMutex.withLock {
        readAtrvLocked().value
    }

    suspend fun readMilStatus(): MilStatus? = commandMutex.withLock {
        val cmd = if (useFastCanSuffix) "01011" else "0101"
        val raw = sendSafeCommandLocked(cmd, timeoutMs = 2_000L)
        Elm327Parser.parseMilStatus(raw)
    }

    suspend fun probeIgnition(): Boolean = commandMutex.withLock {
        val raw = sendRawLocked("0100", timeoutMs = 3_000L)
        val err = Elm327Parser.classifyError(raw)
        err == ElmErrorKind.NONE && Elm327Parser.parseSupportedPidsBitmask(raw, 0x00).isNotEmpty()
    }

    /**
     * Exclusively acquires the ELM327 bus (pausing polling via Mutex) to read MIL, Mode 03 and Mode 07.
     */
    suspend fun scanDtcs(): RawDtcScanOutcome = commandMutex.withLock {
        log("INFO", "Iniciando varredura DTC (0101 / Mode 03 / Mode 07)")
        val milRaw = sendSafeCommandLocked("0101", timeoutMs = 2_500L)
        val milStatus = Elm327Parser.parseMilStatus(milRaw)

        val mode03Raw = sendRawLocked("03", timeoutMs = 4_000L)
        val err03 = Elm327Parser.classifyError(mode03Raw)
        val confirmed = if (err03 == ElmErrorKind.NONE) {
            Elm327Parser.parseDtcResponse(mode03Raw, 0x43, isCanHint = deviceInfo.isCanProtocol)
        } else {
            emptyList()
        }

        val mode07Raw = sendSafeCommandLocked("07", timeoutMs = 4_000L)
        val err07 = Elm327Parser.classifyError(mode07Raw)
        val pending = if (err07 == ElmErrorKind.NONE) {
            Elm327Parser.parseDtcResponse(mode07Raw, 0x47, isCanHint = deviceInfo.isCanProtocol)
        } else {
            emptyList()
        }

        val finalError = if (err03 == ElmErrorKind.UNABLE_TO_CONNECT || err03 == ElmErrorKind.BUS_ERROR) {
            err03
        } else {
            ElmErrorKind.NONE
        }
        log("INFO", "Varredura concluída: ${confirmed.size} confirmados, ${pending.size} pendentes")
        RawDtcScanOutcome(
            milStatus = milStatus,
            confirmedCodes = confirmed,
            pendingCodes = pending,
            error = finalError
        )
    }

    /**
     * Exclusively sends Mode 04 (Clear DTCs / Reset MIL).
     */
    suspend fun clearDtcs(): Boolean = commandMutex.withLock {
        log("INFO", "Enviando Mode 04 (Limpar DTCs)")
        val raw = sendRawLocked("04", timeoutMs = 4_000L)
        val err = Elm327Parser.classifyError(raw)
        val upper = raw.replace(" ", "").uppercase()
        val ok = err == ElmErrorKind.NONE && (upper.contains("44") || upper.contains("OK"))
        log("INFO", "Resultado Mode 04: ok=$ok raw='${compactForLog(raw)}'")
        ok
    }

    private suspend fun readAtrvLocked(): PidReadOutcome {
        val raw = sendRawLocked("ATRV", timeoutMs = 1_500L)
        val volts = Elm327Parser.parseAtrvVoltage(raw)
        return PidReadOutcome(volts, if (volts != null) ElmErrorKind.NONE else Elm327Parser.classifyError(raw))
    }

    private suspend fun sendOptionalAtLocked(command: String) {
        val raw = sendSafeCommandLocked(command, timeoutMs = 1_500L)
        if (Elm327Parser.classifyError(raw) == ElmErrorKind.UNKNOWN_COMMAND) {
            log("WARN", "Comando opcional $command rejeitado com '?' (clone tolerado)")
        }
    }

    private suspend fun sendSafeCommandLocked(command: String, timeoutMs: Long): String {
        return try {
            sendRawLocked(command, timeoutMs)
        } catch (e: ObdTransportException) {
            log("WARN", "Falha em $command: ${e.message}")
            ""
        }
    }

    private suspend fun sendRawLocked(command: String, timeoutMs: Long): String {
        log("TX", command)
        val response = transport.sendCommand(command, timeoutMs)
        log("RX", compactForLog(response))
        return response
    }

    private fun extractElmVersion(raw: String): String {
        val match = Regex("ELM327\\s*v?[0-9.a-zA-Z]+", RegexOption.IGNORE_CASE).find(raw)
        return match?.value?.trim() ?: raw.replace(">", "").replace("\r", " ").replace("\n", " ").trim().take(28).ifBlank { "ELM327" }
    }

    private fun compactForLog(raw: String): String {
        return raw.replace("\r", " ").replace("\n", " / ").replace(Regex("\\s+"), " ").trim().take(120)
    }

    private fun log(direction: String, message: String) {
        val entry = ElmLogEntry(clockMs(), direction, message)
        synchronized(logBuffer) {
            if (logBuffer.size >= MAX_LOG_ENTRIES) {
                logBuffer.removeFirst()
            }
            logBuffer.addLast(entry)
        }
        onLogEntry?.invoke(entry)
    }

    companion object {
        const val MAX_LOG_ENTRIES = 160
    }
}
