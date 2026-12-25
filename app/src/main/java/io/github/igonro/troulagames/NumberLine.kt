package io.github.igonro.troulagames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import org.json.JSONObject

private val TokenWidth = 56.dp
private val RowHeight = 34.dp

/** Lo que ocupa una ficha con su número al lado. */
private val MarkWidth = 84.dp
private val PinHeight = 46.dp

/** Dónde cae cada respuesta en una recta, con la de verdad clavada con una chincheta dorada. */
@Composable
fun NumberLine(block: JSONObject) {
    val answer = block.getLong("answer")
    val guesses = block.getJSONArray("guesses").objects()
    val values = guesses.map { it.getLong("value") } + answer
    val low = values.min().toDouble()
    val high = values.max().toDouble()
    val span = (high - low).takeIf { it > 0 } ?: 2.0
    val from = low - span * 0.06
    val to = from + span * 1.12
    val says = block.getString("label") + ". " + guesses.joinToString(". ") { "${it.getString("name")}: ${it.getString("text")}" }
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = says }) {
        val full = maxWidth
        val usable = full - TokenWidth
        fun x(value: Long) = TokenWidth / 2 + usable * ((value - from) / (to - from)).toFloat()
        // Cada ficha baja a la primera fila en la que no pisa a otra.
        val rows = mutableListOf<Float>()
        val placed = guesses.map { guess ->
            val at = x(guess.getLong("value"))
            val row = rows.indexOfFirst { at.value - it >= MarkWidth.value }.takeIf { it >= 0 } ?: rows.size.also { rows += -1000f }
            rows[row] = at.value
            Triple(guess, at, row)
        }
        val height = PinHeight + 12.dp + RowHeight * rows.size.coerceAtLeast(1)
        val line = MaterialTheme.colorScheme.onSurface
        val pin = x(answer)
        Box(Modifier.fillMaxWidth().height(height)) {
            Canvas(Modifier.fillMaxWidth().height(height)) {
                val y = PinHeight.toPx()
                drawLine(line, Offset(TokenWidth.toPx() / 4, y), Offset(size.width - TokenWidth.toPx() / 4, y), 4.dp.toPx())
                placed.forEach { (_, at, row) -> drawLine(line.copy(alpha = 0.35f), Offset(at.toPx(), y), Offset(at.toPx(), y + 12.dp.toPx() + RowHeight.toPx() * row), 1.5.dp.toPx()) }
                val tip = Offset(pin.toPx(), y)
                drawPath(Path().apply { moveTo(tip.x, tip.y + 4); lineTo(tip.x - 12.dp.toPx(), tip.y - 18.dp.toPx()); lineTo(tip.x + 12.dp.toPx(), tip.y - 18.dp.toPx()); close() }, Color(0xFFFFCB3D))
                drawCircle(Color(0xFFFFCB3D), 9.dp.toPx(), Offset(tip.x, tip.y - 20.dp.toPx()))
                drawCircle(Ink, 9.dp.toPx(), Offset(tip.x, tip.y - 20.dp.toPx()), style = Stroke(2.dp.toPx()))
            }
            placed.forEach { (guess, at, row) ->
                // El número va a la derecha de su ficha o, junto al borde, a la izquierda.
                val end = at > full * 0.7f
                Row(
                    Modifier.width(140.dp).offset(if (end) at + 14.dp - 140.dp else at - 14.dp, PinHeight + 12.dp + RowHeight * row),
                    Arrangement.spacedBy(5.dp, if (end) Alignment.End else Alignment.Start),
                    Alignment.CenterVertically,
                ) {
                    val token = @Composable { PlayerToken(guess.getString("initial"), Color(guess.getString("color").toColorInt()), 28.dp) }
                    if (!end) token()
                    Text(guess.getString("text"), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    if (end) token()
                }
            }
        }
    }
}
