package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AboutTest : PlayTest() {
    @Test
    fun packagesTheFullLicenses() {
        val last = mapOf("gpl.txt" to "why-not-lgpl.html", "apache.txt" to "limitations under the License.", "ofl.txt" to "OTHER DEALINGS IN THE FONT SOFTWARE.")
        last.forEach { (file, end) ->
            val text = rule.activity.assets.open("licencias/$file").bufferedReader().use { it.readText() }
            assertTrue(file, end in licenseParagraphs(text).last())
        }
    }

    @Test
    fun joinsTheLinesOfEachParagraph() {
        assertEquals(listOf("Uno dos", "Tres"), licenseParagraphs("  Uno\n  dos\n\n-----\n\nTres\n-----\n"))
    }

    @Test
    fun opensALicenseAndComesBack() {
        tapIcon("Ajustes")
        scrollTo("Acerca de")
        tap("Acerca de")
        scrollTo("Licencia GPL 3.0")
        tap("Licencia GPL 3.0")
        tapIcon("Volver")
        // Sigue donde estaba, sin saltar arriba.
        shows("Licencia GPL 3.0")
    }
}
