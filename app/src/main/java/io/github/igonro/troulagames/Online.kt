package io.github.igonro.troulagames

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.os.Handler
import android.os.Looper
import android.util.AndroidRuntimeException
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import kotlin.concurrent.thread
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Página con la que entran los invitados. Cualquiera puede publicar una copia y ponerla en los ajustes. */
const val DEFAULT_PAGE = "igonro.github.io/troula-games"
private const val CODE_LENGTH = 22
private const val MAX_TITLE_LENGTH = 40
private const val PAGE_TIMEOUT_MS = 6_000

/** Lo que tarda online.js en despedirse de los demás, con algo de margen. */
private const val GOODBYE_MS = 4_000L

/** Si el navegador no se puede abrir ahora, no tiene sentido insistir más a menudo. */
private const val WEB_RETRY_MS = 10_000L

/** Espera máxima tras varios cierres seguidos del proceso del navegador. */
private const val MAX_GONE_RETRY_MS = 12_000L

/** Agrupa cambios rápidos de red antes de reabrir los buzones. */
private const val RECONNECT_DEBOUNCE_MS = 500L

/** Deja que la pantalla de la sala aparezca antes de abrir el navegador, que en un móvil antiguo tarda. */
private const val START_DELAY_MS = 400L

/** Lo que hace falta para entrar en una sala por internet. [code] es secreto: con él se cifra todo. */
data class Invitation(val code: String, val mailbox: String = "") {
    /** Enlace que abre la sala en el navegador, a través de [page]. */
    fun link(page: String = DEFAULT_PAGE): String {
        val own = if (mailbox.isEmpty() || mailbox == pageMailbox(page)) "" else "/$mailbox"
        return "https://$page/#$code$own"
    }
}

private val InvitationCode = Regex("""(?:#|troula://sala/)([A-Za-z0-9]{$CODE_LENGTH})(?:/([\w.:/-]*\w))?(?![\w-])""")

/** Busca una invitación en un enlace o en el mensaje en el que se ha recibido. */
fun parseInvitation(text: String): Invitation? = InvitationCode.find(text)?.let { found ->
    val (code, mailbox) = found.destructured
    val page = text.substring(0, found.range.first).takeLastWhile { !it.isWhitespace() }
    Invitation(code, mailbox.ifEmpty { pageMailbox(cleanAddress(page)) })
}

fun newRoomCode(): String {
    val letters = ('a'..'z') + ('A'..'Z') + ('0'..'9')
    val random = SecureRandom()
    return String(CharArray(CODE_LENGTH) { letters[random.nextInt(letters.size)] })
}

/** Quien monta su propio servidor tiene la página y el buzón en la misma dirección. GitHub Pages solo puede ser la página. */
fun pageMailbox(page: String) = if ('/' in page || '.' !in page || page.endsWith(".github.io")) "" else page

fun cleanAddress(text: String) = text.trim().substringAfter("://").trimEnd('/')

private val Address = Regex("""[A-Za-z0-9-]+(\.[A-Za-z0-9-]+)+(:[0-9]{1,5})?(/[A-Za-z0-9._-]+)*""")

/** Si [text] puede ir en una invitación como página o buzón. */
fun isAddress(text: String) = Address.matches(text)

/** Si [address] responde con la página de los invitados. Un servidor propio la tiene también en la dirección del buzón. */
fun isTroulaPage(address: String): Boolean {
    val connection = try {
        URL("https://$address/").openConnection() as HttpURLConnection
    } catch (_: IOException) {
        return false
    }
    return try {
        connection.connectTimeout = PAGE_TIMEOUT_MS
        connection.readTimeout = PAGE_TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "TroulaGames")
        "js/online.js" in connection.inputStream.bufferedReader().use { it.readText() }
    } catch (_: IOException) {
        false
    } catch (_: IllegalArgumentException) {
        // El puerto no existe.
        false
    } finally {
        connection.disconnect()
    }
}

/**
 * Conexión con otros móviles por internet. Todo lo hace online.js, el mismo código que usa la página de los invitados, en un
 * navegador que no se ve. Así no hace falta añadir a la aplicación una biblioteca de varios megas. Se usa desde el hilo principal.
 */
class Online(context: Context, private val options: JSONObject, private val open: String = "Troula", private val onEvent: (Event, String, String) -> Unit) {
    constructor(context: Context, invitation: Invitation, hosting: Boolean, onEvent: (Event, String, String) -> Unit) :
        this(context, JSONObject().put("code", invitation.code).put("mailbox", invitation.mailbox).put("hosting", hosting), onEvent = onEvent)

    /** Los de online.js y [GONE], cuando Android cierra el navegador y se pierden todas las conexiones. */
    enum class Event { READY, OPEN, MESSAGE, CLOSED, ROOMS, GONE }

    private val context = context.applicationContext
    private val connectivity = this.context.getSystemService(ConnectivityManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    internal var web: WebView? = null
        private set
    private var closed = false
    private var watchingNetwork = false
    private var activeNetwork: Network? = connectivity?.activeNetwork
    private val reconnectPending = Runnable { call("room.reconnect") }

    internal val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            handler.post {
                if (closed || activeNetwork == network) return@post
                activeNetwork = network
                handler.removeCallbacks(reconnectPending)
                handler.postDelayed(reconnectPending, RECONNECT_DEBOUNCE_MS)
            }
        }

        override fun onLost(network: Network) {
            handler.post {
                if (!closed && activeNetwork == network) activeNetwork = null
            }
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun emit(type: String, peer: String, text: String) {
            handler.post { if (!closed) onEvent(Event.valueOf(type.uppercase()), peer, text) }
        }
    }

    /** Entra en la sala. Si ya había entrado, empieza de cero. */
    fun start() {
        if (closed) return
        if (!watchingNetwork && connectivity != null) {
            watchingNetwork = runCatching { connectivity.registerDefaultNetworkCallback(networkCallback) }.isSuccess
        }
        if (web != null) return call("start")
        web = try {
            createWebView()
        } catch (_: AndroidRuntimeException) {
            // El móvil no tiene navegador interno o se está actualizando.
            handler.postDelayed({ if (!closed) onEvent(Event.GONE, "", "") }, WEB_RETRY_MS)
            null
        }
    }

    @SuppressLint("SetJavaScriptEnabled") // Solo ejecuta el código de la propia aplicación.
    private fun createWebView() = WebView(context).apply {
        settings.javaScriptEnabled = true
        webViewClient = object : WebViewClient() {
            override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                view.destroy()
                if (view === web) {
                    web = null
                    if (!closed) onEvent(Event.GONE, "", "")
                }
                return true
            }
        }
        addJavascriptInterface(Bridge(), "app")
        val transport = context.assets.open("online.js").bufferedReader().use { it.readText() }
        val script = """
            var room
            function start() {
              if (room) room.end()
              const mine = $open({ ...$options, emit: (...event) => { if (room === mine) app.emit(...event) } })
              room = mine
            }
            start()
        """
        // El cifrado de los navegadores solo funciona en páginas https.
        loadDataWithBaseURL("https://localhost/", "<script>$transport</script><script>$script</script>", "text/html", "utf-8", null)
    }

    fun send(peer: String, message: String) = call("room.send", peer, message)
    fun close(peer: String) = call("room.close", peer)

    /** Anuncia la sala a cualquiera con [text], o deja de hacerlo si está vacío. */
    fun announce(text: String) = call("room.announce", text)

    private fun call(function: String, vararg arguments: String) {
        if (closed) return
        val target = function.substringBefore('.')
        web?.evaluateJavascript("if (window.$target) $function(${arguments.joinToString(transform = JSONObject::quote)})", null)
    }

    fun close() {
        if (closed) return
        call("room.end")
        closed = true
        if (watchingNetwork) {
            watchingNetwork = false
            connectivity?.unregisterSafely(networkCallback)
        }
        handler.removeCallbacksAndMessages(null)
        val dying = web
        web = null
        if (dying != null) handler.postDelayed({ dying.destroy() }, GOODBYE_MS)
    }
}

private class OnlineLink(private val online: Online, private val peer: String) : Link {
    override fun send(message: String) = online.send(peer, message)
    override fun finish() = close()
    override fun close() = online.close(peer)
}

/** Permite entrar en [room] por internet, además de por la red local. */
class OnlineRoom(context: Context, private val room: HostRoom, val invitation: Invitation, ownPage: String, loadPage: () -> String) {
    /** Enlace para invitar, o nulo si ahora mismo no se puede entrar por internet. */
    val link get() = page?.takeIf { ready }?.let(invitation::link)

    /** La página propia no responde y se usa la normal. */
    var ownPageFailed by mutableStateOf(false)
        private set
    private var page by mutableStateOf(DEFAULT_PAGE.takeIf { ownPage.isEmpty() })
    private var ready by mutableStateOf(false)
    private var closed = false
    private var announcement = ""
    private var retryDelay = RETRY_MS
    private val handler = Handler(Looper.getMainLooper())
    private val links = HashMap<String, OnlineLink>()
    private val online = Online(context, invitation, hosting = true, ::receive)

    /** La página del juego, que se envía a quien entra desde el navegador para que siempre sea la de esta versión. */
    private val gamePage by lazy(loadPage)

    init {
        handler.postDelayed(online::start, START_DELAY_MS)
        if (ownPage.isNotEmpty()) thread(name = "page-check") {
            val works = isTroulaPage(ownPage)
            handler.post {
                if (closed) return@post
                ownPageFailed = !works
                page = if (works) ownPage else DEFAULT_PAGE
            }
        }
    }

    private fun receive(event: Online.Event, peer: String, text: String) {
        if (closed) return
        when (event) {
            Online.Event.READY -> {
                ready = text.isNotEmpty()
                if (ready) retryDelay = RETRY_MS
                online.announce(announcement)
            }
            Online.Event.OPEN -> OnlineLink(online, peer).let {
                retryDelay = RETRY_MS
                links[peer] = it
                room.welcome(it)
            }
            Online.Event.MESSAGE -> links[peer]?.let { receive(it, text) }
            Online.Event.CLOSED -> links.remove(peer)?.let(room::lost)
            Online.Event.GONE -> {
                ready = false
                links.values.toList().also { links.clear() }.forEach(room::lost)
                handler.postDelayed(online::start, retryDelay)
                retryDelay = (retryDelay * 2).coerceAtMost(MAX_GONE_RETRY_MS)
            }
            Online.Event.ROOMS -> Unit
        }
    }

    private fun receive(link: OnlineLink, text: String) {
        val message = try {
            JSONObject(text)
        } catch (_: JSONException) {
            return link.close()
        }
        if (!message.has("page")) return room.receive(link, message)
        thread(name = "page") {
            val page = gamePage
            handler.post { if (!closed) link.send(page) }
        }
    }

    /** Con [room], la sala sale en la lista de salas públicas. */
    fun announce(room: PublicRoom?) {
        announcement = room?.json()?.toString().orEmpty()
        online.announce(announcement)
    }

    fun close() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        online.close()
    }
}

/** Lo que se ve de una sala pública antes de entrar. [game] es el título del juego de ahora, si se está jugando. */
data class PublicRoom(val invitation: Invitation, val host: String, val avatar: Avatar, val players: Int, val max: Int, val game: String) {
    constructor(json: JSONObject) : this(
        Invitation(json.getString("code"), json.getString("mailbox")),
        cleanName(json.getString("host")).ifEmpty { "?" },
        Avatar.parse(json.getString("avatar")) ?: Avatar.of(json.getString("host")),
        json.getInt("players"),
        json.getInt("max"),
        json.getString("game").take(MAX_TITLE_LENGTH),
    )

    fun json(): JSONObject = JSONObject().put("code", invitation.code).put("mailbox", invitation.mailbox)
        .put("host", host).put("avatar", avatar.code).put("players", players).put("max", max).put("game", game)
}

/** Busca salas públicas mientras está abierto. Lo que llega puede haberlo escrito cualquiera: online.js ya ha quitado lo que no vale. */
class RoomFinder(context: Context, mailbox: String) {
    var rooms by mutableStateOf(emptyList<PublicRoom>())
        private set
    var reachable by mutableStateOf(false)
        private set
    private var closed = false
    private var retryDelay = RETRY_MS
    private val handler = Handler(Looper.getMainLooper())
    private val online = Online(context, JSONObject().put("mailbox", mailbox), "Troula.search", ::receive)

    init {
        handler.postDelayed(online::start, START_DELAY_MS)
    }

    private fun receive(event: Online.Event, peer: String, text: String) {
        if (closed) return
        when (event) {
            Online.Event.READY -> {
                reachable = text.isNotEmpty()
                if (reachable) retryDelay = RETRY_MS
            }
            Online.Event.ROOMS -> rooms = JSONArray(text).objects().map(::PublicRoom)
            Online.Event.GONE -> {
                reachable = false
                handler.postDelayed(online::start, retryDelay)
                retryDelay = (retryDelay * 2).coerceAtMost(MAX_GONE_RETRY_MS)
            }
            else -> Unit
        }
    }

    fun close() {
        closed = true
        handler.removeCallbacksAndMessages(null)
        online.close()
    }
}

/** Para entrar en la sala de otro por internet. */
class OnlineDialer(context: Context, invitation: Invitation) : Dialer {
    override val patient = true
    private val online = Online(context, invitation, hosting = false, ::receive)
    private var onOpen: (Link) -> Unit = {}
    private var onMessage: (JSONObject) -> Unit = {}
    private var onClosed: () -> Unit = {}

    override fun dial(onOpen: (Link) -> Unit, onMessage: (JSONObject) -> Unit, onClosed: () -> Unit) {
        this.onOpen = onOpen
        this.onMessage = onMessage
        this.onClosed = onClosed
        online.start()
    }

    private fun receive(event: Online.Event, peer: String, text: String) {
        when (event) {
            Online.Event.READY, Online.Event.ROOMS -> Unit
            Online.Event.OPEN -> onOpen(OnlineLink(online, peer))
            Online.Event.MESSAGE -> try {
                onMessage(JSONObject(text))
            } catch (_: JSONException) {
                // No es la aplicación quien está al otro lado.
            }
            Online.Event.CLOSED, Online.Event.GONE -> onClosed()
        }
    }

    override fun close() = online.close()
}
