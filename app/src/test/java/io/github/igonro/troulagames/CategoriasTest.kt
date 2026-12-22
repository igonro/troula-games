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
class CategoriasTest {
    private val game = CategoriasRoom(listOf("A", "B", "C", "D"), rounds = 1) { count -> List(count) { "Categoría $it" } }
    private val letter = game.view(0).getString("letter")

    private fun draft(player: Int, vararg words: String, stop: Boolean = false) {
        val action = JSONObject().put("draft", JSONArray(words.map { letter + it }))
        game.act(player, if (stop) action.put("stop", true) else action)
    }
    private fun phase() = game.view(0).getString("phase")
    private fun points() = game.view(0).getJSONArray("answers").objects().map { it.getInt("points") }
    private fun next() = game.act(0, JSONObject().put("next", true))

    @Test
    fun ignoresAccentsAndArticlesInTheFirstLetter() {
        assertTrue(startsWith("Ávila", 'A'))
        assertTrue(startsWith("la espada", 'E'))
        assertFalse(startsWith("la espada", 'L'))
        assertFalse(startsWith("", 'A'))
    }

    @Test
    fun onlyACompleteSheetCanStopTheRound() {
        draft(1, "aa", stop = true)
        assertEquals("WRITE", phase())
        draft(1, "aa", "bb", "cc", "dd", "ee", "ff", stop = true)
        assertEquals("REVIEW", phase())
        assertEquals("B", game.view(0).getString("stoppedBy"))
    }

    @Test
    fun repeatedAnswersAreWorthHalf() {
        draft(0, "aco")
        draft(1, "aco")
        draft(2, "ona")
        game.act(0, JSONObject().put("timeUp", true))
        assertEquals(listOf(5, 5, 10, 0), points())
    }

    @Test
    fun theMajorityCanRejectAnAnswer() {
        draft(2, "xyz")
        game.act(0, JSONObject().put("timeUp", true))
        val objection = JSONObject().put("object", 2)
        game.act(0, objection)
        game.act(2, objection) // La propia no cuenta.
        assertEquals(10, points()[2])
        game.act(1, objection)
        assertEquals(0, points()[2])
        game.act(1, objection) // Se puede retirar.
        assertEquals(10, points()[2])
    }

    @Test
    fun twoPeopleHaveToAgreeToRejectAnAnswer() {
        val pair = CategoriasRoom(listOf("A", "B"), rounds = 1) { count -> List(count) { "Categoría $it" } }
        pair.act(1, JSONObject().put("draft", JSONArray(listOf(pair.view(0).getString("letter") + "xyz"))))
        pair.act(0, JSONObject().put("timeUp", true))
        val objection = JSONObject().put("object", 1)
        fun points() = pair.view(0).getJSONArray("answers").getJSONObject(1).getInt("points")
        pair.act(0, objection)
        assertEquals(10, points())
        pair.act(1, objection)
        assertEquals(0, points())
    }

    @Test
    fun addsThePointsOfEveryCategory() {
        draft(3, "aa", "bb", "cc", "dd", "ee", "ff", stop = true)
        repeat(6) { next() }
        assertEquals("RESULT", phase())
        assertEquals(60, game.view(0).getJSONArray("scores").getJSONObject(3).getInt("points"))
        next()
        assertEquals("END", phase())
    }
}
