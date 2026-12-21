package com.obdclean.app.obd.protocol

import com.obdclean.app.obd.model.ObdPidId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PriorityPollingSchedulerTest {

    @Test
    fun `resolves Speed-Density sensors when car lacks MAF and ECU fuel rate`() {
        val scheduler = PriorityPollingScheduler()
        // Typical Brazilian flex car without MAF (0x10) or Fuel Rate (0x5E): has RPM, Speed, Coolant, MAP, IAT, TPS
        val supported = setOf(0x05, 0x0B, 0x0C, 0x0D, 0x0F, 0x11)
        val active = scheduler.resolveActiveHardwarePids(
            visibleDashboardPids = listOf(ObdPidId.RPM, ObdPidId.SPEED, ObdPidId.INSTANT_FUEL, ObdPidId.OIL_TEMP),
            supportedMode01Pids = supported
        )

        assertTrue(ObdPidId.MAP_PRESSURE in active)
        assertTrue(ObdPidId.INTAKE_TEMP in active)
        assertTrue(ObdPidId.BATTERY_VOLTAGE in active) // Always kept via ATRV fallback
        assertFalse(ObdPidId.MAF_RATE in active)
        assertFalse(ObdPidId.OIL_TEMP in active) // Filtered out because 0x5C is unsupported
    }

    @Test
    fun `prioritizes due slow and medium PIDs so coolant and voltage never starve`() {
        val scheduler = PriorityPollingScheduler()
        val supported = setOf(0x04, 0x05, 0x0C, 0x0D, 0x42)
        val visible = listOf(ObdPidId.RPM, ObdPidId.SPEED, ObdPidId.COOLANT_TEMP, ObdPidId.BATTERY_VOLTAGE, ObdPidId.ENGINE_LOAD)

        // Initially all periodic PIDs are due before fast round-robin dominates
        val firstBatch = (1..5).mapNotNull { scheduler.nextPid(1_000L, visible, supported) }
        assertTrue(ObdPidId.COOLANT_TEMP in firstBatch)
        assertTrue(ObdPidId.BATTERY_VOLTAGE in firstBatch)
        assertTrue(ObdPidId.ENGINE_LOAD in firstBatch)

        // Immediately after (t = 1_100 ms), only FAST PIDs should alternate
        val fast1 = scheduler.nextPid(1_100L, visible, supported)
        val fast2 = scheduler.nextPid(1_200L, visible, supported)
        assertTrue(fast1 == ObdPidId.RPM || fast1 == ObdPidId.SPEED)
        assertTrue(fast2 == ObdPidId.RPM || fast2 == ObdPidId.SPEED)
        assertTrue(fast1 != fast2)

        // After 5 seconds, SLOW PIDs become due again
        val after5s = scheduler.nextPid(6_100L, visible, supported)
        assertEquals(true, after5s == ObdPidId.COOLANT_TEMP || after5s == ObdPidId.BATTERY_VOLTAGE || after5s == ObdPidId.ENGINE_LOAD)
    }
}
