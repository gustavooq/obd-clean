package com.obdclean.app.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.obdclean.app.domain.model.DashboardLayoutPreset
import com.obdclean.app.domain.model.FuelType
import com.obdclean.app.domain.model.TripSnapshot
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.ObdPidCatalog
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.SimulatorScenario
import com.obdclean.app.ui.theme.OemPalettes
import com.obdclean.app.ui.theme.ThemeColorMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.obdDataStore: DataStore<Preferences> by preferencesDataStore(name = "obd_clean_settings")

class ObdSettingsRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val ACCENT_COLOR = longPreferencesKey("accent_color")
        val LAYOUT_PRESET = stringPreferencesKey("layout_preset")
        val CLUSTER_SLOTS = stringPreferencesKey("cluster_slots")
        val TECH_SLOTS = stringPreferencesKey("tech_slots")
        val MINIMAL_SLOTS = stringPreferencesKey("minimal_slots")

        val LAST_BT_ADDRESS = stringPreferencesKey("last_bt_address")
        val LAST_BT_NAME = stringPreferencesKey("last_bt_name")
        val AUTO_RECONNECT = booleanPreferencesKey("auto_reconnect")
        val CLONE_COMPAT = booleanPreferencesKey("clone_compat")
        val BG_MONITORING = booleanPreferencesKey("bg_monitoring")
        val CRITICAL_AUDIO = booleanPreferencesKey("critical_audio")
        val SIMULATOR_ENABLED = booleanPreferencesKey("simulator_enabled")
        val SIMULATOR_SCENARIO = stringPreferencesKey("simulator_scenario")

        val VEHICLE_NAME = stringPreferencesKey("vehicle_name")
        val DISPLACEMENT = doublePreferencesKey("displacement_liters")
        val FUEL_TYPE = stringPreferencesKey("fuel_type")
        val FUEL_CALIBRATION = intPreferencesKey("fuel_calibration_pct")
        val COOLANT_WARN = intPreferencesKey("coolant_warn_c")
        val COOLANT_CRIT = intPreferencesKey("coolant_crit_c")
        val COLD_RPM_LIMIT = intPreferencesKey("cold_rpm_limit")
        val REDLINE_RPM = intPreferencesKey("redline_rpm")

        val TRIP_DISTANCE = doublePreferencesKey("trip_distance_km")
        val TRIP_ELAPSED = doublePreferencesKey("trip_elapsed_s")
        val TRIP_MOVING = doublePreferencesKey("trip_moving_s")
        val TRIP_FUEL_USED = doublePreferencesKey("trip_fuel_l")
        val TRIP_MAX_SPEED = doublePreferencesKey("trip_max_speed")
        val TRIP_MAX_COOLANT = doublePreferencesKey("trip_max_coolant")
        val TRIP_HAS_MAX_COOLANT = booleanPreferencesKey("trip_has_max_coolant")
        val TRIP_UPDATED_MS = longPreferencesKey("trip_updated_ms")
    }

    val settingsFlow: Flow<ObdSettings> = context.obdDataStore.data.map { prefs ->
        val themeMode = prefs[Keys.THEME_MODE]?.let {
            runCatching { ThemeColorMode.valueOf(it) }.getOrNull()
        } ?: ThemeColorMode.DARK

        val layoutPreset = prefs[Keys.LAYOUT_PRESET]?.let {
            runCatching { DashboardLayoutPreset.valueOf(it) }.getOrNull()
        } ?: DashboardLayoutPreset.CLUSTER

        val fuelType = prefs[Keys.FUEL_TYPE]?.let {
            runCatching { FuelType.valueOf(it) }.getOrNull()
        } ?: FuelType.GASOLINE_E27

        val scenario = prefs[Keys.SIMULATOR_SCENARIO]?.let {
            runCatching { SimulatorScenario.valueOf(it) }.getOrNull()
        } ?: SimulatorScenario.NORMAL_DRIVE

        val vehicleProfile = VehicleProfile(
            name = prefs[Keys.VEHICLE_NAME]?.takeIf { it.isNotBlank() } ?: "Meu Carro",
            displacementLiters = (prefs[Keys.DISPLACEMENT] ?: 1.6).coerceIn(0.6, 8.0),
            fuelType = fuelType,
            fuelCalibrationPercent = (prefs[Keys.FUEL_CALIBRATION] ?: 100).coerceIn(50, 150),
            coolantWarningC = (prefs[Keys.COOLANT_WARN] ?: 105).coerceIn(90, 120),
            coolantCriticalC = (prefs[Keys.COOLANT_CRIT] ?: 112).coerceIn(98, 130),
            coldEngineRpmLimit = (prefs[Keys.COLD_RPM_LIMIT] ?: 3500).coerceIn(2000, 5500),
            redlineRpm = (prefs[Keys.REDLINE_RPM] ?: 6500).coerceIn(4000, 9000)
        )

        val tripSnapshot = TripSnapshot(
            distanceKm = prefs[Keys.TRIP_DISTANCE] ?: 0.0,
            elapsedSeconds = prefs[Keys.TRIP_ELAPSED] ?: 0.0,
            movingSeconds = prefs[Keys.TRIP_MOVING] ?: 0.0,
            fuelUsedLiters = prefs[Keys.TRIP_FUEL_USED] ?: 0.0,
            maxSpeedKmh = prefs[Keys.TRIP_MAX_SPEED] ?: 0.0,
            maxCoolantC = if (prefs[Keys.TRIP_HAS_MAX_COOLANT] == true) prefs[Keys.TRIP_MAX_COOLANT] else null,
            lastUpdatedEpochMs = prefs[Keys.TRIP_UPDATED_MS] ?: 0L
        )

        ObdSettings(
            themeColorMode = themeMode,
            accentColorLong = prefs[Keys.ACCENT_COLOR] ?: OemPalettes.DEFAULT_ACCENT,
            layoutPreset = layoutPreset,
            clusterSlots = decodeSlots(prefs[Keys.CLUSTER_SLOTS], ObdSettings.DEFAULT_CLUSTER_SLOTS),
            techGridSlots = decodeSlots(prefs[Keys.TECH_SLOTS], ObdSettings.DEFAULT_TECH_GRID_SLOTS),
            minimalSlots = decodeSlots(prefs[Keys.MINIMAL_SLOTS], ObdSettings.DEFAULT_MINIMAL_SLOTS),
            lastDeviceAddress = prefs[Keys.LAST_BT_ADDRESS] ?: "",
            lastDeviceName = prefs[Keys.LAST_BT_NAME] ?: "",
            autoReconnectOnStart = prefs[Keys.AUTO_RECONNECT] ?: true,
            cloneCompatMode = prefs[Keys.CLONE_COMPAT] ?: false,
            backgroundMonitoringEnabled = prefs[Keys.BG_MONITORING] ?: true,
            criticalAlertAudioEnabled = prefs[Keys.CRITICAL_AUDIO] ?: true,
            simulatorEnabled = prefs[Keys.SIMULATOR_ENABLED] ?: false,
            simulatorScenario = scenario,
            vehicleProfile = vehicleProfile,
            savedTripSnapshot = tripSnapshot
        )
    }

    suspend fun setThemeMode(mode: ThemeColorMode) {
        context.obdDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAccentColor(colorLong: Long) {
        context.obdDataStore.edit { it[Keys.ACCENT_COLOR] = colorLong }
    }

    suspend fun setLayoutPreset(preset: DashboardLayoutPreset) {
        context.obdDataStore.edit { it[Keys.LAYOUT_PRESET] = preset.name }
    }

    suspend fun updateSlotPid(preset: DashboardLayoutPreset, slotIndex: Int, pidId: ObdPidId) {
        context.obdDataStore.edit { prefs ->
            val key = when (preset) {
                DashboardLayoutPreset.CLUSTER -> Keys.CLUSTER_SLOTS
                DashboardLayoutPreset.TECH_GRID -> Keys.TECH_SLOTS
                DashboardLayoutPreset.MINIMAL_ROAD -> Keys.MINIMAL_SLOTS
            }
            val defaults = when (preset) {
                DashboardLayoutPreset.CLUSTER -> ObdSettings.DEFAULT_CLUSTER_SLOTS
                DashboardLayoutPreset.TECH_GRID -> ObdSettings.DEFAULT_TECH_GRID_SLOTS
                DashboardLayoutPreset.MINIMAL_ROAD -> ObdSettings.DEFAULT_MINIMAL_SLOTS
            }
            val list = decodeSlots(prefs[key], defaults).toMutableList()
            if (slotIndex in list.indices) {
                list[slotIndex] = pidId
                prefs[key] = encodeSlots(list)
            }
        }
    }

    suspend fun resetLayoutSlots(preset: DashboardLayoutPreset) {
        context.obdDataStore.edit { prefs ->
            when (preset) {
                DashboardLayoutPreset.CLUSTER -> prefs.remove(Keys.CLUSTER_SLOTS)
                DashboardLayoutPreset.TECH_GRID -> prefs.remove(Keys.TECH_SLOTS)
                DashboardLayoutPreset.MINIMAL_ROAD -> prefs.remove(Keys.MINIMAL_SLOTS)
            }
        }
    }

    suspend fun setLastBluetoothDevice(address: String, name: String) {
        context.obdDataStore.edit {
            it[Keys.LAST_BT_ADDRESS] = address
            it[Keys.LAST_BT_NAME] = name
        }
    }

    suspend fun setAutoReconnect(enabled: Boolean) {
        context.obdDataStore.edit { it[Keys.AUTO_RECONNECT] = enabled }
    }

    suspend fun setCloneCompatMode(enabled: Boolean) {
        context.obdDataStore.edit { it[Keys.CLONE_COMPAT] = enabled }
    }

    suspend fun setBackgroundMonitoring(enabled: Boolean) {
        context.obdDataStore.edit { it[Keys.BG_MONITORING] = enabled }
    }

    suspend fun setCriticalAlertAudio(enabled: Boolean) {
        context.obdDataStore.edit { it[Keys.CRITICAL_AUDIO] = enabled }
    }

    suspend fun setSimulatorEnabled(enabled: Boolean) {
        context.obdDataStore.edit { it[Keys.SIMULATOR_ENABLED] = enabled }
    }

    suspend fun setSimulatorScenario(scenario: SimulatorScenario) {
        context.obdDataStore.edit { it[Keys.SIMULATOR_SCENARIO] = scenario.name }
    }

    suspend fun setFuelType(fuelType: FuelType) {
        context.obdDataStore.edit { it[Keys.FUEL_TYPE] = fuelType.name }
    }

    suspend fun updateVehicleProfile(profile: VehicleProfile) {
        context.obdDataStore.edit {
            it[Keys.VEHICLE_NAME] = profile.name.trim().ifBlank { "Meu Carro" }
            it[Keys.DISPLACEMENT] = profile.displacementLiters.coerceIn(0.6, 8.0)
            it[Keys.FUEL_TYPE] = profile.fuelType.name
            it[Keys.FUEL_CALIBRATION] = profile.fuelCalibrationPercent.coerceIn(50, 150)
            it[Keys.COOLANT_WARN] = profile.coolantWarningC.coerceIn(90, 120)
            it[Keys.COOLANT_CRIT] = profile.coolantCriticalC.coerceIn(profile.coolantWarningC + 2, 130)
            it[Keys.COLD_RPM_LIMIT] = profile.coldEngineRpmLimit.coerceIn(2000, 5500)
            it[Keys.REDLINE_RPM] = profile.redlineRpm.coerceIn(4000, 9000)
        }
    }

    suspend fun saveTripSnapshot(snapshot: TripSnapshot) {
        context.obdDataStore.edit {
            it[Keys.TRIP_DISTANCE] = snapshot.distanceKm
            it[Keys.TRIP_ELAPSED] = snapshot.elapsedSeconds
            it[Keys.TRIP_MOVING] = snapshot.movingSeconds
            it[Keys.TRIP_FUEL_USED] = snapshot.fuelUsedLiters
            it[Keys.TRIP_MAX_SPEED] = snapshot.maxSpeedKmh
            if (snapshot.maxCoolantC != null) {
                it[Keys.TRIP_HAS_MAX_COOLANT] = true
                it[Keys.TRIP_MAX_COOLANT] = snapshot.maxCoolantC
            } else {
                it[Keys.TRIP_HAS_MAX_COOLANT] = false
                it.remove(Keys.TRIP_MAX_COOLANT)
            }
            it[Keys.TRIP_UPDATED_MS] = snapshot.lastUpdatedEpochMs
        }
    }

    private fun encodeSlots(slots: List<ObdPidId>): String = slots.joinToString(",") { it.name }

    private fun decodeSlots(raw: String?, defaults: List<ObdPidId>): List<ObdPidId> {
        if (raw.isNullOrBlank()) return defaults
        val parsed = raw.split(",").mapNotNull { ObdPidCatalog.byNameOrNull(it.trim()) }
        return if (parsed.size == defaults.size) parsed else defaults
    }
}
