package io.github.igonro.troulagames

import android.os.SystemClock
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import java.io.Serializable
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** Cada una tiene su archivo, con una pregunta por línea: «pregunta|respuesta|falsa|falsa|falsa». */
enum class QuizCategory(@param:StringRes val title: Int, @param:RawRes val file: Int) {
    GEOGRAPHY(R.string.quiz_geography, R.raw.preguntas_geografia),
    HISTORY(R.string.quiz_history, R.raw.preguntas_historia),
    SOCIETY(R.string.quiz_society, R.raw.preguntas_sociedad),
    SCIENCE(R.string.quiz_science, R.raw.preguntas_ciencia),
    TECHNOLOGY(R.string.quiz_technology, R.raw.preguntas_tecnologia),
    ARTS(R.string.quiz_arts, R.raw.preguntas_arte),
    SHOWS(R.string.quiz_shows, R.raw.preguntas_cine),
    SPORTS(R.string.quiz_sports, R.raw.preguntas_deportes),
}

/** Lo difícil que es una pregunta para un bot, de 0 a 1. Los mazos no lo dicen, así que se saca de su texto y siempre es lo mismo. */
fun hardness(question: String) = Math.floorMod(question.hashCode(), 101) / 100.0

data class Question(val category: QuizCategory, val text: String, val answer: String, val wrong: List<String>) : Serializable

fun parseQuestion(category: QuizCategory, line: String): Question {
    val parts = line.split('|')
    return Question(category, parts[0], parts[1], parts.drop(2))
}

/** Pregunta al azar de una de las [categories], o de cualquiera si no hay ninguna elegida. */
fun drawQuestion(decks: Decks, categories: Set<QuizCategory> = emptySet()): Question {
    val category = categories.ifEmpty { QuizCategory.entries }.random()
    // Basta con recordar un número por pregunta. Guardarlas enteras ocuparía mucho.
    val line = decks.draw("preguntas-${category.name}", decks.cards(category.file), 1) { it.hashCode().toString(36) }
    return parseQuestion(category, line.single())
}

data class QuizOptions(
    val count: Int = 10,
    val seconds: Int = 15,
    /** Categorías elegidas, o ninguna si valen todas. */
    val categories: Set<QuizCategory> = emptySet(),
    /** Gatillo rápido: solo puntúa quien acierta primero. */
    val race: Boolean = false,
) : Serializable

private val QuizSeconds = listOf(10, 15, 20, 30)
private const val SPOKEN_SECONDS = 30

@Composable
fun QuizSetup(options: QuizOptions, spoken: Boolean = false, onChange: (QuizOptions) -> Unit) = Panel {
    if (!spoken) {
        Choice(stringResource(R.string.variant), listOf(false, true), options.race, { onChange(options.copy(race = it)) }) {
            stringResource(if (it) R.string.gatillo_name else R.string.quiz_by_points)
        }
        Text(stringResource(if (options.race) R.string.gatillo_tagline else R.string.quiz_by_points_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    RoundsChoice(options.count, 1..30, if (spoken) 5 else 10, if (spoken) R.string.quiz_count_each else R.string.quiz_count) { onChange(options.copy(count = it)) }
    if (!spoken) {
        Choice(stringResource(R.string.quiz_seconds), QuizSeconds, options.seconds, { onChange(options.copy(seconds = it)) }) {
            stringResource(R.string.seconds, it)
        }
    }
    val selected = options.categories
    Text(stringResource(R.string.quiz_categories), style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected.isEmpty(), { onChange(options.copy(categories = emptySet())) }, { Text(stringResource(R.string.quiz_all)) })
        QuizCategory.entries.forEach {
            val chosen = it in selected
            FilterChip(chosen, { onChange(options.copy(categories = if (chosen) selected - it else selected + it)) }, { Text(stringResource(it.title)) })
        }
    }
}

/** La pregunta, con su categoría. */
@Composable
private fun QuestionCard(category: QuizCategory, text: String, fontSize: TextUnit = 25.sp) {
    Surface(Modifier.fillMaxWidth(), CardShape, MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
            Text(stringResource(category.title), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
            Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge.copy(fontSize = fontSize, lineHeight = 1.2.em))
        }
    }
}

// Con un solo móvil

/** Pregunta que se responde en voz alta y sin opciones. Después se enseña la solución y el grupo decide si vale. */
@Composable
fun SpokenQuestion(party: Party, name: String, question: Question, onExit: () -> Unit, onFinish: (() -> Unit)? = null, onResult: (hit: Boolean) -> Unit) {
    var revealed by rememberSaveable(question) { mutableStateOf(false) }
    PlayScreen(
        Game.PREGUNTAS,
        playing = true,
        onExit,
        step = listOf(question, revealed),
        actions = {
            if (revealed) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(stringResource(R.string.quiz_missed), {
                        party.effects.foul()
                        onResult(false)
                    }, Modifier.weight(1f))
                    BigButton(stringResource(R.string.quiz_right), {
                        party.effects.hit()
                        onResult(true)
                    }, Modifier.weight(1f))
                }
            } else {
                if (onFinish != null) SecondaryButton(stringResource(R.string.end_match), onFinish)
                BigButton(stringResource(R.string.quiz_show_answer), { revealed = true })
            }
        },
    ) {
        Headline(stringResource(R.string.quiz_your_turn, name))
        if (!revealed) Countdown(question.text, SPOKEN_SECONDS, party.effects) { revealed = true }
        QuestionCard(question.category, question.text)
        if (revealed) Solution(question.answer) else Hint(stringResource(R.string.quiz_aloud))
    }
}

@Composable
private fun Solution(answer: String) {
    Hint(stringResource(R.string.quiz_solution))
    WordCard(answer, GoColor)
}

/** Partida por turnos con un solo móvil. */
@Composable
fun PreguntasGame(party: Party, onExit: () -> Unit) {
    val players = Game.PREGUNTAS.minPlayers..Game.PREGUNTAS.maxPlayers
    var options by rememberSaveable { mutableStateOf(QuizOptions(count = 5)) }
    var names by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    var scores by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    var question by rememberSaveable { mutableStateOf<Question?>(null) }

    val asked = question
    val current = playerNames(party.settings, players)
    when {
        names.isEmpty() -> PlayScreen(
            Game.PREGUNTAS,
            playing = false,
            onExit,
            step = null,
            actions = {
                BigButton(stringResource(R.string.start_match), {
                    names = current
                    scores = List(current.size) { 0 }
                    turn = 0
                    question = drawQuestion(party.decks, options.categories)
                })
            },
        ) {
            PlayersPanel(party.settings, players)
            QuizSetup(options, spoken = true) { options = it }
        }
        asked != null -> SpokenQuestion(
            party,
            names[turn % names.size],
            asked,
            onExit,
            // Se para cuando todos han respondido las mismas.
            onFinish = { question = null }.takeIf { options.count == FREE_ROUNDS && turn > 0 && turn % names.size == 0 },
        ) { hit ->
            if (hit) scores = scores.mapIndexed { i, it -> if (i == turn % names.size) it + 1 else it }
            turn++
            question = if (options.count == FREE_ROUNDS || turn < options.count * names.size) drawQuestion(party.decks, options.categories) else null
        }
        else -> PlayScreen(Game.PREGUNTAS, playing = false, onExit, step = null, actions = { EndActions({ names = emptyList() }, onExit) }) {
            val best = scores.max()
            Cheer()
            Headline(if (scores.count { it == best } > 1) stringResource(R.string.tie) else stringResource(R.string.winner, names[scores.indexOf(best)]))
            Scoreboard(names.mapIndexed { i, name -> Score(name, scores[i]) })
        }
    }
}

// Con un móvil por persona

/**
 * La misma pregunta para todos, con cuatro respuestas. Cada móvil mide lo que se tarda desde que las enseña, así que
 * la conexión no da ventaja a nadie. Con [race] solo puntúa quien acierte primero.
 */
class QuizRoom(
    private val names: List<String>,
    private val race: Boolean,
    private val count: Int,
    private val seconds: Int,
    private val random: Random = Random,
    /** Bando de cada persona. En una carrera, si alguien falla, su equipo ya no puede responder. */
    private val sides: List<Int> = names.indices.toList(),
    private val draw: () -> Question,
) : RoomGame {
    private enum class Phase { ASK, RESULT, END }
    private class Answer(val choice: Int, val time: Int)

    private var phase = Phase.ASK
    private var round = 1
    private lateinit var question: Question
    private lateinit var choices: List<String>
    private var ticks = 0
    private val answers = mutableMapOf<Int, Answer>()
    private val scores = IntArray(names.size)
    private val gains = IntArray(names.size)

    init {
        ask()
    }

    override val tickMs = MINI_TICK_MS
    override val coins get() = if (phase != Phase.END) null else if (race) scores.map { it * RACE_COINS } else scores.map(::prize)
    override val places get() = scores.toList().takeIf { phase == Phase.END }

    /** Cobran los tres primeros, si han acertado algo. */
    private fun prize(score: Int) = if (score == 0) 0 else PRIZES.getOrElse(scores.count { it > score }) { 0 }

    /** Lo que se deja leer la pregunta antes de enseñar las respuestas. Al empezar, un poco más. */
    private val readMs get() = (1500 + question.text.length * 45).coerceAtMost(5000) + if (round == 1) 1500 else 0

    private fun ask() {
        question = draw()
        choices = (question.wrong + question.answer).shuffled(random)
        answers.clear()
        gains.fill(0)
        ticks = ((readMs + seconds * 1000 + LATE_MS) / MINI_TICK_MS).toInt()
        phase = Phase.ASK
    }

    override fun tick() {
        if (phase == Phase.ASK && --ticks <= 0) finish()
    }

    override val wait: Wait?
        get() = when (phase) {
            Phase.ASK -> Wait("ask$round", names.indices - answers.keys, (readMs + LATE_MS) / 1000 + seconds, silent = true)
            Phase.RESULT -> nextWait("result$round", TURN_SECONDS / 2)
            Phase.END -> null
        }

    override fun skip(alone: Boolean) = if (phase == Phase.ASK) act(0, act("force" to true)) else carryOn(alone)

    /** La buena y lo difícil que es, de 0 a 1. Siempre es igual de difícil, para que lo sea para todos los bots. */
    override fun botHint(player: Int): JSONObject? =
        if (phase == Phase.ASK) act("choice" to choices.indexOf(question.answer), "hard" to hardness(question.text)) else null

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.ASK -> {
                val choice = action.optInt("choice", -1)
                // Una respuesta que llega tarde podría ser de la pregunta anterior.
                if (choice in choices.indices && player !in answers && action.optInt("round") == round) {
                    val answer = Answer(choice, action.optInt("ms").coerceIn(0, seconds * 1000))
                    answers[player] = answer
                    if (race && choices[choice] == question.answer) {
                        // Quizá otra persona ha acertado antes y su aviso está de camino.
                        ticks = ticks.coerceAtMost(SETTLE_TICKS)
                    } else if (race) {
                        // Si no, un equipo podría repartirse las cuatro respuestas.
                        names.indices.filter { sides[it] == sides[player] }.forEach { answers.putIfAbsent(it, answer) }
                    }
                }
                if (answers.size == names.size || (isHost && action.has("force"))) finish()
            }
            Phase.RESULT -> if (isHost && (action.has("next") || action.has("finish"))) {
                if (round == count || action.has("finish")) {
                    phase = Phase.END
                } else {
                    round++
                    ask()
                }
            }
            Phase.END -> Unit
        }
    }

    private fun finish() {
        val right = answers.filterValues { choices[it.choice] == question.answer }
        val best = right.values.minOfOrNull { it.time }
        right.forEach { (player, answer) ->
            gains[player] = if (!race) MAX_POINTS - MAX_POINTS / 2 * answer.time / (seconds * 1000) else if (answer.time == best) 1 else 0
            scores[player] += gains[player]
        }
        phase = Phase.RESULT
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("round", round).put("rounds", count).put("seconds", seconds).put("race", race)
        if (phase == Phase.END) return view.put("scores", scoresToJson(names, scores))
        view.put("category", question.category.name).put("question", question.text).put("choices", JSONArray(choices)).put("yours", answers[player]?.choice ?: -1)
        if (phase == Phase.ASK) {
            // Quien falla una carrera lo sabe ya. En el concurso no, para que nadie se aproveche.
            if (race) answers[player]?.let { view.put("failed", choices[it.choice] != question.answer) }
            return view.put("read", readMs).put("waiting", JSONArray((names.indices - answers.keys).map(names::get)))
        }
        val winners = names.indices.filter { gains[it] > 0 }
        return view.put("answer", choices.indexOf(question.answer)).put("gain", gains[player])
            .put("picks", JSONArray(choices.indices.map { choice -> JSONArray(answers.filterValues { it.choice == choice }.keys.sorted().map(names::get)) }))
            .put("pickIds", JSONArray(choices.indices.map { choice -> JSONArray(answers.filterValues { it.choice == choice }.keys.sorted()) }))
            .put("gains", JSONArray(gains.toList()))
            .put("winners", JSONArray(winners.map(names::get)))
            .put("time", winners.firstOrNull()?.let { "%.2f".format(answers.getValue(it).time / 1000f).replace('.', ',') }.orEmpty())
            .put("scores", scoresToJson(names, scores))
    }

    private companion object {
        const val MAX_POINTS = 1000
        const val RACE_COINS = 3
        val PRIZES = listOf(5, 3, 1)

        /** Margen para lo que tarden en llegar la pregunta y la respuesta. */
        const val LATE_MS = 2000
        const val SETTLE_TICKS = 3
    }
}

@Composable
fun QuizRoomScreen(game: Game, play: RoomPlay) {
    val view = play.view
    val effects = play.party.effects
    val phase = view.getString("phase")
    val round = view.getInt("round")
    val rounds = view.getInt("rounds")
    if (phase == "END") {
        PlayScreen(game, playing = play.onBoard, play.onLeave, step = phase, look = "show", actions = { RoomEndActions(play) }) { RoomResult(view) }
        return
    }
    val asking = phase == "ASK"
    val seconds = view.getInt("seconds")
    val arrivedAt by rememberSaveable(round) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    // Momento en que han aparecido las respuestas en este móvil.
    var shownAt by rememberSaveable(round) { mutableLongStateOf(0) }
    var left by rememberSaveable(round) { mutableIntStateOf(seconds) }
    var chosen by rememberSaveable(round) { mutableIntStateOf(-1) }
    LaunchedEffect(round, asking) {
        if (!asking) return@LaunchedEffect
        if (shownAt == 0L) {
            delay(arrivedAt + view.getInt("read") - SystemClock.elapsedRealtime())
            shownAt = SystemClock.elapsedRealtime()
            effects.pass()
        }
        left = (seconds - (SystemClock.elapsedRealtime() - shownAt) / 1000).toInt().coerceAtLeast(0)
        while (left > 0) {
            delay(1000)
            left--
        }
    }
    val race = view.getBoolean("race")
    val winners = if (asking) emptyList() else view.getJSONArray("winners").strings()
    val gain = view.optInt("gain")
    LaunchedEffect(asking) { if (!asking) if (gain > 0) effects.hit() else effects.foul() }
    val yours = view.getInt("yours").takeIf { it >= 0 } ?: chosen

    PlayScreen(
        game,
        playing = true,
        play.onLeave,
        step = listOf(round, phase),
        look = "show",
        actions = {
            if (!asking) HostNext(play, if (round != rounds) R.string.next else R.string.see_result) else if (yours >= 0) ForceButton(play)
        },
    ) {
        when {
            asking -> {
                if (shownAt > 0) {
                    Clock(left, effects)
                    TimeBar(left, seconds)
                } else if (rounds > 1) Hint(stringResource(R.string.quiz_number, round, rounds)) else if (rounds == FREE_ROUNDS) Hint(stringResource(R.string.round, round))
            }
            race && winners.isEmpty() -> Headline(stringResource(R.string.quiz_race_nobody))
            race -> {
                Headline(stringResource(R.string.quiz_race_point, winners.joinToString(", ")), pop = "race$round")
                Hint(stringResource(R.string.quiz_race_time, view.getString("time")))
                if (gain == 0 && yours == view.getInt("answer")) Hint(stringResource(R.string.quiz_race_late))
            }
            gain > 0 -> Headline(stringResource(R.string.quiz_points, gain), pop = "quiz$round")
            else -> Headline(stringResource(if (yours < 0) R.string.quiz_no_answer else R.string.quiz_wrong))
        }
        AllAtOnce {
            QuestionCard(QuizCategory.valueOf(view.getString("category")), view.getString("question"), 20.sp)
            if (asking && shownAt == 0L) {
                Hint(stringResource(R.string.quiz_read))
                return@AllAtOnce
            }
            val answer = view.optInt("answer", -1)
            val picks = view.optJSONArray("picks")
            val pickIds = view.optJSONArray("pickIds")
            view.getJSONArray("choices").strings().forEachIndexed { choice, text ->
                val mark = when {
                    choice == answer -> Mark.RIGHT
                    choice != yours -> Mark.NONE
                    asking && !view.optBoolean("failed") -> Mark.CHOSEN
                    else -> Mark.WRONG
                }
                AnswerButton(choice, text, mark, dimmed = mark == Mark.NONE && (yours >= 0 || !asking), enabled = asking && yours < 0 && left > 0, picks?.getJSONArray(choice)?.strings().orEmpty(), pickIds?.getJSONArray(choice)?.ints().orEmpty()) {
                    val time = SystemClock.elapsedRealtime() - shownAt
                    chosen = choice
                    play.send(JSONObject().put("round", round).put("choice", choice).put("ms", time))
                }
            }
        }
        when {
            !asking -> RoomScores(view)
            yours >= 0 -> Hint(stringResource(R.string.quiz_answered, view.getJSONArray("waiting").strings().joinToString(", ")))
            left == 0 && shownAt > 0 -> Hint(stringResource(R.string.quiz_time_up))
        }
    }
}

/** Junta la pregunta y las respuestas para que se vean todas sin deslizar, también en móviles pequeños con la letra grande. */
@Composable
private fun AllAtOnce(content: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    val maxScale = if (LocalConfiguration.current.screenHeightDp < 640) 1f else density.fontScale
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(maxScale))) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** Cada respuesta tiene su forma y su color, como en un concurso de la tele. */
private val QuizShapes = listOf("▲", "◆", "●", "■")
private val QuizColors = listOf(Color(0xFFE5484D), Color(0xFF3E7BFA), Color(0xFFF5B82E), Color(0xFF2EB67D))

@Composable
private fun AnswerButton(index: Int, text: String, mark: Mark, dimmed: Boolean, enabled: Boolean, names: List<String>, seats: List<Int>, onClick: () -> Unit) {
    val color = QuizColors[index % QuizColors.size]
    val ink = if (color.luminance() > 0.45f) Ink else Color.White
    val shape = RoundedCornerShape(14.dp)
    val says = listOfNotNull(
        text,
        stringResource(R.string.mark_right).takeIf { mark == Mark.RIGHT },
        stringResource(R.string.mark_wrong).takeIf { mark == Mark.WRONG },
        names.takeIf { it.isNotEmpty() }?.joinToString(", "),
    ).joinToString(". ")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .alpha(if (dimmed) 0.35f else 1f)
            .shadow(if (dimmed) 0.dp else 4.dp, shape)
            .background(color, shape)
            .border(if (mark == Mark.NONE) 0.dp else 4.dp, if (mark == Mark.RIGHT) Color(0xFF8CFFB9) else if (mark == Mark.WRONG) Ink else Color.White, shape)
            .clickable(enabled, onClick = onClick)
            .clearAndSetSemantics {
                contentDescription = says
                role = Role.Button
                if (!enabled) disabled()
            }
            .padding(12.dp, 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Text(QuizShapes[index % QuizShapes.size], color = ink, fontSize = 24.sp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text(text, color = ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp, lineHeight = 1.2.em))
            if (seats.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) { seats.forEachIndexed { i, it -> PlayerToken(names[i], sideColor(it % SideCount), 22.dp) } }
        }
        if (mark == Mark.RIGHT || mark == Mark.WRONG) Text(if (mark == Mark.RIGHT) "✓" else "✗", color = ink, fontSize = 26.sp, fontWeight = FontWeight.Black)
    }
}

/** El tiempo que queda, como una barra que se vacía. */
@Composable
private fun TimeBar(left: Int, seconds: Int) {
    val reduced = LocalReducedMotion.current
    val fraction by animateFloatAsState((left - 1).coerceAtLeast(0) / seconds.toFloat(), if (reduced) snap() else tween(1000, easing = LinearEasing), label = "time")
    Box(Modifier.fillMaxWidth().height(10.dp).background(Color(0x33FFFFFF), RoundedCornerShape(5.dp))) {
        Box(Modifier.fillMaxWidth(fraction).height(10.dp).background(if (left <= 5) Color(0xFFE5484D) else Color(0xFFFFCB3D), RoundedCornerShape(5.dp)))
    }
}

/** Lo que se ve la solución cuando nadie tiene que decir si ha acertado. */
private const val SOLVED_TICKS = 6

/** Casilla de pregunta: responde en voz alta quien ha caído y los rivales, que ven la solución, dicen si ha acertado. */
class StarQuizRoom(
    private val names: List<String>,
    private val active: Int,
    private val team: List<Int>,
    private val question: Question,
    /** Si no se oyen, responde tocando una de estas opciones y nadie tiene que juzgarlo. */
    private val options: List<String> = emptyList(),
) : RoomGame {
    private var ticks = ticksIn(SPOKEN_SECONDS)
    private var hit: Boolean? = null

    /** La opción que ha tocado, que se enseña un momento con la buena antes de seguir. */
    private var chosen = -1
    private var shown = 0

    override val tickMs = MINI_TICK_MS
    override val coins get() = hit?.let { right -> names.indices.map { if (it == active && right) 1 else 0 } }

    /** Si se acaba el tiempo ya da igual que lo vea todo el mundo, y el anfitrión también puede decidir. */
    private fun judges(player: Int) = options.isEmpty() && (player !in team || (ticks == 0 && player == 0))

    override fun tick() {
        if (chosen < 0 && ticks > 0) {
            ticks--
        } else if (options.isNotEmpty() && ++shown == SOLVED_TICKS) {
            hit = options.getOrNull(chosen) == question.answer
        }
    }

    private val solved get() = chosen >= 0 || ticks == 0 && options.isNotEmpty()

    /** El reloj ya se ve. Al agotarse, falta que alguien diga si ha acertado. */
    override val wait: Wait? get() = if (options.isEmpty() && ticks == 0) Wait("judge", names.indices - team.toSet() + 0, TURN_SECONDS, Wait.Kind.GROUP, talk = true) else null

    override fun skip(alone: Boolean) {
        hit = false
    }

    override fun botHint(player: Int): JSONObject? = if (options.isEmpty()) null else act("choice" to options.indexOf(question.answer), "hard" to hardness(question.text))

    override fun act(player: Int, action: JSONObject) {
        val choice = action.optInt("choice", -1)
        if (player == active && !solved && choice in options.indices) chosen = choice
        if (judges(player) && action.has("hit")) hit = action.optBoolean("hit")
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", "ASK").put("name", names[active]).put("answers", player == active).put("judges", judges(player))
            .put("left", (ticks + 1) * MINI_TICK_MS / 1000).put("category", question.category.name).put("question", question.text)
        if (options.isNotEmpty()) {
            view.put("options", JSONArray(options)).put("chosen", chosen)
            return if (solved) view.put("answer", question.answer) else view
        }
        return if (player !in team || ticks == 0) view.put("answer", question.answer) else view
    }
}

@Composable
fun StarQuizScreen(play: RoomPlay) {
    val view = play.view
    val judges = view.getBoolean("judges")
    PlayScreen(
        Game.PREGUNTAS,
        playing = true,
        play.onLeave,
        step = null,
        actions = {
            view.optJSONArray("options")?.strings()?.forEachIndexed { index, option ->
                val right = view.has("answer") && option == view.getString("answer")
                val mark = if (right) Mark.RIGHT else if (index == view.getInt("chosen")) Mark.WRONG else Mark.NONE
                val open = view.getBoolean("answers") && !view.has("answer")
                OptionCard(mark, enabled = open, { play.send(JSONObject().put("choice", index)) }, Modifier.heightIn(min = 52.dp).padding(12.dp, 8.dp)) {
                    Text(option, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                }
            }
            if (!judges) return@PlayScreen
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SecondaryButton(stringResource(R.string.quiz_missed), { play.send(JSONObject().put("hit", false)) }, Modifier.weight(1f))
                BigButton(stringResource(R.string.quiz_right), { play.send(JSONObject().put("hit", true)) }, Modifier.weight(1f))
            }
        },
    ) {
        Headline(stringResource(R.string.quiz_your_turn, view.getString("name")))
        Clock(view.getInt("left"), play.party.effects)
        QuestionCard(QuizCategory.valueOf(view.getString("category")), view.getString("question"))
        if (view.has("answer")) Solution(view.getString("answer"))
        if (!view.has("options")) Hint(stringResource(if (judges) R.string.quiz_judge else if (view.getBoolean("answers")) R.string.quiz_you_answer else R.string.quiz_mate_answers))
    }
}
