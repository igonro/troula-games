package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject

/** Sin límite de rondas: se juega hasta que el anfitrión quiera parar. */
const val FREE_ROUNDS = 0

/** Lo que se elige antes de jugar a uno de los juegos de [Tables]. */
data class TableOptions(
    /** Rondas, o [FREE_ROUNDS]. */
    val rounds: Int = FREE_ROUNDS,
    /** Posición de la modalidad elegida en [TableSpec.variants]. */
    val variant: Int = 0,
    val extra: Boolean = false,
    /** Segundos entre bolas del Bingo. */
    val seconds: Int = 7,
    /** Si en el Bingo se ven también las bolas anteriores. */
    val history: Boolean = false,
    /** Juegos que se han quitado del torneo o de los minijuegos. */
    val excluded: Set<Game> = emptySet(),
)

fun act(vararg values: Pair<String, Any>) = JSONObject(mapOf(*values))

/** Casilla de una cuadrícula o respuesta para elegir. Con [act] se puede tocar. */
class Cell(
    val text: String,
    val act: JSONObject? = null,
    val color: Color? = null,
    val mark: Mark = Mark.NONE,
    val sub: String = "",
    val dim: Boolean = false,
    /** Solo ocupa el hueco. */
    val blank: Boolean = false,
    /** Lo que lee un lector de pantalla, si no basta con el texto. */
    val says: String = "",
    /** Un hueco entre tarjetas en [ScreenBuilder.timeline]. */
    val gap: Boolean = false,
)

/** Una persona en el marcador: su puesto, su sitio en la mesa (que da el color de su ficha) y lo que lleva. */
class Standing(val name: String, val value: String, val place: Int, val seat: Int, val me: Boolean = false, val gain: Int = 0, val penalty: Boolean = false)

/** Una línea de un panel: lo de la izquierda, lo de la derecha y si es la de quien mira. [gain] sale aparte, con un saltito. */
class Line(val text: String, val value: String = "", val strong: Boolean = false, val gain: Int = 0)

/**
 * Carta de una baraja. Con [act] se puede tocar o jugar. [id] la distingue de las iguales para poder ordenarlas, y con [fresh] entra
 * como si se acabara de robar.
 */
class Face(
    val title: String = "",
    val icon: String = "",
    val sub: String = "",
    val color: Color? = null,
    val act: JSONObject? = null,
    val mark: Mark = Mark.NONE,
    val dim: Boolean = false,
    val back: Boolean = false,
    /** Hueco vacío en la mesa. */
    val slot: Boolean = false,
    val id: String = "",
    val fresh: Boolean = false,
    val says: String = "",
    /** Lo que va en las esquinas. Si no, el icono. */
    val corner: String = "",
)

/** Alguien sentado a la mesa, con lo que tiene delante. [seat] da el color de su ficha y [count], cuántos dados, letras o cartas. */
class Place(
    val name: String,
    val seat: Int,
    val value: String = "",
    val count: Int = 0,
    val me: Boolean = false,
    /** Le toca. */
    val active: Boolean = false,
    /** Ya no juega. */
    val out: Boolean = false,
    val mark: Mark = Mark.NONE,
    /** Las cartas de su montón, en [ScreenBuilder.piles]. */
    val faces: List<Face> = emptyList(),
    /** Al tocarlo en [ScreenBuilder.seats]. */
    val act: JSONObject? = null,
)

/** Un barco en el mar: sus casillas y si ya se ha hundido. */
class Boat(val cells: List<Int>, val sunk: Boolean)

/** Cable de una avería, con su color escrito en una etiqueta. */
class Wire(val color: Color, val name: String, val says: String, val act: JSONObject?, val cut: Boolean = false)

/**
 * Describe una pantalla con piezas que pintan igual la aplicación (BlocksScreen.kt) y el navegador (web.html). Así cada juego se
 * escribe una sola vez, con sus textos, en el móvil del anfitrión.
 */
class ScreenBuilder {
    private var content = JSONArray()
    private val actions = JSONArray()
    private val frames = JSONArray()
    val json = JSONObject()

    private fun add(type: String, vararg values: Pair<String, Any>) {
        content.put(act("t" to type, *values))
    }

    /** Franja de arriba: verde si hay que hacer algo ya. */
    fun you(text: String) = bar("YOU", text)
    /** Hay que estar atento, porque es el siguiente. */
    fun soon(text: String) = bar("SOON", text)
    fun wait(text: String) = bar("WAIT", text)
    private fun bar(kind: String, text: String) {
        json.put("turn", act("kind" to kind, "text" to text))
    }

    /** Segundos que quedan. */
    fun time(left: Int) {
        json.put("left", left)
    }

    /** Suena una vez al cambiar [id]. [name] es un sonido de Effects: hit, foul, pass, boom, timeUp o tick. */
    fun sound(name: String, id: Any) {
        json.put("sound", "$name:$id")
    }

    /** Confeti, una sola vez por [id]. Solo al terminar algo que se ha ganado. */
    fun cheer(id: Any) {
        json.put("cheer", "$id")
    }

    /** Lo lee en voz alta el móvil del anfitrión. */
    fun say(text: String) {
        json.put("say", text)
    }

    fun big(text: String) = add("big", "text" to text)
    fun title(text: String) = add("title", "text" to text)
    fun hint(text: String) = add("hint", "text" to text)
    /** Una carta con el marco de [color] o, con [filled], pintada entera. */
    fun card(text: String, sub: String = "", color: Color? = null, filled: Boolean = false) = add("card", "text" to text, "sub" to sub, "color" to color.css(), "filled" to filled)
    fun panel(title: String, lines: List<Line>) = add(
        "panel",
        "title" to title,
        "lines" to JSONArray(lines.map { act("text" to it.text, "value" to it.value, "strong" to it.strong, "gain" to it.gain) }),
    )

    /**
     * Marcador con la ficha de cada persona, del primero al último. Con [podium], el del final: los primeros suben al podio.
     * Si hay más de [limit] fichas, sin contar las del podio, se ven unas pocas y un botón que las enseña todas.
     */
    fun scores(title: String, people: List<Standing>, podium: Boolean = false, limit: Int = if (podium) 3 else 6) = add(
        "scores",
        "title" to title,
        "podium" to podium,
        "limit" to limit,
        "lines" to JSONArray(
            people.map {
                act("text" to it.name, "value" to it.value, "place" to it.place, "strong" to it.me, "gain" to it.gain, "penalty" to it.penalty, "color" to sideColor(it.seat % SideCount).css())
            },
        ),
    )

    /** Una recta con el número de verdad clavado con una chincheta y lo que ha dicho cada uno, con su ficha. */
    fun numberLine(answer: Long, label: String, guesses: List<Triple<Int, String, Long>>) = add(
        "line",
        "answer" to answer,
        "label" to label,
        "guesses" to JSONArray(
            guesses.map { (seat, name, value) ->
                act("name" to name, "value" to value, "text" to spaced(value), "color" to sideColor(seat % SideCount).css())
            },
        ),
    )

    /** Tarjetas colgadas de una línea, de menos a más, con huecos entre ellas para colocar la nueva. */
    fun timeline(cells: List<Cell>, top: String, bottom: String) = add("timeline", "cells" to cells.json(), "top" to top, "bottom" to bottom)

    /** Semáforo de salida: rojo mientras hay que esperar y verde al dar la salida. Se toca entero. */
    fun signal(green: Boolean, act: JSONObject) = add("signal", "green" to green, "act" to act)

    /** Un cronómetro con el segundo [target] en rojo. Con [second] negativo, la aguja se esconde. */
    fun stopwatch(second: Int, target: Int, act: JSONObject? = null) = add("stopwatch", "second" to second, "target" to target, "act" to (act ?: JSONObject.NULL))

    /** El premio encima de una trituradora, que tiembla más cuanto más sube. Con [shredded], ya se lo ha comido. */
    fun shredder(prize: String, step: Int, shredded: Boolean) = add("shredder", "prize" to prize, "step" to step, "shredded" to shredded)

    /** Todos en corro, cada uno con su ficha. [value] va encima de la ficha, como la patata de quien la tiene, y [chosen] sale marcado. */
    fun corro(people: List<Standing>, center: String, chosen: Int) = add(
        "corro",
        "center" to center,
        "people" to JSONArray(people.map { act("name" to it.name, "tag" to it.value, "me" to it.me, "chosen" to (it.seat == chosen), "color" to sideColor(it.seat % SideCount).css()) }),
    )

    fun progress(label: String, value: Int, max: Int) = add("progress", "label" to label, "value" to value, "max" to max)

    /** Opciones grandes, una debajo de otra o en dos columnas. */
    fun options(cells: List<Cell>, columns: Int = 1) = add("options", "columns" to columns, "cells" to cells.json())

    /** Cuadrícula de casillas cuadradas o, con [flat], más bajas. Con [thin] son las más bajas, para muchas filas. */
    fun grid(columns: Int, cells: List<Cell>, flat: Boolean = false, thin: Boolean = false, look: String = "") =
        add("grid", "columns" to columns, "cells" to cells.json(), "flat" to flat, "thin" to thin, "look" to look)

    /**
     * Cuadrícula en la que se tocan varias casillas antes de enviar nada. Al completar [count] manda «picks» en el orden en que se
     * han tocado. Con [order] solo vale tocarlas en ese orden, y los fallos se cuentan en «errors».
     */
    fun picker(columns: Int, cells: List<Cell>, count: Int, repeats: Boolean = false, numbered: Boolean = false, order: List<Int>? = null, flat: Boolean = false, look: String = "") = add(
        "grid", "columns" to columns, "cells" to cells.json(), "flat" to flat, "pick" to count, "repeats" to repeats, "numbered" to numbered,
        "order" to JSONArray(order.orEmpty()), "look" to look,
    )

    /**
     * Cartas en la mesa o, con [hand], la mano de quien mira, que puede ordenarlas a su gusto. Con [play] se elige una y se juega con
     * un botón que lo dice. Sin él, tocar una carta la envía. [size]: 0, pequeñas; 1, normales; 2, una grande. Con
     * [squat] son más bajas, para que quepan muchas filas. Sin cartas, no pinta nada.
     */
    fun cards(faces: List<Face>, hand: String = "", play: String = "", size: Int = 1, label: String = "", squat: Boolean = false) = if (faces.isEmpty()) Unit else add(
        "cards", "hand" to hand, "play" to play, "size" to size, "label" to label,
        "cards" to JSONArray(faces.map { it.json() }), "squat" to squat,
    )

    private fun Face.json() = act("title" to title).also {
        if (icon.isNotEmpty()) it.put("icon", icon)
        if (sub.isNotEmpty()) it.put("sub", sub)
        if (color != null) it.put("color", color.css())
        if (act != null) it.put("act", act)
        if (mark != Mark.NONE) it.put("mark", mark.name)
        if (dim) it.put("dim", true)
        if (back) it.put("back", true)
        if (slot) it.put("slot", true)
        if (id.isNotEmpty()) it.put("id", id)
        if (fresh) it.put("new", true)
        if (says.isNotEmpty()) it.put("says", says)
        if (corner.isNotEmpty()) it.put("corner", corner)
    }

    private fun List<Place>.places() = JSONArray(
        map {
            act(
                "name" to it.name, "value" to it.value, "count" to it.count, "me" to it.me, "active" to it.active, "out" to it.out,
                "mark" to if (it.mark == Mark.NONE) "" else it.mark.name, "color" to sideColor(it.seat % SideCount).css(),
                "cards" to JSONArray(it.faces.map { face -> face.json() }),
            ).putOpt("act", it.act)
        },
    )

    /** La gente sentada a la mesa con lo que tiene delante: «cup», un cubilete; «boat», su barco; «rack», su atril; «card», una carta. */
    fun seats(kind: String, people: List<Place>) = add("seats", "kind" to kind, "people" to people.places())

    /** El montón de cartas de cada uno, sobre su tapete. */
    fun piles(people: List<Place>) = add("piles", "people" to people.places())

    /** Lo que ha dicho alguien, en un bocadillo que sale de su ficha. */
    fun speech(name: String, seat: Int, text: String, sub: String = "") =
        add("speech", "name" to name, "text" to text, "sub" to sub, "color" to sideColor(seat % SideCount).css())

    /**
     * El mar con sus barcos. En [cells] van las casillas: WRONG es un impacto y RIGHT, agua. [latest] es el último disparo y [fleet],
     * los barcos que hay que buscar, con su tamaño y si ya se han hundido.
     */
    fun sea(size: Int, cells: List<Cell>, boats: List<Boat>, latest: Int = -1, label: String = "", fleet: List<Pair<Int, Boolean>> = emptyList()) = add(
        "sea", "size" to size, "cells" to cells.json(), "latest" to latest, "label" to label,
        "boats" to JSONArray(boats.map { act("cells" to JSONArray(it.cells), "sunk" to it.sunk) }),
        "fleet" to JSONArray(fleet.map { act("size" to it.first, "sunk" to it.second) }),
    )

    /**
     * Pista de carreras de ida y vuelta. [squares] son los animales de cada casilla, de abajo arriba, y la última es la meta.
     * [rolls] es lo que ha sacado el dado de cada animal en este tramo, o 0 si falta por tirar.
     */
    fun race(racers: List<Cell>, squares: List<List<Int>>, rolls: List<Int>, order: List<Int>) = add(
        "race", "racers" to racers.json(), "squares" to JSONArray(squares.map { JSONArray(it) }), "rolls" to JSONArray(rolls), "order" to JSONArray(order),
    )

    /** La carpeta de un caso, con su hoja, las pistas pegadas y, al cerrarlo, un sello con [stamp]. [good] es si se ha resuelto. */
    fun case(number: String, title: String, text: String, clues: List<String> = emptyList(), solution: String = "", stamp: String = "", good: Boolean = false, stars: Int = -1) = add(
        "case", "number" to number, "title" to title, "text" to text, "clues" to JSONArray(clues), "solution" to solution, "stamp" to stamp, "good" to good, "stars" to stars,
    )

    /** Carta redonda con símbolos de distintos tamaños, como las del Dobble. [big] es la grande, la que se toca. */
    fun spots(cells: List<Cell>, color: Color, big: Boolean) = add("spots", "cells" to cells.json(), "color" to color.css(), "big" to big)

    /** Dados. Con 0, tapado. Cada [roll] distinto rueda una vez antes de enseñar los números. */
    fun dice(
        values: List<Int>,
        roll: String = "",
        color: Color? = null,
        marks: List<Mark>? = null,
        big: Boolean = false,
        says: String = "",
        /** Lo que se envía al tocar cada dado. */
        acts: List<JSONObject?>? = null,
        /** Nombre de quien los tiene, a la izquierda. */
        label: String = "",
    ) = add(
        "dice", "values" to JSONArray(values), "roll" to roll, "color" to color.css(), "big" to big, "says" to says, "label" to label,
        "marks" to JSONArray(marks.orEmpty().map { if (it == Mark.NONE) "" else it.name }),
        "acts" to JSONArray(acts.orEmpty().map { it ?: JSONObject.NULL }),
    )

    fun wires(wires: List<Wire>) = add(
        "wires",
        "wires" to JSONArray(wires.map { act("color" to it.color.css(), "name" to it.name, "says" to it.says, "cut" to it.cut).apply { it.act?.let { action -> put("act", action) } } }),
    )

    /** Botón grande de los que se aprietan, con una pantallita que dice [count]. */
    fun push(color: Color, label: String, act: JSONObject?, count: String = "", sub: String = "") =
        add("push", "color" to color.css(), "label" to label, "count" to count, "sub" to sub).also { if (act != null) content.getJSONObject(content.length() - 1).put("act", act) }

    /** Luces encendidas, con el nombre de su color. */
    fun lamps(lamps: List<Pair<String, Color>>) = add("lamps", "lamps" to JSONArray(lamps.map { (text, color) -> act("text" to text, "color" to color.css()) }))

    /** Teclado de números que escribe en el campo [id], como [field]. */
    fun keypad(id: String, label: String, max: Int) = add("keypad", "id" to id, "label" to label, "max" to max)

    /** La maleta de La maleta, en el suelo, con [text] al lado. */
    fun suitcase(text: String) = add("suitcase", "text" to text)

    /** Sirena que destella. */
    fun siren() = add("siren")

    /** Nota secreta escrita a mano. Con [name], lleva ese título en lugar del de quien mira. */
    fun secret(text: String, name: String = "") = add("secret", "text" to text, "name" to name)

    /** Un resultado en grande, con lo que es debajo. */
    fun result(text: String, sub: String) = add("result", "text" to text, "sub" to sub)

    /** Pantalla de cristal oscuro con letras verdes. */
    fun display(text: String, sub: String = "") = add("display", "text" to text, "sub" to sub)

    /** El bombo del bingo, que da una vuelta con cada bola, las últimas que han salido y un texto al lado. [before] son las anteriores. */
    fun balls(numbers: List<Int>, text: String, color: Color, before: List<Int> = emptyList(), small: Boolean = false) =
        add("balls", "numbers" to JSONArray(numbers), "text" to text, "color" to color.css(), "before" to JSONArray(before), "small" to small)

    /** Cartón de bingo de papel. Las casillas sin texto son los huecos y las que llevan marca, los números tapados o, con WRONG, tachados. Con [stamp] lleva un sello encima. */
    fun ticket(title: String, note: String, color: Color, columns: Int, cells: List<Cell>, small: Boolean = false, stamp: String = "") =
        add("ticket", "title" to title, "note" to note, "color" to color.css(), "columns" to columns, "cells" to cells.json(), "small" to small, "stamp" to stamp)

    /**
     * Ruleta de la suerte con sus gajos. Se para en [at]; cada [spin] distinto la hace girar una vez antes, igual en todas las
     * pantallas. Con [act] se gira tocándola o arrastrándola.
     */
    fun wheel(slots: List<Cell>, at: Int, spin: Int, act: JSONObject?, says: String) =
        add("wheel", "slots" to slots.json(), "at" to at, "spin" to spin, "says" to says).also { if (act != null) content.getJSONObject(content.length() - 1).put("act", act) }

    /** Diccionario con una pestaña por letra y la definición en su página. La marcada con CHOSEN es la de ahora; si no hay, sale [who]. */
    fun dictionary(cells: List<Cell>, who: String, title: String, text: String) = add("dictionary", "cells" to cells.json(), "who" to who, "title" to title, "text" to text)

    /** Panel de letras de La Ruleta. Las ocultas son «_». */
    fun letters(words: List<String>) = add("letters", "words" to JSONArray(words))

    /** Texto o número que se escribe. Se envía con el nombre [id] al tocar el botón que lo pide. */
    fun field(id: String, label: String, max: Int, number: Boolean = false) = add("field", "id" to id, "label" to label, "max" to max, "number" to number)

    fun main(text: String, act: JSONObject, needs: String = "", enabled: Boolean = true) = button("main", text, act, needs, enabled)
    fun button(text: String, act: JSONObject, enabled: Boolean = true) = button("button", text, act, "", enabled)
    private fun button(type: String, text: String, act: JSONObject, needs: String, enabled: Boolean) {
        actions.put(act("t" to type, "text" to text, "act" to act, "needs" to needs, "enabled" to enabled))
    }

    /** A quién se espera, con la ficha de todos. */
    fun waiting(names: List<String>) = add("waiting", "names" to JSONArray(names))

    /** Indicación junto a los botones. */
    fun note(text: String) {
        actions.put(act("t" to "hint", "text" to text))
    }

    /**
     * Lo que se ve durante [ms] antes que lo demás. Cada móvil lleva su propio tiempo, así que la conexión no da ventaja a nadie.
     */
    fun frame(ms: Int, build: ScreenBuilder.() -> Unit) {
        val inner = ScreenBuilder().apply(build)
        // Si lo dice, el fotograma lleva su propia franja de turno y su sonido, para no destripar lo que viene después.
        frames.put(act("ms" to ms, "ui" to inner.content, "actions" to inner.actions).apply { listOf("turn", "sound").forEach { inner.json.opt(it)?.let { value -> put(it, value) } } })
    }

    /** Se envía solo cuando terminan los [frame]. */
    fun auto(act: JSONObject) {
        json.put("auto", act)
    }

    fun build(): JSONObject {
        if (frames.length() > 0) json.put("frames", frames)
        return json.put("ui", content).put("actions", actions)
    }

    private fun List<Cell>.json() = JSONArray(
        map {
            act("text" to it.text).apply {
                it.act?.let { act -> put("act", act) }
                it.color?.let { color -> put("color", color.css()) }
                if (it.mark != Mark.NONE) put("mark", it.mark.name)
                if (it.sub.isNotEmpty()) put("sub", it.sub)
                if (it.dim) put("dim", true)
                if (it.blank) put("blank", true)
                if (it.says.isNotEmpty()) put("says", it.says)
                if (it.gap) put("gap", true)
            }
        },
    )
}

fun Color?.css() = if (this == null) "" else "#%06X".format(toArgb() and 0xFFFFFF)

/**
 * Juego cuya pantalla se describe con [ScreenBuilder]. Funciona igual con un móvil por persona que pasando uno solo.
 * Una partida son rondas, y entre una y otra el anfitrión decide cuándo seguir.
 */
abstract class TableGame(protected val names: List<String>, protected val rounds: Int = 1) : RoomGame {
    /** Todos miran el mismo móvil, así que hay que decir los nombres en lugar de «te toca». */
    open var onePhone = false

    protected var round = 1
    protected val scores = IntArray(names.size)
    var over = false
        private set

    /** Quienes tienen algo que hacer ahora mismo. Con un solo móvil, se le pasa al primero. */
    abstract val pending: List<Int>

    /** Si lo que ve cada uno no lo pueden ver los demás. Con un solo móvil, antes de enseñarlo se pide pasarlo. */
    open val secret: Boolean get() = true

    /** Gana quien menos puntos tenga. */
    protected open val lowWins get() = false
    protected open val unit get() = ""

    /** Segundos que tiene cada uno cuando se le espera. */
    protected open val patience get() = TURN_SECONDS

    /** Se decide hablando, así que se puede pedir más tiempo todas las veces que haga falta. */
    protected open val talks get() = false

    /** El juego ya enseña cuánto queda. */
    protected open val ownClock get() = false

    override val wait: Wait?
        get() = when {
            over -> null
            pending.isNotEmpty() -> Wait(step, pending, patience, talk = talks, silent = ownClock)
            // Si el anfitrión tiene un botón para seguir, se está viendo un resultado.
            ScreenBuilder().apply { show(0) }.build().getJSONArray("actions").objects().any { it.optJSONObject("act")?.has("next") == true } -> nextWait(step)
            else -> null
        }

    override fun skip(alone: Boolean) = if (pending.isNotEmpty()) force() else act(0, act((if (alone && rounds == FREE_ROUNDS) "finish" else "next") to true))

    protected val isLastRound get() = rounds != FREE_ROUNDS && round >= rounds
    protected fun everyone() = names.indices.toList()

    /** Resultado de cada persona, de forma que siempre sea mejor el más alto. */
    protected open fun standing(): List<Int> = scores.map { if (lowWins) -it else it }

    override val coins: List<Int>? get() = if (over) prizes(standing()) else null

    final override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when {
            // Un toque de más, o que llega tarde, no puede contar para lo siguiente.
            over || action.has("step") && action.getString("step") != stepFor(player) -> Unit
            action.has("finish") -> if (isHost) finish()
            action.has("force") -> if (isHost) force()
            else -> play(player, action)
        }
    }

    protected abstract fun play(player: Int, action: JSONObject)

    /** Juega de cualquier manera por quienes faltan, porque se han ido o tardan demasiado. */
    protected abstract fun force()
    protected fun finish() {
        over = true
    }

    /** Pasa de ronda o termina. Devuelve si hay otra. */
    protected fun nextRound(): Boolean {
        if (isLastRound) finish() else round++
        return !over
    }

    override fun view(player: Int): JSONObject {
        val builder = ScreenBuilder()
        if (over) builder.end(player) else builder.show(player)
        return builder.build().put("phase", if (over) "END" else "PLAY").put("step", if (over) "end" else stepFor(player))
            .put("force", !over && player == 0 && pending.any { it != 0 } && 0 !in pending).put("waiting", JSONArray(pending.map(names::get)))
    }

    /** Al cambiar, la pantalla vuelve arriba, se olvida lo que se estaba escribiendo y dejan de valer los toques de antes. */
    protected abstract val step: String
    open fun stepFor(player: Int) = step
    protected abstract fun ScreenBuilder.show(player: Int)

    protected open fun ScreenBuilder.end(player: Int) {
        val best = standing().max()
        val winners = names.indices.filter { standing()[it] == best }
        sound("hit", "end")
        cheer("end")
        big(if (winners.size == names.size && winners.size > 1) "¡Empate!" else if (winners.size > 1) "Ganan ${winners.names()}" else "Gana ${names[winners.single()]}")
        ranking(player, podium = true)
    }

    // Piezas que se repiten en casi todos los juegos.

    protected fun List<Int>.names() = map(this@TableGame.names::get).joined()

    /** Clasificación, del primero al último. Con [gains], lo que acaba de sumar cada uno, sobran los «puntos» o las «monedas». */
    protected fun ScreenBuilder.ranking(player: Int, title: String = "Clasificación", gains: List<Int>? = null, podium: Boolean = false, limit: Int = if (podium) 3 else 6, penalties: Boolean = false) {
        val standing = standing()
        // Sin puntos todavía, nadie va primero.
        val blank = scores.all { it == 0 }
        scores(
            title,
            names.indices.sortedByDescending { standing[it] }.map {
                Standing(names[it], "${scores[it]}${if (gains != null && " €" !in unit) "" else if (scores[it] in listOf(1, -1)) unit.removeSuffix("s") else unit}".replace('-', '−'), if (blank) 0 else standing.count { other -> other > standing[it] } + 1, it, !onePhone && it == player, gains?.get(it) ?: 0, penalties)
            },
            podium,
            limit,
        )
    }

    /** De quién es el turno y cuánto falta para el de [player]. [order] son los siguientes turnos, empezando por el actual. */
    protected fun ScreenBuilder.turn(player: Int, order: List<Int>, todo: String = "") {
        val active = names[order.first()]
        val place = order.indexOf(player)
        val details = if (todo.isEmpty()) "" else ": $todo"
        when {
            onePhone -> you("Turno de $active$details")
            place == 0 -> you("Te toca$details")
            place == 1 -> soon("Juega $active. ¡Después vas tú!")
            place > 1 -> wait("Juega $active. Te toca dentro de $place turnos")
            else -> wait("Turno de $active")
        }
    }

    /** Todos hacen algo a la vez. Quien ya ha terminado ve a quién se espera. */
    protected fun ScreenBuilder.together(player: Int, todo: String) {
        when {
            onePhone -> you("${names[player]}: ${todo.replaceFirstChar(Char::lowercase)}")
            player in pending -> you(todo)
            else -> wait("Esperando a ${if (pending.size > 3) "${pending.size} personas" else pending.names()}")
        }
    }

    /** Botones entre rondas. Solo los tiene el anfitrión. */
    protected fun ScreenBuilder.between(player: Int, next: String = "Siguiente ronda") {
        if (player != 0) {
            note("${names[0]} continúa cuando estéis listos.")
            return
        }
        if (rounds == FREE_ROUNDS) button("Terminar partida", act("finish" to true))
        main(if (isLastRound) "Ver resultado" else next, act("next" to true))
    }

    protected fun ScreenBuilder.roundTitle() {
        if (rounds != 1) hint(if (rounds == FREE_ROUNDS) "Ronda $round" else "Ronda $round de $rounds")
    }

    /** Quienes van detrás de [first], en el orden en que se sientan. */
    protected fun orderFrom(first: Int, among: List<Int> = everyone()) = names.indices.map { (first + it) % names.size }.filter { it in among }
}

/** «Ana, Leo y Sol». */
fun List<String>.joined() = if (size < 2) joinToString() else dropLast(1).joinToString(", ") + (if (last().startsWith("I") || last().startsWith("Hi")) " e " else " y ") + last()

private val Prizes = listOf(5, 3, 2, 1)

/** Explica los puntos de [prizes]. Si solo hay vencedores y vencidos, no hace falta contarlos todos. */
fun prizesHelp(gains: List<Int>) = when {
    gains.all { it == 1 } -> "Empate: 1 punto para cada uno."
    gains.all { it == Prizes.first() || it == 0 } -> "Quien gana suma 5 puntos."
    else -> "El primero gana 5 puntos, ${listOf("el segundo 3", "el tercero 2", "los demás 1").take(gains.size - 2).joinToString(", ")} y el último, nada."
}

/** Puntos según el puesto. El último no se lleva nada y, si empatan todos, cada uno se lleva uno. */
fun prizes(standing: List<Int>): List<Int> {
    val worst = standing.min()
    if (standing.all { it == worst }) return standing.map { 1 }
    return standing.map { score -> if (score == worst) 0 else Prizes.getOrElse(standing.count { it > score }) { 1 } }
}
