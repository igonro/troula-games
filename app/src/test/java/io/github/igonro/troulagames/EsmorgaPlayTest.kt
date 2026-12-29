package io.github.igonro.troulagames

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.github.igonro.troulagames.Esmorga.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EsmorgaPlayTest : PlayTest() {
    private fun has(text: String, part: Boolean = false) = rule.onAllNodesWithText(text, substring = part).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun soundAndMusicAreIndependentDuringPlay() {
        open("Modo Esmorga")
        tap("Empezar partida")
        tapIcon("Más opciones")
        fun settings() = Settings(rule.activity)
        tap("Música")
        assertTrue(!settings().music && settings().sound)
        tap("Efectos")
        assertTrue(!settings().music && !settings().sound)
        tap("Música")
        assertTrue(settings().music && !settings().sound)
        tap("Efectos")
        assertTrue(settings().music && settings().sound)
    }

    @Test
    fun choosesTeamsAndGames() {
        open("Modo Esmorga")
        shows("Todos contra todos")
        tap("Por equipos")
        shows("Jugador 1 + Jugador 3")
        repeat(2) { tapIcon("Reducir: Jugadores") }
        shows("Para jugar por equipos hacen falta al menos 4 personas.")
        // Con dos personas solo quedan los juegos en los que compiten.
        assertTrue(!has("Censurados") && !has("El impostor"))
        scrollTo("Ninguno").performClick()
        rule.onNodeWithText("Empezar partida").assertIsNotEnabled()
    }

    /** Todo lo que puede salir en el mapa, con lo que se explica en cada caso. */
    @Test
    fun explainsEverythingThatCanHappen() {
        fun start(land: Land = Land.ISLA) = startEsmorga(listOf("Ana", "Leo", "Sol"), EsmorgaOptions(land)).let { game -> game.copy(sides = game.sides.map { it.copy(coins = 25, stars = 1, items = listOf(Item.STAFF)) }, level = 2) }
        val start = start()
        val text = { id: Int -> rule.activity.getString(id) }
        val landed = start.copy(phase = Phase.LAND, dice = listOf(3))
        // Todo lo que se puede preguntar en cada mapa: al personaje, en las casillas propias, en el arca y en el furancho.
        val asked = Land.entries.flatMap { land ->
            val game = start(land).let { it.copy(stars = emptyList(), left = 2, sides = it.sides.mapIndexed { i, side -> if (i == 0) side else side.copy(square = 3) }) }
            game.board.indices.distinctBy { game.board[it] }.mapNotNull { spot ->
                val here = game.change(0) { copy(square = spot) }
                here.question()?.let { asking -> here.copy(phase = Phase.ASK, asking = asking, shop = Item.entries.take(3)) }
            }.map { it to EsmorgaTexts(it, rule.activity.resources).offers.last().name }
        }
        assertEquals(Asking.entries.toSet() - Asking.STAR - Asking.CROSS - Asking.CATCH, asked.map { it.first.asking }.toSet() - Asking.CROSS - Asking.CATCH)
        val shown = Tile.entries.filter { it != Tile.SURPRISE && it != Tile.PLACE }.map { landed.copy(tile = it) to EsmorgaTexts(landed.copy(tile = it), rule.activity.resources).title } +
            Surprise.entries.map { landed.copy(tile = Tile.SURPRISE).surprised(it) to text(R.string.esmorga_surprise) } +
            listOf(
                start.copy(phase = Phase.FORK, left = 2).change(0) { copy(square = start.map.places.single()) } to "Te quedan 2 pasos. ¿Por dónde vas?",
                start.copy(phase = Phase.ASK, asking = Asking.STAR).change(0) { copy(square = start.stars.first()) } to "Seguir mi camino",
                start.copy(phase = Phase.GAME, choices = listOf(Game.BOMBA, Game.PALABRAS)) to text(Game.PALABRAS.title),
            ) + asked + Phrase.entries.take(Phrase.BUY_STAR.ordinal).map { start.copy(notes = listOf(Note(it, listOf(1), 3))) }.map { it to "• " + EsmorgaTexts(it, rule.activity.resources).notes.single() }
        var game by mutableStateOf(start)
        rule.runOnUiThread {
            val party = Party(rule.activity.application)
            rule.activity.setContent { TroulaTheme(dark = false) { EsmorgaScreen(party, game, OnePhoneMinis, onAction = {}, onExit = {}) {} } }
        }
        shown.forEach { (state, says) ->
            game = state
            if (state.phase == Phase.GAME) wait(3)
            shows(says)
        }
    }

    @Test
    fun theLighthouseKeeperWarnsOnce() {
        val start = startEsmorga(listOf("Ana", "Leo"), EsmorgaOptions(Land.CATEDRAIS, rounds = 6))
        var game by mutableStateOf(start)
        rule.runOnUiThread {
            val party = Party(rule.activity.application)
            rule.activity.setContent { TroulaTheme(dark = true) { EsmorgaScreen(party, game, OnePhoneMinis, onAction = {}, onExit = {}) {} } }
        }
        shows(rule.activity.getString(R.string.deal_farero))
        // No se va porque empiece otro, y al cerrarlo no vuelve.
        game = start.copy(turn = 1, current = 1)
        rule.onNodeWithText("ronda 3", substring = true).assertExists()
        tap("Cerrar")
        rule.onNodeWithText("ronda 3", substring = true).assertDoesNotExist()
        game = start
        rule.onNodeWithText("ronda 3", substring = true).assertDoesNotExist()
    }

    /** Partida entera con un solo juego. Los dados son al azar, así que en cada paso se hace lo que pida la pantalla. */
    @Test
    fun playsAWholeGame() {
        open("Modo Esmorga")
        repeat(2) { tapIcon("Reducir: Jugadores") }
        repeat(4) { tapIcon("Reducir: Rondas") }
        scrollTo("Ninguno").performClick()
        scrollTo("La bomba").performClick()
        tap("Empezar partida")
        shows("Ronda 1 de 3")
        rule.activityRule.scenario.recreate()
        shows("Ronda 1 de 3")
        var steps = 0
        while (!has("Otra partida")) {
            check(steps++ < 200) { "No termina" }
            when {
                has("Tirar el dado") -> {
                    tap("Tirar el dado")
                    wait(8)
                }
                // En las preguntas, la última opción es la de seguir o la más prudente.
                listOf("Seguir mi camino", "Calentarme").any { has(it, part = true) } -> {
                    rule.onAllNodes(hasText("Seguir mi camino", substring = true) or hasText("Calentarme", substring = true)).onFirst().performClick()
                    wait(8)
                }
                has("🐚 a ", part = true) -> {
                    rule.onAllNodes(hasText("🐚 a ", substring = true)).onFirst().performClick()
                    wait(8)
                }
                has("Minijuego de final de ronda") || has("Se acaba la ronda") || has("Fin de la partida") -> wait(3)
                has("¿A qué jugáis?") -> {
                    tap("La bomba")
                    repeat(2) {
                        wait(46)
                        shows("¡BUM!")
                        tap("Jugador 1")
                    }
                }
                has("Ver la pregunta") -> {
                    tap("Ver la pregunta")
                    tap("Ver la solución")
                    tap("Ha acertado")
                }
                has("Quien gane se queda hasta 5 castañas del otro, y siempre se lleva al menos 3.") -> {
                    rule.onNode(hasText("Retar a", substring = true)).performClick()
                    tap("Empezar")
                    wait(7)
                    rule.onAllNodesWithText("¡Ya!").onFirst().performClick()
                }
                else -> tap("Continuar")
            }
        }
        tap("Otra partida")
        shows("Jugadores")
    }
}
