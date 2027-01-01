package io.github.igonro.troulagames

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.View
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import java.time.Duration
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/*
 * Capturas de la aplicación sin móvil ni emulador, para las propuestas visuales. No son pruebas: solo se ejecutan con
 * .agents/skills/propuesta-visual/scripts/capturas.sh, que pone estas variables.
 */

private fun variable(name: String) = System.getenv("CAPTURAS$name").orEmpty()

/** La carpeta del informe. Aquí se guardan también las partidas, para que el antes y el después enseñen el mismo momento. */
private val Report get() = File(variable(""))
private val States get() = File(Report, "estados")
private val Light = variable("_TEMA") == "claro"

/** MENU, FICHA, DADOS, DADOS/07… Vacío: todo. */
private val Wanted = variable("_SOLO").split(',').filter(String::isNotEmpty)

private fun wanted(shot: String) = Wanted.isEmpty() || Wanted.any { shot == it || shot.startsWith("$it/") }
private fun wantedGroup(group: String) = Wanted.isEmpty() || Wanted.any { it.substringBefore('/') == group }

private val People = listOf("Uxía", "Brais", "Carme", "Iago", "Sabela", "Antón", "Noa", "Xurxo", "Marta", "Leo")

private fun looks(context: Context) = exampleCharacters(context).let { all -> People.mapIndexed { i, name -> name to all[i % all.size].look }.toMap() }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "es-w360dp-h640dp-xhdpi")
abstract class Capturas {
    init {
        val app = RuntimeEnvironment.getApplication()
        variable("_PANTALLA").split('x').takeIf { it.size == 2 }?.let { (width, height) -> RuntimeEnvironment.setQualifiers("+w${width}dp-h${height}dp") }
        variable("_LETRA").toFloatOrNull()?.let(RuntimeEnvironment::setFontScale)
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit()
            .putInt("theme", if (Light) 1 else 2).putString("player_name", People[0]).putString("avatar", looks(app).getValue(People[0]).code)
            .putString("players", People.take(4).joinToString("\n")).putBoolean("sound", false).putBoolean("music", false).commit()
    }

    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    /** Todas las ventanas que se ven, una encima de otra. */
    fun save(name: String) = rule.runOnUiThread {
        if (!wanted(name)) return@runOnUiThread
        val manager = Class.forName("android.view.WindowManagerGlobal").getMethod("getInstance").invoke(null)!!
        @Suppress("UNCHECKED_CAST") val views = (manager.javaClass.getDeclaredField("mViews").apply { isAccessible = true }.get(manager) as List<View>).toList()
        val main = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(main.width, main.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        views.filter { it.isAttachedToWindow && it.isShown }.forEach { view ->
            val params = view.layoutParams as? WindowManager.LayoutParams
            if (view !== main && params != null && params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) canvas.drawColor(Color.argb((params.dimAmount * 255).toInt(), 0, 0, 0))
            val at = IntArray(2).also(view::getLocationOnScreen)
            // Los avisos salen centrados, pero aquí dicen que están en la esquina.
            val centred = view !== main && at.all { it == 0 }
            canvas.save()
            canvas.translate(if (centred) (main.width - view.width) / 2f else at[0].toFloat(), if (centred) (main.height - view.height) / 2f else at[1].toFloat())
            view.draw(canvas)
            canvas.restore()
        }
        val file = File(Report, "img/${variable("_NOMBRE")}/$name.png").apply { parentFile!!.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Enseña algo suelto, sin pasar por el inicio. */
    fun show(party: Party, content: @Composable () -> Unit) = rule.runOnUiThread {
        val portraits = looks(rule.activity).mapValues { Portrait(it.value, null) }
        rule.activity.setContent {
            TroulaTheme(dark = !Light) {
                CompositionLocalProvider(LocalSettings provides party.settings, LocalPortraits provides portraits, LocalReducedMotion provides false) {
                    Surface(color = MaterialTheme.colorScheme.background, content = content)
                }
            }
        }
    }

    /** Si un paso falla, se avisa y se sigue con el resto. */
    fun step(name: String, block: () -> Unit) {
        if (wantedGroup(name.substringBefore('/'))) runCatching(block).onFailure { println("FALLO $name: ${it.toString().lineSequence().first().take(300)}") }
    }
}

/** El inicio, los ajustes, el perfil, las salas y las ventanas. */
class CapturasMenus : Capturas() {
    private fun has(text: String, substring: Boolean = false) = rule.onAllNodesWithText(text, substring).fetchSemanticsNodes().isNotEmpty()
    private fun press(node: SemanticsNodeInteraction) = node.performSemanticsAction(SemanticsActions.OnClick)
    private fun tap(text: String) = press(rule.onAllNodesWithText(text).onLast())
    private fun icon(text: String) = press(rule.onAllNodesWithContentDescription(text).onFirst())
    private fun list() = rule.onAllNodes(hasScrollToNodeAction()).onFirst()
    private fun open(game: String) {
        list().performScrollToNode(hasText(game))
        press(rule.onAllNodesWithText(game).onFirst())
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        rule.mainClock.advanceTimeBy(900)
        save(name)
    }

    private fun until(ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 8_000
        while (!ok()) {
            check(System.currentTimeMillis() < end) { "No llega" }
            Thread.sleep(20)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
            rule.mainClock.advanceTimeBy(50)
        }
    }

    /** La aldea se dibuja aparte y depende de la hora: se para el reloj para que el antes y el después sean iguales. */
    @Test
    fun home() = step("MENU") {
        val party = Party(rule.activity.application)
        rule.mainClock.autoAdvance = false
        for ((name, hour) in listOf("MENU/inicio" to 12.6f, "MENU/inicio_noche" to 21.7f)) {
            show(party) { key(hour) { HomeScreen(null, null, {}, {}, {}, {}, {}, remember { VillageClock(0f, false, (hour * 20_000).toLong()) }) } }
            repeat(3) {
                val bars = WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 56, 0, 0)).build()
                rule.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(rule.activity.window.decorView, bars) }
                repeat(5) { Thread.sleep(60); rule.mainClock.advanceTimeByFrame() }
            }
            save(name)
        }
    }

    @Test
    fun menus() = step("MENU") {
        list().performScrollToNode(hasText("El impostor"))
        shot("MENU/juegos")
        list().performScrollToIndex(0)
        icon("Ajustes")
        shot("MENU/ajustes")
        rule.onAllNodesWithText("Acerca de").onFirst().performScrollTo()
        shot("MENU/ajustes_final")
        tap("Acerca de")
        shot("MENU/acerca_de")
        rule.onAllNodesWithText("Licencia SIL OFL 1.1").onFirst().performScrollTo()
        shot("MENU/acerca_de_final")
        tap("Licencia SIL OFL 1.1")
        until { has("SIL OPEN FONT LICENSE", substring = true) }
        shot("MENU/licencia")
        icon("Volver")
        icon("Volver")
        icon("Volver")
        icon("Tu perfil")
        shot("MENU/perfil")
        tap("Cambiar personaje")
        shot("MENU/personaje")
    }

    /** Lo que se hace con los personajes guardados, y uno que llega por un enlace. */
    @Test
    fun characters() = step("PERSONAJES") {
        icon("Tu perfil")
        tap("Cambiar personaje")
        tap("Predefinidos")
        shot("PERSONAJES/predefinidos")
        press(rule.onAllNodesWithContentDescription("Opciones de", substring = true).onFirst())
        shot("PERSONAJES/opciones")
        rule.onAllNodesWithText("Borrar").onLast().let(::press)
        rule.onAllNodesWithContentDescription("Añadir personaje").onFirst().performScrollTo()
        icon("Añadir personaje")
        shot("PERSONAJES/mas")
        // El cursor no para de parpadear, así que no se puede esperar a que se quede quieta.
        rule.mainClock.autoAdvance = false
        tap("Pegar un enlace")
        repeat(5) { rule.mainClock.advanceTimeByFrame() }
        shot("PERSONAJES/pegar")
    }

    @Test
    fun gift() = step("PERSONAJES") {
        val party = Party(rule.activity.application)
        show(party) { GiftScreen(party.settings, Character("Uxía", Avatar.of("Uxía")).linkCode) {} }
        shot("PERSONAJES/nuevo")
        tap("Guardar")
        shot("PERSONAJES/guardado")
    }

    /** Los mapas del Modo Esmorga al prepararlo. */
    @Test
    fun lands() = step("MAPAS") {
        open("Modo Esmorga")
        tap("Jugar con un solo móvil")
        shot("MAPAS/AZAR")
        for (land in Land.entries) {
            icon(rule.activity.getString(R.string.avatar_next))
            repeat(6) { Thread.sleep(80); shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame() }
            shot("MAPAS/${land.name}")
        }
    }

    @Test
    fun room() = step("SALA") {
        tap("Conectar móviles")
        shot("SALA/conectar")
        tap("Crear sala")
        until { has("1 jugador  ›") }
        tap("1 jugador  ›")
        until { has("Añadir bot") }
        repeat(3) { tap("Añadir bot"); rule.mainClock.advanceTimeBy(1000) }
        rule.onAllNodesWithText("En la sala").onFirst().performScrollTo()
        shot("SALA/jugadores")
        icon("Volver")
        rule.mainClock.advanceTimeBy(7000)
        shot("SALA/sala")
        icon("Volver")
        open("Dados mentirosos")
        shot("SALA/ficha")
        tap("Jugar")
        shot("SALA/preparar")
        tap("Empezar partida")
        until { !has("Empezar partida") }
        rule.mainClock.advanceTimeBy(2000)
        shot("SALA/partida")
        icon("Más opciones")
        shot("SALA/opciones")
        tap("Cómo se juega")
        shot("SALA/reglas")
        tap("Cerrar")
        icon("Salir")
        shot("SALA/salir")
    }

    /** Los juegos que solo existen con un móvil: la preparación y el primer turno. */
    private fun onePhone(game: Game) = step("UNMOVIL/${game.name}") {
        open(rule.activity.getString(game.title))
        tap("Jugar")
        shot("UNMOVIL/${game.name}_preparar")
        if (!has("Empezar partida")) return@step
        tap("Empezar partida")
        shot("UNMOVIL/${game.name}")
    }

    @Test fun palabras() = onePhone(Game.PALABRAS)
    @Test fun rondas() = onePhone(Game.RONDAS)
    @Test fun frente() = onePhone(Game.FRENTE)
    @Test fun sintonia() = onePhone(Game.SINTONIA)
    @Test fun bomba() = onePhone(Game.BOMBA)
    @Test fun prefieres() = onePhone(Game.PREFIERES)

    @Test
    fun cards() = step("FICHA") {
        var game by mutableStateOf(Game.entries.first())
        show(Party(rule.activity.application)) { key(game) { GameScreen(game, null, {}, {}, {}, {}) } }
        for (each in Game.entries.filter { wanted("FICHA/${it.name}") }) {
            rule.runOnUiThread { game = each }
            shot("FICHA/${each.name}")
        }
    }
}

/** Los momentos distintos de una partida de cada juego de sala. Repartidos en cuatro clases para que vayan a la vez. */
abstract class CapturasJuegos(private val part: Int) : Capturas() {
    /** Dos momentos se parecen si tienen las mismas piezas en la pantalla. */
    private fun kind(view: JSONObject): String {
        val inner = view.optJSONObject("mini") ?: view
        val state = view.optJSONObject("state")
        fun pieces(name: String) = inner.optJSONArray(name)?.objects().orEmpty().map { it.optString("t") + it.optString("kind") + it.optString("look") }.distinct().joinToString(",")
        val shown = if (inner.has("ui")) listOf(inner.optJSONArray("frames")?.length() ?: 0 > 0, pieces("ui"), pieces("actions"), inner.optJSONObject("turn")?.optString("kind")).joinToString("/") else inner.keys().asSequence().sorted().joinToString(",")
        return listOf(view.optString("phase"), state?.optString("phase"), state?.optString("asking"), view.optString("game"), inner.optString("phase"), shown).joinToString("|")
    }

    private fun record(game: Game, folder: File) {
        val free = game in setOf(Game.ALDEA, Game.CODIGO, Game.ARTISTA, Game.IMPOSTOR, Game.HOUSTON)
        val options = RoomOptions().choose(game).let { it.copy(table = it.table.copy(rounds = if (free) FREE_ROUNDS else if (game == Game.TORNEO || game == Game.MINIS || game == Game.LINCE) 8 else 2), esmorga = it.esmorga.copy(rounds = 6)) }
        val names = People.take(5.coerceIn(game.minPlayers, game.maxPlayers))
        val seen = mutableSetOf<String>()
        folder.mkdirs()
        // El Bingo flash solo existe dentro del Modo Esmorga.
        val engine = if (game == Game.FLASH) BingoFlashRoom(names, kotlin.random.Random(4)) else createRoomGame(game, names, options, Decks(rule.activity))
        BotsTest().play(game, names.size, options, seed = 7, names = names, engine = engine) { room ->
            for (seat in 0..1) {
                val view = room.view(seat)
                if (seen.size < 24 && seen.add("$seat${kind(view)}")) File(folder, "%02d.json".format(seen.size))
                    .writeText(JSONObject().put("game", game.name).put("seat", seat).put("names", JSONArray(names)).put("view", JSONObject(view.toString())).toString())
            }
        }
    }

    @Test
    fun games() {
        val party = Party(rule.activity.application)
        var state by mutableStateOf<Pair<String, JSONObject>?>(null)
        show(party) {
            state?.let { (id, saved) ->
                key(id) {
                    CompositionLocalProvider(LocalInRoom provides true, LocalPeople provides saved.getJSONArray("names").strings(), LocalShowPeople provides {}, LocalRoomAlarm provides saved.optJSONObject("alarm")?.let { RoomAlarm(Alarm(it)) {} }) {
                        val seat = saved.getInt("seat")
                        RoomGameScreen(Game.valueOf(saved.getString("game")), RoomPlay(party, saved.getJSONObject("view"), seat, seat == 0, People[seat], {}, {}, {}))
                    }
                }
            }
        }
        rule.mainClock.autoAdvance = false
        for (game in Game.entries.filter { it.playsInRoom && it !in SoloMinis }.filterIndexed { i, _ -> i % 4 == part }) step(game.name) {
            val folder = File(States, game.name)
            if (!folder.exists()) record(game, folder)
            for (file in folder.listFiles()!!.sorted()) {
                val id = "${game.name}/${file.nameWithoutExtension}"
                if (!wanted(id)) continue
                rule.runOnUiThread {
                    state = id to JSONObject(file.readText())
                    Snapshot.sendApplyNotifications()
                }
                // Lo justo para que acaben las animaciones y se ajuste el tamaño. Los avisos son otra ventana y necesitan una vuelta más.
                repeat(12) { rule.mainClock.advanceTimeByFrame() }
                rule.mainClock.advanceTimeBy(4200)
                shadowOf(Looper.getMainLooper()).idle()
                repeat(4) { rule.mainClock.advanceTimeByFrame() }
                save(id)
            }
        }
    }
}

class CapturasJuegos0 : CapturasJuegos(0)
class CapturasJuegos1 : CapturasJuegos(1)
class CapturasJuegos2 : CapturasJuegos(2)
class CapturasJuegos3 : CapturasJuegos(3)

/** Lo que ve quien entra desde el navegador, para que lo capture web.mjs. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class CapturasWeb {
    @Test
    fun page() {
        assumeTrue(variable("_WEB").isNotEmpty())
        val context = RuntimeEnvironment.getApplication()
        val folder = File(Report, "web")
        fun write(name: String, path: String) = File(folder, name).apply { parentFile!!.mkdirs() }.writeBytes(webFile(context, path)!!.bytes)
        write("index.html", "/")
        write("letra.ttf", "/letra.ttf")
        Land.entries.forEach { write("mapa/${it.id}", "/mapa/${it.id}") }
        File(folder, "personajes.json").writeText(JSONObject(looks(context).mapValues { it.value.code }).toString())
    }
}
