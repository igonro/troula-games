package io.github.igonro.troulagames

import androidx.annotation.StringRes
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
    /** Las guías miran la clave en otro móvil. */
    val keyElsewhere: Boolean,
    val key: CodeKey = codeKey(code),
    val team: CodeColor = key.starts,
    val phase: Phase = Phase.PASS,
    val open: Set<Int> = emptySet(),
    val selected: Int? = null,
    val guessesLeft: Int = 0,
    val winner: CodeColor? = null,
) : Serializable {
    enum class Phase { PASS, CLUE, GUESS, END }

    fun left(team: CodeColor) = key.colors.indices.count { key.colors[it] == team && it !in open }

    /** Se puede intentar una palabra más de las que indica la pista. */
    fun clue(number: Int) = copy(phase = Phase.GUESS, guessesLeft = number + 1)

    fun select(word: Int) = copy(selected = if (selected == word) null else word)

    fun reveal(): Codigo {
        val word = selected ?: return this
        val next = copy(open = open + word, selected = null, guessesLeft = guessesLeft - 1)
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

@Composable
fun CodigoGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Codigo?>(null) }
    var keyElsewhere by rememberSaveable { mutableStateOf(false) }
    var viewingKey by rememberSaveable { mutableStateOf(false) }
    var typedCode by rememberSaveable { mutableStateOf("") }
    var number by rememberSaveable { mutableIntStateOf(1) }

    fun start() {
        val words = party.decks.draw("codigo", party.decks.cards(R.raw.codigo), BOARD).map(::cardTitle)
        state = Codigo((1000..9999).random(), words, keyElsewhere)
    }

    val current = state
    PlayScreen(
        Game.CODIGO,
        playing = current != null && current.phase != Codigo.Phase.END,
        onExit,
        step = current?.phase ?: viewingKey,
        actions = {
            when (current?.phase) {
                null -> if (viewingKey) {
                    SecondaryButton(stringResource(R.string.codigo_close_key), {
                        viewingKey = false
                        typedCode = ""
                    })
                } else {
                    SecondaryButton(stringResource(R.string.codigo_view_key), { viewingKey = true })
                    BigButton(stringResource(R.string.play), ::start)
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
                    Board(List(BOARD) { "" }) { key.colors[it] }
                    Hint(stringResource(R.string.codigo_starts, stringResource(key.starts.label).lowercase()))
                    Legend()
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
                Turn(current)
                Hint(stringResource(if (current.keyElsewhere) R.string.codigo_pass_elsewhere else R.string.codigo_pass))
                Board(current.words) { current.key.colors[it].takeIf { _ -> it in current.open } }
            }
            Codigo.Phase.CLUE -> {
                Turn(current)
                if (!current.keyElsewhere) {
                    Board(current.words, current.open) { current.key.colors[it] }
                    Legend()
                }
                Panel { Stepper(stringResource(R.string.codigo_number), number, 1..8) { number = it } }
                Hint(stringResource(R.string.codigo_clue))
            }
            Codigo.Phase.GUESS -> {
                Turn(current)
                Hint(pluralStringResource(R.plurals.codigo_guesses, current.guessesLeft, current.guessesLeft))
                Board(current.words, selected = current.selected, onSelect = { state = current.select(it) }) {
                    current.key.colors[it].takeIf { _ -> it in current.open }
                }
            }
            Codigo.Phase.END -> {
                Headline(stringResource(R.string.codigo_winner, stringResource(current.winner!!.label).lowercase()))
                Board(current.words, current.open) { current.key.colors[it] }
                Legend()
            }
        }
    }
}

@Composable
private fun Turn(game: Codigo) {
    Surface(Modifier.fillMaxWidth(), CardShape, game.team.color, game.team.contentColor) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(game.team.label), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.codigo_left, game.left(game.team)), style = MaterialTheme.typography.titleMedium)
        }
    }
    if (game.keyElsewhere) Hint(stringResource(R.string.codigo_code_is, game.code))
}

/** Tablero de palabras. [colorOf] devuelve null si el color de la palabra todavía es secreto. */
@Composable
private fun Board(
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

@Composable
private fun WordTile(word: String, color: CodeColor?, faded: Boolean, selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier) {
    val colorName = color?.let { stringResource(it.label) }
    val border = if (selected) BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null
    Surface(
        onClick = onClick ?: {},
        modifier.height(52.dp).semantics { if (colorName != null) contentDescription = "$word, $colorName" },
        enabled = onClick != null,
        shape = RoundedCornerShape(12.dp),
        color = (color?.color ?: MaterialTheme.colorScheme.surfaceContainer).copy(alpha = if (faded) 0.35f else 1f),
        contentColor = if (faded || color == null) MaterialTheme.colorScheme.onSurface else color.contentColor,
        border = border,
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
private fun Legend() {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CodeColor.entries.forEach {
            WordTile(stringResource(it.label), it, faded = false, selected = false, onClick = null, Modifier.weight(1f))
        }
    }
}
