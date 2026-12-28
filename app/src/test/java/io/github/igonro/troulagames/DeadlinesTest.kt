package io.github.igonro.troulagames

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Los plazos de la sala, con un reloj de mentira. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class DeadlinesTest {
    private val names = listOf("Ana", "Leo", "Sol", "Uxía")
    private var now = 0L
    private var timer: Pair<Long, () -> Unit>? = null
    private val presence = MutableList(names.size) { Presence.HERE }

    /** Un juego en el que todos tienen que tocar una vez por ronda. */
    private inner class Clicks(
        private val kind: Wait.Kind = Wait.Kind.TURN,
        private val talk: Boolean = false,
        private val seconds: Int = 40,
        private val silent: Boolean = false,
    ) : RoomGame {
        val done = mutableSetOf<Int>()
        var round = 0
        override val wait get() = Wait("$round", names.indices - done, seconds, kind, talk, silent = silent)
        override fun skip(alone: Boolean) = next()
        override fun act(player: Int, action: JSONObject) {
            done += player
            if (done.size == names.size) next()
        }

        override fun view(player: Int) = JSONObject()
        private fun next() {
            round++
            done.clear()
        }
    }

    private fun deadlines(game: RoomGame, onlySilent: Boolean = false): Deadlines {
        lateinit var made: Deadlines
        made = Deadlines(
            game,
            names,
            presence::get,
            { now },
            { delay, block ->
                timer = now + delay to block
                ({ timer = null })
            },
            onlySilent = onlySilent,
        ) { made.update() }
        made.update()
        return made
    }

    private fun Deadlines.act(game: RoomGame, vararg seats: Int) = seats.forEach {
        acted(it)
        game.act(it, act("ready" to true))
        update()
    }

    private fun pass(seconds: Double) {
        val end = now + (seconds * 1000).toLong()
        while (true) {
            val (at, block) = timer ?: break
            if (at > end) break
            now = at
            timer = null
            block()
        }
        now = end
    }

    @Test
    fun itStartsAsSoonAsEveryoneIsReady() {
        val game = Clicks(Wait.Kind.READY, seconds = 30)
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1, 2)
        assertEquals(0, game.round)
        assertEquals(listOf("Uxía"), deadlines.alarm(0)!!.names)
        deadlines.act(game, 3)
        assertEquals(1, game.round)
    }

    @Test
    fun withMoreThanHalfReadyThereIsLessTime() {
        val game = Clicks(Wait.Kind.READY, seconds = 30)
        val deadlines = deadlines(game)
        pass(2.0)
        deadlines.act(game, 0, 1)
        // Justo la mitad todavía no es más de la mitad.
        assertEquals(30_000L, deadlines.alarm(3)!!.until)
        deadlines.act(game, 2)
        assertEquals(17_000L, deadlines.alarm(3)!!.until)
        pass(14.9)
        assertEquals(0, game.round)
        pass(0.2)
        assertEquals(1, game.round)
    }

    @Test
    fun botsDoNotHurryPeople() {
        presence[2] = Presence.BOT
        presence[3] = Presence.BOT
        val game = Clicks(Wait.Kind.READY, seconds = 30)
        val deadlines = deadlines(game)
        deadlines.act(game, 2, 3, 0)
        assertEquals(30_000L, deadlines.alarm(1)!!.until)
    }

    @Test
    fun whoIsStillReadingCanAskForMoreTimeOnce() {
        val game = Clicks(Wait.Kind.READY, seconds = 30)
        val deadlines = deadlines(game)
        assertTrue(deadlines.alarm(3)!!.more)
        deadlines.act(game, 0, 1, 2)
        deadlines.more(3)
        deadlines.more(3)
        // Quien ya está listo no necesita más.
        deadlines.more(0)
        deadlines.update()
        assertEquals(35_000L, deadlines.alarm(3)!!.until)
        assertFalse(deadlines.alarm(3)!!.more)
        pass(34.0)
        assertEquals(0, game.round)
        pass(1.5)
        assertEquals(1, game.round)
    }

    @Test
    fun theCountdownIsOnlySeenAtTheEnd() {
        val game = Clicks()
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1)
        pass(29.0)
        assertNull(deadlines.alarm(2))
        pass(2.0)
        assertTrue(deadlines.alarm(2)!!.yours)
        assertFalse(deadlines.alarm(0)!!.yours)
        assertEquals(listOf("Sol", "Uxía"), deadlines.alarm(0)!!.names)
    }

    @Test
    fun afterTwoMissedTurnsTheyAreAwayUntilTheyTouch() {
        val game = Clicks()
        val deadlines = deadlines(game)
        repeat(2) {
            assertTrue(deadlines.away.isEmpty())
            deadlines.act(game, 0, 1, 2)
            pass(40.5)
        }
        assertEquals(setOf(3), deadlines.away)
        assertTrue(deadlines.alarm(3)!!.away)
        assertEquals(2, game.round)
        deadlines.act(game, 0, 1, 2)
        pass(5.5)
        assertEquals(3, game.round)
        // Vuelve en cuanto toca algo, con su plazo entero.
        pass(2.0)
        deadlines.here(3)
        deadlines.update()
        assertTrue(deadlines.away.isEmpty())
        assertNull(deadlines.alarm(3))
        deadlines.act(game, 0, 1, 2)
        pass(39.0)
        assertEquals(3, game.round)
        pass(2.0)
        assertEquals(4, game.round)
    }

    @Test
    fun touchingTheScreenIsEnoughNotToBeAway() {
        val game = Clicks()
        val deadlines = deadlines(game)
        repeat(4) {
            deadlines.act(game, 0, 1, 2)
            pass(20.0)
            deadlines.here(3)
            pass(20.5)
        }
        assertEquals(4, game.round)
        assertTrue(deadlines.away.isEmpty())
    }

    @Test
    fun whoLosesTheConnectionHasLess() {
        val game = Clicks()
        val deadlines = deadlines(game)
        presence[3] = Presence.OFFLINE
        deadlines.act(game, 0, 1, 2)
        pass(15.5)
        assertEquals(1, game.round)
        assertTrue(deadlines.away.isEmpty())
    }

    @Test
    fun whenTalkingAnyoneCanAskForMoreTimeAgainAndAgain() {
        val game = Clicks(Wait.Kind.GROUP, talk = true, seconds = 300)
        val deadlines = deadlines(game)
        pass(280.0)
        deadlines.more(0)
        deadlines.more(0)
        deadlines.more(1)
        deadlines.update()
        pass(190.0)
        assertEquals(0, game.round)
        pass(20.0)
        assertEquals(1, game.round)
    }

    @Test
    fun onlySilentWaitsRunWithoutRushingThePlayer() {
        val turn = Clicks(Wait.Kind.TURN, seconds = 30)
        val turnDeadlines = deadlines(turn, onlySilent = true)
        pass(600.0)
        assertEquals(0, turn.round)
        assertNull(turnDeadlines.alarm(0))
        assertTrue(turnDeadlines.away.isEmpty())

        val ready = Clicks(Wait.Kind.READY, seconds = 20)
        val readyDeadlines = deadlines(ready, onlySilent = true)
        pass(600.0)
        assertEquals(0, ready.round)
        assertNull(readyDeadlines.alarm(0))

        val timed = Clicks(Wait.Kind.TURN, seconds = 15, silent = true)
        val timedDeadlines = deadlines(timed, onlySilent = true)
        repeat(3) { pass(16.0) }
        assertEquals(3, timed.round)
        assertTrue(timedDeadlines.away.isEmpty())
        assertNull(timedDeadlines.alarm(0))
    }

    @Test
    fun theAlarmTravelsWithTheTimeLeft() {
        val alarm = Alarm(Wait.Kind.READY, 12_000, listOf("Ana"), yours = true, more = true)
        assertEquals(alarm.copy(until = 57_000), Alarm(JSONObject(alarm.json(now = 5_000).toString()), 50_000))
    }

    // Lo que no les toca a los bots.

    private val decks = Decks(RuntimeEnvironment.getApplication())
    private val bots = setOf(1, 2)

    @Test
    fun aStandInNeverDrawsNorGivesClues() {
        repeat(30) { seed ->
            val start = startEsmorga(names, EsmorgaOptions(teams = if (seed % 2 == 0) 0 else 2)).copy(turn = seed, current = seed % 2, played = seed)
            fun mini(game: Game) = createRoomMini(start.copy(game = game), decks, bots).also { it.bots = bots }
            listOf(Game.PALABRAS, Game.RONDAS).forEach { game -> bots.forEach { assertFalse(mini(game).view(it).getBoolean("plays")) } }
            listOf(Game.DIBUJA).forEach { game -> bots.forEach { assertFalse(mini(game).view(it).optBoolean("draws")) } }
            bots.forEach { assertFalse(mini(Game.SINTONIA).view(it).getBoolean("guides")) }
            mini(Game.FRENTE).let { room -> bots.forEach { assertFalse(room.view(it).getBoolean("guesses") || room.view(it).optBoolean("gives")) } }
        }
    }

    @Test
    fun aStandInTakesNoSecretRole() = repeat(50) {
        val impostor = ImpostorRoom(dealImpostor(names, ImpostorOptions(), decks)).also { it.bots = bots }
        val artista = ArtistaRoom(dealArtista(names, ArtistaOptions(), decks)).also { it.bots = bots }
        // En lo que ve cada uno, solo quien finge no tiene la palabra de los demás.
        fun words(room: RoomGame) = names.indices.map { room.view(it).optString("word") }
        listOf(impostor, artista).forEach { room -> words(room).let { words -> assertEquals(words[1], words[2]) } }
    }

    @Test
    fun drawingTurnsSkipBots() {
        val room = DibujaRoom(names, 1) { "Casa" }
        room.bots = bots
        val drawers = mutableListOf<Int>()
        repeat(20) {
            if (room.view(0).getString("phase") == "END") return@repeat
            names.indices.find { room.view(it).optBoolean("draws") }?.let { if (drawers.lastOrNull() != it) drawers += it }
            room.act(0, act("timeUp" to true))
            room.act(0, act("next" to true))
        }
        assertEquals(setOf(0, 3), drawers.toSet())
    }

    @Test
    fun withBotsFromTheStartOnlyGamesTheyKnow() {
        val options = RoomOptions(Game.ESMORGA)
        assertEquals(options, options.withBots(4, 0))
        assertTrue(esmorgaGames(RoomMinis, options.withBots(4, 1).esmorga, 4).let { it.isNotEmpty() && it.none(PersonGames::contains) })
        // Si se han elegido solo juegos que no saben, se juegan igual.
        val only = options.copy(esmorga = EsmorgaOptions(excluded = RoomMinis.keys - Game.DIBUJA))
        assertEquals(listOf(Game.DIBUJA), esmorgaGames(RoomMinis, only.withBots(4, 1).esmorga, 4))
        assertTrue(RoomOptions(Game.TORNEO).withBots(4, 1).table.excluded.containsAll(PersonGames))
    }

    /** Reflejos de persona: ni instantáneos ni siempre iguales, y distintos en cada bot. */
    @Test
    fun botsReactLikePeople() {
        val view = JSONObject().put("state", JSONObject().put("phase", "DUEL")).put("mini", JSONObject().put("phase", "GO").put("plays", true))
        val times = List(40) { seed -> Bot(Random(seed)).let { bot -> List(50) { bot.move(Game.ESMORGA, view)!!.delayMs } } }
        assertTrue(times.flatten().all { it in 230..1500 })
        val averages = times.map { it.average() }
        assertTrue("$averages", averages.max() - averages.min() > 60 && averages.average() in 300.0..600.0)
    }
}
