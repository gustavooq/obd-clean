package com.obdclean.app.domain.trip

import com.obdclean.app.domain.model.FuelEstimationMethod
import com.obdclean.app.domain.model.TripSnapshot
import com.obdclean.app.domain.model.TripState
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.ObdSnapshot

/**
 * Pure current-trip computer supporting Brazilian Flex vehicles:
 * - Trapezoidal distance integration from OBD speed
 * - Fuel flow cascade: PID 015E -> MAF (0110) -> Speed-Density (MAP + IAT + RPM)
 * - DFCO (cut-off) heuristic when coasting in gear
 * - Calibration factor (%) + persistence snapshot restore/export
 */
class TripComputerEngine {
    private var state = TripState()
    private var lastSampleMs: Long? = null
    private var lastSpeedKmh: Double? = null

    val currentState: TripState get() = state

    fun restoreFromSnapshot(snapshot: TripSnapshot) {
        state = TripState(
            distanceKm = snapshot.distanceKm.coerceAtLeast(0.0),
            elapsedSeconds = snapshot.elapsedSeconds.coerceAtLeast(0.0),
            movingSeconds = snapshot.movingSeconds.coerceAtLeast(0.0),
            fuelUsedLiters = snapshot.fuelUsedLiters.coerceAtLeast(0.0),
            maxSpeedKmh = snapshot.maxSpeedKmh.coerceAtLeast(0.0),
            maxCoolantC = snapshot.maxCoolantC,
            lastUpdatedEpochMs = snapshot.lastUpdatedEpochMs
        )
        lastSampleMs = null
        lastSpeedKmh = null
    }

    fun exportSnapshot(): TripSnapshot {
        return TripSnapshot(
            distanceKm = state.distanceKm,
            elapsedSeconds = state.elapsedSeconds,
            movingSeconds = state.movingSeconds,
            fuelUsedLiters = state.fuelUsedLiters,
            maxSpeedKmh = state.maxSpeedKmh,
            maxCoolantC = state.maxCoolantC,
            lastUpdatedEpochMs = state.lastUpdatedEpochMs
        )
    }

    fun pauseSampling() {
        lastSampleMs = null
        lastSpeedKmh = null
    }

    fun reset(nowMs: Long = 0L): TripState {
        state = TripState(lastUpdatedEpochMs = nowMs)
        lastSampleMs = null
        lastSpeedKmh = null
        return state
    }

    fun update(snapshot: ObdSnapshot, profile: VehicleProfile, nowMs: Long): TripState {
        val prevMs = lastSampleMs
        val dtSec = if (prevMs != null && nowMs > prevMs) {
            ((nowMs - prevMs) / 1000.0).coerceAtMost(MAX_INTEGRATION_DT_SEC)
        } else {
            0.0
        }
        lastSampleMs = nowMs

        val speedKmh = snapshot.speedKmh?.coerceAtLeast(0.0)
        val rpm = snapshot.rpm?.coerceAtLeast(0.0)
        val coolantC = snapshot.coolantTempC

        // Distance (trapezoidal integration) & speed metrics
        var newDistanceKm = state.distanceKm
        var newMovingSec = state.movingSeconds
        var newMaxSpeed = state.maxSpeedKmh
        if (speedKmh != null) {
            if (speedKmh > newMaxSpeed) newMaxSpeed = speedKmh
            if (dtSec > 0.0) {
                val avgSegmentSpeed = if (lastSpeedKmh != null) (lastSpeedKmh!! + speedKmh) / 2.0 else speedKmh
                newDistanceKm += avgSegmentSpeed * (dtSec / 3600.0)
                if (speedKmh >= MOVING_THRESHOLD_KMH) {
                    newMovingSec += dtSec
                }
            }
            lastSpeedKmh = speedKmh
        }

        // Elapsed time advances only when engine is running or vehicle is moving
        val engineRunning = (rpm != null && rpm > 250.0) || (speedKmh != null && speedKmh >= MOVING_THRESHOLD_KMH)
        val newElapsedSec = if (engineRunning && dtSec > 0.0) state.elapsedSeconds + dtSec else state.elapsedSeconds

        // Max coolant temperature
        val newMaxCoolant = when {
            coolantC == null -> state.maxCoolantC
            state.maxCoolantC == null -> coolantC
            coolantC > state.maxCoolantC!! -> coolantC
            else -> state.maxCoolantC
        }

        // Fuel consumption calculation
        val fuelEval = estimateFuelFlow(snapshot, profile)
        val newFuelUsed = if (dtSec > 0.0 && fuelEval.litersPerHour != null && fuelEval.litersPerHour >= 0.0) {
            state.fuelUsedLiters + fuelEval.litersPerHour * (dtSec / 3600.0)
        } else {
            state.fuelUsedLiters
        }

        val instantKmPerL = when {
            fuelEval.litersPerHour == null -> null
            speedKmh == null || speedKmh < INSTANT_KML_MIN_SPEED_KMH -> null
            fuelEval.isCutOff || fuelEval.litersPerHour <= 0.05 -> 99.9
            else -> (speedKmh / fuelEval.litersPerHour).coerceIn(0.5, 99.9)
        }

        state = TripState(
            distanceKm = newDistanceKm,
            elapsedSeconds = newElapsedSec,
            movingSeconds = newMovingSec,
            fuelUsedLiters = newFuelUsed,
            maxSpeedKmh = newMaxSpeed,
            maxCoolantC = newMaxCoolant,
            instantLitersPerHour = fuelEval.litersPerHour,
            instantKmPerL = instantKmPerL,
            fuelMethod = fuelEval.method,
            isCutOffActive = fuelEval.isCutOff,
            lastUpdatedEpochMs = nowMs
        )
        return state
    }

    internal data class FuelFlowResult(
        val litersPerHour: Double?,
        val method: FuelEstimationMethod,
        val isCutOff: Boolean
    )

    internal fun estimateFuelFlow(snapshot: ObdSnapshot, profile: VehicleProfile): FuelFlowResult {
        val calibration = (profile.fuelCalibrationPercent.coerceIn(50, 150)) / 100.0
        val rpm = snapshot.rpm ?: 0.0
        val speed = snapshot.speedKmh ?: 0.0
        val tps = snapshot.throttlePos
        val map = snapshot.mapKpa

        // Detect deceleration fuel cut-off (DFCO — coasting in gear downhill)
        val isCutOff = speed >= 20.0 && rpm >= 1400.0 && (
            (tps != null && tps <= 2.5) || (map != null && map <= 25.0)
        )

        // Priority 1: Direct ECU Fuel Rate (PID 015E)
        val ecuLph = snapshot.ecuFuelRateLph
        if (ecuLph != null) {
            val lph = if (isCutOff && ecuLph < 0.3) 0.0 else (ecuLph * calibration).coerceAtLeast(0.0)
            return FuelFlowResult(lph, FuelEstimationMethod.ECU_FUEL_RATE, isCutOff && lph <= 0.05)
        }

        val fuel = profile.fuelType
        val afr = fuel.stoichiometricAfr
        val densityGPerL = fuel.densityGramsPerLiter

        // Priority 2: Mass Air Flow (MAF, PID 0110)
        val mafGs = snapshot.mafGramsPerSec
        if (mafGs != null) {
            if (rpm < 200.0) {
                return FuelFlowResult(0.0, FuelEstimationMethod.MAF, false)
            }
            if (isCutOff) {
                return FuelFlowResult(0.0, FuelEstimationMethod.MAF, true)
            }
            val fuelGramsPerSec = mafGs / afr
            val litersPerHour = (fuelGramsPerSec * 3600.0 / densityGPerL) * calibration
            return FuelFlowResult(litersPerHour.coerceAtLeast(0.0), FuelEstimationMethod.MAF, false)
        }

        // Priority 3: Speed-Density fallback (MAP + IAT + RPM + Displacement * VE)
        val iatC = snapshot.intakeTempC
        if (map != null && rpm > 0.0) {
            if (rpm < 200.0) {
                return FuelFlowResult(0.0, FuelEstimationMethod.MAP_SPEED_DENSITY, false)
            }
            if (isCutOff) {
                return FuelFlowResult(0.0, FuelEstimationMethod.MAP_SPEED_DENSITY, true)
            }
            val iatKelvin = ((iatC ?: 30.0) + 273.15).coerceIn(240.0, 380.0)
            val imap = rpm * map / iatKelvin
            // Ideal gas law for 4-stroke engine:
            // MAF (g/s) = (IMAP / 120) * VE * Displacement(L) * M_air(28.97) / R(8.314)
            val ve = profile.volumetricEfficiency.coerceIn(0.45, 1.15)
            val displacement = profile.displacementLiters.coerceIn(0.6, 8.0)
            val estimatedMafGs = (imap / 120.0) * ve * displacement * (MOLAR_MASS_AIR / GAS_CONSTANT_R)
            val fuelGramsPerSec = estimatedMafGs / afr
            val litersPerHour = (fuelGramsPerSec * 3600.0 / densityGPerL) * calibration
            return FuelFlowResult(litersPerHour.coerceAtLeast(0.0), FuelEstimationMethod.MAP_SPEED_DENSITY, false)
        }

        return FuelFlowResult(null, FuelEstimationMethod.UNAVAILABLE, false)
    }

    companion object {
        private const val MAX_INTEGRATION_DT_SEC = 5.0
        private const val MOVING_THRESHOLD_KMH = 3.0
        private const val INSTANT_KML_MIN_SPEED_KMH = 5.0
        private const val MOLAR_MASS_AIR = 28.97
        private const val GAS_CONSTANT_R = 8.314
    }
}
