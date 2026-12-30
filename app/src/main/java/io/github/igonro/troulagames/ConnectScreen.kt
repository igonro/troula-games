package io.github.igonro.troulagames

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp

const val MAX_NAME_LENGTH = 20

@Composable
fun ConnectScreen(
    party: Party,
    /** Se ha abierto una invitación. */
    invited: Boolean,
    /** Ya está en otra sala, de la que saldrá si entra en esta. */
    inRoom: Boolean,
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onRoom: () -> Unit,
    onInvitation: (Invitation) -> Unit,
    onFind: () -> Unit,
    onProfile: () -> Unit,
    onAccept: () -> Unit,
) {
    val context = LocalContext.current
    val settings = party.settings
    val wifi = party.wifi
    var access by remember { mutableStateOf(canUseLocalNetwork(context)) }
    var scanning by remember { mutableStateOf(false) }
    var fallback by rememberSaveable { mutableStateOf(false) }
    var manual by rememberSaveable { mutableStateOf(false) }
    var address by rememberSaveable { mutableStateOf("") }
    var pending by remember { mutableStateOf<WifiTicket?>(null) }
    var local by rememberSaveable { mutableStateOf<String?>(null) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val denied = stringResource(R.string.join_denied)
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        access = allowed
        if (creating) onCreate()
        else if (allowed) local?.let { party.joinRoom(it); onRoom() }
        else wifi.error = denied
        local = null
        creating = false
    }
    fun join(ip: String) {
        if (android.os.Build.VERSION.SDK_INT < 37 || access) {
            party.joinRoom(ip)
            onRoom()
        } else {
            local = ip
            permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
        }
    }
    var waitingWifi by rememberSaveable { mutableStateOf(false) }
    val connect = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        access = canUseLocalNetwork(context)
        val info = pending
        pending = null
        if (info == null) wifi.error = "Vuelve a escanear el QR de la sala."
        else if (access && wifiPermissions().all { grants[it] == true }) {
            waitingWifi = true
            party.joinWifi(info)
        }
        else wifi.error = "Para entrar, permite la conexión a dispositivos cercanos o usa los QR sin la app."
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        scanning = it
        fallback = it
        if (!it) wifi.error = "Sin permiso de cámara puedes entrar por wifi o pegar el enlace."
    }
    val search = remember(access, invited) { if (access && !invited) RoomSearch(context) else null }
    DisposableEffect(search) { onDispose { search?.stop() } }
    val editing = rememberSaveable { settings.playerName.isBlank() }
    val hasName = settings.playerName.isNotBlank()
    fun back() {
        when {
            wifi.busy -> wifi.close()
            scanning -> scanning = false
            manual -> manual = false
            fallback -> { fallback = false; wifi.error = null }
            else -> onBack()
        }
    }
    BackHandler(scanning || fallback || manual || wifi.busy, ::back)
    LaunchedEffect(party.room, wifi.busy) {
        if (waitingWifi && !wifi.busy) {
            waitingWifi = false
            if (party.room is GuestRoom && !invited) onRoom()
        }
    }
    DetailScreen(stringResource(if (invited) R.string.connect_invited else R.string.connect_title), ::back) {
        if (wifi.busy) {
            Hint(stringResource(R.string.connect_wait))
            SecondaryButton(stringResource(R.string.cancel), wifi::close)
            return@DetailScreen
        }
        if (scanning) {
            ScanQr { raw ->
                scanning = false
                val text = raw.orEmpty()
                val info = WifiTicket.parse(text)
                val invitation = parseInvitation(text)
                val ip = cleanAddress(text).removeSuffix(":$ROOM_PORT")
                when {
                    info != null -> {
                        pending = info
                        connect.launch(requestedWifiPermissions(context))
                    }
                    invitation != null -> onInvitation(invitation)
                    privateAddress(ip) -> join(ip)
                    else -> wifi.error = "No se pudo leer la invitación. Comprueba el QR y el permiso de cámara."
                }
            }
            SecondaryButton(stringResource(R.string.connect_other), { scanning = false })
            return@DetailScreen
        }
        if (invited && inRoom) Panel { Text(stringResource(R.string.connect_leaves)) }
        if (!fallback || !hasName || invited) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.profile_title)
            Surface(onProfile, Modifier.semantics { contentDescription = label }, shape = CircleShape) {
                Face(remember(settings.profile) { Portrait(settings.avatar, decodePhoto(settings.profile.photo)) }, sideColor(0), 56.dp)
            }
            if (!hasName || editing) Box(Modifier.weight(1f)) { NameField(settings) }
            else {
                Box(Modifier.weight(1f)) { Text(settings.playerName, style = MaterialTheme.typography.titleLarge) }
                TextButton(onProfile) { Text(stringResource(R.string.connect_edit)) }
            }
        }
        if (!hasName) Hint(stringResource(R.string.connect_name_needed))
        if (invited) {
            BigButton(stringResource(R.string.connect_accept), onAccept, enabled = hasName)
            return@DetailScreen
        }
        wifi.error?.let { Hint(it) }
        BigButton(if (fallback) stringResource(R.string.connect_again) else stringResource(R.string.connect_scan), {
            wifi.error = null
            camera.launch(Manifest.permission.CAMERA)
        }, enabled = hasName)
        if (!fallback) SecondaryButton(stringResource(R.string.connect_create), {
            if (android.os.Build.VERSION.SDK_INT < 37 || access) onCreate() else {
                creating = true
                permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK)
            }
        }, enabled = hasName)
        if (android.os.Build.VERSION.SDK_INT >= 37 && !access) TextButton({ permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }) { Text(stringResource(R.string.connect_search)) }
        if (search != null && search.rooms.isNotEmpty()) Panel {
            Text(stringResource(R.string.connect_same_wifi), style = MaterialTheme.typography.titleLarge)
            search.rooms.forEach { room ->
                SecondaryButton(stringResource(R.string.join_room, room.name), { join(room.address) }, enabled = hasName)
            }
        }
        if (!fallback) TextButton(onFind, Modifier.fillMaxWidth(), enabled = hasName) { Text(stringResource(R.string.finder_open)) }
        TextButton({ manual = !manual }, Modifier.fillMaxWidth(), enabled = hasName) { Text(stringResource(R.string.connect_paste)) }
        if (!manual || !hasName) return@DetailScreen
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
            val local = cleanAddress(address).removeSuffix(":$ROOM_PORT")
            SecondaryButton(
                stringResource(R.string.join_enter),
                { if (invitation != null) onInvitation(invitation) else join(local) },
                enabled = invitation != null || validAddress(local),
            )
        }
    }
}

fun validAddress(address: String): Boolean {
    val parts = address.split('.')
    return parts.size == 4 && parts.all { part -> part.toIntOrNull()?.let { it in 0..255 } == true }
}
