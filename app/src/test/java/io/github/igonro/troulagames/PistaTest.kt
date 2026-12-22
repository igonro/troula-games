package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PistaTest {
    @Test
    fun similarWordsAreTheSame() {
        val same = listOf("Camión" to "camiones", "coche" to "Coches", "el  Sol" to "sol", "¡Rey!" to "reyes", "niños" to "niño", "luna" to "lunas")
        same.forEach { (a, b) -> assertEquals(normalized(a), normalized(b)) }
        val different = listOf("caña" to "cana", "casa" to "caso", "perro" to "perra", "la" to "el")
        different.forEach { (a, b) -> assertNotEquals(normalized(a), normalized(b)) }
    }

    @Test
    fun discardsEveryCopyOfARepeatedClue() {
        val clues = listOf("Rey", "muralla", "reyes", "princesa").mapIndexed { i, it -> Clue(i, it) }
        assertEquals(listOf(false, true, false, true), discardRepeated(clues).map { it.valid })
    }

    @Test
    fun rejectsCluesThatGiveTheWordAway() {
        assertNull(clueError("rey", "Castillo"))
        assertEquals(R.string.pista_one_word, clueError("muy alto", "Castillo"))
        assertEquals(R.string.pista_same_word, clueError("castillos", "Castillo"))
        assertEquals(R.string.pista_same_word, clueError("dientes", "Cepillo de dientes"))
    }

    @Test
    fun everyoneButTheGuesserWrites() {
        val game = Pista(listOf("A", "B", "C", "D"), rounds = 2, round = 1)
        assertEquals(1, game.guesser)
        assertEquals(listOf(2, 3, 0), game.writers)
        assertEquals(listOf(1, 1, 2, 2), Pista(listOf("A", "B", "C"), rounds = 1).writers)
    }

    @Test
    fun countsHitsUntilTheLastRound() {
        val game = Pista(listOf("A", "B", "C", "D"), rounds = 2).start("Castillo").write("rey").write("reina").write("Rey")
        assertEquals(Pista.Phase.REVIEW, game.phase)
        assertEquals(listOf("reina"), game.clues.filter { it.valid }.map { it.text })
        val second = game.result(true).next()
        assertEquals(Pista.Phase.READY, second.phase)
        val end = second.result(false).next()
        assertEquals(Pista.Phase.END, end.phase)
        assertEquals(1, end.hits)
    }

    @Test
    fun withThreePeopleEachOneWritesBothCluesInARow() {
        var game = Pista(listOf("A", "B", "C"), rounds = 1).start("sol").copy(revealed = true)
        game = game.write("luz")
        // Sigue la misma persona, así que no hay que pasar el móvil.
        assertEquals(1 to true, game.writer to game.revealed)
        game = game.write("día")
        assertEquals(2 to false, game.writer to game.revealed)
    }
}
