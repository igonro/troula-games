package io.github.igonro.troulagames

import androidx.annotation.StringRes
import kotlin.random.Random

/** Lo que cuesta cruzar en la barca. */
const val BOAT_PRICE = 3

/** Un sitio del mapa. [next] son las casillas a las que se puede seguir: si hay varias, se elige. */
class Spot(val x: Float, val y: Float, vararg val next: Int)

/** Una ruta que se elige en un cruce, con lo que se suele encontrar en ella. */
enum class Route(val first: Int, @param:StringRes val title: Int, @param:StringRes val help: Int, val icon: String) {
    BEACH(6, R.string.route_beach, R.string.route_beach_help, "🏖️"),
    VILLAGE(12, R.string.route_village, R.string.route_village_help, "🏘️"),
    SHORE(8, R.string.route_shore, R.string.route_shore_help, "🐚"),
    BOAT(20, R.string.route_boat, R.string.route_boat_help, "⛵"),
    FOREST(24, R.string.route_forest, R.string.route_forest_help, "🌲"),
    CASTRO(33, R.string.route_castro, R.string.route_castro_help, "🧙"),
    CLIFF(40, R.string.route_cliff, R.string.route_cliff_help, "🌊"),
    INLAND(45, R.string.route_inland, R.string.route_inland_help, "🛍️"),
}

/** La isla del Modo Esmorga. Mide unas 120 unidades de ancho y 156 de alto, con la salida abajo. */
object EsmorgaMap {
    /** Casillas en las que se sale y se cobra al pasar. */
    const val START = 0
    val Shops = listOf(15, 45)
    const val WITCH = 36
    const val CHEST = 37

    /** La barca va por el mar de una casilla a otra. */
    const val PORT = 7
    const val LANDING = 20

    val spots = listOf(
        Spot(60f, 145f, 1), Spot(48f, 147f, 2), Spot(37f, 144f, 3),
        Spot(27f, 139f, 4), Spot(19f, 131f, 5), Spot(13f, 121f, 6, 12),
        // La playa.
        Spot(8f, 108f, 7), Spot(10f, 94f, 8, 20), Spot(8f, 82f, 9),
        Spot(10f, 72f, 10), Spot(14f, 62f, 11), Spot(22f, 54f, 20),
        // El pueblo, con la primera tienda.
        Spot(24f, 118f, 13), Spot(35f, 113f, 14), Spot(46f, 108f, 15),
        Spot(53f, 100f, 16), Spot(50f, 89f, 17), Spot(41f, 82f, 18),
        Spot(32f, 74f, 19), Spot(25f, 65f, 11), Spot(23f, 42f, 21),
        Spot(29f, 32f, 22), Spot(38f, 25f, 23), Spot(48f, 20f, 24, 33),
        // El bosque.
        Spot(59f, 16f, 25), Spot(71f, 12f, 26), Spot(83f, 13f, 27),
        Spot(94f, 17f, 28), Spot(103f, 26f, 29), Spot(108f, 36f, 30),
        Spot(109f, 48f, 31), Spot(107f, 60f, 32), Spot(104f, 72f, 39),
        // El castro, donde vive la meiga, y el cofre que queda detrás.
        Spot(53f, 32f, 34), Spot(61f, 42f, 35), Spot(67f, 53f, 36),
        Spot(71f, 65f, 37), Spot(80f, 74f, 38), Spot(93f, 77f, 32), Spot(108f, 88f, 40, 45),
        // El acantilado.
        Spot(111f, 99f, 41), Spot(111f, 112f, 42), Spot(106f, 123f, 43),
        Spot(98f, 132f, 44), Spot(88f, 138f, 50),
        // El interior, con la segunda tienda.
        Spot(98f, 94f, 46), Spot(87f, 99f, 47), Spot(78f, 106f, 48),
        Spot(77f, 118f, 49), Spot(82f, 128f, 44), Spot(74f, 143f, 0),
    )

    /** Dónde puede aparecer una estrella: repartidas para que cada cruce importe. */
    val StarSpots = listOf(2, 6, 10, 13, 18, 21, 25, 28, 34, 38, 41, 43, 48)

    /** Qué casillas hay en cada zona. Dentro de ella se barajan, así que cada partida es distinta, pero cada ruta mantiene su carácter. */
    private val zones = mapOf(
        (6..10).toList() to listOf(Tile.COINS, Tile.COINS, Tile.COINS, Tile.GIFT, Tile.SURPRISE),
        listOf(12, 13, 14, 16, 17, 18, 19) to listOf(Tile.COINS, Tile.COINS, Tile.DUEL, Tile.QUIZ, Tile.SURPRISE, Tile.LOSE, Tile.GIFT),
        (24..31).toList() to listOf(Tile.GIFT, Tile.QUIZ, Tile.SURPRISE, Tile.SURPRISE, Tile.SURPRISE, Tile.LOSE, Tile.LOSE, Tile.LOSE),
        listOf(33, 34, 35, 38) to listOf(Tile.COINS, Tile.COINS, Tile.DUEL, Tile.QUIZ),
        (40..43).toList() to listOf(Tile.COINS, Tile.COINS, Tile.COINS, Tile.LOSE),
        (46..49).toList() to listOf(Tile.GIFT, Tile.DUEL, Tile.COINS, Tile.SURPRISE),
        listOf(1, 2, 3, 4, 5, 11, 20, 21, 22, 23, 32, 39, 44, 50) to
            List(6) { Tile.COINS } + List(2) { Tile.LOSE } + List(3) { Tile.SURPRISE } + Tile.DUEL + Tile.QUIZ + Tile.GIFT,
    )

    fun board(random: Random): List<Tile> {
        val tiles = MutableList(spots.size) { Tile.COINS }
        zones.forEach { (places, pool) -> places.zip(pool.shuffled(random)).forEach { (place, tile) -> tiles[place] = tile } }
        tiles[START] = Tile.START
        Shops.forEach { tiles[it] = Tile.SHOP }
        tiles[WITCH] = Tile.WITCH
        tiles[CHEST] = Tile.CHEST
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
    val shore = pairs("60,160 41,160 24,154 10,143 2,127 -2,110 4,92 1,78 2,59 15,48 15,33 23,17 40,10 58,4 78,1 96,4 112,14 120,32 120,54 118,70 121,89 124,108 120,125 110,139 96,149 79,156")
    val sand = pairs("10,143 2,127 -2,110 4,92 1,78 2,59 14,55 18,67 16,82 18,96 17,110 20,122 29,134 24,154")
    val woods = pairs("53,6 78,1 96,4 112,14 120,32 120,54 116,64 101,60 98,41 89,28 72,24 55,26")
    val cliff = pairs("118,70 121,89 124,108 120,125 110,139 102,136 101,114 101,91")

    val decor = listOf(
        Decor("tienda", 64f, 96f), Decor("tienda", 83f, 92f), Decor("faro", 117f, 90f), Decor("house", 32f, 98f),
        Decor("house2", 18f, 108f), Decor("house", 24f, 89f), Decor("horreo", 39f, 133f), Decor("house2", 63f, 81f), Decor("tree", 72f, 30f), Decor("pine", 84f, 32f),
        Decor("pine", 95f, 36f), Decor("tree", 98f, 46f), Decor("pine", 84f, 4f), Decor("pine", 70f, 5f), Decor("tree", 106f, 13f), Decor("pine", 118f, 30f),
        Decor("pine", 118f, 49f), Decor("tree", 90f, 42f), Decor("pine", 80f, 38f), Decor("tree", 86f, 56f), Decor("palm", 1f, 101f), Decor("palm", 1f, 72f),
        Decor("palm", 5f, 124f), Decor("rock", 43f, 48f), Decor("rock", 56f, 53f), Decor("rock", 79f, 54f), Decor("rock", 119f, 112f), Decor("rock", 114f, 127f),
        Decor("bush", 38f, 38f), Decor("bush", 34f, 58f), Decor("bush", 90f, 88f), Decor("tree", 40f, 65f), Decor("tree", 66f, 116f), Decor("bush", 56f, 125f),
        Decor("tree", 90f, 120f), Decor("horreo", 68f, 131f), Decor("bush", 49f, 136f), Decor("tree", 17f, 149f), Decor("bush", 94f, 143f), Decor("tree", 12f, 43f),
        Decor("tree", 16f, 30f), Decor("bush", 39f, 55f), Decor("tree", 45f, 58f), Decor("rock", 86f, 62f), Decor("pine", 90f, 48f), Decor("pine", 64f, 35f),
        Decor("tree", 98f, 56f), Decor("bush", 63f, 75f), Decor("house", 62f, 88f), Decor("horreo", 38f, 139f), Decor("palm", 2f, 66f), Decor("bush", 94f, 112f),
        Decor("tree", 64f, 125f), Decor("rock", 118f, 104f), Decor("bush", 31f, 104f),
    )

    /** Trozo de mundo que se pinta, con el mar de alrededor. */
    const val LEFT = -26f
    const val TOP = -12f
    const val WIDTH = 164f
    const val HEIGHT = 184f

    /** Dónde espera la barca, y dónde se queda al llegar. Siempre en el mar: a tierra se baja de un salto. */
    val Dock = -5f to 92f
    val Mooring = 8f to 41f

    /** Por dónde va la barca. [t] va de 0 a 1. */
    fun sail(t: Float): Pair<Float, Float> {
        val u = 1 - t
        return u * u * Dock.first + 2 * u * t * -17f + t * t * Mooring.first to u * u * Dock.second + 2 * u * t * 56f + t * t * Mooring.second
    }

    private fun pairs(text: String) = text.split(' ').map { it.split(',').let { (x, y) -> x.toFloat() to y.toFloat() } }
}

class Decor(val name: String, val x: Float, val y: Float)
