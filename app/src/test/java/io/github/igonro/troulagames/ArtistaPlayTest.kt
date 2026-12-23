package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import org.junit.Test

class ArtistaPlayTest : PlayTest() {
    private fun draw() = rule.onNodeWithContentDescription("Dibujo").performTouchInput { swipeRight() }

    @Test
    fun drawsAndVotes() {
        open("Trazo sospechoso")
        tapIcon("Reducir: Trazos por persona")
        tap("Empezar partida")
        repeat(4) {
            tap("Soy Jugador ${it + 1}")
            tap("Ocultar")
        }
        rule.onNodeWithText("Listo").assertIsNotEnabled()
        draw()
        tap("Deshacer")
        rule.onNodeWithText("Listo").assertIsNotEnabled()
        repeat(2) {
            draw()
            tap("Listo")
        }
        rule.activityRule.scenario.recreate()
        shows("Jugador 3")
        repeat(2) {
            draw()
            tap("Listo")
        }
        shows("¿Quién es?")
    }
}
