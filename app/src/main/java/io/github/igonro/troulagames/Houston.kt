package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val MAX_ERRORS = 3
private const val BASE_SECONDS = 60
private const val MODULE_SECONDS = 45

/** Averías distintas que hay. */
private const val KINDS = 6

private enum class Paint(val title: String, val color: Color) {
    RED("rojo", Color(0xFFFF7D6E)),
    BLUE("azul", Color(0xFF8DB4FF)),
    YELLOW("amarillo", Color(0xFFFFCB3D)),
    GREEN("verde", Color(0xFF7ED9A0)),
}

/** Una avería: el astronauta ve el panel y los demás, la página del manual que dice cómo arreglarla. */
abstract class HoustonModule(val icon: String, val name: String) {
    var solved = false

    /** Si lo que se ha tocado la arregla o es un fallo. Nada, si aún queda algo por tocar. [seconds] es lo que marca el reloj. */
    abstract fun touch(action: JSONObject, seconds: Int): Boolean?
    abstract fun ScreenBuilder.panel()
    abstract fun ScreenBuilder.manual()
}

/** Hay que cortar un cable, y cuál depende de los que haya. */
private class Cables(random: Random) : HoustonModule("✂️", "Cables") {
    private class Rule(val text: String, val wire: (List<Paint>) -> Int?)

    private val wires: List<Paint>
    private val rules: List<Rule>
    private val answer: Int

    init {
        val target = random.nextInt(4)
        // Se repite hasta que toque la regla elegida, para que no sea casi siempre la primera.
        var found: Triple<List<Paint>, List<Rule>, Int>
        do {
            val rules = rules(random)
            val wires = List(random.nextInt(3, 6)) { Paint.entries.random(random) }
            val rule = rules.indexOfFirst { it.wire(wires) != null }
            found = Triple(wires, rules, rule)
        } while (rule != target)
        wires = found.first
        rules = found.second
        answer = rules[found.third].wire(wires)!!
    }

    private fun rules(random: Random): List<Rule> {
        val paints = Paint.entries.shuffled(random)
        fun cut(): Pair<String, (List<Paint>) -> Int> = listOf<Pair<String, (List<Paint>) -> Int>>("el primero" to { 0 }, "el segundo" to { 1 }, "el tercero" to { 2 }, "el último" to { it.lastIndex }).random(random)
        fun rule(condition: String, cut: Pair<String, (List<Paint>) -> Int>, holds: (List<Paint>) -> Boolean) = Rule("$condition, corta ${cut.first}.") { wires -> if (holds(wires)) cut.second(wires) else null }
        val (a, b, c, d) = paints
        val conditions = listOf(
            rule("Si no hay ningún cable ${a.title}", cut()) { a !in it },
            rule("Si hay más de un cable ${b.title}", "el último cable ${b.title}" to { it.lastIndexOf(b) }) { wires -> wires.count { it == b } > 1 },
            rule("Si el último cable es ${c.title}", cut()) { it.last() == c },
            rule("Si hay justo un cable ${d.title}", cut()) { wires -> wires.count { it == d } == 1 },
            rule("Si el primer cable y el último son iguales", cut()) { it.first() == it.last() },
        ).shuffled(random).take(3)
        return conditions + rule("En cualquier otro caso", cut()) { true }
    }

    override fun touch(action: JSONObject, seconds: Int) = action.optInt("wire", -1).takeIf { it in wires.indices }?.let { it == answer }

    override fun ScreenBuilder.panel() {
        title("Corta el cable correcto")
        grid(1, wires.mapIndexed { index, it -> Cell("${index + 1}. Cable ${it.title}", act("wire" to index), it.color) }, flat = true)
    }

    override fun ScreenBuilder.manual() {
        title("¿Qué cables hay y en qué orden?")
        hint("Lee desde arriba. Solo vale la primera frase que se cumpla.")
        panel("", rules.mapIndexed { index, it -> Line("${index + 1}. ${it.text}") })
    }
}

/** Signos fáciles de ver y difíciles de explicar, que están en la letra de cualquier móvil. */
private val Signs = listOf("Ω", "Ψ", "Ж", "Ю", "Ф", "Щ", "§", "¶", "æ", "¿", "©", "λ", "Ξ", "Σ", "∞", "≠", "Я", "δ")

/** Los cuatro signos están juntos en una sola lista del manual, y se tocan en el orden de esa lista. */
private class Signals(random: Random) : HoustonModule("Ω", "Signos") {
    private val lists: List<List<String>>
    private val order: List<String>
    private val shown: List<String>
    private var done = 0

    init {
        var found: Pair<List<List<String>>, List<String>>
        do {
            val lists = List(3) { Signs.shuffled(random).take(7) }
            val order = lists[0].indices.shuffled(random).take(4).sorted().map(lists[0]::get)
            found = lists to order
        } while (lists.count { it.containsAll(order) } > 1)
        lists = found.first.shuffled(random)
        order = found.second
        shown = order.shuffled(random)
    }

    override fun touch(action: JSONObject, seconds: Int): Boolean? {
        val sign = action.optString("sign")
        if (sign !in order.drop(done)) return null
        if (sign != order[done]) return false
        return if (++done == order.size) true else null
    }

    override fun ScreenBuilder.panel() {
        title("Toca los signos en orden")
        grid(2, shown.map { sign -> (sign in order.take(done)).let { Cell(sign, if (it) null else act("sign" to sign), mark = if (it) Mark.RIGHT else Mark.NONE) } }, flat = true)
    }

    override fun ScreenBuilder.manual() {
        title("¿Qué cuatro signos ve?")
        hint("Solo una columna los tiene todos. Hay que tocarlos en el orden de esa columna, de arriba abajo.")
        grid(lists.size, lists.first().indices.flatMap { row -> lists.map { Cell(it[row]) } }, thin = true)
    }
}

private const val SPACE = 5

/** El astronauta ve la nave y la meta. Los asteroides solo salen en el mapa del manual. */
private class Asteroids(random: Random) : HoustonModule("☄️", "Asteroides") {
    private var ship: Int
    private val goal: Int
    private val rocks: Set<Int>

    init {
        var found: Triple<Int, Int, Set<Int>>
        do {
            val rocks = (0 until SPACE * SPACE).shuffled(random).take(9).toSet()
            val start = (0 until SPACE * SPACE).filter { it !in rocks }.random(random)
            val far = distances(start, rocks).filterValues { it >= SPACE }.keys
            found = Triple(start, far.randomOrNull(random) ?: -1, rocks)
        } while (found.second < 0)
        ship = found.first
        goal = found.second
        rocks = found.third
    }

    private fun beside(cell: Int) = listOfNotNull((cell - 1).takeIf { cell % SPACE > 0 }, (cell + 1).takeIf { cell % SPACE < SPACE - 1 }, (cell - SPACE).takeIf { it >= 0 }, (cell + SPACE).takeIf { it < SPACE * SPACE })

    private fun distances(start: Int, rocks: Set<Int>): Map<Int, Int> {
        val steps = mutableMapOf(start to 0)
        val queue = ArrayDeque(listOf(start))
        while (queue.isNotEmpty()) {
            val cell = queue.removeFirst()
            for (next in beside(cell)) if (next !in rocks && next !in steps) {
                steps[next] = steps.getValue(cell) + 1
                queue += next
            }
        }
        return steps
    }

    override fun touch(action: JSONObject, seconds: Int): Boolean? {
        val cell = action.optInt("to", -1)
        if (cell !in beside(ship)) return null
        if (cell in rocks) return false
        ship = cell
        return if (ship == goal) true else null
    }

    private fun spot(cell: Int) = "${"ABCDE"[cell / SPACE]}${cell % SPACE + 1}"

    override fun ScreenBuilder.panel() {
        title("Lleva la nave de ${spot(ship)} a ${spot(goal)}")
        hint("Hay asteroides que no ves. Toca la casilla de al lado a la que quieras ir.")
        grid(SPACE, List(SPACE * SPACE) { cell ->
            when (cell) {
                ship -> Cell("🚀", mark = Mark.CHOSEN, says = "${spot(cell)}, la nave")
                goal -> Cell("🏁", if (cell in beside(ship)) act("to" to cell) else null, says = "${spot(cell)}, la meta")
                else -> Cell(spot(cell), if (cell in beside(ship)) act("to" to cell) else null, dim = cell !in beside(ship))
            }
        }, thin = true)
    }

    override fun ScreenBuilder.manual() {
        title("¿Dónde está la nave y adónde va?")
        hint("Guíala casilla a casilla sin chocar. No puede ir en diagonal.")
        grid(SPACE, List(SPACE * SPACE) { if (it in rocks) Cell("☄️", color = Paint.RED.color, says = "${spot(it)}, asteroide") else Cell(spot(it)) }, flat = true)
    }
}

private val Screens = listOf("HAY", "AHÍ", "AY", "VAYA", "VALLA", "BAYA")
private val Keys = listOf("HECHO", "ECHO", "TUVO", "TUBO", "BOTA", "VOTA", "HOLA", "OLA")

/** Palabras que suenan igual o casi: según la que salga en la pantalla, unos botones van antes que otros. */
private class Words(random: Random) : HoustonModule("💬", "Palabras") {
    private val shown = Screens.random(random)
    private val buttons = Keys.shuffled(random).take(6)

    // Con cuatro de ocho siempre hay al menos una entre los seis botones.
    private val lists = Screens.associateWith { Keys.shuffled(random).take(4) }
    private val answer = lists.getValue(shown).first { it in buttons }

    override fun touch(action: JSONObject, seconds: Int) = action.optString("word").takeIf { it in buttons }?.let { it == answer }

    override fun ScreenBuilder.panel() {
        card(shown, "Es lo que pone en la pantalla")
        title("Toca la palabra correcta")
        options(buttons.map { Cell(it, act("word" to it)) }, 2)
    }

    override fun ScreenBuilder.manual() {
        title("¿Qué pone en su pantalla? ¿Y en los botones?")
        hint("Busca en azul la palabra de su pantalla, ¡y ojo a la ortografía! En esa fila, de izquierda a derecha, la primera que tenga en un botón es la correcta.")
        grid(5, lists.flatMap { (word, list) -> listOf(Cell(word, color = Paint.BLUE.color)) + list.map { Cell(it) } }, thin = true)
    }
}

private val Labels = listOf("PULSA", "PELIGRO", "NO TOCAR")

/** Hay que tocarlo cuando el reloj termine en un número. */
private class BigButton(random: Random) : HoustonModule("🔴", "Botón") {
    private val paint = Paint.entries.random(random)
    private val label = Labels.random(random)
    private val digits = Paint.entries.map { Labels.map { random.nextInt(10) } }
    private val answer = digits[paint.ordinal][Labels.indexOf(label)]

    // Entre que se toca y llega puede cambiar el segundo.
    override fun touch(action: JSONObject, seconds: Int) = if (action.has("push")) seconds % 10 == answer || (seconds + 1) % 10 == answer else null

    override fun ScreenBuilder.panel() {
        title("Toca el botón en el momento justo")
        hint("Depende del reloj de arriba.")
        grid(1, listOf(Cell(label, act("push" to true), paint.color, sub = "Botón ${paint.title}")), flat = true)
    }

    override fun ScreenBuilder.manual() {
        title("¿De qué color es el botón y qué pone?")
        hint("Debe tocarlo cuando el número del reloj termine en…")
        grid(Labels.size + 1, listOf(Cell("", blank = true)) + Labels.map { Cell(it) } + Paint.entries.flatMap { paint -> listOf(Cell(paint.title, color = paint.color)) + digits[paint.ordinal].map { Cell("$it") } }, flat = true)
    }
}

/** Tres pilotos de colores que son un número de tres cifras. */
private class Code(random: Random) : HoustonModule("🔢", "Código") {
    private val lights = List(3) { Paint.entries.random(random) }
    private val digits = Paint.entries.map { List(3) { random.nextInt(10) } }
    private val answer = lights.mapIndexed { place, it -> digits[it.ordinal][place] }.joinToString("")

    override fun touch(action: JSONObject, seconds: Int) = action.optString("code").takeIf(String::isNotEmpty)?.let { it == answer }

    override fun ScreenBuilder.panel() {
        grid(3, lights.mapIndexed { index, it -> Cell(it.title, color = it.color, sub = "${index + 1}.º piloto") }, flat = true)
        field("code", "Código de tres cifras", 3, number = true)
        main("Probar el código", act(), needs = "code")
    }

    override fun ScreenBuilder.manual() {
        title("¿De qué color es cada piloto?")
        hint("Cada piloto es una cifra del código, según su color y su sitio.")
        grid(4, listOf(Cell("", blank = true)) + List(3) { Cell("${it + 1}.º") } + Paint.entries.flatMap { paint -> listOf(Cell(paint.title, color = paint.color)) + digits[paint.ordinal].map { Cell("$it") } }, flat = true)
    }
}

fun houstonModules(random: Random): List<HoustonModule> = listOf(Cables(random), Signals(random), Asteroids(random), Words(random), BigButton(random), Code(random))

/** Una persona ve las averías de la nave y las demás tienen el manual para arreglarlas. Todos contra el reloj, sin enseñarse el móvil. */
class HoustonRoom(names: List<String>, private val calm: Boolean, private val random: Random = Random) : TableGame(names, FREE_ROUNDS) {
    private enum class Phase { INTRO, PLAY, RESULT }

    private var phase = Phase.INTRO
    private var astronaut = names.indices.random(random)
    private var modules = emptyList<HoustonModule>()
    private var missions = 0
    private var errors = 0
    private var ticks = 0
    private var moves = 0
    private var news = ""
    private var noise = "tick"

    /** Avería o página que tiene abierta cada uno. */
    private val open = IntArray(names.size)

    init {
        prepare()
    }

    private fun prepare() {
        modules = houstonModules(random).shuffled(random).take(missions + 2)
        errors = 0
        moves = 0
        noise = "tick"
        news = ""
        ticks = ticksIn((BASE_SECONDS + MODULE_SECONDS * modules.size - 5 * missions.coerceAtMost(12)) * (if (calm) 3 else 2) / 2)
        names.indices.forEach { open[it] = pages(it).first() }
        phase = Phase.INTRO
    }

    /** Páginas del manual de cada uno. Si hay más gente que páginas, algunas las tienen dos personas. */
    private fun pages(player: Int): List<Int> {
        val experts = names.size - 1
        val place = orderFrom(astronaut).indexOf(player) - 1
        return if (place < 0) modules.indices.toList() else modules.indices.filter { it % experts == place }.ifEmpty { listOf(place % modules.size) }
    }

    private val success get() = modules.all { it.solved }
    private val seconds get() = secondsIn(ticks)

    override val pending get() = if (phase == Phase.INTRO) listOf(astronaut) else emptyList()
    override val step get() = "$phase$round"
    override fun stepFor(player: Int) = "$phase$round-$astronaut-${open[player]}" + if (player == astronaut) "-$errors" else ""
    override val tickMs = MINI_TICK_MS

    override fun tick() {
        if (over || phase != Phase.PLAY || --ticks > 0) return
        news = "Se acabó el tiempo."
        end()
    }

    private fun end() {
        if (success) missions++
        phase = Phase.RESULT
    }

    override fun play(player: Int, action: JSONObject) {
        val page = action.optInt("page", -1)
        when {
            phase == Phase.INTRO -> if (player == astronaut && action.has("start")) phase = Phase.PLAY
            phase == Phase.RESULT -> if (player == 0 && action.has("next")) {
                nextRound()
                astronaut = (astronaut + 1) % names.size
                prepare()
            }
            page in pages(player) -> open[player] = page
            player == astronaut -> touch(action)
        }
    }

    private fun touch(action: JSONObject) {
        val module = modules[open[astronaut]]
        if (module.solved) return
        val result = module.touch(action, seconds)
        moves++
        noise = if (result == false) "foul" else if (result == true) "hit" else "tick"
        if (result == false) {
            errors++
            news = "¡Fallo en ${module.name}!"
            if (errors == MAX_ERRORS) end()
        } else if (result == true) {
            module.solved = true
            news = "✅ ${module.name}: arreglado"
            if (success) end() else open[astronaut] = modules.indices.first { !modules[it].solved }
        } else {
            news = ""
        }
    }

    /** Si el astronauta se ha ido, le toca al siguiente. */
    override fun force() {
        astronaut = (astronaut + 1) % names.size
        prepare()
    }

    private fun experts(page: Int) = names.indices.filter { it != astronaut && page in pages(it) }.map(names::get).joinToString(" o ")

    override fun ScreenBuilder.show(player: Int) {
        val isAstronaut = player == astronaut
        val name = names[astronaut]
        if (phase == Phase.RESULT) {
            sound(if (success) "hit" else "boom", "end$round")
            big(if (success) "🚀 ¡Misión superada!" else "💥 La nave ha explotado")
            hint(if (success) "Os sobraban $seconds segundos." + if (missions < KINDS - 1) " En la siguiente habrá una avería más." else " En la siguiente tendréis menos tiempo." else "$news Con otro astronauta seguro que sale.")
            panel("Averías", modules.map { Line("${it.icon} ${it.name}", if (it.solved) "✅" else "sin arreglar") })
            panel("", listOf(Line("Misiones superadas", "$missions", strong = true)))
            if (player == 0 && !success) hint("¿Se ha ido alguien? Sal con la flecha de arriba y empezad otra partida sin él.")
            between(player, if (success) "Siguiente misión" else "Volver a intentarlo")
            return
        }
        if (phase == Phase.INTRO) {
            hint("Misión ${missions + 1} · ${modules.size} averías · ${duration(seconds)}")
            if (isAstronaut) {
                you("Eres el astronauta")
                card("🧑‍🚀 Tu nave tiene averías", "Tú las ves, pero no sabes arreglarlas", Game.HOUSTON.color)
                hint("Los demás tienen el manual. Cuéntales lo que ves y haz lo que te digan. A los tres fallos, explota.")
                main("¡Empezar la misión!", act("start" to true))
            } else {
                soon("Tienes parte del manual")
                card("📖 $name está en la nave", "Tú sabes arreglarla, pero no la ves", Game.HOUSTON.color)
                hint("Pregúntale qué ve y dile qué tiene que hacer. A los tres fallos, explota.")
            }
            hint("Que nadie enseñe su móvil.")
            return
        }
        time(seconds)
        if (moves > 0) sound(noise, moves)
        val left = MAX_ERRORS - errors
        if (noise == "foul") soon("❌ $news ${if (left == 1) "¡Al próximo, explota!" else "Quedan $left."}") else you(if (isAstronaut) "Cuenta lo que ves" else "Ayuda a $name")
        hint("Fallos: ${"❌".repeat(errors)}${"⚪".repeat(left)}" + if (noise == "hit") " · $news" else "")
        val mine = pages(player)
        if (mine.size > 1) {
            grid(
                minOf(mine.size, 3),
                mine.map {
                    val module = modules[it]
                    Cell(module.name, act("page" to it), mark = if (module.solved) Mark.RIGHT else if (it == open[player]) Mark.CHOSEN else Mark.NONE)
                },
                thin = true,
            )
        }
        val module = modules[open[player]]
        if (module.solved) {
            big("✅ ${module.name}")
            hint(if (isAstronaut) "Ya está arreglado." else "Ya está arreglado. Ayuda a los demás.")
        } else {
            hint(if (isAstronaut) "El manual de ${module.name} lo tiene ${experts(open[player])}." else "Página del manual: ${module.icon} ${module.name}")
            with(module) { if (isAstronaut) panel() else manual() }
        }
    }

    private fun duration(seconds: Int) = "${seconds / 60}:${"%02d".format(seconds % 60)}"

    override fun ScreenBuilder.end(player: Int) {
        sound("hit", "end")
        big(if (missions == 1) "Habéis superado 1 misión" else "Habéis superado $missions misiones")
        hint(if (missions == 0) "Houston, tenemos un problema…" else "¡Buen trabajo, equipo!")
    }
}
