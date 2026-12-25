package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.json.JSONObject

/** Lo que cuenta una serie de cada juego. */
class SeriesGame(val game: Game, val title: String, val tagline: String, val steps: List<String>)

/**
 * Varias partidas seguidas con una clasificación común: el Torneo Troula, los minijuegos y la competición de los juegos que se
 * resuelven en una sola partida. En cada una cuenta el puesto, para poder mezclar segundos, monedas y aciertos.
 */
class SeriesRoom(
    names: List<String>,
    rounds: Int,
    /** Los juegos de una vuelta, en orden. No se repite ninguno hasta que han salido todos. */
    private val drawBag: () -> List<SeriesGame>,
    private val create: (Game) -> RoomGame,
) : TableGame(names, rounds) {
    private enum class Phase { INTRO, PLAY, TABLE }

    private var phase = Phase.INTRO
    private var bag = drawBag()
    private var gains = emptyList<Int>()
    private var match: RoomGame? = null
    private val current get() = bag[(round - 1) % bag.size]

    override var onePhone = false
    private val table get() = match as? TableGame
    override val pending get() = if (phase == Phase.PLAY) table?.pending.orEmpty() else emptyList()
    override val secret get() = table?.secret ?: false
    override val step get() = "$phase$round"
    override val unit get() = " puntos"

    /** El de la partida, porque hay juegos que cuentan segundos enteros. */
    override val tickMs get() = match?.tickMs?.takeIf { it > 0 } ?: MINI_TICK_MS
    override fun stepFor(player: Int) = table?.stepFor(player) ?: step

    override fun tick() {
        match?.tick()
        settle()
    }

    override fun play(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.INTRO -> if (isHost && action.has("next")) {
                match = create(current.game).also { (it as? TableGame)?.onePhone = onePhone }
                phase = Phase.PLAY
            }
            Phase.PLAY -> {
                match?.act(player, action)
                settle()
            }
            Phase.TABLE -> if (isHost && action.has("next") && nextRound()) {
                if ((round - 1) % bag.size == 0) bag = drawBag()
                phase = Phase.INTRO
            }
        }
    }

    override fun force() {
        match?.act(0, act("force" to true))
        settle()
    }

    private fun settle() {
        gains = prizes(match?.places ?: return)
        gains.forEachIndexed { player, it -> scores[player] += it }
        match = null
        phase = Phase.TABLE
    }

    override fun view(player: Int): JSONObject {
        val playing = match ?: return super.view(player)
        return act("phase" to "SERIES", "step" to step, "game" to current.game.name, "mini" to playing.view(player))
    }

    override fun ScreenBuilder.show(player: Int) {
        val kind = if (bag.size == 1) "partida" else "prueba"
        look("show")
        if (phase == Phase.INTRO) {
            hint(if (isLastRound) "¡Última $kind!" else kind.replaceFirstChar(Char::uppercase) + if (rounds == FREE_ROUNDS) " $round" else " $round de $rounds")
            big(current.title)
            hint(current.tagline)
            panel("Cómo se juega", current.steps.map { Line(it) })
            if (player == 0) main("Jugar", act("next" to true)) else note("Empezará cuando lo diga ${names[0]}.")
        } else {
            val winners = names.indices.filter { gains[it] == gains.max() }
            hint(current.title)
            big(if (winners.size == names.size) "Empate" else "${if (winners.size == 1) "Gana" else "Ganan"} ${winners.names()}")
            // El podio de la prueba con lo que se lleva cada uno y, debajo, cómo va la clasificación.
            scores(
                current.title,
                names.indices.sortedByDescending { gains[it] }.map { Standing(names[it], "+${gains[it]}", gains.count { other -> other > gains[it] } + 1, it, !onePhone && it == player) },
                podium = true,
            )
            ranking(player, "Clasificación general", limit = 3)
            between(player, "Siguiente $kind")
        }
    }
}

/** Cada partida de la serie empieza de cero aunque sea del mismo juego que la anterior. */
@Composable
fun SeriesScreen(play: RoomPlay) {
    key(play.view.getString("step")) {
        RoomGameScreen(
            Game.valueOf(play.view.getString("game")),
            play.copy(
                view = play.view.getJSONObject("mini"),
                // Un toque de más al terminar una prueba no puede saltarse la clasificación. Continuar sin los que faltan vale siempre.
                send = { play.send(if (it.has("step") || it.has("force")) it else it.put("step", play.view.getString("step"))) },
                onBoard = true,
            ),
        )
    }
}

/** Los juegos que entran en una serie. */
@Composable
fun GamesChoice(games: List<Game>, excluded: Set<Game>, onChange: (Set<Game>) -> Unit) = Panel {
    Text(stringResource(R.string.series_games), style = MaterialTheme.typography.titleMedium)
    Text(stringResource(R.string.series_games_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton({ onChange(excluded - games.toSet()) }) { Text(stringResource(R.string.filter_all)) }
        TextButton({ onChange(excluded + games) }) { Text(stringResource(R.string.series_none)) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        games.forEach { game ->
            val included = game !in excluded
            FilterChip(included, { onChange(if (included) excluded + game else excluded - game) }, { Text(stringResource(game.title)) })
        }
    }
    if (games.all { it in excluded }) Text(stringResource(R.string.series_empty), color = MaterialTheme.colorScheme.error)
}
