package io.github.igonro.troulagames

import androidx.activity.compose.setContent
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los minijuegos del Modo Esmorga, jugados sueltos. */
class MinisPlayTest : PlayTest() {
    private var coins: List<Int>? = null

    /** Empieza el minijuego cuando ha caído en la casilla la segunda persona. Por equipos, después de Leo juega Sabela. */
    private fun play(game: Game, vararg names: String = arrayOf("Ana", "Leo", "Sabela", "Uxía"), teams: Boolean = false) = rule.runOnUiThread {
        val party = Party(rule.activity.application)
        rule.activity.setContent {
            TroulaTheme(dark = false) { MiniGame(game, MiniPlay(party, names.toList(), 1, names.indices.map { if (teams) it % 2 else it }, onExit = {}, speakers = if (teams) listOf(1, 2) else emptyList()) { coins = it }) }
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
        // Vigila una persona al azar, que no adivina.
        val watcher = listOf("Ana", "Sabela", "Uxía").single { rule.onAllNodesWithText("Vigila $it").fetchSemanticsNodes().isNotEmpty() }
        val (first, second) = listOf("Ana", "Sabela", "Uxía") - watcher
        tap("Empezar")
        rule.onNodeWithText(watcher).assertDoesNotExist()
        tap(first)
        tap("Pasar (3)")
        tap(second)
        tap(second)
        tap("Deshacer")
        tap("Infracción")
        shows("2 aciertos · $watcher vigila: 2")
        wait(46)
        rule.waitForIdle()
        assertEquals(mapOf("Leo" to 2, watcher to 2, first to 1, second to 1), listOf("Ana", "Leo", "Sabela", "Uxía").zip(coins!!).toMap())
    }

    @Test
    fun onlyTheTeamGuesses() {
        play(Game.PALABRAS, teams = true)
        tap("Empezar")
        rule.onNodeWithText("Ana").assertDoesNotExist()
        repeat(2) { tap("¡Ha acertado mi equipo!") }
        wait(46)
        // El otro equipo tiene la misma oportunidad.
        assertNull(coins)
        tap("Empezar")
        tap("¡Ha acertado mi equipo!")
        wait(46)
        tap("Continuar")
        assertCoins(1, 2, 1, 2)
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
        wait(91)
        assertCoins(2, 2, 0, 0)
    }

    @Test
    fun theTeamGivesCluesOnTheForehead() {
        play(Game.FRENTE, teams = true)
        listOf(2, 3).forEach { hits ->
            tap("Empezar")
            wait(5)
            repeat(hits) { tap("¡Acierto!") }
            wait(46)
            shows("$hits puntos")
            tap("Continuar")
        }
        tap("Continuar")
        assertCoins(3, 2, 3, 2)
    }

    @Test
    fun cluesGoAroundOnTheForehead() {
        play(Game.FRENTE)
        wait(5)
        shows("Pista de Sabela")
        tap("Pasar")
        shows("Pista de Uxía")
        wait(CLUE_SECONDS + 1)
        shows("Pista de Ana")
        tap("¡Acierto!")
        shows("¿Con la pista de quién ha acertado?")
        tap("Continuar")
        assertCoins(3, 3, 0, 0)
    }

    @Test
    fun wrongTiltsCanBeCorrected() {
        play(Game.FRENTE, "Ana", "Leo", "Sabela")
        wait(5)
        repeat(cluesFor(2)) { tap("Pasar") }
        tap("Sabela")
        tap("Continuar")
        assertCoins(0, 3, 3)
    }

    @Test
    fun guidesTheNeedle() {
        play(Game.SINTONIA, teams = true)
        repeat(2) {
            tap("Empezar")
            tap("Ocultar")
            tap("Ahí se queda")
            tap("Continuar")
        }
        tap("Continuar")
        rule.waitForIdle()
        assertCoins(coins!![0], coins!![1], coins!![0], coins!![1])
    }

    @Test
    fun passesTheBomb() {
        play(Game.BOMBA)
        wait(46)
        tap("Sabela")
        wait(46)
        tap("Ana")
        assertCoins(0, 4, 0, 4)
    }

    /** La primera opción es el primer botón con texto, sea cual sea el dilema. */
    private fun tapFirstOption() =
        rule.onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).onFirst().performClick()

    @Test
    fun guessesWhatSomeonePrefers() {
        play(Game.PREFIERES)
        shows("Leo, toca la que prefieres de verdad.")
        tapFirstOption()
        // Los demás responden sin saber qué ha elegido.
        rule.onNodeWithText("Leo prefiere esta").assertDoesNotExist()
        tap("Ver qué ha elegido Leo")
        shows("Leo prefiere esta")
        listOf("Ana", "Sabela", "Uxía", "Sabela").forEach(::tap)
        tap("Continuar")
        assertCoins(2, 3, 0, 2)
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
        play(Game.IMPOSTOR, "Ana", "Leo", "Sabela")
        listOf("Ana", "Leo", "Sabela").forEach {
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
        listOf("Ana", "Leo", "Sabela", "Uxía").forEach {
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
}
