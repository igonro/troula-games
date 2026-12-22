package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Test

class SintoniaTest {
    private val game = Sintonia(rounds = 1, scores = listOf(0, 0)).clue("frío: caliente", 40)

    @Test
    fun closerGuessesGiveMorePoints() {
        val points = listOf(40, 43, 44, 48, 32, 54, 55, 0).map { game.copy(guess = it).points }
        assertEquals(listOf(4, 4, 3, 3, 3, 2, 0, 0), points)
    }

    @Test
    fun rivalScoresWithTheRightSide() {
        val guessed = game.copy(guess = 50).lockGuess()
        assertEquals(Sintonia.Phase.BET, guessed.phase)
        assertEquals(listOf(2, 1), guessed.bet(right = false).endTurn().scores)
        assertEquals(listOf(2, 0), guessed.bet(right = true).endTurn().scores)
    }

    @Test
    fun rivalNeverScoresAgainstAPerfectGuess() {
        val guessed = game.copy(guess = 40)
        assertEquals(listOf(0, 0), listOf(true, false).map { guessed.bet(it).rivalPoints })
    }

    @Test
    fun cooperativeGameSkipsTheBet() {
        val coop = Sintonia(rounds = 1, scores = listOf(0)).clue("frío: caliente", 50)
        assertEquals(Sintonia.Phase.REVEAL, coop.lockGuess().phase)
        val end = coop.lockGuess().endTurn()
        assertEquals(listOf(4), end.scores)
        assertEquals(Sintonia.Phase.END, end.phase)
    }

    @Test
    fun dialGoesFromLeftToRight() {
        assertEquals(listOf(0, 25, 50, 100), listOf(-9f to 0f, -5f to 5f, 0f to 9f, 9f to -3f).map { (x, y) -> dialValue(x, y) })
    }
}
