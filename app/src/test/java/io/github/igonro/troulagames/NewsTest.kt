package io.github.igonro.troulagames

import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NewsTest : PlayTest() {
    @Test
    fun packagedHistoryContainsOnlyPublishedVersions() {
        val markdown = rule.activity.assets.open("changelog.md").bufferedReader().use { it.readText() }
        assertFalse(markdown.contains("[Sin publicar]"))
        val history = parseNews(markdown)
        assertEquals(BuildConfig.LATEST_NEWS, history.first().version)
        assertEquals(history.size, history.distinctBy { it.version }.size)
        assertEquals("22 de diciembre de 2026", history.last().date)
        history.forEach { entry ->
            assertTrue(entry.lines.any { it.startsWith("- ") })
        }
    }

    @Test
    fun readsNewsAndExpandsAnOlderVersion() {
        tapIcon("Ajustes")
        scrollTo("Novedades")
        shows("Sin leer")
        tap("Novedades")
        rule.waitUntil(5000) { !Settings(rule.activity).unreadNews }
        shows("Ocultar")
        val oldest = "Versión 0.1.0"
        rule.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(oldest))
        tap(oldest)
        rule.onNodeWithText("Primera vista del catálogo", substring = true).assertExists()
        tapIcon("Volver")
        scrollTo("Novedades")
        rule.onNodeWithText("Sin leer").assertDoesNotExist()
    }
}
