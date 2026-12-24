package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val CARDS = 104
private const val HAND = 10
private const val ROWS = 4
private const val FULL = 5
private const val PLACE_SECONDS = 2
private val Sticky = listOf(Color(0xFFFFFFFF), Color(0xFFFFE9A8), Color(0xFFFFCB3D), Color(0xFFFFA36B), Color(0xFFFF7D6E))

/** Puntos malos de cada carta. */
fun stickiness(card: Int) = if (card == 55) 7 else if (card % 11 == 0) 5 else if (card % 10 == 0) 3 else if (card % 5 == 0) 2 else 1

/** Todos eligen una carta a la vez y se colocan de menor a mayor en cuatro filas. Quien pone la sexta de una fila se la lleva. */
class PringaRoom(names: List<String>, rounds: Int, private val random: Random = Random) : TableGame(names, rounds) {
    private enum class Phase { CHOOSE, PLACE, TAKE, RESULT }

    private var phase = Phase.CHOOSE
    private var hands = emptyList<List<Int>>()
    private var rows = emptyList<List<Int>>()

    /** Cartas elegidas que aún no se han colocado. */
    private val chosen = mutableMapOf<Int, Int>()
    private val before = IntArray(names.size)
    private var ticks = 0
    private var moves = 0
    private var news = ""
    private var latest = 0

    /** Quien se acaba de llevar una fila. */
    private var stuck = -1

    init {
        deal()
    }

    private fun deal() {
        val deck = (1..CARDS).shuffled(random)
        hands = names.indices.map { deck.drop(it * HAND).take(HAND).sorted() }
        rows = deck.takeLast(ROWS).sorted().map(::listOf)
        scores.copyInto(before)
        news = ""
        latest = 0
        stuck = -1
        phase = Phase.CHOOSE
    }

    override val lowWins get() = true
    override val unit get() = " puntos"
    override val pending
        get() = when (phase) {
            Phase.CHOOSE -> everyone() - chosen.keys
            Phase.TAKE -> listOf(current)
            else -> emptyList()
        }
    override val step get() = "$phase$round-${hands.first().size}-${if (phase == Phase.CHOOSE) 0 else moves}"

    /** De quién es la siguiente carta que se coloca. */
    private val current get() = chosen.keys.minBy(chosen::getValue)

    override val tickMs = MINI_TICK_MS

    override fun tick() {
        if (!over && phase == Phase.PLACE && --ticks <= 0) place()
    }

    override fun play(player: Int, action: JSONObject) {
        when (phase) {
            Phase.CHOOSE -> {
                val card = action.optInt("card")
                if (card !in hands[player] || player in chosen) return
                chosen[player] = card
                if (pending.isEmpty()) reveal()
            }
            Phase.TAKE -> {
                val row = action.optInt("row", -1)
                if (player == current && row in rows.indices) take(row)
            }
            Phase.RESULT -> if (player == 0 && action.has("next") && nextRound()) deal()
            Phase.PLACE -> Unit
        }
    }

    override fun force() {
        when (phase) {
            Phase.CHOOSE -> {
                pending.forEach { chosen[it] = hands[it].random(random) }
                reveal()
            }
            Phase.TAKE -> take(rows.indices.minBy(::cost))
            else -> Unit
        }
    }

    private fun reveal() {
        hands = hands.mapIndexed { player, hand -> hand - chosen.getValue(player) }
        news = "Se colocan de menor a mayor."
        stuck = -1
        pause()
    }

    private fun pause() {
        phase = Phase.PLACE
        ticks = ticksIn(PLACE_SECONDS)
        moves++
    }

    private fun cost(row: Int) = rows[row].sumOf(::stickiness)

    /** Coloca la carta más baja de las que quedan, o termina la jugada. */
    private fun place() {
        stuck = -1
        if (chosen.isEmpty()) {
            phase = if (hands.first().isEmpty()) Phase.RESULT else Phase.CHOOSE
            return
        }
        val player = current
        val card = chosen.getValue(player)
        val row = rows.indices.filter { rows[it].last() < card }.maxByOrNull { rows[it].last() }
        when {
            row == null -> {
                news = "El $card de ${names[player]} es más bajo que todas las filas."
                phase = Phase.TAKE
                moves++
            }
            rows[row].size == FULL -> take(row)
            else -> {
                rows = rows.mapIndexed { index, cards -> if (index == row) cards + card else cards }
                put(player, card)
                news = "${names[player]} coloca el $card."
            }
        }
    }

    private fun take(row: Int) {
        val player = current
        val card = chosen.getValue(player)
        val price = cost(row)
        val taken = rows[row].joinToString(", ")
        scores[player] += price
        rows = rows.mapIndexed { index, cards -> if (index == row) listOf(card) else cards }
        put(player, card)
        stuck = player
        news = "💦 ¡${names[player]} se pringa! Se lleva $taken: $price ${if (price == 1) "punto" else "puntos"}."
    }

    private fun put(player: Int, card: Int) {
        chosen -= player
        latest = card
        pause()
    }

    private fun face(card: Int, act: JSONObject? = null, mark: Mark = Mark.NONE) =
        Face("$card", sub = "💧${stickiness(card)}", color = Sticky[listOf(1, 2, 3, 5, 7).indexOf(stickiness(card))].takeIf { it != Color.White } ?: Color(0xFFB9C3D6), act = act, mark = mark, id = "$card", corner = "$card", says = "$card, ${stickiness(card).let { if (it == 1) "1 punto malo" else "$it puntos malos" }}")

    override fun ScreenBuilder.show(player: Int) {
        look("felt")
        roundTitle()
        if (phase == Phase.RESULT) {
            sound("hit", "end$round")
            big("Se acabaron las cartas")
            hint(news)
            ranking(player, "Puntos malos", names.indices.map { scores[it] - before[it] })
            between(player)
            return
        }
        if (moves > 0) sound(if (stuck >= 0) "foul" else "tick", moves)
        when {
            phase == Phase.TAKE -> if (player == current) you("Tu carta no cabe: elige qué fila te llevas") else wait("${names[current]} elige qué fila se lleva")
            phase == Phase.PLACE -> wait(if (chosen.isEmpty()) (if (hands.first().isEmpty()) "Fin de la ronda" else "Enseguida elegís otra carta") else "Colocando: ${chosen.entries.sortedBy { it.value }.joinToString(" · ") { "${names[it.key]} ${it.value}" }}")
            else -> together(player, "Elige una carta")
        }
        if (news.isNotEmpty()) hint(news)
        // Cuatro filas en la mesa. La sexta carta de cada una, en el hueco rojo, se lleva la fila.
        val takes = phase == Phase.TAKE && player == current
        rows.forEachIndexed { index, cards ->
            val last = if (takes) Face("Coger", "✋", "${cost(index)}💧", Color(0xFFFF7D6E), act("row" to index), says = "Llevarte esta fila: ${cost(index)} puntos malos")
            else Face("⛔", slot = true, says = "Quien ponga aquí se lleva la fila")
            cards(cards.map { face(it, mark = if (it == latest) Mark.CHOSEN else Mark.NONE) } + List(FULL - cards.size) { Face(slot = true, says = "Hueco") } + last, size = 0)
        }
        if (hands[player].isNotEmpty()) {
            val mine = chosen[player]
            cards(hands[player].map { face(it, if (phase == Phase.CHOOSE && mine == null) act("card" to it) else null, if (it == mine) Mark.CHOSEN else Mark.NONE) }, hand = "pringa", play = "Jugar el", size = 0)
        }
        hint("Llevas ${scores[player]} 💧. Gana quien menos tenga.")
    }
}
