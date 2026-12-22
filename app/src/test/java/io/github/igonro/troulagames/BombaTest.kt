package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Test

class BombaTest {
    private val game = Bomba(BombaMode.LETTERS, listOf("Ana", "Leo", "Sol"), lives = listOf(1, 1, 2))

    @Test
    fun lastPlayerWithLivesWins() {
        val second = game.light("Frutas", 20).explode().loseLife(0)
        assertEquals(Bomba.Phase.READY, second.phase)
        assertEquals(listOf(1, 2), second.alive)
        assertEquals(Bomba.Phase.READY, second.loseLife(2).phase)
        val end = second.loseLife(2).loseLife(1)
        assertEquals(Bomba.Phase.END, end.phase)
        assertEquals(listOf(2), end.alive)
    }

    @Test
    fun lettersComeBackWhenAllHaveBeenUsed() {
        var state = game.light("Frutas", 20)
        "ABCDEFGILMNOPRST".forEach { state = state.useLetter(it) }
        assertEquals("ABCDEFGILMNOPRST", state.usedLetters)
        assertEquals("", state.useLetter('V').usedLetters)
    }
}
