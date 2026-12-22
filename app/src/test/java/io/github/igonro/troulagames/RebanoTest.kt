package io.github.igonro.troulagames

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RebanoTest {
    private val names = listOf("A", "B", "C", "D")
    private val game = RebanoRoom(names) { "Di una fruta" }

    private fun answer(vararg answers: String) = answers.forEachIndexed { player, it -> game.act(player, JSONObject().put("answer", it)) }
    private fun next() = game.act(0, JSONObject().put("next", true))
    private fun points() = game.view(0).getJSONArray("scores").objects().map { it.getInt("points") }

    @Test
    fun majorityScoresAndTheLonelyOneIsTheBlackSheep() {
        answer("Pera", "peras", "La pera", "kiwi")
        next()
        assertEquals(listOf(1, 1, 1, 0), points())
        assertEquals("D", game.view(0).getString("blackSheep"))
    }

    @Test
    fun nobodyScoresInATie() {
        answer("pera", "pera", "kiwi", "kiwi")
        next()
        assertEquals(listOf(0, 0, 0, 0), points())
        assertEquals("", game.view(0).getString("blackSheep"))
    }

    @Test
    fun hostCanMergeEquivalentAnswers() {
        answer("mandarina", "clementina", "kiwi", "clementina")
        game.act(1, JSONObject().put("merge", JSONArray(listOf(0, 1)))) // Solo puede el anfitrión.
        assertEquals(3, game.view(0).getJSONArray("groups").length())
        game.act(0, JSONObject().put("merge", JSONArray(listOf(0, 1))))
        assertEquals("Clementina / Mandarina", game.view(0).getJSONArray("groups").getJSONObject(0).getString("text"))
        next()
        assertEquals(listOf(1, 1, 0, 1), points())
    }

    @Test
    fun theBlackSheepCannotWin() {
        answer("kiwi", "pera", "pera", "pera")
        repeat(2) { next() }
        // A coincide cada vez con otra persona. Las otras dos responden cosas distintas, así que nadie se queda solo.
        repeat(8) { round ->
            val partner = 1 + round % 3
            answer("pera", *Array(3) { if (it + 1 == partner) "pera" else "fruta ${it}x" })
            next()
            if (round < 7) next()
        }
        assertEquals(8, points()[0])
        assertEquals("", game.view(0).getString("winner"))
        next()
        answer("pera", "pera", "pera", "uva")
        next()
        assertEquals("A", game.view(0).getString("winner"))
        next()
        assertEquals("END", game.view(2).getString("phase"))
    }
}
