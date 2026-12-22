package io.github.igonro.troulagames

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Recorre todas las pantallas en la versión más antigua compatible y en una reciente. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35], qualifiers = "es-w360dp-h720dp")
class NavigationTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun tap(text: String) = rule.onNodeWithText(text).performClick()
    private fun back() = rule.onNodeWithContentDescription("Volver").performClick()
    private fun shows(text: String) = rule.onNodeWithText(text).assertIsDisplayed()

    @Test
    fun opensAGameAndComesBack() {
        tap("El impostor")
        shows("Cómo se juega")
        back()
        shows("¿A qué jugamos?")
    }

    @Test
    fun filtersGamesByDevices() {
        tap("Varios")
        rule.onNodeWithText("El impostor").assertDoesNotExist()
        shows("Teléfono escacharrado")
    }

    @Test
    fun filtersGamesByPlayers() {
        tap("2")
        rule.onNodeWithText("El impostor").assertDoesNotExist()
        shows("En la frente")
    }

    @Test
    fun opensBothConnectionFlows() {
        tap("Conectar móviles")
        rule.onNodeWithText("Tu nombre").performTextInput("Uxía")
        tap("Crear sala")
        shows("En la sala")
        shows("Uxía")
        back()
        tap("Salir")
        tap("Unirse a una sala")
        shows("Buscando salas…")
    }

    @Test
    fun keepsTheChosenThemeWhenRecreated() {
        rule.onNodeWithContentDescription("Ajustes").performClick()
        tap("Oscuro")
        rule.activityRule.scenario.recreate()
        rule.onNodeWithText("Oscuro").assertIsSelected()
    }
}
