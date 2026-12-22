package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.unit.dp

private const val MAX_PASSES = 3

enum class PalabrasDeck(@param:StringRes val label: Int, val section: String) {
    CLASSIC(R.string.palabras_classic, "Clásico"),
    HARD(R.string.palabras_hard, "Difícil"),
    CUSTOM(R.string.palabras_custom, ""),
}

@Composable
fun PalabrasGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<TeamTurns?>(null) }
    var deck by rememberSaveable { mutableStateOf(PalabrasDeck.CLASSIC) }
    var teams by rememberSaveable { mutableIntStateOf(2) }
    var rounds by rememberSaveable { mutableIntStateOf(3) }
    var seconds by rememberSaveable { mutableIntStateOf(60) }

    fun cards(deck: PalabrasDeck) = when (deck) {
        PalabrasDeck.CUSTOM -> party.settings.customCards.lines().filter { cardTitle(it).isNotEmpty() }
        else -> party.decks.sections(R.raw.palabras).getValue(deck.section)
    }

    fun draw() = party.decks.draw("palabras", cards(deck))

    val current = state
    PlayScreen(
        Game.PALABRAS,
        playing = current != null && current.phase != TeamTurns.Phase.END,
        onExit,
        step = current?.phase,
        actions = {
            when (current?.phase) {
                null -> BigButton(
                    stringResource(R.string.play),
                    { state = TeamTurns(seconds, rounds, List(teams) { 0 }) },
                    enabled = deck != PalabrasDeck.CUSTOM || cards(deck).isNotEmpty(),
                )
                TeamTurns.Phase.READY ->
                    BigButton(stringResource(R.string.start_turn), { state = current.start(draw()) })
                TeamTurns.Phase.PLAY -> PlayActions(MAX_PASSES - current.played.count { it.outcome == Outcome.PASS }) { outcome ->
                    when (outcome) {
                        Outcome.HIT -> party.effects.hit()
                        Outcome.PASS -> party.effects.pass()
                        Outcome.FOUL -> party.effects.foul()
                    }
                    state = current.resolve(outcome, draw())
                }
                TeamTurns.Phase.SUMMARY -> BigButton(
                    stringResource(if (current.isLastTurn) R.string.see_result else R.string.next_turn),
                    { state = current.endTurn() },
                )
                TeamTurns.Phase.END -> EndActions({ state = null }, onExit)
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
            TeamTurns.Phase.READY -> {
                Headline(teamName(current.team))
                Hint(stringResource(R.string.round_of, current.round, current.rounds))
                Hint(stringResource(R.string.palabras_ready))
                TeamScores(current.scores)
            }
            TeamTurns.Phase.PLAY -> {
                Countdown(current.turn, current.seconds, party.effects) { state = state?.timeUp() }
                WordCard(cardTitle(current.card), Game.PALABRAS.color) {
                    val forbidden = cardDetails(current.card)
                    if (forbidden.isNotEmpty()) HorizontalDivider(color = Ink)
                    forbidden.forEach { Text(it, style = MaterialTheme.typography.titleLarge) }
                }
            }
            TeamTurns.Phase.SUMMARY -> {
                Headline(pluralStringResource(R.plurals.points, current.turnPoints, current.turnPoints))
                Hint(stringResource(R.string.summary_hint))
                PlayedCards(current.played) { state = current.correct(it, Outcome.entries) }
            }
            TeamTurns.Phase.END -> TeamResult(current.scores)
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
