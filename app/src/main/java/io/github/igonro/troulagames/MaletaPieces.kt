package io.github.igonro.troulagames

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONObject

/** La maleta en el suelo, con su asa, sus correas y lo que vale escrito al lado. */
@Composable
fun Suitcase(block: JSONObject) = Row(
    Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "La maleta. " + block.optString("text") },
    Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
    Alignment.CenterVertically,
) {
    Canvas(Modifier.size(96.dp, 76.dp)) {
        val w = size.width
        val h = size.height
        val leather = Color(0xFF8A5A2B)
        // La sombra en el suelo.
        drawOval(Color.Black.copy(alpha = 0.3f), Offset(w * 0.04f, h * 0.86f), Size(w * 0.92f, h * 0.14f))
        drawRoundRect(Color(0xFF4A2E14), Offset(w * 0.36f, h * 0.04f), Size(w * 0.28f, h * 0.24f), CornerRadius(w * 0.06f), style = Stroke(w * 0.05f))
        drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFA8733D), leather), startY = h * 0.2f, endY = h * 0.92f), Offset(0f, h * 0.2f), Size(w, h * 0.7f), CornerRadius(w * 0.08f))
        drawLine(Color(0xFF5E3B19), Offset(0f, h * 0.38f), Offset(w, h * 0.38f), w * 0.02f)
        listOf(0.25f, 0.75f).forEach { x ->
            drawRect(Color(0xFF5E3B19), Offset(w * x - w * 0.045f, h * 0.2f), Size(w * 0.09f, h * 0.7f))
            drawRoundRect(Color(0xFFE8C04A), Offset(w * x - w * 0.06f, h * 0.33f), Size(w * 0.12f, h * 0.1f), CornerRadius(w * 0.02f))
        }
    }
    Text(block.optString("text"), Modifier.weight(1f, fill = false), fontWeight = FontWeight.Bold, fontSize = 18.sp)
}

/** La sirena de la alarma, que destella mientras suena. */
@Composable
fun Siren() {
    val reduced = LocalReducedMotion.current
    val flash by rememberInfiniteTransition(label = "siren").animateFloat(0.25f, 1f, infiniteRepeatable(tween(380), RepeatMode.Reverse), label = "flash")
    val light = if (reduced) 1f else flash
    Canvas(Modifier.fillMaxWidth().padding(vertical = 4.dp).size(88.dp).clearAndSetSemantics { contentDescription = "Suena la alarma" }) {
        val c = Offset(size.width / 2, size.height * 0.62f)
        val r = size.height * 0.34f
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFF3B30).copy(alpha = 0.55f * light), Color.Transparent), c, r * 2.4f), r * 2.4f, c)
        drawArc(Brush.radialGradient(listOf(Color(0xFFFFB3AD), Color(0xFFFF3B30)), center = c, radius = r), 180f, 180f, true, Offset(c.x - r, c.y - r), Size(r * 2, r * 2), alpha = 0.55f + 0.45f * light)
        drawRoundRect(Color(0xFF3A3F48), Offset(c.x - r * 1.25f, c.y), Size(r * 2.5f, r * 0.42f), CornerRadius(r * 0.1f))
    }
}

/** Una nota a mano con lo que solo sabe uno. Con [block] «name», la de otra persona. */
@Composable
fun Secret(block: JSONObject) {
    val name = block.optString("name")
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .rotate(if (name.isEmpty()) -1.5f else 0f)
            .background(Color(0xFFFFF1A8), RoundedCornerShape(3.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clearAndSetSemantics { contentDescription = (if (name.isEmpty()) "Tu chivatazo: " else "$name: ") + block.optString("text") },
    ) {
        Text(if (name.isEmpty()) "🤫 Tu chivatazo" else name, color = Color(0xFF7A5A00), fontWeight = FontWeight.Bold, fontSize = 13.sp)
        Text(block.optString("text"), color = Color(0xFF1F2A6B), fontFamily = FontFamily.Cursive, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Bold, fontSize = if (name.isEmpty()) 20.sp else 17.sp, textAlign = TextAlign.Start)
    }
}
