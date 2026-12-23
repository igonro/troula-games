package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_ANSWER = 30
private const val CATEGORIES = 6
private const val SECONDS = 120
private const val UNIQUE_POINTS = 10
private const val REPEATED_POINTS = 5

/** Letras por las que empiezan suficientes palabras en español. */
private const val LETTERS = "ABCDEFGHILMNOPRSTV"

/** Si una respuesta empieza por la letra, sin contar el artículo ni las tildes. */
fun startsWith(answer: String, letter: Char) = normalized(answer).startsWith(letter.lowercaseChar())

/** Cada persona rellena sus casillas. Cuando alguien grita «¡Arriba España!», se revisan entre todos. */
class CategoriasRoom(
    private val names: List<String>,
    private val rounds: Int,
    private val size: Int = CATEGORIES,
    private val seconds: Int = SECONDS,
    /** Bando de cada persona, porque las protestas cuentan por equipos. */
    private val sides: List<Int> = names.indices.toList(),
    private val drawCategories: (Int) -> List<String>,
) : RoomGame {
    private enum class Phase { WRITE, REVIEW, RESULT, END }

    private val letters = LETTERS.toList().shuffled()
    private var phase = Phase.WRITE
    private var round = 0
    private var categories = drawCategories(size)
    private val letter get() = letters[round % letters.size]

    /** Lo que lleva escrito cada persona, que llega según escribe para no perder nada al terminar. */
    private var answers = blankAnswers()
    private var stoppedBy: Int? = null

    // Durante la revisión: categoría que se ve y quién ha protestado contra la respuesta de cada persona.
    private var category = 0
    private var objections = List(names.size) { mutableSetOf<Int>() }
    private val scores = IntArray(names.size)

    override val coins get() = if (phase == Phase.END) scores.map { it / REPEATED_POINTS } else null

    private fun blankAnswers() = List(names.size) { MutableList(size) { "" } }

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.WRITE -> {
                action.optJSONArray("draft")?.let { draft ->
                    repeat(size) { answers[player][it] = draft.optString(it).trim().take(MAX_ANSWER) }
                }
                val complete = answers[player].all { startsWith(it, letter) }
                if ((action.has("stop") && complete) || (isHost && action.has("timeUp"))) {
                    stoppedBy = player.takeIf { action.has("stop") }
                    phase = Phase.REVIEW
                    category = 0
                }
            }
            Phase.REVIEW -> {
                objections.getOrNull(action.optInt("object", -1))?.let { if (!it.remove(player)) it += player }
                if (isHost && action.has("next")) closeCategory()
            }
            Phase.RESULT -> if (isHost && action.has("next")) nextRound()
            Phase.END -> Unit
        }
    }

    private val sideCount = sides.distinct().size

    /** Se anula si protesta más de la mitad de los demás bandos. Si solo hay dos, tienen que estar de acuerdo. */
    private fun valid(player: Int): Boolean {
        val against = objections[player].map(sides::get).toSet()
        val rejected = if (sideCount == 2) against.size == 2 else (against - sides[player]).size * 2 > sideCount - 1
        return startsWith(answers[player][category], letter) && !rejected
    }

    private fun points(player: Int): Int {
        if (!valid(player)) return 0
        val answer = normalized(answers[player][category])
        val repeated = names.indices.any { it != player && valid(it) && normalized(answers[it][category]) == answer }
        return if (repeated) REPEATED_POINTS else UNIQUE_POINTS
    }

    private fun closeCategory() {
        val points = names.indices.map(::points)
        points.forEachIndexed { player, it -> scores[player] += it }
        objections.forEach { it.clear() }
        if (category < size - 1) category++ else phase = Phase.RESULT
    }

    private fun nextRound() {
        if (++round == rounds) {
            phase = Phase.END
            return
        }
        categories = drawCategories(size)
        answers = blankAnswers()
        stoppedBy = null
        phase = Phase.WRITE
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("round", (round + 1).coerceAtMost(rounds)).put("rounds", rounds)
        when (phase) {
            Phase.WRITE -> view.put("letter", "$letter").put("categories", JSONArray(categories)).put("seconds", seconds)
            Phase.REVIEW -> view
                .put("letter", "$letter")
                .put("category", categories[category])
                .put("two", sideCount == 2)
                .put("stoppedBy", stoppedBy?.let(names::get).orEmpty())
                .put(
                    "answers",
                    JSONArray(
                        names.indices.map {
                            JSONObject()
                                .put("name", names[it])
                                .put("text", answers[it][category])
                                .put("points", points(it))
                                .put("objections", objections[it].size)
                                .put("canObject", sides[it] != sides[player] || sideCount == 2)
                        },
                    ),
                )
            else -> view.put("scores", scoresToJson(names, scores))
        }
        return view
    }
}

@Composable
fun CategoriasScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val round = view.getInt("round")
    val letter = view.optString("letter").firstOrNull() ?: ' '
    var answers by rememberSaveable(round) { mutableStateOf(List(view.optJSONArray("categories")?.length() ?: 0) { "" }) }
    PlayScreen(
        Game.CATEGORIAS,
        playing = phase != "END",
        play.onLeave,
        step = listOf(phase, round, view.optString("category")),
        actions = {
            when (phase) {
                "WRITE" -> BigButton(
                    stringResource(R.string.categorias_stop),
                    { play.send(JSONObject().put("draft", JSONArray(answers)).put("stop", true)) },
                    enabled = answers.all { startsWith(it, letter) },
                )
                "REVIEW" -> HostNext(play)
                "RESULT" -> HostNext(play, if (round == view.getInt("rounds")) R.string.see_result else R.string.next_round)
                else -> RoomEndActions(play)
            }
        },
    ) {
        when (phase) {
            "WRITE" -> {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
                    Text("$letter", style = MaterialTheme.typography.displayLarge)
                    Column(Modifier.weight(1f)) {
                        Countdown(round, view.getInt("seconds"), play.party.effects) {
                            // Con el del anfitrión basta para terminar a la vez en todos los móviles.
                            if (play.isHost) play.send(JSONObject().put("timeUp", true))
                        }
                    }
                }
                view.getJSONArray("categories").strings().forEachIndexed { index, category ->
                    val answer = answers[index]
                    val wrong = answer.isNotBlank() && !startsWith(answer, letter)
                    OutlinedTextField(
                        answer,
                        { value ->
                            answers = answers.mapIndexed { i, it -> if (i == index) value.take(MAX_ANSWER) else it }
                            play.send(JSONObject().put("draft", JSONArray(answers)))
                        },
                        Modifier.fillMaxWidth(),
                        label = { Text(category) },
                        isError = wrong,
                        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                        singleLine = true,
                        shape = CardShape,
                    )
                }
            }
            "REVIEW" -> {
                val stoppedBy = view.getString("stoppedBy")
                Hint(
                    if (stoppedBy.isEmpty()) {
                        stringResource(R.string.categorias_time_up, view.getString("letter"))
                    } else {
                        stringResource(R.string.categorias_stopped, stoppedBy, view.getString("letter"))
                    },
                )
                Headline(view.getString("category"))
                Hint(stringResource(if (view.getBoolean("two")) R.string.categorias_review_two else R.string.categorias_review))
                view.getJSONArray("answers").objects().forEachIndexed { index, answer ->
                    ReviewedAnswer(answer) { play.send(JSONObject().put("object", index)) }
                }
            }
            "RESULT" -> {
                val rounds = view.getInt("rounds")
                if (rounds > 1) Headline(stringResource(R.string.round_of, round, rounds))
                RoomScores(view)
            }
            else -> RoomResult(view)
        }
    }
}

@Composable
private fun ReviewedAnswer(answer: JSONObject, onObject: () -> Unit) {
    val text = answer.getString("text")
    val points = answer.getInt("points")
    val objections = answer.getInt("objections")
    Surface(
        onObject,
        Modifier.fillMaxWidth(),
        enabled = text.isNotEmpty() && answer.getBoolean("canObject"),
        shape = CardShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text.ifEmpty { "—" }, style = MaterialTheme.typography.titleLarge)
                Text(answer.getString("name"), color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (objections > 0) {
                    Text(
                        pluralStringResource(R.plurals.categorias_objections, objections, objections),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
            Text("$points", textAlign = TextAlign.End, style = MaterialTheme.typography.titleLarge)
        }
    }
}
