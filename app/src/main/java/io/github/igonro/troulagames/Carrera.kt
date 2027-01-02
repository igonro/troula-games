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
    private var turn = random.nextInt(names.size)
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

    /** Lo que ha sacado cada dado, solo para enseñarlo. */
    private val rolls = IntArray(Racers.size)

    private fun roll() {
        val racer = waiting.random(random)
        waiting.remove(racer)
        val steps = random.nextInt(1, 4)
        rolls[racer] = steps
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

    private fun ScreenBuilder.track() = race(Racers.map { Cell(it.icon, color = it.color, says = it.name) }, squares, Racers.indices.map { if (it in waiting) 0 else rolls[it] }, ranked)

    /** El dado del animal que acaba de correr, que rueda una vez. */
    private fun ScreenBuilder.die() = rolled?.takeIf { rolledTurn == turn }?.let { (racer, steps) ->
        dice(listOf(steps), roll = "carrera$moves", color = Racers[racer].color, says = "Dado de ${Racers[racer].name}: $steps")
    }

    /** Cada uno con sus monedas y por quién ha apostado en este tramo. */
    private fun ScreenBuilder.purses(player: Int) = scores(
        "",
        names.indices.map { who -> Standing(names[who], "${scores[who]}".replace('-', '−') + " 💰" + legBets.filter { it.player == who }.joinToString("") { Racers[it.racer].icon }.let { if (it.isEmpty()) "" else " $it" }, 0, who, who == player && !onePhone, if (phase == Phase.TURN) 0 else gains[who]) },
        limit = 3,
    )

    override fun ScreenBuilder.show(player: Int) {
        if (phase != Phase.TURN) {
            val winner = Racers[ranked.first()]
            sound("hit", "$phase$turn")
            big(if (phase == Phase.LEG) "Primero, ${winner.name}" else "🏁 ¡Gana ${winner.name}!")
            hint(news)
            if (phase == Phase.LEG) {
                track()
            }
            val bets = names.indices.filter { paid[it].isNotEmpty() }
            if (bets.isNotEmpty()) hint(bets.joinToString("\n") { "${names[it]}: ${paid[it].joinToString(" · ")}" })
            if (phase == Phase.END && isLastRound) hint("Gana la partida quien tenga más monedas.")
            purses(player)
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
        if (!plays) die()
        track()
        if (plays && choosing) {
            title("¿Quién ganará la carrera?")
            grid(Racers.size, Racers.indices.map { Cell(Racers[it].icon, act("final" to it), Racers[it].color, says = Racers[it].name) })
            hint("El primero que acierte gana 8 monedas, y los siguientes, 5, 3 y 2. Si fallas, pierdes 1. Es secreto y solo se apuesta una vez.")
            button("Volver", act("choose" to false))
            return
        }
        if (plays) hint("Apuesta por el primero del tramo: el segundo paga 1 y los demás quitan 1.")
        grid(
            Racers.size,
            Racers.indices.map { racer ->
                val prize = legPrize(racer)
                Cell(Racers[racer].icon, if (plays && prize > 0) act("bet" to racer) else null, Racers[racer].color, sub = if (prize > 0) "+$prize 💰" else "agotada", dim = prize == 0, says = "${Racers[racer].name}, ${if (prize > 0) "gana $prize" else "agotada"}")
            },
            look = "slip",
        )
        purses(player)
        if (!plays) return
        if (finalBets.none { it.player == player }) button("🏁 Apostar al final", act("choose" to true))
        main("🎲 Tirar: +1 💰", act("roll" to true))
    }
}
