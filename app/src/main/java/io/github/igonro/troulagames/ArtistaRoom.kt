package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.igonro.troulagames.Artista.Phase
import org.json.JSONArray
import org.json.JSONObject

/** Trazo sospechoso con un móvil por persona: cada uno dibuja en el suyo y el dibujo crece en todos. */
class ArtistaRoom(private var game: Artista) : RoomGame {
    private val names = game.names
    private val ready = mutableSetOf<Int>()
    private var closed = false

    override val coins get() = if (closed) names.indices.map { hiddenCoins(it in game.fakes, !game.fakesWin) } else null

    /** Un bot no dibuja ni finge: su turno se salta y, si le ha tocado fingir al repartir, se lo queda una persona. */
    override var bots = emptySet<Int>()
        set(value) {
            field = value
            if (game.phase == Phase.DEAL && ready.none { it !in value }) {
                val free = (names.indices - value - game.fakes).shuffled().iterator()
                game = game.copy(fakes = game.fakes.map { if (it in value && free.hasNext()) free.next() else it }.toSet())
            }
            skipBots()
        }

    private fun skipBots() {
        if (bots.size == names.size) return
        while (game.phase == Phase.DRAW && game.player in bots) game = game.copy(draft = null).confirmStroke()
    }

    override val wait: Wait?
        get() {
            val key = "${game.phase}${game.turn}"
            return when (game.phase) {
                Phase.DEAL -> Wait(key, names.indices - ready, TURN_SECONDS)
                Phase.DRAW -> Wait(key, listOf(game.player), TURN_SECONDS)
                Phase.VOTE -> Wait(key, listOf(0), TALK_SECONDS / 2, Wait.Kind.GROUP, talk = true)
                Phase.GUESS -> Wait(key, peopleIn(names.indices - game.accused!!, bots), WRITE_SECONDS, Wait.Kind.GROUP, talk = true)
                Phase.END -> null
            }
        }

    override fun skip(alone: Boolean) {
        when (game.phase) {
            Phase.DEAL -> act(0, act("force" to true))
            Phase.DRAW -> game = game.copy(draft = null).confirmStroke()
            // Si nadie marca a quién se acusa, se acusa a alguien al azar: así la partida termina.
            Phase.VOTE -> game = game.accuse(names.indices.random())
            Phase.GUESS -> game = game.guess(false)
            Phase.END -> act(0, act("next" to true))
        }
        skipBots()
    }

    override fun act(player: Int, action: JSONObject) {
        play(player, action)
        skipBots()
    }

    private fun play(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (game.phase) {
            Phase.DEAL -> {
                if (action.has("done")) ready += player
                if (ready.size == names.size || (isHost && action.has("force"))) game = game.copy(phase = Phase.DRAW)
            }
            Phase.DRAW -> if (player == game.player) {
                stroke(action, "draft")?.let { game = game.copy(draft = it.firstOrNull()) }
                stroke(action, "done")?.firstOrNull()?.let { game = game.copy(draft = it).confirmStroke() }
            } else if (isHost && action.optInt("skip", -1) == game.turn) {
                game = game.copy(draft = null).confirmStroke()
            }
            Phase.VOTE -> {
                val target = action.optInt("target", -1)
                if (isHost && target in names.indices) game = game.accuse(target)
            }
            Phase.GUESS -> if (player != game.accused && action.has("hit")) game = game.guess(action.optBoolean("hit"))
            Phase.END -> closed = isHost && action.has("next")
        }
    }

    /** Ninguno o un trazo, que tiene que ser del color de quien dibuja. Si no, null. */
    private fun stroke(action: JSONObject, key: String): List<PenStroke>? = action.optJSONArray(key)?.takeIf(::validStrokes)
        ?.let(::strokesFromJson)?.takeIf { strokes -> strokes.size <= 1 && strokes.all { it.color == game.player } }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", game.phase.name).put("word", game.secretOf(player)).put("theme", game.theme)
        if (game.phase == Phase.DEAL) {
            return view.put("done", player in ready).put("waiting", JSONArray((names.indices - ready).map(names::get)))
        }
        view.put("strokes", strokesToJson(game.strokes)).put("names", JSONArray(names))
        when (game.phase) {
            Phase.DRAW -> view.put("turn", game.turn).put("player", game.player).put("name", names[game.player])
                .put("draws", player == game.player).put("draft", strokesToJson(listOfNotNull(game.draft)))
            Phase.VOTE -> Unit
            Phase.GUESS -> view.put("name", names[game.accused!!]).put("caught", player == game.accused)
            else -> view.put("fakesWin", game.fakesWin).put("accused", names[game.accused!!]).put("answer", game.word).put("fakes", JSONArray(game.fakeNames))
        }
        return view
    }
}

@Composable
fun ArtistaScreen(play: RoomPlay) {
    val view = play.view
    val phase = Phase.valueOf(view.getString("phase"))
    val done = view.optBoolean("done")
    val turn = view.optInt("turn")
    val draws = view.optBoolean("draws")
    // Quien dibuja usa su propio trazo, para no esperar a que vuelva del anfitrión.
    var draft by rememberSaveable(turn) { mutableStateOf<PenStroke?>(null) }
    fun send(key: String, value: Any = true) = play.send(JSONObject().put(key, value))
    fun change(stroke: PenStroke?) {
        draft = stroke
        send("draft", strokesToJson(listOfNotNull(stroke)))
    }
    PlayScreen(
        Game.ARTISTA,
        playing = play.onBoard || phase != Phase.END,
        play.onLeave,
        step = listOf(phase, done),
        turn = when {
            phase != Phase.DRAW -> null
            draws -> Turn("YOU", stringResource(R.string.artista_room_draw))
            else -> Turn("WAIT", stringResource(R.string.dibuja_draws, view.getString("name")))
        },
        actions = {
            when (phase) {
                Phase.DEAL -> if (done) ForceButton(play) else BigButton(stringResource(R.string.done), { send("done") })
                Phase.DRAW -> if (draws) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(stringResource(R.string.undo), { change(null) }, Modifier.weight(1f), enabled = draft != null)
                        BigButton(
                            stringResource(R.string.done),
                            { send("done", strokesToJson(listOfNotNull(draft))) },
                            Modifier.weight(1f),
                            enabled = draft != null,
                        )
                    }
                } else if (play.isHost) {
                    key(turn) { AfterWait { SecondaryButton(stringResource(R.string.room_skip, view.getString("name")), { send("skip", turn) }) } }
                }
                Phase.VOTE -> Unit
                Phase.GUESS -> if (!view.getBoolean("caught")) {
                    SecondaryButton(stringResource(R.string.impostor_guess_wrong), { send("hit", false) })
                    BigButton(stringResource(R.string.impostor_guess_right), { send("hit", true) })
                }
                Phase.END -> RoomEndActions(play)
            }
        },
    ) {
        val word = view.getString("word")
        val theme = view.getString("theme")
        if (phase == Phase.DEAL) {
            if (done) {
                Waiting(view.getJSONArray("waiting").strings())
            } else {
                Hint(stringResource(R.string.room_secret))
                ArtistaSecret(word, theme)
            }
            return@PlayScreen
        }
        val strokes = remember(view) { strokesFromJson(view.getJSONArray("strokes")) }
        val names = view.getJSONArray("names").strings()
        when (phase) {
            Phase.DRAW -> {
                val player = view.getInt("player")
                if (draws) {
                    DrawingPad(strokes + listOfNotNull(draft), pen = player, onStroke = if (draft == null) ::change else null)
                } else {
                    DrawingPad(strokes + strokesFromJson(view.getJSONArray("draft")))
                }
                ArtistaNames(names, now = player)
                Peek { ArtistaSecret(word, theme) }
            }
            Phase.VOTE -> {
                Headline(stringResource(R.string.vote_title))
                RoomVoteHint(play)
                Sketch(strokes)
                ArtistaNames(names, onPick = if (play.isHost) ({ send("target", it) }) else null)
            }
            Phase.GUESS -> {
                Headline(stringResource(R.string.artista_caught, view.getString("name")))
                Hint(stringResource(R.string.impostor_guess_hint))
                Sketch(strokes)
                ArtistaNames(names)
            }
            else -> {
                ArtistaResult(view.getBoolean("fakesWin"), view.getString("accused"), view.getString("answer"), view.getJSONArray("fakes").strings())
                Sketch(strokes)
                ArtistaNames(names, fakes = view.getJSONArray("fakes").strings())
            }
        }
    }
}
