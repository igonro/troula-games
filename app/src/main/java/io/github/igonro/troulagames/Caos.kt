package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.random.Random
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private const val TICK_MS = 250L
private const val FULL_HULL = 100
private const val DAMAGE = 10
private const val REPAIR = 20
private const val ORDERS_PER_PLAYER = 5
private const val MAX_CONTROLS = 6

/** Un botón se pulsa, un interruptor vale 0 o 1 y un nivel va del 0 al 3. */
enum class ControlKind(val values: Int) { BUTTON(1), SWITCH(2), LEVEL(4) }

/** Tiempo para cumplir cada orden, que baja con el nivel. */
fun orderMs(level: Int) = (15_000L - 1_500 * level).coerceAtLeast(5_000)

/** Una nave con los mandos repartidos: cada persona lee órdenes que casi siempre tiene que cumplir otra. */
class CaosRoom(private val players: Int, private val drawNames: (Int) -> List<String>) : RoomGame {
    private enum class Phase { READY, PLAY, END }

    private class Control(val owner: Int, val name: String) {
        val kind = ControlKind.entries.random()
        var value = Random.nextInt(kind.values)
    }

    private class Order(val id: Int, val control: Control, val value: Int, var leftMs: Long)

    private var phase = Phase.READY
    private var level = 1
    private var hull = FULL_HULL
    private var controls = emptyList<Control>()
    private var orders = emptyList<Order>()
    private var nextId = 0

    /** Órdenes cumplidas en este nivel y, por persona, las que ha leído y se han cumplido en toda la partida. */
    private var done = 0
    private val fulfilled = IntArray(players)
    private val goal get() = ORDERS_PER_PLAYER * players

    override val tickMs = TICK_MS

    private fun startLevel() {
        val each = (2 + level).coerceAtMost(MAX_CONTROLS)
        controls = drawNames(each * players).mapIndexed { index, name -> Control(index % players, name) }
        done = 0
        orders = emptyList()
        repeat(players) { orders = orders + newOrder(it) }
        phase = Phase.PLAY
    }

    private fun newOrder(player: Int): Order {
        val busy = orders.map { it.control }
        val (own, others) = controls.filter { it !in busy }.partition { it.owner == player }
        val control = (if (Random.nextInt(5) == 0) own else others).ifEmpty { own + others }.random()
        val value = (0 until control.kind.values).filter { it != control.value }.randomOrNull() ?: 0
        return Order(nextId++, control, value, orderMs(level))
    }

    private fun replace(player: Int) {
        orders = orders.mapIndexed { index, order -> if (index == player) newOrder(player) else order }
    }

    override fun act(player: Int, action: JSONObject) {
        if (phase == Phase.READY && player == 0 && action.has("next")) startLevel()
        if (phase != Phase.PLAY) return
        val control = controls.filter { it.owner == player }.getOrNull(action.optInt("control", -1)) ?: return
        val value = action.optInt("value", -1)
        if (value !in 0 until control.kind.values) return
        control.value = value
        val reader = orders.indexOfFirst { it.control === control && it.value == value }
        if (reader < 0) return
        fulfilled[reader]++
        if (++done == goal) {
            level++
            hull = (hull + REPAIR).coerceAtMost(FULL_HULL)
            phase = Phase.READY
        } else {
            replace(reader)
        }
    }

    override fun tick() {
        if (phase != Phase.PLAY) return
        orders.forEach { it.leftMs -= TICK_MS }
        orders.forEachIndexed { player, order ->
            if (order.leftMs > 0) return@forEachIndexed
            hull -= DAMAGE
            replace(player)
        }
        if (hull <= 0) phase = Phase.END
    }

    override fun view(player: Int): JSONObject {
        val view = JSONObject().put("phase", phase.name).put("level", level).put("hull", hull.coerceAtLeast(0))
            .put("fulfilled", fulfilled[player])
        when (phase) {
            Phase.READY -> Unit
            Phase.PLAY -> {
                val order = orders[player]
                view.put("done", done).put("goal", goal)
                    .put("order", order.control.toJson(order.value).put("id", order.id).put("ms", orderMs(level)))
                    .put("panel", JSONArray(controls.filter { it.owner == player }.map { it.toJson(it.value) }))
            }
            Phase.END -> view.put("total", fulfilled.sum())
        }
        return view
    }

    private fun Control.toJson(value: Int) = JSONObject().put("name", name).put("kind", kind.name).put("value", value)
}

@Composable
fun CaosScreen(play: RoomPlay) {
    val view = play.view
    val phase = view.getString("phase")
    val level = view.getInt("level")
    val hull = view.getInt("hull")
    Sounds(play.party.effects, view.getInt("fulfilled"), hull)
    PlayScreen(
        Game.CAOS,
        playing = play.onBoard || phase != "END",
        play.onLeave,
        step = listOf(phase, level),
        pinned = if (phase == "PLAY") ({ CurrentOrder(view.getJSONObject("order")) }) else null,
        actions = {
            when (phase) {
                "READY" -> HostNext(play, R.string.start)
                "END" -> RoomEndActions(play)
            }
        },
    ) {
        when (phase) {
            "READY" -> {
                Headline(stringResource(R.string.caos_level, level))
                Hint(stringResource(if (level == 1) R.string.caos_ready else R.string.caos_next_level))
                Gauge(stringResource(R.string.caos_hull), hull, FULL_HULL)
            }
            "PLAY" -> {
                if (level == 1) Hint(stringResource(R.string.caos_say))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Gauge(stringResource(R.string.caos_hull), hull, FULL_HULL, Modifier.weight(1f))
                    Gauge(stringResource(R.string.caos_level, level), view.getInt("done"), view.getInt("goal"), Modifier.weight(1f))
                }
                view.getJSONArray("panel").objects().forEachIndexed { index, control ->
                    PanelControl(control) { play.send(JSONObject().put("control", index).put("value", it)) }
                }
            }
            else -> {
                val total = view.getInt("total")
                Headline(stringResource(R.string.caos_end))
                Hint(stringResource(R.string.caos_reached, level))
                Hint(pluralStringResource(R.plurals.caos_total, total, total))
            }
        }
    }
}

/** Avisa de que se ha cumplido la orden que uno estaba leyendo o de que la nave ha recibido un golpe. */
@Composable
private fun Sounds(effects: Effects, fulfilled: Int, hull: Int) {
    var lastFulfilled by remember { mutableIntStateOf(fulfilled) }
    var lastHull by remember { mutableIntStateOf(hull) }
    LaunchedEffect(fulfilled, hull) {
        if (hull < lastHull) effects.foul() else if (fulfilled > lastFulfilled) effects.hit()
        lastFulfilled = fulfilled
        lastHull = hull
    }
}

@Composable
private fun CurrentOrder(order: JSONObject) {
    val name = order.getString("name")
    val value = order.getInt("value")
    val text = when (ControlKind.valueOf(order.getString("kind"))) {
        ControlKind.BUTTON -> stringResource(R.string.caos_press, name)
        ControlKind.SWITCH -> stringResource(if (value == 1) R.string.caos_turn_on else R.string.caos_turn_off, name)
        ControlKind.LEVEL -> stringResource(R.string.caos_set, name, value)
    }
    Surface(Modifier.fillMaxWidth(), shape = CardShape, color = Game.CAOS.color, contentColor = Ink) {
        // Con altura para dos líneas, para que los mandos no bailen al cambiar de orden.
        Text(
            text,
            Modifier.padding(16.dp),
            textAlign = TextAlign.Center,
            minLines = 2,
            style = MaterialTheme.typography.headlineMedium,
        )
    }
    val id = order.getInt("id")
    val total = order.getLong("ms").toFloat()
    // El anfitrión lleva la cuenta de verdad. Esta barra solo la representa, sin gastar red.
    var left by remember(id) { mutableFloatStateOf(1f) }
    LaunchedEffect(id) {
        while (left > 0) {
            delay(100)
            left = (left - 100 / total).coerceAtLeast(0f)
        }
    }
    Bar(MaterialTheme.colorScheme.error) { left }
}

@Composable
private fun Gauge(label: String, value: Int, max: Int, modifier: Modifier = Modifier) {
    Column(modifier, Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge)
        Bar(MaterialTheme.colorScheme.primary) { value / max.toFloat() }
    }
}

@Composable
private fun Bar(color: Color, progress: () -> Float) = LinearProgressIndicator(
    progress,
    Modifier.fillMaxWidth().height(8.dp),
    color = color,
    trackColor = MaterialTheme.colorScheme.outlineVariant,
    drawStopIndicator = {},
)

@Composable
private fun PanelControl(control: JSONObject, onSet: (Int) -> Unit) {
    // «el tostador orbital» se rotula «Tostador orbital».
    val name = control.getString("name").substringAfter(' ').replaceFirstChar(Char::uppercase)
    val value = control.getInt("value")
    val kind = ControlKind.valueOf(control.getString("kind"))
    Surface(Modifier.fillMaxWidth(), shape = CardShape, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val labelled = Modifier.semantics { contentDescription = name }
                if (kind == ControlKind.BUTTON) Button({ onSet(0) }, labelled) { Text(stringResource(R.string.caos_button)) }
                if (kind == ControlKind.SWITCH) Switch(value == 1, { onSet(if (it) 1 else 0) }, labelled)
            }
            if (kind == ControlKind.LEVEL) {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    repeat(kind.values) {
                        SegmentedButton(it == value, { onSet(it) }, SegmentedButtonDefaults.itemShape(it, kind.values), icon = {}) {
                            Text("$it")
                        }
                    }
                }
            }
        }
    }
}
