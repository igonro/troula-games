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
    private val host = HostRoom(Profile("Ana"), port).also { rooms += it }

    private fun join(name: String, id: String = name) = GuestRoom(LocalDialer("127.0.0.1", port), Profile(name), id).also { rooms += it }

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
        host.removeBot(3)
        waitFor("Leo ve al bot") { names(leo)?.size == 3 && names(leo)?.take(2) == listOf("Ana", "Leo") }
        val bot = names(leo)!!.last()
        assertTrue(bot.startsWith("Bot "))
        assertTrue(leo.state!!.players.last().bot && leo.state!!.players.last().online)

        host.start(Game.TELEFONO) { TelefonoRoom(it) }
        waitFor("el bot escribe su frase") { host.state?.view?.optJSONArray("waiting")?.strings() == listOf("Ana", "Leo") }
        // Mientras se juega por el bot, se ve su pantalla y él no hace nada.
        host.viewAs(2)
        waitFor("se ve la pantalla del bot") { host.state?.you == 2 && host.state?.view?.optBoolean("done") == true }
        host.viewAs(0)
        waitFor("vuelve a la suya") { host.state?.you == 0 }

        host.endGame()
        waitFor("el bot sigue en la sala") { names(leo) == listOf("Ana", "Leo", bot) && leo.state?.game == null }
    }

    @Test
    fun everyoneHasToBeReadyInEveryPhone() {
        openHost()
        val leo = join("Leo")
        waitFor("entra Leo") { names(host) == listOf("Ana", "Leo") }
        host.start(Game.TELEFONO) { names -> ReadyRoom(names, "Teléfono", "Escribe y dibuja") { TelefonoRoom(names) } }
        waitFor("ven la cuenta atrás") { host.alarm?.yours == true && leo.alarm?.more == true }
        val until = leo.alarm!!.until
        leo.askMore()
        waitFor("tienen más tiempo") { leo.alarm!!.let { it.until > until + 15_000 && !it.more } && host.alarm!!.more }
        host.act(act("ready" to true, "step" to "ready"))
        waitFor("se espera a Leo") { host.alarm?.names == listOf("Leo") && !host.alarm!!.yours }
        leo.act(act("ready" to true, "step" to "ready"))
        waitFor("empieza y se quita el aviso") { leo.state?.view?.has("steps") == true && leo.alarm == null && host.alarm == null }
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
        val lost = GuestRoom(LocalDialer("127.0.0.1", java.net.ServerSocket(0).use { it.localPort }), Profile("Leo"), "Leo").also { rooms += it }
        waitFor("no hay sala") { lost.status == Room.Status.UNREACHABLE }
    }

    @Test
    fun checksTypedAddresses() {
        assertTrue(validAddress("192.168.1.34"))
        listOf("", "192.168.1", "192.168.1.", "192.168.1.300", "1.2.3.4.5").forEach { assertEquals(it, false, validAddress(it)) }
    }

    @Test
    fun repeatedNamesAreToldApart() {
        openHost()
        join("ana", "otra")
        waitFor("entra") { names(host) == listOf("Ana", "ana 2") }
    }

    @Test
    fun everyoneSeesTheProfiles() {
        openHost()
        val photo = "/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAP//////////////////////////////////////////////////////////////////////////////////////wAALCAABAAEBAREA/8QAFAABAAAAAAAAAAAAAAAAAAAAA//EABQQAQAAAAAAAAAAAAAAAAAAAAD/2gAIAQEAAD8AN//Z"
        val look = Avatar.of("algo")
        val leo = GuestRoom(LocalDialer("127.0.0.1", port), Profile("Leo", look, "leo_x", photo), "Leo").also { rooms += it }
        waitFor("entra Leo") { names(host)?.size == 2 }
        val sol = join("Sol")
        waitFor("ven a Leo") { rooms.all { it.state?.players?.size == 3 } }
        rooms.forEach {
            val seen = it.state!!.players.single { player -> player.name == "Leo" }
            assertEquals(look, seen.avatar)
            assertEquals("leo_x", seen.handle)
            assertTrue(seen.app)
        }
        waitFor("llega la foto") { rooms.all { it.photos.containsKey(it.state!!.players[1].photo) } }

        leo.introduce(Profile("León", look))
        waitFor("cambia de nombre") { names(sol)?.get(1) == "León" }
        assertEquals("", sol.state!!.players[1].photo)
    }

    @Test
    fun theHostDecidesWhoCanStay() {
        openHost()
        val leo = join("Leo")
        val sol = join("Sol")
        waitFor("entran") { names(host)?.size == 3 }
        host.kick(names(host)!!.indexOf("Leo"))
        waitFor("echan a Leo") { leo.status == Room.Status.KICKED && names(sol) == listOf("Ana", "Sol") }
        val again = join("Otro", "Leo")
        waitFor("no vuelve") { again.status == Room.Status.KICKED }

        host.access = Access.CLOSED
        val eva = join("Eva")
        waitFor("no entra nadie") { eva.status == Room.Status.LOCKED }
        assertEquals(Room.Status.CONNECTED, sol.status)
    }

    @Test
    fun aBotPlaysForSomeoneWhoLeaves() {
        openHost()
        val leo = join("Leo")
        waitFor("entra Leo") { names(host)?.size == 2 }
        val sol = join("Sol")
        waitFor("entran") { names(sol) == listOf("Ana", "Leo", "Sol") }
        host.start(Game.TELEFONO) { TelefonoRoom(it) }
        waitFor("empieza") { sol.state?.view != null }
        leo.close()
        waitFor("se nota") { !host.state!!.players[1].online }
        host.standIn(1)
        waitFor("escribe el bot") { host.state!!.view!!.getJSONArray("waiting").strings() == listOf("Ana", "Sol") }
        assertTrue(sol.state!!.players[1].bot)

        val back = join("Leo")
        waitFor("vuelve") { back.state?.view != null && !host.state!!.players[1].bot }
        host.kick(2)
        waitFor("otro bot sigue por Sol") { host.state!!.view!!.getJSONArray("waiting").strings() == listOf("Ana") }
        host.endGame()
        waitFor("Sol ya no está") { names(host) == listOf("Ana", "Leo") }
    }

    @Test
    fun theRoomGoesOnWithAnotherHost() {
        openHost()
        val nextPort = java.net.ServerSocket(0).use { it.localPort }
        var next: HostRoom? = null
        val leo = GuestRoom(LocalDialer("127.0.0.1", port), Profile("Leo"), "Leo", onPromoted = { handover ->
            next = HostRoom(Profile("Leo"), nextPort, handover).also { rooms += it }
        }).also { rooms += it }
        val sol = GuestRoom(LocalDialer("127.0.0.1", port), Profile("Sol"), "Sol", onMoved = { _, address -> LocalDialer(address, nextPort, patient = true) }).also { rooms += it }
        waitFor("entran") { names(host)?.size == 3 }
        val order = names(host)!!
        host.access = Access.PUBLIC
        host.addBot { emptyList() }
        var gone = false
        host.onHandedOver = { gone = true }

        host.offerHost(order.indexOf("Leo"), null)
        waitFor("le preguntan") { leo.offered }
        leo.answerOffer(false)
        waitFor("dice que no") { host.offering == null }
        assertEquals(Room.Status.CONNECTED, host.status)

        host.offerHost(order.indexOf("Leo"), null)
        waitFor("le vuelven a preguntar") { leo.offered }
        leo.answerOffer(true)
        waitFor("cambia de móvil") { gone && next?.status == Room.Status.CONNECTED }
        waitFor("Sol va detrás") { names(sol)?.first() == "Leo" && sol.status == Room.Status.CONNECTED }
        assertEquals(Access.PUBLIC, next!!.access)
        assertEquals(listOf("Leo", "Sol"), next.state!!.players.filter { !it.bot }.map { it.name })
        assertEquals(1, next.state!!.players.count { it.bot })
    }

    @Test
    fun soloEsmorgaAgainstBotsHasNoDeadlineAlarm() {
        openHost()
        host.addBot { emptyList() }
        waitFor("entra bot") { names(host)?.size == 2 }
        host.start(Game.ESMORGA) { names -> ReadyRoom(names, "Esmorga", "A jugar") { TelefonoRoom(names) } }
        waitFor("empieza") { host.state?.view?.optString("step") == "ready" }
        assertNull(host.alarm)

        host.endGame()
        val leo = join("Leo")
        waitFor("entra Leo") { names(host)?.size == 3 }
        host.start(Game.ESMORGA) { names -> ReadyRoom(names, "Esmorga", "A jugar") { TelefonoRoom(names) } }
        waitFor("con otra persona sí hay cuenta atrás") { host.alarm?.yours == true && leo.alarm?.yours == true }
    }

    @Test
    fun botsPickRandomUniquePresetsExcludingUsedLooks() {
        val presets = listOf(
            Character("Xoel", Avatar.of("Xoel")),
            Character("Kai", Avatar.of("Kai")),
            Character("Sabela", Avatar.of("Sabela")),
        )
        val taken = mutableListOf(Profile("Yo", presets[1].look))
        val random = kotlin.random.Random(7)
        val first = botProfile(taken, presets, random)
        taken += first
        val second = botProfile(taken, presets, random)
        taken += second

        val picked = listOf(first, second)
        assertEquals(setOf("Bot Xoel", "Bot Sabela"), picked.map { it.name }.toSet())
        assertEquals(setOf(presets[0].look, presets[2].look), picked.map { it.avatar }.toSet())

        val fallback = botProfile(taken, presets, random)
        assertTrue(fallback.name.startsWith("Bot "))
        assertTrue(fallback.name !in taken.map { it.name })
    }
}
