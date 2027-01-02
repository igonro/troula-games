package io.github.igonro.troulagames

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import org.json.JSONArray
import org.json.JSONObject

/**
 * Votación en los móviles: todos a la vez y cada uno a otra persona. Hasta que vota el último se puede cambiar de idea. Si hay empate se
 * vota una vez más, solo entre quienes empatan, y si se repite, no se señala a nadie.
 */
class Ballot(var voters: List<Int>, private val targets: List<Int>, private val tied: Boolean = false) {
    private val votes = mutableMapOf<Int, Int>()

    /** Los que faltan. */
    val pending get() = voters - votes.keys

    /** Para distinguir la espera de cada vuelta. */
    val key get() = if (tied) "again" else ""

    private fun targetsOf(player: Int) = if (player in voters) targets - player else emptyList()

    /** Apunta el voto de [player], si lo es. */
    fun vote(player: Int, action: JSONObject) {
        val target = action.optInt("target", -1)
        if (target in targetsOf(player)) votes[player] = target
    }

    /** A quiénes se señala más. */
    private val top get() = votes.values.groupingBy { it }.eachCount().let { count -> count.filterValues { it == count.values.max() }.keys.sorted() }

    val chosen get() = top.singleOrNull()

    /** La segunda vuelta, si hace falta y todavía no se ha hecho. */
    fun again() = if (!tied && top.size > 1) Ballot(voters, top, tied = true) else null

    fun put(view: JSONObject, player: Int): JSONObject = view.put("targets", JSONArray(targetsOf(player))).put("chosen", votes[player] ?: -1).put("voters", JSONArray(votes.keys.sorted())).put("tied", tied)

    /** Quién ha votado a quién, para enseñarlo al terminar. */
    fun result() = JSONArray(votes.toSortedMap().map { (voter, target) -> JSONObject().put("voter", voter).put("target", target) })
}

/** Quiénes han votado a [player]. */
fun JSONObject.votesFor(player: Int) = optJSONArray("votes")?.objects().orEmpty().filter { it.getInt("target") == player }.map { it.getInt("voter") }

/** Qué hay que hacer en la votación, y si es la segunda vuelta. */
@Composable
fun BallotHint(view: JSONObject) {
    if (view.getBoolean("tied")) Hint(stringResource(R.string.ballot_tied))
    Hint(stringResource(if (view.getJSONArray("targets").length() == 0) R.string.ballot_wait else if (view.getInt("chosen") < 0) R.string.ballot_vote else R.string.ballot_voted))
}
