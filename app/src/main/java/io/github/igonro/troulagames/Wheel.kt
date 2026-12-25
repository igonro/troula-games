package io.github.igonro.troulagames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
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
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Lo que tarda en frenar, algo menos que lo que espera la partida para enseñar el resultado. */
private const val TURN_MS = 2750
private val Braking = CubicBezierEasing(0.1f, 0.7f, 0.25f, 1f)
private val Rim = Color(0xFF3A2A12)
private val Peg = Color(0xFFFFE7A3)

/** Ángulo de la ruleta parada en [slot]: el centro del gajo bajo el puntero, algo movido según el giro para que no sea siempre igual. */
fun wheelRest(slot: Int, count: Int, spin: Int): Float {
    val sweep = 360f / count
    val nudge = ((spin * 7919 % 100) / 100f - 0.5f) * sweep * 0.6f
    return -(slot + 0.5f) * sweep + nudge
}

/** Ruleta de la suerte. Cada giro nuevo da unas vueltas frenando poco a poco, con el clic de las clavijas, y se para en su gajo. */
@Composable
fun SpinWheel(block: JSONObject, effects: Effects, send: (JSONObject) -> Unit) = BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
    val slots = block.getJSONArray("slots").objects()
    val count = slots.size
    val sweep = 360f / count
    val spin = block.getInt("spin")
    val rest = wheelRest(block.getInt("at"), count, spin)
    val action = block.optJSONObject("act")
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val diameter = rememberFill(130.dp, minOf(maxWidth * 0.94f, 440.dp))
    // Al girar hay más sitio y crece: poco a poco, sin volver a colocar la pantalla en cada fotograma.
    val scale = remember(diameter) { Animatable(if (reduced || seen.wheelSize == 0.dp) 1f else seen.wheelSize / diameter) }
    LaunchedEffect(diameter) {
        seen.wheelSize = diameter
        scale.animateTo(1f, tween(300))
    }
    val turning = remember(spin) { !reduced && spin > 0 && seen.first("wheel:$spin") }
    val angle = remember(spin) { Animatable(if (turning && !seen.wheel.isNaN()) seen.wheel else rest) }
    LaunchedEffect(spin) {
        if (turning) {
            var target = rest
            while (target < angle.value + 1080f) target += 360f
            angle.animateTo(target, tween(TURN_MS, easing = Braking))
        } else {
            angle.snapTo(rest)
        }
        seen.wheel = angle.value
    }
    // Clic de cada clavija al pasar por el puntero, sin saturar cuando va muy rápido.
    LaunchedEffect(spin) {
        var last = 0L
        snapshotFlow { floor(angle.value / sweep).toInt() }.collect {
            val now = android.os.SystemClock.uptimeMillis()
            if (angle.isRunning && now - last > 70) {
                effects.peg()
                last = now
            }
        }
    }
    val scope = rememberCoroutineScope()
    var sent by remember(spin) { mutableStateOf(false) }
    val go = {
        if (action != null && !sent) {
            sent = true
            send(action)
            // Un empujoncito mientras llega el giro de verdad.
            if (!reduced) scope.launch { angle.animateTo(angle.value + 40f, tween(400)) }
        }
    }
    val says = block.optString("says")
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    Box(
        Modifier
            // La flecha asoma por arriba.
            .padding(top = 12.dp)
            .size(diameter)
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clearAndSetSemantics {
                contentDescription = says
                if (action != null) {
                    role = Role.Button
                    onClick("Girar la ruleta") { go(); true }
                }
            }
            .then(
                if (action == null) Modifier else Modifier
                    .clickable(onClick = go)
                    .pointerInput(action) {
                        var dragged = 0f
                        detectDragGestures(onDragStart = { dragged = 0f }, onDragEnd = { if (dragged > 60f) go() }) { change, drag ->
                            change.consume()
                            dragged += abs(drag.x) + abs(drag.y)
                        }
                    },
            ),
        Alignment.Center,
    ) {
        // Los gajos se pintan una vez; al girar solo cambia el ángulo de la capa.
        Canvas(
            Modifier
                .fillMaxSize()
                .shadow(10.dp, CircleShape)
                .graphicsLayer { rotationZ = angle.value }
                .drawWithCache {
                    val radius = size.minDimension / 2
                    val center = Offset(size.width / 2, size.height / 2)
                    val labels = slots.map { slot ->
                        val color = Color(slot.getString("color").toColorInt())
                        val text = slot.getString("text")
                        val ink = if (color.luminance() < 0.35f) Color.White else Ink
                        val room = radius * 0.6f
                        val chord = radius * 0.62f * Math.toRadians(sweep.toDouble()).toFloat()
                        val font = with(density) { minOf(chord * 0.62f, room / (text.length * 0.62f)).toSp() }
                        measurer.measure(text, TextStyle(color = if (slot.optBoolean("dim")) ink.copy(alpha = 0.35f) else ink, fontSize = font, fontWeight = FontWeight.Black, letterSpacing = 0.sp))
                    }
                    onDrawBehind {
                        drawCircle(Rim, radius, center)
                        val inner = radius * 0.94f
                        slots.forEachIndexed { index, slot ->
                            val color = Color(slot.getString("color").toColorInt())
                            val fill = if (slot.optBoolean("dim")) lerp(color, Color(0xFF8A8A8A), 0.7f) else color
                            drawArc(fill, -90f + index * sweep, sweep, true, Offset(center.x - inner, center.y - inner), Size(inner * 2, inner * 2))
                        }
                        slots.indices.forEach { index ->
                            rotate((index + 0.5f) * sweep, center) {
                                val text = labels[index]
                                val middle = Offset(center.x, center.y - radius * 0.6f)
                                rotate(90f, middle) { drawText(text, topLeft = Offset(middle.x - text.size.width / 2f, middle.y - text.size.height / 2f)) }
                            }
                            rotate(index * sweep, center) {
                                drawLine(Rim.copy(alpha = 0.35f), center, Offset(center.x, center.y - inner), 1.5.dp.toPx())
                                drawCircle(Peg, radius * 0.035f, Offset(center.x, center.y - radius * 0.97f))
                                drawCircle(Rim, radius * 0.035f, Offset(center.x, center.y - radius * 0.97f), style = Stroke(1.dp.toPx()))
                            }
                        }
                    }
                },
        ) {}
        // El buje: si se puede girar, lo dice.
        Box(
            Modifier
                .size(diameter * 0.26f)
                .background(Brush.radialGradient(listOf(Color(0xFFFFF1C2), Color(0xFFE0B04A))), CircleShape)
                .border(3.dp, Rim, CircleShape),
            Alignment.Center,
        ) {
            if (action != null && !sent) Text("¡Gira!", color = Ink, fontWeight = FontWeight.Black, fontSize = with(density) { (diameter * 0.065f).toSp() })
        }
        // El puntero, arriba, se mueve un poco al tocar cada clavija.
        Canvas(
            Modifier
                .size(diameter * 0.14f, diameter * 0.16f)
                .align(Alignment.TopCenter)
                .graphicsLayer {
                    translationY = -diameter.toPx() * 0.05f
                    val phase = ((angle.value % sweep) + sweep) % sweep / sweep
                    rotationZ = if (angle.isRunning && phase < 0.3f) -18f * (1 - phase / 0.3f) else 0f
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.2f)
                },
        ) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2, size.height)
                close()
            }
            drawPath(path, Color(0xFFE53935))
            drawPath(path, Rim, style = Stroke(2.dp.toPx()))
        }
    }
}
