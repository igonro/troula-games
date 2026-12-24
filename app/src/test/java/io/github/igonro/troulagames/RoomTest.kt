package io.github.igonro.troulagames

import android.os.Looper
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Conecta salas de verdad por la red del propio ordenador. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RoomTest {
    /** Suma lo que envía cada jugador y le enseña el total y su posición. */
    private class Counter(private val names: List<String>) : RoomGame {
        private var total = 0
        override fun view(player: Int): JSONObject = JSONObject().put("total", total).put("name", names[player])
        override fun act(player: Int, action: JSONObject) {
            total += action.optInt("add")
        }
    }

    private val port = java.net.ServerSocket(0).use { it.localPort }
    private val rooms = mutableListOf<Room>()
    private val host = HostRoom("Ana", port).also { rooms += it }

    private fun join(name: String, id: String = name) = GuestRoom(LocalDialer("127.0.0.1", port), name, id).also { rooms += it }

    private fun waitFor(what: String, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!condition()) {
            assertTrue("No ha pasado a tiempo: $what", System.currentTimeMillis() < deadline)
            Thread.sleep(5)
            shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(100))
        }
    }

    private fun names(room: Room) = room.state?.players?.map { it.name }

    @After
    fun closeRooms() = rooms.forEach(Room::close)

    private fun openHost() = waitFor("abrir la sala") { host.status == Room.Status.CONNECTED }

    @Test
    fun everyPhonePlaysTheSameGame() {
        openHost()
        val leo = join("Leo")
        waitFor("entra Leo") { names(host) == listOf("Ana", "Leo") }
        val sol = join("Sol")
        waitFor("todos ven a todos") { rooms.all { names(it) == listOf("Ana", "Leo", "Sol") } }

        host.start(Game.TELEFONO, ::Counter)
        waitFor("empieza") { rooms.all { it.state?.view != null } }
        assertEquals(listOf("Ana", "Leo", "Sol"), rooms.map { it.state!!.view!!.getString("name") })

        leo.act(JSONObject().put("add", 2))
        sol.act(JSONObject().put("add", 3))
        host.act(JSONObject().put("add", 1))
        waitFor("suman todos") { rooms.all { it.state?.view?.getInt("total") == 6 } }

        val late = join("Eva")
        waitFor("espera quien llega tarde") { late.state?.game == Game.TELEFONO }
        assertNull(late.state!!.view)

        host.endGame()
        waitFor("vuelven a la sala") { rooms.all { it.state?.game == null } }
    }

    @Test
    fun botsPlayAlongsidePeople() {
        openHost()
        val leo = join("Leo")
        waitFor("entra Leo") { names(host) == listOf("Ana", "Leo") }
        host.addBot { listOf("Tortilla") }
        host.addBot { listOf("Tortilla") }
        host.removeBot()
        waitFor("Leo ve al bot") { names(leo) == listOf("Ana", "Leo", "🤖 Lola") }
        assertTrue(leo.state!!.players.last().bot && leo.state!!.players.last().online)

        host.start(Game.TELEFONO) { TelefonoRoom(it) }
        waitFor("el bot escribe su frase") { host.state?.view?.optJSONArray("waiting")?.strings() == listOf("Ana", "Leo") }
        // Mientras se juega por el bot, se ve su pantalla y él no hace nada.
        host.viewAs(2)
        waitFor("se ve la pantalla del bot") { host.state?.you == 2 && host.state?.view?.optBoolean("done") == true }
        host.viewAs(0)
        waitFor("vuelve a la suya") { host.state?.you == 0 }

        host.endGame()
        waitFor("el bot sigue en la sala") { names(leo) == listOf("Ana", "Leo", "🤖 Lola") && leo.state?.game == null }
    }

    @Test
    fun aBotLeavesItsPlaceToAPerson() {
        openHost()
        repeat(MAX_ROOM_PLAYERS) { host.addBot { emptyList() } }
        waitFor("se llena de bots") { names(host)?.size == MAX_ROOM_PLAYERS }
        join("Leo")
        waitFor("entra Leo") { names(host)?.last() == "Leo" }
        assertEquals(MAX_ROOM_PLAYERS, names(host)!!.size)
    }

    @Test
    fun aPlayerCanComeBackToTheSameSeat() {
        openHost()
        val leo = join("Leo")
        waitFor("entra Leo") { names(host) == listOf("Ana", "Leo") }
        host.start(Game.TELEFONO, ::Counter)
        leo.close()
        waitFor("se nota que falta") { host.state!!.players[1].online.not() }

        val again = join("Leo")
        waitFor("vuelve") { again.state?.view != null && host.state!!.players[1].online }
        assertEquals(1, again.state!!.you)
        assertEquals(2, host.state!!.players.size)
    }

    @Test
    fun leavingTheLobbyRemovesThePlayer() {
        openHost()
        val leo = join("Leo")
        waitFor("entra Leo") { names(host) == listOf("Ana", "Leo") }
        leo.close()
        waitFor("se va Leo") { names(host) == listOf("Ana") }
    }

    @Test
    fun guestsNoticeWhenTheRoomCloses() {
        openHost()
        val leo = join("Leo")
        waitFor("entra Leo") { leo.status == Room.Status.CONNECTED }
        host.close()
        waitFor("se cierra") { leo.status == Room.Status.CLOSED }
    }

    @Test
    fun tellsWhenThereIsNoRoom() {
        openHost()
        val lost = GuestRoom(LocalDialer("127.0.0.1", java.net.ServerSocket(0).use { it.localPort }), "Leo", "Leo").also { rooms += it }
        waitFor("no hay sala") { lost.status == Room.Status.UNREACHABLE }
    }

    @Test
    fun checksTypedAddresses() {
        assertTrue(validAddress("192.168.1.34"))
        listOf("", "192.168.1", "192.168.1.", "192.168.1.300", "1.2.3.4.5").forEach { assertEquals(it, false, validAddress(it)) }
    }
}
