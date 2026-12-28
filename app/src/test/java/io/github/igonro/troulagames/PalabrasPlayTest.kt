package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import org.junit.Test

class PalabrasPlayTest : PlayTest() {
    @Test
    fun palabras() {
        open("Censurados")
        repeat(2) { tapIcon("Reducir: Rondas") }
        tap("Empezar partida")

        shows("Equipo azul")
        tap("Empezar turno")
        tap("¡Acierto!")
        tap("¡Acierto!")
        // El equipo también se ve durante el turno.
        shows("Equipo azul")
        tap("Pasar (3)")
        shows("Pasar (2)")
        rule.activityRule.scenario.recreate()
        shows("Pasar (2)")
        wait(61)
        shows("2 puntos en este turno")
        tap("Siguiente turno")

        shows("Equipo rojo")
        tap("Empezar turno")
        tap("Infracción")
        wait(61)
        tap("Ver resultado")
        shows("¡Gana el equipo azul!")
        tap("Terminar")
        shows("Cómo se juega")
    }

    @Test
    fun turnsCanLastAnyTimeBetweenFiveSecondsAndFiveMinutes() {
        open("Censurados")
        tap("Otro")
        val field = rule.onNodeWithText("Segundos por turno")
        field.performTextReplacement("4")
        rule.onNodeWithText("Empezar partida").assertIsNotEnabled()
        field.performTextReplacement("301")
        rule.onNodeWithText("Empezar partida").assertIsNotEnabled()
        field.performTextReplacement("5")
        tap("Empezar partida")
        tap("Empezar turno")
        tap("¡Acierto!")
        wait(6)
        shows("1 punto en este turno")
    }

    @Test
    fun readingTheRulesPausesTheTimer() {
        open("Censurados")
        tap("Empezar partida")
        tap("Empezar turno")
        tapIcon("Más opciones")
        tap("Cómo se juega")
        wait(120)
        tap("Cerrar")
        shows("Pasar (3)")
    }

    @Test
    fun asksBeforeLeavingAndPausesTheTimer() {
        open("Censurados")
        tap("Empezar partida")
        tap("Empezar turno")
        tapIcon("Salir")
        wait(120)
        tap("Seguir jugando")
        shows("Pasar (3)")
        tapIcon("Salir")
        tap("Salir")
        shows("Cómo se juega")
    }
}
