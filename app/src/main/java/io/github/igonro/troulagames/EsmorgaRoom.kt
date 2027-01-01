package io.github.igonro.troulagames

import android.content.res.Resources
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.random.Random
import org.json.JSONArray
import org.json.JSONObject

/** Modo Esmorga con un móvil por persona. Los minijuegos son las partidas de varios móviles de cada juego. */
class EsmorgaRoom(
    private var game: Esmorga,
    private val games: List<Game>,
    private val resources: Resources,
    private val createQuiz: (Esmorga) -> RoomGame,
    private val createMini: (Esmorga) -> RoomGame,
) : RoomGame {
    private var mini: RoomGame? = null

    override val tickMs = MINI_TICK_MS

    override var bots = emptySet<Int>()
        set(value) {
            field = value
            mini?.bots = value
        }

    /** Sin nadie que pueda hablar o dibujar, esos juegos no salen. Por equipos, hace falta una pareja de personas en cada uno. */
    private val playable: List<Game>
        get() {
            val pairs = !game.teams || game.heads.all { head -> game.mates(head).count { game.sides[it].player !in bots } >= 2 }
            val able = if (pairs) games else games.filter { !RoomMinis.getValue(it).relay }.ifEmpty { SoloMinis.keys.toList() }
            return if (game.names.size - bots.size >= 2) able else (able - PersonGames).ifEmpty { able }
        }

    override fun botHint(player: Int) = mini?.botHint(player)

    override val wait: Wait?
        get() {
            val key = "${game.turn}-${game.moves}-${game.phase}-${game.used}-${game.bonuses.size}-${game.played}"
            mini?.let { return it.innerWait?.let { inner -> inner.copy(key = "$key-${inner.key}") } }
            return when (game.phase) {
                Phase.END, Phase.MINI, Phase.DUEL, Phase.QUIZ -> null
                Phase.REWARD, Phase.BONUS -> nextWait(key)
                // Avanzan solos cuando termina la animación en el móvil de quien juega. Esto es por si está bloqueado.
                Phase.MOVE -> animation(key, walkMs(game))
                Phase.PRIZE -> animation(key, PRIZE_MS)
                Phase.EVENT -> animation(key, EVENT_MS)
                // Primero se ve el aviso del minijuego.
                Phase.GAME -> (NOTICE_MS.toInt() / 1000 + 1).let { Wait(key, listOf(game.active), TURN_SECONDS + it, away = AWAY_SECONDS + it) }
                else -> Wait(key, listOf(game.active), TURN_SECONDS)
            }
        }

    private fun animation(key: String, ms: Long) = ((ms / 1000).toInt() + 6).let { Wait(key, listOf(game.active), it, Wait.Kind.AUTO, silent = true, away = it) }

    /** El tablero lo juega como un bot. */
    override fun skip(alone: Boolean) {
        val inner = mini
        if (inner != null) {
            inner.innerSkip(alone)
            return finishMini()
        }
        act(
            0,
            when (game.phase) {
                Phase.TURN -> act("roll" to true)
                Phase.MOVE, Phase.PRIZE, Phase.EVENT -> act("arrived" to game.moves)
                Phase.ASK -> act("ask" to game.asking!!.name, "pick" to game.ask.options.lastIndex)
                Phase.REWARD, Phase.BONUS -> act("next" to true)
                else -> esmorgaPlan(game, Random) ?: return
            },
        )
    }

    override fun tick() {
        // Los que no llevan el tiempo en el anfitrión no hacen nada.
        mini?.tick()
        finishMini()
    }

    override fun act(player: Int, action: JSONObject) {
        val current = mini
        if (current != null) {
            current.act(player, action)
            finishMini()
            return
        }
        val isHost = player == 0
        // El anfitrión puede jugar por quien haya perdido la conexión. Las monedas las reparte solo él.
        if (!isHost && (player != game.active || game.phase == Phase.REWARD || game.phase == Phase.BONUS)) return
        game = game.act(action, playable)
        mini = when (game.phase) {
            Phase.MINI -> createMini(game)
            Phase.DUEL -> DuelRoom(game.names, listOf(game.active, game.rivalPlayer))
            Phase.QUIZ -> createQuiz(game)
            else -> null
        }?.also { it.bots = bots }
    }

    private fun finishMini() {
        val coins = mini?.coins ?: return
        game = when (game.phase) {
            Phase.DUEL -> game.finishDuel(rivalWins = if (coins.all { it == 0 }) null else coins[game.rivalPlayer] > 0)
            Phase.QUIZ -> game.finishQuiz(hit = coins[game.active] > 0)
            else -> game.finishGame(coins)
        }
        mini = null
    }

    override fun view(player: Int): JSONObject {
        val winners = when (game.phase) {
            Phase.BONUS -> game.winnersOf(game.bonuses.first())
            Phase.END -> game.leaders
            else -> emptyList()
        }
        val view = JSONObject().put("acts", player == game.active).put("bot", game.active in bots).put("name", game.names[game.active]).put("state", game.toJson())
            .put("winners", JSONArray(winners)).put("map", EsmorgaTexts(game, resources).toJson()).put("signs", JSONArray(game.signs)).put("danger", JSONArray(game.danger)).put("landings", JSONArray(game.landings)).put("faces", game.faces.last)
            .put("usable", JSONArray(game.usable.distinct().map { JSONObject().put("name", it.name).put("rivals", JSONArray(if (it.needsTarget) game.targets(it) else emptyList<Int>())).put("bag", it == Item.GULL) }))
        mini?.let { view.put("mini", it.view(player)) }
        return view
    }
}

@Composable
fun EsmorgaRoomScreen(play: RoomPlay) {
    val game = remember(play.view) { esmorgaFromJson(play.view.getJSONObject("state")) }
    val mini = play.view.optJSONObject("mini")
    if (mini != null) {
        // Cada minijuego empieza de cero aunque sea el mismo que el anterior.
        key(game.played) {
            val inner = play.copy(view = mini, onBoard = true)
            when (game.phase) {
                Phase.DUEL -> DuelScreen(inner)
                Phase.QUIZ -> StarQuizScreen(inner)
                else -> RoomGameScreen(game.game!!, inner)
            }
        }
        return
    }
    val name = game.names[game.active]
    // Se renueva en cada turno para no jugar por otra persona sin querer.
    var standsIn by rememberSaveable(game.turn, game.current) { mutableStateOf(false) }
    val hostOnly = game.phase == Phase.REWARD || game.phase == Phase.BONUS
    val canAct = if (hostOnly) play.isHost else play.view.getBoolean("acts") || standsIn
    EsmorgaScreen(
        play.party,
        game,
        RoomMinis,
        play.send,
        play.onLeave,
        me = play.you,
        endActions = { RoomEndActions(play) },
        waiting = if (canAct) {
            null
        } else {
            {
                Hint(stringResource(if (hostOnly) R.string.host_continues else R.string.esmorga_waiting, if (hostOnly) play.hostName else name))
                if (play.isHost && !hostOnly && !play.view.optBoolean("bot")) TextButton({ standsIn = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.esmorga_stand_in, name)) }
            }
        },
    )
}
