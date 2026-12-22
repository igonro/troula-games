package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
fun GameScreen(game: Game, onBack: () -> Unit, onPlay: () -> Unit, onConnect: () -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalContentColor provides Ink) { Hero(game, onBack) }
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(20.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(R.string.game_how_to_play),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                HowToPlay(game)
            }
        }
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            val connect = stringResource(R.string.connect_title)
            when {
                !game.playsOnOnePhone -> BigButton(connect, onConnect)
                game.playsInRoom -> SecondaryButton(connect, onConnect)
            }
            if (game.playsOnOnePhone) BigButton(stringResource(R.string.play), onPlay)
        }
    }
}

@Composable
private fun Hero(game: Game, onBack: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(game.color),
    ) {
        Icon(
            painterResource(game.icon),
            contentDescription = null,
            Modifier.align(Alignment.TopEnd).offset(24.dp, 24.dp).size(176.dp).rotate(-12f),
        )
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
            BackButton(onBack, Modifier.padding(4.dp))
            Column(
                Modifier.padding(start = 20.dp, top = 112.dp, end = 20.dp, bottom = 24.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(game.title),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(stringResource(game.tagline), style = MaterialTheme.typography.bodyLarge)
                FlowRow(
                    Modifier.padding(top = 4.dp),
                    Arrangement.spacedBy(20.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    PlayersFact(game)
                    DevicesFact(game.devices)
                }
            }
        }
    }
}

/** Un apartado de las instrucciones. El primero no tiene título. */
class RulesSection(val title: String, val steps: List<String>)

fun rulesSections(steps: List<String>): List<RulesSection> {
    val sections = mutableListOf<RulesSection>()
    var title = ""
    var pending = mutableListOf<String>()
    for (step in steps + "# ") {
        if (step.startsWith("#")) {
            sections += RulesSection(title, pending)
            title = step.drop(1).trim()
            pending = mutableListOf()
        } else {
            pending += step
        }
    }
    return sections
}

/** Instrucciones del juego, con un apartado por modalidad. */
@Composable
fun HowToPlay(game: Game) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    rulesSections(stringArrayResource(game.steps).toList()).forEach { section ->
        if (section.title.isNotEmpty()) {
            Text(section.title, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        section.steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (section.steps.size > 1) {
                    Box(Modifier.size(28.dp).background(game.color, CircleShape), Alignment.Center) {
                        Text("${index + 1}", color = Ink, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(step, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
