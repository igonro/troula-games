package io.github.igonro.troulagames

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

const val MAX_NAME_LENGTH = 20

@Composable
fun ConnectScreen(
    settings: Settings,
    /** Se ha abierto una invitación. */
    invited: Boolean,
    /** Ya está en otra sala, de la que saldrá si entra en esta. */
    inRoom: Boolean,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onJoin: () -> Unit,
    onAccept: () -> Unit,
) {
    val context = LocalContext.current
    var denied by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        denied = !granted
        // Sin el permiso, a la sala se puede entrar por internet.
        if (creating) onCreate() else if (granted) onJoin()
    }

    fun connect(create: Boolean) {
        // Desde Android 17 hay que pedir permiso para usar la red local.
        val allowed = Build.VERSION.SDK_INT < 37 ||
            context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED
        when {
            !allowed -> {
                creating = create
                permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
            create -> onCreate()
            else -> onJoin()
        }
    }

    DetailScreen(stringResource(if (invited) R.string.connect_invited else R.string.connect_title), onBack) {
        if (!invited) IconText(R.drawable.ic_connect, stringResource(R.string.connect_help))
        if (invited && inRoom) Text(stringResource(R.string.connect_leaves))
        OutlinedTextField(
            value = settings.playerName,
            onValueChange = { settings.changePlayerName(it.take(MAX_NAME_LENGTH)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.connect_name)) },
            singleLine = true,
            shape = CardShape,
        )
        val hasName = settings.playerName.isNotBlank()
        if (invited) {
            BigButton(stringResource(R.string.connect_accept), onAccept, enabled = hasName)
        } else {
            BigButton(stringResource(R.string.connect_create), { connect(create = true) }, enabled = hasName)
            SecondaryButton(stringResource(R.string.connect_join), { connect(create = false) }, enabled = hasName)
        }
        if (!hasName) Hint(stringResource(R.string.connect_name_needed))
        if (denied) Text(stringResource(R.string.connect_denied), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
fun JoinScreen(onBack: () -> Unit, onInvitation: (Invitation) -> Unit, onRoom: (address: String) -> Unit) {
    val context = LocalContext.current
    val search = remember { RoomSearch(context) }
    DisposableEffect(search) { onDispose { search.stop() } }
    var address by rememberSaveable { mutableStateOf("") }

    DetailScreen(stringResource(R.string.join_title), onBack) {
        if (search.rooms.isEmpty()) {
            Panel {
                Text(stringResource(R.string.join_empty), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.join_empty_hint), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        search.rooms.forEach { room -> BigButton(stringResource(R.string.join_room, room.name), { onRoom(room.address) }) }
        Panel {
            Text(stringResource(R.string.join_manual), color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(
                address,
                { address = it },
                Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.join_address)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                singleLine = true,
                shape = CardShape,
            )
            // Se puede pegar el mensaje entero en el que ha llegado el enlace.
            val invitation = remember(address) { parseInvitation(address) }
            SecondaryButton(
                stringResource(R.string.join_enter),
                { if (invitation != null) onInvitation(invitation) else onRoom(address.trim()) },
                enabled = invitation != null || validAddress(address.trim()),
            )
        }
    }
}

fun validAddress(address: String): Boolean {
    val parts = address.split('.')
    return parts.size == 4 && parts.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }
}

@Composable
private fun IconText(icon: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(painterResource(icon), null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
