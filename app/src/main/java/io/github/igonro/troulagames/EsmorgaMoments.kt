package io.github.igonro.troulagames

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay

// Los momentos del Modo Esmorga que se llevan toda la atención: una vieira que cambia de manos y los pitidos. En web.html se ven igual.

/** Lo que dura celebrar o lamentar una vieira. */
const val PRIZE_MS = 4_200L

/** Lo que se ve lo que hace el mapa al acabar la ronda. Si la Santa Compaña anda mucho, algo más. */
private const val EVENT_MS = 4_500L
fun eventMs(game: Esmorga) = EVENT_MS.coerceAtLeast(((GHOST_DELAY + GHOST_STEP * game.path.size + 0.8f) * 1000).toLong())

/** Lo que tarda en irse un aviso con silbato. */
const val NOTICE_MS = 2_400L

/** Un número que llega a 1 pasándose un poco, como un muelle. */
private fun spring(t: Float) = if (t <= 0f) 0f else 1 - exp(-6 * t) * cos(9 * t)

/** Segundos que lleva a la vista. Al llegar a [lasts], avisa. Sin animaciones, se queda en [still]. */
@Composable
private fun rememberTime(lasts: Long, still: Float, onEnd: () -> Unit): Float {
    var time by remember { mutableFloatStateOf(0f) }
    val end by rememberUpdatedState(onEnd)
    val reduced = LocalReducedMotion.current
    LaunchedEffect(Unit) {
        if (reduced) {
            time = still
            delay(lasts)
        } else {
            val began = withFrameNanos { it }
            while (time < lasts / 1000f) time = withFrameNanos { (it - began) / 1e9f }
        }
        end()
    }
    return time
}

/** Una vieira que cambia de manos, sobre el mapa. [me] es el sitio de quien mira: a quien se la roban no lo celebra. */
@Composable
fun StarMoment(game: Esmorga, me: Int?, effects: Effects, modifier: Modifier, onEnd: () -> Unit) {
    val note = game.notes.last()
    val robbed = note.line == Phrase.STAR_STOLEN && me != null && game.mates(note.who.single()).any { game.sides[it].player == me }
    val index = if (robbed) note.who.single() else game.current
    // Quien la consigue es una persona. Quien la pierde, la bolsa.
    val name = if (robbed) game.sideName(index) else game.personName(index)
    val title = when {
        robbed -> stringResource(R.string.esmorga_star_gone, name)
        note.line == Phrase.STAR_STOLEN -> stringResource(R.string.esmorga_star_taken, name, game.sideName(note.who.single()))
        else -> stringResource(R.string.esmorga_star_won, name)
    }
    val text = when {
        robbed -> stringResource(R.string.esmorga_star_thief, game.personName(game.current))
        else -> stringResource(if (game.teams) R.string.esmorga_star_count_team else R.string.esmorga_star_count, game.sides[index].stars)
    }
    LaunchedEffect(Unit) { effects.play(if (robbed) Sound.STAR_LOST else Sound.STAR) }
    val time = rememberTime(PRIZE_MS, 1.5f, onEnd)
    // Quien la consigue lo celebra en el propio mapa: lo pinta EsmorgaEffects.kt.
    val shown = modifier.graphicsLayer { alpha = (time * 5).coerceAtMost(1f) }
    Column(
        if (robbed) shown.background(Brush.radialGradient(listOf(Color(0xFF4A1530), Color(0xFF0B0610)))) else shown,
        Arrangement.Bottom,
        Alignment.CenterHorizontally,
    ) {
        if (robbed) {
            val sprites = rememberSprites()
            val person = sprites.avatar(portraitOf(if (me != null) game.names[me] else game.personName(index)).avatar)
            val star = sprites.scenery("vieira")
            val witch = sprites.scenery("npc.meiga")
            Canvas(Modifier.weight(1f).fillMaxWidth()) { drawLoss(person, star, witch, time) }
        }
        Column(Modifier.fillMaxWidth().background(Color(0xB3120A2E)).padding(14.dp, 12.dp).semantics { liveRegion = LiveRegionMode.Assertive }, Arrangement.spacedBy(2.dp), Alignment.CenterHorizontally) {
            Text(title, color = if (robbed) Color(0xFFFF9A9A) else Gold, textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge)
            PixelText(text, color = Color.White, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Un dibujo de píxeles con [feet] en el centro de abajo. */
private fun DrawScope.sprite(image: ImageBitmap, feet: Offset, pixel: Float, alpha: Float = 1f, filter: ColorFilter? = null) {
    val shown = IntSize((image.width * pixel).toInt(), (image.height * pixel).toInt())
    drawImage(image, dstOffset = IntOffset((feet.x - shown.width / 2).toInt(), (feet.y - shown.height).toInt()), dstSize = shown, alpha = alpha, colorFilter = filter, filterQuality = FilterQuality.None)
}

private fun DrawScope.drawLoss(person: ImageBitmap, star: ImageBitmap, witch: ImageBitmap, time: Float) {
    val pixel = size.height / 62
    val middle = size.width / 2
    val floor = size.height * 0.98f
    val shake = sin(time * 60f) * exp(-time * 3f) * pixel * 4
    // Lluvia oscura.
    repeat(26) { i ->
        val x = (i * 0.618f % 1f) * size.width
        val y = ((time * (0.7f + i % 5 * 0.12f) + i * 0.37f) % 1f) * size.height
        drawRect(Color(0x55B9A0D0), Offset(x, y), androidx.compose.ui.geometry.Size(pixel * 0.5f, pixel * 5))
    }
    translate(shake, 0f) {
        // La vieira se aleja con la meiga, que se va volando.
        val away = ((time - 0.7f) / 2.6f).coerceIn(0f, 1f)
        val flight = away * away
        val x = middle + size.width * 0.62f * flight
        val y = size.height * 0.36f - size.height * 0.16f * flight + sin(time * 4f) * pixel
        drawCircle(Brush.radialGradient(listOf(Color(0x66C05BFF), Color(0x00C05BFF)), Offset(x + pixel * 12, y), pixel * 26), pixel * 26, Offset(x + pixel * 12, y))
        sprite(witch, Offset(x + pixel * 14, y + pixel * 17), pixel * 0.8f)
        rotate(sin(time * 9f) * 14, Offset(x - pixel * 6, y)) { sprite(star, Offset(x - pixel * 6, y + pixel * 8), pixel * 0.8f) }
        drawOval(Color(0x80000000), Offset(middle - pixel * 9, floor - pixel * 2.2f), androidx.compose.ui.geometry.Size(pixel * 18, pixel * 3.4f))
        // Se queda gris y encogido.
        val grey = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation((1.2f - time).coerceIn(0.15f, 1f)) })
        sprite(person, Offset(middle, floor + pixel * spring(time - 0.6f)), pixel, filter = grey)
    }
}

/** Aviso a toda la mesa con un pitido, sobre el mapa. */
@Composable
fun WhistleNotice(text: String, onEnd: () -> Unit) {
    val time = rememberTime(NOTICE_MS, 1f, onEnd)
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f * (time * 5).coerceAtMost(1f))), Alignment.Center) {
        val scale = spring(time * 1.2f)
        Column(
            Modifier.padding(24.dp).graphicsLayer { scaleX = scale; scaleY = scale; rotationZ = -3f }
                .background(Gold, RoundedCornerShape(24.dp)).padding(24.dp, 18.dp).semantics { liveRegion = LiveRegionMode.Assertive },
            Arrangement.spacedBy(6.dp),
            Alignment.CenterHorizontally,
        ) {
            // El silbato tiembla mientras suena.
            Icon(painterResource(R.drawable.ic_whistle), null, Modifier.size(64.dp).graphicsLayer { rotationZ = sin(time * 2 * PI.toFloat() * 11) * 9 * exp(-time * 1.3f) }, tint = Ink)
            Text(text, color = Ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
        }
    }
}
