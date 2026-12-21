package com.obdclean.app.data.preferences

import com.obdclean.app.domain.model.DashboardLayoutPreset
import com.obdclean.app.domain.model.TripSnapshot
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.SimulatorScenario
import com.obdclean.app.ui.theme.OemPalettes
import com.obdclean.app.ui.theme.ThemeColorMode

data class ObdSettings(
    val themeColorMode: ThemeColorMode = ThemeColorMode.DARK,
    val accentColorLong: Long = OemPalettes.DEFAULT_ACCENT,
    val layoutPreset: DashboardLayoutPreset = DashboardLayoutPreset.CLUSTER,
    val clusterSlots: List<ObdPidId> = DEFAULT_CLUSTER_SLOTS,
    val techGridSlots: List<ObdPidId> = DEFAULT_TECH_GRID_SLOTS,
    val minimalSlots: List<ObdPidId> = DEFAULT_MINIMAL_SLOTS,
    val lastDeviceAddress: String = "",
    val lastDeviceName: String = "",
    val autoReconnectOnStart: Boolean = true,
    val cloneCompatMode: Boolean = false,
    val backgroundMonitoringEnabled: Boolean = true,
    val criticalAlertAudioEnabled: Boolean = true,
    val simulatorEnabled: Boolean = false,
    val simulatorScenario: SimulatorScenario = SimulatorScenario.NORMAL_DRIVE,
    val vehicleProfile: VehicleProfile = VehicleProfile(),
    val savedTripSnapshot: TripSnapshot = TripSnapshot()
) {
    fun slotsFor(preset: DashboardLayoutPreset): List<ObdPidId> = when (preset) {
        DashboardLayoutPreset.CLUSTER -> clusterSlots
        DashboardLayoutPreset.TECH_GRID -> techGridSlots
        DashboardLayoutPreset.MINIMAL_ROAD -> minimalSlots
    }

    val activeSlots: List<ObdPidId>
        get() = slotsFor(layoutPreset)

    companion object {
        val DEFAULT_CLUSTER_SLOTS = listOf(
            ObdPidId.RPM,
            ObdPidId.SPEED,
            ObdPidId.COOLANT_TEMP,
            ObdPidId.BATTERY_VOLTAGE,
            ObdPidId.INSTANT_FUEL,
            ObdPidId.ENGINE_LOAD
        )

        val DEFAULT_TECH_GRID_SLOTS = listOf(
            ObdPidId.RPM,
            ObdPidId.SPEED,
            ObdPidId.COOLANT_TEMP,
            ObdPidId.BATTERY_VOLTAGE,
            ObdPidId.ENGINE_LOAD,
            ObdPidId.THROTTLE_POS,
            ObdPidId.MAP_PRESSURE,
            ObdPidId.INTAKE_TEMP
        )

        val DEFAULT_MINIMAL_SLOTS = listOf(
            ObdPidId.SPEED,
            ObdPidId.COOLANT_TEMP,
            ObdPidId.BATTERY_VOLTAGE,
            ObdPidId.INSTANT_FUEL
        )
    }
}
