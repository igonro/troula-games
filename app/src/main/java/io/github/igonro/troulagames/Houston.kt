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

/**
 * Una avería: el astronauta ve el panel y los demás, la página del manual que dice cómo arreglarla. Cada pantalla dice qué hay que
 * contar o preguntar en voz alta. Las que son [hard] no salen en la primera misión.
 */
abstract class HoustonModule(val icon: String, val name: String, val hard: Boolean = false) {
    /** Si lo que se ha tocado la arregla o es un fallo. Nada, si aún queda algo por tocar. */
    abstract fun touch(action: JSONObject): Boolean?
    abstract fun ScreenBuilder.panel()
    abstract fun ScreenBuilder.manual()

    /** Lo siguiente que hay que tocar, como lo diría quien tiene el manual. Lo usan los bots. */
    abstract fun answer(): JSONObject
}

/** Hay que cortar un cable, y cuál depende de los que haya. */
private class Cables(random: Random) : HoustonModule("✂️", "Cables") {
    private class Rule(val question: String, val cut: String, val wire: (List<Paint>) -> Int?)

    private val wires: List<Paint>
    private val rules: List<Rule>
    private val answer: Int

    /** Los que ya se han cortado no se pueden volver a cortar. */
    private val cut = mutableSetOf<Int>()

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
        val cuts = listOf<Pair<String, (List<Paint>) -> Int>>("el primero" to { 0 }, "el segundo" to { 1 }, "el tercero" to { 2 }, "el último" to { it.lastIndex }).shuffled(random).iterator()
        fun rule(question: String, holds: (List<Paint>) -> Boolean): Rule {
            val (name, wire) = cuts.next()
            return Rule(question, name) { wires -> if (holds(wires)) wire(wires) else null }
        }
        val (a, b, c) = paints
        val questions = listOf<Pair<String, (List<Paint>) -> Boolean>>(
            "¿Hay algún cable ${a.title}?" to { a in it },
            "¿Hay dos cables o más de color ${b.title}?" to { wires -> wires.count { it == b } > 1 },
            "¿El último cable es ${c.title}?" to { it.last() == c },
            "¿El primero y el último son del mismo color?" to { it.first() == it.last() },
        ).shuffled(random).take(3)
        return questions.map { (question, holds) -> rule(question, holds) } + rule("¿Ha dicho que no a todo?") { true }
    }

    override fun touch(action: JSONObject) = action.optInt("wire", -1).takeIf { it in wires.indices && cut.add(it) }?.let { it == answer }
    override fun answer() = act("wire" to answer)

    override fun ScreenBuilder.panel() {
        title("Hay que cortar un cable")
        hint("Contesta a lo que te pregunten. Toca solo el cable que te digan y se cortará.")
        wires(wires.mapIndexed { index, it -> Wire(it.color, it.title, "Cable ${index + 1}, ${it.title}", if (index in cut) null else act("wire" to index), index in cut) })
    }

    override fun ScreenBuilder.manual() {
        title("Hazle estas preguntas en orden")
        hint("En cuanto diga que sí a una, dile qué cable cortar y no sigas.")
        panel("", rules.flatMapIndexed { index, it -> listOf(Line("${index + 1}. ${it.question}", strong = true), Line("➡️ Que corte ${it.cut}")) })
    }
}

/** Signos fáciles de ver y difíciles de explicar, que están en la letra de cualquier móvil. */
private val Signs = listOf("Ω", "Ψ", "Ж", "Ю", "Ф", "Щ", "§", "¶", "æ", "¿", "©", "λ", "Ξ", "Σ", "∞", "≠", "Я", "δ")

/** Los cuatro signos están juntos en una sola columna del manual, y se tocan en el orden de esa columna. */
private class Signals(random: Random) : HoustonModule("Ω", "Signos", hard = true) {
    private val lists: List<List<String>>
    private val order: List<String>
    private val shown: List<String>
    private var done = 0

    init {
        var found: Pair<List<List<String>>, List<String>>
        do {
            val lists = List(2) { Signs.shuffled(random).take(6) }
            val order = lists[0].indices.shuffled(random).take(4).sorted().map(lists[0]::get)
            found = lists to order
        } while (lists.count { it.containsAll(order) } > 1)
        lists = found.first.shuffled(random)
        order = found.second
        shown = order.shuffled(random)
    }

    override fun touch(action: JSONObject): Boolean? {
        val sign = action.optString("sign")
        if (sign !in order.drop(done)) return null
        if (sign != order[done]) return false
        return if (++done == order.size) true else null
    }

    override fun answer() = act("sign" to order[done])

    override fun ScreenBuilder.panel() {
        title("Describe estos cuatro signos")
        hint("Los demás te dirán en qué orden hay que tocarlos.")
        grid(2, shown.map { sign -> (sign in order.take(done)).let { Cell(sign, if (it) null else act("sign" to sign), mark = if (it) Mark.RIGHT else Mark.NONE, says = if (it) "$sign, ya tocado" else "") } }, look = "keys")
    }

    override fun ScreenBuilder.manual() {
        title("Pregúntale qué signos ve")
        hint("Busca la columna que tiene los cuatro. Que los toque de arriba abajo, tal como salen en ella.")
        grid(lists.size, lists.indices.map { Cell("Columna ${it + 1}", color = Paint.BLUE.color) } + lists.first().indices.flatMap { row -> lists.map { Cell(it[row]) } }, thin = true)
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

    override fun touch(action: JSONObject): Boolean? {
        val cell = action.optInt("to", -1)
        if (cell !in beside(ship)) return null
        if (cell in rocks) return false
        ship = cell
        return if (ship == goal) true else null
    }

    /** La casilla de al lado que más acerca a la meta sin chocar. */
    override fun answer(): JSONObject {
        val steps = distances(goal, rocks)
        return act("to" to beside(ship).filter { it in steps }.minBy(steps::getValue))
    }

    private fun spot(cell: Int) = "${"ABCDE"[cell / SPACE]}${cell % SPACE + 1}"

    override fun ScreenBuilder.panel() {
        title("Lleva la nave de ${spot(ship)} a ${spot(goal)}")
        hint("Di dónde estás y adónde vas. Hay asteroides que tú no ves: toca solo las casillas que te digan.")
        grid(SPACE, List(SPACE * SPACE) { cell ->
            when (cell) {
                ship -> Cell("🚀", mark = Mark.CHOSEN, says = "${spot(cell)}, la nave")
                goal -> Cell("🏁", if (cell in beside(ship)) act("to" to cell) else null, says = "${spot(cell)}, la meta")
                else -> Cell(spot(cell), if (cell in beside(ship)) act("to" to cell) else null, dim = cell !in beside(ship))
            }
        }, look = "radar")
    }

    override fun ScreenBuilder.manual() {
        title("Pregúntale dónde está y adónde va")
        hint("Dile las casillas una a una para que no choque. No puede ir en diagonal.")
        grid(SPACE, List(SPACE * SPACE) { if (it in rocks) Cell("☄️", color = Paint.RED.color, says = "${spot(it)}, asteroide") else Cell(spot(it)) }, flat = true)
    }
}

private val Screens = listOf("HAY", "AHÍ", "AY", "VAYA", "VALLA", "BAYA")
private val Keys = listOf("HECHO", "ECHO", "TUVO", "TUBO", "BOTA", "VOTA", "HOLA", "OLA")

/** Palabras que suenan igual o casi: a cada una que puede salir en la pantalla le toca un botón. */
private class Words(random: Random) : HoustonModule("💬", "Palabras", hard = true) {
    private val shown = Screens.random(random)
    private val pairs = Screens.zip(Keys.shuffled(random)).toMap()
    private val answer = pairs.getValue(shown)
    private val buttons = (Keys.shuffled(random) - answer).take(5).plus(answer).shuffled(random)

    override fun touch(action: JSONObject) = action.optString("word").takeIf { it in buttons }?.let { it == answer }
    override fun answer() = act("word" to answer)

    override fun ScreenBuilder.panel() {
        display(shown, "Di esta palabra y cómo se escribe")
        title("Toca la que te digan")
        hint("Pregunta también cómo se escribe: hay palabras que suenan igual.")
        grid(2, buttons.map { Cell(it, act("word" to it)) }, flat = true, look = "keys")
    }

    override fun ScreenBuilder.manual() {
        title("Pregúntale qué palabra ve arriba")
        hint("Búscala en azul y dile la que tiene al lado. ¡Ojo, que se escriban igual!")
        grid(2, pairs.flatMap { (word, key) -> listOf(Cell(word, color = Paint.BLUE.color), Cell(key)) }, thin = true)
    }
}

/** Una fila por color, con lo que le toca a cada uno. */
private fun ScreenBuilder.colors(values: List<String>) =
    grid(2, Paint.entries.zip(values).flatMap { (paint, value) -> listOf(Cell(paint.title, color = paint.color), Cell(value)) }, flat = true)

/** Hay que pulsarlo unas cuantas veces, según su color. */
private class BigButton(random: Random) : HoustonModule("🔴", "Botón") {
    private val paint = Paint.entries.random(random)
    private val times = (2..6).shuffled(random).take(Paint.entries.size)
    private var pushes = 0

    override fun touch(action: JSONObject): Boolean? {
        if (action.has("push")) pushes++
        if (action.has("reset")) pushes = 0
        if (!action.has("ready")) return null
        return (pushes == times[paint.ordinal]).also { pushes = 0 }
    }

    override fun answer() = times[paint.ordinal].let { act((if (pushes < it) "push" else if (pushes == it) "ready" else "reset") to true) }

    override fun ScreenBuilder.panel() {
        title("Di de qué color es el botón")
        hint("Los demás te dirán cuántas veces hay que pulsarlo. Después, toca «Listo».")
        push(paint.color, "Botón ${paint.title}. Pulsado $pushes ${if (pushes == 1) "vez" else "veces"}", act("push" to true), "%02d".format(pushes), if (pushes == 1) "vez" else "veces")
        main("Listo", act("ready" to true), enabled = pushes > 0)
        button("Volver a contar desde cero", act("reset" to true), enabled = pushes > 0)
    }

    override fun ScreenBuilder.manual() {
        title("Pregúntale de qué color es el botón")
        hint("Dile cuántas veces tiene que pulsarlo.")
        colors(times.map { "$it veces" })
    }
}

/** Tres luces de colores, y cada color es una cifra. */
private class Code(random: Random) : HoustonModule("🔢", "Código") {
    private val lights = List(3) { Paint.entries.random(random) }
    private val digits = (0..9).shuffled(random).take(Paint.entries.size)
    private val answer = lights.joinToString("") { "${digits[it.ordinal]}" }

    override fun touch(action: JSONObject) = action.optString("code").takeIf(String::isNotEmpty)?.let { it == answer }
    override fun answer() = act("code" to answer)

    override fun ScreenBuilder.panel() {
        title("Di los tres colores en orden")
        hint("Los demás te dirán qué número es cada uno.")
        lamps(lights.map { it.title to it.color })
        keypad("code", "Los tres números", 3)
        main("Probar el código", act(), needs = "code")
    }

    override fun ScreenBuilder.manual() {
        title("Pregúntale qué tres colores ve")
        hint("Dile el número de cada color, en el mismo orden.")
        colors(digits.map { "$it" })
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
    private var fixed = 0
    private var errors = 0
    private var ticks = 0
    private var moves = 0
    private var news = ""
    private var noise = "tick"

    init {
        prepare()
    }

    private fun prepare() {
        modules = houstonModules(random).filter { missions > 0 || !it.hard }.shuffled(random).take(missions + 2)
        fixed = 0
        errors = 0
        moves = 0
        noise = "tick"
        news = ""
        ticks = ticksIn((BASE_SECONDS + MODULE_SECONDS * modules.size - 5 * missions.coerceAtMost(12)) * (if (calm) 3 else 2) / 2)
        phase = Phase.INTRO
    }

    private val success get() = fixed == modules.size
    private val seconds get() = secondsIn(ticks)

    override val pending get() = if (phase == Phase.INTRO) listOf(astronaut) else emptyList()
    override val step get() = "$phase$round"
    override fun stepFor(player: Int) = "$phase$round-$astronaut-$fixed" + if (player == astronaut) "-$errors" else ""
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
        when {
            phase == Phase.INTRO -> if (player == astronaut && action.has("start")) phase = Phase.PLAY
            phase == Phase.RESULT -> if (player == 0 && action.has("next")) {
                nextRound()
                astronaut = (astronaut + 1) % names.size
                prepare()
            }
            player == astronaut -> touch(action)
        }
    }

    private fun touch(action: JSONObject) {
        val module = modules[fixed]
        val result = module.touch(action)
        moves++
        noise = if (result == false) "foul" else if (result == true) "hit" else "tick"
        if (result == false) {
            errors++
            news = "¡Fallo en ${module.name}!"
            if (errors == MAX_ERRORS) end()
        } else if (result == true) {
            fixed++
            if (success) end()
        }
    }

    override fun botHint(player: Int) = if (phase == Phase.PLAY && player == astronaut && !over) modules[fixed].answer() else null

    /** Si el astronauta se ha ido, le toca al siguiente. */
    override fun force() {
        astronaut = (astronaut + 1) % names.size
        prepare()
    }

    override fun ScreenBuilder.show(player: Int) {
        val isAstronaut = player == astronaut
        val name = names[astronaut]
        if (phase == Phase.RESULT) {
            sound(if (success) "hit" else "boom", "end$round")
            if (success) cheer("mission$round")
            big(if (success) "🚀 ¡Misión superada!" else "💥 La nave ha explotado")
            hint(if (success) "Os sobraban $seconds segundos." + if (missions < KINDS - 1) " En la siguiente habrá una avería más." else " En la siguiente tendréis menos tiempo." else "$news Con otro astronauta seguro que sale.")
            panel("Misiones superadas: $missions", modules.mapIndexed { index, it -> Line("${it.icon} ${it.name}", if (index < fixed) "✅" else "sin arreglar") })
            if (player == 0 && !success) hint("¿Se ha ido alguien? Sal con la flecha de arriba y empezad otra partida sin él.")
            between(player, if (success) "Siguiente misión" else "Volver a intentarlo")
            return
        }
        if (phase == Phase.INTRO) {
            hint("Misión ${missions + 1} · ${modules.size} averías · ${duration(seconds)}")
            if (isAstronaut) {
                you("Eres el astronauta")
                look("console")
                card("🧑‍🚀 Tu nave tiene averías", "Tú las ves, pero no sabes arreglarlas", Game.HOUSTON.color)
                hint("Los demás tienen el manual. Las averías salen de una en una: cuéntales lo que ves y haz lo que te digan. A los tres fallos, explota. Que nadie enseñe su móvil.")
                main("¡Empezar la misión!", act("start" to true))
            } else {
                soon("Tienes el manual")
                look("paper")
                card("📖 $name está en la nave", "Tú sabes arreglarla, pero no la ves", Game.HOUSTON.color)
                hint("Las averías salen de una en una y en tierra veis todos la misma página. Preguntadle qué ve y decidle qué hacer. A los tres fallos, explota. Que nadie enseñe su móvil.")
            }
            return
        }
        time(seconds)
        if (moves > 0) sound(noise, moves)
        val left = MAX_ERRORS - errors
        if (noise == "foul") soon("❌ $news ${if (left == 1) "¡Al próximo, explota!" else "Quedan $left."}") else you((if (noise == "hit") "✅ ¡Arreglado! " else "") + if (isAstronaut) "Cuenta lo que ves" else "Ayuda a $name")
        val module = modules[fixed]
        look(if (isAstronaut) "console" else "paper")
        hint("Avería ${fixed + 1} de ${modules.size}: ${module.icon} ${module.name} · Fallos: ${"❌".repeat(errors)}${"⚪".repeat(left)}")
        // Antes de la siguiente avería, un momento para ver la que se acaba de arreglar: el cable cortado, la nave en la meta…
        if (isAstronaut && noise == "hit" && fixed > 0) frame(700) { with(modules[fixed - 1]) { panel() } }
        with(module) { if (isAstronaut) panel() else manual() }
    }

    private fun duration(seconds: Int) = "${seconds / 60}:${"%02d".format(seconds % 60)}"

    override fun ScreenBuilder.end(player: Int) {
        sound("hit", "end")
        big(if (missions == 1) "Habéis superado 1 misión" else "Habéis superado $missions misiones")
        hint(if (missions == 0) "Houston, tenemos un problema…" else "¡Buen trabajo, equipo!")
    }
}
