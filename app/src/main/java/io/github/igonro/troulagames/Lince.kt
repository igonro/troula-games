package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val ORDER = 7
/** Lo que se busca en una carta antes de pasar a otra. */
private const val LOOK_SECONDS = 60
private const val BLOCK_SECONDS = 2
private const val SHOW_SECONDS = 3

// Todos existen en Android 10 (Emoji 12.0) y en los navegadores actuales, y se distinguen bien entre sí.
internal val LinceSymbols = listOf(
    "🐶", "🐱", "🐸", "🐵", "🐔", "🐧", "🐙", "🐢", "🐟", "🐝", "🦋", "🐌", "🐘", "🐪", "🌵", "🌲", "🍄", "🌻", "🍁", "🌈", "⚡", "❄️", "🔥", "🌙", "⭐", "☂️", "🍎", "🍌", "🍇",
    "🍓", "🍋", "🍕", "🍦", "🍩", "🎂", "⚽", "🏀", "🎲", "🎈", "🎁", "🎸", "🎺", "🎨", "🚗", "🚲", "✈️", "🚀", "⛵", "⏰", "🔑", "💡", "✂️", "🔔", "👻", "👑", "👓", "❤️",
    "🦊", "🦉", "🦈", "🦆", "🦇", "🦒", "🦓", "🦔", "🦕", "🦙", "🦚", "🦜", "🦞", "🦩", "🦥", "🥑", "🥐", "🥕", "🥨", "🥦", "🥪", "🥧", "🥥", "🧇", "🧅", "🧃", "🛸", "🪐", "🧭",
    "🧲", "🧸", "🧹", "🧩", "🛹", "🪁", "🪀", "🪂", "🥊", "🥁", "🪓", "🤿", "🧯", "🧦",
)

/** Cartas de ocho símbolos en las que dos cualesquiera tienen siempre uno en común, y solo uno. */
fun linceDeck(): List<List<Int>> {
    // Son las rectas de un plano proyectivo de orden 7.
    val first = List(ORDER + 1) { line -> listOf(0) + List(ORDER) { 1 + line * ORDER + it } }
    val rest = (0 until ORDER).flatMap { slope ->
        List(ORDER) { start -> listOf(1 + slope) + List(ORDER) { column -> 1 + ORDER * (column + 1) + (slope * column + start) % ORDER } }
    }
    return first + rest
}

/** Cada uno busca el símbolo que su carta comparte con la del centro. Quien antes lo toca se queda la del centro. */
class LinceRoom(names: List<String>, rounds: Int, private val random: Random = Random) : TableGame(names, rounds) {
    private val deck = linceDeck().map { it.shuffled(random) }
    /** En cada partida se eligen 57 símbolos al azar del repertorio. */
    private val symbols = LinceSymbols.shuffled(random).take(deck.size)
    private val hands: MutableList<List<Int>>
    private var center: List<Int>

    /** Lo que ha tardado cada uno de los que han acertado, según su propio móvil. */
    private val found = mutableMapOf<Int, Int>()
    private val blocked = IntArray(names.size)
    private val misses = IntArray(names.size)

    /** Quien se ha llevado la carta y qué símbolo era, mientras se enseña. */
    private var winner = -1
    private var symbol = 0
    private var ticks = 0

    init {
        val cards = deck.shuffled(random)
        hands = cards.take(names.size).toMutableList()
        center = cards[names.size]
    }

    override val unit get() = " cartas"
    override val pending get() = emptyList<Int>()
    override val step get() = "$round-${winner >= 0}"
    override val tickMs = MINI_TICK_MS

    override fun play(player: Int, action: JSONObject) {
        val choice = action.optInt("symbol", -1)
        if (winner >= 0 || player in found || blocked[player] > 0 || choice !in hands[player]) return
        if (choice !in center) {
            blocked[player] = ticksIn(BLOCK_SECONDS)
            misses[player]++
            return
        }
        // Se espera un poco por si a otro le ha llegado antes y su mensaje viene de camino.
        if (found.isEmpty()) ticks = 1
        found[player] = action.optInt("ms", Int.MAX_VALUE)
    }

    override fun tick() {
        if (over) return
        names.indices.forEach { if (blocked[it] > 0) blocked[it]-- }
        if (found.isEmpty() || ticks-- > 0) return
        if (winner < 0) {
            winner = found.keys.minBy(found::getValue)
            symbol = hands[winner].first(center::contains)
            scores[winner]++
            ticks = ticksIn(SHOW_SECONDS)
        } else {
            hands[winner] = center
            winner = -1
            nextCard()
        }
    }

    private fun nextCard() {
        found.clear()
        blocked.fill(0)
        center = deck.filter { it !in hands && it != center }.random(random)
        nextRound()
    }

    /** Basta con que alguien lo encuentre. Si no, se cambia la carta. */
    override val wait get() = if (over || winner >= 0 || found.isNotEmpty()) null else Wait(step, everyone(), LOOK_SECONDS, Wait.Kind.GROUP)
    override fun skip(alone: Boolean) = if (alone && rounds == FREE_ROUNDS) finish() else nextCard()

    override fun force() = Unit

    override fun ScreenBuilder.show(player: Int) {
        if (winner >= 0) {
            sound(if (player == winner) "hit" else "pass", "$round")
            if (player == winner) you("¡Te la llevas!") else wait("Se la lleva ${names[winner]}")
            // Las dos cartas, con el símbolo que compartían marcado.
            fun marked(card: List<Int>) = card.map { Cell(symbols[it], mark = if (it == symbol) Mark.RIGHT else Mark.NONE, dim = it != symbol) }
            spots(marked(center), Game.LINCE.color, big = false)
            spots(marked(hands[winner]), sideColor(winner % SideCount), big = false)
            ranking(player, "")
            if (rounds == FREE_ROUNDS && player == 0) button("Terminar partida", act("finish" to true))
            return
        }
        val waits = blocked[player] > 0
        if (waits) {
            sound("foul", misses[player])
            wait("¡Ese no! Espera un momento")
        } else {
            you("Toca en tu carta el símbolo que se repite")
        }
        hint(if (rounds == FREE_ROUNDS) "Carta $round del centro" else "Carta $round de $rounds")
        spots(center.map { Cell(symbols[it]) }, Game.LINCE.color, big = false)
        spots(hands[player].map { Cell(symbols[it], if (waits || player in found) null else act("symbol" to it), dim = waits, mark = if (player in found && it in center) Mark.RIGHT else Mark.NONE) }, Color(0xFF63BDFF), big = true)
        // Debajo de las cartas, para no quitarles sitio.
        if (rounds == FREE_ROUNDS && player == 0) options(listOf(Cell("Terminar partida", act("finish" to true))))
    }
}
