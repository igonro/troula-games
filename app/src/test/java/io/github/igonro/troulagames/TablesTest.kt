package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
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
            val cells = block.optJSONArray("cells")?.objects() ?: continue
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
            if (action.has("finish") && random.nextInt(6) > 0) continue
            found += action
        }
        return found.map { choice -> JSONObject(choice.toString()).put("ms", random.nextInt(9000)).apply { if (view.has("item")) put("item", view.getInt("item")) } }
    }

    private fun playToTheEnd(label: String, names: List<String>, game: TableGame, random: Random) {
        val table = if (game.onePhone) OnePhoneTable(names, game) else null
        repeat(40_000) {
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
                val options = spec.defaults.copy(rounds = if (spec.rounds == null) spec.defaults.rounds else rounds, variant = variant, extra = rounds == 2, excluded = excluded)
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
        val numbers = speakers.map { player -> room.view(player).getJSONArray("ui").objects().first { it.optString("sub").startsWith("Tu número") }.getString("text").toInt() }
        room.act(captain, JSONObject().put("picks", JSONArray(speakers.indices.sortedBy { numbers[it] })))
        room.act(0, act("next" to true))
        val coins = room.coins!!
        assertEquals(5, coins[captain])
        assertEquals(listOf(0, 0, 0), coins.filterIndexed { player, _ -> player != captain })
    }
}
