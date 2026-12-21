package com.obdclean.app.obd.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327ParserTest {

    @Test
    fun `extractMode01Bytes handles spaces, no spaces, noise lines, and CAN headers`() {
        val withSpaces = "SEARCHING...\r\n41 0C 1A F8\r\n>"
        assertEquals(listOf(0x1A, 0xF8), Elm327Parser.extractMode01Bytes(withSpaces, 0x0C))

        val compact = "410C0FA0>"
        assertEquals(listOf(0x0F, 0xA0), Elm327Parser.extractMode01Bytes(compact, 0x0C))

        // Clone ignored ATH0 and kept 11-bit CAN header 7E8 + length 04
        val withHeader = "7E8 04 41 05 82\r\n>"
        assertEquals(listOf(0x82), Elm327Parser.extractMode01Bytes(withHeader, 0x05))
    }

    @Test
    fun `parseSupportedPidsBitmask ORs multiple responding ECUs`() {
        // ECU 1 (7E8) supports PID 01 (bit 31 -> 0x80000000) and PID 0C (bit 20 -> 0x00100000)
        // ECU 2 (7E9) supports PID 0D (bit 19 -> 0x00080000) and PID 20 (bit 0 -> 0x00000001)
        val multiEcu = "41 00 80 10 00 00\r\n41 00 00 08 00 01\r\n>"
        val supported = Elm327Parser.parseSupportedPidsBitmask(multiEcu, 0x00)
        assertTrue(0x01 in supported)
        assertTrue(0x0C in supported)
        assertTrue(0x0D in supported)
        assertTrue(0x20 in supported)
        assertEquals(4, supported.size)
    }

    @Test
    fun `parseAtrvVoltage parses valid formats and rejects out of range`() {
        assertEquals(14.1, Elm327Parser.parseAtrvVoltage("14.1V>")!!, 0.01)
        assertEquals(12.6, Elm327Parser.parseAtrvVoltage(" 12,6 V ")!!, 0.01)
        assertEquals(null, Elm327Parser.parseAtrvVoltage("?"))
    }

    @Test
    fun `parseProtocolNumber detects CAN vs legacy protocols`() {
        assertEquals("A6" to true, Elm327Parser.parseProtocolNumber("A6\r\n>"))
        assertEquals("7" to true, Elm327Parser.parseProtocolNumber("7>"))
        assertEquals("3" to false, Elm327Parser.parseProtocolNumber("3\r\n>"))
        assertEquals("A5" to false, Elm327Parser.parseProtocolNumber("A5\r\n>"))
    }

    @Test
    fun `parseMilStatus decodes MIL bit and DTC count`() {
        // 0x83 = 1000 0011 -> MIL ON, 3 DTCs
        val status = Elm327Parser.parseMilStatus("41 01 83 07 65 04>")
        assertNotNull(status)
        assertTrue(status!!.milOn)
        assertEquals(3, status.dtcCount)

        val off = Elm327Parser.parseMilStatus("410100076504>")
        assertNotNull(off)
        assertFalse(off!!.milOn)
        assertEquals(0, off.dtcCount)
    }

    @Test
    fun `parseDtcResponse handles CAN single frame, ISO-TP multi-frame, and legacy KWP frames`() {
        // CAN single frame: 2 DTCs -> P0300 (03 00) and P0171 (01 71)
        val canSingle = "43 02 03 00 01 71>"
        assertEquals(listOf("P0300", "P0171"), Elm327Parser.parseDtcResponse(canSingle, 0x43, isCanHint = true))

        // ISO-TP multi-frame: 4 DTCs -> P0300, P0171, P0420, U0100 (C1 00)
        val isoTp = "00A\r\n0: 43 04 03 00 01 71\r\n1: 04 20 C1 00 00 00\r\n>"
        assertEquals(
            listOf("P0300", "P0171", "P0420", "U0100"),
            Elm327Parser.parseDtcResponse(isoTp, 0x43, isCanHint = true)
        )

        // Legacy ISO 9141 / KWP2000 (no count byte, 3 slots padded with 00 00)
        val legacy = "43 03 00 01 71 00 00>"
        assertEquals(listOf("P0300", "P0171"), Elm327Parser.parseDtcResponse(legacy, 0x43, isCanHint = false))

        // Zero DTCs
        assertEquals(emptyList<String>(), Elm327Parser.parseDtcResponse("43 00>", 0x43, isCanHint = true))
        assertEquals(emptyList<String>(), Elm327Parser.parseDtcResponse("NO DATA>", 0x43, isCanHint = true))
    }

    @Test
    fun `decodeDtcBytes covers P, C, B, U prefixes and ignores 0000`() {
        assertEquals("P0301", Elm327Parser.decodeDtcBytes(0x03, 0x01))
        assertEquals("C0035", Elm327Parser.decodeDtcBytes(0x40, 0x35))
        assertEquals("B0001", Elm327Parser.decodeDtcBytes(0x80, 0x01))
        assertEquals("U0100", Elm327Parser.decodeDtcBytes(0xC1, 0x00))
        assertEquals(null, Elm327Parser.decodeDtcBytes(0x00, 0x00))
    }
}
