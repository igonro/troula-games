package io.github.igonro.troulagames

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.content.pm.PackageInstaller.SessionParams
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val RELEASES = "https://github.com/igonro/troula-games/releases"
private val CheckInterval = 6.hours

/** Busca versiones nuevas en GitHub y las instala. */
class Updater(private val context: Context, private val scope: CoroutineScope, private val releases: String = RELEASES) {
    enum class Search { IDLE, RUNNING, UP_TO_DATE, FAILED }

    /** Pasos de la instalación. En [CONFIRM] se espera a que la persona acepte en la ventana de Android. */
    enum class Step { ASK, DOWNLOAD, CONFIRM, FAILED }

    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private var installation: Job? = null

    /** Versión más reciente, si este móvil no la tiene. Se guarda para seguir avisando sin volver a buscar. */
    var available by mutableStateOf(prefs.getString("version", null)?.takeIf(::isNewer))
        private set
    var automatic by mutableStateOf(prefs.getBoolean("automatic", true))
        private set
    var search by mutableStateOf(Search.IDLE)
        private set

    /** Nulo si no se ha pedido actualizar. */
    var step by mutableStateOf<Step?>(null)
        private set
    var percent by mutableStateOf(0)
        private set

    /** Ventana de Android para aceptar la instalación. Se puede volver a abrir si se ha perdido de vista. */
    var confirmation: Intent? = null
        private set

    /** Permiso para instalar aplicaciones. Antes de Android 8 es general y lo pide el propio instalador. */
    val allowed get() = Build.VERSION.SDK_INT < 26 || context.packageManager.canRequestPackageInstalls()

    fun changeAutomatic(value: Boolean) {
        automatic = value
        prefs.edit { putBoolean("automatic", value) }
    }

    /** Al abrir la aplicación. No repite la búsqueda hasta que pasan unas horas. */
    fun checkIfDue(now: Long = System.currentTimeMillis()) {
        // La versión experimental ofrecería instalar la app normal.
        if (!BuildConfig.UPDATES) return
        val elapsed = now - prefs.getLong("checked", 0)
        // Si se ha atrasado el reloj del móvil, el tiempo sale negativo.
        if (automatic && elapsed !in 0 until CheckInterval.inWholeMilliseconds) check(now)
    }

    fun check(now: Long = System.currentTimeMillis()) {
        if (search == Search.RUNNING) return
        search = Search.RUNNING
        scope.launch {
            search = try {
                available = latest().takeIf(::isNewer)
                prefs.edit {
                    putLong("checked", now)
                    putString("version", available)
                }
                Search.UP_TO_DATE
            } catch (_: IOException) {
                Search.FAILED
            }
        }
    }

    fun ask() {
        step = Step.ASK
    }

    fun cancel() {
        installation?.cancel()
        step = null
    }

    /** [launch] abre la ventana de Android desde la pantalla actual, para que quede encima de ella. */
    fun install(launch: (Intent) -> Unit) {
        step = Step.DOWNLOAD
        percent = 0
        installation = scope.launch {
            step = try {
                if (downloadAndInstall(launch)) null else Step.FAILED
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Además de los fallos de red, el instalador de algunos móviles lanza los suyos.
                Step.FAILED
            }
        }
    }

    /** GitHub redirige a la página de la última versión, así que basta con leer la dirección. */
    private suspend fun latest(): String = withContext(Dispatchers.IO) {
        val connection = connect("$releases/latest")
        try {
            connection.instanceFollowRedirects = false
            connection.requestMethod = "HEAD"
            releasedVersion(connection.getHeaderField("Location")) ?: throw IOException("No release found")
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Pasa el APK al instalador de Android según se descarga, sin guardarlo aparte. Devuelve falso si no se ha podido instalar.
     * Si todo va bien, Android cierra la aplicación antes de que termine.
     */
    private suspend fun downloadAndInstall(launch: (Intent) -> Unit): Boolean {
        val installer = context.packageManager.packageInstaller
        val results = Channel<Intent>(Channel.UNLIMITED)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                results.trySend(intent)
            }
        }
        val action = "${context.packageName}.INSTALL"
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        var session = 0
        try {
            withContext(Dispatchers.IO) {
                val version = latest()
                // Restos de descargas que se quedaron a medias.
                installer.mySessions.forEach { installer.abandonSession(it.sessionId) }
                session = installer.createSession(sessionParams())
                download(version, installer, session)
                // Android añade el resultado al aviso, así que tiene que poder modificarse.
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(
                    context, session, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_UPDATE_CURRENT or mutable,
                )
                installer.openSession(session).use { it.commit(result.intentSender) }
            }
            for (result in results) {
                when (result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
                    PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                        val window = IntentCompat.getParcelableExtra(result, Intent.EXTRA_INTENT, Intent::class.java) ?: return false
                        confirmation = window
                        step = Step.CONFIRM
                        launch(window)
                    }
                    // Si se cancela en la ventana de Android no hace falta explicar nada.
                    PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE_ABORTED -> return true
                    else -> return false
                }
            }
            return false
        } finally {
            context.unregisterReceiver(receiver)
            // Si ya ha terminado, no existe.
            if (session != 0) runCatching { installer.abandonSession(session) }
        }
    }

    private fun sessionParams() = SessionParams(SessionParams.MODE_FULL_INSTALL).apply {
        setAppPackageName(context.packageName)
        // Desde Android 12, una aplicación con permiso para instalar puede actualizarse a sí misma sin preguntar.
        if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(SessionParams.USER_ACTION_NOT_REQUIRED)
    }

    private fun CoroutineScope.download(version: String, installer: PackageInstaller, id: Int) {
        val connection = connect("$releases/download/v$version/troula-games-$version.apk")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${connection.responseCode}")
            val size = connection.contentLength
            installer.openSession(id).use { session ->
                session.openWrite("troula.apk", 0, size.toLong()).use { output ->
                    val input = connection.inputStream
                    val buffer = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        done += read
                        if (size > 0) percent = (done * 100 / size).toInt()
                    }
                    session.fsync(output)
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun connect(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 10_000
        readTimeout = 15_000
        // El de Android incluye el modelo del móvil, que aquí no hace falta.
        setRequestProperty("User-Agent", "TroulaGames")
    }
}

private val ReleaseUrl = Regex("""/releases/tag/v(\d+\.\d+\.\d+)$""")

/** Versión a la que lleva la dirección de una página de Releases. */
fun releasedVersion(url: String?) = url?.let(ReleaseUrl::find)?.groupValues?.get(1)

fun isNewer(version: String, than: String = BuildConfig.VERSION_NAME): Boolean {
    fun parts(text: String) = text.split('.').map(String::toInt)
    return parts(version).zip(parts(than)).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
}
