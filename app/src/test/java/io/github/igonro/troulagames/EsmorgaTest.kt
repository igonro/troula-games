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
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EsmorgaTest {
    private val random = Random(7)
    private val games = listOf(Game.BOMBA, Game.PALABRAS, Game.PREFIERES)

    private fun Esmorga.act(vararg values: Pair<String, Any>) = act(JSONObject(values.toMap()), games, random)
    private fun Esmorga.send(key: String, value: Any = true) = act(key to value)

    /** Mapa con la misma casilla en todas partes, salvo en las de [special]. */
    private fun board(tile: Tile, vararg sides: Side, land: Land = Land.ISLA, stars: List<Int> = listOf(30, 31), rounds: Int = 6, bonus: Boolean = false, special: Map<Int, Tile> = emptyMap()) = Esmorga(
        List(sides.size) { "J$it" },
        sides.toList(),
        land,
        List(land.map.spots.size) { special[it] ?: tile },
        rounds,
        bonus,
        stars,
    )

    /** El mapa de verdad, con la primera persona justo antes de [spot]. */
    private fun at(land: Land, spot: Int, vararg sides: Side = arrayOf(ana, leo), rounds: Int = 6) = board(Tile.DUEL, *sides, land = land, rounds = rounds, special = land.map.spots.indices.associateWith { land.map.spots[it].tile }).settled(random)
        .let { game -> game.copy(stars = game.stars.ifEmpty { listOf(land.map.starSpots.last { it != spot }) }, sides = listOf(game.side.copy(square = land.map.back(spot, 1))) + game.sides.drop(1)) }

    private fun Esmorga.pick(line: Phrase, rival: Int = -1) = act("ask" to asking!!.name, "pick" to ask.options.indexOfFirst { it.line == line }, "rival" to rival)

    private val ana = Side(0, items = listOf(Item.STAFF))
    private val leo = Side(1)

    private fun Esmorga.use(item: Item, key: String = "none", value: Int = 0) = act("use" to item.name, key to value)
    private fun Esmorga.walk(steps: Int) = use(Item.STAFF, "value", steps).let { if (it.path.isEmpty()) it.send("arrived").send("path", 0) else it }.send("arrived")
    private val Esmorga.coins get() = sides.map { it.coins }

    @Test
    fun theMapsHaveNoDeadEnds() = Land.entries.forEach { land ->
        val map = land.map
        val all = map.spots.indices
        all.forEach { spot -> assertTrue("$land $spot", (all - spot).all { map.way(spot, listOf(it)).isNotEmpty() }) }
        // Cada camino de un cruce tiene su nombre, y el primero queda cerca de la salida.
        val forks = all.filter { map.next(it).size > 1 }
        forks.forEach { fork -> assertEquals("$land $fork", map.next(fork).size, map.spots[fork].routes.size) }
        assertTrue("$land", forks.any { it in map.ahead(EsmorgaMap.START, 5) })
        assertTrue("$land", map.spots.size in 30..45 && map.starSpots.size > 8)
        assertTrue("$land", map.spots.all { it.x in 0f..map.width.toFloat() && it.y in 0f..map.height.toFloat() })
        assertEquals("$land", land.deal != null, map.spots.any { it.tile == Tile.DEAL && it.person != null })
        assertEquals("$land", land.place != 0, map.places.isNotEmpty())
        repeat(20) {
            val board = map.board(random)
            assertEquals(map.spots.map { it.tile }.sorted(), board.sorted())
            assertEquals(map.places, all.filter { board[it] == Tile.PLACE })
        }
    }

    @Test
    fun theRulesHaveWhatTheyNeed() {
        fun zone(land: Land, name: String) = assertTrue("$land $name", land.map.zone(name).isNotEmpty())
        zone(Land.CATEDRAIS, "praia")
        zone(Land.MINO, "rio")
        zone(Land.EZARO, "canon")
        zone(Land.AROUSA, "muelle")
        repeat(3) { zone(Land.COSTADAMORTE, "cabo$it") }
        listOf(Land.CATEDRAIS to "praia", Land.EZARO to "canon", Land.COSTADAMORTE to "cabo0").forEach { (land, name) -> assertTrue("$land", land.map.zones.getValue(name).size > 2) }
        listOf(Land.COSTADAMORTE to "faro", Land.COCA to "coca", Land.COCA to "tesouro", Land.BURATO to "bote").forEach { (land, name) -> assertTrue("$land", name in land.map.points) }
        assertEquals(4, Land.AROUSA.map.places.size)
        listOf(Land.ANCARES, Land.EZARO, Land.BURATO, Land.COCA).forEach { assertEquals("$it", 1, it.map.places.size) }
        val summit = Land.ANCARES.map.places.single()
        assertTrue(Land.ANCARES.map.next(summit).any { Land.ANCARES.map.ride(summit, it)?.sled == true })
        val port = Land.ISLA.map.places.single()
        assertEquals(1, Land.ISLA.map.next(port).count { Land.ISLA.map.toll(port, it) == RIDE_PRICE })
    }

    @Test
    fun aForkShowsEveryPlaceWhereTheStepsCanEnd() = Land.entries.forEach { land ->
        val map = land.map
        map.spots.indices.forEach { from ->
            (0..8).fold(listOf(from)) { ends, steps ->
                assertEquals("$land $from $steps", ends.toSet(), map.reach(from, steps).toSet())
                ends.flatMap(map::next)
            }
        }
    }

    /** Quien lleva a otro sitio enseña dónde se cae si se acepta y si no. */
    @Test
    fun aRideShowsWhereItLeads() {
        val map = Land.COSTADAMORTE.map
        val keeper = map.spots.indices.first { map.spots[it].tile == Tile.DEAL }
        val asked = at(Land.COSTADAMORTE, keeper).copy(level = 1).walk(3)
        val cape = map.zone("cabo1").minBy { map.way(keeper, listOf(it)).size }
        assertEquals(listOf(map.reach(cape, 2), map.reach(keeper, 2)), asked.landings)
        val there = asked.pick(Phrase.FOLLOW_LIGHT)
        assertEquals(listOf(cape, 2, 5), listOf(there.path.single(), there.left, there.side.coins))
        // Los tratos que no mueven a nadie no enseñan nada.
        val meiga = Land.ISLA.map.spots.indices.first { Land.ISLA.map.spots[it].tile == Tile.DEAL }
        assertEquals(emptyList<List<Int>>(), at(Land.ISLA, meiga).walk(3).landings)
    }

    @Test
    fun teamsFollowTheOrderInWhichPeopleSit() {
        assertEquals(listOf(listOf(0, 2), listOf(1, 3)), esmorgaTeamsOf(4, 2))
        assertEquals(0, esmorgaTeams(EsmorgaOptions(teams = 2), 3))
        assertEquals(3, esmorgaTeams(EsmorgaOptions(teams = 4), 6))
    }

    @Test
    fun stopsToOfferStars() {
        val offered = board(Tile.DUEL, ana.copy(coins = 25), leo, stars = listOf(2, 30)).walk(3)
        assertEquals(Phase.ASK to Asking.STAR, offered.phase to offered.asking)
        assertEquals(2 to 1, offered.side.square to offered.left)
        // Un toque pensado para otra pregunta no vale.
        assertSame(offered, offered.act("ask" to "SHOP", "pick" to 0))
        val bought = offered.pick(Phrase.BUY_STAR)
        assertEquals(1 to 25 - STAR_PRICE, bought.side.stars to bought.side.coins)
        // La vieira se va a otro sitio, que no puede estar justo delante.
        assertEquals(2, bought.stars.toSet().size)
        assertTrue(2 !in bought.stars)
        // Primero se celebra. El aviso de otra animación no vale.
        assertEquals(Phase.PRIZE to Phrase.STAR, bought.phase to bought.notes.last().line)
        assertSame(bought, bought.send("arrived", bought.moves - 1))
        val walking = bought.send("arrived", bought.moves)
        assertEquals(Phase.MOVE to listOf(3), walking.phase to walking.path)
        val passed = offered.pick(Phrase.LEAVE)
        assertEquals(listOf(25, 0, 2), listOf(passed.side.coins, passed.side.stars, passed.stars.first()))
        val poor = board(Tile.DUEL, ana.copy(coins = 5), leo, stars = listOf(2, 30)).walk(3)
        assertEquals(Phase.LAND to listOf(Phrase.POOR), poor.phase to poor.notes.map { it.line })
    }

    @Test
    fun choosesTheWayAtForks() {
        val fork = Land.ISLA.map.spots.indices.first { Land.ISLA.map.next(it).size > 1 }
        val start = board(Tile.DUEL, ana, leo).let { it.copy(sides = listOf(it.side.copy(square = Land.ISLA.map.back(fork, 1)), leo)) }.walk(3)
        assertEquals(Phase.FORK to 2, start.phase to start.left)
        assertSame(start, start.send("path", 2))
        assertEquals(Land.ISLA.map.next(fork)[1], start.send("path", 1).path.first())
        // En la dorna se paga, y no se puede subir sin dinero ni cuenta como andar.
        val port = Land.ISLA.map.places.single()
        val boat = Land.ISLA.map.next(port).indexOfFirst { Land.ISLA.map.toll(port, it) > 0 }
        val rolled = board(Tile.DUEL, ana.copy(square = port), leo).use(Item.STAFF, "value", 3)
        // Aunque empiece en un cruce, primero se ve girar el dado antes de elegir camino.
        assertEquals(Triple(Phase.MOVE, true, emptyList<Int>()), Triple(rolled.phase, rolled.rolling, rolled.path))
        val quay = rolled.send("arrived")
        assertEquals(Phase.FORK, quay.phase)
        val sailing = quay.send("path", boat)
        assertEquals(listOf(10 - RIDE_PRICE, 1, 0), listOf(sailing.side.coins, sailing.path.size, sailing.side.steps))
        val poor = quay.copy(sides = listOf(quay.side.copy(coins = RIDE_PRICE - 1), leo))
        assertSame(poor, poor.send("path", boat))
    }

    @Test
    fun passingTheStartPays() {
        val last = Land.ISLA.map.back(0, 1)
        val passed = board(Tile.DUEL, ana.copy(square = last), leo).walk(2)
        assertEquals(10 + START_PASS_COINS, passed.side.coins)
        assertEquals(listOf(Phrase.START), passed.notes.map { it.line })
        assertEquals(2, passed.side.steps)
        // Con eso puede llegar para la vieira que está justo después.
        assertEquals(Asking.STAR, board(Tile.DUEL, ana.copy(square = last, coins = 8), leo, stars = listOf(1, 30)).walk(2).asking)
    }

    @Test
    fun shopsSellOneItem() {
        val start = board(Tile.DUEL, ana.copy(coins = 20), leo, special = mapOf(2 to Tile.SHOP))
        val shop = start.walk(3)
        assertEquals(Asking.SHOP to 3, shop.asking to shop.shop.size)
        val item = shop.shop.first()
        val bought = shop.act("ask" to "SHOP", "pick" to 0)
        assertEquals(listOf(item) to 20 - item.price, bought.side.items to bought.side.coins)
        assertEquals(Phase.MOVE, bought.phase)
        // En la última ronda ya no serviría de nada comprar.
        assertEquals(Phase.LAND, start.copy(rounds = 1).walk(3).phase)
        assertEquals(Phase.LAND, start.copy(sides = listOf(ana.copy(coins = 1), leo)).walk(3).phase)
    }

    @Test
    fun theChestMakesYouStop() {
        val start = board(Tile.DUEL, ana, leo, special = mapOf(2 to Tile.CHEST))
        val chest = start.walk(3)
        assertEquals(Asking.CHEST, chest.asking)
        val full = chest.pick(Phrase.PLANT)
        assertEquals(listOf(Phase.LAND, 2, 10 + CHEST_COINS, false), listOf(full.phase, full.side.square, full.side.coins, full.chest))
        assertEquals(3, chest.pick(Phrase.LEAVE).path.single())
        // Si se cae justo en ella no hay nada que pensar, y vacía no da nada.
        assertEquals(10 + CHEST_COINS, start.walk(2).side.coins)
        assertEquals(10, start.copy(chest = false).walk(2).side.coins)
        assertEquals(Phase.LAND, start.copy(chest = false).walk(3).phase)
    }

    @Test
    fun rollingAtAForkAfterDrivingDoesNotReplayTheTractorPath() {
        val map = Land.ISLA.map
        val fork = map.spots.indices.first { map.next(it).size > 1 }
        val driver = ana.copy(square = map.back(fork, 1), items = listOf(Item.TRACTOR))
        val driven = board(Tile.COINS, driver, leo, stars = listOf(map.next(fork).first())).use(Item.TRACTOR)
        assertEquals(fork, driven.side.square)
        val roll = driven.send("roll")
        assertTrue(roll.path.isEmpty())
        val choice = roll.send("arrived")
        assertEquals(Phase.FORK, choice.phase)
        assertEquals(roll.dice.sum(), choice.left)
        assertEquals(driver.coins, choice.side.coins)
    }

    @Test
    fun flashPrizesDoubleOnlyInTheLastRound() {
        val flash = board(Tile.COINS, ana, leo).copy(phase = Phase.MINI, game = Game.FLASH)
        assertEquals(listOf(10, 0), flash.finishGame(listOf(10, 0)).gains)
        assertEquals(listOf(20, 0), flash.copy(rounds = 1).finishGame(listOf(10, 0)).gains)
    }

    @Test
    fun coinTilesCountDoubleInTheLastRound() {
        assertEquals(13, board(Tile.COINS, ana, leo).walk(1).side.coins)
        assertEquals(16, board(Tile.COINS, ana, leo, rounds = 1).walk(1).side.coins)
        assertEquals(0, board(Tile.LOSE, ana.copy(coins = 1), leo).walk(1).side.coins)
    }

    @Test
    fun oneItemIsUsedInEachTurn() {
        val start = board(Tile.COINS, ana.copy(items = listOf(Item.STAFF, Item.GULL, Item.GARLIC)), leo.copy(coins = 5))
        assertSame(start, start.use(Item.LIQUEUR))
        assertSame(start, start.use(Item.STAFF, "value", 11))
        assertSame(start, start.use(Item.GULL, "target", 0))
        assertSame(start, start.use(Item.GARLIC))
        val robbed = start.use(Item.GULL, "target", 1)
        assertEquals(listOf(15, 0), robbed.coins)
        assertEquals(Phase.TURN to listOf(Item.STAFF, Item.GARLIC), robbed.phase to robbed.side.items)
        assertSame(robbed, robbed.use(Item.STAFF, "value", 4))
        assertEquals(Phase.MOVE, robbed.send("roll").phase)
        val two = board(Tile.COINS, ana.copy(items = listOf(Item.LIQUEUR)), leo).use(Item.LIQUEUR)
        assertEquals(2 to true, two.dice.size to two.rolling)
        // El tractor deja justo antes de la vieira, así que siempre se pasa por ella.
        val tractor = board(Tile.COINS, ana.copy(items = listOf(Item.TRACTOR)), leo, stars = listOf(4, 30)).use(Item.TRACTOR)
        assertEquals(3, tractor.side.square)
        assertEquals(emptyList<Item>(), tractor.copy(sides = listOf(tractor.side.copy(items = listOf(Item.TRACTOR)), leo), used = false).usable)
    }

    @Test
    fun somePeppersAreHotAndSomeAreNot() {
        val eaten = List(60) { board(Tile.DUEL, ana.copy(items = listOf(Item.PEPPERS)), leo).use(Item.PEPPERS) }
        eaten.forEach {
            val steps = it.left + it.path.size
            assertEquals(if (it.notes.single().line == Phrase.PEPPER_MILD) it.dice.single() + PEPPER_STEPS else (it.dice.single() + 1) / 2, steps)
        }
        assertEquals(2, eaten.map { it.notes.single().line }.toSet().size)
    }

    @Test
    fun gorseAndCowsWaitForTheirVictim() {
        val start = board(Tile.DUEL, ana.copy(square = 2, items = listOf(Item.GORSE, Item.COWS, Item.GORSE)), Side(1, items = listOf(Item.STAFF)))
        val set = start.use(Item.GORSE)
        assertEquals(listOf(Trap(2, 0)), set.traps)
        // Cada uno puede tener solo uno puesto.
        assertEquals(listOf(Item.COWS), set.copy(used = false, sides = listOf(set.side.copy(square = 3), set.sides[1])).usable)
        val next = set.copy(current = 1, notes = emptyList(), used = false)
        val caught = next.walk(3)
        assertEquals(listOf(10 + TRAP_COINS, 10 - TRAP_COINS), caught.coins)
        assertEquals(emptyList<Trap>(), caught.traps)
        // La ristra de ajos se gasta en su lugar.
        val safe = next.copy(sides = listOf(next.sides[0], next.side.copy(items = listOf(Item.STAFF, Item.GARLIC)))).walk(3)
        assertEquals(listOf(10, 10) to emptyList<Item>(), safe.coins to safe.side.items)

        val slowed = start.use(Item.COWS, "target", 1)
        assertEquals(emptyList<Int>(), slowed.targets(Item.COWS))
        val turn = slowed.copy(current = 1, used = false)
        assertSame(turn, turn.use(Item.STAFF, "value", 4))
        repeat(20) { assertTrue(turn.send("roll").dice.single() in 1..3) }
        assertEquals(0, turn.send("roll").side.limit)
    }

    /** Partida en la que el bando 0 acaba la ronda y se elige minijuego. */
    private fun choosing(vararg sides: Side) = board(Tile.COINS, *sides).let { it.copy(turn = it.sides.size - 1, current = it.sides.size - 1, phase = Phase.MOVE, path = listOf(1)) }.send("arrived").send("next")

    @Test
    fun whoeverIsLastChoosesTheMinigame() {
        val choosing = choosing(Side(0, stars = 1), Side(1, coins = 2), Side(2))
        assertEquals(Phase.GAME to 1, choosing.phase to choosing.current)
        assertEquals(2, choosing.choices.toSet().size)
        assertSame(choosing, choosing.send("play", 2))
        val playing = choosing.send("play", 1)
        assertEquals(choosing.choices[1], playing.game)
        val next = playing.finishGame(listOf(1, 2, 3)).send("next")
        assertEquals(listOf(Phase.TURN, 0, 2), listOf(next.phase, next.current, next.round))
    }

    /** Dos contra dos, alternados: 0 y 2 contra 1 y 3. */
    private fun pair(team: Int, coins: Int = 10, first: List<Item> = emptyList(), second: List<Item> = emptyList()) =
        listOf(Side(team, coins, items = first + Item.STAFF, team = team), Side(team + 2, coins, items = second, team = team))
    private fun teams(tile: Tile = Tile.COINS, blue: List<Side> = pair(0), red: List<Side> = pair(1), land: Land = Land.ISLA) = board(tile, blue[0], red[0], blue[1], red[1], land = land)

    @Test
    fun theBestAverageWinsThePrizeOnce() {
        val playing = teams(red = pair(1, coins = 4)).copy(phase = Phase.MINI, game = Game.PALABRAS)
        assertEquals(listOf(0, 1, 0, 1), playing.teamOf)
        val paid = playing.finishGame(listOf(3, 0, 1, 2))
        assertEquals(listOf(10, 0, 10, 0), paid.gains)
        assertEquals(listOf(20, 4, 20, 4), paid.coins)
        assertEquals(listOf(1, 0, 1, 0), paid.sides.map { it.wins })
        // El empate reparte y no cuenta como victoria. Sin aciertos no cobra nadie.
        val tie = playing.finishGame(listOf(3, 2, 1, 2))
        assertEquals(listOf(5, 5, 5, 5) to listOf(0, 0, 0, 0), tie.gains to tie.sides.map { it.wins })
        assertEquals(playing.coins, playing.finishGame(listOf(0, 0, 0, 0)).coins)
        // En La bomba, perder una vez cada equipo también es un empate.
        assertEquals(listOf(5, 5, 5, 5), playing.copy(game = Game.BOMBA).finishGame(listOf(0, 0, 0, 0)).gains)
        // En la última ronda, el doble.
        assertEquals(20, playing.copy(rounds = 1).finishGame(listOf(3, 0, 1, 2)).gains.first())
    }

    /** Gana quien queda primero. Con más gente, también se llevan algo los siguientes. */
    @Test
    fun theWinnerTakesThePrize() {
        fun gains(points: List<Int>, lead: Int = -1, game: Game = Game.ECO) =
            board(Tile.COINS, *Array(points.size) { Side(it) }).copy(phase = Phase.MINI, game = game).finishGame(points, lead).gains
        assertEquals(listOf(5, 0), gains(listOf(2, 1)))
        assertEquals(listOf(0, 5, 0, 5), gains(listOf(1, 3, 2, 3)))
        assertEquals(listOf(5, 1, 0, 1, 0), gains(listOf(9, 4, 3, 4, 0)))
        assertEquals("Con dos ganadores no hay segundo", listOf(5, 5, 0, 0, 0), gains(listOf(9, 9, 3, 2, 1)))
        assertEquals(listOf(5, 2, 1, 0, 0, 0, 0, 0, 0), gains(listOf(9, 8, 7, 6, 5, 4, 3, 2, 1)))
        assertEquals("Sin puntos no hay premio", listOf(0, 0, 0), gains(listOf(0, 0, 0)))
        // Quien da las pistas no compite: cobra lo suyo.
        assertEquals(listOf(3, 0, 5), gains(listOf(3, 1, 2), lead = 0, game = Game.PALABRAS))
        assertEquals(listOf(5, 5, 0), gains(listOf(8, 7, 1), lead = 0, game = Game.PALABRAS))
        // En La bomba, si a cada uno le explota una vez, es un empate.
        assertEquals(listOf(5, 5), gains(listOf(0, 0), game = Game.BOMBA))
        assertEquals(listOf(5, 0, 0), gains(listOf(4, 0, 0), game = Game.BOMBA))
        // En los de fingir ya se sabe lo que gana cada uno.
        assertEquals(listOf(2, 2, 2), gains(listOf(2, 2, 2), game = Game.IMPOSTOR))
    }

    @Test
    fun havingMorePeopleGivesNoAdvantage() {
        val sides = listOf(0, 1, 0, 1, 0).mapIndexed { player, team -> Side(player, team = team) }
        val playing = board(Tile.COINS, *sides.toTypedArray()).copy(phase = Phase.MINI, game = Game.ECO)
        assertEquals(listOf(5, 5, 5, 5, 5), playing.finishGame(listOf(2, 2, 2, 2, 2)).gains)
        assertEquals(listOf(0, 10, 0, 10, 0), playing.finishGame(listOf(2, 2, 2, 3, 2)).gains)
        // Cada ronda empieza una ficha después, y todas juegan una vez en cada una.
        val turns = List(25) { turn -> playing.copy(turn = turn, phase = Phase.REWARD, rounds = 9, tile = Tile.DUEL).let { if (turn % 5 == 4) it.copy(tile = null) else it }.send("next").current }
        assertEquals(listOf(1, 2, 3, 4), turns.take(4))
        turns.drop(4).take(20).chunked(5).forEach { assertEquals(setOf(0, 1, 2, 3, 4), it.toSet()) }
        assertEquals(listOf(1, 2, 3, 4), (0..3).map { turns[4 + it * 5] })
        assertTrue(playing.helpFor(1) > 0 && playing.helpFor(0) == 0)
    }

    @Test
    fun aTeamSharesTheBagButNotTheItems() {
        // Lo que cobra uno es de los dos, y una vieira cuenta una vez.
        val landed = teams().walk(1)
        assertEquals(listOf(13, 10, 13, 10), landed.coins)
        val bought = teams(Tile.DUEL, pair(0, 15)).copy(stars = listOf(2, 30)).walk(3).pick(Phrase.BUY_STAR)
        assertEquals(listOf(1, 0, 1, 0) to listOf(3, 10, 3, 10), bought.sides.map { it.stars } to bought.coins)
        assertEquals(1, bought.placeOf(2))
        assertEquals(listOf(0), bought.leaders)
        assertEquals(listOf(0, 1), bought.heads)
        // La lluvia moja cada bolsa una vez.
        assertEquals(listOf(13, 13, 13, 13), teams().copy(phase = Phase.LAND, tile = Tile.SURPRISE).surprised(Surprise.RAIN).coins)
    }

    @Test
    fun matesAreNotRivals() {
        val start = teams(Tile.DUEL, pair(0, first = listOf(Item.GULL, Item.COWS)), pair(1, second = listOf(Item.GARLIC)))
        assertEquals(listOf(1, 3), start.rivals)
        assertEquals(listOf(1, 3) to listOf(1), start.targets(Item.COWS) to start.targets(Item.GULL))
        assertSame(start, start.use(Item.COWS, "target", 2))
        // Los ajos de cualquiera protegen la bolsa, pero no la ficha de otro.
        val shielded = start.use(Item.GULL, "target", 1)
        assertEquals(listOf(10, 10, 10, 10) to emptyList<Item>(), shielded.coins to shielded.sides[3].items)
        assertEquals(3, start.use(Item.COWS, "target", 1).sides[1].limit)
        // Ni pinchan los toxos propios ni se reta a un compañero.
        val trapped = start.copy(traps = listOf(Trap(1, 2)))
        assertEquals(trapped.coins, trapped.walk(1).coins)
        assertEquals(listOf(5, 15, 5, 15), start.copy(traps = listOf(Trap(1, 3))).walk(1).coins)
        val duel = start.walk(1)
        assertSame(duel, duel.send("rival", 2))
        assertEquals(listOf(5, 15, 5, 15), duel.send("rival", 3).finishDuel(rivalWins = true).coins)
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
        val landed = board(Tile.SURPRISE, ana, leo.copy(coins = 2), stars = listOf(4, 30)).copy(phase = Phase.LAND, tile = Tile.SURPRISE)
        assertEquals(listOf(13, 5), landed.surprised(Surprise.RAIN).coins)
        assertEquals(listOf(12, 0), landed.surprised(Surprise.TAX).coins)
        assertEquals(3, landed.surprised(Surprise.TRACTOR).side.square)
        assertEquals(1, landed.surprised(Surprise.TRACTOR).send("next").turn)
    }

    @Test
    fun finalStarsCanChangeTheWinner() {
        val last = board(Tile.COINS, ana.copy(stars = 1), leo.copy(wins = 1, steps = 9), rounds = 1, bonus = true).copy(phase = Phase.REWARD, turn = 1, current = 1, game = Game.BOMBA)
        val end = generateSequence(last) { it.send("next") }.first { it.phase == Phase.END }
        assertEquals(listOf(1), end.leaders)
        assertEquals(listOf(1, 2), end.sides.map { it.stars })
    }

    @Test
    fun everyoneWhoTiesForAFinalStarGetsOne() {
        val last = board(Tile.COINS, ana.copy(wins = 2, steps = 9), leo.copy(wins = 2, steps = 9), Side(2, wins = 1, steps = 3), rounds = 1, bonus = true).copy(phase = Phase.REWARD, turn = 2, current = 2, game = Game.BOMBA)
        val end = generateSequence(last) { it.send("next") }.first { it.phase == Phase.END }
        assertEquals(listOf(2, 2, 0), end.sides.map { it.stars })
    }

    /** O Apalpador nunca hace que el último adelante a alguien, pero quien tiene menos vieiras no adelanta a nadie por muchas castañas que reciba. */
    @Test
    fun theApalpadorNeverChangesTheOrder() {
        fun gift(last: Side, ahead: Side) = board(Tile.DUEL, last, ahead).endRound(3).sides[0].coins - last.coins
        assertEquals(listOf(3, 2, 0), listOf(19, 17, 15).map { gift(ana.copy(coins = 15), leo.copy(coins = it)) })
        assertEquals(3, gift(ana.copy(coins = 20), leo.copy(coins = 2, stars = 1)))
    }

    @Test
    fun giftsAreCoinsWhenTheyWouldBeOfNoUse() {
        assertEquals(Tile.COINS to emptyList<Item>(), board(Tile.GIFT, ana, leo, rounds = 1).walk(3).let { it.tile to it.side.items })
        assertEquals(Tile.GIFT to 1, board(Tile.GIFT, ana, leo, rounds = 2).walk(3).let { it.tile to it.side.items.size })
        assertEquals(Tile.COINS, board(Tile.GIFT, ana.copy(items = List(MAX_ITEMS + 1) { Item.STAFF }), leo).walk(3).tile)
    }

    /** Acaba la ronda [round] sin más. */
    private fun Esmorga.endRound(round: Int = 1) = copy(phase = Phase.REWARD, tile = null, turn = round * sides.size - 1).send("next")

    @Test
    fun theBeachIsRichButTheTideRises() {
        val beach = Land.CATEDRAIS.map.zone("praia")
        val rich = beach.first { Land.CATEDRAIS.map.spots[it].tile == Tile.COINS }
        val start = at(Land.CATEDRAIS, rich)
        assertEquals(2 * TILE_COINS, start.copy(sides = listOf(start.side.copy(square = rich), leo)).tileCoins)
        val calm = start.copy(sides = listOf(ana.copy(square = rich), leo)).endRound(1)
        assertEquals(rich to 10, calm.side.square to calm.side.coins)
        val tide = start.copy(sides = listOf(ana.copy(square = rich), leo)).endRound(3)
        assertEquals(Phase.EVENT, tide.phase)
        assertTrue(tide.side.square !in beach)
        assertTrue(tide.notes.any { it.line == Phrase.TIDE && it.who == listOf(0) })
        assertEquals(Phase.TURN to emptyList<Note>(), tide.send("arrived", tide.moves).let { it.phase to it.notes })
    }

    @Test
    fun theTideIsOnlyAnnouncedAtTheStart() {
        val start = at(Land.CATEDRAIS, 0)
        assertEquals(listOf(listOf(2), listOf(2, 4), listOf(3), listOf(3, 6, 9)), listOf(4, 5, 6, 10).map { start.copy(rounds = it).tides })
        val risky = start.copy(turn = 2 * start.sides.size)
        assertEquals(emptyList<Int>() to null, risky.danger to risky.status)
        assertEquals(emptyList<Int>(), at(Land.MINO, 0).tides)
    }

    @Test
    fun mussels() {
        val batea = Land.AROUSA.map.places.first()
        val start = at(Land.AROUSA, batea)
        assertEquals(listOf(6, 6, 6, 6), start.endRound().pots)
        assertEquals(10, start.endRound().pots.let { start.copy(pots = listOf(10, 9, 8, 7)).endRound().pots.max() })
        val asked = start.walk(2)
        assertEquals(Asking.BATEA, asked.asking)
        val full = asked.pick(Phrase.PLANT)
        assertEquals(listOf(14, 0, batea), listOf(full.side.coins, full.pots.first(), full.side.square))
        assertEquals(14, start.walk(1).side.coins)
    }

    @Test
    fun theLighthouseMovesAround() {
        val map = Land.COSTADAMORTE.map
        val cape = map.zone("cabo1").first { map.spots[it].tile != Tile.PLACE }
        val start = at(Land.COSTADAMORTE, cape).copy(level = 1, stars = listOf(cape))
        assertEquals(CHEAP_STAR_PRICE, start.starPrice(cape))
        assertEquals(1 to 2 + LIGHT_COINS, start.walk(1).pick(Phrase.BUY_STAR).let { it.side.stars to it.side.coins })
        val next = start.endRound()
        assertTrue(next.level in listOf(0, 2))
        assertEquals(STAR_PRICE, next.starPrice(cape))
    }

    @Test
    fun theLightPaysForEveryStep() {
        val map = Land.COSTADAMORTE.map
        val cape = map.zone("cabo1")
        val before = map.back(cape.first(), 1)
        // Con lo que gana por el camino le llega justo para la vieira.
        val poor = ana.copy(coins = CHEAP_STAR_PRICE - 2 * LIGHT_COINS, square = before)
        val lit = at(Land.COSTADAMORTE, cape.first()).copy(sides = listOf(poor, leo), level = 1, stars = listOf(cape[1]))
        val offered = lit.walk(4)
        assertEquals(Asking.STAR to CHEAP_STAR_PRICE, offered.asking to offered.side.coins)
        assertEquals(listOf(Phrase.LIT to 2 * LIGHT_COINS), offered.notes.map { it.line to it.amount })
        val dark = lit.copy(level = 0, stars = emptyList()).walk(2)
        assertTrue(dark.notes.none { it.line == Phrase.LIT })
    }

    @Test
    fun theRiverDragsYou() {
        val map = Land.MINO.map
        val wet = map.zone("rio").first()
        val start = at(Land.MINO, wet)
        val dragged = start.copy(sides = listOf(ana.copy(square = wet), leo)).endRound()
        assertEquals(map.ahead(wet, 3).last() to 10, dragged.side.square to dragged.side.coins)
        assertEquals(0, dragged.sides[1].square)
        val xacia = at(Land.MINO, map.spots.indices.first { map.spots[it].tile == Tile.DEAL }).walk(2).pick(Phrase.RIVER_PUSH, 1)
        assertTrue(xacia.sides[1].square in map.zone("rio"))
    }

    @Test
    fun theSummitHasItsOwnStar() {
        val map = Land.ANCARES.map
        val summit = map.places.single()
        val start = at(Land.ANCARES, summit)
        val bought = start.walk(3).pick(Phrase.BUY_STAR)
        assertEquals(1 to 10 - CHEAP_STAR_PRICE, bought.side.stars to bought.side.coins)
        assertTrue(summit in bought.stars)
        // Para bajar en trineo hay que pagar. Sin dinero, toca andar.
        val fork = bought.send("arrived")
        assertEquals(Phase.FORK, fork.phase)
        val sled = fork.routes.indexOfFirst { map.ride(summit, it) != null }
        assertSame(fork, fork.send("path", sled))
        val down = fork.copy(sides = listOf(fork.side.copy(coins = 5), leo)).send("path", sled)
        assertEquals(Triple(Phase.MOVE, 1, 2), Triple(down.phase, down.left, down.side.coins))
        assertTrue(map.ride(summit, down.path.single())!!.sled)
        assertEquals(down.path.single(), down.send("arrived").side.square)
    }

    @Test
    fun theDamOverflows() {
        val map = Land.EZARO.map
        val canyon = map.zone("canon").first()
        val start = at(Land.EZARO, map.places.single()).let { it.copy(sides = listOf(it.side.copy(square = 0), leo.copy(square = canyon))) }
        assertEquals(1, start.endRound().level)
        val flood = start.copy(level = 3).endRound()
        assertEquals(listOf(0, 10, 5), listOf(flood.level) + flood.coins)
        // La compuerta solo se toca una vez por ronda, y si no se pasa a nadie le toca la riada.
        val near = start.copy(level = 3, sides = listOf(start.side.copy(square = map.back(map.places.single(), 1)), start.sides[1]))
        val lever = near.walk(2)
        assertEquals(Asking.LEVER, lever.asking)
        val lowered = lever.pick(Phrase.LOWER)
        assertEquals(2 to true, lowered.level to lowered.moved)
        assertEquals(Phase.LAND, near.copy(moved = true).walk(1).phase)
    }

    @Test
    fun whatIsLostFallsIntoTheHole() {
        val map = Land.BURATO.map
        val hole = map.places.single()
        val lose = map.spots.indices.first { map.spots[it].tile == Tile.LOSE }
        assertEquals(9, at(Land.BURATO, lose).walk(1).pots.single())
        val asked = at(Land.BURATO, hole).walk(1)
        assertEquals(Asking.BURATO, asked.asking)
        assertEquals(13 to 3, asked.pick(Phrase.HALF).let { it.side.coins to it.pots.single() })
        val tries = List(60) { asked.pick(Phrase.ALL) }
        assertEquals(setOf(16 to 0, 6 to 10), tries.map { it.side.coins to it.pots.single() }.toSet())
    }

    @Test
    fun cowbellsCatchUp() {
        val map = Land.LAZA.map
        val bell = map.places.first()
        val ahead = map.ahead(bell, 5).last()
        val asked = at(Land.LAZA, bell, ana, leo.copy(square = ahead)).walk(3)
        assertEquals(Asking.CATCH, asked.asking)
        val caught = asked.pick(Phrase.CATCH)
        assertEquals(listOf(ahead) to true, caught.path to caught.leap)
        assertEquals(Phase.LAND, at(Land.LAZA, bell, ana, leo.copy(square = map.back(bell, 3))).walk(1).phase)
    }

    @Test
    fun jumpsOneBonfireInEachTurn() {
        val fire = Land.RIAZOR.map.places.first()
        val asked = at(Land.RIAZOR, fire).walk(1)
        assertEquals(Asking.FIRE, asked.asking)
        assertEquals(12, asked.pick(Phrase.WARM).side.coins)
        val jumped = asked.pick(Phrase.JUMP)
        assertEquals(listOf(8, 3, true), listOf(jumped.side.coins, jumped.left + jumped.path.size, jumped.once))
    }

    @Test
    fun theHolyCompanyWalks() {
        val map = Land.TEIXIDO.map
        val start = at(Land.TEIXIDO, map.places.first())
        val from = map.spots.indices.first { spot -> map.ahead(spot, 4).let { way -> 0 !in way && way.none { it in map.places } } }
        val met = start.copy(level = from, sides = listOf(ana.copy(square = map.ahead(from, 2).last()), leo.copy(square = map.places.first()))).endRound()
        assertEquals(listOf(7, 10), met.coins)
        assertEquals(map.ahead(from, 4), met.path)
        // En un cruceiro no puede hacer nada, y por eso ofrece plantarse si anda cerca.
        val cross = map.places.first()
        val near = start.copy(level = map.back(cross, 1))
        assertEquals(Asking.CROSS, near.walk(2).asking)
        assertEquals(10, near.walk(2).pick(Phrase.PLANT).copy(phase = Phase.LAND).endRound().side.coins)
        assertTrue(cross !in near.danger)
    }

    @Test
    fun hotSprings() {
        val pool = Land.TERMAS.map.places.first()
        assertEquals(10 + 6, at(Land.TERMAS, pool).walk(4).pick(Phrase.PLANT).side.coins)
        assertEquals(10 + 8, at(Land.TERMAS, pool).walk(9).pick(Phrase.PLANT).side.coins)
        assertEquals(10 + 2, at(Land.TERMAS, pool).walk(1).side.coins)
        val granny = Land.TERMAS.map.spots.indices.first { Land.TERMAS.map.spots[it].tile == Tile.DEAL }
        assertEquals(14 to 5, at(Land.TERMAS, granny).walk(1).pick(Phrase.EAT).let { it.side.coins to it.side.limit })
    }

    @Test
    fun theCocaSleepsOrCollects() {
        val lair = Land.COCA.map.places.single()
        val start = at(Land.COCA, lair)
        val awake = start.copy(level = 1).walk(2)
        assertEquals(6 to 16, awake.side.coins to awake.pots.single())
        assertEquals(Phase.MOVE, awake.phase)
        val asleep = start.copy(level = 0).walk(2)
        assertEquals(22 to 0, asleep.side.coins to asleep.pots.single())
        assertEquals(setOf(0, 1), List(40) { start.endRound().level }.toSet())
    }

    @Test
    fun theWitchOnlyHelpsWhoeverPays() {
        val spot = Land.ISLA.map.spots.indices.first { Land.ISLA.map.spots[it].tile == Tile.DEAL }
        val witch = at(Land.ISLA, spot, ana.copy(coins = 30), leo.copy(coins = 5, stars = 1)).walk(1)
        assertEquals(Asking.DEAL, witch.asking)
        assertSame(witch, witch.pick(Phrase.CURSE))
        assertEquals(listOf(31, 0), witch.pick(Phrase.CURSE, 1).coins)
        val stolen = witch.pick(Phrase.CURSE_STAR, 1)
        assertEquals(Triple(Phase.PRIZE, listOf(1, 0), 10), Triple(stolen.phase, stolen.sides.map { it.stars }, stolen.side.coins))
        assertEquals(Phase.LAND, stolen.send("arrived").phase)
        assertEquals(witch.sides, witch.pick(Phrase.LEAVE).sides)
        val garlic = witch.copy(sides = listOf(witch.side, witch.sides[1].copy(items = listOf(Item.GARLIC)))).pick(Phrase.CURSE_STAR, 1)
        assertEquals(1 to Phase.LAND, garlic.sides[1].stars to garlic.phase)
    }

    @Test
    fun theOneWhoIsLastGetsSomeHelp() {
        assertEquals(listOf(20, 13), board(Tile.DUEL, ana.copy(coins = 20), leo).endRound(3).coins)
        // Nunca tanto como para adelantar a nadie: ganar un minijuego no puede salir mal.
        assertEquals(listOf(12, 12), board(Tile.DUEL, ana.copy(coins = 12), leo.copy(coins = 11)).endRound(3).coins)
        val last = board(Tile.DUEL, ana, leo).endRound(5)
        assertTrue(last.isLastRound && last.stars.size == 3)
    }

    /** Lo que tocaría alguien sin pensar. */
    private fun anything(game: Esmorga, random: Random): JSONObject {
        val other = game.rivals.random(random)
        val action = JSONObject()
        return when (game.phase) {
            Phase.TURN -> game.usable.randomOrNull(random)?.takeIf { random.nextBoolean() }?.let { action.put("use", it.name).put("target", game.targets(it).randomOrNull(random) ?: other).put("value", game.faces.random(random)) } ?: action.put("roll", true)
            Phase.MOVE, Phase.PRIZE, Phase.EVENT -> action.put("arrived", game.moves)
            Phase.FORK -> action.put("path", game.routes.indices.filter { game.map.toll(game.side.square, game.routes[it]) <= game.side.coins }.random(random))
            Phase.ASK -> game.ask.options.withIndex().filter { it.value.enabled }.random(random).let { (index, option) -> action.put("ask", game.asking!!.name).put("pick", index).put("rival", option.rivals.randomOrNull(random) ?: -1) }
            Phase.GAME -> action.put("play", random.nextInt(game.choices.size))
            else -> action.put("rival", other).put("play", true).put("next", true)
        }
    }

    /** Una partida entera. Los minijuegos salen al azar y [decide] elige todo lo demás. */
    private fun simulate(random: Random, players: Int, options: EsmorgaOptions, check: (Esmorga) -> Unit = {}, decide: (Esmorga) -> JSONObject): Esmorga {
        var game = startEsmorga(List(players) { "J$it" }, options, random)
        var steps = 0
        while (game.phase != Phase.END) {
            check(steps++ < 3000) { "No termina" }
            check(game)
            val next = when (game.phase) {
                Phase.MINI -> game.finishGame(List(players) { random.nextInt(0, 6) })
                Phase.DUEL -> game.finishDuel(random.nextBoolean())
                Phase.QUIZ -> game.finishQuiz(random.nextBoolean())
                else -> game.act(decide(game), games, random)
            }
            check(next !== game || Item.COWS in game.usable) { "Atascado en ${game.phase} ${game.asking} de ${game.land}" }
            game = next
        }
        return game
    }

    /** Juega partidas enteras al azar en todos los mapas y comprueba que ni se atascan ni se rompen al mandarlas a otro móvil. */
    @Test
    fun randomGamesAlwaysEnd() = repeat(390) { seed ->
        val random = Random(seed)
        val players = 2 + seed % 9
        val options = EsmorgaOptions(Land.entries[seed % Land.entries.size], esmorgaTeams(EsmorgaOptions(teams = seed % 5), players), rounds = 3 + seed % 4)
        val texts = RuntimeEnvironment.getApplication().resources
        val end = simulate(random, players, options, check = { game ->
            assertEquals(game, esmorgaFromJson(JSONObject(game.toJson().toString())))
            assertTrue(game.sides.all { it.coins >= 0 && it.items.size <= MAX_ITEMS && it.square in game.map.spots.indices })
            assertEquals(game.stars.size, game.stars.toSet().size)
            assertTrue(game.stars.size in 2..4 && game.pots.all { it >= 0 })
            // Nadie se queda sin turno, tampoco tras los duelos y las preguntas de las últimas rondas.
            val even = game.heads.map { game.mates(it).size }.distinct().size == 1
            if (game.phase == Phase.TURN) assertEquals((game.turn + if (even) 0 else game.round - 1) % game.sides.size, game.current)
            assertEquals(game.sides.indices.toSet(), game.upcoming.toSet())
            // La bolsa es la misma para todo el equipo.
            game.heads.forEach { head -> assertEquals(1, game.mates(head).map { game.sides[it].run { Triple(coins, stars, wins) } }.toSet().size) }
            if (game.phase == Phase.REWARD && game.tile != Tile.QUIZ) assertEquals(game.sides.size, game.gains.size)
            if (game.phase == Phase.LAND) assertEquals(game.tile == Tile.SURPRISE, game.surprise != null)
            // Todo lo que se lee está bien escrito.
            if (seed < 52) EsmorgaTexts(game, texts).let { says -> (says.notes + says.title + says.help + says.status + says.offers.map { it.name + it.help }).forEach { assertTrue(it, '%' !in it && "null" !in it) } }
        }) { anything(it, random) }
        assertEquals(options.rounds, end.round)
    }

    /** Lo que se decide en el mapa importa: con los minijuegos al azar, quien juega con cabeza gana bastante más de lo que le tocaría. */
    @Test
    fun goodDecisionsWin() {
        val random = Random(1)
        val games = 650
        val wins = (0 until games).sumOf {
            val end = simulate(random, 4, EsmorgaOptions(Land.entries[it % Land.entries.size])) { game -> if (game.active == 0) esmorgaPlan(game, random) ?: anything(game, random) else anything(game, random) }
            val side = end.sides.indexOfFirst { it.player == 0 }
            if (side in end.leaders) 1.0 / end.leaders.size else 0.0
        }
        assertTrue("${wins / games}", wins / games > 0.33)
    }

    /** Con la misma suerte en los minijuegos, un equipo de dos gana a uno de tres más o menos la mitad de las veces. */
    @Test
    fun smallTeamsHaveAChance() {
        val random = Random(3)
        val games = 650
        val wins = (0 until games).sumOf {
            val end = simulate(random, 5, EsmorgaOptions(Land.entries[it % Land.entries.size], teams = 2)) { game -> esmorgaPlan(game, random) ?: anything(game, random) }
            if (end.leaders.size > 1) 0.5 else if (end.sides[end.leaders.single()].team == 1) 1.0 else 0.0
        }
        assertTrue("${wins / games}", wins / games in 0.42..0.58)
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
        assertEquals(listOf(0, 1, 3, 3, 5), listOf(0 to 5, 1 to 9, 1 to 2, 2 to 4, 9 to 9).map { (hits, guessers) -> sharedCoins(hits, guessers) })
    }

    /** Siendo dos no sirven los que consisten en ayudar a otra persona, porque solo se ayudaría al rival. */
    @Test
    fun twoPeopleOnlyCompete() {
        assertEquals(listOf(Game.BOMBA, Game.PREGUNTAS) + SoloGames, esmorgaGames(OnePhoneMinis, EsmorgaOptions(), 2))
        assertEquals(listOf(Game.BOMBA, Game.PREGUNTAS, Game.GATILLO, Game.CATEGORIAS, Game.FLASH) + SoloGames, esmorgaGames(RoomMinis, EsmorgaOptions(), 2))
        assertTrue(Game.PALABRAS in esmorgaGames(RoomMinis, EsmorgaOptions(), 3))
        assertEquals(1, startEsmorga(listOf("Ana", "Leo"), EsmorgaOptions()).onlyRival)
        assertNull(startEsmorga(listOf("Ana", "Leo", "Sol"), EsmorgaOptions()).onlyRival)
    }
}
