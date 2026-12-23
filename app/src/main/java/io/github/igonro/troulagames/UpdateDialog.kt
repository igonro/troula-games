package io.github.igonro.troulagames

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri

/** Mientras se actualiza no se puede empezar a jugar, porque Android cierra la aplicación al terminar. */
@Composable
fun UpdateDialog(updater: Updater) {
    val step = updater.step ?: return
    val context = LocalContext.current
    // El permiso se da en los ajustes de Android. Si se pide al instalar, esa pantalla se queda abierta encima de la aplicación.
    val permission = rememberLauncherForActivityResult(StartActivityForResult()) {
        if (updater.allowed) updater.install(context::startActivity)
    }

    fun update() {
        if (updater.allowed) return updater.install(context::startActivity)
        try {
            permission.launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, "package:${context.packageName}".toUri()))
        } catch (_: ActivityNotFoundException) {
            updater.install(context::startActivity)
        }
    }

    val asking = step == Updater.Step.ASK || step == Updater.Step.FAILED
    AlertDialog(
        onDismissRequest = updater::cancel,
        title = { Text(stringResource(if (step == Updater.Step.FAILED) R.string.update_failed_title else R.string.update_title)) },
        text = {
            when (step) {
                Updater.Step.ASK -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (!updater.allowed) Text(stringResource(R.string.update_permission))
                    Text(stringResource(R.string.update_ask))
                }
                Updater.Step.DOWNLOAD -> Column(Modifier.keepScreenOn(), Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(R.string.update_download, updater.percent))
                    LinearProgressIndicator(
                        { updater.percent / 100f },
                        Modifier.fillMaxWidth(),
                        trackColor = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                Updater.Step.CONFIRM -> Text(stringResource(R.string.update_confirm))
                Updater.Step.FAILED -> Text(stringResource(R.string.update_failed))
            }
        },
        confirmButton = {
            val label = when (step) {
                Updater.Step.ASK -> R.string.update_now
                Updater.Step.DOWNLOAD -> null
                Updater.Step.CONFIRM -> R.string.update_continue
                Updater.Step.FAILED -> R.string.update_retry
            }
            if (label != null) {
                TextButton({ if (asking) update() else updater.confirmation?.let(context::startActivity) }) {
                    Text(stringResource(label))
                }
            }
        },
        dismissButton = {
            TextButton(updater::cancel) { Text(stringResource(if (step == Updater.Step.ASK) R.string.update_later else R.string.cancel)) }
        },
        // Un toque fuera por error no debe cortar la descarga.
        properties = DialogProperties(dismissOnClickOutside = asking),
    )
}

/** Ajustes de las actualizaciones. Con una sala abierta no se instalan, porque se cerraría para todos. */
@Composable
fun UpdateSettings(updater: Updater, roomOpen: Boolean) = Panel {
    Text(stringResource(R.string.update_settings), style = MaterialTheme.typography.titleLarge)
    Toggle(stringResource(R.string.update_automatic), updater.automatic, updater::changeAutomatic)
    val version = updater.available
    val message = when {
        version != null && roomOpen -> R.string.update_room
        version != null -> null
        updater.search == Updater.Search.UP_TO_DATE -> R.string.update_none
        updater.search == Updater.Search.FAILED -> R.string.update_search_failed
        else -> null
    }
    if (message != null) Text(stringResource(message), style = MaterialTheme.typography.bodyMedium)
    if (version != null) {
        BigButton(stringResource(R.string.update_to, version), updater::ask, enabled = !roomOpen)
    } else {
        val searching = updater.search == Updater.Search.RUNNING
        SecondaryButton(
            stringResource(if (searching) R.string.update_searching else R.string.update_search),
            { updater.check() },
            enabled = !searching,
        )
    }
}
