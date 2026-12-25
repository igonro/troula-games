package io.github.igonro.troulagames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.Serializable
import kotlin.math.abs

/** Colores para dibujar sobre blanco, fáciles de distinguir entre sí. */
val PenColors = listOf(
    Color(0xFF1B1240), Color(0xFFE53935), Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFFB8C00), Color(0xFF8E24AA),
    Color(0xFF00ACC1), Color(0xFFD81B60), Color(0xFF6D4C41), Color(0xFFC0A000), Color(0xFF7CB342), Color(0xFF78909C),
)

/** Trazo con sus puntos (x, y seguidos) entre 0 y 1, para que se vea igual en cualquier pantalla. */
class PenStroke(val color: Int, val points: FloatArray) : Serializable

private const val PEN_WIDTH = 0.014f

/** Separación mínima entre puntos. Evita guardar cientos por trazo sin que se note en el dibujo. */
private const val MIN_STEP = 0.006f

/** Lienzo cuadrado. Con [onStroke] se puede dibujar con el color [pen]. */
@Composable
fun DrawingPad(strokes: List<PenStroke>, modifier: Modifier = Modifier, pen: Int = 0, onStroke: ((PenStroke) -> Unit)? = null) {
    val description = stringResource(R.string.drawing)
    var current by remember { mutableStateOf<PenStroke?>(null) }
    val currentPen by rememberUpdatedState(pen)
    val currentOnStroke by rememberUpdatedState(onStroke)
    val input = if (onStroke == null) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) {
            fun normalized(position: Offset) =
                Offset((position.x / size.width).coerceIn(0f, 1f), (position.y / size.height).coerceIn(0f, 1f))
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                var last = normalized(down.position)
                // Un segundo punto casi igual hace que un toque también pinte.
                var points = floatArrayOf(last.x, last.y, last.x + 0.001f, last.y)
                current = PenStroke(currentPen, points)
                drag(down.id) { change ->
                    change.consume()
                    val next = normalized(change.position)
                    if (abs(next.x - last.x) + abs(next.y - last.y) >= MIN_STEP) {
                        last = next
                        points = points + floatArrayOf(next.x, next.y)
                        current = PenStroke(currentPen, points)
                    }
                }
                current?.let { currentOnStroke?.invoke(it) }
                current = null
            }
        }
    }
    // Una hoja de cuaderno sobre la mesa, con su espiral.
    Column(modifier.fillMaxWidth().shadow(3.dp, CardShape).clip(CardShape).background(CardPaper)) {
    Canvas(Modifier.fillMaxWidth().height(16.dp).background(Color(0xFFEDE3CB))) {
        val count = (size.width / 22.dp.toPx()).toInt()
        repeat(count) { index ->
            val x = size.width * (index + 0.5f) / count
            drawCircle(Color(0xFF4A3A2A), 3.dp.toPx(), Offset(x, size.height * 0.66f))
            drawLine(Color(0xFF8E97A3), Offset(x, 0f), Offset(x, size.height * 0.66f), 2.5.dp.toPx(), StrokeCap.Round)
        }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .semantics { contentDescription = description }
            .then(input)
            // Los trazos terminados se calculan una sola vez, no en cada punto nuevo.
            .drawWithCache {
                val paths = strokes.map { it.color to it.path(size) }
                onDrawBehind { paths.forEach { (color, path) -> drawPen(color, path) } }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) { current?.let { drawPen(it.color, it.path(size)) } }
    }
    }
}

/** Primeros colores de [PenColors], suficientes para dibujar. */
@Composable
fun PenPicker(selected: Int, onSelect: (Int) -> Unit) {
    val names = stringArrayResource(R.array.pen_colors)
    // Rotuladores en fila: el elegido sale un poco hacia arriba.
    Row(Modifier.fillMaxWidth().selectableGroup(), Arrangement.SpaceBetween, Alignment.Bottom) {
        names.forEachIndexed { pen, name ->
            val chosen = pen == selected
            val color = PenColors[pen]
            Canvas(
                Modifier
                    .size(44.dp, 52.dp)
                    .selectable(chosen, role = Role.RadioButton) { onSelect(pen) }
                    .semantics { contentDescription = name },
            ) {
                val lift = if (chosen) 0f else 8.dp.toPx()
                val body = size.width * 0.5f
                val left = (size.width - body) / 2
                val tip = Path().apply {
                    moveTo(left + body * 0.3f, lift + 14.dp.toPx())
                    lineTo(size.width / 2, lift)
                    lineTo(left + body * 0.7f, lift + 14.dp.toPx())
                    close()
                }
                drawPath(tip, color)
                // Un borde claro para que los colores oscuros se vean sobre el fondo oscuro.
                drawRoundRect(Color(0x55FFFFFF), Offset(left - 1.dp.toPx(), lift + 13.dp.toPx()), Size(body + 2.dp.toPx(), size.height - lift - 13.dp.toPx()), CornerRadius(4.dp.toPx()))
                drawRoundRect(color, Offset(left, lift + 14.dp.toPx()), Size(body, size.height - lift - 14.dp.toPx()), CornerRadius(3.dp.toPx()))
                drawRect(Color.White.copy(alpha = 0.35f), Offset(left + body * 0.15f, lift + 18.dp.toPx()), Size(body * 0.18f, size.height - lift - 24.dp.toPx()))
            }
        }
    }
}

private fun DrawScope.drawPen(color: Int, path: Path) =
    drawPath(path, PenColors[color], style = Stroke(size.width * PEN_WIDTH, cap = StrokeCap.Round, join = StrokeJoin.Round))

private fun PenStroke.path(size: Size) = Path().apply {
    moveTo(points[0] * size.width, points[1] * size.height)
    for (i in 2 until points.size step 2) lineTo(points[i] * size.width, points[i + 1] * size.height)
}
