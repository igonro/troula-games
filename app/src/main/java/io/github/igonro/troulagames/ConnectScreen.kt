package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

private const val MAX_NAME_LENGTH = 20

// Estas pantallas solo muestran el flujo: la conexión local se implementará con el primer juego que la use.

@Composable
fun ConnectScreen(settings: Settings, onBack: () -> Unit, onCreate: () -> Unit, onJoin: () -> Unit) {
    DetailScreen(stringResource(R.string.connect_title), onBack) {
        Notice()
        IconText(R.drawable.ic_wifi, stringResource(R.string.connect_wifi))
        OutlinedTextField(
            value = settings.playerName,
            onValueChange = { settings.changePlayerName(it.take(MAX_NAME_LENGTH)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.connect_name)) },
            singleLine = true,
            shape = CardShape,
        )
        BigButton(stringResource(R.string.connect_create), onCreate)
        OutlinedButton(onJoin, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = CardShape) {
            Text(stringResource(R.string.connect_join), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
fun LobbyScreen(playerName: String, onBack: () -> Unit) {
    DetailScreen(stringResource(R.string.lobby_title), onBack) {
        Notice()
        Panel {
            Text(stringResource(R.string.lobby_players), style = MaterialTheme.typography.titleLarge)
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_phone), null)
                Text(
                    playerName.ifBlank { stringResource(R.string.connect_name_default) },
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(stringResource(R.string.lobby_host), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text(stringResource(R.string.lobby_waiting), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BigButton(stringResource(R.string.lobby_choose_game), onClick = {}, enabled = false)
    }
}

@Composable
fun JoinScreen(onBack: () -> Unit) {
    DetailScreen(stringResource(R.string.join_title), onBack) {
        Notice()
        Panel {
            Text(stringResource(R.string.join_empty), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.join_empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Notice() {
    Text(
        stringResource(R.string.connect_preview),
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.titleSmall,
    )
}

@Composable
private fun IconText(icon: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
