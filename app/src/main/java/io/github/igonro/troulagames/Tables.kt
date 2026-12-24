package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource

/** Cómo se prepara y se crea un juego de los que describen su pantalla con [ScreenBuilder]. */
class TableSpec(
    val defaults: TableOptions = TableOptions(rounds = 1),
    /** Rondas que se pueden elegir en una competición. Sin ellas, es una sola partida. */
    val rounds: IntRange? = null,
    @param:StringRes val roundsLabel: Int = R.string.rounds,
    val variants: List<String> = emptyList(),
    /** Opción que se puede activar. */
    val extra: String? = null,
    val help: String = "",
    /** Cómo se juega cuando es una prueba del torneo, o nada si no puede entrar. */
    val short: TableOptions? = TableOptions(rounds = 1),
    /** Juegos entre los que se elige, si es una serie. */
    val games: ((players: Int, onePhone: Boolean) -> List<Game>)? = null,
    val create: (names: List<String>, options: TableOptions, decks: Decks, onePhone: Boolean) -> TableGame,
) {
    fun canStart(options: TableOptions, players: Int, onePhone: Boolean) = games == null || !options.excluded.containsAll(games(players, onePhone))
}

/** Minijuegos sueltos, que también salen en el tablero. */
val SoloGames = Game.entries.filter { it.style == Style.MINI }

fun createSolo(game: Game, names: List<String>): TableGame = if (game == Game.PATATA) PatataRoom(names) else SoloRoom(names, game)

/** Juegos con ganador que ya existían antes que [Tables] y caben en un torneo con un móvil por persona. */
private val RoomSeries = listOf(Game.PREGUNTAS, Game.GATILLO, Game.RESPUESTAS, Game.REBANO, Game.DIBUJA, Game.CATEGORIAS, Game.IMPOSTOR, Game.ARTISTA)

private fun tournamentGames(players: Int, onePhone: Boolean): List<Game> {
    val tables = Tables.filter { (game, spec) -> spec.short != null && (if (onePhone) game.playsOnOnePhone else game.playsInRoom) }.keys
    return Game.entries.filter { (it == Game.MINIS || it in tables || !onePhone && it in RoomSeries) && players in it.minPlayers..it.maxPlayers }
}

private fun seriesGame(game: Game, decks: Decks) = SeriesGame(game, decks.text(game.title), decks.text(game.tagline), decks.steps(game))

private fun series(names: List<String>, options: TableOptions, games: List<Game>, decks: Decks, onePhone: Boolean) =
    SeriesRoom(names, options.rounds, {
        // En el torneo, los minijuegos cuentan como un solo juego y cada vez sale uno distinto.
        (games - options.excluded).shuffled().map { if (it == Game.MINIS) SoloGames.random() else it }.map { seriesGame(it, decks) }
    }) { game ->
        val spec = Tables[game]
        when {
            game in SoloGames -> createSolo(game, names)
            spec != null -> spec.create(names, spec.short!!, decks, onePhone)
            else -> createRoomGame(game, names, RoomOptions(game, TableOptions(rounds = if (game == Game.CATEGORIAS) 2 else if (game == Game.DIBUJA) 1 else 3), quiz = QuizOptions(count = 5)), decks, short = true)
        }
    }

/** Competición de un juego que se resuelve en una sola partida: varias seguidas y una clasificación. */
fun matches(game: Game, names: List<String>, rounds: Int, decks: Decks, create: () -> RoomGame) =
    SeriesRoom(names, rounds, { listOf(seriesGame(game, decks)) }) { create() }

val Tables: Map<Game, TableSpec> = mapOf(
    Game.TORNEO to TableSpec(TableOptions(rounds = 5), 2..15, R.string.series_rounds, short = null, games = ::tournamentGames) { names, options, decks, onePhone ->
        series(names, options, tournamentGames(names.size, onePhone), decks, onePhone)
    },
    Game.MINIS to TableSpec(TableOptions(rounds = 5), 1..15, R.string.series_rounds, short = null, games = { _, _ -> SoloGames }) { names, options, decks, onePhone ->
        series(names, options, SoloGames, decks, onePhone)
    },
    Game.DIEZ to TableSpec(TableOptions(rounds = 5), 1..15, short = TableOptions(rounds = 2)) { names, options, decks, _ ->
        DiezRoom(names, options.rounds) { decks.draw("diez", decks.cards(R.raw.diez)) }
    },
    Game.BINGO to TableSpec(
        TableOptions(rounds = 3),
        1..15,
        variants = listOf("Normal", "Tranquilo", "Loco"),
        extra = "Última ronda doble",
        help = "En Tranquilo pasan más segundos entre bolas. En Loco salen de dos en dos, no se ven las anteriores y también se cantan dos líneas.",
    ) { names, options, _, _ ->
        BingoRoom(names, options.rounds, seconds = listOf(3, 5, 4)[options.variant], crazy = options.variant == 2, doubleLast = options.extra)
    },
    Game.DADOS to TableSpec(
        TableOptions(rounds = 1),
        1..10,
        R.string.matches,
        variants = listOf("Rápida", "Clásica"),
        extra = "Los unos valen por cualquier número",
        help = "En la rápida empezáis con 3 dados y en la clásica, con 5.",
    ) { names, options, _, _ -> DadosRoom(names, options.rounds, dice = if (options.variant == 0) 3 else 5, wild = options.extra) },
    Game.MALETA to TableSpec(TableOptions(rounds = 5), 1..15, short = TableOptions(rounds = 3)) { names, options, _, _ -> MaletaRoom(names, options.rounds) },
    Game.CARRERA to TableSpec(TableOptions(rounds = 1), 1..10, R.string.races) { names, options, _, _ -> CarreraRoom(names, options.rounds) },
    Game.FLORES to TableSpec { names, _, _, _ -> FloresRoom(names) },
)

/** Jugar sin límite o hasta un final. */
@Composable
fun RoundsChoice(rounds: Int, range: IntRange, default: Int, @StringRes label: Int = R.string.rounds, onChange: (Int) -> Unit) {
    val free = rounds == FREE_ROUNDS
    Choice(stringResource(R.string.play_mode), listOf(true, false), free, { onChange(if (it) FREE_ROUNDS else default.takeIf { it in range } ?: 3.coerceIn(range)) }) {
        stringResource(if (it) R.string.mode_free else R.string.mode_competition)
    }
    if (free) {
        Text(stringResource(R.string.mode_free_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        Stepper(stringResource(label), rounds, range, onChange)
    }
}
