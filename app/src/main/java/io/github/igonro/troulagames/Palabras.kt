package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.Serializable

private const val MAX_PASSES = 3

enum class PalabrasDeck(@param:StringRes val label: Int, val section: String) {
    CLASSIC(R.string.palabras_classic, "Clásico"),
    HARD(R.string.palabras_hard, "Difícil"),
    CUSTOM(R.string.palabras_custom, ""),
}

enum class Outcome(@param:StringRes val label: Int, val points: Int) {
    HIT(R.string.outcome_hit, 1),
    PASS(R.string.outcome_pass, 0),
    FOUL(R.string.outcome_foul, -1),
}

data class Played(val card: String, val outcome: Outcome) : Serializable

data class Palabras(
    val deck: PalabrasDeck,
    val seconds: Int,
    val rounds: Int,
    val scores: List<Int>,
    val turn: Int = 0,
    val phase: Phase = Phase.READY,
    val card: String = "",
    val played: List<Played> = emptyList(),
) : Serializable {
    enum class Phase { READY, PLAY, SUMMARY, END }

    val team get() = turn % scores.size
    val round get() = turn / scores.size + 1
    val isLastTurn get() = turn == rounds * scores.size - 1
    val passesLeft get() = MAX_PASSES - played.count { it.outcome == Outcome.PASS }
    val turnPoints get() = played.sumOf { it.outcome.points }

    fun start(card: String) = copy(phase = Phase.PLAY, card = card, played = emptyList())

    fun resolve(outcome: Outcome, nextCard: String) = copy(card = nextCard, played = played + Played(card, outcome))

    /** La carta que queda a medias entra en el resumen por si se acertó en el último segundo. */
    fun timeUp() = copy(phase = Phase.SUMMARY, played = played + Played(card, Outcome.PASS))

    fun correct(index: Int) = copy(
        played = played.mapIndexed { i, it ->
            if (i == index) it.copy(outcome = Outcome.entries[(it.outcome.ordinal + 1) % Outcome.entries.size]) else it
        },
    )

    fun endTurn() = copy(
        scores = scores.mapIndexed { i, score -> if (i == team) score + turnPoints else score },
        turn = if (isLastTurn) turn else turn + 1,
        phase = if (isLastTurn) Phase.END else Phase.READY,
    )
}

@Composable
fun PalabrasGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Palabras?>(null) }
    var deck by rememberSaveable { mutableStateOf(PalabrasDeck.CLASSIC) }
    var teams by rememberSaveable { mutableIntStateOf(2) }
    var rounds by rememberSaveable { mutableIntStateOf(3) }
    var seconds by rememberSaveable { mutableIntStateOf(60) }

    fun cards(deck: PalabrasDeck) = when (deck) {
        PalabrasDeck.CUSTOM -> party.settings.customCards.lines().filter { cardTitle(it).isNotEmpty() }
        else -> party.decks.sections(R.raw.palabras).getValue(deck.section)
    }

    fun draw(deck: PalabrasDeck) = party.decks.draw("palabras", cards(deck))

    val current = state
    PlayScreen(
        Game.PALABRAS,
        playing = current != null && current.phase != Palabras.Phase.END,
        onExit,
        actions = {
            when (current?.phase) {
                null -> BigButton(
                    stringResource(R.string.play),
                    { state = Palabras(deck, seconds, rounds, List(teams) { 0 }) },
                    enabled = deck != PalabrasDeck.CUSTOM || cards(deck).isNotEmpty(),
                )
                Palabras.Phase.READY ->
                    BigButton(stringResource(R.string.start_turn), { state = current.start(draw(current.deck)) })
                Palabras.Phase.PLAY -> PlayActions(current.passesLeft) { outcome ->
                    when (outcome) {
                        Outcome.HIT -> party.effects.hit()
                        Outcome.PASS -> party.effects.pass()
                        Outcome.FOUL -> party.effects.foul()
                    }
                    state = current.resolve(outcome, draw(current.deck))
                }
                Palabras.Phase.SUMMARY -> BigButton(
                    stringResource(if (current.isLastTurn) R.string.see_result else R.string.next_turn),
                    { state = current.endTurn() },
                )
                Palabras.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                Panel {
                    Choice(stringResource(R.string.deck), PalabrasDeck.entries, deck, { deck = it }) { stringResource(it.label) }
                    if (deck == PalabrasDeck.CUSTOM) {
                        OutlinedTextField(
                            party.settings.customCards,
                            party.settings::changeCustomCards,
                            Modifier.fillMaxWidth(),
                            label = { Text(stringResource(R.string.palabras_custom_label)) },
                            placeholder = { Text(stringResource(R.string.palabras_custom_example)) },
                            supportingText = { Text(stringResource(R.string.palabras_custom_help)) },
                            minLines = 4,
                            maxLines = 10,
                            shape = CardShape,
                        )
                    }
                }
                Panel {
                    Stepper(stringResource(R.string.teams), teams, TeamCounts) { teams = it }
                    Stepper(stringResource(R.string.rounds), rounds, 1..10) { rounds = it }
                    SecondsChoice(seconds) { seconds = it }
                }
            }
            Palabras.Phase.READY -> {
                Headline(teamName(current.team))
                Hint(stringResource(R.string.round_of, current.round, current.rounds))
                Hint(stringResource(R.string.palabras_ready))
                TeamScores(current.scores)
            }
            Palabras.Phase.PLAY -> {
                Countdown(current.turn, current.seconds, party.effects) { state = state?.timeUp() }
                WordCard(cardTitle(current.card), Game.PALABRAS.color) {
                    val forbidden = cardDetails(current.card)
                    if (forbidden.isNotEmpty()) HorizontalDivider(color = Ink)
                    forbidden.forEach { Text(it, style = MaterialTheme.typography.titleLarge) }
                }
            }
            Palabras.Phase.SUMMARY -> {
                Headline(pluralStringResource(R.plurals.points, current.turnPoints, current.turnPoints))
                Hint(stringResource(R.string.summary_hint))
                PlayedCards(current.played) { state = current.correct(it) }
            }
            Palabras.Phase.END -> TeamResult(current.scores)
        }
    }
}

@Composable
private fun PlayActions(passesLeft: Int, onOutcome: (Outcome) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(stringResource(R.string.foul), { onOutcome(Outcome.FOUL) }, Modifier.weight(1f))
        SecondaryButton(
            stringResource(R.string.pass_left, passesLeft),
            { onOutcome(Outcome.PASS) },
            Modifier.weight(1f),
            enabled = passesLeft > 0,
        )
    }
    BigButton(stringResource(R.string.hit), { onOutcome(Outcome.HIT) }, Modifier.heightIn(min = 72.dp))
}

/** Cartas del turno. Al tocar una cambia su resultado, por si hubo un error al marcarla. */
@Composable
private fun PlayedCards(played: List<Played>, onChange: (Int) -> Unit) {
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
