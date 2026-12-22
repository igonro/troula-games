package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun PrefieresGame(party: Party, onExit: () -> Unit) {
    fun draw() = party.decks.draw("dilemas", party.decks.cards(R.raw.dilemas))

    var card by rememberSaveable { mutableStateOf(draw()) }
    var votes by rememberSaveable { mutableStateOf(listOf(0, 0)) }

    PlayScreen(
        Game.PREFIERES,
        playing = false,
        onExit,
        step = card,
        actions = {
            SecondaryButton(stringResource(R.string.prefieres_reset), { votes = listOf(0, 0) }, enabled = votes.sum() > 0)
            BigButton(stringResource(R.string.prefieres_next), {
                card = draw()
                votes = listOf(0, 0)
            })
        },
    ) {
        listOf(cardTitle(card), card.substringAfter(':').trim()).forEachIndexed { option, text ->
            if (option == 1) Hint(stringResource(R.string.prefieres_or))
            PrefieresOption(text, onClick = {
                party.effects.pass()
                votes = votes.mapIndexed { i, it -> if (i == option) it + 1 else it }
            }) {
                Text(pluralStringResource(R.plurals.votes, votes[option], votes[option]), style = MaterialTheme.typography.titleMedium)
            }
        }
        Hint(
            stringResource(
                when {
                    votes.sum() == 0 -> R.string.prefieres_help
                    0 in votes -> R.string.prefieres_all
                    votes[0] == votes[1] -> R.string.prefieres_tie
                    else -> R.string.prefieres_minority
                },
            ),
        )
    }
}

@Composable
fun PrefieresOption(text: String, mark: Mark = Mark.NONE, enabled: Boolean = true, onClick: () -> Unit, details: @Composable () -> Unit) {
    OptionCard(mark, enabled, onClick, Modifier.padding(12.dp, 20.dp)) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        details()
    }
}
