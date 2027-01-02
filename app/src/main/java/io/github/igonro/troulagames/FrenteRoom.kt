package io.github.igonro.troulagames

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/**
 * En la frente con un móvil por persona, para el Modo Esmorga. Todos ven la palabra menos quien ha caído, y las personas
 * de [givers] le dan pistas por turnos. Cobran quien adivina y quien ha dado la última pista.
 */
class FrenteRoom(
    private val names: List<String>,
    private val guesser: Int,
    private val givers: List<Int>,
    private val teams: Boolean,
    private val word: String,
) : RoomGame {
    private var clue = 0
    private var ticks = ticksIn(CLUE_SECONDS)
    private var winner: Int? = null
    private var closed = false
    private val giver get() = givers[clue % givers.size]
    private val over get() = winner != null || clue == cluesFor(givers.size)

    override val tickMs = MINI_TICK_MS
    override val coins
        get() = when {
            !closed -> null
            winner == null -> names.map { 0 }
            teams -> names.indices.map { if (it == guesser) SHARED_COINS else 0 }
            else -> names.indices.map { if (it == guesser || it == winner) CLUE_COINS else 0 }
        }

    override val lead get() = guesser

    override fun tick() {
        if (!over && --ticks <= 0) missed()
    }

    private fun missed() {
        clue++
        ticks = ticksIn(CLUE_SECONDS)
    }

    override val wait: Wait?
        get() = if (closed) null else if (over) nextWait("over") else Wait("clue$clue", listOf(giver), CLUE_SECONDS, silent = true)

    override fun skip(alone: Boolean) = if (over) act(0, act("next" to true)) else missed()

    override fun act(player: Int, action: JSONObject) {
        when {
            over -> closed = player == 0 && action.has("next")
            // Puede llegar tarde, cuando ya le toca a otra persona.
            player != giver || action.optInt("clue", -1) != clue -> Unit
            action.has("hit") -> winner = giver
            action.has("miss") -> missed()
        }
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", if (over) "RESULT" else "PLAY").put("name", names[guesser]).put("guesses", player == guesser)
        if (over || player != guesser) view.put("word", word)
        if (over) return view.put("giver", winner?.let(names::get).orEmpty())
        return view.put("giver", names[giver]).put("gives", player == giver).put("clue", clue).put("left", secondsIn(ticks))
    }
}

@Composable
fun FrenteRoomScreen(play: RoomPlay) {
    val view = play.view
    val effects = play.party.effects
    val over = view.getString("phase") == "RESULT"
    val giver = view.getString("giver")
    val clue = view.optInt("clue")
    val gives = view.optBoolean("gives")
    fun send(key: String) = play.send(JSONObject().put(key, true).put("clue", clue))
    LaunchedEffect(over, clue) { if (!over && clue > 0) effects.pass() else if (over && giver.isNotEmpty()) effects.hit() }
    PlayScreen(
        Game.FRENTE,
        playing = true,
        play.onLeave,
        step = listOf(over, clue),
        actions = {
            if (over) {
                HostNext(play)
            } else if (gives) {
                SecondaryButton(stringResource(R.string.frente_miss), { send("miss") })
                BigButton(stringResource(R.string.hit), { send("hit") })
            }
        },
    ) {
        if (over) {
            Headline(if (giver.isEmpty()) stringResource(R.string.miss) else stringResource(R.string.frente_hit, giver))
            WordCard(view.getString("word"), Game.FRENTE.color)
            return@PlayScreen
        }
        Clock(view.getInt("left"), effects)
        if (view.getBoolean("guesses")) {
            Forehead(rememberFill(160.dp, 320.dp))
            Headline(stringResource(R.string.frente_giver, giver))
            Hint(stringResource(R.string.frente_answer))
        } else {
            WordCard(view.getString("word"), Game.FRENTE.color)
            Headline(if (gives) stringResource(R.string.frente_give, view.getString("name")) else stringResource(R.string.frente_giver, giver))
        }
    }
}
