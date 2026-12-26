package io.github.igonro.troulagames

import java.util.Locale
import kotlin.math.abs
import org.json.JSONObject

private const val BEST = 3
private const val EXACT = 2

/** Las cifras largas se separan de tres en tres. Las de cuatro, como los años, no. */
fun spaced(number: Long): String = if (number < 10_000) "$number" else "%,d".format(Locale.GERMANY, number)

/** Todos escriben un número a la vez y puntúan los que más se acercan. */
class CuantoRoom(names: List<String>, rounds: Int, private val draw: () -> String) : TableGame(names, rounds) {
    private var card = draw().split('|')
    private val answers = mutableMapOf<Int, Long>()
    private var gains = emptyList<Int>()
    private val solved get() = gains.isNotEmpty()
    private val solution get() = card[1].toLong()

    private fun worded(number: Long) = "${spaced(number)} ${card[2]}".trim()
    private fun miss(player: Int) = answers[player]?.let { abs(it - solution) } ?: Long.MAX_VALUE

    override val unit get() = " puntos"
    override val pending get() = if (solved) emptyList() else everyone() - answers.keys
    override val patience get() = WRITE_SECONDS
    override val step get() = "$round$solved" + if (onePhone) answers.size else ""

    override fun botHint(player: Int): JSONObject? = if (player in pending) act("number" to solution, "year" to ("qué año" in card[0])) else null

    override fun play(player: Int, action: JSONObject) {
        if (solved) {
            if (player == 0 && action.has("next") && nextRound()) {
                card = draw().split('|')
                answers.clear()
                gains = emptyList()
            }
            return
        }
        if (player in answers) return
        answers[player] = action.optString("answer").toLongOrNull() ?: return
        if (pending.isEmpty()) solve()
    }

    override fun force() {
        if (!solved) solve()
    }

    private fun solve() {
        gains = names.indices.map { player ->
            val place = names.indices.count { miss(it) < miss(player) }
            when {
                player !in answers -> 0
                // Si son pocos, el último nunca se lleva nada.
                else -> (minOf(BEST, names.size - 1) - place).coerceAtLeast(0) + if (miss(player) == 0L) EXACT else 0
            }
        }
        gains.forEachIndexed { player, it -> scores[player] += it }
    }

    override fun ScreenBuilder.show(player: Int) {
        look("show")
        roundTitle()
        if (!solved) {
            together(player, "Escribe un número")
            card(card[0], "")
            if (player in answers) {
                card(worded(answers.getValue(player)), "Tu respuesta")
            } else {
                field("answer", (if ("qué año" in card[0]) "Año" else card[2].ifEmpty { "Número" }).let { if (it.length > 3) it.replaceFirstChar(Char::uppercase) else it }, 10, number = true)
                main("Listo", act(), needs = "answer")
            }
            return
        }
        sound(if (gains[player] > 0 || onePhone) "hit" else "foul", "solved$round")
        hint(card[0])
        big(worded(solution))
        // Cada respuesta en su sitio de la recta, para ver de un vistazo quién se ha acercado más.
        // Con mucha gente, solo quienes más cerca han quedado y quien mira.
        val closest = names.indices.filter { it in answers }.sortedBy(::miss).let { all -> all.filterIndexed { index, it -> index < 8 || it == player && !onePhone } }
        numberLine(solution, worded(solution), closest.map { Triple(it, names[it], answers.getValue(it)) })
        if (names.indices.any { miss(it) == 0L }) hint("🎯 ¡Clavado! " + names.indices.filter { miss(it) == 0L }.joinToString(", ") { names[it] })
        val best = minOf(BEST, names.size - 1)
        if (round == 1) hint("Quien más se acerca gana ${if (best == 1) "1 punto" else "$best puntos"}. Clavarlo suma $EXACT más.")
        ranking(player, gains = gains)
        between(player, "Siguiente pregunta")
    }
}
