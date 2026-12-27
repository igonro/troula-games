package io.github.igonro.troulagames

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

/** Lo que cuesta ir en dorna o en trineo. */
const val RIDE_PRICE = 3

/** El camino que se elige en un cruce: cómo se llama y el dibujo que lo acompaña. */
class Route(val title: String, val icon: String)

/** Una casilla. [next] son las casillas a las que se puede seguir: si hay varias, se elige. [scale] son los puntos de la imagen que mide ahí cada píxel. */
class Spot(
    val x: Float,
    val y: Float,
    val scale: Float,
    val tile: Tile,
    val next: List<Int>,
    val routes: List<Route>,
    /** La playa, el cañón, cada cabo… Lo que hace falta para la regla del mapa. */
    val zone: String,
    /** Dónde está el personaje del mapa, si es su casilla. */
    val person: List<Float>?,
)

/** Un trozo que no se anda a saltos, sino en la dorna o en trineo. */
class Ride(val sled: Boolean, val points: List<Pair<Float, Float>>)

/** El trato que ofrece el personaje de cada mapa. Se contrata o se sigue, sin castigo. */
enum class Deal(val price: Int, @param:StringRes val title: Int, @param:StringRes val help: Int) {
    MEIGA(4, R.string.deal_meiga, R.string.deal_meiga_help),
    MARUXAINA(5, R.string.deal_maruxaina, R.string.deal_maruxaina_help),
    MARISCADORA(3, R.string.deal_mariscadora, R.string.deal_mariscadora_help),
    FARERO(5, R.string.deal_farero, R.string.deal_farero_help),
    XACIA(4, R.string.deal_xacia, R.string.deal_xacia_help),
    LOBISHOME(5, R.string.deal_lobishome, R.string.deal_lobishome_help),
    LUPA(5, R.string.deal_lupa, R.string.deal_lupa_help),
    TOURO(4, R.string.deal_touro, R.string.deal_touro_help),
    PELIQUEIRO(4, R.string.deal_peliqueiro, R.string.deal_peliqueiro_help),
    SARDINERA(3, R.string.deal_sardinera, R.string.deal_sardinera_help),
    ROMEIRA(4, R.string.deal_romeira, R.string.deal_romeira_help),
    AVOA(0, R.string.deal_avoa, R.string.deal_avoa_help),
    ;

    val sprite get() = "map.npc.${name.lowercase()}"
}

/** Los mapas del Modo Esmorga. Cada uno tiene su regla, que se cuenta en una frase en [rule], y casi todos, un personaje que ofrece un trato. */
enum class Land(
    @param:RawRes val image: Int,
    @param:StringRes val title: Int,
    @param:StringRes val rule: Int,
    val deal: Deal?,
    /** El dibujo, el nombre y la explicación de sus casillas propias, si las tiene. */
    val sign: String = "",
    @param:StringRes val place: Int = 0,
    @param:StringRes val placeHelp: Int = 0,
) {
    ISLA(R.raw.mapa_isla, R.string.land_isla, R.string.land_isla_rule, Deal.MEIGA, "puerto", R.string.place_isla, R.string.place_isla_help),
    CATEDRAIS(R.raw.mapa_catedrais, R.string.land_catedrais, R.string.land_catedrais_rule, Deal.MARUXAINA),
    AROUSA(R.raw.mapa_arousa, R.string.land_arousa, R.string.land_arousa_rule, Deal.MARISCADORA, "batea", R.string.place_arousa, R.string.place_arousa_help),
    COSTADAMORTE(R.raw.mapa_costadamorte, R.string.land_costadamorte, R.string.land_costadamorte_rule, Deal.FARERO),
    MINO(R.raw.mapa_mino, R.string.land_mino, R.string.land_mino_rule, Deal.XACIA, "corriente", R.string.place_mino, R.string.place_mino_help),
    ANCARES(R.raw.mapa_ancares, R.string.land_ancares, R.string.land_ancares_rule, Deal.LOBISHOME, "trineo", R.string.place_ancares, R.string.place_ancares_help),
    EZARO(R.raw.mapa_ezaro, R.string.land_ezaro, R.string.land_ezaro_rule, Deal.LUPA, "compuerta", R.string.place_ezaro, R.string.place_ezaro_help),
    BURATO(R.raw.mapa_burato, R.string.land_burato, R.string.land_burato_rule, Deal.TOURO, "burato", R.string.place_burato, R.string.place_burato_help),
    LAZA(R.raw.mapa_laza, R.string.land_laza, R.string.land_laza_rule, Deal.PELIQUEIRO, "choca", R.string.place_laza, R.string.place_laza_help),
    RIAZOR(R.raw.mapa_riazor, R.string.land_riazor, R.string.land_riazor_rule, Deal.SARDINERA, "hoguera", R.string.place_riazor, R.string.place_riazor_help),
    TEIXIDO(R.raw.mapa_teixido, R.string.land_teixido, R.string.land_teixido_rule, Deal.ROMEIRA, "cruceiro", R.string.place_teixido, R.string.place_teixido_help),
    TERMAS(R.raw.mapa_termas, R.string.land_termas, R.string.land_termas_rule, Deal.AVOA, "poza", R.string.place_termas, R.string.place_termas_help),
    COCA(R.raw.mapa_coca, R.string.land_coca, R.string.land_coca_rule, null, "guarida", R.string.place_coca, R.string.place_coca_help),
    ;

    val id get() = name.lowercase()
    val map by lazy { EsmorgaMap(this, JSONObject(mapData(this))) }
}

/** Las casillas de un mapa y cómo se va de una a otra. El paisaje es una imagen ya pintada, así que aquí solo está lo que hace falta para jugar. */
class EsmorgaMap(land: Land, json: JSONObject) {
    val width = json.getInt("ancho")
    val height = json.getInt("alto")

    val spots = json.getJSONArray("casillas").objects().map { spot ->
        val tile = Tile.valueOf(spot.getString("t"))
        Spot(
            spot.getDouble("x").toFloat(),
            spot.getDouble("y").toFloat(),
            spot.getDouble("e").toFloat(),
            if (tile == Tile.PLACE && land.place == 0) Tile.COINS else tile,
            spot.getJSONArray("a").ints(),
            spot.optJSONArray("rutas")?.objects()?.map { Route(it.getString("n"), it.getString("i")) }.orEmpty(),
            spot.optString("z"),
            spot.optJSONArray("npc")?.floats(),
        )
    }

    private val rides = json.getJSONObject("tramos").let { rides ->
        rides.keys().asSequence().associate { key ->
            val (from, to) = key.split('>').map(String::toInt)
            val ride = rides.getJSONObject(key)
            (from to to) to Ride(ride.getString("tipo") == "trineo", ride.getJSONArray("por").let { points -> List(points.length()) { i -> points.getJSONArray(i).floats().let { it[0] to it[1] } } })
        }
    }

    /** Trozos de la imagen y sitios sueltos en los que pasa algo. Solo sirven para dibujar. */
    val zones = json.optJSONObject("zonas").pointLists()
    val points = json.optJSONObject("puntos").let { points -> points?.keys()?.asSequence()?.associateWith { points.getJSONArray(it).floats() }.orEmpty() }

    /** Las casillas propias del mapa. */
    val places = spots.indices.filter { spots[it].tile == Tile.PLACE }

    private val before = spots.indices.map { spot -> spots.indices.filter { spot in spots[it].next } }

    /** A cuántos pasos de la salida está cada casilla. */
    private val depth = IntArray(spots.size) { -1 }.also { depth ->
        depth[START] = 0
        val queue = ArrayDeque(listOf(START))
        while (queue.isNotEmpty()) {
            val spot = queue.removeFirst()
            next(spot).filter { depth[it] < 0 }.forEach {
                depth[it] = depth[spot] + 1
                queue += it
            }
        }
    }

    /** Dónde puede salir una vieira: en cualquier casilla normal que no esté pegada a la salida. */
    val starSpots = spots.indices.filter { spots[it].tile in PlainTiles && depth[it] > 3 }

    fun next(spot: Int): List<Int> = spots[spot].next
    fun zone(name: String) = spots.indices.filter { spots[it].zone == name }
    fun ride(from: Int, to: Int) = rides[from to to]
    fun toll(from: Int, to: Int) = if (ride(from, to) != null) RIDE_PRICE else 0

    /** Las casillas que se recorren siguiendo recto [steps] pasos. */
    fun ahead(from: Int, steps: Int) = generateSequence(from) { next(it).first() }.drop(1).take(steps).toList()
    fun back(from: Int, steps: Int) = generateSequence(from) { spot -> before[spot].minBy { depth[it] } }.elementAt(steps)

    /** De [goals], la que está a la misma altura del recorrido que [from], para que quien acabe allí ni gane ni pierda camino. */
    fun beside(from: Int, goals: List<Int>) = goals.minBy { abs(depth[it] - depth[from]) }
    fun farthest(from: Int, goals: List<Int>) = goals.maxBy { hypot(spots[it].x - spots[from].x, spots[it].y - spots[from].y) }

    /** Lo que se encuentra por un camino hasta que se junta con otro o se vuelve a dividir. */
    fun branch(first: Int) = buildList {
        var spot = first
        while (spot != START && (isEmpty() || before[spot].size == 1)) {
            add(spot)
            spot = next(spot).singleOrNull() ?: break
        }
    }

    /** Las casillas de cada camino se barajan entre ellas, así que cada partida es distinta, pero cada ruta mantiene su carácter. */
    fun board(random: Random): List<Tile> {
        val tiles = spots.map { it.tile }.toMutableList()
        val starts = spots.indices.filter { spot -> before[spot].singleOrNull()?.let { next(it).size == 1 } != true }
        starts.forEach { start ->
            val plain = generateSequence(start) { spot -> next(spot).singleOrNull()?.takeIf { it !in starts } }.filter { spots[it].tile in PlainTiles }
            plain.groupBy { spots[it].zone }.values.forEach { group -> group.zip(group.map { spots[it].tile }.shuffled(random)).forEach { (spot, tile) -> tiles[spot] = tile } }
        }
        return tiles
    }

    /** El camino más corto de [from] a cualquiera de [goals], sin contar la salida. Con [from] en uno de ellos, da la vuelta entera. */
    fun way(from: Int, goals: Collection<Int>): List<Int> {
        val came = HashMap<Int, Int>()
        val queue = ArrayDeque(listOf(from))
        while (queue.isNotEmpty()) {
            val spot = queue.removeFirst()
            for (next in next(spot)) {
                if (next in came) continue
                came[next] = spot
                if (next in goals) {
                    val way = mutableListOf(next)
                    while (came.getValue(way.first()) != from) way.add(0, came.getValue(way.first()))
                    return way
                }
                queue += next
            }
        }
        return emptyList()
    }

    /** Lo que falta hasta la vieira más cercana si se sigue por [first]. */
    fun starDistance(first: Int, stars: Collection<Int>) = if (first in stars) 1 else 1 + way(first, stars).size

    companion object {
        /** Casilla en la que se sale y se cobra al pasar. */
        const val START = 0
        private val PlainTiles = setOf(Tile.COINS, Tile.LOSE, Tile.SURPRISE, Tile.DUEL, Tile.GIFT, Tile.QUIZ)
    }
}

private fun JSONArray.floats() = List(length()) { getDouble(it).toFloat() }
private fun JSONObject?.pointLists() = this?.keys()?.asSequence()?.associateWith { key ->
    getJSONArray(key).let { points -> List(points.length()) { i -> points.getJSONArray(i).floats().let { it[0] to it[1] } } }
}.orEmpty()
