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
import androidx.compose.material3.TextButton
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
            Steps(game)
        }
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            if (game.devices != Devices.ONE) {
                TextButton(onConnect, Modifier.fillMaxWidth()) { Text(stringResource(R.string.connect_title)) }
            }
            BigButton(
                stringResource(if (game.playable) R.string.play else R.string.game_coming_soon),
                onPlay,
                enabled = game.playable,
            )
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

@Composable
private fun Steps(game: Game) {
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
            style = MaterialTheme.typography.titleLarge,
        )
        stringArrayResource(game.steps).forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(28.dp).background(game.color, CircleShape), Alignment.Center) {
                    Text("${index + 1}", color = Ink, style = MaterialTheme.typography.labelLarge)
                }
                Text(step, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
