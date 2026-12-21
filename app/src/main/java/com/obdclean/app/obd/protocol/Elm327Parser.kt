package com.obdclean.app.obd.protocol

import com.obdclean.app.obd.model.MilStatus

enum class ElmErrorKind {
    NONE,
    NO_DATA,
    UNABLE_TO_CONNECT,
    BUS_ERROR,
    STOPPED,
    UNKNOWN_COMMAND,
    BUFFER_FULL
}

object Elm327Parser {
    private val HEX_PAIR_REGEX = Regex("[0-9A-F]{2}")
    private val VOLTAGE_REGEX = Regex("(\\d{1,2}(?:[.,]\\d{1,2})?)\\s*V?", RegexOption.IGNORE_CASE)
    private val ISO_TP_LINE_REGEX = Regex("^([0-9A-F]):(.*)$")
    private val NOISE_PREFIXES = listOf(
        "SEARCHING",
        "BUS INIT",
        "CONNECTING",
        "ELM327",
        "AT"
    )

    fun sanitizeLines(raw: String): List<String> {
        return raw
            .replace('>', '\n')
            .replace('\r', '\n')
            .split('\n')
            .map { it.trim().uppercase() }
            .filter { it.isNotEmpty() }
            .filterNot { line -> NOISE_PREFIXES.any { line.startsWith(it) } }
    }

    fun classifyError(raw: String): ElmErrorKind {
        val upper = raw.uppercase()
        return when {
            upper.contains("UNABLE TO CONNECT") -> ElmErrorKind.UNABLE_TO_CONNECT
            upper.contains("NO DATA") -> ElmErrorKind.NO_DATA
            upper.contains("BUS INIT") && upper.contains("ERROR") -> ElmErrorKind.BUS_ERROR
            upper.contains("CAN ERROR") || upper.contains("BUS ERROR") -> ElmErrorKind.BUS_ERROR
            upper.contains("STOPPED") -> ElmErrorKind.STOPPED
            upper.contains("BUFFER FULL") -> ElmErrorKind.BUFFER_FULL
            upper.trim().replace(">", "").trim() == "?" -> ElmErrorKind.UNKNOWN_COMMAND
            else -> ElmErrorKind.NONE
        }
    }

    fun isIgnitionSleepingError(error: ElmErrorKind): Boolean {
        return error == ElmErrorKind.NO_DATA ||
            error == ElmErrorKind.UNABLE_TO_CONNECT ||
            error == ElmErrorKind.BUS_ERROR ||
            error == ElmErrorKind.STOPPED
    }

    /**
     * Parses Mode 01 response payload bytes for [expectedPid], tolerating:
     * - spaces or no spaces (`41 0C 1A F8` or `410C1AF8`)
     * - echo/noise lines (`SEARCHING...`)
     * - multi-ECU lines (returns the first valid payload matching `41 <PID>`)
     * - optional 3-char CAN header if a clone ignored `ATH0` (`7E8 04 41 0C 1A F8`)
     */
    fun extractMode01Bytes(raw: String, expectedPid: Int): List<Int>? {
        if (classifyError(raw) != ElmErrorKind.NONE) return null
        val targetPrefix = String.format("41%02X", expectedPid and 0xFF)
        val lines = sanitizeLines(raw)
        for (line in lines) {
            val payload = extractPayloadFromHexLine(line, targetPrefix)
            if (payload != null) return payload
        }
        return null
    }

    /**
     * Parses `0100`, `0120`, `0140`, `0160` supported-PID bitmasks across ALL responding ECUs
     * (bitwise OR) so engine + transmission ECUs don't overwrite each other.
     */
    fun parseSupportedPidsBitmask(raw: String, basePid: Int): Set<Int> {
        if (classifyError(raw) != ElmErrorKind.NONE) return emptySet()
        val targetPrefix = String.format("41%02X", basePid and 0xFF)
        val lines = sanitizeLines(raw)
        var combinedMask = 0L
        var foundAny = false

        for (line in lines) {
            val payload = extractPayloadFromHexLine(line, targetPrefix) ?: continue
            if (payload.size >= 4) {
                val mask = ((payload[0].toLong() and 0xFF) shl 24) or
                    ((payload[1].toLong() and 0xFF) shl 16) or
                    ((payload[2].toLong() and 0xFF) shl 8) or
                    (payload[3].toLong() and 0xFF)
                combinedMask = combinedMask or mask
                foundAny = true
            }
        }
        if (!foundAny) return emptySet()

        val result = mutableSetOf<Int>()
        for (bitIndex in 0 until 32) {
            val bitPos = 31 - bitIndex
            if (((combinedMask ushr bitPos) and 1L) == 1L) {
                result.add(basePid + bitIndex + 1)
            }
        }
        return result
    }

    fun parseMilStatus(raw: String): MilStatus? {
        val bytes = extractMode01Bytes(raw, 0x01) ?: return null
        if (bytes.isEmpty()) return null
        val byteA = bytes[0]
        val milOn = (byteA and 0x80) != 0
        val count = byteA and 0x7F
        return MilStatus(milOn = milOn, dtcCount = count)
    }

    fun parseAtrvVoltage(raw: String): Double? {
        val cleaned = raw.replace(">", "").trim()
        val match = VOLTAGE_REGEX.find(cleaned) ?: return null
        val numeric = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        return if (numeric in 5.0..20.0) numeric else null
    }

    fun parseProtocolNumber(raw: String): Pair<String, Boolean> {
        val line = sanitizeLines(raw).lastOrNull()?.replace(" ", "") ?: return "" to false
        val normalized = line.removePrefix("A")
        val isCan = normalized in setOf("6", "7", "8", "9", "A", "B", "C")
        return line to isCan
    }

    fun protocolFriendlyName(code: String): String {
        return when (code.uppercase().removePrefix("A")) {
            "1" -> "SAE J1850 PWM"
            "2" -> "SAE J1850 VPW"
            "3" -> "ISO 9141-2"
            "4" -> "ISO 14230-4 KWP (5 baud)"
            "5" -> "ISO 14230-4 KWP (Fast)"
            "6" -> "ISO 15765-4 CAN (11-bit 500k)"
            "7" -> "ISO 15765-4 CAN (29-bit 500k)"
            "8" -> "ISO 15765-4 CAN (11-bit 250k)"
            "9" -> "ISO 15765-4 CAN (29-bit 250k)"
            "A" -> "SAE J1939 CAN"
            "B" -> "User1 CAN"
            "C" -> "User2 CAN"
            else -> if (code.isBlank()) "Auto" else "Protocolo $code"
        }
    }

    /**
     * Parses Mode 03 (expectedModeResponseByte = 0x43) or Mode 07 (0x47) DTC responses.
     * Supports:
     * - CAN single-frame with count byte: `43 02 03 00 01 71`
     * - ISO-TP multi-frame: `00A` / `0: 43 04 03 00 01 71` / `1: 04 20 C1 00 00 00`
     * - Legacy KWP/ISO-9141 fixed 3-DTC-per-frame (no count byte): `43 03 00 01 71 00 00`
     */
    fun parseDtcResponse(raw: String, expectedModeResponseByte: Int, isCanHint: Boolean = true): List<String> {
        if (classifyError(raw) != ElmErrorKind.NONE) return emptyList()
        val lines = sanitizeLines(raw)
        if (lines.isEmpty()) return emptyList()

        val modeHex = String.format("%02X", expectedModeResponseByte and 0xFF)
        val dtcs = linkedSetOf<String>()

        // Check for ISO-TP numbered frames (0: ..., 1: ..., 2: ...)
        val isoFrames = lines.mapNotNull { line ->
            val compact = line.replace(" ", "")
            ISO_TP_LINE_REGEX.matchEntire(compact)?.let { m ->
                m.groupValues[1].toInt(16) to m.groupValues[2]
            }
        }

        if (isoFrames.isNotEmpty()) {
            val streamHex = isoFrames.joinToString("") { it.second }
            val startIdx = streamHex.indexOf(modeHex)
            if (startIdx >= 0) {
                val afterMode = streamHex.substring(startIdx + 2)
                val bytes = hexToBytes(afterMode)
                parseDtcByteStream(bytes, hasCanCountByte = true, out = dtcs)
            }
            return dtcs.toList()
        }

        // Single-line or multi-ECU non-ISO-TP frames
        for (line in lines) {
            val compact = line.replace(" ", "")
            if (compact.length <= 3) continue // e.g., standalone CAN length header "00A"
            val idx = findModeHeaderIndex(compact, modeHex)
            if (idx < 0) continue
            val bytes = hexToBytes(compact.substring(idx + 2))
            if (bytes.isEmpty()) continue
            val hasCountByte = detectCanCountByte(bytes, isCanHint)
            parseDtcByteStream(bytes, hasCanCountByte = hasCountByte, out = dtcs)
        }
        return dtcs.toList()
    }

    private fun detectCanCountByte(bytes: List<Int>, isCanHint: Boolean): Boolean {
        if (bytes.isEmpty()) return false
        // In CAN ISO 15765-4: 43 <count> <dtc1_hi> <dtc1_lo> ...
        // Notice: if bytes.size is odd (e.g., 1 + 2*N), there IS a count byte!
        if (bytes.size % 2 == 1) {
            val declaredCount = bytes[0]
            if (declaredCount in 0..32) return true
        }
        // If `43 00` (single byte zero count) -> no DTCs
        if (bytes.size == 1 && bytes[0] == 0) return true
        // If even length AND isCanHint AND first byte matches count with trailing 00 pad
        if (isCanHint && bytes.size >= 4 && bytes[0] in 1..15 && (bytes.size - 1) >= bytes[0] * 2) {
            val remainderAfterDeclared = bytes.drop(1 + bytes[0] * 2)
            if (remainderAfterDeclared.all { it == 0 }) return true
        }
        return false
    }

    private fun parseDtcByteStream(bytes: List<Int>, hasCanCountByte: Boolean, out: MutableSet<String>) {
        val dataBytes = if (hasCanCountByte) {
            if (bytes.isEmpty()) return
            val count = bytes[0]
            if (count == 0) return
            bytes.drop(1).take(count * 2)
        } else {
            bytes
        }

        var i = 0
        while (i + 1 < dataBytes.size) {
            val code = decodeDtcBytes(dataBytes[i], dataBytes[i + 1])
            if (code != null) out.add(code)
            i += 2
        }
    }

    fun decodeDtcBytes(b1: Int, b2: Int): String? {
        if (b1 == 0 && b2 == 0) return null
        val prefix = when ((b1 ushr 6) and 0x03) {
            0 -> 'P'
            1 -> 'C'
            2 -> 'B'
            else -> 'U'
        }
        val d1 = (b1 ushr 4) and 0x03
        val d2 = b1 and 0x0F
        val d3 = (b2 ushr 4) and 0x0F
        val d4 = b2 and 0x0F
        return String.format("%c%d%X%X%X", prefix, d1, d2, d3, d4)
    }

    private fun extractPayloadFromHexLine(line: String, targetPrefix: String): List<Int>? {
        val compact = line.replace(" ", "")
        // Must look predominantly hex
        if (compact.any { it !in '0'..'9' && it !in 'A'..'F' }) return null
        val idx = findModeHeaderIndex(compact, targetPrefix)
        if (idx < 0) return null
        val tail = compact.substring(idx + targetPrefix.length)
        return hexToBytes(tail)
    }

    private fun findModeHeaderIndex(compactHex: String, targetPrefix: String): Int {
        if (compactHex.startsWith(targetPrefix)) return 0
        // Handle clones that kept 11-bit CAN header (e.g. 7E804410C...) or 29-bit header (18DAF11004410C...)
        val idx = compactHex.indexOf(targetPrefix)
        if (idx in listOf(3, 4, 5, 6, 8, 10)) return idx
        return -1
    }

    private fun hexToBytes(hex: String): List<Int> {
        return HEX_PAIR_REGEX.findAll(hex)
            .map { it.value.toInt(16) }
            .toList()
    }
}
