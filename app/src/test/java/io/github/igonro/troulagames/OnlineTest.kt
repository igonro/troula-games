package io.github.igonro.troulagames

import android.app.NotificationManager
import android.content.Intent
import android.net.nsd.NsdServiceInfo
import android.os.Looper
import android.webkit.RenderProcessGoneDetail
import java.net.InetAddress
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35])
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

    @Test
    fun resolvesLocalAddressesPrioritizingWifiAndExcludingCellularOrVpn() {
        val addresses = listOf("127.0.0.1", "8.8.8.8", "192.168.1.25", "10.0.0.4", "172.16.2.3", "::1", "fe80::1").map(InetAddress::getByName)
        assertEquals(listOf("192.168.1.25", "10.0.0.4", "172.16.2.3"), siteLocalIpv4(addresses))

        val interfaces = mapOf("wlan0" to "192.168.1.25", "ap0" to "192.168.43.1", "wg0" to "10.8.0.2", "iwlan0" to "10.0.0.9")
        val fallback: (Set<String>) -> List<String> = { excluded -> interfaces.filterKeys { it !in excluded }.values.toList() }
        val networks = listOf(
            NetworkSnapshot(local = true, far = false, interfaceName = "wlan0", addresses = listOf("192.168.1.25")),
            NetworkSnapshot(local = false, far = true, interfaceName = "wg0", addresses = emptyList()),
            NetworkSnapshot(local = false, far = true, interfaceName = "iwlan0", addresses = emptyList()),
        )
        val (withWifi, hasManaged) = resolveLocalAddresses(networks, fallback)
        assertTrue(hasManaged)
        assertEquals(listOf("192.168.1.25", "192.168.43.1"), withWifi)

        // Sin wifi gestionado, conserva el respaldo de la zona wifi y sigue excluyendo VPN y datos móviles.
        val withoutWifi = interfaces - "wlan0"
        val (hotspotOnly, managedAfterLoss) = resolveLocalAddresses(networks.drop(1)) { excluded ->
            withoutWifi.filterKeys { it !in excluded }.values.toList()
        }
        assertFalse(managedAfterLoss)
        assertEquals(listOf("192.168.43.1"), hotspotOnly)
    }

    @Suppress("DEPRECATION")
    @Test
    fun roomSearchInvalidatesInFlightResolutionsOnNetworkLossAndStop() {
        val search = RoomSearch(RuntimeEnvironment.getApplication())
        val main = shadowOf(Looper.getMainLooper())
        val wifiA = ShadowNetwork.newInstance(101)
        val wifiB = ShadowNetwork.newInstance(102)
        fun service(name: String, ip: String) = NsdServiceInfo().apply {
            serviceName = name
            host = InetAddress.getByName(ip)
        }

        search.networkCallback.onAvailable(wifiA)
        main.idleFor(Duration.ofMillis(300))
        val genA = search.generation
        search.resolved(genA, service("Ana", "192.168.1.10"))
        main.idle()
        assertEquals(listOf(NearbyRoom("Ana", "192.168.1.10")), search.rooms.toList())

        // Al perder la red se limpia la lista y cualquier resolución pendiente de esa red queda invalidada.
        search.networkCallback.onLost(wifiA)
        main.idle()
        assertTrue(search.rooms.isEmpty())
        assertNotEquals(genA, search.generation)
        search.resolved(genA, service("Tarde", "192.168.1.11"))
        main.idle()
        assertTrue(search.rooms.isEmpty())

        // Cambios rápidos de red no dejan salas antiguas ni reañaden resultados de generaciones previas.
        search.networkCallback.onAvailable(wifiA)
        search.networkCallback.onAvailable(wifiB)
        main.idleFor(Duration.ofMillis(300))
        val genB = search.generation
        search.resolved(genB, service("Leo", "192.168.2.20"))
        main.idle()
        assertEquals(listOf(NearbyRoom("Leo", "192.168.2.20")), search.rooms.toList())

        // Tras parar, los avisos tardíos se ignoran por completo.
        search.stop()
        search.networkCallback.onAvailable(wifiA)
        search.resolved(genB, service("Fantasma", "192.168.2.21"))
        main.idleFor(Duration.ofMillis(300))
        assertTrue(search.rooms.isEmpty())
    }

    @Test
    fun onlineDebouncesNetworkChangesRecoversFromRenderCrashAndIgnoresLateCallbacks() {
        val events = mutableListOf<Online.Event>()
        val online = Online(RuntimeEnvironment.getApplication(), Invitation(code), hosting = true) { event, _, _ -> events += event }
        val main = shadowOf(Looper.getMainLooper())
        online.start()
        val web = online.web!!
        val shadowWeb = shadowOf(web)

        // Cambios rápidos de red se agrupan en una sola reconexión tras estabilizarse.
        online.networkCallback.onAvailable(ShadowNetwork.newInstance(201))
        online.networkCallback.onAvailable(ShadowNetwork.newInstance(202))
        main.idleFor(Duration.ofMillis(200))
        assertNull(shadowWeb.lastEvaluatedJavascript)
        main.idleFor(Duration.ofMillis(400))
        assertTrue(shadowWeb.lastEvaluatedJavascript.orEmpty().contains("room.reconnect()"))

        // Si muere el proceso del WebView se avisa con GONE y se libera la referencia.
        @Suppress("DEPRECATION")
        val detail = object : RenderProcessGoneDetail() {
            override fun didCrash() = true
            override fun rendererPriorityAtExit() = 0
        }
        assertTrue(shadowWeb.webViewClient.onRenderProcessGone(web, detail))
        assertNull(online.web)
        assertEquals(listOf(Online.Event.GONE), events)

        // Al cerrar, cualquier aviso tardío de red o del WebView se ignora.
        online.start()
        val second = online.web!!
        online.close()
        online.networkCallback.onAvailable(ShadowNetwork.newInstance(203))
        online.networkCallback.onLost(ShadowNetwork.newInstance(203))
        shadowOf(second).webViewClient.onRenderProcessGone(second, detail)
        main.idleFor(Duration.ofSeconds(5))
        assertEquals(listOf(Online.Event.GONE), events)
    }

    @Test
    fun roomServiceCreatesChannelAndEntersForeground() {
        val controller = Robolectric.buildService(RoomService::class.java, Intent(RuntimeEnvironment.getApplication(), RoomService::class.java))
        val service = controller.create().startCommand(0, 1).get()
        val manager = service.getSystemService(NotificationManager::class.java)!!
        assertNotNull(manager.getNotificationChannel("room"))
        assertNotNull(shadowOf(service).lastForegroundNotification)
    }
}
