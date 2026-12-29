package io.github.igonro.troulagames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import org.json.JSONObject

// La gente sentada a la mesa: su cubilete, su barco, su atril, su carta o su montón. En el navegador lo pinta igual web.html.

private fun JSONObject.paint() = Color(getString("color").toColorInt())

/** Cada uno en su sitio, en una fila o en dos si son muchos. A quien le toca se le ilumina. */
@Composable
fun Seats(block: JSONObject, send: (JSONObject) -> Unit) {
    val kind = block.getString("kind")
    val people = block.getJSONArray("people").objects()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val perRow = if (people.size <= 4) people.size.coerceAtLeast(3) else if (people.size <= 10) (people.size + 1) / 2 else 6
        val width = minOf((maxWidth - 6.dp * (perRow - 1)) / perRow, 108.dp)
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            people.chunked(perRow).forEach { line ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) { line.forEach { SeatAt(it, kind, width, send) } }
            }
        }
    }
}

@Composable
private fun SeatAt(person: JSONObject, kind: String, width: Dp, send: (JSONObject) -> Unit) {
    val act = person.optJSONObject("act")
    val color = person.paint()
    val out = person.getBoolean("out")
    val active = person.getBoolean("active")
    val count = person.getInt("count")
    val mark = person.optString("mark")
    val value = person.getString("value")
    val shape = RoundedCornerShape(14.dp)
    val density = LocalDensity.current
    Column(
        Modifier
            .width(width)
            .then(if (active || act != null) Modifier.background(Color(0x33FFD36B), shape).border(2.dp, Color(0xFFFFD36B), shape) else Modifier)
            .then(if (act != null) Modifier.clip(shape).clickable { send(act) } else Modifier)
            .padding(vertical = 5.dp, horizontal = 3.dp)
            .clearAndSetSemantics {
                contentDescription = listOf(person.getString("name"), value, if (mark == "RIGHT") "bien" else if (mark == "WRONG") "mal" else "").filter(String::isNotEmpty).joinToString(", ")
                if (act != null) {
                    role = Role.Button
                    onClick { send(act); true }
                }
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val height = if (kind == "card") 74.dp else 58.dp
        Box(Modifier.size(minOf(width - 8.dp, 84.dp), height), Alignment.Center) {
            Canvas(Modifier.matchParentSize().alpha(if (out) 0.55f else 1f)) {
                when (kind) {
                    "cup" -> cup(count, out)
                    "boat" -> ship(color, out)
                    "rack" -> rack(count)
                }
            }
            when (kind) {
                "card" -> Box(
                    Modifier.size(48.dp, 62.dp).shadow(3.dp, RoundedCornerShape(6.dp)).background(CardPaper, RoundedCornerShape(6.dp))
                        .border(3.dp, if (mark == "RIGHT") GoColor else if (mark == "WRONG") WaitColor else color, RoundedCornerShape(6.dp)),
                    Alignment.Center,
                ) {
                    Text(value, color = Ink, fontFamily = Lilita, fontSize = with(density) { 30.dp.toSp() })
                    if (mark.isNotEmpty()) Text(if (mark == "RIGHT") "✓" else "✗", Modifier.align(Alignment.TopEnd).padding(end = 5.dp), color = if (mark == "RIGHT") Color(0xFF1E8E5A) else Color(0xFFD32F2F), fontWeight = FontWeight.Black, fontSize = with(density) { 15.dp.toSp() })
                }
                "boat" -> PlayerToken(person.getString("name"), color, 24.dp, Modifier.offset(x = 2.dp, y = (-7).dp), dim = out)
                "cup" -> PlayerToken(person.getString("name"), color, 24.dp, Modifier.offset(y = (-6).dp), dim = out)
                "rack" -> PlayerToken(person.getString("name"), color, 26.dp, Modifier.align(Alignment.TopCenter), dim = out)
            }
        }
        val me = person.getBoolean("me")
        Text(
            person.getString("name"), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (me) FontWeight.Black else FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge,
        )
        if (value.isNotEmpty() && kind != "card") Text(value, maxLines = 1, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
    }
}

/** Cubilete de cuero rojo boca abajo con sus dados al lado. Sin dados, tumbado. */
private fun DrawScope.cup(count: Int, out: Boolean) {
    val w = size.width
    val h = size.height
    val center = w / 2
    drawOval(Color.Black.copy(alpha = 0.3f), Offset(center - w * 0.34f, h * 0.7f), Size(w * 0.68f, h * 0.2f))
    rotate(if (out) 78f else 0f, Offset(center, h * 0.6f)) {
        val body = Path().apply { moveTo(center - w * 0.2f, h * 0.04f); lineTo(center + w * 0.2f, h * 0.04f); lineTo(center + w * 0.29f, h * 0.78f); lineTo(center - w * 0.29f, h * 0.78f); close() }
        drawPath(body, Brush.horizontalGradient(listOf(Color(0xFF9E2F2F), Color(0xFFE0604F), Color(0xFF8A2525)), center - w * 0.29f, center + w * 0.29f))
        drawRoundRect(Color(0xFFE8B94A), Offset(center - w * 0.33f, h * 0.7f), Size(w * 0.66f, h * 0.13f), CornerRadius(h * 0.05f))
        drawRoundRect(Color(0xFFC74A3D), Offset(center - w * 0.22f, h * 0.01f), Size(w * 0.44f, h * 0.08f), CornerRadius(h * 0.04f))
    }
    // Un dadito por cada dado que le queda.
    val die = minOf(h * 0.17f, w * 0.92f / count.coerceAtLeast(1) - 2.dp.toPx())
    val start = center - (die + 2.dp.toPx()) * count / 2
    repeat(count) { index ->
        val at = Offset(start + index * (die + 2.dp.toPx()), h - die)
        drawRoundRect(Color(0xFFFFE9A8), at, Size(die, die), CornerRadius(die * 0.2f))
        drawRoundRect(Ink, at, Size(die, die), CornerRadius(die * 0.2f), style = Stroke(1.dp.toPx()))
        drawCircle(Ink, die * 0.14f, at + Offset(die / 2, die / 2))
    }
}

/** Barquito de vela con el color de su dueño. Hundido, se va a pique. */
private fun DrawScope.ship(color: Color, out: Boolean) {
    val w = size.width
    val h = size.height
    rotate(if (out) 38f else 0f, Offset(w * 0.5f, h * 0.7f)) {
        drawLine(Color(0xFF5A3A22), Offset(w * 0.5f, h * 0.02f), Offset(w * 0.5f, h * 0.7f), w * 0.04f)
        val sail = Path().apply { moveTo(w * 0.24f, h * 0.06f); quadraticTo(w * 0.94f, h * 0.02f, w * 0.8f, h * 0.6f); lineTo(w * 0.24f, h * 0.58f); quadraticTo(w * 0.42f, h * 0.3f, w * 0.24f, h * 0.06f); close() }
        drawPath(sail, Color(0xFFFFFCF3))
        drawPath(sail, color, style = Stroke(w * 0.045f))
        val hull = Path().apply { moveTo(w * 0.08f, h * 0.64f); lineTo(w * 0.95f, h * 0.6f); quadraticTo(w * 0.86f, h * 0.94f, w * 0.7f, h * 0.94f); lineTo(w * 0.28f, h * 0.94f); quadraticTo(w * 0.12f, h * 0.9f, w * 0.08f, h * 0.64f); close() }
        drawPath(hull, Brush.verticalGradient(listOf(Color(0xFFB07A48), Color(0xFF6B3B1F)), h * 0.6f, h))
        drawLine(Color(0xFF4A2814), Offset(w * 0.13f, h * 0.76f), Offset(w * 0.9f, h * 0.73f), h * 0.03f)
    }
    val water = if (out) h * 0.52f else h * 0.86f
    val wave = Path().apply {
        moveTo(0f, water)
        repeat(4) { val x = it * w / 4; quadraticTo(x + w / 16, water - h * 0.08f, x + w / 8, water); quadraticTo(x + w * 3 / 16, water + h * 0.08f, x + w / 4, water) }
        lineTo(w, h); lineTo(0f, h); close()
    }
    drawPath(wave, Color(0xFF3E9AD0).copy(alpha = if (out) 0.85f else 0.95f))
}

/** Atril de madera con las letras que le quedan, de espaldas. */
private fun DrawScope.rack(count: Int) {
    val w = size.width
    val h = size.height
    val gap = 2.dp.toPx()
    val tile = minOf(h * 0.32f, (w - gap) / count.coerceAtLeast(5) - gap)
    val start = (w - (tile + gap) * count) / 2
    repeat(count) { index ->
        val at = Offset(start + index * (tile + gap), h * 0.84f - tile * 1.15f)
        drawRoundRect(Color(0xFFA9783A), at + Offset(0f, 2f), Size(tile, tile * 1.15f), CornerRadius(tile * 0.18f))
        drawRoundRect(Color(0xFFF5DDAE), at, Size(tile, tile * 1.1f), CornerRadius(tile * 0.18f))
    }
    drawRoundRect(Brush.verticalGradient(listOf(Color(0xFF8E5630), Color(0xFF5A3418)), h * 0.8f, h), Offset(0f, h * 0.8f), Size(w, h * 0.2f), CornerRadius(h * 0.05f))
}

/** Bocadillo con lo que ha dicho alguien. */
@Composable
fun Speech(block: JSONObject) = Row(
    Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "${block.getString("name")}: ${block.getString("text")}. ${block.getString("sub")}" },
    Arrangement.Center,
    Alignment.CenterVertically,
) {
    val color = block.paint()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        PlayerToken(block.getString("name"), color, 48.dp)
        Text(block.getString("name"), Modifier.width(76.dp), textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
    }
    Bubble(Modifier.weight(1f, fill = false)) {
        Text(block.getString("text"), color = Ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
        val sub = block.getString("sub")
        if (sub.isNotEmpty()) Text(sub, color = Color(0xFF5E5646), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

/** El bocadillo, con la punta hacia quien habla, a la izquierda. */
@Composable
fun Bubble(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Canvas(Modifier.size(14.dp, 22.dp)) {
        drawPath(Path().apply { moveTo(size.width + 1, 0f); lineTo(0f, size.height * 0.5f); lineTo(size.width + 1, size.height); close() }, CardPaper)
    }
    Column(
        Modifier.shadow(4.dp, RoundedCornerShape(18.dp)).background(CardPaper, RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/** El tapete de cada uno con su montón, de dos en dos o de tres en tres. Tocar un montón levanta su carta de arriba. */
@Composable
fun Piles(block: JSONObject, step: String, send: (JSONObject) -> Unit) {
    val people = block.getJSONArray("people").objects()
    val perRow = if (people.size > 4) 3 else 2
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        people.chunked(perRow).forEach { line ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                line.forEach { person ->
                    val color = person.paint()
                    val cards = person.getJSONArray("cards").objects()
                    val action = cards.firstNotNullOfOrNull { it.optJSONObject("act") }
                    val active = person.getBoolean("active")
                    val out = person.getBoolean("out")
                    val shape = RoundedCornerShape(12.dp)
                    val value = person.getString("value")
                    Column(
                        Modifier
                            .weight(1f)
                            .alpha(if (out) 0.55f else 1f)
                            .background(lerp(color, Color(0xFF10261C), 0.62f).copy(alpha = 0.75f), shape)
                            .border(if (action != null || active) 3.dp else 1.5.dp, if (action != null || active) Color(0xFFFFD36B) else color, shape)
                            .clearAndSetSemantics {
                                contentDescription = listOf(person.getString("name"), value, cards.joinToString(", ") { it.cardSays() }).filter(String::isNotEmpty).joinToString(". ")
                                if (action != null) {
                                    role = Role.Button
                                    onClick { send(action); true }
                                }
                            }
                            .then(if (action != null) Modifier.clickable { send(action) } else Modifier)
                            .padding(7.dp),
                        Arrangement.spacedBy(6.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PlayerToken(person.getString("name"), color, 22.dp)
                            Text(
                                person.getString("name"), Modifier.weight(1f).padding(start = 6.dp), maxLines = 1, overflow = TextOverflow.Ellipsis,
                                fontWeight = if (person.getBoolean("me")) FontWeight.Black else FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.labelLarge,
                            )
                            if (value.isNotEmpty()) Text(value, maxLines = 1, style = MaterialTheme.typography.labelLarge)
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth()) {
                            val width = 44.dp
                            val next = if (cards.size > 1) minOf(width + 4.dp, (maxWidth - width) / (cards.size - 1)) else 0.dp
                            Box(Modifier.fillMaxWidth().size(width, width * 1.4f)) {
                                cards.forEachIndexed { index, face ->
                                    key(face.optString("id"), index) { PaperCard(face, width, Modifier.offset(x = next * index).dealt("$step/${face.optString("id")}", face.optBoolean("new"))) }
                                }
                            }
                        }
                    }
                }
                repeat(perRow - line.size) { if (people.size > perRow) Box(Modifier.weight(1f)) }
            }
        }
    }
}

/** La carpeta de un caso: una hoja sujeta con un clip, las pistas pegadas con celo y, al cerrarlo, el sello. */
@Composable
fun CaseFile(block: JSONObject) {
    val manila = Color(0xFFE0B878)
    val density = LocalDensity.current
    val stamp = block.getString("stamp")
    Column(Modifier.fillMaxWidth()) {
        Text(
            block.getString("number"),
            Modifier.padding(start = 14.dp).background(manila, RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)).padding(horizontal = 16.dp, vertical = 5.dp),
            color = Ink, fontWeight = FontWeight.Black, style = MaterialTheme.typography.titleMedium,
        )
        Box(Modifier.fillMaxWidth().shadow(6.dp, RoundedCornerShape(10.dp)).background(Brush.verticalGradient(listOf(manila, Color(0xFFCB9F5C))), RoundedCornerShape(10.dp)).padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)) {
            Column(Modifier.fillMaxWidth().padding(bottom = if (stamp.isEmpty()) 0.dp else 34.dp), Arrangement.spacedBy(8.dp)) {
                Column(Modifier.fillMaxWidth().shadow(2.dp).background(CardPaper).padding(start = 16.dp, end = 16.dp, top = 18.dp, bottom = 14.dp), Arrangement.spacedBy(8.dp)) {
                    Text(block.getString("title"), Modifier.padding(end = 26.dp), color = Ink, fontFamily = Lilita, style = MaterialTheme.typography.headlineMedium)
                    Text(block.getString("text"), color = Color(0xFF2B2440), style = MaterialTheme.typography.bodyLarge)
                    val solution = block.getString("solution")
                    if (solution.isNotEmpty()) {
                        Column(Modifier.fillMaxWidth().border(2.dp, Color(0xFFB3261E), RoundedCornerShape(4.dp)).padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(if (stamp.isEmpty()) "🤫 CONFIDENCIAL. Solo para ti" else "Lo que pasó", color = Color(0xFFB3261E), fontWeight = FontWeight.Black, style = MaterialTheme.typography.labelLarge)
                            Text(solution, color = Ink, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                block.getJSONArray("clues").strings().forEachIndexed { index, clue ->
                    Text(
                        "🔎 $clue",
                        Modifier.fillMaxWidth().padding(horizontal = 6.dp).graphicsTilt(if (index % 2 == 0) -1f else 1f).shadow(2.dp).background(Color(0xFFFFE98A)).padding(10.dp),
                        color = Ink, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            // El clip.
            Canvas(Modifier.align(Alignment.TopEnd).padding(end = 22.dp).offset(y = (-6).dp).size(14.dp, 40.dp)) {
                val steel = Stroke(3.dp.toPx())
                drawRoundRect(Color(0xFF6E7885), Offset(0f, 0f), Size(size.width, size.height), CornerRadius(size.width / 2), style = steel)
                drawRoundRect(Color(0xFF6E7885), Offset(size.width * 0.25f, size.height * 0.2f), Size(size.width * 0.5f, size.height * 0.62f), CornerRadius(size.width / 4), style = steel)
            }
            if (stamp.isNotEmpty()) {
                val ink = if (block.getBoolean("good")) Color(0xFF1E8E5A) else Color(0xFFB3261E)
                Column(
                    Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 2.dp).stamped(stamp).background(CardPaper.copy(alpha = 0.92f), RoundedCornerShape(8.dp)).border(4.dp, ink, RoundedCornerShape(8.dp)).padding(horizontal = 12.dp, vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(stamp, color = ink, fontWeight = FontWeight.Black, fontSize = with(density) { 22.dp.toSp() })
                    val stars = block.getInt("stars")
                    if (stars > 0) Text("⭐".repeat(stars), fontSize = with(density) { 18.dp.toSp() })
                }
            }
        }
    }
}
