package io.github.igonro.troulagames

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri

/** Abre un enlace en el navegador aunque también lo pueda abrir esta aplicación. */
fun Context.openBrowser(link: String) = try {
    startActivity(Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_BROWSER).setData(link.toUri()))
} catch (_: ActivityNotFoundException) {
    // No hay ningún navegador.
}

/** Las caras de quienes están en la sala. */
fun Room.portraits(): Map<String, Portrait> = state?.players.orEmpty().associate { it.name to Portrait(it.avatar, photos[it.photo]) }

/** La cara de alguien en un círculo con el color de su sitio. */
@Composable
fun Face(portrait: Portrait, color: Color, size: Dp, modifier: Modifier = Modifier) =
    Box(modifier.size(size).clip(CircleShape).background(color)) { PortraitImage(portrait, Modifier.fillMaxSize()) }

/** Una fila por persona. Al tocarla, se ve quién es y qué se puede hacer con ella. */
@Composable
fun PeopleList(state: RoomState, onPerson: (Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    state.players.forEachIndexed { index, player ->
        Surface({ onPerson(index) }, Modifier.fillMaxWidth(), shape = CardShape, color = Color.Transparent) {
            Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Face(portraitOf(player.name), sideColor(index % SideCount), 44.dp)
                Column(Modifier.weight(1f)) {
                    Text(player.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                    val about = when {
                        index == 0 -> stringResource(R.string.lobby_host)
                        !player.online -> stringResource(R.string.person_offline)
                        player.replaced -> stringResource(R.string.person_replaced)
                        player.away -> stringResource(R.string.person_away)
                        player.handle.isNotEmpty() -> "@${player.handle}"
                        else -> null
                    }
                    if (about != null) Text(about, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
                Text("›", Modifier.padding(horizontal = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

/** Quién es [index] y, si este móvil es el anfitrión, lo que puede hacer con él. */
@Composable
fun PersonDialog(party: Party, state: RoomState, index: Int, onDismiss: () -> Unit) {
    val player = state.players.getOrNull(index) ?: return onDismiss()
    val context = LocalContext.current
    val host = party.room as? HostRoom
    var kicking by remember(player.name) { mutableStateOf(false) }
    fun close(action: () -> Unit) {
        action()
        onDismiss()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (kicking) stringResource(R.string.person_kick_title, player.name) else player.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                if (kicking) {
                    Text(stringResource(if (state.game == null) R.string.person_kick_text else R.string.person_kick_text_playing))
                    return@Column
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    AvatarSprite(player.avatar, Modifier.size(96.dp, 128.dp))
                    val portrait = portraitOf(player.name)
                    if (portrait.photo != null) Face(portrait, sideColor(index % SideCount), 88.dp)
                }
                if (player.handle.isNotEmpty()) {
                    SecondaryButton(stringResource(R.string.person_x, player.handle), { context.openBrowser("https://x.com/${player.handle}") })
                    Text(stringResource(R.string.person_x_unverified), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall)
                }
                if (host == null || index == 0) return@Column
                if (player.bot && state.game != null) SecondaryButton(stringResource(R.string.person_view), { close { host.viewAs(index) } })
                if (!player.bot && !player.online && state.game != null) SecondaryButton(stringResource(R.string.person_stand_in), { close { host.standIn(index) } })
                if (player.app && player.online && !player.bot && state.game == null) SecondaryButton(stringResource(R.string.person_make_host), { close { party.offerHost(index) } })
                if (state.game == null || !player.bot) SecondaryButton(stringResource(R.string.person_kick), { if (player.bot) close { host.removeBot(index) } else kicking = true })
            }
        },
        confirmButton = {
            if (kicking) TextButton({ close { host?.kick(index) } }) { Text(stringResource(R.string.person_kick)) } else TextButton(onDismiss) { Text(stringResource(R.string.close)) }
        },
        dismissButton = if (kicking) ({ TextButton({ kicking = false }) { Text(stringResource(R.string.cancel)) } }) else null,
    )
}

/** Quién juega, para consultarlo durante la partida. */
@Composable
fun PeopleDialog(party: Party, state: RoomState, onDismiss: () -> Unit) {
    var person by remember { mutableIntStateOf(-1) }
    if (person >= 0) return PersonDialog(party, state, person) { person = -1 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.lobby_players)) },
        text = { Column(Modifier.verticalScroll(rememberScrollState())) { PeopleList(state) { person = it } } },
        confirmButton = { TextButton(onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

/** El anfitrión ha pedido a este móvil que siga con la sala. */
@Composable
fun OfferDialog(room: GuestRoom, hostName: String) = AlertDialog(
    onDismissRequest = {},
    icon = { Icon(painterResource(R.drawable.ic_group), null) },
    title = { Text(stringResource(R.string.offer_title)) },
    text = { Text(stringResource(R.string.offer_text, hostName)) },
    confirmButton = { TextButton({ room.answerOffer(true) }) { Text(stringResource(R.string.offer_accept)) } },
    dismissButton = { TextButton({ room.answerOffer(false) }) { Text(stringResource(R.string.offer_decline)) } },
)
