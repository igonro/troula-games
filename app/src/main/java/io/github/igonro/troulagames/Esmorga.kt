package io.github.igonro.troulagames

import androidx.annotation.DrawableRes
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import java.io.Serializable
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

const val STAR_PRICE = 12

/** En la cumbre de Os Ancares y en el cabo iluminado de la Costa da Morte. */
const val CHEAP_STAR_PRICE = 8
val DieFaces = 1..10

/** Los pasos que añade un pimiento de Padrón, si no pica. */
const val PEPPER_STEPS = 4
const val TILE_COINS = 3
const val DUEL_COINS = 5

/** Lo que se cobra al pasar por la salida y por acertar una pregunta. */
const val START_PASS_COINS = 5

/** Por cada casilla del cabo iluminado de la Costa da Morte que se pisa, aunque solo se pase por ella. */
const val LIGHT_COINS = 1
const val QUIZ_PRIZE = 8
const val ROB_COINS = 8
const val TRAP_COINS = 5

/** El arca siempre da lo mismo, pero hay que pararse. */
const val CHEST_COINS = 9
const val MAX_ITEMS = 3
private const val SHOP_ITEMS = 3

/** Lo que gana el equipo que gana un minijuego, antes de doblarlo en la última ronda. */
private const val TEAM_PRIZE = 10

/** Lo que gana quien queda primero, si no se juega por equipos. Los demás solo cobran si son muchos. */
private const val PRIZE = 5
private const val SOME_SIDES = 5
private const val MOST_SIDES = 9

/** Los minijuegos que ya dicen cuánto gana cada uno, sin mirar el puesto. */
private val PaidGames = setOf(Game.IMPOSTOR, Game.ARTISTA, Game.FLASH)
private const val START_COINS = 10

/** Con dos a la vez, casi siempre hay una a la que merece la pena ir. Si son muchos, o en la última ronda, hay otra más. */
private const val STARS = 2
private const val MANY_SIDES = 7

enum class Tile(@param:StringRes val title: Int, @param:StringRes val help: Int) {
    COINS(R.string.esmorga_coins, R.string.esmorga_coins_help),
    LOSE(R.string.esmorga_lose, R.string.esmorga_lose_help),
    SURPRISE(R.string.esmorga_surprise, R.string.esmorga_surprise),
    DUEL(R.string.esmorga_duel, R.string.esmorga_duel_help),
    GIFT(R.string.esmorga_gift, R.string.esmorga_gift),
    QUIZ(R.string.esmorga_quiz, R.string.esmorga_quiz_help),
    START(R.string.esmorga_start, R.string.esmorga_start_help),
    SHOP(R.string.esmorga_shop, R.string.esmorga_shop_landed),

    /** El personaje del mapa. */
    DEAL(R.string.esmorga_deal, R.string.esmorga_deal_landed),
    CHEST(R.string.esmorga_chest, R.string.esmorga_chest_help),

    /** La casilla propia de cada mapa. */
    PLACE(R.string.esmorga_place, R.string.esmorga_place),
}

/** Se compran en el furancho o salen en un regalo. Se usa uno por turno, antes de tirar. */
enum class Item(val icon: String, val price: Int, @param:StringRes val title: Int, @param:StringRes val help: Int) {
    LIQUEUR("🥃", 4, R.string.item_liqueur, R.string.item_liqueur_help),
    STAFF("🦯", 6, R.string.item_staff, R.string.item_staff_help),
    COWS("🐄", 4, R.string.item_cows, R.string.item_cows_help),
    GULL("🕊️", 6, R.string.item_gull, R.string.item_gull_help),
    GORSE("🌾", 3, R.string.item_gorse, R.string.item_gorse_help),

    /** No se usa: salta sola cuando hace falta. */
    GARLIC("🧄", 4, R.string.item_garlic, R.string.item_garlic_help),
    TRACTOR("🚜", 10, R.string.item_tractor, R.string.item_tractor_help),
    PEPPERS("🌶️", 2, R.string.item_peppers, R.string.item_peppers_help),
    ;

    /** Hay que elegir contra quién. */
    val needsTarget get() = this == COWS || this == GULL
}

/** [who] son los bandos de los que habla, y [amount], las castañas o los pasos. */
data class Note(val line: Phrase, val who: List<Int> = emptyList(), val amount: Int = 0) : Serializable

enum class Surprise(@param:StringRes val text: Int) {
    RAIN(R.string.surprise_rain),
    TAX(R.string.surprise_tax),
    TRACTOR(R.string.surprise_tractor),
}

/** Vieiras que se reparten al terminar, como última emoción. Se saben desde el principio. Por equipos cuenta la media de sus fichas. */
enum class Bonus(@param:StringRes val title: Int, @param:DrawableRes val icon: Int, @param:PluralsRes val count: Int, val score: (Side) -> Int) {
    WINS(R.string.bonus_wins, R.drawable.game_esmorga, R.plurals.bonus_wins_count, Side::wins),
    STEPS(R.string.bonus_steps, R.drawable.ic_group, R.plurals.bonus_steps_count, Side::steps),
}

/**
 * La ficha de una persona. Por equipos, [coins], [stars] y [wins] son de la bolsa común: todas las fichas del equipo llevan lo mismo, y
 * por eso solo se cambian con [Esmorga.change]. Lo demás es de cada una.
 */
data class Side(
    val player: Int,
    val coins: Int = START_COINS,
    val stars: Int = 0,
    val square: Int = EsmorgaMap.START,
    val items: List<Item> = emptyList(),
    val wins: Int = 0,
    /** Casillas andadas. Ir en dorna, en trineo o en tractor no cuenta. */
    val steps: Int = 0,
    /** El número más alto que puede sacar en su próxima tirada, o 0 si no hay límite. */
    val limit: Int = 0,
    /** El equipo. Si no se juega por equipos, cada persona es el suyo. */
    val team: Int = player,
) : Serializable

data class EsmorgaOptions(
    /** El mapa, o ninguno para que salga uno al azar. */
    val land: Land? = null,
    /** Equipos, o 0 si juegan todos contra todos. */
    val teams: Int = 0,
    val rounds: Int = 7,
    /** Juegos que no se quieren en el tablero. */
    val excluded: Set<Game> = emptySet(),
    val bonus: Boolean = true,
    /** Si se oyen unos a otros, porque están juntos o en una llamada. */
    val voice: Boolean = true,
) : Serializable

/** Un toxo puesto en la casilla [spot] por la ficha [side]. */
data class Trap(val spot: Int, val side: Int) : Serializable

/**
 * Modo Esmorga: un mapa con cruces por el que se avanza tirando el dado, se compran vieiras y objetos, y se juega un minijuego al
 * final de cada ronda. Sirve igual con un móvil que con varios. Todo avanza con [act], que ignora lo que no tenga sentido en cada momento.
 * Lo que cambia en cada mapa está en EsmorgaLands.kt.
 */
data class Esmorga(
    val names: List<String>,
    /** En el orden en que juegan. */
    val sides: List<Side>,
    val land: Land,
    /** Qué hay en cada casilla del mapa. */
    val board: List<Tile>,
    val rounds: Int,
    val bonus: Boolean,
    /** Casillas en las que se compra una vieira. */
    val stars: List<Int>,
    /**
     * Lo que va cambiando en el mapa: el cabo iluminado de la Costa da Morte, lo lleno que está el embalse de O Ézaro, la casilla de la
     * Santa Compaña o, en Redondela, 1 si la Coca está despierta. En los demás no se usa.
     */
    val level: Int = 0,
    /** Las castañas de cada casilla propia del mapa, si guardan alguna. */
    val pots: List<Int> = emptyList(),
    /** Si el embalse ya se ha tocado en esta ronda. */
    val moved: Boolean = false,
    /** Si queda algo en el arca. */
    val chest: Boolean = true,
    val turn: Int = 0,
    /** Ficha que decide ahora: la del turno o, en el minijuego de la ronda, la de quien va último. */
    val current: Int = 0,
    val phase: Phase = Phase.TURN,
    val dice: List<Int> = emptyList(),
    /** Pasos que quedan después de los de [path]. */
    val left: Int = 0,
    /** Casillas que se recorren ahora, sin parar. Al acabar la ronda, por donde pasa la Santa Compaña. */
    val path: List<Int> = emptyList(),
    /** Si antes de andar rueda el dado. */
    val rolling: Boolean = false,
    /** Si [path] es un viaje de un tirón y no unos pasos. */
    val leap: Boolean = false,
    /** Tramos recorridos y vieiras celebradas en la partida, para distinguir cada animación de la siguiente. */
    val moves: Int = 0,
    /** Si ya se ha usado un objeto en este turno. */
    val used: Boolean = false,
    /** Si ya se ha aprovechado en este turno lo que solo se puede una vez: saltar una hoguera o alcanzar a alguien en una choca. */
    val once: Boolean = false,
    /** Lo que se pregunta ahora a quien juega. */
    val asking: Asking? = null,
    /** Lo que vende el furancho en el que se está. */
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
    /** Castañas que ha ganado o perdido cada ficha en el último minijuego o duelo. Las de un equipo, lo mismo todas. */
    val gains: List<Int> = emptyList(),
    /** Si se ha acertado la última pregunta. */
    val hit: Boolean = false,
    /** Minijuegos jugados, para distinguir uno del siguiente. */
    val played: Int = 0,
    /** Premios finales que quedan por anunciar. El primero es el que se ve. */
    val bonuses: List<Bonus> = emptyList(),
) : Serializable {
    /** En PRIZE se celebra o se lamenta el último de [notes], que es una vieira que cambia de manos. En EVENT se ve lo que hace el mapa al acabar la ronda. */
    enum class Phase { TURN, MOVE, PRIZE, FORK, ASK, EVENT, LAND, DUEL, QUIZ, GAME, MINI, REWARD, BONUS, END }

    val map get() = land.map
    val side get() = sides[current]
    val round get() = turn / sides.size + 1
    val isLastRound get() = round == rounds

    /** Una ficha de cada equipo, para lo que es de la bolsa. Si no hay equipos, todas. */
    val heads get() = sides.indices.distinctBy { sides[it].team }
    val teams get() = heads.size < sides.size

    /** Equipo de cada persona. */
    val teamOf get() = names.indices.map { player -> sides.first { it.player == player }.team }

    /** Persona a la que le toca. */
    val active get() = side.player
    val rivalPlayer get() = sides[rival].player

    /** Las fichas de los demás equipos. */
    val rivals get() = sides.indices.filter { sides[it].team != side.team }

    /** La otra ficha, si solo hay dos y no hace falta elegir. */
    val onlyRival get() = rivals.singleOrNull()
    private val factor get() = if (isLastRound) 2 else 1

    /** Lo que da una casilla de castañas o quita un chaparrón, según dónde esté. */
    val tileCoins get() = coinsAt(side.square)
    private fun coinsAt(spot: Int) = TILE_COINS * factor * if (board[spot] == Tile.COINS && isRich(spot)) 2 else 1

    /** Los números que puede sacar quien juega. */
    val faces get() = if (side.limit > 0) 1..side.limit else DieFaces

    /** Objetos que se pueden usar ahora. */
    val usable get() = if (phase != Phase.TURN || used) emptyList() else side.items.filter {
        when (it) {
            Item.GARLIC -> false
            // Cada uno puede tener un solo toxo puesto.
            Item.GORSE -> traps.none { trap -> trap.side == current || trap.spot == side.square }
            Item.TRACTOR -> starAhead.size > 1
            else -> true
        }
    }

    /** A quién se le puede hacer algo con [item]. Las vacas no se acumulan. */
    fun targets(item: Item) = if (item == Item.GULL) rivalHeads else rivals.filter { item != Item.COWS || sides[it].limit !in 1..COW_FACES }

    /** A quién se le puede quitar algo de la bolsa. De cada equipo basta con una ficha. */
    internal val rivalHeads get() = heads.filter { sides[it].team != side.team }

    /** El camino hasta la vieira más cercana. */
    private val starAhead get() = map.way(side.square, stars)

    /** Por dónde se puede seguir en el cruce en el que se está. */
    val routes get() = if (phase == Phase.FORK) map.next(side.square) else emptyList()

    /** Dónde se puede caer por cada camino o, si ofrecen llevar a algún sitio, con cada respuesta. Si hay un cruce antes, son varias. */
    val landings by lazy(LazyThreadSafetyMode.NONE) { if (phase == Phase.ASK) askLandings() else routes.map { map.reach(it, left - 1) } }

    /** Quien va ganando, o varios si empatan: primero cuentan las vieiras y después las castañas. De cada equipo, una ficha. */
    val leaders: List<Int>
        get() {
            val best = sides.maxWith(standing)
            return heads.filter { standing.compare(sides[it], best) == 0 }
        }

    /** En qué puesto va. Con empate, varios comparten el mismo. */
    fun placeOf(side: Int) = 1 + heads.count { standing.compare(sides[it], sides[side]) > 0 }

    /** Los [count] que van peor. Con empate, quienes han tirado más tarde. De cada equipo, una ficha. */
    fun lasts(count: Int) = heads.reversed().sortedWith { a, b -> standing.compare(sides[a], sides[b]) }.take(count)

    /**
     * A qué ficha le toca en el turno [turn]. Si hay equipos con más gente que otros, alguno juega dos veces seguidas: cada ronda se
     * empieza una ficha después, para que no sea siempre en el mismo momento.
     */
    private fun sideAt(turn: Int) = (turn + if (uneven) turn / sides.size else 0) % sides.size
    private val uneven get() = heads.map { mates(it).size }.distinct().size > 1

    /** En qué orden les toca, empezando por quien juega ahora. */
    val upcoming get() = (listOf(current) + List(sides.size * 2) { sideAt(turn + 1 + it) }).distinct()

    /** Las fichas del equipo de [side], con ella. */
    fun mates(side: Int) = sides.indices.filter { sides[it].team == sides[side].team }

    /** Quién habla por su equipo en esta ronda. Se van turnando. */
    fun speaker(side: Int, skip: Set<Int> = emptySet()) = mates(side).let { all -> all.filter { sides[it].player !in skip }.ifEmpty { all } }.let { it[(round - 1) % it.size] }

    /** Quienes se llevan el premio final [bonus], una ficha de cada equipo. Si nadie ha hecho nada para ganarlo, nadie. */
    fun winnersOf(bonus: Bonus): List<Int> {
        val scores = heads.associateWith { scoreOf(it, bonus) }
        val best = scores.values.max()
        return if (best == 0.0) emptyList() else scores.filterValues { it == best }.keys.toList()
    }

    /** Lo que ha hecho cada bando para ganar [bonus]: por equipos, la media de sus fichas. */
    fun scoreOf(side: Int, bonus: Bonus) = mates(side).map { bonus.score(sides[it]) }.average()

    /** Lo mismo, sin la vieira del premio final que todavía no se ha anunciado. */
    val unspoiled get() = if (phase == Phase.BONUS) changeAll(winnersOf(bonuses.first())) { copy(stars = stars - 1) } else this

    /** Cambia la ficha [side]. Lo que entra o sale de la bolsa se apunta en todo el equipo. */
    internal fun change(side: Int, block: Side.() -> Side): Esmorga {
        val changed = sides[side].block()
        return copy(sides = sides.mapIndexed { i, it -> if (i == side) changed else if (it.team == changed.team) it.copy(coins = changed.coins, stars = changed.stars, wins = changed.wins) else it })
    }

    /** Lo mismo, una a una, con las fichas de [who]. */
    internal fun changeAll(who: List<Int>, block: Side.() -> Side) = who.fold(this) { game, it -> game.change(it, block) }
    internal fun note(line: Phrase, who: List<Int> = emptyList(), amount: Int = 0) = copy(notes = notes + Note(line, who, amount))

    /** Pasa castañas de una bolsa a otra, hasta donde lleguen. */
    internal fun pay(from: Int, to: Int, amount: Int): Esmorga {
        val paid = amount.coerceAtMost(sides[from].coins)
        return change(from) { earn(-paid) }.change(to) { earn(paid) }
    }

    /** Un rival le hace algo malo a [target], si no lleva una ristra de ajos. De la [bag] común, los ajos de cualquiera del equipo la protegen. */
    internal fun attack(target: Int, bag: Boolean = false, block: Esmorga.() -> Esmorga): Esmorga {
        val shield = (if (bag) listOf(target) + mates(target) else listOf(target)).find { Item.GARLIC in sides[it].items } ?: return block()
        return change(shield) { copy(items = items - Item.GARLIC) }.note(Phrase.SHIELDED, listOf(shield))
    }

    /** [games] son los minijuegos con los que se juega. */
    fun act(action: JSONObject, games: List<Game>, random: Random = Random): Esmorga = when (phase) {
        Phase.TURN -> prepare(action, random)
        Phase.MOVE -> if (ends(action)) arrive(random) else this
        Phase.PRIZE -> if (ends(action)) resume(random) else this
        Phase.EVENT -> if (ends(action)) fresh().helped() else this
        Phase.FORK -> choosePath(action, random)
        // Se dice a qué se contesta, para que un toque de más no responda a la pregunta siguiente.
        Phase.ASK -> if (action.optString("ask") == asking?.name) answer(action.optInt("pick", -1), action.optInt("rival", -1), random) else this
        Phase.LAND -> when (tile) {
            Tile.DUEL -> {
                val target = action.optInt("rival", -1)
                if (target in rivals) copy(phase = Phase.DUEL, rival = target, played = played + 1) else this
            }
            Tile.QUIZ -> if (action.has("play")) copy(phase = Phase.QUIZ, played = played + 1) else this
            else -> if (action.has("next")) endTurn(games, random) else this
        }
        Phase.GAME -> choices.getOrNull(action.optInt("play", -1))?.let { copy(phase = Phase.MINI, game = it, played = played + 1) } ?: this
        Phase.REWARD -> if (!action.has("next")) this else if (tile == null) endRound(random) else endTurn(games, random)
        Phase.BONUS -> if (action.has("next")) award(bonuses.drop(1)) else this
        // Los minijuegos terminan con finishGame, finishDuel y finishQuiz.
        Phase.MINI, Phase.DUEL, Phase.QUIZ, Phase.END -> this
    }

    /** El aviso de que ha terminado una animación lo mandan varios móviles: solo vale el primero de cada una. */
    private fun ends(action: JSONObject) = action.has("arrived") && action.optInt("arrived", moves) == moves
    internal fun show(line: Phrase, who: List<Int> = emptyList()) = note(line, who).copy(phase = Phase.PRIZE, asking = null, moves = moves + 1)

    private fun prepare(action: JSONObject, random: Random): Esmorga {
        if (action.has("roll")) return roll(1, random)
        val item = named<Item>(action.optString("use"))?.takeIf { it in usable } ?: return this
        val target = action.optInt("target", -1)
        val value = action.optInt("value")
        if (item.needsTarget && target !in targets(item) || item == Item.STAFF && value !in faces) return this
        val spent = change(current) { copy(items = items - item) }.copy(used = true)
        return when (item) {
            Item.LIQUEUR -> spent.roll(2, random)
            Item.STAFF -> spent.go(listOf(value), value, random)
            Item.COWS -> spent.attack(target) { change(target) { copy(limit = COW_FACES) }.note(Phrase.COWS, listOf(target)) }
            Item.GULL -> spent.attack(target, bag = true) { pay(target, current, ROB_COINS).note(Phrase.ROBBED, listOf(target), ROB_COINS.coerceAtMost(sides[target].coins)) }
            Item.GORSE -> spent.copy(traps = traps + Trap(side.square, current)).note(Phrase.TRAP_SET)
            Item.TRACTOR -> spent.drive().note(Phrase.TRACTOR)
            // Unos pican y otros no.
            Item.PEPPERS -> faces.random(random).let { face ->
                if (random.nextBoolean()) spent.note(Phrase.PEPPER_MILD, amount = PEPPER_STEPS).go(listOf(face), face + PEPPER_STEPS, random)
                else spent.note(Phrase.PEPPER_HOT).go(listOf(face), (face + 1) / 2, random)
            }
            Item.GARLIC -> this
        }
    }

    /** Se queda justo antes de la vieira más cercana, así que en cuanto tire pasa por ella. */
    private fun drive() = starAhead.dropLast(1).let { path -> if (path.isEmpty()) this else change(current) { copy(square = path.last()) }.copy(path = path) }

    private fun roll(count: Int, random: Random) = List(count) { faces.random(random) }.let { go(it, it.sum(), random) }

    private fun go(dice: List<Int>, steps: Int, random: Random) =
        change(current) { copy(limit = 0) }.copy(dice = dice, left = steps, path = emptyList()).advance(random)
            .let { if (it.phase == Phase.MOVE) it.copy(rolling = true) else it.copy(phase = Phase.MOVE, rolling = true, moves = moves + 1) }

    /** Sigue andando desde donde está hasta algo que haga parar. [first] es la ruta elegida en un cruce. */
    private fun advance(random: Random, first: Int? = null): Esmorga {
        val path = mutableListOf<Int>()
        var at = side.square
        var coins = side.coins
        var steps = left
        while (steps > 0) {
            val next = if (path.isEmpty() && first != null) first else map.next(at).singleOrNull() ?: break
            // En la dorna o en trineo no se anda.
            val rides = map.ride(at, next) != null
            at = next
            path += at
            steps--
            // Con lo que se cobra en la salida o bajo la luz puede llegar para lo que venga después.
            if (at == EsmorgaMap.START) coins += START_PASS_COINS
            if (isLit(at)) coins += LIGHT_COINS
            if (change(current) { copy(square = at, coins = coins) }.copy(left = steps).stops || rides) break
        }
        if (path.isEmpty()) return if (steps > 0) copy(phase = Phase.FORK) else land(random)
        val walked = (listOf(side.square) + path).zipWithNext().count { (from, to) -> map.ride(from, to) == null }
        return change(current) { copy(steps = this.steps + walked) }.copy(phase = Phase.MOVE, path = path, left = steps, moves = moves + 1)
    }

    /** Va de un tirón a [spot], sin gastar pasos ni pasar por lo que haya en medio. */
    internal fun leapTo(spot: Int) = copy(phase = Phase.MOVE, asking = null, path = listOf(spot), leap = true, moves = moves + 1)

    /** Si en la casilla en la que se está hay algo que decidir o que ver. */
    private val stops get() = question() != null || land == Land.COCA && board[side.square] == Tile.PLACE

    private fun arrive(random: Random): Esmorga {
        // Si se ha tirado el dado en un cruce, primero gira el dado y después se elige camino.
        if (path.isEmpty()) return copy(rolling = false, leap = false).resume(random)
        var game = change(current) { copy(square = path.last()) }.copy(path = emptyList(), rolling = false, leap = false)
        for (passed in path) {
            if (passed == EsmorgaMap.START && !leap) game = game.change(current) { earn(START_PASS_COINS) }.note(Phrase.START, amount = START_PASS_COINS)
            if (isLit(passed)) game = game.change(current) { earn(LIGHT_COINS) }
            if (passed in stars && game.side.coins < starPrice(passed)) game = game.note(Phrase.POOR, amount = starPrice(passed))
            val trap = game.traps.find { it.spot == passed && it.side in rivals } ?: continue
            val paid = TRAP_COINS.coerceAtMost(game.side.coins)
            game = game.copy(traps = game.traps - trap).attack(current, bag = true) { pay(current, trap.side, TRAP_COINS).note(Phrase.TRAPPED, listOf(trap.side), paid) }
        }
        val lit = path.count(::isLit)
        if (lit > 0) game = game.note(Phrase.LIT, amount = lit * LIGHT_COINS)
        game = game.passCoca()
        // Tras pincharse con un toxo puede que ya no llegue el dinero.
        val question = game.question() ?: return game.resume(random)
        val shop = if (question == Asking.SHOP) Item.entries.shuffled(random).take(SHOP_ITEMS).sortedBy { it.price } else emptyList()
        return game.copy(phase = Phase.ASK, asking = question, shop = shop)
    }

    /** Ya se ha decidido lo que había que decidir en esta casilla. */
    internal fun resume(random: Random): Esmorga = copy(asking = null, shop = emptyList()).let { if (left > 0) it.advance(random) else it.land(random) }

    /** Se para aquí, aunque le sobren pasos. */
    internal fun plant(random: Random) = copy(asking = null, left = 0).land(random, spare = left)

    private fun choosePath(action: JSONObject, random: Random): Esmorga {
        val next = routes.getOrNull(action.optInt("path", -1)) ?: return this
        val toll = map.toll(side.square, next)
        if (toll > side.coins) return this
        val paid = if (toll > 0) change(current) { earn(-toll) }.note(if (map.ride(side.square, next)!!.sled) Phrase.SLED else Phrase.BOAT, amount = toll) else this
        return paid.advance(random, next)
    }

    /** Responde a la pregunta de [asking] con la opción [pick]. */
    private fun answer(pick: Int, target: Int, random: Random): Esmorga {
        val option = ask.options.getOrNull(pick)?.takeIf { it.enabled && (it.rivals.isEmpty() || target in it.rivals) } ?: return this
        if (option.line == Phrase.LEAVE) return resume(random)
        val paid = change(current) { earn(-option.price) }
        return when (asking!!) {
            Asking.STAR -> paid.change(current) { copy(stars = stars + 1) }.moveStar(side.square, random).show(Phrase.STAR)
            Asking.SHOP -> paid.change(current) { copy(items = items + option.item!!) }.resume(random)
            else -> paid.settle(option, target, random)
        }
    }

    /** La vieira de [taken] sale en otro sitio: ni justo delante de quien tiene el turno ni pegada a otra. La de la cumbre nunca se mueve. */
    private fun moveStar(taken: Int, random: Random) =
        if (board[taken] == Tile.PLACE) this else copy(stars = stars - taken).let { it.copy(stars = it.stars + it.freeStar(random, not = taken)) }

    private fun freeStar(random: Random, not: Int = -1): Int {
        val free = map.starSpots - stars.toSet() - not
        return (free.filter { spot -> map.way(side.square, listOf(spot)).size > 3 && stars.none { minOf(map.way(it, listOf(spot)).size, map.way(spot, listOf(it)).size) < STAR_GAP } }.ifEmpty { free }).random(random)
    }

    internal fun addStar(random: Random) = copy(stars = stars + freeStar(random))

    /** Cae en la casilla en la que está. [spare] son los pasos que le sobraban si ha decidido plantarse. */
    private fun land(random: Random, spare: Int = 0): Esmorga {
        // En la última ronda ya no hay turnos para usar un objeto, y con las manos llenas no cabe: el regalo son castañas.
        val tile = board[side.square].let { if (it == Tile.GIFT && (isLastRound || side.items.size >= MAX_ITEMS)) Tile.COINS else it }
        val landed = copy(phase = Phase.LAND, tile = tile, surprise = null, rival = -1, gains = emptyList(), hit = false)
        return when (tile) {
            Tile.COINS -> landed.change(current) { earn(tileCoins) }
            Tile.LOSE -> landed.change(current) { earn(-tileCoins) }.drop(tileCoins.coerceAtMost(side.coins))
            Tile.GIFT -> landed.change(current) { copy(items = items + Item.entries.random(random)) }
            Tile.SURPRISE -> landed.surprised(Surprise.entries.random(random))
            Tile.CHEST -> if (chest) landed.change(current) { earn(CHEST_COINS) }.copy(chest = false).note(Phrase.CHEST, amount = CHEST_COINS) else landed
            Tile.PLACE -> landed.settleIn(spare)
            else -> landed
        }
    }

    fun surprised(surprise: Surprise): Esmorga {
        val base = copy(surprise = surprise)
        return when (surprise) {
            Surprise.RAIN -> base.changeAll(heads) { earn(TILE_COINS) }
            Surprise.TAX -> rivalHeads.maxBy { sides[it].coins }.let { base.copy(rival = it).pay(it, current, TILE_COINS) }
            Surprise.TRACTOR -> base.drive()
        }
    }

    /**
     * Lo que gana cada persona según los puntos que ha hecho en el minijuego: 5 quien quede primero, y si empatan, todos ellos. Con cinco
     * personas, el segundo gana 1, y con nueve, el segundo 2 y el tercero 1. [lead] es quien da las pistas en los juegos en los que juegan
     * todos con una misma persona: no compite con los demás, sino que gana lo que haya hecho, hasta 5.
     */
    private fun prizesFor(scores: List<Int>, lead: Int): List<Int> {
        if (game in PaidGames) return scores
        // En La bomba, si a los dos les explota una vez, empatan a cero y ganan los dos.
        val points = if (game == Game.BOMBA) scores.map { it + 1 } else scores
        val rivals = points.filterIndexed { player, _ -> player != lead }
        return points.mapIndexed { player, it ->
            val place = rivals.count { other -> other > it }
            when {
                it <= 0 -> 0
                player == lead -> it.coerceAtMost(PRIZE)
                place == 0 -> PRIZE
                place == 1 && points.size >= SOME_SIDES -> if (points.size >= MOST_SIDES) 2 else 1
                place == 2 && points.size >= MOST_SIDES -> 1
                else -> 0
            }
        }
    }

    /** Termina el minijuego. [coins] son los puntos que ha hecho cada persona, y [lead], quien da las pistas, si hay alguien. */
    fun finishGame(coins: List<Int>, lead: Int = -1): Esmorga {
        if (phase != Phase.MINI) return this
        val prizes = prizesFor(coins, lead)
        // Por equipos se compara la media, para que dé igual cuántos sean, y el que gana se lleva el premio. Si empatan, lo reparten.
        val scores = sides.indices.map { side -> mates(side).map { (if (teams) coins else prizes)[sides[it].player] }.average() }
        val best = scores.max()
        // En La bomba no cobrar es perder, así que también vale empatar a cero.
        val pays = best > 0 || teams && game == Game.BOMBA
        val winners = heads.filter { pays && scores[it] == best }
        val gains = sides.indices.map { side ->
            if (!teams) scores[side].toInt() * factor else if (pays && scores[side] == best) TEAM_PRIZE * factor / winners.size else 0
        }
        return reward(gains).changeAll(if (winners.size < heads.size) winners else emptyList()) { copy(wins = wins + 1) }
    }

    /** Sin [rivalWins], nadie ha llegado a jugarlo. */
    fun finishDuel(rivalWins: Boolean?): Esmorga {
        if (phase != Phase.DUEL) return this
        if (rivalWins == null) return reward(sides.map { 0 })
        val (winner, loser) = (if (rivalWins) rival to current else current to rival).let { (winner, loser) -> mates(winner) to mates(loser) }
        val bet = DUEL_COINS.coerceAtMost(sides[loser.first()].coins)
        // Si quien pierde no tiene nada, el premio lo pone la banca.
        return reward(sides.indices.map { if (it in winner) bet.coerceAtLeast(TILE_COINS) else if (it in loser) -bet else 0 })
    }

    /** Fallar la pregunta no quita nada. */
    fun finishQuiz(hit: Boolean): Esmorga {
        if (phase != Phase.QUIZ) return this
        return change(current) { if (hit) earn(QUIZ_PRIZE) else this }.copy(phase = Phase.REWARD, hit = hit)
    }

    /** [gains] es lo que cobra o pierde la bolsa de cada ficha. */
    private fun reward(gains: List<Int>) = heads.fold(copy(phase = Phase.REWARD, gains = gains)) { game, it -> game.change(it) { earn(gains[it]) } }

    private fun fresh() = copy(phase = Phase.TURN, dice = emptyList(), left = 0, path = emptyList(), used = false, once = false, notes = emptyList(), surprise = null, rival = -1)

    private fun endTurn(games: List<Game>, random: Random): Esmorga {
        val next = fresh()
        if ((turn + 1) % sides.size != 0) return next.copy(turn = turn + 1, current = sideAt(turn + 1))
        // Elige el juego quien va último, para que pueda remontar. El de la ronda anterior no se repite si hay más.
        val pool = games.filter { it != game || games.size < 3 }
        return next.copy(phase = Phase.GAME, current = speaker(lasts(1).single()), tile = null, game = null, choices = pool.shuffled(random).take(2))
    }

    private fun endRound(random: Random): Esmorga {
        val next = fresh().copy(choices = emptyList())
        if (isLastRound) return next.award(if (bonus) Bonus.entries.filter { winnersOf(it).isNotEmpty() } else emptyList())
        val changed = next.roundPasses(random).copy(turn = turn + 1, current = sideAt(turn + 1), moved = false, chest = true).let {
            if (it.isLastRound) it.note(Phrase.LAST_ROUND).addStar(random) else it
        }
        return if (changed.notes.isEmpty()) changed.helped() else changed.copy(phase = Phase.EVENT, moves = moves + 1)
    }

    /** Lo que recibe al empezar cada ronda un equipo con menos gente que otro, porque también tira menos veces. */
    fun helpFor(side: Int): Int {
        val most = heads.maxOf { mates(it).size }
        return (HELP_COINS * (most - mates(side).size) + most / 2) / most
    }

    internal fun helped() = heads.filter { helpFor(it) > 0 }.fold(this) { game, it -> game.change(it) { earn(helpFor(it)) }.note(Phrase.FEWER, listOf(it), helpFor(it)) }

    /** Reparte el primero de los premios finales que quedan en [left], que es el que se enseña. */
    private fun award(left: List<Bonus>): Esmorga {
        val winners = left.firstOrNull()?.let(::winnersOf).orEmpty()
        return copy(
            bonuses = left,
            phase = if (left.isEmpty()) Phase.END else Phase.BONUS,
        ).changeAll(winners) { copy(stars = stars + 1) }
    }

    private companion object {
        /** Con las vacas delante, el dado es mucho más pequeño. */
        const val COW_FACES = 3

        /** A cuántos pasos, como poco, sale una vieira de otra. */
        const val STAR_GAP = 5

        /** Con cuánto se compensa a los equipos pequeños. Sale de simular miles de partidas de 3 contra 2 y de 4 contra 3. */
        const val HELP_COINS = 16
        val standing: Comparator<Side> = compareBy({ it.stars }, { it.coins })
    }
}

internal fun Side.earn(amount: Int) = copy(coins = (coins + amount).coerceAtLeast(0))

/** Reparte a las personas en [teams] equipos según el orden en que se sientan. */
fun esmorgaTeamsOf(players: Int, teams: Int): List<List<Int>> = List(teams) { team -> (0 until players).filter { it % teams == team } }

/** Las fichas en el orden en que juegan: al azar o, por equipos, alternándolos todo lo que se pueda. */
private fun seated(players: Int, teams: Int, random: Random): List<Side> {
    if (teams < 2) return List(players) { Side(it) }.shuffled(random)
    return esmorgaTeamsOf(players, teams).mapIndexed { team, members -> members.shuffled(random).map { Side(it, team = team) } }.shuffled(random)
        .flatMap { members -> members.mapIndexed { i, it -> (i + 0.5f) / members.size to it } }.sortedBy { it.first }.map { it.second }
}

fun startEsmorga(names: List<String>, options: EsmorgaOptions, random: Random = Random): Esmorga {
    val land = options.land ?: Land.entries.random(random)
    val start = Esmorga(names, seated(names.size, options.teams, random), land, land.map.board(random), options.rounds, options.bonus, stars = emptyList()).settled(random)
    return (start.stars.size until if (start.sides.size < MANY_SIDES) STARS else STARS + 1).fold(start) { game, _ -> game.addStar(random) }.helped()
}

fun Esmorga.toJson(): JSONObject = JSONObject()
    .put("names", JSONArray(names)).put("rounds", rounds).put("bonus", bonus).put("stars", JSONArray(stars)).put("land", land.name).put("level", level).put("pots", JSONArray(pots))
    .put("moved", moved).put("chest", chest).put("turn", turn).put("current", current).put("upcoming", JSONArray(upcoming)).put("phase", phase.name).put("dice", JSONArray(dice)).put("left", left).put("path", JSONArray(path))
    .put("rolling", rolling).put("leap", leap).put("moves", moves).put("used", used).put("once", once).put("asking", asking?.name.orEmpty()).put("shop", JSONArray(shop.map { it.name }))
    .put("traps", JSONArray(traps.map { JSONObject().put("spot", it.spot).put("side", it.side) }))
    .put("notes", JSONArray(notes.map { JSONObject().put("line", it.line.name).put("who", JSONArray(it.who)).put("amount", it.amount) }))
    .put("tile", tile?.name.orEmpty()).put("choices", JSONArray(choices.map { it.name })).put("game", game?.name.orEmpty()).put("surprise", surprise?.name.orEmpty())
    .put("rival", rival).put("gains", JSONArray(gains)).put("hit", hit).put("played", played).put("bonuses", JSONArray(bonuses.map { it.name }))
    .put("board", JSONArray(board.map { it.name }))
    .put(
        "sides",
        JSONArray(
            sides.map {
                JSONObject().put("player", it.player).put("team", it.team).put("coins", it.coins).put("stars", it.stars).put("square", it.square)
                    .put("items", JSONArray(it.items.map(Item::name))).put("wins", it.wins).put("steps", it.steps).put("limit", it.limit)
            },
        ),
    )

fun esmorgaFromJson(json: JSONObject) = Esmorga(
    names = json.getJSONArray("names").strings(),
    sides = json.getJSONArray("sides").objects().map {
        Side(
            it.getInt("player"),
            it.getInt("coins"),
            it.getInt("stars"),
            it.getInt("square"),
            it.getJSONArray("items").strings().map(Item::valueOf),
            it.getInt("wins"),
            it.getInt("steps"),
            it.getInt("limit"),
            it.getInt("team"),
        )
    },
    land = Land.valueOf(json.getString("land")),
    board = json.getJSONArray("board").strings().map(Tile::valueOf),
    rounds = json.getInt("rounds"),
    bonus = json.getBoolean("bonus"),
    stars = json.getJSONArray("stars").ints(),
    level = json.getInt("level"),
    pots = json.getJSONArray("pots").ints(),
    moved = json.getBoolean("moved"),
    chest = json.getBoolean("chest"),
    turn = json.getInt("turn"),
    current = json.getInt("current"),
    phase = Esmorga.Phase.valueOf(json.getString("phase")),
    dice = json.getJSONArray("dice").ints(),
    left = json.getInt("left"),
    path = json.getJSONArray("path").ints(),
    rolling = json.getBoolean("rolling"),
    leap = json.getBoolean("leap"),
    moves = json.getInt("moves"),
    used = json.getBoolean("used"),
    once = json.getBoolean("once"),
    asking = named<Asking>(json.getString("asking")),
    shop = json.getJSONArray("shop").strings().map(Item::valueOf),
    traps = json.getJSONArray("traps").objects().map { Trap(it.getInt("spot"), it.getInt("side")) },
    notes = json.getJSONArray("notes").objects().map { Note(Phrase.valueOf(it.getString("line")), it.getJSONArray("who").ints(), it.getInt("amount")) },
    tile = named<Tile>(json.getString("tile")),
    choices = json.getJSONArray("choices").strings().map(Game::valueOf),
    game = named<Game>(json.getString("game")),
    surprise = named<Surprise>(json.getString("surprise")),
    rival = json.getInt("rival"),
    gains = json.getJSONArray("gains").ints(),
    hit = json.getBoolean("hit"),
    played = json.getInt("played"),
    bonuses = json.getJSONArray("bonuses").strings().map(Bonus::valueOf),
)

private inline fun <reified T : Enum<T>> named(name: String): T? = enumValues<T>().find { it.name == name }
