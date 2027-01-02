package io.github.igonro.troulagames

import java.util.PriorityQueue
import kotlin.random.Random
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Partidas enteras de todos los juegos de sala con bots en todos los sitios, con un reloj de mentira para que vayan rápido. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class BotsTest {
    private val decks = Decks(RuntimeEnvironment.getApplication())
    private val words = decks.themed(emptySet()).map(::cardTitle)

    private class Timer(val at: Long, val order: Long, val block: () -> Unit) {
        var cancelled = false
    }

    /**
     * Juega hasta el final. En el sitio 0 también hay un bot, y además hace lo que solo puede hacer el anfitrión cuando todo está
     * parado: seguir, votar, avisar de que se acaba el tiempo o continuar sin los que faltan. En los sitios de [idle] hay personas que
     * nunca tocan nada: entonces nadie hace de anfitrión y son los plazos de la sala los que tienen que llevar la partida hasta el final.
     * [watch] ve la partida cada vez que cambia algo.
     */
    internal fun play(game: Game, players: Int, options: RoomOptions, seed: Int, idle: Set<Int> = emptySet(), names: List<String> = List(players) { "P$it" }, engine: RoomGame = createRoomGame(game, names, options, decks), watch: (RoomGame) -> Unit = {}) {
        val random = Random(seed)
        var now = 0L
        var order = 0L
        val timers = PriorityQueue<Timer>(compareBy<Timer> { it.at }.thenBy { it.order })
        val robots = names.indices - idle
        engine.bots = robots.toSet()
        lateinit var table: BotTable
        var deadlines: Deadlines? = null
        var actions = 0
        fun changed() {
            watch(engine)
            deadlines?.update()
            table.update()
        }
        fun post(delay: Long, block: () -> Unit): () -> Unit {
            val timer = Timer(now + delay, order++, block)
            timers += timer
            return { timer.cancelled = true }
        }
        if (idle.isNotEmpty()) deadlines = Deadlines(engine, names, { if (it in idle) Presence.HERE else Presence.BOT }, { now }, ::post, onChange = ::changed)
        table = BotTable(
            game,
            engine,
            robots.associateWith { Bot(Random(seed * 100 + it)) { words } },
            clock = { now },
            post = ::post,
        ) { seat, action ->
            actions++
            engine.act(seat, action)
            changed()
        }

        fun views() = names.indices.joinToString("\n") { engine.view(it).toString() }
        var last = views()
        var since = 0L
        var nextTick = engine.tickMs.takeIf { it > 0 } ?: Long.MAX_VALUE
        var nextHost = if (idle.isEmpty()) 2_000L else Long.MAX_VALUE
        var hostTries = 0
        changed()
        while (!finished(engine)) {
            val nextTimer = timers.peek()?.at ?: Long.MAX_VALUE
            now = minOf(nextTimer, nextTick, nextHost)
            if (now == Long.MAX_VALUE) fail("$game con $players se ha parado: ${engine.view(0)}")
            when (now) {
                nextTimer -> timers.poll()!!.let { if (!it.cancelled) it.block() }
                nextTick -> {
                    engine.tick()
                    nextTick = now + engine.tickMs
                    changed()
                }
                else -> {
                    nextHost = now + 2_000
                    val current = views()
                    if (current != last) {
                        last = current
                        since = now
                        hostTries = 0
                    } else if (now - since > 4_000) {
                        host(engine.view(0), now, now - since, hostTries++, random)?.let {
                            // Donde se vota en los móviles, tienen que votar todos.
                            val view = engine.view(0)
                            val everyone = it.has("target") && (view.optJSONObject("mini") ?: view).has("voters")
                            for (seat in if (everyone) names.indices else 0..0) engine.act(seat, it)
                            changed()
                        }
                    }
                    if (now - since > 10 * 60_000) fail("$game con $players se ha atascado: ${engine.view(0)}")
                }
            }
            if (now > 4 * 3_600_000) fail("$game con $players no termina: ${engine.view(0)}")
        }
        if (idle.isEmpty()) assertTrue("En $game con $players los bots no han hecho nada", actions > 0)
        println("$game, $players jugadores, semilla $seed${if (idle.isEmpty()) "" else ", sin tocar nada $idle"}: ${now / 60_000} min, $actions jugadas")
    }

    private fun finished(engine: RoomGame): Boolean {
        val view = engine.view(0)
        return engine.coins != null || view.optString("phase") == "END" || view.optBoolean("last") || view.optJSONObject("state")?.optString("phase") == "END"
    }

    /** Lo que haría quien tiene la sala si nadie hace nada: va probando los botones que solo tiene él. */
    private fun host(view: JSONObject, now: Long, waited: Long, tries: Int, random: Random): JSONObject? {
        // En el torneo y en el tablero, lo de dentro es la partida que se está jugando.
        val inner = view.optJSONObject("mini") ?: view
        val step = view.optString("step").ifEmpty { null }
        fun withStep(action: JSONObject) = action.apply { if (step != null && !has("step")) put("step", inner.optString("step").ifEmpty { step }) }
        if (inner.has("ui")) {
            val buttons = inner.getJSONArray("actions").objects().mapNotNull { it.optJSONObject("act") }
            // Sin límite de rondas, se termina después de un buen rato.
            val finish = buttons.find { it.has("finish") }?.takeIf { now > 15 * 60_000 }
            val next = buttons.find { it.has("next") }
            return when {
                finish != null -> withStep(JSONObject(finish.toString()))
                next != null -> withStep(JSONObject(next.toString()))
                waited > 20_000 -> act("force" to true)
                else -> null
            }
        }
        val targets = inner.optJSONArray("targets")?.let { all -> if (all.optJSONObject(0) == null) all.ints() else all.objects().map { it.getInt("id") } } ?: inner.optJSONArray("names")?.let { List(it.length()) { index -> index } }
        // Lo que da por terminado el tiempo o sigue sin los que faltan, solo después de esperar un buen rato.
        val tried = listOfNotNull(
            act("next" to true),
            act("vote" to true),
            act("start" to true),
            targets?.let { act("target" to it.random(random)) },
        ) + if (waited > 90_000) listOf(act("timeUp" to true), act("force" to true)) else emptyList()
        return withStep(tried[tries % tried.size])
    }

    private fun check(game: Game, options: RoomOptions = RoomOptions().choose(game), sizes: List<Int>? = null, seeds: Int = 2) {
        val counts = sizes ?: listOf(game.minPlayers, (game.minPlayers + 2).coerceAtMost(game.maxPlayers)).distinct()
        for (players in counts) for (seed in 1..seeds) play(game, players, options, seed)
    }

    private fun quick(game: Game, rounds: Int = 1, variant: Int = 0, extra: Boolean = false) =
        RoomOptions().choose(game).let { it.copy(table = it.table.copy(rounds = rounds, variant = variant, extra = extra)) }

    @Test
    fun tables() {
        listOf(Game.BINGO, Game.DADOS, Game.MALETA, Game.CARRERA, Game.FLORES, Game.SUELTALA, Game.CUANTO, Game.ORDEN, Game.ROSCO, Game.RULETA, Game.DETECTIVE, Game.PRINGA, Game.LINCE, Game.ABORDAJE, Game.TOCADO, Game.DIEZ)
            .forEach { check(it, quick(it, rounds = if (it == Game.LINCE) 5 else 1)) }
    }

    @Test
    fun tableVariants() {
        check(Game.BINGO, quick(Game.BINGO, rounds = 2, variant = 1, extra = true), seeds = 1)
        check(Game.DADOS, quick(Game.DADOS, variant = 1, extra = true), seeds = 1)
        check(Game.ROSCO, quick(Game.ROSCO, variant = 1), seeds = 1)
        check(Game.CUANTO, quick(Game.CUANTO, rounds = 2, variant = 1), seeds = 1)
        check(Game.HOUSTON, quick(Game.HOUSTON, rounds = FREE_ROUNDS))
        check(Game.HOUSTON, quick(Game.HOUSTON, rounds = FREE_ROUNDS, variant = 1), seeds = 1)
    }

    /** Con bots, que se despistan de vez en cuando, casi siempre hay línea y bingo. */
    @Test
    fun flashAlmostAlwaysHasAWinner() {
        val games = (1..40).map { seed ->
            val players = 2 + seed % 5
            BingoFlashRoom(List(players) { "P$it" }, Random(seed)).also { play(Game.FLASH, players, RoomOptions(Game.FLASH), seed, engine = it) }.coins!!
        }
        val bingos = games.count { coins -> coins.any { it >= 5 } }
        println("Bingo flash: $bingos bingos de ${games.size}, ${games.count { coins -> 7 in coins }} con línea y bingo de la misma persona")
        assertTrue("Solo hay $bingos bingos", bingos >= 32)
    }

    @Test
    fun ownRooms() {
        listOf(Game.TELEFONO, Game.PISTA, Game.RESPUESTAS, Game.REBANO, Game.CATEGORIAS, Game.CAOS, Game.DIBUJA, Game.ALDEA, Game.CODIGO, Game.ARTISTA, Game.IMPOSTOR, Game.PREGUNTAS, Game.GATILLO)
            .forEach { check(it, quick(it, rounds = if (it in setOf(Game.ALDEA, Game.CODIGO, Game.ARTISTA, Game.IMPOSTOR)) FREE_ROUNDS else 1)) }
    }

    @Test
    fun ownVariants() {
        check(Game.REBANO, quick(Game.REBANO, rounds = 3, variant = PAIRS), seeds = 1)
        check(Game.IMPOSTOR, RoomOptions(Game.IMPOSTOR, TableOptions(FREE_ROUNDS), impostor = ImpostorOptions(ImpostorMode.UNDERCOVER)), seeds = 1)
        check(Game.IMPOSTOR, RoomOptions(Game.IMPOSTOR, TableOptions(FREE_ROUNDS), impostor = ImpostorOptions(ImpostorMode.SPY)), seeds = 1)
        // Varias partidas seguidas, con su clasificación.
        check(Game.IMPOSTOR, quick(Game.IMPOSTOR, rounds = 2), sizes = listOf(4), seeds = 1)
        check(Game.ARTISTA, quick(Game.ARTISTA, rounds = 2), sizes = listOf(5), seeds = 1)
        check(Game.PREGUNTAS, RoomOptions(Game.PREGUNTAS, quiz = QuizOptions(count = 3, race = true)), seeds = 1)
    }

    @Test
    fun boardAndSeries() {
        check(Game.ESMORGA, RoomOptions(Game.ESMORGA, esmorga = EsmorgaOptions(rounds = 2)), sizes = listOf(2, 5))
        check(Game.ESMORGA, RoomOptions(Game.ESMORGA, esmorga = EsmorgaOptions(teams = 2, rounds = 2)), sizes = listOf(4), seeds = 1)
        check(Game.TORNEO, quick(Game.TORNEO, rounds = 4), sizes = listOf(2, 4))
        check(Game.MINIS, quick(Game.MINIS, rounds = 5), sizes = listOf(2, 4))
    }

    /** Alguien que nunca toca nada, sea o no el anfitrión, y nadie que toque nada: siempre se llega al final. */
    private fun idle(options: RoomOptions, players: Int) = options.game!!.let { game ->
        listOf(setOf(0), setOf(1), setOf(0, 1), (0 until players).toSet()).forEachIndexed { seed, idle -> play(game, players, options, seed + 1, idle) }
    }

    private fun idle(game: Game, rounds: Int = 1) = idle(quick(game, rounds), (game.minPlayers + 1).coerceAtMost(game.maxPlayers))

    @Test
    fun nobodyStopsATable() = listOf(Game.BINGO, Game.DADOS, Game.MALETA, Game.CARRERA, Game.FLORES, Game.SUELTALA, Game.CUANTO, Game.ORDEN, Game.ROSCO, Game.RULETA, Game.DETECTIVE, Game.PRINGA, Game.LINCE, Game.ABORDAJE, Game.TOCADO, Game.DIEZ)
        .forEach { idle(it) }

    @Test
    fun nobodyStopsHouston() {
        idle(Game.HOUSTON)
        play(Game.HOUSTON, 3, quick(Game.HOUSTON, FREE_ROUNDS), seed = 1, idle = setOf(0, 1, 2))
    }

    @Test
    fun nobodyStopsARoom() {
        listOf(Game.TELEFONO, Game.PISTA, Game.RESPUESTAS, Game.CATEGORIAS, Game.CAOS, Game.DIBUJA, Game.ALDEA, Game.CODIGO, Game.ARTISTA, Game.IMPOSTOR, Game.PREGUNTAS, Game.GATILLO)
            .forEach { idle(it, if (it in setOf(Game.ALDEA, Game.CODIGO, Game.ARTISTA, Game.IMPOSTOR)) FREE_ROUNDS else 1) }
        idle(Game.REBANO, rounds = 3)
        idle(quick(Game.REBANO, rounds = 3, variant = PAIRS), 4)
        ImpostorMode.entries.forEach { idle(RoomOptions(Game.IMPOSTOR, TableOptions(FREE_ROUNDS), impostor = ImpostorOptions(it)), 5) }
        idle(RoomOptions(Game.ARTISTA, TableOptions(2)), 5)
    }

    @Test
    fun nobodyStopsTheBoard() {
        idle(RoomOptions(Game.ESMORGA, esmorga = EsmorgaOptions(rounds = 4)), 4)
        idle(RoomOptions(Game.ESMORGA, esmorga = EsmorgaOptions(teams = 2, rounds = 4)), 5)
    }

    @Test
    fun nobodyStopsATournament() {
        idle(quick(Game.TORNEO, rounds = 8), 4)
        idle(quick(Game.MINIS, rounds = 5), 3)
    }

    /** Todos los minijuegos del tablero, uno a uno, con gente ausente en cada sitio. */
    @Test
    fun nobodyStopsAMinigame() {
        val names = List(4) { "P$it" }
        for (teams in listOf(0, 2)) for (active in names.indices) {
            val start = startEsmorga(names, EsmorgaOptions(teams = teams)).let { it.copy(current = it.sides.indexOfFirst { side -> side.player == active }) }
            for (game in RoomMinis.keys) for (bots in listOf(emptySet(), setOf(active), setOf(0, 3))) {
                val room = ReadyRoom(names, "", "") { createRoomMini(start.copy(game = game), decks, bots) }
                room.bots = bots
                var now = 0L
                val timers = mutableListOf<Timer>()
                var changes = 0
                lateinit var deadlines: Deadlines
                deadlines = Deadlines(room, names, { if (it in bots) Presence.BOT else Presence.HERE }, { now }, { delay, block ->
                    Timer(now + delay, 0, block).also { timers += it }.let { timer -> { timers -= timer } }
                }) {
                    changes++
                    deadlines.update()
                }
                deadlines.update()
                while (room.coins == null) {
                    val timer = timers.minByOrNull { it.at }
                    val tick = (now / MINI_TICK_MS + 1) * MINI_TICK_MS
                    if (timer != null && timer.at <= tick) {
                        now = timer.at
                        timers -= timer
                        timer.block()
                    } else {
                        now = tick
                        room.tick()
                        deadlines.update()
                    }
                    if (now > 40 * 60_000) fail("$game no termina con $bots: ${room.view(0)}")
                }
            }
        }
    }
}
