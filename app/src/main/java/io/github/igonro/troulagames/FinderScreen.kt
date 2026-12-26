package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Lo que tardan en anunciarse todas las salas, con algo de margen para conectar. */
private const val SEARCH_MS = 9_000L

/** Salas públicas que hay abiertas ahora mismo en internet. */
@Composable
fun FinderScreen(settings: Settings, onBack: () -> Unit, onRoom: (Invitation) -> Unit, onCreate: () -> Unit) {
    val context = LocalContext.current
    val finder = remember { RoomFinder(context, settings.mailbox.ifEmpty { pageMailbox(settings.webPage) }) }
    DisposableEffect(finder) { onDispose(finder::close) }
    var waited by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(SEARCH_MS)
        waited = true
    }
    DetailScreen(stringResource(R.string.finder_title), onBack, actions = { BigButton(stringResource(R.string.finder_create), onCreate) }) {
        finder.rooms.forEach { room -> PublicRoomCard(room) { onRoom(room.invitation) } }
        if (finder.rooms.isEmpty()) {
            if (waited) {
                Panel {
                    Text(stringResource(if (finder.reachable) R.string.finder_empty else R.string.finder_offline), style = MaterialTheme.typography.titleLarge)
                    if (finder.reachable) Text(stringResource(R.string.finder_empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.finder_searching))
                }
            }
        }
        Text(stringResource(R.string.finder_notice), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PublicRoomCard(room: PublicRoom, onClick: () -> Unit) {
    val full = room.players >= room.max
    Surface(onClick, Modifier.fillMaxWidth().alpha(if (full) 0.6f else 1f), enabled = !full, shape = CardShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Face(Portrait(room.avatar), sideColor(0), 52.dp)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.join_room, room.host), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        full -> stringResource(R.string.room_full)
                        room.game.isEmpty() -> stringResource(R.string.finder_choosing)
                        else -> stringResource(R.string.finder_playing, room.game)
                    },
                    maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                )
            }
            Text("${room.players}/${room.max}", style = MaterialTheme.typography.titleLarge)
        }
    }
}
