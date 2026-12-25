package io.github.igonro.troulagames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONObject

private fun Modifier.tap(act: JSONObject?, says: String, send: (JSONObject) -> Unit) = then(if (act != null) Modifier.clickable { send(act) } else Modifier).clearAndSetSemantics {
    contentDescription = says
    if (act != null) {
        role = Role.Button
        onClick { send(act); true }
    }
}

/** Semáforo de salida: rojo mientras hay que esperar y verde al dar la salida. Se toca en cualquier sitio. */
@Composable
fun Signal(block: JSONObject, send: (JSONObject) -> Unit) {
    val green = block.getBoolean("green")
    val height = rememberFill(260.dp, 480.dp)
    Column(
        Modifier.fillMaxWidth().height(height).tap(block.optJSONObject("act"), if (green) "¡YA! Toca" else "Espera, todavía no toques", send),
        Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.fillMaxWidth().weight(1f)) {
            val lamp = minOf(size.height / 3.6f, size.width * 0.3f)
            val body = Size(lamp * 1.5f, lamp * 3.6f)
            val left = (size.width - body.width) / 2
            val top = (size.height - body.height) / 2
            drawRoundRect(Color(0xFF1E2228), Offset(left, top), body, CornerRadius(lamp * 0.35f))
            drawRoundRect(Color(0xFF3A414C), Offset(left, top), body, CornerRadius(lamp * 0.35f), style = Stroke(4.dp.toPx()))
            listOf(Color(0xFFFF4D4D) to !green, Color(0xFFFFB627) to false, Color(0xFF3FD37A) to green).forEachIndexed { index, (color, lit) ->
                val center = Offset(size.width / 2, top + lamp * (0.6f + 1.2f * index))
                if (lit) drawCircle(color.copy(alpha = 0.35f), lamp * 0.62f, center)
                drawCircle(if (lit) color else color.copy(alpha = 0.18f), lamp * 0.45f, center)
                if (lit) drawCircle(Color.White.copy(alpha = 0.55f), lamp * 0.12f, center + Offset(-lamp * 0.14f, -lamp * 0.14f))
            }
        }
        Text(if (green) "¡YA!" else "Espera…", fontWeight = FontWeight.Black, style = MaterialTheme.typography.displaySmall, color = if (green) Color(0xFF3FD37A) else MaterialTheme.colorScheme.onSurface)
    }
}

/** Un cronómetro de esfera con el segundo que hay que acertar en rojo. Sin aguja, hay que seguir contando de memoria. */
@Composable
fun Stopwatch(block: JSONObject, send: (JSONObject) -> Unit) {
    val second = block.getInt("second")
    val target = block.getInt("target")
    val side = rememberFill(200.dp, 360.dp)
    val measurer = rememberTextMeasurer()
    val ink = Ink
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val size = minOf(maxWidth * 0.8f, side)
        Canvas(Modifier.size(size).tap(block.optJSONObject("act"), if (second >= 0) "Segundo $second de $target" else "¿En qué segundo vas? Para en el $target", send)) {
            val r = this.size.minDimension / 2 * 0.86f
            val c = center + Offset(0f, this.size.minDimension * 0.06f)
            // La corona de arriba, que es el botón.
            drawRoundRect(Color(0xFFB8C2CF), Offset(c.x - r * 0.14f, c.y - r * 1.22f), Size(r * 0.28f, r * 0.2f), CornerRadius(r * 0.05f))
            drawCircle(Brush.radialGradient(listOf(Color(0xFFE9EDF2), Color(0xFF8C96A3)), c, r * 1.1f), r * 1.08f, c)
            drawCircle(Color(0xFFFFFCF3), r, c)
            for (tick in 0 until 12) {
                val angle = -PI / 2 + tick * PI / 6
                val unit = Offset(cos(angle).toFloat(), sin(angle).toFloat())
                val mark = tick == target
                drawLine(if (mark) Color(0xFFE53935) else ink, c + unit * (r * if (mark) 0.74f else 0.84f), c + unit * (r * 0.95f), if (mark) 6.dp.toPx() else 2.5.dp.toPx())
                val label = measurer.measure("$tick", TextStyle(fontSize = (r / 9).toSp(), fontWeight = FontWeight.Bold, color = if (mark) Color(0xFFE53935) else ink))
                drawText(label, topLeft = c + unit * (r * 0.62f) - Offset(label.size.width / 2f, label.size.height / 2f))
            }
            if (second >= 0) {
                rotate(second * 30f, c) { drawLine(Color(0xFFE53935), c + Offset(0f, r * 0.12f), c - Offset(0f, r * 0.8f), 4.dp.toPx()) }
            } else {
                val q = measurer.measure("?", TextStyle(fontSize = (r / 2.2f).toSp(), fontWeight = FontWeight.Black, color = ink.copy(alpha = 0.25f)))
                drawText(q, topLeft = c - Offset(q.size.width / 2f, q.size.height / 2f))
            }
            drawCircle(ink, r * 0.06f, c)
        }
    }
}

/** El premio encima de la trituradora, que tiembla más cuanto más sube. */
@Composable
fun Shredder(block: JSONObject) {
    val step = block.getInt("step")
    val shredded = block.getBoolean("shredded")
    val prize = block.getString("prize")
    val height = rememberFill(220.dp, 380.dp)
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.fillMaxWidth().height(height).clearAndSetSemantics { contentDescription = if (shredded) "Triturado" else "$prize monedas" }) {
        val w = size.width
        val h = size.height
        val machine = Size(w * 0.7f, h * 0.36f)
        val top = h * 0.5f
        val left = (w - machine.width) / 2
        val shake = (if (step % 2 == 0) 1 else -1) * minOf(step, 30) * 0.35f * density
        if (!shredded) {
            val card = Size(machine.width * 0.62f, h * 0.36f)
            val cardTop = top - card.height * 0.82f + minOf(step, 30) * 0.4f * density
            drawRoundRect(Color(0xFFFFCB3D), Offset((w - card.width) / 2 + shake, cardTop), card, CornerRadius(12.dp.toPx()))
            drawRoundRect(Ink, Offset((w - card.width) / 2 + shake, cardTop), card, CornerRadius(12.dp.toPx()), style = Stroke(3.dp.toPx()))
            val text = measurer.measure("$prize 🪙", TextStyle(fontSize = (card.height / 4).toSp(), fontWeight = FontWeight.Black, color = Ink))
            drawText(text, topLeft = Offset(w / 2 + shake - text.size.width / 2f, cardTop + card.height * 0.32f - text.size.height / 2f))
        } else {
            for (strip in 0 until 9) drawRect(Color(0xFFFFCB3D), Offset(left + machine.width * (0.18f + strip * 0.075f), top + machine.height), Size(machine.width * 0.04f, h * (0.08f + (strip * 37 % 5) * 0.02f)))
        }
        drawRoundRect(Color(0xFF5A6472), Offset(left, top), machine, CornerRadius(14.dp.toPx()))
        drawRoundRect(Color(0xFF15171B), Offset(left + machine.width * 0.12f, top - 6.dp.toPx()), Size(machine.width * 0.76f, 12.dp.toPx()), CornerRadius(6.dp.toPx()))
        for (tooth in 0 until 10) {
            val x = left + machine.width * (0.1f + tooth * 0.085f)
            drawLine(Color(0xFFB8C2CF), Offset(x, top + machine.height * 0.82f), Offset(x + machine.width * 0.04f, top + machine.height), 3.dp.toPx())
        }
        drawCircle(if (shredded) Color(0xFFFF4D4D) else Color(0xFF3FD37A), machine.height * 0.1f, Offset(left + machine.width * 0.86f, top + machine.height * 0.35f))
    }
}

/** Todos en corro con su ficha; lo de cada uno va encima, como la patata de quien la tiene. */
@Composable
fun BlockRing(block: JSONObject) = Ring(
    block.getJSONArray("people").objects().map {
        Seat(it.getString("name"), Color(it.getString("color").toColorInt()), listOf(it.getString("name"), it.getString("tag")).filter(String::isNotEmpty).joinToString(", "), me = it.optBoolean("me"), chosen = it.optBoolean("chosen"), tag = it.getString("tag"))
    },
    SeatShape.CHAIR,
) { Text(block.optString("center"), fontSize = 44.sp, modifier = Modifier.clearAndSetSemantics {}) }
