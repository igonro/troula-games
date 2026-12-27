package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject

/** Posición en [TableOptions.variant] de la modalidad por parejas de Oveja negra. */
const val PAIRS = 1

/** Modalidad de Oveja negra por parejas: los dos responden sin hablar y ganan un punto si coinciden. */
class OndaRoom(names: List<String>, rounds: Int, random: Random = Random, private val draw: () -> String) : TableGame(names, rounds) {
    /** Si son impares, la última pareja es un trío en el que basta con que coincidan dos. */
    private val pairs = names.indices.shuffled(random).chunked(2).let { if (it.last().size == 1) it.dropLast(2) + listOf(it.takeLast(2).flatten()) else it }
    private var question = draw()
    private val answers = mutableMapOf<Int, String>()
    private var solved = false

    /** Parejas que han coincidido, o que el anfitrión ha dado por buenas. */
    private var matched = emptySet<Int>()

    override val unit get() = " puntos"
    override val pending get() = if (solved) emptyList() else everyone() - answers.keys
    override val patience get() = WRITE_SECONDS
    override val step get() = "$round$solved"

    override fun play(player: Int, action: JSONObject) {
        if (!solved) {
            val answer = action.optString("answer").trim().take(40)
            if (answer.isNotEmpty() && player !in answers) answers[player] = answer
            if (pending.isEmpty()) solve()
            return
        }
        if (player != 0) return
        val pair = action.optInt("pair", -1)
        if (pair in pairs.indices) toggle(pair)
        if (action.has("next") && nextRound()) {
            question = draw()
            answers.clear()
            solved = false
        }
    }

    private fun toggle(pair: Int) {
        val change = if (pair in matched) -1 else 1
        matched = if (change > 0) matched + pair else matched - pair
        pairs[pair].forEach { scores[it] += change }
    }

    override fun force() {
        if (!solved) solve()
    }

    private fun solve() {
        matched = emptySet()
        pairs.indices.filter { pair ->
            val said = pairs[pair].mapNotNull(answers::get).map { normalized(it).ifEmpty { it } }
            said.distinct().size < said.size
        }.forEach(::toggle)
        solved = true
    }

    override fun ScreenBuilder.show(player: Int) {
        roundTitle()
        val partners = pairs.first { player in it } - player
        title(question)
        if (!solved) {
            together(player, "Responde lo mismo que ${partners.names()}")
            if (player in answers) {
                card(answers.getValue(player), "Tu respuesta")
            } else {
                hint("No habléis. Cada pareja que coincide gana un punto.")
                field("answer", "Tu respuesta", 40)
                main("Listo", act(), needs = "answer")
            }
            return
        }
        sound(if (pairs.indexOfFirst { player in it } in matched) "hit" else "foul", "solved$round")
        if (player == 0) hint("¿Dos respuestas querían decir lo mismo? Toca la pareja para darla por buena o quitarla.")
        options(
            pairs.mapIndexed { index, pair ->
                Cell("${pair.names()} · ${scores[pair.first()]}", if (player == 0) act("pair" to index) else null, mark = if (index in matched) Mark.RIGHT else Mark.NONE, sub = pair.joinToString(" / ") { answers[it] ?: "—" })
            },
        )
        between(player, "Siguiente pregunta")
    }

    override fun ScreenBuilder.end(player: Int) {
        val best = scores.max()
        val winners = pairs.filter { scores[it.first()] == best }
        sound("hit", "end")
        big(if (winners.size > 1) "¡Empate!" else "Ganan ${winners.single().names()}")
        panel("Clasificación", pairs.sortedByDescending { scores[it.first()] }.map { Line(it.names(), "${scores[it.first()]}", player in it) })
    }
}
