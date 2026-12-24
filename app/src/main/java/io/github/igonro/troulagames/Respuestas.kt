package io.github.igonro.troulagames

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_ANSWER = 60
private const val TRUTH_POINTS = 2

/** Mezcla la respuesta verdadera con las inventadas. Puntúa quien la encuentra y quien engaña a otros. */
class RespuestasRoom(
    private val names: List<String>,
    private val rounds: Int,
    /** Bando de cada persona. No se cobra por engañar a alguien del propio equipo. */
    private val sides: List<Int> = names.indices.toList(),
    private val draw: () -> String,
) : RoomGame {
    private enum class Phase { WRITE, VOTE, RESULT, END }

    private class Option(val text: String, val authors: List<Int>)

    private var phase = Phase.WRITE
    private var round = 0
    private var card = draw()
    private val answers = mutableMapOf<Int, String>()
    private val votes = mutableMapOf<Int, Int>()
    private var options = emptyList<Option>()
    private val scores = IntArray(names.size)

    override val coins get() = if (phase == Phase.END) scores.toList() else null

    /** Quienes han escrito sin querer la respuesta verdadera y tienen que inventar otra. */
    private val tooGood = mutableSetOf<Int>()

    private val truth get() = tidy(card.substringAfter(':'))

    override fun act(player: Int, action: JSONObject) {
        val force = player == 0 && action.has("force")
        when (phase) {
            Phase.WRITE -> {
                if (!force) write(player, action.optString("answer"))
                if (force || answers.size == names.size) startVote()
            }
            Phase.VOTE -> {
                val option = options.getOrNull(action.optInt("vote", -1))
                if (option != null && player !in votes && player !in option.authors) votes[player] = options.indexOf(option)
                if (force || names.indices.none(::mustVote)) finishRound()
            }
            Phase.RESULT -> if (player == 0 && (action.has("next") || action.has("finish"))) nextRound(action.has("finish"))
            Phase.END -> Unit
        }
    }

    private fun write(player: Int, text: String) {
        val answer = tidy(text)
        if (answer.isEmpty() || player in answers) return
        if (normalized(answer) == normalized(truth)) {
            tooGood += player
        } else {
            tooGood -= player
            answers[player] = answer
        }
    }

    /** Si aún tiene que votar. No vota quien solo podría elegir la verdadera, porque las demás son suyas. */
    private fun mustVote(player: Int) = player !in votes && options.count { player !in it.authors } > 1

    private fun startVote() {
        val invented = answers.entries.groupBy({ normalized(it.value) }, { it.key })
            .map { (_, authors) -> Option(answers.getValue(authors.first()), authors) }
        options = (invented + Option(truth, emptyList())).shuffled()
        phase = Phase.VOTE
        if (names.indices.none(::mustVote)) finishRound()
    }

    private fun finishRound() {
        votes.forEach { (player, option) ->
            val authors = options[option].authors
            if (authors.isEmpty()) scores[player] += TRUTH_POINTS
            // Si dos del mismo equipo han escrito lo mismo, solo cuenta una vez.
            authors.filter { sides[it] != sides[player] }.distinctBy(sides::get).forEach { scores[it]++ }
        }
        phase = Phase.RESULT
    }

    private fun nextRound(finish: Boolean) {
        if (++round == rounds || finish) {
            phase = Phase.END
            return
        }
        answers.clear()
        votes.clear()
        tooGood.clear()
        card = draw()
        phase = Phase.WRITE
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("round", round + 1).put("rounds", rounds).put("question", cardTitle(card))
        when (phase) {
            Phase.WRITE -> view
                .put("done", player in answers)
                .put("tooGood", player in tooGood)
                .put("waiting", JSONArray(names.filterIndexed { i, _ -> i !in answers }))
            Phase.VOTE -> view
                .put("done", !mustVote(player))
                .put("waiting", JSONArray(names.filterIndexed { i, _ -> mustVote(i) }))
                .put("options", JSONArray(options.map { JSONObject().put("text", it.text).put("mine", player in it.authors) }))
            Phase.RESULT -> view.put(
                "options",
                JSONArray(
                    options.mapIndexed { index, option ->
                        JSONObject()
                            .put("text", option.text)
                            .put("yours", votes[player] == index)
                            .put("authors", JSONArray(option.authors.map { names[it] }))
                            .put("voters", JSONArray(votes.filterValues { it == index }.keys.sorted().map { names[it] }))
                    },
                ),
            )
            Phase.END -> Unit
        }
        if (phase == Phase.RESULT || phase == Phase.END) view.put("scores", scoresToJson(names, scores))
        return view
    }

    /** Mismo aspecto para todas, para que no se note cuál es la verdadera. */
    private fun tidy(text: String) = cardTitle(text.replace(":", "")).trimEnd('.', ' ').take(MAX_ANSWER)
}

@Composable
fun RespuestasScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val round = view.getInt("round")
    val done = view.optBoolean("done")
    var answer by rememberSaveable(round) { mutableStateOf("") }
    PlayScreen(
        Game.RESPUESTAS,
        playing = play.onBoard || phase != "END",
        play.onLeave,
        step = listOf(phase, round, done),
        actions = {
            when {
                phase == "END" -> RoomEndActions(play)
                phase == "RESULT" -> HostNext(play, if (round == view.getInt("rounds")) R.string.see_result else R.string.next_round)
                done -> ForceButton(play)
                phase == "WRITE" -> BigButton(
                    stringResource(R.string.done),
                    { play.send(JSONObject().put("answer", answer)) },
                    enabled = answer.isNotBlank(),
                )
            }
        },
    ) {
        if (phase == "END") {
            RoomResult(view)
            return@PlayScreen
        }
        RoundHint(round, view.getInt("rounds"))
        Text(view.getString("question"), style = MaterialTheme.typography.headlineMedium)
        when {
            done -> Waiting(view.getJSONArray("waiting").strings())
            phase == "WRITE" -> {
                AnswerField(stringResource(R.string.respuestas_write), answer, MAX_ANSWER) { answer = it }
                if (view.getBoolean("tooGood")) {
                    Text(stringResource(R.string.respuestas_too_good), color = MaterialTheme.colorScheme.error)
                } else {
                    Hint(stringResource(R.string.respuestas_write_help))
                }
            }
            phase == "VOTE" -> {
                Hint(stringResource(R.string.respuestas_vote))
                view.getJSONArray("options").objects().forEachIndexed { index, option ->
                    SecondaryButton(
                        option.getString("text"),
                        { play.send(JSONObject().put("vote", index)) },
                        enabled = !option.getBoolean("mine"),
                    )
                }
            }
            else -> {
                // Primero la verdad, que es lo que todos buscan y con muchas mentiras no cabría.
                view.getJSONArray("options").objects().sortedByDescending { it.getJSONArray("authors").length() == 0 }.forEach { RevealedOption(it) }
                RoomScores(view)
            }
        }
    }
}

@Composable
private fun RevealedOption(option: JSONObject) {
    val authors = option.getJSONArray("authors").strings()
    val voters = option.getJSONArray("voters").strings()
    val mark = if (authors.isEmpty()) Mark.RIGHT else if (option.getBoolean("yours")) Mark.WRONG else Mark.NONE
    OptionCard(mark, enabled = false, {}, Modifier.padding(12.dp)) {
        Text(option.getString("text"), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        Text(
            if (authors.isEmpty()) stringResource(R.string.respuestas_truth) else stringResource(R.string.respuestas_lie, authors.joinToString(", ")),
            textAlign = TextAlign.Center,
        )
        if (voters.isNotEmpty()) Text(stringResource(R.string.respuestas_voters, voters.joinToString(", ")), textAlign = TextAlign.Center)
    }
}
