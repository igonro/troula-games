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
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Path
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
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.delay

// Los momentos del Modo Esmorga que se llevan toda la atención: una vieira que cambia de manos y los pitidos. En web.html se ven igual.

/** Lo que dura celebrar o lamentar una vieira. */
const val PRIZE_MS = 4_200L

/** Lo que se ve lo que hace el mapa al acabar la ronda. */
const val EVENT_MS = 4_500L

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
    val robbed = note.line == Phrase.STAR_STOLEN && me != null && me in game.sides[note.who.single()].members
    val index = if (robbed) note.who.single() else game.current
    val name = game.sideName(index)
    val title = when {
        robbed -> stringResource(R.string.esmorga_star_gone, name)
        note.line == Phrase.STAR_STOLEN -> stringResource(R.string.esmorga_star_taken, name, game.sideName(note.who.single()))
        else -> stringResource(R.string.esmorga_star_won, name)
    }
    val text = when {
        robbed -> stringResource(R.string.esmorga_star_thief, game.sideName(game.current))
        else -> stringResource(R.string.esmorga_star_count, game.sides[index].stars)
    }
    LaunchedEffect(Unit) { effects.play(if (robbed) Sound.STAR_LOST else Sound.STAR) }
    val time = rememberTime(PRIZE_MS, 1.5f, onEnd)
    val sprites = rememberSprites()
    val avatar = portraitOf(game.names[if (index == game.current) game.active else game.sides[index].members.first()]).avatar
    val person = sprites.avatar(avatar, pose = if (robbed) Pose.STAND else Pose.CHEER)
    val star = sprites.scenery("vieira")
    val witch = sprites.scenery("npc.meiga")
    Column(
        modifier.graphicsLayer { alpha = (time * 5).coerceAtMost(1f) }
            .background(Brush.radialGradient(if (robbed) listOf(Color(0xFF4A1530), Color(0xFF0B0610)) else listOf(Color(0xFF6A4BD0), Color(0xFF1A0F45)))),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Canvas(Modifier.weight(1f).fillMaxWidth()) { if (robbed) drawLoss(person, star, witch, time) else drawPrize(person, star, time) }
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

private fun DrawScope.drawPrize(person: ImageBitmap, star: ImageBitmap, time: Float) {
    val pixel = size.height / 62
    val middle = size.width / 2
    val high = size.height * 0.30f
    val shine = spring(time - 0.45f)
    // Los rayos de luz salen de la vieira y giran despacio.
    val reach = size.width + size.height
    translate(middle, high) {
        rotate(time * 22, Offset.Zero) {
            repeat(12) { i ->
                rotate(i * 30f, Offset.Zero) {
                    val ray = Path().apply { moveTo(0f, 0f); lineTo(reach, -reach * 0.11f); lineTo(reach, reach * 0.11f); close() }
                    drawPath(ray, Brush.radialGradient(listOf(Color(0xFFFFE38A).copy(alpha = 0.75f * shine.coerceIn(0f, 1f)), Color(0x00FFE38A)), Offset.Zero, reach * 0.55f))
                }
            }
        }
        drawCircle(Brush.radialGradient(listOf(Color(0xCCFFFFFF), Color(0x00FFE38A)), Offset.Zero, (pixel * 18 * shine).coerceAtLeast(1f)), (pixel * 18 * shine).coerceAtLeast(1f), Offset.Zero)
    }
    // Se agacha para coger impulso y sube los brazos a la vez que aparece.
    val jump = if (time < 0.5f) 0f else abs(sin((time - 0.5f) * 5f)) * exp(-(time - 0.5f) * 1.6f) * pixel * 6
    val floor = size.height * 0.98f
    drawOval(Color(0x66000000), Offset(middle - pixel * 9, floor - pixel * 2.2f), androidx.compose.ui.geometry.Size(pixel * 18, pixel * 3.4f))
    sprite(person, Offset(middle, floor - jump), pixel)
    if (shine > 0f) sprite(star, Offset(middle, high + star.height * pixel * 0.5f * shine + sin(time * 3f) * pixel), pixel * shine * 1.05f)
    // Chispas que salen disparadas y otras que se quedan alrededor.
    repeat(18) { i ->
        val angle = i * 2.4f
        val age = ((time - 0.45f) * 0.8f + i * 0.13f) % 1f
        if (time < 0.5f) return@repeat
        val far = pixel * (12 + 26 * age)
        val side = pixel * (1.8f - 1.5f * age)
        drawRect(if (i % 3 == 0) Color.White else Color(0xFFFFE38A), Offset(middle + cos(angle) * far - side / 2, high + sin(angle) * far - side / 2), androidx.compose.ui.geometry.Size(side, side), alpha = 1 - age)
    }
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
