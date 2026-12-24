package io.github.igonro.troulagames

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import org.junit.Test

class PistaPlayTest : PlayTest() {
    @Test
    fun hidesRepeatedCluesFromTheGuesser() {
        open("Pista única")
        tap("Empezar partida")
        shows("Adivina Jugador 1")
        tap("Jugador 1 no está mirando")
        listOf("xilófono", "Xilófonos", "zigzag").forEachIndexed { index, clue ->
            tap("Soy Jugador ${index + 2}")
            rule.onNodeWithText("Pista de una palabra").performTextInput(clue)
            tap("Listo")
        }
        shows("Revisad las pistas")
        tap("Enseñar a Jugador 1")
        tap("Soy Jugador 1")
        shows("zigzag")
        rule.onNodeWithText("xilófono").assertDoesNotExist()
        tap("Ha acertado")
        shows("Lleváis 1 acierto.")
        tap("Siguiente ronda")
        shows("Adivina Jugador 2")
    }
}
