package io.github.igonro.troulagames

import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import org.junit.Test

class SintoniaPlayTest : PlayTest() {
    @Test
    fun playsARoundWithTeams() {
        open("Sintonía")
        tapIcon("Aumentar: Equipos")
        repeat(4) { tapIcon("Reducir: Rondas") }
        tap("Empezar partida")
        repeat(2) {
            tap("Ver el objetivo")
            tap("Cambiar de escala")
            tap("Ocultar")
            val dial = rule.onNodeWithContentDescription("Posición de la aguja")
            dial.assertRangeInfoEquals(ProgressBarRangeInfo(50f, 0f..100f))
            dial.performTouchInput { swipe(topCenter, bottomRight) }
            dial.assertRangeInfoEquals(ProgressBarRangeInfo(100f, 0f..100f))
            tap("Ahí se queda")
            tap("Izquierda")
            if (it == 0) tap("Siguiente turno") else tap("Ver resultado")
        }
        shows("Otra partida")
    }
}
