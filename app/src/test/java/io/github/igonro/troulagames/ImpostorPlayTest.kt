package io.github.igonro.troulagames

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
        tap("El impostor")
        tap("Jugar")
        tap("El espía")
        tap("Escribir nombres")
        rule.onNodeWithText("Jugador 1").performTextInput("Uxía")
        tap("Jugar")
        deal("Uxía", "Jugador 2", "Jugador 3", "Jugador 4")
        shows("Lugares posibles")
        tap("Soy el espía y sé dónde estamos")
        tap("Ha acertado")
        shows("¡Gana el impostor!")
        tap("Otra partida")
        shows("Modalidad")
    }

    @Test
    fun undercoverGameEndsAfterVoting() {
        tap("El impostor")
        tap("Jugar")
        tap("Encubierto")
        tapIcon("Reducir: Jugadores")
        tap("Jugar")
        deal("Jugador 1", "Jugador 2", "Jugador 3")
        tap("Votar")
        tap("Jugador 2")
        tap("Continuar")
        shows("Otra partida")
    }
}
