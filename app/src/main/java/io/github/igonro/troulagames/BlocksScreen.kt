package io.github.igonro.troulagames

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.graphics.toColorInt
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** De quién es el turno, en una franja que siempre está en el mismo sitio. */
class Turn(val kind: String, val text: String)

private val CellShape = RoundedCornerShape(10.dp)

/** Pinta lo que describe un [ScreenBuilder]. */
@Composable
fun BlocksScreen(game: Game, play: RoomPlay) {
    val view = play.view
    val effects = play.party.effects
    val step = view.getString("step")
    val over = view.getString("phase") == "END"
    val frames = view.optJSONArray("frames")?.objects().orEmpty()
    var frame by rememberSaveable(step) { mutableIntStateOf(0) }
    var since by rememberSaveable(step) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var pausedAt by remember(step) { mutableLongStateOf(0) }
    var fields by rememberSaveable(step) { mutableStateOf(emptyMap<String, String>()) }

    fun send(action: JSONObject) {
        // Una copia, porque la acción forma parte de la pantalla y se puede volver a tocar.
        play.send(JSONObject(action.toString()).put("ms", SystemClock.elapsedRealtime() - since).put("step", step))
    }

    val shown = frames.getOrNull(frame) ?: view
    // Un fotograma puede traer su propia franja y su sonido, para no adelantar lo que pasa después.
    val turn = (shown.optJSONObject("turn") ?: view.optJSONObject("turn"))?.let { Turn(it.getString("kind"), it.getString("text")) }
    val yours = turn?.kind == "YOU"
    LaunchedEffect(yours) { if (yours && !over) effects.turn() }
    val sound = if (shown.has("sound")) shown.getString("sound") else view.optString("sound")
    LaunchedEffect(sound) { effects.named(sound.substringBefore(':')) }
    if (play.isHost && view.has("say")) {
        val narrator = rememberNarrator()
        val text = view.getString("say")
        LaunchedEffect(text) { if (play.party.settings.sound) narrator.say(text) }
    }

    // El orden de las cartas de la mano y lo ya animado duran toda la partida.
    val orders = remember { mutableMapOf<String, List<String>>() }
    val seen = remember { Seen() }
    PlayScreen(
        game,
        playing = !over || play.onBoard,
        play.onLeave,
        step = step,
        turn = turn,
        cheer = view.optString("cheer"),
        actions = {
            @Composable
            fun Action(block: JSONObject, modifier: Modifier = Modifier) {
                val text = block.getString("text")
                val needs = block.optString("needs")
                val onClick = {
                    val action = JSONObject(block.getJSONObject("act").toString())
                    if (needs.isNotEmpty()) action.put(needs, fields[needs].orEmpty().trim())
                    send(action)
                }
                val enabled = block.optBoolean("enabled", true) && (needs.isEmpty() || fields[needs].orEmpty().isNotBlank())
                when (block.getString("t")) {
                    "main" -> BigButton(text, onClick, modifier, enabled = enabled)
                    "button" -> SecondaryButton(text, onClick, modifier, enabled = enabled)
                    else -> Hint(text)
                }
            }
            pairButtons(shown.getJSONArray("actions").objects()).forEach { row ->
                if (row.size == 1) Action(row.single()) else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { Action(it, Modifier.weight(1f)) } }
            }
            if (over) RoomEndActions(play)
        },
    ) {
        val paused = isPaused()
        LaunchedEffect(step, paused) {
            if (paused) {
                pausedAt = SystemClock.elapsedRealtime()
                return@LaunchedEffect
            }
            // Leer las instrucciones no cuenta como tiempo de la prueba.
            if (pausedAt > 0) since += SystemClock.elapsedRealtime() - pausedAt
            pausedAt = 0
            if (frames.isEmpty()) return@LaunchedEffect
            while (frame < frames.size) {
                delay(frames[frame].getLong("ms"))
                if (++frame == frames.size) since = SystemClock.elapsedRealtime()
            }
            // Si se perdió la conexión, se vuelve a enviar.
            view.optJSONObject("auto")?.let(::send)
        }
        play.onTick?.let { tick ->
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            LaunchedEffect(paused, over) {
                if (!paused && !over) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                    while (true) {
                        delay(MINI_TICK_MS)
                        tick()
                    }
                }
            }
        }
        if (view.has("left")) Clock(view.getInt("left"), effects)
        CompositionLocalProvider(LocalSeen provides seen) {
            // Mientras llega la pantalla siguiente se queda la última, en vez de una vacía.
            val ui = shown.getJSONArray("ui").objects().ifEmpty { frames.lastOrNull()?.getJSONArray("ui")?.objects().orEmpty() }
            ui.forEach { Block(it, step, effects, fields, orders, { id, value -> fields = fields + (id to value) }, ::send) }
        }
    }
}

@Composable
private fun Block(block: JSONObject, step: String, effects: Effects, fields: Map<String, String>, orders: MutableMap<String, List<String>>, onField: (String, String) -> Unit, send: (JSONObject) -> Unit) {
    val text = block.optString("text")
    when (block.getString("t")) {
        "big" -> Headline(text)
        "title" -> Text(text, Modifier.fillMaxWidth().semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
        "hint" -> Hint(text)
        "card" -> WordCard(text, block.color() ?: MaterialTheme.colorScheme.surfaceContainerHighest, if (block.color() == null) MaterialTheme.colorScheme.onSurface else Ink, paper = block.color()?.takeIf { block.getBoolean("filled") } ?: CardPaper) {
            val sub = block.getString("sub")
            if (sub.isNotEmpty()) Text(sub, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        }
        "panel" -> Panel {
            val title = block.getString("title")
            if (title.isNotEmpty()) Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            block.getJSONArray("lines").objects().forEach { line ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val weight = if (line.getBoolean("strong")) FontWeight.Bold else null
                    Text(line.getString("text"), Modifier.weight(1f), fontWeight = weight, style = MaterialTheme.typography.bodyLarge)
                    val gain = line.optInt("gain")
                    if (gain != 0) GainChip(gain, "$step/${line.getString("text")}")
                    Text(line.getString("value"), fontWeight = weight, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
        "scores" -> Scores(block, step)
        "line" -> NumberLine(block)
        "timeline" -> Timeline(block, step, send)
        "signal" -> Signal(block, send)
        "stopwatch" -> Stopwatch(block, send)
        "shredder" -> Shredder(block)
        "corro" -> BlockRing(block)
        "suitcase" -> Suitcase(block)
        "siren" -> Siren()
        "secret" -> Secret(block)
        "seats" -> Seats(block, send)
        "speech" -> Speech(block)
        "piles" -> Piles(block, step, send)
        "sea" -> Sea(block, send)
        "race" -> Race(block)
        "case" -> CaseFile(block)
        "progress" -> Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            val value = block.getInt("value")
            val max = block.getInt("max")
            Text(block.getString("label"), style = MaterialTheme.typography.titleMedium)
            LinearProgressIndicator(
                { value / max.toFloat() },
                Modifier.fillMaxWidth(),
                color = if (value * 4 <= max) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = LocalContentColor.current.copy(alpha = 0.2f),
                drawStopIndicator = {},
            )
        }
        "options" -> block.getJSONArray("cells").objects().chunked(block.getInt("columns")).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { cell -> Box(Modifier.weight(1f)) { Option(cell, narrow = block.getInt("columns") > 1, send) } }
            }
        }
        "grid" -> Grid(block, step, effects, send)
        "balls" -> Balls(block)
        "ticket" -> Ticket(block, send)
        "letters" -> Letters(block.getJSONArray("words").strings())
        "wheel" -> SpinWheel(block, effects, send)
        "dictionary" -> Diccionario(block)
        "cards" -> Cards(block, step, orders, send)
        "dice" -> DiceRow(block, send)
        "spots" -> Spots(block, send)
        "wires" -> Wires(block, step, send)
        "push" -> PushButton(block, send)
        "lamps" -> Lamps(block)
        "result" -> Result(text, block.getString("sub"))
        "display" -> Display(text, sub = block.optString("sub"))
        "keypad" -> block.getString("id").let { id -> Keypad(block, fields[id].orEmpty()) { onField(id, it) } }
        "field" -> {
            val id = block.getString("id")
            val number = block.getBoolean("number")
            OutlinedTextField(
                fields[id].orEmpty(),
                { value -> onField(id, (if (number) value.filter(Char::isDigit) else value.replace("\n", " ")).take(block.getInt("max"))) },
                Modifier.fillMaxWidth(),
                label = { Text(block.getString("label")) },
                keyboardOptions = if (number) KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done) else KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                singleLine = true,
                shape = CardShape,
            )
        }
    }
}

/** Junta de dos en dos los botones cortos que van seguidos, para dejar más sitio a la mesa. */
fun pairButtons(actions: List<JSONObject>): List<List<JSONObject>> {
    val rows = mutableListOf<MutableList<JSONObject>>()
    fun short(action: JSONObject) = action.getString("t") != "hint" && action.getString("text").length <= 22
    actions.forEach { action ->
        val last = rows.lastOrNull()
        if (last != null && last.size == 1 && last[0].getString("t") == "button" && short(last[0]) && short(action)) last += action else rows += mutableListOf(action)
    }
    return rows
}

private fun JSONObject.color() = optString("color").takeIf(String::isNotEmpty)?.let { Color(it.toColorInt()) }
private fun JSONObject.mark() = optString("mark").takeIf(String::isNotEmpty)?.let(Mark::valueOf) ?: Mark.NONE

@Composable
private fun Option(cell: JSONObject, narrow: Boolean, send: (JSONObject) -> Unit) {
    val action = cell.optJSONObject("act")
    OptionCard(cell.mark(), enabled = action != null, { action?.let(send) }, Modifier.heightIn(min = 56.dp).padding(12.dp, 10.dp), dimmed = cell.optBoolean("dim"), narrow = narrow) {
        Text(cell.getString("text"), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
        val sub = cell.optString("sub")
        if (sub.isNotEmpty()) Text(sub, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Grid(block: JSONObject, step: String, effects: Effects, send: (JSONObject) -> Unit) {
    val columns = block.getInt("columns")
    val cells = block.getJSONArray("cells").objects()
    val count = block.optInt("pick")
    val order = block.optJSONArray("order")?.ints().orEmpty()
    val repeats = block.optBoolean("repeats")
    var picks by rememberSaveable(step) { mutableStateOf(emptyList<Int>()) }
    var errors by rememberSaveable(step) { mutableIntStateOf(0) }
    var last by remember(step) { mutableIntStateOf(-1) }

    fun pick(index: Int) {
        // Si ya estaban todas y no ha llegado, porque se cortó la conexión, se empieza de nuevo.
        if (picks.size == count) picks = emptyList()
        last = index
        if (order.isNotEmpty() && order[picks.size] != index) {
            errors++
            effects.foul()
            return
        }
        if (index in picks && !repeats) {
            // Tocar otra vez la quita, salvo si hay que seguir un orden.
            if (order.isEmpty()) picks = picks - index
            return
        }
        if (block.optString("look") == "pads") effects.named("echo$index")
        picks = picks + index
        if (picks.size == count) send(JSONObject().put("picks", JSONArray(picks)).put("errors", errors))
    }

    val gap = if (columns > 6 || block.optBoolean("thin")) 3.dp else 6.dp
    BoxWithConstraints {
        val width = (maxWidth - gap * (columns - 1)) / columns
        val (height, largest) = when {
            block.optBoolean("thin") -> 38.dp to 18.dp
            block.optBoolean("flat") -> 52.dp to 24.dp
            else -> width to (width * 0.55f).coerceAtMost(40.dp)
        }
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            cells.chunked(columns).forEachIndexed { row, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    line.forEachIndexed { column, cell ->
                        val index = row * columns + column
                        val action = cell.optJSONObject("act")
                        val picked = index in picks
                        val mark = if (picked && !repeats) Mark.CHOSEN else cell.mark()
                        val onClick = if (count > 0) ({ pick(index) }) else action?.let { { send(it) } }
                        val number = if (picked && block.optBoolean("numbered")) "${picks.indexOf(index) + 1}" else if (repeats && index == last) "${picks.size} de $count" else ""
                        GridCell(cell, mark, number, width, height, largest, onClick, Modifier.size(width, height), block.optString("look"))
                    }
                }
            }
        }
    }
}

private val KeyFace = Brush.verticalGradient(listOf(Color(0xFFFBFBFD), Color(0xFFDCDDE3)))
private val RadarGlass = Color(0xFF072A1B)
private val CardBack = Brush.linearGradient(listOf(Color(0xFFC8423C), Color(0xFF9E2B27), Color(0xFFC8423C), Color(0xFF9E2B27)), end = Offset(40f, 40f), tileMode = TileMode.Repeated)
private val Plate = Brush.verticalGradient(listOf(Color(0xFFE4E8ED), Color(0xFFAEB6C0)))
private val RadarLine = Color(0xFF2E8F5E)
private val RadarText = Color(0xFF8CFFB9)
private val Water = Brush.verticalGradient(listOf(Color(0xFF3E8FC7), Color(0xFF256A9E)))
private val Wood = Brush.verticalGradient(listOf(Color(0xFFF5DDAE), Color(0xFFE0B676)))

/**
 * Casilla de una cuadrícula. Con [look] parece otra cosa: «keys» son teclas, «radar» una pantalla de radar, «sea» agua, «tile» fichas
 * de madera, «pads» botones de juguete que se encienden y «plate» una placa de metal.
 */
@Composable
private fun GridCell(cell: JSONObject, mark: Mark, number: String, width: Dp, height: Dp, largest: Dp, onClick: (() -> Unit)?, modifier: Modifier, look: String) {
    val colors = MaterialTheme.colorScheme
    val own = cell.color()
    val (background, content) = when (mark) {
        Mark.CHOSEN -> colors.primary to colors.onPrimary
        Mark.RIGHT -> GoColor to Ink
        Mark.WRONG -> WaitColor to Ink
        Mark.NONE -> if (own != null) own to Ink else colors.surfaceContainerHighest to colors.onSurface
    }
    val text = cell.getString("text")
    val sub = number.ifEmpty { cell.optString("sub") }
    val says = cell.optString("says")
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val (paint, ink, edge) = when {
        look == "keys" && mark == Mark.NONE && own == null -> Triple(KeyFace, Ink, Color(0xFF9EA4AE))
        look == "keys" -> Triple(SolidColor(background), Ink, lerp(background, Color.Black, 0.3f))
        look == "radar" && mark == Mark.CHOSEN -> Triple(SolidColor(Color(0xFF14663F)), Color.White, null)
        look == "radar" -> Triple(SolidColor(own ?: RadarGlass), if (own != null) Ink else RadarText, null)
        look == "plate" -> Triple(Plate, Ink, null)
        // Cartas: boca abajo si no llevan nada escrito.
        look == "deck" && text.isEmpty() -> Triple(CardBack, Color.White, Color(0xFF6E1A1A))
        // La de ahora, en azul: el saco de dinero es dorado.
        look == "deck" && mark == Mark.CHOSEN -> Triple(SolidColor(Color(0xFF63BDFF)), Ink, Color(0xFF2F7AB8))
        look == "deck" && mark == Mark.NONE -> Triple(SolidColor(Color(0xFFFFFBF0)), Ink, Color(0xFFB9B2A0))
        look == "sea" && mark == Mark.NONE && own == null -> Triple(Water, Color.White, null)
        // Papeleta de apuesta, con una franja del color de su animal.
        look == "slip" && own != null -> Triple(Brush.verticalGradient(0f to own, 0.16f to own, 0.16f to CardPaper, 1f to Color(0xFFF3E6C2)), Ink, Color(0xFFC9B98C))
        look == "tile" && mark == Mark.NONE && own == null -> Triple(Wood, Ink, Color(0xFFA9783A))
        look == "tile" -> Triple(SolidColor(background), content, lerp(background, Color.Black, 0.3f))
        // Botones de juguete que se encienden: apagados se ven oscuros, no transparentes.
        look == "pads" && own != null -> (if (cell.optBoolean("dim")) lerp(own, Color.Black, 0.55f) else own).let {
            Triple(Brush.verticalGradient(listOf(lerp(it, Color.White, 0.32f), it, it, lerp(it, Color.Black, 0.14f))), Ink, lerp(own, Color.Black, 0.5f))
        }
        else -> Triple(SolidColor(background), content, null)
    }
    val down = edge != null && pressed
    Column(
        modifier
            .alpha(if (cell.optBoolean("blank")) 0f else if (cell.optBoolean("dim") && look != "pads") 0.45f else 1f)
            .then(if (edge != null) Modifier.background(edge, CellShape).padding(bottom = if (down) 1.dp else 4.dp).offset(y = if (down) 3.dp else 0.dp) else Modifier)
            .clip(CellShape)
            .background(paint)
            .then(
                when {
                    look == "radar" && onClick != null && mark == Mark.NONE -> Modifier.border(2.dp, RadarText, CellShape)
                    look == "radar" -> Modifier.border(1.dp, RadarLine, CellShape)
                    edge == null && look != "sea" && onClick != null && mark == Mark.NONE -> Modifier.border(1.5.dp, colors.outline, CellShape)
                    look == "sea" && onClick != null && mark == Mark.NONE -> Modifier.border(1.dp, Color.White.copy(alpha = 0.5f), CellShape)
                    else -> Modifier
                },
            )
            .then(if (onClick != null) Modifier.clickable(source, LocalIndication.current, onClick = onClick) else Modifier)
            .then(if (says.isNotEmpty()) Modifier.semantics { contentDescription = says } else Modifier),
        Arrangement.Center,
        Alignment.CenterHorizontally,
    ) {
        val length = text.codePointCount(0, text.length).coerceAtLeast(1)
        // La letra se calcula para que quepa siempre, aunque en Android se haya elegido más grande.
        // Si cabe en dos renglones, se reparte entre los dos.
        val lines = if (' ' in text && sub.isEmpty() && height >= 52.dp) length / 2 + 3 else length
        val size = with(LocalDensity.current) { minOf(largest, width * 1.4f / lines).coerceAtLeast(if (height < 48.dp) 12.dp else 9.dp).toSp() }
        if (text.isNotEmpty()) Text(text, color = ink, fontSize = size, lineHeight = 1.1.em, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = if (' ' in text) 2 else 1)
        if (sub.isNotEmpty()) Text(sub, color = ink, fontSize = with(LocalDensity.current) { 12.dp.toSp() }, lineHeight = 1.1.em, textAlign = TextAlign.Center, maxLines = 2)
    }
}

/** El bombo y la última bola. En las pantallas altas el bombo va encima y crece hasta llenar el hueco. */
@Composable
private fun Balls(block: JSONObject) {
    val small = block.optBoolean("small")
    val tall = !small && LocalStage.current.height > 640.dp
    if (tall) Box(Modifier.fillMaxWidth(), Alignment.Center) { Drum(block.getJSONArray("numbers").ints().hashCode(), rememberFill(104.dp, 280.dp)) }
    // Si salen de dos en dos, son igual de grandes y el texto va debajo, que al lado no cabe.
    val pair = !small && block.getJSONArray("numbers").length() > 1
    BallsRow(block, small, drum = !tall, pair)
    if (pair) Hint(block.getString("text"))
}

@Composable
private fun BallsRow(block: JSONObject, small: Boolean, drum: Boolean, pair: Boolean) = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val count = block.getJSONArray("numbers").length()
    val past = block.getJSONArray("before").length() > 0
    // Si no caben, encogen todas a la vez con el bombo: si se apretaran, la última quedaría aplastada.
    val parts = (if (drum) DRUM_WIDTH else 0f) + if (pair) count.toFloat() else 1 + SECOND_BALL * (count - 1)
    val aside = if (pair) if (past) 60.dp else 0.dp else 96.dp
    val large = minOf(if (small) 56.dp else 84.dp, (maxWidth - 12.dp * (count + if (drum) 1 else 0) - aside) / parts)
    BallsRow(block, large, drum, pair)
}

/** Lo que miden el ancho del bombo y la segunda bola, cuando es menor, respecto a la bola grande. */
private const val DRUM_WIDTH = 1.31f
private const val SECOND_BALL = .72f

@Composable
private fun BallsRow(block: JSONObject, large: Dp, drum: Boolean, pair: Boolean) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
    val color = block.color()!!
    val numbers = block.getJSONArray("numbers").ints()
    val reduced = LocalReducedMotion.current
    if (drum) Drum(numbers.hashCode(), large * DRUM_WIDTH / 1.06f)
    numbers.forEachIndexed { index, number ->
        key(number) {
            // La bola nueva llega rodando desde la izquierda, una vez.
            val roll = remember { Animatable(if ((index == 0 || pair) && !reduced) 0f else 1f) }
            LaunchedEffect(Unit) { roll.animateTo(1f, tween(480, easing = FastOutSlowInEasing)) }
            Box(
                Modifier
                    .size(if (index == 0 || pair) large else large * SECOND_BALL)
                    .graphicsLayer {
                        translationX = -size.width * 2.5f * (1 - roll.value)
                        rotationZ = -300f * (1 - roll.value)
                    }
                    .shadow(4.dp, CircleShape)
                    .background(Brush.radialGradient(listOf(lerp(color, Color.White, 0.45f), color, lerp(color, Color.Black, 0.25f)), center = Offset(60f, 50f)), CircleShape)
                    .padding(large * if (index == 0 || pair) 0.14f else 0.1f)
                    .background(Color.White, CircleShape),
                Alignment.Center,
            ) {
                Text("$number", color = Ink, fontSize = with(LocalDensity.current) { (large * if (index == 0 || pair) 0.43f else 0.29f).toSp() }, fontWeight = FontWeight.Black)
            }
        }
    }
    Column(Modifier.weight(1f, fill = false), Arrangement.spacedBy(4.dp)) {
        if (!pair) Text(block.getString("text"), style = MaterialTheme.typography.titleMedium)
        // Las anteriores, de la última a la primera.
        val before = block.getJSONArray("before").ints()
        if (before.isNotEmpty()) FlowRow(Modifier.semantics(mergeDescendants = true) { contentDescription = "Antes: ${before.joinToString(", ")}" }, Arrangement.spacedBy(3.dp), Arrangement.spacedBy(3.dp)) {
            before.forEach { Text("$it", Modifier.size(28.dp).background(Color(0xFFF7E9C8), CircleShape).padding(top = 4.dp).clearAndSetSemantics {}, color = Ink, fontWeight = FontWeight.Bold, fontSize = with(LocalDensity.current) { 14.dp.toSp() }, lineHeight = with(LocalDensity.current) { 18.dp.toSp() }, textAlign = TextAlign.Center) }
        }
    }
}

private val TicketWrong = Color(0xFFFFD866)
private val VoidPaper = Color(0xFFE6E4EB)
private val StampRed = Color(0xFFB3261E)

/** Cartón de papel, igual en el tema claro y en el oscuro. */
@Composable
private fun Ticket(block: JSONObject, send: (JSONObject) -> Unit) = Column(Modifier.fillMaxWidth().clip(CellShape).background(block.color()!!).padding(start = 5.dp, end = 5.dp, bottom = 5.dp)) {
    val reduced = LocalReducedMotion.current
    val color = block.color()!!
    val columns = block.getInt("columns")
    val stamp = block.optString("stamp")
    // Anulado, el papel se queda en gris.
    val paper = if (stamp.isEmpty()) Color.White else VoidPaper
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp), Arrangement.SpaceBetween) {
        Text(block.getString("title"), color = Color.White, fontWeight = FontWeight.Bold)
        Text(block.getString("note"), color = Color.White, fontWeight = FontWeight.Bold)
    }
    BoxWithConstraints(contentAlignment = Alignment.Center) {
        val width = (maxWidth - 1.dp * (columns - 1)) / columns
        // Los cartones con pocas columnas tienen las casillas más grandes.
        val most = if (columns < 5) 72.dp else 56.dp
        val height = width.coerceIn(if (block.optBoolean("small")) 36.dp else 42.dp, most)
        Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
            block.getJSONArray("cells").objects().chunked(columns).forEach { line ->
                Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                    line.forEach { cell ->
                        val action = cell.optJSONObject("act")
                        val text = cell.getString("text")
                        val says = cell.optString("says")
                        val marked = cell.mark() == Mark.RIGHT
                        val wrong = cell.mark() == Mark.WRONG
                        Box(
                            Modifier
                                .size(width, height)
                                .background(if (text.isEmpty()) color.copy(alpha = 0.35f).compositeOver(Color.White) else if (wrong && stamp.isEmpty()) TicketWrong else paper)
                                .then(if (action != null) Modifier.clickable { send(action) } else Modifier)
                                .then(if (says.isNotEmpty()) Modifier.semantics { contentDescription = says } else Modifier),
                            Alignment.Center,
                        ) {
                            // La marca del rotulador de bingo aparece de golpe, con un pequeño rebote.
                            if (marked) key(text) {
                                val dab = remember { Animatable(if (reduced) 1f else 0.4f) }
                                LaunchedEffect(Unit) { dab.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 600f)) }
                                Box(Modifier.size(minOf(width, height) - 4.dp).graphicsLayer { scaleX = dab.value; scaleY = dab.value }.background(color.copy(alpha = 0.85f), CircleShape))
                            }
                            if (text.isNotEmpty()) Text(text, color = if (marked) Color.White else if (wrong && stamp.isNotEmpty()) StampRed else Ink, fontSize = with(LocalDensity.current) { (width * 0.56f).coerceAtMost(most / 2).toSp() }, fontWeight = FontWeight.Bold, textDecoration = if (wrong) TextDecoration.LineThrough else null)
                        }
                    }
                }
            }
        }
        if (stamp.isNotEmpty()) Text(
            stamp,
            Modifier.stamped(stamp + block.getString("title")).background(Color.White.copy(alpha = 0.9f), RoundedCornerShape(8.dp)).border(4.dp, StampRed, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 3.dp),
            color = StampRed,
            fontWeight = FontWeight.Black,
            fontSize = with(LocalDensity.current) { (if (columns < 5) 36.dp else 26.dp).toSp() },
        )
    }
}

/** Las palabras del panel, sin partir ninguna entre dos líneas. */
@Composable
private fun Letters(words: List<String>) = BoxWithConstraints(
    // El panel del concurso: un marco oscuro con casillas que se dan la vuelta al salir su letra.
    Modifier.fillMaxWidth().shadow(4.dp, RoundedCornerShape(14.dp)).background(BoardFrame, RoundedCornerShape(14.dp)).padding(10.dp),
) {
    val size = ((maxWidth - 3.dp * 12) / words.maxOf { it.length }.coerceAtLeast(9)).coerceAtMost(if (LocalStage.current.height < 570.dp) 25.dp else 32.dp)
    val reduced = LocalReducedMotion.current
    FlowRow(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = words.joinToString(" ") { it.replace('_', '·') } },
        horizontalArrangement = Arrangement.spacedBy(size * 0.7f, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        words.forEachIndexed { at, word ->
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                word.forEachIndexed { index, letter ->
                    key(at, index) {
                        val hidden = letter == '_'
                        var was by remember { mutableStateOf(hidden) }
                        val turn = remember(hidden) { Animatable(if (was && !hidden && !reduced) 0f else 1f) }
                        LaunchedEffect(hidden) {
                            if (turn.value == 0f) {
                                turn.animateTo(1f, tween(380, delayMillis = 60 * index, easing = FastOutSlowInEasing))
                            }
                            was = hidden
                        }
                        val face = if (hidden || turn.value < 0.5f) BoardHidden else SolidColor(CardPaper)
                        Box(
                            Modifier
                                .size(size, size * 1.18f)
                                .graphicsLayer { rotationX = 180f * (1 - turn.value) }
                                .background(face, RoundedCornerShape(5.dp)),
                            Alignment.Center,
                        ) {
                            if (!hidden && turn.value >= 0.5f) Text("$letter", color = Ink, fontSize = with(LocalDensity.current) { (size * 0.7f).toSp() }, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private val BoardFrame = Color(0xFF1F2A44)
private val BoardHidden = Brush.verticalGradient(listOf(Color(0xFF4C7BD9), Color(0xFF2F5DB8)))
