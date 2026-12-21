package com.obdclean.app.service

import android.content.Context
import android.content.Intent
import com.obdclean.app.data.preferences.ObdSettings
import com.obdclean.app.data.preferences.ObdSettingsRepository
import com.obdclean.app.domain.alerts.SmartAlertEngine
import com.obdclean.app.domain.dtc.OfflineDtcRepository
import com.obdclean.app.domain.model.ActiveAlert
import com.obdclean.app.domain.model.AlertType
import com.obdclean.app.domain.model.DtcScanResult
import com.obdclean.app.domain.model.TripState
import com.obdclean.app.domain.trip.TripComputerEngine
import com.obdclean.app.obd.model.ConnectionState
import com.obdclean.app.obd.model.ElmDeviceInfo
import com.obdclean.app.obd.model.ElmLogEntry
import com.obdclean.app.obd.model.ObdPidId
import com.obdclean.app.obd.model.ObdSnapshot
import com.obdclean.app.obd.model.SimulatorScenario
import com.obdclean.app.obd.protocol.ConnectionPolicy
import com.obdclean.app.obd.protocol.Elm327Parser
import com.obdclean.app.obd.protocol.Elm327Session
import com.obdclean.app.obd.protocol.ObdTransport
import com.obdclean.app.obd.protocol.ObdTransportException
import com.obdclean.app.obd.protocol.PriorityPollingScheduler
import com.obdclean.app.obd.transport.BluetoothSppTransport
import com.obdclean.app.obd.transport.SimulatedObdTransport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Single source of truth coordinating ELM327 connection, polling, ignition sleep,
 * background foreground-service lifecycle, trip persistence, smart alerts, and DTC scans.
 */
class ObdRuntimeCoordinator(
    private val context: Context,
    val settingsRepository: ObdSettingsRepository,
    val dtcRepository: OfflineDtcRepository,
    val alertOverlayController: AlertOverlayController
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val scheduler = PriorityPollingScheduler()
    private val tripEngine = TripComputerEngine()
    private val alertEngine = SmartAlertEngine()

    private val _connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
    val connectionState: StateFlow<ConnectionState> = _connectionState.asStateFlow()

    private val _snapshot = MutableStateFlow(ObdSnapshot())
    val snapshot: StateFlow<ObdSnapshot> = _snapshot.asStateFlow()

    private val _supportedPids = MutableStateFlow<Set<Int>>(emptySet())
    val supportedPids: StateFlow<Set<Int>> = _supportedPids.asStateFlow()

    private val _deviceInfo = MutableStateFlow(ElmDeviceInfo())
    val deviceInfo: StateFlow<ElmDeviceInfo> = _deviceInfo.asStateFlow()

    private val _tripState = MutableStateFlow(TripState())
    val tripState: StateFlow<TripState> = _tripState.asStateFlow()

    private val _activeAlerts = MutableStateFlow<List<ActiveAlert>>(emptyList())
    val activeAlerts: StateFlow<List<ActiveAlert>> = _activeAlerts.asStateFlow()

    private val _dtcScanResult = MutableStateFlow<DtcScanResult?>(null)
    val dtcScanResult: StateFlow<DtcScanResult?> = _dtcScanResult.asStateFlow()

    private val _isScanningDtcs = MutableStateFlow(false)
    val isScanningDtcs: StateFlow<Boolean> = _isScanningDtcs.asStateFlow()

    private val _elmLogs = MutableStateFlow<List<ElmLogEntry>>(emptyList())
    val elmLogs: StateFlow<List<ElmLogEntry>> = _elmLogs.asStateFlow()

    @Volatile
    private var latestSettings: ObdSettings = ObdSettings()

    @Volatile
    private var isAppInForeground: Boolean = true

    @Volatile
    private var visibleDashboardPids: List<ObdPidId> = ObdSettings.DEFAULT_CLUSTER_SLOTS

    private var connectionJob: Job? = null
    private var activeSession: Elm327Session? = null
    private var activeTransport: ObdTransport? = null
    private var lastTripPersistMs: Long = 0L
    private var hasAutoConnectedOnce = false

    init {
        scope.launch {
            val initial = settingsRepository.settingsFlow.first()
            latestSettings = initial
            visibleDashboardPids = initial.activeSlots
            tripEngine.restoreFromSnapshot(initial.savedTripSnapshot)
            _tripState.value = tripEngine.currentState

            settingsRepository.settingsFlow.collect { updated ->
                val prevSim = latestSettings.simulatorEnabled
                val prevScenario = latestSettings.simulatorScenario
                latestSettings = updated
                visibleDashboardPids = updated.activeSlots

                if (updated.simulatorScenario != prevScenario) {
                    (activeTransport as? SimulatedObdTransport)?.scenario = updated.simulatorScenario
                }
                if (updated.simulatorEnabled != prevSim) {
                    if (updated.simulatorEnabled) {
                        connectSimulator(updated.simulatorScenario)
                    } else if (activeTransport?.isSimulator == true) {
                        disconnect()
                    }
                }
            }
        }
    }

    fun onAppForegroundChanged(inForeground: Boolean) {
        isAppInForeground = inForeground
        if (inForeground) {
            alertOverlayController.dismissOverlay()
            if (!hasAutoConnectedOnce) {
                hasAutoConnectedOnce = true
                scope.launch {
                    // Wait briefly for initial settings load
                    delay(250L)
                    val s = latestSettings
                    if (_connectionState.value is ConnectionState.Disconnected) {
                        when {
                            s.simulatorEnabled -> connectSimulator(s.simulatorScenario)
                            s.autoReconnectOnStart && s.lastDeviceAddress.isNotBlank() &&
                                PermissionHelper.hasBluetoothConnect(context) -> {
                                connectBluetooth(s.lastDeviceAddress, s.lastDeviceName.ifBlank { "ELM327" })
                            }
                        }
                    }
                }
            }
        } else {
            persistTripSnapshotNow()
            // If running Bluetooth without background monitoring enabled, disconnect cleanly on background
            val transport = activeTransport
            if (transport != null && !transport.isSimulator && !latestSettings.backgroundMonitoringEnabled) {
                disconnect()
            }
        }
    }

    fun connectSimulator(scenario: SimulatorScenario = latestSettings.simulatorScenario) {
        stopConnectionLoop()
        val simTransport = SimulatedObdTransport(
            initialScenario = scenario,
            simulateQuirkyCloneV21 = false
        )
        startConnectionLoop(
            deviceName = "Simulador (${scenario.label})",
            isBluetoothReal = false,
            transportFactory = { simTransport }
        )
    }

    fun connectBluetooth(address: String, name: String) {
        if (!PermissionHelper.hasBluetoothConnect(context)) {
            _connectionState.value = ConnectionState.Error(
                "Permissão Bluetooth (BLUETOOTH_CONNECT) necessária para conectar ao adaptador."
            )
            return
        }
        scope.launch {
            settingsRepository.setLastBluetoothDevice(address, name)
            if (latestSettings.simulatorEnabled) {
                settingsRepository.setSimulatorEnabled(false)
            }
        }
        stopConnectionLoop()
        startConnectionLoop(
            deviceName = name,
            isBluetoothReal = true,
            transportFactory = { BluetoothSppTransport(context, address, name) }
        )
    }

    fun disconnect() {
        stopConnectionLoop()
        stopForegroundServiceIfRunning()
        tripEngine.pauseSampling()
        persistTripSnapshotNow()
        alertEngine.clearAll()
        _activeAlerts.value = emptyList()
        _connectionState.value = ConnectionState.Disconnected
    }

    fun resetTrip() {
        val now = System.currentTimeMillis()
        _tripState.value = tripEngine.reset(now)
        alertEngine.resetTripSilences()
        _activeAlerts.value = _activeAlerts.value.map { it.copy(isSilenced = false) }
        persistTripSnapshotNow()
    }

    fun silenceAlert(type: AlertType) {
        _activeAlerts.value = alertEngine.silence(type)
        alertOverlayController.dismissOverlay()
    }

    fun exportElmLogText(): String {
        val session = activeSession
        return session?.exportLogText()
            ?: "=== OBD Clean — Log ELM327 ===\nNenhuma sessão ELM327 ativa ou registrada ainda."
    }

    fun scanDtcs() {
        val session = activeSession ?: run {
            _dtcScanResult.value = DtcScanResult(
                scannedAtMs = System.currentTimeMillis(),
                errorMessage = "Conecte um adaptador OBD-II (ou ative o Modo Simulador) para escanear códigos."
            )
            return
        }
        if (_isScanningDtcs.value) return

        scope.launch {
            _isScanningDtcs.value = true
            try {
                val raw = session.scanDtcs()
                val entries = dtcRepository.resolveList(raw.confirmedCodes, raw.pendingCodes)
                val errMsg = if (raw.error != com.obdclean.app.obd.protocol.ElmErrorKind.NONE) {
                    "Falha na comunicação com a ECU (${raw.error}). Verifique se a ignição está ligada."
                } else {
                    null
                }
                _dtcScanResult.value = DtcScanResult(
                    scannedAtMs = System.currentTimeMillis(),
                    milStatus = raw.milStatus,
                    entries = entries,
                    errorMessage = errMsg
                )
                if (raw.milStatus != null) {
                    val updatedSnap = _snapshot.value.copy(
                        milStatus = raw.milStatus,
                        timestampMs = System.currentTimeMillis()
                    )
                    _snapshot.value = updatedSnap
                    evaluateAlerts(updatedSnap)
                }
            } catch (e: Exception) {
                _dtcScanResult.value = DtcScanResult(
                    scannedAtMs = System.currentTimeMillis(),
                    errorMessage = "Erro ao escanear códigos: ${e.message}"
                )
            } finally {
                _isScanningDtcs.value = false
            }
        }
    }

    fun clearDtcs(onResult: (Boolean, String) -> Unit) {
        val session = activeSession ?: run {
            onResult(false, "Adaptador desconectado.")
            return
        }
        scope.launch {
            _isScanningDtcs.value = true
            try {
                val ok = session.clearDtcs()
                if (ok) {
                    delay(400L)
                    // Re-scan to confirm codes were cleared
                    val raw = session.scanDtcs()
                    val entries = dtcRepository.resolveList(raw.confirmedCodes, raw.pendingCodes)
                    _dtcScanResult.value = DtcScanResult(
                        scannedAtMs = System.currentTimeMillis(),
                        milStatus = raw.milStatus,
                        entries = entries
                    )
                    if (raw.milStatus != null) {
                        val updatedSnap = _snapshot.value.copy(milStatus = raw.milStatus)
                        _snapshot.value = updatedSnap
                        evaluateAlerts(updatedSnap)
                    }
                    onResult(true, "Códigos limpos com sucesso pela ECU.")
                } else {
                    onResult(false, "A ECU não confirmou a limpeza (verifique se o motor está desligado com ignição ligada).")
                }
            } catch (e: Exception) {
                onResult(false, "Falha ao limpar códigos: ${e.message}")
            } finally {
                _isScanningDtcs.value = false
            }
        }
    }

    private fun startConnectionLoop(
        deviceName: String,
        isBluetoothReal: Boolean,
        transportFactory: () -> ObdTransport
    ) {
        if (isBluetoothReal && latestSettings.backgroundMonitoringEnabled && PermissionHelper.hasBluetoothConnect(context)) {
            startForegroundServiceSafely()
        } else {
            stopForegroundServiceIfRunning()
        }

        connectionJob = scope.launch {
            var reconnectAttempt = 0
            var outOfRangeSinceMs: Long? = null

            while (true) {
                val transport = transportFactory()
                activeTransport = transport
                val session = Elm327Session(
                    transport = transport,
                    cloneCompatMode = latestSettings.cloneCompatMode,
                    onLogEntry = { _elmLogs.value = activeSession?.getLogsSnapshot().orEmpty() }
                )
                activeSession = session
                scheduler.reset()

                try {
                    _connectionState.value = ConnectionState.Connecting(deviceName)
                    transport.connect()
                    reconnectAttempt = 0
                    outOfRangeSinceMs = null

                    _connectionState.value = ConnectionState.InitializingElm(deviceName)
                    val initInfo = session.initialize()
                    _deviceInfo.value = initInfo
                    _elmLogs.value = session.getLogsSnapshot()

                    _connectionState.value = ConnectionState.DiscoveringPids(deviceName)
                    var supported = session.discoverVehicleCapabilities()
                    _deviceInfo.value = session.deviceInfo
                    _supportedPids.value = supported
                    _elmLogs.value = session.getLogsSnapshot()

                    // If ECU didn't respond to 0100 right away, enter WaitingIgnition instead of dropping BT
                    if (supported.isEmpty()) {
                        val wokeUp = runWaitingIgnitionLoop(session, deviceName)
                        if (!wokeUp) {
                            // Stopped cleanly by background ignition-off timeout
                            transport.disconnect()
                            disconnect()
                            return@launch
                        }
                        supported = session.discoverVehicleCapabilities()
                        _deviceInfo.value = session.deviceInfo
                        _supportedPids.value = supported
                    }

                    // Active Streaming Loop
                    var consecutiveSleepErrors = 0
                    var pollWindowStartMs = System.currentTimeMillis()
                    var pollsInWindow = 0
                    var currentHz = 0.0
                    val valueMap = mutableMapOf<ObdPidId, Double>()

                    _connectionState.value = ConnectionState.Streaming(
                        deviceName = deviceName,
                        isSimulator = transport.isSimulator,
                        protocolLabel = session.deviceInfo.protocolName,
                        fastCanMode = session.deviceInfo.fastCanSuffixEnabled,
                        pollHz = 0.0
                    )

                    while (transport.isConnected) {
                        val nowMs = System.currentTimeMillis()

                        // Periodic MIL check
                        if (scheduler.shouldPollMil(nowMs, supported)) {
                            val mil = session.readMilStatus()
                            scheduler.markMilPolled(nowMs)
                            if (mil != null) {
                                val updated = _snapshot.value.copy(milStatus = mil, timestampMs = nowMs)
                                _snapshot.value = updated
                                evaluateAlerts(updated)
                            }
                        }

                        val nextPid = scheduler.nextPid(nowMs, visibleDashboardPids, supported)
                        if (nextPid == null) {
                            delay(250L)
                            continue
                        }

                        val outcome = session.readPid(nextPid)
                        val afterMs = System.currentTimeMillis()

                        if (outcome.value != null) {
                            consecutiveSleepErrors = 0
                            valueMap[nextPid] = outcome.value

                            // Compute derived Boost (bar) when MAP is present
                            val mapVal = valueMap[ObdPidId.MAP_PRESSURE]
                            if (mapVal != null) {
                                val baro = valueMap[ObdPidId.BARO_PRESSURE] ?: 101.3
                                valueMap[ObdPidId.BOOST_PRESSURE] = (mapVal - baro) / 100.0
                            }

                            val newSnap = _snapshot.value.copy(
                                values = valueMap.toMap(),
                                timestampMs = afterMs
                            )
                            val updatedTrip = tripEngine.update(newSnap, latestSettings.vehicleProfile, afterMs)
                            _tripState.value = updatedTrip

                            // Inject derived trip fuel values into snapshot so any slot can display them
                            val enrichedValues = valueMap.toMutableMap()
                            updatedTrip.instantKmPerL?.let { enrichedValues[ObdPidId.INSTANT_FUEL] = it }
                            updatedTrip.averageKmPerL?.let { enrichedValues[ObdPidId.AVG_FUEL] = it }
                            val finalSnap = newSnap.copy(values = enrichedValues)
                            _snapshot.value = finalSnap

                            evaluateAlerts(finalSnap)
                            maybePersistTripSnapshot(afterMs)

                            pollsInWindow++
                            val elapsedWin = afterMs - pollWindowStartMs
                            if (elapsedWin >= 2_000L) {
                                currentHz = pollsInWindow * 1000.0 / elapsedWin
                                pollsInWindow = 0
                                pollWindowStartMs = afterMs
                                _connectionState.value = ConnectionState.Streaming(
                                    deviceName = deviceName,
                                    isSimulator = transport.isSimulator,
                                    protocolLabel = session.deviceInfo.protocolName,
                                    fastCanMode = session.deviceInfo.fastCanSuffixEnabled,
                                    pollHz = currentHz
                                )
                            }
                        } else if (Elm327Parser.isIgnitionSleepingError(outcome.error)) {
                            consecutiveSleepErrors++
                            if (ConnectionPolicy.shouldEnterWaitingIgnition(consecutiveSleepErrors)) {
                                tripEngine.pauseSampling()
                                persistTripSnapshotNow()
                                val wokeUp = runWaitingIgnitionLoop(session, deviceName)
                                if (!wokeUp) {
                                    transport.disconnect()
                                    disconnect()
                                    return@launch
                                }
                                consecutiveSleepErrors = 0
                                supported = session.discoverVehicleCapabilities()
                                _deviceInfo.value = session.deviceInfo
                                _supportedPids.value = supported
                                _connectionState.value = ConnectionState.Streaming(
                                    deviceName = deviceName,
                                    isSimulator = transport.isSimulator,
                                    protocolLabel = session.deviceInfo.protocolName,
                                    fastCanMode = session.deviceInfo.fastCanSuffixEnabled,
                                    pollHz = 0.0
                                )
                            }
                        }

                        delay(if (transport.isSimulator) 35L else 15L)
                    }
                } catch (c: CancellationException) {
                    runCatching { transport.disconnect() }
                    throw c
                } catch (e: ObdTransportException) {
                    runCatching { transport.disconnect() }
                    tripEngine.pauseSampling()
                    persistTripSnapshotNow()

                    if (!isBluetoothReal) {
                        _connectionState.value = ConnectionState.Error(e.message ?: "Erro no simulador.")
                        return@launch
                    }

                    val now = System.currentTimeMillis()
                    if (outOfRangeSinceMs == null) outOfRangeSinceMs = now
                    val elapsedOutOfRange = now - outOfRangeSinceMs

                    if (ConnectionPolicy.shouldStopServiceForOutOfRange(elapsedOutOfRange, !isAppInForeground)) {
                        disconnect()
                        return@launch
                    }

                    reconnectAttempt++
                    val retryMs = ConnectionPolicy.reconnectDelayMs(reconnectAttempt)
                    _connectionState.value = ConnectionState.Reconnecting(
                        deviceName = deviceName,
                        attempt = reconnectAttempt,
                        nextRetrySec = (retryMs / 1000L).toInt()
                    )
                    delay(retryMs)
                } catch (e: Exception) {
                    runCatching { transport.disconnect() }
                    _connectionState.value = ConnectionState.Error(e.message ?: "Erro inesperado na sessão OBD.")
                    return@launch
                }
            }
        }
    }

    /**
     * Probes ignition gently (5s for first 2 min -> 15s thereafter) while BT remains connected.
     * Returns true if ECU woke up, false if background 15-min battery protection triggered.
     */
    private suspend fun runWaitingIgnitionLoop(session: Elm327Session, deviceName: String): Boolean {
        val waitingStartedMs = System.currentTimeMillis()
        while (true) {
            val elapsed = System.currentTimeMillis() - waitingStartedMs
            if (ConnectionPolicy.shouldStopServiceForIgnitionOff(elapsed, !isAppInForeground)) {
                return false
            }

            val probeDelayMs = ConnectionPolicy.ignitionProbeDelayMs(elapsed)
            val voltage = runCatching { session.readBatteryAtrvOnly() }.getOrNull()
            if (voltage != null) {
                val idleSnap = ObdSnapshot(
                    values = mapOf(ObdPidId.BATTERY_VOLTAGE to voltage, ObdPidId.RPM to 0.0),
                    timestampMs = System.currentTimeMillis()
                )
                _snapshot.value = idleSnap
                evaluateAlerts(idleSnap)
            }

            _connectionState.value = ConnectionState.WaitingIgnition(
                deviceName = deviceName,
                voltageVolts = voltage,
                probeIntervalSec = (probeDelayMs / 1000L).toInt()
            )

            delay(probeDelayMs)

            if (session.probeIgnition()) {
                return true
            }
        }
    }

    private fun evaluateAlerts(snapshot: ObdSnapshot) {
        val result = alertEngine.evaluate(snapshot, latestSettings.vehicleProfile, System.currentTimeMillis())
        _activeAlerts.value = result.activeAlerts
        result.newlyTriggered.forEach { newAlert ->
            alertOverlayController.notifyAlert(
                alert = newAlert,
                showOverlayOrHeadsUp = !isAppInForeground,
                playCriticalAudio = latestSettings.criticalAlertAudioEnabled,
                onSilence = { type -> silenceAlert(type) }
            )
        }
    }

    private fun maybePersistTripSnapshot(nowMs: Long) {
        if (nowMs - lastTripPersistMs >= 30_000L) {
            lastTripPersistMs = nowMs
            persistTripSnapshotNow()
        }
    }

    private fun persistTripSnapshotNow() {
        val snap = tripEngine.exportSnapshot()
        scope.launch {
            runCatching { settingsRepository.saveTripSnapshot(snap) }
        }
    }

    private fun stopConnectionLoop() {
        connectionJob?.cancel()
        connectionJob = null
        val oldTransport = activeTransport
        activeTransport = null
        scope.launch {
            runCatching { oldTransport?.disconnect() }
        }
    }

    private fun startForegroundServiceSafely() {
        if (!PermissionHelper.hasBluetoothConnect(context)) return
        runCatching {
            val intent = Intent(context, ObdForegroundService::class.java).apply {
                action = ObdForegroundService.ACTION_START
            }
            context.startForegroundService(intent)
        }
    }

    private fun stopForegroundServiceIfRunning() {
        runCatching {
            val intent = Intent(context, ObdForegroundService::class.java).apply {
                action = ObdForegroundService.ACTION_STOP
            }
            context.stopService(intent)
        }
    }
}
