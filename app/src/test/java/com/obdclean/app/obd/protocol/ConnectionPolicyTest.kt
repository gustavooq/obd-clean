package com.obdclean.app.obd.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectionPolicyTest {

    @Test
    fun `enters waiting ignition after 3 consecutive sleep errors`() {
        assertFalse(ConnectionPolicy.shouldEnterWaitingIgnition(1))
        assertFalse(ConnectionPolicy.shouldEnterWaitingIgnition(2))
        assertTrue(ConnectionPolicy.shouldEnterWaitingIgnition(3))
    }

    @Test
    fun `waiting ignition backs off from 5s to 15s after 2 minutes`() {
        assertEquals(5_000L, ConnectionPolicy.ignitionProbeDelayMs(0L))
        assertEquals(5_000L, ConnectionPolicy.ignitionProbeDelayMs(119_000L))
        assertEquals(15_000L, ConnectionPolicy.ignitionProbeDelayMs(120_000L))
        assertEquals(15_000L, ConnectionPolicy.ignitionProbeDelayMs(600_000L))
    }

    @Test
    fun `background ignition-off stops after 15 minutes but foreground stays open`() {
        assertFalse(ConnectionPolicy.shouldStopServiceForIgnitionOff(14 * 60_000L, isInBackground = true))
        assertTrue(ConnectionPolicy.shouldStopServiceForIgnitionOff(15 * 60_000L, isInBackground = true))
        assertFalse(ConnectionPolicy.shouldStopServiceForIgnitionOff(30 * 60_000L, isInBackground = false))
    }

    @Test
    fun `reconnect backoff escalates and stops after 3 minutes in background`() {
        assertEquals(2_000L, ConnectionPolicy.reconnectDelayMs(1))
        assertEquals(4_000L, ConnectionPolicy.reconnectDelayMs(2))
        assertEquals(8_000L, ConnectionPolicy.reconnectDelayMs(3))
        assertEquals(15_000L, ConnectionPolicy.reconnectDelayMs(4))
        assertEquals(15_000L, ConnectionPolicy.reconnectDelayMs(10))

        assertFalse(ConnectionPolicy.shouldStopServiceForOutOfRange(179_000L, isInBackground = true))
        assertTrue(ConnectionPolicy.shouldStopServiceForOutOfRange(180_000L, isInBackground = true))
        assertFalse(ConnectionPolicy.shouldStopServiceForOutOfRange(300_000L, isInBackground = false))
    }
}
