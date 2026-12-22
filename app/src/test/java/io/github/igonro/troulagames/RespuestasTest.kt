package io.github.igonro.troulagames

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
class RespuestasTest {
    private val game = RespuestasRoom(listOf("A", "B", "C"), rounds = 2) { "¿Cuántos corazones tiene un pulpo?: tres" }

    private fun write(player: Int, text: String) = game.act(player, JSONObject().put("answer", text))
    private fun options(player: Int) = game.view(player).getJSONArray("options").objects()
    private fun vote(player: Int, text: String) =
        game.act(player, JSONObject().put("vote", options(player).indexOfFirst { it.getString("text") == text }))
    private fun points() = game.view(0).getJSONArray("scores").objects().map { it.getInt("points") }

    @Test
    fun scoresForFindingTheTruthAndForFoolingOthers() {
        write(0, "cinco.")
        write(1, "ninguno")
        write(2, "Tres")
        assertTrue(game.view(2).getBoolean("tooGood"))
        assertFalse(game.view(2).getBoolean("done"))
        write(2, "uno")
        assertEquals(setOf("Cinco", "Ninguno", "Uno", "Tres"), options(0).map { it.getString("text") }.toSet())

        vote(0, "Cinco") // Nadie puede votar su propia mentira.
        assertFalse(game.view(0).getBoolean("done"))
        vote(0, "Tres")
        vote(1, "Cinco")
        vote(2, "Cinco")
        assertEquals("RESULT", game.view(0).getString("phase"))
        assertEquals(listOf(4, 0, 0), points())
    }

    @Test
    fun sameLieIsASingleOption() {
        write(0, "Cinco")
        write(1, "cinco")
        write(2, "uno")
        assertEquals(3, options(2).size)
        vote(2, "Cinco")
        game.act(0, JSONObject().put("force", true))
        assertEquals(listOf(1, 1, 0), points())
    }

    @Test
    fun nobodyGetsTheTruthForFree() {
        // Solo quedaría la verdadera para elegir, así que no se vota.
        repeat(3) { write(it, "Cinco") }
        assertEquals("RESULT", game.view(0).getString("phase"))
        assertEquals(listOf(0, 0, 0), points())
        game.act(0, JSONObject().put("next", true))
        write(0, "Cinco")
        write(1, "Cinco")
        game.act(0, JSONObject().put("force", true))
        assertTrue(game.view(0).getBoolean("done"))
        assertEquals("[\"C\"]", game.view(0).getJSONArray("waiting").toString())
        vote(2, "Cinco")
        assertEquals("RESULT", game.view(0).getString("phase"))
        assertEquals(listOf(1, 1, 0), points())
    }

    @Test
    fun endsAfterTheAgreedRounds() {
        repeat(2) { round ->
            assertEquals(round + 1, game.view(1).getInt("round"))
            repeat(2) { game.act(0, JSONObject().put("force", true)) }
            game.act(1, JSONObject().put("next", true)) // Solo continúa el anfitrión.
            assertEquals("RESULT", game.view(1).getString("phase"))
            game.act(0, JSONObject().put("next", true))
        }
        assertEquals("END", game.view(1).getString("phase"))
    }
}
