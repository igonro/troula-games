package io.github.igonro.troulagames

import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.random.Random
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EsmorgaTest {
    private val random = Random(7)
    private val games = listOf(Game.BOMBA, Game.PALABRAS, Game.PREFIERES)

    private fun Esmorga.send(key: String, value: Any = true) = act(JSONObject().put(key, value), games, random)

    /** Mapa con la misma casilla en todas partes. */
    private fun board(tile: Tile, vararg sides: Side, stars: List<Int> = listOf(33, 34), rounds: Int = 6, bonus: Boolean = false) = Esmorga(
        List(sides.sumOf { it.members.size }) { "J$it" },
        sides.toList(),
        List(EsmorgaMap.spots.size) { tile },
        rounds,
        bonus,
        stars,
    )

    private val ana = Side(listOf(0), items = listOf(Item.CHOOSE))
    private val leo = Side(listOf(1))

    private fun Esmorga.use(item: Item, key: String = "none", value: Int = 0) = act(JSONObject().put("use", item.name).put(key, value), games, random)
    private fun Esmorga.walk(steps: Int) = use(Item.CHOOSE, "value", steps).send("arrived")
    private val Esmorga.coins get() = sides.map { it.coins }

    @Test
    fun theMapHasNoDeadEnds() {
        val all = EsmorgaMap.spots.indices
        all.forEach { spot -> assertTrue("$spot", (all - spot).all { EsmorgaMap.way(spot, listOf(it)).isNotEmpty() }) }
        // Cada camino de un cruce tiene su nombre.
        val forks = all.filter { EsmorgaMap.next(it).size > 1 }
        assertEquals(Route.entries.map { it.first }.toSet(), forks.flatMap(EsmorgaMap::next).toSet())
        assertEquals(1, EsmorgaMap.starDistance(5, listOf(5)))
        assertEquals(4, EsmorgaMap.starDistance(5, listOf(8)))
        repeat(20) {
            val board = EsmorgaMap.board(random)
            assertEquals(Tile.entries.toSet(), board.toSet())
            assertTrue(EsmorgaMap.StarSpots.none { board[it] in setOf(Tile.START, Tile.SHOP, Tile.WITCH) })
        }
    }

    @Test
    fun teamsFollowTheOrderInWhichPeopleSit() {
        assertEquals(listOf(listOf(0, 2), listOf(1, 3)), esmorgaSides(4, 2))
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), esmorgaSides(3, 0))
        assertEquals(0, esmorgaTeams(EsmorgaOptions(teams = 2), 3))
        assertEquals(3, esmorgaTeams(EsmorgaOptions(teams = 4), 6))
    }

    @Test
    fun stopsToOfferStars() {
        val offered = board(Tile.DUEL, ana.copy(coins = 25), leo, stars = listOf(2, 33)).walk(4)
        assertEquals(Phase.STAR, offered.phase)
        assertEquals(2 to 2, offered.side.square to offered.left)
        val bought = offered.send("buy")
        assertEquals(1 to 25 - STAR_PRICE, bought.side.stars to bought.side.coins)
        // La estrella se va a otro sitio, que no puede estar justo delante.
        assertEquals(2, bought.stars.toSet().size)
        assertTrue(2 !in bought.stars)
        // Primero se celebra. El aviso de otra animación no vale.
        assertEquals(Phase.PRIZE to Event.STAR, bought.phase to bought.notes.last().event)
        assertSame(bought, bought.send("arrived", offered.moves))
        val walking = bought.send("arrived", bought.moves)
        assertEquals(Phase.MOVE to listOf(3, 4), walking.phase to walking.path)
        assertEquals(Phase.LAND, walking.send("arrived").phase)

        val passed = offered.send("pass")
        assertEquals(0 to 25, passed.side.stars to passed.side.coins)
        assertEquals(listOf(2, 33), passed.stars)

        val poor = board(Tile.DUEL, ana, leo, stars = listOf(2, 33)).walk(4)
        assertEquals(Phase.LAND, poor.phase)
        assertEquals(listOf(Event.POOR), poor.notes.map { it.event })
    }

    @Test
    fun choosesTheWayAtForks() {
        val fork = board(Tile.DUEL, ana.copy(square = 2), leo).walk(6)
        assertEquals(Phase.FORK to 3, fork.phase to fork.left)
        assertEquals(listOf(6, 12), fork.routes)
        assertSame(fork, fork.send("path", 2))
        // Por la playa hay otro cruce: la barca, que se paga.
        val port = fork.send("path", 0).send("arrived")
        assertEquals(Phase.FORK to 1, port.phase to port.left)
        val sailed = port.send("path", 1)
        assertEquals(listOf(EsmorgaMap.LANDING), sailed.path)
        assertEquals(10 - BOAT_PRICE, sailed.side.coins)
        val broke = port.copy(sides = listOf(port.side.copy(coins = BOAT_PRICE - 1), leo))
        assertSame(broke, broke.send("path", 1))
        assertEquals(listOf(12, 13, 14), fork.send("path", 1).path)
    }

    @Test
    fun passingTheStartPays() {
        val lap = board(Tile.DUEL, ana.copy(square = 50), leo).walk(2)
        assertEquals(1 to 10 + START_PASS_COINS, lap.side.square to lap.side.coins)
        assertEquals(listOf(Event.START), lap.notes.map { it.event })
        // Lo que se cobra en la salida ya cuenta para la estrella que hay después.
        val star = board(Tile.DUEL, ana.copy(square = 50, coins = STAR_PRICE - START_PASS_COINS), leo, stars = listOf(2, 33)).walk(6)
        assertEquals(Phase.STAR to STAR_PRICE, star.phase to star.side.coins)
        assertEquals(1, star.send("buy").side.stars)
    }

    @Test
    fun shopsSellOneItem() {
        val start = board(Tile.DUEL, ana.copy(square = 12, coins = 20), leo).let { it.copy(board = it.board.toMutableList().apply { this[14] = Tile.SHOP }) }
        val shop = start.walk(4)
        assertEquals(Phase.SHOP, shop.phase)
        assertEquals(3, shop.shop.size)
        assertSame(shop, shop.send("buy", (Item.entries - shop.shop.toSet()).first().name))
        val item = shop.shop.first()
        val bought = shop.send("buy", item.name)
        assertEquals(listOf(item) to 20 - item.price, bought.side.items to bought.side.coins)
        assertEquals(Phase.MOVE, bought.phase)
        // En la última ronda ya no serviría de nada comprar.
        assertEquals(Phase.LAND, start.copy(rounds = 1).walk(4).phase)
        assertEquals(Phase.LAND, start.copy(sides = listOf(ana.copy(square = 12, coins = 2), leo)).walk(4).phase)
    }

    @Test
    fun theWitchTakesCoinsOrStars() {
        val start = board(Tile.DUEL, ana.copy(square = 35, coins = 30), leo.copy(coins = 20, stars = 2)).let { it.copy(awake = true, board = it.board.toMutableList().apply { this[EsmorgaMap.WITCH] = Tile.WITCH }) }
        val witch = start.walk(1)
        assertEquals(Phase.WITCH, witch.phase)
        assertSame(witch, witch.send("rob", 0))
        val robbed = witch.send("rob", 1)
        assertTrue(20 - robbed.sides[1].coins in 4..9)
        assertEquals(50 - WITCH_PRICE, robbed.coins.sum())
        assertEquals(Phase.LAND, robbed.phase)
        val stolen = witch.send("star", 1)
        assertEquals(listOf(1, 1), stolen.sides.map { it.stars })
        assertEquals(Phase.PRIZE to Phase.LAND, stolen.phase to stolen.send("arrived").phase)
        assertEquals(30 - WITCH_STAR_PRICE, stolen.side.coins)
        val poor = witch.copy(sides = listOf(witch.side.copy(coins = WITCH_STAR_PRICE - 1), witch.sides[1]))
        assertSame(poor, poor.send("star", 1))

        // Si no se le paga, se lo lleva de quien pasa. Dormida, no hace nada.
        val cursed = witch.send("pass")
        assertTrue(30 - cursed.side.coins in 4..9)
        assertEquals(listOf(Event.CURSED), cursed.notes.map { it.event })
        val starless = witch.copy(sides = listOf(witch.side.copy(coins = 0, stars = 1), witch.sides[1])).send("pass")
        assertEquals(Triple(Phase.PRIZE, Event.STAR_LOST, 0), Triple(starless.phase, starless.notes.last().event, starless.side.stars))
        val safe = witch.copy(sides = listOf(witch.side.copy(items = listOf(Item.SHIELD)), witch.sides[1])).send("pass")
        assertEquals(30 to emptyList<Item>(), safe.side.coins to safe.side.items)
        assertEquals(Phase.LAND, start.copy(awake = false).walk(1).phase)
    }

    @Test
    fun theChestIsWorthTheRisk() {
        val chest = board(Tile.CHEST, ana, leo).walk(1)
        assertTrue(chest.side.coins - 10 in 3 * TILE_COINS..6 * TILE_COINS)
        assertEquals(chest.side.coins - 10, chest.notes.last().amount)
    }

    @Test
    fun coinTilesCountDoubleInTheLastRound() {
        assertEquals(13, board(Tile.COINS, ana, leo).walk(1).side.coins)
        assertEquals(16, board(Tile.COINS, ana, leo, rounds = 1).walk(1).side.coins)
        val unlucky = board(Tile.LOSE, ana.copy(coins = 1), leo).walk(1)
        assertEquals(0, unlucky.side.coins)
        assertEquals(1, unlucky.side.badLuck)
    }

    @Test
    fun oneItemIsUsedInEachTurn() {
        val start = board(Tile.COINS, ana.copy(items = listOf(Item.CHOOSE, Item.ROB, Item.SHIELD)), leo.copy(coins = 5))
        assertSame(start, start.use(Item.DOUBLE))
        assertSame(start, start.use(Item.CHOOSE, "value", 11))
        assertSame(start, start.use(Item.ROB, "target", 0))
        assertSame(start, start.use(Item.SHIELD))
        val robbed = start.use(Item.ROB, "target", 1)
        assertEquals(listOf(15, 0), robbed.coins)
        assertEquals(Phase.TURN to listOf(Item.CHOOSE, Item.SHIELD), robbed.phase to robbed.side.items)
        assertSame(robbed, robbed.use(Item.CHOOSE, "value", 4))
        assertEquals(Phase.MOVE, robbed.send("roll").phase)
        assertEquals(2, board(Tile.COINS, ana.copy(items = listOf(Item.DOUBLE)), leo).use(Item.DOUBLE).dice.size)
        // El taxi deja justo antes de la estrella, así que siempre se pasa por ella.
        val taxi = board(Tile.COINS, ana.copy(items = listOf(Item.TAXI)), leo, stars = listOf(8, 33)).use(Item.TAXI)
        assertEquals(7, taxi.side.square)
        assertEquals(emptyList<Item>(), taxi.copy(sides = listOf(taxi.side.copy(items = listOf(Item.TAXI)), leo), used = false).usable)
    }

    @Test
    fun trapsAndSnailsWaitForTheirVictim() {
        val start = board(Tile.DUEL, ana.copy(items = listOf(Item.TRAP, Item.SLOW)), Side(listOf(1), items = listOf(Item.CHOOSE)))
        val set = start.copy(sides = listOf(start.side.copy(square = 3), start.sides[1])).use(Item.TRAP)
        assertEquals(listOf(Trap(3, 0)), set.traps)
        val next = set.copy(current = 1, notes = emptyList(), used = false)
        val caught = next.walk(4)
        assertEquals(listOf(10 + TRAP_COINS, 10 - TRAP_COINS), caught.coins)
        assertEquals(emptyList<Trap>(), caught.traps)
        // La ristra de ajos se gasta en su lugar.
        val safe = next.copy(sides = listOf(next.sides[0], next.side.copy(items = listOf(Item.CHOOSE, Item.SHIELD)))).walk(4)
        assertEquals(listOf(10, 10) to emptyList<Item>(), safe.coins to safe.side.items)

        val slowed = start.use(Item.SLOW, "target", 1).copy(current = 1)
        assertTrue(slowed.side.slowed)
        repeat(20) { assertTrue(slowed.copy(used = false).send("roll").dice.single() in SlowFaces) }
        assertEquals(false, slowed.send("roll").side.slowed)
    }

    /** Partida en la que el bando 0 acaba la ronda y se elige minijuego. */
    private fun choosing(vararg sides: Side) = board(Tile.COINS, *sides).let { it.copy(turn = it.sides.size - 1, current = it.sides.size - 1, phase = Phase.MOVE, path = listOf(1)) }.send("arrived").send("next")

    @Test
    fun whoeverIsLastChoosesTheMinigame() {
        val choosing = choosing(Side(listOf(0), stars = 1), Side(listOf(1), coins = 2), Side(listOf(2)))
        assertEquals(Phase.GAME to 1, choosing.phase to choosing.current)
        assertEquals(2, choosing.choices.toSet().size)
        assertSame(choosing, choosing.send("play", 2))
        val playing = choosing.send("play", 1)
        assertEquals(choosing.choices[1], playing.game)
        val next = playing.finishGame(listOf(1, 2, 3)).send("next")
        assertEquals(listOf(Phase.TURN, 0, 2), listOf(next.phase, next.current, next.round))
    }

    @Test
    fun minigamesPayEachSide() {
        val teams = choosing(Side(listOf(0, 2)), Side(listOf(1, 3), coins = 4))
        assertEquals(listOf(0, 1, 0, 1), teams.sideOf)
        val before = teams.coins
        val paid = teams.send("play", 0).copy(game = Game.PALABRAS).finishGame(listOf(3, 0, 1, 2))
        assertEquals(listOf(4, 2), paid.gains)
        assertEquals(listOf(before[0] + 4, before[1] + 2), paid.coins)
        assertEquals(listOf(1, 0), paid.sides.map { it.wins })
        // En la ronda siguiente le toca a la otra persona del equipo.
        assertEquals(listOf(0, 1, 2, 3), (0..3).map { teams.copy(turn = it, current = it % 2).active })
    }

    @Test
    fun havingMorePeopleGivesNoAdvantage() {
        val bomb = choosing(Side(listOf(0, 2, 4)), Side(listOf(1, 3))).send("play", 0).copy(game = Game.BOMBA)
        // En los demás juegos se suman los dos mejores de cada equipo.
        assertEquals(listOf(4, 3), bomb.copy(game = Game.PALABRAS).finishGame(listOf(2, 2, 1, 1, 2)).gains)
        // En la bomba, el equipo cobra lo que quien peor lo ha hecho.
        assertEquals(listOf(0, 2), bomb.finishGame(listOf(2, 2, 2, 2, 0)).gains)
    }

    @Test
    fun duelsTakeCoinsFromTheLoser() {
        val duel = board(Tile.DUEL, ana, leo.copy(coins = 2)).walk(1)
        assertSame(duel, duel.send("rival", 0))
        assertEquals(listOf(13, 0), duel.send("rival", 1).finishDuel(rivalWins = false).coins)
        assertEquals(listOf(5, 7), duel.send("rival", 1).finishDuel(rivalWins = true).coins)
        assertEquals(duel.coins, duel.send("rival", 1).finishDuel(rivalWins = null).coins)
    }

    @Test
    fun rightAnswersPay() {
        val quiz = board(Tile.QUIZ, ana, leo).walk(1).send("play")
        assertEquals(Phase.QUIZ, quiz.phase)
        assertEquals(listOf(10 + QUIZ_PRIZE, 10), quiz.finishQuiz(hit = true).coins)
        val missed = quiz.finishQuiz(hit = false)
        assertEquals(quiz.sides, missed.sides)
        assertEquals(1, missed.send("next").turn)
    }

    @Test
    fun surprisesChangeTheGame() {
        val landed = board(Tile.SURPRISE, ana.copy(square = 4), leo.copy(square = 9, coins = 2))
        fun after(surprise: Surprise) = landed.surprised(surprise, random)
        assertTrue(after(Surprise.STAR_MOVES).stars.none { it in landed.stars })
        assertEquals(listOf(13, 5), after(Surprise.RAIN).coins)
        assertEquals(listOf(12, 0), after(Surprise.TAX).coins)
        assertEquals(listOf(9, 3), after(Surprise.TREAT).coins)
        assertEquals(listOf(9, 4), after(Surprise.SWAP).sides.map { it.square })
        assertEquals(1, EsmorgaMap.way(after(Surprise.TAXI).side.square, landed.stars).size)
        // Se tira otra vez sin que pase el turno, y se puede usar otro objeto.
        val again = after(Surprise.AGAIN).copy(phase = Phase.LAND, tile = Tile.SURPRISE, used = true).send("next")
        assertEquals(listOf(0, Phase.TURN, false), listOf(again.turn, again.phase, again.used))
        assertEquals(1, after(Surprise.SWAP).copy(phase = Phase.LAND, tile = Tile.SURPRISE).send("next").turn)
    }

    @Test
    fun finalStarsCanChangeTheWinner() {
        val last = board(Tile.COINS, ana.copy(stars = 1), leo.copy(coins = 30, wins = 1), rounds = 1, bonus = true).copy(phase = Phase.REWARD, turn = 1, current = 1, game = Game.BOMBA)
        val end = generateSequence(last) { it.send("next") }.first { it.phase == Phase.END }
        assertEquals(listOf(1), end.leaders)
        assertEquals(listOf(1, 2), end.sides.map { it.stars })
    }

    @Test
    fun giftsAreCoinsWhenTheyWouldBeOfNoUse() {
        assertEquals(Tile.COINS to emptyList<Item>(), board(Tile.GIFT, ana, leo, rounds = 1).walk(3).let { it.tile to it.side.items })
        assertEquals(Tile.GIFT to 1, board(Tile.GIFT, ana, leo, rounds = 2).walk(3).let { it.tile to it.side.items.size })
        assertEquals(Tile.COINS, board(Tile.GIFT, ana.copy(items = List(MAX_ITEMS + 1) { Item.CHOOSE }), leo).walk(3).tile)
    }

    /** Lo que tocaría alguien sin pensar. */
    private fun anything(game: Esmorga, random: Random): JSONObject {
        val other = (game.sides.indices - game.current).random(random)
        val action = JSONObject()
        return when (game.phase) {
            Phase.TURN -> game.usable.randomOrNull(random)?.takeIf { random.nextBoolean() }?.let { action.put("use", it.name).put("target", other).put("value", DieFaces.random(random)) } ?: action.put("roll", true)
            Phase.MOVE, Phase.PRIZE -> action.put("arrived", game.moves)
            Phase.FORK -> action.put("path", if (EsmorgaMap.toll(game.side.square, game.routes[1]) > game.side.coins) 0 else random.nextInt(2))
            Phase.STAR -> action.put(if (random.nextInt(4) > 0) "buy" else "pass", true)
            Phase.SHOP -> game.shop.filter { it.price <= game.side.coins }.randomOrNull(random)?.let { action.put("buy", it.name) } ?: action.put("pass", true)
            Phase.WITCH -> if (game.sides[other].coins > 0 && random.nextBoolean()) action.put("rob", other) else action.put("pass", true)
            Phase.GAME -> action.put("play", random.nextInt(game.choices.size))
            else -> action.put("rival", other).put("play", true).put("next", true)
        }
    }

    /** Una partida entera. Los minijuegos salen al azar y [decide] elige todo lo demás. */
    private fun simulate(random: Random, players: Int, options: EsmorgaOptions, check: (Esmorga) -> Unit = {}, decide: (Esmorga) -> JSONObject): Esmorga {
        var game = startEsmorga(List(players) { "J$it" }, options, random)
        var steps = 0
        while (game.phase != Phase.END) {
            check(steps++ < 2000) { "No termina" }
            check(game)
            game = when (game.phase) {
                Phase.MINI -> game.finishGame(List(players) { random.nextInt(0, 6) })
                Phase.DUEL -> game.finishDuel(random.nextBoolean())
                Phase.QUIZ -> game.finishQuiz(random.nextBoolean())
                else -> game.act(decide(game), games, random)
            }
        }
        return game
    }

    /** Juega partidas enteras al azar y comprueba que ni se atascan ni se rompen al mandarlas a otro móvil. */
    @Test
    fun randomGamesAlwaysEnd() = repeat(300) { seed ->
        val random = Random(seed)
        val players = 2 + seed % 9
        val options = EsmorgaOptions(teams = esmorgaTeams(EsmorgaOptions(teams = seed % 5), players), rounds = 3 + seed % 4)
        val end = simulate(random, players, options, check = { game ->
            assertEquals(game, esmorgaFromJson(JSONObject(game.toJson().toString())))
            assertTrue(game.sides.all { it.coins >= 0 && it.items.size <= MAX_ITEMS && it.square in EsmorgaMap.spots.indices })
            assertEquals(2, game.stars.toSet().size)
            // Nadie se queda sin turno, tampoco tras los duelos y las preguntas de las últimas rondas.
            if (game.phase == Phase.TURN) assertEquals(game.turn % game.sides.size, game.current)
            if (game.phase == Phase.REWARD && game.tile != Tile.QUIZ) assertEquals(game.sides.size, game.gains.size)
            if (game.phase == Phase.LAND) assertEquals(game.tile == Tile.SURPRISE, game.surprise != null)
        }) { anything(it, random) }
        assertEquals(options.rounds, end.round)
    }

    /** Lo que se decide en el mapa importa: con los minijuegos al azar, quien juega con cabeza gana bastante más de lo que le tocaría. */
    @Test
    fun goodDecisionsWin() {
        val random = Random(1)
        val games = 600
        val wins = (0 until games).sumOf {
            val end = simulate(random, 4, EsmorgaOptions()) { game -> if (game.active == 0) esmorgaPlan(game, random) ?: anything(game, random) else anything(game, random) }
            val side = end.sideOf[0]
            if (side in end.leaders) 1.0 / end.leaders.size else 0.0
        }
        assertTrue("${wins / games}", wins / games > 0.33)
    }

    /** Hay juegos que solo funcionan por equipos y otros que solo todos contra todos. */
    @Test
    fun gamesDependOnTeams() {
        val teams = EsmorgaOptions(teams = 2)
        assertTrue(Game.SINTONIA in esmorgaGames(OnePhoneMinis, teams, 4) && Game.SINTONIA !in esmorgaGames(OnePhoneMinis, EsmorgaOptions(), 4))
        assertTrue(Game.SINTONIA in esmorgaGames(RoomMinis, EsmorgaOptions(), 4))
        listOf(Game.REBANO, Game.PREFIERES, Game.IMPOSTOR).forEach {
            assertTrue(it.name, it in esmorgaGames(RoomMinis, EsmorgaOptions(), 4) && it !in esmorgaGames(RoomMinis, teams, 4))
        }
    }

    @Test
    fun sharedCoinsDependOnTheShareOfPeople() {
        assertEquals(listOf(0, 1, 2, 2, 4), listOf(0 to 5, 1 to 9, 1 to 2, 2 to 4, 9 to 9).map { (hits, guessers) -> sharedCoins(hits, guessers) })
    }

    /** Siendo dos no sirven los que consisten en ayudar a otra persona, porque solo se ayudaría al rival. */
    @Test
    fun twoPeopleOnlyCompete() {
        assertEquals(listOf(Game.BOMBA, Game.PREGUNTAS) + SoloGames, esmorgaGames(OnePhoneMinis, EsmorgaOptions(), 2))
        assertEquals(listOf(Game.BOMBA, Game.PREGUNTAS, Game.GATILLO, Game.CATEGORIAS) + SoloGames, esmorgaGames(RoomMinis, EsmorgaOptions(), 2))
        assertTrue(Game.PALABRAS in esmorgaGames(RoomMinis, EsmorgaOptions(), 3))
        assertEquals(1, startEsmorga(listOf("Ana", "Leo"), EsmorgaOptions()).onlyRival)
        assertNull(startEsmorga(listOf("Ana", "Leo", "Sol"), EsmorgaOptions()).onlyRival)
    }
}
