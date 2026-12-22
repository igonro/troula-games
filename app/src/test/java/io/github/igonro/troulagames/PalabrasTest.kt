package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Test

class PalabrasTest {
    private val game = Palabras(PalabrasDeck.CLASSIC, seconds = 60, rounds = 2, scores = listOf(0, 0))

    @Test
    fun addsThePointsOfTheTurnToItsTeam() {
        val summary = game.start("a").resolve(Outcome.HIT, "b").resolve(Outcome.HIT, "c").resolve(Outcome.FOUL, "d").timeUp()
        assertEquals(1, summary.turnPoints)
        val next = summary.endTurn()
        assertEquals(listOf(1, 0), next.scores)
        assertEquals(1, next.team)
    }

    @Test
    fun countsTheLastCardWhenCorrected() {
        val summary = game.start("a").timeUp()
        assertEquals(listOf(Played("a", Outcome.PASS)), summary.played)
        val corrected = summary.correct(0)
        assertEquals(Outcome.FOUL, corrected.played[0].outcome)
        assertEquals(1, corrected.correct(0).turnPoints)
    }

    @Test
    fun limitsPassesPerTurn() {
        val turn = game.start("a").resolve(Outcome.PASS, "b").resolve(Outcome.PASS, "c")
        assertEquals(1, turn.passesLeft)
        assertEquals(3, turn.timeUp().endTurn().start("d").passesLeft)
    }

    @Test
    fun endsWhenAllTeamsHavePlayedTheirRounds() {
        var state = game
        repeat(3) { state = state.start("a").timeUp().endTurn() }
        assertEquals(Palabras.Phase.READY, state.phase)
        assertEquals(2, state.round)
        assertEquals(Palabras.Phase.END, state.start("a").timeUp().endTurn().phase)
    }
}
