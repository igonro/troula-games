package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.Serializable
import kotlin.random.Random

private const val COLUMNS = 4
private const val BOARD = 20
private const val CODE_LENGTH = 4

enum class CodeColor(val color: Color, val contentColor: Color, @param:StringRes val label: Int) {
    RED(TeamRed, Ink, R.string.codigo_red),
    BLUE(TeamBlue, Ink, R.string.codigo_blue),
    NEUTRAL(Color(0xFFE6D9B8), Ink, R.string.codigo_neutral),
    TRAP(Color(0xFF1B1240), Color.White, R.string.codigo_trap),
    ;

    /** Para usarlo en mitad de una frase. */
    val nameInText @Composable get() = stringResource(label).lowercase()

    val rival get() = if (this == RED) BLUE else RED
}

/** El código decide la clave, así que otro móvil puede mostrarla sin conectarse con solo escribirlo. */
data class CodeKey(val starts: CodeColor, val colors: List<CodeColor>) : Serializable

fun codeKey(code: Int): CodeKey {
    val random = Random(code)
    val starts = if (random.nextBoolean()) CodeColor.RED else CodeColor.BLUE
    // Quien empieza tiene una palabra más.
    val colors = List(8) { starts } + List(7) { starts.rival } + List(4) { CodeColor.NEUTRAL } + CodeColor.TRAP
    return CodeKey(starts, colors.shuffled(random))
}

data class Codigo(
    val code: Int,
    val words: List<String>,
    /** Los guías miran la clave en otro móvil. */
    val keyElsewhere: Boolean,
    val key: CodeKey = codeKey(code),
    val team: CodeColor = key.starts,
    val phase: Phase = Phase.PASS,
    val open: Set<Int> = emptySet(),
    val selected: Int? = null,
    val guessesLeft: Int = 0,
    val winner: CodeColor? = null,
    /** Última palabra que se ha descubierto con la pista actual. */
    val opened: Int? = null,
) : Serializable {
    enum class Phase { PASS, CLUE, GUESS, END }

    fun left(team: CodeColor) = key.colors.indices.count { key.colors[it] == team && it !in open }

    /** Se puede intentar una palabra más de las que indica la pista. */
    fun clue(number: Int) = copy(phase = Phase.GUESS, guessesLeft = number + 1, opened = null)

    fun select(word: Int) = copy(selected = if (selected == word) null else word)

    fun reveal(): Codigo {
        val word = selected ?: return this
        val next = copy(open = open + word, selected = null, guessesLeft = guessesLeft - 1, opened = word)
        val color = key.colors[word]
        return when {
            color == CodeColor.TRAP -> next.copy(phase = Phase.END, winner = team.rival)
            next.left(team) == 0 -> next.copy(phase = Phase.END, winner = team)
            next.left(team.rival) == 0 -> next.copy(phase = Phase.END, winner = team.rival)
            color != team || next.guessesLeft == 0 -> next.endTurn()
            else -> next
        }
    }

    fun endTurn() = copy(team = team.rival, phase = Phase.PASS, selected = null, guessesLeft = 0)
}

fun codeWords(decks: Decks) = decks.draw("codigo", decks.cards(R.raw.codigo), BOARD).map(::cardTitle)

@Composable
fun CodigoGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Codigo?>(null) }
    var keyElsewhere by rememberSaveable { mutableStateOf(false) }
    var viewingKey by rememberSaveable { mutableStateOf(false) }
    var typedCode by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableIntStateOf(1) }

    fun start() {
        state = Codigo((1000..9999).random(), codeWords(party.decks), keyElsewhere)
    }

    val current = state
    PlayScreen(
        Game.CODIGO,
        playing = current != null && current.phase != Codigo.Phase.END,
        onExit,
        step = current?.phase ?: viewingKey,
        look = if (current == null) "" else "felt",
        actions = {
            when (current?.phase) {
                null -> if (viewingKey) {
                    SecondaryButton(stringResource(R.string.codigo_close_key), {
                        viewingKey = false
                        typedCode = ""
                    })
                } else {
                    TextButton({ viewingKey = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.codigo_view_key)) }
                    BigButton(stringResource(R.string.start_match), ::start)
                }
                Codigo.Phase.PASS -> BigButton(stringResource(R.string.codigo_i_am_guide), {
                    number = 1
                    state = current.copy(phase = Codigo.Phase.CLUE)
                })
                Codigo.Phase.CLUE -> BigButton(stringResource(R.string.codigo_guess), { state = current.clue(number) })
                Codigo.Phase.GUESS -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(stringResource(R.string.codigo_end_turn), { state = current.endTurn() }, Modifier.weight(1f))
                    BigButton(stringResource(R.string.codigo_reveal), {
                        val color = current.selected?.let { current.key.colors[it] }
                        if (color == current.team) party.effects.hit() else party.effects.foul()
                        state = current.reveal()
                    }, Modifier.weight(1f), enabled = current.selected != null)
                }
                Codigo.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> if (viewingKey) {
                Hint(stringResource(R.string.codigo_view_key_help))
                OutlinedTextField(
                    typedCode,
                    { value -> typedCode = value.filter(Char::isDigit).take(CODE_LENGTH) },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.codigo_code)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = CardShape,
                )
                if (typedCode.length == CODE_LENGTH) {
                    val key = codeKey(typedCode.toInt())
                    CodeBoard(List(BOARD) { "" }) { key.colors[it] }
                    Hint(stringResource(R.string.codigo_starts, key.starts.nameInText))
                    CodeLegend()
                }
            } else {
                Panel {
                    Text(stringResource(R.string.codigo_setup))
                    Toggle(stringResource(R.string.codigo_elsewhere), keyElsewhere) { keyElsewhere = it }
                    if (keyElsewhere) {
                        Text(stringResource(R.string.codigo_elsewhere_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Codigo.Phase.PASS -> {
                current.opened?.let { OpenedWord(current.words[it], current.key.colors[it]) }
                CodeTurn(current.team, current.left(current.team))
                if (current.keyElsewhere) Hint(stringResource(R.string.codigo_code_is, current.code))
                Hint(stringResource(if (current.keyElsewhere) R.string.codigo_pass_elsewhere else R.string.codigo_pass))
                CodeBoard(current.words) { current.key.colors[it].takeIf { _ -> it in current.open } }
            }
            Codigo.Phase.CLUE -> {
                CodeTurn(current.team, current.left(current.team))
                if (current.keyElsewhere) Hint(stringResource(R.string.codigo_code_is, current.code))
                if (!current.keyElsewhere) {
                    CodeBoard(current.words, current.open) { current.key.colors[it] }
                    CodeLegend()
                }
                Panel { Stepper(stringResource(R.string.codigo_number), number, ClueNumbers) { number = it } }
                Hint(stringResource(R.string.codigo_clue))
            }
            Codigo.Phase.GUESS -> {
                current.opened?.let { OpenedWord(current.words[it], current.key.colors[it]) }
                CodeTurn(current.team, current.left(current.team))
                if (current.keyElsewhere) Hint(stringResource(R.string.codigo_code_is, current.code))
                Hint(pluralStringResource(R.plurals.codigo_guesses, current.guessesLeft, current.guessesLeft))
                CodeBoard(current.words, selected = current.selected, onSelect = { state = current.select(it) }) {
                    current.key.colors[it].takeIf { _ -> it in current.open }
                }
            }
            Codigo.Phase.END -> {
                Cheer()
                Headline(stringResource(R.string.codigo_winner, current.winner!!.nameInText))
                current.opened?.let { OpenedWord(current.words[it], current.key.colors[it]) }
                CodeBoard(current.words, current.open) { current.key.colors[it] }
                CodeLegend()
            }
        }
    }
}

/** De qué equipo es el turno y cuántas palabras le quedan. */
@Composable
fun CodeTurn(team: CodeColor, left: Int) {
    Surface(Modifier.fillMaxWidth(), CardShape, team.color, team.contentColor) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(team.label), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.codigo_left, left), style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** De quién era la última palabra que se ha descubierto. */
@Composable
fun OpenedWord(word: String, color: CodeColor) = Hint(
    when (color) {
        CodeColor.NEUTRAL -> stringResource(R.string.codigo_opened_neutral, word)
        CodeColor.TRAP -> stringResource(R.string.codigo_opened_trap, word)
        else -> stringResource(R.string.codigo_opened, word, color.nameInText)
    },
)

/** Tablero de palabras. [colorOf] devuelve null si el color de la palabra todavía es secreto. */
@Composable
fun CodeBoard(
    words: List<String>,
    /** Palabras ya descubiertas, que se atenúan cuando se ve la clave completa. */
    faded: Set<Int> = emptySet(),
    selected: Int? = null,
    onSelect: ((Int) -> Unit)? = null,
    colorOf: (Int) -> CodeColor?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        words.chunked(COLUMNS).forEachIndexed { row, rowWords ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                rowWords.forEachIndexed { column, word ->
                    val index = row * COLUMNS + column
                    val color = colorOf(index)
                    WordTile(
                        word,
                        color,
                        faded = index in faded,
                        selected = index == selected,
                        onClick = onSelect?.takeIf { color == null }?.let { { it(index) } },
                        Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** Carta de palabra sobre la mesa. Al descubrir su color se da la vuelta una vez. */
@Composable
private fun WordTile(word: String, color: CodeColor?, faded: Boolean, selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier) {
    val colorName = color?.let { stringResource(it.label) }
    val reduced = LocalReducedMotion.current
    var hidden by remember { mutableStateOf(color == null) }
    val turn = remember { Animatable(1f) }
    LaunchedEffect(color) {
        if (hidden && color != null && !reduced) {
            turn.snapTo(0f)
            turn.animateTo(1f, tween(420, easing = FastOutSlowInEasing))
        }
        hidden = color == null
    }
    val shown = color.takeIf { turn.value >= 0.5f }
    val shape = RoundedCornerShape(10.dp)
    val border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, Color(0xFFD9CFB8))
    Surface(
        onClick = onClick ?: {},
        modifier
            .height(52.dp)
            .graphicsLayer { rotationY = 180f * (1 - turn.value) }
            .alpha(if (faded) 0.35f else 1f)
            .semantics { if (colorName != null) contentDescription = "$word, $colorName" },
        enabled = onClick != null,
        shape = shape,
        color = shown?.color ?: CardPaper,
        contentColor = shown?.contentColor ?: Ink,
        border = border,
        shadowElevation = 2.dp,
    ) {
        Box(Modifier.padding(4.dp), Alignment.Center) {
            Text(
                word,
                autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = 16.sp, stepSize = 1.sp),
                maxLines = 1,
                softWrap = false,
                style = MaterialTheme.typography.titleSmall,
            )
        }
    }
}

@Composable
fun CodeLegend() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CodeColor.entries.forEach {
            WordTile(stringResource(it.label), it, faded = false, selected = false, onClick = null, Modifier.weight(1f))
        }
    }
}
