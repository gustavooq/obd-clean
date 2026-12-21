package com.obdclean.app.obd.protocol

/**
 * Pure timing and backoff rules governing real-world vehicle power/connection scenarios:
 * - 3 consecutive ECU sleep/timeout errors -> WaitingIgnition (without dropping BT socket)
 * - WaitingIgnition probes every 5s for first 2 min, then 15s
 * - In background: auto-stop after 15 min in WaitingIgnition (protects car battery)
 * - Reconnect backoff: 2s -> 4s -> 8s -> 15s
 * - In background: auto-stop after 3 min out of Bluetooth range (protects phone battery)
 */
object ConnectionPolicy {
    const val CONSECUTIVE_SLEEP_ERRORS_THRESHOLD = 3

    const val IGNITION_FAST_PROBE_WINDOW_MS = 2 * 60 * 1_000L // 2 min
    const val IGNITION_FAST_PROBE_MS = 5_000L                 // 5 s
    const val IGNITION_SLOW_PROBE_MS = 15_000L                // 15 s
    const val BACKGROUND_IGNITION_OFF_LIMIT_MS = 15 * 60 * 1_000L // 15 min

    const val BACKGROUND_OUT_OF_RANGE_LIMIT_MS = 3 * 60 * 1_000L  // 3 min

    private val RECONNECT_BACKOFF_MS = longArrayOf(2_000L, 4_000L, 8_000L, 15_000L)

    fun shouldEnterWaitingIgnition(consecutiveSleepErrors: Int): Boolean {
        return consecutiveSleepErrors >= CONSECUTIVE_SLEEP_ERRORS_THRESHOLD
    }

    fun ignitionProbeDelayMs(elapsedWaitingMs: Long): Long {
        return if (elapsedWaitingMs < IGNITION_FAST_PROBE_WINDOW_MS) {
            IGNITION_FAST_PROBE_MS
        } else {
            IGNITION_SLOW_PROBE_MS
        }
    }

    fun shouldStopServiceForIgnitionOff(elapsedWaitingMs: Long, isInBackground: Boolean): Boolean {
        return isInBackground && elapsedWaitingMs >= BACKGROUND_IGNITION_OFF_LIMIT_MS
    }

    fun reconnectDelayMs(attemptNumber: Int): Long {
        val idx = (attemptNumber - 1).coerceIn(0, RECONNECT_BACKOFF_MS.lastIndex)
        return RECONNECT_BACKOFF_MS[idx]
    }

    fun shouldStopServiceForOutOfRange(elapsedReconnectingMs: Long, isInBackground: Boolean): Boolean {
        return isInBackground && elapsedReconnectingMs >= BACKGROUND_OUT_OF_RANGE_LIMIT_MS
    }
}
