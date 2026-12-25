package io.github.igonro.troulagames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Alguien en el corro: su casa en La aldea, su sitio en la mesa de El impostor o su oveja en Oveja negra. */
class Seat(
    val name: String,
    val color: Color,
    val says: String,
    val out: Boolean = false,
    val me: Boolean = false,
    val chosen: Boolean = false,
    /** Lo que lleva encima: el dibujo de su papel, una estrella si empieza… */
    val tag: String = "",
    /** Fichas de quienes lo señalan. */
    val marks: List<Color> = emptyList(),
    /** Ya ha votado o está listo. */
    val check: Boolean = false,
    /** La oveja negra. */
    val black: Boolean = false,
    val onClick: (() -> Unit)? = null,
)

enum class SeatShape { HOUSE, CHAIR, SHEEP }

/**
 * Todos en corro alrededor de [center]. Crece con el hueco libre y cada uno se toca para elegirlo. [lit] enciende las ventanas
 * de las casas.
 */
@Composable
fun Ring(seats: List<Seat>, shape: SeatShape, lit: Boolean = true, center: @Composable BoxScope.() -> Unit = {}) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth, rememberFill(250.dp, 460.dp))
        val count = seats.size.coerceAtLeast(1)
        val seat = minOf(side * 0.2f, side * 0.62f * sin(PI / count).toFloat())
        val radius = side / 2 - seat * 0.78f
        Box(Modifier.size(side)) {
            Canvas(Modifier.fillMaxSize()) { ground(shape, radius.toPx(), seat.toPx()) }
            Box(Modifier.align(Alignment.Center).size((radius - seat * 0.7f) * 2), Alignment.Center, content = center)
            seats.forEachIndexed { index, it ->
                val angle = -PI / 2 + 2 * PI * index / count
                SeatView(it, shape, seat, lit, Modifier.align(Alignment.Center).offset(radius * cos(angle).toFloat(), radius * sin(angle).toFloat()))
            }
        }
    }
}

/** El suelo del corro: la plaza del pueblo, la mesa o nada en el prado. */
private fun DrawScope.ground(shape: SeatShape, radius: Float, seat: Float) {
    when (shape) {
        SeatShape.HOUSE -> {
            drawCircle(Color(0x33E8D3A0), radius + seat * 0.15f)
            drawCircle(Color(0x22000000), radius - seat * 0.7f)
        }
        SeatShape.CHAIR -> {
            val table = radius - seat * 0.55f
            drawCircle(Color(0x55000000), table + 4f, center + Offset(0f, 6f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFB07A48), Color(0xFF7A4B26)), center, table), table)
            drawCircle(Color(0xFF5A3418), table, style = Stroke(5f))
        }
        SeatShape.SHEEP -> drawCircle(Color(0x1FFFFFFF), radius - seat * 0.6f)
    }
}

@Composable
private fun SeatView(seat: Seat, shape: SeatShape, size: Dp, lit: Boolean, modifier: Modifier) {
    val font = with(LocalDensity.current) { (size * 0.2f).coerceIn(10.dp, 14.dp).toSp() }
    Column(
        modifier
            .widthIn(max = size * 1.5f)
            .then(if (seat.onClick != null) Modifier.clickable(onClick = seat.onClick) else Modifier)
            .clearAndSetSemantics {
                contentDescription = seat.says
                selected = seat.chosen
                if (seat.onClick != null) {
                    role = Role.Button
                    onClick { seat.onClick.invoke(); true }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(size), Alignment.Center) {
            if (seat.chosen) Box(Modifier.size(size).background(Color(0x66FFD36B), CircleShape).border(3.dp, Color(0xFFFFD36B), CircleShape))
            Canvas(Modifier.size(size * 0.86f).alpha(if (seat.out) 0.45f else 1f)) {
                when (shape) {
                    SeatShape.HOUSE -> house(seat.color, lit && !seat.out, seat.out)
                    SeatShape.CHAIR -> chair(seat.color)
                    SeatShape.SHEEP -> sheep(seat.color, seat.black)
                }
            }
            if (shape == SeatShape.CHAIR) Text(initialOf(seat.name), color = Ink, fontWeight = FontWeight.Bold, fontSize = font * 1.4f)
            if (seat.tag.isNotEmpty()) Text(seat.tag, Modifier.align(Alignment.TopEnd).offset(size * 0.14f, -size * 0.12f), fontSize = font * 1.8f)
            if (seat.check) Text("✓", Modifier.align(Alignment.TopStart).background(Color(0xFF3FCF9B), CircleShape).size(size * 0.3f), color = Ink, fontSize = font, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            if (seat.marks.isNotEmpty()) Marks(seat.marks, size, Modifier.align(Alignment.TopCenter).offset(y = -size * 0.1f))
        }
        Text(
            seat.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = font,
            lineHeight = font,
            fontWeight = if (seat.me) FontWeight.Black else FontWeight.Medium,
            color = if (seat.me) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** Las fichas de quienes señalan a alguien, en fila y sin pasarse de ancho. */
@Composable
private fun Marks(colors: List<Color>, size: Dp, modifier: Modifier) {
    val dot = (size * 1.1f / colors.size).coerceIn(6.dp, size * 0.24f)
    Row(modifier, Arrangement.spacedBy((-dot * 0.25f).coerceAtLeast(-3.dp))) {
        colors.forEach { Box(Modifier.size(dot).background(it, CircleShape).border(1.5.dp, Ink, CircleShape)) }
    }
}

private fun DrawScope.house(color: Color, lit: Boolean, out: Boolean) {
    val w = size.width
    val h = size.height
    val paint = if (out) Color(0xFF9AA0AA) else color
    drawRect(Color(0xFF5A3A22), Offset(w * 0.64f, h * 0.12f), Size(w * 0.1f, h * 0.22f))
    drawRect(lerp(paint, Color.White, 0.45f), Offset(w * 0.17f, h * 0.44f), Size(w * 0.66f, h * 0.52f))
    drawPath(Path().apply { moveTo(w * 0.04f, h * 0.48f); lineTo(w * 0.5f, h * 0.08f); lineTo(w * 0.96f, h * 0.48f); close() }, lerp(paint, Color.Black, 0.2f))
    drawPath(Path().apply { moveTo(w * 0.04f, h * 0.48f); lineTo(w * 0.5f, h * 0.08f); lineTo(w * 0.96f, h * 0.48f); close() }, Ink, style = Stroke(w * 0.035f))
    val glass = if (lit) Color(0xFFFFD36B) else Color(0xFF2B3350)
    drawRect(glass, Offset(w * 0.26f, h * 0.56f), Size(w * 0.2f, h * 0.18f))
    drawRect(Color(0xFF6B4226), Offset(w * 0.56f, h * 0.64f), Size(w * 0.18f, h * 0.32f))
    if (out) {
        drawLine(Color(0xFF6B4226), Offset(w * 0.24f, h * 0.55f), Offset(w * 0.48f, h * 0.76f), w * 0.05f)
        drawLine(Color(0xFF6B4226), Offset(w * 0.48f, h * 0.55f), Offset(w * 0.24f, h * 0.76f), w * 0.05f)
    }
    drawRect(Ink, Offset(w * 0.17f, h * 0.44f), Size(w * 0.66f, h * 0.52f), style = Stroke(w * 0.035f))
}

private fun DrawScope.chair(color: Color) {
    drawCircle(Color(0x55000000), size.minDimension * 0.48f, center + Offset(0f, size.height * 0.05f))
    drawCircle(color, size.minDimension * 0.46f)
    drawCircle(Ink, size.minDimension * 0.46f, style = Stroke(size.width * 0.04f))
}

private fun DrawScope.sheep(color: Color, black: Boolean) {
    val w = size.width
    val h = size.height
    val wool = if (black) Color(0xFF2A2730) else Color(0xFFF7F4EE)
    val legs = Color(0xFF2A2730)
    listOf(0.32f, 0.44f, 0.58f, 0.7f).forEach { drawLine(legs, Offset(w * it, h * 0.7f), Offset(w * it, h * 0.92f), w * 0.06f) }
    listOf(Offset(0.3f, 0.5f), Offset(0.45f, 0.4f), Offset(0.62f, 0.42f), Offset(0.72f, 0.56f), Offset(0.52f, 0.62f), Offset(0.34f, 0.64f)).forEach {
        drawCircle(wool, w * 0.17f, Offset(w * it.x, h * it.y))
        drawCircle(if (black) Color(0xFF55505E) else Color(0xFFCFC8BC), w * 0.17f, Offset(w * it.x, h * it.y), style = Stroke(w * 0.02f))
    }
    drawOval(Color(0xFF3A3540), Offset(w * 0.06f, h * 0.34f), Size(w * 0.26f, h * 0.24f))
    drawCircle(Color.White, w * 0.03f, Offset(w * 0.14f, h * 0.43f))
    // El lazo con el color de cada uno.
    drawCircle(color, w * 0.08f, Offset(w * 0.3f, h * 0.6f))
    drawCircle(Ink, w * 0.08f, Offset(w * 0.3f, h * 0.6f), style = Stroke(w * 0.02f))
}

/** Luna con estrellas, para la noche. */
@Composable
fun Moon(modifier: Modifier = Modifier) = Canvas(modifier) {
    val r = size.minDimension * 0.3f
    val moon = Path().apply { addOval(Rect(center, r)) }
    val bite = Path().apply { addOval(Rect(center + Offset(r * 0.45f, -r * 0.25f), r * 0.85f)) }
    drawCircle(Color(0x33FFF2B8), r * 1.5f)
    drawPath(Path.combine(PathOperation.Difference, moon, bite), Color(0xFFFFF2B8))
    listOf(Offset(-0.9f, -0.8f), Offset(0.95f, 0.7f), Offset(-0.7f, 0.95f), Offset(0.8f, -1f)).forEach {
        drawCircle(Color(0xFFFFF2B8), r * 0.06f, center + Offset(it.x * r * 1.3f, it.y * r * 1.2f))
    }
}

/** Sol con sus rayos, para el día. */
@Composable
fun Sun(modifier: Modifier = Modifier) = Canvas(modifier) {
    val r = size.minDimension * 0.22f
    repeat(12) {
        val angle = it * PI / 6
        val unit = Offset(cos(angle).toFloat(), sin(angle).toFloat())
        drawLine(Color(0xFFFFCB3D), center + unit * (r * 1.3f), center + unit * (r * 1.75f), r * 0.16f)
    }
    drawCircle(Color(0x44FFE08A), r * 1.25f)
    drawCircle(Color(0xFFFFCB3D), r)
}

/** Tu carta boca abajo en el centro de la mesa. Al tocarla se da la vuelta, solo en tu pantalla. */
@Composable
fun TableCard(front: String, back: Color, sub: String = "") {
    var shown by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(10.dp)
    val label = stringResource(if (shown) R.string.hide else R.string.room_peek)
    Box(
        Modifier
            .fillMaxWidth(0.92f)
            .aspectRatio(1.45f)
            .shadow(6.dp, shape)
            .background(if (shown) CardPaper else back, shape)
            .border(3.dp, Ink, shape)
            .clickable(onClickLabel = label) { shown = !shown }
            .semantics(mergeDescendants = true) { if (!shown) contentDescription = label }
            .padding(6.dp),
        Alignment.Center,
    ) {
        if (shown) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(front, color = Ink, fontWeight = FontWeight.Black, textAlign = TextAlign.Center, fontSize = if (front.length > 10) 13.sp else 17.sp, lineHeight = 18.sp)
                if (sub.isNotEmpty()) Text(sub, color = Ink, textAlign = TextAlign.Center, fontSize = 11.sp, lineHeight = 13.sp)
            }
        } else {
            Canvas(Modifier.fillMaxSize()) {
                val step = size.minDimension / 5
                var x = -size.height
                while (x < size.width) {
                    drawLine(Color(0x33FFFFFF), Offset(x, size.height), Offset(x + size.height, 0f), step * 0.3f)
                    x += step
                }
            }
            Text("?", color = Ink, fontWeight = FontWeight.Black, fontSize = 30.sp)
        }
    }
}

/** Una oveja suelta, con el lazo de su dueño. */
@Composable
fun SheepDrawing(seat: Seat, modifier: Modifier) = Canvas(modifier.clearAndSetSemantics {}) { sheep(seat.color, seat.black) }
