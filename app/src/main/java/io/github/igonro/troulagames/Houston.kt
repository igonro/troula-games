package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val MAX_ERRORS = 3
private const val BASE_SECONDS = 60
private const val MODULE_SECONDS = 75

/** Averías que puede llegar a tener una misión. A partir de ahí solo baja el tiempo. */
private const val MOST_MODULES = 5

private enum class Paint(val title: String, val plural: String, val color: Color) {
    RED("rojo", "rojos", Color(0xFFFF7D6E)),
    BLUE("azul", "azules", Color(0xFF8DB4FF)),
    YELLOW("amarillo", "amarillos", Color(0xFFFFCB3D)),
    GREEN("verde", "verdes", Color(0xFF7ED9A0)),
}

private val Models = listOf("Cóndor", "Halcón", "Lince")

/** Los datos de la nave. Solo los ve el astronauta, y el manual pregunta por ellos. */
class Ship(random: Random) {
    val model = Models.random(random)
    val serial = random.nextInt(10, 100)
    val batteries = random.nextInt(1, 5)
}

/** Algo que hay que preguntar sobre la nave. */
private class ShipCheck(val text: String, val holds: (Ship) -> Boolean)

private val ShipChecks = listOf(
    ShipCheck("la serie es par") { it.serial % 2 == 0 },
    ShipCheck("la serie es impar") { it.serial % 2 == 1 },
    ShipCheck("hay 3 baterías o más") { it.batteries >= 3 },
    ShipCheck("hay 1 o 2 baterías") { it.batteries <= 2 },
) + Models.map { model -> ShipCheck("la nave es un $model") { it.model == model } }

/** Una página del manual. */
class Page(val title: String, val show: ScreenBuilder.() -> Unit)

/**
 * Una avería: el astronauta ve el panel, y el manual dice cómo arreglarla en varias páginas que se reparten entre los demás. Cada
 * página se entiende sola; lo difícil es encontrarla y juntarla con las otras. Las que son [hard] no salen en la primera misión.
 */
abstract class HoustonModule(val icon: String, val name: String, val hard: Boolean = false) {
    abstract val pages: List<Page>

    /** Si lo que se ha tocado la arregla o es un fallo. Nada, si aún queda algo por tocar. */
    abstract fun touch(action: JSONObject): Boolean?

    /** Lo siguiente que hay que tocar para arreglarla. */
    abstract fun answer(): JSONObject
    abstract fun ScreenBuilder.panel()
}

/** Cada cable se corta o no según su color, sus marcas y la nave. Hay una página por color. */
private class Cables(random: Random, ship: Ship) : HoustonModule("✂️", "Cables") {
    private class Wire(val paint: Paint, val star: Boolean, val light: Boolean) {
        val marks get() = (if (star) "⭐" else "") + if (light) "💡" else ""
    }

    private class Rule(val text: String, val holds: (Ship) -> Boolean)

    private val wires: List<Wire>
    private val rules: Map<Paint, List<Rule>>
    private val right: Set<Int>
    private val cut = mutableSetOf<Int>()

    init {
        fun rule() = when (random.nextInt(4)) {
            0 -> Rule("Córtalo") { true }
            1 -> Rule("No lo cortes") { false }
            else -> ShipChecks.random(random).let { Rule("Córtalo solo si ${it.text}", it.holds) }
        }
        var found: Triple<List<Wire>, Map<Paint, List<Rule>>, Set<Int>>
        do {
            val rules = Paint.entries.associateWith { List(4) { rule() } }
            val wires = List(5) { Wire(Paint.entries.random(random), random.nextBoolean(), random.nextBoolean()) }
            val right = wires.indices.filter { rules.getValue(wires[it].paint)[kind(wires[it])].holds(ship) }.toSet()
            found = Triple(wires, rules, right)
        } while (right.size !in 2..3 || wires.distinctBy { it.paint }.size < 3)
        wires = found.first
        rules = found.second
        right = found.third
    }

    private fun kind(wire: Wire) = (if (wire.star) 1 else 0) + if (wire.light) 2 else 0

    override val pages = Paint.entries.map { paint ->
        Page("Cables ${paint.plural}") {
            hint("Pregunta qué marcas tiene cada cable ${paint.title}. Puede haber que cortar varios.")
            panel("", listOf("Sin marcas", "⭐ Solo estrella", "💡 Solo bombilla", "⭐💡 Las dos").zip(rules.getValue(paint)).flatMap { (marks, rule) -> listOf(Line(marks, strong = true), Line("➡️ ${rule.text}")) })
        }
    }

    // Los que ya se han cortado no se pueden volver a cortar.
    override fun touch(action: JSONObject): Boolean? {
        val wire = action.optInt("wire", -1)
        if (wire !in wires.indices || !cut.add(wire)) return null
        return if (wire !in right) false else if (cut.containsAll(right)) true else null
    }

    override fun answer() = act("wire" to (right - cut).first())

    override fun ScreenBuilder.panel() {
        hint("Di de cada cable el color y las marcas. Corta solo los que te digan.")
        wires(wires.mapIndexed { index, it ->
            val gone = index in cut
            val marks = listOfNotNull(if (it.star) "estrella" else null, if (it.light) "bombilla" else null).joinToString(" y ").ifEmpty { "sin marcas" }
            Wire(it.paint.color, "${it.paint.title} ${it.marks}".trim(), "Cable ${index + 1}, ${it.paint.title}, $marks", if (gone) null else act("wire" to index), gone)
        })
    }
}

/** Signos fáciles de ver y difíciles de explicar, que están en la letra de cualquier móvil. */
private val Signs = listOf("Ω", "Ψ", "Ж", "Ю", "Ф", "Щ", "§", "¶", "æ", "¿", "©", "λ", "Ξ", "Σ", "∞", "≠", "Я", "δ", "Э", "Δ", "π", "β", "Ц", "‡")

/** Los cuatro signos están juntos en una sola lista del manual, y se tocan en el orden de esa lista. Las demás se le parecen. */
private class Signals(random: Random) : HoustonModule("Ω", "Signos") {
    private val order: List<String>
    private val shown: List<String>
    private val lists: List<List<String>>
    private var done = 0

    init {
        val signs = Signs.shuffled(random)
        val right = signs.take(6)
        order = right.indices.shuffled(random).take(4).sorted().map(right::get)
        shown = order.shuffled(random)
        lists = (List(5) { (right.shuffled(random).take(3) + signs.drop(6).shuffled(random).take(3)).shuffled(random) } + listOf(right)).shuffled(random)
    }

    override val pages = lists.chunked(2).mapIndexed { index, pair ->
        val first = index * 2 + 1
        Page("Signos: listas $first y ${first + 1}") {
            hint("Solo una lista del manual tiene los cuatro signos. Que los toque en el orden de esa lista, de arriba abajo.")
            grid(2, listOf(Cell("Lista $first", color = Paint.BLUE.color), Cell("Lista ${first + 1}", color = Paint.BLUE.color)) + pair[0].zip(pair[1]).flatMap { (a, b) -> listOf(Cell(a), Cell(b)) }, thin = true)
        }
    }

    override fun touch(action: JSONObject): Boolean? {
        val sign = action.optString("sign")
        if (sign !in order.drop(done)) return null
        if (sign != order[done]) return false
        return if (++done == order.size) true else null
    }

    override fun answer() = act("sign" to order[done])

    override fun ScreenBuilder.panel() {
        hint("Describe los signos. Te dirán en qué orden hay que pulsarlos.")
        grid(2, shown.map { sign -> (sign in order.take(done)).let { Cell(sign, if (it) null else act("sign" to sign), mark = if (it) Mark.RIGHT else Mark.NONE) } }, look = "keys")
    }
}

private const val SPACE = 6

/** El astronauta ve la nave, la meta y dos satélites. Los satélites dicen cuál de los mapas del manual es el bueno. */
private class Asteroids(random: Random) : HoustonModule("☄️", "Asteroides") {
    private class Chart(val rocks: Set<Int>, val beacons: Set<Int>)

    private var ship = 0
    private var goal = 0
    private val charts: List<Chart>
    private val chart: Chart

    init {
        val cells = (0 until SPACE * SPACE).toList()
        // Los mapas comparten satélites, así que no basta con fijarse en uno.
        val spots = cells.shuffled(random).take(4)
        val pairs = spots.flatMapIndexed { index, a -> spots.drop(index + 1).map { setOf(a, it) } }.shuffled(random).take(4)
        charts = pairs.map { pair ->
            var rocks: Set<Int>
            var far: Pair<Int, Int>?
            do {
                rocks = (cells - spots.toSet()).shuffled(random).take(13).toSet()
                val start = (cells - rocks - spots.toSet()).random(random)
                far = distances(start, rocks).filter { (cell, steps) -> steps >= 7 && cell !in spots }.keys.randomOrNull(random)?.let { start to it }
            } while (far == null)
            ship = far.first
            goal = far.second
            Chart(rocks, pair)
        }
        chart = charts.last()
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

    private fun spot(cell: Int) = "${"ABCDEF"[cell / SPACE]}${cell % SPACE + 1}"

    override val pages = charts.shuffled(random).mapIndexed { index, chart ->
        Page("Asteroides: mapa ${index + 1}") {
            hint("Solo vale el mapa que tiene los dos satélites 🛰️ donde los ve el astronauta. Guíalo casilla a casilla, sin ir en diagonal ni chocar.")
            grid(SPACE, List(SPACE * SPACE) {
                when (it) {
                    in chart.rocks -> Cell("☄️", color = Paint.RED.color, says = "${spot(it)}, asteroide")
                    in chart.beacons -> Cell("🛰️", color = Paint.BLUE.color, says = "${spot(it)}, satélite")
                    else -> Cell(spot(it))
                }
            }, thin = true)
        }
    }

    override fun touch(action: JSONObject): Boolean? {
        val cell = action.optInt("to", -1)
        if (cell !in beside(ship)) return null
        if (cell in chart.rocks) return false
        ship = cell
        return if (ship == goal) true else null
    }

    override fun answer(): JSONObject {
        val steps = distances(goal, chart.rocks)
        return act("to" to beside(ship).filter { it in steps }.minBy(steps::getValue))
    }

    override fun ScreenBuilder.panel() {
        hint("Lleva la nave 🚀 de ${spot(ship)} a ${spot(goal)} 🏁. Hay asteroides que tú no ves: di dónde están los satélites 🛰️ y ve solo por donde te digan.")
        grid(SPACE, List(SPACE * SPACE) { cell ->
            val go = if (cell in beside(ship)) act("to" to cell) else null
            when (cell) {
                ship -> Cell("🚀", mark = Mark.CHOSEN, says = "${spot(cell)}, la nave")
                goal -> Cell("🏁", go, says = "${spot(cell)}, la meta")
                in chart.beacons -> Cell("🛰️", go, color = Paint.BLUE.color, says = "${spot(cell)}, satélite")
                else -> Cell(spot(cell), go, dim = go == null)
            }
        }, thin = true, look = "radar")
    }
}

/** De cuatro letras y parecidas entre sí, para que no baste con la primera. */
private val RadioWords = (
    "LUNA CUNA TUNA DUNA LONA LOMA GOMA COMA CAMA RAMA DAMA FAMA CASA CAPA CARA VARA RARA PARA PATA RATA LATA LASA PASA MASA MESA PESA " +
        "PATO GATO DATO RATO FARO CARO RARO TORO CORO LORO POLO SOLO BOLO LOBO ROBO GLOBO MAPA TAPA PAPA ROPA COPA SOPA PINO VINO CINE NUBE TUBO CUBO"
    ).split(" ").filter { it.length == 4 }

private val Morse = "• —,— • • •,— • — •,— • •,•,• • — •,— — •,• • • •,• •,• — — —,— • —,• — • •,— —,— •,— — —,• — — •,— — • —,• — •,• • •,—,• • —,• • • —,• — —,— • • —,— • — —,— — • •".split(",")

/** Llega una palabra en morse: el alfabeto está en dos páginas, y la frecuencia de cada palabra, en otra. */
private class Radio(random: Random) : HoustonModule("📻", "Radio", hard = true) {
    private val word = RadioWords.random(random)
    private val words = (RadioWords - word).shuffled(random).sortedByDescending { other -> other.indices.count { other[it] == word[it] } }.take(9).plus(word).sorted()
    private val tunes = words.zip((501..599).shuffled(random).map { "3,$it" }).toMap()
    private val offered = (tunes.values - tunes.getValue(word)).shuffled(random).take(5).plus(tunes.getValue(word)).sorted()

    override val pages = listOf('A'..'M', 'N'..'Z').map { letters ->
        Page("Morse: de la ${letters.first} a la ${letters.last}") {
            hint("Busca las letras que te dicten. Las que falten las tiene la otra página de morse.")
            grid(2, letters.map { Cell("$it   ${Morse[it - 'A']}") }, thin = true)
        }
    } + Page("Radio: frecuencias") {
        hint("Primero hay que descifrar la palabra con las páginas de morse. Después, que toque su frecuencia.")
        grid(2, words.flatMap { listOf(Cell(it, color = Paint.BLUE.color), Cell(tunes.getValue(it))) }, thin = true)
    }

    override fun touch(action: JSONObject) = action.optString("tune").takeIf { it in offered }?.let { it == tunes[word] }
    override fun answer() = act("tune" to tunes.getValue(word))

    override fun ScreenBuilder.panel() {
        hint("Di cada letra con puntos y rayas. Después, sintoniza la frecuencia que te digan.")
        display(word.toList().joinToString("   ") { Morse[it - 'A'].replace(" ", "") }, "Mensaje recibido, ${word.length} letras")
        grid(3, offered.map { Cell(it, act("tune" to it), sub = "MHz") }, look = "keys")
    }
}

/** Según su color y lo que lleva escrito le toca un procedimiento, que está en otra página. */
private class BigButton(random: Random, private val ship: Ship) : HoustonModule("🔴", "Botón") {
    private class Procedure(val text: String, val times: (Ship) -> Int)

    private val labels = listOf("ABORTAR", "PULSAR", "PELIGRO", "NO TOCAR")
    private val paint = Paint.entries.random(random)
    private val label = labels.random(random)
    private val procedures: List<Procedure>
    private val table = List(Paint.entries.size * labels.size) { random.nextInt(6) }
    private var pushes = 0

    init {
        val numbers = (2..7).shuffled(random)
        val (one, other) = ShipChecks.shuffled(random)
        fun either(check: ShipCheck, yes: Int, no: Int) = Procedure("Si ${check.text}, $yes veces. Si no, $no veces.") { if (check.holds(it)) yes else no }
        procedures = listOf(
            either(one, numbers[0], numbers[1]),
            either(other, numbers[2], numbers[3]),
            Procedure("Una vez por batería, y ${numbers[4]} más.") { it.batteries + numbers[4] },
            Procedure("Dos veces por batería.") { it.batteries * 2 },
            Procedure("Lo que diga la última cifra de la serie, y una vez más.") { it.serial % 10 + 1 },
            Procedure("${numbers[5]} veces.") { numbers[5] },
        ).shuffled(random)
    }

    private fun procedure(paint: Paint, label: String) = table[paint.ordinal * labels.size + labels.indexOf(label)]
    private val times get() = procedures[procedure(paint, label)].times(ship)

    override val pages = Paint.entries.chunked(2).map { paints ->
        Page("Botones ${paints.joinToString(" y ") { it.plural }}") {
            hint("Pregunta de qué color es y qué pone. La letra es su procedimiento, que está en otra página.")
            grid(3, listOf(Cell("Pone…")) + paints.map { Cell(it.title, color = it.color) } + labels.flatMap { label -> listOf(Cell(label)) + paints.map { Cell("${'A' + procedure(it, label)}") } }, flat = true)
        }
    } + Page("Botones: procedimientos") {
        hint("La letra sale de las páginas de botones, según el color y lo que pone.")
        panel("Cuántas veces se pulsa", procedures.mapIndexed { index, it -> Line("${'A' + index}. ${it.text}") })
    }

    override fun touch(action: JSONObject): Boolean? {
        if (action.has("push")) pushes++
        if (action.has("reset")) pushes = 0
        if (!action.has("ready")) return null
        return (pushes == times).also { pushes = 0 }
    }

    override fun answer() = act((if (pushes < times) "push" else if (pushes == times) "ready" else "reset") to true)

    override fun ScreenBuilder.panel() {
        hint("Di el color y lo que pone. Púlsalo las veces que te digan y toca «Listo».")
        push(paint.color, label, act("push" to true), "$pushes", if (pushes == 1) "vez" else "veces")
        main("Listo", act("ready" to true), enabled = pushes > 0)
        button("Volver a contar desde cero", act("reset" to true), enabled = pushes > 0)
    }
}

/** Cuatro luces: la cifra de cada una depende de su color y de su sitio, y al final se cambia algo según el modelo de la nave. */
private class Code(random: Random, private val ship: Ship) : HoustonModule("🔢", "Código") {
    private class Twist(val text: String, val apply: (List<Int>) -> List<Int>)

    private val lights = List(4) { Paint.entries.random(random) }
    private val digits = List(lights.size) { (0..9).shuffled(random).take(Paint.entries.size) }
    private val twists = Models.zip(
        listOf(
            Twist("Escribid el código al revés.") { it.reversed() },
            Twist("Cambiad entre sí la primera cifra y la última.") { listOf(it[3], it[1], it[2], it[0]) },
            Twist("Cambiad entre sí las dos cifras del medio.") { listOf(it[0], it[2], it[1], it[3]) },
            Twist("Sumad 1 a cada cifra. Un 9 pasa a ser un 0.") { code -> code.map { (it + 1) % 10 } },
            Twist("Dejadlo tal cual.") { it },
        ).shuffled(random),
    ).toMap()
    private val right = twists.getValue(ship.model).apply(lights.mapIndexed { index, it -> digits[index][it.ordinal] }).joinToString("")

    override val pages = lights.indices.chunked(2).map { places ->
        Page("Código: luces ${places.joinToString(" y ") { "${it + 1}" }}") {
            hint("Busca el color de cada luz y apunta su cifra. Antes de probar el código, hay que mirar el ajuste final.")
            grid(3, listOf(Cell("")) + places.map { Cell("Luz ${it + 1}") } + Paint.entries.flatMap { paint -> listOf(Cell(paint.title, color = paint.color)) + places.map { Cell("${digits[it][paint.ordinal]}") } }, flat = true)
        }
    } + Page("Código: ajuste final") {
        hint("Con las cuatro cifras ya apuntadas, pregunta el modelo de la nave.")
        panel("", twists.flatMap { (model, twist) -> listOf(Line(model, strong = true), Line("➡️ ${twist.text}")) })
    }

    override fun touch(action: JSONObject) = action.optString("code").takeIf(String::isNotEmpty)?.let { it == right }
    override fun answer() = act("code" to right)

    override fun ScreenBuilder.panel() {
        hint("Di los colores de las luces en orden. Te dirán qué escribir.")
        lamps(lights.map { it.title to it.color })
        keypad("code", "Las cuatro cifras", 4)
        main("Probar el código", act(), needs = "code")
    }
}

/** Cuatro pasos: qué tecla toca depende de la pantalla y de las que ya se han pulsado. */
private class Memory(random: Random) : HoustonModule("🧠", "Memoria", hard = true) {
    /** Dice qué tecla toca, contando desde 0, con las teclas del paso y las ya pulsadas (su sitio y su número). */
    private class Rule(val text: String, val key: (List<Int>, List<Pair<Int, Int>>) -> Int)

    private val screens = List(STEPS) { random.nextInt(1, 5) }
    private val keys = List(STEPS) { (1..4).shuffled(random) }
    private val done = mutableListOf<Pair<Int, Int>>()
    private val rules = List(4) {
        List(STEPS) { step ->
            val place = random.nextInt(4)
            val before = if (step == 0) 0 else random.nextInt(step)
            // El primer paso no puede mirar atrás, y los demás casi siempre lo hacen.
            when (if (step == 0) random.nextInt(2) else random.nextInt(1, 6)) {
                0 -> Rule("La tecla del ${Places[place]} sitio") { _, _ -> place }
                1 -> Rule("La tecla con el ${place + 1}") { keys, _ -> keys.indexOf(place + 1) }
                2, 3 -> Rule("El mismo sitio que en el paso ${before + 1}") { _, past -> past[before].first }
                else -> Rule("El mismo número que en el paso ${before + 1}") { keys, past -> keys.indexOf(past[before].second) }
            }
        }
    }

    override val pages = listOf(1..2, 3..4).map { shown ->
        Page("Memoria: pantallas ${shown.first} y ${shown.last}") {
            hint("Pregunta en qué paso está y qué número sale en la pantalla.")
            shown.forEach { screen -> panel("Si sale un $screen", rules[screen - 1].mapIndexed { step, it -> Line("Paso ${step + 1}: ${it.text.replaceFirstChar(Char::lowercase)}") }) }
        }
    }

    private val right get() = rules[screens[done.size] - 1][done.size].key(keys[done.size], done)

    override fun touch(action: JSONObject): Boolean? {
        val key = action.optInt("key", -1)
        // El paso evita que un toque doble cuente para el siguiente.
        if (key !in 0..3 || action.optInt("at") != done.size) return null
        if (key != right) return false
        done += key to keys[done.size][key]
        return if (done.size == STEPS) true else null
    }

    override fun answer() = act("key" to right, "at" to done.size)

    override fun ScreenBuilder.panel() {
        val step = done.size.coerceAtMost(STEPS - 1)
        display("${screens[step]}", "Paso ${step + 1} de $STEPS")
        grid(4, keys[step].mapIndexed { place, it -> Cell("$it", act("key" to place, "at" to step), says = "Tecla $it, ${Places[place]} sitio") }, look = "keys")
        hint("Di el paso y la pantalla. Recuerda el sitio y el número de cada tecla que pulses: te los preguntarán.")
    }

    private companion object {
        const val STEPS = 4
        val Places = listOf("primer", "segundo", "tercer", "cuarto")
    }
}

fun houstonModules(random: Random, ship: Ship): List<HoustonModule> =
    listOf(Cables(random, ship), Signals(random), Asteroids(random), Radio(random), BigButton(random, ship), Code(random, ship), Memory(random))

/**
 * Reparte cada capítulo del manual entre [people] personas: nadie tiene un capítulo entero si puede haber otro que lo comparta, y
 * todos tienen alguna página de cada uno. Solo se repiten páginas cuando hay más personas que páginas.
 */
fun dealPages(chapters: List<List<Page>>, people: Int, random: Random): List<List<Page>> {
    val hands = List(people) { mutableListOf<Page>() }
    for (pages in chapters) {
        val first = random.nextInt(people)
        val mixed = pages.shuffled(random)
        repeat(maxOf(people, pages.size)) { hands[(first + it) % people] += mixed[it % pages.size] }
    }
    return hands.map { hand -> chapters.flatten().filter { it in hand } }
}

/** Una persona ve las averías de la nave y las demás se reparten el manual para arreglarlas. Todos contra el reloj, sin enseñarse el móvil. */
class HoustonRoom(names: List<String>, private val calm: Boolean, private val random: Random = Random) : TableGame(names, FREE_ROUNDS) {
    private enum class Phase { INTRO, PLAY, RESULT }

    private var phase = Phase.INTRO
    private var astronaut = names.indices.random(random)
    private var ship = Ship(random)
    private var modules = emptyList<HoustonModule>()

    /** Las páginas del manual que tiene cada persona, y cuál mira. Sin ninguna, el índice. */
    private var manuals = emptyList<List<Page>>()
    private val open = IntArray(names.size) { INDEX }
    private var missions = 0
    private var fixed = 0
    private var errors = 0
    private var ticks = 0
    private var moves = 0
    private var news = ""
    private var noise = "tick"

    /** Quienes ya han leído lo que les toca. */
    private val ready = mutableSetOf<Int>()

    /** Astronautas que no han aparecido en esta misión. */
    private var skipped = 0

    /** A un bot no se le puede preguntar nada: ni va en la nave ni tiene manual. */
    override var bots = emptySet<Int>()
        set(value) {
            val changes = value != field
            field = value
            if (changes) reseat()
        }

    init {
        prepare()
    }

    private fun prepare() {
        ship = Ship(random)
        val all = houstonModules(random, ship).shuffled(random)
        val last = modules.map { it.name }
        // Mejor las que no han salido en la misión anterior.
        modules = all.filter { missions > 0 || !it.hard }.sortedBy { it.name in last }.take((missions + 2).coerceAtMost(MOST_MODULES)).shuffled(random)
        // El manual trae también las páginas de las averías que no van a salir.
        val readers = peopleIn(everyone() - astronaut, bots)
        val hands = dealPages(all.map { it.pages }, readers.size, random).iterator()
        manuals = names.indices.map { if (it in readers) hands.next() else emptyList() }
        ready.clear()
        open.fill(INDEX)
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

    override val pending get() = if (phase == Phase.INTRO) everyone() - ready else emptyList()
    override val wait get() = if (phase == Phase.INTRO) Wait("$step$missions$astronaut", pending, TURN_SECONDS, Wait.Kind.READY) else super.wait

    private fun reseat() {
        if (phase == Phase.INTRO) {
            astronaut = orderFrom(astronaut, peopleIn(everyone(), bots)).first()
            return prepare()
        }
        // Las páginas de quien se ha ido se las queda quien menos tenga, detrás de las suyas.
        val left = everyone().filter { it != astronaut && it !in bots }
        if (phase == Phase.PLAY && left.isNotEmpty()) bots.filter { manuals[it].isNotEmpty() }.forEach { gone ->
            val heir = left.minBy { manuals[it].size }
            manuals = manuals.mapIndexed { player, pages -> if (player == heir) pages + (manuals[gone] - pages.toSet()) else if (player == gone) emptyList() else pages }
        }
    }
    override val step get() = "$phase$round"
    override fun stepFor(player: Int) = "$phase$round-$astronaut-" + if (player == astronaut) "$fixed-$errors" else "p${open[player]}"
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
            phase == Phase.INTRO -> {
                if (action.has("ready")) ready += player
                if (pending.isEmpty()) phase = Phase.PLAY
            }
            phase == Phase.RESULT -> if (player == 0 && action.has("next")) {
                skipped = 0
                nextRound()
                astronaut = orderFrom(astronaut + 1, peopleIn(everyone(), bots)).first()
                prepare()
            }
            player == astronaut -> touch(action)
            action.has("page") -> action.optInt("page").let { if (it == INDEX || it in manuals[player].indices) open[player] = it }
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

    /** Sin manual se puede empezar, pero no sin astronauta: le toca al siguiente, salvo que no quede nadie. */
    override fun force() {
        if (astronaut in ready || ++skipped >= peopleIn(everyone(), bots).size) {
            phase = Phase.PLAY
            return
        }
        astronaut = orderFrom(astronaut + 1, peopleIn(everyone(), bots)).first()
        prepare()
    }

    override fun ScreenBuilder.show(player: Int) {
        val isAstronaut = player == astronaut
        val name = names[astronaut]
        look(if (phase == Phase.PLAY && !isAstronaut) "paper" else "console")
        if (phase == Phase.RESULT) {
            sound(if (success) "hit" else "boom", "end$round")
            big(if (success) "🚀 ¡Misión superada!" else "💥 La nave ha explotado")
            hint(if (success) "Os sobraban $seconds segundos." + if (missions + 1 < MOST_MODULES) " En la siguiente habrá una avería más." else " En la siguiente tendréis menos tiempo." else "$news Con otro astronauta seguro que sale.")
            grid(modules.size, modules.mapIndexed { index, it -> Cell(it.icon, sub = it.name, mark = if (index < fixed) Mark.RIGHT else Mark.WRONG, says = "${it.name}, " + if (index < fixed) "arreglada" else "sin arreglar") }, look = "keys")
            display("$missions", if (missions == 1) "misión superada" else "misiones superadas")
            if (player == 0 && !success) hint("Si alguien se ha ido, sal con la flecha de arriba para empezar sin él.")
            between(player, if (success) "Siguiente misión" else "Volver a intentarlo")
            return
        }
        if (phase == Phase.INTRO) {
            hint("Misión ${missions + 1} · ${modules.size} averías · ${duration(seconds)}")
            if (isAstronaut) {
                you("Eres el astronauta")
                card("🧑‍🚀 Tu nave tiene averías", "Tú las ves, pero no sabes arreglarlas", Game.HOUSTON.color)
                hint("Los demás tienen el manual. Las averías salen de una en una: di de qué es cada una, cuenta lo que ves y haz lo que te digan. A los tres fallos, explota.")
            } else {
                soon("Tienes el manual")
                card("📖 $name está en la nave", "Tú sabes arreglarla, pero no la ves", Game.HOUSTON.color)
                hint((if (names.size > 2) "Tenéis el manual repartido: cada uno ve páginas distintas, y suele hacer falta juntar varias. " else "Tienes el manual entero, y suele hacer falta mirar varias páginas. ") + "Las averías salen de una en una. A los tres fallos, explota.")
            }
            hint("Que nadie enseñe su móvil.")
            if (player in pending) main("Listo", act("ready" to true)) else note("Empieza cuando ${if (pending.size > 3) "${pending.size} personas" else pending.names()} ${if (pending.size == 1) "esté listo" else "estén listos"}.")
            return
        }
        time(seconds)
        if (moves > 0) sound(noise, moves)
        val left = MAX_ERRORS - errors
        if (noise == "foul") soon("❌ $news ${if (left == 1) "¡Al próximo, explota!" else "Quedan $left."}") else you((if (noise == "hit") "✅ ¡Arreglado! " else "") + if (isAstronaut) "Cuenta lo que ves" else "Pregunta a $name qué ve")
        val state = "Avería ${fixed + 1} de ${modules.size}"
        val lives = "Fallos: ${"❌".repeat(errors)}${"⚪".repeat(left)}"
        if (!isAstronaut) {
            // De qué es la avería lo tiene que decir el astronauta.
            hint("$state · $lives")
            manual(player)
            return
        }
        val module = modules[fixed]
        hint("$state: ${module.icon} ${module.name} · $lives")
        with(module) { panel() }
        // La placa de la nave, atornillada debajo del panel.
        grid(3, listOf(Cell(ship.model, sub = "modelo"), Cell("Nº ${ship.serial}", sub = "serie"), Cell("${ship.batteries} 🔋", sub = if (ship.batteries == 1) "1 batería" else "${ship.batteries} baterías")), flat = true, look = "plate")
    }

    private fun ScreenBuilder.manual(player: Int) {
        val pages = manuals[player]
        val now = open[player]
        if (now == INDEX) {
            title(if (names.size > 2) "Índice de tus páginas" else "Índice del manual")
            if (pages.isEmpty()) return hint("Las páginas las tienen los demás. Ayuda de oído hasta la siguiente misión.")
            hint("Pregunta de qué es la avería y busca su página." + if (names.size > 2) " Las que no tienes las tienen los demás." else "")
            grid(2, pages.mapIndexed { index, it -> Cell("${index + 1}. ${it.title}", act("page" to index)) }, flat = true, look = "keys")
            return
        }
        grid(3, listOf(
            Cell("◀", act("page" to (now + pages.size - 1) % pages.size), says = "Página anterior"),
            Cell("Índice", act("page" to INDEX), sub = "pág. ${now + 1} de ${pages.size}"),
            Cell("▶", act("page" to (now + 1) % pages.size), says = "Página siguiente"),
        ), flat = true, look = "keys")
        title(pages[now].title)
        pages[now].show(this)
    }

    private fun duration(seconds: Int) = "${seconds / 60}:${"%02d".format(seconds % 60)}"

    override fun ScreenBuilder.end(player: Int) {
        sound("hit", "end")
        big(if (missions == 1) "Habéis superado 1 misión" else "Habéis superado $missions misiones")
        hint(if (missions == 0) "Houston, tenemos un problema…" else "¡Buen trabajo, equipo!")
    }

    private companion object {
        const val INDEX = -1
    }
}
