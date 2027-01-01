package io.github.igonro.troulagames

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.center
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize

/** Desplazamiento en píxeles desde el centro. Al pellizcar, el punto entre los dedos se queda en su sitio. */
internal class Zoom {
    var scale by mutableFloatStateOf(1f)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var moving by mutableStateOf(false)
    var bounds = IntSize.Zero
        private set

    fun resize(size: IntSize) {
        if (bounds != size) {
            if (bounds.width > 0 && bounds.height > 0) {
                offset = Offset(offset.x * size.width / bounds.width, offset.y * size.height / bounds.height)
            }
            bounds = size
        }
    }

    fun reset() {
        scale = 1f
        offset = Offset.Zero
        moving = false
    }

    fun change(factor: Float, focus: Offset = bounds.toSize().center, pan: Offset = Offset.Zero) {
        val center = bounds.toSize().center
        val next = (scale * factor).coerceIn(1f, 4f)
        val shift = (focus - center) * (1 - next / scale) + offset * (next / scale) + pan
        val limit = center * (next - 1)
        offset = Offset(shift.x.coerceIn(-limit.x, limit.x), shift.y.coerceIn(-limit.y, limit.y))
        scale = next
        if (scale == 1f) moving = false
    }

    fun original(position: Offset): Offset {
        val center = bounds.toSize().center
        return center + (position - center - offset) / scale
    }
}

internal fun Modifier.mapTaps(zoom: Zoom) = pointerInput(zoom) {
    detectTapGestures { point ->
        zoom.change(2f, point, size.toSize().center - point)
    }
}

internal fun Modifier.explore(zoom: Zoom) = onSizeChanged(zoom::resize).pointerInput(zoom) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var moved = Offset.Zero
        var moving = false
        do {
            val event = awaitPointerEvent()
            if (event.changes.any { it.isConsumed }) break
            val fingers = event.changes.count { it.pressed }
            // Sin ampliar, un dedo desliza la pantalla y no la hoja.
            if (fingers > 1 || zoom.scale > 1f) {
                moved += event.calculatePan()
                if (fingers > 1 || moved.getDistance() > viewConfiguration.touchSlop) moving = true
                if (moving) {
                    val focus = event.calculateCentroid(useCurrent = false)
                    if (focus != Offset.Unspecified) zoom.change(event.calculateZoom(), focus, event.calculatePan())
                    event.changes.forEach { it.consume() }
                }
            }
        } while (event.changes.any { it.pressed })
    }
}

@Composable
internal fun ZoomControls(zoom: Zoom, modifier: Modifier = Modifier, drawing: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        fun label(text: String) = Modifier.semantics { contentDescription = text }
        SmallButton({ zoom.change(1 / 1.5f) }, label("Alejar"), enabled = zoom.scale > 1f) { Text("−", fontSize = 17.sp) }
        SmallButton(zoom::reset, label("Ver todo")) { Text("1×", fontSize = 15.sp) }
        SmallButton({ zoom.change(1.5f) }, label("Acercar"), enabled = zoom.scale < 4f) { Text("+", fontSize = 17.sp) }
        if (drawing && zoom.scale > 1f) SmallButton({ zoom.moving = !zoom.moving }) { Text(if (zoom.moving) "Dibujar" else "Mover", fontSize = 14.sp) }
    }
}
