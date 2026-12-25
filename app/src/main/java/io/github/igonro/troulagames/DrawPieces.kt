package io.github.igonro.troulagames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONObject

// Piezas de los juegos con pantalla propia: huecos de letras, bocadillos, botes con cuerda, la nave y los duelos. Igual en web.html.

/** El color de la ficha de alguien de la sala. */
@Composable
fun colorOf(name: String) = sideColor(LocalPeople.current.indexOf(name).coerceAtLeast(0) % SideCount)

/** Un hueco de papel por cada letra de una palabra tapada con [masked]. Cada palabra va entera en su renglón. */
@Composable
fun LetterSlots(masked: String) {
    val words = masked.filterIndexed { index, _ -> index % 2 == 0 }.split(' ').filter(String::isNotEmpty)
    val says = words.joinToString(" y ") { "${it.count { letter -> letter == '_' }} letras" }
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Palabra de $says" }) {
        val slot = minOf(28.dp, (maxWidth - 8.dp) / words.maxOf(String::length) - 4.dp)
        FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
            words.forEach { word ->
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    word.forEach { letter ->
                        if (letter == '_') Box(Modifier.size(slot, slot * 1.15f).background(Color(0xFFD9CFB8), RoundedCornerShape(5.dp)).padding(bottom = 3.dp).background(CardPaper, RoundedCornerShape(5.dp)))
                        else Text("$letter", style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

/** Lo que van diciendo, cada uno con su ficha. Los aciertos, en verde y sin decir la palabra. */
@Composable
fun Guesses(guesses: List<JSONObject>) = FlowRow(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(6.dp)) {
    guesses.forEach {
        val name = it.getString("name")
        val hit = it.getBoolean("hit")
        val text = if (hit) stringResource(R.string.dibuja_guessed, name) else it.getString("text")
        Row(
            Modifier.background(if (hit) GoColor else CardPaper, RoundedCornerShape(50)).padding(start = 3.dp, end = 12.dp, top = 3.dp, bottom = 3.dp)
                .clearAndSetSemantics { contentDescription = if (hit) text else "$name: $text" },
            Arrangement.spacedBy(6.dp),
            Alignment.CenterVertically,
        ) {
            PlayerToken(initialOf(name), colorOf(name), 26.dp)
            Text(if (hit) "✓" else text, color = Ink, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** De quién es un papel. */
@Composable
fun Author(name: String) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    PlayerToken(initialOf(name), colorOf(name), 30.dp)
    Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
}

/** Dos botes unidos por una cuerda. */
@Composable
fun Cans(height: Dp) = Canvas(Modifier.fillMaxWidth().height(height).clearAndSetSemantics {}) {
    val h = minOf(size.height, size.width / 3.6f)
    val left = Offset(size.width / 2 - h * 1.35f, h * 0.42f)
    val right = Offset(size.width / 2 + h * 1.35f, h * 0.42f)
    val string = Path().apply { moveTo(left.x, left.y); cubicTo(size.width / 2 - h * 0.5f, h * 1.2f, size.width / 2 + h * 0.5f, h * 1.2f, right.x, right.y) }
    drawPath(string, Color(0xFFF3E6C2), style = Stroke(h * 0.035f))
    can(left - Offset(h * 0.2f, 0f), h * 0.62f, -14f, Color(0xFFE5484D))
    can(right + Offset(h * 0.2f, 0f), h * 0.62f, 14f, Color(0xFF3E7BFA))
}

private fun DrawScope.can(center: Offset, height: Float, tilt: Float, label: Color) = rotate(tilt, center) {
    val w = height * 0.72f
    val top = center.y - height / 2
    val steel = Brush.horizontalGradient(listOf(Color(0xFF8A94A2), Color(0xFFEEF2F6), Color(0xFF7C8694)), center.x - w / 2, center.x + w / 2)
    drawRect(steel, Offset(center.x - w / 2, top), Size(w, height))
    drawOval(steel, Offset(center.x - w / 2, top + height - w * 0.16f), Size(w, w * 0.32f))
    drawRect(label, Offset(center.x - w / 2, top + height * 0.24f), Size(w, height * 0.5f))
    drawRect(Color.White.copy(alpha = 0.35f), Offset(center.x - w * 0.32f, top + height * 0.24f), Size(w * 0.14f, height * 0.5f))
    drawOval(Color(0xFF59626E), Offset(center.x - w / 2, top - w * 0.16f), Size(w, w * 0.32f))
    drawOval(Color(0xFFDDE3E9), Offset(center.x - w / 2, top - w * 0.16f), Size(w, w * 0.32f), style = Stroke(height * 0.04f))
}

/** La nave en el espacio, con sus motores encendidos. [broken], partida en dos entre llamas. */
@Composable
fun Rocket(broken: Boolean, height: Dp) {
    val reduced = LocalReducedMotion.current
    val beat = if (reduced || broken) 0f else rememberInfiniteTransition(label = "motor").animateFloat(0f, 1f, infiniteRepeatable(tween(420), RepeatMode.Reverse), label = "motor").value
    val crash = remember { Animatable(if (reduced || !broken) 1f else 0.3f) }
    LaunchedEffect(Unit) { crash.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
    Box(Modifier.fillMaxWidth().height(height).clearAndSetSemantics {}, Alignment.Center) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            repeat(28) { index ->
                val at = Offset((index * 61 % 100) / 100f * size.width, (index * 37 % 97) / 97f * size.height)
                drawCircle(Color.White.copy(alpha = 0.35f + index % 3 * 0.25f), (1 + index % 3 * 0.6f).dp.toPx(), at)
            }
            if (!broken) hull(Offset(size.width / 2, size.height * 0.46f), size.height * 0.72f, 0f, beat, null)
        }
        if (broken) {
            Blast(Modifier.graphicsLayer { scaleX = height / 190.dp; scaleY = height / 190.dp })
            Canvas(Modifier.fillMaxWidth().height(height)) {
                val away = size.height * 0.17f * crash.value
                val middle = Offset(size.width / 2, size.height * 0.5f)
                hull(middle - Offset(away * 1.5f, away * 0.7f), size.height * 0.62f, -28f, 0f, true)
                hull(middle + Offset(away * 1.5f, away * 0.7f), size.height * 0.62f, 24f, 0f, false)
            }
        }
    }
}

/** El cohete entero o, con [nose], solo la punta o solo la cola. */
private fun DrawScope.hull(center: Offset, height: Float, tilt: Float, beat: Float, nose: Boolean?) = rotate(tilt, center) {
    val h = height
    val w = h * 0.34f
    val top = center.y - h / 2
    fun x(part: Float) = center.x + w * part
    fun y(part: Float) = top + h * part
    if (nose == null) {
        val flame = 1.06f + 0.1f * beat
        drawPath(Path().apply { moveTo(x(-0.34f), y(0.84f)); quadraticTo(x(-0.3f), y(1f), x(0f), y(flame + 0.08f)); quadraticTo(x(0.3f), y(1f), x(0.34f), y(0.84f)); close() }, Color(0xFFFF8A3D))
        drawPath(Path().apply { moveTo(x(-0.18f), y(0.84f)); quadraticTo(x(-0.16f), y(0.94f), x(0f), y(flame - 0.02f)); quadraticTo(x(0.16f), y(0.94f), x(0.18f), y(0.84f)); close() }, Color(0xFFFFE27A))
    }
    if (nose != true) {
        listOf(-1f, 1f).forEach { side -> drawPath(Path().apply { moveTo(x(0.42f * side), y(0.52f)); lineTo(x(1.05f * side), y(0.9f)); lineTo(x(0.36f * side), y(0.82f)); close() }, Color(0xFFD9433B)) }
        drawRoundRect(Color(0xFF59636F), Offset(x(-0.32f), y(0.8f)), Size(w * 0.64f, h * 0.06f), CornerRadius(h * 0.01f))
    }
    val body = Path().apply { moveTo(x(0f), y(0f)); cubicTo(x(0.75f), y(0.2f), x(0.6f), y(0.6f), x(0.36f), y(0.82f)); lineTo(x(-0.36f), y(0.82f)); cubicTo(x(-0.6f), y(0.6f), x(-0.75f), y(0.2f), x(0f), y(0f)); close() }
    val cut = y(0.46f)
    val from = if (nose == false) cut else top
    val to = if (nose == true) cut else top + h
    drawContext.canvas.save()
    drawContext.canvas.clipRect(center.x - w * 2, from, center.x + w * 2, to)
    drawPath(body, Brush.horizontalGradient(listOf(Color(0xFFC7CFD8), Color.White, Color(0xFFAEB8C3)), x(-0.5f), x(0.5f)))
    drawContext.canvas.clipPath(body)
    drawRect(Color(0xFFD9433B), Offset(x(-1f), top), Size(w * 2, h * 0.17f))
    drawRect(Color(0xFF7FD6FF), Offset(x(-1f), y(0.62f)), Size(w * 2, h * 0.045f))
    drawContext.canvas.restore()
    if (nose != false) {
        drawCircle(Color(0xFF59636F), w * 0.25f, Offset(x(0f), y(0.32f)))
        drawCircle(Color(0xFF2B4A6B), w * 0.19f, Offset(x(0f), y(0.32f)))
        drawCircle(Color(0x99BFE6FF), w * 0.07f, Offset(x(-0.07f), y(0.3f)))
    }
}

/** Dos personas frente a frente, con el rayo entre las dos. Al acabar, [notes] es lo que ha hecho cada una y [winner], quien gana. */
@Composable
fun Versus(names: List<String>, notes: List<String> = listOf("", ""), winner: String? = null) =
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly, Alignment.CenterVertically) {
        names.forEachIndexed { index, name ->
            if (index == 1) Icon(painterResource(R.drawable.ic_duel), null, Modifier.size(64.dp), tint = Gold)
            val lost = winner != null && winner != name
            Column(Modifier.width(112.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (winner == name) "👑" else "", style = MaterialTheme.typography.headlineMedium)
                PlayerToken(initialOf(name), colorOf(name), 92.dp, dim = lost)
                Text(name, Modifier.padding(top = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleLarge)
                if (notes[index].isNotEmpty()) Text(notes[index], textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }

/** Bombillas en fila: las [lit] primeras, encendidas. Una sola se ve grande. */
@Composable
fun Bulbs(lit: Int, total: Int) {
    val height = if (total == 1) 170.dp else if (total <= 5) 84.dp else 60.dp
    FlowRow(Modifier.fillMaxWidth().clearAndSetSemantics {}, Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
        repeat(total) { index -> Canvas(Modifier.size(height * 0.78f, height)) { bulb(index < lit) } }
    }
}

private fun DrawScope.bulb(on: Boolean) {
    val r = size.width * 0.36f
    val center = Offset(size.width / 2, size.height * 0.4f)
    if (on) drawCircle(Brush.radialGradient(listOf(Color(0x99FFE27A), Color(0x00FFE27A)), center, r * 1.75f), r * 1.75f, center)
    val glass = Path().apply {
        moveTo(center.x - r * 0.42f, size.height * 0.76f)
        cubicTo(center.x - r * 0.45f, center.y + r * 0.95f, center.x - r, center.y + r * 0.6f, center.x - r, center.y)
        cubicTo(center.x - r, center.y - r * 1.33f, center.x + r, center.y - r * 1.33f, center.x + r, center.y)
        cubicTo(center.x + r, center.y + r * 0.6f, center.x + r * 0.45f, center.y + r * 0.95f, center.x + r * 0.42f, size.height * 0.76f)
        close()
    }
    drawPath(glass, if (on) Brush.radialGradient(listOf(Color(0xFFFFF7D0), Color(0xFFFFCB3D)), center, r * 1.3f) else Brush.verticalGradient(listOf(Color(0xFF8FA39A), Color(0xFF5F7269))))
    drawPath(glass, Ink.copy(alpha = 0.5f), style = Stroke(r * 0.05f))
    val wire = Path().apply { moveTo(center.x - r * 0.25f, size.height * 0.74f); lineTo(center.x - r * 0.35f, center.y + r * 0.1f); lineTo(center.x, center.y + r * 0.4f); lineTo(center.x + r * 0.35f, center.y + r * 0.1f); lineTo(center.x + r * 0.25f, size.height * 0.74f) }
    drawPath(wire, if (on) Color(0xFFE07B1A) else Color(0xFF3F4F47), style = Stroke(r * 0.07f))
    if (!on) drawPath(Path().apply { moveTo(center.x + r * 0.2f, center.y - r * 0.9f); lineTo(center.x + r * 0.45f, center.y - r * 0.35f); lineTo(center.x + r * 0.15f, center.y - r * 0.1f) }, Color(0xFF3F4F47), style = Stroke(r * 0.05f))
    repeat(3) { drawRoundRect(if (it % 2 == 0) Color(0xFFB9C2CC) else Color(0xFF8E97A3), Offset(center.x - r * (0.46f - it * 0.05f), size.height * (0.77f + 0.07f * it)), Size(r * (0.92f - it * 0.1f), size.height * 0.06f), CornerRadius(r * 0.06f)) }
}

/** Alguien con el móvil en la frente: todos ven la palabra menos esa persona. */
@Composable
fun Forehead(size: Dp) {
    val measurer = rememberTextMeasurer()
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val w = this.size.minDimension
            val face = Offset(w / 2, w * 0.58f)
            drawCircle(Color.Black.copy(alpha = 0.2f), w * 0.39f, face + Offset(0f, w * 0.025f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE08A), Color(0xFFFFC63D)), face - Offset(w * 0.1f, w * 0.12f), w * 0.5f), w * 0.38f, face)
            for (side in listOf(-1, 1)) {
                // Los ojos miran hacia arriba, a ver si pillan algo.
                val eye = Offset(face.x + side * w * 0.13f, face.y + w * 0.04f)
                drawCircle(Color.White, w * 0.075f, eye)
                drawCircle(Ink, w * 0.036f, eye - Offset(0f, w * 0.035f))
                drawCircle(Color(0x55FF7D6E), w * 0.05f, face + Offset(side * w * 0.24f, w * 0.15f))
            }
            drawArc(Ink, 20f, 140f, false, face + Offset(-w * 0.12f, w * 0.06f), Size(w * 0.24f, w * 0.18f), style = Stroke(w * 0.028f, cap = StrokeCap.Round))
            // El móvil, apaisado y con la palabra hacia fuera.
            rotate(-4f, Offset(w / 2, w * 0.33f)) {
                val phone = Size(w * 0.62f, w * 0.31f)
                val at = Offset((w - phone.width) / 2, w * 0.17f)
                val round = CornerRadius(w * 0.045f)
                drawRoundRect(Ink, at, phone, round)
                drawRoundRect(Color(0xFF63BDFF), at + Offset(w * 0.02f, w * 0.02f), Size(phone.width - w * 0.04f, phone.height - w * 0.04f), CornerRadius(w * 0.03f))
                val mark = measurer.measure("¿?", TextStyle(fontFamily = Lilita, fontSize = (w * 0.19f).toSp(), color = Ink))
                drawText(mark, topLeft = at + Offset((phone.width - mark.size.width) / 2, (phone.height - mark.size.height) / 2))
            }
        }
    }
}
