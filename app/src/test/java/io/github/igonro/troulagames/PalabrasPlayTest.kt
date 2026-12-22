package io.github.igonro.troulagames

import org.junit.Test

class PalabrasPlayTest : PlayTest() {
    @Test
    fun palabras() {
        tap("Palabras prohibidas")
        tap("Jugar")
        repeat(2) { tapIcon("Reducir: Rondas") }
        tap("Jugar")

        shows("Equipo amarillo")
        tap("Empezar turno")
        tap("¡Acierto!")
        tap("¡Acierto!")
        tap("Pasar (3)")
        shows("Pasar (2)")
        rule.activityRule.scenario.recreate()
        shows("Pasar (2)")
        wait(61)
        shows("2 puntos")
        tap("Siguiente turno")

        shows("Equipo coral")
        tap("Empezar turno")
        tap("Infracción")
        wait(61)
        tap("Ver resultado")
        shows("¡Gana Equipo amarillo!")
        tap("Terminar")
        shows("Cómo se juega")
    }

    @Test
    fun asksBeforeLeavingAndPausesTheTimer() {
        tap("Palabras prohibidas")
        tap("Jugar")
        tap("Jugar")
        tap("Empezar turno")
        tapIcon("Volver")
        wait(120)
        tap("Seguir jugando")
        shows("Pasar (3)")
        tapIcon("Volver")
        tap("Salir")
        shows("Cómo se juega")
    }
}
