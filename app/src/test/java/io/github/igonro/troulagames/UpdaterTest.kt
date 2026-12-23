package io.github.igonro.troulagames

import android.content.Context
import android.os.Build
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import java.net.ServerSocket
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24, 35], qualifiers = "es")
class UpdaterTest {
    @get:Rule
    val rule = createComposeRule()

    private val context: Context = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val server = ServerSocket(0)
    private val requests = CopyOnWriteArrayList<String>()

    /** Lo que responde GitHub a cada petición, sin el cuerpo. */
    private var released = "9.1.0"
    private var apk = "HTTP/1.1 200 OK\r\nContent-Length: 4\r\n\r\nabcd"

    init {
        thread(isDaemon = true) {
            runCatching {
                while (true) server.accept().use { socket ->
                    val request = socket.getInputStream().bufferedReader().run { readLine().also { while (readLine().isNotEmpty()) Unit } }
                    requests += request.substringBeforeLast(' ')
                    val answer = if (request.startsWith("HEAD")) {
                        "HTTP/1.1 302 Found\r\nLocation: https://github.com/a/b/releases/tag/v$released\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
                    } else {
                        apk
                    }
                    socket.getOutputStream().run { write(answer.toByteArray()); flush() }
                }
            }
        }
    }

    @After
    fun close() {
        scope.cancel()
        server.close()
    }

    private fun updater() = Updater(context, scope, "http://127.0.0.1:${server.localPort}/releases")

    private fun until(condition: () -> Boolean) {
        val limit = System.nanoTime() + 10_000_000_000
        while (!condition()) {
            check(System.nanoTime() < limit) { "No ha pasado lo esperado" }
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(10))
            Thread.sleep(5)
        }
    }

    private fun Updater.finishSearch() = until { search != Updater.Search.RUNNING }

    @Test
    fun readsAndComparesVersions() {
        assertEquals("0.29.0", releasedVersion("https://github.com/igonro/troula-games/releases/tag/v0.29.0"))
        assertNull(releasedVersion("https://wifi.example.com/login"))
        assertNull(releasedVersion(null))
        assertTrue(isNewer("0.10.0", "0.9.9"))
        assertTrue(isNewer("1.0.0", "0.29.3"))
        assertFalse(isNewer("0.29.0", "0.29.0"))
        assertFalse(isNewer("0.28.9", "0.29.0"))
    }

    @Test
    fun searchesOnlyOnceEveryFewHours() {
        val now = System.currentTimeMillis()
        updater().run { checkIfDue(now); finishSearch(); assertEquals("9.1.0", available) }
        // Al volver a abrirla sigue avisando sin buscar otra vez.
        updater().run { checkIfDue(now + 3_600_000); finishSearch(); assertEquals("9.1.0", available) }
        assertEquals(listOf("HEAD /releases/latest"), requests)
        updater().run { checkIfDue(now + 7 * 3_600_000); finishSearch() }
        assertEquals(2, requests.size)
        updater().changeAutomatic(false)
        updater().run { checkIfDue(now + 24 * 3_600_000); finishSearch() }
        assertEquals(2, requests.size)
    }

    @Test
    fun retriesNextTimeIfThereIsNoInternet() {
        val now = System.currentTimeMillis()
        Updater(context, scope, "http://127.0.0.1:1/releases").run {
            checkIfDue(now)
            finishSearch()
            assertEquals(Updater.Search.FAILED, search)
        }
        updater().run { checkIfDue(now + 1000); finishSearch(); assertEquals("9.1.0", available) }
    }

    @Test
    fun saysWhenThereIsNothingNew() {
        released = BuildConfig.VERSION_NAME
        val updater = updater()
        rule.setContent { TroulaTheme(false) { UpdateSettings(updater, roomOpen = false) } }
        rule.onNodeWithText("Buscar actualizaciones").performClick()
        updater.finishSearch()
        rule.onNodeWithText("Ya tienes la última versión.").assertIsDisplayed()
        assertNull(updater.available)
    }

    @Test
    fun downloadsTheNewVersionAndHandsItToAndroid() {
        // En un móvil lo concede Android al instalar, pero Robolectric no lo hace en las versiones antiguas.
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions("${context.packageName}.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION")
        val updater = updater()
        updater.check()
        updater.finishSearch()
        updater.ask()
        rule.setContent { TroulaTheme(false) { UpdateDialog(updater) } }
        // Sin permiso, primero explica cómo darlo.
        if (Build.VERSION.SDK_INT >= 26) {
            rule.onNodeWithText("Android te pedirá permiso", substring = true).assertIsDisplayed()
            shadowOf(context.packageManager).setCanRequestPackageInstalls(true)
        }
        rule.onNodeWithText("Actualizar").performClick()
        until { "GET /releases/download/v9.1.0/troula-games-9.1.0.apk" in requests && updater.percent == 100 }
        updater.cancel()
        until { context.packageManager.packageInstaller.mySessions.isEmpty() }
        assertNull(updater.step)
    }

    @Test
    fun explainsWhenTheDownloadFails() {
        apk = "HTTP/1.1 404 Not Found\r\nContent-Length: 0\r\n\r\n"
        val updater = updater()
        updater.install {}
        until { updater.step == Updater.Step.FAILED }
        rule.setContent { TroulaTheme(false) { UpdateDialog(updater) } }
        rule.onNodeWithText("Reintentar").assertIsDisplayed()
        assertTrue(context.packageManager.packageInstaller.mySessions.isEmpty())
    }
}
