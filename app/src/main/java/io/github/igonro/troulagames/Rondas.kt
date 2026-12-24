package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.io.Serializable

private const val MIN_OWN_WORDS = 8
private const val MAX_WORD_LENGTH = 40

data class Rondas(
    val seconds: Int,
    val rounds: Int,
    val deck: List<String>,
    val scores: List<Int>,
    /** Cartas que faltan por acertar en esta ronda. La primera es la que se ve. */
    val pile: List<String> = deck.shuffled(),
    val round: Int = 0,
    val turn: Int = 0,
    val phase: Phase = Phase.READY,
    val played: List<Played> = emptyList(),
) : Serializable {
    enum class Phase { READY, PLAY, SUMMARY, END }

    val team get() = turn % scores.size
    val turnPoints get() = played.sumOf { it.outcome.points }

    fun start() = copy(phase = Phase.PLAY, played = emptyList())

    fun hit() = copy(
        played = played + Played(pile.first(), Outcome.HIT),
        pile = pile.drop(1),
        phase = if (pile.size == 1) Phase.SUMMARY else Phase.PLAY,
    )

    fun pass() = copy(pile = pile.drop(1) + pile.first())

    /** La carta que queda a medias entra en el resumen por si se acertó en el último segundo. */
    fun timeUp() = copy(phase = Phase.SUMMARY, played = played + Played(pile.first(), Outcome.PASS))

    fun correct(index: Int) = copy(played = played.change(index, listOf(Outcome.HIT, Outcome.PASS)))

    fun endTurn(): Rondas {
        val (hits, missed) = played.partition { it.outcome == Outcome.HIT }
        val left = (pile + missed.map { it.card }).distinct() - hits.map { it.card }.toSet()
        val roundEnds = left.isEmpty()
        return copy(
            scores = scores.mapIndexed { i, score -> if (i == team) score + turnPoints else score },
            // Se baraja para que no salgan siempre en el orden en que se pasaron.
            pile = (if (roundEnds) deck else left).shuffled(),
            round = if (roundEnds) round + 1 else round,
            turn = turn + 1,
            phase = if (roundEnds && round == rounds - 1) Phase.END else Phase.READY,
        )
    }
}

@Composable
fun RondasGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Rondas?>(null) }
    var ownWords by rememberSaveable { mutableStateOf(false) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var words by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var themes by rememberSaveable { mutableStateOf(emptySet<String>()) }
    var cards by rememberSaveable { mutableIntStateOf(30) }
    var teams by rememberSaveable { mutableIntStateOf(2) }
    var extraRound by rememberSaveable { mutableStateOf(false) }
    var seconds by rememberSaveable { mutableIntStateOf(30) }

    fun start(deck: List<String>) {
        writing = false
        words = emptyList()
        state = Rondas(seconds, if (extraRound) 4 else 3, deck, List(teams) { 0 })
    }

    val current = state
    PlayScreen(
        Game.RONDAS,
        playing = writing || (current != null && current.phase != Rondas.Phase.END),
        onExit,
        step = current?.phase,
        team = current?.takeIf { it.phase == Rondas.Phase.PLAY || it.phase == Rondas.Phase.SUMMARY }?.team,
        look = if (current == null) "" else "felt",
        actions = {
            when (current?.phase) {
                null -> if (writing) {
                    BigButton(
                        pluralStringResource(R.plurals.rondas_start_with, words.size, words.size),
                        { start(words) },
                        enabled = words.size >= MIN_OWN_WORDS,
                    )
                } else {
                    BigButton(stringResource(R.string.start_match), {
                        if (ownWords) writing = true else start(party.decks.draw("temas", party.decks.themed(themes), cards).map(::cardTitle))
                    }, enabled = seconds in TurnSeconds)
                }
                Rondas.Phase.READY -> BigButton(stringResource(R.string.start_turn), { state = current.start() })
                Rondas.Phase.PLAY -> {
                    SecondaryButton(stringResource(R.string.pass), {
                        party.effects.pass()
                        state = current.pass()
                    }, enabled = current.pile.size > 1)
                    BigButton(stringResource(R.string.hit), {
                        party.effects.hit()
                        state = current.hit()
                    }, Modifier.heightIn(min = 72.dp))
                }
                Rondas.Phase.SUMMARY -> BigButton(stringResource(R.string.next), { state = current.endTurn() })
                Rondas.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> if (writing) {
                WordEntry(words) { words = words + it }
            } else {
                Panel {
                    Choice(stringResource(R.string.rondas_words), listOf(false, true), ownWords, { ownWords = it }) {
                        stringResource(if (it) R.string.rondas_own else R.string.rondas_included)
                    }
                    if (ownWords) {
                        Hint(stringResource(R.string.rondas_own_help))
                    } else {
                        Choice(stringResource(R.string.cards), listOf(20, 30, 40), cards, { cards = it }) { "$it" }
                        ThemesChoice(party.decks, themes) { themes = it }
                    }
                }
                Panel {
                    TeamsStepper(teams) { teams = it }
                    SecondsChoice(seconds) { seconds = it }
                    Toggle(stringResource(R.string.rondas_extra), extraRound) { extraRound = it }
                }
            }
            Rondas.Phase.READY -> {
                NextTeam(current.team)
                Panel {
                    Text(stringResource(R.string.round_of, current.round + 1, current.rounds))
                    Text(stringArrayResource(R.array.rondas_rules)[current.round])
                }
                Pile(current.pile.size, Game.RONDAS.color, pluralStringResource(R.plurals.rondas_left, current.pile.size, current.pile.size))
                TeamScores(current.scores)
            }
            Rondas.Phase.PLAY -> {
                Countdown(current.turn, current.seconds, party.effects) { state = state?.timeUp() }
                WordCard(current.pile.first(), Game.RONDAS.color)
                Hint(stringArrayResource(R.array.rondas_names)[current.round])
            }
            Rondas.Phase.SUMMARY -> {
                Headline(pluralStringResource(R.plurals.turn_points, current.turnPoints, current.turnPoints), pop = "turn${current.turn}")
                Hint(stringResource(R.string.summary_hint))
                PlayedCards(current.played) { state = current.correct(it) }
            }
            Rondas.Phase.END -> TeamResult(current.scores)
        }
    }
}

/** El grupo se pasa el móvil y añade palabras sin ver las de los demás. */
@Composable
private fun WordEntry(words: List<String>, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    val word = cardTitle(text.replace(":", ""))
    val repeated = words.any { it.equals(word, ignoreCase = true) }
    fun add() {
        if (word.isEmpty() || repeated) return
        onAdd(word)
        text = ""
    }
    Headline(pluralStringResource(R.plurals.rondas_words_count, words.size, words.size))
    Hint(stringResource(R.string.rondas_write_help, MIN_OWN_WORDS))
    Column {
        OutlinedTextField(
            text,
            { text = it.take(MAX_WORD_LENGTH) },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.rondas_new_word)) },
            supportingText = { if (repeated) Text(stringResource(R.string.rondas_repeated)) },
            isError = repeated,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions { add() },
            singleLine = true,
            shape = CardShape,
        )
        SecondaryButton(stringResource(R.string.rondas_add), ::add, enabled = word.isNotEmpty() && !repeated)
    }
}
