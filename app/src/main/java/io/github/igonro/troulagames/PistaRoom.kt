package io.github.igonro.troulagames

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import org.json.JSONArray
import org.json.JSONObject

/** Pista única con un móvil por persona: todas las pistas se escriben a la vez. */
class PistaRoom(private val names: List<String>, private val rounds: Int, private val draw: () -> String) : RoomGame {
    private enum class Phase { WRITE, REVIEW, GUESS, RESULT, END }

    private var phase = Phase.WRITE
    private var round = 0
    private var word = draw()
    private var clues = emptyList<Clue>()
    private var hits = 0
    private var lastHit = false
    private val guesser get() = round % names.size

    /** Con tres jugadores, cada persona da dos pistas para que no se queden en nada. */
    private val cluesEach = if (names.size == 3) 2 else 1

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        val writes = player != guesser
        when (phase) {
            Phase.WRITE -> {
                if (writes && clues.none { it.player == player }) action.optJSONArray("clues")?.let { write(player, it) }
                if (clues.size == (names.size - 1) * cluesEach || (isHost && action.has("force"))) {
                    clues = discardRepeated(clues)
                    phase = Phase.REVIEW
                }
            }
            Phase.REVIEW -> if (writes) {
                val index = action.optInt("toggle", -1)
                clues = clues.mapIndexed { i, clue -> if (i == index) clue.copy(valid = !clue.valid) else clue }
                if (action.has("show")) phase = Phase.GUESS
            }
            Phase.GUESS -> if (writes && action.has("hit")) {
                lastHit = action.optBoolean("hit")
                if (lastHit) hits++
                phase = Phase.RESULT
            }
            Phase.RESULT -> if (isHost && action.has("next")) nextRound()
            Phase.END -> Unit
        }
    }

    private fun write(player: Int, written: JSONArray) {
        val texts = List(cluesEach) { written.optString(it).trim().take(MAX_CLUE_LENGTH) }
        if (texts.all { it.isNotEmpty() && clueError(it, word) == null }) clues = clues + texts.map { Clue(player, it) }
    }

    private fun nextRound() {
        if (++round == rounds) {
            phase = Phase.END
            return
        }
        word = draw()
        clues = emptyList()
        phase = Phase.WRITE
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("round", round + 1).put("rounds", rounds).put("hits", hits)
        if (phase == Phase.END) return view
        val guesses = player == guesser
        view.put("guesser", names[guesser]).put("guesses", guesses)
        // Quien adivina no recibe la palabra hasta el final, ni las pistas hasta que se han revisado.
        if (!guesses || phase == Phase.RESULT) view.put("word", word)
        when (phase) {
            Phase.WRITE -> {
                val done = clues.map { it.player }.toSet()
                view.put("cluesEach", cluesEach).put("done", player in done)
                    .put("waiting", JSONArray(names.filterIndexed { index, _ -> index != guesser && index !in done }))
                    // Un cartel por cada uno de los que escriben, que se levanta en cuanto termina.
                    .put("writers", JSONArray(names.indices.filter { it != guesser }.map { JSONObject().put("name", names[it]).put("seat", it).put("done", it in done) }))
            }
            Phase.REVIEW -> if (!guesses) view.put("clues", cluesToJson(clues)) else view.put("count", clues.size)
            Phase.GUESS -> view.put("clues", cluesToJson(clues.filter { it.valid }))
            else -> view.put("lastHit", lastHit)
        }
        return view
    }

    private fun cluesToJson(clues: List<Clue>) = JSONArray(clues.map { JSONObject().put("text", it.text).put("valid", it.valid).put("seat", it.player) })
}

@Composable
fun PistaScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val round = view.getInt("round")
    val rounds = view.getInt("rounds")
    val guesses = view.optBoolean("guesses")
    val done = view.optBoolean("done")
    val word = view.optString("word")
    val cluesEach = view.optInt("cluesEach")
    var texts by rememberSaveable(round) { mutableStateOf(List(2) { "" }) }
    val written = texts.take(cluesEach)
    fun send(key: String, value: Any) = play.send(JSONObject().put(key, value))
    PlayScreen(
        Game.PISTA,
        playing = phase != "END",
        play.onLeave,
        step = listOf(phase, round, done),
        look = "felt",
        actions = {
            when (phase) {
                "WRITE" -> if (guesses || done) {
                    ForceButton(play)
                } else {
                    BigButton(
                        stringResource(R.string.done),
                        { send("clues", JSONArray(written)) },
                        enabled = written.all { it.isNotBlank() && clueError(it, word) == null },
                    )
                }
                "REVIEW" -> if (!guesses) {
                    BigButton(stringResource(R.string.pista_show, view.getString("guesser")), { send("show", true) })
                }
                "GUESS" -> if (!guesses) {
                    SecondaryButton(stringResource(R.string.impostor_guess_wrong), { send("hit", false) })
                    BigButton(stringResource(R.string.impostor_guess_right), { send("hit", true) })
                }
                "RESULT" -> HostNext(play, if (round == rounds) R.string.see_result else R.string.next_round)
                else -> RoomEndActions(play)
            }
        },
    ) {
        if (phase == "END") {
            PistaTotal(view.getInt("hits"), rounds)
            return@PlayScreen
        }
        if (rounds > 1) Hint(stringResource(R.string.round_of, round, rounds))
        if (guesses && phase != "RESULT") {
            Headline(stringResource(R.string.pista_you_guess))
        } else if (phase != "RESULT") {
            Hint(stringResource(R.string.pista_guesser, view.getString("guesser")))
        }
        val step = "$round$phase"
        when (phase) {
            "WRITE" -> if (guesses || done) {
                Tents(view.getJSONArray("writers").objects().map { TentClue(if (it.getBoolean("done")) "✓" else "…", sideColor(it.getInt("seat") % SideCount), says = it.getString("name"), back = true, dim = !it.getBoolean("done")) }, step)
            } else {
                WordCard(word, Game.PISTA.color)
                written.forEachIndexed { index, text ->
                    ClueField(text, word) { value -> texts = texts.mapIndexed { i, it -> if (i == index) value else it } }
                }
            }
            "REVIEW" -> if (guesses) {
                Hint(stringResource(R.string.pista_reviewing))
                Tents(List(view.getInt("count")) { TentClue("?", Game.PISTA.color, back = true) }, step)
            } else {
                WordCard(word, Game.PISTA.color)
                Hint(stringResource(R.string.pista_review_help, view.getString("guesser")))
                Tents(view.getJSONArray("clues").objects().map { TentClue(it.getString("text"), sideColor(it.getInt("seat") % SideCount), it.getBoolean("valid")) }, step) { send("toggle", it) }
            }
            "GUESS" -> {
                if (!guesses) WordCard(word, Game.PISTA.color)
                val clues = view.getJSONArray("clues").objects()
                Hint(stringResource(if (clues.isEmpty()) R.string.pista_none else R.string.pista_guess))
                Tents(clues.map { TentClue(it.getString("text"), sideColor(it.getInt("seat") % SideCount)) }, step, lift = true)
            }
            "RESULT" -> PistaRoundResult(view.getBoolean("lastHit"), word, view.getInt("hits"))
        }
    }
}
