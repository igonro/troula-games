package io.github.igonro.troulagames

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread
import org.json.JSONException
import org.json.JSONObject

private const val PING_SECONDS = 3L
const val TIMEOUT_MS = 12_000

/** Unión con otro móvil de la sala, sea por la red local o por internet. */
interface Link {
    /** Dirección del otro en la red local, o nada si está al otro lado de internet. */
    val address: String? get() = null
    fun send(message: String)

    /** Envía lo que quede pendiente y cierra. */
    fun finish()
    fun close()
}

fun Link.send(message: JSONObject) = send(message.toString())

/** Intercambia mensajes JSON con otro móvil de la red local. [onMessage] y [onClosed] se llaman desde otro hilo. */
class Connection(
    private val socket: Socket,
    /** Lo que llega por [socket], por si ya se ha leído algo de ahí. */
    private val input: InputStream = socket.getInputStream().buffered(),
    private val framing: Framing = AppFraming,
    private val onMessage: (Connection, JSONObject) -> Unit,
    private val onClosed: (Connection) -> Unit,
) : Link {
    override val address: String? get() = socket.inetAddress?.hostAddress
    private val writer = Executors.newSingleThreadScheduledExecutor()
    private val output by lazy { DataOutputStream(socket.getOutputStream().buffered()) }
    private val closed = AtomicBoolean()

    fun start() {
        thread(name = "room-reader") { read() }
        writer.scheduleWithFixedDelay({ write(ByteArray(0)) }, PING_SECONDS, PING_SECONDS, TimeUnit.SECONDS)
    }

    override fun send(message: String) {
        try {
            writer.execute { write(message.toByteArray()) }
        } catch (_: RejectedExecutionException) {
            // Ya se ha cerrado.
        }
    }

    override fun finish() {
        try {
            writer.execute { close() }
        } catch (_: RejectedExecutionException) {
            // Ya se ha cerrado.
        }
    }

    override fun close() {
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
            framing.write(output, bytes)
            output.flush()
        } catch (_: IOException) {
            close()
        }
    }

    private fun read() {
        try {
            socket.tcpNoDelay = true
            socket.soTimeout = TIMEOUT_MS
            val messages = DataInputStream(input)
            while (true) {
                val message = framing.read(messages)
                if (message.isNotEmpty()) onMessage(this, JSONObject(String(message)))
            }
        } catch (_: IOException) {
            // El otro móvil se ha ido o ha perdido la conexión.
        } catch (_: JSONException) {
            // No es la aplicación quien está al otro lado.
        }
        close()
    }
}
