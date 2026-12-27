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
    /** Si hay algo que elegir antes de empezar. */
    val hasSetup get() = rounds != null || variants.isNotEmpty() || extra != null || games != null

    fun canStart(options: TableOptions, players: Int, onePhone: Boolean) = games == null || !options.excluded.containsAll(games(players, onePhone))
}

/** Minijuegos sueltos, que también salen en el tablero. */
val SoloGames = Game.entries.filter { it.style == Style.MINI }

fun createSolo(game: Game, names: List<String>): TableGame = if (game == Game.PATATA) PatataRoom(names) else SoloRoom(names, game)

/** Como dibujan todos, siendo más se haría eterno para una prueba del torneo. */
private const val MAX_DRAWERS = 6

/** Juegos con ganador que ya existían antes que [Tables] y caben en un torneo con un móvil por persona. */
private val RoomSeries = listOf(Game.PREGUNTAS, Game.GATILLO, Game.RESPUESTAS, Game.REBANO, Game.DIBUJA, Game.CATEGORIAS, Game.IMPOSTOR, Game.ARTISTA)

private fun tournamentGames(players: Int, onePhone: Boolean): List<Game> {
    val tables = Tables.filter { (game, spec) -> spec.short != null && (if (onePhone) game.playsOnOnePhone else game.playsInRoom) }.keys
    return Game.entries.filter { (it == Game.MINIS || it in tables || !onePhone && it in RoomSeries) && players in it.minPlayers..minOf(it.maxPlayers, if (it == Game.DIBUJA) MAX_DRAWERS else it.maxPlayers) }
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
        variants = listOf("Normal", "Loco"),
        extra = "Última ronda doble",
        help = "En Loco salen las bolas de dos en dos y también se cantan dos líneas.",
    ) { names, options, _, _ ->
        BingoRoom(names, options.rounds, options.seconds, crazy = options.variant == 1, options.history, doubleLast = options.extra)
    },
    Game.DADOS to TableSpec(
        TableOptions(rounds = 1),
        1..10,
        R.string.matches,
        variants = listOf("Rápida", "Clásica"),
        extra = "Los unos valen por cualquier número",
        help = "En la rápida empezáis con 3 dados y en la clásica, con 5.",
        short = null,
    ) { names, options, _, _ -> DadosRoom(names, options.rounds, dice = if (options.variant == 0) 3 else 5, wild = options.extra) },
    Game.MALETA to TableSpec(TableOptions(rounds = 5), 1..15, short = TableOptions(rounds = 3)) { names, options, _, _ -> MaletaRoom(names, options.rounds) },
    Game.CARRERA to TableSpec(TableOptions(rounds = 1), 1..10, R.string.races) { names, options, _, _ -> CarreraRoom(names, options.rounds) },
    Game.FLORES to TableSpec(short = null) { names, _, _, _ -> FloresRoom(names) },
    Game.SUELTALA to TableSpec(TableOptions(rounds = 5), 1..15, short = TableOptions(rounds = 2)) { names, options, decks, _ ->
        SueltalaRoom(names, options.rounds) { decks.draw("categorias", decks.cards(R.raw.categorias)) }
    },
    Game.CUANTO to TableSpec(TableOptions(rounds = 8), 1..30, variants = listOf("De todo", "Precios"), short = TableOptions(rounds = 3)) { names, options, decks, _ ->
        val cards = if (options.variant == 1) decks.sections(R.raw.cuanto).getValue("Precios") else decks.cards(R.raw.cuanto)
        CuantoRoom(names, options.rounds) { decks.draw("cuanto", cards) }
    },
    Game.ORDEN to TableSpec(TableOptions(rounds = 3), 1..15, R.string.themes, short = TableOptions(rounds = 1)) { names, options, decks, _ ->
        val themes = decks.sections(R.raw.orden)
        OrdenRoom(names, options.rounds) { decks.draw("orden", themes.keys.toList()).let { it to themes.getValue(it) } }
    },
    Game.ROSCO to TableSpec(
        variants = listOf("Corto", "Completo"),
        help = "En el corto son 12 letras y un minuto por persona. En el completo, 25 letras y algo más de dos minutos.",
    ) { names, options, decks, _ ->
        val cards = decks.sections(R.raw.rosco)
        // Basta con recordar las respuestas. Guardar también las definiciones ocuparía mucho.
        RoscoRoom(names, short = options.variant == 0) { letter, count -> decks.draw("rosco$letter", cards.getValue(letter), count) { it.substringAfter('|') } }
    },
    Game.RULETA to TableSpec(TableOptions(rounds = 3), 1..10, R.string.panels) { names, options, decks, _ ->
        val cards = decks.sections(R.raw.ruleta).flatMap { (clue, panels) -> panels.map { clue to it } }.associateBy { it.second }
        RuletaRoom(names, options.rounds) { cards.getValue(decks.draw("ruleta", cards.keys.toList())) }
    },
    Game.DETECTIVE to TableSpec(TableOptions(rounds = 3), 1..15, R.string.cases, short = null) { names, options, decks, _ ->
        DetectiveRoom(names, options.rounds) { decks.draw("detective", decks.cards(R.raw.detective), 1) { it.substringBefore('|') }.first() }
    },
    Game.HOUSTON to TableSpec(variants = listOf("Normal", "Con calma"), help = "Con calma tenéis un 50 % más de tiempo.", short = null) { names, options, _, _ -> HoustonRoom(names, calm = options.variant == 1) },
    Game.PRINGA to TableSpec(TableOptions(rounds = 3), 1..10) { names, options, _, _ -> PringaRoom(names, options.rounds) },
    Game.LINCE to TableSpec(TableOptions(rounds = 15), 5..30, R.string.cards, short = TableOptions(rounds = 10)) { names, options, _, _ -> LinceRoom(names, options.rounds) },
    Game.ABORDAJE to TableSpec(short = null) { names, _, _, _ -> AbordajeRoom(names) },
    Game.TOCADO to TableSpec(short = null) { names, _, _, _ -> TocadoRoom(names) },
)

/** Jugar sin límite o hasta un final. */
@Composable
fun RoundsChoice(rounds: Int, range: IntRange, default: Int, @StringRes label: Int = R.string.rounds, onChange: (Int) -> Unit) {
    val free = rounds == FREE_ROUNDS
    Choice(stringResource(R.string.play_mode), listOf(true, false), free, { if (it != free) onChange(if (it) FREE_ROUNDS else default.takeIf { it in range } ?: 3.coerceIn(range)) }) {
        stringResource(if (it) R.string.mode_free else R.string.mode_competition)
    }
    Text(stringResource(if (free) R.string.mode_free_help else R.string.mode_competition_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (!free) Stepper(stringResource(label), rounds, range, onChange = onChange)
}
