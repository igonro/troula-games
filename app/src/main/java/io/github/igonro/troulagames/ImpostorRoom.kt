package io.github.igonro.troulagames

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.igonro.troulagames.Impostor.Phase
import org.json.JSONArray
import org.json.JSONObject

/**
 * El impostor con un móvil por persona. Cada uno ve lo suyo en su pantalla, pero se habla y se vota en persona: el
 * anfitrión marca a quien haya señalado la mayoría.
 */
class ImpostorRoom(private var game: Impostor) : RoomGame {
    private val names = game.names
    private val ready = mutableSetOf<Int>()

    /** El tiempo lo lleva el anfitrión para que sea el mismo en todas las pantallas. */
    private var left = game.seconds

    /** Lugar que ha dicho el espía. */
    private var said = ""
    private var closed = false

    override val coins get() = if (closed) names.indices.map { hiddenCoins(game.roles[it] != ImpostorRole.INNOCENT, game.groupWins) } else null

    override val tickMs = if (game.mode == ImpostorMode.SPY) 1000L else 0L

    override fun tick() {
        if (game.phase == Phase.TALK && left > 0 && --left == 0) game = game.endTalk()
    }

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (game.phase) {
            Phase.DEAL -> {
                if (action.has("done")) ready += player
                if (ready.size == names.size || (isHost && action.has("force"))) game = game.copy(phase = Phase.TALK)
            }
            Phase.TALK -> {
                val place = game.places.getOrNull(action.optInt("place", -1))
                if (place != null && isSpy(player)) {
                    said = place
                    game = game.guess(place == game.word)
                } else if (isHost && action.has("vote")) {
                    game = game.copy(phase = Phase.VOTE)
                }
            }
            Phase.VOTE -> if (isHost) {
                val target = action.optInt("target", -1)
                when {
                    target in game.alive -> game = game.eliminate(target)
                    action.has("noAgreement") && game.timeUp -> game = game.guess(true)
                    action.has("talk") -> game = game.resume()
                }
            }
            Phase.OUT -> if (isHost && action.has("next")) game = game.afterElimination()
            // Juzga cualquiera menos quien se la juega. Si solo pudieran quienes saben la palabra, se notaría quién no.
            Phase.GUESS -> if (player != game.out.last() && action.has("hit")) game = game.guess(action.optBoolean("hit"))
            Phase.END -> closed = isHost && action.has("next")
        }
    }

    private fun isSpy(player: Int) = game.mode == ImpostorMode.SPY && game.roles[player] == ImpostorRole.BLANK

    override fun view(player: Int): JSONObject {
        val phase = game.phase
        val view = JSONObject().put("phase", phase.name).put("mode", game.mode.name).put("alive", player in game.alive)
            // Sin palabra, quien mira es el impostor. Si es un encubierto, no se le dice.
            .put("word", game.secretOf(player)).put("theme", if (game.secretOf(player).isEmpty()) game.hint else "")
        when (phase) {
            Phase.DEAL -> view.put("done", player in ready).put("waiting", JSONArray((names.indices - ready).map(names::get)))
            Phase.TALK -> view.put("starts", names[game.nextToTalk]).put("left", left).put("places", JSONArray(game.places))
            Phase.VOTE -> view.put("timeUp", game.timeUp)
                .put("targets", JSONArray(game.alive.map { JSONObject().put("id", it).put("name", names[it]) }))
            Phase.OUT -> view.put("name", names[game.out.last()]).put("role", game.roles[game.out.last()].name)
            Phase.GUESS -> view.put("name", names[game.out.last()]).put("caught", player == game.out.last())
            Phase.END -> view.put("groupWins", game.groupWins).put("outnumbered", game.outnumbered).put("answer", game.word).put("decoy", game.decoy)
                .put("impostors", JSONArray(game.impostors)).put("said", said)
        }
        return view
    }
}

@Composable
fun ImpostorScreen(play: RoomPlay) {
    val view = play.view
    val phase = Phase.valueOf(view.getString("phase"))
    val mode = ImpostorMode.valueOf(view.getString("mode"))
    val word = view.getString("word")
    val spy = mode == ImpostorMode.SPY
    val done = view.optBoolean("done")
    // El espía elige el lugar en su pantalla sin que los demás se enteren hasta que lo dice.
    var guessing by rememberSaveable(phase) { mutableStateOf(false) }
    var place by rememberSaveable(phase) { mutableStateOf(-1) }
    fun send(key: String, value: Any = true) = play.send(JSONObject().put(key, value))
    PlayScreen(
        Game.IMPOSTOR,
        playing = play.onBoard || phase != Phase.END,
        play.onLeave,
        step = listOf(phase, done, guessing),
        actions = {
            when (phase) {
                Phase.DEAL -> if (done) ForceButton(play) else BigButton(stringResource(R.string.done), { send("done") })
                Phase.TALK -> when {
                    guessing -> {
                        TextButton({ guessing = false }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.keep_talking)) }
                        BigButton(stringResource(R.string.impostor_spy_say), { send("place", place) }, enabled = place >= 0)
                    }
                    play.isHost -> BigButton(stringResource(R.string.vote), { send("vote") })
                    else -> Hint(stringResource(R.string.room_host_starts_vote, play.hostName))
                }
                Phase.VOTE -> if (play.isHost) {
                    if (view.getBoolean("timeUp")) {
                        SecondaryButton(stringResource(R.string.impostor_spy_no_agreement), { send("noAgreement") })
                    } else {
                        SecondaryButton(stringResource(R.string.keep_talking), { send("talk") })
                    }
                }
                Phase.OUT -> HostNext(play)
                Phase.GUESS -> if (!view.getBoolean("caught")) {
                    SecondaryButton(stringResource(R.string.impostor_guess_wrong), { send("hit", false) })
                    BigButton(stringResource(R.string.impostor_guess_right), { send("hit", true) })
                }
                Phase.END -> RoomEndActions(play)
            }
        },
    ) {
        when (phase) {
            Phase.DEAL -> if (done) {
                Waiting(view.getJSONArray("waiting").strings())
            } else {
                Hint(stringResource(R.string.room_secret))
                ImpostorSecret(mode, word, view.getString("theme"))
            }
            Phase.TALK -> {
                if (spy) Clock(view.getInt("left"), play.party.effects, inMinutes = true)
                val places = view.getJSONArray("places").strings()
                if (guessing) {
                    Headline(stringResource(R.string.impostor_spy_guess_title))
                    Hint(stringResource(R.string.impostor_spy_choose))
                    places.forEachIndexed { index, name -> VoteButton(name, index == place) { place = index } }
                    return@PlayScreen
                }
                Headline(stringResource(R.string.starts, view.getString("starts")))
                Hint(stringResource(if (spy) R.string.impostor_spy_talk else R.string.impostor_talk))
                if (view.getBoolean("alive")) {
                    Peek {
                        ImpostorSecret(mode, word, view.getString("theme"))
                        if (spy && word.isEmpty()) SecondaryButton(stringResource(R.string.impostor_spy_say), { guessing = true })
                    }
                } else {
                    Hint(stringResource(R.string.aldea_you_are_out))
                }
                if (spy) ImpostorPlaces(places)
            }
            Phase.VOTE -> {
                val timeUp = view.getBoolean("timeUp")
                LaunchedEffect(timeUp) { if (timeUp) play.party.effects.timeUp() }
                Headline(stringResource(R.string.vote_title))
                RoomVoteHint(play)
                if (spy) Hint(stringResource(R.string.impostor_spy_one_vote))
                if (play.isHost) {
                    view.getJSONArray("targets").objects().forEach { SecondaryButton(it.getString("name"), { send("target", it.getInt("id")) }) }
                }
            }
            Phase.OUT -> ImpostorOut(view.getString("name"), ImpostorRole.valueOf(view.getString("role")))
            Phase.GUESS -> {
                Headline(stringResource(R.string.impostor_guess_title))
                Headline(view.getString("name"))
                Hint(stringResource(R.string.impostor_guess_hint))
            }
            Phase.END -> {
                ImpostorResult(
                    mode,
                    view.getBoolean("groupWins"),
                    view.getBoolean("outnumbered"),
                    view.getString("answer"),
                    view.getString("decoy"),
                    view.getJSONArray("impostors").strings(),
                )
                val said = view.getString("said")
                if (said.isNotEmpty()) Hint(stringResource(R.string.impostor_spy_said, said))
            }
        }
    }
}
