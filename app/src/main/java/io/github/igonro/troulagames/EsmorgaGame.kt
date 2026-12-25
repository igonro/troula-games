package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import org.json.JSONObject

private val EsmorgaPlayers = Game.ESMORGA.minPlayers..Game.ESMORGA.maxPlayers
private const val MIN_TEAM_PLAYERS = 4

/** Lo que dura un turno de media, contando con que la mitad acaba en un minijuego. */
private const val TURN_MINUTES = 1.2
private const val ROLL_FRAMES = 8
private const val ROLL_FRAME_MS = 80L
private const val STEP_MS = 260L

/** Juegos que acaban en el tablero con estos ajustes. */
fun esmorgaGames(minis: Map<Game, Mini>, options: EsmorgaOptions, players: Int) =
    availableMinis(minis, options, players).filter { it !in options.excluded }

/** Los que se pueden jugar siendo [players], aunque se hayan quitado. */
private fun availableMinis(minis: Map<Game, Mini>, options: EsmorgaOptions, players: Int) =
    minis.filterValues { players >= it.minPlayers && if (esmorgaTeams(options, players) > 0) it.byTeams else it.byPerson }.keys.toList()

/** Equipos que se pueden hacer con [players] personas, o 0 si no se juega por equipos. */
fun esmorgaTeams(options: EsmorgaOptions, players: Int) =
    if (options.teams == 0 || players < MIN_TEAM_PLAYERS) 0 else options.teams.coerceAtMost(maxTeams(players))

private fun maxTeams(players: Int) = (players / 2).coerceAtMost(TeamCounts.last)

@Composable
fun EsmorgaSetup(options: EsmorgaOptions, names: List<String>, minis: Map<Game, Mini>, onChange: (EsmorgaOptions) -> Unit) {
    val teams = esmorgaTeams(options, names.size)
    Panel {
        if (names.size < MIN_TEAM_PLAYERS) {
            Text(stringResource(R.string.esmorga_teams_need), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Choice(stringResource(R.string.esmorga_who), listOf(false, true), teams > 0, { onChange(options.copy(teams = if (it) 2 else 0)) }) {
                stringResource(if (it) R.string.esmorga_by_teams else R.string.esmorga_everyone)
            }
        }
        if (teams > 0) {
            if (maxTeams(names.size) > 2) Stepper(stringResource(R.string.teams), teams, 2..maxTeams(names.size)) { onChange(options.copy(teams = it)) }
            esmorgaSides(names.size, teams).forEach { members -> Text(members.joinToString(" + ") { names[it] }) }
        }
        Stepper(stringResource(R.string.rounds), options.rounds, 3..15) { onChange(options.copy(rounds = it)) }
        val minutes = ((if (teams > 0) teams else names.size) * options.rounds * TURN_MINUTES).roundToInt()
        Text(pluralStringResource(R.plurals.esmorga_minutes, minutes, minutes), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Toggle(stringResource(R.string.esmorga_bonus), options.bonus) { onChange(options.copy(bonus = it)) }
        if (options.bonus) Text(stringResource(R.string.esmorga_bonus_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    GamesChoice(availableMinis(minis, options, names.size), options.excluded) { onChange(options.copy(excluded = it)) }
}

@Composable
fun EsmorgaGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Esmorga?>(null) }
    var options by rememberSaveable { mutableStateOf(EsmorgaOptions()) }
    val names = playerNames(party.settings, EsmorgaPlayers)
    val games = esmorgaGames(OnePhoneMinis, options, names.size)

    val current = state
    if (current == null) {
        PlayScreen(
            Game.ESMORGA,
            playing = false,
            onExit,
            step = null,
            actions = {
                BigButton(stringResource(R.string.start_match), {
                    state = startEsmorga(names, options.copy(teams = esmorgaTeams(options, names.size)), games)
                }, enabled = games.isNotEmpty())
            },
        ) {
            PlayersPanel(party.settings, EsmorgaPlayers)
            EsmorgaSetup(options, names, OnePhoneMinis) { options = it }
        }
        return
    }
    // Cada minijuego empieza de cero aunque sea el mismo que el anterior.
    key(current.played) {
        when (current.phase) {
            Phase.MINI -> MiniGame(
                current.game!!,
                MiniPlay(party, current.names, current.active, current.sideOf, onExit) { state = current.finishGame(it) },
            )
            Phase.DUEL -> ReflexDuel(listOf(current.active, current.rivalPlayer).map(current.names::get), party.effects, onExit) {
                state = current.finishDuel(rivalWins = it == 1)
            }
            Phase.QUIZ -> {
                val question = rememberSaveable { drawQuestion(party.decks) }
                SpokenQuestion(party, current.names[current.active], question, onExit) { state = current.finishQuiz(it) }
            }
            else -> EsmorgaScreen(party, current, OnePhoneMinis, onAction = { state = state?.act(it, games) }, onExit) {
                EndActions({ state = null }, onExit)
            }
        }
    }
}

/** El tablero entre minijuegos. Con [waiting], juega otra persona y eso es lo que se ve en lugar de los botones. */
@Composable
fun EsmorgaScreen(
    party: Party,
    game: Esmorga,
    minis: Map<Game, Mini>,
    onAction: (JSONObject) -> Unit,
    onExit: () -> Unit,
    waiting: (@Composable ColumnScope.() -> Unit)? = null,
    endActions: @Composable ColumnScope.() -> Unit,
) {
    fun send(key: String, value: Any = true) = onAction(JSONObject().put(key, value))
    val roll = rememberRoll(game, party.effects) { send("arrived") }
    LaunchedEffect(game.phase, game.turn) {
        when {
            game.phase == Phase.LAND && (game.bought > 0 || game.tile in setOf(Tile.COINS, Tile.GIFT)) -> party.effects.hit()
            game.phase == Phase.LAND && game.tile == Tile.LOSE -> party.effects.foul()
            game.phase == Phase.BONUS || game.phase == Phase.END || (game.phase == Phase.REWARD && game.starWon) -> party.effects.hit()
        }
    }
    PlayScreen(
        Game.ESMORGA,
        playing = game.phase != Phase.END,
        onExit,
        step = listOf(game.phase, game.turn, game.bonuses.size),
        actions = {
            when (game.phase) {
                Phase.END -> endActions()
                Phase.MOVE, Phase.MINI, Phase.DUEL, Phase.QUIZ -> Unit
                else -> when {
                    waiting != null -> waiting()
                    game.phase == Phase.TURN -> TurnActions(game, ::send)
                    game.phase == Phase.LAND -> LandActions(game, ::send)
                    else -> BigButton(stringResource(R.string.next), { send("next") })
                }
            }
        },
    ) {
        when (game.phase) {
            Phase.REWARD -> if (game.tile == Tile.QUIZ) {
                if (game.starWon) {
                    WordCard(stringResource(R.string.esmorga_quiz_star, game.sideName(game.current)), Gold) { Medal { Icon(painterResource(R.drawable.ic_star), null, Modifier.size(60.dp)) } }
                } else {
                    Headline(stringResource(R.string.esmorga_quiz_none))
                }
                Standings(game)
            } else {
                Headline(stringResource(R.string.esmorga_reward))
                Standings(game, gains = game.gains, podium = game.gains.any { it != 0 })
            }
            Phase.BONUS -> BonusReveal(game)
            Phase.END -> {
                Cheer()
                val leaders = game.leaders
                val winners = leaders.map { game.sideName(it) }
                Headline(
                    when {
                        leaders.size > 1 -> stringResource(R.string.esmorga_tie, winners.joinToString(", "))
                        game.teams -> stringResource(R.string.team_winner, teamInText(leaders.single()))
                        else -> stringResource(R.string.winner, winners.single())
                    },
                )
                Standings(game, podium = true)
            }
            else -> {
                // Al caer hace falta sitio para contar qué pasa en la casilla.
                Board(game, roll.walked, if (game.phase == Phase.LAND) 210.dp else 124.dp) {
                    when (game.phase) {
                        Phase.TURN -> TurnTitle(game)
                        Phase.MOVE -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            roll.faces.forEach { Die(it, if (roll.faces.size > 1) 72.dp else 96.dp, rolling = roll.rolling) }
                        }
                        else -> LandTitle(game)
                    }
                }
                if (game.phase == Phase.LAND) LandHelp(game, minis)
                Standings(game)
            }
        }
    }
}

private class Roll(val faces: List<Int>, val walked: Int, val rolling: Boolean)

/** Anima la tirada: primero giran los dados y después avanza la ficha casilla a casilla. */
@Composable
private fun rememberRoll(game: Esmorga, effects: Effects, onArrived: () -> Unit): Roll {
    var faces by remember(game.phase, game.turn) { mutableStateOf(game.dice) }
    var walked by remember(game.phase, game.turn) { mutableIntStateOf(0) }
    var rolling by remember(game.phase, game.turn) { mutableStateOf(game.phase == Phase.MOVE) }
    val currentOnArrived by rememberUpdatedState(onArrived)
    val reduced = LocalReducedMotion.current
    LaunchedEffect(game.phase, game.turn) {
        if (game.phase != Phase.MOVE) return@LaunchedEffect
        // Sin animaciones, los dados salen ya quietos.
        repeat(if (reduced) 0 else ROLL_FRAMES) {
            faces = game.dice.map { DieFaces.random() }
            effects.tick()
            delay(ROLL_FRAME_MS)
        }
        faces = game.dice
        rolling = false
        delay(STEP_MS * 2)
        repeat(game.dice.sum()) {
            walked++
            effects.tick()
            delay(STEP_MS)
        }
        currentOnArrived()
    }
    return Roll(faces, walked, rolling)
}

@Composable
private fun TurnTitle(game: Esmorga) {
    CenterText(if (game.isLastRound) stringResource(R.string.esmorga_last_round) else stringResource(R.string.round_of, game.round, game.rounds))
    Token(game, game.current, 48.dp)
    CenterText(stringResource(R.string.esmorga_turn))
    Text(game.names[game.active], textAlign = TextAlign.Center, maxLines = 2, style = MaterialTheme.typography.headlineMedium)
    if (game.round <= 2) CenterText(stringResource(R.string.esmorga_star_price, STAR_PRICE))
}

@Composable
private fun CenterText(text: String) =
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun LandTitle(game: Esmorga) {
    val shown = game.game
    Box(Modifier.size(88.dp), Alignment.Center) {
        if (shown != null) {
            Icon(painterResource(shown.icon), null, Modifier.size(80.dp))
        } else {
            Die(game.dice.sum(), 72.dp)
        }
    }
    Text(
        stringResource(shown?.title ?: game.tile!!.title),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.headlineMedium,
    )
    CenterText(game.names[game.active])
}

/** Qué pasa en la casilla. */
@Composable
private fun LandHelp(game: Esmorga, minis: Map<Game, Mini>) {
    if (game.bought > 0) {
        // Baja, para que debajo quepa lo que pasa en la casilla.
        Surface(Modifier.fillMaxWidth(), CardShape, Gold, Ink) {
            Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_star), null, Modifier.size(32.dp))
                Text(pluralStringResource(R.plurals.esmorga_star_bought, game.bought, game.bought), style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
    val item = game.side.item
    Panel {
        val tile = game.tile!!
        val text = when (tile) {
            Tile.GAME -> stringResource(minis.getValue(game.game!!).help(game.teams))
            Tile.COINS, Tile.LOSE -> stringResource(tile.help, game.tileCoins)
            Tile.QUIZ -> stringResource(tile.help)
            Tile.DUEL -> stringResource(tile.help, DUEL_COINS)
            Tile.SURPRISE -> stringResource(game.surprise!!.text, if (game.rival >= 0) game.sideName(game.rival) else "")
            Tile.GIFT -> stringResource(item!!.title) + ". " + stringResource(item.help)
        }
        Text(text, style = MaterialTheme.typography.bodyLarge)
        if (tile == Tile.GIFT) Text(stringResource(R.string.item_later), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LandActions(game: Esmorga, send: (String, Any) -> Unit) {
    when (game.tile) {
        Tile.GAME -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (game.canChange) SecondaryButton(stringResource(R.string.esmorga_other_game), { send("other", true) }, Modifier.weight(1f))
            BigButton(stringResource(R.string.play), { send("play", true) }, Modifier.weight(1f))
        }
        Tile.DUEL -> {
            val only = game.onlyRival
            if (only == null) {
                Hint(stringResource(R.string.esmorga_duel_choose))
                Rivals(game) { send("rival", it) }
            } else {
                BigButton(stringResource(R.string.esmorga_duel_start, game.sideName(only)), { send("rival", only) })
            }
        }
        Tile.QUIZ -> BigButton(stringResource(R.string.esmorga_quiz_show), { send("play", true) })
        else -> BigButton(stringResource(R.string.next), { send("next", true) })
    }
}

/** Los demás bandos, dos por fila. */
@Composable
private fun Rivals(game: Esmorga, onClick: (Int) -> Unit) {
    (game.sides.indices - game.current).chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { SecondaryButton(game.sideName(it), { onClick(it) }, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TurnActions(game: Esmorga, send: (String, Any) -> Unit) {
    val item = game.side.item
    var using by rememberSaveable(game.turn, item) { mutableStateOf(false) }
    if (!using) {
        if (item != null) {
            SecondaryButton(
                stringResource(R.string.item_use, stringResource(item.title)),
                {
                    val only = game.onlyRival
                    when {
                        item == Item.DOUBLE -> send("double", true)
                        item == Item.ROB && only != null -> send("rob", only)
                        else -> using = true
                    }
                },
            )
        }
        BigButton(stringResource(R.string.esmorga_roll), { send("roll", true) })
        return
    }
    Hint(stringResource(if (item == Item.ROB) R.string.item_choose_victim else R.string.item_choose_number))
    if (item == Item.ROB) {
        Rivals(game) { send("rob", it) }
    } else {
        DieFaces.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { SecondaryButton("$it", { send("choose", it) }, Modifier.weight(1f)) }
            }
        }
    }
    TextButton({ using = false }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
}

/** Medalla dorada con lo que se premia en medio. */
@Composable
private fun Medal(content: @Composable BoxScope.() -> Unit) = Box(
    Modifier.size(96.dp).background(Brush.radialGradient(listOf(Color(0xFFFFE38A), Gold)), CircleShape).border(4.dp, Color(0xFFC98A12), CircleShape),
    Alignment.Center,
    content = content,
)

@Composable
private fun BonusReveal(game: Esmorga) {
    val bonus = game.bonuses.first()
    Hint(stringResource(R.string.esmorga_final))
    WordCard(stringResource(bonus.title), Gold) { Medal { GameIcon(bonus.icon, Modifier.size(56.dp)) } }
    Headline(stringResource(R.string.esmorga_bonus_star, game.winnersOf(bonus).map { game.sideName(it) }.joinToString(", ")))
    Standings(game)
}
