package io.github.igonro.troulagames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.json.JSONObject

// Los tableros: el mar de ¡Tocado! y la pista de ¡A la carrera!. En el navegador los pinta igual web.html.

private val Rail = Color(0xFFE6F2FB)

/** El mar visto desde arriba, con sus coordenadas, los barcos, los impactos y las salpicaduras. */
@Composable
fun Sea(block: JSONObject, send: (JSONObject) -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    val count = block.getInt("size")
    val cells = block.getJSONArray("cells").objects()
    val boats = block.getJSONArray("boats").objects().map { Boat(it.getJSONArray("cells").ints(), it.getBoolean("sunk")) }
    val latest = block.getInt("latest")
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val fresh = remember(latest, cells.count { it.has("mark") }) { latest >= 0 && !reduced && seen.first("shot:$latest:${cells.count { it.has("mark") }}") }
    val splash = remember(latest, fresh) { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(latest, fresh) { splash.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
    BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        val edge = 18.dp
        val side = minOf(maxWidth, rememberFill(250.dp, 520.dp))
        val cell = (side - edge) / count
        Box(Modifier.size(side)) {
            for (at in 0 until count) {
                Label("${at + 1}", Modifier.offset(edge + cell * at, 0.dp).size(cell, edge))
                Label("${'A' + at}", Modifier.offset(0.dp, edge + cell * at).size(edge, cell))
            }
            Box(Modifier.offset(edge, edge).size(side - edge).shadow(6.dp, RoundedCornerShape(10.dp)).clip(RoundedCornerShape(10.dp))) {
                Canvas(Modifier.fillMaxSize()) {
                    val unit = size.width / count
                    water(count)
                    boats.forEach { boat(it, count, unit) }
                    cells.forEachIndexed { index, it ->
                        val center = Offset((index % count + 0.5f) * unit, (index / count + 0.5f) * unit)
                        val open = if (index == latest) splash.value else 1f
                        when (it.optString("mark")) {
                            Mark.RIGHT.name -> miss(center, unit, open, index == latest)
                            Mark.WRONG.name -> if (boats.any { boat -> boat.sunk && index in boat.cells }) flame(center, unit) else burst(center, unit, open)
                        }
                    }
                }
                Column {
                    cells.chunked(count).forEach { line ->
                        Row {
                            line.forEach { it ->
                                val action = it.optJSONObject("act")
                                Box(
                                    Modifier.size(cell).clearAndSetSemantics {
                                        contentDescription = it.optString("says")
                                        if (action != null) {
                                            role = Role.Button
                                            onClick { send(action); true }
                                        }
                                    }.then(if (action != null) Modifier.clickable { send(action) } else Modifier),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
    val fleet = block.getJSONArray("fleet").objects()
    if (fleet.isNotEmpty()) {
        val afloat = fleet.filter { !it.getBoolean("sunk") }.map { it.getInt("size") }
        Row(
            Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "${block.getString("label")}: ${if (afloat.isEmpty()) "ninguno" else "de " + afloat.joinToString(", ") + " casillas"}" },
            Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            Alignment.CenterVertically,
        ) {
            Text(block.getString("label"), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
            fleet.forEach {
                val size = it.getInt("size")
                val sunk = it.getBoolean("sunk")
                Canvas(Modifier.size(15.dp * size, 17.dp)) {
                    hull(Size(this.size.width, this.size.height), size, sunk)
                    if (sunk) drawLine(Color(0xFFFF6B5E), Offset(0f, this.size.height), Offset(this.size.width, 0f), 3.dp.toPx())
                }
            }
        }
    }
}

@Composable
private fun Label(text: String, modifier: Modifier) = Box(modifier.clearAndSetSemantics {}, Alignment.Center) {
    Text(text, color = Rail, fontWeight = FontWeight.Bold, fontSize = with(LocalDensity.current) { 12.dp.toSp() }, lineHeight = with(LocalDensity.current) { 14.dp.toSp() })
}

private fun DrawScope.water(count: Int) {
    drawRect(Brush.linearGradient(listOf(Color(0xFF4FA6DC), Color(0xFF2B7BB8), Color(0xFF1F639B))))
    val unit = size.width / count
    val stroke = Stroke(unit * 0.045f)
    // Olas sueltas, siempre en el mismo sitio.
    for (row in 0 until count) for (column in 0 until count) {
        if ((row * 5 + column * 3) % 4 != 0) continue
        val x = column * unit + unit * (0.2f + (row % 3) * 0.12f)
        val y = row * unit + unit * (0.35f + (column % 3) * 0.14f)
        drawPath(Path().apply { moveTo(x, y); quadraticTo(x + unit * 0.13f, y - unit * 0.13f, x + unit * 0.26f, y); quadraticTo(x + unit * 0.39f, y + unit * 0.13f, x + unit * 0.52f, y) }, Color.White.copy(alpha = 0.22f), style = stroke)
    }
    for (at in 1 until count) {
        drawLine(Color.White.copy(alpha = 0.28f), Offset(at * unit, 0f), Offset(at * unit, size.height), 1.dp.toPx())
        drawLine(Color.White.copy(alpha = 0.28f), Offset(0f, at * unit), Offset(size.width, at * unit), 1.dp.toPx())
    }
}

private fun DrawScope.boat(boat: Boat, count: Int, unit: Float) {
    val first = boat.cells.min()
    val across = boat.cells.size == 1 || boat.cells.max() - first < count
    withTransform({
        translate((first % count) * unit, (first / count) * unit)
        // Los que están de pie, con la proa hacia arriba.
        if (!across) {
            translate(0f, unit * boat.cells.size)
            rotate(-90f, Offset.Zero)
        }
    }) { hull(Size(unit * boat.cells.size, unit), boat.cells.size, boat.sunk) }
}

/** Un barco de lado a lado de [area]: popa a la izquierda, proa a la derecha, cubierta, torretas y puente. */
private fun DrawScope.hull(area: Size, cells: Int, sunk: Boolean) {
    val h = area.height
    val w = area.width
    fun shape(inset: Float) = Path().apply {
        moveTo(h * 0.16f + inset, h * 0.2f + inset)
        lineTo(w - h * 0.62f, h * 0.18f + inset)
        quadraticTo(w - h * 0.24f, h * 0.24f + inset, w - h * 0.05f - inset * 1.6f, h * 0.5f)
        quadraticTo(w - h * 0.24f, h * 0.76f - inset, w - h * 0.62f, h * 0.82f - inset)
        lineTo(h * 0.16f + inset, h * 0.8f - inset)
        quadraticTo(h * 0.04f + inset, h * 0.5f, h * 0.16f + inset, h * 0.2f + inset)
        close()
    }
    val paint = if (sunk) Color(0xFF3E4450) else Color(0xFF8C96A8)
    withTransform({ translate(0f, h * 0.05f) }) { drawPath(shape(0f), Color.Black.copy(alpha = 0.25f)) }
    drawPath(shape(0f), lerp(paint, Color.Black, 0.35f))
    drawPath(shape(h * 0.07f), Brush.verticalGradient(listOf(lerp(paint, Color.White, 0.35f), paint), 0f, h))
    // El puente en medio y una torreta con su cañón en las demás casillas.
    val bridge = cells / 2
    repeat(cells) { index ->
        val x = (index + if (index == cells - 1) 0.3f else 0.5f) * h
        if (index == bridge && cells > 1 && index != cells - 1 || cells == 2 && index == 0) {
            drawRoundRect(lerp(paint, Color.White, 0.6f), Offset(x - h * 0.24f, h * 0.34f), Size(h * 0.48f, h * 0.32f), CornerRadius(h * 0.06f))
            drawCircle(lerp(paint, Color.Black, 0.45f), h * 0.09f, Offset(x, h * 0.5f))
        } else {
            drawLine(lerp(paint, Color.Black, 0.5f), Offset(x, h * 0.5f), Offset(x + h * 0.34f, h * 0.5f), h * 0.07f)
            drawCircle(lerp(paint, Color.Black, 0.3f), h * 0.14f, Offset(x, h * 0.5f))
        }
    }
}

/** Un disparo al agua: ondas que se abren. */
private fun DrawScope.miss(center: Offset, unit: Float, open: Float, latest: Boolean) {
    val color = Color.White.copy(alpha = if (latest) 1f else 0.7f)
    drawCircle(color, unit * 0.09f, center)
    drawCircle(color, unit * 0.24f * open, center, style = Stroke(unit * 0.05f))
    if (latest) drawCircle(Color(0xFFFFD36B), unit * 0.4f * open, center, style = Stroke(unit * 0.07f))
}

/** Un disparo que ha dado en un barco. */
private fun DrawScope.burst(center: Offset, unit: Float, open: Float) {
    fun star(points: Int, outer: Float, inner: Float, color: Color) {
        val path = Path()
        repeat(points * 2) { index ->
            val angle = PI * index / points - PI / 2
            val radius = (if (index % 2 == 0) outer else inner) * unit * open
            val point = center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius
            if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        drawPath(path, color)
    }
    star(9, 0.46f, 0.27f, Color(0xFFD9433B))
    star(9, 0.33f, 0.19f, Color(0xFFFF9A3D))
    star(8, 0.19f, 0.11f, Color(0xFFFFE27A))
}

/** El fuego de un barco hundido. */
private fun DrawScope.flame(center: Offset, unit: Float) {
    fun tongue(scale: Float, color: Color) = drawPath(
        Path().apply {
            val w = unit * 0.28f * scale
            val bottom = center.y + unit * 0.34f
            moveTo(center.x, bottom - unit * 0.74f * scale)
            cubicTo(center.x + w * 1.5f, bottom - unit * 0.36f * scale, center.x + w, bottom, center.x, bottom)
            cubicTo(center.x - w, bottom, center.x - w * 1.5f, bottom - unit * 0.3f * scale, center.x, bottom - unit * 0.74f * scale)
        },
        color,
    )
    drawCircle(Color(0x66222222), unit * 0.4f, center)
    tongue(1f, Color(0xFFE5432E))
    tongue(0.68f, Color(0xFFFF9A3D))
    tongue(0.36f, Color(0xFFFFE27A))
}

private const val STRAIGHT = 8

/**
 * La pista: sale por arriba a la izquierda, da la vuelta a la derecha y llega a la meta, abajo a la izquierda. Los animales van
 * encima de su casilla, unos sobre otros, y corren hasta la siguiente. Debajo, cómo van y qué dados faltan por salir.
 */
@Composable
fun Race(block: JSONObject) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
    val racers = block.getJSONArray("racers").objects()
    val squares = block.getJSONArray("squares").let { list -> List(list.length()) { list.getJSONArray(it).ints() } }
    val order = block.getJSONArray("order").ints()
    val rolls = block.getJSONArray("rolls").ints()
    val reduced = LocalReducedMotion.current
    fun name(racer: Int) = racers[racer].optString("says")
    val says = squares.mapIndexed { square, stack -> square to stack }.filter { it.second.isNotEmpty() }
        .joinToString(". ") { (square, stack) -> (if (square == squares.lastIndex) "En la meta: " else "Casilla ${square + 1}: ") + stack.joinToString(", encima ", transform = ::name) }
    BoxWithConstraints(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = says }) {
        val step = maxWidth / (STRAIGHT + 1.35f)
        val band = 38.dp
        val row = 94.dp
        val left = step * 1.05f
        val token = minOf(step * 1.04f, 40.dp)
        Box(Modifier.fillMaxWidth().height(row * 2 + 6.dp).shadow(4.dp, RoundedCornerShape(18.dp)).clip(RoundedCornerShape(18.dp))) {
            Canvas(Modifier.fillMaxSize()) { circuit(step.toPx(), left.toPx(), band.toPx(), row.toPx()) }
            val ink = Color(0xFF6B4A22)
            repeat(STRAIGHT * 2) { square ->
                val lane = square / STRAIGHT
                val column = if (lane == 0) square else STRAIGHT * 2 - 1 - square
                Text(
                    "${square + 1}",
                    Modifier.offset(left + step * column, row * (lane + 1) - 16.dp).width(step),
                    color = ink, fontWeight = FontWeight.Black, textAlign = TextAlign.Center,
                    fontSize = with(LocalDensity.current) { 11.dp.toSp() }, lineHeight = with(LocalDensity.current) { 12.dp.toSp() },
                )
            }
            racers.indices.forEach { racer ->
                key(racer) {
                    val square = squares.indexOfFirst { racer in it }.coerceAtLeast(0)
                    val stack = squares[square]
                    val level = stack.indexOf(racer)
                    val lane = minOf(square / STRAIGHT, 1)
                    val column = if (lane == 0) square.toFloat() else STRAIGHT * 2f - 1 - square
                    // Los montones altos se aprietan para no salirse.
                    val rise = if (stack.size > 1) minOf(token * 0.62f, (row - band * 0.5f - token) / (stack.size - 1)) else 0.dp
                    val x by animateDpAsState(left + step * column + (step - token) / 2, if (reduced) tween(0) else tween(700), label = "x")
                    val y by animateDpAsState(row * (lane + 1) - 17.dp - token - rise * level, if (reduced) tween(0) else tween(700), label = "y")
                    val color = Color(racers[racer].getString("color").toColorInt())
                    Box(
                        Modifier.offset(x, y).size(token).shadow(3.dp, CircleShape)
                            .background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.35f), color)), CircleShape).border(1.5.dp, Ink, CircleShape),
                        Alignment.Center,
                    ) {
                        // En la recta de ida miran hacia la derecha.
                        Text(racers[racer].getString("text"), Modifier.scale(if (lane == 0) -1f else 1f, 1f), fontSize = with(LocalDensity.current) { (token * 0.62f).toSp() })
                    }
                }
            }
        }
    }
    val left = rolls.indices.filter { rolls[it] == 0 }
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "Van así: ${order.joinToString(", ", transform = ::name)}. ${if (left.isEmpty()) "Han tirado todos." else "Falta el dado de ${left.joinToString(", ", transform = ::name)}."}" },
        Arrangement.SpaceBetween,
        Alignment.CenterVertically,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            order.forEachIndexed { place, racer -> Text((if (place == 0) "🥇" else "") + racers[racer].getString("text"), fontSize = with(LocalDensity.current) { (if (place == 0) 26.dp else 20.dp).toSp() }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            // Los dados que ya han salido, con su número; los que faltan, tapados.
            rolls.forEachIndexed { racer, roll ->
                Die(roll, 28.dp, Color(racers[racer].getString("color").toColorInt()).let { if (roll == 0) it else lerp(it, Color(0xFF3A5A3A), 0.55f) })
            }
        }
    }
}

/** Hierba, tierra, vallas y la bandera de meta. */
private fun DrawScope.circuit(step: Float, left: Float, band: Float, row: Float) {
    drawRect(Brush.verticalGradient(listOf(Color(0xFF7CC46A), Color(0xFF4E9A4C))))
    repeat(26) { index ->
        val x = (index * 73 % 100) / 100f * size.width
        val y = (index * 41 % 97) / 97f * size.height
        drawCircle(if (index % 5 == 0) Color(0xFFFFF3C4) else Color(0x3324572E), if (index % 5 == 0) 2.dp.toPx() else 4.dp.toPx(), Offset(x, y))
    }
    val right = left + step * STRAIGHT
    val top = row - band / 2 - 2.dp.toPx()
    val low = row * 2 - band / 2 - 2.dp.toPx()
    val path = Path().apply {
        moveTo(left - step * 0.2f, top)
        lineTo(right - step * 0.4f, top)
        cubicTo(right + step * 0.9f, top, right + step * 0.9f, low, right - step * 0.4f, low)
        lineTo(0f, low)
    }
    drawPath(path, Color(0xFFFFFDF5), style = Stroke(band + 5.dp.toPx()))
    drawPath(path, Color(0xFFD9A867), style = Stroke(band))
    listOf(top, low).forEach { y ->
        for (at in 0..STRAIGHT) drawLine(Color(0x88FFFFFF), Offset(left + step * at, y - band / 2), Offset(left + step * at, y + band / 2), 1.5.dp.toPx())
    }
    // La meta, a cuadros.
    val square = band / 5
    for (line in 0 until 5) for (column in 0 until 2) {
        drawRect(if ((line + column) % 2 == 0) Color.White else Ink, Offset(left - square * (2 - column), low - band / 2 + square * line), Size(square, square))
    }
    val pole = Offset(left - square, low - band / 2)
    drawLine(Color(0xFF5A3A22), pole, pole - Offset(0f, 34.dp.toPx()), 3.dp.toPx())
    val flag = 6.dp.toPx()
    for (line in 0 until 3) for (column in 0 until 4) {
        drawRect(if ((line + column) % 2 == 0) Color.White else Ink, Offset(pole.x - flag * (column + 1), pole.y - 34.dp.toPx() + flag * line), Size(flag, flag))
    }
}

/** El bombo del bingo, con las bolas dentro. Da una vuelta cada vez que cambia [turn]. */
@Composable
fun Drum(turn: Int, height: Dp) {
    val reduced = LocalReducedMotion.current
    val spin = remember { Animatable(0f) }
    LaunchedEffect(turn) { if (!reduced && turn > 0) { spin.snapTo(0f); spin.animateTo(360f, tween(900, easing = FastOutSlowInEasing)) } }
    Canvas(Modifier.size(height * 1.06f, height).clearAndSetSemantics {}) {
        val r = size.height * 0.4f
        val c = Offset(size.width * 0.5f, r + 2.dp.toPx())
        val gold = Color(0xFFE8B94A)
        val stroke = 3.dp.toPx()
        // Las patas y la manivela.
        listOf(-1, 1).forEach { drawLine(Color(0xFF7A4B26), Offset(c.x + it * r * 0.25f, c.y), Offset(c.x + it * r * 0.95f, size.height), stroke * 2) }
        drawLine(Color(0xFF7A4B26), Offset(c.x - r * 1.15f, size.height - stroke), Offset(c.x + r * 1.15f, size.height - stroke), stroke * 2)
        drawCircle(Color(0x55FFFFFF), r, c)
        withTransform({ rotate(spin.value, c) }) {
            val balls = listOf(Color(0xFFFFCB3D), Color(0xFFFF7D6E), Color(0xFF3FD3A5), Color(0xFF63BDFF), Color(0xFFB59BFF), Color(0xFFFF94CB))
            listOf(-0.52f to 0.42f, -0.22f to 0.62f, 0.12f to 0.66f, 0.45f to 0.5f, -0.36f to 0.12f, 0f to 0.3f, 0.34f to 0.16f, 0.62f to 0.14f, -0.64f to 0.06f, -0.12f to -0.06f).forEachIndexed { index, (x, y) ->
                val at = Offset(c.x + x * r, c.y + y * r)
                drawCircle(Ink, r * 0.19f, at)
                drawCircle(balls[index % balls.size], r * 0.17f, at)
                drawCircle(Color.White, r * 0.09f, at)
            }
            // La jaula.
            listOf(1f, 0.55f).forEach { drawOval(gold, Offset(c.x - r * it, c.y - r), Size(r * 2 * it, r * 2), style = Stroke(stroke * 0.7f)) }
            drawLine(gold, Offset(c.x, c.y - r), Offset(c.x, c.y + r), stroke * 0.7f)
            listOf(-0.5f, 0f, 0.5f).forEach { val half = r * kotlin.math.sqrt(1 - it * it); drawLine(gold, Offset(c.x - half, c.y + it * r), Offset(c.x + half, c.y + it * r), stroke * 0.7f) }
        }
        drawCircle(Color(0xFF8A6420), stroke * 1.6f, c)
    }
}
