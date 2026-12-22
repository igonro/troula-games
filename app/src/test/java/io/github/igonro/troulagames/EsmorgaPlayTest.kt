package io.github.igonro.troulagames

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Test

class EsmorgaPlayTest : PlayTest() {
    private fun has(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun choosesTeamsAndGames() {
        open("Modo Esmorga")
        shows("Todos contra todos")
        tap("Por equipos")
        shows("Jugador 1 + Jugador 3")
        repeat(2) { tapIcon("Reducir: Jugadores") }
        shows("Para jugar por equipos hacen falta al menos 4 personas.")
        // Con dos personas no hay ni impostor ni falso artista ni pista única.
        assertTrue(!has("El impostor"))
        listOf("Palabras prohibidas", "Tres rondas", "En la frente", "Sintonía", "La bomba", "Dibuja y adivina", "¿Qué prefieres?").forEach {
            scrollTo(it).performClick()
        }
        rule.onNodeWithText("Jugar").assertIsNotEnabled()
    }

    /** Todas las casillas y sorpresas, también las que mueven la ficha a otra casilla. */
    @Test
    fun explainsEverythingThatCanHappen() {
        val games = OnePhoneMinis.keys.toList()
        val start = startEsmorga(listOf("Ana", "Leo", "Sol"), EsmorgaOptions(), games)
        val landed = Tile.entries.filter { it != Tile.SURPRISE }.map { tile ->
            val game = if (tile == Tile.GAME) Game.BOMBA else null
            start.copy(phase = Esmorga.Phase.LAND, dice = listOf(3), tile = tile, game = game, sides = start.sides.map { it.copy(item = Item.ROB) })
        } + start.copy(phase = Esmorga.Phase.LAND, dice = listOf(3), tile = Tile.SURPRISE).let { game ->
            Surprise.entries.flatMap { surprise -> (0 until BOARD_SIZE / 4).map { step -> game.copy(sides = game.sides.map { it.copy(square = step) }).surprised(surprise) } }
        }
        var shown by mutableStateOf(landed.first())
        rule.runOnUiThread {
            val party = Party(rule.activity.application)
            rule.activity.setContent { TroulaTheme(dark = false) { EsmorgaScreen(party, shown, OnePhoneMinis, onAction = {}, onExit = {}) {} } }
        }
        landed.forEach {
            shown = it
            shows(rule.activity.getString(it.game?.title ?: it.tile!!.title))
        }
    }

    /** Partida entera con un solo juego. Los dados son al azar, así que en cada paso se hace lo que pida la pantalla. */
    @Test
    fun playsAWholeGame() {
        open("Modo Esmorga")
        repeat(2) { tapIcon("Reducir: Jugadores") }
        repeat(3) { tapIcon("Reducir: Rondas") }
        listOf("Palabras prohibidas", "Tres rondas", "En la frente", "Sintonía", "Dibuja y adivina", "¿Qué prefieres?").forEach {
            scrollTo(it).performClick()
        }
        tap("Jugar")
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
                has("Jugar") -> {
                    tap("Jugar")
                    wait(46)
                    shows("¡BUM!")
                    tap("Jugador 1")
                }
                has("Ver la pregunta") -> {
                    tap("Ver la pregunta")
                    tap("Ver la solución")
                    tap("Ha acertado")
                }
                has("Elige a quién retas. Quien gane se queda hasta 5 monedas del otro.") -> {
                    rule.onAllNodes(hasText("Jugador", substring = true) and hasClickAction()).onFirst().performClick()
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
