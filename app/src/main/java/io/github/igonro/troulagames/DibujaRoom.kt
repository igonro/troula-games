package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

const val DIBUJA_SECONDS = 120
private const val MAX_GUESS = 40
private const val SHOWN_GUESSES = 6

/** Puntos por acertar en primer lugar, en segundo... El resto se lleva los últimos. */
private val GuessPoints = listOf(10, 8, 6, 5)

/** Lo mismo en el Modo Esmorga, donde cada punto es una moneda. */
private val BoardPoints = listOf(3, 2, 1)

/** La palabra con rayas en lugar de letras. */
fun masked(word: String) = word.map { if (it.isLetterOrDigit()) '_' else it }.joinToString(" ")

/** Garabato con un móvil por persona: uno dibuja en directo y los demás escriben qué creen que es. */
class DibujaRoom(
    private val names: List<String>,
    private val rounds: Int,
    /** Turnos en total. Normalmente dibujan todas las personas en cada ronda. */
    private val turns: Int = rounds * names.size,
    /** Quien dibuja en el primer turno. */
    private val first: Int = 0,
    private val onBoard: Boolean = false,
    /** Si se juega por equipos, el de quien dibuja. Solo adivina ese, y basta con que acierte una persona. */
    private val team: List<Int> = emptyList(),
    private val drawWord: () -> String,
) : RoomGame {
    private enum class Phase { DRAW, RESULT, END }

    private class Guess(val player: Int, val text: String, val hit: Boolean)

    private var phase = Phase.DRAW
    private var turn = 0
    private var word = drawWord()
    private var strokes = JSONArray()
    private var guesses = emptyList<Guess>()
    private val scores = IntArray(names.size)
    private val drawer get() = (first + turn) % names.size

    override val coins get() = if (phase == Phase.END) scores.toList() else null
    override val lead get() = first
    private val guessers get() = team.ifEmpty { names.indices.toList() } - drawer
    private val winners get() = guesses.filter { it.hit }.map { it.player }

    /** Un bot adivina, pero no dibuja: su turno pasa a la siguiente persona. */
    override var bots = emptySet<Int>()
        set(value) {
            field = value
            if (phase == Phase.DRAW && drawer in value && strokes.length() == 0 && value.size < names.size) nextTurn(false, played = false)
        }

    /** El tiempo se ve en la pantalla y lo lleva el móvil del anfitrión. Esto es por si está bloqueado o quien dibuja no está. */
    override val wait: Wait?
        get() = when (phase) {
            Phase.DRAW -> Wait("draw$turn", listOf(drawer), DIBUJA_SECONDS + 3, silent = true)
            Phase.RESULT -> nextWait("result$turn")
            Phase.END -> null
        }

    override fun skip(alone: Boolean) = if (phase == Phase.DRAW) act(0, act("timeUp" to true)) else carryOn(alone)

    override fun botHint(player: Int): JSONObject? = if (phase == Phase.DRAW && player in guessers && strokes.length() > 0) act("word" to word) else null

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.DRAW -> {
                if (player == drawer) {
                    action.optJSONArray("strokes")?.takeIf(::validStrokes)?.let { strokes = it }
                    if (action.has("change") && strokes.length() == 0 && guesses.isEmpty()) word = drawWord()
                    // Quien lo ha dicho en voz alta o con otras palabras. Vale también para dibujar en un papel.
                    val spoken = action.optInt("hit", -1)
                    if (spoken in guessers && spoken !in winners) {
                        guesses = guesses + Guess(spoken, word, true)
                        return finishTurn(firstSpoken = winners.size == 1)
                    }
                } else if (player in guessers) {
                    guess(player, action.optString("guess").trim().take(MAX_GUESS))
                }
                // A los bots no se les espera.
                val guessed = if (team.isEmpty()) winners.containsAll(peopleIn(guessers, bots)) else winners.isNotEmpty()
                if (guessed || isHost && action.has("timeUp")) finishTurn()
            }
            Phase.RESULT -> if (isHost && (action.has("next") || action.has("finish"))) nextTurn(action.has("finish"))
            Phase.END -> Unit
        }
    }

    private fun guess(player: Int, text: String) {
        if (text.isEmpty() || player in winners) return
        guesses = guesses + Guess(player, text, normalized(text) == normalized(word))
    }

    private fun finishTurn(firstSpoken: Boolean = false) {
        val scale = if (onBoard) BoardPoints else GuessPoints
        val points = winners.indices.map { scale[it.coerceAtMost(scale.lastIndex)] }
        // Por equipos cobra solo quien dibuja, porque las monedas son para todos.
        if (team.isEmpty()) winners.forEachIndexed { index, player -> scores[player] += points[index] }
        scores[drawer] += when {
            team.isNotEmpty() -> if (winners.isEmpty()) 0 else SHARED_COINS
            firstSpoken -> if (onBoard) SHARED_COINS else GuessPoints.first()
            onBoard -> sharedCoins(winners.size, guessers.size)
            // Se lleva la media, así que le interesa que acierten todos y cuanto antes.
            else -> points.sum() / (names.size - 1)
        }
        phase = Phase.RESULT
    }

    /** Con un solo turno, en el tablero, dibuja otra persona en lugar del bot. */
    private fun nextTurn(finish: Boolean, played: Boolean = true) {
        if (turns == 1 && !played) return
        do turn++ while (turn != turns && drawer in bots && bots.size < names.size)
        if (turn == turns || finish) {
            phase = Phase.END
            return
        }
        word = drawWord()
        strokes = JSONArray()
        guesses = emptyList()
        phase = Phase.DRAW
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name)
        if (phase == Phase.END) return view.put("scores", scoresToJson(names, scores))
        view.put("turn", turn).put("round", turn / names.size + 1).put("rounds", rounds).put("drawer", names[drawer])
            .put("strokes", strokes)
        if (phase == Phase.RESULT) {
            return view.put("word", word).put("scores", scoresToJson(names, scores)).put("last", turn == turns - 1)
                .put("scored", !onBoard && winners.isNotEmpty())
        }
        val draws = player == drawer
        // Por equipos, los rivales ven la palabra para vigilar.
        val knows = player !in guessers || player in winners
        if (draws) view.put("missing", JSONArray((guessers - winners.toSet()).map { JSONObject().put("seat", it).put("name", names[it]) }))
        return view.put("draws", draws).put("knows", knows).put("word", if (knows) word else masked(word)).put(
            "guesses",
            JSONArray(
                guesses.takeLast(SHOWN_GUESSES).reversed().map {
                    // El acierto no enseña la palabra a quien sigue pensando.
                    JSONObject().put("name", names[it.player]).put("hit", it.hit).put("text", if (it.hit) "" else it.text)
                },
            ),
        )
    }
}

@Composable
fun DibujaScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val turn = view.optInt("turn")
    val draws = view.optBoolean("draws")
    val knows = view.optBoolean("knows")
    // Quien dibuja usa sus propios trazos, para no esperar a que vuelvan del anfitrión.
    var strokes by rememberSaveable(turn) { mutableStateOf(emptyList<PenStroke>()) }
    var pen by rememberSaveable { mutableIntStateOf(DefaultPen) }
    fun update(value: List<PenStroke>) {
        strokes = value
        play.send(JSONObject().put("strokes", strokesToJson(value)))
    }
    PlayScreen(
        Game.DIBUJA,
        playing = play.onBoard || phase != "END",
        play.onLeave,
        step = listOf(phase, turn),
        turn = if (phase != "DRAW") null else if (draws) Turn("YOU", stringResource(R.string.dibuja_you)) else Turn("WAIT", stringResource(R.string.dibuja_draws, view.getString("drawer"))),
        actions = {
            when {
                phase == "END" -> RoomEndActions(play)
                phase == "RESULT" -> HostNext(play, if (view.getBoolean("last")) R.string.see_result else R.string.next_turn)
                draws -> SpokenHit(view.getJSONArray("missing").objects()) { play.send(JSONObject().put("hit", it)) }
                !knows -> GuessField(turn) { play.send(JSONObject().put("guess", it)) }
            }
        },
    ) {
        if (phase == "END") {
            RoomResult(view)
            return@PlayScreen
        }
        val word = view.getString("word")
        if (phase == "RESULT") {
            RoundHint(view.getInt("round"), view.getInt("rounds"))
            Headline(word)
            Box(Modifier.fillMaxWidth(), Alignment.Center) { WatchedDrawing(view, Modifier.fillMaxWidth(0.68f)) }
            RoomScores(view)
            if (view.getBoolean("scored")) Hint(stringResource(R.string.dibuja_points, view.getString("drawer")))
            return@PlayScreen
        }
        Countdown(turn, DIBUJA_SECONDS, play.party.effects) {
            // Con el del anfitrión basta para terminar a la vez en todos los móviles.
            if (play.isHost) play.send(JSONObject().put("timeUp", true))
        }
        if (knows) Headline(word) else LetterSlots(word)
        if (draws) {
            val full = strokes.size >= MAX_STROKES
            if (full) Hint("Hoja llena. Deshaz un trazo para seguir.")
            DrawingPad(strokes, pen = pen, zoomable = true, onStroke = if (full) null else { stroke -> update(strokes + stroke) })
            PenPicker(pen, ({ update(strokes.dropLast(1)) }).takeIf { strokes.isNotEmpty() }) { pen = it }
            // Solo antes de empezar.
            if (strokes.isEmpty()) TextButton({ play.send(JSONObject().put("change", true)) }, Modifier.align(Alignment.CenterHorizontally)) { Text(stringResource(R.string.dibuja_change)) }
        } else {
            // Encoge si hace falta para que las respuestas queden a la vista.
            BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
                val width = rememberFill(230.dp, minOf(maxWidth, 520.dp))
                Column(horizontalAlignment = Alignment.CenterHorizontally) { WatchedDrawing(view, Modifier.width(width), zoomable = true) }
            }
        }
        Guesses(view.getJSONArray("guesses").objects())
    }
}

@Composable
private fun WatchedDrawing(view: JSONObject, modifier: Modifier = Modifier, zoomable: Boolean = false) = DrawingPad(remember(view) { strokesFromJson(view.getJSONArray("strokes")) }, modifier, zoomable = zoomable)

/** Quien dibuja dice quién lo ha adivinado, si lo han dicho en voz alta o la palabra escrita también vale. */
@Composable
private fun SpokenHit(missing: List<JSONObject>, onHit: (Int) -> Unit) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    if (!choosing) return SecondaryButton(stringResource(R.string.dibuja_spoken), { choosing = true })
    Hint(stringResource(R.string.mini_who_guessed))
    missing.chunked(if (missing.size > 6) 3 else 2).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { person ->
                SecondaryButton(person.getString("name"), {
                    choosing = false
                    onHit(person.getInt("seat"))
                }, Modifier.weight(1f))
            }
        }
    }
    TextButton({ choosing = false }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
}

@Composable
private fun GuessField(turn: Int, onGuess: (String) -> Unit) {
    var text by rememberSaveable(turn) { mutableStateOf("") }
    fun send() {
        if (text.isNotBlank()) onGuess(text)
        text = ""
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            text,
            { text = it.take(MAX_GUESS) },
            Modifier.weight(1f),
            label = { Text(stringResource(R.string.dibuja_guess)) },
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            singleLine = true,
            shape = CardShape,
        )
        Button(::send, enabled = text.isNotBlank()) { Text(stringResource(R.string.send)) }
    }
}
