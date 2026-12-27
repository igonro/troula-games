package io.github.igonro.troulagames

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import java.io.Serializable
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

const val STAR_PRICE = 12
val DieFaces = 1..10

/** Con el caldero de caracoles, el dado es mucho más pequeño. */
val SlowFaces = 1..3
const val TILE_COINS = 3
const val DUEL_COINS = 5

/** Lo que se cobra al pasar por la salida y por acertar una pregunta. */
const val START_PASS_COINS = 5
const val QUIZ_PRIZE = 8
const val ROB_COINS = 8
const val TRAP_COINS = 5

/** Lo que cobra la meiga por quitarle monedas o una estrella a otro. Si está despierta y no se le paga, se lo quita a quien pasa. */
const val WITCH_PRICE = 5
const val WITCH_STAR_PRICE = 20
private val WitchLoot = 4..9

/** Una de cada tantas veces no se conforma con monedas. */
private const val WITCH_STAR_ODDS = 4

/** Un cofre tiene entre tres y seis veces lo que una casilla de monedas. */
private val ChestLoot = 3..6
const val MAX_ITEMS = 3
private const val SHOP_ITEMS = 3

/** Máximo que se puede ganar en un minijuego, antes de doblarlo en la última ronda. */
private const val MAX_PRIZE = 10
private const val START_COINS = 10

/** Con dos a la vez, casi siempre hay una a la que merece la pena ir. */
private const val STARS = 2

enum class Tile(@param:StringRes val title: Int, @param:StringRes val help: Int) {
    COINS(R.string.esmorga_coins, R.string.esmorga_coins_help),
    LOSE(R.string.esmorga_lose, R.string.esmorga_lose_help),
    SURPRISE(R.string.esmorga_surprise, R.string.esmorga_surprise),
    DUEL(R.string.esmorga_duel, R.string.esmorga_duel_help),
    GIFT(R.string.esmorga_gift, R.string.esmorga_gift),
    QUIZ(R.string.esmorga_quiz, R.string.esmorga_quiz_help),
    START(R.string.esmorga_start, R.string.esmorga_start_help),
    SHOP(R.string.esmorga_shop, R.string.esmorga_shop_landed),
    WITCH(R.string.esmorga_witch, R.string.esmorga_witch_landed),
    CHEST(R.string.esmorga_chest, R.string.esmorga_chest_help),
}

/** Se compran en la tienda o salen en un regalo. Se usa uno por turno, antes de tirar. */
enum class Item(val icon: String, val price: Int, @param:StringRes val title: Int, @param:StringRes val help: Int) {
    DOUBLE("🎲", 4, R.string.item_double, R.string.item_double_help),
    CHOOSE("🎯", 6, R.string.item_choose, R.string.item_choose_help),
    SLOW("🐌", 4, R.string.item_slow, R.string.item_slow_help),
    ROB("🧤", 6, R.string.item_rob, R.string.item_rob_help),
    TRAP("🪤", 3, R.string.item_trap, R.string.item_trap_help),

    /** No se usa: salta solo cuando hace falta. */
    SHIELD("🧄", 4, R.string.item_shield, R.string.item_shield_help),
    TAXI("🚕", 10, R.string.item_taxi, R.string.item_taxi_help),
    ;

    /** Hay que elegir contra quién. */
    val needsTarget get() = this == SLOW || this == ROB
}

/** Algo que ha pasado de camino y hay que contar. */
enum class Event(@param:StringRes val text: Int) {
    START(R.string.event_start),
    BOAT(R.string.event_boat),
    STAR(R.string.event_star),
    POOR(R.string.event_poor),
    TRAPPED(R.string.event_trapped),
    TRAP_SET(R.string.event_trap_set),
    SHIELDED(R.string.event_shielded),
    ROBBED(R.string.event_robbed),
    STAR_STOLEN(R.string.event_star_stolen),
    STAR_LOST(R.string.event_star_lost),
    CURSED(R.string.event_cursed),
    CHEST(R.string.event_chest),
    SLOWED(R.string.event_slowed),
    TAXI(R.string.event_taxi),
}

/** [side] es el otro bando, si lo hay, y [amount], las monedas. */
data class Note(val event: Event, val side: Int = -1, val amount: Int = 0) : Serializable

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

/** Una persona, o un equipo que comparte personaje, monedas y estrellas. */
data class Side(
    val members: List<Int>,
    val coins: Int = START_COINS,
    val stars: Int = 0,
    val square: Int = EsmorgaMap.START,
    val items: List<Item> = emptyList(),
    val wins: Int = 0,
    /** Veces que ha caído en una casilla de perder monedas. */
    val badLuck: Int = 0,
    /** En su próxima tirada usa el dado pequeño. */
    val slowed: Boolean = false,
) : Serializable

data class EsmorgaOptions(
    /** Equipos, o 0 si juegan todos contra todos. */
    val teams: Int = 0,
    val rounds: Int = 7,
    /** Juegos que no se quieren en el tablero. */
    val excluded: Set<Game> = emptySet(),
    val bonus: Boolean = true,
    /** Si se oyen unos a otros, porque están juntos o en una llamada. */
    val voice: Boolean = true,
) : Serializable

/** Una trampa puesta en la casilla [spot] por el bando [side]. */
data class Trap(val spot: Int, val side: Int) : Serializable

/**
 * Modo Esmorga: una isla con cruces por la que se avanza tirando el dado, se compran estrellas y objetos, y se juega un minijuego al
 * final de cada ronda. Sirve igual con un móvil que con varios. Todo avanza con [act], que ignora lo que no tenga sentido en cada momento.
 */
data class Esmorga(
    val names: List<String>,
    val sides: List<Side>,
    /** Qué hay en cada casilla de [EsmorgaMap]. */
    val board: List<Tile>,
    val rounds: Int,
    val bonus: Boolean,
    /** Casillas en las que se compra una estrella. */
    val stars: List<Int>,
    /** Si la meiga está despierta en esta ronda. Dormida, se pasa por delante sin peligro. */
    val awake: Boolean = false,
    val turn: Int = 0,
    /** Bando que decide ahora: el del turno o, en el minijuego de la ronda, el que va último. */
    val current: Int = 0,
    val phase: Phase = Phase.TURN,
    val dice: List<Int> = emptyList(),
    /** Pasos que quedan después de los de [path]. */
    val left: Int = 0,
    /** Casillas que se recorren ahora, sin parar. */
    val path: List<Int> = emptyList(),
    /** Tramos recorridos y estrellas celebradas en la partida, para distinguir cada animación de la siguiente. */
    val moves: Int = 0,
    /** Si ya se ha usado un objeto en este turno. */
    val used: Boolean = false,
    /** Lo que vende la tienda en la que se está. */
    val shop: List<Item> = emptyList(),
    val traps: List<Trap> = emptyList(),
    /** Lo que ha pasado en este turno. */
    val notes: List<Note> = emptyList(),
    /** Casilla en la que se ha caído, o ninguna en el minijuego de la ronda. Una sorpresa puede mover la ficha después, así que no vale mirar dónde está. */
    val tile: Tile? = null,
    /** Minijuegos entre los que elige quien va último. */
    val choices: List<Game> = emptyList(),
    /** Último minijuego de ronda elegido. Se recuerda para no repetirlo en la siguiente. */
    val game: Game? = null,
    val surprise: Surprise? = null,
    val rival: Int = -1,
    /** Monedas que ha ganado o perdido cada bando en el último minijuego o duelo. */
    val gains: List<Int> = emptyList(),
    /** Si se ha acertado la última pregunta. */
    val hit: Boolean = false,
    /** Minijuegos jugados, para distinguir uno del siguiente. */
    val played: Int = 0,
    /** Premios finales que quedan por anunciar. El primero es el que se ve. */
    val bonuses: List<Bonus> = emptyList(),
) : Serializable {
    /** En PRIZE se celebra o se lamenta el último de [notes], que es una estrella que cambia de manos. */
    enum class Phase { TURN, MOVE, PRIZE, FORK, STAR, SHOP, WITCH, LAND, DUEL, QUIZ, GAME, MINI, REWARD, BONUS, END }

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

    /** Objetos que se pueden usar ahora. */
    val usable get() = if (phase != Phase.TURN || used) emptyList() else side.items.filter { it != Item.SHIELD && (it != Item.TRAP || traps.none { trap -> trap.spot == side.square }) && (it != Item.TAXI || starAhead.size > 1) }

    /** El camino hasta la estrella más cercana. */
    private val starAhead get() = EsmorgaMap.way(side.square, stars)

    /** Por dónde se puede seguir en el cruce en el que se está. */
    val routes get() = if (phase == Phase.FORK) EsmorgaMap.next(side.square) else emptyList()

    /** Bando o bandos que van ganando: primero cuentan las estrellas y después las monedas. */
    val leaders: List<Int>
        get() {
            val best = sides.maxWith(standing)
            return sides.indices.filter { standing.compare(sides[it], best) == 0 }
        }

    /** En qué puesto va. Con empate, varios comparten el mismo. */
    fun placeOf(side: Int) = 1 + sides.count { standing.compare(it, sides[side]) > 0 }

    /** En qué orden les toca, empezando por quien juega ahora. */
    val upcoming get() = List(sides.size) { (current + it) % sides.size }

    fun memberOf(side: Int) = sides[side].members.let { it[(turn / sides.size) % it.size] }

    /** Quienes se llevan el premio final [bonus]. Si nadie ha hecho nada para ganarlo, nadie. */
    fun winnersOf(bonus: Bonus): List<Int> {
        val best = sides.maxOf(bonus.score)
        return if (best == 0) emptyList() else sides.indices.filter { bonus.score(sides[it]) == best }
    }

    private fun change(side: Int, block: Side.() -> Side) = copy(sides = sides.mapIndexed { i, it -> if (i == side) it.block() else it })
    private fun Side.earn(amount: Int) = copy(coins = (coins + amount).coerceAtLeast(0))
    private fun note(event: Event, side: Int = -1, amount: Int = 0) = copy(notes = notes + Note(event, side, amount))

    /** Pasa monedas de un bando a otro, hasta donde lleguen. */
    private fun pay(from: Int, to: Int, amount: Int): Esmorga {
        val paid = amount.coerceAtMost(sides[from].coins)
        return change(from) { earn(-paid) }.change(to) { earn(paid) }
    }

    /** Hace algo malo a [target], si no lleva una ristra de ajos. */
    private fun attack(target: Int, block: Esmorga.() -> Esmorga): Esmorga =
        if (Item.SHIELD in sides[target].items) change(target) { copy(items = items - Item.SHIELD) }.note(Event.SHIELDED, target) else block()

    private fun isRival(side: Int) = side in sides.indices && side != current

    /** [games] son los minijuegos con los que se juega. */
    fun act(action: JSONObject, games: List<Game>, random: Random = Random): Esmorga = when (phase) {
        Phase.TURN -> prepare(action, random)
        Phase.MOVE -> if (ends(action)) arrive(random) else this
        Phase.PRIZE -> if (ends(action)) resume(random) else this
        Phase.FORK -> choosePath(action, random)
        Phase.STAR -> when {
            action.has("buy") -> change(current) { copy(coins = coins - STAR_PRICE, stars = stars + 1) }.moveStars(listOf(side.square), random).show(Event.STAR)
            action.has("pass") -> resume(random)
            else -> this
        }
        Phase.SHOP -> {
            val item = named<Item>(action.optString("buy"))
            when {
                item != null && item in shop && item.price <= side.coins -> change(current) { copy(coins = coins - item.price, items = items + item) }.resume(random)
                action.has("pass") -> resume(random)
                else -> this
            }
        }
        Phase.WITCH -> curse(action, random)
        Phase.LAND -> when (tile) {
            Tile.DUEL -> {
                val target = action.optInt("rival", -1)
                if (isRival(target)) copy(phase = Phase.DUEL, rival = target, played = played + 1) else this
            }
            Tile.QUIZ -> if (action.has("play")) copy(phase = Phase.QUIZ, played = played + 1) else this
            else -> if (action.has("next")) endTurn(games, random, again = surprise == Surprise.AGAIN) else this
        }
        Phase.GAME -> choices.getOrNull(action.optInt("play", -1))?.let { copy(phase = Phase.MINI, game = it, played = played + 1) } ?: this
        Phase.REWARD -> if (!action.has("next")) this else if (tile == null) endRound(random) else endTurn(games, random)
        Phase.BONUS -> if (action.has("next")) award(bonuses.drop(1)) else this
        // Los minijuegos terminan con finishGame, finishDuel y finishQuiz.
        Phase.MINI, Phase.DUEL, Phase.QUIZ, Phase.END -> this
    }

    /** El aviso de que ha terminado una animación lo mandan varios móviles: solo vale el primero de cada una. */
    private fun ends(action: JSONObject) = action.has("arrived") && action.optInt("arrived", moves) == moves
    private fun show(event: Event, side: Int = -1) = note(event, side).copy(phase = Phase.PRIZE, moves = moves + 1)

    private fun prepare(action: JSONObject, random: Random): Esmorga {
        if (action.has("roll")) return roll(1, random)
        val item = named<Item>(action.optString("use"))?.takeIf { it in usable } ?: return this
        val target = action.optInt("target", -1)
        val value = action.optInt("value")
        if (item.needsTarget && !isRival(target) || item == Item.CHOOSE && value !in DieFaces) return this
        val spent = change(current) { copy(items = items - item) }.copy(used = true)
        return when (item) {
            Item.DOUBLE -> spent.roll(2, random)
            Item.CHOOSE -> spent.copy(dice = listOf(value), left = value).advance(random)
            Item.SLOW -> spent.attack(target) { change(target) { copy(slowed = true) }.note(Event.SLOWED, target) }
            Item.ROB -> spent.attack(target) { pay(target, current, ROB_COINS).note(Event.ROBBED, target, ROB_COINS.coerceAtMost(sides[target].coins)) }
            Item.TRAP -> spent.copy(traps = traps + Trap(side.square, current)).note(Event.TRAP_SET)
            // Se queda justo antes, así que en cuanto tire pasa por ella.
            Item.TAXI -> spent.change(current) { copy(square = starAhead[starAhead.size - 2]) }.note(Event.TAXI)
            Item.SHIELD -> this
        }
    }

    private fun roll(count: Int, random: Random): Esmorga {
        val dice = List(count) { (if (side.slowed) SlowFaces else DieFaces).random(random) }
        return change(current) { copy(slowed = false) }.copy(dice = dice, left = dice.sum()).advance(random)
    }

    /** Sigue andando desde donde está hasta algo que haga parar. [first] es la ruta elegida en un cruce. */
    private fun advance(random: Random, first: Int? = null): Esmorga {
        val path = mutableListOf<Int>()
        var at = side.square
        var coins = side.coins
        var steps = left
        while (steps > 0) {
            val next = if (path.isEmpty() && first != null) first else EsmorgaMap.next(at).singleOrNull() ?: break
            at = next
            path += at
            steps--
            // Con lo que se cobra en la salida puede llegar para lo que venga después.
            if (at == EsmorgaMap.START) coins += START_PASS_COINS
            if (stops(at, coins)) break
        }
        if (path.isEmpty()) return if (steps > 0) copy(phase = Phase.FORK) else land(random)
        return copy(phase = Phase.MOVE, path = path, left = steps, moves = moves + 1)
    }

    /** Si al pasar por [spot] hay algo que decidir. En la última ronda ya no se podrían usar los objetos. */
    private fun stops(spot: Int, coins: Int = side.coins) = when {
        spot in stars -> coins >= STAR_PRICE
        board[spot] == Tile.SHOP -> !isLastRound && side.items.size < MAX_ITEMS && coins >= Item.entries.minOf { it.price }
        board[spot] == Tile.WITCH -> awake && (coins > 0 || side.stars > 0)
        else -> false
    }

    private fun arrive(random: Random): Esmorga {
        val spot = path.last()
        var game = change(current) { copy(square = spot) }.copy(path = emptyList())
        for (passed in path) {
            if (passed == EsmorgaMap.START) game = game.change(current) { earn(START_PASS_COINS) }.note(Event.START, amount = START_PASS_COINS)
            if (passed in stars && game.side.coins < STAR_PRICE) game = game.note(Event.POOR, amount = STAR_PRICE)
            val trap = game.traps.find { it.spot == passed && it.side != current } ?: continue
            game = game.copy(traps = game.traps - trap)
            game = if (Item.SHIELD in game.side.items) {
                game.change(current) { copy(items = items - Item.SHIELD) }.note(Event.SHIELDED, current)
            } else {
                game.note(Event.TRAPPED, trap.side, TRAP_COINS.coerceAtMost(game.side.coins)).pay(current, trap.side, TRAP_COINS)
            }
        }
        // Tras caer en una trampa puede que ya no llegue el dinero.
        if (!game.stops(spot)) return game.resume(random)
        return when {
            spot in stars -> game.copy(phase = Phase.STAR)
            board[spot] == Tile.SHOP -> game.copy(phase = Phase.SHOP, shop = Item.entries.shuffled(random).take(SHOP_ITEMS).sortedBy { it.price })
            else -> game.copy(phase = Phase.WITCH)
        }
    }

    /** Ya se ha decidido lo que había que decidir en esta casilla. */
    private fun resume(random: Random): Esmorga = copy(shop = emptyList()).let { if (left > 0) it.advance(random) else it.land(random) }

    private fun choosePath(action: JSONObject, random: Random): Esmorga {
        val next = routes.getOrNull(action.optInt("path", -1)) ?: return this
        val toll = EsmorgaMap.toll(side.square, next)
        if (toll > side.coins) return this
        val paid = if (toll > 0) change(current) { earn(-toll) }.note(Event.BOAT, amount = toll) else this
        return paid.advance(random, next)
    }

    /** Sigue el turno, salvo si hay algo que enseñar antes. */
    private fun goOn(random: Random) = if (phase == Phase.PRIZE) this else resume(random)

    private fun curse(action: JSONObject, random: Random): Esmorga {
        val coins = action.optInt("rob", -1)
        val star = action.optInt("star", -1)
        return when {
            isRival(coins) && sides[coins].coins > 0 && side.coins >= WITCH_PRICE -> {
                val loot = WitchLoot.random(random)
                change(current) { earn(-WITCH_PRICE) }.attack(coins) { pay(coins, current, loot).note(Event.ROBBED, coins, loot.coerceAtMost(sides[coins].coins)) }.resume(random)
            }
            isRival(star) && sides[star].stars > 0 && side.coins >= WITCH_STAR_PRICE ->
                change(current) { earn(-WITCH_STAR_PRICE) }.attack(star) {
                    change(star) { copy(stars = stars - 1) }.change(current) { copy(stars = stars + 1) }.show(Event.STAR_STOLEN, star)
                }.goOn(random)
            action.has("pass") -> attack(current) {
                if (side.stars > 0 && (side.coins == 0 || random.nextInt(WITCH_STAR_ODDS) == 0)) {
                    change(current) { copy(stars = stars - 1) }.show(Event.STAR_LOST)
                } else {
                    val loot = WitchLoot.random(random).coerceAtMost(side.coins)
                    change(current) { earn(-loot) }.note(Event.CURSED, amount = loot)
                }
            }.goOn(random)
            else -> this
        }
    }

    /** Cambia de sitio las estrellas de [taken]. No pueden quedar justo delante de quien tiene el turno. */
    private fun moveStars(taken: List<Int>, random: Random): Esmorga {
        val free = (EsmorgaMap.StarSpots - stars.toSet()).filter { EsmorgaMap.way(side.square, listOf(it)).size > 3 }
        return copy(stars = stars - taken.toSet() + free.shuffled(random).take(taken.size))
    }

    private fun land(random: Random): Esmorga {
        // En la última ronda ya no hay turnos para usar un objeto, y con las manos llenas no cabe: el regalo son monedas.
        val tile = board[side.square].let { if (it == Tile.GIFT && (isLastRound || side.items.size >= MAX_ITEMS)) Tile.COINS else it }
        val landed = copy(phase = Phase.LAND, tile = tile, surprise = null, rival = -1, gains = emptyList(), hit = false)
        return when (tile) {
            Tile.COINS -> landed.change(current) { earn(tileCoins) }
            Tile.LOSE -> landed.change(current) { earn(-tileCoins).copy(badLuck = badLuck + 1) }
            Tile.GIFT -> landed.change(current) { copy(items = items + Item.entries.random(random)) }
            Tile.SURPRISE -> landed.surprised(Surprise.entries.random(random), random)
            Tile.CHEST -> (ChestLoot.random(random) * TILE_COINS).let { loot -> landed.change(current) { earn(loot) }.note(Event.CHEST, amount = loot) }
            else -> landed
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
            Surprise.TAXI -> if (starAhead.size < 2) base else base.change(current) { copy(square = starAhead[starAhead.size - 2]) }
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

    /** Fallar la pregunta no quita nada. */
    fun finishQuiz(hit: Boolean): Esmorga {
        if (phase != Phase.QUIZ) return this
        return change(current) { if (hit) earn(QUIZ_PRIZE) else this }.copy(phase = Phase.REWARD, hit = hit)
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

    private fun fresh() = copy(phase = Phase.TURN, dice = emptyList(), left = 0, used = false, notes = emptyList(), surprise = null, rival = -1)

    private fun endTurn(games: List<Game>, random: Random, again: Boolean = false): Esmorga {
        val next = fresh()
        if (again) return next
        if ((turn + 1) % sides.size != 0) return next.copy(turn = turn + 1, current = current + 1)
        // Elige el juego quien va último, para que pueda remontar. Con empate, quien ha tirado más tarde.
        val last = sides.indices.reversed().minWith { a, b -> standing.compare(sides[a], sides[b]) }
        // El de la ronda anterior no se repite si hay más.
        val pool = games.filter { it != game || games.size < 3 }
        return next.copy(phase = Phase.GAME, current = last, tile = null, game = null, choices = pool.shuffled(random).take(2))
    }

    private fun endRound(random: Random): Esmorga {
        val next = fresh().copy(choices = emptyList(), awake = random.nextBoolean())
        if (!isLastRound) return next.copy(turn = turn + 1, current = 0)
        return next.award(if (bonus) Bonus.entries.filter { winnersOf(it).isNotEmpty() } else emptyList())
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

    private companion object {
        val standing: Comparator<Side> = compareBy({ it.stars }, { it.coins })
    }
}

/** Reparte a las personas en equipos según el orden en que se sientan. */
fun esmorgaSides(players: Int, teams: Int): List<List<Int>> =
    if (teams < 2) List(players) { listOf(it) } else List(teams) { team -> (0 until players).filter { it % teams == team } }

fun startEsmorga(names: List<String>, options: EsmorgaOptions, random: Random = Random) = Esmorga(
    names,
    esmorgaSides(names.size, options.teams).map { Side(it) }.shuffled(random),
    EsmorgaMap.board(random),
    options.rounds,
    options.bonus,
    // Lejos de la salida, para que no toquen en el primer turno.
    stars = EsmorgaMap.StarSpots.filter { it != 2 }.shuffled(random).take(STARS),
    awake = random.nextBoolean(),
)

fun Esmorga.toJson(): JSONObject = JSONObject()
    .put("names", JSONArray(names)).put("rounds", rounds).put("bonus", bonus).put("stars", JSONArray(stars)).put("awake", awake).put("turn", turn).put("current", current).put("phase", phase.name)
    .put("dice", JSONArray(dice)).put("left", left).put("path", JSONArray(path)).put("moves", moves).put("used", used).put("shop", JSONArray(shop.map { it.name }))
    .put("traps", JSONArray(traps.map { JSONObject().put("spot", it.spot).put("side", it.side) }))
    .put("notes", JSONArray(notes.map { JSONObject().put("event", it.event.name).put("side", it.side).put("amount", it.amount) }))
    .put("tile", tile?.name.orEmpty()).put("choices", JSONArray(choices.map { it.name })).put("game", game?.name.orEmpty()).put("surprise", surprise?.name.orEmpty())
    .put("rival", rival).put("gains", JSONArray(gains)).put("hit", hit).put("played", played).put("bonuses", JSONArray(bonuses.map { it.name }))
    .put("board", JSONArray(board.map { it.name }))
    .put(
        "sides",
        JSONArray(
            sides.map {
                JSONObject().put("members", JSONArray(it.members)).put("coins", it.coins).put("stars", it.stars).put("square", it.square)
                    .put("items", JSONArray(it.items.map(Item::name))).put("wins", it.wins).put("badLuck", it.badLuck).put("slowed", it.slowed)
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
            it.getJSONArray("items").strings().map(Item::valueOf),
            it.getInt("wins"),
            it.getInt("badLuck"),
            it.getBoolean("slowed"),
        )
    },
    json.getJSONArray("board").strings().map(Tile::valueOf),
    json.getInt("rounds"),
    json.getBoolean("bonus"),
    json.getJSONArray("stars").ints(),
    json.getBoolean("awake"),
    json.getInt("turn"),
    json.getInt("current"),
    Esmorga.Phase.valueOf(json.getString("phase")),
    json.getJSONArray("dice").ints(),
    json.getInt("left"),
    json.getJSONArray("path").ints(),
    json.getInt("moves"),
    json.getBoolean("used"),
    json.getJSONArray("shop").strings().map(Item::valueOf),
    json.getJSONArray("traps").objects().map { Trap(it.getInt("spot"), it.getInt("side")) },
    json.getJSONArray("notes").objects().map { Note(Event.valueOf(it.getString("event")), it.getInt("side"), it.getInt("amount")) },
    named<Tile>(json.getString("tile")),
    json.getJSONArray("choices").strings().map(Game::valueOf),
    named<Game>(json.getString("game")),
    named<Surprise>(json.getString("surprise")),
    json.getInt("rival"),
    json.getJSONArray("gains").ints(),
    json.getBoolean("hit"),
    json.getInt("played"),
    json.getJSONArray("bonuses").strings().map(Bonus::valueOf),
)

private inline fun <reified T : Enum<T>> named(name: String): T? = enumValues<T>().find { it.name == name }
