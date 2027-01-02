package io.github.igonro.troulagames

import android.os.SystemClock
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** Cada cuánto avanza el tiempo de los minijuegos, que lo lleva el anfitrión. */
const val MINI_TICK_MS = 500L
private const val TICKS_PER_SECOND = (1000 / MINI_TICK_MS).toInt()

fun ticksIn(seconds: Int) = seconds * TICKS_PER_SECOND
fun secondsIn(ticks: Int) = (ticks + 1) / TICKS_PER_SECOND

private const val BOARD_CATEGORIES = 3
private const val BOARD_CATEGORIES_SECONDS = 60
private const val BOARD_QUESTION_SECONDS = 15

/** Los juegos que se pueden meter en el tablero cuando hay un móvil por persona. */
val RoomMinis = mapOf(
    Game.PALABRAS to Mini(R.string.mini_palabras, 3, R.string.mini_team_palabras, relay = true),
    Game.IMPOSTOR to Mini(R.string.mini_impostor, 3, byTeams = false),
    Game.RONDAS to Mini(R.string.mini_rondas, 3, R.string.mini_team_rondas, relay = true),
    Game.BOMBA to Mini(R.string.mini_room_bomba),
    Game.ARTISTA to Mini(R.string.mini_artista, 4, byTeams = false),
    Game.PREGUNTAS to Mini(R.string.mini_preguntas),
    Game.FRENTE to Mini(R.string.mini_room_frente, 3, R.string.mini_team_room_frente, relay = true),
    Game.SINTONIA to Mini(R.string.mini_room_sintonia, 3, R.string.mini_team_room_sintonia, relay = true),
    Game.RESPUESTAS to Mini(R.string.mini_respuestas, 3, R.string.mini_team_respuestas),
    Game.REBANO to Mini(R.string.mini_rebano, 4, byTeams = false),
    Game.GATILLO to Mini(R.string.mini_gatillo, teamHelp = R.string.mini_team_gatillo),
    Game.CATEGORIAS to Mini(R.string.mini_categorias),
    Game.FLASH to Mini(R.string.mini_flash),
    Game.DIBUJA to Mini(R.string.mini_room_dibuja, 3, R.string.mini_team_room_dibuja, relay = true),
    Game.PREFIERES to Mini(R.string.mini_prefieres, 3, byTeams = false),
) + SoloMinis

/** Juegos en los que hay que dibujar o decir algo en voz alta, así que un bot no puede hacerlo todo. */
val PersonGames = TalkGames + setOf(Game.DIBUJA, Game.DIEZ, Game.ROSCO, Game.SUELTALA)

/** Quién juega por cada equipo en los juegos con un protagonista. Cada ronda empieza un equipo distinto. */
fun Esmorga.speakers(skip: Set<Int> = emptySet()) = heads.let { all -> List(all.size) { all[(round - 1 + it) % all.size] } }.map { sides[speaker(it, skip)].player }

/**
 * A los [bots] no les toca dibujar ni dar pistas: lo hace una persona de su equipo o, si no hay equipos, otra, y se van turnando.
 */
fun createRoomMini(esmorga: Esmorga, decks: Decks, bots: Set<Int> = emptySet()): RoomGame {
    val game = esmorga.game!!
    if (RoomMinis[game]?.relay != true) return createMini(esmorga, decks, esmorga.active, emptyList(), bots)
    if (!esmorga.teams) {
        val people = esmorga.names.indices - bots
        val active = if (bots.isEmpty() || esmorga.active in people || people.isEmpty()) esmorga.active else people[esmorga.played % people.size]
        return createMini(esmorga, decks, active, emptyList(), bots)
    }
    val teamNames = decks.resources.getStringArray(R.array.team_names)
    return RelayRoom(esmorga.names, esmorga.teamOf, teamNames.toList(), esmorga.speakers(bots)) { active, bots ->
        createMini(esmorga, decks, active, esmorga.teamOf.let { teams -> esmorga.names.indices.filter { teams[it] == teams[active] } }, bots)
    }
}

/** Un minijuego en el que [active] es el protagonista. Por equipos, [team] es el suyo. */
private fun createMini(esmorga: Esmorga, decks: Decks, active: Int, team: List<Int>, bots: Set<Int>): RoomGame {
    val names = esmorga.names
    val teams = team.isNotEmpty()
    val sides = esmorga.teamOf
    // Quienes van después del protagonista, en orden. Por equipos, solo los suyos.
    val others = List(names.size - 1) { (active + 1 + it) % names.size }.filter { !teams || it in team }
    // Los que pueden dar pistas o vigilar.
    val speakers = peopleIn(others, bots)
    return when (val game = esmorga.game!!) {
        Game.PALABRAS -> RaceRoom(names, active, team.ifEmpty { listOf(active) }, watcher = if (teams || speakers.size < 2) -1 else speakers.random(), bots = bots) { drawPalabras(decks, PalabrasDeck.CLASSIC) }
        Game.RONDAS -> RaceRoom(names, active, team.ifEmpty { listOf(active) }, bots = bots) { drawMime(decks) }
        Game.BOMBA -> {
            val syllable = Random.nextBoolean()
            BombaRoom(names, active, syllable, List(BOMBS) { BoardFuse.random() }, sides) { drawBomba(decks, syllable) }
        }
        Game.PREFIERES -> PrefieresRoom(names, active, decks.draw("dilemas", decks.cards(R.raw.dilemas)))
        Game.IMPOSTOR -> ImpostorRoom(dealImpostor(names, ImpostorOptions(), decks).copy(singleVote = true))
        Game.ARTISTA -> ArtistaRoom(dealArtista(names, ArtistaOptions(laps = 1), decks).shuffled())
        Game.PREGUNTAS, Game.GATILLO -> QuizRoom(names, race = game == Game.GATILLO, BOARD_QUESTIONS, BOARD_QUESTION_SECONDS, sides = sides) { drawQuestion(decks) }
        Game.FRENTE -> FrenteRoom(names, active, speakers, teams, cardTitle(decks.draw("temas", decks.themed(SimpleThemes))))
        Game.SINTONIA -> SintoniaRoom(names, active, if (teams) speakers.take(1) else others, teams) { decks.draw("escalas", decks.cards(R.raw.escalas)) to (5..95).random() }
        Game.RESPUESTAS -> RespuestasRoom(names, 1, sides) { decks.draw("curiosidades", decks.cards(R.raw.curiosidades)) }
        Game.REBANO -> RebanoRoom(names, single = true) { decks.draw("rebano", decks.cards(R.raw.rebano)) }
        Game.CATEGORIAS -> CategoriasRoom(names, 1, BOARD_CATEGORIES, BOARD_CATEGORIES_SECONDS, sides) { count ->
            decks.draw("basta", decks.cards(R.raw.basta), count)
        }
        Game.DIBUJA -> DibujaRoom(names, 1, turns = 1, active, onBoard = true, team = team) { cardTitle(decks.draw("temas", decks.themed(DrawingThemes))) }
        Game.FLASH -> BingoFlashRoom(names)
        else -> createSolo(game, names)
    }
}

/**
 * El mismo juego una vez por equipo, con palabras distintas y el mismo tiempo. Antes de cada vez se dice a quién le toca y, al final, cómo
 * ha quedado. [speakers] es el protagonista de cada equipo, en orden, y [create] prepara su partida. Si al llegarle el turno no está,
 * le sustituye un compañero.
 */
class RelayRoom(
    private val names: List<String>,
    /** Equipo de cada persona. */
    private val teams: List<Int>,
    private val teamNames: List<String>,
    speakers: List<Int>,
    private val create: (active: Int, bots: Set<Int>) -> RoomGame,
) : RoomGame {
    private val scores = mutableListOf<Int>()
    private var game: RoomGame? = null
    private var closed = false
    private val speakers = speakers.toMutableList()
    private val speaker get() = speakers.getOrNull(scores.size)

    /** Quienes no han respondido al tocarles empezar. */
    private val missed = mutableSetOf<Int>()

    override var bots = emptySet<Int>()
        set(value) {
            field = value
            game?.bots = value
            // Si ya no queda otro, vale quien antes no respondió.
            if (game == null && speaker in value && !replace()) {
                missed.clear()
                replace()
            }
        }

    override val tickMs = MINI_TICK_MS

    /** Cada persona lleva lo que ha conseguido su equipo. */
    override val coins get() = if (closed) teams.map { team -> scores[speakers.indexOfFirst { teams[it] == team }] } else null

    override val wait: Wait?
        get() {
            val step = "relay${scores.size}-$speaker"
            game?.let { return it.innerWait?.let { inner -> inner.copy(key = "$step-${inner.key}") } }
            return if (closed) null else speaker?.let { Wait(step, listOf(it), READY_SECONDS, Wait.Kind.READY) } ?: nextWait(step)
        }

    override fun botHint(player: Int) = game?.botHint(player)

    override fun tick() {
        game?.tick()
        finish()
    }

    override fun skip(alone: Boolean) {
        val current = game
        when {
            current != null -> current.innerSkip(alone)
            speaker == null -> closed = true
            else -> {
                missed += speaker!!
                if (alone || !replace()) begin()
            }
        }
        finish()
    }

    override fun act(player: Int, action: JSONObject) {
        val current = game
        when {
            current != null -> current.act(player, action)
            speaker == null -> closed = player == 0 && action.has("next")
            player == speaker && action.optInt("begin", -1) == scores.size -> begin()
        }
        finish()
    }

    /** Pasa el turno al siguiente compañero que pueda jugar, si queda alguno. */
    private fun replace(): Boolean {
        val now = speaker ?: return false
        val next = (1 until names.size).map { (now + it) % names.size }.firstOrNull { teams[it] == teams[now] && it !in bots && it !in missed } ?: return false
        speakers[scores.size] = next
        return true
    }

    private fun begin() {
        game = create(speaker!!, bots).also { it.bots = bots }
    }

    private fun finish() {
        val coins = game?.coins ?: return
        scores += coins[speaker!!]
        game = null
        missed.clear()
        if (speaker in bots) replace()
    }

    /** Con «heat», la vez que se juega, para que nada de la anterior pase a la siguiente. */
    override fun view(player: Int): JSONObject = (game?.view(player) ?: ScreenBuilder().apply {
        val next = speaker
        if (next == null) big("Resultado") else {
            card(teamNames[teams[next]], if (player == next) "Te toca" else "Juega ${names[next]}", TeamColors[teams[next]], filled = true)
        }
        if (scores.isNotEmpty()) panel("", scores.mapIndexed { index, score -> Line(teamNames[teams[speakers[index]]], "$score") })
        when {
            next == null -> if (player == 0) main("Siguiente", act("next" to true)) else note("${names[0]} decide cuándo continuar.")
            player == next -> main("Empezar", act("begin" to scores.size))
            else -> waiting(listOf(names[next]))
        }
    }.build().put("phase", "PLAY").put("step", "relay${scores.size}")).put("heat", scores.size)

    private companion object {
        const val READY_SECONDS = 30
    }
}

/**
 * Una persona explica o hace mímica. Va marcando quién acierta y cobran las dos. Por equipos solo adivina el suyo,
 * [team], y los rivales ven la carta para vigilar. Si no, en Censurados vigila [watcher], que no adivina.
 */
class RaceRoom(
    private val names: List<String>,
    private val active: Int,
    private val team: List<Int> = listOf(active),
    private val watcher: Int = -1,
    override var bots: Set<Int> = emptySet(),
    private val draw: () -> String,
) : RoomGame {
    private val byTeams = team.size > 1
    private val watchers = if (byTeams) names.indices - team.toSet() else listOf(watcher)
    private val guessers get() = if (byTeams) emptyList() else peopleIn(names.indices - active - watcher, bots)
    private var card = draw()

    /** Cartas que han salido. Las acciones dicen a cuál se refieren, por si dos personas tocan a la vez. */
    private var number = 0
    private var log = emptyList<Int>()
    private var ticks = ticksIn(MINI_SECONDS)
    private val passes get() = if (watcher < 0) MAX_PASSES else MAX_PASSES - log.count { it == RACE_PASS }

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (ticks > 0) null else raceCoins(log, names.size, active, watcher)
    override val lead get() = active

    override fun tick() {
        ticks--
    }

    override val wait: Wait? get() = if (ticks > 0) Wait("race", listOf(active), MINI_SECONDS, silent = true) else null

    override fun skip(alone: Boolean) {
        ticks = 0
    }

    private fun next() {
        card = draw()
        number++
    }

    override fun act(player: Int, action: JSONObject) {
        if (action.optInt("card", -1) != number) return
        if (player in watchers && action.has("foul")) {
            if (watcher >= 0) log = log + RACE_FOUL
            next()
        }
        if (player != active) return
        val guesser = action.optInt("hit", -1)
        when {
            guesser in guessers || (byTeams && guesser == active) -> {
                log = log + guesser
                next()
            }
            action.has("undo") -> log = log.dropLast(1)
            action.has("pass") && passes > 0 -> {
                if (watcher >= 0) log = log + RACE_PASS
                next()
            }
        }
    }

    override fun view(player: Int): JSONObject = JSONObject().put("phase", "PLAY").put("name", names[active]).put("active", active)
        .put("plays", player == active).put("watches", player in watchers).put("left", secondsIn(ticks)).put("number", number)
        .put("hits", log.count { it >= 0 }).put("watched", log.count { it < 0 }).put("watcher", names.getOrNull(watcher).orEmpty())
        .put("last", if (byTeams) "" else log.lastOrNull { it >= 0 }?.let(names::get).orEmpty())
        .also {
            if (player == active || player in watchers) it.put("card", card)
            if (player == active) it.put("names", JSONArray(names)).put("guessers", JSONArray(guessers)).put("passes", passes)
        }
}

@Composable
fun RaceScreen(game: Game, play: RoomPlay) {
    val view = play.view
    val effects = play.party.effects
    val plays = view.getBoolean("plays")
    val hits = view.getInt("hits")
    val watched = view.getInt("watched")
    val watcher = view.getString("watcher")
    val watches = view.getBoolean("watches")
    fun send(key: String, value: Any = true) = play.send(JSONObject().put(key, value).put("card", view.getInt("number")))
    LaunchedEffect(hits) { if (hits > 0) effects.hit() }
    LaunchedEffect(watched) { if (watched > 0) effects.foul() }
    PlayScreen(
        game,
        playing = true,
        play.onLeave,
        step = view.optString("card"),
        actions = {
            if (watches) BigButton(stringResource(if (game == Game.PALABRAS) R.string.mini_foul_words else R.string.mini_foul_mime), { send("foul") })
            if (!plays) return@PlayScreen
            val guessers = view.getJSONArray("guessers").ints()
            if (guessers.isEmpty()) {
                BigButton(stringResource(R.string.mini_team_hit), { send("hit", view.getInt("active")) })
            } else {
                Hint(stringResource(R.string.mini_who_guessed))
                val names = view.getJSONArray("names").strings()
                Names(names, names.indices - guessers.toSet()) { send("hit", it) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val passes = view.getInt("passes")
                TextButton({ send("undo") }, Modifier.weight(1f), enabled = hits + watched > 0) { Text(stringResource(R.string.undo)) }
                TextButton({ send("pass") }, Modifier.weight(1f), enabled = passes > 0) {
                    Text(if (watcher.isEmpty()) stringResource(R.string.pass) else stringResource(R.string.pass_left, passes))
                }
            }
        },
    ) {
        Clock(view.getInt("left"), effects)
        RaceScore(hits, watched, watcher)
        if (watches) Hint(stringResource(if (game == Game.PALABRAS) R.string.mini_watch_words else R.string.mini_watch_mime, view.getString("name")))
        when {
            !plays && !watches -> {
                Text(if (game == Game.PALABRAS) "🗣️" else "🎭", Modifier.fillMaxWidth().clearAndSetSemantics {}, textAlign = TextAlign.Center, fontSize = 96.sp)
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

/** La bomba va de móvil en móvil y pierde quien la tenga cuando explota. Hay tantas explosiones como [fuses]. */
class BombaRoom(
    private val names: List<String>,
    first: Int,
    private val syllable: Boolean,
    private val fuses: List<Int>,
    private val sides: List<Int> = names.indices.toList(),
    private val draw: () -> String,
) : RoomGame {
    private var prompt = draw()
    private var holder = first

    /** Veces que ha cambiado de manos. */
    private var passed = 0
    private var losers = emptyList<Int>()
    private var ticks = ticksIn(fuses.first())

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (losers.size == fuses.size) bombCoins(losers, sides) else null

    override fun tick() {
        if (ticks > 0) ticks--
    }

    // Con la bomba en la mano no se avisa: ya tiene prisa. A quien no está, le explota o pasa de largo.
    override val wait: Wait?
        get() = when {
            coins != null -> null
            ticks == 0 -> nextWait("boom${losers.size}")
            else -> Wait("${losers.size}-$passed", listOf(holder), TURN_SECONDS, silent = true)
        }

    override fun skip(alone: Boolean) = if (ticks == 0) act(0, act("next" to true)) else pass()

    private fun pass() {
        holder = (holder + 1) % names.size
        passed++
    }

    override fun act(player: Int, action: JSONObject) {
        when {
            ticks == 0 -> if (player == 0 && action.has("next")) {
                // Empieza la siguiente quien acaba de perder.
                losers = losers + holder
                fuses.getOrNull(losers.size)?.let {
                    ticks = ticksIn(it)
                    prompt = draw()
                }
            }
            player != holder -> Unit
            action.has("change") -> prompt = draw()
            action.has("pass") -> pass()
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
            BoomHeadline()
            Hint(stringResource(R.string.mini_bomba_had, name))
            return@PlayScreen
        }
        Headline(if (holds) stringResource(R.string.mini_bomba_yours) else stringResource(R.string.mini_bomba_has, name))
        // Quien no la tiene también ve lo que hay que decir, para ir pensando.
        WordCard(view.getString("prompt"), Game.BOMBA.color)
        Bomb(0, Modifier.size(if (holds) 150.dp else 104.dp).align(Alignment.CenterHorizontally))
        Hint(stringResource(if (syllable) R.string.mini_bomba_syllables else R.string.mini_bomba_categories))
    }
}

/** Quien ha caído elige en secreto y los demás intentan adivinarlo. */
class PrefieresRoom(private val names: List<String>, private val active: Int, card: String) : RoomGame {
    private val options = listOf(cardTitle(card), card.substringAfter(':').trim())
    private val choices = mutableMapOf<Int, Int>()
    private var shown = false
    private var closed = false

    private fun votes(option: Int) = choices.filter { (player, choice) -> player != active && choice == option }.keys.sorted()
    private val hits get() = choices[active]?.let(::votes).orEmpty()

    override val coins
        get() = if (closed) names.indices.map { if (it == active) sharedCoins(hits.size, names.size - 1) else if (it in hits) KNOWN_COINS else 0 } else null
    override val lead get() = active

    override val wait: Wait?
        get() = if (closed) null else if (shown) nextWait("result") else Wait("write", names.indices - choices.keys, TURN_SECONDS)

    override fun skip(alone: Boolean) = act(0, act((if (shown) "next" else "force") to true))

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
        val view = JSONObject().put("phase", if (shown) "RESULT" else "WRITE").put("options", JSONArray(options)).put("name", names[active])
            .put("chooses", player == active)
        if (!shown) return view.put("done", player in choices).put("waiting", JSONArray((names.indices - choices.keys).map(names::get)))
        return view.put("answer", choices[active] ?: -1).put("yours", choices[player] ?: -1).put("hits", hits.size).put("guessers", names.size - 1)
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
        actions = { if (shown) HostNext(play) },
    ) {
        if (done && !shown) {
            Waiting(view.getJSONArray("waiting").strings())
            return@PlayScreen
        }
        when {
            shown -> Headline(stringResource(R.string.mini_prefieres_hits, view.getInt("hits"), view.getInt("guessers")))
            view.getBoolean("chooses") -> Hint(stringResource(R.string.mini_prefieres_choose, name))
            else -> Headline(stringResource(R.string.mini_prefieres_guess, name))
        }
        val voters = List(2) { if (shown) view.getJSONArray("voters").getJSONArray(it).strings() else emptyList() }
        Dilemma(
            view.getJSONArray("options").strings(),
            voters.map { it.size },
            List(2) { if (!shown) Mark.NONE else if (view.getInt("answer") == it) Mark.RIGHT else if (view.getInt("yours") == it) Mark.WRONG else Mark.NONE },
            if (shown) null else { option -> play.send(JSONObject().put("choice", option)) },
        ) { option ->
            if (!shown) return@Dilemma
            if (view.getInt("answer") == option) Text(stringResource(R.string.mini_prefieres_says, name), style = MaterialTheme.typography.titleMedium)
            if (voters[option].isNotEmpty()) Text(stringResource(R.string.mini_prefieres_voters, voters[option].joinToString(", ")), textAlign = TextAlign.Center)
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
    private var repeats = 0

    /** Los dos han tardado lo mismo: se repite. */
    private val tied get() = times.size == duelists.size && times.values.distinct().size == 1

    /** Quien no ha tocado todavía gana a quien se ha adelantado. Es null si no ha tocado nadie o si hay empate. */
    private val winner get() = if (times.isEmpty() || tied) null else duelists.minBy { times[it] ?: (EARLY - 1) }

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (closed) names.indices.map { if (it == winner) 1 else 0 } else null

    override val wait: Wait?
        get() = when (phase) {
            Phase.READY -> Wait("ready$repeats", duelists - ready, 30, Wait.Kind.READY)
            Phase.END -> if (closed) null else nextWait("end$repeats")
            // Lo lleva el reloj del juego.
            Phase.WAIT, Phase.GO -> null
        }

    override fun skip(alone: Boolean) {
        if (phase == Phase.READY) return act(0, act("force" to true))
        // Dos ausentes empatarían siempre.
        if (alone && tied) closed = true else act(0, act("next" to true))
    }

    override fun tick() {
        if (phase != Phase.WAIT && phase != Phase.GO) return
        ticks--
        if (phase == Phase.WAIT && ticks == 0) {
            phase = Phase.GO
            ticks = ticksIn(MAX_GO_SECONDS)
        } else if (ticks <= 0 && times.isNotEmpty() || ticks <= -ticksIn(NOBODY_SECONDS)) {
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
                    ticks = random.nextInt(ticksIn(2), ticksIn(6))
                }
            }
            Phase.WAIT, Phase.GO -> if (player in duelists && player !in times && action.has("touch")) {
                // Un tiempo negativo indica que tocó sin que se hubiera puesto verde en su pantalla.
                val time = action.optInt("touch", -1)
                times[player] = if (time < 0) EARLY else time.coerceAtMost(EARLY - 2)
                if (time < 0 || times.size == duelists.size) phase = Phase.END
            }
            Phase.END -> if (isHost && action.has("next")) {
                if (tied) {
                    ready.clear()
                    times.clear()
                    repeats++
                    phase = Phase.READY
                } else {
                    closed = true
                }
            }
        }
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("names", JSONArray(duelists.map(names::get))).put("plays", player in duelists)
            .put("done", if (phase == Phase.READY) player in ready else player in times)
        if (phase == Phase.READY) view.put("waiting", JSONArray((duelists - ready).map(names::get)))
        if (phase == Phase.END) {
            view.put("winner", winner?.let(names::get).orEmpty()).put("tied", tied).put("early", duelists.find { times[it] == EARLY }?.let(names::get).orEmpty())
                .put("times", JSONArray(duelists.map { times[it]?.takeIf { time -> time < EARLY } ?: -1 }))
        }
        return view
    }

    private companion object {
        const val EARLY = Int.MAX_VALUE
        const val MAX_GO_SECONDS = 4

        /** Lo que se espera de más si no ha tocado nadie. */
        const val NOBODY_SECONDS = 6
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
                }
                "END" -> HostNext(play, if (view.getBoolean("tied")) R.string.duel_repeat else R.string.next)
            }
        },
    ) {
        if (phase != "END") {
            Versus(names)
            Hint(stringResource(if (plays) R.string.duel_room_help else R.string.duel_watch))
            if (phase == "READY" && (done || !plays)) Waiting(view.getJSONArray("waiting").strings())
            return@PlayScreen
        }
        val winner = view.getString("winner")
        Headline(if (winner.isEmpty()) stringResource(R.string.tie) else stringResource(R.string.winner, winner))
        val early = view.getString("early")
        if (early.isNotEmpty()) Hint(stringResource(R.string.duel_early, early))
        if (view.getBoolean("tied")) Hint(stringResource(R.string.duel_tied))
        val times = view.getJSONArray("times").ints()
        Versus(names, times.map { if (it >= 0) stringResource(R.string.duel_time, it) else "" }, winner.ifEmpty { null })
    }
}
