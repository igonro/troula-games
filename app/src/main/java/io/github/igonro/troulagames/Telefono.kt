package io.github.igonro.troulagames

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_TEXT = 100
private const val MAX_STROKES = 400

/** Con mucha gente, las cadenas se acortan para que la partida no se haga eterna. */
private const val MAX_STEPS = 8

/** Los puntos viajan como enteros de 0 a 1000, que ocupan menos. */
fun strokesToJson(strokes: List<PenStroke>) = JSONArray(
    strokes.map { stroke -> JSONArray(listOf(stroke.color) + stroke.points.map { (it * 1000).roundToInt() }) },
)

fun strokesFromJson(json: JSONArray): List<PenStroke> = List(json.length()) { index ->
    val numbers = json.getJSONArray(index).ints()
    PenStroke(numbers.first(), FloatArray(numbers.size - 1) { numbers[it + 1] / 1000f })
}

/** Comprueba un dibujo que llega de otro móvil. */
fun validStrokes(json: JSONArray?): Boolean {
    if (json == null || json.length() > MAX_STROKES) return false
    return (0 until json.length()).all { index ->
        val stroke = json.optJSONArray(index) ?: return false
        stroke.length() >= 5 && stroke.length() % 2 == 1 &&
            stroke.optInt(0, -1) in PenColors.indices &&
            (1 until stroke.length()).all { stroke.optInt(it, -1) in 0..1001 }
    }
}

/** Cada cadena pasa por una persona distinta en cada paso. Los pasos pares se escriben y los impares se dibujan. */
class TelefonoRoom(private val names: List<String>) : RoomGame {
    private val steps = names.size.coerceAtMost(MAX_STEPS)
    private val chains = List(names.size) { mutableListOf<JSONObject>() }
    private val done = mutableMapOf<Int, JSONObject>()
    private var step = 0

    // Durante el final: cadena que se enseña y cuántos de sus pasos se ven.
    private var chain = 0
    private var shown = 1

    private fun chainOf(player: Int, step: Int) = Math.floorMod(player - step, names.size)
    private fun authorOf(chain: Int, step: Int) = (chain + step) % names.size

    override val wait: Wait?
        get() = when {
            step < steps -> Wait("step$step", names.indices - done.keys, if (step % 2 == 0) WRITE_SECONDS else SKETCH_SECONDS)
            chain == chains.lastIndex && shown == steps -> null
            else -> nextWait("$chain-$shown")
        }

    override fun skip(alone: Boolean) = act(0, act((if (step < steps) "force" else "next") to true))

    /** Un bot no sabe dibujar ni describir, así que pasa lo mismo que le llegó a quien va antes y la cadena no se estropea. */
    override fun botHint(player: Int): JSONObject? = if (step !in 2 until steps) null else chains[chainOf(player, step)][step - 2]

    override fun act(player: Int, action: JSONObject) {
        when {
            step == steps -> if (player == 0 && action.has("next")) showNext()
            action.has("force") -> if (player == 0) {
                names.indices.filter { it !in done }.forEach { done[it] = emptyEntry() }
                advance()
            }
            action.optInt("step", -1) == step && player !in done -> {
                done[player] = readEntry(action) ?: return
                if (done.size == names.size) advance()
            }
        }
    }

    private fun emptyEntry() = if (step % 2 == 0) JSONObject().put("text", "…") else JSONObject().put("strokes", JSONArray())

    private fun readEntry(action: JSONObject): JSONObject? = if (step % 2 == 0) {
        action.optString("text").trim().take(MAX_TEXT).takeIf(String::isNotEmpty)?.let { JSONObject().put("text", it) }
    } else {
        action.optJSONArray("strokes")?.takeIf(::validStrokes)?.let { JSONObject().put("strokes", it) }
    }

    private fun advance() {
        done.forEach { (player, entry) -> chains[chainOf(player, step)] += entry }
        done.clear()
        step++
    }

    private fun showNext() {
        if (shown < steps) {
            shown++
        } else if (chain < chains.lastIndex) {
            chain++
            shown = 1
        }
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("step", step).put("steps", steps)
        if (step == steps) {
            val entries = chains[chain].take(shown).mapIndexed { index, entry ->
                JSONObject(entry.toString()).put("author", names[authorOf(chain, index)])
            }
            return view
                .put("owner", names[chain])
                .put("entries", JSONArray(entries))
                .put("chain", chain)
                .put("chains", names.size)
                .put("last", chain == chains.lastIndex && shown == steps)
        }
        view.put("waiting", JSONArray(names.filterIndexed { index, _ -> index !in done }))
        if (player in done) return view.put("done", true)
        return if (step > 0) view.put("prompt", chains[chainOf(player, step)].last()) else view
    }
}

@Composable
fun TelefonoScreen(play: RoomPlay) {
    val view = play.view
    val step = view.getInt("step")
    val steps = view.getInt("steps")
    if (step == steps) {
        TelefonoReveal(play)
        return
    }
    val drawing = step % 2 == 1
    var text by rememberSaveable(step) { mutableStateOf("") }
    var strokes by rememberSaveable(step) { mutableStateOf(emptyList<PenStroke>()) }
    var pen by rememberSaveable { mutableIntStateOf(0) }
    val done = view.optBoolean("done")
    PlayScreen(
        Game.TELEFONO,
        playing = true,
        play.onLeave,
        step = step to done,
        actions = {
            if (done) {
                ForceButton(play)
            } else {
                BigButton(
                    stringResource(R.string.done),
                    {
                        val action = JSONObject().put("step", step)
                        if (drawing) action.put("strokes", strokesToJson(strokes)) else action.put("text", text)
                        play.send(action)
                    },
                    enabled = if (drawing) strokes.isNotEmpty() else text.isNotBlank(),
                )
            }
        },
    ) {
        if (done) {
            Cans(96.dp)
            Waiting(view.getJSONArray("waiting").strings())
            return@PlayScreen
        }
        Hint(stringResource(R.string.telefono_step, step + 1, steps))
        val prompt = view.optJSONObject("prompt")
        when {
            drawing -> {
                // Pequeño, para que la hoja y los rotuladores quepan sin desplazar.
                Text(prompt?.optString("text").orEmpty(), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
                DrawingPad(strokes, pen = pen, onStroke = { strokes = strokes + it })
                PenPicker(pen) { pen = it }
                TextButton({ strokes = strokes.dropLast(1) }, Modifier.align(Alignment.CenterHorizontally), enabled = strokes.isNotEmpty()) { Text(stringResource(R.string.undo)) }
            }
            else -> {
                if (prompt == null) {
                    Cans(120.dp)
                    Headline(stringResource(R.string.telefono_write))
                } else {
                    DrawingPad(strokesFromJson(prompt.getJSONArray("strokes")))
                }
                val label = stringResource(if (prompt == null) R.string.telefono_phrase else R.string.telefono_what)
                AnswerField(label, text, MAX_TEXT) { text = it }
                if (prompt == null) {
                    val decks = play.party.decks
                    TextButton({ text = decks.draw("frases", decks.cards(R.raw.frases)) }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.telefono_idea)) }
                }
            }
        }
    }
}

@Composable
private fun TelefonoReveal(play: RoomPlay) {
    val view = play.view
    val last = view.getBoolean("last")
    val entries = view.getJSONArray("entries").objects()
    PlayScreen(
        Game.TELEFONO,
        playing = !last,
        play.onLeave,
        step = view.getInt("chain"),
        actions = {
            if (last) RoomEndActions(play) else HostNext(play)
        },
    ) {
        Hint(stringResource(R.string.telefono_count, view.getInt("chain") + 1, view.getInt("chains")))
        Headline(stringResource(R.string.telefono_chain, view.getString("owner")))
        // Lo último va arriba para que no haya que desplazarse a buscarlo.
        entries.asReversed().forEach { entry ->
            Author(entry.getString("author"))
            val strokes = entry.optJSONArray("strokes")
            // Cada paso, en su hoja o en su tarjeta, como si se fueran pasando papeles.
            if (strokes == null) WordCard(entry.getString("text"), Game.TELEFONO.color) else DrawingPad(strokesFromJson(strokes))
        }
    }
}
