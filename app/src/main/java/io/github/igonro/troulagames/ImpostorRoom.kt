package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import io.github.igonro.troulagames.Impostor.Phase
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** El impostor con un móvil por persona. Cada uno ve lo suyo y vota en su pantalla, pero se habla en voz alta. */
class ImpostorRoom(private var game: Impostor) : RoomGame {
    private val names = game.names
    private val ready = mutableSetOf<Int>()

    /** El tiempo lo lleva el anfitrión para que sea el mismo en todas las pantallas. */
    private var left = game.seconds

    /** Lugar que ha dicho el espía. */
    private var said = ""
    private var closed = false
    private var ballot: Ballot? = null

    /** La última votación, y si ha quedado en empate. */
    private var votes = JSONArray()
    private var tie = false

    override val coins get() = if (closed) game.points else null
    override val points get() = coins

    /** Un bot no habla, así que no puede fingir: si le ha tocado al repartir, se lo queda una persona. */
    override var bots = emptySet<Int>()
        set(value) {
            field = value
            ballot?.let {
                it.voters = peopleIn(game.alive, value)
                if (game.phase == Phase.VOTE && it.pending.isEmpty()) countVotes()
            }
            if (game.phase != Phase.DEAL || ready.any { it !in value }) return
            val roles = game.roles.toMutableList()
            for (bot in value) if (roles[bot] != ImpostorRole.INNOCENT) {
                val person = names.indices.filter { it !in value && roles[it] == ImpostorRole.INNOCENT }.randomOrNull() ?: break
                roles[person] = roles[bot]
                roles[bot] = ImpostorRole.INNOCENT
            }
            game = game.copy(roles = roles, starter = peopleIn(names.indices.map { (game.starter + it) % names.size }, value).first())
        }

    override val wait: Wait?
        get() {
            val key = "${game.phase}${game.out.size}"
            return when (game.phase) {
                Phase.DEAL -> Wait(key, names.indices - ready, TURN_SECONDS)
                // El espía juega contra un reloj, que ya se ve.
                Phase.TALK -> if (game.mode == ImpostorMode.SPY) null else Wait(key, peopleIn(game.alive, bots), TALK_SECONDS, Wait.Kind.GROUP, talk = true)
                Phase.VOTE -> Wait(key + ballot!!.key, ballot!!.pending, TALK_SECONDS / 2, talk = true)
                Phase.OUT -> nextWait(key)
                Phase.GUESS -> Wait(key, peopleIn(names.indices - game.out.last(), bots), WRITE_SECONDS, Wait.Kind.GROUP, talk = true)
                Phase.END -> null
            }
        }

    override fun skip(alone: Boolean) {
        when (game.phase) {
            Phase.DEAL -> act(0, act("force" to true))
            Phase.TALK -> act(0, act("vote" to true))
            // Si no ha votado nadie, sale alguien al azar: así la partida termina.
            Phase.VOTE -> if (ballot!!.result().length() > 0) countVotes(last = true) else game = if (game.mode != ImpostorMode.SPY) game.eliminate(game.alive.random()) else if (game.timeUp) game.guess(true) else game.resume()
            Phase.GUESS -> game = game.guess(false)
            Phase.OUT, Phase.END -> act(0, act("next" to true))
        }
    }

    override val tickMs = if (game.mode == ImpostorMode.SPY) 1000L else 0L

    override fun tick() {
        if (game.phase == Phase.TALK && left > 0 && --left == 0) startVote(game.endTalk())
    }

    private fun startVote(next: Impostor) {
        game = next
        ballot = Ballot(peopleIn(game.alive, bots), game.alive.toList())
        votes = JSONArray()
        tie = false
    }

    /** Con [last], ya no se repite aunque haya empate. */
    private fun countVotes(last: Boolean = false) {
        val done = ballot ?: return
        val chosen = done.chosen
        votes = done.result()
        ballot = if (last) null else done.again()
        if (ballot != null) return
        tie = chosen == null
        game = if (chosen == null) game.nobodyOut() else game.eliminate(chosen)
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
                    startVote(game.copy(phase = Phase.VOTE))
                }
            }
            Phase.VOTE -> if (isHost && action.has("talk") && !game.timeUp) game = game.resume() else ballot?.let {
                it.vote(player, action)
                if (it.pending.isEmpty()) countVotes()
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
            // Todos alrededor de la mesa, para señalar a quién se echa.
            .put("me", player).put("first", game.nextToTalk).put("outs", JSONArray(game.out))
            .put("people", JSONArray(names.indices.map { JSONObject().put("name", names[it]).put("out", it !in game.alive) }))
        when (phase) {
            Phase.DEAL -> view.put("done", player in ready).put("waiting", JSONArray((names.indices - ready).map(names::get)))
            Phase.TALK -> view.put("starts", names[game.nextToTalk]).put("left", left).put("places", JSONArray(game.places)).put("tie", tie).put("votes", votes)
            Phase.VOTE -> ballot!!.put(view, player).put("timeUp", game.timeUp)
            Phase.OUT -> view.put("votes", votes).put("name", names[game.out.last()]).put("role", game.roles[game.out.last()].name)
            Phase.GUESS -> view.put("name", names[game.out.last()]).put("caught", player == game.out.last())
            Phase.END -> view.put("tie", tie).put("votes", if (tie) votes else JSONArray()).put("groupWins", game.groupWins).put("outnumbered", game.outnumbered).put("answer", game.word).put("decoy", game.decoy)
                .put("impostors", JSONArray(game.impostors)).put("said", said)
                .put("impostorIds", JSONArray(names.indices.filter { game.roles[it] != ImpostorRole.INNOCENT }))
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
                Phase.DEAL -> if (!done) BigButton(stringResource(R.string.done), { send("done") })
                Phase.TALK -> when {
                    guessing -> {
                        TextButton({ guessing = false }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.keep_talking)) }
                        BigButton(stringResource(R.string.impostor_spy_say), { send("place", place) }, enabled = place >= 0)
                    }
                    play.isHost -> BigButton(stringResource(R.string.vote), { send("vote") })
                    else -> Hint(stringResource(R.string.room_host_starts_vote, play.hostName))
                }
                Phase.VOTE -> if (play.isHost && !view.getBoolean("timeUp")) SecondaryButton(stringResource(R.string.keep_talking), { send("talk") })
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
                if (view.getBoolean("tie")) Hint(stringResource(R.string.ballot_nobody))
                Headline(stringResource(R.string.starts, view.getString("starts")))
                Hint(stringResource(if (spy) R.string.impostor_spy_talk else R.string.impostor_talk))
                val alive = view.getBoolean("alive")
                Table(view) {
                    if (alive) {
                        TableCard(word.ifEmpty { stringResource(if (spy) R.string.impostor_you_spy else R.string.impostor_you) }, Game.IMPOSTOR.color, if (word.isEmpty()) view.getString("theme") else "")
                    } else {
                        Text("👀", fontSize = 44.sp, modifier = Modifier.clearAndSetSemantics {})
                    }
                }
                if (!alive) Hint(stringResource(R.string.aldea_you_are_out))
                if (alive && spy && word.isEmpty()) SecondaryButton(stringResource(R.string.impostor_spy_say), { guessing = true })
                if (spy) ImpostorPlaces(places)
            }
            Phase.VOTE -> {
                val timeUp = view.getBoolean("timeUp")
                LaunchedEffect(timeUp) { if (timeUp) play.party.effects.timeUp() }
                Headline(stringResource(R.string.vote_title))
                BallotHint(view)
                if (spy) Hint(stringResource(R.string.impostor_spy_one_vote))
                Table(view, onChoose = { send("target", it) }) { Text("👀", fontSize = 44.sp, modifier = Modifier.clearAndSetSemantics {}) }
            }
            Phase.OUT -> {
                // Un momento de suspense antes de saber qué era.
                val role = ImpostorRole.valueOf(view.getString("role"))
                val reduced = LocalReducedMotion.current
                var shown by remember(view.getString("name")) { mutableStateOf(reduced) }
                LaunchedEffect(shown) {
                    if (shown) play.party.effects.named(if (role == ImpostorRole.INNOCENT) "foul" else "hit") else { delay(1600); shown = true }
                }
                Headline(view.getString("name"))
                Table(view, revealed = if (shown) role else null) {
                    Text(if (shown) RoleFaces.getValue(role) else "🥁", fontSize = 52.sp, modifier = Modifier.clearAndSetSemantics {})
                }
                if (shown) ImpostorOutWhy(role)
            }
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
                if (view.getBoolean("tie")) Hint(stringResource(R.string.ballot_nobody))
                Table(view, impostors = view.getJSONArray("impostorIds").ints()) { Text(if (view.getBoolean("groupWins")) "🎉" else "🕵️", fontSize = 48.sp, modifier = Modifier.clearAndSetSemantics {}) }
                val said = view.getString("said")
                if (said.isNotEmpty()) Hint(stringResource(R.string.impostor_spy_said, said))
            }
        }
    }
}

private val RoleFaces = mapOf(ImpostorRole.INNOCENT to "😇", ImpostorRole.UNDERCOVER to "🎭", ImpostorRole.BLANK to "🕵️")

/**
 * Todos sentados alrededor de la mesa. Quien empieza a hablar lleva el micro, quien ha salido se aparta y, al final, los
 * impostores se descubren.
 */
@Composable
private fun Table(
    view: JSONObject,
    onChoose: ((Int) -> Unit)? = null,
    revealed: ImpostorRole? = null,
    impostors: List<Int> = emptyList(),
    center: @Composable ColumnScope.() -> Unit,
) {
    val me = view.getInt("me")
    val first = view.getInt("first")
    val outs = view.getJSONArray("outs").ints()
    val talk = view.getString("phase") == Phase.TALK.name
    val targets = view.optJSONArray("targets")?.ints()
    val voters = view.optJSONArray("voters")?.ints().orEmpty()
    val votedBy = stringResource(R.string.aldea_voted_by)
    val everyone = view.getJSONArray("people").objects().map { it.getString("name") }
    val people = view.getJSONArray("people").objects().mapIndexed { index, person ->
        val name = person.getString("name")
        val out = person.getBoolean("out")
        val by = view.votesFor(index)
        val tag = when {
            index in impostors -> "🕵️"
            revealed != null && index == outs.lastOrNull() -> RoleFaces.getValue(revealed)
            talk && index == first -> "🎤"
            else -> ""
        }
        Seat(
            name,
            sideColor(index % SideCount),
            listOfNotNull(name, stringResource(R.string.starts, name).takeIf { tag == "🎤" }, stringResource(R.string.impostor_tag).takeIf { tag == "🕵️" }, by.takeIf { it.isNotEmpty() }?.let { votedBy.format(it.joinToString(", ", transform = everyone::get)) }).joinToString(". "),
            out = out && index != outs.lastOrNull(),
            me = index == me,
            chosen = if (targets != null) index == view.getInt("chosen") else index == outs.lastOrNull() && view.getString("phase") == Phase.OUT.name,
            tag = tag,
            marks = by.map { sideColor(it % SideCount) },
            check = index in voters,
            onClick = if (onChoose != null && targets != null && index in targets) ({ onChoose(index) }) else null,
        )
    }
    Ring(people, SeatShape.CHAIR) { Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally, content = center) }
}
