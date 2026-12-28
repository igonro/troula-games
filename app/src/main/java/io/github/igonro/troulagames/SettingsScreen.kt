package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ONLINE_HELP = "https://github.com/igonro/troula-games/blob/main/docs/online.md"

@Composable
fun SettingsScreen(settings: Settings, updater: Updater, roomOpen: Boolean, onBack: () -> Unit, onNews: () -> Unit) {
    DetailScreen(stringResource(R.string.settings_title), onBack) {
        Panel {
            Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleLarge)
            Column(Modifier.selectableGroup()) {
                ThemeMode.entries.forEach { mode ->
                    val selected = settings.theme == mode
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .selectable(selected, role = Role.RadioButton) { settings.changeTheme(mode) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected, onClick = null)
                        Text(stringResource(mode.label), Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
        Panel {
            Stepper(stringResource(R.string.settings_scale), settings.scale, 70..130, step = 10, unit = " %", onChange = settings::changeScale)
            Text(stringResource(R.string.settings_scale_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel {
            Choice(stringResource(R.string.settings_quality), Quality.entries, settings.quality, settings::changeQuality) { stringResource(it.label) }
            Text(stringResource(R.string.settings_quality_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Panel {
            Text(stringResource(R.string.settings_games), style = MaterialTheme.typography.titleLarge)
            Toggle(stringResource(R.string.settings_music), settings.music, settings::changeMusic)
            Toggle(stringResource(R.string.settings_sound), settings.sound, settings::changeSound)
            Toggle(stringResource(R.string.settings_vibration), settings.vibration, settings::changeVibration)
        }
        UpdateSettings(updater, roomOpen)
        AdvancedSettings(settings)
        Panel {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onNews),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.news), style = MaterialTheme.typography.titleLarge)
                    Text(
                        stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (settings.unreadNews) {
                    Text(stringResource(R.string.news_unread), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

private enum class Check(@param:StringRes val text: Int?) {
    NONE(null), RUNNING(R.string.advanced_checking), OK(R.string.advanced_ok), FAILED(R.string.advanced_failed),
    INVALID(R.string.advanced_invalid),
    SAVED(R.string.advanced_saved)
}

/** Servidores propios para jugar por internet. Casi nadie los necesita, así que están escondidos. */
@Composable
private fun AdvancedSettings(settings: Settings) = Panel {
    var open by rememberSaveable { mutableStateOf(false) }
    val uris = LocalUriHandler.current
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf(settings.webPage) }
    var mailbox by rememberSaveable { mutableStateOf(settings.mailbox) }
    var check by remember { mutableStateOf(Check.NONE) }

    fun save(newPage: String, newMailbox: String) {
        page = cleanAddress(newPage)
        mailbox = cleanAddress(newMailbox)
        if (!(setOf(page, mailbox) - "").all(::isAddress)) {
            check = Check.INVALID
            return
        }
        settings.changeServers(page, mailbox)
        // Un buzón con ruta no es el de Troula Games, y no tiene ninguna página que comprobar.
        val addresses = setOf(page, mailbox.takeIf { '/' !in it }.orEmpty()) - ""
        check = when {
            addresses.isNotEmpty() -> Check.RUNNING
            mailbox.isNotEmpty() -> Check.SAVED
            else -> Check.NONE
        }
        if (check == Check.RUNNING) scope.launch {
            val works = withContext(Dispatchers.IO) { addresses.all(::isTroulaPage) }
            // Puede haber cambiado algo mientras tanto.
            if (check == Check.RUNNING) check = if (works) Check.OK else Check.FAILED
        }
    }

    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { open = !open },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.advanced_title), Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(if (open) R.string.hide else R.string.advanced_show), color = MaterialTheme.colorScheme.primary)
    }
    if (!open) return@Panel
    Text(stringResource(R.string.advanced_help))
    TextButton({ uris.openUri(ONLINE_HELP) }) { Text(stringResource(R.string.advanced_instructions)) }
    AddressField(stringResource(R.string.advanced_page), page) {
        page = it
        check = Check.NONE
    }
    AddressField(stringResource(R.string.advanced_mailbox), mailbox) {
        mailbox = it
        check = Check.NONE
    }
    check.text?.let { Text(stringResource(it), color = if (check == Check.FAILED || check == Check.INVALID) MaterialTheme.colorScheme.error else Color.Unspecified) }
    BigButton(stringResource(R.string.advanced_save), { save(page, mailbox) }, enabled = check != Check.RUNNING)
    SecondaryButton(stringResource(R.string.advanced_reset), { save("", "") }, enabled = check != Check.RUNNING)
}

@Composable
private fun AddressField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value,
    onChange,
    Modifier.fillMaxWidth(),
    label = { Text(label) },
    placeholder = { Text(stringResource(R.string.advanced_automatic)) },
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
    singleLine = true,
    shape = CardShape,
)

@Composable
fun Toggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}
