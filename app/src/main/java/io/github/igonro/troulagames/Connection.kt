package io.github.igonro.troulagames

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.json.JSONException
import org.json.JSONObject

private const val MAX_MESSAGE_BYTES = 4 * 1024 * 1024
private const val PING_SECONDS = 3L
private const val TIMEOUT_MS = 12_000

/**
 * Intercambia mensajes JSON con otro móvil. Cada uno va precedido de su longitud, y uno vacío solo indica que la
 * conexión sigue viva. [onMessage] y [onClosed] se llaman desde otro hilo.
 */
class Connection(
    private val socket: Socket,
    private val onMessage: (Connection, JSONObject) -> Unit,
    private val onClosed: (Connection) -> Unit,
) {
    private val writer = Executors.newSingleThreadScheduledExecutor()
    private val output by lazy { DataOutputStream(socket.getOutputStream().buffered()) }
    private val closed = AtomicBoolean()

    fun start() {
        thread(name = "room-reader") { read() }
        writer.scheduleWithFixedDelay({ write(ByteArray(0)) }, PING_SECONDS, PING_SECONDS, TimeUnit.SECONDS)
    }

    fun send(message: JSONObject) = send(message.toString())

    fun send(message: String) {
        try {
            writer.execute { write(message.toByteArray()) }
        } catch (_: RejectedExecutionException) {
            // Ya se ha cerrado.
        }
    }

    /** Envía lo que quede pendiente y cierra. */
    fun finish() {
        try {
            writer.execute { close() }
        } catch (_: RejectedExecutionException) {
            // Ya se ha cerrado.
        }
    }

    fun close() {
        if (!closed.compareAndSet(false, true)) return
        writer.shutdownNow()
        try {
            socket.close()
        } catch (_: IOException) {
            // No queda nada por hacer.
        }
        onClosed(this)
    }

    private fun write(bytes: ByteArray) {
        try {
            output.writeInt(bytes.size)
            output.write(bytes)
            output.flush()
        } catch (_: IOException) {
            close()
        }
    }

    private fun read() {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = TIMEOUT_MS
            val input = DataInputStream(socket.getInputStream().buffered())
            while (true) {
                val size = input.readInt()
                if (size !in 0..MAX_MESSAGE_BYTES) break
                if (size == 0) continue
                val bytes = ByteArray(size)
                input.readFully(bytes)
                onMessage(this, JSONObject(String(bytes)))
            }
        } catch (_: IOException) {
            // El otro móvil se ha ido o ha perdido la conexión.
        } catch (_: JSONException) {
            // No es la aplicación quien está al otro lado.
        }
        close()
    }
}
