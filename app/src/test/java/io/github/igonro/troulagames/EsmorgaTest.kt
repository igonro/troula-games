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

    /** Tablero con la misma casilla en todas partes. */
    private fun board(tile: Tile, vararg sides: Side, stars: List<Int> = listOf(20, 22), rounds: Int = 6, bonus: Boolean = false) = Esmorga(
        List(sides.sumOf { it.members.size }) { "J$it" },
        sides.toList(),
        List(BOARD_SIZE) { Square(tile, if (tile == Tile.GAME) Game.BOMBA else null) },
        rounds,
        bonus,
        stars,
    )

    private val ana = Side(listOf(0), item = Item.CHOOSE)
    private val leo = Side(listOf(1))

    private fun Esmorga.walk(steps: Int) = send("choose", steps).send("arrived")

    @Test
    fun boardMixesTheChosenGames() {
        val board = esmorgaBoard(games, random)
        assertEquals(BOARD_SIZE, board.size)
        assertEquals(games.associateWith { 4 }, board.mapNotNull { it.game }.groupingBy { it }.eachCount())
        // No hay dos minijuegos seguidos, ni siquiera al dar la vuelta.
        assertTrue(board.indices.all { board[it].game == null || board[(it + 1) % BOARD_SIZE].game == null })
        assertEquals(BOARD_SIZE, board.indices.map(::boardCell).toSet().size)
    }

    @Test
    fun teamsFollowTheOrderInWhichPeopleSit() {
        assertEquals(listOf(listOf(0, 2), listOf(1, 3)), esmorgaSides(4, 2))
        assertEquals(listOf(listOf(0), listOf(1), listOf(2)), esmorgaSides(3, 0))
        assertEquals(0, esmorgaTeams(EsmorgaOptions(teams = 2), 3))
        assertEquals(3, esmorgaTeams(EsmorgaOptions(teams = 4), 6))
    }

    @Test
    fun buysStarsWhenPassingOverThem() {
        val passed = board(Tile.DUEL, ana.copy(coins = 25), leo, stars = listOf(2, 5)).walk(8)
        assertEquals(2, passed.side.stars)
        assertEquals(5, passed.side.coins)
        assertEquals(2, passed.bought)
        assertEquals(2, passed.stars.toSet().size)
        assertTrue(passed.stars.none { it in setOf(2, 5) || (it - 8 + BOARD_SIZE) % BOARD_SIZE <= 3 })

        val poor = board(Tile.DUEL, ana.copy(coins = 9), leo, stars = listOf(2, 5)).walk(8)
        assertEquals(0, poor.side.stars)
        assertEquals(listOf(2, 5), poor.stars)
    }

    @Test
    fun coinTilesCountDoubleInTheLastRound() {
        assertEquals(8, board(Tile.COINS, ana, leo).walk(1).side.coins)
        assertEquals(11, board(Tile.COINS, ana, leo, rounds = 1).walk(1).side.coins)
        val unlucky = board(Tile.LOSE, ana.copy(coins = 1), leo).walk(1)
        assertEquals(0, unlucky.side.coins)
        assertEquals(1, unlucky.side.badLuck)
    }

    @Test
    fun itemsAreUsedOnce() {
        val start = board(Tile.COINS, ana, leo)
        assertSame(start, start.send("double"))
        assertSame(start, start.send("choose", 11))
        assertEquals(null, start.send("choose", 4).side.item)

        val robbed = board(Tile.COINS, ana.copy(item = Item.ROB), leo.copy(coins = 3)).send("rob", 1)
        assertEquals(listOf(8, 0), robbed.sides.map { it.coins })
        assertEquals(Phase.TURN, robbed.phase)
        assertEquals(2, board(Tile.COINS, ana.copy(item = Item.DOUBLE), leo).send("double").dice.size)
    }

    @Test
    fun minigamesPayEachSide() {
        val teams = board(Tile.GAME, Side(listOf(0, 2), item = Item.CHOOSE), Side(listOf(1, 3)))
        val landed = teams.walk(1)
        assertEquals(Game.BOMBA, landed.game)
        val other = landed.send("other")
        assertTrue(other.game in games - Game.BOMBA)
        // Solo se puede cambiar una vez por casilla.
        assertSame(other, other.send("other"))
        assertEquals(listOf(0, 1, 0, 1), landed.sideOf)
        val paid = other.send("play").finishGame(listOf(3, 0, 1, 2))
        assertEquals(listOf(4, 2), paid.gains)
        assertEquals(listOf(9, 7), paid.sides.map { it.coins })
        assertEquals(listOf(1, 0), paid.sides.map { it.wins })
        // En la ronda siguiente le toca a la otra persona del equipo.
        assertEquals(listOf(0, 1, 2, 3), generateSequence(teams) { it.copy(turn = it.turn + 1) }.take(4).map { it.active }.toList())
    }

    @Test
    fun havingMorePeopleGivesNoAdvantage() {
        val bomb = board(Tile.GAME, Side(listOf(0, 2, 4), item = Item.CHOOSE), Side(listOf(1, 3))).walk(1).send("play")
        // En los demás juegos se suman los dos mejores de cada equipo.
        assertEquals(listOf(4, 3), bomb.copy(game = Game.PALABRAS).finishGame(listOf(2, 2, 1, 1, 2)).gains)
        // En la bomba, el equipo cobra lo que quien peor lo ha hecho.
        assertEquals(listOf(0, 2), bomb.finishGame(listOf(2, 2, 2, 2, 0)).gains)
    }

    @Test
    fun duelsTakeCoinsFromTheLoser() {
        val duel = board(Tile.DUEL, ana, leo.copy(coins = 2)).walk(1)
        assertSame(duel, duel.send("rival", 0))
        assertEquals(listOf(8, 0), duel.send("rival", 1).finishDuel(rivalWins = false).sides.map { it.coins })
        assertEquals(listOf(0, 7), duel.send("rival", 1).finishDuel(rivalWins = true).sides.map { it.coins })
        assertEquals(duel.sides.map { it.coins }, duel.send("rival", 1).finishDuel(rivalWins = null).sides.map { it.coins })
    }

    @Test
    fun rightAnswersGiveAStar() {
        val quiz = board(Tile.QUIZ, ana, leo).walk(1).send("play")
        assertEquals(Phase.QUIZ, quiz.phase)
        assertEquals(listOf(1, 0), quiz.finishQuiz(hit = true).sides.map { it.stars })
        val missed = quiz.finishQuiz(hit = false)
        assertEquals(quiz.sides, missed.sides)
        assertEquals(1, missed.send("next").turn)
    }

    @Test
    fun surprisesChangeTheGame() {
        val landed = board(Tile.SURPRISE, ana.copy(square = 4), leo.copy(square = 9, coins = 2))
        fun after(surprise: Surprise) = landed.surprised(surprise, random)
        assertTrue(after(Surprise.STAR_MOVES).stars.none { it in landed.stars })
        assertEquals(listOf(8, 5), after(Surprise.RAIN).sides.map { it.coins })
        assertEquals(listOf(7, 0), after(Surprise.TAX).sides.map { it.coins })
        assertEquals(listOf(4, 3), after(Surprise.TREAT).sides.map { it.coins })
        assertEquals(listOf(9, 4), after(Surprise.SWAP).sides.map { it.square })
        assertTrue(after(Surprise.TAXI).side.square + 1 in landed.stars)
        assertEquals(0, after(Surprise.AGAIN).copy(phase = Phase.LAND).send("next").turn)
    }

    /** Si la sorpresa lleva la ficha a un minijuego, no se juega ni se pierde el turno. */
    @Test
    fun surprisesThatMoveThePieceEndTheTurn() = listOf(Surprise.SWAP, Surprise.TAXI).forEach { surprise ->
        val mixed = board(Tile.GAME, ana, leo.copy(square = 9)).let { it.copy(board = it.board.mapIndexed { i, square -> if (i == 1) Square(Tile.SURPRISE) else square }) }
        // Al caer ya sale una sorpresa al azar, así que se devuelven las fichas a su sitio antes de probar la otra.
        val landed = mixed.walk(1).let { it.copy(stars = mixed.stars, sides = listOf(it.sides[0].copy(square = 1), it.sides[1].copy(square = 9))) }
        val moved = landed.surprised(surprise, random)
        assertEquals(Tile.GAME, moved.board[moved.side.square].tile)
        assertSame(moved, moved.send("play"))
        assertEquals(1, moved.copy(surprise = surprise).send("next").turn)
    }

    @Test
    fun finalStarsCanChangeTheWinner() {
        val last = board(Tile.COINS, ana.copy(stars = 1), leo.copy(coins = 30, wins = 1), rounds = 1, bonus = true)
        val end = generateSequence(last.copy(turn = 1).send("roll").send("arrived")) { it.send("next") }.first { it.phase == Phase.END }
        assertEquals(listOf(1), end.leaders)
        assertEquals(listOf(1, 2), end.sides.map { it.stars })
    }

    @Test
    fun giftsAreCoinsWhenThereIsNoTurnLeftToUseThem() {
        assertEquals(null, board(Tile.GIFT, ana, leo, rounds = 1).walk(3).side.item)
        assertEquals(Tile.COINS, board(Tile.GIFT, ana, leo, rounds = 1).walk(3).tile)
        assertEquals(Tile.GIFT, board(Tile.GIFT, ana, leo, rounds = 2).walk(3).tile)
    }

    /** Juega partidas enteras al azar y comprueba que ni se atascan ni se rompen al mandarlas a otro móvil. */
    @Test
    fun randomGamesAlwaysEnd() = repeat(300) { seed ->
        val random = Random(seed)
        val players = 2 + seed % 9
        val options = EsmorgaOptions(teams = esmorgaTeams(EsmorgaOptions(teams = seed % 5), players), rounds = 3 + seed % 4)
        var game = startEsmorga(List(players) { "J$it" }, options, games, random)
        var steps = 0
        while (game.phase != Phase.END) {
            check(steps++ < 1000) { "No termina" }
            assertEquals(game, esmorgaFromJson(JSONObject(game.toJson().toString())))
            assertTrue(game.sides.all { it.coins >= 0 && it.square in 0 until BOARD_SIZE })
            assertEquals(2, game.stars.toSet().size)
            if (game.phase == Phase.LAND) {
                assertEquals(game.tile == Tile.GAME, game.game != null)
                assertEquals(game.tile == Tile.SURPRISE, game.surprise != null)
            }
            val other = (game.sides.indices - game.current).random(random)
            game = when (game.phase) {
                Phase.MINI -> game.finishGame(List(players) { random.nextInt(-2, 6) })
                Phase.DUEL -> game.finishDuel(random.nextBoolean())
                Phase.QUIZ -> game.finishQuiz(random.nextBoolean())
                else -> {
                    val action = JSONObject().put("arrived", true).put("play", true).put("rival", other).put("next", true).put("roll", true)
                    if (random.nextBoolean()) action.put("double", true).put("choose", 3).put("rob", other)
                    game.act(action, games, random)
                }
            }
        }
        assertEquals(options.rounds * game.sides.size, game.turn + 1)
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
        assertEquals(1, startEsmorga(listOf("Ana", "Leo"), EsmorgaOptions(), listOf(Game.BOMBA)).onlyRival)
        assertNull(startEsmorga(listOf("Ana", "Leo", "Sol"), EsmorgaOptions(), listOf(Game.BOMBA)).onlyRival)
    }
}
