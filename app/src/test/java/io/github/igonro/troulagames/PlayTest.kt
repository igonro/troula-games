package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Base para jugar partidas completas desde la interfaz. Cada juego tiene su clase para que se prueben en paralelo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35], qualifiers = "es-w360dp-h720dp")
abstract class PlayTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    fun tap(text: String) = rule.onNodeWithText(text).performClick()
    fun scrollTo(text: String) = rule.onNodeWithText(text).performScrollTo()
    fun tapIcon(description: String) = rule.onNodeWithContentDescription(description).performClick()
    fun shows(text: String) = rule.onAllNodesWithText(text).onFirst().assertIsDisplayed()
    fun wait(seconds: Int) = rule.mainClock.advanceTimeBy(seconds * 1000L)
}
