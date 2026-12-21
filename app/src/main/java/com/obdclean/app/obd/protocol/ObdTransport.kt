package com.obdclean.app.obd.protocol

import java.io.IOException

class ObdTransportException(message: String, cause: Throwable? = null) : IOException(message, cause)

interface ObdTransport {
    val transportName: String
    val isSimulator: Boolean
    val isConnected: Boolean

    suspend fun connect()
    suspend fun disconnect()

    /**
     * Sends a single AT or OBD-II command (without trailing CR) and returns the raw text
     * received up to the '>' prompt. Throws [ObdTransportException] on socket/IO failure or hard timeout.
     */
    suspend fun sendCommand(command: String, timeoutMs: Long = 2_000L): String
}
