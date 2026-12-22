package io.github.igonro.troulagames

import android.util.Base64
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest

private const val MAX_MESSAGE_BYTES = 4 * 1024 * 1024
private const val MAX_REQUEST_BYTES = 8 * 1024

/** Constante del protocolo WebSocket (RFC 6455). */
private const val WEB_SOCKET_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

/** Cómo se separan los mensajes en una conexión. Uno vacío solo indica que sigue viva. */
interface Framing {
    fun read(input: DataInputStream): ByteArray
    fun write(output: DataOutputStream, message: ByteArray)
}

/** Entre móviles con la aplicación: cada mensaje va precedido de su longitud. */
object AppFraming : Framing {
    override fun read(input: DataInputStream) = input.readMessage(input.readInt().toLong())

    override fun write(output: DataOutputStream, message: ByteArray) {
        output.writeInt(message.size)
        output.write(message)
    }
}

/** Con un navegador: WebSocket. */
object WebFraming : Framing {
    private const val CONTINUATION = 0
    private const val TEXT = 1
    private const val CLOSE = 8

    override fun read(input: DataInputStream): ByteArray {
        var message = ByteArray(0)
        while (true) {
            val start = input.readUnsignedByte()
            val sizeByte = input.readUnsignedByte()
            // Los navegadores siempre ocultan lo que envían con una máscara.
            if (sizeByte and 0x80 == 0) throw IOException("Mensaje sin máscara")
            val size = when (val short = sizeByte and 0x7F) {
                126 -> input.readUnsignedShort().toLong()
                127 -> input.readLong()
                else -> short.toLong()
            }
            val mask = ByteArray(4).also(input::readFully)
            val part = input.readMessage(size)
            for (i in part.indices) part[i] = (part[i].toInt() xor mask[i % 4].toInt()).toByte()
            when (start and 0x0F) {
                TEXT, CONTINUATION -> {
                    if (message.size + part.size > MAX_MESSAGE_BYTES) throw IOException("Mensaje demasiado largo")
                    message += part
                    if (start and 0x80 != 0) return message
                }
                CLOSE -> throw IOException("El navegador ha cerrado")
            }
        }
    }

    override fun write(output: DataOutputStream, message: ByteArray) {
        output.writeByte(0x80 or TEXT)
        when {
            message.size < 126 -> output.writeByte(message.size)
            message.size < 65_536 -> {
                output.writeByte(126)
                output.writeShort(message.size)
            }
            else -> {
                output.writeByte(127)
                output.writeLong(message.size.toLong())
            }
        }
        output.write(message)
    }
}

private fun DataInputStream.readMessage(size: Long): ByteArray {
    if (size !in 0..MAX_MESSAGE_BYTES) throw IOException("Tamaño no válido: $size")
    return ByteArray(size.toInt()).also(::readFully)
}

/** Archivo de la versión para el navegador. */
class WebFile(val type: String, val bytes: ByteArray)

/**
 * Atiende una petición de un navegador: le envía un archivo o, si es para jugar, abre un WebSocket. Devuelve si la
 * conexión sigue abierta para intercambiar mensajes con [WebFraming].
 */
fun answerBrowser(input: InputStream, output: OutputStream, file: (path: String) -> WebFile?): Boolean {
    val lines = readRequest(input).split("\r\n")
    val headers = lines.drop(1).associate { it.substringBefore(':').lowercase() to it.substringAfter(':').trim() }
    val key = headers["sec-websocket-key"]
    if (key != null) {
        // Solo vale la página que sirve este móvil, no otra que tenga abierta el navegador.
        val allowed = headers["origin"]?.substringAfter("://") == headers["host"]
        output.respond(
            if (allowed) "101 Switching Protocols" else "403 Forbidden",
            if (allowed) "Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: ${acceptKey(key)}" else "Content-Length: 0",
        )
        return allowed
    }
    val found = file(lines.first().split(' ').getOrElse(1) { "" }.substringBefore('?'))
    output.respond(
        if (found == null) "404 Not Found" else "200 OK",
        "Content-Type: ${found?.type ?: "text/plain"}\r\nContent-Length: ${found?.bytes?.size ?: 0}\r\nCache-Control: no-store\r\nConnection: close",
        found?.bytes,
    )
    return false
}

private fun readRequest(input: InputStream): String {
    val request = StringBuilder()
    while (!request.endsWith("\r\n\r\n")) {
        val next = input.read()
        if (next < 0 || request.length == MAX_REQUEST_BYTES) throw IOException("Petición incompleta")
        request.append(next.toChar())
    }
    return request.toString()
}

private fun OutputStream.respond(status: String, headers: String, body: ByteArray? = null) {
    write("HTTP/1.1 $status\r\n$headers\r\n\r\n".toByteArray())
    if (body != null) write(body)
    flush()
}

fun acceptKey(key: String): String =
    Base64.encodeToString(MessageDigest.getInstance("SHA-1").digest((key + WEB_SOCKET_GUID).toByteArray()), Base64.NO_WRAP)
