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
            onlySilent = { onlySilent },
        ) { made.update() }
        made.update()
        return made
    }

    private fun Deadlines.act(game: RoomGame, vararg seats: Int) = seats.forEach {
        here(it)
        game.act(it, act("ready" to true))
        update()
    }

    private fun Deadlines.votes(vararg seats: Int) = seats.forEach {
        vote(it, alarm(it)!!.id)
        update()
    }

    /** Siguen delante y tocan la pantalla de vez en cuando, sin jugar. */
    private fun Deadlines.stay(seconds: Int, vararg seats: Int) = repeat(seconds / 30) {
        pass(30.0)
        seats.forEach(::here)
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
    fun itStartsAsSoonAsEveryoneIsReadyAndNeverBefore() {
        val game = Clicks(Wait.Kind.READY, seconds = 30)
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1, 2)
        assertEquals(3 to 1, deadlines.alarm(0)!!.let { it.ready to it.thinking })
        // Aunque casi todos estén listos, a quien sigue leyendo no se le corta.
        deadlines.stay(270, 0, 1, 2, 3)
        assertEquals(0, game.round)
        assertEquals(0, deadlines.alarm(0)!!.needed)
        deadlines.act(game, 3)
        assertEquals(1, game.round)
    }

    @Test
    fun whoDoesNotAnswerIsAwayAndTheRestVote() {
        val game = Clicks()
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1, 2)
        pass(59.0)
        assertFalse(deadlines.alarm(3)!!.asks)
        pass(1.5)
        assertTrue(deadlines.alarm(3)!!.asks)
        // A quien no se espera no se le pregunta nada.
        assertFalse(deadlines.alarm(0)!!.asks)
        listOf(0, 1, 2).forEach(deadlines::here)
        pass(15.0)
        assertEquals(setOf(3), deadlines.away)
        assertEquals(listOf("Uxía") to 2, deadlines.alarm(0)!!.let { it.idle to it.needed })
        deadlines.votes(0)
        deadlines.votes(0)
        assertEquals(0, game.round)
        assertTrue(deadlines.alarm(0)!!.voted)
        deadlines.votes(1)
        assertEquals(1, game.round)
        // Ya se ha decidido seguir sin ella: no hay que votar en cada turno.
        deadlines.act(game, 0, 1, 2)
        pass(5.5)
        assertEquals(2, game.round)
        // Y si vuelve, se la espera como a los demás.
        deadlines.here(3)
        deadlines.update()
        assertTrue(deadlines.away.isEmpty())
        deadlines.act(game, 0, 1, 2)
        pass(50.0)
        assertEquals(2, game.round)
    }

    @Test
    fun whoComesBackCancelsTheVote() {
        val game = Clicks()
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1, 2)
        pass(76.0)
        listOf(0, 1, 2).forEach(deadlines::here)
        deadlines.update()
        val old = deadlines.alarm(0)!!.id
        deadlines.votes(0)
        deadlines.here(3)
        deadlines.update()
        assertEquals(0, deadlines.alarm(0)!!.needed)
        deadlines.vote(1, old)
        assertEquals(0, game.round)
        // Al ausentarse otra vez, los votos empiezan de cero.
        pass(76.0)
        listOf(0, 1, 2).forEach(deadlines::here)
        deadlines.update()
        assertEquals(0, deadlines.alarm(0)!!.votes)
    }

    @Test
    fun aLateVoteIsNotForTheNextWait() {
        val game = Clicks()
        val deadlines = deadlines(game)
        presence[3] = Presence.OFFLINE
        deadlines.act(game, 0, 1, 2)
        pass(15.5)
        val id = deadlines.alarm(0)!!.id
        deadlines.votes(0, 1)
        assertEquals(1, game.round)
        deadlines.vote(2, id)
        assertEquals(1, game.round)
        // Sin conexión también se sigue solo una vez votado.
        deadlines.act(game, 0, 1, 2)
        pass(5.5)
        assertEquals(2, game.round)
    }

    @Test
    fun afterALongWaitTheMajorityCanMoveOnWithoutWhoIsThinking() {
        val game = Clicks()
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1, 2)
        deadlines.stay(300, 0, 1, 2, 3)
        assertEquals(0, game.round)
        assertEquals(3, deadlines.alarm(0)!!.needed)
        deadlines.votes(0, 1)
        assertEquals(0, game.round)
        deadlines.votes(2)
        assertEquals(1, game.round)
        // No se le ha dado por ausente: en la siguiente se le vuelve a esperar.
        assertTrue(deadlines.away.isEmpty())
        deadlines.act(game, 0, 1, 2)
        deadlines.stay(60, 0, 1, 2, 3)
        assertEquals(1, game.round)
    }

    @Test
    fun withTwoPeopleNobodyIsRushedByTheOther() {
        presence[2] = Presence.BOT
        presence[3] = Presence.BOT
        val game = Clicks()
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 2, 3)
        deadlines.stay(300, 0, 1)
        assertEquals(2, deadlines.alarm(0)!!.needed)
        deadlines.votes(0)
        assertEquals(0, game.round)
    }

    @Test
    fun votersWhoDoNotAnswerStopCounting() {
        val game = Clicks()
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1, 2)
        // Solo Ana sigue tocando la pantalla.
        deadlines.stay(120, 0)
        assertEquals(setOf(1, 2, 3), deadlines.away)
        deadlines.votes(0)
        assertEquals(1, game.round)
    }

    @Test
    fun withNobodyThereItGoesOnAlone() {
        val game = Clicks()
        val deadlines = deadlines(game)
        pass(74.0)
        assertEquals(0, game.round)
        pass(3.0)
        assertEquals(names.indices.toSet(), deadlines.away)
        pass(10.0)
        assertTrue(game.round > 0)
    }

    @Test
    fun aResultCanBeClosedByVotingEarlier() {
        var round = 0
        val game = object : RoomGame {
            override val wait get() = nextWait("$round")
            override fun skip(alone: Boolean) { round++ }
            override fun act(player: Int, action: JSONObject) = Unit
            override fun view(player: Int) = JSONObject()
        }
        val deadlines = deadlines(game)
        pass(39.0)
        assertNull(deadlines.alarm(1))
        pass(1.5)
        assertEquals(3, deadlines.alarm(1)!!.needed)
        pass(10.0)
        assertEquals(0, round)
        deadlines.votes(1, 2, 3)
        assertEquals(1, round)
    }

    @Test
    fun whileTalkingNobodyIsAsked() {
        val game = Clicks(Wait.Kind.GROUP, talk = true, seconds = 300)
        val deadlines = deadlines(game)
        pass(299.0)
        assertNull(deadlines.alarm(0))
        pass(2.0)
        assertTrue(deadlines.alarm(0)!!.needed > 0)
        // Siguen hablando sin tocar el móvil: ni pierden el turno ni se les molesta.
        pass(290.0)
        assertEquals(0, game.round)
        assertFalse(deadlines.alarm(0)!!.asks)
        // Mucho después se pregunta, y basta con que alguien toque la pantalla.
        pass(12.0 + IDLE_SECONDS)
        assertTrue(deadlines.alarm(0)!!.asks)
        deadlines.here(0)
        deadlines.update()
        deadlines.stay(30, 0)
        assertEquals(0, game.round)
        deadlines.votes(0)
        assertEquals(1, game.round)
    }

    @Test
    fun aTalkWithNobodyThereEndsAlone() {
        val game = Clicks(Wait.Kind.GROUP, talk = true, seconds = 90)
        deadlines(game)
        pass(90.0 + QUIET_SECONDS)
        assertEquals(0, game.round)
        pass(IDLE_SECONDS + ASK_SECONDS + AWAY_SECONDS + 1.0)
        assertTrue(game.round > 0)
    }

    /** Un solo voto no corta un debate: los demás tienen más de un minuto para enterarse. */
    @Test
    fun aVoteWhileTalkingGivesTimeToAnswer() {
        val game = Clicks(Wait.Kind.GROUP, talk = true, seconds = 300)
        val deadlines = deadlines(game)
        pass(301.0)
        deadlines.votes(0)
        pass(IDLE_SECONDS - 2.0)
        assertFalse(deadlines.alarm(1)!!.asks)
        pass(4.0)
        assertTrue(deadlines.alarm(1)!!.asks)
        assertEquals(0, game.round)
        pass(ASK_SECONDS.toDouble())
        assertEquals(1, game.round)
    }

    /** Si se va quien faltaba por votar, los votos que ya hay pueden bastar. */
    @Test
    fun theVoteIsCountedAgainWhenAVoterLeaves() = listOf(true, false).forEach { offline ->
        now = 0
        timer = null
        presence.fill(Presence.HERE)
        presence[2] = Presence.BOT
        val game = Clicks()
        val deadlines = deadlines(game)
        deadlines.act(game, 0, 1, 2)
        pass(76.0)
        listOf(0, 1).forEach(deadlines::here)
        deadlines.update()
        deadlines.votes(0)
        assertEquals(0, game.round)
        if (offline) {
            presence[1] = Presence.OFFLINE
            deadlines.update()
        } else {
            deadlines.stay(90, 0)
        }
        assertEquals(1, game.round)
    }

    @Test
    fun whenOnlyOnePersonIsLeftNobodyRushesThem() {
        var alone = false
        val game = Clicks()
        lateinit var deadlines: Deadlines
        deadlines = Deadlines(game, names, presence::get, { now }, { delay, block -> timer = now + delay to block; { timer = null } }, { alone }) { deadlines.update() }
        deadlines.update()
        pass(30.0)
        (1..3).forEach { presence[it] = Presence.BOT }
        alone = true
        deadlines.update()
        pass(600.0)
        assertEquals(0, game.round)
        assertTrue(deadlines.away.isEmpty())
    }

    @Test
    fun aSecretWaitDoesNotSayWho() {
        val game = object : RoomGame {
            override val wait get() = Wait("night", listOf(1, 3), 60, secret = true)
            override fun act(player: Int, action: JSONObject) = Unit
            override fun view(player: Int) = JSONObject()
        }
        val deadlines = deadlines(game)
        pass(76.0)
        deadlines.here(0)
        deadlines.update()
        assertEquals(emptyList<String>() to 2, deadlines.alarm(0)!!.let { it.idle to it.idles })
        // Ni por la lista de la sala ni viendo subir la cuenta.
        assertEquals(setOf(1, 3) to emptySet<Int>(), deadlines.away to deadlines.shownAway)
        assertEquals(-1, deadlines.alarm(0)!!.ready)
    }

    /** Los relojes que ya enseña un juego se acaban sin votar. Dos seguidos sin tocar nada, y cuenta como ausente. */
    @Test
    fun theClocksOfAGameStillRun() {
        val game = Clicks(seconds = 20, silent = true)
        val deadlines = deadlines(game)
        repeat(2) {
            assertTrue(deadlines.away.isEmpty())
            deadlines.act(game, 0, 1, 2)
            pass(20.5)
        }
        assertEquals(2, game.round)
        assertEquals(setOf(3), deadlines.away)
        assertTrue(deadlines.alarm(3)!!.away)
        deadlines.act(game, 0, 1, 2)
        pass(5.5)
        assertEquals(3, game.round)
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
    fun theAlarmTravels() {
        val alarm = Alarm(7, 2, 1, listOf("Ana"), asks = true, votes = 1, needed = 2, voted = true)
        assertEquals(alarm, Alarm(JSONObject(alarm.json().toString())))
    }

    // Lo que no les toca a los bots.

    private val decks = Decks(RuntimeEnvironment.getApplication())
    private val bots = setOf(1, 2)

    @Test
    fun aStandInNeverDrawsNorGivesClues() {
        repeat(30) { seed ->
            val start = startEsmorga(names, EsmorgaOptions()).copy(turn = seed, current = seed % 2, played = seed)
            fun mini(game: Game) = createRoomMini(start.copy(game = game), decks, bots).also { it.bots = bots }
            // Por equipos, cada uno tiene a su persona.
            assertEquals(setOf(0, 3), startEsmorga(names, EsmorgaOptions(teams = 2)).copy(turn = seed).speakers(bots).toSet())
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
