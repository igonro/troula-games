package io.github.igonro.troulagames

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Test

class AldeaPlayTest : PlayTest() {
    private fun exists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun playsANightAndVotes() {
        open("La aldea")
        tap("Empezar partida")
        repeat(5) {
            tap("Soy Jugador ${it + 1}")
            tap("Ocultar")
        }
        shows("Dejad el móvil en el centro. Se hace de noche. Cerrad todos los ojos.")
        wait(10)
        // Lobos, vidente y médico están vivos la primera noche y eligen a la primera persona posible.
        repeat(3) {
            val target = (1..5).first { exists("Jugador $it") }
            rule.onNodeWithText("Jugador $target").performScrollTo().performClick()
            rule.onNode(hasText("Listo") and isEnabled()).performClick()
            wait(6)
        }
        shows("Se hace de día.")
        tap("Continuar")
        if (exists("Votar")) {
            tap("Votar")
            tap("A nadie")
            shows("Dejad el móvil en el centro. Se hace de noche. Cerrad todos los ojos.")
        }
    }
}
