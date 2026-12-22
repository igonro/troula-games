package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class RulesTest {
    private fun rules(game: Game) = rulesSections(RuntimeEnvironment.getApplication().resources.getStringArray(game.steps).toList())

    @Test
    fun everyGameExplainsItsBasics() = Game.entries.forEach { game ->
        val sections = rules(game)
        assertEquals("", sections.first().title)
        assertTrue(game.name, sections.all { it.steps.isNotEmpty() })
        assertTrue(game.name, sections.drop(1).all { it.title.isNotEmpty() })
    }

    @Test
    fun modesHaveTheirOwnSection() {
        assertEquals(listOf("", "Clásico", "Encubierto", "El espía", "Con un móvil", "Con un móvil por persona"), rules(Game.IMPOSTOR).map { it.title })
        assertEquals(listOf("", "Clásico", "Difícil"), rules(Game.PALABRAS).map { it.title })
    }
}
