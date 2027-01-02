package io.github.igonro.troulagames

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Base64
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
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

data class RoomPlayer(
    val name: String,
    val online: Boolean,
    val bot: Boolean = false,
    val avatar: Avatar = Avatar.of(name),
    /** Cuenta de X, o nada. Nadie comprueba que sea suya. */
    val handle: String = "",
    /** Clave de su foto en [Room.photos], o nada. */
    val photo: String = "",
    /** Juega desde la aplicación, así que podría ser el anfitrión. */
    val app: Boolean = false,
    /** Es una persona, pero ahora juega un bot en su lugar. */
    val replaced: Boolean = false,
    /** Lleva un rato sin tocar nada. */
    val away: Boolean = false,
) {
    constructor(json: JSONObject) : this(
        json.getString("name"), json.getBoolean("online"), json.optBoolean("bot"),
        Avatar.parse(json.optString("avatar")) ?: Avatar.of(json.getString("name")), json.optString("x"), json.optString("photo"), json.optBoolean("app"),
        json.optBoolean("replaced"), json.optBoolean("away"),
    )
}

/** Quién puede entrar en una sala. */
enum class Access(@param:StringRes val label: Int, @param:StringRes val help: Int) {
    /** Sale en la lista de salas públicas. */
    PUBLIC(R.string.access_public, R.string.access_public_help),
    /** Solo quien tenga el enlace. */
    PRIVATE(R.string.access_private, R.string.access_private_help),
    /** Nadie más. Quien ya está dentro puede volver si se le corta. */
    CLOSED(R.string.access_closed, R.string.access_closed_help),
}

/** Lo que recibe quien pasa a ser el anfitrión para seguir con la misma sala. */
class Handover(val access: Access, val banned: List<String>, val bots: Int, val invitation: Invitation?) {
    constructor(json: JSONObject) : this(
        Access.valueOf(json.getString("access")), json.getJSONArray("banned").strings(), json.getInt("bots"),
        json.optString("code").takeIf(String::isNotEmpty)?.let { Invitation(it, json.optString("mailbox")) },
    )

    fun json(): JSONObject = JSONObject().put("access", access.name).put("banned", JSONArray(banned)).put("bots", bots)
        .put("code", invitation?.code.orEmpty()).put("mailbox", invitation?.mailbox.orEmpty())
}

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
        json.getJSONArray("players").objects().map(::RoomPlayer),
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

    /** En los minijuegos en los que una persona da las pistas a todos los demás, quién es. */
    val lead: Int get() = -1

    /** Los puntos exactos que reparte en un torneo y las castañas que da en el Modo Esmorga, si no dependen del puesto. */
    val points: List<Int>? get() = null

    /**
     * Lo que un bot no puede saber solo con su pantalla: lo que los demás le dirían en voz alta o la respuesta, que él decide si acierta.
     */
    fun botHint(player: Int): JSONObject? = null

    /** Sitios en los que juega un bot. No les toca dibujar, dar pistas ni nada que haya que decir en voz alta. */
    var bots: Set<Int>
        get() = emptySet()
        set(_) = Unit

    /** A quién se espera ahora, o nada si el juego avanza solo o ha terminado. */
    val wait: Wait? get() = null

    /** Se ha agotado el plazo de [wait]: sigue sin quienes faltan. Con [alone], ya no queda nadie delante. */
    fun skip(alone: Boolean) = Unit
}

/** Sala a la que está unido este móvil. Todo se usa desde el hilo principal. */
abstract class Room {
    enum class Status { CONNECTING, CONNECTED, RECONNECTING, UNREACHABLE, OTHER_VERSION, FULL, LOCKED, KICKED, CLOSED }

    var status by mutableStateOf(Status.CONNECTING)
        protected set
    var state by mutableStateOf<RoomState?>(null)
        protected set

    /** Fotos de quienes han elegido enseñarla. Llegan una sola vez, aparte de lo demás, porque ocupan mucho. */
    val photos = mutableStateMapOf<String, ImageBitmap>()

    /** El anfitrión quiere que este móvil siga con la sala. */
    var offered by mutableStateOf(false)
        protected set

    /** Cómo va la espera de la partida, si hay algo que enseñar. */
    var alarm by mutableStateOf<Alarm?>(null)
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

    /** Vota seguir sin esperar más en la espera que se está viendo. */
    fun voteOn() {
        alarm?.let { act(JSONObject().put("room", "vote").put("id", it.id)) }
    }

    /** Avisa de que sigue aquí, aunque no haya jugado. */
    fun here() = act(JSONObject().put("room", "here"))

    /** Cambia cómo se ve este jugador. */
    abstract fun introduce(profile: Profile)
    abstract fun close()
}

/** Resumen de una foto, para no enviarla dos veces. */
private fun photoKey(profile: Profile) = profile.photo.takeIf(String::isNotEmpty)?.let { "${it.length}-${it.hashCode().toString(36)}" }.orEmpty()

class HostRoom(
    profile: Profile,
    private val port: Int = ROOM_PORT,
    /** Con esto se sigue con la sala de otro. */
    handover: Handover? = null,
    /** Personajes predefinidos originales entre los que elegir los bots. */
    private val botCharacters: List<Character> = emptyList(),
    /** Archivos para quien entra desde el navegador. */
    private val webFile: (path: String) -> WebFile? = { null },
) : Room() {
    private class Member(val id: String, var profile: Profile, var connection: Link?, val bot: Boolean = false, val app: Boolean = false) {
        var lastSent = ""
        var lastAlarm: Alarm? = null

        /** Fotos que ya tiene. */
        val photos = mutableSetOf<String>()
        var photo = photoKey(profile)

        /** Un bot juega en su lugar hasta que vuelva o termine la partida. */
        var standIn = false
        val name get() = profile.name
        val automatic get() = bot || standIn

        fun change(new: Profile) {
            profile = new
            photo = photoKey(new)
        }
    }

    private val host = Member("", profile, null, app = true)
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
    private var deadlines: Deadlines? = null
    private var botCount = 0

    /** Quién puede entrar. */
    var access by mutableStateOf(handover?.access ?: Access.PRIVATE)
    private val banned = handover?.banned.orEmpty().toMutableSet()

    /** A quién se le ha ofrecido seguir con la sala, y con qué invitación. */
    private var heir: Member? = null
    private var heirloom: Invitation? = null

    /** Avisa de que la sala la lleva ya otro móvil, con su dirección en la red local, si se sabe. */
    var onHandedOver: (address: String?) -> Unit = {}

    /** Persona de la sala cuya pantalla ve el anfitrión: él mismo o un bot por el que juega un rato. */
    private var shown = host

    init {
        thread(name = "room-server") { accept() }
        repeat(handover?.bots ?: 0) { seatBot() }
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
            when {
                message.has("act") -> message.optJSONObject("act")?.let { act(member, it) }
                message.has("profile") -> message.optJSONObject("profile")?.let { introduce(member, Profile.from(it)) }
                // La imagen de un mapa, que quien entra desde el navegador no tiene.
                message.has("file") -> webFile(message.optString("file"))?.let { file -> connection.send(JSONObject().put("file", message.getString("file")).put("data", Base64.encodeToString(file.bytes, Base64.NO_WRAP))) }
                message.has("accept") -> if (member === heir) if (message.optBoolean("accept")) handOver(member) else decline()
            }
            return
        }
        waiting -= connection
        val id = message.optString("id")
        val known = members.find { it !== host && it.id == id }
        // Si la llenan los bots, uno deja su sitio a la persona.
        if (known == null && members.size == MAX_ROOM_PLAYERS) members.lastOrNull { it.bot && it !in seats }?.let { members -= it }
        val refusal = when {
            message.optInt("version") != BuildConfig.VERSION_CODE || id.isEmpty() -> Status.OTHER_VERSION
            id in banned -> Status.KICKED
            known == null && access == Access.CLOSED -> Status.LOCKED
            known == null && members.size == MAX_ROOM_PLAYERS -> Status.FULL
            else -> null
        }
        if (refusal != null) {
            connection.send(JSONObject().put("refused", refusal.name))
            connection.finish()
            return
        }
        val profile = Profile.from(message)
        if (known == null) {
            members += Member(id, profile.copy(name = freeName(profile.name)), connection, app = message.optBoolean("app"))
        } else {
            // Vuelve alguien que había perdido la conexión, y quizá la anterior aún no se ha dado por perdida.
            val old = known.connection
            known.connection = connection
            known.change(profile.copy(name = freeName(profile.name, known)))
            known.lastSent = ""
            known.lastAlarm = null
            deadlines?.here(seats.indexOf(known))
            known.photos.clear()
            if (known.standIn) relieve(known)
            // Si era otra pestaña del navegador, que no vuelva a entrar y a echar a esta.
            old?.send(JSONObject().put("replaced", true))
            old?.finish()
        }
        broadcast()
    }

    /** Los nombres no se repiten, para que nadie se haga pasar por otro ni haya dudas al votar. */
    private fun freeName(name: String, own: Member? = null): String {
        val taken = members.filter { it !== own }.map { it.name.lowercase() }
        return generateSequence(1) { it + 1 }.map { if (it == 1) name else "${name.take(MAX_NAME_LENGTH - 3)} $it" }.first { it.lowercase() !in taken }
    }

    /** Durante la partida no se cambia de nombre, porque los juegos ya lo han apuntado. */
    private fun introduce(member: Member, profile: Profile) {
        member.change(profile.copy(name = if (member in seats) member.name else freeName(profile.name, member)))
        broadcast()
    }

    override fun introduce(profile: Profile) = introduce(host, profile)

    /** Echa a alguien, que ya no podrá volver a esta sala. Si estaba jugando, un bot sigue por él. */
    fun kick(player: Int) {
        val member = members.getOrNull(player)?.takeIf { it !== host && !it.bot } ?: return
        banned += member.id
        if (heir === member) heir = null
        member.connection?.let {
            it.send(JSONObject().put("refused", Status.KICKED.name))
            it.finish()
        }
        member.connection = null
        if (member in seats) standIn(player) else members -= member
        broadcast()
    }

    /** Un bot juega por alguien que se ha ido, hasta que vuelva. */
    fun standIn(player: Int) {
        val member = members.getOrNull(player) ?: return
        val seat = seats.indexOf(member)
        if (seat < 0 || member.automatic || member.connection != null || member === host) return
        member.standIn = true
        seatBots()
        bots?.add(seat, Bot(words = botWords))
        broadcast()
    }

    private fun relieve(member: Member) {
        member.standIn = false
        if (shown === member) shown = host
        seatBots()
        bots?.remove(seats.indexOf(member))
    }

    private fun seatBots() {
        engine?.bots = seats.indices.filter { seats[it].automatic }.toSet()
    }

    private fun presence(seat: Int) = seats[seat].let { if (it.automatic) Presence.BOT else if (it === host || it.connection != null) Presence.HERE else Presence.OFFLINE }

    /** Le pide a alguien que siga con la sala desde su móvil. Solo sin partida, porque la partida vive en este. */
    fun offerHost(player: Int, invitation: Invitation?) {
        val member = members.getOrNull(player)?.takeIf { it.app && !it.bot && it.connection != null } ?: return
        if (game != null) return
        heir?.connection?.send(JSONObject().put("offer", false))
        heir = member
        heirloom = invitation
        offering = member.name
        member.connection?.send(JSONObject().put("offer", true))
    }

    /** Nombre de quien tiene que responder si quiere ser el anfitrión. */
    var offering by mutableStateOf<String?>(null)
        private set

    private fun decline() {
        heir = null
        offering = null
    }

    /** Todos saben dónde seguir y este móvil cierra. El código es el mismo, así que quien está lejos solo tiene que volver a entrar. */
    private fun handOver(member: Member) {
        if (game != null) return decline()
        val handover = Handover(access, banned.toList(), members.count { it.bot }, heirloom)
        // A quién se ha echado solo le importa a quien lleva la sala.
        val visit = Handover(access, emptyList(), 0, heirloom)
        val address = member.connection?.address
        members.forEach { it.connection?.send(JSONObject().put("moved", (if (it === member) handover else visit).json().put("address", address.orEmpty()).put("host", it === member))) }
        members.mapNotNull { it.connection }.forEach(Link::finish)
        shut()
        onHandedOver(address)
    }

    fun lost(connection: Link) {
        waiting -= connection
        val member = members.find { it.connection === connection } ?: return
        member.connection = null
        if (heir === member) decline()
        if (member !in seats) members -= member
        broadcast()
    }

    /** Añade un bot, si cabe. [words] le da palabras para escribir. */
    fun addBot(words: () -> List<String>) {
        if (closed || members.size >= MAX_ROOM_PLAYERS) return
        botWords = words
        seatBot()
        broadcast()
    }

    private fun seatBot() {
        members += Member("bot${++botCount}", botProfile(members.map { it.profile }, botCharacters), null, bot = true)
    }

    /** Quita un bot que no esté jugando. */
    fun removeBot(player: Int) {
        val member = members.getOrNull(player)?.takeIf { it.bot && it !in seats } ?: return
        members -= member
        broadcast()
    }

    private var botWords: () -> List<String> = { emptyList() }

    /** Juega por un bot, o vuelve a jugar por sí mismo con 0. [player] es su sitio en la sala. */
    fun viewAs(player: Int) {
        val member = members.getOrNull(player)?.takeIf { it === host || it.automatic && it in seats } ?: return
        shown = member
        bots?.puppet = if (member === host) -1 else seats.indexOf(member)
        broadcast()
    }

    fun start(game: Game, create: (names: List<String>) -> RoomGame) {
        heir?.connection?.send(JSONObject().put("offer", false))
        decline()
        seats = members.toList()
        this.game = game
        match++
        val started = create(seats.map { it.name })
        engine = started
        seatBots()
        deadlines = Deadlines(
            started,
            seats.map { it.name },
            ::presence,
            SystemClock::elapsedRealtime,
            post = { delay, block -> later(delay, block) },
            onChange = ::broadcast,
            onlySilent = { seats.count { !it.automatic } <= 1 },
        )
        val robots = seats.withIndex().filter { it.value.bot }.associate { it.index to Bot(words = botWords) }
        bots = BotTable(game, started, robots, SystemClock::elapsedRealtime, post = { delay, block -> later(delay, block) }) { seat, action -> act(seats[seat], action) }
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
        members.forEach { it.standIn = false }
        members.removeAll { it !== host && it.connection == null && !it.bot }
        broadcast()
    }

    private fun stopBots() {
        bots?.stop()
        bots = null
        deadlines?.stop()
        deadlines = null
        shown = host
    }

    override fun act(action: JSONObject) = act(if (action.has("room")) host else shown, action)

    private fun act(member: Member, action: JSONObject) {
        val seat = seats.indexOf(member)
        if (seat < 0) return
        when (action.optString("room")) {
            "" -> if (!isAutomatic(seat, action)) deadlines?.here(seat)
            "vote" -> return deadlines?.vote(seat, action.optInt("id")).also { broadcast() } ?: Unit
            else -> return deadlines?.here(seat).also { broadcast() } ?: Unit
        }
        // Un mensaje estropeado no puede cerrar la partida de todos.
        runCatching { engine?.act(seat, action) }
        broadcast()
    }

    /** Lo que envía un móvil solo no indica que haya alguien delante. */
    private fun isAutomatic(seat: Int, action: JSONObject): Boolean {
        if (action.has("arrived") || action.has("timeUp")) return true
        val view = engine?.view(seat) ?: return false
        val auto = (view.optJSONObject("mini") ?: view).optJSONObject("auto") ?: return false
        return auto.keys().asSequence().all { auto.get(it) == action.opt(it) }
    }

    /** Envía a cada móvil lo que tiene que ver, si ha cambiado. */
    private fun broadcast() {
        deadlines?.update()
        val away = deadlines?.shownAway.orEmpty().map(seats::get)
        val players = JSONArray(
            members.map {
                JSONObject().put("name", it.name).put("online", it === host || it.automatic || it.connection != null).put("bot", it.automatic)
                    .put("avatar", it.profile.avatar.code).put("x", it.profile.handle).put("photo", it.photo).put("app", it.app)
                    .put("replaced", it.standIn).put("away", it in away)
            },
        )
        val shared = members.filter { it.photo.isNotEmpty() }.associate { it.photo to it.profile.photo }
        members.forEachIndexed { index, member ->
            if (member.bot) return@forEachIndexed
            if (member === host || member.connection != null) (shared.keys - member.photos).forEach { key ->
                member.photos += key
                if (member === host) decodePhoto(shared.getValue(key))?.let { photos[key] = it } else member.connection?.send(JSONObject().put("photo", key).put("data", shared.getValue(key)))
            }
            // El anfitrión puede estar mirando la pantalla de un bot.
            val looks = if (member === host) shown else member
            val message = JSONObject().put("players", players).put("you", members.indexOf(looks))
                .put("match", match).put("game", game?.name.orEmpty())
            val seat = seats.indexOf(looks)
            if (seat >= 0) message.put("view", engine?.view(seat)?.put("me", seat))
            val text = message.toString()
            if (text != member.lastSent) {
                member.lastSent = text
                // El anfitrión pasa por el mismo formato que los demás para que no haya diferencias.
                if (member === host) state = RoomState(JSONObject(text)) else member.connection?.send(text)
            }
            // Va aparte, para no volver a pintar la partida con cada aviso.
            val alarm = seats.indexOf(member).takeIf { it >= 0 }?.let { deadlines?.alarm(it) }
            if (alarm == member.lastAlarm) return@forEachIndexed
            member.lastAlarm = alarm
            if (member === host) this.alarm = alarm else member.connection?.send(JSONObject().put("alarm", alarm?.json() ?: JSONObject()))
        }
        bots?.update()
    }

    override fun close() {
        if (closed) return
        val bye = JSONObject().put("closed", true)
        members.mapNotNull { it.connection }.forEach {
            it.send(bye)
            it.finish()
        }
        shut()
    }

    private fun shut() {
        closed = true
        stopBots()
        status = Status.CLOSED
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
class LocalDialer(private val address: String, private val port: Int = ROOM_PORT, override val patient: Boolean = false, private val wifi: RoomWifi? = null) : Dialer {

    override fun dial(onOpen: (Link) -> Unit, onMessage: (JSONObject) -> Unit, onClosed: () -> Unit) {
        thread(name = "room-connect") {
            try {
                val socket = wifi?.socket() ?: Socket()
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

class GuestRoom(
    private var dialer: Dialer,
    private var profile: Profile,
    private val id: String,
    /** La sala sigue en otro móvil. Devuelve cómo llegar a él, o nada si se llega igual que antes. */
    private val onMoved: (Handover, address: String) -> Dialer? = { _, _ -> null },
    /** Ahora la sala la lleva este móvil. */
    private val onPromoted: (Handover) -> Unit = {},
) : Room() {
    private var connection: Link? = null
    private var closed = false

    init {
        connect()
    }

    private fun connect() = dialer.dial(
        onOpen = { new ->
            new.send(profile.putIn(JSONObject().put("version", BuildConfig.VERSION_CODE).put("id", id).put("app", true)))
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
            message.has("offer") -> offered = message.getBoolean("offer")
            message.has("photo") -> decodePhoto(message.getString("data"))?.let { photos[message.getString("photo")] = it }
            message.has("moved") -> moved(message.getJSONObject("moved"))
            message.has("alarm") -> alarm = message.getJSONObject("alarm").takeIf { it.has("id") }?.let(::Alarm)
            else -> {
                state = RoomState(message)
                status = Status.CONNECTED
            }
        }
    }

    private fun moved(message: JSONObject) {
        offered = false
        val handover = Handover(message)
        if (message.getBoolean("host")) {
            stop(Status.CLOSED)
            return onPromoted(handover)
        }
        // La conexión de ahora se cierra enseguida y entonces se llama al otro.
        val next = onMoved(handover, message.getString("address")) ?: return
        dialer.close()
        dialer = next
        // Un camino por internet no avisa de su cierre después de cerrarlo.
        if (connection?.address == null) retry()
    }

    /** Responde a si quiere ser el anfitrión. */
    fun answerOffer(accept: Boolean) {
        offered = false
        connection?.send(JSONObject().put("accept", accept))
    }

    /** Si ya había entrado, insiste hasta volver. Si no, avisa de que no se puede. */
    private fun retry() {
        if (closed) return
        connection = null
        alarm = null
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

    override fun introduce(profile: Profile) {
        this.profile = profile
        connection?.send(JSONObject().put("profile", profile.putIn(JSONObject())))
    }

    override fun close() {
        if (!closed) stop(Status.CLOSED)
    }
}
