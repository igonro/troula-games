package io.github.igonro.troulagames

import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.decoder.Decoder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35], qualifiers = "es")
class WebTest {
    private val page = webFile(RuntimeEnvironment.getApplication(), "/")!!.bytes.decodeToString()

    @Test
    fun qrCodesCanBeRead() = listOf("http://10.0.0.1:47613", "http://192.168.1.34:47613", "http://192.168.100.200:47613", "ñ", Invitation(newRoomCode()).link(), "x".repeat(106)).forEach {
        val code = qrCode(it)!!
        val matrix = BitMatrix(code.size)
        code.forEachIndexed { y, row -> row.forEachIndexed { x, dark -> if (dark) matrix.set(x, y) } }
        assertEquals(it, Decoder().decode(matrix).text)
    }

    @Test
    fun longerTextsHaveNoQrCode() = assertNull(qrCode("x".repeat(107)))

    @Test
    fun thePageSentOnlineIsASingleFile() {
        val sent = onlinePage(RuntimeEnvironment.getApplication())
        assertFalse("url(/" in sent)
        // Aquí mete la página de fuera lo que tenía guardado.
        assertTrue("<head>" in sent)
    }

    @Test
    fun thePageHasAllItsTexts() {
        val used = Regex("\\bt\\.(\\w+)").findAll(page).map { it.groupValues[1] }.toSet()
        assertEquals(used, WebStrings.keys + WebPlurals.keys + WebRoleTexts.keys)
        assertFalse("/*DATA*/null" in page)
    }

    @Test
    fun thePageCanPlayEveryRoomGame() = (Game.entries.filter { it.playsInRoom } + RoomMinis.keys - Tables.keys - setOf(Game.FLASH) - SoloGames.toSet()).forEach {
        assertTrue(it.name, Regex("^ {2}${it.name}\\(view\\)", RegexOption.MULTILINE).containsMatchIn(page))
    }

    private fun answer(request: String): Pair<Boolean, String> {
        val output = ByteArrayOutputStream()
        val open = answerBrowser(request.replace("\n", "\r\n").byteInputStream(), output) { path -> WebFile("text/plain", "hola".toByteArray()).takeIf { path == "/" } }
        return open to output.toString()
    }

    @Test
    fun servesFilesAndNothingElse() {
        val (open, found) = answer("GET /?a=1 HTTP/1.1\nHost: 10.0.0.1:47613\n\n")
        assertFalse(open)
        assertTrue(found, found.startsWith("HTTP/1.1 200 OK\r\n") && found.endsWith("\r\n\r\nhola"))
        assertTrue(answer("GET /favicon.ico HTTP/1.1\n\n").second.startsWith("HTTP/1.1 404"))
        assertThrows(IOException::class.java) { answer("GET / HTTP/1.1\n" + "a".repeat(9000)) }
        assertNull(webFile(RuntimeEnvironment.getApplication(), "/../settings"))
    }

    @Test
    fun onlyItsOwnPageCanPlay() {
        fun upgrade(origin: String) =
            answer("GET / HTTP/1.1\nHost: 10.0.0.1:47613\nOrigin: $origin\nUpgrade: websocket\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\n\n")
        val (open, response) = upgrade("http://10.0.0.1:47613")
        assertTrue(open)
        // Ejemplo de la norma, RFC 6455.
        assertTrue(response, "Sec-WebSocket-Accept: s3pPLMBiTxaQ9kYGzzhZRbK+xOo=" in response)
        assertFalse(upgrade("https://example.com").first)
    }

    @Test
    fun exchangesWebSocketMessagesOfAnySize() = listOf(0, 5, 125, 126, 65_535, 65_536, 200_000).forEach { size ->
        val message = ByteArray(size) { (it % 100).toByte() }
        val written = ByteArrayOutputStream()
        WebFraming.write(DataOutputStream(written), message)
        assertArrayEquals(message, WebFraming.read(masked(written.toByteArray(), size)))
    }

    @Test
    fun joinsMessagesSentInParts() {
        val first = byteArrayOf(0x01, 0x82.toByte(), 0, 0, 0, 0, 'h'.code.toByte(), 'o'.code.toByte())
        val ping = byteArrayOf(0x89.toByte(), 0x80.toByte(), 0, 0, 0, 0)
        val last = byteArrayOf(0x80.toByte(), 0x82.toByte(), 0, 0, 0, 0, 'l'.code.toByte(), 'a'.code.toByte())
        val input = DataInputStream(ByteArrayInputStream(first + ping + last))
        assertEquals("hola", WebFraming.read(input).decodeToString())
    }

    /** Lo que enviaría un navegador, que oculta los datos con una máscara. */
    private fun masked(frame: ByteArray, size: Int): DataInputStream {
        val header = frame.copyOf(frame.size - size)
        header[1] = (header[1].toInt() or 0x80).toByte()
        val mask = byteArrayOf(1, 2, 3, 4)
        val data = ByteArray(size) { (frame[header.size + it].toInt() xor mask[it % 4].toInt()).toByte() }
        return DataInputStream(ByteArrayInputStream(header + mask + data))
    }
}
