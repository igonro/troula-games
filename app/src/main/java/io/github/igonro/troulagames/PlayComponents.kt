package io.github.igonro.troulagames

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.io.Serializable
import kotlinx.coroutines.delay

/** Los temporizadores se detienen mientras se pregunta si salir de la partida. */
val LocalPaused = compositionLocalOf { false }

/** Mantiene la pantalla encendida y, con [playing], pide confirmación antes de salir. [content] recibe cómo salir. */
@Composable
fun LeaveGuard(playing: Boolean, onExit: () -> Unit, content: @Composable (leave: () -> Unit) -> Unit) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    BackHandler(playing) { leaving = true }
    CompositionLocalProvider(LocalPaused provides leaving) {
        content { if (playing) leaving = true else onExit() }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.leave_title)) },
            text = { Text(stringResource(R.string.leave_text)) },
            confirmButton = { TextButton(onExit) { Text(stringResource(R.string.leave_confirm)) } },
            dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.leave_cancel)) } },
        )
    }
}

/** Marco de las partidas: cabecera del juego, contenido que se desplaza y botones siempre a la vista. */
@Composable
fun PlayScreen(
    game: Game,
    playing: Boolean,
    onExit: () -> Unit,
    /** Fase de la partida. Al cambiar, el contenido vuelve arriba. */
    step: Any?,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = LeaveGuard(playing, onExit) { leave ->
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(Modifier.fillMaxWidth(), color = game.color, contentColor = Ink) {
            Row(
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BackButton(leave)
                Text(
                    stringResource(game.title),
                    Modifier.padding(start = 4.dp).semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(key(step) { rememberScrollState() })
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(16.dp),
            Arrangement.spacedBy(16.dp),
            content = content,
        )
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp),
            content = actions,
        )
    }
}

/** Segundos que quedan. Se reinicia al cambiar [key] y se detiene si la app pasa a segundo plano. */
@Composable
fun rememberTimer(key: Any, seconds: Int, onEnd: () -> Unit): Int {
    var left by rememberSaveable(key) { mutableIntStateOf(seconds) }
    val paused = LocalPaused.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnEnd by rememberUpdatedState(onEnd)
    LaunchedEffect(key, paused) {
        if (paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (left > 0) {
                delay(1000)
                left--
            }
            currentOnEnd()
        }
    }
    return left
}

/** Cuenta atrás visible, con avisos en los últimos segundos. */
@Composable
fun Countdown(key: Any, seconds: Int, effects: Effects, endSound: Boolean = true, onEnd: () -> Unit) {
    val left = rememberTimer(key, seconds) {
        if (endSound) effects.timeUp()
        onEnd()
    }
    LaunchedEffect(left) { if (left in 1..5) effects.tick() }
    val description = pluralStringResource(R.plurals.seconds_left, left, left)
    Text(
        "$left",
        Modifier.fillMaxWidth().semantics { contentDescription = description },
        color = if (left <= 5) MaterialTheme.colorScheme.error else LocalContentColor.current,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 48.sp, lineHeight = 52.sp),
    )
}

/** Texto principal de una pantalla de la partida. */
@Composable
fun Headline(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(top = 8.dp).semantics { heading() },
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.displaySmall,
    )
}

@Composable
fun Hint(text: String) {
    Text(
        text,
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
    )
}

/** Carta con una palabra grande, que encoge si no cabe. */
@Composable
fun WordCard(word: String, color: Color, contentColor: Color = Ink, details: @Composable ColumnScope.() -> Unit = {}) {
    Surface(Modifier.fillMaxWidth(), CardShape, color, contentColor) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Text(
                word,
                Modifier.padding(vertical = 8.dp),
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 40.sp, stepSize = 2.sp),
                textAlign = TextAlign.Center,
                maxLines = if (' ' in word) 3 else 1,
                style = MaterialTheme.typography.displaySmall,
            )
            details()
        }
    }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textDecoration: TextDecoration? = null,
) {
    // El color del texto se adapta al fondo, que a veces es el del juego.
    val colors = ButtonDefaults.outlinedButtonColors(contentColor = LocalContentColor.current)
    val border = BorderStroke(1.dp, LocalContentColor.current.copy(alpha = if (enabled) 0.4f else 0.15f))
    OutlinedButton(onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), enabled, CardShape, colors, border = border) {
        Text(text, textAlign = TextAlign.Center, textDecoration = textDecoration, style = MaterialTheme.typography.titleMedium)
    }
}

/** Botones del final de una partida. */
@Composable
fun EndActions(onAgain: () -> Unit, onExit: () -> Unit) {
    BigButton(stringResource(R.string.play_again), onAgain)
    SecondaryButton(stringResource(R.string.finish), onExit)
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        StepButton("−", stringResource(R.string.decrease, label), value > range.first) { onChange(value - 1) }
        Text(
            "$value",
            Modifier.widthIn(min = 36.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge,
        )
        StepButton("+", stringResource(R.string.increase, label), value < range.last) { onChange(value + 1) }
    }
}

@Composable
private fun StepButton(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, Modifier.semantics { contentDescription = description }, enabled) {
        Text(sign, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun <T> Choice(label: String, options: List<T>, selected: T, onSelect: (T) -> Unit, name: @Composable (T) -> String) {
    Column {
        Text(label, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(name(it)) }) }
        }
    }
}

@Composable
fun SecondsChoice(selected: Int, onSelect: (Int) -> Unit) {
    Choice(stringResource(R.string.turn_time), listOf(30, 60, 90), selected, onSelect) {
        stringResource(R.string.seconds, it)
    }
}

/** Los equipos se distinguen por su color, así no hay que escribir nombres. */
private val TeamColors = listOf(Color(0xFFFFCB3D), Color(0xFFFF7D6E), Color(0xFF3FD3A5), Color(0xFF63BDFF))
val TeamCounts = 2..TeamColors.size

@Composable
fun teamName(team: Int) = stringArrayResource(R.array.team_names)[team]

@Composable
fun TeamScores(scores: List<Int>) {
    val names = stringArrayResource(R.array.team_names)
    Scoreboard(scores.mapIndexed { team, score -> Score(names[team], score, TeamColors[team]) })
}

/** Quién ha ganado, o que hay empate. */
@Composable
fun TeamResult(scores: List<Int>) {
    val best = scores.max()
    val winner = scores.indexOf(best)
    Headline(if (scores.count { it == best } > 1) stringResource(R.string.tie) else stringResource(R.string.winner, teamName(winner)))
    TeamScores(scores)
}

class Score(val name: String, val points: Int, val color: Color? = null)

@Composable
fun Scoreboard(scores: List<Score>) {
    Panel {
        scores.sortedByDescending { it.points }.forEach {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (it.color != null) Box(Modifier.size(16.dp).background(it.color, CircleShape))
                Text(it.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("${it.points}", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

private fun Settings.playersIn(range: IntRange) = List(players.size.coerceIn(range)) { players.getOrElse(it) { "" } }

/** Nombres para la partida. Quien no lo haya escrito es «Jugador N». */
@Composable
fun playerNames(settings: Settings, range: IntRange) =
    settings.playersIn(range).mapIndexed { index, name -> name.trim().ifEmpty { stringResource(R.string.player_number, index + 1) } }

/** Cuántas personas juegan y, si se quiere, cómo se llaman. Se recuerda entre juegos. */
@Composable
fun PlayersPanel(settings: Settings, range: IntRange) {
    val names = settings.playersIn(range)
    var editing by rememberSaveable { mutableStateOf(false) }
    Panel {
        Stepper(stringResource(R.string.players), names.size, range) { count ->
            settings.changePlayers(List(count) { names.getOrElse(it) { "" } })
        }
        if (editing) {
            names.forEachIndexed { index, name ->
                OutlinedTextField(
                    name,
                    { value ->
                        val clean = value.replace("\n", "").take(MAX_NAME_LENGTH)
                        settings.changePlayers(names.mapIndexed { i, old -> if (i == index) clean else old })
                    },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.player_number, index + 1)) },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    singleLine = true,
                    shape = CardShape,
                )
            }
        } else {
            Text(playerNames(settings, range).joinToString(", "), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ editing = true }) { Text(stringResource(R.string.edit_names)) }
        }
    }
}

/** Pide pasar el móvil antes de enseñar algo secreto. */
@Composable
fun PassPhone(name: String) {
    Hint(stringResource(R.string.pass_phone))
    Headline(name)
    Hint(stringResource(R.string.pass_phone_secret))
}

enum class Outcome(@param:StringRes val label: Int, val points: Int) {
    HIT(R.string.outcome_hit, 1),
    PASS(R.string.outcome_pass, 0),
    FOUL(R.string.outcome_foul, -1),
}

/** Carta que ha salido en un turno. */
data class Played(val card: String, val outcome: Outcome) : Serializable

/** Cambia el resultado de una carta por el siguiente de [outcomes]. */
fun List<Played>.change(index: Int, outcomes: List<Outcome>) = mapIndexed { i, it ->
    if (i == index) it.copy(outcome = outcomes[(outcomes.indexOf(it.outcome) + 1) % outcomes.size]) else it
}

/** Cartas del turno. Al tocar una cambia su resultado, por si hubo un error al marcarla. */
@Composable
fun PlayedCards(played: List<Played>, onChange: (Int) -> Unit) {
    played.forEachIndexed { index, it ->
        Surface(
            { onChange(index) },
            Modifier.fillMaxWidth(),
            shape = CardShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cardTitle(it.card), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(it.outcome.label),
                    color = when (it.outcome) {
                        Outcome.HIT -> MaterialTheme.colorScheme.primary
                        Outcome.PASS -> MaterialTheme.colorScheme.onSurfaceVariant
                        Outcome.FOUL -> MaterialTheme.colorScheme.error
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** Temas de los que salen las palabras. Sin ninguno elegido, valen todos. */
@Composable
fun ThemesChoice(decks: Decks, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    Column {
        Text(stringResource(R.string.themes), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected.isEmpty(), { onChange(emptySet()) }, { Text(stringResource(R.string.filter_all)) })
            decks.sections(R.raw.temas).keys.forEach { theme ->
                FilterChip(theme in selected, { onChange(if (theme in selected) selected - theme else selected + theme) }, { Text(theme) })
            }
        }
    }
}
