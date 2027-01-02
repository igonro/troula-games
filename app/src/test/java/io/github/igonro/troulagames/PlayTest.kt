package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Base para jugar partidas completas desde la interfaz. Cada juego tiene su clase para que se prueben en paralelo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35], qualifiers = "es-w360dp-h720dp")
abstract class PlayTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /** Abre la preparación de una partida desde la pantalla de inicio. */
    fun open(game: String) {
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(game))
        tap(game)
        val onePhone = "Jugar con un solo móvil"
        tap(if (rule.onAllNodesWithText(onePhone).fetchSemanticsNodes().isEmpty()) "Jugar" else onePhone)
    }

    fun tap(text: String) = rule.onNodeWithText(text).performClick()
    fun scrollTo(text: String) = rule.onNodeWithText(text).performScrollTo()
    fun tapIcon(description: String) = rule.onNodeWithContentDescription(description).run {
        // Los de la barra de arriba no están en nada que se desplace.
        runCatching { performScrollTo() }
        performClick()
    }
    fun shows(text: String) = rule.onAllNodesWithText(text).onFirst().assertIsDisplayed()
    fun isShown(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    fun wait(seconds: Int) = rule.mainClock.advanceTimeBy(seconds * 1000L)
}
