package io.github.igonro.troulagames

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.IOException
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

/** Siempre el mismo, para poder entrar escribiendo solo la dirección. */
const val ROOM_PORT = 47_613
const val MAX_ROOM_PLAYERS = 20
private const val CONNECT_TIMEOUT_MS = 4_000
const val RETRY_MS = 1_500L

data class RoomPlayer(val name: String, val online: Boolean, val bot: Boolean = false)

/** Lo que un móvil sabe de la sala. Sin [view], la partida en curso empezó antes de que entrara. */
class RoomState(
    val players: List<RoomPlayer>,
    val you: Int,
    /** Número de la partida, para no mezclar lo que se escribe en una con la siguiente. */
    val match: Int,
    val game: Game?,
    val view: JSONObject?,
) {
    constructor(json: JSONObject) : this(
        json.getJSONArray("players").objects().map { RoomPlayer(it.getString("name"), it.getBoolean("online"), it.optBoolean("bot")) },
        json.getInt("you"),
        json.getInt("match"),
        json.optString("game").takeIf(String::isNotEmpty)?.let(Game::valueOf),
        json.optJSONObject("view"),
    )
}

fun JSONArray.objects() = List(length()) { getJSONObject(it) }
fun JSONArray.strings() = List(length()) { getString(it) }
fun JSONArray.ints() = List(length()) { getInt(it) }

/**
 * Partida de varios móviles. Solo existe en el del anfitrión, que recibe las acciones y prepara lo que ve cada uno.
 * Los jugadores se identifican por su posición y el anfitrión es el 0. Las acciones llegan de otros móviles, así
 * que hay que ignorar las que no tengan sentido.
 */
interface RoomGame {
    fun view(player: Int): JSONObject
    fun act(player: Int, action: JSONObject)

    /** Cada cuánto hay que llamar a [tick], si el juego avanza sin que nadie toque nada. */
    val tickMs: Long get() = 0
    fun tick() = Unit

    /** Monedas que gana cada persona cuando se juega dentro del Modo Esmorga, o null si aún no ha terminado. */
    val coins: List<Int>? get() = null

    /** Lo que ordena a cada persona en un torneo, si las monedas no bastan. */
    val places: List<Int>? get() = coins

    /** Lo que los demás le dirían en voz alta a un bot sobre qué hacer, en los juegos en los que unos ven lo que hacen otros. */
    fun botHint(player: Int): JSONObject? = null
}

/** Sala a la que está unido este móvil. Todo se usa desde el hilo principal. */
abstract class Room {
    enum class Status { CONNECTING, CONNECTED, RECONNECTING, UNREACHABLE, OTHER_VERSION, FULL, CLOSED }

    var status by mutableStateOf(Status.CONNECTING)
        protected set
    var state by mutableStateOf<RoomState?>(null)
        protected set

    private val handler = Handler(Looper.getMainLooper())

    protected fun onMain(delayMs: Long = 0, block: () -> Unit) {
        handler.postDelayed(block, delayMs)
    }

    /** Como [onMain], pero se puede cancelar. */
    protected fun later(delayMs: Long, block: () -> Unit): () -> Unit {
        val runnable = Runnable(block)
        handler.postDelayed(runnable, delayMs)
        return { handler.removeCallbacks(runnable) }
    }

    abstract fun act(action: JSONObject)
    abstract fun close()
}

class HostRoom(
    name: String,
    private val port: Int = ROOM_PORT,
    /** Archivos para quien entra desde el navegador. */
    private val webFile: (path: String) -> WebFile? = { null },
) : Room() {
    private class Member(val id: String, var name: String, var connection: Link?, val bot: Boolean = false) {
        var lastSent = ""
    }

    private val host = Member("", name, null)
    private val members = mutableListOf(host)
    private val waiting = mutableSetOf<Link>()

    /** Empieza al azar para que los invitados no confundan una partida con la de otra sala que tuvo el mismo código. */
    private var match = Random.nextInt(1 shl 30)
    private var game: Game? = null
    private var engine: RoomGame? = null
    private var seats = emptyList<Member>()
    private val server = ServerSocket()
    private var closed = false

    /** Los bots solo existen en este móvil. Juegan mientras dura la partida. */
    private var bots: BotTable? = null
    private var botCount = 0

    /** Persona de la sala cuya pantalla ve el anfitrión: él mismo o un bot por el que juega un rato. */
    private var shown = host

    init {
        thread(name = "room-server") { accept() }
        broadcast()
    }

    private fun accept() {
        try {
            server.reuseAddress = true
            server.bind(InetSocketAddress(port))
            onMain { if (!closed) status = Status.CONNECTED }
            while (true) {
                val socket = server.accept()
                thread(name = "room-greeter") { greet(socket) }
            }
        } catch (_: IOException) {
            onMain { if (!closed) status = Status.UNREACHABLE }
        }
    }

    /** La aplicación y los navegadores entran por el mismo puerto. Los navegadores empiezan con «GET». */
    private fun greet(socket: Socket) {
        try {
            socket.soTimeout = TIMEOUT_MS
            val input = socket.getInputStream().buffered()
            input.mark(1)
            val isBrowser = input.read() == 'G'.code
            input.reset()
            if (isBrowser && !answerBrowser(input, socket.getOutputStream(), webFile)) {
                socket.close()
                return
            }
            val connection = Connection(
                socket,
                input,
                if (isBrowser) WebFraming else AppFraming,
                onMessage = { from, message -> onMain { receive(from, message) } },
                onClosed = { onMain { lost(it) } },
            )
            onMain { welcome(connection) }
            connection.start()
        } catch (_: IOException) {
            socket.close()
        }
    }

    /** Llega alguien, por la red local o por internet. Aún no ha dicho quién es. */
    fun welcome(connection: Link) {
        if (closed) connection.close() else waiting += connection
    }

    fun receive(connection: Link, message: JSONObject) {
        if (closed) return
        val member = members.find { it.connection === connection }
        if (member != null) {
            message.optJSONObject("act")?.let { act(member, it) }
            return
        }
        waiting -= connection
        val id = message.optString("id")
        val known = members.find { it !== host && it.id == id }
        // Si la llenan los bots, uno deja su sitio a la persona.
        if (known == null && members.size == MAX_ROOM_PLAYERS) members.lastOrNull { it.bot && it !in seats }?.let { members -= it }
        val refusal = when {
            message.optInt("version") != BuildConfig.VERSION_CODE || id.isEmpty() -> Status.OTHER_VERSION
            known == null && members.size == MAX_ROOM_PLAYERS -> Status.FULL
            else -> null
        }
        if (refusal != null) {
            connection.send(JSONObject().put("refused", refusal.name))
            connection.finish()
            return
        }
        val name = message.optString("name").trim().take(MAX_NAME_LENGTH).ifEmpty { "?" }
        if (known == null) {
            members += Member(id, name, connection)
        } else {
            // Vuelve alguien que había perdido la conexión, y quizá la anterior aún no se ha dado por perdida.
            val old = known.connection
            known.connection = connection
            known.name = name
            known.lastSent = ""
            // Si era otra pestaña del navegador, que no vuelva a entrar y a echar a esta.
            old?.send(JSONObject().put("replaced", true))
            old?.finish()
        }
        broadcast()
    }

    fun lost(connection: Link) {
        waiting -= connection
        val member = members.find { it.connection === connection } ?: return
        member.connection = null
        if (member !in seats) members -= member
        broadcast()
    }

    /** Añade un bot, si cabe. [words] le da palabras para escribir. */
    fun addBot(words: () -> List<String>) {
        if (closed || members.size >= MAX_ROOM_PLAYERS) return
        botWords = words
        members += Member("bot${++botCount}", botName(members.map { it.name }), null, bot = true)
        broadcast()
    }

    /** Quita el último bot que no esté jugando. */
    fun removeBot() {
        members.lastOrNull { it.bot && it !in seats }?.let {
            members -= it
            broadcast()
        }
    }

    private var botWords: () -> List<String> = { emptyList() }

    /** Juega por un bot, o vuelve a jugar por sí mismo con 0. [player] es su sitio en la sala. */
    fun viewAs(player: Int) {
        val member = members.getOrNull(player)?.takeIf { it === host || it.bot && it in seats } ?: return
        shown = member
        bots?.puppet = if (member === host) -1 else seats.indexOf(member)
        broadcast()
    }

    fun start(game: Game, create: (names: List<String>) -> RoomGame) {
        seats = members.toList()
        this.game = game
        match++
        val started = create(seats.map { it.name })
        engine = started
        val robots = seats.withIndex().filter { it.value.bot }.associate { it.index to Bot(words = botWords) }
        bots = if (robots.isEmpty()) {
            null
        } else {
            BotTable(game, started, robots, SystemClock::elapsedRealtime, post = { delay, block -> later(delay, block) }) { seat, action -> act(seats[seat], action) }
        }
        broadcast()
        if (started.tickMs > 0) scheduleTick(started)
    }

    private fun scheduleTick(current: RoomGame): Unit = onMain(current.tickMs) {
        if (closed || engine !== current) return@onMain
        current.tick()
        broadcast()
        scheduleTick(current)
    }

    fun endGame() {
        stopBots()
        game = null
        engine = null
        seats = emptyList()
        members.removeAll { it !== host && it.connection == null && !it.bot }
        broadcast()
    }

    private fun stopBots() {
        bots?.stop()
        bots = null
        shown = host
    }

    override fun act(action: JSONObject) = act(shown, action)

    private fun act(member: Member, action: JSONObject) {
        val seat = seats.indexOf(member)
        if (seat < 0) return
        // Un mensaje estropeado no puede cerrar la partida de todos.
        runCatching { engine?.act(seat, action) }
        broadcast()
    }

    /** Envía a cada móvil lo que tiene que ver, si ha cambiado. */
    private fun broadcast() {
        val players = JSONArray(members.map { JSONObject().put("name", it.name).put("online", it === host || it.bot || it.connection != null).put("bot", it.bot) })
        members.forEachIndexed { index, member ->
            if (member.bot) return@forEachIndexed
            // El anfitrión puede estar mirando la pantalla de un bot.
            val looks = if (member === host) shown else member
            val message = JSONObject().put("players", players).put("you", members.indexOf(looks))
                .put("match", match).put("game", game?.name.orEmpty())
            val seat = seats.indexOf(looks)
            if (seat >= 0) message.put("view", engine?.view(seat)?.put("me", seat))
            val text = message.toString()
            if (text == member.lastSent) return@forEachIndexed
            member.lastSent = text
            // El anfitrión pasa por el mismo formato que los demás para que no haya diferencias.
            if (member === host) state = RoomState(JSONObject(text)) else member.connection?.send(text)
        }
        bots?.update()
    }

    override fun close() {
        if (closed) return
        closed = true
        stopBots()
        status = Status.CLOSED
        val bye = JSONObject().put("closed", true)
        members.mapNotNull { it.connection }.forEach {
            it.send(bye)
            it.finish()
        }
        waiting.toList().forEach(Link::close)
        server.close()
    }
}

/** Cómo se llega al anfitrión. Avisa desde cualquier hilo. */
interface Dialer {
    /** Si es normal que tarde en responder, se sigue insistiendo aunque aún no se haya entrado. */
    val patient: Boolean
    fun dial(onOpen: (Link) -> Unit, onMessage: (JSONObject) -> Unit, onClosed: () -> Unit)
    fun close() = Unit
}

/** Por la red local. */
class LocalDialer(private val address: String, private val port: Int = ROOM_PORT) : Dialer {
    override val patient = false

    override fun dial(onOpen: (Link) -> Unit, onMessage: (JSONObject) -> Unit, onClosed: () -> Unit) {
        thread(name = "room-connect") {
            try {
                val socket = Socket()
                socket.connect(InetSocketAddress(address, port), CONNECT_TIMEOUT_MS)
                val connection = Connection(socket, onMessage = { _, message -> onMessage(message) }, onClosed = { onClosed() })
                onOpen(connection)
                connection.start()
            } catch (_: IOException) {
                onClosed()
            }
        }
    }
}

class GuestRoom(private val dialer: Dialer, private val name: String, private val id: String) : Room() {
    private var connection: Link? = null
    private var closed = false

    init {
        connect()
    }

    private fun connect() = dialer.dial(
        onOpen = { new ->
            new.send(JSONObject().put("version", BuildConfig.VERSION_CODE).put("id", id).put("name", name))
            onMain { if (closed) new.close() else connection = new }
        },
        onMessage = { onMain { receive(it) } },
        onClosed = { onMain { retry() } },
    )

    private fun receive(message: JSONObject) {
        if (closed) return
        val refused = message.optString("refused")
        when {
            refused.isNotEmpty() -> stop(Status.valueOf(refused))
            message.has("closed") -> stop(Status.CLOSED)
            message.has("replaced") -> Unit
            else -> {
                state = RoomState(message)
                status = Status.CONNECTED
            }
        }
    }

    /** Si ya había entrado, insiste hasta volver. Si no, avisa de que no se puede. */
    private fun retry() {
        if (closed) return
        connection = null
        if (state == null && !dialer.patient) {
            stop(Status.UNREACHABLE)
        } else {
            status = Status.RECONNECTING
            onMain(RETRY_MS) { if (!closed) connect() }
        }
    }

    private fun stop(reason: Status) {
        closed = true
        status = reason
        connection?.finish()
        dialer.close()
    }

    override fun act(action: JSONObject) {
        connection?.send(JSONObject().put("act", action))
    }

    override fun close() {
        if (!closed) stop(Status.CLOSED)
    }
}
