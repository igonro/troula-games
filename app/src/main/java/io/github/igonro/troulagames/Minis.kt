package io.github.igonro.troulagames

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

const val MINI_SECONDS = 45
private const val DRAW_SECONDS = 90
const val BOMB_COINS = 2
private const val HIDDEN_COINS = 5
private const val GUESSED_COINS = 2
private const val DRAW_COINS = 2

/** Lo que ganan quien da la pista y quien la acierta en los juegos de una sola palabra. */
const val CLUE_COINS = 5

/** Máximo que gana quien ha caído cuando todos compiten a la vez por adivinar algo suyo. */
const val SHARED_COINS = 5
const val KNOWN_COINS = 2

/** Veces que explota la bomba, porque una sola dura muy poco. */
const val BOMBS = 2
val BoardFuse = 15..45
private const val QUIZ_COINS = 2
const val BOARD_QUESTIONS = 3
private val ReadyMs = 2_000L..6_000L

/** Minijuego del Modo Esmorga en un solo móvil. */
class MiniPlay(
    val party: Party,
    val names: List<String>,
    /** Quien ha caído en la casilla. */
    val active: Int,
    /** Equipo de cada persona. */
    val sides: List<Int>,
    val onExit: () -> Unit,
    /** Quién juega por cada equipo en los juegos con un protagonista, en el orden en que les toca. */
    val speakers: List<Int> = emptyList(),
    private val onResult: (List<Int>) -> Unit,
) {
    val teams get() = sides.distinct().size < sides.size

    /** Termina con las monedas que se lleva cada persona. */
    fun finish(coins: (player: Int) -> Int) = onResult(names.indices.map(coins))
}

/**
 * Versión corta de un juego. [help] explica qué hay que hacer y cuánto se gana, y [teamHelp], lo mismo si se juega por
 * equipos. Entonces gana el que mejor media tenga.
 *
 * Nadie debe salir ganando por hacerlo mal a propósito. Por eso, cuando alguien da pistas, cobra por cada acierto lo
 * mismo o menos que quien acierta, y hay varias personas compitiendo por acertar. Siendo dos, solo se ayudaría al rival.
 */
class Mini(
    @param:StringRes private val help: Int,
    val minPlayers: Int = 2,
    @param:StringRes private val teamHelp: Int = help,
    /** Falso si por equipos habría que ayudar al contrario, ir contra el compañero o bastaría con ponerse de acuerdo. */
    val byTeams: Boolean = true,
    /** Falso si todos contra todos no funciona. */
    val byPerson: Boolean = true,
    /** Si tiene un protagonista. Por equipos juega primero uno y después otro, con palabras distintas y el mismo tiempo. */
    val relay: Boolean = false,
    /** Si esa persona juega con todos los demás a la vez cuando no hay equipos, así que no compite con ellos. */
    val lead: Boolean = relay,
) {
    fun help(resources: Resources, teams: Boolean) = when {
        !teams -> resources.getString(help)
        relay -> resources.getString(teamHelp)
        else -> resources.getString(teamHelp) + " " + resources.getString(R.string.mini_team_mean)
    }
}

/** Las monedas dependen del puesto, como los puntos de un torneo. */
val SoloMinis = mapOf(
    Game.SALIDA to Mini(R.string.mini_salida),
    Game.TRAMPOSOS to Mini(R.string.mini_tramposos),
    Game.PATATA to Mini(R.string.mini_patata),
    Game.DIFERENTE to Mini(R.string.mini_diferente),
    Game.CUENTA to Mini(R.string.mini_cuenta),
    Game.EXPRES to Mini(R.string.mini_expres),
    Game.MEMORIA to Mini(R.string.mini_memoria),
    Game.ECO to Mini(R.string.mini_eco),
    Game.CRONO to Mini(R.string.mini_crono),
    Game.TRITURADORA to Mini(R.string.mini_trituradora),
)

/** Los juegos que se pueden meter en el tablero cuando hay un solo móvil. */
val OnePhoneMinis = mapOf(
    Game.PALABRAS to Mini(R.string.mini_palabras, 3, R.string.mini_team_palabras, relay = true),
    Game.IMPOSTOR to Mini(R.string.mini_impostor, 3, byTeams = false),
    Game.RONDAS to Mini(R.string.mini_rondas, 3, R.string.mini_team_rondas, relay = true),
    Game.FRENTE to Mini(R.string.mini_frente, 3, R.string.mini_team_frente, relay = true),
    Game.SINTONIA to Mini(R.string.mini_team_sintonia, byPerson = false, relay = true),
    Game.BOMBA to Mini(R.string.mini_bomba),
    Game.ARTISTA to Mini(R.string.mini_artista, 4, byTeams = false),
    Game.PREGUNTAS to Mini(R.string.mini_spoken_preguntas, teamHelp = R.string.mini_team_spoken_preguntas, relay = true),
    Game.DIBUJA to Mini(R.string.mini_dibuja, 3, R.string.mini_team_dibuja, relay = true),
    Game.PREFIERES to Mini(R.string.mini_prefieres, 3, byTeams = false, lead = true),
) + SoloMinis

@Composable
fun MiniGame(game: Game, mini: MiniPlay) = if (mini.teams && OnePhoneMinis.getValue(game).relay) RelayMini(game, mini) else OwnMini(game, mini)

/** El mismo juego una vez por equipo, con quien habla por cada uno. Entre medias se pasa el móvil. */
@Composable
private fun RelayMini(game: Game, mini: MiniPlay) {
    var scores by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var playing by rememberSaveable { mutableStateOf(false) }
    val speaker = mini.speakers.getOrNull(scores.size)
    if (playing && speaker != null) {
        key(scores.size) {
            OwnMini(game, MiniPlay(mini.party, mini.names, speaker, mini.sides, mini.onExit) { coins ->
                scores = scores + coins[speaker]
                playing = false
            })
        }
        return
    }
    MiniScreen(game, mini, step = scores.size, actions = {
        if (speaker != null) BigButton(stringResource(R.string.start), { playing = true })
        else BigButton(stringResource(R.string.next), { mini.finish { scores[mini.speakers.indexOfFirst { speaker -> mini.sides[speaker] == mini.sides[it] }] } })
    }) {
        if (speaker != null) {
            NextTeam(mini.sides[speaker])
            Hint(stringResource(R.string.mini_team_turn, mini.names[speaker]))
        } else {
            Headline(stringResource(R.string.esmorga_reward))
        }
        scores.forEachIndexed { index, score -> Headline("${teamName(mini.sides[mini.speakers[index]])}: $score") }
    }
}

@Composable
private fun OwnMini(game: Game, mini: MiniPlay) {
    val decks = mini.party.decks
    when (game) {
        Game.PALABRAS, Game.RONDAS, Game.DIBUJA -> RaceMini(game, mini)
        Game.FRENTE -> if (mini.teams) FrenteMini(mini) else FrenteTurnsMini(mini)
        Game.SINTONIA -> SintoniaMini(mini)
        Game.BOMBA -> BombaMini(mini)
        Game.PREFIERES -> PrefieresMini(mini)
        Game.PREGUNTAS -> QuizMini(mini)
        Game.IMPOSTOR -> ImpostorGame(
            mini.party,
            mini.onExit,
            start = rememberSaveable { dealImpostor(mini.names, ImpostorOptions(), decks).copy(singleVote = true) },
            onEnd = { end -> mini.finish { player -> end.points[player] } },
        )
        Game.ARTISTA -> ArtistaGame(
            mini.party,
            mini.onExit,
            start = rememberSaveable { dealArtista(mini.names, ArtistaOptions(laps = 1), decks) },
            onEnd = { end -> mini.finish { player -> end.points[player] } },
        )
        else -> {
            val table = remember { OnePhoneTable(mini.names, createSolo(game, mini.names)) }
            val coins = remember(table.version) { table.engine.coins }
            LaunchedEffect(coins) { if (coins != null) mini.finish(coins::get) }
            OnePhonePlay(game, mini.party, table, mini.onExit, onBoard = true)
        }
    }
}

/**
 * En los juegos con alguien que finge: si no le pillan, se lleva todo. Si le pillan y adivina el secreto, todos cobran algo, y si no, se lo
 * llevan los demás.
 */
fun hiddenCoins(isHidden: Boolean, hiddenWins: Boolean, caught: Boolean) = when {
    caught && hiddenWins -> GUESSED_COINS
    isHidden == hiddenWins -> HIDDEN_COINS
    else -> 0
}

/** Lo que gana quien ha caído, según qué parte de los demás acierta. Así da igual cuánta gente juegue. */
fun sharedCoins(hits: Int, guessers: Int) =
    if (hits == 0) 0 else (SHARED_COINS * hits / guessers.toFloat()).roundToInt().coerceAtLeast(1)

/** Marcas de una carrera en lugar de quién ha acertado: son las que cobra quien vigila. */
const val RACE_PASS = -1
const val RACE_FOUL = -2

/** Cada carta da monedas a quien explica y a quien acierta o, si se pasa o se dice una prohibida, a quien vigila. */
fun raceCoins(log: List<Int>, players: Int, active: Int, watcher: Int, each: Int = 1) = List(players) { player ->
    each * when (player) {
        active -> log.count { it >= 0 }
        watcher -> log.count { it < 0 }
        else -> log.count { it == player }
    }
}

/** En la bomba, todo el equipo cobra lo mismo que quien la tenía al explotar. */
fun bombCoins(losers: List<Int>, sides: List<Int>) =
    sides.map { side -> losers.sumOf { loser -> if (sides[loser] == side) -BOMB_COINS else BOMB_COINS } }

@Composable
fun MiniScreen(
    game: Game,
    mini: MiniPlay,
    step: Any?,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = PlayScreen(game, playing = true, mini.onExit, step, actions = actions, content = content)

/**
 * Una persona explica, imita o dibuja, y cobra igual que quien lo adivine. Por equipos solo adivina el suyo. En Palabras
 * prohibidas y todos contra todos, una persona al azar vigila en lugar de adivinar.
 */
@Composable
private fun RaceMini(game: Game, mini: MiniPlay) {
    val decks = mini.party.decks
    val effects = mini.party.effects
    val draws = game == Game.DIBUJA

    fun draw() = when (game) {
        Game.PALABRAS -> drawPalabras(decks, PalabrasDeck.CLASSIC)
        Game.RONDAS -> drawMime(decks)
        else -> cardTitle(decks.draw("temas", decks.themed(DrawingThemes)))
    }

    val watcher by rememberSaveable { mutableIntStateOf(if (game == Game.PALABRAS && !mini.teams) (mini.names.indices - mini.active).random() else -1) }
    var ready by rememberSaveable { mutableStateOf(watcher < 0) }
    if (!ready) {
        MiniScreen(game, mini, step = null, actions = { BigButton(stringResource(R.string.start), { ready = true }) }) {
            Headline(stringResource(R.string.mini_watcher, mini.names[watcher]))
            Hint(stringResource(R.string.mini_watcher_help, mini.names[watcher], mini.names[mini.active]))
        }
        return
    }

    var card by rememberSaveable { mutableStateOf(draw()) }
    /** Quién ha acertado cada palabra, o por qué ha cobrado quien vigila. */
    var log by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var strokes by rememberSaveable { mutableStateOf(emptyList<PenStroke>()) }
    var pen by rememberSaveable { mutableIntStateOf(DefaultPen) }
    var hidden by rememberSaveable { mutableStateOf(false) }

    fun next() {
        card = draw()
        strokes = emptyList()
        hidden = false
    }

    MiniScreen(
        game,
        mini,
        step = card,
        actions = {
            if (draws && !hidden) {
                BigButton(stringResource(R.string.dibuja_hide), { hidden = true })
                return@MiniScreen
            }
            fun hit(player: Int) {
                effects.hit()
                log = log + player
                next()
            }
            if (mini.teams) {
                BigButton(stringResource(R.string.mini_team_hit), { hit(mini.active) })
            } else {
                Hint(stringResource(R.string.mini_who_guessed))
                Names(mini.names, listOf(mini.active, watcher), ::hit)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val passes = MAX_PASSES - log.count { it == RACE_PASS }
                TextButton({ log = log.dropLast(1) }, Modifier.weight(1f), enabled = log.isNotEmpty()) { Text(stringResource(R.string.undo)) }
                TextButton({
                    effects.pass()
                    if (watcher >= 0) log = log + RACE_PASS
                    next()
                }, Modifier.weight(1f), enabled = passes > 0) {
                    Text(if (watcher >= 0) stringResource(R.string.pass_left, passes) else stringResource(R.string.pass))
                }
                if (watcher >= 0) {
                    TextButton({
                        effects.foul()
                        log = log + RACE_FOUL
                        next()
                    }, Modifier.weight(1f)) { Text(stringResource(R.string.foul)) }
                }
            }
        },
    ) {
        Countdown("race", if (draws) DRAW_SECONDS else MINI_SECONDS, effects) {
            val coins = raceCoins(log, mini.names.size, mini.active, watcher, if (draws) DRAW_COINS else 1)
            mini.finish(coins::get)
        }
        RaceScore(log, if (watcher >= 0) mini.names[watcher] else "")
        when {
            game == Game.PALABRAS -> PalabrasCard(card)
            draws && hidden -> {
                DrawingPad(strokes, pen = pen, zoomable = true, onStroke = { strokes = strokes + it })
                PenPicker(pen, ({ strokes = strokes.dropLast(1) }).takeIf { strokes.isNotEmpty() }) { pen = it }
            }
            else -> {
                WordCard(card, game.color)
                Hint(stringResource(if (draws) R.string.pass_phone_secret else R.string.mini_mime))
            }
        }
    }
}

/** Cartas acertadas y lo que lleva quien vigila, si hay alguien. */
@Composable
fun RaceScore(log: List<Int>, watcher: String) = RaceScore(log.count { it >= 0 }, log.count { it < 0 }, watcher)

@Composable
fun RaceScore(hits: Int, watched: Int, watcher: String) {
    val text = pluralStringResource(R.plurals.hits, hits, hits)
    Hint(if (watcher.isEmpty()) text else text + " · " + stringResource(R.string.mini_watcher_score, watcher, watched))
}

fun drawMime(decks: Decks) = cardTitle(decks.draw("temas", decks.themed(MimeThemes)))

/** Lo que se puede contar con gestos. */
private val MimeThemes = setOf("Animales", "Objetos", "Profesiones", "Deportes y juegos", "Transporte", "Acciones")

/** Botones con el resto de personas, dos por fila. */
@Composable
fun Names(names: List<String>, except: List<Int>, onClick: (Int) -> Unit) {
    (names.indices - except.toSet()).chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { BigButton(names[it], { onClick(it) }, Modifier.weight(1f)) }
        }
    }
}

/**
 * Quien ha caído elige en secreto y los demás intentan adivinarlo. Cobra según cuánta gente acierte, así que le conviene
 * ser sincero.
 */
@Composable
private fun PrefieresMini(mini: MiniPlay) {
    val decks = mini.party.decks

    fun draw() = decks.draw("dilemas", decks.cards(R.raw.dilemas))

    var card by rememberSaveable { mutableStateOf(draw()) }
    var chosen by rememberSaveable { mutableIntStateOf(-1) }
    var shown by rememberSaveable { mutableStateOf(false) }
    var hits by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val name = mini.names[mini.active]
    val guessers = mini.names.indices - mini.active
    MiniScreen(
        Game.PREFIERES,
        mini,
        step = listOf(chosen, shown),
        actions = {
            when {
                chosen < 0 -> SecondaryButton(stringResource(R.string.prefieres_next), { card = draw() })
                !shown -> BigButton(stringResource(R.string.mini_prefieres_show, name), { shown = true })
                else -> BigButton(stringResource(R.string.next), {
                    mini.finish { if (it == mini.active) sharedCoins(hits.size, guessers.size) else if (it in hits) KNOWN_COINS else 0 }
                })
            }
        },
    ) {
        if (chosen < 0) {
            Hint(stringResource(R.string.mini_prefieres_choose, name))
            Hint(stringResource(R.string.mini_prefieres_hide))
        } else if (!shown) {
            Hint(stringResource(R.string.mini_prefieres_vote, name))
        }
        Dilemma(
            listOf(cardTitle(card), card.substringAfter(':').trim()),
            listOf(0, 0),
            List(2) { if (chosen == it && shown) Mark.RIGHT else Mark.NONE },
            if (chosen < 0) { option -> chosen = option } else null,
        ) { if (shown && chosen == it) Text(stringResource(R.string.mini_prefieres_says, name), style = MaterialTheme.typography.titleMedium) }
        if (shown) {
            Hint(stringResource(R.string.mini_prefieres_who))
            guessers.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { player ->
                        FilterChip(
                            player in hits,
                            { hits = if (player in hits) hits - player else hits + player },
                            { Text(mini.names[player], Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
                            Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

/** Tres preguntas seguidas para quien ha caído. */
@Composable
private fun QuizMini(mini: MiniPlay) {
    var asked by rememberSaveable { mutableIntStateOf(0) }
    var hits by rememberSaveable { mutableIntStateOf(0) }
    val question = rememberSaveable(asked) { drawQuestion(mini.party.decks) }
    SpokenQuestion(mini.party, mini.names[mini.active], question, mini.onExit) { hit ->
        if (hit) hits++
        if (asked + 1 < BOARD_QUESTIONS) asked++ else mini.finish { if (it == mini.active) hits * QUIZ_COINS else 0 }
    }
}

/** Duelo de reflejos: cada persona tiene media pantalla y gana la primera que toca cuando se pone verde. */
@Composable
fun ReflexDuel(names: List<String>, effects: Effects, onExit: () -> Unit, onWinner: (Int) -> Unit) {
    var started by rememberSaveable { mutableStateOf(false) }
    var green by rememberSaveable { mutableStateOf(false) }
    var winner by rememberSaveable { mutableIntStateOf(-1) }
    /** Quien ha tocado antes de tiempo, que pierde. */
    var early by rememberSaveable { mutableStateOf(false) }
    val paused = LocalPaused.current
    LeaveGuard(playing = true, onExit) {
        if (!started || winner >= 0) {
            // La pantalla partida se explica antes, porque en el duelo no da tiempo a leer.
            Column(Modifier.fillMaxSize().padding(24.dp), Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
                if (winner < 0) {
                    Headline(stringResource(R.string.duel_versus, names[0], names[1]))
                    Hint(stringResource(R.string.duel_help))
                    BigButton(stringResource(R.string.start), { started = true })
                } else {
                    Headline(stringResource(R.string.winner, names[winner]))
                    if (early) Hint(stringResource(R.string.duel_early, names[1 - winner]))
                    BigButton(stringResource(R.string.next), { onWinner(winner) })
                }
            }
            return@LeaveGuard
        }
        LaunchedEffect(paused) {
            if (paused || green) return@LaunchedEffect
            delay(ReadyMs.random())
            effects.hit()
            green = true
        }

        fun touch(player: Int) {
            if (winner >= 0) return
            early = !green
            winner = if (green) player else 1 - player
            if (early) effects.foul() else effects.hit()
        }
        Column(Modifier.fillMaxSize()) {
            DuelHalf(names[1], green, Modifier.weight(1f).rotate(180f)) { touch(1) }
            DuelHalf(names[0], green, Modifier.weight(1f)) { touch(0) }
        }
    }
}

@Composable
fun DuelHalf(name: String, green: Boolean, modifier: Modifier, onTouch: () -> Unit) {
    val text = stringResource(if (green) R.string.duel_now else R.string.duel_wait)
    Surface(
        modifier
            .fillMaxWidth()
            .padding(4.dp)
            .semantics {
                onClick(name) {
                    onTouch()
                    true
                }
            }
            // Cuenta al apoyar el dedo, no al levantarlo.
            .pointerInput(green) { awaitEachGesture { awaitFirstDown().consume().also { onTouch() } } },
        CardShape,
        if (green) GoColor else WaitColor,
        Ink,
    ) {
        Box(Modifier.fillMaxSize(), Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(name, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
                Text(text, style = MaterialTheme.typography.displaySmall)
            }
        }
    }
}
