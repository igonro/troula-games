package io.github.igonro.troulagames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import org.json.JSONObject

private val Rail = 28.dp

/**
 * Tarjetas colgadas de una línea, de menos a más. Entre ellas hay huecos redondos para colocar la nueva y, al resolver, la
 * nueva baja hasta su sitio.
 */
@Composable
fun Timeline(block: JSONObject, step: String, send: (JSONObject) -> Unit) {
    val line = MaterialTheme.colorScheme.onSurface
    val reduced = LocalReducedMotion.current
    Column(
        Modifier
            .fillMaxWidth()
            .drawBehind { drawLine(line.copy(alpha = 0.6f), Offset(Rail.toPx(), 0f), Offset(Rail.toPx(), size.height), 4.dp.toPx()) },
        Arrangement.spacedBy(4.dp),
    ) {
        block.optString("top").takeIf { it.isNotEmpty() }?.let { End("▲ $it") }
        block.getJSONArray("cells").objects().forEach { cell ->
            val text = cell.getString("text")
            val act = cell.optJSONObject("act")
            val mark = cell.optString("mark")
            val says = cell.optString("says").ifEmpty { text }
            if (cell.optBoolean("gap")) {
                val chosen = mark == Mark.CHOSEN.name
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                        .then(if (act != null) Modifier.clickable { send(act) } else Modifier)
                        .clearAndSetSemantics {
                            contentDescription = says
                            if (act != null) {
                                role = Role.Button
                                onClick { send(act); true }
                            }
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(Rail * 2), Alignment.Center) {
                        Box(
                            Modifier
                                .size(if (chosen) 22.dp else 32.dp)
                                .background(if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface, CircleShape)
                                .drawBehind {
                                    if (!chosen) drawCircle(line.copy(alpha = if (cell.optBoolean("dim")) 0.25f else 0.8f), style = Stroke(2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))))
                                },
                            Alignment.Center,
                        ) { if (!chosen) Text("+", fontWeight = FontWeight.Black, color = line.copy(alpha = if (cell.optBoolean("dim")) 0.25f else 1f)) }
                    }
                    if (chosen) Card(text, Color(0xFFFFE9A8), Modifier.weight(1f), ghost = true)
                }
            } else {
                // La nueva entra desde arriba hasta su sitio.
                val fresh = mark == Mark.RIGHT.name
                val drop = remember(step, text) { Animatable(if (fresh && !reduced) -120f else 0f) }
                LaunchedEffect(step, text) { if (drop.value != 0f) drop.animateTo(0f, tween(650, easing = FastOutSlowInEasing)) }
                Row(
                    Modifier.fillMaxWidth().graphicsLayer { translationY = drop.value * density; alpha = 1f + drop.value / 240f }.clearAndSetSemantics { contentDescription = says },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(Rail * 2), Alignment.Center) {
                        Box(Modifier.size(14.dp).background(if (fresh) Color(0xFF3FCF9B) else line, CircleShape))
                    }
                    Card(text, cell.optString("color").takeIf { it.isNotEmpty() }?.let { Color(it.toColorInt()) } ?: Color(0xFFFFE9A8), Modifier.weight(1f), fresh = fresh)
                }
            }
        }
        block.optString("bottom").takeIf { it.isNotEmpty() }?.let { End("▼ $it") }
    }
}

@Composable
private fun End(text: String) = Text(
    text,
    Modifier.padding(start = Rail * 2),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontWeight = FontWeight.Bold,
    style = MaterialTheme.typography.labelLarge,
)

@Composable
private fun Card(text: String, color: Color, modifier: Modifier, fresh: Boolean = false, ghost: Boolean = false) {
    val shape = RoundedCornerShape(10.dp)
    Text(
        text,
        modifier
            .shadow(if (ghost) 0.dp else 3.dp, shape)
            .background(if (ghost) color.copy(alpha = 0.55f) else color, shape)
            .border(if (fresh || ghost) 3.dp else 0.dp, if (fresh) Color(0xFF3FCF9B) else Ink.copy(alpha = 0.5f), shape)
            .padding(12.dp, 10.dp),
        color = Ink,
        fontWeight = if (fresh || ghost) FontWeight.Bold else FontWeight.Medium,
        textAlign = TextAlign.Start,
        style = MaterialTheme.typography.bodyLarge,
    )
}
