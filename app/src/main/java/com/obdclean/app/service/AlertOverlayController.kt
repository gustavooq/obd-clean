package com.obdclean.app.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.obdclean.app.MainActivity
import com.obdclean.app.R
import com.obdclean.app.domain.model.ActiveAlert
import com.obdclean.app.domain.model.AlertSeverity
import com.obdclean.app.domain.model.AlertType
import kotlin.math.roundToInt

/**
 * Displays OEM Clean floating alert banners via WindowManager (SYSTEM_ALERT_WINDOW) over Waze/Maps,
 * with automatic fallback to high-priority heads-up notification when overlay permission is missing
 * or blocked on Chinese/Android Go head units.
 * Also handles short critical chime with transient audio ducking over music/FM radio.
 */
class AlertOverlayController(private val context: Context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private var currentOverlayView: View? = null
    private var autoDismissRunnable: Runnable? = null

    init {
        ensureNotificationChannels()
    }

    fun ensureNotificationChannels() {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val serviceChannel = NotificationChannel(
            CHANNEL_SERVICE,
            context.getString(R.string.channel_service_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_service_desc)
            setShowBadge(false)
        }

        val alertsChannel = NotificationChannel(
            CHANNEL_ALERTS,
            context.getString(R.string.channel_alerts_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = context.getString(R.string.channel_alerts_desc)
            enableVibration(true)
        }

        nm.createNotificationChannel(serviceChannel)
        nm.createNotificationChannel(alertsChannel)
    }

    fun notifyAlert(
        alert: ActiveAlert,
        showOverlayOrHeadsUp: Boolean,
        playCriticalAudio: Boolean,
        onSilence: (AlertType) -> Unit
    ) {
        if (playCriticalAudio && alert.severity == AlertSeverity.CRITICAL) {
            playCriticalChimeWithDucking()
        }
        if (!showOverlayOrHeadsUp) return

        if (PermissionHelper.canDrawOverlays(context)) {
            mainHandler.post {
                val shown = showFloatingBannerLocked(alert, onSilence)
                if (!shown) {
                    showHeadsUpNotification(alert)
                }
            }
        } else {
            showHeadsUpNotification(alert)
        }
    }

    fun showTestBanner(playAudio: Boolean) {
        val sample = ActiveAlert(
            type = AlertType.COOLANT_CRITICAL,
            severity = AlertSeverity.CRITICAL,
            title = "TESTE: SUPERAQUECIMENTO",
            message = "Banner flutuante OEM Clean ativo sobre Waze, Maps ou car-launcher-minimal.",
            metricBadge = "114 °C",
            triggeredAtMs = System.currentTimeMillis()
        )
        notifyAlert(
            alert = sample,
            showOverlayOrHeadsUp = true,
            playCriticalAudio = playAudio,
            onSilence = { dismissOverlay() }
        )
    }

    fun dismissOverlay() {
        mainHandler.post { dismissOverlayLocked() }
    }

    private fun showFloatingBannerLocked(
        alert: ActiveAlert,
        onSilence: (AlertType) -> Unit
    ): Boolean {
        dismissOverlayLocked()

        val isCritical = alert.severity == AlertSeverity.CRITICAL
        val accentHex = if (isCritical) Color.parseColor("#EF4444") else Color.parseColor("#F59E0B")
        val bgHex = Color.parseColor("#F2171A21")
        val textPrimary = Color.parseColor("#F4F6F9")
        val textSecondary = Color.parseColor("#B5BECC")

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(14))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(20).toFloat()
                setColor(bgHex)
                setStroke(dp(2), accentHex)
            }
            elevation = dp(10).toFloat()
        }

        // Top row: Title + metric pill
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val titleView = TextView(context).apply {
            text = alert.title
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTypeface(Typeface.DEFAULT_BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val badgeView = TextView(context).apply {
            text = alert.metricBadge
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(999).toFloat()
                setColor(accentHex)
            }
        }

        topRow.addView(titleView)
        topRow.addView(badgeView)

        val messageView = TextView(context).apply {
            text = alert.message
            setTextColor(textSecondary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setPadding(0, dp(6), 0, dp(12))
        }

        // Action row: large touch-friendly buttons for driving
        val buttonRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
        }

        val silenceBtn = TextView(context).apply {
            text = "Silenciar"
            setTextColor(textPrimary)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#2A2F3A"))
            }
            setOnClickListener {
                onSilence(alert.type)
                dismissOverlayLocked()
            }
        }

        val spacer = View(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(10), 1)
        }

        val openBtn = TextView(context).apply {
            text = "Abrir OBD Clean"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setTypeface(Typeface.DEFAULT_BOLD)
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(12).toFloat()
                setColor(accentHex)
            }
            setOnClickListener {
                dismissOverlayLocked()
                openMainApp()
            }
        }

        buttonRow.addView(silenceBtn)
        buttonRow.addView(spacer)
        buttonRow.addView(openBtn)

        root.addView(topRow)
        root.addView(messageView)
        root.addView(buttonRow)

        val container = LinearLayout(context).apply {
            setPadding(dp(14), dp(14), dp(14), dp(4))
            addView(
                root,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        val displayWidth = context.resources.displayMetrics.widthPixels
        val targetWidth = minOf(displayWidth, dp(520))

        val params = WindowManager.LayoutParams(
            targetWidth,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            y = dp(12)
        }

        return runCatching {
            windowManager.addView(container, params)
            currentOverlayView = container
            val dismissMs = if (isCritical) 12_000L else 8_000L
            val runnable = Runnable { dismissOverlayLocked() }
            autoDismissRunnable = runnable
            mainHandler.postDelayed(runnable, dismissMs)
            true
        }.getOrDefault(false)
    }

    private fun dismissOverlayLocked() {
        autoDismissRunnable?.let { mainHandler.removeCallbacks(it) }
        autoDismissRunnable = null
        currentOverlayView?.let { view ->
            runCatching { windowManager.removeView(view) }
        }
        currentOverlayView = null
    }

    private fun showHeadsUpNotification(alert: ActiveAlert) {
        if (!PermissionHelper.hasPostNotifications(context)) return
        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            alert.type.ordinal + 200,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notif = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_notification_obd)
            .setContentTitle("${alert.title} • ${alert.metricBadge}")
            .setContentText(alert.message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ALERT_BASE + alert.type.ordinal, notif)
        }
    }

    private fun playCriticalChimeWithDucking() {
        runCatching {
            val attrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()

            val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs)
                .setWillPauseWhenDucked(false)
                .build()

            audioManager.requestAudioFocus(focusRequest)

            val toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 90)
            toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 350)
            mainHandler.postDelayed({
                runCatching { toneGen.startTone(ToneGenerator.TONE_PROP_BEEP2, 350) }
            }, 420L)
            mainHandler.postDelayed({
                runCatching { toneGen.release() }
                runCatching { audioManager.abandonAudioFocusRequest(focusRequest) }
            }, 950L)
        }
    }

    private fun openMainApp() {
        runCatching {
            val intent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            context.startActivity(intent)
        }
    }

    private fun dp(value: Int): Int {
        return (value * context.resources.displayMetrics.density).roundToInt()
    }

    companion object {
        const val CHANNEL_SERVICE = "obd_service_channel"
        const val CHANNEL_ALERTS = "obd_alerts_channel"
        private const val NOTIFICATION_ALERT_BASE = 4100
    }
}
