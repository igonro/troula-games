package io.github.igonro.troulagames

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.toColorInt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject

// Piezas que parecen lo que son: cartas, dados, cables, botones… Las pintan BlocksScreen.kt y, igual, web.html.

/** Si en los ajustes de Android se han quitado las animaciones. */
val LocalReducedMotion = staticCompositionLocalOf { false }

fun reducedMotion(context: Context) =
    Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/**
 * Lo que ya se ha animado, para que una tirada o una carta nueva se animen una sola vez aunque la pantalla se vuelva a pintar.
 * Solo crece unas decenas de textos por partida.
 */
class Seen {
    private val done = HashSet<String>()
    fun first(id: String) = done.add(id)

    /** Dónde se quedó la ruleta, para que el siguiente giro salga de ahí. */
    var wheel = Float.NaN
    var wheelSize = 0.dp
}

/** Cada partida lleva la cuenta de lo que ya se ha animado. */
val LocalSeen = staticCompositionLocalOf { Seen() }

/** Papel de las cartas, igual en el tema claro y en el oscuro, como el cartón del bingo. */
val CardPaper = Color(0xFFFFFCF3)
private val CardEdge = Color(0xFFDDD4BF)
private val CardSoft = Color(0xFF6B6386)

/** Tamaños de carta: pequeña para las filas de la mesa, normal en la mano y grande cuando es lo único que importa. */
fun cardWidth(size: Int, available: Dp) = when (size) {
    0 -> 64.dp
    2 -> (available * 0.45f).coerceIn(130.dp, 170.dp)
    else -> 96.dp
}

private fun JSONObject.colorOr(default: Color) = optString("color").takeIf(String::isNotEmpty)?.let { Color(it.toColorInt()) } ?: default
private fun JSONObject.markOf() = optString("mark").takeIf(String::isNotEmpty)?.let(Mark::valueOf) ?: Mark.NONE

/** Lo que lee un lector de pantalla de una carta. */
fun JSONObject.cardSays() = optString("says").ifEmpty {
    if (optBoolean("back")) "Carta boca abajo" else listOf(optString("title"), optString("sub")).filter(String::isNotEmpty).joinToString(". ")
}

/** Una carta de papel. Boca abajo enseña el dorso del color de la carta. */
@Composable
fun PaperCard(face: JSONObject, width: Dp, modifier: Modifier = Modifier, lifted: Boolean = false, squat: Boolean = false) {
    val shape = RoundedCornerShape(width * 0.09f)
    val accent = face.colorOr(Color(0xFF7D769A))
    val mark = face.markOf()
    val ring = when {
        lifted || mark == Mark.CHOSEN -> MaterialTheme.colorScheme.primary
        mark == Mark.RIGHT -> GoColor
        mark == Mark.WRONG -> WaitColor
        else -> null
    }
    val height = width * if (squat) 1.02f else 1.4f
    if (face.optBoolean("slot")) {
        // Hueco de la mesa: solo el contorno.
        Box(
            modifier.size(width, height).border(1.5.dp, softContent(), shape),
            Alignment.Center,
        ) {
            val text = face.optString("title")
            if (text.isNotEmpty()) Text(text, color = softContent(), fontSize = sp(width * 0.3f), textAlign = TextAlign.Center)
        }
        return
    }
    Box(
        modifier
            .size(width, height)
            .shadow(if (lifted) 10.dp else 3.dp, shape)
            .then(if (ring != null) Modifier.border(3.dp, ring, shape) else Modifier)
            .clip(shape)
            .background(if (face.optBoolean("back")) accent else CardPaper),
    ) {
        if (face.optBoolean("back")) CardBack(face, width) else CardFront(face, width, accent, squat)
        if (face.optBoolean("dim")) Box(Modifier.fillMaxSize().background(Color(0x8CFFFFFF)))
        if (mark == Mark.RIGHT || mark == Mark.WRONG) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(width * 0.24f).background(ring!!, CircleShape),
                Alignment.Center,
            ) { Text(if (mark == Mark.RIGHT) "✓" else "✕", color = Ink, fontSize = sp(width * 0.15f), fontWeight = FontWeight.Bold) }
        }
    }
}

/** Mazo boca abajo con las cartas que quedan, más alto cuantas más haya. */
@Composable
fun Pile(count: Int, color: Color, says: String, width: Dp = 64.dp) {
    val face = JSONObject().put("back", true).put("color", color.css()).put("title", "$count")
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = says }, Alignment.Center) {
        Box {
            // Una carta más debajo por cada diez que queden, hasta tres.
            repeat(minOf(3, (count + 9) / 10)) { below ->
                val offset = (3 - below) * 3
                Box(Modifier.offset(offset.dp, offset.dp).size(width, width * 1.4f).shadow(2.dp, RoundedCornerShape(width * 0.09f)).background(lerp(color, Ink, 0.25f), RoundedCornerShape(width * 0.09f)))
            }
            PaperCard(face, width)
        }
    }
}

@Composable
private fun softContent() = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)

@Composable
private fun sp(size: Dp) = with(LocalDensity.current) { size.toSp() }

@Composable
private fun BoxScope.CardFront(face: JSONObject, width: Dp, accent: Color, squat: Boolean) {
    val icon = face.optString("icon")
    val title = face.optString("title")
    val corner = face.optString("corner").ifEmpty { icon }
    val sub = face.optString("sub")
    // Marco interior del color de la carta, como en las barajas.
    Box(Modifier.fillMaxSize().padding(width * 0.05f).border(1.5.dp, accent.copy(alpha = 0.55f), RoundedCornerShape(width * 0.06f)))
    if (corner.isNotEmpty() && !squat) {
        Text(corner, Modifier.padding(start = width * 0.08f, top = width * 0.06f), color = lerp(accent, Ink, 0.55f), fontSize = sp(width * 0.15f), fontWeight = FontWeight.Black, lineHeight = 1.em)
        Text(
            corner,
            Modifier.align(Alignment.BottomEnd).padding(end = width * 0.08f, bottom = width * 0.06f).rotate(180f),
            color = lerp(accent, Ink, 0.55f),
            fontSize = sp(width * 0.15f),
            fontWeight = FontWeight.Black,
            lineHeight = 1.em,
        )
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = width * 0.1f, vertical = if (squat) 0.dp else width * 0.2f),
        Arrangement.spacedBy(width * 0.03f, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        if (icon.isNotEmpty()) Text(icon, fontSize = sp(width * if (title.isEmpty()) 0.5f else 0.34f), lineHeight = 1.1.em)
        if (title.isNotEmpty()) {
            val number = title.length <= 3 && title.all { it.isDigit() }
            Text(
                title,
                color = Ink,
                fontSize = sp(width * if (number && squat) 0.42f else if (number) 0.34f else if (icon.isEmpty()) 0.18f else 0.135f),
                fontFamily = Lilita,
                lineHeight = 1.05.em,
                textAlign = TextAlign.Center,
                maxLines = if (number) 1 else 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (sub.isNotEmpty() && width >= 120.dp) Text(sub, color = CardSoft, fontSize = sp(width * 0.075f), lineHeight = 1.15.em, textAlign = TextAlign.Center, maxLines = 4)
        else if (sub.isNotEmpty() && sub.length <= 6) Text(sub, color = CardSoft, fontSize = sp(width * if (squat) 0.24f else 0.13f), lineHeight = 1.1.em, textAlign = TextAlign.Center, maxLines = 1)
    }
}

@Composable
private fun BoxScope.CardBack(face: JSONObject, width: Dp) {
    Canvas(Modifier.fillMaxSize()) {
        val inset = width.toPx() * 0.07f
        val line = Color.White.copy(alpha = 0.22f)
        val step = size.width / 6
        var x = -size.height
        while (x < size.width) {
            drawLine(line, Offset(x, 0f), Offset(x + size.height, size.height), 2f)
            drawLine(line, Offset(x + size.height, 0f), Offset(x, size.height), 2f)
            x += step
        }
        drawRoundRect(Color.White.copy(alpha = 0.85f), Offset(inset, inset), Size(size.width - 2 * inset, size.height - 2 * inset), CornerRadius(inset), style = Stroke(3f))
        drawCircle(Color.White.copy(alpha = 0.9f), size.width * 0.17f, center, style = Stroke(4f))
        if (face.optString("title").isNotEmpty()) drawCircle(Color.White, size.width * 0.3f, center)
    }
    // Lo que se sabe del mazo, como cuántas cartas quedan.
    val title = face.optString("title")
    if (title.isNotEmpty()) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, color = Ink, fontSize = sp(width * 0.2f), fontFamily = Lilita, lineHeight = 1.em)
            val sub = face.optString("sub")
            if (sub.isNotEmpty()) Text(sub, color = Ink, fontSize = sp(width * 0.11f), lineHeight = 1.em)
        }
    }
}

/** Carta que se da la vuelta al aparecer, para descubrir algo secreto. [id] distinto, otra vuelta. */
@Composable
fun FlipCard(id: String, color: Color, front: @Composable () -> Unit) {
    val reduced = LocalReducedMotion.current
    val turn = remember(id) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(id) { turn.animateTo(1f, tween(560, delayMillis = 150, easing = FastOutSlowInEasing)) }
    Box(
        Modifier.fillMaxWidth().graphicsLayer {
            rotationY = 180f * (1 - turn.value)
            cameraDistance = 14 * density
        },
    ) {
        front()
        // El dorso tapa la carta hasta que está de canto.
        if (turn.value < 0.5f) Box(Modifier.matchParentSize().clip(CardShape).background(color)) { CardBack(JSONObject(), 140.dp) }
    }
}

/** La carta llega a la mesa, una sola vez por [id]. */
@Composable
fun Modifier.dealt(id: String, fresh: Boolean): Modifier {
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val start = remember(id) { fresh && !reduced && seen.first("deal:$id") }
    val progress = remember(id) { Animatable(if (start) 0f else 1f) }
    LaunchedEffect(id) { if (start) progress.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        val left = 1 - progress.value
        translationY = -220f * left
        rotationZ = -14f * left
        alpha = (progress.value * 2).coerceAtMost(1f)
    }
}

/**
 * Cartas en la mesa, de izquierda a derecha, o una mano. En la mano se tocan para elegirlas, se arrastran para ordenarlas (o con las
 * flechas) y, si [play] no está vacío, se juegan con su botón. Fuera de la mano, tocar una carta que se pueda tocar la envía.
 */
@Composable
fun Cards(block: JSONObject, step: String, orders: MutableMap<String, List<String>>, send: (JSONObject) -> Unit) {
    val faces = block.getJSONArray("cards").objects()
    val hand = block.optString("hand")
    val size = block.optInt("size", 1)
    // Las cartas repetidas se distinguen por cuántas iguales van antes.
    val ids = faces.mapIndexed { index, face ->
        face.optString("id").ifEmpty { val text = face.optString("title"); "$text#${faces.take(index).count { it.optString("title") == text }}" }
    }
    if (hand.isEmpty()) {
        val label = block.optString("label")
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (label.isNotEmpty()) Text(label, Modifier.width(88.dp), style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
        BoxWithConstraints(Modifier.weight(1f)) {
            val gap = 6.dp
            val width = minOf(cardWidth(size, maxWidth), (maxWidth - gap * (faces.size - 1)) / faces.size.coerceAtLeast(1))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap, if (label.isEmpty()) Alignment.CenterHorizontally else Alignment.Start)) {
                faces.forEachIndexed { index, face ->
                    val action = face.optJSONObject("act")
                    key(ids[index]) {
                        PaperCard(
                            face,
                            width,
                            squat = block.optBoolean("squat"),
                            modifier = Modifier
                                .dealt("$step/${ids[index]}", face.optBoolean("new"))
                                .clearAndSetSemantics {
                                    contentDescription = face.cardSays()
                                    if (action != null) {
                                        role = Role.Button
                                        onClick { send(action); true }
                                    }
                                }
                                .then(if (action != null) Modifier.clickable { send(action) } else Modifier),
                        )
                    }
                }
            }
        }
        }
        return
    }
    Hand(hand, faces, ids, block.optString("play"), if (size == 0) 70.dp else 96.dp, step, orders, send)
}

@Composable
private fun Hand(hand: String, faces: List<JSONObject>, ids: List<String>, play: String, largest: Dp, step: String, orders: MutableMap<String, List<String>>, send: (JSONObject) -> Unit) {
    val reduced = LocalReducedMotion.current
    val byId = ids.zip(faces).toMap()
    var order by remember(hand) { mutableStateOf(emptyList<String>()) }
    // Se respeta el orden que haya elegido cada uno. Las cartas nuevas van al final.
    val stored = orders[hand].orEmpty()
    val shown = (order.ifEmpty { stored }).filter { it in byId } .let { kept -> kept + ids.filter { it !in kept } }
    var selected by remember(step) { mutableStateOf<String?>(null) }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragged by remember { mutableFloatStateOf(0f) }

    val current by rememberUpdatedState(shown)
    fun move(id: String, to: Int) {
        val list = current.toMutableList()
        list.remove(id)
        list.add(to.coerceIn(0, list.size), id)
        order = list
        orders[hand] = list
    }

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = shown.size.coerceAtLeast(1)
        // Si no caben bien en una fila, van en dos, como cuando se sujetan con las dos manos.
        val perRow = if (count > 6 && (maxWidth - largest) / (count - 1) < 40.dp) (count + 1) / 2 else count
        // Más pequeñas cuantas más haya, para que de cada una se vea bastante.
        val width = minOf(largest, maxWidth / perRow.coerceAtMost(3).coerceAtLeast(1) - 8.dp, maxWidth / (1 + 0.8f * (perRow - 1))).coerceAtLeast(56.dp)
        val step2 = if (perRow == 1) 0.dp else minOf(width + 6.dp, (maxWidth - width) / (perRow - 1))
        val rowWidth = width + step2 * (perRow - 1)
        val rows = (count + perRow - 1) / perRow
        val height = width * 1.4f
        // La fila de atrás asoma lo justo para leerla.
        val rowStep = height * 0.66f
        val density = LocalDensity.current
        val stepPx = with(density) { step2.toPx() }
        val full = maxWidth
        Box(Modifier.fillMaxWidth().height(height + rowStep * (rows - 1) + 36.dp).padding(top = 22.dp)) {
            shown.forEachIndexed { index, id -> key(id) {
                val face = byId.getValue(id)
                val row = index / perRow
                val column = index % perRow
                val inRow = if (row == rows - 1) count - perRow * row else perRow
                val middle = (inRow - 1) / 2f
                val tilt = if (inRow > 1) (column - middle) * minOf(4f, 20f / inRow) else 0f
                val isSelected = selected == id
                val baseX = (full - rowWidth) / 2 + step2 * column
                val baseY = rowStep * row + 2.dp * (column - middle) * (column - middle) * 4f / inRow
                val x by animateDpAsState(baseX, if (reduced || dragging == id) tween(0) else spring(stiffness = Spring.StiffnessMediumLow), label = "x")
                val lift by animateDpAsState(if (isSelected) (-20).dp else 0.dp, if (reduced) tween(0) else tween(160), label = "lift")
                val action = face.optJSONObject("act")
                run {
                    Box(
                        Modifier
                            .zIndex(if (dragging == id) 200f else if (isSelected) 100f else index.toFloat())
                            .offset { IntOffset((if (dragging == id) baseX + with(density) { dragged.toDp() } else x).roundToPx(), (baseY + lift).roundToPx()) }
                            .rotate(if (dragging == id || isSelected) 0f else tilt)
                            .dealt("$step/$id", face.optBoolean("new"))
                            .pointerInput(hand) {
                                detectHorizontalDragGestures(
                                    onDragStart = {
                                        dragging = id
                                        dragged = 0f
                                    },
                                    onDragEnd = {
                                        dragging = null
                                        dragged = 0f
                                    },
                                    onDragCancel = {
                                        dragging = null
                                        dragged = 0f
                                    },
                                ) { change, amount ->
                                    change.consume()
                                    dragged += amount
                                    if (stepPx > 0 && abs(dragged) > stepPx * 0.6f) {
                                        val now = current.indexOf(id)
                                        val target = (now + if (dragged > 0) 1 else -1).coerceIn(0, current.size - 1)
                                        if (target != now) {
                                            move(id, target)
                                            dragged -= if (dragged > 0) stepPx else -stepPx
                                        }
                                    }
                                }
                            }
                            .clickable(onClickLabel = if (isSelected) "Soltar" else "Elegir") { selected = if (isSelected) null else id }
                            .clearAndSetSemantics {
                                contentDescription = face.cardSays()
                                this.selected = isSelected
                                customActions = listOfNotNull(
                                    CustomAccessibilityAction("Mover a la izquierda") { move(id, index - 1); true }.takeIf { index > 0 },
                                    CustomAccessibilityAction("Mover a la derecha") { move(id, index + 1); true }.takeIf { index < shown.size - 1 },
                                    if (action != null && play.isNotEmpty()) CustomAccessibilityAction("$play ${face.optString("title")}") { send(action); true } else null,
                                )
                            },
                    ) { PaperCard(face, width, lifted = isSelected) }
                }
            } }
        }
    }
    val chosen = selected?.let(byId::get) ?: return
    val index = shown.indexOf(selected)
    // Al elegir una carta, sus botones pueden quedar por debajo de la pantalla: se acercan a la vista.
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(selected) { view.bringIntoView() }
    Column(Modifier.bringIntoViewRequester(view), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        FilledTonalIconButton({ move(selected!!, index - 1) }, Modifier.semantics { contentDescription = "Mover a la izquierda" }, enabled = index > 0) { Text("◀") }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(listOf(chosen.optString("icon"), chosen.optString("title")).filter(String::isNotEmpty).joinToString(" "), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
            val sub = chosen.optString("sub")
            if (sub.isNotEmpty()) Text(sub, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
        FilledTonalIconButton({ move(selected!!, index + 1) }, Modifier.semantics { contentDescription = "Mover a la derecha" }, enabled = index < shown.size - 1) { Text("▶") }
    }
    val action = chosen.optJSONObject("act")
    if (action != null && play.isNotEmpty()) {
        FilledTonalButton({ send(action) }, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = CardShape) {
            Text("$play ${chosen.optString("title")}", style = MaterialTheme.typography.titleMedium)
        }
    }
    }
}

// ——— Dados ———

private val Pips = mapOf(
    1 to listOf(1 to 1),
    2 to listOf(0 to 0, 2 to 2),
    3 to listOf(0 to 0, 1 to 1, 2 to 2),
    4 to listOf(0 to 0, 2 to 0, 0 to 2, 2 to 2),
    5 to listOf(0 to 0, 2 to 0, 1 to 1, 0 to 2, 2 to 2),
    6 to listOf(0 to 0, 2 to 0, 0 to 1, 2 to 1, 0 to 2, 2 to 2),
)

/** Un dado con sus puntos. Con 0 está tapado y del 7 en adelante lleva el número. */
@Composable
fun Die(value: Int, size: Dp, color: Color, modifier: Modifier = Modifier, mark: Mark = Mark.NONE) {
    val ring = when (mark) {
        Mark.RIGHT -> GoColor
        Mark.WRONG -> WaitColor
        Mark.CHOSEN -> MaterialTheme.colorScheme.primary
        Mark.NONE -> null
    }
    val shape = RoundedCornerShape(size * 0.2f)
    Box(
        modifier
            .size(size)
            .shadow(3.dp, shape)
            .then(if (ring != null) Modifier.border(3.dp, ring, shape) else Modifier)
            .background(Brush.linearGradient(listOf(lerp(color, Color.White, 0.55f), color, lerp(color, Color.Black, 0.12f))), shape),
        Alignment.Center,
    ) {
        val pips = Pips[value]
        if (pips == null) {
            Text(if (value == 0) "?" else "$value", color = Ink, fontSize = sp(size * 0.5f), fontFamily = Lilita)
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val cell = this.size.width / 4
                pips.forEach { (column, row) ->
                    val center = Offset(cell * (column + 1), cell * (row + 1))
                    drawCircle(Ink, cell * 0.36f, center)
                    drawCircle(Color.White.copy(alpha = 0.25f), cell * 0.12f, center - Offset(cell * 0.1f, cell * 0.1f))
                }
            }
        }
    }
}

/** Dados en fila. Si la tirada es nueva, ruedan un momento antes de quedarse quietos. */
@Composable
fun DiceRow(block: JSONObject, send: (JSONObject) -> Unit) {
    val values = block.getJSONArray("values").ints()
    val marks = block.optJSONArray("marks")?.strings()?.map { if (it.isEmpty()) Mark.NONE else Mark.valueOf(it) }
    val color = block.colorOr(Color(0xFFFFF3D0))
    val roll = block.optString("roll")
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val rolls = remember(roll) { roll.isNotEmpty() && !reduced && seen.first("roll:$roll") }
    var faces by remember(roll) { mutableStateOf(if (rolls) values.map { Random.nextInt(1, 7) } else values) }
    val spin = remember(roll) { Animatable(if (rolls) 1f else 0f) }
    LaunchedEffect(roll, values) {
        if (!rolls) {
            faces = values
            return@LaunchedEffect
        }
        launch { spin.animateTo(0f, tween(760, easing = FastOutSlowInEasing)) }
        repeat(8) {
            delay(80)
            faces = values.map { if (it == 0) 0 else Random.nextInt(1, 7) }
        }
        faces = values
    }
    val name = block.optString("label")
    val acts = block.optJSONArray("acts")?.let { list -> List(list.length()) { list.optJSONObject(it) } }.orEmpty()
    val says = listOf(name, block.optString("says").ifEmpty { values.joinToString(", ") { if (it == 0) "tapado" else "$it" } }).filter(String::isNotEmpty).joinToString(": ")
    Row(Modifier.fillMaxWidth().then(if (acts.isEmpty()) Modifier.clearAndSetSemantics { contentDescription = says } else Modifier), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        if (name.isNotEmpty()) Text(name, Modifier.width(88.dp), style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        BoxWithConstraints(Modifier.weight(1f)) {
            val big = block.optBoolean("big")
            val gap = if (acts.isEmpty()) 10.dp else 6.dp
            val size = minOf(if (big) 84.dp else if (name.isEmpty()) 56.dp else 46.dp, (maxWidth - gap * (values.size - 1)) / values.size.coerceAtLeast(1))
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap, if (name.isEmpty()) Alignment.CenterHorizontally else Alignment.Start)) {
                faces.forEachIndexed { index, value ->
                    val wobble = if (index % 2 == 0) 1 else -1
                    val action = acts.getOrNull(index)
                    Die(
                        value,
                        size,
                        color,
                        Modifier
                            .graphicsLayer {
                                rotationZ = spin.value * 340f * wobble
                                translationY = -abs(kotlin.math.sin(spin.value * 9.4f)) * 60f * spin.value
                            }
                            .then(
                                if (acts.isEmpty()) {
                                    Modifier
                                } else {
                                    Modifier.alpha(if (action == null) 0.4f else 1f).clearAndSetSemantics {
                                        contentDescription = if (value == 1) "Unos" else "${value}s"
                                        if ((marks?.getOrNull(index) ?: Mark.NONE) == Mark.CHOSEN) this.selected = true
                                        if (action != null) {
                                            role = Role.Button
                                            onClick { send(action); true }
                                        }
                                    }.then(if (action != null) Modifier.clickable { send(action) } else Modifier)
                                },
                            ),
                        marks?.getOrNull(index) ?: Mark.NONE,
                    )
                }
            }
        }
    }
}

// ——— Averías de Houston: cables, botón, luces, teclado y pantalla ———

/** Cables tendidos entre dos regletas. Se cortan al tocarlos. */
@Composable
fun Wires(block: JSONObject, step: String, send: (JSONObject) -> Unit) {
    val wires = block.getJSONArray("wires").objects()
    var snipped by remember(step) { mutableStateOf(emptySet<Int>()) }
    val reduced = LocalReducedMotion.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Brush.verticalGradient(listOf(Color(0xFF39414D), Color(0xFF262B33)))).padding(vertical = 10.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        wires.forEachIndexed { index, wire ->
            val color = wire.colorOr(Color.Gray)
            val action = wire.optJSONObject("act")
            val cut = wire.optBoolean("cut") || index in snipped
            val opening by animateFloatAsState(if (cut) 1f else 0f, if (reduced) tween(0) else spring(dampingRatio = 0.45f, stiffness = 300f), label = "cut")
            val says = wire.optString("says")
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clearAndSetSemantics {
                        contentDescription = says + if (cut) ", cortado" else ""
                        if (action != null && !cut) {
                            role = Role.Button
                            onClick(label = "Cortar") {
                                snipped = snipped + index
                                send(action)
                                true
                            }
                        }
                    }
                    .then(
                        if (action != null && !cut) {
                            Modifier.clickable {
                                snipped = snipped + index
                                send(action)
                            }
                        } else {
                            Modifier
                        },
                    ),
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val left = 34.dp.toPx()
                    val right = size.width - 34.dp.toPx()
                    val y = size.height / 2
                    val sag = 10.dp.toPx() * (if (index % 2 == 0) 1 else -1)
                    val thick = 15.dp.toPx()
                    val middle = (left + right) / 2
                    val gap = 20.dp.toPx() * opening
                    val dark = lerp(color, Color.Black, 0.35f)
                    fun half(from: Float, to: Float, end: Float, droop: Float) = Path().apply {
                        moveTo(from, y)
                        cubicTo(from + (to - from) / 3, y + sag, from + (to - from) * 2 / 3, y + sag + droop, end, y + sag * 0.6f + droop)
                    }
                    val droop = 12.dp.toPx() * opening
                    // Capa a capa, para que el cable entero no tenga una junta en medio.
                    val halves = listOf(half(left, middle, middle - gap, droop), half(right, middle, middle + gap, droop))
                    halves.forEach { drawPath(it, dark, style = Stroke(thick + 3f, cap = StrokeCap.Round)) }
                    halves.forEach { drawPath(it, color, style = Stroke(thick, cap = StrokeCap.Round)) }
                    halves.forEach { drawPath(it, Color.White.copy(alpha = 0.35f), style = Stroke(thick * 0.25f)) }
                    if (opening > 0.05f) {
                        // El cobre que asoma al cortar.
                        val copper = Color(0xFFE3A35A)
                        drawCircle(copper, thick * 0.32f, Offset(middle - gap, y + sag * 0.6f + droop))
                        drawCircle(copper, thick * 0.32f, Offset(middle + gap, y + sag * 0.6f + droop))
                    }
                    // Las regletas, con un tornillo por cable.
                    listOf(0f, right).forEach { x ->
                        drawRoundRect(Color(0xFF8E97A5), Offset(x, 4.dp.toPx()), Size(34.dp.toPx(), size.height - 8.dp.toPx()), CornerRadius(6.dp.toPx()))
                        if (x > 0) {
                            drawCircle(Color(0xFF59616E), 7.dp.toPx(), Offset(x + 17.dp.toPx(), y))
                            drawLine(Color(0xFFC4CAD3), Offset(x + 12.dp.toPx(), y - 4.dp.toPx()), Offset(x + 22.dp.toPx(), y + 4.dp.toPx()), 2.dp.toPx())
                        }
                    }
                }
                Text("${index + 1}", Modifier.align(Alignment.CenterStart).width(34.dp), color = Ink, textAlign = TextAlign.Center, fontWeight = FontWeight.Black, fontSize = sp(20.dp))
                // Etiqueta con el color, para quien no los distinga bien.
                Text(
                    wire.optString("name"),
                    Modifier.align(Alignment.CenterStart).padding(start = 58.dp).background(Color.White, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
                    color = Ink,
                    fontSize = sp(15.dp),
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Botón de los que se aprietan, con un contador al lado. */
@Composable
fun PushButton(block: JSONObject, send: (JSONObject) -> Unit) {
    val color = block.colorOr(Color.Red)
    val action = block.optJSONObject("act")
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val reduced = LocalReducedMotion.current
    val depth by animateFloatAsState(if (pressed) 1f else 0f, if (reduced) tween(0) else tween(70), label = "press")
    val label = block.optString("label")
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        Box(
            Modifier
                .size(150.dp)
                .background(Brush.radialGradient(listOf(Color(0xFF6B7380), Color(0xFF2E333B))), CircleShape)
                .padding(14.dp)
                .clearAndSetSemantics {
                    contentDescription = label
                    role = Role.Button
                    if (action != null) onClick { send(action); true }
                }
                .clickable(source, indication = null, enabled = action != null) { action?.let(send) },
            Alignment.Center,
        ) {
            Box(Modifier.fillMaxSize().offset(y = 6.dp).background(lerp(color, Color.Black, 0.5f), CircleShape))
            Box(
                Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, (5 * depth).dp.roundToPx()) }
                    .background(Brush.radialGradient(listOf(lerp(color, Color.White, 0.45f), color, lerp(color, Color.Black, 0.2f)), center = Offset(150f, 120f)), CircleShape),
                Alignment.Center,
            ) {
                // Lo que lleva escrito, que también cuenta.
                Text(label, color = Ink, fontWeight = FontWeight.Black, fontSize = sp(20.dp), lineHeight = 1.05.em, textAlign = TextAlign.Center, modifier = Modifier.padding(10.dp))
            }
        }
        val count = block.optString("count")
        if (count.isNotEmpty()) Display(count, Modifier.width(110.dp), block.optString("sub"))
    }
}

private val LcdGlass = Color(0xFF0E1C14)
private val LcdText = Color(0xFF8CFFB9)

/** Pantalla de cristal oscuro con letras verdes. */
@Composable
fun Display(text: String, modifier: Modifier = Modifier, sub: String = "") {
    Column(
        modifier
            .fillMaxWidth()
            .background(Color(0xFF2C323A), RoundedCornerShape(14.dp))
            .padding(6.dp)
            .background(Brush.verticalGradient(listOf(Color(0xFF173024), LcdGlass)), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, color = LcdText, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = sp(if (text.length > 8) 26.dp else 38.dp), textAlign = TextAlign.Center, letterSpacing = 0.08.em)
        if (sub.isNotEmpty()) Text(sub, color = LcdText.copy(alpha = 0.7f), fontFamily = FontFamily.Monospace, textAlign = TextAlign.Center, fontSize = sp(13.dp))
    }
}

/** Luces encendidas, con su color escrito debajo para quien no distinga los colores. */
@Composable
fun Lamps(block: JSONObject) {
    val lamps = block.getJSONArray("lamps").objects()
    val low = LocalStage.current.height < 540.dp
    Row(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF39414D), Color(0xFF262B33))), RoundedCornerShape(16.dp)).padding(vertical = if (low) 8.dp else 16.dp),
        Arrangement.SpaceEvenly,
    ) {
        lamps.forEachIndexed { index, lamp ->
            val color = lamp.colorOr(Color.White)
            Column(Modifier.clearAndSetSemantics { contentDescription = "Luz ${index + 1}: ${lamp.optString("text")}" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Canvas(Modifier.size(if (low) 58.dp else 76.dp)) {
                    drawCircle(color.copy(alpha = 0.28f), size.minDimension / 2)
                    drawCircle(Brush.radialGradient(listOf(Color.White, lerp(color, Color.White, 0.3f), color), center = center - Offset(8f, 10f), radius = size.minDimension * 0.36f), size.minDimension * 0.34f)
                    drawCircle(Color(0xFF1A1E24), size.minDimension * 0.34f, style = Stroke(4f))
                }
                Text(lamp.optString("text"), color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Teclado de números con su pantalla. Lo que se teclea va al campo [id], como si se escribiera. */
@Composable
fun Keypad(block: JSONObject, value: String, onChange: (String) -> Unit) {
    val max = block.optInt("max", 4)
    // En las pantallas bajas, dos filas para que quepan todas las teclas.
    val low = LocalStage.current.height < 540.dp
    Column(
        Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF39414D), Color(0xFF262B33))), RoundedCornerShape(16.dp)).padding(if (low) 8.dp else 12.dp),
        Arrangement.spacedBy(8.dp),
    ) {
        Display(value.padEnd(max, '_').toList().joinToString(" "), sub = if (low) "" else block.optString("label"))
        (if (low) listOf("12345⌫", "67890") else listOf("123", "456", "789", "⌫0")).forEach { row ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(if (low) 6.dp else 8.dp)) {
                row.forEach { key ->
                    Keycap(
                        "$key",
                        if (key == '⌫') "Borrar" else "$key",
                        Modifier.weight(1f).height(if (low) 48.dp else 52.dp),
                        enabled = if (key == '⌫') value.isNotEmpty() else value.length < max,
                    ) { onChange(if (key == '⌫') value.dropLast(1) else value + key) }
                }
                if (row.last() == '0') Box(Modifier.weight(1f))
            }
        }
    }
}

/** Tecla de plástico que se hunde al apretarla. */
@Composable
fun Keycap(text: String, says: String, modifier: Modifier, enabled: Boolean = true, lit: Boolean = false, onPress: (() -> Unit)?) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .alpha(if (enabled) 1f else 0.5f)
            .clearAndSetSemantics {
                this.text = AnnotatedString(text)
                if (says != text || lit) contentDescription = says + if (lit) ", encendida" else ""
                if (onPress != null) {
                    role = Role.Button
                    onClick { onPress(); true }
                    if (!enabled) disabled()
                }
            }
            .then(if (onPress != null) Modifier.clickable(source, null, enabled) { onPress() } else Modifier)
            .background(Color(0xFF9EA4AE), shape)
            .padding(bottom = if (pressed) 1.dp else 4.dp)
            .offset { IntOffset(0, if (pressed) 3.dp.roundToPx() else 0) }
            .background(Brush.verticalGradient(listOf(Color(0xFFFBFBFD), Color(0xFFDCDDE3))), shape),
        Alignment.Center,
    ) {
        Text(text, color = Ink, fontWeight = FontWeight.Bold, fontSize = sp(if (text.length > 3) 17.dp else 24.dp), textAlign = TextAlign.Center, maxLines = 1)
        if (lit) Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(10.dp).background(GoColor, CircleShape).border(1.dp, Color(0xFF1E7A5A), CircleShape))
    }
}

// ——— Diccionario ———

private val Tapa = Color(0xFFB23A48)
private val Hoja = Color(0xFFFFFCF3)
private val Tinta = Color(0xFF4A2F9E)

/** Un diccionario con las letras en las pestañas. La página es la de la letra de ahora o, si aún no se lee, la de quien juega. */
@Composable
fun Diccionario(block: JSONObject) {
    val cells = block.getJSONArray("cells").objects()
    val now = cells.indexOfFirst { it.markOf() == Mark.CHOSEN }
    val half = (cells.size + 1) / 2
    val title = block.optString("title")
    val text = block.optString("text")
    val says = (listOf(title, text) + cells.map { it.optString("says").ifEmpty { it.getString("text") } }).filter(String::isNotEmpty).joinToString(". ")
    Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = says }, Alignment.Center) {
        val height = rememberFill(236.dp, 340.dp)
        Box(Modifier.widthIn(max = 460.dp).fillMaxWidth().height(height)) {
            val step = (height - 20.dp) / half
            val tall = minOf(step - 2.dp, 34.dp)
            cells.forEachIndexed { index, cell ->
                val left = index < half
                val row = if (left) index else index - half
                val out by animateDpAsState(if (index == now) 0.dp else 7.dp, tween(200), label = "pestaña")
                val color = when (cell.markOf()) {
                    Mark.CHOSEN -> Oro
                    Mark.RIGHT -> GoColor
                    Mark.WRONG -> WaitColor
                    Mark.NONE -> Color(0xFFD9CDF6)
                }
                val shape = if (left) RoundedCornerShape(topStart = 9.dp, bottomStart = 9.dp) else RoundedCornerShape(topEnd = 9.dp, bottomEnd = 9.dp)
                Box(
                    Modifier.align(if (left) Alignment.TopStart else Alignment.TopEnd).offset(if (left) out else -out, 8.dp + step * row + (step - tall) / 2)
                        .size(44.dp, tall).background(lerp(color, Color.Black, .35f), shape).padding(bottom = 2.dp).background(color, shape),
                    if (left) Alignment.CenterStart else Alignment.CenterEnd,
                ) { Text(cell.getString("text"), Modifier.width(30.dp), color = Ink, fontSize = sp(minOf(tall * .72f, 20.dp)), lineHeight = 1.em, textAlign = TextAlign.Center, fontWeight = FontWeight.Black) }
            }
            // Las tapas, el canto de las hojas y la página.
            Box(Modifier.fillMaxSize().padding(horizontal = 32.dp).cartel(Tapa, 12.dp, 6.dp).padding(7.dp, 7.dp, 7.dp, 6.dp)) {
                Canvas(Modifier.fillMaxSize()) {
                    val leaf = 3.dp.toPx()
                    listOf(Color(0xFFC9B98C), Color(0xFFEADFBF), Color(0xFFD8CBA2)).forEachIndexed { k, c -> drawRoundRect(c, Offset(0f, 0f), Size(size.width, size.height - leaf * k), CornerRadius(6.dp.toPx())) }
                    drawRoundRect(Hoja, Offset.Zero, Size(size.width, size.height - leaf * 3), CornerRadius(6.dp.toPx()))
                }
                Column(Modifier.fillMaxSize().padding(14.dp, 10.dp, 14.dp, 16.dp), Arrangement.spacedBy(6.dp)) {
                    if (now >= 0) {
                        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                            Text(cells[now].getString("text"), color = Tinta, fontSize = sp(56.dp), lineHeight = 1.em, style = MaterialTheme.typography.titleLarge)
                            Text(title, Modifier.weight(1f), color = Tinta, fontSize = sp(20.dp), lineHeight = 1.1.em, style = MaterialTheme.typography.titleLarge)
                        }
                        Box(Modifier.fillMaxWidth().height(3.dp).background(Tinta, CircleShape))
                        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.CenterStart) { Text(text, color = Ink, autoSize = TextAutoSize.StepBased(12.sp, 30.sp, 1.sp), lineHeight = 1.2.em, fontWeight = FontWeight.Medium) }
                    } else {
                        Column(Modifier.fillMaxSize(), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                            if (height > 260.dp) AvatarSprite(portraitOf(block.optString("who")).avatar, Modifier.size(72.dp, 96.dp))
                            Text(title, color = Tinta, fontSize = sp(30.dp), lineHeight = 1.1.em, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
                            if (text.isNotEmpty()) Text(text, color = Ink, fontSize = sp(18.dp), lineHeight = 1.25.em, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

// ——— La bomba ———

/** Bomba con la mecha encendida. La chispa salta con cada [tick], sin decir cuánto queda. */
@Composable
fun Bomb(tick: Int, modifier: Modifier = Modifier) {
    val reduced = LocalReducedMotion.current
    val spark = remember { Animatable(1f) }
    LaunchedEffect(tick) {
        if (reduced) return@LaunchedEffect
        spark.snapTo(1.5f)
        spark.animateTo(1f, tween(260))
    }
    Canvas(modifier.size(150.dp).clearAndSetSemantics { contentDescription = "Bomba encendida" }) {
        val w = size.minDimension
        val body = Offset(w * 0.44f, w * 0.6f)
        val radius = w * 0.33f
        // Mecha, de la boquilla a la chispa.
        val end = Offset(w * 0.84f, w * 0.14f)
        val fuse = Path().apply {
            moveTo(w * 0.62f, w * 0.3f)
            cubicTo(w * 0.7f, w * 0.12f, w * 0.78f, w * 0.3f, end.x, end.y)
        }
        drawPath(fuse, Color(0xFF8A6A48), style = Stroke(w * 0.035f, cap = StrokeCap.Round))
        drawCircle(Brush.radialGradient(listOf(Color(0xFF5A5868), Color(0xFF17161F)), body - Offset(radius * 0.4f, radius * 0.4f), radius * 1.4f), radius, body)
        drawCircle(Color.White.copy(alpha = 0.28f), radius * 0.22f, body - Offset(radius * 0.42f, radius * 0.42f))
        // Boquilla de metal, girada hacia la mecha.
        rotate(40f, Offset(w * 0.62f, w * 0.33f)) {
            drawRoundRect(Color(0xFF8E87A8), Offset(w * 0.55f, w * 0.28f), Size(w * 0.14f, w * 0.1f), CornerRadius(w * 0.02f))
        }
        val glow = w * 0.07f * spark.value
        drawCircle(Color(0x66FFCB3D), glow * 1.8f, end)
        drawCircle(Color(0xFFFF8A3D), glow, end)
        drawCircle(Color(0xFFFFF3B0), glow * 0.45f, end)
    }
}

/** Estallido que se abre una vez. */
@Composable
fun Blast(modifier: Modifier = Modifier, size: Dp = 170.dp) {
    val reduced = LocalReducedMotion.current
    val open = remember { Animatable(if (reduced) 1f else 0.2f) }
    LaunchedEffect(Unit) { open.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
    Canvas(modifier.size(size).graphicsLayer { scaleX = open.value; scaleY = open.value }) {
        fun star(points: Int, outer: Float, inner: Float, color: Color) {
            val path = Path()
            repeat(points * 2) { index ->
                val angle = PI * index / points - PI / 2
                val radius = if (index % 2 == 0) outer else inner
                val point = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius
                if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
            }
            path.close()
            drawPath(path, color)
        }
        val w = this.size.minDimension / 2
        star(12, w, w * 0.62f, Color(0xFFD9433B))
        star(12, w * 0.78f, w * 0.48f, Color(0xFFFF8A3D))
        star(10, w * 0.52f, w * 0.32f, Color(0xFFFFCB3D))
    }
}

// ——— Celebraciones ———

/** Un sello que cae sobre el papel, una sola vez. */
@Composable
fun Modifier.stamped(id: String): Modifier {
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val start = remember(id) { !reduced && seen.first("stamp:$id") }
    val fall = remember(id) { Animatable(if (start) 0f else 1f) }
    LaunchedEffect(id) { if (start) fall.animateTo(1f, tween(320, delayMillis = 350, easing = FastOutSlowInEasing)) }
    return graphicsLayer {
        rotationZ = -11f
        val size = 2.4f - 1.4f * fall.value
        scaleX = size
        scaleY = size
        alpha = fall.value
    }
}

/** Un papel un poco torcido. */
fun Modifier.graphicsTilt(degrees: Float) = graphicsLayer { rotationZ = degrees }

/** Confeti que cae una vez, al ganar. Dura poco más de un segundo y medio y no se repite. */
@Composable
fun Confetti(id: String, onEnd: () -> Unit) {
    val progress = remember(id) { Animatable(0f) }
    val pieces = remember(id) {
        val random = Random(id.hashCode())
        val colors = listOf(Color(0xFFFFCB3D), Color(0xFFFF7D6E), Color(0xFF3FD3A5), Color(0xFF63BDFF), Color(0xFFB59BFF), Color(0xFFFF94CB))
        List(70) { floatArrayOf(random.nextFloat(), -random.nextFloat() * 0.4f, 0.6f + random.nextFloat() * 0.8f, random.nextFloat() * 6.28f, (random.nextFloat() - 0.5f) * 0.3f, colors.indices.random(random).toFloat()) } to colors
    }
    LaunchedEffect(id) {
        progress.animateTo(1f, tween(1800, easing = LinearEasing))
        onEnd()
    }
    Canvas(Modifier.fillMaxSize()) {
        val (list, colors) = pieces
        val t = progress.value
        list.forEach { piece ->
            val (x, y, speed, angle, drift) = piece
            val color = piece[5]
            val top = (y + t * speed * 1.3f) * size.height
            if (top < -20 || top > size.height) return@forEach
            val left = (x + drift * t + kotlin.math.sin(angle + t * 8) * 0.02f) * size.width
            val turn = angle + t * 10 * speed
            val w = 9.dp.toPx() * abs(kotlin.math.cos(turn))
            drawRect(colors[color.roundToInt()].copy(alpha = (1.3f - t).coerceIn(0f, 1f)), Offset(left - w / 2, top), Size(w.coerceAtLeast(2f), 14.dp.toPx() * 0.6f))
        }
    }
}

/** Lo que se acaba de ganar, que aparece con un pequeño salto. */
@Composable
fun GainChip(gain: Int, id: String, penalty: Boolean = false) {
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val start = remember(id) { !reduced && seen.first("gain:$id") }
    val scale = remember(id) { Animatable(if (start) 0f else 1f) }
    LaunchedEffect(id) { if (start) scale.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = 380f)) }
    val positive = gain > 0
    Text(
        if (positive) "+$gain" else "−${-gain}",
        Modifier
            .scale(scale.value)
            .background(if (positive && !penalty) GoColor else WaitColor, RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 1.dp),
        color = Ink,
        fontWeight = FontWeight.Bold,
    )
}

/** Carta redonda con los símbolos repartidos, cada uno de un tamaño y girado a su manera, como en la mesa. */
@Composable
fun Spots(block: JSONObject, send: (JSONObject) -> Unit) {
    val cells = block.getJSONArray("cells").objects()
    val accent = block.colorOr(Color(0xFF3FD3A5))
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        // Las dos cartas se reparten el alto que haya: la que se toca, más grande.
        val height = LocalStage.current.height
        val size = if (block.optBoolean("big")) minOf(maxWidth * 0.92f, height * 0.53f, 380.dp) else minOf(maxWidth * 0.66f, height * 0.355f, 260.dp)
        Box(Modifier.size(size).shadow(4.dp, CircleShape).background(accent, CircleShape).padding(size * 0.025f).background(CardPaper, CircleShape)) {
            cells.forEachIndexed { index, cell ->
                // Siempre igual para el mismo símbolo, para que no baile al volver a pintar.
                val seed = cell.getString("text").hashCode()
                val scale = 0.17f + (abs(seed) % 7) * 0.012f
                val angle = (abs(seed / 7) % 80) - 40f
                val center = if (index == 0) Offset(0.5f, 0.5f) else {
                    val turn = (index - 1) * 2 * Math.PI / (cells.size - 1) + 0.4
                    Offset(0.5f + 0.31f * kotlin.math.cos(turn).toFloat(), 0.5f + 0.31f * kotlin.math.sin(turn).toFloat())
                }
                val action = cell.optJSONObject("act")
                val mark = cell.markOf()
                val box = size * (scale + 0.06f)
                Box(
                    Modifier
                        .offset(size * center.x - box / 2, size * center.y - box / 2)
                        .size(box)
                        .alpha(if (cell.optBoolean("dim")) 0.45f else 1f)
                        .then(if (mark == Mark.RIGHT) Modifier.background(GoColor, CircleShape) else Modifier)
                        .clip(CircleShape)
                        .clearAndSetSemantics {
                            contentDescription = cell.optString("says").ifEmpty { cell.getString("text") }
                            if (action != null) {
                                role = Role.Button
                                onClick { send(action); true }
                            }
                        }
                        .then(if (action != null) Modifier.clickable { send(action) } else Modifier),
                    Alignment.Center,
                ) {
                    Text(cell.getString("text"), Modifier.rotate(angle), fontSize = sp(size * scale), lineHeight = 1.em)
                }
            }
        }
    }
}
