package io.github.igonro.troulagames

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DibujaRoomTest {
    private var words = 0
    private val game = DibujaRoom(List(4) { "J$it" }, rounds = 1) { "Oso ${words++}" }
    private val strokes = strokesToJson(listOf(PenStroke(1, floatArrayOf(0f, 0f, 1f, 1f))))

    private fun send(player: Int, key: String, value: Any = true) = game.act(player, JSONObject().put(key, value))
    private fun phase() = game.view(0).getString("phase")
    private fun scores() = game.view(0).getJSONArray("scores").objects().map { it.getInt("points") }

    @Test
    fun masksLettersButNotSpaces() = assertEquals("_ _ _   _ _", masked("Oso ñu"))

    @Test
    fun onlyWhoKnowsTheWordReceivesIt() {
        send(2, "guess", "oso 0")
        assertEquals(listOf("Oso 0", "_ _ _   _", "Oso 0", "_ _ _   _"), List(4) { game.view(it).getString("word") })
        val guess = game.view(1).getJSONArray("guesses").getJSONObject(0)
        assertTrue(guess.getBoolean("hit"))
        assertEquals("", guess.getString("text"))
    }

    @Test
    fun onlyTheDrawerDraws() {
        send(1, "strokes", strokes)
        assertEquals(0, game.view(1).getJSONArray("strokes").length())
        send(0, "strokes", strokes)
        assertEquals(1, game.view(1).getJSONArray("strokes").length())
        send(0, "guess", "Oso 0")
        assertEquals(0, game.view(1).getJSONArray("guesses").length())
    }

    @Test
    fun theWordCanOnlyChangeBeforeDrawing() {
        send(1, "change")
        assertEquals("Oso 0", game.view(0).getString("word"))
        send(0, "change")
        assertEquals("Oso 1", game.view(0).getString("word"))
        send(0, "strokes", strokes)
        send(0, "change")
        assertEquals("Oso 1", game.view(0).getString("word"))
    }

    @Test
    fun beingFasterIsWorthMore() {
        listOf(3, 1, 2).forEach { send(it, "guess", "Oso 0") }
        assertEquals("RESULT", phase())
        assertEquals(listOf(8, 8, 6, 10), scores())
    }

    @Test
    fun theDrawerCanAcceptSpokenAnswers() {
        send(1, "hit", 2)
        assertEquals(3, game.view(0).getJSONArray("missing").length())
        send(0, "hit", 0)
        assertEquals("DRAW", phase())
        send(0, "hit", 2)
        assertEquals("RESULT", phase())
        send(0, "hit", 3)
        send(1, "guess", "Oso 0")
        assertEquals(listOf(10, 0, 10, 0), scores())
    }

    @Test
    fun spokenAnswerKeepsPreviousPrivateHits() {
        send(1, "guess", "Oso 0")
        send(0, "hit", 1)
        assertEquals("DRAW", phase())
        send(0, "hit", 2)
        assertEquals("RESULT", phase())
        assertEquals(listOf(6, 10, 8, 0), scores())
    }

    @Test
    fun firstSpokenHitOnBoardPaysBothPlayers() {
        val room = DibujaRoom(List(4) { "J$it" }, 1, turns = 1, onBoard = true) { "Oso" }
        room.act(0, act("hit" to 2))
        room.act(0, act("next" to true))
        assertEquals(listOf(SHARED_COINS, 0, 3, 0), room.coins)
    }

    @Test
    fun timeUpEndsTheTurnAndEveryoneDrawsOnce() {
        send(1, "timeUp")
        assertEquals("DRAW", phase())
        repeat(4) { turn ->
            assertTrue(game.view(turn).getBoolean("draws"))
            assertNotEquals("RESULT", phase())
            send(0, "timeUp")
            assertEquals(turn == 3, game.view(0).getBoolean("last"))
            send(0, "next")
        }
        assertEquals("END", phase())
        assertEquals(listOf(0, 0, 0, 0), scores())
        assertFalse(game.view(0).has("word"))
    }
}
