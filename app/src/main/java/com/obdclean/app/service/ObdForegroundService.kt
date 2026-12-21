package com.obdclean.app.service

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.obdclean.app.MainActivity
import com.obdclean.app.ObdCleanApplication
import com.obdclean.app.R
import com.obdclean.app.obd.model.ConnectionState
import com.obdclean.app.obd.model.ObdSnapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Foreground service (connectedDevice) keeping real ELM327 Bluetooth telemetry and alerts alive
 * while the driver uses Waze, Google Maps, or car-launcher-minimal.
 */
class ObdForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var statusObserverJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || intent?.action == ACTION_DISCONNECT) {
            if (intent.action == ACTION_DISCONNECT) {
                (application as? ObdCleanApplication)?.coordinator?.disconnect()
            }
            stopSelf()
            return START_NOT_STICKY
        }

        // Guard against Android 14+ SecurityException if BLUETOOTH_CONNECT was revoked
        if (!PermissionHelper.hasBluetoothConnect(this)) {
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotif = buildNotification("Conectando ao adaptador OBD-II...", "Monitoramento ativo em segundo plano")
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    initialNotif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE
                )
            } else {
                startForeground(NOTIFICATION_ID, initialNotif)
            }
            true
        }.getOrDefault(false)

        if (!started) {
            stopSelf()
            return START_NOT_STICKY
        }

        observeRuntimeStatus()
        return START_NOT_STICKY
    }

    private fun observeRuntimeStatus() {
        statusObserverJob?.cancel()
        val coordinator = (application as? ObdCleanApplication)?.coordinator ?: return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        statusObserverJob = serviceScope.launch {
            var lastNotificationUpdateMs = 0L
            combine(coordinator.connectionState, coordinator.snapshot) { state, snap ->
                state to snap
            }.collect { (state, snap) ->
                if (state is ConnectionState.Disconnected || state is ConnectionState.Error) {
                    stopSelf()
                    return@collect
                }
                val now = System.currentTimeMillis()
                if (now - lastNotificationUpdateMs < 2_500L && state is ConnectionState.Streaming) {
                    return@collect
                }
                lastNotificationUpdateMs = now
                val (title, body) = formatNotificationText(state, snap)
                nm.notify(NOTIFICATION_ID, buildNotification(title, body))
            }
        }
    }

    private fun formatNotificationText(state: ConnectionState, snap: ObdSnapshot): Pair<String, String> {
        return when (state) {
            is ConnectionState.Streaming -> {
                val coolant = snap.coolantTempC?.let { "Água ${it.toInt()} °C" }
                val volt = snap.batteryVoltage?.let { String.format(Locale.US, "%.1f V", it).replace('.', ',') }
                val rpm = snap.rpm?.let { "${it.toInt()} rpm" }
                val summary = listOfNotNull(coolant, volt, rpm).joinToString(" • ")
                    .ifBlank { "Lendo sensores em tempo real" }
                "OBD Clean • ${state.deviceName}" to summary
            }
            is ConnectionState.WaitingIgnition -> {
                val v = state.voltageVolts?.let { " • ${String.format(Locale.US, "%.1f V", it).replace('.', ',')}" } ?: ""
                "Aguardando ignição (${state.deviceName})" to "ECU em repouso$v • sonda a cada ${state.probeIntervalSec}s"
            }
            is ConnectionState.Reconnecting -> {
                "Reconectando (${state.deviceName})" to "Tentativa #${state.attempt} em ${state.nextRetrySec}s"
            }
            is ConnectionState.Connecting, is ConnectionState.InitializingElm, is ConnectionState.DiscoveringPids -> {
                "OBD Clean" to "Inicializando adaptador ELM327..."
            }
            else -> "OBD Clean" to "Monitoramento OBD-II"
        }
    }

    private fun buildNotification(title: String, body: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val openPi = PendingIntent.getActivity(
            this,
            10,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val disconnectIntent = Intent(this, ObdForegroundService::class.java).apply {
            action = ACTION_DISCONNECT
        }
        val disconnectPi = PendingIntent.getService(
            this,
            11,
            disconnectIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, AlertOverlayController.CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_notification_obd)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPi)
            .addAction(0, "Desconectar", disconnectPi)
            .build()
    }

    override fun onDestroy() {
        statusObserverJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.obdclean.app.action.START"
        const val ACTION_STOP = "com.obdclean.app.action.STOP"
        const val ACTION_DISCONNECT = "com.obdclean.app.action.DISCONNECT"
        private const val NOTIFICATION_ID = 4001
    }
}
