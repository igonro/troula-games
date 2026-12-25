package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import org.junit.Test

class ImpostorPlayTest : PlayTest() {
    private fun deal(vararg players: String) = players.forEach {
        shows(it)
        tap("Soy $it")
        tap("Ocultar")
    }

    @Test
    fun spyGuessesThePlace() {
        open("El impostor")
        tap("El espía")
        tap("Escribir nombres")
        rule.onNodeWithText("Jugador 1").performTextInput("Uxía")
        tap("Empezar partida")
        deal("Uxía", "Jugador 2", "Jugador 3", "Jugador 4")
        shows("Estáis en uno de estos lugares")
        wait(61)
        tap("El espía se arriesga a decir el lugar")
        // La cuenta atrás se detiene y no se pierde.
        wait(600)
        tap("Seguir hablando")
        rule.onNodeWithContentDescription("Quedan 299 segundos").assertIsDisplayed()
        tap("El espía se arriesga a decir el lugar")
        tap("Ha acertado")
        shows("¡Gana el espía!")
        tap("Otra partida")
        shows("Modalidad")
    }

    @Test
    fun spyWinsIfNobodyAgreesInTime() {
        open("El impostor")
        tap("El espía")
        tap("Empezar partida")
        deal("Jugador 1", "Jugador 2", "Jugador 3", "Jugador 4")
        wait(361)
        tap("No hay acuerdo: gana el espía")
        shows("¡Gana el espía!")
    }

    @Test
    fun undercoverGameEndsAfterVoting() {
        open("El impostor")
        tap("Encubierto")
        tapIcon("Reducir: Jugadores")
        tap("Empezar partida")
        deal("Jugador 1", "Jugador 2", "Jugador 3")
        tap("Votar")
        tap("Jugador 2")
        tap("Continuar")
        shows("Otra partida")
    }
}
