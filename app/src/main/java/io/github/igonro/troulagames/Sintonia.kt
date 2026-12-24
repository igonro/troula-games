package io.github.igonro.troulagames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.io.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** Distancia máxima al objetivo, sobre 100, y los puntos que da. */
private val Zones = listOf(3 to 4, 8 to 3, 14 to 2)
private val ZoneColors = listOf(Color(0xFFFF7D6E), Color(0xFFFFCB3D), Color(0xFF63BDFF))

fun zonePoints(guess: Int, target: Int) = Zones.firstOrNull { (distance, _) -> abs(guess - target) <= distance }?.second ?: 0

/** Distancia y color de cada zona, de dentro hacia fuera. */
val SintoniaZones = Zones.zip(ZoneColors) { (distance, _), color -> distance to color }

data class Sintonia(
    val rounds: Int,
    /** Un solo marcador si se juega en cooperativo. */
    val scores: List<Int>,
    val turn: Int = 0,
    val phase: Phase = Phase.READY,
    val scale: String = "",
    val target: Int = 50,
    val guess: Int = 50,
    /** Si el equipo rival cree que el objetivo está más a la derecha. */
    val betRight: Boolean? = null,
) : Serializable {
    enum class Phase { READY, CLUE, GUESS, BET, REVEAL, END }

    val teams get() = scores.size
    val team get() = turn % teams
    val rival get() = (turn + 1) % teams
    val round get() = turn / teams + 1
    val isLastTurn get() = turn == rounds * teams - 1
    val points get() = zonePoints(guess, target)
    val rivalPoints get() = if (betRight != null && target != guess && betRight == target > guess) 1 else 0

    fun clue(scale: String, target: Int) = copy(phase = Phase.CLUE, scale = scale, target = target, guess = 50, betRight = null)

    fun lockGuess() = copy(phase = if (teams > 1) Phase.BET else Phase.REVEAL)

    fun bet(right: Boolean) = copy(phase = Phase.REVEAL, betRight = right)

    fun endTurn() = copy(
        scores = scores.mapIndexed { i, score ->
            score + when {
                i == team -> points
                i == rival -> rivalPoints
                else -> 0
            }
        },
        turn = if (isLastTurn) turn else turn + 1,
        phase = if (isLastTurn) Phase.END else Phase.READY,
    )
}

@Composable
fun SintoniaGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Sintonia?>(null) }
    var teams by rememberSaveable { mutableIntStateOf(1) }
    var rounds by rememberSaveable { mutableIntStateOf(5) }

    fun newClue(game: Sintonia) = game.clue(party.decks.draw("escalas", party.decks.cards(R.raw.escalas)), (5..95).random())

    val current = state
    PlayScreen(
        Game.SINTONIA,
        playing = current != null && current.phase != Sintonia.Phase.END,
        onExit,
        step = current?.phase,
        team = current?.takeIf { it.teams > 1 }?.run {
            when (phase) {
                Sintonia.Phase.CLUE, Sintonia.Phase.GUESS, Sintonia.Phase.REVEAL -> team
                Sintonia.Phase.BET -> rival
                else -> null
            }
        },
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.start_match), { state = Sintonia(rounds, List(teams) { 0 }) })
                Sintonia.Phase.READY -> {
                    if (current.rounds == FREE_ROUNDS && current.turn > 0 && current.team == 0) {
                        SecondaryButton(stringResource(R.string.end_match), { state = current.copy(phase = Sintonia.Phase.END) })
                    }
                    BigButton(stringResource(R.string.sintonia_see_target), { state = newClue(current) })
                }
                Sintonia.Phase.CLUE -> {
                    SecondaryButton(stringResource(R.string.sintonia_change), { state = newClue(current) })
                    BigButton(stringResource(R.string.hide), { state = current.copy(phase = Sintonia.Phase.GUESS) })
                }
                Sintonia.Phase.GUESS -> BigButton(stringResource(R.string.sintonia_lock), {
                    val next = current.lockGuess()
                    if (next.phase == Sintonia.Phase.REVEAL) party.playPoints(next.points)
                    state = next
                })
                Sintonia.Phase.BET -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(false to R.string.sintonia_left, true to R.string.sintonia_right).forEach { (right, label) ->
                        BigButton(stringResource(label), {
                            party.playPoints(current.points)
                            state = current.bet(right)
                        }, Modifier.weight(1f))
                    }
                }
                Sintonia.Phase.REVEAL -> BigButton(
                    stringResource(if (current.isLastTurn) R.string.see_result else R.string.next_turn),
                    { state = current.endTurn() },
                )
                Sintonia.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> Panel {
                TeamsStepper(teams, 1..TeamCounts.last) {
                    teams = it
                    // En cooperativo se juega contra una puntuación máxima, así que hace falta un final.
                    if (it == 1 && rounds == FREE_ROUNDS) rounds = 5
                }
                if (teams == 1) Stepper(stringResource(R.string.rounds), rounds, 1..10) { rounds = it } else RoundsChoice(rounds, 1..10, 3) { rounds = it }
            }
            Sintonia.Phase.READY -> {
                if (current.teams > 1) NextTeam(current.team) else Headline(stringResource(R.string.your_turn))
                RoundHint(current.round, current.rounds)
                Hint(stringResource(R.string.sintonia_ready))
                if (current.teams > 1) {
                    TeamScores(current.scores)
                } else {
                    Hint(pluralStringResource(R.plurals.points, current.scores[0], current.scores[0]))
                }
            }
            Sintonia.Phase.CLUE -> {
                Dial(current, showTarget = true, needle = false)
                Hint(stringResource(R.string.sintonia_clue))
            }
            Sintonia.Phase.GUESS -> {
                Dial(current, showTarget = false) { state = current.copy(guess = it) }
                Hint(stringResource(R.string.sintonia_guess))
            }
            Sintonia.Phase.BET -> {
                Dial(current, showTarget = false)
                Headline(teamName(current.rival))
                Hint(stringResource(R.string.sintonia_bet))
            }
            Sintonia.Phase.REVEAL -> {
                Dial(current, showTarget = true)
                Headline(pluralStringResource(R.plurals.points, current.points, current.points), pop = "dial${current.round}-${current.team}")
                Hint(stringResource(R.string.sintonia_zones))
                if (current.rivalPoints > 0) Hint(stringResource(R.string.sintonia_rival_point, teamInText(current.rival)))
            }
            Sintonia.Phase.END -> if (current.teams > 1) {
                TeamResult(current.scores)
            } else {
                Cheer()
                Headline(pluralStringResource(R.plurals.points, current.scores[0], current.scores[0]))
                Hint(stringResource(R.string.sintonia_max, current.rounds * Zones.first().second))
                Hint(stringResource(R.string.cooperative_end))
            }
        }
    }
}

/** Un solo turno de Sintonía para el Modo Esmorga. */
@Composable
fun SintoniaMini(mini: MiniPlay) {
    fun newClue(game: Sintonia) = game.clue(mini.party.decks.draw("escalas", mini.party.decks.cards(R.raw.escalas)), (5..95).random())

    var state by rememberSaveable { mutableStateOf(newClue(Sintonia(1, listOf(0)))) }
    MiniScreen(
        Game.SINTONIA,
        mini,
        step = state.phase,
        actions = {
            when (state.phase) {
                Sintonia.Phase.CLUE -> {
                    SecondaryButton(stringResource(R.string.sintonia_change), { state = newClue(state) })
                    BigButton(stringResource(R.string.hide), { state = state.copy(phase = Sintonia.Phase.GUESS) })
                }
                Sintonia.Phase.GUESS -> BigButton(stringResource(R.string.sintonia_lock), {
                    state = state.lockGuess()
                    mini.party.playPoints(state.points)
                })
                else -> BigButton(stringResource(R.string.next), {
                    mini.finish { if (it == mini.active) state.points else 0 }
                })
            }
        },
    ) {
        Dial(
            state,
            showTarget = state.phase != Sintonia.Phase.GUESS,
            needle = state.phase != Sintonia.Phase.CLUE,
            onMove = if (state.phase == Sintonia.Phase.GUESS) ({ state = state.copy(guess = it) }) else null,
        )
        when (state.phase) {
            Sintonia.Phase.CLUE -> Hint(stringResource(R.string.sintonia_clue))
            Sintonia.Phase.GUESS -> Hint(stringResource(R.string.sintonia_guess))
            else -> Headline(pluralStringResource(R.plurals.points, state.points, state.points))
        }
    }
}

private fun Party.playPoints(points: Int) = if (points > 0) effects.hit() else effects.foul()

/** Escala en semicírculo, de 0 a la izquierda a 100 a la derecha. Con [onMove] se puede arrastrar la aguja. */
@Composable
fun Dial(
    game: Sintonia,
    showTarget: Boolean,
    needle: Boolean = true,
    /** Agujas de más, para enseñar las de todas las personas. */
    others: List<Int> = emptyList(),
    onMove: ((Int) -> Unit)? = null,
) {
    val currentOnMove by rememberUpdatedState(onMove)
    val description = stringResource(R.string.sintonia_dial)
    // Las zonas se abren una vez al descubrirlas, como si se levantara la tapa.
    val reduced = LocalReducedMotion.current
    val open = remember(showTarget, game.target) { Animatable(if (showTarget && !reduced) 0f else 1f) }
    LaunchedEffect(showTarget, game.target) { open.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    val drag = if (onMove == null) {
        Modifier
    } else {
        Modifier
            .semantics {
                contentDescription = description
                progressBarRangeInfo = ProgressBarRangeInfo(game.guess.toFloat(), 0f..100f)
                setProgress {
                    onMove(it.roundToInt().coerceIn(0, 100))
                    true
                }
            }
            .pointerInput(Unit) {
                fun move(position: Offset) {
                    currentOnMove?.invoke(dialValue(position.x - size.width / 2f, size.height - position.y))
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    move(down.position)
                    drag(down.id) {
                        it.consume()
                        move(it.position)
                    }
                }
            }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Un aparato de verdad: esfera de papel con marcas, borde oscuro y una aguja roja con su eje.
        Canvas(Modifier.fillMaxWidth().aspectRatio(2f).then(drag)) {
            val center = Offset(size.width / 2, size.height)
            val rim = 10.dp.toPx()
            sector(0f, 100f, DialRim)
            sector(0f, 100f, CardPaper, inset = rim)
            if (showTarget) {
                Zones.zip(ZoneColors).asReversed().forEach { (zone, color) ->
                    val half = zone.first * open.value
                    sector((game.target - half).coerceAtLeast(0f), (game.target + half).coerceAtMost(100f), color, inset = rim)
                }
            }
            for (value in 0..100 step 5) {
                val angle = PI * (1 - value / 100.0)
                val direction = Offset(cos(angle).toFloat(), -sin(angle).toFloat())
                val outer = size.height - rim
                val length = if (value % 25 == 0) 16.dp.toPx() else 8.dp.toPx()
                drawLine(DialRim.copy(alpha = 0.55f), center + direction * outer, center + direction * (outer - length), 2.dp.toPx(), StrokeCap.Round)
            }
            (if (needle) others + game.guess else others).forEachIndexed { index, value ->
                val angle = PI * (1 - value / 100.0)
                val tip = center + Offset(cos(angle).toFloat(), -sin(angle).toFloat()) * (size.height * 0.9f)
                // Las agujas de los demás, más finas; la de quien mueve, roja.
                val main = needle && index == others.size
                drawLine(Color.Black.copy(alpha = 0.18f), center + Offset(3f, 3f), tip + Offset(3f, 3f), 7.dp.toPx(), StrokeCap.Round)
                drawLine(if (main) NeedleRed else DialRim, center, tip, if (main) 7.dp.toPx() else 4.dp.toPx(), StrokeCap.Round)
            }
            drawCircle(DialRim, 20.dp.toPx(), center)
            drawCircle(Color(0xFF8E87A8), 12.dp.toPx(), center)
            drawCircle(Color.White.copy(alpha = 0.5f), 5.dp.toPx(), center + Offset(-4.dp.toPx(), -4.dp.toPx()))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(cardTitle(game.scale), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text(
                cardDetails(game.scale).first(),
                Modifier.weight(1f),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.titleLarge,
            )
        }
    }
}

/** Valor de la escala al que apunta un punto. [x] e [y] se miden desde el centro, con [y] hacia arriba. */
fun dialValue(x: Float, y: Float): Int {
    val angle = atan2(y.coerceAtLeast(0f), x)
    return ((1 - angle / PI) * 100).roundToInt()
}

private val DialRim = Color(0xFF2B2440)
private val NeedleRed = Color(0xFFD9433B)

private fun DrawScope.sector(from: Float, to: Float, color: Color, inset: Float = 0f) = drawArc(
    color,
    startAngle = 180 + from * 1.8f,
    sweepAngle = (to - from) * 1.8f,
    useCenter = true,
    topLeft = Offset(inset, inset),
    size = Size(size.width - 2 * inset, size.height * 2 - 2 * inset),
)
