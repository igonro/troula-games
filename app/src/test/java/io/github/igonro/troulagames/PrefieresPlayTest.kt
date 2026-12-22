package io.github.igonro.troulagames

import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Test

class PrefieresPlayTest : PlayTest() {
    @Test
    fun votesAndGoesToTheNextOne() {
        open("¿Qué prefieres?")
        rule.onAllNodesWithText("0 votos").onFirst().performClick()
        shows("1 voto")
        shows("Que empiece a defenderse la minoría.")
        tap("0 votos")
        shows("¡Empate! Convenced a alguien del otro bando.")
        rule.activityRule.scenario.recreate()
        shows("1 voto")
        tap("Siguiente dilema")
        shows("0 votos")
    }
}
