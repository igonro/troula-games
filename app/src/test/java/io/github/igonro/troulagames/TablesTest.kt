package io.github.igonro.troulagames

import android.content.Context
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Juega partidas completas al azar tocando solo lo que se ve en las pantallas. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es")
class TablesTest {
    private val decks = Decks(RuntimeEnvironment.getApplication())
    private val everyName = listOf("Ana", "Leo", "Sol", "Uxía", "Iria", "Hugo", "Noa", "Teo", "Eva", "Gael", "Mar", "Xoel", "Lía", "Brais", "Zoe", "Iván", "Luz", "Roi", "Mía", "Pau")

    /** Lo que se puede enviar desde una pantalla. */
    private fun choices(view: JSONObject, random: Random): List<JSONObject> {
        if (view.optString("phase") == "SERIES") return choices(view.getJSONObject("mini"), random)
        val found = listOfNotNull(view.optJSONObject("auto")).toMutableList()
        view.optJSONArray("frames")?.objects()?.forEach { frame -> frame.getJSONArray("actions").objects().mapNotNullTo(found) { it.optJSONObject("act") } }
        val fields = mutableMapOf<String, String>()
        for (block in view.getJSONArray("ui").objects()) {
            if (block.getString("t") == "field") fields[block.getString("id")] = if (block.getBoolean("number")) "${random.nextInt(2000)}" else listOf("hola", "casa", "A", "ñandú").random(random)
            if (block.getString("t") == "keypad") fields[block.getString("id")] = "${random.nextInt(2000)}"
            block.optJSONObject("act")?.let(found::add)
            val cells = (block.optJSONArray("cells") ?: block.optJSONArray("cards") ?: block.optJSONArray("wires"))?.objects()
                ?: if (block.getString("t") == "piles") block.getJSONArray("people").objects().flatMap { it.getJSONArray("cards").objects() } else if (block.getString("t") == "seats") block.getJSONArray("people").objects() else continue
            assertTrue(cells.isNotEmpty())
            val count = block.optInt("pick")
            if (count > 0) {
                val order = block.getJSONArray("order").ints()
                val picks = order.ifEmpty { if (block.getBoolean("repeats")) List(count) { cells.indices.random(random) } else cells.indices.shuffled(random).take(count) }
                found += JSONObject().put("picks", JSONArray(picks)).put("errors", random.nextInt(3))
            }
            cells.mapNotNullTo(found) { it.optJSONObject("act") }
        }
        for (block in view.getJSONArray("actions").objects()) {
            val action = JSONObject((block.optJSONObject("act") ?: continue).toString())
            if (!block.getBoolean("enabled")) continue
            val needs = block.getString("needs")
            if (needs.isNotEmpty()) action.put(needs, fields.getValue(needs))
            // Si se protesta por todo, ¡Suéltala! no acaba nunca.
            if (action.has("finish") && random.nextBoolean() || action.has("doubt") && random.nextInt(4) > 0) continue
            found += action
        }
        return found.map { choice -> JSONObject(choice.toString()).put("ms", random.nextInt(9000)).put("step", view.getString("step")) }
    }

    private fun playToTheEnd(label: String, names: List<String>, game: TableGame, random: Random) {
        val table = if (game.onePhone) OnePhoneTable(names, game) else null
        repeat(150_000) {
            game.coins?.let { coins ->
                assertEquals(label, names.size, coins.size)
                assertTrue(label, coins.all { it >= 0 })
                names.indices.forEach { game.view(it) }
                return
            }
            val player = if (table == null) names.indices.random(random) else table.next ?: 0
            val choice = choices(game.view(player), random).randomOrNull(random)
            when {
                choice != null && random.nextInt(8) > 0 -> game.act(player, choice)
                random.nextInt(60) == 0 && game.view(0).optBoolean("force") -> game.act(0, act("force" to true))
                else -> game.tick()
            }
        }
        error("$label no termina: ${game.view(0)}")
    }

    private fun everyGame(onePhone: Boolean) = Tables.filterKeys { if (onePhone) it.playsOnOnePhone else it.playsInRoom }.forEach { (game, spec) ->
        for (players in listOf(game.minPlayers, game.minPlayers + 1, minOf(game.maxPlayers, 7), minOf(game.maxPlayers, 20)).distinct()) {
            // Los que tienen su propia pantalla se prueban aparte.
            val excluded = spec.games?.invoke(players, onePhone).orEmpty().filter { it !in Tables && it !in SoloGames || it == Game.TORNEO }.toSet()
            val variants = 0..spec.variants.lastIndex.coerceAtLeast(0)
            for (variant in variants) for (rounds in listOfNotNull(spec.rounds?.first ?: 1, 2, FREE_ROUNDS.takeIf { spec.rounds != null }).distinct()) {
                val label = "$game con $players, modalidad $variant, $rounds rondas y ${if (onePhone) "un móvil" else "varios"}"
                val names = everyName.take(players)
                // Con menos segundos entre bolas, un Bingo sin límite de rondas acaba siempre dentro de los pasos que se dan.
                val options = spec.defaults.copy(seconds = 3, rounds = if (spec.rounds == null) spec.defaults.rounds else rounds, variant = variant, extra = rounds == 2, excluded = excluded)
                if (!spec.canStart(options, players, onePhone)) continue
                val random = Random(players * 100 + rounds * 10 + variant)
                playToTheEnd(label, names, spec.create(names, options, decks, onePhone).also { it.onePhone = onePhone }, random)
            }
        }
    }

    @Test
    fun everyGameEndsPassingOnePhone() = everyGame(onePhone = true)

    @Test
    fun everyGameEndsWithOnePhoneEach() = everyGame(onePhone = false)

    @Test
    fun everyMinigameEnds() = SoloGames.forEach { game ->
        for (onePhone in listOf(true, false)) {
            val names = everyName.take(4)
            playToTheEnd("$game", names, createSolo(game, names).also { it.onePhone = onePhone }, Random(1))
        }
    }

    @Test
    fun sheepInPairsEnds() = listOf(4, 5).forEach { players ->
        playToTheEnd("Por parejas con $players", everyName.take(players), OndaRoom(everyName.take(players), 2, Random(1)) { "Di un color" }, Random(1))
    }

    @Test
    fun prizesDependOnThePlace() {
        assertEquals(listOf(5, 3, 2, 1, 0), prizes(listOf(9, 7, 5, 3, 1)))
        // Los empatados cobran lo mismo y el siguiente baja los puestos que ocupan.
        assertEquals(listOf(5, 5, 2, 0), prizes(listOf(4, 4, 3, 0)))
        assertEquals(listOf(1, 1, 1), prizes(listOf(2, 2, 2)))
        assertEquals(listOf(0, 5), prizes(listOf(-3, 0)))
    }

    @Test
    fun namesAreJoinedInSpanish() {
        assertEquals("Ana", listOf("Ana").joined())
        assertEquals("Ana, Leo y Sol", listOf("Ana", "Leo", "Sol").joined())
        assertEquals("Ana e Iria", listOf("Ana", "Iria").joined())
    }

    @Test
    fun diezScoresTheCaptainAndWhoeverIsInPlace() {
        val room = DiezRoom(everyName.take(4), 1, Random(3)) { "Una excusa: mala|buena" }
        val captain = room.pending.single()
        val speakers = (0..3).map { (captain + it) % 4 }.drop(1)
        val numbers = speakers.map { player -> room.view(player).getJSONArray("ui").objects().first { it.getString("t") == "cards" }.getJSONArray("cards").getJSONObject(0).getString("title").toInt() }
        room.act(captain, JSONObject().put("picks", JSONArray(speakers.indices.sortedBy { numbers[it] })))
        room.act(0, act("next" to true))
        val coins = room.coins!!
        assertEquals(5, coins[captain])
        assertEquals(listOf(0, 0, 0), coins.filterIndexed { player, _ -> player != captain })
    }

    @Test
    fun houstonCountsEachCutWireOnce() = repeat(50) { seed ->
        val room = HoustonRoom(listOf("Ana", "Leo"), calm = false, random = Random(seed))
        val astronaut = (0..1).first { "Eres el astronauta" in room.view(it).toString() }
        repeat(2) { room.act(it, act("ready" to true)) }
        fun screen() = room.view(astronaut).toString()
        if ("Hay que cortar varios cables" !in screen()) return@repeat
        repeat(3) { room.act(astronaut, act("wire" to 0)) }
        assertTrue("⚪⚪" in screen())
    }

    @Test
    fun bingoFollowsTheChosenPaceAndHistory() = listOf(true, false).forEach { history ->
        val room = BingoRoom(listOf("Ana", "Leo"), 1, seconds = 10, crazy = false, history = history, doubleLast = false, random = Random(1))
        repeat(2) { room.act(it, act("cards" to 3)) }
        fun ball() = room.view(0).getJSONArray("ui").objects().firstOrNull { it.getString("t") == "balls" }
        while (ball() == null) room.tick()
        val first = ball()!!.getJSONArray("numbers").getInt(0)
        var waited = 0
        while (ball()!!.getJSONArray("numbers").getInt(0) == first) {
            room.tick()
            waited++
        }
        assertEquals(10_000L, waited * room.tickMs)
        assertEquals("Bola 2 de 90", ball()!!.getString("text").lines().first())
        assertEquals(if (history) listOf(first) else emptyList<Int>(), ball()!!.getJSONArray("before").ints())
    }

    /** Un Bingo de una ronda visto por la primera persona. */
    private class OneBingo(cards: Int) {
        val room = BingoRoom(listOf("Ana", "Leo"), 1, seconds = 3, crazy = false, history = false, doubleLast = false, random = Random(1))
        val called = mutableSetOf<Int>()
        init { repeat(2) { room.act(it, act("cards" to cards)) } }
        fun ui(player: Int = 0) = room.view(player).getJSONArray("ui").objects()
        fun tickets(player: Int = 0) = ui(player).filter { it.getString("t") == "ticket" }
        fun cells(card: Int = 0, player: Int = 0) = tickets(player)[card].getJSONArray("cells").objects()
        fun numbers(card: Int = 0, player: Int = 0) = cells(card, player).mapNotNull { it.getString("text").toIntOrNull() }
        fun marked(mark: Mark, card: Int = 0) = cells(card).filter { it.optString("mark") == mark.name }.map { it.getString("text").toInt() }.toSet()
        fun mark(number: Int, player: Int = 0) = room.act(player, act("mark" to number))
        fun turn() = room.view(0).getJSONObject("turn").getString("text")
        fun prizes() = ui().first { "Línea: " in it.optString("text") }.getString("text")
        fun coins() = ui().first { it.getString("t") == "scores" }.getJSONArray("lines").objects().associate { it.getString("text") to it.getString("value").substringBefore(' ').toInt() }.let { listOf(it["Ana"], it["Leo"]) }

        /** Saca la bola siguiente. */
        fun draw() {
            val before = called.size
            while (called.size == before) {
                room.tick()
                ui().firstOrNull { it.getString("t") == "balls" }?.let { called += it.getJSONArray("numbers").ints() }
            }
        }
    }

    @Test
    fun aFalseLineCannotBeSungAgain() {
        val bingo = OneBingo(1)
        val row = bingo.cells().take(9).mapNotNull { it.getString("text").toIntOrNull() }
        // Hasta que haya salido alguno de la primera fila, pero no todos.
        while (row.none { it in bingo.called }) bingo.draw()
        row.dropLast(1).forEach { bingo.mark(it) }
        assertEquals("No se chiva de los que están mal", row.dropLast(1).toSet(), bingo.marked(Mark.RIGHT))
        bingo.room.act(0, act("unmark" to row.first()))
        assertEquals(row.drop(1).dropLast(1).toSet(), bingo.marked(Mark.RIGHT))
        bingo.mark(row.first())
        val before = bingo.prizes()
        bingo.mark(row.last())
        assertTrue("Línea falsa" in bingo.turn())
        assertEquals("Solo se borran los que estaban mal", row.filter { it in bingo.called }.toSet(), bingo.marked(Mark.RIGHT))
        assertEquals(row.filter { it !in bingo.called }.toSet(), bingo.marked(Mark.WRONG))
        assertEquals("No cuesta monedas", before, bingo.prizes())
        repeat(ticksIn(4)) { bingo.room.tick() }
        assertTrue(bingo.marked(Mark.WRONG).isEmpty())
        // Aunque después la tenga de verdad, ya no vale, y no se comprueba nada hasta el bingo.
        row.forEach { bingo.mark(it) }
        assertEquals(row.toSet(), bingo.marked(Mark.RIGHT))
        assertTrue("Línea: 6 monedas" in bingo.prizes())
        while (!bingo.called.containsAll(bingo.numbers())) bingo.draw()
        bingo.numbers().forEach { bingo.mark(it) }
        assertEquals("El bingo sí, con todo el bote", listOf(110, 90), bingo.coins())
    }

    @Test
    fun aFalseBingoOnlyVoidsItsCard() {
        val bingo = OneBingo(2)
        repeat(75) { bingo.draw() }
        val (first, second) = List(2) { bingo.numbers(it) }
        // La primera vez se queda sin línea, y la segunda, sin cartón.
        repeat(2) { first.forEach { bingo.mark(it) } }
        assertTrue("Bingo falso" in bingo.turn() && "Cartón 1" in bingo.turn())
        assertEquals(listOf("ANULADO", ""), bingo.tickets().map { it.getString("stamp") })
        assertTrue("Ya no se puede tocar", bingo.cells(0).none { it.has("act") })
        // Lo que estaba mal se borra también del otro cartón.
        assertTrue(bingo.marked(Mark.RIGHT, 1).all { it in bingo.called })
        while (!bingo.called.containsAll(second)) bingo.draw()
        second.forEach { bingo.mark(it) }
        assertEquals("Gana con el otro", listOf(120, 80), bingo.coins())
    }

    @Test
    fun theRoundEndsWhenEveryCardIsVoid() {
        val bingo = OneBingo(1)
        bingo.draw()
        repeat(2) { player ->
            assertTrue(bingo.tickets().isNotEmpty())
            val numbers = bingo.numbers(player = player)
            repeat(2) { numbers.forEach { bingo.mark(it, player) } }
        }
        assertTrue(bingo.ui().any { it.optString("text") == "Nadie ha cantado bingo" })
        assertEquals(listOf(90, 90), bingo.coins())
    }

    /** Un Bingo flash visto por quien está en cada sitio. */
    private class Flash(seed: Int) {
        val room = BingoFlashRoom(listOf("Ana", "Leo"), Random(seed))
        val called = mutableSetOf<Int>()
        private fun ui(player: Int) = room.view(player).getJSONArray("ui").objects()
        private fun cells(player: Int) = ui(player).first { it.getString("t") == "ticket" }.getJSONArray("cells").objects()
        fun card(player: Int) = cells(player).map { it.getString("text").toInt() }
        fun marked(player: Int, mark: Mark = Mark.RIGHT) = cells(player).filter { it.optString("mark") == mark.name }.map { it.getString("text").toInt() }.toSet()
        fun mark(player: Int, number: Int) = room.act(player, act("mark" to number, "step" to "draw"))
        fun turn(player: Int) = room.view(player).getJSONObject("turn").getString("text")

        /** Saca las dos bolas siguientes. */
        fun draw() {
            val before = called.size
            while (called.size == before) {
                room.tick()
                ui(0).firstOrNull { it.getString("t") == "balls" }?.let { called += it.getJSONArray("numbers").ints() }
            }
        }
        fun coins(): List<Int> {
            room.act(0, act("next" to true))
            return room.coins!!
        }
    }

    @Test
    fun flashPaysTheLineAndTheBingo() = repeat(30) { seed ->
        val flash = Flash(seed)
        val card = flash.card(0)
        assertEquals("Tres por decena", listOf(3, 3, 3), listOf(1..10, 11..20, 21..30).map { tens -> card.count { it in tens } })
        while (flash.room.view(0).getString("step") == "draw") {
            flash.draw()
            card.filter { it in flash.called }.forEach { flash.mark(0, it) }
        }
        assertEquals(listOf(10, 0), flash.coins())
    }

    @Test
    fun flashTakesTheLineFromWhoeverSingsItWrong() = repeat(30) { seed ->
        val flash = Flash(seed)
        val row = flash.card(0).take(3)
        flash.draw()
        if (flash.called.containsAll(row)) return@repeat
        row.forEach { flash.mark(0, it) }
        assertTrue("Línea falsa" in flash.turn(0))
        assertEquals("Se borran los que estaban mal", row.filter { it in flash.called }.toSet(), flash.marked(0))
        assertEquals(row.filter { it !in flash.called }.toSet(), flash.marked(0, Mark.WRONG))
        // Aunque después la tenga de verdad, ya no vale. El bingo, sí.
        while (flash.room.view(0).getString("step") == "draw") {
            flash.draw()
            flash.card(0).filter { it in flash.called }.forEach { flash.mark(0, it) }
        }
        assertEquals(listOf(7, 0), flash.coins())
    }

    @Test
    fun flashLeavesOutWhoeverSingsBingoWrong() {
        val flash = Flash(1)
        flash.draw()
        flash.card(0).forEach { flash.mark(0, it) }
        assertTrue("Todavía no: se han borrado los de la línea falsa", "Bingo falso" !in flash.turn(0))
        flash.card(0).forEach { flash.mark(0, it) }
        assertTrue("Bingo falso" in flash.turn(0))
        repeat(12) { flash.draw() }
        flash.card(0).forEach { flash.mark(0, it) }
        assertEquals("draw", flash.room.view(0).getString("step"))
        // Leo sigue jugando. Si también se equivoca, se acaba sin bingo.
        val card = flash.card(1)
        assertTrue(card.any { it !in flash.called })
        repeat(2) { card.forEach { flash.mark(1, it) } }
        assertEquals("result", flash.room.view(0).getString("step"))
        assertTrue(flash.coins().all { it < 7 })
    }

    @Test
    fun bingoCardsFollowTheSpanishLayout() = repeat(200) { seed ->
        val rows = bingoCard(Random(seed)).chunked(9)
        assertEquals(listOf(5, 5, 5), rows.map { row -> row.count { it > 0 } })
        for (column in 0..8) {
            val numbers = rows.map { it[column] }.filter { it > 0 }
            assertTrue(numbers.isNotEmpty() && numbers == numbers.sorted().distinct())
            assertTrue(numbers.all { minOf(it / 10, 8) == column })
        }
    }

    private fun JSONObject.texts() = getJSONArray("ui").objects().map { it.optString("text") }

    @Test
    fun liarDiceTakesADieFromWhoeverIsWrong() {
        val room = DadosRoom(listOf("Ana", "Leo"), 1, 3, wild = false, Random(5))
        val bidder = room.pending.single()
        val own = room.view(bidder).getJSONArray("ui").objects().first { it.getString("t") == "dice" }.getJSONArray("values").getInt(0)
        room.act(bidder, act("face" to own))
        room.act(bidder, act("bid" to true))
        room.act(1 - bidder, act("doubt" to true))
        val doubter = listOf("Ana", "Leo")[1 - bidder]
        assertTrue(room.view(0).texts().any { it.startsWith("¡Era verdad!") })
        assertTrue("$doubter pierde un dado." in room.view(0).texts())
    }

    @Test
    fun aMissedShotIsShownOnTheEnemySeaOnlyToTheShooter() {
        val room = TocadoRoom(listOf("Ana", "Leo"), Random(3))
        repeat(2) { room.act(it, act("ready" to true)) }
        val shooter = room.pending.single()
        // Dispara hasta fallar.
        (0 until 64).first { cell ->
            room.act(shooter, act("cell" to cell))
            room.pending.single() != shooter
        }
        fun frames(player: Int) = room.view(player).optJSONArray("frames")?.length() ?: 0
        assertEquals(1, frames(shooter))
        assertEquals(0, frames(1 - shooter))
    }

    @Test
    fun aSkullOfYourOwnCostsACard() {
        val names = listOf("Ana", "Leo", "Sol")
        val room = FloresRoom(names, Random(2))
        names.indices.forEach { room.act(it, act("skull" to true)) }
        val bidder = room.pending.single()
        room.act(bidder, act("bid" to 3))
        assertTrue("💀 ¡Calavera de ${names[bidder]}!" in room.view(0).texts())
    }

    @Test
    fun theNewDecksAreWellFormed() {
        decks.cards(R.raw.cuanto).map { it.split('|') }.forEach { assertTrue("$it", it.size == 3 && it[1].toLong() >= 0) }
        for ((theme, cards) in decks.sections(R.raw.orden)) {
            assertEquals(theme, 2, theme.count { it == '|' })
            assertTrue(theme, cards.map { it.substringAfter('|').replace(',', '.').toDouble() }.distinct().size >= 12)
        }
        // Las palabras más largas no caben en el panel.
        decks.cards(R.raw.ruleta).forEach { panel -> assertTrue(panel, panel.split(' ').all { it.length <= 12 }) }
        decks.cards(R.raw.detective).forEach { assertEquals(it, 6, it.split('|').size) }
    }

    @Test
    fun theRoscoDeckIsLargeAndWellFormed() {
        val sections = decks.sections(R.raw.rosco)
        assertEquals("ABCDEFGHIJLMNÑOPQRSTUVXYZ".map { "$it" }, sections.keys.toList())
        for ((letter, cards) in sections) {
            assertTrue("$letter: ${cards.size}", cards.size >= 60)
            for (card in cards) {
                val parts = card.split('|')
                assertTrue(card, parts.size == 2 && parts.all(String::isNotBlank) && parts[0].length <= 75)
                val answer = normalized(parts[1])
                assertTrue(card, if (letter in "ÑQXYZ") letter.lowercase() in answer else answer.startsWith(letter.lowercase()))
                assertTrue(card, " $answer " !in " ${normalized(parts[0])} ")
            }
        }
        val cards = sections.values.flatten()
        assertEquals(cards.size, cards.distinctBy { plain(it.substringBefore('|')) }.size)
        assertEquals(emptyList<String>(), cards.groupBy { plain(it.substringAfter('|')) }.values.filter { it.size > 1 }.flatten())
    }

    @Test
    fun roscosDoNotRepeatUntilEachLetterRunsOut() {
        val context: Context = RuntimeEnvironment.getApplication()
        val seen = context.getSharedPreferences("decks", Context.MODE_PRIVATE)
        val cards = decks.sections(R.raw.rosco).getValue("A")
        // Lo que ya había salido con una versión anterior, que guardaba la carta entera.
        val old = cards.take(10)
        seen.edit().putStringSet("roscoA", old.toSet()).commit()
        fun play(variant: Int) = Tables.getValue(Game.ROSCO).create(everyName.take(4), TableOptions(rounds = 1, variant = variant), Decks(context), false)
        fun used() = seen.getStringSet("roscoA", null).orEmpty().toSet()
        // En el corto no salen todas las letras, pero las que salen cuentan también para el completo.
        var expected = old.size
        while (expected + 4 <= cards.size) {
            val before = used()
            play(variant = expected / 4 % 2)
            val fresh = used() - before
            assertTrue(fresh.isEmpty() || fresh.size == 4)
            assertTrue(fresh.none { answer -> old.any { it.endsWith("|$answer") } })
            expected += fresh.size
            assertEquals(expected, used().size)
        }
        // Al agotarse se olvida todo, también lo guardado por la versión anterior.
        while (used().size > 4) play(variant = 1)
        assertTrue(used().none { '|' in it })
    }

    @Test
    fun theClosestAnswersScore() {
        val room = CuantoRoom(everyName.take(4), 1) { "¿Cuántas son?|100|" }
        listOf(100, 90, 120, 500).forEachIndexed { player, it -> room.act(player, act("answer" to "$it")) }
        room.act(0, act("next" to true))
        assertTrue(room.view(0).getJSONArray("ui").objects().last().getJSONArray("lines").objects().map { it.getString("value") }.containsAll(listOf("5 puntos", "2 puntos", "1 punto", "0 puntos")))
    }

    @Test
    fun tapsFromAnEarlierStepAreIgnored() {
        val room = CarreraRoom(listOf("Ana", "Leo"), 1, Random(1))
        val step = room.view(0).getString("step")
        val first = room.pending.single()
        repeat(2) { room.act(room.pending.single(), act("roll" to true, "step" to step)) }
        assertEquals(1 - first, room.pending.single())
    }

    @Test
    fun anyTwoLynxCardsShareOneSymbol() {
        val cards = linceDeck()
        assertEquals(57, cards.size)
        cards.forEachIndexed { index, card ->
            assertEquals(8, card.distinct().size)
            for (other in cards.drop(index + 1)) assertEquals(1, card.count(other::contains))
        }
    }

    @Test
    fun emojiRepertoiresAreVariedAndUnique() {
        assertTrue(LinceSymbols.size >= 100)
        assertEquals(LinceSymbols.size, LinceSymbols.distinct().size)
        assertTrue(SoloTwins.size >= 24)
        assertEquals(SoloTwins.size, SoloTwins.distinct().size)
        assertTrue(SoloTwins.all { (a, b) -> a != b && a !in PixelIcons && b !in PixelIcons })
        assertTrue(SoloThings.size >= 22)
        assertEquals(SoloThings.size, SoloThings.distinct().size)
        assertTrue(SoloThings.all { it !in PixelIcons })

        fun shown(seed: Int) = LinceRoom(listOf("Ana", "Leo"), 1, Random(seed)).view(0)
            .getJSONArray("ui").objects().filter { it.getString("t") == "spots" }
            .flatMap { it.getJSONArray("cells").objects().map { cell -> cell.getString("text") } }.toSet()
        assertTrue(shown(1) != shown(2))
    }

    @Test
    fun shipsNeverTouch() = repeat(200) { seed ->
        val fleet = randomFleet(Random(seed))
        assertEquals(listOf(4, 3, 3, 2), fleet.map { it.size })
        for (ship in fleet) for (other in fleet) if (ship != other) {
            assertTrue(ship.none { a -> other.any { b -> kotlin.math.abs(a / 8 - b / 8) <= 1 && kotlin.math.abs(a % 8 - b % 8) <= 1 } })
        }
    }

    /** Haciendo lo que dice el manual, cada avería se arregla sin un solo fallo y tocando solo lo que hay en la pantalla. */
    @Test
    fun everyBreakdownCanBeFixed() = repeat(300) { seed ->
        val random = Random(seed)
        for (module in houstonModules(random, Ship(random))) {
            fun offered() = with(module) { ScreenBuilder().apply { panel() }.build() }.let { screen ->
                (screen.getJSONArray("ui").objects().flatMap { (it.optJSONArray("cells") ?: it.optJSONArray("wires"))?.objects() ?: listOf(it) } + screen.getJSONArray("actions").objects()).mapNotNull { it.optJSONObject("act")?.toString() }
            }
            var touches = 0
            do {
                val answer = module.answer()
                if (!answer.has("code")) assertTrue(module.name, answer.toString() in offered())
                val result = module.touch(answer)
                assertTrue(module.name, result != false && ++touches < 60)
            } while (result != true)
            assertTrue(module.name, module.pages.size > 1)
        }
    }

    /** Cada chivatazo es cierto, y ninguno deja solo una carta posible. */
    @Test
    fun maletaTipsAreTrueAndNeverGiveTheAlarmAway() = repeat(500) { seed ->
        val alarm = 2 + seed % 9
        val tips = maletaTips(alarm, Random(seed))
        assertTrue(tips.distinct().size >= 8)
        for (tip in tips) {
            val numbers = Regex("\\d+").findAll(tip).map { it.value.toInt() }.toList()
            val possible = (2..10).filter {
                when {
                    "antes" in tip -> it >= numbers.single()
                    "después" in tip -> it <= numbers.single()
                    "impar" in tip -> it % 2 == 1
                    "par" in tip -> it % 2 == 0
                    else -> it !in numbers
                }
            }
            assertTrue(tip, alarm in possible && possible.size > 1)
        }
    }

    @Test
    fun onlyWhoLeavesAloneTakesTheCase() = repeat(60) { seed ->
        fun leave(vararg leaving: Int): String? {
            val room = MaletaRoom(listOf("Ana", "Leo", "Sol"), 1, Random(seed))
            repeat(8) {
                val screen = room.view(0).toString()
                if ("pillado" in screen) return null
                val here = "¡La maleta!" in screen
                (0..2).forEach { room.act(it, act("stay" to !(here && it in leaving))) }
                if (here) return room.view(0).toString()
            }
            return null
        }
        leave(1)?.let { assertTrue("Leo sale solo y se lleva la maleta" in it) }
        leave(1, 2)?.let { assertTrue("la maleta sigue ahí" in it) }
    }

    @Test
    fun nobodyHasTheWholeManual() = (1..7).forEach { people ->
        val random = Random(people)
        val chapters = houstonModules(random, Ship(random)).map { it.pages }
        val hands = dealPages(chapters, people, random)
        assertEquals(chapters.flatten().toSet(), hands.flatten().toSet())
        for (hand in hands) for (chapter in chapters) {
            assertTrue(chapter.any(hand::contains))
            assertEquals(people == 1, hand.containsAll(chapter))
        }
        // Solo se repiten páginas cuando hay más personas que páginas.
        for (chapter in chapters) assertEquals(maxOf(people, chapter.size), hands.sumOf { hand -> hand.count(chapter::contains) })
    }

    @Test
    fun theManualTurnsPages() {
        val room = HoustonRoom(listOf("Ana", "Leo", "Sol"), calm = false, random = Random(3))
        val astronaut = (0..2).first { "Eres el astronauta" in room.view(it).toString() }
        val reader = (0..2).first { it != astronaut }
        repeat(3) { room.act(it, act("ready" to true)) }
        val index = room.view(reader).toString()
        room.act(reader, act("page" to 0))
        assertTrue("Índice" in room.view(reader).toString())
        room.act(reader, act("page" to 99))
        assertTrue("Índice" in room.view(reader).toString())
        room.act(reader, act("page" to -1))
        assertEquals(index, room.view(reader).toString())
    }

    @Test
    fun theHostCanAlwaysSkipInATournament() {
        val names = listOf("Ana", "Leo", "Sol")
        val room = SeriesRoom(names, 1, { listOf(SeriesGame(Game.CUANTO, "", "", emptyList())) }) { CuantoRoom(names, 1) { "¿Cuántas son?|100|" } }
        // Las instrucciones, no: hasta que no están todos, no empieza.
        room.act(0, act("force" to true))
        room.act(0, act("next" to true))
        assertFalse("¿Cuántas son?" in room.view(1).toString())
        repeat(3) { room.act(it, act("ready" to true)) }
        assertTrue("¿Cuántas son?" in room.view(1).toString())
        assertTrue(room.pending.isNotEmpty())
        room.act(0, act("force" to true))
        assertTrue(room.pending.isEmpty())
    }

    @Test
    fun thePanelWantsEveryLetter() {
        assertEquals(plain("El señor de los anillos"), plain(" el SEÑOR de los ANILLOS!"))
        assertTrue(plain("El señor de los anillos") != plain("Señor de los anillo"))
    }

    @Test
    fun ecoSoundsDoNotMixWithPreviousRoundFeedback() {
        val room = SoloRoom(listOf("Ana", "Leo"), Game.ECO, Random(3))
        room.act(0, org.json.JSONObject().put("picks", org.json.JSONArray(listOf(0, 0, 0))).put("ms", 1200))
        val view = room.view(0)
        // El sonido de acierto/fallo va solo en el fotograma de resultado, no en la vista raíz (o se repetiría en las pausas entre colores).
        assertFalse(view.has("sound"))
        val frames = view.getJSONArray("frames").objects()
        assertTrue(frames.first().getString("sound").startsWith("hit:") || frames.first().getString("sound").startsWith("foul:"))
        val melodyFrames = frames.drop(1)
        melodyFrames.forEachIndexed { i, frame ->
            if (i % 2 == 0) assertFalse(frame.has("sound"))
            else assertTrue(frame.getString("sound").startsWith("echo"))
        }
    }

    @Test
    fun theRowIsTakenWithTheSixthCard() {
        assertEquals(listOf(1, 2, 3, 5, 7), listOf(1, 5, 10, 11, 55).map(::stickiness))
        assertEquals(171, (1..104).sumOf(::stickiness))
    }
}
