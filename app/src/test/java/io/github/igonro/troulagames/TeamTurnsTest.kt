package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Test

class TeamTurnsTest {
    private val game = TeamTurns(seconds = 60, rounds = 2, scores = listOf(0, 0))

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
        val corrected = summary.correct(0, Outcome.entries)
        assertEquals(Outcome.FOUL, corrected.played[0].outcome)
        assertEquals(1, corrected.correct(0, Outcome.entries).turnPoints)
    }

    @Test
    fun endsWhenAllTeamsHavePlayedTheirRounds() {
        var state = game
        repeat(3) { state = state.start("a").timeUp().endTurn() }
        assertEquals(TeamTurns.Phase.READY, state.phase)
        assertEquals(2, state.round)
        assertEquals(TeamTurns.Phase.END, state.start("a").timeUp().endTurn().phase)
    }
}
