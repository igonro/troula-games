package io.github.igonro.troulagames

import org.json.JSONArray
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
class PistaRoomTest {
    private fun game(players: Int = 4, rounds: Int = 2) = PistaRoom(List(players) { "J$it" }, rounds) { "Castillo" }
    private fun PistaRoom.phase() = view(0).getString("phase")
    private fun PistaRoom.write(player: Int, vararg clues: String) = act(player, JSONObject().put("clues", JSONArray(clues.toList())))
    private fun PistaRoom.send(player: Int, key: String, value: Any = true) = act(player, JSONObject().put(key, value))
    private fun PistaRoom.clues(player: Int) =
        view(player).getJSONArray("clues").objects().filter { it.getBoolean("valid") }.map { it.getString("text") }

    @Test
    fun repeatedCluesAreDiscardedForWhoGuesses() {
        val game = game()
        game.write(1, "Rey")
        game.write(2, "rey")
        assertEquals("WRITE", game.phase())
        game.write(3, "Muralla")
        assertEquals("REVIEW", game.phase())
        assertEquals(listOf("Muralla"), game.clues(1))
        game.send(1, "show")
        assertEquals(listOf("Muralla"), game.clues(0))
    }

    @Test
    fun whoGuessesNeverReceivesTheWord() {
        val game = game()
        repeat(4) { assertEquals(it == 0, !game.view(it).has("word")) }
        (1..3).forEach { game.write(it, "Pista$it") }
        assertFalse(game.view(0).has("word"))
        assertFalse(game.view(0).has("clues"))
        game.send(0, "show") // Quien adivina no puede adelantarse ni darse el acierto.
        assertEquals("REVIEW", game.phase())
        game.send(1, "show")
        game.send(0, "hit")
        assertEquals("GUESS", game.phase())
    }

    @Test
    fun rejectsInvalidClues() {
        val game = game()
        game.write(1, "dos palabras")
        game.write(1, "castillos")
        game.write(1, "")
        game.write(0, "Rey")
        assertEquals(listOf("J1", "J2", "J3"), game.view(1).getJSONArray("waiting").strings())
    }

    @Test
    fun withThreePlayersEachOneWritesTwoClues() {
        val game = game(players = 3)
        assertEquals(2, game.view(1).getInt("cluesEach"))
        game.write(1, "Rey", "Muralla")
        game.write(2, "Foso", "Torre")
        assertEquals(4, game.clues(1).size)
    }

    @Test
    fun theHostCanStopWaiting() {
        val game = game()
        game.write(1, "Rey")
        game.send(2, "force")
        assertEquals("WRITE", game.phase())
        game.send(0, "force")
        assertEquals("REVIEW", game.phase())
    }

    @Test
    fun everyRoundSomeoneElseGuesses() {
        val game = game()
        repeat(2) { round ->
            assertTrue(game.view(round).getBoolean("guesses"))
            (0..3).filter { it != round }.forEach { game.write(it, "Pista$it") }
            game.send(3, "show")
            game.send(3, "hit", round == 0)
            game.send(0, "next")
        }
        assertEquals("END", game.phase())
        assertEquals(1, game.view(0).getInt("hits"))
    }
}
