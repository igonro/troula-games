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
        // Empieza cualquiera de los dos.
        val (first, second) = if (isShown("Responde Jugador 1")) 1 to 2 else 2 to 1
        shows("Responde Jugador $first")
        shows("Historia")
        tap("Ver la solución")
        rule.activityRule.scenario.recreate()
        tap("Ha acertado")
        shows("Responde Jugador $second")
        // Al acabarse el tiempo, la solución sale sola.
        wait(31)
        tap("Ha fallado")
        shows("¡Gana Jugador $first!")
        tap("Otra partida")
        shows("Jugadores")
    }
}
