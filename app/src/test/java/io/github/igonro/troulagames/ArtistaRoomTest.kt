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
    fun everyoneSeesTheStrokeBeforeItIsConfirmed() {
        ready()
        send(0, "draft", stroke(0))
        assertEquals(1, size("draft"))
        send(0, "draft", JSONArray())
        assertEquals(0, size("draft"))
        send(0, "done", JSONArray())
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
        send(0, "skip", 1)
        send(2, "done", stroke(2))
        send(3, "done", stroke(3))
        assertEquals("VOTE", phase())
        assertEquals(3, size("strokes"))
        send(1, "target", 2)
        assertEquals("VOTE", phase())
        send(0, "target", 2)
        send(2, "hit", true)
        assertEquals("GUESS", phase())
        send(3, "hit", true)
        assertTrue(room.view(1).getBoolean("fakesWin"))
    }
}
