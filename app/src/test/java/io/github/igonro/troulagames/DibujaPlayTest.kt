package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import org.junit.Test

class DibujaPlayTest : PlayTest() {
    @Test
    fun drawsAndGuesses() {
        open("Garabato")
        tap("Empezar partida")
        tap("Empezar turno")
        tap("Ocultar y dibujar")
        rule.onNodeWithContentDescription("Deshacer").assertIsNotEnabled()
        tapIcon("Rojo")
        rule.onNodeWithContentDescription("Dibujo").performTouchInput { swipeDown() }
        rule.activityRule.scenario.recreate()
        tapIcon("Deshacer")
        rule.onNodeWithContentDescription("Deshacer").assertIsNotEnabled()
        tap("¡Acierto!")
        shows("Ocultar y dibujar")
        wait(DIBUJA_SECONDS + 1)
        shows("1 punto en este turno")
    }
}
