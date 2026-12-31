package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val PROJECT = "https://github.com/igonro/troula-games"
private const val FEEDBACK = "$PROJECT/issues/new/choose"
private const val PRIVACY = "$PROJECT/blob/main/docs/privacidad.md"

/** Los textos completos van en la aplicación, porque las licencias piden que acompañen a cada copia. */
enum class License(@param:StringRes val title: Int, val file: String) {
    GPL(R.string.about_gpl, "gpl.txt"), APACHE(R.string.about_apache, "apache.txt"), OFL(R.string.about_ofl, "ofl.txt")
}

@Composable
fun AboutScreen(onBack: () -> Unit, onRead: (License) -> Unit) {
    val uris = LocalUriHandler.current
    DetailScreen(stringResource(R.string.about_title), onBack) {
        Panel {
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.about_version, BuildConfig.VERSION_NAME),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Text(stringResource(R.string.about_beta))
            BigButton(stringResource(R.string.about_feedback), { uris.openUri(FEEDBACK) })
            SecondaryButton(stringResource(R.string.about_project), { uris.openUri(PROJECT) })
        }
        Panel {
            Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.about_privacy_text))
            TextButton({ uris.openUri(PRIVACY) }) { Text(stringResource(R.string.about_privacy_more)) }
        }
        Panel {
            Text(stringResource(R.string.about_license), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.about_license_text))
            LicenseButton(License.GPL, onRead)
        }
        Panel {
            Text(stringResource(R.string.about_others), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.about_others_apache))
            LicenseButton(License.APACHE, onRead)
            Text(stringResource(R.string.about_others_ofl))
            LicenseButton(License.OFL, onRead)
        }
    }
}

@Composable
private fun LicenseButton(license: License, onRead: (License) -> Unit) =
    TextButton({ onRead(license) }) { Text(stringResource(license.title)) }

/** Por párrafos, para que un móvil modesto no tenga que medir de golpe toda la licencia. */
@Composable
fun LicenseScreen(license: License, onBack: () -> Unit) = Box(Modifier.fillMaxSize()) {
    val assets = LocalContext.current.assets
    val paragraphs by produceState(emptyList<String>(), license) {
        value = withContext(Dispatchers.IO) { licenseParagraphs(assets.open("licencias/${license.file}").bufferedReader().use { it.readText() }) }
    }
    Fondo()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        DetailHeader(stringResource(license.title), onBack)
        LazyColumn(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 600.dp).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(paragraphs) { Text(it) }
        }
    }
}

/** Los originales cortan las líneas a 80 letras, que en un móvil quedarían a trozos. */
internal fun licenseParagraphs(text: String): List<String> = text.split(Regex("""\n\s*\n""")).map { paragraph ->
    paragraph.lines().map(String::trim).filterNot { line -> line.all { it == '-' } }.joinToString(" ")
}.filter(String::isNotEmpty)
