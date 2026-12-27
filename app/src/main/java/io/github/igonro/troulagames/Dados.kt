package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private val FaceNames = listOf("uno" to "unos", "dos" to "doses", "tres" to "treses", "cuatro" to "cuatros", "cinco" to "cincos", "seis" to "seises")
private val DieColor = Color(0xFFFFE9A8)

/** Cuántos dados de un número se dice que hay entre los de todos. */
private class Bid(val player: Int, val count: Int, val face: Int) {
    val text get() = "${if (count == 1) "un" else "$count"} ${FaceNames[face - 1].let { if (count == 1) it.first else it.second }}"
}

/** Cada uno ve solo sus dados. Se sube la apuesta por turnos hasta que alguien dice que es mentira, y quien se equivoca pierde un dado. */
class DadosRoom(
    names: List<String>,
    rounds: Int,
    private val dice: Int,
    /** Los unos valen por cualquier número. */
    private val wild: Boolean,
    private val random: Random = Random,
) : TableGame(names, rounds) {
    private enum class Phase { BID, REVEAL, END }

    private var phase = Phase.BID
    private var hands = List(names.size) { emptyList<Int>() }
    private var active = names.indices.random(random)
    private var bid: Bid? = null

    /** Lo que se está preparando antes de decirlo. */
    private var count = 1
    private var face = 1
    private var hand = 0
    private var turns = 0
    private var doubter = 0
    private var loser = 0

    /** Quienes se han quedado sin dados, del primero al último. */
    private val outs = mutableListOf<Int>()
    private var gains = emptyList<Int>()

    init {
        deal()
    }

    private fun deal() {
        hands = List(names.size) { List(dice) { 0 } }
        outs.clear()
        shake()
    }

    private fun shake() {
        hands = hands.map { own -> own.map { random.nextInt(1, 7) }.sorted() }
        hand++
        bid = null
        phase = Phase.BID
        suggest(2)
    }

    private val alive get() = names.indices.filter { hands[it].isNotEmpty() }
    private val total get() = hands.sumOf { it.size }
    private fun next(player: Int) = orderFrom(player, alive).first { it != player }

    /** Cuántos hay como poco que decir con ese número para subir la apuesta. */
    /** Los comodines no se pueden apostar, porque sería más difícil que con cualquier otro número. */
    private val faces = if (wild) 2..6 else 1..6
    private fun least(face: Int) = bid?.let { if (face > it.face) it.count else it.count + 1 } ?: 1

    private fun suggest(newFace: Int) {
        face = newFace
        count = least(face)
    }

    private fun matching(face: Int) = hands.sumOf { own -> own.count { it == face || wild && it == 1 } }

    override val unit get() = " puntos"
    override val pending get() = if (phase == Phase.BID) listOf(active) else emptyList()
    override val step get() = "$phase$hand-$turns"

    override fun play(player: Int, action: JSONObject) {
        when (phase) {
            Phase.BID -> if (player == active) {
                val chosen = action.optInt("face")
                when {
                    chosen in faces -> suggest(chosen)
                    action.has("more") -> if (count < total) count++
                    action.has("less") -> if (count > least(face)) count--
                    action.has("bid") -> say()
                    action.has("doubt") -> if (bid != null) doubt()
                }
            }
            Phase.REVEAL -> if (player == 0 && action.has("next")) {
                lose()
                if (alive.size == 1) endMatch() else shake()
            }
            Phase.END -> if (player == 0 && action.has("next") && nextRound()) deal()
        }
    }

    private fun say() {
        if (count !in least(face)..total) return
        bid = Bid(active, count, face)
        active = next(active)
        turns++
        suggest(if (least(face) > total) 6 else face)
    }

    private fun doubt() {
        val said = bid ?: return
        doubter = active
        loser = if (matching(said.face) >= said.count) doubter else said.player
        phase = Phase.REVEAL
    }

    /** Se quita el dado al seguir, para que antes se vean todos. */
    private fun lose() {
        hands = hands.mapIndexed { player, own -> if (player == loser) own.drop(1) else own }
        if (hands[loser].isEmpty()) outs += loser
        active = if (hands[loser].isEmpty()) next(loser) else loser
    }

    override fun force() {
        if (phase == Phase.BID) if (bid != null) doubt() else say()
    }

    private fun endMatch() {
        val places = names.indices.map { if (it in outs) outs.indexOf(it) else outs.size }
        gains = prizes(places)
        gains.forEachIndexed { player, it -> scores[player] += it }
        phase = Phase.END
    }

    /** El cubilete de cada uno con los dados que le quedan. */
    private fun ScreenBuilder.table(player: Int) = seats("cup", names.indices.map {
        Place(names[it], it, hands[it].size.let { left -> if (left == 0) "fuera" else if (left == 1) "1 dado" else "$left dados" }, hands[it].size, it == player && !onePhone, it == active && phase == Phase.BID, hands[it].isEmpty())
    })

    override fun ScreenBuilder.show(player: Int) {
        look("wood")
        if (phase == Phase.END) {
            sound("hit", "end$hand")
            if (isLastRound) cheer("end$hand")
            big("Gana ${names[alive.single()]}")
            if (rounds != 1) hint(prizesHelp(gains))
            ranking(player, gains = gains)
            between(player, "Siguiente partida")
            return
        }
        val said = bid
        if (phase == Phase.REVEAL && said != null) {
            val found = matching(said.face)
            sound(if (loser == player) "foul" else "hit", "reveal$hand")
            big(if (found >= said.count) "¡Era verdad! Hay $found" else if (found == 0) "¡Mentira! No hay ninguno" else "¡Mentira! Solo hay $found")
            speech(names[said.player], said.player, said.text, "${names[doubter]} no se lo cree")
            // Se levantan los cubiletes: los dados de cada uno, con los que cuentan marcados.
            alive.forEach { other ->
                dice(hands[other], color = DieColor, marks = hands[other].map { if (it == said.face || wild && it == 1) Mark.RIGHT else Mark.NONE }, label = names[other])
            }
            hint("${names[loser]} pierde un dado${if (hands[loser].size == 1) " y se queda fuera" else ""}.")
            if (player == 0) main("Continuar", act("next" to true)) else note("${names[0]} continúa cuando estéis listos.")
            return
        }
        val plays = player == active
        if (player in alive) turn(player, orderFrom(active, alive), if (said == null) "empieza la apuesta" else "sube o di que es mentira") else wait("Te has quedado sin dados. Juega ${names[active]}")
        if (turns > 0) sound("tick", turns)
        if (said == null) {
            hint("${if (hand > 1) "Nueva tirada. " else ""}Entre todos tenéis $total dados.")
        } else {
            speech(names[said.player], said.player, "Hay ${said.text}", "entre los $total dados de todos")
        }
        if (player in alive) {
            // Cada mano nueva se agitan los dados.
            dice(hands[player], roll = "hand$hand", color = DieColor, big = true, says = "Tus dados: ${hands[player].joinToString(", ")}")
            if (wild && !plays) hint("Los unos valen por cualquier número.")
        }
        if (!plays) {
            table(player)
            return
        }
        if (said == null) table(player)
        val possible = least(face) <= total
        if (faces.any { least(it) <= total }) {
            dice(
                faces.toList(),
                color = Color.White,
                marks = faces.map { if (it == face) Mark.CHOSEN else Mark.NONE },
                acts = faces.map { if (least(it) <= total) act("face" to it) else null },
            )
            grid(
                3,
                listOf(
                    Cell("−", act("less" to true).takeIf { count > least(face) }, dim = count <= least(face), says = "Uno menos"),
                    Cell("$count", says = if (count == 1) "1 dado" else "$count dados"),
                    Cell("+", act("more" to true).takeIf { count < total }, dim = count >= total, says = "Uno más"),
                ),
                flat = true,
                look = "keys",
            )
        }
        if (said != null) button("¡Mentira!", act("doubt" to true))
        if (possible) main("Digo que hay ${Bid(player, count, face).text}", act("bid" to true))
    }
}
