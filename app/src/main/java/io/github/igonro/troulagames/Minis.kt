package io.github.igonro.troulagames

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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

const val MINI_SECONDS = 45
private const val DRAW_SECONDS = 60
const val BOMB_COINS = 2
const val GROUP_COINS = 3
const val IMPOSTOR_COINS = 5
private const val DRAW_COINS = 2
const val GUESSER_COINS = 3
private const val QUIZ_COINS = 2
const val BOARD_QUESTIONS = 3
private val ReadyMs = 2_000L..6_000L

/** Minijuego del Modo Esmorga en un solo móvil. */
class MiniPlay(
    val party: Party,
    val names: List<String>,
    /** Quien ha caído en la casilla. */
    val active: Int,
    val teams: Boolean,
    val onExit: () -> Unit,
    private val onResult: (List<Int>) -> Unit,
) {
    /** Termina con las monedas que se lleva cada persona. */
    fun finish(coins: (player: Int) -> Int) = onResult(names.indices.map(coins))
}

/**
 * Versión corta de un juego. [help] explica qué hay que hacer y cuánto se gana, y [teamHelp], lo mismo si se juega por
 * equipos. Los que consisten en ayudar a otra persona necesitan tres, porque siendo dos solo se ayudaría al rival. Con
 * [byTeams] a falso no salen por equipos, porque habría que ayudar al contrario o ir contra el compañero.
 */
class Mini(@param:StringRes private val help: Int, val minPlayers: Int = 2, @param:StringRes private val teamHelp: Int = help, val byTeams: Boolean = true) {
    fun help(teams: Boolean) = if (teams) teamHelp else help
}

/** Los juegos que se pueden meter en el tablero cuando hay un solo móvil. */
val OnePhoneMinis = mapOf(
    Game.PALABRAS to Mini(R.string.mini_palabras, 3, R.string.mini_team_palabras),
    Game.IMPOSTOR to Mini(R.string.mini_impostor, 3, byTeams = false),
    Game.RONDAS to Mini(R.string.mini_rondas, 3, R.string.mini_team_rondas),
    Game.FRENTE to Mini(R.string.mini_frente, 3, R.string.mini_team_frente),
    Game.SINTONIA to Mini(R.string.mini_sintonia, 3, R.string.mini_team_sintonia),
    Game.BOMBA to Mini(R.string.mini_bomba),
    Game.ARTISTA to Mini(R.string.mini_artista, 4, byTeams = false),
    Game.PREGUNTAS to Mini(R.string.mini_spoken_preguntas),
    Game.PISTA to Mini(R.string.mini_pista, 3, byTeams = false),
    Game.DIBUJA to Mini(R.string.mini_dibuja, 3, R.string.mini_team_dibuja),
    Game.PREFIERES to Mini(R.string.mini_prefieres),
)

@Composable
fun MiniGame(game: Game, mini: MiniPlay) {
    val decks = mini.party.decks
    when (game) {
        Game.PALABRAS, Game.RONDAS, Game.DIBUJA -> RaceMini(game, mini)
        Game.FRENTE -> FrenteMini(mini)
        Game.SINTONIA -> SintoniaMini(mini)
        Game.BOMBA -> BombaMini(mini)
        Game.PREFIERES -> PrefieresMini(mini)
        Game.PREGUNTAS -> QuizMini(mini)
        Game.IMPOSTOR -> ImpostorGame(
            mini.party,
            mini.onExit,
            start = rememberSaveable { dealImpostor(mini.names, ImpostorOptions(), decks).copy(singleVote = true) },
            onEnd = { end -> mini.finish { player -> hiddenCoins(end.roles[player] != ImpostorRole.INNOCENT, end.groupWins) } },
        )
        Game.ARTISTA -> ArtistaGame(
            mini.party,
            mini.onExit,
            start = rememberSaveable { dealArtista(mini.names, ArtistaOptions(laps = 1), decks) },
            onEnd = { end -> mini.finish { player -> hiddenCoins(player in end.fakes, !end.fakesWin) } },
        )
        Game.PISTA -> PistaGame(
            mini.party,
            mini.onExit,
            // La ronda decide quién adivina.
            start = rememberSaveable { Pista(mini.names, mini.active + 1, mini.active) },
            onEnd = { end -> mini.finish { player -> clueCoins(player == mini.active, end.lastHit) } },
        )
        else -> error("$game no está en el tablero")
    }
}

/** En los juegos con alguien que finge, gana el grupo o gana esa persona. */
fun hiddenCoins(isHidden: Boolean, groupWins: Boolean) = when {
    isHidden == groupWins -> 0
    isHidden -> IMPOSTOR_COINS
    else -> GROUP_COINS
}

fun clueCoins(isGuesser: Boolean, hit: Boolean) = if (!hit) 0 else if (isGuesser) GUESSER_COINS else 1

@Composable
fun MiniScreen(
    game: Game,
    mini: MiniPlay,
    step: Any?,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = PlayScreen(game, playing = true, mini.onExit, step, actions = actions, content = content)

/** Una persona explica, imita o dibuja, y cobra igual que quien lo adivine. Por equipos solo adivina el suyo. */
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

    var card by rememberSaveable { mutableStateOf(draw()) }
    /** Quién ha acertado cada palabra. */
    var hits by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var strokes by rememberSaveable { mutableStateOf(emptyList<PenStroke>()) }
    var pen by rememberSaveable { mutableIntStateOf(0) }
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
                hits = hits + player
                next()
            }
            if (mini.teams) {
                BigButton(stringResource(R.string.mini_team_hit), { hit(mini.active) })
            } else {
                Hint(stringResource(R.string.mini_who_guessed))
                Names(mini.names, mini.active, ::hit)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ hits = hits.dropLast(1) }, Modifier.weight(1f), enabled = hits.isNotEmpty()) {
                    Text(stringResource(R.string.mini_undo_hit, hits.size))
                }
                TextButton({
                    effects.pass()
                    next()
                }, Modifier.weight(1f)) { Text(stringResource(R.string.pass)) }
            }
        },
    ) {
        Countdown("race", if (draws) DRAW_SECONDS else MINI_SECONDS, effects) {
            val each = if (draws) DRAW_COINS else 1
            mini.finish { player -> each * if (player == mini.active) hits.size else hits.count { it == player } }
        }
        when {
            game == Game.PALABRAS -> PalabrasCard(card)
            draws && hidden -> {
                DrawingPad(strokes, pen = pen, onStroke = { strokes = strokes + it })
                PenPicker(pen) { pen = it }
            }
            else -> {
                WordCard(card, game.color)
                Hint(stringResource(if (draws) R.string.pass_phone_secret else R.string.mini_mime))
            }
        }
    }
}

fun drawMime(decks: Decks) = cardTitle(decks.draw("temas", decks.themed(MimeThemes)))

/** Lo que se puede contar con gestos. */
private val MimeThemes = setOf("Animales", "Objetos", "Profesiones", "Deportes y juegos", "Transporte", "Acciones")

/** Botones con el resto de personas, dos por fila. */
@Composable
fun Names(names: List<String>, except: Int, onClick: (Int) -> Unit) {
    names.indices.filter { it != except }.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { BigButton(names[it], { onClick(it) }, Modifier.weight(1f)) }
        }
    }
}

/** Quien ha caído predice en secreto qué elegirá la mayoría o, si solo son dos, la otra persona. */
@Composable
private fun PrefieresMini(mini: MiniPlay) {
    val decks = mini.party.decks

    fun draw() = decks.draw("dilemas", decks.cards(R.raw.dilemas))

    var card by rememberSaveable { mutableStateOf(draw()) }
    var bet by rememberSaveable { mutableIntStateOf(-1) }
    // La apuesta no se ve hasta que se ha votado. Si no, los demás podrían llevarle la contraria.
    var shown by rememberSaveable { mutableStateOf(false) }
    val name = mini.names[mini.active]
    val rival = mini.names.filterIndexed { player, _ -> player != mini.active }.singleOrNull()
    MiniScreen(
        Game.PREFIERES,
        mini,
        step = listOf(bet, shown),
        actions = {
            when {
                bet < 0 -> SecondaryButton(stringResource(R.string.prefieres_next), { card = draw() })
                !shown -> BigButton(stringResource(R.string.mini_prefieres_show, name), { shown = true })
                else -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        stringResource(R.string.mini_prefieres_wrong),
                        { mini.finish { if (it == mini.active) 0 else 1 } },
                        Modifier.weight(1f),
                    )
                    BigButton(
                        stringResource(R.string.mini_prefieres_right),
                        { mini.finish { if (it == mini.active) GUESSER_COINS else 0 } },
                        Modifier.weight(1f),
                    )
                }
            }
        },
    ) {
        when {
            bet < 0 -> {
                Hint(prefieresBet(name, rival))
                Hint(stringResource(R.string.mini_prefieres_hide))
            }
            shown -> Unit
            rival != null -> Hint(stringResource(R.string.mini_prefieres_answer, rival))
            else -> Hint(stringResource(R.string.mini_prefieres_vote))
        }
        listOf(cardTitle(card), card.substringAfter(':').trim()).forEachIndexed { option, text ->
            if (option == 1) Hint(stringResource(R.string.prefieres_or))
            PrefieresOption(text, if (bet == option && shown) Mark.CHOSEN else Mark.NONE, enabled = bet < 0, onClick = { bet = option }) {
                if (shown && bet == option) Text(stringResource(R.string.mini_prefieres_says, name), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Lo que tiene que adivinar [name]. Hay [rival] si solo juegan dos personas. */
@Composable
fun prefieresBet(name: String, rival: String?) =
    stringResource(R.string.mini_prefieres_bet, name, rival ?: stringResource(R.string.mini_prefieres_majority))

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
                    BigButton(stringResource(R.string.duel_start), { started = true })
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
