package io.github.igonro.troulagames

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.Serializable
import kotlin.math.abs

/** Colores para dibujar sobre blanco, fáciles de distinguir entre sí. */
val PenColors = listOf(
    Color(0xFF1B1240), Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFFB8C00), Color(0xFF8E24AA),
    Color(0xFF00ACC1), Color(0xFFD81B60), Color(0xFF6D4C41), Color(0xFFC0A000), Color(0xFF7CB342), Color(0xFF78909C),
)

/** Los del juego de rotuladores, de los grises a los marrones. El resto, con el selector. */
val Swatches = listOf(
    0xFF1B1240, 0xFF78818F, 0xFFC3CAD4, 0xFFE53935, 0xFFFF8A80, 0xFFFB8C00, 0xFFFFD54F, 0xFF7CB342, 0xFF1B7F3B,
    0xFF00ACC1, 0xFF81D4FA, 0xFF1E5FD8, 0xFF8E24AA, 0xFFC9A2F2, 0xFFEC4899, 0xFFFFD0B0, 0xFF7A4B2A,
).map(::Color)

private const val PEN_WIDTH = 0.014f

/** Bit que distingue un lápiz a medida de un color de [PenColors]. */
private const val CUSTOM = 1 shl 27
private const val MARKER = 1 shl 26
private val PenWidths = listOf(0.007f, PEN_WIDTH, 0.032f, 0.07f)

/** Un lápiz con cualquier color, uno de los cuatro grosores y, si se quiere, transparente como un subrayador. Cabe en un número. */
fun penOf(color: Color, width: Int = 1, marker: Boolean = false) = CUSTOM or (if (marker) MARKER else 0) or (width shl 24) or (color.toArgb() and 0xFFFFFF)

fun validPen(pen: Int) = pen in PenColors.indices || pen in CUSTOM until CUSTOM * 2

private fun isMarker(pen: Int) = pen >= CUSTOM && pen and MARKER != 0
private fun penWidth(pen: Int) = if (pen < CUSTOM) 1 else pen shr 24 and 3
private fun penColor(pen: Int) = if (pen < CUSTOM) PenColors[pen] else Color(pen or (0xFF shl 24))

val DefaultPen = penOf(Swatches[0])
private val Eraser = penOf(CardPaper, 3)

/** Trazo con su color de [PenColors] o su lápiz de [penOf], y sus puntos (x, y seguidos) entre 0 y 1, para que se vea igual en cualquier pantalla. */
class PenStroke(val color: Int, val points: FloatArray) : Serializable

/** Un toque sin querer no es un trazo: casi no se ve. */
private const val DOT = 0.03f
val PenStroke.isDot: Boolean
    get() {
        val xs = points.filterIndexed { i, _ -> i % 2 == 0 }
        val ys = points.filterIndexed { i, _ -> i % 2 == 1 }
        return xs.max() - xs.min() + ys.max() - ys.min() < DOT
    }

/** Separación mínima entre puntos. Evita guardar cientos por trazo sin que se note en el dibujo. */
private const val MIN_STEP = 0.006f

/** Lienzo cuadrado. Con [onStroke] se puede dibujar con el color [pen]. */
@Composable
fun DrawingPad(strokes: List<PenStroke>, modifier: Modifier = Modifier, pen: Int = DefaultPen, zoomable: Boolean = false, onStroke: ((PenStroke) -> Unit)? = null) {
    val description = stringResource(R.string.drawing)
    var current by remember { mutableStateOf<PenStroke?>(null) }
    val currentPen by rememberUpdatedState(pen)
    val currentOnStroke by rememberUpdatedState(onStroke)
    val zoom = remember(zoomable) { if (zoomable) Zoom() else null }
    val input = if (onStroke == null) {
        if (zoom == null) Modifier else Modifier.explore(zoom)
    } else {
        Modifier.pointerInput(zoom) {
            fun normalized(position: Offset): Offset {
                val point = zoom?.original(position) ?: position
                return Offset((point.x / size.width).coerceIn(0f, 1f), (point.y / size.height).coerceIn(0f, 1f))
            }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var moving = zoom?.moving == true
                var last = normalized(down.position)
                var points = floatArrayOf(last.x, last.y, last.x + 0.001f, last.y)
                if (!moving) current = PenStroke(currentPen, points)
                try {
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.any { it.isConsumed }) break
                        if (zoom != null && (moving || event.changes.size > 1)) {
                            // Un pellizco cancela el trazo provisional, incluso si un dedo se levantó antes.
                            moving = true
                            current = null
                            val focus = event.calculateCentroid(useCurrent = false)
                            if (focus != Offset.Unspecified) zoom.change(event.calculateZoom(), focus, event.calculatePan())
                        } else {
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                current?.let { currentOnStroke?.invoke(it) }
                                break
                            }
                            val next = normalized(change.position)
                            if (points.size < 4096 && abs(next.x - last.x) + abs(next.y - last.y) >= MIN_STEP / (zoom?.scale ?: 1f)) {
                                last = next
                                points += floatArrayOf(next.x, next.y)
                                current = PenStroke(currentPen, points)
                            }
                        }
                        event.changes.forEach { it.consume() }
                    } while (event.changes.any { it.pressed })
                } finally {
                    current = null
                }
            }
        }
    }
    if (zoom != null) ZoomControls(zoom, drawing = onStroke != null)
    // Una hoja de cuaderno sobre la mesa, con su espiral.
    Column(modifier.fillMaxWidth().shadow(3.dp, CardShape).clip(CardShape).background(CardPaper)) {
    Canvas(Modifier.fillMaxWidth().height(16.dp).background(Color(0xFFDDD6EE))) {
        val count = (size.width / 22.dp.toPx()).toInt()
        repeat(count) { index ->
            val x = size.width * (index + 0.5f) / count
            drawCircle(Noche, 3.dp.toPx(), Offset(x, size.height * 0.66f))
            drawLine(Color(0xFF8E97A3), Offset(x, 0f), Offset(x, size.height * 0.66f), 2.5.dp.toPx(), StrokeCap.Round)
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clipToBounds()
            .semantics { contentDescription = description }
            .then(if (zoom == null) input else Modifier.onSizeChanged(zoom::resize).then(input))
            // Los trazos terminados se calculan una sola vez, no en cada punto nuevo.
            .drawWithCache {
                val paths = strokes.map { it.color to it.path(size) }
                onDrawBehind { magnify(zoom) { paths.forEach { (color, path) -> drawPen(color, path) } } }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) { current?.let { magnify(zoom) { drawPen(it.color, it.path(size)) } } }
    }
    }
}

private fun DrawScope.magnify(zoom: Zoom?, block: DrawScope.() -> Unit) {
    if (zoom == null || zoom.scale == 1f) block() else withTransform({
        translate(zoom.offset.x, zoom.offset.y)
        scale(zoom.scale, zoom.scale, center)
    }, block)
}

/** Colores, grosores, subrayador, goma y deshacer. [pen] es uno de [penOf]. */
@Composable
fun PenPicker(pen: Int, onUndo: (() -> Unit)?, onSelect: (Int) -> Unit) {
    // Al dejar la goma se vuelve al lápiz de antes.
    var last by rememberSaveable { mutableIntStateOf(pen) }
    var choosing by remember { mutableStateOf(false) }
    fun pick(color: Color = penColor(last), width: Int = penWidth(last), marker: Boolean = isMarker(last)) {
        last = penOf(color, width, marker)
        onSelect(last)
    }
    val names = stringArrayResource(R.array.pen_colors)
    val color = penColor(last)
    val own = color !in Swatches
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
        Column(Modifier.selectableGroup()) {
            (Swatches + null).chunked(9).forEachIndexed { row, colors ->
                Row(Modifier.fillMaxWidth()) {
                    colors.forEachIndexed { index, it ->
                        val chosen = pen != Eraser && if (it == null) own else it == color
                        Canvas(
                            Modifier
                                .weight(1f)
                                .height(36.dp)
                                .selectable(chosen, role = Role.RadioButton) { if (it == null) choosing = true else pick(it) }
                                .semantics { contentDescription = names[row * 9 + index] },
                        ) {
                            val r = 14.dp.toPx()
                            if (chosen) drawCircle(Color.White, r + 3.dp.toPx())
                            if (it == null) drawCircle(Brush.sweepGradient(Hues), r) else drawCircle(it, r)
                            if (it == null) drawCircle(if (own) color else Color.White, r * 0.5f)
                            drawCircle(Color.White.copy(alpha = 0.45f), r, style = Stroke(1.dp.toPx()))
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            val widths = stringArrayResource(R.array.pen_widths)
            PenWidths.indices.forEach { width ->
                Tool(widths[width], pen != Eraser && penWidth(last) == width, { pick(width = width) }) { drawCircle(it, (3 + width * 2.6f).dp.toPx()) }
            }
            Tool(stringResource(R.string.pen_marker), pen != Eraser && isMarker(last), { pick(marker = !isMarker(last)) }) { ink ->
                rotate(35f) {
                    drawRoundRect(ink, center + Offset(-5.dp.toPx(), -12.dp.toPx()), Size(10.dp.toPx(), 13.dp.toPx()), CornerRadius(3.dp.toPx()))
                    drawRect(ink, center + Offset(-3.dp.toPx(), 3.dp.toPx()), Size(6.dp.toPx(), 5.dp.toPx()))
                }
                drawLine(ink.copy(alpha = ink.alpha * 0.45f), center + Offset(-11.dp.toPx(), 9.dp.toPx()), center + Offset(11.dp.toPx(), 9.dp.toPx()), 7.dp.toPx(), StrokeCap.Round)
            }
            Tool(stringResource(R.string.pen_eraser), pen == Eraser, { onSelect(if (pen == Eraser) last else Eraser) }) { ink ->
                rotate(-35f) {
                    drawRoundRect(ink, center + Offset(-11.dp.toPx(), -6.dp.toPx()), Size(22.dp.toPx(), 12.dp.toPx()), CornerRadius(3.dp.toPx()))
                    drawRoundRect(Color(0xFFF07FB5), center + Offset(-11.dp.toPx(), -6.dp.toPx()), Size(10.dp.toPx(), 12.dp.toPx()), CornerRadius(3.dp.toPx()))
                }
            }
            Tool(stringResource(R.string.undo), null, onUndo) { ink ->
                val side = 16.dp.toPx()
                drawArc(ink, 180f, 220f, false, center - Offset(side / 2, side / 2 - 2.dp.toPx()), Size(side, side), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
                val tip = center + Offset(-side / 2, 3.dp.toPx())
                drawPath(Path().apply { moveTo(tip.x - 6.dp.toPx(), tip.y - 2.dp.toPx()); lineTo(tip.x + 6.dp.toPx(), tip.y - 2.dp.toPx()); lineTo(tip.x, tip.y + 6.dp.toPx()); close() }, ink)
            }
        }
    }
    if (choosing) ColorDialog(color, { choosing = false }) { pick(it) }
}

/** Un botón del estuche. [chosen] es nulo si no se queda marcado. */
@Composable
private fun RowScope.Tool(label: String, chosen: Boolean?, onClick: (() -> Unit)?, draw: DrawScope.(Color) -> Unit) {
    val ink = if (chosen == true) Ink else MaterialTheme.colorScheme.onSurface.copy(alpha = if (onClick == null) 0.35f else 1f)
    Canvas(
        Modifier
            .weight(1f)
            .height(42.dp)
            .cartel(if (chosen == true) Oro else MaterialTheme.colorScheme.surfaceContainer, 12.dp, 3.dp)
            .clickable(onClick != null, role = Role.Button) { onClick?.invoke() }
            .semantics {
                contentDescription = label
                if (chosen != null) selected = chosen
            },
    ) { draw(ink) }
}

private val Hues = List(7) { Color.hsv(it * 60f % 360f, 1f, 1f) }

/** Cualquier color: el tono en la barra y lo claro y lo vivo en el cuadro. */
@Composable
private fun ColorDialog(start: Color, onClose: () -> Unit, onPick: (Color) -> Unit) {
    val first = remember { FloatArray(3).also { AndroidColor.colorToHSV(start.toArgb(), it) } }
    var hue by remember { mutableFloatStateOf(first[0]) }
    // Desde el negro o un gris no se vería ningún color al mover la barra.
    var vivid by remember { mutableFloatStateOf(if (first[1] < 0.3f || first[2] < 0.3f) 0.85f else first[1]) }
    var light by remember { mutableFloatStateOf(if (first[1] < 0.3f || first[2] < 0.3f) 0.9f else first[2]) }
    val color = Color.hsv(hue, vivid, light)
    AlertDialog(
        onClose,
        title = { Text(stringResource(R.string.pen_custom)) },
        text = {
            Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp)) {
                Canvas(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(14.dp)).slide { x, y -> vivid = x; light = 1 - y }) {
                    drawRect(Brush.horizontalGradient(listOf(Color.White, Color.hsv(hue, 1f, 1f))))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                    knob(Offset(vivid * size.width, (1 - light) * size.height), color)
                }
                Canvas(Modifier.fillMaxWidth().height(34.dp).clip(RoundedCornerShape(14.dp)).slide { x, _ -> hue = (x * 360).coerceAtMost(359f) }) {
                    drawRect(Brush.horizontalGradient(Hues))
                    knob(Offset(hue / 360 * size.width, size.height / 2), Color.hsv(hue, 1f, 1f))
                }
                Canvas(Modifier.fillMaxWidth().height(40.dp).clip(RoundedCornerShape(14.dp)).background(CardPaper)) {
                    val wave = Path().apply { moveTo(size.width * 0.12f, size.height * 0.5f); cubicTo(size.width * 0.35f, -size.height * 0.3f, size.width * 0.6f, size.height * 1.3f, size.width * 0.88f, size.height * 0.5f) }
                    drawPath(wave, color, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        },
        confirmButton = { TextButton({ onPick(color); onClose() }) { Text(stringResource(R.string.pen_use)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun DrawScope.knob(at: Offset, color: Color) {
    val r = 10.dp.toPx()
    val spot = Offset(at.x.coerceIn(r, size.width - r), at.y.coerceIn(r, size.height - r))
    drawCircle(Ink, r + 1.dp.toPx(), spot)
    drawCircle(Color.White, r, spot)
    drawCircle(color, r * 0.7f, spot)
}

/** Avisa de por dónde va el dedo, de 0 a 1. */
private fun Modifier.slide(onMove: (x: Float, y: Float) -> Unit) = pointerInput(Unit) {
    fun at(position: Offset) = onMove((position.x / size.width).coerceIn(0f, 1f), (position.y / size.height).coerceIn(0f, 1f))
    awaitEachGesture {
        val down = awaitFirstDown()
        down.consume()
        at(down.position)
        drag(down.id) { it.consume(); at(it.position) }
    }
}

private fun DrawScope.drawPen(pen: Int, path: Path) {
    val wide = PenWidths[penWidth(pen)] * if (isMarker(pen)) 1.8f else 1f
    drawPath(path, penColor(pen), if (isMarker(pen)) 0.4f else 1f, Stroke(size.width * wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun PenStroke.path(size: Size) = Path().apply {
    moveTo(points[0] * size.width, points[1] * size.height)
    for (i in 2 until points.size step 2) lineTo(points[i] * size.width, points[i + 1] * size.height)
}
