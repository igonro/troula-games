package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject

private const val POOL = "ABCDEFGHIJLMNOPRSTUV"
private const val HAND = 5
private const val CATEGORY_SECONDS = 25

/** Lo que tienen los demás para protestar por la última letra. */
private const val DOUBT_SECONDS = 6

/** Si no se suelta nada en tantas categorías seguidas, se acaba la ronda. */
private const val QUIET_CATEGORIES = 6

/** Todos a la vez: se dice en voz alta algo de la categoría y se suelta su inicial. Gana quien se queda sin letras. */
class SueltalaRoom(names: List<String>, rounds: Int, private val random: Random = Random, private val draw: () -> String) : TableGame(names, rounds) {
    private enum class Phase { PLAY, DISPUTE, RESULT }
    private class Drop(val player: Int, val letter: Char, val category: String)

    private var phase = Phase.PLAY
    private var hands = names.map { mutableListOf<Char>() }
    private var category = ""
    private var ticks = 0

    /** Última letra soltada, mientras se puede protestar. */
    private var last: Drop? = null
    private var doubtTicks = 0
    private var accuser = 0

    /** Categorías seguidas en las que nadie ha soltado nada. */
    private var quiet = 0
    private var moves = 0
    private var news = ""
    private var gains = emptyList<Int>()

    init {
        deal()
    }

    private fun deal() {
        hands = names.map { POOL.toList().shuffled(random).take(HAND).toMutableList() }
        last = null
        news = ""
        quiet = 0
        phase = Phase.PLAY
        change()
    }

    private fun change() {
        category = draw()
        ticks = ticksIn(CATEGORY_SECONDS)
    }

    override val unit get() = " puntos"
    override val pending get() = emptyList<Int>()

    /** Decide cualquiera si valía la palabra. */
    override val wait get() = if (phase == Phase.DISPUTE) Wait(step, everyone(), WRITE_SECONDS, Wait.Kind.GROUP, talk = true) else super.wait
    override val step get() = if (phase == Phase.DISPUTE) "$phase$moves" else "$phase$round"
    private val empty get() = hands.any { it.isEmpty() }

    override val tickMs = MINI_TICK_MS

    override fun tick() {
        if (over || phase != Phase.PLAY) return
        if (last != null && --doubtTicks <= 0) {
            last = null
            if (empty) endRound()
        } else if (!empty && --ticks <= 0) {
            // Nadie encuentra nada con lo que les queda, o no hay nadie.
            if (++quiet == QUIET_CATEGORIES) endRound() else change()
        }
    }

    override fun play(player: Int, action: JSONObject) {
        val drop = last
        when (phase) {
            Phase.PLAY -> {
                val letter = action.optString("letter").singleOrNull()
                if (action.has("doubt")) {
                    if (drop != null && drop.player != player && action.optInt("move") == moves) {
                        accuser = player
                        phase = Phase.DISPUTE
                    }
                } else if (letter != null && letter in hands[player] && !empty) {
                    hands[player] -= letter
                    // Puede haber cambiado justo mientras tocaba.
                    last = Drop(player, letter, action.optString("category", category))
                    doubtTicks = ticksIn(DOUBT_SECONDS)
                    quiet = 0
                    moves++
                    news = ""
                }
            }
            Phase.DISPUTE -> if (drop != null && action.has("valid")) {
                val valid = action.getBoolean("valid")
                val loser = if (valid) accuser else drop.player
                if (!valid) hands[drop.player] += drop.letter
                (POOL.toList() - hands[loser].toSet()).randomOrNull(random)?.let { hands[loser] += it }
                news = "${if (valid) "Sí valía" else "No valía"}. ${names[loser]} se lleva una letra más."
                last = null
                phase = Phase.PLAY
                if (empty) endRound()
            }
            Phase.RESULT -> if (player == 0 && action.has("next") && nextRound()) deal()
        }
    }

    /** Sin acuerdo, se queda como estaba. */
    override fun force() {
        if (phase != Phase.DISPUTE) return
        news = "No os habéis puesto de acuerdo, así que vale."
        last = null
        phase = Phase.PLAY
        if (empty) endRound()
    }

    override fun skip(alone: Boolean) = if (phase == Phase.DISPUTE) force() else super.skip(alone)

    private fun endRound() {
        gains = prizes(hands.map { -it.size })
        gains.forEachIndexed { player, it -> scores[player] += it }
        phase = Phase.RESULT
    }

    private fun remaining(player: Int) = hands[player].size.let { if (it == 1) "1 letra" else "$it letras" }

    override fun ScreenBuilder.show(player: Int) {
        val drop = last
        look("wood")
        if (phase == Phase.RESULT) {
            val winners = names.indices.filter { hands[it].isEmpty() }
            sound(if (player in winners) "hit" else "timeUp", "end$round")
            big("¡${winners.names()} se ha quedado sin letras!")
            hint(prizesHelp(gains))
            ranking(player, gains = gains)
            between(player)
            return
        }
        if (phase == Phase.DISPUTE && drop != null) {
            sound("foul", "doubt$moves")
            you("Decididlo entre todos")
            grid(HAND, listOf(Cell("", blank = true), Cell("", blank = true), Cell("${drop.letter}")), look = "tile")
            speech(names[drop.player], drop.player, "¡Vale!", "«${drop.category}»")
            hint("${names[accuser]} dice que no vale. Si valía, ${names[accuser]} se lleva una letra más. Si no, ${names[drop.player]} la recupera y se lleva otra.")
            button("No vale", act("valid" to false))
            main("Sí vale", act("valid" to true))
            return
        }
        val hand = hands[player]
        when {
            hand.isEmpty() -> wait("¡Te has quedado sin letras!")
            empty -> wait("${names[hands.indexOfFirst { it.isEmpty() }]} se queda sin letras. ¿Vale la última?")
            else -> you("¡Todos a la vez! Di una palabra y toca su inicial")
        }
        if (moves > 0) sound(if (drop?.player == player) "hit" else "tick", moves)
        card(category, color = Game.SUELTALA.color)
        if (empty) progress("La ronda termina dentro de ${secondsIn(doubtTicks)} s", doubtTicks, ticksIn(DOUBT_SECONDS)) else progress("Otra categoría dentro de ${secondsIn(ticks)} s", ticks, ticksIn(CATEGORY_SECONDS))
        if (hand.isNotEmpty()) grid(HAND, hand.map { Cell("$it", if (empty) null else act("letter" to "$it", "category" to category)) }, look = "tile")
        if (news.isNotEmpty()) hint(news)
        seats("rack", (names.indices - player).map { Place(names[it], it, remaining(it), hands[it].size, active = hands[it].size == 1) })
        // El hueco no cambia, para que nadie toque sin querer otra cosa al aparecer el botón.
        val text = if (drop == null) "¡No vale!" else if (drop.player == player) "Has soltado la ${drop.letter}" else "¡No vale la ${drop.letter} de ${names[drop.player]}!"
        button(text, act("doubt" to true, "move" to moves), enabled = drop != null && drop.player != player)
    }
}
