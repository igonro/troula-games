package io.github.igonro.troulagames

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.io.Serializable
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

const val BOARD_SIZE = 24
const val STAR_PRICE = 10
val DieFaces = 1..10
const val TILE_COINS = 3
const val ROB_COINS = 5
const val DUEL_COINS = 5

/** Máximo que se puede ganar en un minijuego, antes de doblarlo en la última ronda. */
private const val MAX_PRIZE = 10
private const val START_COINS = 5

/** Con dos a la vez, casi todo el mundo consigue alguna aunque la partida sea corta. */
private const val STARS = 2

enum class Tile(@param:StringRes val title: Int, @param:StringRes val help: Int) {
    GAME(R.string.esmorga_game, R.string.esmorga_game),
    COINS(R.string.esmorga_coins, R.string.esmorga_coins_help),
    LOSE(R.string.esmorga_lose, R.string.esmorga_lose_help),
    SURPRISE(R.string.esmorga_surprise, R.string.esmorga_surprise),
    DUEL(R.string.esmorga_duel, R.string.esmorga_duel_help),
    GIFT(R.string.esmorga_gift, R.string.esmorga_gift),
    QUIZ(R.string.esmorga_quiz, R.string.esmorga_quiz_help),
}

/** Casilla del tablero. [game] solo lo tienen las de minijuego. */
data class Square(val tile: Tile, val game: Game? = null) : Serializable

/** Se guarda uno y se usa antes de tirar. */
enum class Item(@param:StringRes val title: Int, @param:StringRes val help: Int) {
    DOUBLE(R.string.item_double, R.string.item_double_help),
    CHOOSE(R.string.item_choose, R.string.item_choose_help),
    ROB(R.string.item_rob, R.string.item_rob_help),
}

enum class Surprise(@param:StringRes val text: Int) {
    STAR_MOVES(R.string.surprise_star),
    RAIN(R.string.surprise_rain),
    TAX(R.string.surprise_tax),
    SWAP(R.string.surprise_swap),
    AGAIN(R.string.surprise_again),
    TREAT(R.string.surprise_treat),
    TAXI(R.string.surprise_taxi),
}

/** Estrellas que se reparten al terminar, como última emoción. */
enum class Bonus(@param:StringRes val title: Int, @param:DrawableRes val icon: Int, val score: (Side) -> Int) {
    WINS(R.string.bonus_wins, R.drawable.game_esmorga, Side::wins),
    UNLUCKY(R.string.bonus_unlucky, R.drawable.game_bomba, Side::badLuck),
    COINS(R.string.bonus_coins, R.drawable.ic_coin, Side::coins),
}

/** Una persona, o un equipo que comparte ficha, monedas y estrellas. */
data class Side(
    val members: List<Int>,
    val coins: Int = START_COINS,
    val stars: Int = 0,
    val square: Int = 0,
    val item: Item? = null,
    val wins: Int = 0,
    /** Veces que ha caído en una casilla de perder monedas. */
    val badLuck: Int = 0,
) : Serializable

data class EsmorgaOptions(
    /** Equipos, o 0 si juegan todos contra todos. */
    val teams: Int = 0,
    val rounds: Int = 6,
    /** Juegos que no se quieren en el tablero. */
    val excluded: Set<Game> = emptySet(),
    val bonus: Boolean = true,
) : Serializable

/**
 * Modo Esmorga: un tablero circular en el que se tira el dado, se ganan monedas con minijuegos y se compran estrellas.
 * Sirve igual con un móvil que con varios. Todo avanza con [act], que ignora lo que no tenga sentido en cada momento.
 */
data class Esmorga(
    val names: List<String>,
    val sides: List<Side>,
    val board: List<Square>,
    val rounds: Int,
    val bonus: Boolean,
    /** Casillas en las que se compra una estrella. */
    val stars: List<Int>,
    val turn: Int = 0,
    val phase: Phase = Phase.TURN,
    val dice: List<Int> = emptyList(),
    /** Estrellas compradas al pasar en este turno. */
    val bought: Int = 0,
    /** Casilla en la que se ha caído. Una sorpresa puede mover la ficha después, así que no vale mirar dónde está. */
    val tile: Tile? = null,
    /** Juego de esa casilla. */
    val game: Game? = null,
    /** Si ya se ha pedido otro juego. Solo se puede una vez, para que nadie busque el que más le conviene. */
    val changed: Boolean = false,
    val surprise: Surprise? = null,
    val rival: Int = -1,
    /** Monedas que ha ganado o perdido cada bando en el último minijuego o duelo. */
    val gains: List<Int> = emptyList(),
    /** Si se ha ganado la estrella de la última casilla de pregunta. */
    val starWon: Boolean = false,
    /** Minijuegos jugados, para distinguir uno del siguiente. */
    val played: Int = 0,
    /** Premios finales que quedan por anunciar. El primero es el que se ve. */
    val bonuses: List<Bonus> = emptyList(),
) : Serializable {
    enum class Phase { TURN, MOVE, LAND, MINI, DUEL, QUIZ, REWARD, BONUS, END }

    val current get() = turn % sides.size
    val side get() = sides[current]
    val round get() = turn / sides.size + 1
    val isLastRound get() = round == rounds
    val teams get() = sides.any { it.members.size > 1 }

    /** Bando de cada persona. */
    val sideOf get() = names.indices.map { player -> sides.indexOfFirst { player in it.members } }

    /** Persona a la que le toca. En los equipos se van turnando. */
    val active get() = memberOf(current)
    val rivalPlayer get() = memberOf(rival)

    /** El otro bando, si solo hay dos y no hace falta elegir. */
    val onlyRival get() = (sides.indices - current).singleOrNull()
    private val factor get() = if (isLastRound) 2 else 1
    val tileCoins get() = TILE_COINS * factor

    /** Si se puede pedir otro juego. */
    val canChange get() = !changed && board.mapNotNull { it.game }.distinct().size > 1

    /** Bando o bandos que van ganando: primero cuentan las estrellas y después las monedas. */
    val leaders: List<Int>
        get() {
            val best = sides.maxWith(compareBy({ it.stars }, { it.coins }))
            return sides.indices.filter { sides[it].stars == best.stars && sides[it].coins == best.coins }
        }

    fun memberOf(side: Int) = sides[side].members.let { it[(turn / sides.size) % it.size] }

    /** Quienes se llevan el premio final [bonus]. Si nadie ha hecho nada para ganarlo, nadie. */
    fun winnersOf(bonus: Bonus): List<Int> {
        val best = sides.maxOf(bonus.score)
        return if (best == 0) emptyList() else sides.indices.filter { bonus.score(sides[it]) == best }
    }

    private fun change(side: Int, block: Side.() -> Side) = copy(sides = sides.mapIndexed { i, it -> if (i == side) it.block() else it })
    private fun Side.earn(amount: Int) = copy(coins = (coins + amount).coerceAtLeast(0))

    /** Pasa monedas de un bando a otro, hasta donde lleguen. */
    private fun pay(from: Int, to: Int, amount: Int): Esmorga {
        val paid = amount.coerceAtMost(sides[from].coins)
        return change(from) { earn(-paid) }.change(to) { earn(paid) }
    }

    /** [games] son los que se pueden elegir si no apetece el de la casilla. */
    fun act(action: JSONObject, games: List<Game>, random: Random = Random): Esmorga = when (phase) {
        Phase.TURN -> prepare(action, random)
        Phase.MOVE -> if (action.has("arrived")) move(random).land(random) else this
        Phase.LAND -> when (tile) {
            Tile.GAME -> when {
                action.has("play") -> copy(phase = Phase.MINI, played = played + 1)
                action.has("other") && !changed && games.size > 1 -> copy(game = (games - game!!).random(random), changed = true)
                else -> this
            }
            Tile.DUEL -> {
                val target = action.optInt("rival", -1)
                if (target in sides.indices && target != current) copy(phase = Phase.DUEL, rival = target, played = played + 1) else this
            }
            Tile.QUIZ -> if (action.has("play")) copy(phase = Phase.QUIZ, played = played + 1) else this
            else -> if (action.has("next")) endTurn(again = surprise == Surprise.AGAIN) else this
        }
        Phase.REWARD -> if (action.has("next")) endTurn() else this
        Phase.BONUS -> if (action.has("next")) award(bonuses.drop(1)) else this
        // Los minijuegos terminan con finishGame, finishDuel y finishQuiz.
        Phase.MINI, Phase.DUEL, Phase.QUIZ, Phase.END -> this
    }

    private fun prepare(action: JSONObject, random: Random): Esmorga {
        fun moved(vararg dice: Int) = copy(phase = Phase.MOVE, dice = dice.toList())
        fun used() = change(current) { copy(item = null) }
        val chosen = action.optInt("choose")
        val target = action.optInt("rob", -1)
        return when {
            action.has("double") && side.item == Item.DOUBLE ->
                used().copy(phase = Phase.MOVE, dice = listOf(DieFaces.random(random), DieFaces.random(random)))
            chosen in DieFaces && side.item == Item.CHOOSE -> used().copy(phase = Phase.MOVE, dice = listOf(chosen))
            target in sides.indices && target != current && side.item == Item.ROB -> used().pay(target, current, ROB_COINS)
            action.has("roll") -> moved(DieFaces.random(random))
            else -> this
        }
    }

    private fun move(random: Random): Esmorga {
        val path = (1..dice.sum()).map { (side.square + it) % BOARD_SIZE }
        val buys = path.filter { it in stars }.take(side.coins / STAR_PRICE)
        return change(current) { copy(square = path.last(), coins = coins - STAR_PRICE * buys.size, stars = stars + buys.size) }
            .copy(bought = buys.size)
            .moveStars(buys, random)
    }

    /** Cambia de sitio las estrellas de [taken]. No pueden quedar justo delante de quien tiene el turno. */
    private fun moveStars(taken: List<Int>, random: Random): Esmorga {
        val free = (0 until BOARD_SIZE).filter { it !in stars && (it - side.square + BOARD_SIZE) % BOARD_SIZE > 3 }
        return copy(stars = stars - taken.toSet() + free.shuffled(random).take(taken.size))
    }

    private fun land(random: Random): Esmorga {
        val square = board[side.square]
        // En la última ronda ya no hay turnos para usar un objeto, así que el regalo son monedas.
        val tile = if (square.tile == Tile.GIFT && isLastRound) Tile.COINS else square.tile
        val landed = copy(phase = Phase.LAND, tile = tile, game = square.game, changed = false, surprise = null, rival = -1, gains = emptyList(), starWon = false)
        return when (tile) {
            Tile.COINS -> landed.change(current) { earn(tileCoins) }
            Tile.LOSE -> landed.change(current) { earn(-tileCoins).copy(badLuck = badLuck + 1) }
            Tile.GIFT -> landed.change(current) { copy(item = Item.entries.random(random)) }
            Tile.SURPRISE -> landed.surprised(Surprise.entries.random(random), random)
            Tile.GAME, Tile.DUEL, Tile.QUIZ -> landed
        }
    }

    fun surprised(surprise: Surprise, random: Random = Random): Esmorga {
        val others = sides.indices - current
        val base = copy(surprise = surprise)
        return when (surprise) {
            Surprise.STAR_MOVES -> base.moveStars(stars, random)
            Surprise.RAIN -> base.copy(sides = sides.map { it.earn(TILE_COINS) })
            Surprise.TAX -> others.maxBy { sides[it].coins }.let { base.copy(rival = it).pay(it, current, TILE_COINS) }
            Surprise.SWAP -> {
                val other = others.random(random)
                base.copy(rival = other).change(current) { copy(square = sides[other].square) }.change(other) { copy(square = side.square) }
            }
            Surprise.AGAIN -> base
            Surprise.TREAT -> others.fold(base) { game, other -> game.pay(current, other, 1) }
            // Se queda justo antes, así que en la siguiente tirada pasa por ella.
            Surprise.TAXI -> (this.stars.random(random) + BOARD_SIZE - 1).let { base.change(current) { copy(square = it % BOARD_SIZE) } }
        }
    }

    /** Termina el minijuego. [coins] son las que se ha ganado cada persona. */
    fun finishGame(coins: List<Int>): Esmorga {
        if (phase != Phase.MINI) return this
        // Con equipos desiguales, en los grandes solo cuentan los mejores, para que nadie gane más por ser más gente.
        val counted = sides.minOf { it.members.size }
        return reward(
            sides.map { side ->
                val earned = side.members.map(coins::get)
                val total = if (this.game == Game.BOMBA) earned.min() else earned.sortedDescending().take(counted).sum()
                total.coerceAtMost(MAX_PRIZE) * factor
            },
        )
    }

    /** Sin [rivalWins], nadie ha llegado a jugarlo. */
    fun finishDuel(rivalWins: Boolean?): Esmorga {
        if (phase != Phase.DUEL) return this
        if (rivalWins == null) return reward(sides.map { 0 })
        val (winner, loser) = if (rivalWins) rival to current else current to rival
        val bet = DUEL_COINS.coerceAtMost(sides[loser].coins)
        // Si quien pierde no tiene nada, el premio lo pone la banca.
        return reward(sides.indices.map { if (it == winner) bet.coerceAtLeast(TILE_COINS) else if (it == loser) -bet else 0 })
    }

    /** Acertar la pregunta de una casilla da una estrella. Fallar no quita nada. */
    fun finishQuiz(hit: Boolean): Esmorga {
        if (phase != Phase.QUIZ) return this
        return change(current) { if (hit) copy(stars = stars + 1) else this }.copy(phase = Phase.REWARD, starWon = hit)
    }

    private fun reward(gains: List<Int>): Esmorga {
        val best = gains.max()
        val someoneWins = best > 0 && gains.any { it < best }
        return copy(
            phase = Phase.REWARD,
            gains = gains,
            sides = sides.mapIndexed { i, it -> it.earn(gains[i]).copy(wins = if (someoneWins && gains[i] == best) it.wins + 1 else it.wins) },
        )
    }

    private fun endTurn(again: Boolean = false): Esmorga {
        val next = copy(phase = Phase.TURN, dice = emptyList(), bought = 0, surprise = null, rival = -1)
        if (again) return next
        if (turn + 1 < rounds * sides.size) return next.copy(turn = turn + 1)
        val earned = if (bonus) Bonus.entries.filter { winnersOf(it).isNotEmpty() } else emptyList()
        return next.award(earned)
    }

    /** Reparte el primero de los premios finales que quedan en [left], que es el que se enseña. */
    private fun award(left: List<Bonus>): Esmorga {
        val winners = left.firstOrNull()?.let(::winnersOf).orEmpty()
        return copy(
            sides = sides.mapIndexed { i, it -> if (i in winners) it.copy(stars = it.stars + 1) else it },
            bonuses = left,
            phase = if (left.isEmpty()) Phase.END else Phase.BONUS,
        )
    }
}

/** Reparte a las personas en equipos según el orden en que se sientan. */
fun esmorgaSides(players: Int, teams: Int): List<List<Int>> =
    if (teams < 2) List(players) { listOf(it) } else List(teams) { team -> (0 until players).filter { it % teams == team } }

/** Una casilla de cada dos es de minijuego, y los juegos se reparten por igual. */
fun esmorgaBoard(games: List<Game>, random: Random = Random): List<Square> {
    val order = generateSequence { games.shuffled(random) }.flatten().take(BOARD_SIZE / 2).toList()
    val others = List(3) { Tile.QUIZ } + List(2) { Tile.LOSE } + List(2) { Tile.SURPRISE } + List(2) { Tile.DUEL } + Tile.GIFT + Tile.COINS
    // En la salida siempre hay monedas.
    val rest = listOf(Tile.COINS) + others.shuffled(random)
    return List(BOARD_SIZE) { if (it % 2 == 0) Square(rest[it / 2]) else Square(Tile.GAME, order[it / 2]) }
}

fun startEsmorga(names: List<String>, options: EsmorgaOptions, games: List<Game>, random: Random = Random) = Esmorga(
    names,
    esmorgaSides(names.size, options.teams).map { Side(it) }.shuffled(random),
    esmorgaBoard(games, random),
    options.rounds,
    options.bonus,
    // Lejos de la salida, para que no toquen en el primer turno.
    stars = (BOARD_SIZE / 3 until BOARD_SIZE).shuffled(random).take(STARS),
)

fun Esmorga.toJson(): JSONObject = JSONObject()
    .put("names", JSONArray(names)).put("rounds", rounds).put("bonus", bonus).put("stars", JSONArray(stars)).put("turn", turn).put("phase", phase.name)
    .put("dice", JSONArray(dice)).put("bought", bought).put("tile", tile?.name.orEmpty()).put("game", game?.name.orEmpty()).put("changed", changed).put("surprise", surprise?.name.orEmpty())
    .put("rival", rival).put("gains", JSONArray(gains)).put("starWon", starWon).put("played", played).put("bonuses", JSONArray(bonuses.map { it.name }))
    .put("board", JSONArray(board.map { it.game?.name ?: it.tile.name }))
    .put(
        "sides",
        JSONArray(
            sides.map {
                JSONObject().put("members", JSONArray(it.members)).put("coins", it.coins).put("stars", it.stars).put("square", it.square)
                    .put("item", it.item?.name.orEmpty()).put("wins", it.wins).put("badLuck", it.badLuck)
            },
        ),
    )

fun esmorgaFromJson(json: JSONObject) = Esmorga(
    json.getJSONArray("names").strings(),
    json.getJSONArray("sides").objects().map {
        Side(
            it.getJSONArray("members").ints(),
            it.getInt("coins"),
            it.getInt("stars"),
            it.getInt("square"),
            named<Item>(it.getString("item")),
            it.getInt("wins"),
            it.getInt("badLuck"),
        )
    },
    json.getJSONArray("board").strings().map { name -> named<Tile>(name)?.let { Square(it) } ?: Square(Tile.GAME, Game.valueOf(name)) },
    json.getInt("rounds"),
    json.getBoolean("bonus"),
    json.getJSONArray("stars").ints(),
    json.getInt("turn"),
    Esmorga.Phase.valueOf(json.getString("phase")),
    json.getJSONArray("dice").ints(),
    json.getInt("bought"),
    named<Tile>(json.getString("tile")),
    named<Game>(json.getString("game")),
    json.getBoolean("changed"),
    named<Surprise>(json.getString("surprise")),
    json.getInt("rival"),
    json.getJSONArray("gains").ints(),
    json.getBoolean("starWon"),
    json.getInt("played"),
    json.getJSONArray("bonuses").strings().map(Bonus::valueOf),
)

private inline fun <reified T : Enum<T>> named(name: String): T? = enumValues<T>().find { it.name == name }
