package io.github.igonro.troulagames

import androidx.annotation.StringRes
import kotlin.random.Random

// Lo que hace distinto a cada mapa del Modo Esmorga: sus casillas propias, el trato de su personaje y lo que pasa al acabar la ronda.

private const val BATEA_GROWTH = 2
private const val BATEA_START = 4
private const val BATEA_LIMIT = 10
private const val TIDE_COINS = 5
private const val RIVER_STEPS = 3
private const val FLOOD_COINS = 5

/** Con el embalse en este nivel al acabar la ronda, el agua baja por el cañón. */
const val FLOOD_LEVEL = 4
private const val BURATO_START = 6
private const val BURATO_LIMIT = 22
private const val BURATO_NEEDS = 5
private const val BURATO_FINE = 4
private const val CATCH_STEPS = 6
private const val CATCH_STEPS_FEW = 8
private const val FIRE_COINS = 2
private const val FIRE_STEPS = 3

/** Lo que anda la Santa Compaña cada ronda. Nunca se sabe cuánto, así que hay peligro hasta donde más lejos puede llegar. */
private val GhostSteps = 3..7
private const val GHOST_COINS = 3
private const val POOL_COINS = 2
private const val POOL_LIMIT = 8
private const val COCA_COINS = 4
private const val COCA_START = 12
private const val COCA_GROWTH = 2
private const val COCA_LIMIT = 24

/** Lo que deja O Apalpador como mucho. */
private const val APALPADOR_COINS = 3
private const val CAPES = 3

private const val MEIGA_COINS = 7
private const val MEIGA_STAR_PRICE = 20
private const val WOLF_STEPS = 5
private const val BULL_STEPS = 5
private const val PUSH_STEPS = 4
private const val RUN_STEPS = 3
private const val LUPA_LEVELS = 2
private const val GRANDMA_COINS = 4
private const val GRANDMA_FACES = 5

/** Todo lo que se cuenta en el mapa. El primer hueco son las fichas de las que habla; el segundo y el tercero, castañas o pasos. */
enum class Phrase(@param:StringRes val text: Int) {
    // Lo que pasa en un turno.
    START(R.string.event_start),
    LIT(R.string.event_lit),
    BOAT(R.string.event_boat),
    SLED(R.string.event_sled),
    STAR(R.string.event_star),
    POOR(R.string.event_poor),
    TRAPPED(R.string.event_trapped),
    TRAP_SET(R.string.event_trap_set),
    SHIELDED(R.string.event_shielded),
    ROBBED(R.string.event_robbed),
    STAR_STOLEN(R.string.event_star_stolen),
    COWS(R.string.event_cows),
    TRACTOR(R.string.event_tractor),
    PEPPER_MILD(R.string.event_pepper_mild),
    PEPPER_HOT(R.string.event_pepper_hot),
    CHEST(R.string.event_chest),
    BATEA(R.string.event_batea),
    POOL(R.string.event_pool),
    BURATO_FALL(R.string.event_burato_fall),
    BURATO_HALF(R.string.event_burato_half),
    BURATO_ALL(R.string.event_burato_all),
    BURATO_FAIL(R.string.event_burato_fail),
    CAUGHT(R.string.event_caught),
    WARMED(R.string.event_warmed),
    JUMPED(R.string.event_jumped),
    LEVEL_UP(R.string.event_level_up),
    LEVEL_DOWN(R.string.event_level_down),
    COCA_TOLL(R.string.event_coca_toll),
    COCA_CHEST(R.string.event_coca_chest),
    TO_BEACH(R.string.event_to_beach),
    TO_RIVER(R.string.event_to_river),
    CROSSED(R.string.event_crossed),
    HOWLED(R.string.event_howled),
    RAMMED(R.string.event_rammed),
    PUSHED(R.string.event_pushed),
    RAN(R.string.event_ran),
    BLESSED(R.string.event_blessed),
    FED(R.string.event_fed),
    FEWER(R.string.event_fewer),

    // Lo que hace el mapa al acabar la ronda.
    TIDE(R.string.round_tide),
    TIDE_EMPTY(R.string.round_tide_empty),
    RIVER(R.string.round_river),
    FLOOD(R.string.round_flood),
    FLOOD_EMPTY(R.string.round_flood_empty),
    GHOSTS(R.string.round_ghosts),
    GHOSTS_EMPTY(R.string.round_ghosts_empty),
    COCA_WAKES(R.string.round_coca_wakes),
    COCA_SLEEPS(R.string.round_coca_sleeps),
    APALPADOR(R.string.round_apalpador),
    LAST_ROUND(R.string.round_last),

    // Cómo está el mapa.
    CAPE_0(R.string.cape_vilan),
    CAPE_1(R.string.cape_muxia),
    CAPE_2(R.string.cape_fisterra),
    LEVEL(R.string.status_level),
    LEVEL_FULL(R.string.status_level_full),
    BURATO(R.string.status_burato),
    COCA_AWAKE(R.string.status_coca_awake),
    COCA_ASLEEP(R.string.status_coca_asleep),

    // Lo que se puede contestar.
    BUY_STAR(R.string.pick_star),
    LEAVE(R.string.pick_leave),
    PLANT(R.string.pick_plant),
    HALF(R.string.pick_half),
    ALL(R.string.pick_all),
    RAISE(R.string.pick_raise),
    LOWER(R.string.pick_lower),
    WARM(R.string.pick_warm),
    JUMP(R.string.pick_jump),
    CATCH(R.string.pick_catch),
    CURSE(R.string.pick_curse),
    CURSE_STAR(R.string.pick_curse_star),
    BEACH(R.string.pick_beach),
    CROSS_SEA(R.string.pick_cross_sea),
    RIVER_PUSH(R.string.pick_river),
    HOWL(R.string.pick_howl),
    RAM(R.string.pick_ram),
    PUSH(R.string.pick_push),
    RUN(R.string.pick_run),
    NEXT_FIRE(R.string.pick_next_fire),
    NEXT_CROSS(R.string.pick_next_cross),
    FOLLOW_LIGHT(R.string.pick_follow_light),
    EAT(R.string.pick_eat),
}

/** Lo que es cosa de la bolsa: por equipos, se dice el nombre del equipo y no el de la persona. */
val BagPhrases = setOf(Phrase.ROBBED, Phrase.STAR_STOLEN, Phrase.APALPADOR, Phrase.FEWER, Phrase.CURSE, Phrase.CURSE_STAR)

private val Capes = listOf(Phrase.CAPE_0, Phrase.CAPE_1, Phrase.CAPE_2)

/** Sobre qué se pregunta. */
enum class Asking { STAR, SHOP, DEAL, CHEST, BATEA, POOL, BURATO, LEVER, CROSS, FIRE, CATCH }

/** Algo que se puede contestar. Con [rivals], hay que decir además a quién. */
class Option(
    val line: Phrase,
    val icon: String = "",
    val price: Int = 0,
    val amount: Int = 0,
    val who: List<Int> = emptyList(),
    val enabled: Boolean = true,
    val rivals: List<Int> = emptyList(),
    /** En el furancho, lo que se compra. */
    val item: Item? = null,
)

/** Lo que se pregunta a quien juega. La última opción es siempre seguir sin más o, si no hay otra cosa, la más prudente. */
class Ask(@param:StringRes val title: Int, @param:StringRes val text: Int, val options: List<Option>, val amount: Int = 0, val more: Int = 0, val who: List<Int> = emptyList())

private val Leave = Option(Phrase.LEAVE, "ui.seguir")

/** Lo que cuesta la vieira que hay en [spot]. */
fun Esmorga.starPrice(spot: Int) = if (land == Land.ANCARES && board[spot] == Tile.PLACE || isLit(spot)) CHEAP_STAR_PRICE else STAR_PRICE

/** Si en [spot] las castañas valen el doble. */
internal fun Esmorga.isRich(spot: Int) = when (land) {
    Land.CATEDRAIS -> map.spots[spot].zone == "praia"
    Land.COSTADAMORTE -> isLit(spot)
    else -> false
}

/** Si a [spot] le da la luz del faro. */
internal fun Esmorga.isLit(spot: Int) = land == Land.COSTADAMORTE && map.spots[spot].zone == "cabo$level"

/** El dibujo de cada casilla. */
val Esmorga.signs
    get() = board.mapIndexed { spot, tile ->
        when {
            tile == Tile.PLACE -> land.sign
            tile == Tile.COINS && isRich(spot) -> if (land == Land.CATEDRAIS) "concha" else "faro"
            else -> tile.name
        }
    }

/** Rondas al final de las cuales sube la marea y pasa O Apalpador. */
private fun Esmorga.isBig(round: Int) = round % (if (rounds < 6) 2 else 3) == 0
private val Esmorga.isBigRound get() = isBig(round)

/** Rondas en las que sube la marea. Solo se dicen al empezar: después, hay que acordarse. */
val Esmorga.tides get() = if (land == Land.CATEDRAIS) (1..<rounds).filter(::isBig) else emptyList()

private val Esmorga.pot get() = pots.getOrElse(map.places.indexOf(side.square)) { 0 }
private fun Esmorga.fill(spot: Int, amount: Int, limit: Int) = copy(pots = pots.mapIndexed { i, it -> if (map.places[i] == spot) (it + amount).coerceIn(0, limit) else it })

/** El rival que va justo delante, si se le puede alcanzar en una choca. */
private val Esmorga.nextAhead: Int?
    get() {
        val reach = if (sides.size <= 3) CATCH_STEPS_FEW else CATCH_STEPS
        return rivals.filter { sides[it].square != side.square }.map { it to map.way(side.square, listOf(sides[it].square)).size }.filter { it.second in 1..reach }.minByOrNull { it.second }?.first
    }

/** Si la Santa Compaña puede llegar a donde está quien juega. */
private val Esmorga.isHaunted get() = side.square in map.ahead(level, GhostSteps.last)

/** Lo que hay que preguntar en la casilla en la que se está, si es que algo. */
internal fun Esmorga.question(): Asking? {
    val spot = side.square
    return when {
        spot in stars -> Asking.STAR.takeIf { side.coins >= starPrice(spot) }
        // En la última ronda ya no se podrían usar los objetos.
        board[spot] == Tile.SHOP -> Asking.SHOP.takeIf { !isLastRound && side.items.size < MAX_ITEMS && side.coins >= Item.entries.minOf { it.price } }
        board[spot] == Tile.DEAL -> Asking.DEAL.takeIf { deals().any { it.enabled } }
        board[spot] == Tile.CHEST -> Asking.CHEST.takeIf { chest && left > 0 }
        board[spot] == Tile.PLACE -> when (land) {
            Land.AROUSA -> Asking.BATEA.takeIf { left > 0 && pot > 0 }
            Land.TERMAS -> Asking.POOL.takeIf { left > 0 }
            Land.BURATO -> Asking.BURATO.takeIf { pot > 0 }
            Land.EZARO -> Asking.LEVER.takeIf { !moved }
            Land.TEIXIDO -> Asking.CROSS.takeIf { left > 0 && isHaunted }
            Land.RIAZOR -> Asking.FIRE.takeIf { !once }
            Land.LAZA -> Asking.CATCH.takeIf { !once && nextAhead != null }
            else -> null
        }
        else -> null
    }
}

/** La pregunta de [Esmorga.asking], con todo lo que se puede contestar. */
val Esmorga.ask: Ask
    get() {
        val place = land.place
        return when (asking!!) {
            Asking.STAR -> starPrice(side.square).let { Ask(R.string.esmorga_star_here, R.string.ask_star, listOf(Option(Phrase.BUY_STAR, "ui.vieira", it), Leave), it, side.coins) }
            Asking.SHOP -> Ask(Tile.SHOP.title, R.string.ask_shop, shop.map { Option(Phrase.BUY_STAR, it.icon, it.price, enabled = it.price <= side.coins, item = it) } + Leave, side.coins)
            Asking.DEAL -> Ask(land.deal!!.title, land.deal.help, deals() + Leave, side.coins)
            Asking.CHEST -> Ask(Tile.CHEST.title, R.string.ask_chest, listOf(Option(Phrase.PLANT, "ui.plantarse", amount = CHEST_COINS), Leave), CHEST_COINS, left)
            Asking.BATEA -> Ask(place, R.string.ask_batea, listOf(Option(Phrase.PLANT, "ui.plantarse", amount = pot), Leave), pot, left)
            Asking.POOL -> Ask(place, R.string.ask_pool, listOf(Option(Phrase.PLANT, "ui.plantarse", amount = poolCoins(left)), Leave), poolCoins(left), left)
            Asking.BURATO -> Ask(place, R.string.ask_burato, listOf(Option(Phrase.HALF, "ui.castana", amount = (pot + 1) / 2), Option(Phrase.ALL, "ui.dado", amount = pot), Leave), pot, BURATO_NEEDS)
            Asking.LEVER -> Ask(place, R.string.ask_lever, listOf(Option(Phrase.RAISE, "ui.ruta.agua", amount = 1, enabled = level < FLOOD_LEVEL), Option(Phrase.LOWER, "ui.ruta.agua", amount = 1, enabled = level > 0), Leave), level, FLOOD_LEVEL)
            Asking.CROSS -> Ask(place, R.string.ask_cross, listOf(Option(Phrase.PLANT, "ui.plantarse"), Leave), GHOST_COINS, left)
            // Calentarse siempre viene bien, así que no hace falta otra salida.
            Asking.FIRE -> Ask(place, R.string.ask_fire, listOf(Option(Phrase.JUMP, "ui.salto", FIRE_COINS, FIRE_STEPS, enabled = side.coins >= FIRE_COINS), Option(Phrase.WARM, "ui.castana", amount = FIRE_COINS)))
            Asking.CATCH -> listOf(nextAhead!!).let { Ask(place, R.string.ask_catch, listOf(Option(Phrase.CATCH, "ui.seguir", who = it), Leave), who = it) }
        }
    }

private fun poolCoins(spare: Int) = (spare.coerceAtLeast(1) * POOL_COINS).coerceAtMost(POOL_LIMIT)

/** Lo que ofrece el personaje del mapa. */
private fun Esmorga.deals(): List<Option> {
    val deal = land.deal ?: return emptyList()
    val price = deal.price
    fun option(line: Phrase, icon: String = deal.sprite, amount: Int = 0, enabled: Boolean = true) = Option(line, icon, price, amount, enabled = enabled && side.coins >= price)
    fun against(line: Phrase, targets: List<Int>, price: Int = deal.price, icon: String = deal.sprite, amount: Int = 0) =
        Option(line, icon, price, amount, enabled = side.coins >= price && targets.isNotEmpty(), rivals = targets)
    return when (deal) {
        Deal.MEIGA -> listOf(
            against(Phrase.CURSE, rivalHeads.filter { sides[it].coins > 0 }, icon = "ui.castana", amount = MEIGA_COINS),
            against(Phrase.CURSE_STAR, rivalHeads.filter { sides[it].stars > 0 }, MEIGA_STAR_PRICE, "ui.vieira"),
        )
        Deal.MARUXAINA -> listOf(against(Phrase.BEACH, rivals.filter { map.spots[sides[it].square].zone != "praia" }, amount = TIDE_COINS))
        Deal.MARISCADORA -> listOf(option(Phrase.CROSS_SEA, "ui.barco"))
        Deal.FARERO -> listOf(option(Phrase.FOLLOW_LIGHT))
        Deal.XACIA -> listOf(against(Phrase.RIVER_PUSH, rivals.filter { map.spots[sides[it].square].zone != "rio" }))
        Deal.LOBISHOME -> listOf(option(Phrase.HOWL, amount = WOLF_STEPS))
        Deal.LUPA -> listOf(option(Phrase.RAISE, "ui.ruta.agua", LUPA_LEVELS, !moved && level < FLOOD_LEVEL), option(Phrase.LOWER, "ui.ruta.agua", LUPA_LEVELS, !moved && level > 0))
        Deal.TOURO -> listOf(against(Phrase.RAM, rivals.filter { sides[it].square != EsmorgaMap.START }, amount = BULL_STEPS))
        Deal.PELIQUEIRO -> listOf(option(Phrase.RUN, amount = RUN_STEPS), against(Phrase.PUSH, rivals, amount = PUSH_STEPS))
        Deal.SARDINERA -> listOf(option(Phrase.NEXT_FIRE, "map.hoguera.1", enabled = !once))
        Deal.ROMEIRA -> listOf(option(Phrase.NEXT_CROSS))
        Deal.AVOA -> listOf(option(Phrase.EAT, "ui.castana", GRANDMA_COINS, enabled = side.limit == 0))
    }
}

/** A qué casilla lleva de un tirón lo que se elige, si es que lleva a alguna. */
private fun Esmorga.goalOf(option: Option): Int? = when (option.line) {
    Phrase.CROSS_SEA -> map.farthest(side.square, map.zone("muelle"))
    Phrase.NEXT_CROSS, Phrase.NEXT_FIRE -> map.way(side.square, map.places).last()
    Phrase.FOLLOW_LIGHT -> map.way(side.square, map.zone("cabo$level")).last()
    Phrase.CATCH -> sides[option.who.single()].square
    else -> null
}

/** Dónde se puede caer con cada respuesta, si alguna lleva a otro sitio o da más pasos. Las que no cambian nada, como seguir, también se cuentan, para comparar. */
internal fun Esmorga.askLandings(): List<List<Int>> {
    val options = ask.options
    fun extra(option: Option) = if (option.line in setOf(Phrase.HOWL, Phrase.RUN, Phrase.JUMP)) option.amount else 0
    if (options.none { goalOf(it) != null || extra(it) > 0 }) return emptyList()
    return options.map { if (it.rivals.isEmpty()) map.reach(goalOf(it) ?: side.square, left + extra(it)) else emptyList() }
}

private fun Esmorga.shove(target: Int, spot: Int, line: Phrase, amount: Int = 0) = attack(target) { change(target) { copy(square = spot) }.note(line, listOf(target), amount) }
private fun Esmorga.water(by: Int) = copy(level = (level + by).coerceIn(0, FLOOD_LEVEL), moved = true).note(if (by > 0) Phrase.LEVEL_UP else Phrase.LEVEL_DOWN)

/** Hace lo que se ha elegido, que ya está pagado, y sigue el turno. */
internal fun Esmorga.settle(option: Option, target: Int, random: Random): Esmorga {
    val here = side.square
    return when (option.line) {
        Phrase.PLANT -> plant(random)
        Phrase.CURSE -> attack(target, bag = true) { pay(target, current, MEIGA_COINS).note(Phrase.ROBBED, listOf(target), MEIGA_COINS.coerceAtMost(sides[target].coins)) }.resume(random)
        Phrase.CURSE_STAR -> attack(target, bag = true) { change(target) { copy(stars = stars - 1) }.change(current) { copy(stars = stars + 1) }.show(Phrase.STAR_STOLEN, listOf(target)) }
            // Con una ristra de ajos no hay nada que celebrar.
            .let { if (it.phase == Esmorga.Phase.PRIZE) it else it.resume(random) }
        Phrase.BEACH -> shove(target, map.beside(sides[target].square, map.zone("praia")), Phrase.TO_BEACH).resume(random)
        Phrase.RIVER_PUSH -> shove(target, map.beside(sides[target].square, map.zone("rio")), Phrase.TO_RIVER).resume(random)
        Phrase.RAM -> shove(target, map.back(sides[target].square, BULL_STEPS), Phrase.RAMMED, BULL_STEPS).resume(random)
        Phrase.PUSH -> shove(target, map.ahead(sides[target].square, PUSH_STEPS).last(), Phrase.PUSHED, PUSH_STEPS).resume(random)
        Phrase.CROSS_SEA -> note(Phrase.CROSSED).leapTo(goalOf(option)!!)
        Phrase.NEXT_CROSS -> note(Phrase.BLESSED).leapTo(goalOf(option)!!)
        Phrase.NEXT_FIRE, Phrase.FOLLOW_LIGHT -> leapTo(goalOf(option)!!)
        Phrase.HOWL -> copy(left = left + WOLF_STEPS).note(Phrase.HOWLED, amount = WOLF_STEPS).resume(random)
        Phrase.RUN -> copy(left = left + RUN_STEPS).note(Phrase.RAN, amount = RUN_STEPS).resume(random)
        Phrase.RAISE -> water(option.amount).resume(random)
        Phrase.LOWER -> water(-option.amount).resume(random)
        Phrase.EAT -> change(current) { earn(GRANDMA_COINS).copy(limit = GRANDMA_FACES) }.note(Phrase.FED, amount = GRANDMA_COINS).resume(random)
        Phrase.WARM -> change(current) { earn(FIRE_COINS) }.copy(once = true).note(Phrase.WARMED, amount = FIRE_COINS).resume(random)
        Phrase.JUMP -> copy(left = left + FIRE_STEPS, once = true).note(Phrase.JUMPED, amount = FIRE_STEPS).resume(random)
        Phrase.CATCH -> option.who.single().let { copy(once = true).note(Phrase.CAUGHT, listOf(it)).leapTo(goalOf(option)!!) }
        Phrase.HALF -> change(current) { earn(option.amount) }.fill(here, -option.amount, BURATO_LIMIT).note(Phrase.BURATO_HALF, amount = option.amount).resume(random)
        Phrase.ALL -> if (DieFaces.random(random) >= BURATO_NEEDS) {
            change(current) { earn(pot) }.fill(here, -pot, BURATO_LIMIT).note(Phrase.BURATO_ALL, amount = pot).resume(random)
        } else {
            val fine = BURATO_FINE.coerceAtMost(side.coins)
            change(current) { earn(-fine) }.fill(here, fine, BURATO_LIMIT).note(Phrase.BURATO_FAIL, amount = fine).resume(random)
        }
        else -> resume(random)
    }
}

/** Cae en una casilla propia del mapa, o se planta en ella cuando le sobraban [spare] pasos. */
internal fun Esmorga.settleIn(spare: Int): Esmorga = when (land) {
    Land.AROUSA -> if (pot == 0) this else change(current) { earn(pot) }.fill(side.square, -pot, BATEA_LIMIT).note(Phrase.BATEA, amount = pot)
    Land.TERMAS -> poolCoins(spare).let { coins -> change(current) { earn(coins) }.note(Phrase.POOL, amount = coins) }
    else -> this
}

/** Lo que se pierde en la isla de Ons cae al Burato. */
internal fun Esmorga.drop(lost: Int) = if (land == Land.BURATO && lost > 0) fill(map.places.first(), lost, BURATO_LIMIT).note(Phrase.BURATO_FALL, amount = lost) else this

/** Al pasar por delante de la Coca: despierta, cobra; dormida, el primero se lleva su cofre. */
internal fun Esmorga.passCoca(): Esmorga {
    if (land != Land.COCA || board[side.square] != Tile.PLACE) return this
    if (level == 0) return if (pot == 0) this else change(current) { earn(pot) }.fill(side.square, -pot, COCA_LIMIT).note(Phrase.COCA_CHEST, amount = pot)
    val toll = COCA_COINS.coerceAtMost(side.coins)
    return change(current) { earn(-toll) }.fill(side.square, toll, COCA_LIMIT).note(Phrase.COCA_TOLL, amount = toll)
}

/** Cómo empieza cada mapa. */
internal fun Esmorga.settled(random: Random) = when (land) {
    Land.AROUSA -> copy(pots = map.places.map { BATEA_START })
    Land.COSTADAMORTE -> copy(level = random.nextInt(CAPES))
    Land.BURATO -> copy(pots = listOf(BURATO_START))
    Land.ANCARES -> copy(stars = map.places)
    // Sale lejos, para que se la vea venir.
    Land.TEIXIDO -> copy(level = map.way(EsmorgaMap.START, listOf(EsmorgaMap.START)).let { it[it.size / 2] })
    Land.COCA -> copy(level = random.nextInt(2), pots = listOf(COCA_START))
    else -> this
}

/** Lo que hace el mapa al acabar la ronda. No activa las casillas a las que lleva a nadie. */
internal fun Esmorga.roundPasses(random: Random): Esmorga {
    val changed = when (land) {
        Land.CATEDRAIS -> if (isBigRound) tide() else this
        Land.AROUSA -> copy(pots = pots.map { (it + BATEA_GROWTH).coerceAtMost(BATEA_LIMIT) })
        Land.COSTADAMORTE -> ((level + random.nextInt(1, CAPES)) % CAPES).let { cape -> copy(level = cape).note(Capes[cape]) }
        Land.MINO -> river()
        Land.EZARO -> copy(level = (level + 1).coerceAtMost(FLOOD_LEVEL)).let { if (it.level == FLOOD_LEVEL) it.flood() else it }
        Land.TEIXIDO -> ghosts(random)
        Land.COCA -> random.nextInt(2).let { awake ->
            copy(level = awake, pots = pots.map { (it + COCA_GROWTH).coerceAtMost(COCA_LIMIT) }).let { if (awake == level) it else it.note(if (awake == 1) Phrase.COCA_WAKES else Phrase.COCA_SLEEPS) }
        }
        else -> this
    }
    return if (isBigRound) changed.apalpador() else changed
}

/** O Apalpador ayuda a quien va último, o a los dos últimos si son muchos, pero nunca tanto como para adelantar a quien tiene delante. */
private fun Esmorga.apalpador(): Esmorga {
    val worst = lasts(heads.size)
    return (if (heads.size >= 7) 1 downTo 0 else 0..0).fold(this) { game, place ->
        val (side, ahead) = game.sides[worst[place]] to game.sides[worst[place + 1]]
        val gift = if (ahead.stars > side.stars) APALPADOR_COINS else (ahead.coins - side.coins).coerceIn(0, APALPADOR_COINS)
        if (gift == 0) game else game.change(worst[place]) { earn(gift) }.note(Phrase.APALPADOR, listOf(worst[place]), gift)
    }
}

private fun Esmorga.within(zone: String) = sides.indices.filter { map.spots[sides[it].square].zone == zone }

/** Quien esté en la arena acaba arriba, en la primera casilla a la que se sube desde allí. */
private fun Esmorga.tide(): Esmorga {
    val wet = within("praia")
    val dry = map.spots.indices.filter { map.spots[it].zone != "praia" }
    return if (wet.isEmpty()) note(Phrase.TIDE_EMPTY) else {
        changeAll(wet) { earn(-TIDE_COINS).copy(square = map.way(square, dry).last()) }.note(Phrase.TIDE, wet, TIDE_COINS)
    }
}

private fun Esmorga.river(): Esmorga {
    val afloat = within("rio")
    return if (afloat.isEmpty()) this else changeAll(afloat) { copy(square = map.ahead(square, RIVER_STEPS).last()) }.note(Phrase.RIVER, afloat, RIVER_STEPS)
}

private fun Esmorga.flood(): Esmorga {
    val wet = within("canon")
    return copy(level = 0).changeAll(wet) { earn(-FLOOD_COINS) }.note(if (wet.isEmpty()) Phrase.FLOOD_EMPTY else Phrase.FLOOD, wet, FLOOD_COINS)
}

/** La Santa Compaña sigue siempre recto. En un cruceiro o en la salida no puede hacer nada. */
private fun Esmorga.ghosts(random: Random): Esmorga {
    val walk = map.ahead(level, GhostSteps.random(random))
    val met = sides.indices.filter { sides[it].square in walk && board[sides[it].square] != Tile.PLACE && sides[it].square != EsmorgaMap.START }
    return copy(level = walk.last(), path = walk).changeAll(met) { earn(-GHOST_COINS) }
        .note(if (met.isEmpty()) Phrase.GHOSTS_EMPTY else Phrase.GHOSTS, met, GHOST_COINS)
}

/** Lo que conviene saber del mapa en todo momento, si hay algo. */
val Esmorga.status: Note?
    get() = when (land) {
        Land.COSTADAMORTE -> Note(Capes[level])
        Land.EZARO -> if (!isLastRound && level >= FLOOD_LEVEL - 1) Note(Phrase.LEVEL_FULL) else Note(Phrase.LEVEL, amount = level)
        Land.BURATO -> Note(Phrase.BURATO, amount = pots.first())
        Land.COCA -> Note(if (level == 1) Phrase.COCA_AWAKE else Phrase.COCA_ASLEEP, amount = pots.first())
        else -> null
    }

/** Casillas en las que se corre peligro al acabar esta ronda, para señalarlas en el mapa. */
val Esmorga.danger: List<Int>
    get() = when {
        isLastRound -> emptyList()
        land == Land.EZARO && level >= FLOOD_LEVEL - 1 -> map.zone("canon")
        land == Land.TEIXIDO -> map.ahead(level, GhostSteps.last).filter { board[it] != Tile.PLACE && it != EsmorgaMap.START }
        else -> emptyList()
    }
