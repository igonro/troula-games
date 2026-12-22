package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONArray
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EsmorgaRoomTest {
    private val names = listOf("Ana", "Leo", "Sol", "Uxía")

    private fun RoomGame.send(player: Int, key: String, value: Any = true) = act(player, JSONObject().put(key, value))
    private fun RoomGame.wait(seconds: Int) = repeat(seconds * 2) { tick() }
    private fun RoomGame.phase() = view(0).getString("phase")

    @Test
    fun explainingPaysTheGuesserToo() {
        var card = 0
        val race = RaceRoom(names, 1) { "Carta ${card++}" }
        assertEquals("Carta 0", race.view(1).getString("card"))
        assertFalse(race.view(0).has("card"))
        race.send(0, "hit", 0) // Solo marca quien explica.
        race.send(1, "hit", 1)
        race.send(1, "hit", 0)
        race.send(1, "hit", 2)
        race.send(1, "undo")
        race.send(1, "hit", 3)
        race.send(1, "pass")
        assertEquals("Carta 4", race.view(1).getString("card"))
        race.wait(44)
        assertNull(race.coins)
        race.wait(1)
        assertEquals(listOf(1, 2, 0, 1), race.coins)
    }

    @Test
    fun theBombGoesFromPhoneToPhone() {
        val bomb = BombaRoom(names, 3, syllable = true, fuse = 5) { "POL" }
        bomb.send(0, "pass")
        assertTrue(bomb.view(3).getBoolean("holds"))
        bomb.send(3, "pass")
        bomb.send(0, "pass")
        assertTrue(bomb.view(1).getBoolean("holds"))
        bomb.wait(5)
        assertEquals("BOOM", bomb.phase())
        bomb.send(1, "pass")
        assertNull(bomb.coins)
        bomb.send(0, "next")
        assertEquals(listOf(2, -2, 2, 2), bomb.coins)
    }

    @Test
    fun predictingTheMajorityDoesNotCountOwnVote() {
        fun play(vararg choices: Int) = PrefieresRoom(names, 0, "Volar: ser invisible").apply {
            choices.forEachIndexed { player, choice -> send(player, "choice", choice) }
            assertEquals("RESULT", phase())
            send(0, "next")
        }.coins
        assertEquals(listOf(3, 0, 0, 0), play(1, 1, 1, 0))
        assertEquals(listOf(0, 1, 1, 1), play(0, 1, 1, 0))
        val tie = PrefieresRoom(names, 0, "Volar: ser invisible")
        tie.send(0, "choice", 0)
        tie.send(1, "choice", 0)
        tie.send(2, "choice", 1)
        assertEquals("[\"Uxía\"]", tie.view(0).getJSONArray("waiting").toString())
        tie.send(0, "force")
        assertFalse(tie.view(0).getBoolean("right"))
    }

    private fun duel() = DuelRoom(names, listOf(1, 3), Random(1)).apply {
        send(0, "done")
        send(1, "done")
        assertEquals("READY", phase())
        send(3, "done")
        assertEquals("WAIT", phase())
    }

    @Test
    fun theFastestWinsTheDuel() {
        val duel = duel()
        while (duel.phase() == "WAIT") duel.tick()
        duel.send(0, "touch", 1)
        duel.send(1, "touch", 310)
        assertEquals("GO", duel.phase())
        duel.send(3, "touch", 290)
        assertEquals("Uxía", duel.view(0).getString("winner"))
        duel.send(0, "next")
        assertEquals(listOf(0, 0, 0, 1), duel.coins)
    }

    @Test
    fun onlyTheTeamGuessesAndRivalsWatch() {
        val race = RaceRoom(names, 1, team = listOf(1, 3)) { "Carta" }
        assertEquals(listOf(true, true, true, false), names.indices.map { race.view(it).has("card") })
        assertEquals(0, race.view(1).getJSONArray("names").length())
        race.send(1, "hit", 0)
        repeat(2) { race.send(1, "hit", 1) }
        race.wait(45)
        assertEquals(listOf(0, 2, 0, 0), race.coins)
    }

    @Test
    fun withTwoPeopleTheMajorityIsTheOther() {
        val room = PrefieresRoom(names.take(2), 1, "Volar: ser invisible")
        assertEquals("Ana", room.view(1).getString("rival"))
        room.send(1, "choice", 0)
        room.send(0, "choice", 0)
        room.send(0, "next")
        assertEquals(listOf(0, 3), room.coins)
    }

    @Test
    fun touchingTooEarlyLosesTheDuel() {
        val early = duel()
        early.send(3, "touch", -1)
        assertEquals("Leo", early.view(0).getString("winner"))
        assertEquals("Uxía", early.view(0).getString("early"))
        val otherWay = duel()
        otherWay.send(1, "touch", -1)
        assertEquals("Uxía", otherWay.view(0).getString("winner"))

        // Si alguien no responde, no se queda esperando para siempre.
        val alone = duel()
        while (alone.phase() == "WAIT") alone.tick()
        alone.send(3, "touch", 900)
        alone.wait(5)
        assertEquals("Uxía", alone.view(0).getString("winner"))
    }

    @Test
    fun roomGamesPayCoins() {
        val pista = PistaRoom(names, 1, 2) { "Gato" }
        listOf(0, 1, 3).forEach { pista.send(it, "clues", JSONArray(listOf("pista$it"))) }
        pista.send(0, "show")
        pista.send(0, "hit", true)
        assertNull(pista.coins)
        pista.send(0, "next")
        assertEquals(listOf(1, 1, 3, 1), pista.coins)

        val rebano = RebanoRoom(names, single = true) { "¿Qué?" }
        listOf("Pan", "pan", "Pan", "Queso").forEachIndexed { player, answer -> rebano.send(player, "answer", answer) }
        repeat(2) { rebano.send(0, "next") }
        assertEquals(listOf(3, 3, 3, -2), rebano.coins)

        val dibuja = DibujaRoom(names, 1, turns = 1, first = 3) { "Casa" }
        dibuja.send(0, "guess", "casa")
        dibuja.send(1, "guess", "casa")
        dibuja.send(0, "timeUp")
        dibuja.send(0, "next")
        assertEquals(listOf(5, 4, 0, 3), dibuja.coins)

        val categorias = CategoriasRoom(names, 1, 3, 60) { count -> List(count) { "Cosa $it" } }
        val letter = categorias.view(0).getString("letter")
        assertEquals(3, categorias.view(0).getJSONArray("categories").length())
        categorias.send(1, "draft", JSONArray(listOf("${letter}aaa", "${letter}bbb", "")))
        categorias.send(0, "draft", JSONArray(listOf("${letter}aaa", "", "")))
        categorias.send(0, "timeUp")
        repeat(4) { categorias.send(0, "next") }
        assertEquals(listOf(1, 3, 0, 0), categorias.coins)

        val decks = Decks(RuntimeEnvironment.getApplication())
        val impostor = dealImpostor(names, ImpostorOptions(), decks).copy(singleVote = true)
        val innocent = impostor.roles.indexOf(ImpostorRole.INNOCENT)
        val room = ImpostorRoom(impostor)
        room.send(0, "force")
        room.send(0, "vote")
        room.send(0, "target", innocent)
        repeat(2) { room.send(0, "next") }
        assertEquals(impostor.roles.map { if (it == ImpostorRole.INNOCENT) 0 else 5 }, room.coins)
    }

    /** Una partida entera con todos los minijuegos sustituidos por uno que acaba enseguida. */
    @Test
    fun boardAndMinigamesTakeTurns() {
        val start = startEsmorga(names, EsmorgaOptions(rounds = 5), RoomMinis.keys.toList(), Random(4))
        val room = EsmorgaRoom(
            start,
            RoomMinis.keys.toList(),
            createQuiz = { StarQuizRoom(names, it.active, it.side.members, Question(QuizCategory.ARTS, "¿Qué?", "Sí", listOf("No"))) },
        ) { RaceRoom(names, it.active) { "Carta" } }
        fun state() = esmorgaFromJson(room.view(0).getJSONObject("state"))
        val guest = names.indices.first { it != 0 && it != start.active }
        room.send(guest, "roll")
        assertEquals(Esmorga.Phase.TURN, state().phase)
        room.send(start.active, "roll")
        assertEquals(Esmorga.Phase.MOVE, state().phase)
        var steps = 0
        while (state().phase != Esmorga.Phase.END) {
            check(steps++ < 1000) { "No termina" }
            val game = state()
            assertEquals(game.phase in setOf(Esmorga.Phase.MINI, Esmorga.Phase.DUEL, Esmorga.Phase.QUIZ), room.view(1).has("mini"))
            when (game.phase) {
                Esmorga.Phase.MINI -> room.wait(45)
                Esmorga.Phase.DUEL -> {
                    room.send(0, "force")
                    room.send(game.active, "touch", -1)
                    room.send(0, "next")
                    val gains = state().gains
                    assertTrue("$gains", gains[game.rival] > 0 && gains[game.current] <= 0)
                }
                Esmorga.Phase.QUIZ -> {
                    room.send(names.indices.first { it != game.active }, "hit", true)
                    assertEquals(game.side.stars + 1, state().side.stars)
                }
                Esmorga.Phase.REWARD, Esmorga.Phase.BONUS -> {
                    // Las monedas las reparte el anfitrión, para que dé tiempo a verlas.
                    room.send(guest, "next")
                    assertEquals(game.phase, state().phase)
                    room.send(0, "next")
                }
                else -> room.act(
                    game.active,
                    JSONObject().put("roll", true).put("arrived", true).put("play", true).put("next", true).put("rival", (game.current + 1) % names.size),
                )
            }
        }
        assertEquals(state().leaders, room.view(2).getJSONArray("winners").ints())
    }

    @Test
    fun everyMinigameStarts() {
        val decks = Decks(RuntimeEnvironment.getApplication())
        val start = startEsmorga(names, EsmorgaOptions(), RoomMinis.keys.toList())
        RoomMinis.keys.forEach { game ->
            val mini = createRoomMini(start.copy(game = game), decks)
            names.indices.forEach { assertTrue(game.name, mini.view(it).getString("phase").isNotEmpty()) }
            assertNull(game.name, mini.coins)
        }
    }
}
