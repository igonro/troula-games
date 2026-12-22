package io.github.igonro.troulagames

import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import org.junit.Test

class RondasPlayTest : PlayTest() {
    @Test
    fun playsThreeRoundsWithOwnWords() {
        tap("Tres rondas")
        tap("Jugar")
        tap("Las vuestras")
        tap("Jugar")
        repeat(8) {
            rule.onNodeWithText("Palabra, personaje, película…").performTextInput("palabra $it")
            tap("Añadir")
        }
        tap("Empezar con 8 palabras")
        repeat(3) {
            tap("Empezar turno")
            tap("Pasar")
            repeat(8) { tap("¡Acierto!") }
            shows("8 puntos")
            tap("Continuar")
        }
        shows("¡Gana Equipo amarillo!")
    }
}
