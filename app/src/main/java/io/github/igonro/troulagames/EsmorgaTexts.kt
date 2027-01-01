package io.github.igonro.troulagames

import android.content.res.Resources
import androidx.annotation.StringRes
import io.github.igonro.troulagames.Esmorga.Phase
import org.json.JSONArray
import org.json.JSONObject

/** Un botón del mapa: un camino, un trato, un objeto… Al tocarlo se manda [action], con el rival elegido si hay [rivals]. */
class Offer(
    val name: String,
    val action: Map<String, Any>,
    val icon: String = "",
    val help: String = "",
    val price: String = "",
    val enabled: Boolean = true,
    val rivals: List<Int> = emptyList(),
    /** En un cruce, los dibujos de las casillas que vienen por ese camino. */
    val tiles: List<String> = emptyList(),
    /** Cuál de ellas es en la que se cae, o −1. */
    val lands: Int = -1,
    /** Lo que se hace si no se quiere nada más. */
    val leaves: Boolean = false,
    /** Si lo que se hace es contra la bolsa de un equipo y no contra una persona. */
    val bag: Boolean = false,
)

/** Todo lo que se lee sobre el mapa, ya escrito. Se usa igual en la aplicación y en el navegador, para que digan lo mismo. */
class EsmorgaTexts(private val game: Esmorga, private val resources: Resources) {
    private fun text(@StringRes id: Int, vararg values: Any) = resources.getString(id, *values)
    /** La persona o, si es cosa de la bolsa, su equipo. */
    private fun name(side: Int, bag: Boolean) = game.sides[side].let { if (bag && game.teams) resources.getStringArray(R.array.team_names)[it.team] else game.names[it.player] }
    private fun names(sides: List<Int>, bag: Boolean = false) = joined(sides.map { name(it, bag) })
    private fun joined(list: List<String>) = list.let { if (it.size < 2) it.joinToString() else text(R.string.name_list, it.dropLast(1).joinToString(", "), it.last()) }
    private fun line(line: Phrase, who: List<Int>, amount: Int) = text(line.text, names(who, line in BagPhrases), amount)
    private fun note(note: Note) = line(note.line, note.who, note.amount)

    val status = game.status?.let(::note).orEmpty()

    /** Lo que avisa el fareiro al empezar, si en este mapa hay marea. */
    val tides = game.tides.let { if (it.isEmpty()) "" else resources.getQuantityString(R.plurals.esmorga_tides, it.size, joined(it.map(Int::toString))) }
    val notes = game.notes.map(::note)
    val title: String
    val help: String
    val offers: List<Offer>

    init {
        var offers = emptyList<Offer>()
        val (title, help) = when (game.phase) {
            Phase.FORK -> {
                offers = routes()
                resources.getQuantityString(R.plurals.esmorga_fork, game.left, game.left) to if (offers.any { it.lands >= 0 }) text(R.string.esmorga_fork_lands) else ""
            }
            Phase.ASK -> {
                val ask = game.ask
                offers = ask.options.mapIndexed { index, it ->
                    Offer(
                        it.item?.let { item -> text(item.title) } ?: line(it.line, it.who, it.amount),
                        mapOf("ask" to game.asking!!.name, "pick" to index),
                        it.icon,
                        it.item?.let { item -> text(item.help) }.orEmpty(),
                        if (it.price > 0) "${it.price} 🌰" else "",
                        it.enabled,
                        it.rivals,
                        leaves = it.line == Phrase.LEAVE,
                        bag = it.line in BagPhrases,
                    )
                }
                text(ask.title) to text(ask.text, names(ask.who), ask.amount, ask.more)
            }
            Phase.EVENT -> text(R.string.esmorga_round_event) to ""
            Phase.LAND, Phase.DUEL, Phase.QUIZ -> landed(game.tile!!)
            else -> text(R.string.esmorga_turn, game.names[game.active]) to when {
                game.phase != Phase.TURN -> ""
                game.side.limit > 0 -> text(R.string.esmorga_limited, game.side.limit)
                // En el primer turno de cada uno se recuerda qué tiene de especial el mapa.
                game.round == 1 && game.notes.all { it.line == Phrase.FEWER } -> text(game.land.rule)
                else -> ""
            }
        }
        this.title = title
        this.help = help
        this.offers = offers
    }

    private fun routes() = game.routes.mapIndexed { index, next ->
        val route = game.map.spots[game.side.square].routes.getOrNull(index)
        val toll = game.map.toll(game.side.square, next)
        val lands = if (game.landings[index] >= 0) game.left - 1 else -1
        Offer(
            "${"ABC"[index]}. ${route?.title.orEmpty()}",
            mapOf("path" to index),
            when (route?.icon) { "barco" -> "ui.barco"; "trineo" -> "map.trineo"; null -> ""; else -> "ui.ruta.${route.icon}" },
            if (toll > 0) "$toll 🌰" else "",
            text(R.string.esmorga_star_far, game.map.starDistance(next, game.stars)),
            toll <= game.side.coins,
            tiles = game.map.branch(next).take(maxOf(SHOWN_TILES, lands + 1)).map { "map.casilla.${game.signs[it]}" },
            lands = lands,
        )
    }

    /** Qué es la casilla en la que se ha caído y qué pasa en ella. */
    private fun landed(tile: Tile): Pair<String, String> = when (tile) {
        Tile.COINS, Tile.LOSE -> text(tile.title) to text(tile.help, game.tileCoins)
        Tile.QUIZ -> text(tile.title) to text(tile.help, QUIZ_PRIZE)
        Tile.DUEL -> text(tile.title) to text(tile.help, DUEL_COINS)
        Tile.SURPRISE -> text(tile.title) to text(game.surprise!!.text, if (game.rival >= 0) name(game.rival, bag = true) else "")
        Tile.GIFT -> text(tile.title) to game.side.items.last().let { "${it.icon} ${text(it.title)}. ${text(it.help)}" }
        Tile.DEAL -> text(game.land.deal?.title ?: tile.title) to text(tile.help)
        Tile.CHEST -> text(tile.title) to text(if (game.notes.any { it.line == Phrase.CHEST }) R.string.esmorga_chest_full else tile.help)
        Tile.PLACE -> text(game.land.place) to text(game.land.placeHelp)
        Tile.START, Tile.SHOP -> text(tile.title) to text(tile.help)
    }

    fun toJson(): JSONObject = JSONObject().put("title", title).put("help", help).put("status", status).put("tides", tides).put("notes", JSONArray(notes)).put(
        "offers",
        JSONArray(
            offers.map {
                JSONObject().put("name", it.name).put("action", JSONObject(it.action)).put("icon", it.icon).put("help", it.help).put("price", it.price)
                    .put("enabled", it.enabled).put("rivals", JSONArray(it.rivals)).put("tiles", JSONArray(it.tiles)).put("lands", it.lands).put("leaves", it.leaves).put("bag", it.bag)
            },
        ),
    )

    private companion object {
        /** Las que se ven de cada camino. */
        const val SHOWN_TILES = 8
    }
}
