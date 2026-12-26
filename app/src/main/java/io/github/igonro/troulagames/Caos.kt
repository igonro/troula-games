package io.github.igonro.troulagames

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    private val ready = mutableSetOf<Int>()

    override val wait get() = if (phase == Phase.READY) Wait("ready$level", (0 until players) - ready, 30, Wait.Kind.READY) else null
    override fun skip(alone: Boolean) = startLevel()

    private fun startLevel() {
        val each = (2 + level).coerceAtMost(MAX_CONTROLS)
        controls = drawNames(each * players).mapIndexed { index, name -> Control(index % players, name) }
        done = 0
        ready.clear()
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
        if (phase == Phase.READY && action.has("ready")) {
            ready += player
            if (ready.size == players) startLevel()
            return
        }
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
            Phase.READY -> view.put("done", player in ready)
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

    /** Lo que alguien está gritando para los mandos de [player]: como lo oiría en la mesa. */
    override fun botHint(player: Int): JSONObject? {
        if (phase != Phase.PLAY) return null
        val order = orders.firstOrNull { it.control.owner == player } ?: return null
        return JSONObject().put("control", controls.filter { it.owner == player }.indexOf(order.control)).put("value", order.value)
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
        playing = phase != "END",
        play.onLeave,
        step = listOf(phase, level),
        pinned = if (phase == "PLAY") ({ CurrentOrder(view.getJSONObject("order")) }) else null,
        actions = {
            when (phase) {
                "READY" -> if (view.getBoolean("done")) Hint(stringResource(R.string.ready_wait)) else BigButton(stringResource(R.string.done), { play.send(JSONObject().put("ready", true)) })
                "END" -> RoomEndActions(play)
            }
        },
    ) {
        when (phase) {
            "READY" -> {
                Rocket(broken = false, rememberFill(170.dp, 380.dp))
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
                // Los mandos, de dos en dos, como en un cuadro de mandos.
                view.getJSONArray("panel").objects().withIndex().chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(10.dp)) {
                        pair.forEach { (index, control) ->
                            PanelControl(control, Modifier.weight(1f).fillMaxHeight()) { play.send(JSONObject().put("control", index).put("value", it)) }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
            else -> {
                val total = view.getInt("total")
                Rocket(broken = true, rememberFill(170.dp, 380.dp))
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
    // La orden sale en la pantalla verde de la nave. Con altura para dos líneas, para que los mandos no bailen al cambiar.
    Box(
        Modifier
            .fillMaxWidth()
            .background(Color(0xFF2C323A), RoundedCornerShape(14.dp))
            .padding(6.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF173024), Color(0xFF0E1C14))), RoundedCornerShape(10.dp))
            .padding(12.dp),
        Alignment.Center,
    ) {
        Text(
            text,
            color = Color(0xFF8CFFB9),
            textAlign = TextAlign.Center,
            minLines = 2,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.titleLarge,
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
private fun PanelControl(control: JSONObject, modifier: Modifier, onSet: (Int) -> Unit) {
    // «el tostador orbital» se rotula «Tostador orbital».
    val name = control.getString("name").substringAfter(' ').replaceFirstChar(Char::uppercase)
    val value = control.getInt("value")
    val kind = ControlKind.valueOf(control.getString("kind"))
    // Placa de metal con su etiqueta impresa encima, como las de rotuladora.
    Column(
        modifier
            .background(Brush.verticalGradient(listOf(Color(0xFF4A535F), Color(0xFF2E343D))), RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFF59636F), RoundedCornerShape(14.dp))
            .padding(10.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Text(
            name.uppercase(),
            Modifier.background(Color(0xFF15171B), RoundedCornerShape(4.dp)).padding(horizontal = 8.dp, vertical = 3.dp),
            color = Color.White,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
            maxLines = 2,
        )
        when (kind) {
            ControlKind.BUTTON -> RoundButton(name) { onSet(0) }
            ControlKind.SWITCH -> Lever(name, value == 1) { onSet(if (it) 1 else 0) }
            ControlKind.LEVEL -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
                repeat(kind.values) {
                    Keycap("$it", "$name: $it", Modifier.weight(1f).height(44.dp), lit = it == value) { onSet(it) }
                }
            }
        }
    }
}

/** Pulsador rojo que se hunde al tocarlo. */
@Composable
private fun RoundButton(name: String, onPress: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press = stringResource(R.string.caos_button)
    Box(
        Modifier
            .size(64.dp)
            .background(Color(0xFF1E2228), CircleShape)
            .padding(6.dp)
            .clearAndSetSemantics {
                contentDescription = "$press: $name"
                role = Role.Button
                onClick { onPress(); true }
            }
            .clickable(source, indication = null) { onPress() },
    ) {
        Box(Modifier.fillMaxSize().offset(y = 4.dp).background(Color(0xFF7A1F1A), CircleShape))
        Box(Modifier.fillMaxSize().offset { IntOffset(0, if (pressed) 4.dp.roundToPx() else 0) }.background(Brush.radialGradient(listOf(Color(0xFFFF8A80), Color(0xFFD9433B), Color(0xFFA8302A))), CircleShape))
    }
}

/** Interruptor de palanca: arriba, encendido, con su luz verde. */
@Composable
private fun Lever(name: String, on: Boolean, onChange: (Boolean) -> Unit) {
    val reduced = LocalReducedMotion.current
    val up by animateFloatAsState(if (on) 1f else 0f, if (reduced) tween(0) else tween(140), label = "palanca")
    val state = stringResource(if (on) R.string.web_on else R.string.web_off)
    Row(
        Modifier.toggleable(on, role = Role.Switch, onValueChange = onChange).semantics { contentDescription = name; stateDescription = state },
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp, 64.dp).background(Color(0xFF15171B), RoundedCornerShape(10.dp)).padding(4.dp)) {
            Box(
                Modifier
                    .size(32.dp, 28.dp)
                    .offset { IntOffset(0, (28.dp * (1 - up)).roundToPx()) }
                    .background(Brush.verticalGradient(listOf(Color(0xFFE9EDF2), Color(0xFF9AA3AE))), RoundedCornerShape(7.dp)),
            )
        }
        Box(
            Modifier
                .size(18.dp)
                .background(if (on) Color(0xFF3FD3A5) else Color(0xFF2A3A33), CircleShape)
                .border(2.dp, Color(0xFF15171B), CircleShape),
        )
    }
}
