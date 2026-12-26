package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.igonro.troulagames.Codigo.Phase
import org.json.JSONArray
import org.json.JSONObject

/** Fase en la que se reparten los equipos, antes de la partida. */
const val TEAMS = "TEAMS"
private val Teams = listOf(CodeColor.BLUE, CodeColor.RED)
val ClueNumbers = 1..8
private const val QUIET_TURNS = 4

/** En clave con un móvil por persona: el tablero está en todos y solo los guías ven la clave. */
class CodigoRoom(private val names: List<String>, private val drawWords: () -> List<String>) : RoomGame {
    private var game: Codigo? = null
    private val teams = names.indices.map { Teams[it % Teams.size] }.toMutableList()

    /** Quien ha pedido ser el guía de cada equipo. Si no, o si ha cambiado de equipo, es la primera persona. */
    private val chosenGuides = mutableMapOf<CodeColor, Int>()

    private fun members(team: CodeColor) = names.indices.filter { teams[it] == team }
    private fun guide(team: CodeColor) = members(team).let { all -> chosenGuides[team]?.takeIf { it in all && it !in bots } ?: peopleIn(all, bots).firstOrNull() }

    /** Un bot no puede decir la pista, así que no hace de guía si hay alguien más en su equipo. */
    override var bots = emptySet<Int>()

    override val wait: Wait?
        get() {
            val current = game ?: return Wait("teams", listOf(0), WRITE_SECONDS, Wait.Kind.GROUP, talk = true)
            val key = "${current.phase}$clues-${current.open.size}"
            return when (current.phase) {
                Phase.PASS, Phase.CLUE -> Wait("CLUE$clues", listOfNotNull(guide(current.team)), SKETCH_SECONDS, talk = true)
                Phase.GUESS -> Wait(key, peopleIn(members(current.team) - setOfNotNull(guide(current.team)), bots), SKETCH_SECONDS, Wait.Kind.GROUP, talk = true)
                Phase.END -> null
            }
        }

    /** Turnos seguidos en los que no ha jugado nadie. */
    private var quiet = 0

    /** Pasa el turno al otro equipo. Si ninguno juega, se van descubriendo palabras para que la partida termine. */
    override fun skip(alone: Boolean) {
        val current = game
        if (current == null) {
            if (!ready) teams.indices.forEach { teams[it] = Teams[it % Teams.size] }
            return act(0, act("start" to true))
        }
        if (++quiet > QUIET_TURNS) {
            val own = current.words.indices.filter { it !in current.open && current.key.colors[it] == current.team }.random()
            game = current.clue(1).select(own).reveal().let { if (it.phase == Phase.END) it else it.endTurn() }
            clues++
        } else {
            act(0, act("skip" to current.team.name))
        }
    }

    /** Lo que un compañero entendería de la pista: alguna de las palabras de su equipo. */
    override fun botHint(player: Int): JSONObject? {
        val current = game?.takeIf { it.phase == Phase.GUESS && teams[player] == it.team } ?: return null
        return current.words.indices.filter { it !in current.open && current.key.colors[it] == current.team }.randomOrNull()?.let { act("select" to it) }
    }

    private var closed = false

    /** Pistas dadas y turnos saltados, para que en el navegador el número vuelva a empezar en cada turno. */
    private var clues = 0
    override val coins get() = if (closed) teams.map { if (it == game?.winner) 1 else 0 } else null
    private val ready get() = Teams.all { members(it).size >= 2 }

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        val current = game
        if (current == null) {
            Teams.find { it.name == action.optString("team") }?.let { teams[player] = it }
            if (action.has("guide")) chosenGuides[teams[player]] = player
            if (isHost && action.has("start") && ready) game = Codigo((1000..9999).random(), drawWords(), keyElsewhere = true)
            return
        }
        if (listOf("clue", "select", "reveal").any(action::has)) quiet = 0
        val isGuide = player == guide(teams[player])
        val plays = teams[player] == current.team
        game = when (current.phase) {
            // El guía mira la clave en su móvil, así que no hace falta pasar el de la partida.
            Phase.PASS, Phase.CLUE -> {
                val number = action.optInt("clue")
                if (plays && isGuide && number in ClueNumbers) current.clue(number).also { clues++ } else skipped(current, isHost, action)
            }
            Phase.GUESS -> {
                val word = action.optInt("select", -1)
                when {
                    !plays || isGuide -> skipped(current, isHost, action)
                    word in current.words.indices && word !in current.open -> current.select(word)
                    // Si otra persona ha cambiado la palabra a la vez, no se descubre la que no era.
                    action.has("reveal") && action.optInt("reveal", -1) == current.selected -> current.reveal()
                    action.has("stop") -> current.endTurn()
                    else -> skipped(current, isHost, action)
                }
            }
            // Los equipos se conservan para la revancha.
            Phase.END -> {
                closed = isHost && action.has("next")
                if (isHost && action.has("again")) null else current
            }
        }
    }

    /** El anfitrión puede pasar el turno si el otro equipo no responde. */
    private fun skipped(game: Codigo, isHost: Boolean, action: JSONObject) =
        if (isHost && action.optString("skip") == game.team.name) game.endTurn().also { clues++ } else game

    override fun view(player: Int): JSONObject {
        val team = teams[player]
        val isGuide = player == guide(team)
        val view = JSONObject().put("yourTeam", team.name).put("isGuide", isGuide)
        val current = game ?: return view.put("phase", TEAMS).put("ready", ready).put(
            "teams",
            JSONArray(
                Teams.map { color ->
                    val guide = guide(color)
                    JSONObject().put("team", color.name).put("guide", guide?.let(names::get).orEmpty())
                        .put("names", JSONArray((members(color) - setOfNotNull(guide)).map(names::get)))
                },
            ),
        )
        val seesKey = isGuide || current.phase == Phase.END
        val colors = current.key.colors.mapIndexed { word, color -> if (seesKey || word in current.open) color.name else "" }
        return view.put("phase", current.phase.name).put("team", current.team.name).put("left", current.left(current.team))
            .put("guide", guide(current.team)?.let(names::get)).put("words", JSONArray(current.words)).put("colors", JSONArray(colors))
            .put("open", JSONArray(current.open.sorted())).put("selected", current.selected ?: -1).put("guessesLeft", current.guessesLeft)
            .put("winner", current.winner?.name.orEmpty())
            .put("opened", current.opened ?: -1).put("clues", clues)
    }
}

@Composable
fun CodigoScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val yourTeam = CodeColor.valueOf(view.getString("yourTeam"))
    val isGuide = view.getBoolean("isGuide")
    fun send(key: String, value: Any = true) = play.send(JSONObject().put(key, value))
    if (phase == TEAMS) {
        TeamsScreen(play, yourTeam, isGuide, ::send)
        return
    }
    val team = CodeColor.valueOf(view.getString("team"))
    val plays = team == yourTeam
    val guessesLeft = view.getInt("guessesLeft")
    val selected = view.getInt("selected")
    val open = view.getJSONArray("open").ints().toSet()
    val words = view.getJSONArray("words").strings()
    val colors = view.getJSONArray("colors").strings().map { name -> CodeColor.entries.find { it.name == name } }
    val opened = view.getInt("opened")
    // Cada turno empieza en 1 otra vez.
    var number by rememberSaveable(team) { mutableIntStateOf(1) }
    val clues = phase == Phase.PASS.name && plays && isGuide
    val guesses = phase == Phase.GUESS.name && plays && !isGuide
    PlayScreen(
        Game.CODIGO,
        playing = play.onBoard || phase != Phase.END.name,
        play.onLeave,
        step = listOf(phase, team),
        look = "felt",
        actions = {
            when {
                phase == Phase.END.name -> RoomEndActions(play) { send("again") }
                clues -> {
                    // Va aquí para que el guía vea a la vez el tablero entero.
                    Stepper(stringResource(R.string.codigo_number), number, ClueNumbers) { number = it }
                    BigButton(stringResource(R.string.codigo_give_clue), { send("clue", number) })
                }
                guesses -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(stringResource(R.string.codigo_end_turn), { send("stop") }, Modifier.weight(1f))
                    BigButton(stringResource(R.string.codigo_reveal), { send("reveal", selected) }, Modifier.weight(1f), enabled = selected >= 0)
                }
                play.isHost -> key(phase, team) { AfterWait { SecondaryButton(stringResource(R.string.codigo_skip, team.nameInText), { send("skip", team.name) }) } }
            }
        },
    ) {
        if (phase == Phase.END.name) {
            Headline(stringResource(R.string.codigo_winner, CodeColor.valueOf(view.getString("winner")).nameInText))
            if (opened >= 0) OpenedWord(words[opened], colors[opened]!!)
            CodeBoard(words, open) { colors[it] }
            CodeLegend()
            return@PlayScreen
        }
        if (opened >= 0) OpenedWord(words[opened], colors[opened]!!)
        CodeTurn(team, view.getInt("left"))
        when {
            clues -> Hint(stringResource(R.string.codigo_clue))
            guesses -> Hint(pluralStringResource(R.plurals.codigo_guesses, guessesLeft, guessesLeft))
            phase == Phase.GUESS.name -> Hint(stringResource(R.string.codigo_guessing, team.nameInText))
            else -> Hint(stringResource(R.string.codigo_thinking, view.getString("guide")))
        }
        CodeBoard(
            words,
            faded = if (isGuide) open else emptySet(),
            selected = selected.takeIf { it >= 0 },
            onSelect = if (guesses) ({ send("select", it) }) else null,
        ) { colors[it] }
        if (isGuide) CodeLegend()
        Hint(stringResource(if (isGuide) R.string.codigo_you_guide else R.string.codigo_you, yourTeam.nameInText))
    }
}

@Composable
private fun TeamsScreen(play: RoomPlay, yourTeam: CodeColor, isGuide: Boolean, send: (String, Any) -> Unit) {
    val view = play.view
    PlayScreen(
        Game.CODIGO,
        playing = true,
        play.onLeave,
        step = TEAMS,
        actions = {
            if (play.isHost) {
                BigButton(stringResource(R.string.start_match), { send("start", true) }, enabled = view.getBoolean("ready"))
            } else {
                Hint(stringResource(R.string.host_continues, play.hostName))
            }
        },
    ) {
        Headline(stringResource(R.string.codigo_teams))
        Hint(stringResource(R.string.codigo_teams_help))
        view.getJSONArray("teams").objects().forEach {
            val team = CodeColor.valueOf(it.getString("team"))
            val guide = it.getString("guide")
            Surface(Modifier.fillMaxWidth(), CardShape, team.color, team.contentColor) {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(4.dp)) {
                    Text(stringResource(team.label), style = MaterialTheme.typography.titleLarge)
                    if (guide.isNotEmpty()) Text(stringResource(R.string.codigo_is_guide, guide), style = MaterialTheme.typography.titleMedium)
                    Text(it.getJSONArray("names").strings().joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        SecondaryButton(stringResource(R.string.codigo_switch, yourTeam.rival.nameInText), { send("team", yourTeam.rival.name) })
        SecondaryButton(stringResource(R.string.codigo_be_guide), { send("guide", true) }, enabled = !isGuide)
    }
}
