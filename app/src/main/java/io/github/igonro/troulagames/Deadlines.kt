package io.github.igonro.troulagames

import org.json.JSONArray
import org.json.JSONObject

/** Lo que tienen los bots y los relojes de cada juego: para un turno, para escribir, para dibujar, para hablarlo entre todos y para ver un resultado. */
const val TURN_SECONDS = 45
const val WRITE_SECONDS = 90
const val SKETCH_SECONDS = 150
const val TALK_SECONDS = 300
const val NEXT_SECONDS = 40

/** Lo que se espera a quien está ausente y a quien ha perdido la conexión, cuando ya no hay que preguntar a nadie. */
const val AWAY_SECONDS = 5
const val OFFLINE_SECONDS = 15
private const val NEXT_AWAY_SECONDS = 12

/** Sin tocar nada durante este tiempo se pregunta si sigue ahí, y si no responde en el segundo, se le da por ausente. */
const val IDLE_SECONDS = 60
const val ASK_SECONDS = 15

/** Cuándo se puede votar para seguir aunque quien falta esté pensando. En un resultado, antes. */
const val VOTE_SECONDS = 300

/** Cuando se está hablando y ya se puede votar, lo que se deja pasar sin ningún voto antes de preguntar si queda alguien. */
const val QUIET_SECONDS = 300

/** Plazos seguidos de un reloj del juego que se pueden dejar pasar antes de contar como ausente. */
private const val STRIKES = 2

/** Si no queda nadie delante, se deja de jugar solo después de tantos plazos. */
private const val MAX_ALONE = 500

/** A quién espera un juego y cuánto. Mientras no cambie [key], es la misma espera. */
data class Wait(
    val key: String,
    val seats: List<Int>,
    val seconds: Int,
    val kind: Kind = Kind.TURN,
    /** Se decide hablando, así que es normal no tocar el móvil: no se pregunta a nadie si sigue ahí, salvo que se esté votando o lleve demasiado. */
    val talk: Boolean = false,
    /** El juego ya enseña su reloj: al acabarse se sigue, sin votar. */
    val silent: Boolean = false,
    /** Decir a quién se espera delataría su papel. Solo se dice a cuántos. */
    val secret: Boolean = false,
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

/** Cómo va la espera, para enseñarlo a quien está en la sala. */
data class Alarm(
    /** La espera de la que habla, para que un voto que llega tarde no valga para la siguiente. */
    val id: Int = 0,
    /** Cuántos han acabado y cuántos siguen pensando, o −1 si no viene a cuento. */
    val ready: Int = -1,
    val thinking: Int = 0,
    /** Quienes están ausentes o sin conexión, y cuántos son. En una espera secreta no se dice quiénes. */
    val idle: List<String> = emptyList(),
    val idles: Int = idle.size,
    /** Hay que preguntarle si sigue ahí. */
    val asks: Boolean = false,
    /** Se le ha dado por ausente. */
    val away: Boolean = false,
    /** Votos para seguir sin esperar más, los que hacen falta y si ya ha votado. Sin [needed], todavía no se vota. */
    val votes: Int = 0,
    val needed: Int = 0,
    val voted: Boolean = false,
) {
    constructor(json: JSONObject) : this(
        json.getInt("id"), json.getInt("ready"), json.getInt("thinking"), json.getJSONArray("idle").strings(), json.getInt("idles"), json.getBoolean("asks"), json.getBoolean("away"),
        json.getInt("votes"), json.getInt("needed"), json.getBoolean("voted"),
    )

    fun json(): JSONObject = JSONObject().put("id", id).put("ready", ready).put("thinking", thinking).put("idle", JSONArray(idle)).put("idles", idles).put("asks", asks).put("away", away)
        .put("votes", votes).put("needed", needed).put("voted", voted)
}

/**
 * Hace que nadie detenga una partida sin meter prisa a quien está pensando. Mira a quién espera el juego ([RoomGame.wait]) y no sigue sin
 * él hasta que lo decide más de la mitad de los presentes, que pueden votarlo si todos los que faltan están ausentes o si la espera es muy
 * larga. Sin los ausentes que ya se han votado, se sigue solo hasta que vuelvan a tocar algo. Si no queda nadie delante, también.
 * Los relojes propios de un juego ([Wait.silent]) no se votan. Hay que llamar a [update] cada vez que cambie algo. [post] programa algo
 * para dentro de unos milisegundos y devuelve cómo cancelarlo.
 */
class Deadlines(
    private val engine: RoomGame,
    private val names: List<String>,
    private val presence: (Int) -> Presence,
    private val clock: () -> Long,
    private val post: (Long, () -> Unit) -> (() -> Unit),
    /** Solo corre los relojes propios del juego y de animaciones: juega una sola persona y no hay a quién esperar. */
    private val onlySilent: () -> Boolean = { false },
    /** Ha cambiado la partida o lo que se enseña a cada uno. */
    private val onChange: () -> Unit,
) {
    private var wait: Wait? = null
    private var start = clock()

    /** Desde cuándo se espera a cada uno y quiénes han tenido que hacer algo en esta espera. */
    private val since = mutableMapOf<Int, Long>()
    private val joined = mutableSetOf<Int>()

    /** Cuándo ha tocado algo cada uno por última vez, cuándo se le ha preguntado si sigue ahí y desde cuándo no tiene conexión. */
    private val seen = mutableMapOf<Int, Long>()
    private val asked = mutableMapOf<Int, Long>()
    private val lost = mutableMapOf<Int, Long>()
    private val strikes = mutableMapOf<Int, Int>()
    private val gone = mutableSetOf<Int>()

    /** Ausentes sin los que ya se ha votado seguir. */
    private val excused = mutableSetOf<Int>()
    private val votes = mutableSetOf<Int>()

    /** Cuándo ha llegado el primer voto de esta espera. */
    private var called: Long? = null
    private val opening = clock()
    private var id = 0
    private var skipsAlone = 0
    private var cancel: () -> Unit = {}
    private var stopped = false

    val away: Set<Int> get() = gone

    /** Los ausentes que se pueden señalar. En una espera secreta, decir quiénes son delataría su papel. */
    val shownAway: Set<Int> get() = if (wait?.secret == true) emptySet() else gone
    private fun isPerson(seat: Int) = presence(seat) != Presence.BOT

    /** Quienes están delante, que son los que votan. */
    private val present get() = names.indices.filter { presence(it) == Presence.HERE && it !in gone }
    private fun isIdle(seat: Int) = seat in gone || lost[seat]?.let { clock() - it >= 1000L * OFFLINE_SECONDS } == true
    private val awaited get() = wait?.seats.orEmpty().filter(::isPerson)
    private val blocked get() = awaited.let { it.isNotEmpty() && it.all(::isIdle) }
    private val needed get() = present.size / 2 + 1
    private fun voteAt(wait: Wait) = start + 1000L * if (wait.kind == Wait.Kind.NEXT || wait.talk) minOf(wait.seconds, VOTE_SECONDS) else VOTE_SECONDS

    /** Se sigue sin preguntar: no hay nadie delante, solo faltan bots o ya se ha votado seguir sin ellos. */
    private val runs get() = present.isEmpty() || awaited.all { it in excused }
    private val votable get() = wait.let { it != null && !it.silent && !runs && (blocked || clock() >= voteAt(it)) }

    private fun limit(wait: Wait, seat: Int) = 1000L * when {
        seat in gone || seat in excused -> minOf(wait.away, wait.seconds)
        presence(seat) == Presence.OFFLINE -> maxOf(minOf(OFFLINE_SECONDS, wait.seconds), minOf(wait.away, wait.seconds))
        else -> wait.seconds
    }

    private fun due(wait: Wait) = if (wait.kind == Wait.Kind.GROUP) {
        // Los bots también necesitan su tiempo.
        start + 1000L * if (!wait.silent && wait.seats.all(::isPerson)) minOf(wait.away, wait.seconds) else wait.seconds
    } else {
        wait.seats.maxOf { since.getValue(it) + limit(wait, it) }
    }

    fun update() {
        if (stopped) return
        val now = clock()
        names.indices.forEach { if (presence(it) == Presence.OFFLINE) lost.getOrPut(it) { now } else lost -= it }
        val next = engine.wait?.takeIf { it.seats.isNotEmpty() && (!onlySilent() || it.silent || it.seats.none(::isPerson)) }
        val last = wait
        if (next?.key != last?.key) {
            last?.let { judge(it, now) }
            begin(now)
        }
        wait = next
        cancel()
        cancel = {}
        if (next == null) return since.clear()
        joined += next.seats
        since.keys.retainAll(next.seats.toSet())
        next.seats.forEach { since.getOrPut(it) { now } }
        if (!next.silent) settle(now)
        if (carried) return pass()
        if (skipsAlone >= MAX_ALONE) return
        if (next.silent || runs) {
            cancel = post((due(next) - now).coerceAtLeast(0)) { expire() }
            return
        }
        // Cada aviso se da a su hora: preguntar, dar por ausente, perder la conexión o abrir la votación.
        val moments = present.filter(::isExpected).map { seat -> asked[seat]?.let { it + 1000L * ASK_SECONDS } ?: (quietSince(seat) + 1000L * IDLE_SECONDS) } +
            lost.values.map { it + 1000L * OFFLINE_SECONDS } + voteAt(next) + quietAt(next)
        moments.filter { it > now }.minOrNull()?.let { at -> cancel = post(at - now) { onChange() } }
    }

    /** Hablando no se toca el móvil: hasta entonces, no se pregunta a nadie si sigue ahí. */
    private fun quietAt(wait: Wait) = voteAt(wait) + 1000L * QUIET_SECONDS

    /** A quien se le puede preguntar si sigue ahí: a quien se espera y, si hay que votar, a todos. */
    private fun isExpected(seat: Int) = wait.let { it != null && if (it.talk) votes.isNotEmpty() || clock() >= quietAt(it) else votable || seat in it.seats }

    /** Desde cuándo no toca nada. Hablando es normal, así que se cuenta desde que alguien vota: así hay tiempo de enterarse. */
    private fun quietSince(seat: Int) = maxOf(seen[seat] ?: opening, since[seat] ?: 0, wait?.takeIf { it.talk }?.let { minOf(called ?: Long.MAX_VALUE, quietAt(it)) } ?: 0)

    /** Pregunta a quien lleva un rato sin tocar nada y da por ausente a quien no responde. Con uno menos puede cambiar quién vota. */
    private fun settle(now: Long) {
        do {
            val before = gone.size
            asked.keys.retainAll { it in present && isExpected(it) }
            present.filter { isExpected(it) && now - quietSince(it) >= 1000L * IDLE_SECONDS }.forEach { asked.getOrPut(it) { now } }
            asked.filterValues { now - it >= 1000L * ASK_SECONDS }.keys.toList().forEach {
                asked -= it
                gone += it
            }
        } while (gone.size > before)
        if (votable) votes.retainAll(present.toSet()) else votes.clear()
        if (votes.isEmpty()) called = null
    }

    private fun begin(now: Long) {
        id++
        start = now
        since.clear()
        joined.clear()
        asked.clear()
        votes.clear()
        called = null
    }

    /** Apunta a quien ha dejado pasar entero un reloj del juego sin tocar nada, tanto si lo cierra la sala como si lo hace el juego. */
    private fun judge(wait: Wait, now: Long) {
        if (onlySilent() || !wait.silent || wait.kind != Wait.Kind.TURN) return
        wait.seats.filter { seat ->
            val from = since[seat] ?: return@filter false
            presence(seat) == Presence.HERE && (seen[seat] ?: -1) < from && now - from >= limit(wait, seat) - 1500
        }.forEach {
            strikes[it] = strikes.getOrDefault(it, 0) + 1
            if (strikes.getValue(it) >= STRIKES) gone += it
        }
    }

    /** Ya hay votos de sobra. También puede pasar sin que vote nadie más, si se va alguno de los que faltaban. */
    private val carried get() = votes.isNotEmpty() && votable && votes.size >= needed

    private fun pass() {
        excused += awaited.filter(::isIdle)
        skip(alone = false)
    }

    private fun expire() {
        if (stopped || wait == null) return
        val alone = present.isEmpty()
        if (alone) skipsAlone++
        skip(alone)
    }

    private fun skip(alone: Boolean) {
        judge(wait!!, clock())
        wait = null
        begin(clock())
        // Un fallo en un juego no puede cerrar la partida de todos.
        runCatching { engine.skip(alone) }
        onChange()
    }

    /** Alguien ha tocado la pantalla, ha hecho algo en la partida o ha vuelto a conectarse. */
    fun here(seat: Int) {
        seen[seat] = clock()
        asked -= seat
        strikes -= seat
        excused -= seat
        skipsAlone = 0
        // Vuelve con su plazo entero.
        if (gone.remove(seat) && seat in since) since[seat] = clock()
    }

    /** Vota seguir sin esperar más en la espera [id]. */
    fun vote(seat: Int, id: Int) {
        here(seat)
        if (id != this.id || !votable || seat !in present) return
        votes += seat
        called = called ?: clock()
        if (carried) pass()
    }

    /** Lo que hay que enseñar a [seat], si hay algo. */
    fun alarm(seat: Int): Alarm? {
        val current = wait
        val away = seat in gone
        if (current == null || stopped || current.silent) return if (away) Alarm(id, away = true) else null
        val idle = awaited.filter(::isIdle)
        val people = joined.filter(::isPerson)
        // Ver subir la cuenta cuando alguien toca también delataría su papel.
        val counts = !current.secret && people.size > 1 && (current.kind == Wait.Kind.TURN || current.kind == Wait.Kind.READY)
        val alarm = Alarm(
            id = id,
            ready = if (counts) people.size - awaited.size else -1,
            thinking = if (counts) awaited.size - idle.size else 0,
            idle = if (current.secret) emptyList() else idle.map(names::get),
            idles = idle.size,
            asks = seat in asked,
            away = away,
            votes = if (votable) votes.size else 0,
            needed = if (votable) needed else 0,
            voted = seat in votes,
        )
        return alarm.takeIf { counts || it.idles > 0 || it.asks || it.away || it.needed > 0 }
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
