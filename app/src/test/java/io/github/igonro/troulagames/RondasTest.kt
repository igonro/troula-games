package io.github.igonro.troulagames

import io.github.igonro.troulagames.Rondas.Phase
import org.junit.Assert.assertEquals
import org.junit.Test

class RondasTest {
    private val deck = listOf("a", "b", "c")
    private val game = Rondas(seconds = 30, rounds = 3, deck, scores = listOf(0, 0), pile = deck)

    @Test
    fun missedCardsStayForTheNextTeam() {
        val next = game.start().hit().pass().timeUp().endTurn()
        assertEquals(setOf("b", "c"), next.pile.toSet())
        assertEquals(listOf(1, 0), next.scores)
        assertEquals(1, next.team)
        assertEquals(0, next.round)
    }

    @Test
    fun correctingTheLastCardRemovesIt() {
        val next = game.start().hit().timeUp().correct(1).endTurn()
        assertEquals(listOf("c"), next.pile)
        assertEquals(listOf(2, 0), next.scores)
    }

    @Test
    fun correctingAHitReturnsTheCardToThePile() {
        val summary = game.start().hit().hit().hit()
        assertEquals(Phase.SUMMARY, summary.phase)
        val next = summary.correct(0).endTurn()
        assertEquals(listOf("a"), next.pile)
        assertEquals(0, next.round)
    }

    @Test
    fun reusesTheWholeDeckInEveryRound() {
        var state = game
        repeat(3) { round ->
            assertEquals(round, state.round)
            assertEquals(deck.toSet(), state.pile.toSet())
            state = state.start().hit().hit().hit().endTurn()
        }
        assertEquals(Phase.END, state.phase)
        assertEquals(listOf(6, 3), state.scores)
    }
}
