package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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

/** Lo que se puede dibujar a contrarreloj. */
val DrawingThemes = DrawableThemes + setOf("Profesiones", "Deportes y juegos", "Naturaleza y mundo", "Acciones")

@Composable
fun DibujaGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<TeamTurns?>(null) }
    var strokes by rememberSaveable { mutableStateOf(emptyList<PenStroke>()) }
    // Quien dibuja ve la palabra a solas antes de enseñar el lienzo.
    var showingWord by rememberSaveable { mutableStateOf(true) }
    var pen by rememberSaveable { mutableIntStateOf(0) }
    var teams by rememberSaveable { mutableIntStateOf(2) }
    var rounds by rememberSaveable { mutableIntStateOf(3) }
    var seconds by rememberSaveable { mutableIntStateOf(90) }

    fun draw(): String {
        strokes = emptyList()
        showingWord = true
        return cardTitle(party.decks.draw("temas", party.decks.themed(DrawingThemes)))
    }

    val current = state
    PlayScreen(
        Game.DIBUJA,
        playing = current != null && current.phase != TeamTurns.Phase.END,
        onExit,
        step = current?.phase,
        team = current?.takeIf { it.phase == TeamTurns.Phase.PLAY || it.phase == TeamTurns.Phase.SUMMARY }?.team,
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.start_match), { state = TeamTurns(seconds, rounds, List(teams) { 0 }) }, enabled = seconds in TurnSeconds)
                TeamTurns.Phase.READY -> {
                    if (current.canFinish) SecondaryButton(stringResource(R.string.end_match), { state = current.finish() })
                    BigButton(stringResource(R.string.start_turn), { state = current.start(draw()) })
                }
                TeamTurns.Phase.PLAY -> if (showingWord) {
                    BigButton(stringResource(R.string.dibuja_hide), { showingWord = false })
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(stringResource(R.string.pass), {
                            party.effects.pass()
                            state = current.resolve(Outcome.PASS, draw())
                        }, Modifier.weight(1f))
                        BigButton(stringResource(R.string.hit), {
                            party.effects.hit()
                            state = current.resolve(Outcome.HIT, draw())
                        }, Modifier.weight(1f))
                    }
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
            null -> Panel {
                TeamsStepper(teams) { teams = it }
                RoundsChoice(rounds, 1..10, 3) { rounds = it }
                SecondsChoice(seconds) { seconds = it }
            }
            TeamTurns.Phase.READY -> {
                NextTeam(current.team)
                RoundHint(current.round, current.rounds)
                Hint(stringResource(R.string.dibuja_ready))
                TeamScores(current.scores)
            }
            TeamTurns.Phase.PLAY -> {
                Countdown(current.turn, current.seconds, party.effects) { state = state?.timeUp() }
                if (showingWord) {
                    WordCard(current.card, Game.DIBUJA.color)
                    Hint(stringResource(R.string.pass_phone_secret))
                } else {
                    DrawingPad(strokes, pen = pen, onStroke = { strokes = strokes + it })
                    PenPicker(pen) { pen = it }
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        TextButton({ showingWord = true }) { Text(stringResource(R.string.dibuja_see)) }
                        TextButton({ strokes = strokes.dropLast(1) }, enabled = strokes.isNotEmpty()) {
                            Text(stringResource(R.string.undo))
                        }
                    }
                }
            }
            TeamTurns.Phase.SUMMARY -> {
                Headline(pluralStringResource(R.plurals.turn_points, current.turnPoints, current.turnPoints), pop = "turn${current.turn}")
                Hint(stringResource(R.string.summary_hint))
                PlayedCards(current.played) { state = current.correct(it, listOf(Outcome.HIT, Outcome.PASS)) }
            }
            TeamTurns.Phase.END -> TeamResult(current.scores)
        }
    }
}
