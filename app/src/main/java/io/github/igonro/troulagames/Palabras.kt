package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

const val MAX_PASSES = 3

enum class PalabrasDeck(@param:StringRes val label: Int, @param:StringRes val help: Int, val section: String, val forbidden: Int) {
    CLASSIC(R.string.palabras_classic, R.string.palabras_classic_help, "Clásico", 5),
    HARD(R.string.palabras_hard, R.string.palabras_hard_help, "Difícil", 8),
}

/**
 * Elige al azar [count] palabras prohibidas de las que tiene la carta. Las que empiezan por «!» salen siempre, como
 * las contrarias, que harían la palabra demasiado fácil.
 */
fun pickForbidden(card: String, count: Int, random: Random = Random): String {
    val (fixed, rest) = card.substringAfter(':').split(',').map(String::trim).partition { it.startsWith('!') }
    val chosen = fixed.map { it.drop(1) } + rest.shuffled(random).take(count - fixed.size)
    return "${cardTitle(card)}: ${chosen.shuffled(random).joinToString()}"
}

fun drawPalabras(decks: Decks, deck: PalabrasDeck) =
    pickForbidden(decks.draw("palabras", decks.sections(R.raw.palabras).getValue(deck.section)), deck.forbidden)

@Composable
fun PalabrasGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<TeamTurns?>(null) }
    var deck by rememberSaveable { mutableStateOf(PalabrasDeck.CLASSIC) }
    var teams by rememberSaveable { mutableIntStateOf(2) }
    var rounds by rememberSaveable { mutableIntStateOf(3) }
    var seconds by rememberSaveable { mutableIntStateOf(60) }

    fun draw() = drawPalabras(party.decks, deck)

    val current = state
    PlayScreen(
        Game.PALABRAS,
        playing = current != null && current.phase != TeamTurns.Phase.END,
        onExit,
        step = current?.phase,
        team = current?.takeIf { it.phase == TeamTurns.Phase.PLAY || it.phase == TeamTurns.Phase.SUMMARY }?.team,
        look = if (current == null) "" else "felt",
        actions = {
            when (current?.phase) {
                null -> BigButton(
                    stringResource(R.string.start_match),
                    { state = TeamTurns(seconds, rounds, List(teams) { 0 }) },
                    enabled = seconds in TurnSeconds,
                )
                TeamTurns.Phase.READY -> {
                    if (current.canFinish) SecondaryButton(stringResource(R.string.end_match), { state = current.finish() })
                    BigButton(stringResource(R.string.start_turn), { state = current.start(draw()) })
                }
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
                    Text(stringResource(deck.help), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Panel {
                    TeamsStepper(teams) { teams = it }
                    RoundsChoice(rounds, 1..10, 3) { rounds = it }
                    SecondsChoice(seconds) { seconds = it }
                }
            }
            TeamTurns.Phase.READY -> {
                NextTeam(current.team)
                RoundHint(current.round, current.rounds)
                Hint(stringResource(R.string.palabras_ready))
                TeamScores(current.scores)
            }
            TeamTurns.Phase.PLAY -> {
                Countdown(current.turn, current.seconds, party.effects) { state = state?.timeUp() }
                PalabrasCard(current.card)
            }
            TeamTurns.Phase.SUMMARY -> {
                Headline(pluralStringResource(R.plurals.turn_points, current.turnPoints, current.turnPoints), pop = "turn${current.turn}")
                Hint(stringResource(R.string.summary_hint))
                PlayedCards(current.played) { state = current.correct(it, Outcome.entries) }
            }
            TeamTurns.Phase.END -> TeamResult(current.scores)
        }
    }
}

/** Rojo de las palabras prohibidas, sobre el papel de la carta. */
private val Forbidden = Color(0xFFB3261E)

/** La palabra con las prohibidas debajo. */
@Composable
fun PalabrasCard(card: String) = WordCard(cardTitle(card), Game.PALABRAS.color) {
    HorizontalDivider(color = Ink)
    // En dos columnas para que quepan todas sin desplazar la pantalla.
    cardDetails(card).chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            pair.forEach { Text(it, Modifier.weight(1f), Forbidden, autoSize = TextAutoSize.StepBased(12.sp, 22.sp, 1.sp), maxLines = if (' ' in it) 2 else 1, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge) }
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
