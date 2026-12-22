package io.github.igonro.troulagames

import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.time.Duration
import kotlin.concurrent.thread
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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

    /** Repite [ok] mientras llegan los mensajes de la red, que van en tiempo real. */
    private fun until(ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (!ok()) {
            check(System.currentTimeMillis() < end) { "No llega" }
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            rule.mainClock.advanceTimeBy(50)
        }
    }

    @Test
    fun keepsWhatWasWrittenAfterLosingTheConnection() {
        val view = """{"phase":"WRITE","round":1,"rounds":1,"letter":"A","categories":["Animal","Color","País","Verbo","Marca","Fruta"]}"""
        val state = """{"players":[{"name":"Ana","online":true},{"name":"Uxía","online":true}],"you":1,"match":1,"game":"CATEGORIAS","view":$view}"""
        ServerSocket(ROOM_PORT).use { server ->
            fun welcome() = server.accept().also {
                DataOutputStream(it.getOutputStream()).run {
                    writeInt(state.toByteArray().size)
                    write(state.toByteArray())
                }
            }
            tap("Conectar móviles")
            rule.onNodeWithText("Tu nombre").performTextInput("Uxía")
            tap("Unirse a una sala")
            rule.onNodeWithText("Dirección").performTextInput("127.0.0.1")
            rule.onNodeWithText("Entrar").performScrollTo().performClick()
            val first = welcome()
            until { rule.onAllNodesWithText("Animal").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Animal").performTextInput("Ardilla")
            first.close()
            until { rule.onAllNodesWithText("Animal").fetchSemanticsNodes().isEmpty() }
            var second: Socket? = null
            thread { second = welcome() }
            until { rule.onAllNodesWithText("Animal").fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("Ardilla").assertIsDisplayed()
            second?.close()
        }
    }
}
