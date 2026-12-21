package com.obdclean.app.domain.trip

import com.obdclean.app.domain.model.FuelEstimationMethod
import com.obdclean.app.domain.model.FuelType
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.ObdSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TripComputerEngineTest {

    @Test
    fun `integrates distance, elapsed time, max speed and max coolant accurately`() {
        val engine = TripComputerEngine()
        val profile = VehicleProfile()

        // 72 km/h = 20 m/s -> in 10 seconds should travel 0.2 km
        val snap = ObdSnapshot(
            values = mapOf(
                ObdPidId.SPEED to 72.0,
                ObdPidId.RPM to 2400.0,
                ObdPidId.COOLANT_TEMP to 91.0,
                ObdPidId.MAF_RATE to 14.0
            )
        )
        engine.update(snap, profile, 1_000L)
        engine.update(snap, profile, 6_000L)
        val state = engine.update(snap.copy(values = snap.values + (ObdPidId.COOLANT_TEMP to 95.0)), profile, 11_000L)

        assertEquals(0.2, state.distanceKm, 0.001)
        assertEquals(10.0, state.elapsedSeconds, 0.01)
        assertEquals(72.0, state.maxSpeedKmh, 0.01)
        assertEquals(95.0, state.maxCoolantC!!, 0.01)
        assertEquals(FuelEstimationMethod.MAF, state.fuelMethod)
    }

    @Test
    fun `falls back to Speed-Density when MAF is absent and reflects Ethanol vs Gasoline E27`() {
        val engine = TripComputerEngine()
        val snapNoMaf = ObdSnapshot(
            values = mapOf(
                ObdPidId.SPEED to 80.0,
                ObdPidId.RPM to 2500.0,
                ObdPidId.MAP_PRESSURE to 65.0,
                ObdPidId.INTAKE_TEMP to 35.0,
                ObdPidId.THROTTLE_POS to 25.0
            )
        )

        val gasProfile = VehicleProfile(displacementLiters = 1.6, fuelType = FuelType.GASOLINE_E27)
        val ethanolProfile = VehicleProfile(displacementLiters = 1.6, fuelType = FuelType.ETHANOL_E100)

        val gasFlow = engine.estimateFuelFlow(snapNoMaf, gasProfile)
        val ethanolFlow = engine.estimateFuelFlow(snapNoMaf, ethanolProfile)

        assertEquals(FuelEstimationMethod.MAP_SPEED_DENSITY, gasFlow.method)
        assertNotNull(gasFlow.litersPerHour)
        assertNotNull(ethanolFlow.litersPerHour)
        // Ethanol AFR (9.0) burns noticeably more L/h than Gasoline E27 (13.2) for same airflow
        assertTrue(ethanolFlow.litersPerHour!! > gasFlow.litersPerHour!! * 1.30)
    }

    @Test
    fun `detects deceleration cut-off DFCO downhill in gear`() {
        val engine = TripComputerEngine()
        val profile = VehicleProfile()
        val coastingSnap = ObdSnapshot(
            values = mapOf(
                ObdPidId.SPEED to 75.0,
                ObdPidId.RPM to 2600.0,
                ObdPidId.THROTTLE_POS to 1.0,
                ObdPidId.MAP_PRESSURE to 21.0,
                ObdPidId.INTAKE_TEMP to 32.0
            )
        )

        val state = engine.update(coastingSnap, profile, 1_000L)
        assertTrue(state.isCutOffActive)
        assertEquals(0.0, state.instantLitersPerHour!!, 0.001)
        assertEquals(99.9, state.instantKmPerL!!, 0.01)
    }

    @Test
    fun `calibration factor scales fuel flow and snapshot restores cleanly`() {
        val engine = TripComputerEngine()
        val snap = ObdSnapshot(
            values = mapOf(
                ObdPidId.SPEED to 60.0,
                ObdPidId.RPM to 2000.0,
                ObdPidId.FUEL_RATE to 6.0,
                ObdPidId.THROTTLE_POS to 20.0
            )
        )
        val baseFlow = engine.estimateFuelFlow(snap, VehicleProfile(fuelCalibrationPercent = 100))
        val calFlow = engine.estimateFuelFlow(snap, VehicleProfile(fuelCalibrationPercent = 110))
        assertEquals(FuelEstimationMethod.ECU_FUEL_RATE, baseFlow.method)
        assertEquals(6.0, baseFlow.litersPerHour!!, 0.01)
        assertEquals(6.6, calFlow.litersPerHour!!, 0.01)

        engine.update(snap, VehicleProfile(), 1_000L)
        engine.update(snap, VehicleProfile(), 6_000L)
        val exported = engine.exportSnapshot()
        assertTrue(exported.distanceKm > 0.0)

        val restored = TripComputerEngine()
        restored.restoreFromSnapshot(exported)
        assertEquals(exported.distanceKm, restored.currentState.distanceKm, 0.0001)
        assertFalse(restored.reset().distanceKm > 0.0)
    }
}
