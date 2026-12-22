package io.github.igonro.troulagames

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextDecoration
import java.io.Serializable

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

/** Con [start] se juega una sola ronda, que termina en [onEnd]. */
@Composable
fun PistaGame(party: Party, onExit: () -> Unit, start: Pista? = null, onEnd: ((Pista) -> Unit)? = null) {
    var state by rememberSaveable { mutableStateOf(start) }
    var rounds by rememberSaveable { mutableIntStateOf(8) }
    var text by rememberSaveable { mutableStateOf("") }
    val names = playerNames(party.settings, PistaPlayers)

    val current = state
    PlayScreen(
        Game.PISTA,
        playing = onEnd != null || (current != null && current.phase != Pista.Phase.END),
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
                    BigButton(stringResource(R.string.i_am, current.names[current.writer]), { state = current.copy(revealed = true) })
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
                    BigButton(stringResource(R.string.i_am, current.names[current.guesser]), { state = current.copy(revealed = true) })
                }
                Pista.Phase.RESULT -> if (onEnd == null) {
                    BigButton(
                        stringResource(if (current.isLastRound) R.string.see_result else R.string.next_round),
                        { state = current.next() },
                    )
                } else {
                    BigButton(stringResource(R.string.next), { onEnd(current) })
                }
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
                if (onEnd == null) Hint(stringResource(R.string.round_of, current.round + 1, current.rounds))
                Headline(stringResource(R.string.pista_guesser, current.names[current.guesser]))
                Hint(stringResource(R.string.pista_ready))
            }
            Pista.Phase.WRITE -> if (current.revealed) {
                WordCard(current.word, Game.PISTA.color)
                if (current.names.size == 3) Hint(stringResource(R.string.pista_which, current.clues.size % 2 + 1))
                ClueField(text, current.word) { text = it }
            } else {
                PassPhone(current.names[current.writer])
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
                PassPhone(current.names[current.guesser])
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
    Headline(stringResource(if (hit) R.string.hit else R.string.miss))
    WordCard(word, Game.PISTA.color)
    Hint(pluralStringResource(R.plurals.hits, hits, hits))
}

@Composable
fun PistaTotal(hits: Int, rounds: Int) {
    Headline(pluralStringResource(R.plurals.hits, hits, hits))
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
