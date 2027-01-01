package io.github.igonro.troulagames

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Test

class ZoomTest {
    @Test
    fun keepsFocusAcrossPinchPanAndKeyboardResize() {
        val zoom = Zoom()
        zoom.resize(IntSize(400, 400))
        val focus = Offset(100f, 200f)
        zoom.change(2f, focus)
        assertEquals(focus, zoom.original(focus))
        zoom.change(1f, pan = Offset(20f, 0f))
        assertEquals(focus, zoom.original(Offset(120f, 200f)))
        zoom.resize(IntSize(200, 200))
        assertEquals(focus / 2f, zoom.original(Offset(60f, 100f)))
        zoom.change(10f)
        assertEquals(4f, zoom.scale)
        zoom.change(.1f)
        assertEquals(Offset.Zero, zoom.offset)
        assertEquals(1f, zoom.scale)
    }
}
