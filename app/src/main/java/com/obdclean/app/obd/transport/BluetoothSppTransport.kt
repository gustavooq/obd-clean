package com.obdclean.app.obd.transport

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import com.obdclean.app.obd.model.BluetoothDeviceItem
import com.obdclean.app.obd.protocol.ObdTransport
import com.obdclean.app.obd.protocol.ObdTransportException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

class BluetoothSppTransport(
    private val context: Context,
    private val deviceAddress: String,
    private val deviceDisplayName: String
) : ObdTransport {

    private var socket: BluetoothSocket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null

    override val transportName: String = "Bluetooth SPP ($deviceDisplayName)"
    override val isSimulator: Boolean = false
    override val isConnected: Boolean
        get() = socket?.isConnected == true

    @SuppressLint("MissingPermission")
    override suspend fun connect() = withContext(Dispatchers.IO) {
        disconnectInternal()
        val adapter = getBluetoothAdapter(context)
            ?: throw ObdTransportException("Bluetooth indisponível neste dispositivo.")
        if (!adapter.isEnabled) {
            throw ObdTransportException("Bluetooth está desligado.")
        }

        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(deviceAddress)
        } catch (e: IllegalArgumentException) {
            throw ObdTransportException("Endereço Bluetooth inválido: $deviceAddress", e)
        }

        runCatching { adapter.cancelDiscovery() }

        // Try secure SPP first; fallback to insecure RFCOMM (essential for many Android head units / clones)
        val connectedSocket = try {
            device.createRfcommSocketToServiceRecord(SPP_UUID).apply { connect() }
        } catch (secureError: IOException) {
            try {
                device.createInsecureRfcommSocketToServiceRecord(SPP_UUID).apply { connect() }
            } catch (insecureError: IOException) {
                throw ObdTransportException(
                    "Não foi possível conectar ao adaptador $deviceDisplayName (${insecureError.message})",
                    insecureError
                )
            }
        }

        socket = connectedSocket
        input = connectedSocket.inputStream
        output = connectedSocket.outputStream

        // Drain any stale bytes already sitting in the buffer
        drainInputBuffer()
    }

    override suspend fun disconnect() = withContext(Dispatchers.IO) {
        disconnectInternal()
    }

    override suspend fun sendCommand(command: String, timeoutMs: Long): String = withContext(Dispatchers.IO) {
        val out = output ?: throw ObdTransportException("Socket Bluetooth desconectado.")
        val inp = input ?: throw ObdTransportException("Stream de entrada indisponível.")

        try {
            drainInputBuffer()
            val payload = (command.trim() + "\r").toByteArray(Charsets.US_ASCII)
            out.write(payload)
            out.flush()

            val sb = StringBuilder(64)
            val deadline = System.currentTimeMillis() + timeoutMs
            val chunk = ByteArray(128)

            while (System.currentTimeMillis() < deadline) {
                val available = inp.available()
                if (available > 0) {
                    val count = inp.read(chunk, 0, minOf(available, chunk.size))
                    if (count < 0) {
                        throw ObdTransportException("Conexão Bluetooth encerrada pelo adaptador.")
                    }
                    for (i in 0 until count) {
                        val c = (chunk[i].toInt() and 0xFF).toChar()
                        if (c == '>') {
                            return@withContext sb.toString()
                        }
                        if (c != '\u0000') {
                            sb.append(c)
                        }
                    }
                } else {
                    if (socket?.isConnected != true) {
                        throw ObdTransportException("Socket Bluetooth caiu durante a leitura.")
                    }
                    delay(12L)
                }
            }

            if (sb.isNotEmpty()) {
                return@withContext sb.toString()
            }
            throw ObdTransportException("Timeout aguardando resposta de '$command'.")
        } catch (e: ObdTransportException) {
            throw e
        } catch (e: IOException) {
            disconnectInternal()
            throw ObdTransportException("Erro de I/O Bluetooth: ${e.message}", e)
        }
    }

    private fun drainInputBuffer() {
        val inp = input ?: return
        runCatching {
            val sink = ByteArray(128)
            while (inp.available() > 0) {
                val n = inp.read(sink)
                if (n <= 0) break
            }
        }
    }

    private fun disconnectInternal() {
        runCatching { input?.close() }
        runCatching { output?.close() }
        runCatching { socket?.close() }
        input = null
        output = null
        socket = null
    }

    companion object {
        val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        private val OBD_KEYWORDS = listOf(
            "OBD", "ELM", "V-LINK", "VLINK", "VGATE", "KONNWEI", "VEEPEAK",
            "CARISTA", "OBDLINK", "SCAN", "ECU", "KW90", "IOS-VLINK", "BAFX"
        )

        fun getBluetoothAdapter(context: Context): BluetoothAdapter? {
            val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            return manager?.adapter
        }

        @SuppressLint("MissingPermission")
        fun getPairedDevices(context: Context): List<BluetoothDeviceItem> {
            val adapter = getBluetoothAdapter(context) ?: return emptyList()
            val bonded = runCatching { adapter.bondedDevices }.getOrNull().orEmpty()
            return bonded.map { device ->
                val safeName = runCatching { device.name }.getOrNull()?.takeIf { it.isNotBlank() }
                    ?: "Dispositivo Bluetooth"
                val upper = safeName.uppercase()
                val likelyObd = OBD_KEYWORDS.any { upper.contains(it) }
                BluetoothDeviceItem(
                    name = safeName,
                    address = device.address,
                    isLikelyObd = likelyObd
                )
            }.sortedWith(
                compareByDescending<BluetoothDeviceItem> { it.isLikelyObd }
                    .thenBy { it.name.lowercase() }
            )
        }
    }
}
