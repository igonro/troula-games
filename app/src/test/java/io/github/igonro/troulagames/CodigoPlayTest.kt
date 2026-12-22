package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import org.junit.Test

class CodigoPlayTest : PlayTest() {
    @Test
    fun givesAClueAndPassesTheTurn() {
        open("Código secreto")
        tap("Empezar partida")
        tap("Soy la guía")
        tapIcon("Aumentar: Número de la pista")
        rule.activityRule.scenario.recreate()
        tap("Ocultar y adivinar")
        shows("Os quedan 3 intentos. Elegid una palabra.")
        rule.onNodeWithText("Descubrir").assertIsNotEnabled()
        tap("Plantarse")
        shows("Soy la guía")
    }

    @Test
    fun showsTheKeyOnAnotherPhone() {
        open("Código secreto")
        tap("Ver una clave")
        rule.onNodeWithText("Código de la partida").performTextInput("1234")
        rule.onNode(hasText("Empieza el equipo", substring = true)).assertExists()
        tap("Cerrar la clave")
        shows("Empezar partida")
    }
}
