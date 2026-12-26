package io.github.igonro.troulagames

import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.random.Random
import org.json.JSONObject

/** Lo que haría en el mapa alguien que juega con cabeza, pero sin calcular demasiado. Nada si no hay nada que decidir. */
fun esmorgaPlan(game: Esmorga, random: Random): JSONObject? {
    val side = game.side
    val rivals = game.sides.indices - game.current
    // Molesta a quien va ganando.
    val leader = rivals.maxWith(compareBy({ game.sides[it].stars }, { game.sides[it].coins }))
    val richest = rivals.maxBy { game.sides[it].coins }
    val star = EsmorgaMap.way(side.square, game.stars).size
    return when (game.phase) {
        Phase.TURN -> {
            val afford = side.coins >= STAR_PRICE
            val item = game.usable.firstOrNull {
                when (it) {
                    Item.TAXI -> afford
                    Item.CHOOSE, Item.DOUBLE -> afford && star > 1
                    Item.ROB -> game.sides[richest].coins >= 4
                    Item.SLOW -> game.sides[leader].coins >= STAR_PRICE
                    else -> true
                }
            }
            when {
                item == null -> act("roll" to true)
                item == Item.CHOOSE -> act("use" to item.name, "value" to star.coerceIn(DieFaces))
                item.needsTarget -> act("use" to item.name, "target" to if (item == Item.ROB) richest else leader)
                else -> act("use" to item.name)
            }
        }
        Phase.FORK -> {
            // Sin dinero para una estrella no hay prisa.
            val open = game.routes.indices.filter { EsmorgaMap.toll(side.square, game.routes[it]) <= side.coins }
            act("path" to if (side.coins >= STAR_PRICE - 4) open.minBy { EsmorgaMap.starDistance(game.routes[it], game.stars) } else open.random(random))
        }
        Phase.STAR -> act("buy" to true)
        Phase.SHOP -> {
            // No se gasta lo que le hace falta para la estrella que tiene cerca.
            val spare = side.coins - if (star < 8) STAR_PRICE else 0
            game.shop.filter { it.price <= spare }.maxByOrNull { it.price }?.let { act("buy" to it.name) } ?: act("pass" to true)
        }
        Phase.WITCH -> when {
            side.coins >= WITCH_STAR_PRICE && game.sides[leader].stars > 0 -> act("star" to leader)
            side.coins >= WITCH_PRICE && game.sides[richest].coins >= WITCH_PRICE -> act("rob" to richest)
            else -> act("pass" to true)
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
