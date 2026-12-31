package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val START_COINS = 100
private const val CARD_PRICE = 10
private const val MAX_CARDS = 3
private const val COLUMNS = 9

/** Lo que puede tardar en salir cada bola. */
val BallSeconds = 3..20

/** Lo que se espera después de la última bola, o al cantar algo, antes de seguir. */
private const val LAST_BALL_SECONDS = 20
private const val SHOUT_SECONDS = 4

/** Lo que se ven tachados los números que no habían salido al cantar mal, antes de borrarse. */
private const val FOUL_SECONDS = 4

/** Cada cartón es de un color, para no confundir sus números con los de otro. */
internal val TicketColors = listOf(Color(0xFFD9433B), Color(0xFF2F6FD0), Color(0xFF1F8A55))

/** El de un cartón anulado. */
internal val VoidTicket = Color(0xFF8B8894)
internal const val VOID_STAMP = "ANULADO"
private val BallColors = listOf(Color(0xFFFFCB3D), Color(0xFFFF7D6E), Color(0xFF3FD3A5), Color(0xFF63BDFF), Color(0xFFB59BFF), Color(0xFFFF94CB))

/** Cartón español: 3 filas y 9 columnas con 15 números, 5 en cada fila y al menos uno en cada columna. Los huecos son 0. */
fun bingoCard(random: Random = Random): List<Int> {
    while (true) {
        val rows = List(3) { (0 until COLUMNS).shuffled(random).take(5).toSet() }
        val heights = List(COLUMNS) { column -> rows.count { column in it } }
        if (0 in heights) continue
        val columns = heights.mapIndexed { column, height ->
            val numbers = if (column == 0) 1..9 else if (column == COLUMNS - 1) 80..90 else column * 10..column * 10 + 9
            numbers.shuffled(random).take(height).sorted().toMutableList()
        }
        return rows.flatMap { row -> (0 until COLUMNS).map { if (it in row) columns[it].removeAt(0) else 0 } }
    }
}

private enum class Prize(val shout: String, val lines: Int) { LINE("¡Línea!", 1), TWO_LINES("¡Dos líneas!", 2), BINGO("¡Bingo!", 3) }

/** Algo mal cantado: el aviso, los números que no habían salido, con qué bola fue y lo que falta para que se borren. */
private class Foul(val text: String, val numbers: Set<Int>, val ball: Int, val id: Int, var ticks: Int = ticksIn(FOUL_SECONDS))

/**
 * Las bolas salen solas y cada uno marca sus cartones a mano: canta el primero que complete algo. Se puede marcar cualquier número,
 * pero al cantar se comprueba: con una línea falsa ya no se puede cantar línea en esa ronda, y con un bingo falso se anula ese cartón.
 */
class BingoRoom(
    names: List<String>,
    rounds: Int,
    /** Lo que tarda en salir otra bola. */
    private val seconds: Int,
    /** Bolas de dos en dos y con premio también para las dos líneas. */
    private val crazy: Boolean,
    /** Si se ven también las bolas anteriores. */
    private val history: Boolean,
    /** En la última ronda todo vale el doble. */
    private val doubleLast: Boolean,
    private val random: Random = Random,
) : TableGame(names, rounds) {
    private enum class Phase { BUY, DRAW, RESULT }

    private var phase = Phase.BUY
    private var cards = mutableMapOf<Int, List<List<Int>>>()
    private val marks = List(names.size) { mutableSetOf<Int>() }
    private val fouls = arrayOfNulls<Foul>(names.size)
    private var foulCount = 0

    /** Quienes ya no pueden cantar línea en esta ronda. */
    private val noLine = mutableSetOf<Int>()

    /** Los cartones anulados de cada persona, con los números que no habían salido. */
    private val voided = List(names.size) { mutableMapOf<List<Int>, Set<Int>>() }
    private var balls = emptyList<Int>()
    private var drawn = 0
    private var ticks = 0
    private var pot = 0
    private var carried = 0

    /** Quién ha ganado cada premio de esta ronda, y cuánto. */
    private val won = mutableMapOf<Prize, Pair<Int, Int>>()
    private var gains = IntArray(names.size)
    private var shout = ""

    init {
        scores.fill(START_COINS)
    }

    private val price get() = if (doubleLast && isLastRound && rounds > 1) 2 * CARD_PRICE else CARD_PRICE
    private val prizes = if (crazy) mapOf(Prize.LINE to 20, Prize.TWO_LINES to 20, Prize.BINGO to 60) else mapOf(Prize.LINE to 30, Prize.BINGO to 70)
    private val atOnce = if (crazy) 2 else 1

    override val unit get() = " monedas"
    override val secret get() = false
    override val pending get() = if (phase == Phase.BUY) everyone() - cards.keys else emptyList()
    override val step get() = "$phase$round"

    override fun play(player: Int, action: JSONObject) {
        when (phase) {
            Phase.BUY -> {
                val count = action.optInt("cards")
                if (count in 1..MAX_CARDS && player !in cards) buy(player, count)
                if (pending.isEmpty()) start()
            }
            Phase.DRAW -> if (action.has("unmark")) marks[player] -= action.optInt("unmark") else mark(player, action.optInt("mark"))
            Phase.RESULT -> if (player == 0 && action.has("next") && nextRound()) {
                phase = Phase.BUY
                cards.clear()
            }
        }
    }

    override fun force() {
        if (phase != Phase.BUY) return
        pending.forEach { buy(it, 1) }
        start()
    }

    private fun buy(player: Int, count: Int) {
        cards[player] = List(count) { bingoCard(random) }
    }

    private fun start() {
        marks.forEach { it.clear() }
        fouls.fill(null)
        noLine.clear()
        voided.forEach { it.clear() }
        won.clear()
        gains = IntArray(names.size) { -cards.getValue(it).size * price }
        pot = carried - gains.sum()
        carried = 0
        balls = (1..90).shuffled(random)
        drawn = 0
        shout = ""
        ticks = ticksIn(3)
        phase = Phase.DRAW
    }

    override val tickMs = MINI_TICK_MS

    override fun tick() {
        if (over || phase != Phase.DRAW) return
        fouls.forEach { if (it != null) it.ticks-- }
        if (--ticks > 0) return
        shout = ""
        if (drawn == balls.size) return endRound()
        drawn += atOnce
        ticks = ticksIn(if (drawn == balls.size) LAST_BALL_SECONDS else seconds)
    }

    private fun valid(player: Int) = cards.getValue(player) - voided[player].keys

    /** El premio de línea que se puede cantar ahora. */
    private val openLine get() = prizes.keys.firstOrNull { it != Prize.BINGO && it !in won }

    private fun foul(player: Int, text: String, wrong: Set<Int>) {
        marks[player] -= wrong
        fouls[player] = Foul(text, wrong, drawn, ++foulCount)
    }

    private fun mark(player: Int, number: Int) {
        val own = valid(player)
        if (number <= 0 || own.none { number in it }) return
        marks[player] += number
        // No se avisa de un número mal marcado hasta que se canta algo, porque si no bastaría con tocarlos todos.
        val called = balls.take(drawn).toSet() + 0
        fun lines(card: List<Int>) = card.chunked(COLUMNS).filter { row -> row.all { it == 0 || it in marks[player] } }
        val touched = own.filter { number in it }
        val full = touched.filter { lines(it).size == Prize.BINGO.lines }
        val bingo = full.any(called::containsAll)
        // Con varios cartones, cada uno cuenta por separado. Si ya no puede cantar línea, no se comprueba, para que no lo sepa gratis.
        val goal = openLine?.takeIf { player !in noLine }
        val sung = if (goal == null) emptyList() else touched.map(::lines).filter { it.size >= goal.lines }
        val right = sung.filter { it.all(called::containsAll) }
        if (!bingo) {
            // Un cartón completo canta bingo, no línea.
            full.forEach { voided[player][it] = it.toSet() - called }
            if (full.isNotEmpty()) {
                foul(player, "¡Bingo falso! " + if (full.size == 1) "Cartón ${cards.getValue(player).indexOf(full.first()) + 1} anulado" else "${full.size} cartones anulados", full.flatten().toSet() - called)
            } else if (sung.isNotEmpty() && right.isEmpty()) {
                noLine += player
                foul(player, "¡Línea falsa! Ya no puedes cantarla", sung.flatten().flatten().toSet() - called)
            }
        }
        for ((prize, percent) in prizes) {
            if (prize in won || if (prize == Prize.BINGO) !bingo else right.none { it.size >= prize.lines }) continue
            val amount = if (prize == Prize.BINGO) pot - won.values.sumOf { it.second } else pot * percent / 100
            won[prize] = player to amount
            gains[player] += amount
            shout = "${prize.shout} ${names[player]} gana $amount monedas"
            ticks = maxOf(ticks, ticksIn(SHOUT_SECONDS))
        }
        if (Prize.BINGO in won || everyone().all { valid(it).isEmpty() }) endRound()
    }

    private fun endRound() {
        // Si nadie ha cantado bingo, lo que queda se juega en la siguiente.
        if (Prize.BINGO !in won) carried = pot - won.values.sumOf { it.second }
        gains.forEachIndexed { player, it -> scores[player] += it }
        phase = Phase.RESULT
    }

    override fun ScreenBuilder.show(player: Int) {
        when (phase) {
            Phase.BUY -> {
                roundTitle()
                together(player, "¿Cuántos cartones compras?")
                if (price > CARD_PRICE) big("¡Última ronda! Todo vale el doble")
                if (carried > 0) hint("Hay $carried monedas de la ronda anterior en el bote.")
                val mine = cards[player]
                if (mine == null) {
                    hint("Cada cartón cuesta $price monedas. Cuantos más tengas, más números tendrás que vigilar.")
                    options((1..MAX_CARDS).map { Cell(if (it == 1) "1 cartón" else "$it cartones", act("cards" to it), sub = "${it * price} monedas") })
                } else {
                    mine.forEachIndexed { index, card -> ticket("Cartón ${index + 1}", "", TicketColors[index], COLUMNS, card.map { Cell(if (it == 0) "" else "$it") }, small = mine.size == MAX_CARDS) }
                }
                ranking(player, "Monedas")
            }
            Phase.DRAW -> draw(player)
            Phase.RESULT -> {
                val winner = won[Prize.BINGO]
                sound(if (winner?.first == player) "hit" else "timeUp", "end$round")
                say(shout)
                big(if (winner == null) "Nadie ha cantado bingo" else "${Prize.BINGO.shout} Gana ${names[winner.first]}")
                // El cartón que ha cantado bingo, con sus números tapados.
                if (winner != null) {
                    val card = valid(winner.first).firstOrNull { card -> card.all { it == 0 || it in marks[winner.first] } }
                    if (card != null) ticket("Cartón de ${names[winner.first]}", "${winner.second} monedas", TicketColors[winner.first % TicketColors.size], COLUMNS, card.map { if (it == 0) Cell("") else Cell("$it", mark = Mark.RIGHT) })
                }
                hint(prizes.keys.filter { it != Prize.BINGO }.joinToString("\n") { "${it.shout} ${won[it]?.let { (who, amount) -> "${names[who]}: $amount monedas" } ?: "Nadie"}" })
                ranking(player, "Monedas", gains.toList())
                between(player)
            }
        }
    }

    private fun ScreenBuilder.draw(player: Int) {
        val own = cards.getValue(player)
        val missing = valid(player).minOfOrNull { card -> card.count { it != 0 && it !in marks[player] } }
        val last = balls.take(drawn).takeLast(atOnce)
        // Con tres cartones puede que haya que desplazarse, así que la bola sale también en la franja de arriba.
        val ball = if (own.size == MAX_CARDS && drawn > 0) "${last.joinToString(" y ")} · " else ""
        val foul = fouls[player]
        val crossed = foul?.takeIf { it.ticks > 0 }?.numbers.orEmpty()
        when {
            crossed.isNotEmpty() -> soon("❌ ${foul?.text}")
            missing == null -> wait("${ball}Te has quedado sin cartones")
            missing == 1 -> soon("$ball¡Te falta uno para el bingo!")
            else -> you("${ball}Marca lo que salga")
        }
        if (shout.isEmpty()) {
            if (foul?.ball == drawn) sound("foul", foul.id) else sound("tick", drawn)
            say(last.joinToString(". "))
        } else {
            sound("hit", shout)
            say(shout)
        }
        // Con tres cartones, el bote va junto a la bola para que quepan enteros.
        val full = own.size == MAX_CARDS && drawn > 0
        val prizeLine = shout.ifEmpty {
            prizes.keys.joinToString(" · ") { prize -> prize.shout.trim('¡', '!') + ": " + (won[prize]?.let { names[it.first] } ?: "${pot * prizes.getValue(prize) / 100}${if (full) "" else " monedas"}") }
        }
        if (drawn == 0) {
            big("¡Empezamos!")
            hint("Toca en tus cartones los números que vayan saliendo. Si se te pasa uno, aún puedes marcarlo. Si te equivocas, tócalo otra vez para quitarlo.")
        } else {
            val before = if (history) balls.take(drawn - atOnce).takeLast(6).reversed() else emptyList()
            balls(last, "Bola $drawn de ${balls.size}" + if (full) "\n$prizeLine" else "", BallColors[drawn / atOnce % BallColors.size], before, small = own.size == MAX_CARDS)
        }
        if (drawn == balls.size) progress("Han salido todas. ¡Repasa tus cartones! ${secondsIn(ticks)} s", ticks, ticksIn(LAST_BALL_SECONDS))
        if (!full) hint(prizeLine)
        own.forEachIndexed { index, card ->
            val left = card.count { it != 0 && it !in marks[player] }
            val void = voided[player][card]
            ticket(
                "Cartón ${index + 1}",
                if (void != null) "" else (if (player in noLine && openLine != null) "Sin línea · " else "") + if (left == 1) "Falta 1" else "Faltan $left",
                if (void != null) VoidTicket else TicketColors[index],
                COLUMNS,
                small = own.size == MAX_CARDS,
                stamp = if (void != null) VOID_STAMP else "",
                cells =
                card.map {
                    when {
                        it == 0 -> Cell("")
                        void != null -> Cell("$it", mark = if (it in void) Mark.WRONG else Mark.RIGHT, says = if (it in void) "$it, no ha salido" else "$it")
                        it in crossed -> Cell("$it", mark = Mark.WRONG, says = "$it, no ha salido")
                        it in marks[player] -> Cell("$it", act("unmark" to it), mark = Mark.RIGHT, says = "$it, marcado")
                        else -> Cell("$it", act("mark" to it))
                    }
                },
            )
        }
    }
}
