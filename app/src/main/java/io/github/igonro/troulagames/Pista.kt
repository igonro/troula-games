package io.github.igonro.troulagames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.Serializable
import kotlinx.coroutines.delay

private val PistaPlayers = Game.PISTA.minPlayers..Game.PISTA.maxPlayers
const val MAX_CLUE_LENGTH = 24

/** Temas con palabras sueltas, que se prestan a dar pistas de una palabra. */
val SimpleThemes = setOf(
    "Animales", "Comida", "Objetos", "Lugares", "Profesiones", "Deportes y juegos", "Naturaleza y mundo", "Transporte",
)

data class Clue(val player: Int, val text: String, val valid: Boolean = true) : Serializable

/** Descarta todas las copias de las pistas repetidas. */
fun discardRepeated(clues: List<Clue>): List<Clue> {
    val times = clues.groupingBy { normalized(it.text) }.eachCount()
    return clues.map { it.copy(valid = times[normalized(it.text)] == 1) }
}

data class Pista(
    val names: List<String>,
    val rounds: Int,
    val round: Int = 0,
    val hits: Int = 0,
    val phase: Phase = Phase.READY,
    val word: String = "",
    val clues: List<Clue> = emptyList(),
    val revealed: Boolean = false,
    val lastHit: Boolean = false,
) : Serializable {
    enum class Phase { READY, WRITE, REVIEW, GUESS, RESULT, END }

    val guesser get() = round % names.size

    /** Con tres jugadores, cada persona da dos pistas seguidas, para que no se queden en nada. */
    val writers: List<Int>
        get() {
            val others = List(names.size - 1) { (guesser + 1 + it) % names.size }
            return if (names.size == 3) others.flatMap { listOf(it, it) } else others
        }
    val writer get() = writers[clues.size]
    val isLastRound get() = round == rounds - 1

    fun start(word: String) = copy(phase = Phase.WRITE, word = word, clues = emptyList(), revealed = false)

    fun write(text: String): Pista {
        val all = clues + Clue(writer, text.trim())
        val done = all.size == writers.size
        return copy(clues = if (done) discardRepeated(all) else all, phase = if (done) Phase.REVIEW else Phase.WRITE, revealed = !done && writers[all.size] == writer)
    }

    fun toggle(index: Int) = copy(clues = clues.mapIndexed { i, it -> if (i == index) it.copy(valid = !it.valid) else it })

    fun result(hit: Boolean) = copy(phase = Phase.RESULT, lastHit = hit, hits = if (hit) hits + 1 else hits)

    fun next() = if (isLastRound) copy(phase = Phase.END) else copy(phase = Phase.READY, round = round + 1)
}

@Composable
fun PistaGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Pista?>(null) }
    var rounds by rememberSaveable { mutableIntStateOf(8) }
    var text by rememberSaveable { mutableStateOf("") }
    val names = playerNames(party.settings, PistaPlayers)

    val current = state
    PlayScreen(
        Game.PISTA,
        playing = current != null && current.phase != Pista.Phase.END,
        onExit,
        // Cada persona empieza a escribir desde arriba.
        step = current?.let { it.phase to it.clues.size },
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.start_match), { state = Pista(names, rounds) })
                Pista.Phase.READY -> BigButton(
                    stringResource(R.string.pista_not_looking, current.names[current.guesser]),
                    { state = current.start(cardTitle(party.decks.draw("temas", party.decks.themed(SimpleThemes)))) },
                )
                Pista.Phase.WRITE -> if (current.revealed) {
                    BigButton(stringResource(R.string.done), {
                        state = current.write(text)
                        text = ""
                    }, enabled = clueError(text, current.word) == null && text.isNotBlank())
                } else {
                    BigButton(stringResource(R.string.pass_phone_ready, current.names[current.writer]), { state = current.copy(revealed = true) })
                }
                Pista.Phase.REVIEW -> BigButton(
                    stringResource(R.string.pista_show, current.names[current.guesser]),
                    { state = current.copy(phase = Pista.Phase.GUESS) },
                )
                Pista.Phase.GUESS -> if (current.revealed) {
                    SecondaryButton(stringResource(R.string.impostor_guess_wrong), {
                        party.effects.foul()
                        state = current.result(false)
                    })
                    BigButton(stringResource(R.string.impostor_guess_right), {
                        party.effects.hit()
                        state = current.result(true)
                    })
                } else {
                    BigButton(stringResource(R.string.pass_phone_ready, current.names[current.guesser]), { state = current.copy(revealed = true) })
                }
                Pista.Phase.RESULT -> BigButton(
                    stringResource(if (current.isLastRound) R.string.see_result else R.string.next_round),
                    { state = current.next() },
                )
                Pista.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                PlayersPanel(party.settings, PistaPlayers)
                Panel { Stepper(stringResource(R.string.rounds), rounds, 1..15) { rounds = it } }
            }
            Pista.Phase.READY -> {
                Hint(stringResource(R.string.round_of, current.round + 1, current.rounds))
                Headline(stringResource(R.string.pista_guesser, current.names[current.guesser]))
                Hint(stringResource(R.string.pista_ready))
            }
            Pista.Phase.WRITE -> if (current.revealed) {
                WordCard(current.word, Game.PISTA.color)
                if (current.names.size == 3) Hint(stringResource(R.string.pista_which, current.clues.size % 2 + 1))
                ClueField(text, current.word) { text = it }
            } else {
                PassPhone(current.names[current.writer], current.writer)
            }
            Pista.Phase.REVIEW -> {
                Headline(stringResource(R.string.pista_review))
                Hint(stringResource(R.string.pista_review_help, current.names[current.guesser]))
                WordCard(current.word, Game.PISTA.color)
                current.clues.forEachIndexed { index, clue -> ClueButton(clue.text, clue.valid) { state = current.toggle(index) } }
            }
            Pista.Phase.GUESS -> if (current.revealed) {
                ValidClues(current.clues.filter { it.valid }.map { it.text })
            } else {
                PassPhone(current.names[current.guesser], current.guesser)
            }
            Pista.Phase.RESULT -> PistaRoundResult(current.lastHit, current.word, current.hits)
            Pista.Phase.END -> PistaTotal(current.hits, current.rounds)
        }
    }
}

@Composable
fun ClueField(text: String, word: String, onChange: (String) -> Unit) {
    val error = clueError(text, word)
    OutlinedTextField(
        text,
        { onChange(it.take(MAX_CLUE_LENGTH)) },
        Modifier.fillMaxWidth(),
        label = { Text(stringResource(R.string.pista_clue)) },
        supportingText = { if (error != null) Text(stringResource(error)) },
        isError = error != null,
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        singleLine = true,
        shape = CardShape,
    )
}

/** Pista en la revisión, tachada si se descarta. */
@Composable
fun ClueButton(text: String, valid: Boolean, onToggle: () -> Unit) =
    SecondaryButton(text, onToggle, textDecoration = if (valid) null else TextDecoration.LineThrough)

@Composable
fun ValidClues(clues: List<String>) {
    Hint(stringResource(if (clues.isEmpty()) R.string.pista_none else R.string.pista_guess))
    clues.forEach { WordCard(it, MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface) }
}

@Composable
fun PistaRoundResult(hit: Boolean, word: String, hits: Int) {
    Bulbs(if (hit) 1 else 0, 1)
    Headline(stringResource(if (hit) R.string.hit else R.string.miss))
    Answer(word)
    Hint(stringResource(R.string.hits_so_far, pluralStringResource(R.plurals.hits, hits, hits)))
}

@Composable
fun PistaTotal(hits: Int, rounds: Int) {
    Cheer()
    Headline(pluralStringResource(R.plurals.hits, hits, hits))
    Bulbs(hits, rounds)
    Hint(stringResource(R.string.sintonia_max, rounds))
    Hint(stringResource(R.string.cooperative_end))
}

/** Por qué no vale una pista, o null si no hay nada que objetar. */
fun clueError(clue: String, word: String): Int? {
    val text = normalized(clue)
    return when {
        text.isEmpty() -> null
        ' ' in clue.trim() -> R.string.pista_one_word
        normalized(word).split(' ').any { it.length > 2 && it in text } -> R.string.pista_same_word
        else -> null
    }
}

/** Una pista en su cartel de mesa. [back] lo deja de espaldas y una pista repetida se tumba tachada. */
class TentClue(val text: String, val color: Color, val valid: Boolean = true, val back: Boolean = false, val dim: Boolean = false, val says: String = text)

/** Los carteles de las pistas, de pie sobre la mesa. Con [lift], se levantan de uno en uno. */
@Composable
fun Tents(tents: List<TentClue>, step: Any, lift: Boolean = false, onToggle: ((Int) -> Unit)? = null) {
    val reduced = LocalReducedMotion.current
    val repeated = stringResource(R.string.pista_repeated)
    FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(16.dp)) {
        tents.forEachIndexed { index, tent ->
            val rise = remember(step, index) { Animatable(if (lift && !reduced) 0f else 1f) }
            LaunchedEffect(step, index) {
                if (rise.value < 1f) {
                    delay(250L + index * 300L)
                    rise.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
                }
            }
            val shape = GenericShape { size, _ -> moveTo(size.width * 0.07f, 0f); lineTo(size.width * 0.93f, 0f); lineTo(size.width, size.height); lineTo(0f, size.height); close() }
            Box(
                Modifier
                    .width(if (tents.size > 6) 104.dp else 148.dp)
                    .height(if (tents.size > 6) 64.dp else 84.dp)
                    .graphicsLayer {
                        transformOrigin = TransformOrigin(0.5f, 1f)
                        rotationX = (1 - rise.value) * 85f
                        cameraDistance = 14 * density
                        if (!tent.valid) rotationZ = -9f
                        alpha = if (!tent.valid || tent.dim) 0.5f else 1f
                    }
                    .shadow(5.dp, shape)
                    .background(if (tent.back) Brush.verticalGradient(listOf(tent.color, lerp(tent.color, Color.Black, 0.25f))) else Brush.verticalGradient(listOf(CardPaper, Color(0xFFEDE6D3))), shape)
                    .border(2.5.dp, Ink, shape)
                    .then(if (onToggle != null) Modifier.clickable { onToggle(index) } else Modifier)
                    .clearAndSetSemantics {
                        contentDescription = if (tent.valid) tent.says else "${tent.says}, $repeated"
                        if (onToggle != null) role = Role.Switch
                    },
                Alignment.Center,
            ) {
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(10.dp).background(tent.color))
                Text(
                    tent.text,
                    Modifier.padding(horizontal = 14.dp).padding(bottom = 8.dp),
                    color = Ink,
                    fontWeight = FontWeight.Black,
                    // Una palabra larga se escribe más pequeña en lugar de partirla.
                    autoSize = TextAutoSize.StepBased(9.sp, 20.sp, 1.sp),
                    maxLines = if (' ' in tent.text) 2 else 1,
                    textAlign = TextAlign.Center,
                    textDecoration = if (tent.valid) null else TextDecoration.LineThrough,
                )
                if (!tent.valid) Canvas(Modifier.fillMaxSize()) { drawLine(Color(0xFFE53935), Offset(size.width * 0.12f, size.height * 0.8f), Offset(size.width * 0.88f, size.height * 0.2f), 5.dp.toPx()) }
            }
        }
    }
}
