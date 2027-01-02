package io.github.igonro.troulagames

import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.random.Random
import org.json.JSONObject

/** Lo que haría en el mapa alguien que juega con cabeza, pero sin calcular demasiado. Nada si no hay nada que decidir. */
fun esmorgaPlan(game: Esmorga, random: Random): JSONObject? {
    val side = game.side
    // Molesta a quien va ganando.
    val leader = game.rivals.maxWith(compareBy({ game.sides[it].stars }, { game.sides[it].coins }))
    val richest = game.rivalHeads.maxBy { game.sides[it].coins }
    return when (game.phase) {
        Phase.TURN -> {
            val star = game.starSteps
            val item = game.usable.firstOrNull {
                when (it) {
                    Item.TRACTOR -> game.canBuy
                    Item.STAFF, Item.LIQUEUR, Item.PEPPERS -> game.canBuy && star > 1
                    Item.GULL -> game.sides[richest].coins >= 4
                    Item.COWS -> leader in game.targets(it) && game.sides[leader].coins >= STAR_PRICE
                    else -> true
                }
            }
            when {
                item == null -> act("roll" to true)
                item == Item.STAFF -> act("use" to item.name, "value" to star.coerceIn(game.faces))
                item.needsTarget -> act("use" to item.name, "target" to if (item == Item.GULL) richest else leader)
                else -> act("use" to item.name)
            }
        }
        Phase.FORK -> {
            // Sin dinero para una vieira no hay prisa.
            val open = game.routes.indices.filter { game.map.toll(side.square, game.routes[it]) <= side.coins }
            act("path" to if (side.coins >= STAR_PRICE - 4) open.minBy { game.map.starDistance(game.routes[it], game.stars) } else open.random(random))
        }
        Phase.ASK -> {
            val (pick, target) = answer(game, leader, richest)
            act("ask" to game.asking!!.name, "pick" to pick, "rival" to target)
        }
        Phase.LAND -> when (game.tile) {
            Tile.DUEL -> act("rival" to richest)
            Tile.QUIZ -> act("play" to true)
            else -> act("next" to true)
        }
        Phase.GAME -> act("play" to game.choices.indices.random(random))
        else -> null
    }
}

/** A cuántos pasos está la vieira más cercana y si llega para comprarla. */
private val Esmorga.starSteps get() = map.way(side.square, stars).size
private val Esmorga.canBuy get() = side.coins >= starPrice(map.way(side.square, stars).last())

/** Qué opción elige y contra quién. */
private fun answer(game: Esmorga, leader: Int, richest: Int): Pair<Int, Int> {
    val side = game.side
    val options = game.ask.options
    // Con los pasos que le quedan puede comprar una vieira: no se para por nada.
    val rushes = game.canBuy && game.starSteps <= game.left
    // No se gasta lo que le hace falta para la vieira que tiene cerca.
    val spare = side.coins - if (game.starSteps < 8) STAR_PRICE else 0
    fun option(line: Phrase) = options.indexOfFirst { it.line == line && it.enabled }.takeIf { it >= 0 }
    fun plant(worth: Int) = option(Phrase.PLANT)?.takeIf { !rushes && worth >= game.left }
    val pick = when (game.asking!!) {
        Asking.STAR -> 0
        Asking.SHOP -> options.indices.filter { options[it].item != null && options[it].price <= spare }.maxByOrNull { options[it].price }
        Asking.CHEST -> plant(CHEST_COINS)
        Asking.BATEA, Asking.POOL -> plant(options.first().amount)
        Asking.CROSS -> plant(3)
        Asking.BURATO -> option(if (options[1].amount >= 14) Phrase.ALL else Phrase.HALF)
        // Si puede, inunda el cañón cuando hay alguien dentro.
        Asking.LEVER -> option(if (game.floods) Phrase.RAISE else Phrase.LOWER)
        Asking.FIRE -> option(if (game.canBuy && game.starSteps <= game.left + 3) Phrase.JUMP else Phrase.WARM)
        Asking.CATCH -> 0.takeIf { !rushes }
        Asking.DEAL -> {
            val price = game.land.deal!!.price
            when {
                option(Phrase.CURSE_STAR) != null -> option(Phrase.CURSE_STAR)
                option(Phrase.EAT) != null -> option(Phrase.EAT)
                rushes || price > spare -> null
                game.land.deal == Deal.LOBISHOME || game.land.deal == Deal.PELIQUEIRO -> 0.takeIf { game.canBuy && game.starSteps <= game.left + 5 }
                option(Phrase.CURSE) != null -> option(Phrase.CURSE).takeIf { game.sides[richest].coins >= 6 }
                game.land.deal == Deal.FARERO -> 0.takeIf { game.stars.any(game::isRich) }
                game.land.deal == Deal.LUPA -> option(if (game.floods) Phrase.RAISE else Phrase.LOWER)
                else -> options.indices.firstOrNull { options[it].line != Phrase.LEAVE && options[it].enabled }
            }
        }
    } ?: options.lastIndex
    val targets = options[pick].rivals
    return pick to if (options[pick].line == Phrase.CURSE) richest else if (leader in targets) leader else targets.firstOrNull() ?: -1
}

private val Esmorga.floods get() = map.zone("canon").let { canyon -> side.square !in canyon && rivals.any { sides[it].square in canyon } }
