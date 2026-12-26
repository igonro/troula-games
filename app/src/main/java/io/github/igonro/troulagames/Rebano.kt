package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

private const val MAX_ANSWER = 40
const val REBANO_GOAL = 8

/** Monedas en el Modo Esmorga por acertar con la mayoría y las que pierde quien responde lo más raro. */
private const val HERD_COINS = 3
private const val SHEEP_COINS = 2

/** Puntúa quien coincide con la mayoría. La oveja negra impide ganar a quien se queda solo. */
class RebanoRoom(
    private val names: List<String>,
    /** Una sola pregunta, en lugar de seguir hasta que alguien llegue a la meta. */
    private val single: Boolean = false,
    /** Puntos para ganar, o [FREE_ROUNDS] si se juega hasta que el anfitrión quiera. */
    private val goal: Int = REBANO_GOAL,
    private val draw: () -> String,
) : RoomGame {
    private enum class Phase { WRITE, REVIEW, RESULT, END }

    private var phase = Phase.WRITE
    private var round = 1
    private var question = draw()
    private val answers = mutableMapOf<Int, String>()

    /** Personas que han respondido lo mismo, de más a menos. */
    private var groups = emptyList<List<Int>>()
    private val scores = IntArray(names.size)
    private var blackSheep: Int? = null

    override val coins
        get() = if (phase == Phase.END) names.indices.map { if (it == blackSheep) -SHEEP_COINS else scores[it] * HERD_COINS } else null

    override val wait: Wait?
        get() = when (phase) {
            Phase.WRITE -> Wait("write$round", names.indices - answers.keys, WRITE_SECONDS)
            Phase.REVIEW -> nextWait("review$round")
            Phase.RESULT -> nextWait("result$round")
            Phase.END -> null
        }

    // Si no responde nadie, tampoco llega nadie a la meta.
    override fun skip(alone: Boolean) = if (phase == Phase.WRITE) act(0, act("force" to true)) else if (alone && answers.isEmpty()) act(0, act((if (phase == Phase.RESULT) "finish" else "next") to true)) else carryOn(alone)

    /** Un bot piensa como el rebaño: a veces se le ocurre lo mismo que a los demás. */
    override fun botHint(player: Int): JSONObject? =
        if (phase == Phase.WRITE) answers.values.groupBy(::normalized).values.maxByOrNull { it.size }?.let { act("answer" to it.first()) } else null

    override fun act(player: Int, action: JSONObject) {
        val isHost = player == 0
        when (phase) {
            Phase.WRITE -> {
                val answer = cardTitle(action.optString("answer").replace(":", "")).take(MAX_ANSWER)
                if (answer.isNotEmpty() && player !in answers) answers[player] = answer
                if (answers.size == names.size || (isHost && action.has("force"))) review()
            }
            Phase.REVIEW -> if (isHost) {
                action.optJSONArray("merge")?.let { merge(it.optInt(0, -1), it.optInt(1, -1)) }
                if (action.has("next")) score()
            }
            Phase.RESULT -> if (isHost && (action.has("next") || action.has("finish"))) nextRound(action.has("finish"))
            Phase.END -> Unit
        }
    }

    private fun review() {
        groups = answers.keys.sorted().groupBy { normalized(answers.getValue(it)) }.values.sortedByDescending { it.size }
        phase = Phase.REVIEW
    }

    /** Junta dos respuestas que la aplicación no ha reconocido como iguales. */
    private fun merge(a: Int, b: Int) {
        if (a == b || a !in groups.indices || b !in groups.indices) return
        val rest = groups.filterIndexed { index, _ -> index != a && index != b }
        groups = (rest + listOf(groups[a] + groups[b])).sortedByDescending { it.size }
    }

    /** Las personas del grupo más numeroso, o nadie si hay empate. */
    private fun majority() = groups.firstOrNull()?.takeIf { it.size > 1 && it.size > (groups.getOrNull(1)?.size ?: 0) }.orEmpty()

    private fun score() {
        majority().forEach { scores[it]++ }
        groups.filter { it.size == 1 }.singleOrNull()?.let { blackSheep = it.single() }
        phase = Phase.RESULT
    }

    private fun winner(): Int? {
        if (goal == FREE_ROUNDS) {
            if (phase != Phase.END) return null
            val best = names.indices.filter { it != blackSheep }.maxOf(scores::get)
            return names.indices.singleOrNull { it != blackSheep && scores[it] == best }
        }
        return leaders().singleOrNull()
    }

    /** Quienes van primeros y ya han llegado a la meta. */
    private fun leaders(): List<Int> {
        val best = scores.max()
        return names.indices.filter { scores[it] == best && best >= goal && it != blackSheep }
    }

    private fun nextRound(finish: Boolean) {
        if (single || finish || winner() != null) {
            phase = Phase.END
            return
        }
        round++
        answers.clear()
        question = draw()
        phase = Phase.WRITE
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("round", round).put("question", question)
            .put("goal", if (single) 0 else goal).put("rounds", if (single) 1 else goal)
            // El rebaño entero: la oveja de cada uno, y la negra se queda con quien la tiene.
            .put("names", JSONArray(names)).put("me", player).put("blackId", blackSheep ?: -1)
        if (phase == Phase.WRITE) {
            return view
                .put("answered", JSONArray(answers.keys.sorted()))
                .put("done", player in answers)
                .put("waiting", JSONArray(names.filterIndexed { index, _ -> index !in answers }))
        }
        val winners = if (phase == Phase.REVIEW) emptyList() else majority()
        return view
            .put(
                "groups",
                JSONArray(
                    groups.map { group ->
                        JSONObject()
                            .put("text", group.map(answers::getValue).distinctBy(::normalized).joinToString(" / "))
                            .put("names", JSONArray(group.map(names::get)))
                            .put("ids", JSONArray(group))
                            .put("wins", group == winners)
                    },
                ),
            )
            .put("blackSheep", blackSheep?.let(names::get).orEmpty())
            .put("scores", scoresToJson(names, scores))
            .put("winner", winner()?.let(names::get).orEmpty())
            .put("tied", goal != FREE_ROUNDS && leaders().size > 1)
    }
}

@Composable
fun RebanoScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val round = view.getInt("round")
    val done = view.optBoolean("done")
    var answer by rememberSaveable(round) { mutableStateOf("") }
    // Primera respuesta elegida para juntarla con otra.
    var merging by rememberSaveable(round) { mutableStateOf<Int?>(null) }
    PlayScreen(
        Game.REBANO,
        playing = play.onBoard || phase != "END",
        play.onLeave,
        step = listOf(phase, round, done),
        look = "meadow",
        actions = {
            when {
                phase == "END" -> RoomEndActions(play)
                phase == "REVIEW" -> HostNext(play, R.string.rebano_count, canFinish = false)
                phase == "RESULT" -> HostNext(play, if (!play.onBoard && view.getString("winner").isEmpty()) R.string.next_round else R.string.see_result)
                done -> ForceButton(play)
                else -> BigButton(
                    stringResource(R.string.done),
                    { play.send(JSONObject().put("answer", answer)) },
                    enabled = answer.isNotBlank(),
                )
            }
        },
    ) {
        val names = view.getJSONArray("names").strings()
        val me = view.getInt("me")
        val black = view.getInt("blackId")
        if (phase == "END") {
            val winner = view.getString("winner")
            Headline(if (winner.isEmpty()) stringResource(R.string.tie) else stringResource(R.string.winner, winner))
            RoomScores(view, podium = true)
            FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
                names.forEachIndexed { index, name -> SheepTag(Seat(name, sideColor(index % SideCount), name, me = index == me, black = index == black), names.size > 8) }
            }
            return@PlayScreen
        }
        if (!play.onBoard) Hint(stringResource(R.string.round, round))
        Sign(view.getString("question"))
        when {
            phase == "WRITE" -> {
                if (!done) {
                    AnswerField(stringResource(R.string.rebano_answer), answer, MAX_ANSWER) { answer = it }
                    val goal = view.getInt("goal")
                    Hint(if (goal > 0) stringResource(R.string.rebano_help, goal) else stringResource(R.string.rebano_help_once))
                }
                // Cada oveja lleva un ✓ en cuanto su dueño ha respondido.
                Flock(names, me, black, view.getJSONArray("answered").ints())
            }
            else -> {
                val canMerge = phase == "REVIEW" && play.isHost
                if (canMerge) Hint(stringResource(R.string.rebano_merge))
                val groups = view.getJSONArray("groups").objects()
                // Con muchas respuestas, los corrales van de dos en dos.
                val columns = if (groups.size > 3) 2 else 1
                groups.withIndex().chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), Arrangement.spacedBy(10.dp)) {
                        row.forEach { (index, group) ->
                            Pen(
                                group.getString("text"),
                                group.getJSONArray("ids").ints().map { Seat(names[it], sideColor(it % SideCount), names[it], me = it == me, black = it == black) },
                                wins = group.getBoolean("wins"),
                                chosen = merging == index,
                                onClick = if (canMerge) ({
                                    val first = merging
                                    merging = if (first == null) index else null
                                    if (first != null && first != index) play.send(JSONObject().put("merge", JSONArray(listOf(first, index))))
                                }) else null,
                                small = names.size > 8,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                if (phase == "RESULT") {
                    val blackSheep = view.getString("blackSheep")
                    if (blackSheep.isNotEmpty()) Hint(stringResource(R.string.rebano_black_sheep, blackSheep))
                    if (view.getBoolean("tied")) Hint(stringResource(R.string.rebano_tied))
                    RoomScores(view)
                }
            }
        }
    }
}

/** La pregunta en un cartel de madera clavado en el prado. */
@Composable
private fun Sign(text: String) = Box(Modifier.fillMaxWidth(), Alignment.Center) {
    Text(
        text,
        Modifier
            .shadow(4.dp, RoundedCornerShape(8.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFFD9A86C), Color(0xFFB98144))), RoundedCornerShape(8.dp))
            .border(3.dp, Color(0xFF6B4226), RoundedCornerShape(8.dp))
            .padding(16.dp, 12.dp)
            .semantics { heading() },
        color = Ink,
        textAlign = TextAlign.Center,
        fontFamily = Lilita,
        style = MaterialTheme.typography.headlineSmall,
    )
}

/** Todo el rebaño en el prado. La oveja negra es de quien la tiene. */
@Composable
private fun Flock(names: List<String>, me: Int, black: Int, answered: List<Int>? = null) = Ring(
    names.mapIndexed { index, name -> Seat(name, sideColor(index % SideCount), name, me = index == me, black = index == black, check = answered != null && index in answered) },
    SeatShape.SHEEP,
)

/** Un corral con una respuesta en su cartel y dentro las ovejas de quienes la han dado. */
@Composable
private fun Pen(text: String, sheep: List<Seat>, wins: Boolean, chosen: Boolean, onClick: (() -> Unit)?, small: Boolean, modifier: Modifier) {
    val shape = RoundedCornerShape(16.dp)
    val edge = if (wins) Color(0xFFFFD36B) else if (chosen) MaterialTheme.colorScheme.primary else Color(0xFF8B5A2B)
    Column(
        modifier
            .background(Color(0x22FFFFFF), shape)
            .border(5.dp, edge, shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .semantics(mergeDescendants = true) { selected = chosen || wins }
            .padding(if (small) 8.dp else 12.dp),
        Arrangement.spacedBy(6.dp),
        Alignment.CenterHorizontally,
    ) {
        Text(if (wins) "✓ $text" else text, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(if (small) 4.dp else 10.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            sheep.forEach { SheepTag(it, small) }
        }
    }
}

@Composable
private fun SheepTag(seat: Seat, small: Boolean) = Column(Modifier.width(if (small) 50.dp else 64.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    SheepDrawing(seat, Modifier.size(if (small) 32.dp else 48.dp))
    Text(seat.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = if (seat.me) FontWeight.Black else null)
}
