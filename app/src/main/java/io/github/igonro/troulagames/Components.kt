package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

val CardShape = RoundedCornerShape(20.dp)

@Composable
fun BackButton(onBack: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onBack, modifier) {
        Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back))
    }
}

@Composable
fun DetailHeader(title: String, onBack: () -> Unit) {
    Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
        BackButton(onBack)
        Text(
            title,
            Modifier.padding(start = 4.dp).semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
        )
    }
}

/** Pantalla con título, botón de volver y contenido que se desplaza si no cabe. Los botones de [actions] están siempre a la vista. */
@Composable
fun DetailScreen(title: String, onBack: () -> Unit, actions: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        DetailHeader(title, onBack)
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()), Alignment.TopCenter) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp),
                Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
        if (actions != null) {
            Column(
                Modifier.widthIn(max = 600.dp).padding(horizontal = 16.dp, vertical = 12.dp).align(Alignment.CenterHorizontally),
                Arrangement.spacedBy(8.dp),
                content = actions,
            )
        }
    }
}

@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Button(onClick, modifier.fillMaxWidth().heightIn(min = 56.dp), enabled, CardShape) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Surface(Modifier.fillMaxWidth(), CardShape, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp), content = content)
    }
}

@Composable
fun PlayersFact(game: Game) {
    val players = if (game.maxPlayers == Int.MAX_VALUE) {
        stringResource(R.string.players_or_more, game.minPlayers)
    } else {
        stringResource(R.string.players_range, game.minPlayers, game.maxPlayers)
    }
    Fact(R.drawable.ic_group, players, stringResource(R.string.players_description, players))
}

@Composable
fun DevicesFact(devices: Devices, short: Boolean = false) {
    val label = stringResource(devices.label)
    Fact(R.drawable.ic_phone, if (short) stringResource(devices.shortLabel) else label, label)
}

@Composable
fun MinutesFact(game: Game) {
    val minutes = stringResource(R.string.minutes, game.minutes)
    Fact(R.drawable.ic_time, minutes, minutes)
}

@Composable
private fun Fact(icon: Int, text: String, description: String) {
    Row(
        Modifier.clearAndSetSemantics { contentDescription = description },
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Icon(painterResource(icon), null, Modifier.size(18.dp))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}
