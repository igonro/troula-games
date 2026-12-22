package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ArtistaTest {
    private val names = listOf("A", "B", "C", "D")
    private val game = Artista(names, fakes = setOf(2), "Animales", "Gato", laps = 2)

    @Test
    fun everyoneDrawsTheAgreedStrokes() {
        var state = game
        repeat(4) { state = state.hideAndPass() }
        assertEquals(Artista.Phase.DRAW, state.phase)
        repeat(7) {
            assertEquals(it % 4, state.player)
            state = state.copy(draft = PenStroke(state.player, floatArrayOf(0f, 0f))).confirmStroke()
        }
        assertEquals(Artista.Phase.DRAW, state.phase)
        assertEquals(Artista.Phase.VOTE, state.copy(draft = PenStroke(3, floatArrayOf(0f, 0f))).confirmStroke().phase)
    }

    @Test
    fun fakeWinsIfAnInnocentIsAccusedOrGuessesTheDrawing() {
        assertTrue(game.accuse(0).fakesWin)
        assertEquals(Artista.Phase.GUESS, game.accuse(2).phase)
        assertTrue(game.accuse(2).guess(true).fakesWin)
        assertFalse(game.accuse(2).guess(false).fakesWin)
    }
}
