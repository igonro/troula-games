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

private const val MAX_ANSWER = 40
const val REBANO_GOAL = 8

/** Monedas en el Modo Esmorga por acertar con la mayoría y las que pierde quien responde lo más raro. */
private const val HERD_COINS = 3
private const val SHEEP_COINS = 2

/** Puntúa quien coincide con la mayoría. La oveja negra impide ganar a quien se queda solo. */
class RebanoRoom(
    private val names: List<String>,
    /** Una sola pregunta, en lugar de seguir hasta que alguien llegue a la meta. */
    private val single: Boolean = false,
    /** Puntos para ganar, o [FREE_ROUNDS] si se juega hasta que el anfitrión quiera. */
    private val goal: Int = REBANO_GOAL,
    private val draw: () -> String,
) : RoomGame {
    private enum class Phase { WRITE, REVIEW, RESULT, END }

    private var phase = Phase.WRITE
    private var round = 1
    private var question = draw()
    private val answers = mutableMapOf<Int, String>()

    /** Personas que han respondido lo mismo, de más a menos. */
    private var groups = emptyList<List<Int>>()
    private val scores = IntArray(names.size)
    private var blackSheep: Int? = null

    override val coins
        get() = if (phase == Phase.END) names.indices.map { if (it == blackSheep) -SHEEP_COINS else scores[it] * HERD_COINS } else null

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.WRITE -> {
                val answer = cardTitle(action.optString("answer").replace(":", "")).take(MAX_ANSWER)
                if (answer.isNotEmpty() && player !in answers) answers[player] = answer
                if (answers.size == names.size || (isHost && action.has("force"))) review()
            }
            Phase.REVIEW -> if (isHost) {
                action.optJSONArray("merge")?.let { merge(it.optInt(0, -1), it.optInt(1, -1)) }
                if (action.has("next")) score()
            }
            Phase.RESULT -> if (isHost && (action.has("next") || action.has("finish"))) nextRound(action.has("finish"))
            Phase.END -> Unit
        }
    }

    private fun review() {
        groups = answers.keys.sorted().groupBy { normalized(answers.getValue(it)) }.values.sortedByDescending { it.size }
        phase = Phase.REVIEW
    }

    /** Junta dos respuestas que la aplicación no ha reconocido como iguales. */
    private fun merge(a: Int, b: Int) {
        if (a == b || a !in groups.indices || b !in groups.indices) return
        val rest = groups.filterIndexed { index, _ -> index != a && index != b }
        groups = (rest + listOf(groups[a] + groups[b])).sortedByDescending { it.size }
    }

    /** Las personas del grupo más numeroso, o nadie si hay empate. */
    private fun majority() = groups.firstOrNull()?.takeIf { it.size > 1 && it.size > (groups.getOrNull(1)?.size ?: 0) }.orEmpty()

    private fun score() {
        majority().forEach { scores[it]++ }
        groups.filter { it.size == 1 }.singleOrNull()?.let { blackSheep = it.single() }
        phase = Phase.RESULT
    }

    private fun winner(): Int? {
        if (goal == FREE_ROUNDS) {
            if (phase != Phase.END) return null
            val best = names.indices.filter { it != blackSheep }.maxOf(scores::get)
            return names.indices.singleOrNull { it != blackSheep && scores[it] == best }
        }
        return leaders().singleOrNull()
    }

    /** Quienes van primeros y ya han llegado a la meta. */
    private fun leaders(): List<Int> {
        val best = scores.max()
        return names.indices.filter { scores[it] == best && best >= goal && it != blackSheep }
    }

    private fun nextRound(finish: Boolean) {
        if (single || finish || winner() != null) {
            phase = Phase.END
            return
        }
        round++
        answers.clear()
        question = draw()
        phase = Phase.WRITE
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("round", round).put("question", question)
            .put("goal", if (single) 0 else goal).put("rounds", if (single) 1 else goal)
        if (phase == Phase.WRITE) {
            return view
                .put("done", player in answers)
                .put("waiting", JSONArray(names.filterIndexed { index, _ -> index !in answers }))
        }
        val winners = if (phase == Phase.REVIEW) emptyList() else majority()
        return view
            .put(
                "groups",
                JSONArray(
                    groups.map { group ->
                        JSONObject()
                            .put("text", group.map(answers::getValue).distinctBy(::normalized).joinToString(" / "))
                            .put("names", JSONArray(group.map(names::get)))
                            .put("wins", group == winners)
                    },
                ),
            )
            .put("blackSheep", blackSheep?.let(names::get).orEmpty())
            .put("scores", scoresToJson(names, scores))
            .put("winner", winner()?.let(names::get).orEmpty())
            .put("tied", goal != FREE_ROUNDS && leaders().size > 1)
    }
}

@Composable
fun RebanoScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val round = view.getInt("round")
    val done = view.optBoolean("done")
    var answer by rememberSaveable(round) { mutableStateOf("") }
    // Primera respuesta elegida para juntarla con otra.
    var merging by rememberSaveable(round) { mutableStateOf<Int?>(null) }
    PlayScreen(
        Game.REBANO,
        playing = play.onBoard || phase != "END",
        play.onLeave,
        step = listOf(phase, round, done),
        actions = {
            when {
                phase == "END" -> RoomEndActions(play)
                phase == "REVIEW" -> HostNext(play, R.string.rebano_count, canFinish = false)
                phase == "RESULT" -> HostNext(play, if (!play.onBoard && view.getString("winner").isEmpty()) R.string.next_round else R.string.see_result)
                done -> ForceButton(play)
                else -> BigButton(
                    stringResource(R.string.done),
                    { play.send(JSONObject().put("answer", answer)) },
                    enabled = answer.isNotBlank(),
                )
            }
        },
    ) {
        if (phase == "END") {
            val winner = view.getString("winner")
            Headline(if (winner.isEmpty()) stringResource(R.string.tie) else stringResource(R.string.winner, winner))
            RoomScores(view)
            return@PlayScreen
        }
        if (!play.onBoard) Hint(stringResource(R.string.round, round))
        Text(view.getString("question"), style = MaterialTheme.typography.headlineMedium)
        when {
            done -> Waiting(view.getJSONArray("waiting").strings())
            phase == "WRITE" -> {
                AnswerField(stringResource(R.string.rebano_answer), answer, MAX_ANSWER) { answer = it }
                val goal = view.getInt("goal")
                Hint(if (goal > 0) stringResource(R.string.rebano_help, goal) else stringResource(R.string.rebano_help_once))
            }
            else -> {
                val canMerge = phase == "REVIEW" && play.isHost
                if (canMerge) Hint(stringResource(R.string.rebano_merge))
                view.getJSONArray("groups").objects().forEachIndexed { index, group ->
                    val mark = if (group.getBoolean("wins")) Mark.RIGHT else if (merging == index) Mark.CHOSEN else Mark.NONE
                    OptionCard(mark, enabled = canMerge, {
                        val first = merging
                        merging = if (first == null) index else null
                        if (first != null && first != index) play.send(JSONObject().put("merge", JSONArray(listOf(first, index))))
                    }, Modifier.padding(12.dp)) {
                        Text(group.getString("text"), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                        Text(group.getJSONArray("names").strings().joinToString(", "), textAlign = TextAlign.Center)
                    }
                }
                if (phase == "RESULT") {
                    val blackSheep = view.getString("blackSheep")
                    if (blackSheep.isNotEmpty()) Hint(stringResource(R.string.rebano_black_sheep, blackSheep))
                    if (view.getBoolean("tied")) Hint(stringResource(R.string.rebano_tied))
                    RoomScores(view)
                }
            }
        }
    }
}
