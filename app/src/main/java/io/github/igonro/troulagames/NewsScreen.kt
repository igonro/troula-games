package io.github.igonro.troulagames

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class News(val version: String, val date: String, val lines: List<String>)

internal fun parseNews(markdown: String): List<News> {
    val locale = Locale.forLanguageTag("es")
    val iso = SimpleDateFormat("yyyy-MM-dd", locale)
    val display = SimpleDateFormat("d 'de' MMMM 'de' yyyy", locale)
    return markdown.split(Regex("(?m)^## ")).drop(1).map { section ->
        val lines = section.lines().filter { it.isNotBlank() }
        val version = lines.first().substringAfter("[").substringBefore("]")
        val date = iso.parse(lines.first().substringAfter(" - "))
        News(version, display.format(date!!), lines.drop(1))
    }
}

@Composable
fun NewsScreen(settings: Settings, onBack: () -> Unit) {
    val assets = LocalContext.current.assets
    var history by remember { mutableStateOf(emptyList<News>()) }
    LaunchedEffect(Unit) {
        history = withContext(Dispatchers.IO) {
            parseNews(assets.open("changelog.md").bufferedReader().use { it.readText() })
        }
        settings.markNewsRead()
    }
    androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
    Fondo()
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        DetailHeader(stringResource(R.string.news), onBack)
        LazyColumn(
            Modifier.align(Alignment.CenterHorizontally).widthIn(max = 600.dp).fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(history, key = { it.version }) { news ->
                NewsPanel(news)
            }
        }
    }
    }
}

@Composable
private fun NewsPanel(news: News) = Panel {
    var open by rememberSaveable { mutableStateOf(news.version == BuildConfig.LATEST_NEWS) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { open = !open },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val label = if (news.version == BuildConfig.VERSION_NAME) R.string.news_current else R.string.settings_version
            Text(stringResource(label, news.version), style = MaterialTheme.typography.titleMedium)
            Text(news.date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(if (open) R.string.hide else R.string.advanced_show), color = MaterialTheme.colorScheme.primary)
    }
    if (open) news.lines.forEach { line ->
        if (line.startsWith("### ")) {
            Text(line.removePrefix("### "), style = MaterialTheme.typography.titleMedium)
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("•")
                Text(line.removePrefix("- "))
            }
        }
    }
}
