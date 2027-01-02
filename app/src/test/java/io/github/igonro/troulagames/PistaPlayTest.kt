package io.github.igonro.troulagames

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import org.junit.Test

class PistaPlayTest : PlayTest() {
    @Test
    fun hidesRepeatedCluesFromTheGuesser() {
        open("Pista única")
        tap("Empezar partida")
        // Empieza cualquiera y se sigue según se sientan.
        val first = (1..4).single { isShown("Adivina Jugador $it") }
        fun seat(steps: Int) = (first - 1 + steps) % 4 + 1
        tap("Jugador $first no está mirando")
        listOf("xilófono", "Xilófonos", "zigzag").forEachIndexed { index, clue ->
            tap("Soy Jugador ${seat(index + 1)}")
            rule.onNodeWithText("Pista de una palabra").performTextInput(clue)
            tap("Listo")
        }
        shows("Revisad las pistas")
        tap("Enseñar a Jugador $first")
        tap("Soy Jugador $first")
        shows("zigzag")
        rule.onNodeWithText("xilófono").assertDoesNotExist()
        tap("Ha acertado")
        shows("Lleváis 1 acierto.")
        tap("Siguiente ronda")
        shows("Adivina Jugador ${seat(1)}")
    }
}
