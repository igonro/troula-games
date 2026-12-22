package io.github.igonro.troulagames

import io.github.igonro.troulagames.Impostor.Phase
import io.github.igonro.troulagames.ImpostorRole.BLANK
import io.github.igonro.troulagames.ImpostorRole.INNOCENT
import io.github.igonro.troulagames.ImpostorRole.UNDERCOVER
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImpostorTest {
    private fun game(vararg roles: ImpostorRole, mode: ImpostorMode = ImpostorMode.CLASSIC) =
        Impostor(mode, roles.indices.map { "J$it" }, roles.toList(), "playa", "piscina", "", 0, Phase.VOTE)

    @Test
    fun dealsTheRequestedRoles() {
        fun roles(mode: ImpostorMode, impostors: Int) = dealImpostorRoles(mode, 7, impostors).groupingBy { it }.eachCount()
        assertEquals(mapOf(INNOCENT to 5, BLANK to 2), roles(ImpostorMode.CLASSIC, 2))
        assertEquals(mapOf(INNOCENT to 6, UNDERCOVER to 1), roles(ImpostorMode.UNDERCOVER, 1))
        assertEquals(mapOf(INNOCENT to 6, BLANK to 1), roles(ImpostorMode.SPY, 1))
    }

    @Test
    fun impostorsAreNeverTheMajority() = assertEquals(listOf(1, 1, 2, 9), listOf(3, 4, 5, 20).map(::maxImpostors))

    @Test
    fun everyoneSeesTheirWordBeforeTalking() {
        var state = game(INNOCENT, INNOCENT, BLANK).copy(phase = Phase.DEAL)
        repeat(2) { state = state.hideAndPass() }
        assertEquals(Phase.DEAL, state.phase)
        assertEquals(Phase.TALK, state.hideAndPass().phase)
    }

    @Test
    fun caughtImpostorCanStillWinByGuessing() {
        val caught = game(INNOCENT, INNOCENT, BLANK).eliminate(2).afterElimination()
        assertEquals(Phase.GUESS, caught.phase)
        assertFalse(caught.guess(true).groupWins)
        assertTrue(caught.guess(false).groupWins)
    }

    @Test
    fun impostorWinsWhenThereAreNotEnoughInnocents() {
        val first = game(INNOCENT, INNOCENT, INNOCENT, UNDERCOVER).eliminate(0).afterElimination()
        assertEquals(Phase.TALK, first.phase)
        val second = first.eliminate(1).afterElimination()
        assertEquals(Phase.END, second.phase)
        assertFalse(second.groupWins)
    }

    @Test
    fun undercoverIsCaughtWithoutGuessing() {
        val end = game(INNOCENT, INNOCENT, UNDERCOVER).eliminate(2).afterElimination()
        assertEquals(Phase.END, end.phase)
        assertTrue(end.groupWins)
    }

    @Test
    fun spyGameHasASingleVote() {
        val spyGame = game(INNOCENT, INNOCENT, INNOCENT, INNOCENT, BLANK, mode = ImpostorMode.SPY)
        val caught = spyGame.eliminate(4).afterElimination()
        assertEquals(Phase.END, caught.phase)
        assertTrue(caught.groupWins)
        val wrong = spyGame.eliminate(0).afterElimination()
        assertEquals(Phase.END, wrong.phase)
        assertFalse(wrong.groupWins)
    }

    @Test
    fun spyGameCannotGoOnTalkingWithoutTime() {
        val game = game(INNOCENT, INNOCENT, BLANK, mode = ImpostorMode.SPY)
        assertEquals(Phase.TALK, game.resume().phase)
        assertEquals(Phase.VOTE, game.endTalk().phase)
        assertEquals(Phase.VOTE, game.endTalk().copy(phase = Phase.GUESS).resume().phase)
    }

    @Test
    fun spyLosesIfTheGuessIsWrong() {
        val end = game(INNOCENT, INNOCENT, BLANK, mode = ImpostorMode.SPY).guess(false)
        assertEquals(Phase.END, end.phase)
        assertTrue(end.groupWins)
    }
}
