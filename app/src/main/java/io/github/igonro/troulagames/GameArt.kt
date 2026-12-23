package io.github.igonro.troulagames

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Color del texto sobre [gameBackground]. */
val Game.onBackground get() = if (this == Game.ESMORGA) Color.White else Ink

/** Fondo de las tarjetas y las fichas. El Modo Esmorga lleva confeti, menos en las zonas que indica [clear], donde se lee algo. */
fun Modifier.gameBackground(game: Game, clear: Density.(Size) -> List<Rect>) =
    if (game == Game.ESMORGA) confetti(clear) else background(game.color)

/** El dado del Modo Esmorga tiene sus propios colores. Los demás dibujos se tiñen. */
@Composable
fun GameIcon(@DrawableRes icon: Int, modifier: Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(icon), null, modifier, if (icon == R.drawable.game_esmorga) Color.Unspecified else tint)

/** El fondo del Modo Esmorga es oscuro en los dos temas, así que la hora y la batería van en blanco. */
@Composable
fun LightStatusIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}

private val ConfettiColors = listOf(0xFFFF7D6E, 0xFFFFCB3D, 0xFF3FD3A5, 0xFF63BDFF, 0xFFB59BFF, 0xFFFF94CB).map(::Color)

/** Se calcula una sola vez por tamaño y se pinta con dos trazos por color. */
private fun Modifier.confetti(clear: Density.(Size) -> List<Rect>) = drawWithCache {
    val sky = Brush.linearGradient(0f to Color(0xFF110730), 0.5f to Color(0xFF24145C), 1f to Color(0xFF5335CC), end = Offset(size.width, size.height * 0.4f))
    val solid = ConfettiColors.map { Path() }
    val curly = ConfettiColors.map { Path() }
    // Siempre el mismo reparto, para que no cambie al volver a la pantalla.
    val random = Random(7)
    val empty = clear(size)
    val cell = 19.dp.toPx()
    for (row in 0..(size.height / cell).toInt()) for (column in 0..(size.width / cell).toInt()) {
        val center = Offset((column + random.nextFloat()) * cell, (row + random.nextFloat()) * cell)
        val color = random.nextInt(ConfettiColors.size)
        val angle = random.nextFloat() * 6.28f
        val kind = random.nextInt(4)
        if (empty.any { it.contains(center) }) continue

        /** Punto del papelito, girado. */
        fun point(x: Float, y: Float) = center + Offset(x * cos(angle) - y * sin(angle), x * sin(angle) + y * cos(angle)) * density
        when (kind) {
            0 -> solid[color].addOval(Rect(center, 2.6.dp.toPx()))
            1 -> (0..12).forEach { step ->
                val (x, y) = point(step * 1.4f - 8f, sin(step * 1.1f) * 2.6f)
                if (step == 0) curly[color].moveTo(x, y) else curly[color].lineTo(x, y)
            }
            else -> {
                listOf(point(-4f, -2f), point(4f, -2f), point(4f, 2f), point(-4f, 2f)).forEachIndexed { corner, (x, y) ->
                    if (corner == 0) solid[color].moveTo(x, y) else solid[color].lineTo(x, y)
                }
                solid[color].close()
            }
        }
    }
    val stroke = Stroke(2.2.dp.toPx(), cap = StrokeCap.Round)
    onDrawBehind {
        drawRect(sky)
        ConfettiColors.forEachIndexed { index, color ->
            drawPath(solid[index], color)
            drawPath(curly[index], color, style = stroke)
        }
    }
}
