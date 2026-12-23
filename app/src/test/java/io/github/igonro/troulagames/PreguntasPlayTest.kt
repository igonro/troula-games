package io.github.igonro.troulagames

import org.junit.Test

class PreguntasPlayTest : PlayTest() {
    @Test
    fun answersAloudByTurns() {
        open("Sabelotodo")
        repeat(2) { tapIcon("Reducir: Jugadores") }
        repeat(4) { tapIcon("Reducir: Preguntas por persona") }
        tap("Historia")
        tap("Empezar partida")
        shows("Responde Jugador 1")
        shows("Historia")
        tap("Ver la solución")
        rule.activityRule.scenario.recreate()
        tap("Ha acertado")
        shows("Responde Jugador 2")
        // Al acabarse el tiempo, la solución sale sola.
        wait(31)
        tap("Ha fallado")
        shows("¡Gana Jugador 1!")
        tap("Otra partida")
        shows("Jugadores")
    }
}
