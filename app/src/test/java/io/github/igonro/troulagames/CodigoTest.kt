package io.github.igonro.troulagames

import io.github.igonro.troulagames.Codigo.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class CodigoTest {
    private val game = Codigo(1234, List(20) { "p$it" }, keyElsewhere = false)
    private val starts = game.key.starts

    private fun Codigo.reveal(color: CodeColor) = select(key.colors.indices.first { key.colors[it] == color && it !in open }).reveal()

    @Test
    fun theSameCodeAlwaysGivesTheSameKey() {
        assertEquals(codeKey(1234), codeKey(1234))
        assertNotEquals(codeKey(1234), codeKey(1235))
        val count = game.key.colors.groupingBy { it }.eachCount()
        assertEquals(mapOf(starts to 8, starts.rival to 7, CodeColor.NEUTRAL to 4, CodeColor.TRAP to 1), count)
    }

    @Test
    fun allowsOneGuessMoreThanTheClue() {
        val second = game.clue(1).reveal(starts)
        assertEquals(Phase.GUESS, second.phase)
        val end = second.reveal(starts)
        assertEquals(Phase.PASS, end.phase)
        assertEquals(starts.rival, end.team)
    }

    @Test
    fun aMistakeEndsTheTurnAndTheTrapLosesTheGame() {
        assertEquals(starts.rival, game.clue(3).reveal(CodeColor.NEUTRAL).team)
        assertEquals(starts.rival, game.clue(3).reveal(starts.rival).team)
        assertEquals(starts.rival, game.clue(3).reveal(CodeColor.TRAP).winner)
    }

    @Test
    fun winsTheTeamThatFindsAllItsWords() {
        var state = game.clue(8)
        repeat(8) { state = state.reveal(starts) }
        assertEquals(Phase.END, state.phase)
        assertEquals(starts, state.winner)
    }

    @Test
    fun canGiveTheVictoryToTheRival() {
        val rivalWords = game.key.colors.indices.filter { game.key.colors[it] == starts.rival }
        val almost = game.copy(open = rivalWords.drop(1).toSet()).clue(1)
        assertEquals(starts.rival, almost.reveal(starts.rival).winner)
    }
}
