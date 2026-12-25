package io.github.igonro.troulagames

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.json.JSONObject

/** Partida de uno de los juegos de [Tables] en la que todos se pasan este móvil. */
class OnePhoneTable(private val names: List<String>, val engine: TableGame) {
    /** Cambia con cada jugada, para volver a pintar la pantalla. */
    var version by mutableIntStateOf(0)
        private set

    /** Quien ha dicho que tiene el móvil. */
    var holder by mutableIntStateOf(-1)

    init {
        engine.onePhone = true
    }

    val next get() = engine.pending.firstOrNull()
    val asksToPass get() = engine.secret && next != null && next != holder
    fun name(player: Int) = names[player]

    fun act(action: JSONObject) {
        engine.act(next ?: 0, action)
        changed()
    }

    fun tick() {
        engine.tick()
        changed()
    }

    private fun changed() {
        if (next != holder) holder = -1
        version++
    }
}

/** Preparación y partida con un solo móvil. */
@Composable
fun OnePhoneGame(game: Game, party: Party, onExit: () -> Unit) {
    val spec = Tables.getValue(game)
    val players = game.minPlayers..game.maxPlayers
    val names = playerNames(party.settings, players)
    var options by remember { mutableStateOf(spec.defaults) }
    val table = party.table
    fun start() {
        party.table = OnePhoneTable(names, spec.create(names, options, party.decks, true))
    }

    fun leave() {
        party.table = null
        onExit()
    }
    if (table == null) {
        PlayScreen(
            game,
            playing = false,
            onExit,
            step = null,
            actions = { BigButton(stringResource(R.string.start_match), ::start, enabled = spec.canStart(options, names.size, true)) },
        ) {
            PlayersPanel(party.settings, players)
            TableSetup(game, options, names.size, onePhone = true) { options = it }
        }
    } else {
        OnePhonePlay(game, party, table, ::leave, onAgain = ::start)
    }
}

@Composable
fun OnePhonePlay(game: Game, party: Party, table: OnePhoneTable, onExit: () -> Unit, onAgain: () -> Unit = {}, onBoard: Boolean = false) {
    val player = table.next ?: 0
    if (table.asksToPass) {
        PlayScreen(
            game,
            playing = true,
            onExit,
            step = player,
            actions = { BigButton(stringResource(R.string.pass_phone_ready, table.name(player)), { table.holder = player }) },
        ) { PassPhone(table.name(player), player) }
        return
    }
    val view = remember(table.version, player) { JSONObject(table.engine.view(player).toString()) }
    RoomGameScreen(game, RoomPlay(party, view, player, isHost = true, table.name(0), table::act, onAgain, onExit, onBoard, onTick = (table::tick).takeIf { table.engine.tickMs > 0 }))
}

/** Libre o Competición y, en cada juego, lo que tenga que elegirse. */
@Composable
fun TableSetup(game: Game, options: TableOptions, players: Int, onePhone: Boolean, onChange: (TableOptions) -> Unit) {
    val spec = Tables.getValue(game)
    Panel {
        if (spec.rounds != null) RoundsChoice(options.rounds, spec.rounds, spec.defaults.rounds, spec.roundsLabel) { onChange(options.copy(rounds = it)) }
        if (spec.variants.isNotEmpty()) {
            Choice(stringResource(R.string.variant), spec.variants.indices.toList(), options.variant, { onChange(options.copy(variant = it)) }) { spec.variants[it] }
        }
        if (game == Game.BINGO) {
            Stepper(stringResource(R.string.bingo_seconds), options.seconds, BallSeconds) { onChange(options.copy(seconds = it)) }
            Toggle(stringResource(R.string.bingo_history), options.history) { onChange(options.copy(history = it)) }
        }
        // Sin una última ronda, no hay nada que doblar.
        spec.extra?.takeIf { game != Game.BINGO || options.rounds > 1 }?.let { label -> Toggle(label, options.extra) { onChange(options.copy(extra = it)) } }
        if (spec.help.isNotEmpty()) Text(spec.help, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    spec.games?.invoke(players, onePhone)?.let { games -> GamesChoice(games, options.excluded) { onChange(options.copy(excluded = it)) } }
}
