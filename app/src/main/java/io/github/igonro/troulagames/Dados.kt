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

    private fun face(value: Int, mark: Mark = Mark.NONE) = Cell("$value", color = DieColor, mark = mark)

    override fun ScreenBuilder.show(player: Int) {
        if (phase == Phase.END) {
            sound("hit", "end$hand")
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
            hint("${names[doubter]} no se cree que haya ${said.text}, como dice ${names[said.player]}.")
            big(if (found >= said.count) "¡Era verdad! Hay $found" else if (found == 0) "¡Mentira! No hay ninguno" else "¡Mentira! Solo hay $found")
            hint("${names[loser]} pierde un dado${if (hands[loser].size == 1) " y se queda fuera" else ""}.")
            // Una fila por persona, con su nombre en la primera casilla.
            grid(
                DADOS_COLUMNS + 1,
                alive.flatMap { other ->
                    val own = hands[other].map { face(it, if (it == said.face || wild && it == 1) Mark.RIGHT else Mark.NONE) }
                    listOf(Cell(names[other])) + own + List(DADOS_COLUMNS - own.size) { Cell("", blank = true) }
                },
                flat = true,
            )
            if (player == 0) main("Continuar", act("next" to true)) else note("${names[0]} continúa cuando estéis listos.")
            return
        }
        val plays = player == active
        if (player in alive) turn(player, orderFrom(active, alive), if (said == null) "empieza la apuesta" else "sube o di que es mentira") else wait("Te has quedado sin dados. Juega ${names[active]}")
        if (turns > 0) sound("tick", turns)
        if (said == null) {
            hint("${if (hand > 1) "Habéis vuelto a tirar todos los dados. " else ""}${names[active]} empieza. Entre todos tenéis $total dados.")
        } else {
            card(said.text, "Lo dice ${names[said.player]}. Hay $total dados en juego.", Game.DADOS.color)
        }
        if (player in alive) {
            title(if (hands[player].size == 1) "Tu dado" else "Tus dados")
            grid(DADOS_COLUMNS, hands[player].map { face(it) }, flat = true)
        }
        if (wild) hint("Los unos valen por cualquier número.")
        if (!plays) {
            panel("Dados que quedan", names.indices.map { Line(names[it], if (hands[it].isEmpty()) "fuera" else "🎲".repeat(hands[it].size), it == player) })
            return
        }
        val possible = least(face) <= total
        if (faces.any { least(it) <= total }) {
            title("Tu apuesta")
            grid(faces.count(), faces.map { Cell("$it", if (least(it) <= total) act("face" to it) else null, mark = if (it == face) Mark.CHOSEN else Mark.NONE, dim = least(it) > total) }, flat = true)
            grid(
                3,
                listOf(
                    Cell("−", act("less" to true).takeIf { count > least(face) }, dim = count <= least(face), says = "Uno menos"),
                    Cell("$count", says = if (count == 1) "1 dado" else "$count dados"),
                    Cell("+", act("more" to true).takeIf { count < total }, dim = count >= total, says = "Uno más"),
                ),
                flat = true,
            )
        }
        if (said != null) button("¡Mentira!", act("doubt" to true))
        if (possible) main("Digo que hay ${Bid(player, count, face).text}", act("bid" to true))
    }

    private companion object {
        const val DADOS_COLUMNS = 5
    }
}
