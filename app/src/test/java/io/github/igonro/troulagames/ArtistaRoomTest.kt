package io.github.igonro.troulagames

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ArtistaRoomTest {
    private val room = ArtistaRoom(Artista(List(4) { "J$it" }, fakes = setOf(2), "Animales", "Gato", laps = 1))

    private fun send(player: Int, key: String, value: Any = true) = room.act(player, JSONObject().put(key, value))
    private fun stroke(color: Int) = strokesToJson(listOf(PenStroke(color, floatArrayOf(0f, 0f, 1f, 1f))))
    private fun phase() = room.view(0).getString("phase")
    private fun size(key: String) = room.view(3).getJSONArray(key).length()

    private fun ready() = repeat(4) { send(it, "done") }

    @Test
    fun theFakeOnlyKnowsTheTheme() {
        assertEquals(listOf("Gato", "Gato", "", "Gato"), List(4) { room.view(it).getString("word") })
        ready()
        assertFalse("Gato" in room.view(2).toString())
        assertEquals("Animales", room.view(2).getString("theme"))
    }

    @Test
    fun nobodySeesTheStrokeUntilItIsConfirmed() {
        ready()
        send(0, "draft", stroke(0))
        repeat(4) { assertFalse(room.view(it).has("draft") || room.view(it).getJSONArray("strokes").length() > 0) }
        send(0, "done", JSONArray())
        assertEquals(0, room.view(0).getInt("turn"))
        // Un toque sin querer no es un trazo: no se vería nada y se perdería el turno.
        send(0, "done", strokesToJson(listOf(PenStroke(0, floatArrayOf(.5f, .5f, .51f, .5f)))))
        assertEquals(0, room.view(0).getInt("turn"))
        send(0, "done", stroke(0))
        assertEquals(1, size("strokes"))
        assertTrue(room.view(1).getBoolean("draws"))
    }

    @Test
    fun onlyWhoseTurnItIsDrawsAndWithTheirColor() {
        ready()
        send(1, "done", stroke(1))
        send(0, "done", stroke(1))
        assertEquals(0, size("strokes"))
    }

    @Test
    fun theHostCanSkipSomeoneAndTheGameStillEnds() {
        ready()
        send(0, "done", stroke(0))
        send(2, "skip", 1)
        send(0, "skip", 0)
        assertEquals(1, room.view(0).getInt("turn"))
        // Lo que ya había dibujado se queda, aunque no le haya dado a «Listo».
        send(1, "draft", stroke(1))
        send(0, "skip", 1)
        send(2, "done", stroke(2))
        send(3, "done", stroke(3))
        assertEquals("VOTE", phase())
        assertEquals(4, size("strokes"))
        send(1, "target", 2)
        // Nadie se vota a sí mismo.
        send(2, "target", 2)
        listOf(0, 3).forEach { send(it, "target", 2) }
        assertEquals("VOTE", phase())
        send(2, "target", 1)
        send(2, "hit", true)
        assertEquals("GUESS", phase())
        send(3, "hit", true)
        assertTrue(room.view(1).getBoolean("fakesWin"))
        send(0, "next")
        assertEquals("Le pillan y acierta: cobran todos", listOf(2, 2, 2, 2), room.coins)
    }

    private fun vote(vararg targets: Int) {
        ready()
        repeat(4) { send(it, "done", stroke(it)) }
        targets.forEachIndexed { player, target -> send(player, "target", target) }
    }

    @Test
    fun aTieIsVotedAgainOnlyOnceAndOnlyBetweenTheTied() {
        vote(2, 2, 1, 1)
        assertEquals("VOTE", phase())
        assertEquals(listOf("[1,2]", "[2]", "[1]", "[1,2]"), List(4) { room.view(it).getJSONArray("targets").toString() })
        assertTrue(room.view(0).getBoolean("tied"))
        listOf(2, 2, 1, 1).forEachIndexed { player, target -> send(player, "target", target) }
        assertEquals("END", phase())
        send(0, "next")
        assertEquals("No le pilla nadie", listOf(0, 0, 5, 0), room.coins)
    }

    @Test
    fun catchingTheFakePaysEveryoneElse() {
        vote(2, 2, 0, 2)
        send(0, "hit", false)
        send(0, "next")
        assertEquals(listOf(5, 5, 0, 5), room.coins)
    }

    /** Con 20.000 repartos, a cada persona le toca fingir y empezar más o menos las mismas veces. */
    @Test
    fun dealsAreFair() {
        val decks = Decks(RuntimeEnvironment.getApplication())
        val names = List(5) { "J$it" }
        val deals = List(20_000) { dealArtista(names, ArtistaOptions(), decks).shuffled() }
        listOf(deals.groupingBy { it.fakes.single() }, deals.groupingBy { it.order.first() }).forEach { count ->
            names.indices.forEach { assertEquals(4_000.0, (count.eachCount()[it] ?: 0).toDouble(), 300.0) }
        }
    }
}
