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
    override val step get() = "$round$solved" + if (onePhone) answers.size else ""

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
        roundTitle()
        if (!solved) {
            together(player, "Escribe un número")
            title(card[0])
            if (player in answers) {
                card(worded(answers.getValue(player)), "Es lo que has dicho")
            } else {
                field("answer", (if ("qué año" in card[0]) "Año" else card[2].ifEmpty { "Número" }).let { if (it.length > 3) it.replaceFirstChar(Char::uppercase) else it }, 10, number = true)
                main("Listo", act(), needs = "answer")
            }
            return
        }
        sound(if (gains[player] > 0 || onePhone) "hit" else "foul", "solved$round")
        hint(card[0])
        big(worded(solution))
        panel(
            "Quién se ha acercado más",
            names.indices.sortedBy(::miss).map { Line(names[it] + if (miss(it) == 0L) " 🎯 ¡Clavado!" else "", answers[it]?.let(::spaced) ?: "sin respuesta", it == player && !onePhone) },
        )
        val best = minOf(BEST, names.size - 1)
        hint("Quien más se acerca gana ${if (best == 1) "1 punto" else "$best puntos"}. Clavarlo suma $EXACT más.")
        ranking(player, gains = gains)
        between(player, "Siguiente pregunta")
    }
}
