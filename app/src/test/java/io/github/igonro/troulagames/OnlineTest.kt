package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class OnlineTest {
    private val code = "abcdefghijklmnopqrst12"

    @Test
    fun understandsItsOwnLinks() {
        val normal = Invitation(code)
        assertEquals("https://igonro.github.io/troula-games/#$code", normal.link())
        val server = Invitation(code, "troula.eva.workers.dev")
        // Con la página y el buzón en el mismo servidor, el enlace es más corto.
        assertEquals("https://troula.eva.workers.dev/#$code", server.link("troula.eva.workers.dev"))
        val broker = Invitation(code, "mqtt.example.com:8884/mqtt")
        listOf(normal to DEFAULT_PAGE, server to DEFAULT_PAGE, server to "troula.eva.workers.dev", broker to "eva.github.io/copia").forEach { (it, page) ->
            assertEquals(it, parseInvitation(it.link(page)))
            assertEquals(it, parseInvitation("¡Vente! Entra desde aquí: ${it.link(page)}. ¡Corre!"))
        }
    }

    @Test
    fun understandsLinksFromTheGuestPage() {
        assertEquals(Invitation(code), parseInvitation("troula://sala/$code"))
        assertEquals(Invitation(code, "troula.eva.workers.dev"), parseInvitation("troula://sala/$code/troula.eva.workers.dev"))
    }

    @Test
    fun ignoresEverythingElse() = listOf("", "192.168.1.34", "https://igonro.github.io/troula-games/", "https://igonro.github.io/troula-games/#abc", "https://a.es/#${code}3").forEach {
        assertNull(it, parseInvitation(it))
    }

    @Test
    fun longMessagesAreReadAtOnce() {
        val start = System.nanoTime()
        assertNull(parseInvitation("a".repeat(200_000)))
        assertNull(parseInvitation("troula://sala/".repeat(20_000)))
        assertEquals(Invitation(code), parseInvitation("a/".repeat(100_000) + " " + Invitation(code).link()))
        assertTrue(System.nanoTime() - start < 2_000_000_000)
    }

    @Test
    fun theRoomCodeLastsOneNight() {
        val settings = Settings(RuntimeEnvironment.getApplication())
        val first = settings.roomCode(now = 1_000_000)
        assertEquals(first, Settings(RuntimeEnvironment.getApplication()).roomCode(now = 5_000_000))
        assertNotEquals(first, settings.roomCode(now = 90_000_000))
    }

    @Test
    fun cleansTypedAddresses() {
        assertEquals("troula.eva.workers.dev", cleanAddress(" https://troula.eva.workers.dev/ "))
        assertEquals("mqtt.example.com/mqtt", cleanAddress("wss://mqtt.example.com/mqtt"))
        assertEquals("a.example.com", cleanAddress("Http://a.example.com"))
        listOf("troula.eva.workers.dev", "mqtt.example.com:8884/mqtt", DEFAULT_PAGE).forEach { assertTrue(it, isAddress(it)) }
        listOf("", "localhost", "a b.com", "http://a.com", "a.com/#sala", "a.com/?x=1").forEach { assertFalse(it, isAddress(it)) }
    }
}
