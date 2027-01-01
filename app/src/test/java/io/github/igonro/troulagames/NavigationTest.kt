package io.github.igonro.troulagames

import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.core.net.toUri
import androidx.test.platform.app.InstrumentationRegistry
import java.io.DataOutputStream
import java.net.ServerSocket
import java.net.Socket
import java.time.Duration
import kotlin.concurrent.thread
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Recorre todas las pantallas en la versión más antigua compatible y en una reciente. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35], qualifiers = "es-w360dp-h720dp")
class NavigationTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun tap(text: String) = rule.onNodeWithText(text).performClick()
    private fun scrollTo(text: String) = rule.onNodeWithText(text).performScrollTo()
    /** En la portada solo existe lo que se ve. */
    private fun find(text: String) = rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(text))
    private fun back() = rule.onNodeWithContentDescription("Volver").performClick()
    private fun systemBack() = rule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
    private fun shows(text: String) = rule.onNodeWithText(text).assertIsDisplayed()

    @Test
    fun opensAGameAndComesBack() {
        tap("Torneo Troula")
        shows("Cómo se juega")
        back()
        shows("Competiciones")
    }

    @Test
    fun aCharacterLinkOpensIt() {
        val one = Character("Ana López", Avatar.of("Ana López"))
        fun open(link: String) = rule.activityRule.scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, Intent(Intent.ACTION_VIEW, link.toUri())) }
        open(one.link.dropLast(2))
        shows("Competiciones")
        open(one.link)
        shows("Ana López")
        tap("Guardar")
        shows("Guardado")
        rule.activityRule.scenario.recreate()
        shows("Ana López")
        back()
        shows("Competiciones")
    }

    @Test
    fun filtersGamesByDevices() {
        find("Varios")
        tap("Varios")
        rule.onNodeWithText("Censurados").assertDoesNotExist()
        find("Teléfono escacharrado")
    }

    @Test
    fun filtersGamesByPlayers() {
        find("2")
        tap("2")
        rule.onNodeWithText("El impostor").assertDoesNotExist()
        find("En la frente")
    }

    @Test
    fun filtersGamesByStyle() {
        find("Preguntas")
        tap("Preguntas")
        rule.onNodeWithText("Censurados").assertDoesNotExist()
        find("Sabelotodo")
    }

    @Test
    fun opensBothConnectionFlows() {
        tap("Conectar móviles")
        rule.onNodeWithText("Tu nombre").performTextInput("Uxía")
        tap("Crear sala")
        shows("Sala de Uxía")
        // Al volver, la sala sigue abierta y el inicio lo dice.
        back()
        shows("Competiciones")
        shows("Sala abierta · 1 persona")
        tap("Sala abierta · 1 persona")
        tap("1 jugador  ›")
        scrollTo("Cerrar la sala").performClick()
        rule.onAllNodesWithText("Cerrar la sala").onLast().performClick()
        tap("Conectar móviles")
        tap("Pegar enlace o dirección")
        shows("Enlace o dirección")
    }

    @Test
    fun anInvitationOnlyAsksForTheName() {
        val link = Intent(Intent.ACTION_VIEW, "troula://sala/abcdefghijklmnopqrst12".toUri())
        rule.activityRule.scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, link) }
        rule.onNodeWithText("Tu nombre").performTextInput("Uxía")
        tap("Entrar en la sala")
        shows("Entrando en la sala…")
    }

    @Test
    fun goingBackRejectsTheInvitationAndLeavesTheRoom() {
        val link = Intent(Intent.ACTION_VIEW, "troula://sala/abcdefghijklmnopqrst12".toUri())
        rule.activityRule.scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, link) }
        shows("Te han invitado a jugar")
        systemBack()
        tap("Conectar móviles")
        rule.onNodeWithText("Tu nombre").performTextInput("Uxía")
        shows("Crear sala")
        systemBack()
        // Con el nombre ya puesto, el enlace entra directamente.
        rule.activityRule.scenario.onActivity { InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, link) }
        shows("Entrando en la sala…")
        systemBack()
        tap("Conectar móviles")
        shows("Crear sala")
    }

    @Test
    fun ownServersAreHiddenInSettings() {
        rule.onNodeWithContentDescription("Ajustes").performClick()
        rule.onNodeWithText("Página web").assertDoesNotExist()
        scrollTo("Avanzado").performClick()
        scrollTo("Página web").performTextInput("mi servidor")
        scrollTo("Guardar y comprobar").performClick()
        scrollTo("La dirección no es válida. Escríbela como «juegos.example.com».")
        scrollTo("Página web").performTextReplacement("https://example.com/troula/")
        scrollTo("Restablecer").performClick()
        rule.onNodeWithText("https://example.com/troula/").assertDoesNotExist()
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

    /** Crea una sala desde la ficha de [game] y mete en ella a otras personas. */
    private fun host(game: String, vararg names: String, play: (List<GuestRoom>) -> Unit) {
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(game))
        tap(game)
        rule.onNode(hasText("Conectar móviles") or hasText("Jugar con un móvil por persona")).performClick()
        rule.onNodeWithText("Tu nombre").performTextInput("Ana")
        tap("Crear sala")
        until { rule.onAllNodesWithText("Seguir con $game").fetchSemanticsNodes().isNotEmpty() }
        val guests = mutableListOf<GuestRoom>()
        try {
            // De uno en uno, para que el orden sea siempre el mismo.
            names.forEach {
                guests += GuestRoom(LocalDialer("127.0.0.1"), Profile(it), it)
                until { guests.last().state != null }
            }
            // El juego ya está elegido.
            tap("Seguir con $game")
            tap("Jugar")
            if (Game.entries.first { rule.activity.getString(it.title) == game } in GamesWithSetup) tap("Empezar partida")
            until { guests.all { it.state?.view != null } }
            play(guests)
        } finally {
            guests.forEach(GuestRoom::close)
        }
    }

    private fun GuestRoom.send(key: String, value: Any = true) = act(JSONObject().put(key, value))
    private fun GuestRoom.phase() = state?.view?.getString("phase")

    /** Pulsa cuando lo que han hecho los demás ya ha llegado. */
    private fun tapWhenShown(text: String) {
        until { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithText(text).performScrollTo().performClick()
    }

    private fun tapButton(text: String) {
        until { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
        tap(text)
    }

    @Test
    fun playsImpostorWithOnePhoneEach() = host("El impostor", "Leo", "Uxía") { guests ->
        guests.forEach { it.send("done") }
        tapButton("Listo")
        until { rule.onAllNodesWithContentDescription("Ver mi carta").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Ver mi carta").performClick()
        tapButton("Votar")
        until { rule.onAllNodesWithContentDescription("Leo").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Leo").performClick()
        until { guests[0].phase() == "OUT" }
        assertEquals("Leo", guests[1].state?.view?.getString("name"))
        tapButton("Continuar")
        until { guests[0].phase() != "OUT" }
        // Si era el impostor, los demás dicen si ha adivinado la palabra.
        if (guests[0].phase() == "GUESS") tapButton("Ha fallado")
        tapButton("Otra partida")
        until { guests[0].phase() == "DEAL" }
    }

    @Test
    fun drawsWithOnePhoneEach() = host("Trazo sospechoso", "Leo", "Sol", "Uxía") { guests ->
        guests.forEach { it.send("done") }
        tapButton("Listo")
        until { rule.onAllNodesWithContentDescription("Dibujo").fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithContentDescription("Dibujo").performTouchInput { swipeRight() }
        until { guests[0].state?.view?.getJSONArray("draft")?.length() == 1 }
        tapButton("Listo")
        until { guests[0].state?.view?.getBoolean("draws") == true }
        // Leo repite el trazo del anfitrión con su color, que es el del segundo jugador.
        val stroke = strokesFromJson(guests[0].state!!.view!!.getJSONArray("strokes")).single()
        guests[0].send("done", strokesToJson(listOf(PenStroke(1, stroke.points))))
        until { guests[1].state?.view?.getBoolean("draws") == true }
        assertEquals(2, guests[1].state?.view?.getJSONArray("strokes")?.length())
    }

    @Test
    fun playsCodigoWithOnePhoneEach() = host("En clave", "Leo", "Sol", "Uxía") { guests ->
        tapWhenShown("Ir al equipo rojo")
        until { guests[1].state?.view?.getBoolean("isGuide") == true }
        tapWhenShown("Ir al equipo azul")
        tapWhenShown("Quiero ser el guía")
        tapButton("Empezar partida")
        until { guests[0].phase() == "PASS" }
        // Si empieza el otro equipo, da su pista y se planta.
        if (guests[0].state?.view?.getString("team") == "RED") {
            val (guide, mate) = listOf(guests[0], guests[2]).sortedByDescending { it.state?.view?.getBoolean("isGuide") == true }
            guide.send("clue", 1)
            until { mate.phase() == "GUESS" }
            mate.send("stop")
        }
        tapButton("Ya he dado la pista")
        until { guests[1].phase() == "GUESS" }
        guests[1].send("select", 0)
        until { guests[1].state?.view?.getInt("selected") == 0 }
        guests[1].send("reveal", 0)
        until { guests[0].state?.view?.getJSONArray("open")?.length() == 1 }
    }

    @Test
    fun playsEsmorgaWithOnePhoneEach() = host("Modo Esmorga", "Leo") { guests ->
        val guest = guests.single()
        fun phase() = guest.state?.view?.getJSONObject("state")?.getString("phase")
        // Empieza cualquiera. Si le toca a Leo, el anfitrión puede jugar por él.
        if (guest.state?.view?.getBoolean("acts") == true) tapButton("¿Leo no puede jugar? Hazlo en su lugar")
        tapButton("Tirar el dado")
        until { phase() == "MOVE" }
        until { phase() != "MOVE" }
    }

    @Test
    fun keepsWhatWasWrittenAfterLosingTheConnection() {
        val view = """{"phase":"WRITE","round":1,"rounds":1,"seconds":60,"letter":"A","categories":["Animal","Color","País","Verbo","Marca","Fruta"]}"""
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
            tap("Pegar enlace o dirección")
            rule.onNodeWithText("Enlace o dirección").performTextInput("http://127.0.0.1:$ROOM_PORT")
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
