package io.github.igonro.troulagames

import androidx.activity.compose.setContent
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los minijuegos del Modo Esmorga, jugados sueltos. */
class MinisPlayTest : PlayTest() {
    private var coins: List<Int>? = null

    /** Empieza el minijuego cuando ha caído en la casilla la segunda persona. */
    private fun play(game: Game, vararg names: String = arrayOf("Ana", "Leo", "Sol", "Uxía"), teams: Boolean = false) = rule.runOnUiThread {
        val party = Party(rule.activity.application)
        rule.activity.setContent {
            TroulaTheme(dark = false) { MiniGame(game, MiniPlay(party, names.toList(), 1, teams, onExit = {}) { coins = it }) }
        }
    }

    private fun assertCoins(vararg expected: Int) {
        rule.waitForIdle()
        assertEquals(expected.toList(), coins)
    }

    /** Si pillan a quien fingía, no adivina la palabra. */
    private fun finish() {
        repeat(3) {
            rule.waitForIdle()
            if (coins == null) tap(if (rule.onAllNodesWithText("Ha fallado").fetchSemanticsNodes().isEmpty()) "Continuar" else "Ha fallado")
        }
        rule.waitForIdle()
    }

    @Test
    fun explainsWords() {
        play(Game.PALABRAS)
        tap("Ana")
        tap("Pasar")
        tap("Sol")
        tap("Sol")
        tap("Quitar el último (3)")
        wait(46)
        assertCoins(1, 2, 1, 0)
    }

    @Test
    fun onlyTheTeamGuesses() {
        play(Game.PALABRAS, teams = true)
        rule.onNodeWithText("Ana").assertDoesNotExist()
        repeat(2) { tap("¡Ha acertado mi equipo!") }
        wait(46)
        assertCoins(0, 2, 0, 0)
    }

    @Test
    fun mimesWords() {
        play(Game.RONDAS)
        shows("Sin hablar ni hacer sonidos.")
        tap("Uxía")
        wait(46)
        assertCoins(0, 1, 0, 1)
    }

    @Test
    fun drawsWords() {
        play(Game.DIBUJA)
        tap("Ocultar y dibujar")
        rule.onNodeWithContentDescription("Dibujo").performTouchInput { swipeRight() }
        tap("Ana")
        // La siguiente palabra vuelve a ser secreta.
        shows("Ocultar y dibujar")
        wait(61)
        assertCoins(2, 2, 0, 0)
    }

    @Test
    fun guessesOnTheForehead() {
        play(Game.FRENTE)
        wait(5)
        repeat(2) { tap("¡Acierto!") }
        wait(46)
        shows("2 puntos")
        tap("Continuar")
        assertCoins(1, 2, 1, 1)
    }

    @Test
    fun guidesTheNeedle() {
        play(Game.SINTONIA)
        tap("Ocultar")
        shows("Decidid entre todos los demás y arrastrad la aguja. La guía no puede hablar ni hacer gestos.")
        tap("Ahí se queda")
        tap("Continuar")
        rule.waitForIdle()
        val points = coins!![1]
        assertCoins(points / 2, points, points / 2, points / 2)
    }

    @Test
    fun passesTheBomb() {
        play(Game.BOMBA)
        wait(46)
        tap("Sol")
        assertCoins(2, 2, -2, 2)
    }

    /** Los dilemas salen al azar, así que se toca por su posición: la primera opción va antes del botón de cambiar. */
    private fun tapFirstOption() =
        rule.onAllNodes(hasClickAction() and !hasContentDescription("Volver") and !hasContentDescription("Cómo se juega")).onFirst().performClick()

    @Test
    fun predictsTheMajority() {
        play(Game.PREFIERES)
        shows("Leo, toca lo que crees que va a elegir la mayoría.")
        tapFirstOption()
        // Los demás votan sin saber qué ha dicho.
        rule.onNodeWithText("Leo cree que ganará esta").assertDoesNotExist()
        tap("Ver qué ha dicho Leo")
        shows("Leo cree que ganará esta")
        tap("Ha acertado")
        assertCoins(0, 3, 0, 0)
    }

    @Test
    fun predictsTheOtherPerson() {
        play(Game.PREFIERES, "Ana", "Leo")
        shows("Leo, toca lo que crees que va a elegir Ana.")
        tapFirstOption()
        shows("Ana, di en voz alta con cuál te quedas.")
        tap("Ver qué ha dicho Leo")
        tap("Ha fallado")
        assertCoins(1, 0)
    }

    @Test
    fun answersThreeQuestions() {
        play(Game.PREGUNTAS, "Ana", "Leo")
        listOf("Ha acertado", "Ha fallado", "Ha acertado").forEach {
            shows("Responde Leo")
            tap("Ver la solución")
            tap(it)
        }
        assertCoins(0, 4)
    }

    @Test
    fun votesForTheImpostorOnce() {
        play(Game.IMPOSTOR, "Ana", "Leo", "Sol")
        listOf("Ana", "Leo", "Sol").forEach {
            tap("Soy $it")
            tap("Ocultar")
        }
        tap("Votar")
        tap("Ana")
        finish()
        assertTrue("$coins", coins == listOf(0, 3, 3) || coins == listOf(0, 5, 0) || coins == listOf(0, 0, 5))
    }

    @Test
    fun drawsWithAFakeArtist() {
        play(Game.ARTISTA)
        listOf("Ana", "Leo", "Sol", "Uxía").forEach {
            tap("Soy $it")
            tap("Ocultar")
        }
        repeat(4) {
            rule.onNodeWithContentDescription("Dibujo").performTouchInput { swipeRight() }
            tap("Listo")
        }
        tap("Ana")
        finish()
        assertTrue("$coins", coins == listOf(0, 3, 3, 3) || coins!!.sum() == 5)
    }

    @Test
    fun writesClues() {
        play(Game.PISTA)
        tap("Leo no está mirando")
        listOf("Sol", "Uxía", "Ana").forEachIndexed { index, name ->
            tap("Soy $name")
            rule.onNodeWithText("Pista de una palabra").performTextInput(listOf("xilófono", "zigzag", "kiwi")[index])
            tap("Listo")
        }
        tap("Enseñar a Leo")
        tap("Soy Leo")
        tap("Ha acertado")
        finish()
        assertCoins(1, 3, 1, 1)
    }
}
