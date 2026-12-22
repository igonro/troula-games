package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import org.junit.Test

class BombaPlayTest : PlayTest() {
    @Test
    fun explodesUntilOnePlayerIsLeft() {
        open("La bomba")
        tap("Letras")
        tap("Corta")
        repeat(2) { tapIcon("Reducir: Vidas") }
        repeat(2) { tapIcon("Reducir: Jugadores") }
        tap("Empezar partida")
        tap("Encender la mecha")
        tap("A")
        rule.onNodeWithText("A").assertIsNotEnabled()
        wait(31)
        shows("¡BUM!")
        tap("Jugador 2")
        shows("¡Gana Jugador 1!")
    }
}
