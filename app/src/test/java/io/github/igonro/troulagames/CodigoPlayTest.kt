package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import org.junit.Test

class CodigoPlayTest : PlayTest() {
    @Test
    fun givesAClueAndPassesTheTurn() {
        open("En clave")
        tap("Empezar partida")
        tap("Soy el guía")
        tapIcon("Aumentar: Número de la pista")
        rule.activityRule.scenario.recreate()
        tap("Ocultar y adivinar")
        shows("Os quedan 3 intentos. Elegid una palabra.")
        rule.onNodeWithText("Descubrir").assertIsNotEnabled()
        tap("Plantarse")
        shows("Soy el guía")
    }

    @Test
    fun showsTheKeyOnAnotherPhone() {
        open("En clave")
        tap("Ver la clave de otro móvil")
        rule.onNodeWithText("Código de la partida").performTextInput("1234")
        rule.onNode(hasText("Empieza el equipo", substring = true)).assertExists()
        tap("Cerrar la clave")
        shows("Empezar partida")
    }
}
