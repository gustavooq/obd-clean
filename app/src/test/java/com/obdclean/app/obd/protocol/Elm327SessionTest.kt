package com.obdclean.app.obd.protocol

import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.SimulatorScenario
import com.obdclean.app.obd.transport.SimulatedObdTransport
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class Elm327SessionTest {

    @Test
    fun `normal ELM327 session discovers PIDs, enables CAN fast suffix, and reads telemetry`() = runTest {
        val transport = SimulatedObdTransport(
            initialScenario = SimulatorScenario.NORMAL_DRIVE,
            simulateQuirkyCloneV21 = false,
            latencyMs = 0L
        )
        transport.connect()
        val session = Elm327Session(transport, cloneCompatMode = false)

        val initInfo = session.initialize()
        assertTrue(initInfo.elmVersion.contains("ELM327"))

        val supported = session.discoverVehicleCapabilities()
        assertTrue(0x0C in supported)
        assertTrue(0x0D in supported)
        assertTrue(0x05 in supported)
        assertTrue(0x2F in supported)
        assertTrue(0x42 in supported)
        assertTrue(session.deviceInfo.isCanProtocol)
        assertTrue(session.deviceInfo.fastCanSuffixEnabled)

        val rpm = session.readPid(ObdPidId.RPM)
        assertNotNull(rpm.value)
        assertTrue(rpm.value!! in 700.0..6500.0)

        val coolant = session.readPid(ObdPidId.COOLANT_TEMP)
        assertNotNull(coolant.value)
        assertTrue(coolant.value!! in 80.0..98.0)

        val logExport = session.exportLogText()
        assertTrue(logExport.contains("OBD Clean"))
        assertTrue(logExport.contains("0100"))
    }

    @Test
    fun `quirky ELM327 v21 clone automatically falls back from fast CAN suffix without failing`() = runTest {
        val transport = SimulatedObdTransport(
            initialScenario = SimulatorScenario.NORMAL_DRIVE,
            simulateQuirkyCloneV21 = true,
            latencyMs = 0L
        )
        transport.connect()
        val session = Elm327Session(transport, cloneCompatMode = false)

        session.initialize()
        val supported = session.discoverVehicleCapabilities()
        assertTrue(0x0C in supported)
        assertFalse(session.deviceInfo.fastCanSuffixEnabled)

        val rpm = session.readPid(ObdPidId.RPM)
        assertNotNull(rpm.value)
        assertEquals(ElmErrorKind.NONE, rpm.error)
    }

    @Test
    fun `cloneCompatMode skips ATAT1 and fast CAN probe`() = runTest {
        val transport = SimulatedObdTransport(
            initialScenario = SimulatorScenario.NORMAL_DRIVE,
            simulateQuirkyCloneV21 = false,
            latencyMs = 0L
        )
        transport.connect()
        val session = Elm327Session(transport, cloneCompatMode = true)

        session.initialize()
        session.discoverVehicleCapabilities()
        assertFalse(session.deviceInfo.fastCanSuffixEnabled)
        assertTrue(session.deviceInfo.cloneCompatMode)
        assertFalse(session.exportLogText().contains("ATAT1"))
    }

    @Test
    fun `scanDtcs and clearDtcs work end-to-end on WITH_DTCS scenario`() = runTest {
        val transport = SimulatedObdTransport(
            initialScenario = SimulatorScenario.WITH_DTCS,
            latencyMs = 0L
        )
        transport.connect()
        val session = Elm327Session(transport)
        session.initialize()
        session.discoverVehicleCapabilities()

        val scanBefore = session.scanDtcs()
        assertTrue(scanBefore.milStatus?.milOn == true)
        assertEquals(listOf("P0300", "P0171"), scanBefore.confirmedCodes)
        assertEquals(listOf("P0420", "U0100"), scanBefore.pendingCodes)

        assertTrue(session.clearDtcs())

        val scanAfter = session.scanDtcs()
        assertFalse(scanAfter.milStatus?.milOn == true)
        assertTrue(scanAfter.confirmedCodes.isEmpty())
        assertTrue(scanAfter.pendingCodes.isEmpty())
    }

    @Test
    fun `ignition off sleeps cleanly and wakes up when ignition returns`() = runTest {
        val transport = SimulatedObdTransport(
            initialScenario = SimulatorScenario.IGNITION_OFF,
            latencyMs = 0L
        )
        transport.connect()
        val session = Elm327Session(transport)
        session.initialize()

        assertTrue(session.discoverVehicleCapabilities().isEmpty())
        assertFalse(session.probeIgnition())
        assertEquals(12.3, session.readBatteryAtrvOnly()!!, 0.1)

        // Turn ignition ON
        transport.scenario = SimulatorScenario.NORMAL_DRIVE
        assertTrue(session.probeIgnition())
        assertTrue(session.discoverVehicleCapabilities().isNotEmpty())
    }
}
