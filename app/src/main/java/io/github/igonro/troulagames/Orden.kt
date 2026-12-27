package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.random.Random
import org.json.JSONObject

/** Tarjetas que salen en cada ronda con un móvil por persona. */
private const val CARDS = 5

/** Las que caben en la fila sin que la pantalla se haga eterna. */
private const val LONGEST = 7

private val CardColor = Color(0xFFFFE9A8)

private class Dated(line: String) {
    val text = line.substringBefore('|')
    val shown = line.substringAfter('|')
    val value = shown.replace(',', '.').toDouble()
}

/** Cada ronda es un tema. Hay que colocar cada tarjeta en su sitio de una fila ordenada, que va creciendo. */
class OrdenRoom(names: List<String>, rounds: Int, private val random: Random = Random, private val draw: () -> Pair<String, List<String>>) : TableGame(names, rounds) {
    private var theme = ""
    private var order = ""
    private var measure = ""
    private var deck = emptyList<Dated>()
    private var line = emptyList<Dated>()
    private var card = Dated("|0")
    private var placed = 0
    private var turn = random.nextInt(names.size)

    /** Hueco que ha elegido cada uno. */
    private val guesses = mutableMapOf<Int, Int>()
    private var solved = false

    init {
        deal()
    }

    private fun deal() {
        val (title, cards) = draw()
        title.split('|').let { (name, how, unit) ->
            theme = name
            order = how
            measure = unit
        }
        deck = cards.shuffled(random).map(::Dated)
        line = listOf(deck.first())
        deck = deck.drop(1)
        nextCard()
    }

    /** Saca otra tarjeta. Si no queda ninguna que valga, termina el tema. */
    private fun nextCard(): Boolean {
        // Con dos cosas casi iguales, colocarlas sería cuestión de suerte.
        card = deck.firstOrNull { new -> line.none { abs(it.value - new.value) <= if (measure.isEmpty()) 0.0 else abs(it.value) * 0.05 } } ?: return false
        deck = deck - card
        placed++
        guesses.clear()
        solved = false
        return true
    }

    private fun fits(slot: Int) = line.take(slot).all { it.value < card.value } && line.drop(slot).all { it.value > card.value }

    /** Si es la última tarjeta del tema. Con un solo móvil, todos colocan las mismas. */
    private val isLast get() = placed >= if (!onePhone) CARDS else if (names.size < 4) names.size * 2 else names.size
    private val active get() = turn % names.size
    override val unit get() = " puntos"
    override val secret get() = false

    /** Con un solo móvil se juega por turnos, para no pasarlo tantas veces. */
    override val pending get() = if (solved) emptyList() else if (onePhone) listOf(active) else everyone() - guesses.keys
    override val step get() = "$round-$turn-$solved"

    override fun botHint(player: Int): JSONObject? = if (player in pending) act("slot" to (0..line.size).first(::fits)) else null

    override fun play(player: Int, action: JSONObject) {
        if (solved) {
            if (player != 0 || !action.has("next")) return
            line = (line + card).sortedBy { it.value }.let { if (it.size > LONGEST) it - it.random(random) else it }
            turn++
            if (!isLast) {
                // Si se acaban las tarjetas, se sigue con otro tema para que a todos les toque lo mismo.
                if (!nextCard()) deal()
            } else if (nextRound()) {
                // Colocar la primera es lo más fácil, así que cada ronda empieza otra persona.
                turn++
                placed = 0
                deal()
            }
            return
        }
        val slot = action.optInt("slot", -1)
        if (player in pending && slot in 0..line.size) guesses[player] = slot
        if (pending.isEmpty() || onePhone && guesses.isNotEmpty()) solve()
    }

    override fun force() {
        if (!solved) solve()
    }

    private fun solve() {
        solved = true
        guesses.forEach { (player, slot) -> if (fits(slot)) scores[player]++ }
    }

    /** Lo que va arriba y abajo de la línea, sacado de cómo se ordena: «De lo más antiguo a lo más reciente». */
    private val ends get() = Regex("^Del? (.+?) al? (.+)$").find(order)?.destructured?.let { (first, last) -> first.replaceFirstChar(Char::uppercase) to last.replaceFirstChar(Char::uppercase) } ?: ("" to "")

    private fun shown(card: Dated) = if (measure.isNotEmpty()) "${card.text} · ${if (',' in card.shown) card.shown else spacedSigned(card.shown.toLong())} $measure" else "${if (card.value < 0) "${card.shown.drop(1)} a. C." else card.shown} · ${card.text}"
    private fun spacedSigned(number: Long) = if (number < 0) "−${spaced(-number)}" else spaced(number)

    override fun ScreenBuilder.show(player: Int) {
        hint(if (rounds == 1) theme else "Tema $round: $theme")
        if (solved) {
            val right = guesses.filterValues(::fits).keys.sorted()
            sound(if (player in right || onePhone && right.isNotEmpty()) "hit" else "foul", "solved$turn")
            big(if (onePhone) (if (right.isEmpty()) "No va ahí" else "¡Muy bien, ${names[right.single()]}!") else if (player in right) "¡Bien colocada!" else if (player in guesses) "No iba ahí" else "Sin responder")
            if (!onePhone) hint(if (right.isEmpty()) "No ha acertado nadie." else "${if (right.size == 1) "Acierta" else "Aciertan"} ${right.names()}.")
            // La tarjeta nueva viaja a su sitio de la línea.
            timeline((line + card).sortedBy { it.value }.map { Cell(shown(it), color = CardColor, mark = if (it === card) Mark.RIGHT else Mark.NONE, says = if (it === card) "${shown(it)}, la nueva" else "") }, ends.first, ends.second)
            if (isLast) {
                ranking(player)
                between(player, "Siguiente tema")
            } else if (player == 0) {
                main("Siguiente tarjeta", act("next" to true))
            } else {
                note("${names[0]} continúa cuando estéis listos.")
            }
            return
        }
        together(player, "Toca el hueco en el que va")
        card(card.text, order)
        val own = guesses[player]
        timeline(
            (0..line.size).flatMap { slot ->
                val gap = Cell(if (own == slot) card.text else "＋", if (own == null) act("slot" to slot) else null, mark = if (own == slot) Mark.CHOSEN else Mark.NONE, dim = own != null && own != slot, says = "Colocar en el hueco ${slot + 1}", gap = true)
                listOfNotNull(gap, line.getOrNull(slot)?.let { Cell(shown(it), color = CardColor) })
            },
            ends.first,
            ends.second,
        )
    }
}
