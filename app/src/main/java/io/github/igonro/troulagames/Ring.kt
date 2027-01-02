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
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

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
 * de las casas. Con [pixel], la mesa y lo que lleva cada uno se ven a píxeles.
 */
@Composable
fun Ring(seats: List<Seat>, shape: SeatShape, lit: Boolean = true, pixel: Boolean = false, center: @Composable BoxScope.() -> Unit = {}) {
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val side = rememberFill(180.dp, minOf(maxWidth, 460.dp))
        val count = seats.size.coerceAtLeast(1)
        val seat = minOf(side * 0.2f, side * 0.62f * sin(PI / count).toFloat())
        val radius = side / 2 - seat * 0.78f
        Box(Modifier.size(side)) {
            if (pixel) PixelCanvas(Modifier.fillMaxSize()) { ground(shape, radius.toPx(), seat.toPx()) } else Canvas(Modifier.fillMaxSize()) { ground(shape, radius.toPx(), seat.toPx()) }
            Box(Modifier.align(Alignment.Center).size((radius - seat * 0.7f) * 2), Alignment.Center, content = center)
            seats.forEachIndexed { index, it ->
                val angle = -PI / 2 + 2 * PI * index / count
                SeatView(it, shape, seat, lit, pixel, Modifier.align(Alignment.Center).offset(radius * cos(angle).toFloat(), radius * sin(angle).toFloat()))
            }
        }
    }
}

/** El suelo del corro: la plaza del pueblo, la mesa o el prado. */
private fun DrawScope.ground(shape: SeatShape, radius: Float, seat: Float) {
    when (shape) {
        SeatShape.HOUSE -> {
            drawCircle(Color(0x33E8D3A0), radius + seat * 0.15f)
            drawCircle(Color(0x22000000), radius - seat * 0.7f)
        }
        SeatShape.CHAIR -> {
            val table = radius - seat * 0.75f
            drawCircle(Color(0x55000000), table + 4f, center + Offset(0f, 6f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFB07A48), Color(0xFF7A4B26)), center, table), table)
            drawCircle(Color(0xFF5A3418), table, style = Stroke(5f))
        }
        SeatShape.SHEEP -> meadow(radius + seat * 0.76f)
    }
}

@Composable
private fun SeatView(seat: Seat, shape: SeatShape, size: Dp, lit: Boolean, pixel: Boolean, modifier: Modifier) {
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
            if (shape == SeatShape.CHAIR) PortraitImage(portraitOf(seat.name), Modifier.size(size * 0.5f), if (seat.out) 0.45f else 1f)
            if (pixel && seat.tag.isNotEmpty()) {
                // Un emoji y, si hay más de uno, cuántos.
                val emoji = seat.tag.trimEnd { it.isDigit() }
                Row(Modifier.align(Alignment.TopEnd).offset(size * 0.2f, -size * 0.2f), verticalAlignment = Alignment.CenterVertically) {
                    PixelEmoji(emoji, Modifier.size(size * 0.5f))
                    Text(seat.tag.removePrefix(emoji), fontSize = font * 1.4f)
                }
            } else if (seat.tag.isNotEmpty()) Text(seat.tag, Modifier.align(Alignment.TopEnd).offset(size * 0.14f, -size * 0.12f), fontSize = font * 1.8f)
            if (seat.check) Icon(painterResource(R.drawable.ic_check), null, Modifier.align(Alignment.TopStart).background(Color(0xFF3FCF9B), CircleShape).size(size * 0.3f).padding(2.dp), Ink)
            if (seat.marks.isNotEmpty()) Marks(seat.marks, size, Modifier.align(Alignment.TopCenter).offset(y = -size * 0.1f))
        }
        Text(
            seat.name,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontSize = font,
            lineHeight = font,
            fontWeight = if (seat.me) FontWeight.Black else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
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

/** Un claro de hierba con sus flores. */
private fun DrawScope.meadow(radius: Float) {
    drawCircle(Brush.radialGradient(listOf(Color(0xFF3F8F4B), Color(0xFF2E7440)), center, radius), radius)
    drawCircle(Color(0xFF63B860), radius, style = Stroke(radius * 0.03f))
    repeat(14) {
        // Repartidas en espiral, para que no parezcan una cuadrícula.
        val angle = it * 2.4f
        val spot = center + Offset(cos(angle), sin(angle)) * (radius * sqrt((it + 0.5f) / 14) * 0.92f)
        if (it % 3 == 0) {
            repeat(5) { petal -> drawCircle(Color(0xFFFFF4D6), radius * 0.016f, spot + Offset(cos(petal * 1.257f), sin(petal * 1.257f)) * (radius * 0.02f)) }
            drawCircle(Oro, radius * 0.013f, spot)
        } else {
            for (lean in -1..1) drawLine(Color(0xFF6CC46A), spot, spot + Offset(lean * radius * 0.022f, -radius * 0.045f), radius * 0.011f, StrokeCap.Round)
        }
    }
}

/** De lado y mirando a la izquierda, con un pañuelo del color de cada uno. */
private fun DrawScope.sheep(color: Color, black: Boolean) {
    val w = size.width
    val h = size.height
    val line = w * 0.035f
    val wool = if (black) Color(0xFF4A4458) else Color(0xFFFFFBF2)
    val shade = if (black) Color(0xFF2F2A3B) else Color(0xFFD9D2E6)
    val face = if (black) Color(0xFF241F2E) else Color(0xFFF2C9AE)
    drawOval(Color(0x40000000), Offset(w * 0.16f, h * 0.88f), Size(w * 0.74f, h * 0.1f))
    listOf(0.38f, 0.5f, 0.68f, 0.8f).forEach { x ->
        drawLine(Ink, Offset(w * x, h * 0.7f), Offset(w * x, h * 0.91f), w * 0.1f, StrokeCap.Round)
        drawLine(face, Offset(w * x, h * 0.7f), Offset(w * x, h * 0.88f), w * 0.045f, StrokeCap.Round)
    }
    fun bumps(x: Float, y: Float, rx: Float, ry: Float, r: Float, count: Int) = Path().apply {
        addOval(Rect(w * (x - rx), h * (y - ry), w * (x + rx), h * (y + ry)))
        repeat(count) {
            val angle = it * 2 * PI / count
            addOval(Rect(Offset(w * (x + rx * cos(angle).toFloat()), h * (y + ry * sin(angle).toFloat())), w * r))
        }
    }
    // El borde se pinta por debajo, para que solo asome por fuera de los rizos.
    val body = bumps(0.58f, 0.52f, 0.27f, 0.2f, 0.115f, 10)
    drawPath(body, Ink, style = Stroke(line * 2))
    drawPath(body, wool)
    listOf(Offset(0.52f, 0.42f), Offset(0.7f, 0.46f), Offset(0.58f, 0.6f), Offset(0.76f, 0.62f)).forEach {
        drawArc(shade, 20f, 150f, false, Offset(w * (it.x - 0.06f), h * (it.y - 0.05f)), Size(w * 0.12f, h * 0.1f), style = Stroke(line, cap = StrokeCap.Round))
    }
    drawCircle(Ink, w * 0.105f, Offset(w * 0.33f, h * 0.7f))
    drawCircle(color, w * 0.075f, Offset(w * 0.33f, h * 0.7f))
    // La cara, con su oreja y su flequillo.
    drawOval(Ink, Offset(w * 0.08f, h * 0.24f), Size(w * 0.32f, h * 0.44f))
    drawOval(face, Offset(w * 0.08f + line, h * 0.24f + line), Size(w * 0.32f - line * 2, h * 0.44f - line * 2))
    rotate(28f, Offset(w * 0.42f, h * 0.4f)) {
        drawOval(Ink, Offset(w * 0.33f, h * 0.33f), Size(w * 0.2f, h * 0.13f))
        drawOval(face, Offset(w * 0.33f + line, h * 0.33f + line), Size(w * 0.2f - line * 2, h * 0.13f - line * 2))
    }
    val fringe = bumps(0.27f, 0.25f, 0.09f, 0.05f, 0.065f, 6)
    drawPath(fringe, Ink, style = Stroke(line * 2))
    drawPath(fringe, wool)
    listOf(0.17f, 0.29f).forEach { x ->
        drawCircle(Color.White, w * 0.045f, Offset(w * x, h * 0.42f))
        drawCircle(Ink, w * 0.025f, Offset(w * (x - 0.008f), h * 0.425f))
    }
    drawArc(if (black) Color(0xFF8A7FA3) else Color(0xFF9C5B52), 20f, 140f, false, Offset(w * 0.17f, h * 0.5f), Size(w * 0.1f, h * 0.08f), style = Stroke(line * 0.8f, cap = StrokeCap.Round))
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
            Canvas(Modifier.fillMaxSize().clipToBounds()) {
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
