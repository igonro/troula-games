package io.github.igonro.troulagames

import androidx.annotation.StringRes
import kotlin.random.Random

/** Lo que cuesta cruzar en la barca. */
const val BOAT_PRICE = 3

/** Un sitio del mapa. [next] son las casillas a las que se puede seguir: si hay varias, se elige. */
class Spot(val x: Float, val y: Float, vararg val next: Int)

/** Una ruta que se elige en un cruce, con lo que se suele encontrar en ella. */
enum class Route(val first: Int, @param:StringRes val title: Int, @param:StringRes val help: Int, val icon: String) {
    BEACH(5, R.string.route_beach, R.string.route_beach_help, "🏖️"),
    VILLAGE(9, R.string.route_village, R.string.route_village_help, "🏘️"),
    SHORE(7, R.string.route_shore, R.string.route_shore_help, "🐚"),
    BOAT(17, R.string.route_boat, R.string.route_boat_help, "⛵"),
    FOREST(19, R.string.route_forest, R.string.route_forest_help, "🌲"),
    CASTRO(25, R.string.route_castro, R.string.route_castro_help, "🧙"),
    CLIFF(32, R.string.route_cliff, R.string.route_cliff_help, "🌊"),
    INLAND(36, R.string.route_inland, R.string.route_inland_help, "🛍️"),
}

/** La isla del Modo Esmorga. Mide unas 100 unidades de ancho y 130 de alto, con la salida abajo. */
object EsmorgaMap {
    /** Casillas en las que se sale y se cobra al pasar. */
    const val START = 0
    val Shops = listOf(11, 36)
    const val WITCH = 27

    /** La barca va por el mar de una casilla a otra. */
    const val PORT = 6
    const val LANDING = 17

    val spots = listOf(
        Spot(50f, 121f, 1), Spot(38f, 122f, 2), Spot(27f, 118f, 3), Spot(17f, 111f, 4), Spot(11f, 101f, 5, 9),
        // La playa.
        Spot(7f, 90f, 6), Spot(8f, 78f, 7, 17), Spot(7f, 66f, 8), Spot(10f, 54f, 15),
        // El pueblo, con la primera tienda.
        Spot(23f, 97f, 10), Spot(34f, 92f, 11), Spot(44f, 85f, 12), Spot(41f, 73f, 13), Spot(31f, 66f, 14), Spot(22f, 57f, 15),
        Spot(18f, 45f, 16), Spot(20f, 33f, 17), Spot(28f, 23f, 18), Spot(40f, 17f, 19, 25),
        // El bosque.
        Spot(52f, 12f, 20), Spot(64f, 10f, 21), Spot(76f, 13f, 22), Spot(86f, 21f, 23), Spot(91f, 33f, 24), Spot(90f, 46f, 30),
        // El castro, donde vive la meiga.
        Spot(45f, 29f, 26), Spot(54f, 38f, 27), Spot(57f, 50f, 28), Spot(65f, 60f, 29), Spot(76f, 64f, 30),
        Spot(87f, 60f, 31), Spot(90f, 73f, 32, 36),
        // El acantilado.
        Spot(93f, 85f, 33), Spot(91f, 97f, 34), Spot(84f, 108f, 35), Spot(73f, 115f, 39),
        // El interior, con la segunda tienda.
        Spot(78f, 80f, 37), Spot(67f, 86f, 38), Spot(64f, 98f, 35), Spot(62f, 119f, 0),
    )

    /** Dónde puede aparecer una estrella: repartidas para que cada cruce importe. */
    val StarSpots = listOf(2, 5, 8, 10, 13, 16, 20, 22, 26, 28, 33, 34, 38)

    /** Qué casillas hay en cada zona. Dentro de ella se barajan, así que cada partida es distinta, pero cada ruta mantiene su carácter. */
    private val zones = mapOf(
        listOf(5, 6, 7, 8) to listOf(Tile.COINS, Tile.COINS, Tile.GIFT, Tile.SURPRISE),
        listOf(9, 10, 12, 13, 14) to listOf(Tile.COINS, Tile.DUEL, Tile.QUIZ, Tile.SURPRISE, Tile.LOSE),
        (19..24).toList() to listOf(Tile.GIFT, Tile.QUIZ, Tile.SURPRISE, Tile.SURPRISE, Tile.LOSE, Tile.LOSE),
        listOf(25, 26, 28, 29) to listOf(Tile.COINS, Tile.COINS, Tile.DUEL, Tile.QUIZ),
        listOf(32, 33, 34) to listOf(Tile.COINS, Tile.COINS, Tile.LOSE),
        listOf(37, 38) to listOf(Tile.GIFT, Tile.DUEL),
        listOf(1, 2, 3, 4, 15, 16, 17, 18, 30, 31, 35, 39) to
            List(5) { Tile.COINS } + List(2) { Tile.LOSE } + List(2) { Tile.SURPRISE } + Tile.DUEL + Tile.QUIZ + Tile.GIFT,
    )

    fun board(random: Random): List<Tile> {
        val tiles = MutableList(spots.size) { Tile.COINS }
        zones.forEach { (places, pool) -> places.zip(pool.shuffled(random)).forEach { (place, tile) -> tiles[place] = tile } }
        tiles[START] = Tile.START
        Shops.forEach { tiles[it] = Tile.SHOP }
        tiles[WITCH] = Tile.WITCH
        return tiles
    }

    fun next(spot: Int): List<Int> = spots[spot].next.toList()

    fun toll(from: Int, to: Int) = if (from == PORT && to == LANDING) BOAT_PRICE else 0

    /** El camino más corto de [from] a cualquiera de [goals], sin contar la salida. Con [from] en uno de ellos, da la vuelta entera. */
    fun way(from: Int, goals: Collection<Int>): List<Int> {
        val before = HashMap<Int, Int>()
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val spot = queue.removeFirst()
            for (next in next(spot)) {
                if (next in before) continue
                before[next] = spot
                if (next in goals) {
                    val way = mutableListOf(next)
                    while (before.getValue(way.first()) != from) way.add(0, before.getValue(way.first()))
                    return way
                }
                queue += next
            }
        }
        return emptyList()
    }

    /** Lo que falta hasta la estrella más cercana si se sigue por [first]. */
    fun starDistance(first: Int, stars: Collection<Int>) = if (first in stars) 1 else 1 + way(first, stars).size

    /** Contorno de la isla, sus zonas, y lo que hay en ella. Solo sirve para dibujarla. */
    val shore = pairs("50,133 34,133 20,128 8,119 2,106 -2,92 0,76 -2,62 2,49 9,38 10,26 19,14 33,8 48,3 65,1 80,3 93,12 100,27 100,45 98,58 101,74 103,90 100,104 92,116 80,124 66,130")
    val sand = pairs("8,119 2,106 -2,92 0,76 -2,62 2,49 12,46 15,56 13,68 15,80 14,92 17,102 24,112 20,128")
    val woods = pairs("44,5 65,1 80,3 93,12 100,27 100,45 97,53 84,50 82,34 74,23 60,20 46,22")
    val cliff = pairs("98,58 101,74 103,90 100,104 92,116 85,113 84,95 84,76")

    val decor = listOf(
        Decor("tienda", 53f, 82f), Decor("tienda", 86f, 86f), Decor("meiga", 48f, 53f), Decor("faro", 96f, 78f), Decor("barco", -5f, 72f),
        Decor("house", 27f, 82f), Decor("house2", 14f, 90f), Decor("house", 20f, 74f), Decor("horreo", 31f, 106f), Decor("house2", 53f, 67f),
        Decor("tree", 58f, 20f), Decor("pine", 70f, 20f), Decor("pine", 79f, 26f), Decor("tree", 82f, 38f), Decor("pine", 70f, 3f), Decor("pine", 58f, 4f),
        Decor("tree", 88f, 11f), Decor("pine", 98f, 25f), Decor("pine", 98f, 41f), Decor("tree", 75f, 33f), Decor("pine", 66f, 30f), Decor("tree", 72f, 47f),
        Decor("palm", 1f, 84f), Decor("palm", 1f, 60f), Decor("palm", 3f, 101f), Decor("rock", 36f, 40f), Decor("rock", 47f, 44f), Decor("rock", 66f, 45f),
        Decor("rock", 99f, 93f), Decor("rock", 95f, 106f), Decor("bush", 32f, 32f), Decor("bush", 28f, 48f), Decor("bush", 74f, 73f), Decor("tree", 33f, 54f),
        Decor("tree", 55f, 97f), Decor("bush", 47f, 104f), Decor("tree", 75f, 100f), Decor("horreo", 57f, 109f), Decor("bush", 41f, 113f), Decor("tree", 13f, 121f), Decor("bush", 78f, 119f), Decor("tree", 10f, 36f),
    )

    private fun pairs(text: String) = text.split(' ').map { it.split(',').let { (x, y) -> x.toFloat() to y.toFloat() } }
}

class Decor(val name: String, val x: Float, val y: Float)
