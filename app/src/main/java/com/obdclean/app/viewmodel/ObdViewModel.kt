package com.obdclean.app.viewmodel

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.obdclean.app.ObdCleanApplication
import com.obdclean.app.data.preferences.ObdSettings
import com.obdclean.app.domain.model.ActiveAlert
import com.obdclean.app.domain.model.AlertType
import com.obdclean.app.domain.model.DashboardLayoutPreset
import com.obdclean.app.domain.model.DtcScanResult
import com.obdclean.app.domain.model.FuelType
import com.obdclean.app.domain.model.TripState
import com.obdclean.app.domain.model.VehicleProfile
import com.obdclean.app.obd.model.BluetoothDeviceItem
import com.obdclean.app.obd.model.ConnectionState
import com.obdclean.app.obd.model.ElmDeviceInfo
import com.obdclean.app.obd.model.ElmLogEntry
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.ObdSnapshot
import com.obdclean.app.obd.model.SimulatorScenario
import com.obdclean.app.obd.transport.BluetoothSppTransport
import com.obdclean.app.service.PermissionHelper
import com.obdclean.app.service.PermissionSummary
import com.obdclean.app.ui.theme.ThemeColorMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ObdUiState(
    val settings: ObdSettings = ObdSettings(),
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val snapshot: ObdSnapshot = ObdSnapshot(),
    val supportedPids: Set<Int> = emptySet(),
    val deviceInfo: ElmDeviceInfo = ElmDeviceInfo(),
    val tripState: TripState = TripState(),
    val activeAlerts: List<ActiveAlert> = emptyList(),
    val dtcScanResult: DtcScanResult? = null,
    val isScanningDtcs: Boolean = false,
    val elmLogs: List<ElmLogEntry> = emptyList(),
    val pairedDevices: List<BluetoothDeviceItem> = emptyList(),
    val permissions: PermissionSummary = PermissionSummary(
        hasBluetoothConnect = false,
        hasPostNotifications = false,
        canDrawOverlays = false,
        isAndroid13OrHigher = false
    ),
    val feedbackMessage: String? = null
)

class ObdViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as ObdCleanApplication
    private val coordinator = app.coordinator
    private val settingsRepo = app.settingsRepository
    private val dtcRepo = app.dtcRepository
    private val overlayController = app.alertOverlayController

    private val _pairedDevices = MutableStateFlow<List<BluetoothDeviceItem>>(emptyList())
    private val _permissions = MutableStateFlow(PermissionHelper.check(application))
    private val _feedbackMessage = MutableStateFlow<String?>(null)

    private val coreFlow = combine(
        settingsRepo.settingsFlow,
        coordinator.connectionState,
        coordinator.snapshot,
        coordinator.supportedPids,
        coordinator.deviceInfo
    ) { settings, conn, snap, pids, info ->
        CoreBundle(settings, conn, snap, pids, info)
    }

    private val domainFlow = combine(
        coordinator.tripState,
        coordinator.activeAlerts,
        coordinator.dtcScanResult,
        coordinator.isScanningDtcs,
        coordinator.elmLogs
    ) { trip, alerts, dtc, scanning, logs ->
        DomainBundle(trip, alerts, dtc, scanning, logs)
    }

    val uiState: StateFlow<ObdUiState> = combine(
        coreFlow,
        domainFlow,
        _pairedDevices,
        _permissions,
        _feedbackMessage
    ) { core, domain, paired, perms, feedback ->
        ObdUiState(
            settings = core.settings,
            connectionState = core.conn,
            snapshot = core.snap,
            supportedPids = core.pids,
            deviceInfo = core.info,
            tripState = domain.trip,
            activeAlerts = domain.alerts,
            dtcScanResult = domain.dtc,
            isScanningDtcs = domain.scanning,
            elmLogs = domain.logs,
            pairedDevices = paired,
            permissions = perms,
            feedbackMessage = feedback
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = ObdUiState(permissions = PermissionHelper.check(application))
    )

    init {
        refreshEnvironment()
    }

    fun refreshEnvironment() {
        val perms = PermissionHelper.check(app)
        _permissions.value = perms
        _pairedDevices.value = if (perms.hasBluetoothConnect) {
            BluetoothSppTransport.getPairedDevices(app)
        } else {
            emptyList()
        }
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    private fun postFeedback(message: String) {
        _feedbackMessage.value = message
    }

    // Connection & Simulator
    fun connectBluetooth(device: BluetoothDeviceItem) {
        coordinator.connectBluetooth(device.address, device.name)
    }

    fun reconnectLastOrSimulator() {
        val s = uiState.value.settings
        when {
            s.simulatorEnabled -> coordinator.connectSimulator(s.simulatorScenario)
            s.lastDeviceAddress.isNotBlank() -> coordinator.connectBluetooth(
                s.lastDeviceAddress,
                s.lastDeviceName.ifBlank { "ELM327" }
            )
            else -> postFeedback("Selecione um adaptador Bluetooth ou ative o Modo Simulador nos Ajustes.")
        }
    }

    fun disconnect() {
        coordinator.disconnect()
    }

    fun setSimulatorEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepo.setSimulatorEnabled(enabled)
        }
    }

    fun setSimulatorScenario(scenario: SimulatorScenario) {
        viewModelScope.launch {
            settingsRepo.setSimulatorScenario(scenario)
        }
    }

    // Dashboard Layout & Slots
    fun setLayoutPreset(preset: DashboardLayoutPreset) {
        viewModelScope.launch { settingsRepo.setLayoutPreset(preset) }
    }

    fun updateSlotPid(preset: DashboardLayoutPreset, slotIndex: Int, pidId: ObdPidId) {
        viewModelScope.launch { settingsRepo.updateSlotPid(preset, slotIndex, pidId) }
    }

    fun resetLayoutSlots(preset: DashboardLayoutPreset) {
        viewModelScope.launch {
            settingsRepo.resetLayoutSlots(preset)
            postFeedback("Slots restaurados para o padrão do layout.")
        }
    }

    // Trip & Vehicle
    fun resetTrip() {
        coordinator.resetTrip()
        postFeedback("Viagem zerada.")
    }

    fun setFuelTypeQuick(fuelType: FuelType) {
        viewModelScope.launch { settingsRepo.setFuelType(fuelType) }
    }

    fun updateVehicleProfile(profile: VehicleProfile) {
        viewModelScope.launch { settingsRepo.updateVehicleProfile(profile) }
    }

    // Alerts & Overlay
    fun silenceAlert(type: AlertType) {
        coordinator.silenceAlert(type)
    }

    fun testFloatingBanner() {
        val perms = PermissionHelper.check(app)
        _permissions.value = perms
        overlayController.showTestBanner(playAudio = uiState.value.settings.criticalAlertAudioEnabled)
        if (perms.canDrawOverlays) {
            postFeedback("Banner flutuante exibido no topo da tela.")
        } else {
            postFeedback("Permissão de sobreposição ausente — fallback enviado como notificação heads-up.")
        }
    }

    // Diagnostics & Reports
    fun scanDtcs() {
        coordinator.scanDtcs()
    }

    fun clearDtcs() {
        coordinator.clearDtcs { _, msg ->
            postFeedback(msg)
        }
    }

    fun copyDtcReportToClipboard() {
        val state = uiState.value
        val scan = state.dtcScanResult ?: DtcScanResult(scannedAtMs = System.currentTimeMillis())
        val report = dtcRepo.buildShareableReport(scan, state.settings.vehicleProfile, state.snapshot)
        copyToClipboard("Relatório OBD Clean", report)
        postFeedback("Relatório de diagnóstico copiado! Cole no WhatsApp ou numa IA.")
    }

    fun shareDtcReport(context: Context) {
        val state = uiState.value
        val scan = state.dtcScanResult ?: DtcScanResult(scannedAtMs = System.currentTimeMillis())
        val report = dtcRepo.buildShareableReport(scan, state.settings.vehicleProfile, state.snapshot)
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Relatório OBD Clean — ${state.settings.vehicleProfile.name}")
                putExtra(Intent.EXTRA_TEXT, report)
            }
            val chooser = Intent.createChooser(intent, "Compartilhar relatório OBD-II").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }.onFailure {
            copyToClipboard("Relatório OBD Clean", report)
            postFeedback("Relatório copiado para a área de transferência.")
        }
    }

    fun copyElmLogToClipboard() {
        val text = coordinator.exportElmLogText()
        copyToClipboard("Log ELM327 OBD Clean", text)
        postFeedback("Log ELM327 copiado para a área de transferência.")
    }

    // Settings & Theme
    fun setThemeMode(mode: ThemeColorMode) {
        viewModelScope.launch { settingsRepo.setThemeMode(mode) }
    }

    fun setAccentColor(colorLong: Long) {
        viewModelScope.launch { settingsRepo.setAccentColor(colorLong) }
    }

    fun setAutoReconnect(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setAutoReconnect(enabled) }
    }

    fun setCloneCompatMode(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setCloneCompatMode(enabled) }
    }

    fun setBackgroundMonitoring(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setBackgroundMonitoring(enabled) }
    }

    fun setCriticalAlertAudio(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.setCriticalAlertAudio(enabled) }
    }

    fun openBluetoothSettings() {
        if (!PermissionHelper.openBluetoothSettings(app)) {
            postFeedback("Não foi possível abrir as Configurações de Bluetooth neste aparelho.")
        }
    }

    fun openOverlaySettings() {
        if (!PermissionHelper.openOverlaySettings(app)) {
            postFeedback("Este aparelho não expõe a tela de sobreposição — o app usará notificação heads-up.")
        }
    }

    fun openAppDetailsSettings() {
        PermissionHelper.openAppDetailsSettings(app)
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private data class CoreBundle(
        val settings: ObdSettings,
        val conn: ConnectionState,
        val snap: ObdSnapshot,
        val pids: Set<Int>,
        val info: ElmDeviceInfo
    )

    private data class DomainBundle(
        val trip: TripState,
        val alerts: List<ActiveAlert>,
        val dtc: DtcScanResult?,
        val scanning: Boolean,
        val logs: List<ElmLogEntry>
    )
}
