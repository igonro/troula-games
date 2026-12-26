package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.math.roundToInt
import org.json.JSONObject

private val EsmorgaPlayers = Game.ESMORGA.minPlayers..Game.ESMORGA.maxPlayers
private const val MIN_TEAM_PLAYERS = 4

/** Lo que duran de media un turno y el minijuego de cada ronda. */
private const val TURN_MINUTES = 0.6
private const val MINI_MINUTES = 1.8

/** Hay que hablar para jugarlos. Entre desconocidos que no se oyen, no sirven. */
val TalkGames = setOf(Game.PALABRAS, Game.RONDAS, Game.BOMBA, Game.FRENTE, Game.SINTONIA, Game.IMPOSTOR, Game.ARTISTA)

/** Juegos que acaban en el tablero con estos ajustes. */
fun esmorgaGames(minis: Map<Game, Mini>, options: EsmorgaOptions, players: Int) =
    availableMinis(minis, options, players).filter { it !in options.excluded }

/** Los que se pueden jugar siendo [players], aunque se hayan quitado. */
private fun availableMinis(minis: Map<Game, Mini>, options: EsmorgaOptions, players: Int) =
    minis.filter { (game, mini) -> players >= mini.minPlayers && (options.voice || game !in TalkGames) && if (esmorgaTeams(options, players) > 0) mini.byTeams else mini.byPerson }.keys.toList()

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
        val minutes = (((if (teams > 0) teams else names.size) * TURN_MINUTES + MINI_MINUTES) * options.rounds).roundToInt()
        Text(pluralStringResource(R.plurals.esmorga_minutes, minutes, minutes), color = MaterialTheme.colorScheme.onSurfaceVariant)
        // En un solo móvil siempre están juntos.
        if (minis === RoomMinis) {
            Toggle(stringResource(R.string.esmorga_voice), options.voice) { onChange(options.copy(voice = it)) }
            Text(stringResource(R.string.esmorga_voice_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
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
                    state = startEsmorga(names, options.copy(teams = esmorgaTeams(options, names.size)))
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

/** El mapa entre minijuegos. Con [waiting], juega otra persona y eso es lo que se ve en lugar de los botones. */
@Composable
fun EsmorgaScreen(
    party: Party,
    game: Esmorga,
    minis: Map<Game, Mini>,
    onAction: (JSONObject) -> Unit,
    onExit: () -> Unit,
    waiting: (@Composable ColumnScope.() -> Unit)? = null,
    /** El sitio de quien mira, si cada uno tiene su móvil. */
    me: Int? = null,
    endActions: @Composable ColumnScope.() -> Unit,
) {
    fun send(vararg values: Pair<String, Any>) = onAction(JSONObject(values.toMap()))
    val effects = party.effects
    // El minijuego de la ronda y el final se avisan antes con un silbato.
    val notice = when (game.phase) {
        Phase.GAME -> "game${game.turn}"
        Phase.BONUS, Phase.END -> "end"
        else -> ""
    }
    var noticed by rememberSaveable { mutableStateOf("") }
    val announcing = notice.isNotEmpty() && noticed != notice
    LaunchedEffect(game.phase, game.turn, game.moves, game.bonuses.size, announcing) {
        when {
            announcing -> effects.play(if (game.phase == Phase.GAME) Sound.WHISTLE else Sound.FINAL_WHISTLE)
            game.phase == Phase.LAND && game.tile == Tile.CHEST -> effects.play(Sound.CHEST)
            game.phase == Phase.LAND && game.tile == Tile.COINS -> effects.play(Sound.COIN)
            game.phase == Phase.STAR || game.phase == Phase.LAND && game.tile == Tile.GIFT -> effects.hit()
            game.phase == Phase.LAND && (game.tile == Tile.LOSE || game.notes.lastOrNull()?.event == Event.CURSED) || game.notes.lastOrNull()?.event == Event.TRAPPED -> effects.foul()
            game.phase == Phase.END -> effects.play(Sound.STAR)
            game.phase == Phase.BONUS || game.phase == Phase.REWARD && game.hit -> effects.hit()
        }
    }
    val onMap = announcing || game.phase <= Phase.LAND
    var whole by rememberSaveable(game.turn) { mutableStateOf(false) }
    PlayScreen(
        Game.ESMORGA,
        playing = game.phase != Phase.END,
        onExit,
        // En el mapa la pantalla es siempre la misma, para que la cámara no dé saltos.
        step = if (onMap) "map" else listOf(game.phase, game.turn, game.bonuses.size),
        actions = {
            when (if (announcing) Phase.PRIZE else game.phase) {
                Phase.END -> endActions()
                Phase.PRIZE -> Hint("")
                Phase.MOVE -> Hint(stringResource(R.string.esmorga_moving, game.names[game.active]))
                Phase.MINI, Phase.DUEL, Phase.QUIZ -> Unit
                else -> if (waiting != null) waiting() else when (game.phase) {
                    Phase.TURN -> TurnActions(game) { send(*it) }
                    Phase.FORK -> ForkActions(game) { send(it) }
                    Phase.STAR -> {
                        BigButton(stringResource(R.string.esmorga_star_buy, STAR_PRICE), { send("buy" to true) })
                        SecondaryButton(stringResource(R.string.esmorga_pass), { send("pass" to true) })
                    }
                    Phase.SHOP -> ShopActions(game) { send(it) }
                    Phase.WITCH -> WitchActions(game) { send(it) }
                    Phase.LAND -> LandActions(game) { send(it) }
                    Phase.GAME -> Unit
                    else -> BigButton(stringResource(R.string.next), { send("next" to true) })
                }
            }
        },
    ) {
        when {
            onMap -> {
                SideStrip(game)
                val calm = !announcing && game.phase != Phase.MOVE && game.phase != Phase.PRIZE
                Box(Modifier.fillMaxWidth().height(rememberFill(180.dp, 900.dp)).clip(RoundedCornerShape(18.dp))) {
                    Island(game, whole && calm, effects, Modifier.fillMaxSize()) { send("arrived" to game.moves) }
                    if (game.phase == Phase.PRIZE) key(game.moves) { StarMoment(game, me, effects, Modifier.fillMaxSize()) { send("arrived" to game.moves) } }
                    if (announcing) WhistleNotice(stringResource(if (game.phase == Phase.GAME) R.string.esmorga_round_game else R.string.esmorga_over)) { noticed = notice }
                    if (calm) {
                        Surface({ whole = !whole }, Modifier.align(Alignment.TopEnd).padding(8.dp), shape = CircleShape, color = Color(0xD9241552), contentColor = Color.White) {
                            Text(stringResource(if (whole) R.string.esmorga_map_close else R.string.esmorga_map_whole), Modifier.padding(12.dp, 8.dp), style = MaterialTheme.typography.labelLarge)
                        }
                        if (!whole) MapCard(game, Modifier.align(Alignment.BottomCenter))
                    }
                }
            }
            game.phase == Phase.GAME -> GameChoice(game, minis, waiting == null) { send("play" to it) }
            game.phase == Phase.REWARD -> if (game.tile == Tile.QUIZ) {
                if (game.hit) {
                    WordCard(stringResource(R.string.esmorga_quiz_won, game.sideName(game.current), QUIZ_PRIZE), Gold) { Medal { Icon(painterResource(R.drawable.ic_coin), null, Modifier.size(60.dp)) } }
                } else {
                    Headline(stringResource(R.string.esmorga_quiz_none))
                }
                Standings(game)
            } else {
                // De un duelo, solo quienes lo han jugado.
                val duel = game.tile == Tile.DUEL
                Headline(stringResource(if (duel) R.string.esmorga_duel_result else R.string.esmorga_reward))
                Standings(game, gains = game.gains, only = if (duel) listOf(game.current, game.rival) else game.sides.indices.toList())
            }
            game.phase == Phase.BONUS -> BonusReveal(game)
            game.phase == Phase.END -> {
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
        }
    }
}

@Composable
private fun noteText(game: Esmorga, note: Note): String {
    val other = if (note.side >= 0) game.sideName(note.side) else ""
    return stringResource(note.event.text, other, note.amount)
}

/** Lo que está pasando, sobre el mapa. */
@Composable
private fun MapCard(game: Esmorga, modifier: Modifier) = Surface(modifier.padding(8.dp).fillMaxWidth(), CardShape, Color(0xE6241552), Color.White) {
    Column(Modifier.padding(14.dp, 10.dp), Arrangement.spacedBy(4.dp)) {
        val name = game.names[game.active]
        val round = if (game.isLastRound) stringResource(R.string.esmorga_last_round) else stringResource(R.string.round_of, game.round, game.rounds)
        val (title, text) = when (game.phase) {
            Phase.TURN -> stringResource(R.string.esmorga_turn, name) to (if (game.side.slowed) stringResource(R.string.esmorga_slowed) else round)
            Phase.FORK -> stringResource(R.string.esmorga_fork) to pluralStringResource(R.plurals.esmorga_steps_left, game.left, game.left)
            Phase.STAR -> stringResource(R.string.esmorga_star_here) to stringResource(R.string.esmorga_star_offer, STAR_PRICE, game.side.coins)
            Phase.SHOP -> stringResource(R.string.esmorga_shop) to stringResource(R.string.esmorga_shop_help, game.side.coins)
            Phase.WITCH -> stringResource(R.string.esmorga_witch) to stringResource(R.string.esmorga_witch_help, game.side.coins)
            else -> stringResource(game.tile!!.title) to landText(game)
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(text, style = MaterialTheme.typography.bodyMedium)
        game.notes.takeLast(3).forEach { Text("• " + noteText(game, it), color = Gold, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Qué pasa en la casilla. */
@Composable
private fun landText(game: Esmorga): String = when (val tile = game.tile!!) {
    Tile.COINS, Tile.LOSE -> stringResource(tile.help, game.tileCoins)
    Tile.QUIZ -> stringResource(tile.help, QUIZ_PRIZE)
    Tile.DUEL -> stringResource(tile.help, DUEL_COINS)
    Tile.SURPRISE -> stringResource(game.surprise!!.text, if (game.rival >= 0) game.sideName(game.rival) else "")
    Tile.GIFT -> game.side.items.last().let { "${it.icon} ${stringResource(it.title)}. ${stringResource(it.help)}" }
    Tile.WITCH -> stringResource(if (game.awake) R.string.esmorga_witch_awake else tile.help)
    Tile.START, Tile.SHOP, Tile.CHEST -> stringResource(tile.help)
}

@Composable
private fun LandActions(game: Esmorga, send: (Pair<String, Any>) -> Unit) {
    when (game.tile) {
        Tile.DUEL -> {
            val only = game.onlyRival
            if (only == null) {
                Hint(stringResource(R.string.esmorga_duel_choose))
                Rivals(game) { send("rival" to it) }
            } else {
                BigButton(stringResource(R.string.esmorga_duel_start, game.sideName(only)), { send("rival" to only) })
            }
        }
        Tile.QUIZ -> BigButton(stringResource(R.string.esmorga_quiz_show), { send("play" to true) })
        else -> BigButton(stringResource(R.string.next), { send("next" to true) })
    }
}

/** Los demás bandos que cumplen [allowed], dos por fila, con lo que tienen. */
@Composable
private fun Rivals(game: Esmorga, allowed: (Side) -> Boolean = { true }, onClick: (Int) -> Unit) {
    (game.sides.indices - game.current).filter { allowed(game.sides[it]) }.chunked(if (game.sides.size > 7) 3 else 2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { SecondaryButton(game.sideName(it) + " · 💰${game.sides[it].coins}", { onClick(it) }, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun TurnActions(game: Esmorga, send: (Array<out Pair<String, Any>>) -> Unit) {
    var using by rememberSaveable(game.turn, game.used) { mutableStateOf<Item?>(null) }
    val item = using
    if (item == null) {
        val usable = game.usable
        // Los repetidos salen una vez.
        if (usable.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            usable.distinct().forEach { SecondaryButton("${it.icon} ${stringResource(it.title)}", { using = it }, Modifier.weight(1f)) }
        }
        BigButton(stringResource(R.string.esmorga_roll), { send(arrayOf("roll" to true)) })
        return
    }
    Hint(stringResource(item.help))
    when {
        item == Item.CHOOSE -> DieFaces.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { SecondaryButton("$it", { send(arrayOf("use" to item.name, "value" to it)) }, Modifier.weight(1f)) }
            }
        }
        item.needsTarget -> Rivals(game) { send(arrayOf("use" to item.name, "target" to it)) }
        else -> BigButton(stringResource(R.string.item_use), { send(arrayOf("use" to item.name)) })
    }
    TextButton({ using = null }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
}

/** Cada camino, con lo que hay en él y lo que falta para la estrella más cercana. */
@Composable
private fun ForkActions(game: Esmorga, send: (Pair<String, Any>) -> Unit) {
    game.routes.forEachIndexed { index, next ->
        val route = Route.entries.first { it.first == next }
        val toll = EsmorgaMap.toll(game.side.square, next)
        val far = EsmorgaMap.starDistance(next, game.stars)
        Surface({ send("path" to index) }, Modifier.fillMaxWidth(), enabled = toll <= game.side.coins, shape = CardShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Row(Modifier.padding(12.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Text(route.icon, style = MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f)) {
                    Text("${"AB"[index]}. " + stringResource(route.title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(if (route == Route.CASTRO && !game.awake) R.string.route_castro_asleep else route.help, toll), style = MaterialTheme.typography.bodySmall)
                }
                Text(stringResource(R.string.esmorga_star_far, far), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun ShopActions(game: Esmorga, send: (Pair<String, Any>) -> Unit) {
    game.shop.forEach { item ->
        Surface({ send("buy" to item.name) }, Modifier.fillMaxWidth().alpha(if (item.price <= game.side.coins) 1f else 0.5f), enabled = item.price <= game.side.coins, shape = CardShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Row(Modifier.padding(12.dp, 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                Text(item.icon, style = MaterialTheme.typography.headlineSmall)
                Column(Modifier.weight(1f)) {
                    Text(stringResource(item.title), style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(item.help), style = MaterialTheme.typography.bodySmall)
                }
                Text("💰${item.price}", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
    SecondaryButton(stringResource(R.string.esmorga_shop_leave), { send("pass" to true) })
}

@Composable
private fun WitchActions(game: Esmorga, send: (Pair<String, Any>) -> Unit) {
    var star by rememberSaveable(game.turn) { mutableStateOf<Boolean?>(null) }
    val canStar = game.side.coins >= WITCH_STAR_PRICE && game.sides.indices.any { it != game.current && game.sides[it].stars > 0 }
    val chosen = star
    if (chosen == null) {
        if (game.side.coins >= WITCH_PRICE && game.sides.indices.any { it != game.current && game.sides[it].coins > 0 }) BigButton(stringResource(R.string.esmorga_witch_coins, WITCH_PRICE), { star = false })
        if (canStar) BigButton(stringResource(R.string.esmorga_witch_star, WITCH_STAR_PRICE), { star = true })
        SecondaryButton(stringResource(R.string.esmorga_witch_pass), { send("pass" to true) })
        return
    }
    Hint(stringResource(R.string.esmorga_witch_who))
    Rivals(game, { if (chosen) it.stars > 0 else it.coins > 0 }) { send((if (chosen) "star" else "rob") to it) }
    TextButton({ star = null }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
}

/** Quien va último elige entre dos minijuegos. */
@Composable
private fun GameChoice(game: Esmorga, minis: Map<Game, Mini>, chooses: Boolean, onChoose: (Int) -> Unit) {
    Headline(stringResource(R.string.esmorga_game))
    Hint(if (chooses) stringResource(R.string.esmorga_game_yours, game.names[game.active]) else stringResource(R.string.esmorga_game_waiting, game.names[game.active]))
    game.choices.forEachIndexed { index, it ->
        Surface({ onChoose(index) }, Modifier.fillMaxWidth(), enabled = chooses, shape = CardShape, color = it.color, contentColor = it.onBackground) {
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                GameIcon(it.icon, Modifier.size(56.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(it.title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(minis.getValue(it).help(game.teams)), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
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
