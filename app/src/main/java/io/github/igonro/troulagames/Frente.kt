package io.github.igonro.troulagames

import android.content.Context
import android.content.pm.ActivityInfo
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val HitColor = Color(0xFF3FD3A5)
private val PassColor = Color(0xFFFF7D6E)
private const val SECONDS_TO_PREPARE = 4

private enum class FrenteStyle(@param:StringRes val label: Int, @param:StringRes val help: Int) {
    ANY(R.string.frente_any, R.string.frente_any_help),
    DESCRIBE(R.string.frente_describe, R.string.frente_describe_help),
    MIME(R.string.frente_mime, R.string.frente_mime_help),
    SOUNDS(R.string.frente_sounds, R.string.frente_sounds_help),
}

/**
 * Convierte la inclinación del móvil en aciertos y pases. Recibe la gravedad en el eje perpendicular a la pantalla:
 * unos -10 si mira al suelo, 10 si mira al techo y 0 en la frente. Hasta volver a la frente no cuenta otra vez.
 */
class TiltDetector {
    var ready = false
        private set

    fun update(z: Float): Outcome? {
        if (!ready) {
            ready = z in -3.5f..3.5f
            return null
        }
        val outcome = when {
            z < -6.5f -> Outcome.HIT
            z > 6.5f -> Outcome.PASS
            else -> return null
        }
        ready = false
        return outcome
    }
}

@Composable
fun FrenteGame(party: Party, onExit: () -> Unit) {
    val sensors = rememberSensors()
    val accelerometer = remember { sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    var state by rememberSaveable { mutableStateOf<TeamTurns?>(null) }
    var preparing by rememberSaveable { mutableStateOf(false) }
    var style by rememberSaveable { mutableStateOf(FrenteStyle.ANY) }
    var themes by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var teams by rememberSaveable { mutableIntStateOf(1) }
    var rounds by rememberSaveable { mutableIntStateOf(3) }
    var seconds by rememberSaveable { mutableIntStateOf(60) }
    var tilt by rememberSaveable { mutableStateOf(accelerometer != null) }

    fun draw() = cardTitle(party.decks.draw("temas", party.decks.themed(themes)))

    val current = state
    if (current?.phase == TeamTurns.Phase.PLAY) {
        LeaveGuard(playing = true, onExit) {
            Landscape()
            if (preparing) {
                Prepare(current.turn, party.effects, tilt) { preparing = false }
            } else {
                FrenteTurn(
                    current,
                    party.effects,
                    sensors,
                    accelerometer.takeIf { tilt },
                    onOutcome = {
                        if (it == Outcome.HIT) party.effects.hit() else party.effects.pass()
                        state = state?.resolve(it, draw())
                    },
                    onTimeUp = { state = state?.timeUp() },
                )
            }
        }
        return
    }

    PlayScreen(
        Game.FRENTE,
        playing = current != null && current.phase != TeamTurns.Phase.END,
        onExit,
        step = current?.phase,
        team = current?.takeIf { it.phase == TeamTurns.Phase.SUMMARY && it.scores.size > 1 }?.team,
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.play), { state = TeamTurns(seconds, rounds, List(teams) { 0 }) }, enabled = seconds in TurnSeconds)
                TeamTurns.Phase.SUMMARY -> BigButton(
                    stringResource(if (current.isLastTurn) R.string.see_result else R.string.next_turn),
                    { state = current.endTurn() },
                )
                TeamTurns.Phase.END -> EndActions({ state = null }, onExit)
                else -> BigButton(stringResource(R.string.start_turn), {
                    preparing = true
                    state = current.start(draw())
                })
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                Panel {
                    Choice(stringResource(R.string.frente_style), FrenteStyle.entries, style, { style = it }) { stringResource(it.label) }
                    ThemesChoice(party.decks, themes) { themes = it }
                }
                Panel {
                    Stepper(stringResource(R.string.teams), teams, 1..TeamCounts.last) { teams = it }
                    if (teams == 1) Text(stringResource(R.string.cooperative), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Stepper(stringResource(R.string.rounds), rounds, 1..10) { rounds = it }
                    SecondsChoice(seconds) { seconds = it }
                    if (accelerometer != null) Toggle(stringResource(R.string.frente_tilt), tilt) { tilt = it }
                }
            }
            TeamTurns.Phase.SUMMARY -> {
                Headline(pluralStringResource(R.plurals.points, current.turnPoints, current.turnPoints))
                Hint(stringResource(R.string.summary_hint))
                PlayedCards(current.played) { state = current.correct(it, listOf(Outcome.HIT, Outcome.PASS)) }
            }
            TeamTurns.Phase.END -> if (current.scores.size > 1) {
                TeamResult(current.scores)
            } else {
                Headline(pluralStringResource(R.plurals.hits, current.scores[0], current.scores[0]))
                Hint(stringResource(R.string.cooperative_end))
            }
            else -> {
                if (current.scores.size > 1) NextTeam(current.team) else Headline(stringResource(R.string.your_turn))
                Hint(stringResource(R.string.round_of, current.round, current.rounds))
                Panel {
                    Text(stringResource(style.help))
                    Text(stringResource(if (tilt) R.string.frente_tilt_help else R.string.frente_buttons_help))
                }
                if (current.scores.size > 1) TeamScores(current.scores)
            }
        }
    }
}

/** Un solo turno de En la frente para el Modo Esmorga. */
@Composable
fun FrenteMini(mini: MiniPlay) {
    val effects = mini.party.effects
    val sensors = rememberSensors()
    val accelerometer = remember { sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }

    fun draw() = cardTitle(mini.party.decks.draw("temas", mini.party.decks.cards(R.raw.temas)))

    var state by rememberSaveable { mutableStateOf(TeamTurns(MINI_SECONDS, 1, listOf(0)).start(draw())) }
    var preparing by rememberSaveable { mutableStateOf(true) }
    if (state.phase == TeamTurns.Phase.PLAY) {
        LeaveGuard(playing = true, mini.onExit) {
            Landscape()
            if (preparing) {
                Prepare(0, effects, accelerometer != null) { preparing = false }
            } else {
                FrenteTurn(state, effects, sensors, accelerometer, onOutcome = {
                    if (it == Outcome.HIT) effects.hit() else effects.pass()
                    state = state.resolve(it, draw())
                }, onTimeUp = { state = state.timeUp() })
            }
        }
        return
    }
    MiniScreen(
        Game.FRENTE,
        mini,
        step = state.phase,
        actions = { BigButton(stringResource(R.string.next), { mini.finish { if (it == mini.active) state.turnPoints else 0 } }) },
    ) {
        Headline(pluralStringResource(R.plurals.points, state.turnPoints, state.turnPoints))
        Hint(stringResource(R.string.summary_hint))
        PlayedCards(state.played) { state = state.correct(it, listOf(Outcome.HIT, Outcome.PASS)) }
    }
}

@Composable
private fun rememberSensors(): SensorManager {
    val context = LocalContext.current
    return remember { context.getSystemService(Context.SENSOR_SERVICE) as SensorManager }
}

@Composable
private fun Landscape() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        onDispose { activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED }
    }
}

@Composable
private fun Prepare(turn: Int, effects: Effects, tilt: Boolean, onReady: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = Game.FRENTE.color, contentColor = Ink) {
        Column(
            Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp),
            Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            Headline(stringResource(if (tilt) R.string.frente_prepare else R.string.frente_prepare_buttons))
            Countdown("prepare$turn", SECONDS_TO_PREPARE, effects, endSound = false, onEnd = onReady)
        }
    }
}

@Composable
private fun FrenteTurn(
    game: TeamTurns,
    effects: Effects,
    sensors: SensorManager,
    accelerometer: Sensor?,
    onOutcome: (Outcome) -> Unit,
    onTimeUp: () -> Unit,
) {
    // Mientras el móvil sigue inclinado se ve el resultado en vez de la siguiente palabra.
    var marked by remember { mutableStateOf<Outcome?>(null) }
    val paused = LocalPaused.current
    val currentOnOutcome by rememberUpdatedState(onOutcome)
    if (accelerometer != null && !paused) {
        DisposableEffect(accelerometer) {
            val detector = TiltDetector()
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    val outcome = detector.update(event.values[2])
                    if (outcome != null) {
                        marked = outcome
                        currentOnOutcome(outcome)
                    } else if (detector.ready) {
                        marked = null
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
            }
            sensors.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
            onDispose { sensors.unregisterListener(listener) }
        }
    }

    val color = when (marked) {
        null -> Game.FRENTE.color
        Outcome.HIT -> HitColor
        else -> PassColor
    }
    Surface(Modifier.fillMaxSize(), color = color, contentColor = Ink) {
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp)) {
            if (game.scores.size > 1) Text(teamName(game.team), style = MaterialTheme.typography.titleMedium)
            Countdown(game.turn, game.seconds, effects, onEnd = onTimeUp)
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                val text = when (marked) {
                    null -> game.card
                    Outcome.HIT -> stringResource(R.string.hit)
                    else -> stringResource(R.string.pass)
                }
                Text(
                    text,
                    autoSize = TextAutoSize.StepBased(minFontSize = 24.sp, maxFontSize = 88.sp, stepSize = 4.sp),
                    textAlign = TextAlign.Center,
                    maxLines = if (' ' in text) 3 else 1,
                    // Sin la altura de línea del estilo, que es fija y no crece con la letra.
                    style = MaterialTheme.typography.displaySmall.copy(lineHeight = 1.1.em),
                )
            }
            if (accelerometer == null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(stringResource(R.string.pass), { onOutcome(Outcome.PASS) }, Modifier.weight(1f))
                    BigButton(stringResource(R.string.hit), { onOutcome(Outcome.HIT) }, Modifier.weight(1f))
                }
            }
        }
    }
}
