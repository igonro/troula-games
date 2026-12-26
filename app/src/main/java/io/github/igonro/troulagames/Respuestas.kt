package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.text.font.FontWeight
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

    override val wait: Wait?
        get() = when (phase) {
            Phase.WRITE -> Wait("write$round", names.indices - answers.keys, WRITE_SECONDS)
            Phase.VOTE -> Wait("vote$round", names.indices.filter(::mustVote), TURN_SECONDS + 15)
            Phase.RESULT -> nextWait("result$round")
            Phase.END -> null
        }

    override fun skip(alone: Boolean) = if (phase == Phase.RESULT) carryOn(alone) else act(0, act("force" to true))

    override var bots = emptySet<Int>()

    /** Trolas para los bots: respuestas de otras preguntas, que al menos suenan a respuesta. */
    private var spare = -1 to emptyList<String>()

    override fun botHint(player: Int): JSONObject? = when {
        phase == Phase.VOTE -> act("truth" to options.indexOfFirst { it.authors.isEmpty() })
        phase != Phase.WRITE || player !in bots -> null
        else -> {
            if (spare.first != round) spare = round to bots.map { tidy(draw().substringAfter(':')) }
            act("answer" to spare.second[bots.indexOf(player).coerceIn(spare.second.indices)])
        }
    }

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
                .put("vote", votes[player] ?: -1)
            Phase.RESULT -> view.put(
                "options",
                JSONArray(
                    options.mapIndexed { index, option ->
                        JSONObject()
                            .put("text", option.text)
                            .put("yours", votes[player] == index)
                            .put("authors", JSONArray(option.authors.map { names[it] }))
                            .put("voters", JSONArray(votes.filterValues { it == index }.keys.sorted().map { names[it] }))
                            .put("authorIds", JSONArray(option.authors.sorted()))
                            .put("voterIds", JSONArray(votes.filterValues { it == index }.keys.sorted()))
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
        look = "felt",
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
        WordCard(view.getString("question"), Game.RESPUESTAS.color, small = !done && phase != "WRITE")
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
                Answers(view.getJSONArray("options").objects().mapIndexed { index, option ->
                    {
                        AnswerCard(option.getString("text"), dim = option.getBoolean("mine"), onClick = if (option.getBoolean("mine")) null else ({ play.send(JSONObject().put("vote", index)) }))
                    }
                })
            }
            else -> {
                // Primero la verdad, que es lo que todos buscan y con muchas mentiras no cabría.
                Answers(view.getJSONArray("options").objects().sortedByDescending { it.getJSONArray("authors").length() == 0 }.map { { RevealedOption(it) } }, most = 4)
                RoomScores(view)
            }
        }
    }
}

/** Las respuestas como cartas sobre la mesa, de dos en dos o, si son muchas, más juntas. */
@Composable
private fun Answers(cards: List<@Composable () -> Unit>, most: Int = 3) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp)) {
    val columns = if (cards.size > 12) most else if (cards.size > 8) 3 else 2
    cards.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
            row.forEach { Box(Modifier.weight(1f).fillMaxHeight()) { it() } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** Una respuesta en su carta. Al descubrirlas, la verdadera lleva un sello verde y cada trola el de quien la escribió. */
@Composable
private fun AnswerCard(text: String, says: String = text, dim: Boolean = false, onClick: (() -> Unit)? = null, stamp: String = "", stampColor: Color = Color.Unspecified, footer: @Composable () -> Unit = {}) {
    val shape = RoundedCornerShape(14.dp)
    Column(
        Modifier
            .fillMaxSize()
            .heightIn(min = 72.dp)
            .shadow(if (dim) 0.dp else 4.dp, shape)
            .background(if (dim) CardPaper.copy(alpha = 0.45f) else CardPaper, shape)
            .border(2.dp, if (stamp.isNotEmpty()) stampColor else Ink.copy(alpha = 0.3f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = says
                if (onClick != null) onClick { onClick(); true }
                if (dim) disabled()
            }
            .padding(8.dp),
        Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        if (stamp.isNotEmpty()) {
            Text(
                stamp,
                Modifier.rotate(-6f).border(2.5.dp, stampColor, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp),
                color = stampColor,
                fontWeight = FontWeight.Black,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Text(text, color = Ink, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        footer()
    }
}

@Composable
private fun RevealedOption(option: JSONObject) {
    val authors = option.getJSONArray("authors").strings()
    val authorIds = option.getJSONArray("authorIds").ints()
    val voters = option.getJSONArray("voters").strings()
    val voterIds = option.getJSONArray("voterIds").ints()
    val truth = authors.isEmpty()
    val says = listOfNotNull(
        option.getString("text"),
        if (truth) stringResource(R.string.respuestas_truth) else stringResource(R.string.respuestas_lie, authors.joinToString(", ")),
        voters.takeIf { it.isNotEmpty() }?.let { stringResource(R.string.respuestas_voters, it.joinToString(", ")) },
    ).joinToString(". ")
    AnswerCard(
        option.getString("text"),
        says = says,
        stamp = if (truth) "✓ " + stringResource(R.string.respuestas_truth_stamp) else "🤥 " + authors.joinToString(", "),
        stampColor = if (truth) Color(0xFF1E8E5A) else Color(0xFFD32F2F),
    ) {
        // Las fichas de quienes la han elegido, pegadas a la carta.
        if (voterIds.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)) {
                voterIds.forEachIndexed { i, it -> PlayerToken(voters[i], sideColor(it % SideCount), 26.dp) }
            }
        }
    }
}
