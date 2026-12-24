package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val FLOWERS = 3
private const val WINS = 2
private const val FLOWER = "🌸"
private const val SKULL = "💀"

/**
 * Cada uno tiene tres flores y una calavera, y las va poniendo boca abajo. Después se apuesta a cuántas flores se es capaz de levantar
 * sin encontrar una calavera, empezando siempre por las propias.
 */
class FloresRoom(names: List<String>, private val random: Random = Random) : TableGame(names) {
    private enum class Phase { FIRST, PLACE, BID, FLIP, RESULT }

    /** Cartas de una persona. En [pile] están las que ha puesto, de abajo arriba, y verdadero es la calavera. */
    private class Hand(var flowers: Int = FLOWERS, var skull: Boolean = true) {
        val pile = mutableListOf<Boolean>()
        var flipped = 0
        val size get() = flowers + if (skull) 1 else 0
        val flowersLeft get() = flowers - pile.count { !it }
        val hasSkull get() = skull && true !in pile
        val hidden get() = pile.size - flipped
    }

    private var phase = Phase.FIRST
    private val hands = names.map { Hand() }
    private var active = names.indices.random(random)
    private var first = active
    private var bid = 0

    /** La apuesta que está eligiendo quien juega, antes de confirmarla. */
    private var offer = 0
    private var bidder = -1
    private var passed = mutableSetOf<Int>()
    private var moves = 0
    private var news = ""

    /** De quién era la calavera que se ha levantado, o nadie. */
    private var skullOf = -1
    private var winner = -1

    private val alive get() = names.indices.filter { hands[it].size > 0 }
    private val total get() = hands.sumOf { it.pile.size }
    private val flipped get() = hands.sumOf { it.flipped }
    private fun next(player: Int, among: List<Int> = alive) = orderFrom(player, among).first { it != player }

    override val unit get() = " estrellas"
    override val pending
        get() = when (phase) {
            Phase.FIRST -> alive.filter { hands[it].pile.isEmpty() }
            Phase.PLACE, Phase.BID -> listOf(active)
            Phase.FLIP -> listOf(bidder)
            Phase.RESULT -> emptyList()
        }
    override val step get() = "$phase$moves"
    override fun standing() = names.indices.map { (if (it == winner) 1000 else 0) + scores[it] * 100 + hands[it].size }

    override fun play(player: Int, action: JSONObject) {
        val hand = hands[player]
        if (phase == Phase.RESULT) {
            if (player == 0 && action.has("next")) if (winner >= 0) finish() else deal()
            return
        }
        if (player !in pending) return
        val amount = action.optInt("bid")
        if (action.has("offer")) offer = action.getInt("offer")
        val flip = action.optInt("flip", -1)
        when {
            action.has("skull") && (phase == Phase.FIRST || phase == Phase.PLACE) -> {
                val skull = action.getBoolean("skull")
                if (if (skull) !hand.hasSkull else hand.flowersLeft == 0) return
                hand.pile += skull
                if (phase == Phase.PLACE) {
                    news = "${names[player]} pone otra carta."
                    advance(next(player))
                } else if (pending.isEmpty()) {
                    news = "Todos tenéis una carta en la mesa."
                    phase = Phase.PLACE
                    advance(first)
                }
            }
            amount in bid + 1..total && (phase == Phase.PLACE || phase == Phase.BID) -> {
                bid = amount
                bidder = player
                news = ""
                phase = Phase.BID
                moves++
                if (bid == total) startFlipping() else nextBidder()
            }
            action.has("pass") && phase == Phase.BID -> {
                passed += player
                news = "${names[player]} se planta."
                nextBidder()
            }
            flip in alive && phase == Phase.FLIP && hands[flip].hidden > 0 -> flip(flip)
        }
    }

    private fun advance(player: Int) {
        active = player
        offer = 0
        moves++
    }

    private fun nextBidder() {
        val left = alive.filter { it !in passed && it != bidder }
        if (left.isEmpty()) startFlipping() else advance(next(active, left + active))
    }

    /** Primero se levantan todas las propias. */
    private fun startFlipping() {
        phase = Phase.FLIP
        moves++
        while (phase == Phase.FLIP && hands[bidder].hidden > 0) flip(bidder)
    }

    private fun flip(owner: Int) {
        val hand = hands[owner]
        val skull = hand.pile[hand.pile.size - 1 - hand.flipped]
        hand.flipped++
        moves++
        news = "$FLOWER ${names[owner]} tenía una flor."
        if (skull) {
            skullOf = owner
            // Se pierde una carta al azar, sin que nadie sepa cuál.
            val own = hands[bidder]
            if (random.nextInt(own.size) < own.flowers) own.flowers-- else own.skull = false
            if (alive.size == 1) winner = alive.single()
            phase = Phase.RESULT
        } else if (flipped == bid) {
            skullOf = -1
            if (++scores[bidder] == WINS) winner = bidder
            phase = Phase.RESULT
        }
    }

    private fun deal() {
        first = if (hands[bidder].size > 0) bidder else next(bidder)
        hands.forEach {
            it.pile.clear()
            it.flipped = 0
        }
        bid = 0
        bidder = -1
        passed.clear()
        news = ""
        phase = Phase.FIRST
        moves++
    }

    override fun force() {
        val player = pending.firstOrNull() ?: return
        val hand = hands[player]
        when (phase) {
            Phase.FIRST -> pending.forEach { play(it, act("skull" to (hands[it].flowersLeft == 0))) }
            Phase.PLACE -> if (hand.flowersLeft > 0) play(player, act("skull" to false)) else play(player, act("bid" to 1))
            Phase.BID -> play(player, act("pass" to true))
            else -> play(player, act("flip" to alive.first { hands[it].hidden > 0 }))
        }
    }

    private val flower get() = Face("Flor", FLOWER, color = Color(0xFFFF94CB))
    private val skull get() = Face("Calavera", SKULL, color = Color(0xFF6B6386))

    /** Los montones de la mesa, uno por persona. Quien levanta toca la carta de arriba del que quiera. */
    private fun ScreenBuilder.table(player: Int, flips: Boolean) = names.indices.forEach { owner ->
        val hand = hands[owner]
        val top = hand.pile.size - 1 - hand.flipped
        val label = listOfNotNull(names[owner], "⭐".repeat(scores[owner]).ifEmpty { null }, "fuera".takeIf { hand.size == 0 }, "se planta".takeIf { owner in passed }).joinToString(" ")
        val pile = hand.pile.mapIndexed { index, isSkull ->
            val face = if (isSkull) skull else flower
            when {
                index > top -> Face(face.title, face.icon, color = face.color, mark = if (isSkull) Mark.WRONG else Mark.RIGHT, id = "$owner-$index", fresh = true)
                // Las propias se ven, porque nadie más mira este móvil.
                owner == player -> Face(face.title, face.icon, color = face.color, dim = true, id = "$owner-$index", says = "${face.title}, boca abajo")
                else -> Face(back = true, color = Color(0xFF8E3B5B), id = "$owner-$index", act = if (flips && index == top && owner != bidder) act("flip" to owner) else null, says = if (flips && index == top) "Levantar una carta de ${names[owner]}" else "Carta boca abajo")
            }
        }
        cards(pile.ifEmpty { listOf(Face(slot = true, says = "Sin cartas")) }, size = 0, label = label)
    }

    /** Las cartas que quedan en la mano, para poner una. */
    private fun ScreenBuilder.placing(hand: Hand, canPlace: Boolean) = cards(
        List(hand.flowersLeft) { index -> Face(flower.title, flower.icon, "Si la levantan, sigue la apuesta", flower.color, if (canPlace) act("skull" to false) else null, id = "flor$index") } +
            listOfNotNull(skull.takeIf { hand.hasSkull }?.let { Face(it.title, it.icon, "Si la levantan, quien apuesta pierde", it.color, if (canPlace) act("skull" to true) else null, id = "calavera") }),
        hand = "flores",
        play = if (canPlace) "Poner" else "",
    )

    override fun ScreenBuilder.show(player: Int) {
        val hand = hands[player]
        look("felt")
        if (phase == Phase.RESULT) {
            sound(if (skullOf >= 0) "boom" else "hit", moves)
            if (skullOf >= 0) {
                big("$SKULL ¡Calavera de ${names[skullOf]}!")
                hint("${names[bidder]} quería levantar $bid y pierde una carta para siempre.${if (hands[bidder].size == 0) " Se ha quedado sin ninguna." else ""}")
            } else {
                big("$FLOWER ¡${names[bidder]} lo consigue!")
                hint("Ha levantado ${if (bid == 1) "una flor" else "$bid flores"} sin encontrar una calavera. Con $WINS estrellas se gana.")
            }
            table(player, flips = false)
            if (winner >= 0) hint("¡${names[winner]} gana la partida!")
            if (player == 0) main(if (winner >= 0) "Ver resultado" else "Siguiente ronda", act("next" to true)) else note("${names[0]} continúa cuando estéis listos.")
            return
        }
        if (moves > 0) sound("tick", moves)
        val order = when (phase) {
            Phase.BID -> orderFrom(active, alive.filter { it !in passed && it != bidder })
            Phase.FLIP -> listOf(bidder)
            else -> orderFrom(active, alive)
        }
        when {
            hand.size == 0 -> wait("Ya no te quedan cartas")
            phase == Phase.FIRST -> together(player, "Pon una carta boca abajo")
            phase == Phase.FLIP -> if (player == bidder) you("Levanta ${bid - flipped} más: toca un montón") else wait("${names[bidder]} levanta cartas")
            phase == Phase.BID && player == bidder -> wait("Tu apuesta es la más alta. ${names[active]} la sube o se planta")
            phase == Phase.BID && player in passed -> wait("Te has plantado. Decide ${names[active]}")
            else -> turn(player, order, if (phase == Phase.PLACE) "pon otra carta o apuesta" else "sube o plántate")
        }
        if (news.isNotEmpty()) hint(news)
        if (bid > 0) card("$bid ${if (bid == 1) "flor" else "flores"}", "${names[bidder]} dice que puede ${if (bid == 1) "levantarla" else "levantarlas"}", Game.FLORES.color)
        table(player, flips = phase == Phase.FLIP && player == bidder)
        val mine = player in pending
        if (hand.size > 0 && phase != Phase.FLIP) {
            if (phase == Phase.FIRST && mine && scores.all { it == 0 }) hint("Gana quien consiga $WINS estrellas.")
            placing(hand, mine && (phase == Phase.FIRST || phase == Phase.PLACE))
        }
        if (!mine) return
        when (phase) {
            Phase.PLACE -> {
                title("O di cuántas flores levantas")
                bids()
            }
            Phase.BID -> {
                title("Sube la apuesta")
                button("Me planto", act("pass" to true))
                bids()
                hint("Si te plantas, ya no apuestas más en esta ronda. Si nadie sube, ${names[bidder]} levanta las cartas.")
            }
            else -> Unit
        }
    }

    private fun ScreenBuilder.bids() {
        val chosen = offer.coerceIn(bid + 1, total)
        grid(6, (bid + 1..total).map { Cell("$it", act("offer" to it), mark = if (it == chosen) Mark.CHOSEN else Mark.NONE) }, flat = true, look = "keys")
        main("Apuesto ${if (chosen == 1) "1 flor" else "$chosen flores"}", act("bid" to chosen))
    }
}
