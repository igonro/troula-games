package io.github.igonro.troulagames

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** Cada cuánto avanza el tiempo de los minijuegos, que lo lleva el anfitrión. */
const val MINI_TICK_MS = 500L
private const val TICKS_PER_SECOND = (1000 / MINI_TICK_MS).toInt()
private const val BOARD_CATEGORIES = 3
private const val BOARD_CATEGORIES_SECONDS = 60
private const val BOARD_QUESTION_SECONDS = 15

/** Los juegos que se pueden meter en el tablero cuando hay un móvil por persona. */
val RoomMinis = mapOf(
    Game.PALABRAS to Mini(R.string.mini_palabras, 3, R.string.mini_team_palabras),
    Game.IMPOSTOR to Mini(R.string.mini_impostor, 3, byTeams = false),
    Game.RONDAS to Mini(R.string.mini_rondas, 3, R.string.mini_team_rondas),
    Game.BOMBA to Mini(R.string.mini_room_bomba),
    Game.ARTISTA to Mini(R.string.mini_artista, 4, byTeams = false),
    Game.PREGUNTAS to Mini(R.string.mini_preguntas),
    Game.PISTA to Mini(R.string.mini_pista, 3, byTeams = false),
    Game.RESPUESTAS to Mini(R.string.mini_respuestas, 3),
    Game.REBANO to Mini(R.string.mini_rebano, 4),
    Game.GATILLO to Mini(R.string.mini_gatillo),
    Game.CATEGORIAS to Mini(R.string.mini_categorias),
    Game.DIBUJA to Mini(R.string.mini_room_dibuja, 3),
    Game.PREFIERES to Mini(R.string.mini_room_prefieres),
)

fun createRoomMini(esmorga: Esmorga, decks: Decks): RoomGame {
    val names = esmorga.names
    val active = esmorga.active
    val team = esmorga.side.members
    return when (val game = esmorga.game) {
        Game.PALABRAS -> RaceRoom(names, active, team) { drawPalabras(decks, PalabrasDeck.CLASSIC) }
        Game.RONDAS -> RaceRoom(names, active, team) { drawMime(decks) }
        Game.BOMBA -> {
            val syllable = Random.nextBoolean()
            BombaRoom(names, active, syllable, (15..45).random()) { drawBomba(decks, syllable) }
        }
        Game.PREFIERES -> PrefieresRoom(names, active, decks.draw("dilemas", decks.cards(R.raw.dilemas)))
        Game.IMPOSTOR -> ImpostorRoom(dealImpostor(names, ImpostorOptions(), decks).copy(singleVote = true))
        Game.ARTISTA -> ArtistaRoom(dealArtista(names, ArtistaOptions(laps = 1), decks))
        Game.PREGUNTAS, Game.GATILLO -> QuizRoom(names, race = game == Game.GATILLO, BOARD_QUESTIONS, BOARD_QUESTION_SECONDS) { drawQuestion(decks) }
        Game.PISTA -> PistaRoom(names, 1, active) { cardTitle(decks.draw("temas", decks.themed(SimpleThemes))) }
        Game.RESPUESTAS -> RespuestasRoom(names, 1) { decks.draw("curiosidades", decks.cards(R.raw.curiosidades)) }
        Game.REBANO -> RebanoRoom(names, single = true) { decks.draw("rebano", decks.cards(R.raw.rebano)) }
        Game.CATEGORIAS -> CategoriasRoom(names, 1, BOARD_CATEGORIES, BOARD_CATEGORIES_SECONDS) { count ->
            decks.draw("basta", decks.cards(R.raw.basta), count)
        }
        Game.DIBUJA -> DibujaRoom(names, 1, turns = 1, active) { cardTitle(decks.draw("temas", decks.themed(DrawingThemes))) }
        else -> error("$game no está en el tablero")
    }
}

/**
 * Una persona explica o hace mímica. Va marcando quién acierta y cobran las dos. Por equipos solo adivina el suyo,
 * [team], y los rivales ven la carta para vigilar.
 */
class RaceRoom(
    private val names: List<String>,
    private val active: Int,
    private val team: List<Int> = listOf(active),
    private val draw: () -> String,
) : RoomGame {
    private val byTeams = team.size > 1
    private var card = draw()
    private var hits = emptyList<Int>()
    private var ticks = MINI_SECONDS * TICKS_PER_SECOND

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (ticks > 0) null else names.indices.map { if (it == active) hits.size else hits.count { hit -> hit == it } }

    override fun tick() {
        ticks--
    }

    override fun act(player: Int, action: JSONObject) {
        if (player != active) return
        val guesser = action.optInt("hit", -1)
        when {
            guesser in names.indices && (guesser == active) == byTeams -> {
                hits = hits + guesser
                card = draw()
            }
            action.has("undo") -> hits = hits.dropLast(1)
            action.has("pass") -> card = draw()
        }
    }

    override fun view(player: Int): JSONObject = JSONObject().put("phase", "PLAY").put("name", names[active]).put("active", active)
        .put("plays", player == active).put("left", (ticks + 1) / TICKS_PER_SECOND).put("hits", hits.size)
        .put("last", if (byTeams) "" else hits.lastOrNull()?.let(names::get).orEmpty())
        .also {
            if (player == active || (byTeams && player !in team)) it.put("card", card)
            // Por equipos basta con un botón.
            if (player == active) it.put("names", JSONArray(if (byTeams) emptyList() else names))
        }
}

@Composable
fun RaceScreen(game: Game, play: RoomPlay) {
    val view = play.view
    val effects = play.party.effects
    val plays = view.getBoolean("plays")
    val hits = view.getInt("hits")
    fun send(key: String, value: Any = true) = play.send(JSONObject().put(key, value))
    LaunchedEffect(hits) { if (hits > 0) effects.hit() }
    PlayScreen(
        game,
        playing = true,
        play.onLeave,
        step = view.optString("card"),
        actions = {
            if (!plays) return@PlayScreen
            val names = view.getJSONArray("names").strings()
            if (names.isEmpty()) {
                BigButton(stringResource(R.string.mini_team_hit), { send("hit", view.getInt("active")) })
            } else {
                Hint(stringResource(R.string.mini_who_guessed))
                Names(names, view.getInt("active")) { send("hit", it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton({ send("undo") }, Modifier.weight(1f), enabled = hits > 0) { Text(stringResource(R.string.mini_undo_hit, hits)) }
                TextButton({ send("pass") }, Modifier.weight(1f)) { Text(stringResource(R.string.pass)) }
            }
        },
    ) {
        Clock(view.getInt("left"), effects)
        val watches = !plays && view.has("card")
        if (watches) Hint(stringResource(if (game == Game.PALABRAS) R.string.mini_watch_words else R.string.mini_watch_mime, view.getString("name")))
        when {
            !plays && !watches -> {
                Headline(stringResource(if (game == Game.PALABRAS) R.string.mini_explains else R.string.mini_mimes, view.getString("name")))
                val last = view.getString("last")
                if (last.isNotEmpty()) Hint(stringResource(R.string.dibuja_guessed, last))
            }
            game == Game.PALABRAS -> PalabrasCard(view.getString("card"))
            else -> {
                WordCard(view.getString("card"), game.color)
                if (plays) Hint(stringResource(R.string.mini_mime))
            }
        }
    }
}

/** La bomba va de móvil en móvil y pierde quien la tenga cuando explota. */
class BombaRoom(private val names: List<String>, first: Int, private val syllable: Boolean, fuse: Int, private val draw: () -> String) : RoomGame {
    private var prompt = draw()
    private var holder = first
    private var ticks = fuse * TICKS_PER_SECOND
    private var closed = false

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (closed) names.indices.map { if (it == holder) -BOMB_COINS else BOMB_COINS } else null

    override fun tick() {
        if (ticks > 0) ticks--
    }

    override fun act(player: Int, action: JSONObject) {
        when {
            ticks == 0 -> closed = player == 0 && action.has("next")
            player != holder -> Unit
            action.has("change") -> prompt = draw()
            action.has("pass") -> holder = (holder + 1) % names.size
        }
    }

    override fun view(player: Int): JSONObject = JSONObject().put("phase", if (ticks > 0) "PLAY" else "BOOM")
        .put("prompt", prompt).put("syllable", syllable).put("name", names[holder]).put("holds", player == holder)
}

@Composable
fun BombaScreen(play: RoomPlay) {
    val view = play.view
    val effects = play.party.effects
    val boom = view.getString("phase") == "BOOM"
    val holds = view.getBoolean("holds")
    val syllable = view.getBoolean("syllable")
    val name = view.getString("name")
    fun send(key: String) = play.send(JSONObject().put(key, true))
    LaunchedEffect(boom, holds) {
        if (boom) effects.boom()
        while (holds && !boom) {
            effects.tick()
            delay(1000)
        }
    }
    PlayScreen(
        Game.BOMBA,
        playing = true,
        play.onLeave,
        step = listOf(boom, holds),
        actions = {
            if (boom) {
                HostNext(play)
            } else if (holds) {
                SecondaryButton(stringResource(if (syllable) R.string.bomba_change_syllable else R.string.bomba_change), { send("change") })
                BigButton(stringResource(R.string.mini_bomba_pass), { send("pass") })
            }
        },
    ) {
        if (boom) {
            Headline(stringResource(R.string.bomba_boom))
            Hint(stringResource(R.string.mini_bomba_had, name))
            return@PlayScreen
        }
        Headline(if (holds) stringResource(R.string.mini_bomba_yours) else stringResource(R.string.mini_bomba_has, name))
        // Quien no la tiene también ve lo que hay que decir, para ir pensando.
        WordCard(view.getString("prompt"), Game.BOMBA.color) {
            if (holds) Icon(painterResource(R.drawable.game_bomba), null, Modifier.size(96.dp))
        }
        Hint(stringResource(if (syllable) R.string.mini_bomba_syllables else R.string.mini_bomba_categories))
    }
}

/** Quien ha caído en la casilla predice lo que votará la mayoría en secreto. */
class PrefieresRoom(private val names: List<String>, private val active: Int, card: String) : RoomGame {
    private val options = listOf(cardTitle(card), card.substringAfter(':').trim())
    private val choices = mutableMapOf<Int, Int>()
    private var shown = false
    private var closed = false

    private fun votes(option: Int) = choices.filter { (player, choice) -> player != active && choice == option }.keys.sorted()

    /** La otra persona, si solo juegan dos. */
    private val rival = names.filterIndexed { player, _ -> player != active }.singleOrNull()
    private val right: Boolean
        get() = choices[active]?.let { votes(it).size > votes(1 - it).size } == true

    override val coins
        get() = if (closed) names.indices.map { if (it == active) (if (right) GUESSER_COINS else 0) else if (right) 0 else 1 } else null

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        if (shown) {
            closed = isHost && action.has("next")
            return
        }
        val choice = action.optInt("choice", -1)
        if (choice in options.indices && player !in choices) choices[player] = choice
        shown = choices.size == names.size || (isHost && action.has("force"))
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", if (shown) "RESULT" else "WRITE").put("options", JSONArray(options))
            .put("name", names[active]).put("rival", rival.orEmpty()).put("predicts", player == active)
        if (!shown) return view.put("done", player in choices).put("waiting", JSONArray((names.indices - choices.keys).map(names::get)))
        return view.put("bet", choices[active] ?: -1).put("right", right)
            .put("voters", JSONArray(options.indices.map { option -> JSONArray(votes(option).map(names::get)) }))
    }
}

@Composable
fun PrefieresScreen(play: RoomPlay) {
    val view = play.view
    val shown = view.getString("phase") == "RESULT"
    val done = view.optBoolean("done")
    val name = view.getString("name")
    PlayScreen(
        Game.PREFIERES,
        playing = true,
        play.onLeave,
        step = listOf(shown, done),
        actions = { if (shown) HostNext(play) else if (done) ForceButton(play) },
    ) {
        if (done && !shown) {
            Waiting(view.getJSONArray("waiting").strings())
            return@PlayScreen
        }
        when {
            shown -> Headline(stringResource(if (view.getBoolean("right")) R.string.mini_prefieres_right else R.string.mini_prefieres_wrong))
            view.getBoolean("predicts") -> Hint(prefieresBet(name, view.getString("rival").ifEmpty { null }))
            else -> Hint(stringResource(R.string.mini_prefieres_secret))
        }
        view.getJSONArray("options").strings().forEachIndexed { option, text ->
            if (option == 1) Hint(stringResource(R.string.prefieres_or))
            val mark = if (!shown || view.getInt("bet") != option) Mark.NONE else if (view.getBoolean("right")) Mark.RIGHT else Mark.WRONG
            PrefieresOption(text, mark, enabled = !shown, onClick = { play.send(JSONObject().put("choice", option)) }) {
                if (!shown) return@PrefieresOption
                if (view.getInt("bet") == option) Text(stringResource(R.string.mini_prefieres_says, name))
                Text(view.getJSONArray("voters").getJSONArray(option).strings().joinToString(", ").ifEmpty { "—" })
            }
        }
    }
}

/**
 * Duelo de reflejos en el que cada persona toca su móvil. Cada uno mide lo que tarda desde que se pone verde, así que
 * da igual que a alguno le llegue el aviso más tarde.
 */
class DuelRoom(private val names: List<String>, private val duelists: List<Int>, private val random: Random = Random) : RoomGame {
    private enum class Phase { READY, WAIT, GO, END }

    private var phase = Phase.READY
    private val ready = mutableSetOf<Int>()
    private var ticks = 0

    /** Milisegundos que ha tardado cada persona, o [EARLY] si ha tocado antes de tiempo. */
    private val times = mutableMapOf<Int, Int>()
    private var closed = false

    /** Quien no ha tocado todavía gana a quien se ha adelantado. */
    private val winner get() = duelists.minBy { times[it] ?: (EARLY - 1) }

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (closed) names.indices.map { if (it == winner) 1 else 0 } else null

    override fun tick() {
        if (phase != Phase.WAIT && phase != Phase.GO) return
        ticks--
        if (phase == Phase.WAIT && ticks == 0) {
            phase = Phase.GO
            ticks = MAX_GO_SECONDS * TICKS_PER_SECOND
        } else if (ticks <= 0 && times.isNotEmpty()) {
            phase = Phase.END
        }
    }

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.READY -> {
                if (player in duelists && action.has("done")) ready += player
                if (ready.size == duelists.size || (isHost && action.has("force"))) {
                    phase = Phase.WAIT
                    ticks = random.nextInt(2 * TICKS_PER_SECOND, 6 * TICKS_PER_SECOND)
                }
            }
            Phase.WAIT, Phase.GO -> if (player in duelists && player !in times && action.has("touch")) {
                // Un tiempo negativo indica que tocó sin que se hubiera puesto verde en su pantalla.
                val time = action.optInt("touch", -1)
                times[player] = if (time < 0) EARLY else time.coerceAtMost(EARLY - 2)
                if (time < 0 || times.size == duelists.size) phase = Phase.END
            }
            Phase.END -> closed = isHost && action.has("next")
        }
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("names", JSONArray(duelists.map(names::get))).put("plays", player in duelists)
            .put("done", if (phase == Phase.READY) player in ready else player in times)
        if (phase == Phase.READY) view.put("waiting", JSONArray((duelists - ready).map(names::get)))
        if (phase == Phase.END) {
            view.put("winner", names[winner]).put("early", duelists.find { times[it] == EARLY }?.let(names::get).orEmpty())
                .put("times", JSONArray(duelists.map { times[it]?.takeIf { time -> time < EARLY } ?: -1 }))
        }
        return view
    }

    private companion object {
        const val EARLY = Int.MAX_VALUE
        const val MAX_GO_SECONDS = 4
    }
}

@Composable
fun DuelScreen(play: RoomPlay) {
    val view = play.view
    val effects = play.party.effects
    val phase = view.getString("phase")
    val names = view.getJSONArray("names").strings()
    val plays = view.getBoolean("plays")
    val done = view.getBoolean("done")
    val go = phase == "GO"
    val since = remember(go) { SystemClock.uptimeMillis() }
    LaunchedEffect(phase) { if (phase == "GO" || phase == "END") effects.hit() }
    if (plays && !done && (go || phase == "WAIT")) {
        LeaveGuard(playing = true, play.onLeave) {
            DuelHalf(stringResource(R.string.duel_versus, names[0], names[1]), go, Modifier.fillMaxSize()) {
                play.send(JSONObject().put("touch", if (go) SystemClock.uptimeMillis() - since else -1))
            }
        }
        return
    }
    PlayScreen(
        Game.ESMORGA,
        playing = true,
        play.onLeave,
        step = phase,
        actions = {
            when (phase) {
                "READY" -> if (plays && !done) {
                    BigButton(stringResource(R.string.done), { play.send(JSONObject().put("done", true)) })
                } else {
                    ForceButton(play)
                }
                "END" -> HostNext(play)
            }
        },
    ) {
        if (phase != "END") {
            Headline(stringResource(R.string.duel_versus, names[0], names[1]))
            Hint(stringResource(if (plays) R.string.duel_room_help else R.string.duel_watch))
            if (phase == "READY" && (done || !plays)) Waiting(view.getJSONArray("waiting").strings())
            return@PlayScreen
        }
        Headline(stringResource(R.string.winner, view.getString("winner")))
        val early = view.getString("early")
        if (early.isNotEmpty()) Hint(stringResource(R.string.duel_early, early))
        val times = view.getJSONArray("times").ints()
        names.forEachIndexed { index, name ->
            if (times[index] >= 0) Hint(stringResource(R.string.duel_time, name, times[index]))
        }
    }
}
