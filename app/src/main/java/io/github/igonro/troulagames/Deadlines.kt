package io.github.igonro.troulagames

import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject

/** Lo que se da a cada uno cuando le toca, para escribir, para dibujar, para hablarlo entre todos y para ver un resultado. */
const val TURN_SECONDS = 45
const val WRITE_SECONDS = 90
const val SKETCH_SECONDS = 150
const val TALK_SECONDS = 300
const val NEXT_SECONDS = 40

/** Lo que se espera a quien está ausente y a quien ha perdido la conexión. */
const val AWAY_SECONDS = 5
const val OFFLINE_SECONDS = 15
private const val NEXT_AWAY_SECONDS = 12

/** Plazos seguidos que se pueden dejar pasar antes de contar como ausente. */
private const val STRIKES = 2

/** Con más de la mitad lista, lo que queda para que los demás acaben de leer. */
private const val HURRY_SECONDS = 15

/** Lo que suma cada «Más tiempo». */
const val MORE_SECONDS = 20
const val MORE_TALK_SECONDS = 60

/** Lo que falta cuando se empieza a ver la cuenta atrás. */
private const val SHOWN_SECONDS = 10
private const val SHOWN_WRITING_SECONDS = 15
private const val SHOWN_TALK_SECONDS = 30

/** Si no queda nadie delante, se deja de jugar solo después de tantos plazos. */
private const val MAX_ALONE = 500

/** A quién espera un juego y cuánto. Mientras no cambie [key], es la misma espera. */
data class Wait(
    val key: String,
    val seats: List<Int>,
    val seconds: Int,
    val kind: Kind = Kind.TURN,
    /** Se decide hablando: se puede ampliar las veces que haga falta. */
    val talk: Boolean = false,
    /** El juego ya enseña su reloj, que además no se alarga. */
    val silent: Boolean = false,
    /** Lo que se da a quien está ausente. */
    val away: Int = AWAY_SECONDS,
) {
    enum class Kind {
        /** Tienen que hacer algo todos los de la lista. */
        TURN,
        /** Lo mismo, pero no hacerlo no significa que no estén. */
        AUTO,
        /** Basta con que lo haga uno cualquiera. */
        GROUP,
        /** Se está viendo un resultado y sigue el anfitrión. */
        NEXT,
        /** Están leyendo cómo se juega. */
        READY,
    }
}

fun nextWait(key: String, seconds: Int = NEXT_SECONDS) = Wait(key, listOf(0), seconds, Wait.Kind.NEXT, away = NEXT_AWAY_SECONDS)

/** Lo que se da para leer [texts]: unos 14 caracteres por segundo, y algo de margen. */
fun readSeconds(texts: List<String>) = (12 + texts.sumOf { it.length } / 14).coerceIn(20, 60)

/** Lo mismo que [RoomGame.wait] para una partida que va dentro de otra: al acabar, además, el anfitrión tiene que seguir. */
val RoomGame.innerWait: Wait?
    get() = if (coins != null) null else wait ?: nextWait("end").takeIf { view(0).optString("phase") == "END" }

fun RoomGame.innerSkip(alone: Boolean) = if (wait == null) act(0, act("next" to true)) else skip(alone)

/** Sigue como si lo hubiera pedido el anfitrión. Sin límite de rondas y sin nadie delante, termina. */
fun RoomGame.carryOn(alone: Boolean) = act(0, act((if (alone && view(0).optInt("rounds", 1) == FREE_ROUNDS) "finish" else "next") to true))

/** Quienes no son bots, o todos si no quedan [least] personas. */
fun peopleIn(seats: Iterable<Int>, bots: Set<Int>, least: Int = 1) = seats.filter { it !in bots }.let { if (it.size >= least) it else seats.toList() }

enum class Presence { HERE, OFFLINE, BOT }

/** Aviso de que se acaba un plazo o de que se está ausente. [until] es de [SystemClock.elapsedRealtime]. */
data class Alarm(
    val kind: Wait.Kind,
    val until: Long,
    /** A quién se espera. */
    val names: List<String> = emptyList(),
    /** Se espera a quien lo ve. */
    val yours: Boolean = false,
    /** Puede pedir más tiempo. */
    val more: Boolean = false,
    /** Se le ha dado por ausente. */
    val away: Boolean = false,
) {
    constructor(json: JSONObject, now: Long) : this(
        Wait.Kind.valueOf(json.getString("kind")), now + json.getLong("ms"), json.getJSONArray("names").strings(),
        json.getBoolean("yours"), json.getBoolean("more"), json.getBoolean("away"),
    )

    fun secondsLeft() = ((until - SystemClock.elapsedRealtime()).coerceAtLeast(0) / 1000).toInt()

    fun json(now: Long): JSONObject = JSONObject().put("kind", kind.name).put("ms", (until - now).coerceAtLeast(0)).put("names", JSONArray(names))
        .put("yours", yours).put("more", more).put("away", away)
}

/**
 * Hace que nadie detenga una partida. Mira a quién espera el juego ([RoomGame.wait]) y, si se agota el plazo, sigue sin él
 * ([RoomGame.skip]). A quien deja pasar dos plazos seguidos sin tocar nada se le da por ausente, y sus plazos son muy cortos hasta que
 * vuelva a tocar algo. Hay que llamar a [update] cada vez que cambie algo. [post] programa algo para dentro de unos milisegundos y
 * devuelve cómo cancelarlo.
 */
class Deadlines(
    private val engine: RoomGame,
    private val names: List<String>,
    private val presence: (Int) -> Presence,
    private val clock: () -> Long,
    private val post: (Long, () -> Unit) -> (() -> Unit),
    /** Solo corre los relojes propios del juego y de animaciones; no mete prisa a quien juega. */
    private val onlySilent: Boolean = false,
    /** Ha cambiado la partida o lo que se enseña a cada uno. */
    private val onChange: () -> Unit,
) {
    private var wait: Wait? = null
    private var start = 0L

    /** Desde cuándo se espera a cada uno. */
    private val since = mutableMapOf<Int, Long>()

    /** Quienes han dado señales de vida en esta espera y quienes ya han pedido más tiempo. */
    private val alive = mutableSetOf<Int>()
    private val asked = mutableSetOf<Int>()
    private var extra = 0L
    private var hurry = Long.MAX_VALUE
    private val strikes = mutableMapOf<Int, Int>()
    private val gone = mutableSetOf<Int>()
    private var skipsAlone = 0
    private var cancel: () -> Unit = {}
    private var stopped = false

    val away: Set<Int> get() = gone
    private fun isPerson(seat: Int) = presence(seat) != Presence.BOT
    private val alone get() = names.indices.none { presence(it) == Presence.HERE && it !in gone }

    private fun limit(wait: Wait, seat: Int) = 1000L * when {
        seat in gone -> minOf(wait.away, wait.seconds)
        presence(seat) == Presence.OFFLINE -> maxOf(minOf(OFFLINE_SECONDS, wait.seconds), minOf(wait.away, wait.seconds))
        else -> wait.seconds
    }

    private fun due(wait: Wait): Long {
        val end = if (wait.kind == Wait.Kind.GROUP) {
            // Los bots también necesitan su tiempo.
            start + 1000L * if (alone && wait.seats.all(::isPerson)) minOf(wait.away, wait.seconds) else wait.seconds
        } else {
            wait.seats.maxOf { since.getValue(it) + limit(wait, it) }
        }
        return minOf(end, hurry) + extra
    }

    fun update() {
        if (stopped) return
        val now = clock()
        val next = engine.wait?.takeIf { it.seats.isNotEmpty() && (!onlySilent || it.silent) }
        val last = wait
        if (next?.key != last?.key) {
            last?.let { judge(it, now) }
            begin(now)
        }
        wait = next
        cancel()
        cancel = {}
        if (next == null) return since.clear()
        since.keys.retainAll(next.seats.toSet())
        next.seats.forEach { since.getOrPut(it) { now } }
        if (next.kind == Wait.Kind.READY && hurry == Long.MAX_VALUE) {
            val people = names.indices.filter { presence(it) == Presence.HERE && it !in gone }
            if (people.count { it !in next.seats } * 2 > people.size) hurry = now + 1000L * HURRY_SECONDS
        }
        if (skipsAlone >= MAX_ALONE) return
        val due = due(next)
        val shows = due - shownMs(next)
        // Primero se avisa y después se sigue.
        cancel = if (now < shows) post(shows - now) { onChange() } else post((due - now).coerceAtLeast(0)) { expire() }
    }

    private fun shownMs(wait: Wait) = 1000L * when {
        wait.kind == Wait.Kind.READY -> wait.seconds + MORE_SECONDS * names.size
        wait.talk -> SHOWN_TALK_SECONDS
        wait.seconds > TURN_SECONDS -> SHOWN_WRITING_SECONDS
        else -> SHOWN_SECONDS
    }

    private fun begin(now: Long) {
        start = now
        since.clear()
        alive.clear()
        asked.clear()
        extra = 0
        hurry = Long.MAX_VALUE
    }

    /** Apunta a quien ha dejado pasar entero su plazo sin tocar nada, tanto si lo cierra la sala como si lo hace el reloj del juego. */
    private fun judge(wait: Wait, now: Long) {
        if (onlySilent || wait.kind != Wait.Kind.TURN && wait.kind != Wait.Kind.READY) return
        wait.seats.filter { presence(it) == Presence.HERE && it !in alive && now - since.getOrDefault(it, now) >= minOf(limit(wait, it), hurry - since.getOrDefault(it, now)) - 1500 }.forEach {
            strikes[it] = strikes.getOrDefault(it, 0) + 1
            if (strikes.getValue(it) >= STRIKES) gone += it
        }
    }

    private fun expire() {
        val late = wait ?: return
        if (stopped) return
        val alone = alone
        if (alone) skipsAlone++
        judge(late, clock())
        wait = null
        begin(clock())
        // Un fallo en un juego no puede cerrar la partida de todos.
        runCatching { engine.skip(alone) }
        onChange()
    }

    /** Alguien ha tocado la pantalla. */
    fun here(seat: Int) {
        alive += seat
        strikes -= seat
        skipsAlone = 0
        // Vuelve con su plazo entero.
        if (gone.remove(seat) && seat in since) since[seat] = clock()
    }

    /** Alguien ha hecho algo en la partida: si se le sigue esperando, su plazo empieza de nuevo. */
    fun acted(seat: Int) {
        here(seat)
        val current = wait ?: return
        if (current.silent) return
        when (current.kind) {
            Wait.Kind.GROUP -> start = clock()
            Wait.Kind.NEXT -> since[0] = clock()
            Wait.Kind.TURN -> if (seat in since) since[seat] = clock()
            Wait.Kind.READY, Wait.Kind.AUTO -> Unit
        }
    }

    /** Pide más tiempo. Una vez por espera, salvo si se está hablando. */
    fun more(seat: Int) {
        here(seat)
        val current = wait ?: return
        if (!canAsk(current, seat)) return
        asked += seat
        extra += 1000L * if (current.talk) MORE_TALK_SECONDS else MORE_SECONDS
    }

    private fun canAsk(wait: Wait, seat: Int) = !wait.silent && (wait.talk || seat !in asked && (seat in wait.seats || wait.kind == Wait.Kind.NEXT || wait.kind == Wait.Kind.GROUP))

    /** Lo que hay que enseñar a [seat], si hay algo. */
    fun alarm(seat: Int): Alarm? {
        val current = wait
        val away = seat in gone
        val late = current?.seats.orEmpty().filter(::isPerson)
        val shown = current != null && !stopped && current.kind != Wait.Kind.AUTO && !current.silent && late.isNotEmpty() && clock() >= due(current) - shownMs(current)
        if (!shown) return if (away) Alarm(Wait.Kind.TURN, 0, away = true) else null
        return Alarm(current!!.kind, due(current), late.map(names::get), seat in current.seats, canAsk(current, seat), away)
    }

    fun stop() {
        stopped = true
        cancel()
    }
}

/** Instrucciones de lo que viene. No empieza hasta que todos dicen que están listos o se acaba el tiempo. */
class ReadyRoom(
    private val names: List<String>,
    private val title: String,
    private val help: String,
    private val create: () -> RoomGame,
) : RoomGame {
    private val ready = mutableSetOf<Int>()
    private var game: RoomGame? = null
    private val missing get() = names.indices - ready

    override var bots = emptySet<Int>()
        set(value) {
            field = value
            game?.bots = value
        }

    override val coins get() = game?.coins
    override val places get() = game?.places
    override val wait get() = game.let { if (it != null) it.innerWait else Wait("ready", missing, readSeconds(listOf(help)), Wait.Kind.READY) }
    override fun tick() = game?.tick() ?: Unit
    override fun botHint(player: Int) = game?.botHint(player)

    override fun act(player: Int, action: JSONObject) {
        game?.let { return it.act(player, action) }
        if (action.has("ready")) ready += player
        if (missing.isEmpty()) begin()
    }

    override fun skip(alone: Boolean) = game.let { if (it != null) it.innerSkip(alone) else begin() }

    private fun begin() {
        game = create().also { it.bots = bots }
    }

    override fun view(player: Int): JSONObject = game?.view(player)
        ?: ScreenBuilder().apply { readyCheck(title, "", listOf(help), names, missing, player) }.build().put("phase", "PLAY").put("step", "ready")
}

/** Cómo se juega, hasta que se pulsa «Listo». Después, a quién se espera. */
fun ScreenBuilder.readyCheck(title: String, tagline: String, steps: List<String>, names: List<String>, missing: List<Int>, player: Int) {
    big(title)
    if (tagline.isNotEmpty()) hint(tagline)
    if (player !in missing) return waiting(missing.map(names::get))
    if (steps.isNotEmpty()) panel("Cómo se juega", steps.map { Line(it) })
    note("Empieza cuando todos estéis listos.")
    main("Listo", act("ready" to true))
}
