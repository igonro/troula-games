package io.github.igonro.troulagames

import io.github.igonro.troulagames.ImpostorRole.BLANK
import io.github.igonro.troulagames.ImpostorRole.INNOCENT
import io.github.igonro.troulagames.ImpostorRole.UNDERCOVER
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImpostorRoomTest {
    private lateinit var room: ImpostorRoom

    private fun start(mode: ImpostorMode, vararg roles: ImpostorRole) {
        val places = if (mode == ImpostorMode.SPY) listOf("Bar", "Playa") else emptyList()
        room = ImpostorRoom(
            Impostor(mode, roles.indices.map { "J$it" }, roles.toList(), "Playa", "Piscina", "Lugares", starter = 1, places = places, seconds = 3),
        )
        roles.indices.forEach { send(it, "done") }
    }

    private fun send(player: Int, key: String, value: Any = true) = room.act(player, JSONObject().put(key, value))
    private fun phase() = room.view(0).getString("phase")

    @Test
    fun everyoneReceivesOnlyTheirSecret() {
        start(ImpostorMode.CLASSIC, INNOCENT, INNOCENT, BLANK)
        assertEquals(listOf("Playa", "Playa", ""), List(3) { room.view(it).getString("word") })
        assertEquals(listOf("", "", "Lugares"), List(3) { room.view(it).getString("theme") })
        assertFalse("Playa" in room.view(2).toString())
    }

    @Test
    fun undercoversAreNotTold() {
        start(ImpostorMode.UNDERCOVER, INNOCENT, INNOCENT, UNDERCOVER)
        fun keys(player: Int) = room.view(player).keys().asSequence().toSet()
        assertEquals(keys(0), keys(2))
        assertEquals("Piscina", room.view(2).getString("word"))
        assertFalse("Playa" in room.view(2).toString() || "UNDERCOVER\"" in room.view(2).put("mode", "").toString())
    }

    @Test
    fun everyoneVotesAndTheCaughtPersonCannotJudge() {
        start(ImpostorMode.CLASSIC, INNOCENT, INNOCENT, BLANK)
        send(1, "vote")
        assertEquals("TALK", phase())
        send(0, "vote")
        send(1, "target", 2)
        send(0, "target", 2)
        assertEquals("VOTE", phase())
        send(2, "target", 0)
        assertEquals("BLANK", room.view(1).getString("role"))
        send(0, "next")
        send(2, "hit", true)
        assertEquals("GUESS", phase())
        send(1, "hit", false)
        assertTrue(room.view(2).getBoolean("groupWins"))
    }

    @Test
    fun onlyTheSpyCanNameThePlace() {
        start(ImpostorMode.SPY, INNOCENT, BLANK, INNOCENT)
        send(0, "place", 1)
        assertEquals("TALK", phase())
        send(1, "place", 1)
        assertFalse(room.view(0).getBoolean("groupWins"))
        assertEquals("Playa", room.view(0).getString("said"))
        start(ImpostorMode.SPY, INNOCENT, BLANK, INNOCENT)
        send(1, "place", 0)
        assertTrue(room.view(0).getBoolean("groupWins"))
    }

    @Test
    fun theClockStopsWhileVotingAndForcesAVoteAtTheEnd() {
        start(ImpostorMode.SPY, INNOCENT, BLANK, INNOCENT)
        room.tick()
        send(0, "vote")
        repeat(5) { room.tick() }
        send(0, "talk")
        assertEquals(2, room.view(2).getInt("left"))
        repeat(2) { room.tick() }
        assertTrue(room.view(0).getBoolean("timeUp"))
        send(0, "talk")
        assertEquals("VOTE", phase())
        // Empatan dos veces: no se echa a nadie y gana el espía.
        repeat(2) {
            assertEquals("VOTE", phase())
            listOf(1, 2, 0).forEachIndexed { player, target -> send(player, "target", target) }
        }
        assertEquals("END", phase())
        assertFalse(room.view(0).getBoolean("groupWins"))
        send(0, "next")
        assertEquals(listOf(0, 5, 0), room.coins)
    }
}
