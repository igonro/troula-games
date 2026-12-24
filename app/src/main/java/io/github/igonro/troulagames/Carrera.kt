package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private class Racer(val icon: String, val name: String, val color: Color)

private val Racers = listOf(
    Racer("🐢", "la tortuga", Color(0xFF3FD3A5)),
    Racer("🐷", "el cerdo", Color(0xFFFF94CB)),
    Racer("🐔", "la gallina", Color(0xFFFFCB3D)),
    Racer("🐌", "el caracol", Color(0xFFFF7D6E)),
    Racer("🐘", "el elefante", Color(0xFF63BDFF)),
)
private const val TRACK = 16
private const val TRACK_COLUMNS = 8
private val LegPrizes = listOf(5, 3, 2)
private val FinalPrizes = listOf(8, 5, 3, 2)

/**
 * Carrera de animales que se suben unos encima de otros. En cada tramo tira una vez el dado de cada animal, y se apuesta por quién
 * irá primero al terminar el tramo o la carrera.
 */
class CarreraRoom(names: List<String>, rounds: Int, private val random: Random = Random) : TableGame(names, rounds) {
    private enum class Phase { TURN, LEG, END }
    private class Bet(val player: Int, val racer: Int)

    private var phase = Phase.TURN

    /** Animales de cada casilla, de abajo arriba. La última son los que han llegado a la meta. */
    private var squares = List(TRACK + 1) { mutableListOf<Int>() }
    private var waiting = Racers.indices.toMutableList()
    private val legBets = mutableListOf<Bet>()
    private val finalBets = mutableListOf<Bet>()
    private var turn = 0
    private var moves = 0
    private var news = ""

    /** Quien está eligiendo su apuesta final. */
    private var choosing = false
    private var gains = IntArray(names.size)

    /** Lo que ha dado cada apuesta al terminar el tramo o la carrera. */
    private val paid = List(names.size) { mutableListOf<String>() }

    init {
        deal()
    }

    private fun deal() {
        squares = List(TRACK + 1) { mutableListOf() }
        Racers.indices.shuffled(random).forEach { squares[random.nextInt(3)] += it }
        waiting = Racers.indices.toMutableList()
        legBets.clear()
        finalBets.clear()
        news = "¡Empieza la carrera!"
        rolled = null
        phase = Phase.TURN
    }

    private val active get() = turn % names.size
    private val ranked get() = squares.reversed().flatMap { it.reversed() }
    private val order get() = ranked.joinToString("") { Racers[it].icon }

    override val unit get() = " monedas"
    override val secret get() = choosing
    override val pending get() = if (phase == Phase.TURN) listOf(active) else emptyList()
    override val step get() = "$phase$round-$turn-$choosing"

    override fun play(player: Int, action: JSONObject) {
        if (phase != Phase.TURN) {
            if (player == 0 && action.has("next")) {
                if (phase == Phase.LEG) {
                    phase = Phase.TURN
                    news = "Empieza otro tramo. Vuelven a estar los cinco dados."
                } else if (nextRound()) {
                    deal()
                }
            }
            return
        }
        if (player != active) return
        val bet = action.optInt("bet", -1)
        val final = action.optInt("final", -1)
        when {
            action.has("roll") -> roll()
            action.has("choose") -> choosing = action.getBoolean("choose") && finalBets.none { it.player == player }
            bet in Racers.indices && legPrize(bet) > 0 -> {
                news = "${names[player]} apuesta por ${Racers[bet].icon} en este tramo."
                legBets += Bet(player, bet)
                endTurn()
            }
            final in Racers.indices && finalBets.none { it.player == player } -> {
                news = "${names[player]} ya ha apostado por quién ganará la carrera."
                finalBets += Bet(player, final)
                endTurn()
            }
        }
    }

    override fun force() {
        if (phase == Phase.TURN) roll()
    }

    /** Lo que da la siguiente apuesta por [racer] en este tramo, o 0 si ya no quedan. */
    private fun legPrize(racer: Int) = LegPrizes.getOrElse(legBets.count { it.racer == racer }) { 0 }

    private fun endTurn() {
        turn++
        choosing = false
    }

    /** El último dado que ha salido: de qué animal y cuánto. */
    private var rolled: Pair<Int, Int>? = null
    private var rolledTurn = -1

    private fun roll() {
        val racer = waiting.random(random)
        waiting.remove(racer)
        val steps = random.nextInt(1, 4)
        rolled = racer to steps
        rolledTurn = turn + 1
        val square = squares.indexOfFirst { racer in it }
        val from = squares[square]
        // Se lleva a quienes tenga encima.
        val moving = from.drop(from.indexOf(racer))
        from.removeAll(moving)
        squares[(square + steps).coerceAtMost(TRACK)] += moving
        scores[active]++
        moves++
        val riders = moving.drop(1).joinToString("") { Racers[it].icon }
        news = "🎲 ${Racers[racer].icon} avanza $steps${if (riders.isEmpty()) "" else " y se lleva encima a $riders"}. ${names[active]} gana 1 moneda."
        endTurn()
        val finished = squares[TRACK].isNotEmpty()
        if (finished || waiting.isEmpty()) payLeg()
        if (finished) payRace()
    }

    private fun pay(bet: Bet, gain: Int, icon: String = "") {
        gains[bet.player] += gain
        scores[bet.player] += gain
        paid[bet.player] += "$icon${Racers[bet.racer].icon} ${if (gain > 0) "+$gain" else "−1"}"
    }

    private fun payLeg() {
        gains = IntArray(names.size)
        val (first, second) = ranked
        paid.forEach { it.clear() }
        legBets.forEachIndexed { index, bet ->
            val place = legBets.take(index).count { it.racer == bet.racer }
            pay(bet, if (bet.racer == first) LegPrizes[place] else if (bet.racer == second) 1 else -1)
        }
        legBets.clear()
        waiting = Racers.indices.toMutableList()
        phase = Phase.LEG
    }

    private fun payRace() {
        val won = finalBets.filter { it.racer == ranked.first() }
        finalBets.forEach {
            pay(it, if (it in won) FinalPrizes.getOrElse(won.indexOf(it)) { 1 } else -1, "🏁")
        }
        phase = Phase.END
    }

    private fun ScreenBuilder.track() {
        // Dos mitades. En cada una, tantas filas como el montón más alto.
        squares.take(TRACK).chunked(TRACK_COLUMNS).forEachIndexed { half, part ->
            val height = part.maxOf { it.size }.coerceAtLeast(1)
            grid(
                TRACK_COLUMNS,
                (height - 1 downTo 0).flatMap { level ->
                    part.mapIndexed { column, stack ->
                        val racer = stack.getOrNull(level)?.let(Racers::get)
                        val number = "${half * TRACK_COLUMNS + column + 1}"
                        if (racer != null) Cell(racer.icon, color = racer.color, sub = if (level == 0) number else "", says = "${racer.name}, casilla $number") else Cell("", sub = if (level == 0) number else "", dim = level == 0, blank = level > 0)
                    }
                },
            )
        }
    }

    /** El dado del animal que acaba de correr, que rueda una vez. */
    private fun ScreenBuilder.die() = rolled?.takeIf { rolledTurn == turn }?.let { (racer, steps) ->
        dice(listOf(steps), roll = "carrera$moves", color = Racers[racer].color, says = "Dado de ${Racers[racer].name}: $steps")
    }

    override fun ScreenBuilder.show(player: Int) {
        look("felt")
        if (phase != Phase.TURN) {
            val winner = Racers[ranked.first()]
            sound("hit", "$phase$turn")
            big(if (phase == Phase.LEG) "Fin del tramo: va primero ${winner.icon}" else "🏁 ¡Gana ${winner.name} ${winner.icon}!")
            hint(news)
            if (phase == Phase.LEG) {
                track()
                hint("Orden: $order\nEn la misma casilla va delante el de encima.")
            }
            val bets = names.indices.filter { paid[it].isNotEmpty() }
            if (bets.isNotEmpty()) panel("Apuestas", bets.map { Line("${names[it]}: ${paid[it].joinToString(" · ")}", strong = it == player && !onePhone) })
            if (phase == Phase.END && isLastRound) hint("Gana la partida quien tenga más monedas.")
            ranking(player, "Monedas", gains.toList())
            if (phase == Phase.LEG) {
                if (player == 0) main("Siguiente tramo", act("next" to true)) else note("${names[0]} continúa cuando estéis listos.")
            } else {
                between(player, "Siguiente carrera")
            }
            return
        }
        turn(player, orderFrom(active), "tira o apuesta")
        if (rounds != 1) roundTitle()
        val plays = player == active
        if (moves > 0) sound("tick", moves)
        hint(news)
        die()
        track()
        hint("Orden: $order\nPor tirar: ${waiting.joinToString("") { Racers[it].icon }}")
        if (plays && choosing) {
            title("¿Quién ganará la carrera?")
            grid(Racers.size, Racers.indices.map { Cell(Racers[it].icon, act("final" to it), Racers[it].color, says = Racers[it].name) })
            hint("El primero que acierte gana 8 monedas, y los siguientes, 5, 3 y 2. Si fallas, pierdes 1. Solo puedes apostar una vez y nadie verá por quién.")
            button("Volver", act("choose" to false))
            return
        }
        title(if (plays) "¿Quién acabará primero el tramo?" else "Apuestas de este tramo")
        grid(
            Racers.size,
            Racers.indices.map { racer ->
                val prize = legPrize(racer)
                Cell(Racers[racer].icon, if (plays && prize > 0) act("bet" to racer) else null, Racers[racer].color, sub = if (prize > 0) "gana $prize" else "agotada", dim = prize == 0)
            },
        )
        if (plays) hint("Si queda segundo, ganas 1. Si no, pierdes 1.")
        // Cada uno con lo que ha apostado en este tramo.
        panel("Monedas", names.indices.map { who -> Line("${names[who]} ${legBets.filter { it.player == who }.joinToString("") { Racers[it.racer].icon }}", "${scores[who]}".replace('-', '−'), who == player && !onePhone) })
        if (!plays) return
        if (finalBets.none { it.player == player }) button("🏁 Apostar por el ganador final", act("choose" to true))
        main("🎲 Tirar un dado (+1 moneda)", act("roll" to true))
    }
}
