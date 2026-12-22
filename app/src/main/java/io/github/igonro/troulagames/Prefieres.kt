package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

private val OptionColors = listOf(Color(0xFFFFCB3D), Color(0xFF63BDFF))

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
            PrefieresOption(option, text, onClick = {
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
                    votes[0] == votes[1] -> R.string.prefieres_tie
                    else -> R.string.prefieres_minority
                },
            ),
        )
    }
}

@Composable
fun PrefieresOption(option: Int, text: String, enabled: Boolean = true, onClick: () -> Unit, details: @Composable () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth(), enabled, CardShape, OptionColors[option], Ink) {
        Column(Modifier.padding(20.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
            details()
        }
    }
}
