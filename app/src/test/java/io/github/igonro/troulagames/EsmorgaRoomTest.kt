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

    /** Marca lo que ha pasado con la carta que se ve. */
    private fun RaceRoom.mark(player: Int, key: String, value: Any = true, card: Int = view(player).getInt("number")) =
        act(player, JSONObject().put(key, value).put("card", card))

    @Test
    fun everyCardPaysSomeone() {
        var card = 0
        val race = RaceRoom(names, 1, watcher = 2) { "Carta ${card++}" }
        // Quien vigila también ve la carta, pero no adivina.
        assertEquals(listOf(false, true, true, false), names.indices.map { race.view(it).has("card") })
        assertEquals("[0,3]", race.view(1).getJSONArray("guessers").toString())
        race.mark(0, "hit", 0) // Solo marca quien explica.
        race.mark(1, "hit", 1)
        race.mark(1, "hit", 2)
        race.mark(1, "hit", 0)
        race.mark(1, "hit", 3)
        race.mark(1, "undo")
        race.mark(1, "hit", 3)
        race.mark(0, "foul") // Solo avisa quien vigila.
        race.mark(2, "foul")
        race.mark(1, "hit", 0, card = 3) // Se ha tocado a la vez que el aviso.
        repeat(5) { race.mark(1, "pass") }
        assertEquals(0, race.view(1).getInt("passes"))
        assertEquals("Carta 7", race.view(1).getString("card"))
        race.wait(44)
        assertNull(race.coins)
        race.wait(1)
        assertEquals(listOf(1, 2, 4, 1), race.coins)
    }

    @Test
    fun theBombGoesFromPhoneToPhone() {
        fun bomb(sides: List<Int>) = BombaRoom(names, 3, syllable = true, fuses = listOf(5, 7), sides) { "POL" }.apply {
            send(0, "pass")
            assertTrue(view(3).getBoolean("holds"))
            send(3, "pass")
            send(0, "pass")
            assertTrue(view(1).getBoolean("holds"))
            wait(5)
            assertEquals("BOOM", phase())
            send(1, "pass")
            // La segunda la empieza quien ha perdido la primera.
            send(0, "next")
            assertTrue(view(1).getBoolean("holds"))
            send(1, "pass")
            wait(7)
            assertNull(coins)
            send(0, "next")
        }
        assertEquals(listOf(4, 0, 0, 4), bomb(names.indices.toList()).coins)
        assertEquals(listOf(0, 0, 0, 0), bomb(listOf(0, 1, 0, 1)).coins)
        assertEquals(listOf(4, -4, -4, 4), bomb(listOf(0, 1, 1, 0)).coins)
    }

    @Test
    fun beingKnownPaysMore() {
        fun play(vararg choices: Int) = PrefieresRoom(names, 0, "Volar: ser invisible").apply {
            choices.forEachIndexed { player, choice -> send(player, "choice", choice) }
            assertEquals("RESULT", phase())
            send(0, "next")
        }.coins
        assertEquals(listOf(5, 2, 2, 2), play(1, 1, 1, 1))
        assertEquals(listOf(2, 0, 0, 2), play(1, 0, 0, 1))
        assertEquals(listOf(0, 0, 0, 0), play(1, 0, 0, 0))
        val room = PrefieresRoom(names, 0, "Volar: ser invisible")
        listOf(1, 2, 3).forEach { room.send(it, "choice", 0) }
        assertEquals("[\"Ana\"]", room.view(1).getJSONArray("waiting").toString())
        room.send(0, "force")
        assertEquals(0, room.view(0).getInt("hits"))
    }

    @Test
    fun cluesGoAroundUntilSomeoneHelps() {
        assertEquals(listOf(4, 4, 6, 4, 5, 9), listOf(1, 2, 3, 4, 5, 9).map(::cluesFor))
        fun room(teams: Boolean = false) = FrenteRoom(names, 1, if (teams) listOf(3) else listOf(2, 3, 0), teams, "Gato")
        fun FrenteRoom.clue(player: Int, key: String, clue: Int = view(player).optInt("clue")) = act(player, JSONObject().put(key, true).put("clue", clue))
        val room = room()
        assertEquals(listOf(true, false, true, true), names.indices.map { room.view(it).has("word") })
        room.clue(3, "hit")
        room.clue(2, "miss")
        room.clue(3, "hit", clue = 0)
        assertEquals("Uxía", room.view(1).getString("giver"))
        // Si nadie toca nada, le toca a la siguiente persona.
        room.wait(CLUE_SECONDS)
        assertEquals("Ana", room.view(1).getString("giver"))
        room.clue(0, "hit")
        assertTrue(room.view(1).has("word"))
        room.send(0, "next")
        assertEquals(listOf(5, 5, 0, 0), room.coins)

        val missed = room()
        missed.wait(CLUE_SECONDS * 6)
        assertEquals("RESULT", missed.phase())
        missed.send(0, "next")
        assertEquals(listOf(0, 0, 0, 0), missed.coins)

        val team = room(teams = true)
        team.clue(3, "hit")
        team.send(0, "next")
        assertEquals(listOf(0, 5, 0, 0), team.coins)
    }

    @Test
    fun everyoneSetsTheirOwnNeedle() {
        val room = SintoniaRoom(names, 1, listOf(2, 3, 0), teams = false) { "Frío: calor" to 40 }
        assertEquals(listOf(false, true, false, false), names.indices.map { room.view(it).has("target") })
        room.send(2, "needle", 40)
        room.wait(74)
        assertEquals("CLUE", room.phase())
        room.wait(1)
        assertEquals("GUESS", room.phase())
        room.act(2, JSONObject().put("needle", 42).put("lock", true))
        room.send(2, "needle", 90)
        room.send(3, "needle", 52)
        assertEquals("[\"Uxía\",\"Ana\"]", room.view(1).getJSONArray("waiting").toString())
        // Al acabarse el tiempo vale la aguja de quien no la había fijado.
        room.wait(29)
        assertEquals("GUESS", room.phase())
        room.wait(1)
        assertEquals("RESULT", room.phase())
        room.send(0, "next")
        assertEquals(listOf(0, 3, 3, 1), room.coins)

        val team = SintoniaRoom(names, 1, listOf(3), teams = true) { "Frío: calor" to 40 }
        team.send(1, "told")
        team.act(0, JSONObject().put("needle", 40).put("lock", true))
        team.act(3, JSONObject().put("needle", 47).put("lock", true))
        team.send(0, "next")
        assertEquals(listOf(0, 3, 0, 0), team.coins)
    }

    /** Lo que evita que dos compañeros se pongan de acuerdo en los juegos en los que cada persona responde. */
    @Test
    fun teamsCannotColludeInRoomGames() {
        val sides = listOf(0, 1, 0, 1)
        val drawing = DibujaRoom(names, 1, turns = 1, first = 1, onBoard = true, team = listOf(1, 3)) { "Casa" }
        assertEquals("Casa", drawing.view(0).getString("word"))
        drawing.send(0, "guess", "casa")
        assertEquals("DRAW", drawing.phase())
        drawing.send(3, "guess", "casa")
        assertEquals("RESULT", drawing.phase())
        drawing.send(0, "next")
        assertEquals(listOf(0, 5, 0, 0), drawing.coins)

        val race = QuizRoom(names, race = true, 1, 10, Random(1), sides) { Question(QuizCategory.ARTS, "¿Qué?", "Sí", listOf("No", "Ni", "Na")) }
        val choices = race.view(0).getJSONArray("choices").strings()
        fun answer(player: Int, text: String) = race.act(player, JSONObject().put("round", 1).put("ms", 100).put("choice", choices.indexOf(text)))
        answer(0, "No")
        answer(2, "Sí")
        assertTrue(race.view(2).getBoolean("failed"))
        answer(1, "Sí")
        answer(3, "Sí")
        repeat(2) { race.send(0, "next") }
        assertEquals(listOf(0, 3, 0, 3), race.coins)

        val categories = CategoriasRoom(names, 1, 1, 60, sides) { listOf("Cosa") }
        val letter = categories.view(0).getString("letter")
        categories.send(1, "draft", JSONArray(listOf("${letter}aaa")))
        categories.send(0, "timeUp")
        listOf(0, 2).forEach { categories.send(it, "object", 1) }
        assertEquals(10, categories.view(0).getJSONArray("answers").getJSONObject(1).getInt("points"))
        categories.send(3, "object", 1)
        assertEquals(0, categories.view(0).getJSONArray("answers").getJSONObject(1).getInt("points"))

        val lies = RespuestasRoom(names, 1, sides) { "¿Cuántos?: tres" }
        listOf("Uno", "Dos", "Uno", "Cuatro").forEachIndexed { player, text -> lies.send(player, "answer", text) }
        val options = lies.view(0).getJSONArray("options").objects().map { it.getString("text") }
        listOf("Cuatro", "Cuatro", "Dos", "Uno").forEachIndexed { player, text -> lies.send(player, "vote", options.indexOf(text)) }
        lies.send(1, "vote", options.indexOf("Cuatro"))
        lies.send(0, "next")
        // La mentira repetida cuenta una vez, y la que se cree alguien del mismo equipo, ninguna.
        assertEquals(listOf(1, 1, 0, 1), lies.coins)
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
    fun aTiedDuelIsPlayedAgain() {
        val duel = duel()
        while (duel.phase() == "WAIT") duel.tick()
        duel.send(1, "touch", 279)
        duel.send(3, "touch", 279)
        assertEquals("END", duel.phase())
        assertEquals("", duel.view(0).getString("winner"))
        assertTrue(duel.view(0).getBoolean("tied"))
        duel.send(0, "next")
        assertEquals(null, duel.coins)
        assertEquals("READY", duel.phase())
        // Hay que volver a prepararse y tocar.
        duel.send(1, "done")
        assertEquals("READY", duel.phase())
        duel.send(3, "done")
        while (duel.phase() == "WAIT") duel.tick()
        duel.send(1, "touch", 279)
        duel.send(3, "touch", 280)
        assertEquals("Leo", duel.view(0).getString("winner"))
        duel.send(0, "next")
        assertEquals(listOf(0, 1, 0, 0), duel.coins)
    }

    @Test
    fun onlyTheTeamGuessesAndRivalsWatch() {
        val race = RaceRoom(names, 1, team = listOf(1, 3)) { "Carta" }
        assertEquals(listOf(true, true, true, false), names.indices.map { race.view(it).has("card") })
        assertEquals(0, race.view(1).getJSONArray("guessers").length())
        race.mark(1, "hit", 0)
        repeat(2) { race.mark(1, "hit", 1) }
        race.mark(0, "foul")
        race.wait(45)
        assertEquals(listOf(0, 2, 0, 0), race.coins)
    }

    /** Una oportunidad para cada equipo, con otra carta y el mismo tiempo. Solo empieza y cobra quien tiene que hacerlo. */
    @Test
    fun eachTeamGetsItsChance() {
        val teams = listOf(0, 1, 0, 1)
        var card = 0
        val relay = RelayRoom(names, teams, listOf("Azul", "Rojo"), listOf(3, 0)) { active, _ ->
            RaceRoom(names, active, names.indices.filter { teams[it] == teams[active] }) { "Carta ${card++}" }
        }
        fun screen(player: Int) = relay.view(player).toString()
        fun hit(player: Int) = relay.act(player, JSONObject().put("hit", player).put("card", relay.view(player).getInt("number")))
        assertTrue("Empezar" in screen(3) && "Empezar" !in screen(0) && "Rojo" in screen(1))
        relay.send(0, "begin", 0)
        assertFalse(relay.view(0).has("number"))
        relay.send(3, "begin", 0)
        hit(3)
        relay.wait(45)
        assertNull(relay.coins)
        // Un toque de más del equipo anterior no empieza el turno del siguiente.
        relay.send(0, "begin", 0)
        assertTrue("Empezar" in screen(0))
        relay.send(0, "begin", 1)
        repeat(2) { hit(0) }
        relay.wait(45)
        assertNull(relay.coins)
        relay.send(1, "next")
        assertNull(relay.coins)
        relay.send(0, "next")
        assertEquals(listOf(2, 1, 2, 1), relay.coins)
    }

    /** Si el protagonista se va o no responde, juega un compañero. Si no hay ninguno, se empieza sin él. */
    @Test
    fun aTeammateReplacesAMissingSpokesperson() {
        val teams = listOf(0, 1, 0, 1)
        fun relay() = RelayRoom(names, teams, listOf("Azul", "Rojo"), listOf(3, 0)) { active, _ ->
            RaceRoom(names, active, names.indices.filter { teams[it] == teams[active] }) { "Carta" }
        }
        val left = relay()
        left.send(3, "begin", 0)
        assertEquals(0, left.view(0).getInt("heat"))
        left.bots = setOf(0)
        left.wait(45)
        assertEquals(listOf(2), left.wait!!.seats)
        assertEquals(1, left.view(0).getInt("heat"))
        left.send(2, "begin", 1)
        assertTrue(left.view(2).has("number"))

        val silent = relay()
        silent.skip(alone = false)
        assertEquals(listOf(1), silent.wait!!.seats)
        silent.skip(alone = false)
        assertTrue(silent.view(1).has("number"))

        // Quien no respondió vuelve a jugar si se va su compañero.
        val back = relay()
        back.skip(alone = false)
        back.bots = setOf(1)
        assertEquals(listOf(3), back.wait!!.seats)
    }

    /** Quien habla por su equipo cambia cada ronda, y también qué equipo empieza. */
    @Test
    fun spokespeopleTakeTurns() {
        val start = startEsmorga(names + "Brais", EsmorgaOptions(teams = 2, rounds = 9))
        val rounds = List(6) { start.copy(turn = it * 5).speakers() }
        val teams = start.teamOf
        rounds.forEach { assertEquals(setOf(0, 1), it.map(teams::get).toSet()) }
        rounds.zipWithNext().forEach { (one, next) -> assertTrue(teams[one[0]] != teams[next[0]] && (one intersect next.toSet()).isEmpty()) }
        assertEquals(names.indices.toSet() + 4, rounds.flatten().toSet())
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

        // Ni aunque no quede nadie: se anula sin que cobre ninguno.
        val nobody = duel()
        while (nobody.phase() == "WAIT") nobody.tick()
        nobody.wait(11)
        assertEquals("", nobody.view(0).getString("winner"))
        nobody.send(0, "next")
        assertEquals(listOf(0, 0, 0, 0), nobody.coins)
    }

    @Test
    fun roomGamesPayCoins() {
        val rebano = RebanoRoom(names, single = true) { "¿Qué?" }
        listOf("Pan", "pan", "Pan", "Queso").forEachIndexed { player, answer -> rebano.send(player, "answer", answer) }
        repeat(2) { rebano.send(0, "next") }
        assertEquals(listOf(3, 3, 3, -2), rebano.coins)

        val dibuja = DibujaRoom(names, 1, turns = 1, first = 3, onBoard = true) { "Casa" }
        dibuja.send(0, "guess", "casa")
        dibuja.send(1, "guess", "casa")
        dibuja.send(0, "timeUp")
        dibuja.send(0, "next")
        assertEquals(listOf(3, 2, 0, 3), dibuja.coins)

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
        names.indices.forEach { room.send(it, "target", if (it == innocent) (it + 1) % names.size else innocent) }
        repeat(2) { room.send(0, "next") }
        assertEquals(impostor.roles.map { if (it == ImpostorRole.INNOCENT) 0 else 5 }, room.coins)
    }

    /** Una partida entera con todos los minijuegos sustituidos por uno que acaba enseguida. */
    @Test
    fun boardAndMinigamesTakeTurns() {
        val start = startEsmorga(names, EsmorgaOptions(rounds = 5), Random(4))
        val room = EsmorgaRoom(
            start,
            RoomMinis.keys.toList(),
            RuntimeEnvironment.getApplication().resources,
            createQuiz = { StarQuizRoom(names, it.active, listOf(it.active), Question(QuizCategory.ARTS, "¿Qué?", "Sí", listOf("No"))) },
        ) { RaceRoom(names, it.active) { "Carta" } }
        val random = Random(5)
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
                    assertEquals(game.side.coins + QUIZ_PRIZE, state().side.coins)
                }
                Esmorga.Phase.REWARD, Esmorga.Phase.BONUS -> {
                    // Las monedas las reparte el anfitrión, para que dé tiempo a verlas.
                    room.send(guest, "next")
                    assertEquals(game.phase, state().phase)
                    room.send(0, "next")
                }
                Esmorga.Phase.MOVE, Esmorga.Phase.PRIZE, Esmorga.Phase.EVENT -> room.send(game.active, "arrived")
                else -> room.act(game.active, esmorgaPlan(game, random)!!)
            }
        }
        assertEquals(state().leaders, room.view(2).getJSONArray("winners").ints())
    }

    /** Sin poder hablar, la pregunta se responde tocando una opción y nadie tiene que juzgarla. */
    @Test
    fun questionsCanBeAnsweredWithoutTalking() {
        fun ask() = StarQuizRoom(names, 1, listOf(1), Question(QuizCategory.ARTS, "¿Qué?", "Sí", listOf("No")), listOf("No", "Sí"))
        fun RoomGame.solve(choice: Int) = apply {
            send(0, "hit")
            send(0, "choice", 1)
            assertFalse(view(0).has("answer") || view(0).getBoolean("judges"))
            send(1, "choice", choice)
            send(1, "choice", 1)
            assertEquals("Sí", view(2).getString("answer"))
            assertNull(coins)
            wait(5)
        }
        assertEquals(listOf(0, 1, 0, 0), ask().solve(1).coins)
        assertEquals(listOf(0, 0, 0, 0), ask().solve(0).coins)
        assertEquals(listOf(0, 0, 0, 0), ask().apply { wait(60) }.coins)
    }

    @Test
    fun everyMinigameStarts() {
        val decks = Decks(RuntimeEnvironment.getApplication())
        listOf(0, 2).map { startEsmorga(names, EsmorgaOptions(teams = it)) }.forEach { start -> RoomMinis.keys.forEach { game ->
            val mini = createRoomMini(start.copy(game = game), decks)
            names.indices.forEach { assertTrue(game.name, mini.view(it).getString("phase").isNotEmpty()) }
            assertNull(game.name, mini.coins)
        } }
    }
}
