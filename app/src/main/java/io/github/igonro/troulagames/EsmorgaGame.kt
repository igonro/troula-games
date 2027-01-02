package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.math.roundToInt
import org.json.JSONObject

private val EsmorgaPlayers = Game.ESMORGA.minPlayers..Game.ESMORGA.maxPlayers
private const val MIN_TEAM_PLAYERS = 4
private const val MANY_PLAYERS = 7

/** Lo que duran de media un turno y el minijuego de cada ronda. */
private const val TURN_MINUTES = 0.6
private const val MINI_MINUTES = 1.8

/** Las personas que salen en el dibujo del mapa. */
private const val MAP_PEOPLE = 4

/** Hay que hablar para jugarlos. Entre desconocidos que no se oyen, no sirven. */
val TalkGames = setOf(Game.PALABRAS, Game.RONDAS, Game.BOMBA, Game.FRENTE, Game.SINTONIA, Game.IMPOSTOR, Game.ARTISTA)

/** Lo que suena a cofre lleno. */
internal val Treasures = setOf(Phrase.CHEST, Phrase.BATEA, Phrase.POOL, Phrase.COCA_CHEST, Phrase.BURATO_ALL)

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
    LandChoice(options.land, names) { onChange(options.copy(land = it)) }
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
            esmorgaTeamsOf(names.size, teams).forEachIndexed { team, members ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(14.dp).background(TeamColors[team], CircleShape))
                    Text(members.joinToString(" + ") { names[it] })
                }
            }
            Text(stringResource(R.string.esmorga_teams_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Stepper(stringResource(R.string.rounds), options.rounds, 3..15) { onChange(options.copy(rounds = it)) }
        val minutes = ((names.size * TURN_MINUTES + MINI_MINUTES) * options.rounds).roundToInt()
        Text(pluralStringResource(R.plurals.esmorga_minutes, minutes, minutes), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (names.size >= MANY_PLAYERS && options.rounds > 5) Text(stringResource(R.string.esmorga_many), color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** El mapa, con su paisaje y su regla. Se pasa de uno a otro con las flechas. Sin ninguno, sale al azar. */
@Composable
private fun LandChoice(land: Land?, names: List<String>, onChange: (Land?) -> Unit) = Panel {
    val all = listOf(null) + Land.entries
    val title = stringResource(land?.title ?: R.string.esmorga_map_random)
    fun turn(by: Int) = onChange(all[(all.indexOf(land) + by).mod(all.size)])
    Row(verticalAlignment = Alignment.CenterVertically) {
        StepButton("‹", stringResource(R.string.avatar_previous), true) { turn(-1) }
        Text(title, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        StepButton("›", stringResource(R.string.avatar_next), true) { turn(1) }
    }
    if (land != null) {
        val people = names.take(MAP_PEOPLE).map { portraitOf(it).avatar }
        MapPicture(land, people, Modifier.fillMaxWidth().aspectRatio(1.35f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant))
    }
    Text(stringResource(land?.rule ?: R.string.esmorga_map_random_help))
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
                MiniPlay(party, current.names, current.active, current.teamOf, onExit, current.speakers()) { state = current.finishGame(it, if (OnePhoneMinis.getValue(current.game!!).lead) current.active else -1) },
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
    if (game.phase <= Phase.LAND && party.settings.music) MapMusic(game.land)
    LaunchedEffect(game.used) { if (game.used) effects.play(Sound.ITEM) }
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
            game.phase == Phase.LAND && game.notes.lastOrNull()?.line in Treasures -> effects.play(Sound.CHEST)
            game.phase == Phase.LAND && game.tile == Tile.COINS -> effects.play(Sound.COIN)
            game.phase == Phase.ASK && game.asking == Asking.STAR || game.phase == Phase.LAND && game.tile == Tile.GIFT -> effects.hit()
            game.phase == Phase.LAND && game.tile == Tile.LOSE || game.notes.lastOrNull()?.line.let { it == Phrase.TRAPPED || it == Phrase.COCA_TOLL || it == Phrase.BURATO_FAIL } -> effects.play(Sound.LOSS)
            game.phase == Phase.END -> effects.play(Sound.VICTORY)
            game.phase == Phase.BONUS || game.phase == Phase.REWARD && game.hit -> effects.hit()
        }
    }
    val onMap = announcing || game.phase <= Phase.LAND
    val resources = LocalResources.current
    val texts = remember(game) { EsmorgaTexts(game, resources) }
    var whole by rememberSaveable(game.turn) { mutableStateOf(false) }
    // Sigue puesto hasta que lo cierre cada uno, aunque ya haya tirado alguien.
    var warned by rememberSaveable { mutableStateOf(game.turn > 0 || game.moves > 0) }
    if (!warned && texts.tides.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { warned = true },
            title = { Text(stringResource(R.string.deal_farero)) },
            text = { Text(texts.tides) },
            confirmButton = { TextButton({ warned = true }) { Text(stringResource(R.string.close)) } },
            host = "map.npc.farero",
        )
    }
    PlayScreen(
        Game.ESMORGA,
        playing = game.phase != Phase.END,
        onExit,
        // En el mapa la pantalla es siempre la misma, para que la cámara no dé saltos.
        step = if (onMap) "map" else listOf(game.phase, game.turn, game.bonuses.size),
        bar = if (onMap) ({ SideBar(if (announcing) game.unspoiled else game) }) else null,
        actions = {
            when (if (announcing) Phase.PRIZE else game.phase) {
                Phase.END -> endActions()
                Phase.PRIZE, Phase.EVENT -> Hint("")
                Phase.MOVE -> Hint(stringResource(R.string.esmorga_moving, game.names[game.active]))
                Phase.MINI, Phase.DUEL, Phase.QUIZ -> Unit
                else -> if (waiting != null) waiting() else when (game.phase) {
                    Phase.TURN -> TurnActions(game) { send(*it) }
                    Phase.FORK, Phase.ASK -> OfferActions(game, texts.offers) { onAction(JSONObject(it)) }
                    Phase.LAND -> LandActions(game) { send(it) }
                    Phase.GAME -> Unit
                    else -> BigButton(stringResource(R.string.next), { send("next" to true) })
                }
            }
        },
    ) {
        when {
            onMap -> {
                var covered by remember { mutableIntStateOf(0) }
                val calm = !announcing && game.phase != Phase.MOVE && game.phase != Phase.PRIZE && game.phase != Phase.EVENT
                Box(Modifier.fillMaxWidth().height(rememberFill(180.dp, 1200.dp)).clipToBounds()) {
                    val zoom = if (whole && calm) remember(game.turn) { Zoom() } else null
                    Island(game, zoom, covered, effects, Modifier.fillMaxSize()) { send("arrived" to game.moves) }
                    if (game.phase == Phase.PRIZE) key(game.moves) { StarMoment(game, me, effects, Modifier.fillMaxSize()) { send("arrived" to game.moves) } }
                    if (announcing) WhistleNotice(stringResource(if (game.phase == Phase.GAME) R.string.esmorga_round_game else R.string.esmorga_over)) { noticed = notice }
                    if (!announcing && !whole) {
                        val round = if (game.isLastRound) stringResource(R.string.esmorga_last_round) else stringResource(R.string.round_of, game.round, game.rounds)
                        Column(Modifier.padding(start = 10.dp, top = 18.dp), Arrangement.spacedBy(4.dp)) {
                            // La ronda y, debajo, cómo está el mapa.
                            listOf(round, texts.status).filter(String::isNotEmpty).forEach {
                                PixelText(it, Modifier.background(Color(0xD9241552), CircleShape).padding(10.dp, 3.dp), color = Color.White, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                    if (zoom != null) ZoomControls(zoom, Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp))
                    if (calm) {
                        SmallButton({ whole = !whole }, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 10.dp)) {
                            PixelIcon("ui.lupa", 18.dp)
                            Text(stringResource(if (whole) R.string.esmorga_map_close else R.string.esmorga_map_whole), style = ButtonStyle.copy(fontSize = 15.sp))
                        }
                    }
                    if (calm && !whole || !announcing && game.phase == Phase.EVENT) MapCard(texts, Modifier.align(Alignment.BottomCenter).onSizeChanged { covered = it.height })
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
                Standings(game, gains = game.gains, only = if (duel) listOf(game.current, game.rival) else game.heads)
            }
            game.phase == Phase.BONUS -> BonusReveal(game)
            game.phase == Phase.END -> {
                Cheer()
                val leaders = game.leaders
                val winners = leaders.map { game.sideName(it) }
                Headline(
                    when {
                        leaders.size > 1 -> stringResource(R.string.esmorga_tie, winners.joinToString(", "))
                        game.teams -> stringResource(R.string.team_winner, teamInText(game.sides[leaders.single()].team))
                        else -> stringResource(R.string.winner, winners.single())
                    },
                )
                Standings(game, podium = true)
            }
        }
    }
}

/** Lo que está pasando, sobre el mapa. */
@Composable
private fun MapCard(texts: EsmorgaTexts, modifier: Modifier) = Surface(modifier.padding(8.dp).fillMaxWidth(), CardShape, Color(0xE6241552), Color.White) {
    Column(Modifier.padding(14.dp, 10.dp), Arrangement.spacedBy(4.dp)) {
        Text(texts.title, style = MaterialTheme.typography.titleLarge)
        if (texts.help.isNotEmpty()) PixelText(texts.help, style = MaterialTheme.typography.bodyMedium)
        texts.notes.takeLast(3).forEach { PixelText("• $it", color = Gold, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun LandActions(game: Esmorga, send: (Pair<String, Any>) -> Unit) {
    when (game.tile) {
        Tile.DUEL -> {
            val only = game.onlyRival
            if (only == null) {
                Hint(stringResource(R.string.esmorga_duel_choose))
                Rivals(game, game.rivals.toList()) { send("rival" to it) }
            } else {
                BigButton(stringResource(R.string.esmorga_duel_start, game.personName(only)), { send("rival" to only) })
            }
        }
        Tile.QUIZ -> BigButton(stringResource(R.string.esmorga_quiz_show), { send("play" to true) })
        else -> BigButton(stringResource(R.string.next), { send("next" to true) })
    }
}

/** Las fichas de [sides], dos por fila, con lo que tienen. Si es contra la [bag], se lee el nombre del equipo. */
@Composable
private fun Rivals(game: Esmorga, sides: List<Int>, bag: Boolean = false, onClick: (Int) -> Unit) {
    sides.chunked(if (game.sides.size > 7) 3 else 2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { SecondaryButton((if (bag) game.sideName(it) else game.personName(it)) + " · 🌰${game.sides[it].coins}", { onClick(it) }, Modifier.weight(1f), color = RivalColor) }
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
        BigButton(stringResource(R.string.esmorga_roll), { send(arrayOf("roll" to true)) }, icon = "dado")
        return
    }
    Hint(stringResource(item.help))
    when {
        item == Item.STAFF -> game.faces.chunked(5).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { SecondaryButton("$it", { send(arrayOf("use" to item.name, "value" to it)) }, Modifier.weight(1f)) }
            }
        }
        item.needsTarget -> Rivals(game, game.targets(item), item == Item.GULL) { send(arrayOf("use" to item.name, "target" to it)) }
        else -> BigButton(stringResource(R.string.item_use), { send(arrayOf("use" to item.name)) })
    }
    TextButton({ using = null }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
}

/** Los caminos de un cruce o lo que se puede contestar a una pregunta. Si es contra alguien, después se elige a quién. */
@Composable
private fun OfferActions(game: Esmorga, offers: List<Offer>, send: (Map<String, Any>) -> Unit) {
    var against by rememberSaveable(game.turn, game.moves, game.asking) { mutableStateOf<Int?>(null) }
    val chosen = against?.let(offers::getOrNull)
    if (chosen != null) {
        Hint(stringResource(R.string.pick_who))
        Rivals(game, chosen.rivals, chosen.bag) { send(chosen.action + ("rival" to it)) }
        TextButton({ against = null }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
        return
    }
    offers.forEachIndexed { index, it ->
        val onClick = { if (it.rivals.size > 1) against = index else send(it.action + ("rival" to (it.rivals.singleOrNull() ?: -1))) }
        if (it.leaves && it.ends.isEmpty()) SecondaryButton(it.name, onClick) else {
            OfferButton(it.icon, it.name, it.help, it.price, onClick, it.enabled, if (game.phase == Phase.FORK) MoveColor else AddColor, it.ends)
        }
    }
}

/** Quien va último elige entre dos minijuegos. */
@Composable
private fun GameChoice(game: Esmorga, minis: Map<Game, Mini>, chooses: Boolean, onChoose: (Int) -> Unit) {
    Headline(stringResource(R.string.esmorga_game))
    Hint(if (chooses) stringResource(R.string.esmorga_game_yours, game.names[game.active]) else stringResource(R.string.esmorga_game_waiting, game.names[game.active]))
    game.choices.forEachIndexed { index, it ->
        Surface({ onChoose(index) }, Modifier.fillMaxWidth(), enabled = chooses, shape = CardShape) {
            Row(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                GameIcon(it.icon, Modifier.size(56.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(it.title), style = MaterialTheme.typography.titleLarge)
                    Text(minis.getValue(it).help(LocalResources.current, game.teams), style = MaterialTheme.typography.bodyMedium)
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
    BonusScores(game, bonus)
}
