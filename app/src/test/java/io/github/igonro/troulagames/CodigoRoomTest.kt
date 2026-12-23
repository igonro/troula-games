package io.github.igonro.troulagames

import io.github.igonro.troulagames.CodeColor.BLUE
import io.github.igonro.troulagames.CodeColor.RED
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
class CodigoRoomTest {
    private val room = CodigoRoom(List(5) { "J$it" }) { List(20) { "p$it" } }

    private fun send(player: Int, key: String, value: Any = true) = room.act(player, JSONObject().put(key, value))
    private fun phase() = room.view(0).getString("phase")
    private fun turn() = CodeColor.valueOf(room.view(0).getString("team"))
    private fun guide(team: CodeColor) = if (team == BLUE) 0 else 1
    private fun guesser(team: CodeColor) = guide(team) + 2
    private fun key() = room.view(0).getJSONArray("colors").strings().map(CodeColor::valueOf)

    private fun reveal(player: Int, word: Int) {
        send(player, "select", word)
        send(player, "reveal", word)
    }

    @Test
    fun playersChooseTeamAndGuide() {
        assertEquals(listOf("BLUE", "RED", "BLUE", "RED", "BLUE"), List(5) { room.view(it).getString("yourTeam") })
        send(4, "guide")
        assertEquals(listOf(false, true, false, false, true), List(5) { room.view(it).getBoolean("isGuide") })
        // Al irse el guía, la sustituye alguien de su equipo.
        send(4, "team", "RED")
        assertEquals(listOf(true, true, false, false, false), List(5) { room.view(it).getBoolean("isGuide") })
        send(2, "team", "RED")
        send(0, "start")
        assertEquals("TEAMS", phase())
        send(2, "team", "BLUE")
        send(1, "start")
        assertEquals("TEAMS", phase())
        send(0, "start")
        assertEquals("PASS", phase())
    }

    @Test
    fun onlyGuidesSeeTheKey() {
        send(0, "start")
        val hidden = List(20) { "" }
        listOf(2, 3, 4).forEach { assertEquals(hidden, room.view(it).getJSONArray("colors").strings()) }
        listOf(0, 1).forEach { assertFalse("" in room.view(it).getJSONArray("colors").strings()) }
    }

    @Test
    fun theTeamGuessesAfterTheClueOfItsGuide() {
        send(0, "start")
        val team = turn()
        val word = key().indexOf(team)
        send(guesser(team), "clue", 1)
        send(guide(team.rival), "clue", 1)
        assertEquals("PASS", phase())
        send(guide(team), "clue", 1)
        reveal(guide(team), word)
        reveal(guesser(team.rival), word)
        assertEquals(0, room.view(0).getJSONArray("open").length())
        // Otra persona del equipo ha cambiado la palabra elegida.
        send(guesser(team), "select", word)
        send(guesser(team), "reveal", word + 1)
        assertEquals(0, room.view(0).getJSONArray("open").length())
        send(guesser(team), "reveal", word)
        assertEquals(team.name, room.view(4).getJSONArray("colors").getString(word))
        send(guesser(team), "stop")
        assertEquals(team.rival, turn())
    }

    @Test
    fun theHostCanSkipATeamAndKeepsTheTeamsForARematch() {
        send(4, "team", "RED")
        send(0, "start")
        val team = turn()
        send(3, "skip", team.name)
        send(0, "skip", team.rival.name)
        assertEquals(team, turn())
        send(0, "skip", team.name)
        assertEquals(team.rival, turn())
        send(guide(team.rival), "clue", 1)
        reveal(guesser(team.rival), key().indexOf(CodeColor.TRAP))
        assertEquals(team.name, room.view(3).getString("winner"))
        assertTrue(room.view(3).getJSONArray("colors").strings().none(String::isEmpty))
        send(0, "again")
        assertEquals("TEAMS", phase())
        assertEquals(RED.name, room.view(4).getString("yourTeam"))
    }
}
