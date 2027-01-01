package io.github.igonro.troulagames

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private const val TELL_SECONDS = 75
private const val NEEDLE_SECONDS = 30
private const val NEEDLE_DELAY_MS = 150L

/**
 * Sintonía con un móvil por persona, para el Modo Esmorga. Quien ha caído da la pista en voz alta y cada persona de
 * [guessers] pone su aguja sin ver las demás. Por equipos la pone una sola, con la ayuda del resto.
 */
class SintoniaRoom(
    private val names: List<String>,
    private val guide: Int,
    private val guessers: List<Int>,
    private val teams: Boolean,
    private val draw: () -> Pair<String, Int>,
) : RoomGame {
    private enum class Phase { CLUE, GUESS, RESULT }

    private var phase = Phase.CLUE
    private var card = draw()
    private var ticks = ticksIn(TELL_SECONDS)

    /** Dónde está la aguja de cada persona, aunque no la haya fijado, por si se acaba el tiempo. */
    private val needles = mutableMapOf<Int, Int>()
    private val locked = mutableSetOf<Int>()
    private var closed = false

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (closed) scores() else null

    private fun scores(): List<Int> {
        val points = names.indices.map { player -> needles[player]?.let { zonePoints(it, card.second) } ?: 0 }
        if (teams) return names.indices.map { if (it == guide) points[guessers.single()] else 0 }
        return names.indices.map { if (it == guide) sharedCoins(points.count { it > 0 }, guessers.size) else (points[it] - 1).coerceAtLeast(0) }
    }

    override fun tick() {
        if (phase != Phase.RESULT && --ticks <= 0) advance()
    }

    private fun advance() {
        phase = if (phase == Phase.CLUE) Phase.GUESS else Phase.RESULT
        ticks = ticksIn(NEEDLE_SECONDS)
    }

    override val wait: Wait?
        get() = when (phase) {
            Phase.CLUE -> Wait("clue", listOf(guide), TELL_SECONDS, silent = true)
            Phase.GUESS -> Wait("guess", guessers - locked, NEEDLE_SECONDS, silent = true)
            Phase.RESULT -> if (closed) null else nextWait("result")
        }

    override fun skip(alone: Boolean) = if (phase == Phase.RESULT) act(0, act("next" to true)) else advance()

    override fun botHint(player: Int): JSONObject? = if (phase == Phase.GUESS) act("target" to card.second) else null

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.CLUE -> if (player == guide && action.has("change")) card = draw() else if (player == guide && action.has("told")) advance()
            Phase.GUESS -> {
                if (player in guessers && player !in locked) {
                    if (action.has("needle")) needles[player] = action.optInt("needle", 50).coerceIn(0, 100)
                    if (action.has("lock")) locked += player
                }
                if (locked.size == guessers.size || (isHost && action.has("force"))) advance()
            }
            Phase.RESULT -> closed = isHost && action.has("next")
        }
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("scale", card.first).put("name", names[guide]).put("guides", player == guide)
        if (player == guide || phase == Phase.RESULT) view.put("target", card.second)
        if (phase == Phase.RESULT) return view.put("needles", JSONArray(guessers.mapNotNull(needles::get))).put("scores", scoresToJson(names, scores().toIntArray()))
        return view.put("left", secondsIn(ticks)).put("done", phase == Phase.GUESS && (player !in guessers || player in locked))
            .put("waiting", JSONArray((guessers - locked).map(names::get)))
    }
}

@Composable
fun SintoniaRoomScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val guides = view.getBoolean("guides")
    val done = view.optBoolean("done")
    val name = view.getString("name")
    var guess by rememberSaveable { mutableIntStateOf(50) }
    var moved by rememberSaveable { mutableStateOf(false) }
    fun send(key: String, value: Any = true) = play.send(JSONObject().put(key, value))
    if (phase == "GUESS" && !done && moved) {
        // Se manda al dejar de moverla, para que valga aunque se acabe el tiempo sin fijarla.
        LaunchedEffect(guess) {
            delay(NEEDLE_DELAY_MS)
            send("needle", guess)
        }
    }
    PlayScreen(
        Game.SINTONIA,
        playing = true,
        play.onLeave,
        step = listOf(phase, done),
        actions = {
            when {
                phase == "RESULT" -> HostNext(play)
                phase == "CLUE" && guides -> {
                    SecondaryButton(stringResource(R.string.sintonia_change), { send("change") })
                    BigButton(stringResource(R.string.sintonia_told), { send("told") })
                }
                phase == "GUESS" && !done -> BigButton(stringResource(R.string.sintonia_lock), { play.send(JSONObject().put("needle", guess).put("lock", true)) })
                phase == "GUESS" -> ForceButton(play)
            }
        },
    ) {
        if (phase != "RESULT") Clock(view.getInt("left"), play.party.effects)
        val shown = Sintonia(1, listOf(0), scale = view.getString("scale"), target = view.optInt("target"), guess = guess)
        val places = phase == "GUESS" && !done
        val move: (Int) -> Unit = {
            guess = it
            moved = true
        }
        Dial(
            shown,
            showTarget = view.has("target"),
            needle = places,
            others = view.optJSONArray("needles")?.ints().orEmpty(),
            onMove = if (places) move else null,
        )
        when {
            phase == "RESULT" -> RoomScores(view)
            phase == "CLUE" -> Hint(if (guides) stringResource(R.string.sintonia_tell) else stringResource(R.string.codigo_thinking, name))
            done -> Waiting(view.getJSONArray("waiting").strings())
            else -> Hint(stringResource(R.string.sintonia_place, name))
        }
    }
}
