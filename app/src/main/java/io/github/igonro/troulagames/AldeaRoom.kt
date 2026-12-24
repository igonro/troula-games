package io.github.igonro.troulagames

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import io.github.igonro.troulagames.Aldea.Phase
import org.json.JSONArray
import org.json.JSONObject

/** Voto para no echar a nadie. */
private const val NOBODY = -1

/** Papeles de una partida clásica en la sala. */
fun roomRoles(players: Int) = classicRoles(players, recommendedWolves(players), doctor = true, hunter = players >= 8)

/**
 * La aldea clásica con un móvil por persona. De noche todo el mundo toca su pantalla a la vez, también quienes
 * duermen, así que no hay que cerrar los ojos. Las reglas son las de [Aldea].
 */
class AldeaRoom(private val names: List<String>, roles: List<AldeaRole>) : RoomGame {
    private var game = Aldea(names, roles)
    private val ready = mutableSetOf<Int>()

    /** A quién ha elegido cada persona en la noche o en la votación actual. */
    private val choices = mutableMapOf<Int, Int>()

    /** A quién ha disparado el cazador, hasta el siguiente amanecer. */
    private var shot: Int? = null
    private var closed = false

    /** El pueblo o los lobos, que ganan todos a la vez, vivos o no. */
    override val coins get() = if (closed) names.indices.map { if ((role(it) != AldeaRole.WOLF) == game.villageWins) 1 else 0 } else null

    private fun role(player: Int) = game.roles[player]
    private val wolves get() = game.alive.filter { role(it) == AldeaRole.WOLF }

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        val next = isHost && action.has("next")
        val force = isHost && action.has("force")
        when (game.phase) {
            Phase.DEAL -> {
                if (action.has("done")) ready += player
                if (ready.size == names.size || force) advance(game.copy(phase = Phase.NIGHT))
            }
            Phase.NIGHT -> {
                choose(player, action)
                if (action.has("done")) ready += player
                if (game.alive.all(::slept) || force) endNight()
            }
            Phase.DAWN -> if (next) advance(game.afterDawn())
            Phase.HUNTER -> {
                val target = action.optInt("target", NOBODY)
                if (player == hunter() && target in game.alive) {
                    shot = target
                    advance(game.hunt(target))
                } else if (force) {
                    advance(game.skipHunt())
                }
            }
            Phase.DAY -> {
                choose(player, action)
                if (choices.keys.containsAll(game.alive) || force) endVote()
            }
            Phase.OUT -> if (next) advance(game.afterVote())
            Phase.VOTE -> Unit
            Phase.END -> closed = next
        }
    }

    private fun advance(next: Aldea) {
        game = next
        choices.clear()
        ready.clear()
    }

    private fun hunter() = game.fallen.find { role(it) == AldeaRole.HUNTER }

    private fun targets(player: Int): List<Int> = when {
        player !in game.alive -> emptyList()
        game.phase == Phase.DAY -> game.alive.sorted()
        role(player) == AldeaRole.WOLF -> (game.alive - wolves.toSet()).sorted()
        role(player) == AldeaRole.DOCTOR -> (game.alive - setOfNotNull(game.protected)).sorted()
        // Quien duerme también elige a alguien, para que nadie note quién tiene un papel.
        else -> (game.alive - player).sorted()
    }

    private fun choose(player: Int, action: JSONObject) {
        val target = action.optInt("target", names.size)
        val nobody = target == NOBODY && game.phase == Phase.DAY && player in game.alive
        // La vidente ve el resultado en cuanto elige, así que no puede cambiar de idea.
        val final = game.phase == Phase.NIGHT && role(player) == AldeaRole.SEER && player in choices
        if (!final && (nobody || target in targets(player))) choices[player] = target
    }

    /** Si ya ha terminado su noche. Los lobos tienen que ponerse de acuerdo y la vidente, leer el resultado. */
    private fun slept(player: Int) = player in choices && when (role(player)) {
        AldeaRole.WOLF -> wolves.map { choices[it] }.distinct().size == 1
        AldeaRole.SEER -> player in ready
        else -> true
    }

    private fun endNight() {
        val victim = mostChosen(wolves.mapNotNull { choices[it] }).randomOrNull()
        val doctor = game.alive.find { role(it) == AldeaRole.DOCTOR }
        shot = null
        advance(game.copy(victim = victim, protected = doctor?.let { choices[it] }, step = game.steps.lastIndex).nextStep())
    }

    /** Sale quien tenga más votos. Con empate, o si la mayoría no quiere echar a nadie, no sale nadie. */
    private fun endVote() {
        val out = mostChosen(choices.values).singleOrNull()?.takeIf { it != NOBODY }
        val votes = choices.toMap()
        advance(if (out == null) game.copy(phase = Phase.OUT, fallen = emptyList()) else game.vote(out))
        // Se conservan para enseñar quién ha votado a quién.
        choices += votes
    }

    private fun mostChosen(chosen: Collection<Int>): List<Int> {
        val votes = chosen.groupingBy { it }.eachCount()
        return votes.filterValues { it == votes.values.max() }.keys.toList()
    }

    override fun view(player: Int): JSONObject {
        val phase = game.phase
        val view = JSONObject().put("phase", phase.name).put("night", game.night)
            .put("role", role(player).name).put("alive", player in game.alive)
            .put("shot", JSONArray(listOfNotNull(shot).map(::reveal)))
        when (phase) {
            Phase.DEAL -> view.put("done", player in ready).put("waiting", namesOf(names.indices - ready)).put("wolves", mates(player))
            Phase.NIGHT -> {
                view.put("targets", targetsToJson(player)).put("wolves", mates(player)).put("done", player in choices && slept(player))
                val seen = choices[player]
                if (role(player) == AldeaRole.SEER && seen != null) {
                    view.put("seen", JSONObject().put("name", names[seen]).put("wolf", role(seen) == AldeaRole.WOLF))
                }
            }
            Phase.DAWN -> view.put("fallen", JSONArray(game.fallen.map(::reveal)))
            Phase.HUNTER -> {
                val shoots = player == hunter()
                view.put("shoots", shoots)
                if (shoots) view.put("targets", JSONArray(game.alive.sorted().map(::target)))
            }
            Phase.DAY -> view.put("targets", targetsToJson(player)).put("nobody", choices[player] == NOBODY).put("voted", player in choices)
                .put("waiting", namesOf(game.alive - choices.keys))
            Phase.OUT -> view.put("fallen", JSONArray(game.fallen.map(::reveal))).put(
                "votes",
                JSONArray(
                    choices.toSortedMap().map { (voter, voted) ->
                        JSONObject().put("name", names[voter]).put("voted", names.getOrNull(voted).orEmpty())
                    },
                ),
            )
            else -> view.put("villageWins", game.villageWins).put("roles", JSONArray(names.indices.map(::reveal)))
        }
        return view
    }

    private fun namesOf(players: Iterable<Int>) = JSONArray(players.sorted().map(names::get))
    private fun reveal(player: Int) = JSONObject().put("name", names[player]).put("role", role(player).name)
    private fun mates(player: Int) = if (role(player) == AldeaRole.WOLF) namesOf(wolves - player) else JSONArray()
    private fun target(player: Int) = JSONObject().put("id", player).put("name", names[player])

    private fun targetsToJson(player: Int) = JSONArray(
        targets(player).map { id ->
            val target = target(id).put("chosen", choices[player] == id)
            // Cada lobo ve a quién eligen los demás para ponerse de acuerdo.
            val by = if (game.phase == Phase.NIGHT && role(player) == AldeaRole.WOLF) wolves.filter { it != player && choices[it] == id } else emptyList()
            target.put("by", namesOf(by))
        },
    )
}

@Composable
fun AldeaScreen(play: RoomPlay) {
    val view = play.view
    val phase = Phase.valueOf(view.getString("phase"))
    val night = view.getInt("night")
    val role = AldeaRole.valueOf(view.getString("role"))
    val done = view.optBoolean("done")
    val alive = view.getBoolean("alive")
    fun send(key: String, value: Any = true) = play.send(JSONObject().put(key, value))
    PlayScreen(
        Game.ALDEA,
        playing = play.onBoard || phase != Phase.END,
        play.onLeave,
        step = listOf(phase, night, done),
        actions = {
            when (phase) {
                Phase.DEAL -> if (done) ForceButton(play) else BigButton(stringResource(R.string.done), { send("done") })
                Phase.NIGHT -> {
                    if (view.has("seen") && !done) BigButton(stringResource(R.string.done), { send("done") })
                    // Si falta otro lobo, el que ya ha elegido no puede terminar su noche solo.
                    val chosen = role == AldeaRole.WOLF && view.getJSONArray("targets").objects().any { it.getBoolean("chosen") }
                    if (done || !alive || chosen) ForceButton(play)
                }
                Phase.HUNTER -> if (!view.getBoolean("shoots")) ForceButton(play)
                Phase.DAY -> {
                    if (alive) VoteButton(stringResource(R.string.aldea_nobody), view.getBoolean("nobody")) { send("target", NOBODY) }
                    // No aparece hasta votar, para que no se corte el debate sin querer.
                    if (!alive || view.getBoolean("voted")) ForceButton(play)
                }
                Phase.DAWN, Phase.OUT -> HostNext(play)
                Phase.VOTE -> Unit
                Phase.END -> RoomEndActions(play)
            }
        },
    ) {
        when (phase) {
            Phase.DEAL -> if (done) {
                Waiting(view.getJSONArray("waiting").strings())
            } else {
                Hint(stringResource(R.string.room_secret))
                RoleCard(role, "room")
                Hint(stringArrayResource(R.array.aldea_role_help)[role.ordinal])
                Mates(view)
            }
            Phase.NIGHT -> {
                Headline(stringResource(R.string.aldea_night, night))
                Shot(view)
                when {
                    !alive -> Hint(stringResource(R.string.aldea_you_are_out))
                    done -> Hint(stringResource(R.string.aldea_sleeping))
                    view.has("seen") -> {
                        val seen = view.getJSONObject("seen")
                        val result = if (seen.getBoolean("wolf")) roleName(AldeaRole.WOLF) else stringResource(R.string.aldea_not_wolf)
                        WordCard(stringResource(R.string.aldea_role_of, seen.getString("name"), result), Game.ALDEA.color)
                    }
                    else -> {
                        val alone = role == AldeaRole.WOLF && view.getJSONArray("wolves").length() == 0
                        Hint(if (alone) stringResource(R.string.aldea_wolf_alone) else stringArrayResource(R.array.aldea_room_night)[role.ordinal])
                        Mates(view)
                        Targets(view) { send("target", it) }
                    }
                }
            }
            Phase.DAWN -> {
                Headline(stringResource(R.string.aldea_dawn))
                val fallen = view.getJSONArray("fallen").objects()
                if (fallen.isEmpty()) Hint(stringResource(R.string.aldea_nobody_died))
                fallen.forEach {
                    Hint(stringResource(R.string.aldea_died, it.getString("name")))
                    Hint(stringResource(R.string.aldea_was, roleName(it)))
                }
            }
            Phase.HUNTER -> {
                Headline(stringResource(R.string.aldea_hunter_title))
                Hint(stringResource(if (view.getBoolean("shoots")) R.string.aldea_room_shoot else R.string.aldea_hunter_help))
                if (view.getBoolean("shoots")) Targets(view) { send("target", it) }
            }
            Phase.DAY -> {
                Headline(stringResource(R.string.aldea_day))
                Shot(view)
                Hint(stringResource(R.string.aldea_debate))
                if (alive) {
                    Text(stringResource(R.string.aldea_vote), style = MaterialTheme.typography.titleLarge)
                    Targets(view) { send("target", it) }
                    OwnRole(night, role)
                } else {
                    Hint(stringResource(R.string.aldea_you_are_out))
                }
                Hint(stringResource(R.string.aldea_votes_missing, view.getJSONArray("waiting").strings().joinToString(", ")))
            }
            Phase.OUT -> {
                val fallen = view.getJSONArray("fallen").objects()
                if (fallen.isEmpty()) Headline(stringResource(R.string.aldea_nobody_out))
                fallen.forEach {
                    Headline(it.getString("name"))
                    Hint(stringResource(R.string.aldea_voted_out, roleName(it)))
                }
                Panel {
                    view.getJSONArray("votes").objects().forEach {
                        val voted = it.getString("voted").ifEmpty { stringResource(R.string.aldea_nobody) }
                        Text(stringResource(R.string.aldea_vote_of, it.getString("name"), voted))
                    }
                }
            }
            Phase.VOTE -> Unit
            Phase.END -> {
                Cheer()
                Headline(stringResource(if (view.getBoolean("villageWins")) R.string.aldea_village_wins else R.string.aldea_wolves_win))
                Hint(stringResource(if (view.getBoolean("villageWins")) R.string.aldea_village_why else R.string.aldea_wolves_why))
                Panel {
                    view.getJSONArray("roles").objects().forEach {
                        Text(stringResource(R.string.aldea_role_of, it.getString("name"), roleName(it)))
                    }
                }
            }
        }
    }
}

@Composable
private fun roleName(person: JSONObject) = roleName(AldeaRole.valueOf(person.getString("role")))

@Composable
private fun Mates(view: JSONObject) {
    val wolves = view.getJSONArray("wolves").strings()
    if (wolves.isNotEmpty()) Hint(stringResource(R.string.aldea_mates, wolves.joinToString(", ")))
}

/** A quién se ha llevado el cazador, que se anuncia en la fase siguiente. */
@Composable
private fun Shot(view: JSONObject) = view.getJSONArray("shot").objects().forEach {
    Hint(stringResource(R.string.aldea_shot, it.getString("name"), roleName(it)))
}

@Composable
private fun Targets(view: JSONObject, onChoose: (Int) -> Unit) = view.getJSONArray("targets").objects().forEach { target ->
    val by = target.optJSONArray("by")?.strings().orEmpty()
    val name = target.getString("name")
    VoteButton(if (by.isEmpty()) name else "$name\n← ${by.joinToString(", ")}", target.optBoolean("chosen")) { onChoose(target.getInt("id")) }
}

@Composable
fun VoteButton(text: String, chosen: Boolean, onClick: () -> Unit) =
    if (chosen) BigButton(text, onClick) else SecondaryButton(text, onClick)

/** Recuerda el papel propio solo cuando se pide, porque de día las pantallas están a la vista. */
@Composable
private fun OwnRole(night: Int, role: AldeaRole) {
    var shown by remember(night) { mutableStateOf(false) }
    TextButton({ shown = !shown }) { Text(if (shown) roleName(role) else stringResource(R.string.aldea_see_role)) }
}
