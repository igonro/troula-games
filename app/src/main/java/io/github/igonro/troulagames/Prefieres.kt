package io.github.igonro.troulagames

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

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
        Dilemma(listOf(cardTitle(card), card.substringAfter(':').trim()), votes, onClick = { option ->
            party.effects.pass()
            votes = votes.mapIndexed { i, it -> if (i == option) it + 1 else it }
        }) { Text(pluralStringResource(R.plurals.votes, votes[it], votes[it]), style = MaterialTheme.typography.titleMedium) }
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

private val DilemmaColors = listOf(Color(0xFFE0485A) to Color(0xFFB3273F), Color(0xFF3F78E8) to Color(0xFF2450B4))

/**
 * El dilema, partido en dos mitades: roja y azul. La que va ganando en [votes] empuja a la otra. En [marks] va la que ha salido y con
 * [onClick] se elige una. [details] va debajo de cada opción.
 */
@Composable
fun Dilemma(options: List<String>, votes: List<Int>, marks: List<Mark> = listOf(Mark.NONE, Mark.NONE), onClick: ((Int) -> Unit)?, details: @Composable (Int) -> Unit = {}) {
    val height = rememberFill(280.dp, 620.dp)
    val share by animateFloatAsState(if (votes.sum() == 0) 0.5f else (0.5f + 0.16f * (votes[0] - votes[1]) / votes.sum()), spring(dampingRatio = 0.55f, stiffness = 200f), label = "pulso")
    Box(Modifier.fillMaxWidth().height(height)) {
        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(6.dp)) {
            options.forEachIndexed { option, text ->
                val (light, dark) = DilemmaColors[option]
                val shape = if (option == 0) RoundedCornerShape(24.dp, 24.dp, 8.dp, 8.dp) else RoundedCornerShape(8.dp, 8.dp, 24.dp, 24.dp)
                val mark = marks[option]
                Column(
                    Modifier
                        .weight(if (option == 0) share else 1 - share)
                        .fillMaxWidth()
                        .clip(shape)
                        .background(Brush.verticalGradient(listOf(light, dark)))
                        .then(if (mark == Mark.RIGHT) Modifier.border(4.dp, Color.White, shape) else Modifier)
                        .then(if (onClick != null) Modifier.clickable(role = Role.Button) { onClick(option) } else Modifier)
                        .alpha(if (mark == Mark.WRONG) 0.7f else 1f)
                        .semantics(mergeDescendants = true) {}
                        // Deja sitio al círculo del medio.
                        .padding(start = 16.dp, end = 16.dp, top = if (option == 0) 10.dp else 26.dp, bottom = if (option == 0) 26.dp else 10.dp),
                    Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    Alignment.CenterHorizontally,
                ) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) {
                        Text(text, Modifier.weight(1f, fill = false), autoSize = TextAutoSize.StepBased(14.sp, 30.sp, 1.sp), textAlign = TextAlign.Center, lineHeight = 1.15.em, fontFamily = Lilita, fontWeight = FontWeight.Normal, style = MaterialTheme.typography.headlineSmall)
                        if (onClick != null && votes[option] > 0) Text("✋".repeat(votes[option].coerceAtMost(10)), Modifier.clearAndSetSemantics {}, maxLines = 1, style = MaterialTheme.typography.titleLarge)
                        details(option)
                    }
                }
            }
        }
        Box(
            Modifier.align(BiasAlignment(0f, share * 2 - 1)).size(44.dp).shadow(4.dp, CircleShape).background(CardPaper, CircleShape),
            Alignment.Center,
        ) { Text(stringResource(R.string.prefieres_or), color = Ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleLarge) }
    }
}
