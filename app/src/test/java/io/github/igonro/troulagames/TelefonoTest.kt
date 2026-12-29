package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TelefonoTest {
    private val names = listOf("A", "B", "C", "D")
    private val game = TelefonoRoom(names)
    private val stroke = PenStroke(1, floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f))

    private fun text(player: Int, step: Int, text: String) = game.act(player, JSONObject().put("step", step).put("text", text))
    private fun draw(player: Int, step: Int) =
        game.act(player, JSONObject().put("step", step).put("strokes", strokesToJson(listOf(stroke))))

    @Test
    fun strokesSurviveTheTrip() {
        val back = strokesFromJson(JSONArray(strokesToJson(listOf(stroke)).toString())).single()
        assertEquals(1, back.color)
        assertArrayEquals(stroke.points, back.points, 0.001f)
    }

    @Test
    fun onlyRealPensAreAccepted() {
        val custom = penOf(Color(0xFF12AB34), 3, marker = true)
        val back = strokesFromJson(JSONArray(strokesToJson(listOf(PenStroke(custom, stroke.points))).toString())).single()
        assertEquals(custom, back.color)
        assertTrue(validPen(0) && validPen(DefaultPen) && validPen(custom))
        assertFalse(validPen(-1) || validPen(PenColors.size) || validPen(Int.MAX_VALUE))
    }

    @Test
    fun everyoneContinuesTheChainOfSomeoneElse() {
        names.indices.forEach { text(it, 0, "frase de ${names[it]}") }
        // Cada uno dibuja la frase de la persona anterior.
        assertEquals("frase de D", game.view(0).getJSONObject("prompt").getString("text"))
        assertEquals("frase de A", game.view(1).getJSONObject("prompt").getString("text"))
        names.indices.forEach { draw(it, 1) }
        assertTrue(game.view(0).getJSONObject("prompt").has("strokes"))
        names.indices.forEach { text(it, 2, "veo ${names[it]}") }
        names.indices.forEach { draw(it, 3) }

        repeat(3) { game.act(0, JSONObject().put("next", true)) }
        val chain = game.view(2)
        assertEquals("A", chain.getString("owner"))
        assertEquals(names, chain.getJSONArray("entries").objects().map { it.getString("author") })
        repeat(12) { game.act(0, JSONObject().put("next", true)) }
        assertTrue(game.view(3).getBoolean("last"))
    }

    @Test
    fun ignoresActionsThatDoNotFit() {
        text(0, 0, "   ")
        text(0, 1, "adelantada")
        draw(0, 0)
        assertEquals(names, game.view(0).getJSONArray("waiting").strings())
        text(0, 0, "primera")
        text(0, 0, "segunda")
        assertTrue(game.view(0).getBoolean("done"))
        game.act(1, JSONObject().put("force", true))
        assertEquals(0, game.view(1).getInt("step"))
        game.act(0, JSONObject().put("force", true))
        assertEquals("primera", game.view(1).getJSONObject("prompt").getString("text"))

        listOf("[[1,2]]", "[[99,1,2,3,4]]", "[[1,1,2,3,5000]]", "[\"x\"]", "[[1,\"a\",2,3,4]]").forEach {
            game.act(0, JSONObject().put("step", 1).put("strokes", JSONArray(it)))
            assertFalse(it, game.view(0).optBoolean("done"))
        }
    }
}
