package io.github.igonro.troulagames

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** La aldea del inicio: el sol y la luna van pasando, las sombras los siguen y cada uno cruza a su hora. */

/** Una hora del día: la luz que llega a todas partes, la del sol o la luna y el cielo, de arriba abajo. */
private class Moment(val hour: Float, vararg val colors: Long) {
    constructor(hour: Float, colors: List<Color>) : this(hour, *colors.map { it.toArgb().toLong() and 0xFFFFFFFF }.toLongArray())
}

private val Moments = listOf(
    Moment(0f, 0xFF3A4078, 0xFF343E74, 0xFF120C30, 0xFF1B1548, 0xFF2A2060, 0xFF3A2C74, 0xFF4C3A84),
    Moment(5.5f, 0xFF44487E, 0xFF343E74, 0xFF1A1446, 0xFF2C2262, 0xFF4A3078, 0xFF74448A, 0xFFA05C90),
    Moment(7f, 0xFF8C7EA4, 0xFFFFB080, 0xFF3E4490, 0xFF7466B0, 0xFFC084B0, 0xFFF4A48E, 0xFFFFD69A),
    Moment(8.5f, 0xFF8E90A4, 0xFFFFCE9A, 0xFF5A9ADA, 0xFF84BCE8, 0xFFAED4EE, 0xFFDCE4DC, 0xFFFFE8B4),
    Moment(11f, 0xFF8E9AB0, 0xFFFFF0C8, 0xFF4A9EE4, 0xFF6CB6EE, 0xFF92CCF4, 0xFFB8E0F8, 0xFFDCF0FA),
    Moment(15.5f, 0xFF8E9AB0, 0xFFFFF0C8, 0xFF4A9EE4, 0xFF6CB6EE, 0xFF92CCF4, 0xFFB8E0F8, 0xFFDCF0FA),
    Moment(18f, 0xFF9690A2, 0xFFFFD490, 0xFF5AA0D8, 0xFF8CBCDC, 0xFFC4D2CC, 0xFFF2DCA8, 0xFFFFD084),
    Moment(20f, 0xFF9474A0, 0xFFFFA860, 0xFF4C4694, 0xFF94589C, 0xFFDC6C74, 0xFFFF9458, 0xFFFFC868),
    Moment(21.5f, 0xFF544C88, 0xFF4A3E74, 0xFF221A58, 0xFF40296E, 0xFF743A80, 0xFFA84E80, 0xFFD8706E),
    Moment(23f, 0xFF3D427A, 0xFF343E74, 0xFF140E36, 0xFF1E184E, 0xFF2E2264, 0xFF442E78, 0xFF5A3E88),
    Moment(24f, 0xFF3A4078, 0xFF343E74, 0xFF120C30, 0xFF1B1548, 0xFF2A2060, 0xFF3A2C74, 0xFF4C3A84),
)

private fun colorsAt(hour: Float): List<Color> {
    val next = Moments.indexOfFirst { it.hour > hour }.coerceAtLeast(1)
    val a = Moments[next - 1]
    val b = Moments[next]
    return a.colors.indices.map { lerp(Color(a.colors[it]), Color(b.colors[it]), (hour - a.hour) / (b.hour - a.hour)) }
}

private const val RISE = 7f
private const val SET = 20.333f

/** Lo que dura una hora de la aldea, en segundos. El día entero son ocho minutos. */
private const val HOUR = 20f

/** Quien pasa a cada [hour] y lo que tarda. */
private enum class Visit(val hour: Float, val seconds: Float) {
    // El trasno se encuentra con la Santa Compaña y sale por piernas.
    TRASNO(2.1f, 46f), GAIVOTAS(7.2f, 22f), VACAS(9.4f, 28f), ROMEIRA(12f, 24f),
    PELIQUEIRO(14.6f, 9.8f), TRACTOR(16.8f, 19f), VOLTA(18.9f, 28f), FAREIRO(21.2f, 28f), MEIGA(23.1f, 25f), LOBISHOME(.9f, 14f);

    /** Los segundos que lleva pasando, si es que está. */
    fun since(now: Float) = ((now - hour + 24) % 24 * HOUR).takeIf { it <= seconds }
}

/** Las medidas del dibujo: filas por encima y por debajo de donde pisa la gente. */
private const val WIDTH = 240
private const val UP = 80
private const val DOWN = 62

/** Por dónde se anda, en filas por encima de las tarjetas: por delante de las casas o cerca de quien mira. */
private const val LANE = 20f
private const val ROAD = 3f

/** Posiciones del sol para las que se sabe qué queda a la sombra. */
private const val STEPS = 24

/** Lo que se oscurece lo que queda a la sombra. */
private const val SHADE = .3f

/** Qué es cada punto del dibujo. A partir de [FACING] dice hacia dónde mira. */
private const val FAR = 1
private const val WINDOW = 10
private const val LAMP = 20
private const val FACING = 32

/**
 * Pinta la aldea a cualquier hora. Se hizo con los cubos de los mapas del Modo Esmorga: de cada punto se guardan su color, hacia
 * dónde mira y, en 24 bits, con qué posiciones del sol le da la luz. La luna sigue el mismo camino.
 */
private class Village(sheet: Bitmap) {
    private val base = part(sheet, 0)
    private val kind = part(sheet, 1)
    private val lit = part(sheet, 2)

    // Las pruebas no saben leer el dibujo y dan otro de mentira, más pequeño.
    private fun part(sheet: Bitmap, n: Int) = IntArray(WIDTH * (UP + DOWN)).also { if (sheet.width == WIDTH) sheet.getPixels(it, 0, WIDTH, 0, (UP + DOWN) * n, WIDTH, UP + DOWN) }

    /** [floor] es la fila en la que pisa la gente. Con [seam] el día empalma con el siguiente sin pasar por la noche. */
    fun paint(hour: Float, time: Float, width: Int, floor: Int, below: Color, seam: Boolean, lamps: List<Lamp>): ImageBitmap {
        val height = floor + DOWN
        val pixels = IntArray(width * height)
        val sun = sunAt(hour)
        val colors = lightAt(hour, seam)
        val soft = colors[0]
        val hard = colors[1]
        val sky = IntArray(5) { colors[2 + it].toArgb() }
        val night = ((1 - (soft.red * 1.5f)) * 1.6f).coerceIn(0f, 1f)

        // El cielo a franjas, con dos filas a cuadros entre color y color.
        val end = floor - HORIZON
        for (y in 0 until floor) {
            val at = min(4.99f, y * 5f / end)
            val band = at.toInt()
            val mixed = (at - band) * end / 5 > end / 5f - 2
            for (x in 0 until width) pixels[y * width + x] = sky[if (mixed && (x + y) % 2 == 0) min(4, band + 1) else band]
        }
        if (night > .25f) repeat(width / 6) { i ->
            val x = (i * 61 + i * i * 7) % width
            val y = i * 37 % 100 * end / 110
            val twinkle = if (sin(time * 1.7f + i * 2.4f) > .8f) .3f else 1f
            pixels[y * width + x] = blend(pixels[y * width + x], White, (night - .25f) * twinkle * (.5f + i % 3 * .3f))
        }
        // Sale por la izquierda y se pone por la derecha, por detrás de los montes.
        val cx = sun.column(width).roundToInt()
        val cy = sun.row(floor).roundToInt()
        fun dot(x: Int, y: Int, color: Int, alpha: Float) { if (x in 0 until width && y in 0 until floor) pixels[y * width + x] = blend(pixels[y * width + x], color, alpha) }
        val halo = if (sun.day) 15 else 11
        for (y in -halo..halo) for (x in -halo..halo) {
            val far = sqrt((x * x + y * y).toFloat())
            when {
                far <= 6.4f && sun.day -> dot(cx + x, cy + y, if (far > 5) 0xFFFFDC68.toInt() else 0xFFFFF6C4.toInt(), 1f)
                far <= 5.4f && !sun.day -> dot(cx + x, cy + y, if ((x + 9) * 7 % 5 + (y + 9) * 3 % 7 == 0) 0xFFD6CAE8.toInt() else 0xFFFFF8E2.toInt(), 1f)
                far <= halo && (x + y and 1) == 0 -> dot(cx + x, cy + y, if (sun.day) 0xFFFFF0B0.toInt() else 0xFFCFC6F4.toInt(), .3f * (1 - far / halo))
            }
        }
        // Tres nubes que van despacio.
        val cloud = lerp(colors[6], Color.White, .55f * (1 - night)).toArgb()
        repeat(3) { i ->
            val left = ((time * (.5f + i * .17f) + i * 97 + 30) % (width + 60)).toInt() - 40
            val top = 5 + i * 7 % 12
            for ((dy, from, to) in CloudRows) for (x in from..to - i * 4) dot(left + x, top + dy, cloud, if (dy == 4) .45f else .75f * (1 - night * .7f))
        }

        // La luz que le llega a cada cara según hacia dónde mira.
        val step = (sun.gone * (STEPS - 1)).coerceIn(0f, STEPS - 1f)
        val now = step.toInt()
        val next = min(STEPS - 1, now + 1)
        val part = step - now
        val facing = FloatArray(25) {
            val nx = it / 5 / 2f - 1
            val nz = it % 5 / 2f - 1
            max(0f, nx * sun.x * .9f + nz * sun.z + sqrt(max(0f, 1 - nx * nx - nz * nz)) * .5f) * .6f * sun.force
        }
        val s = floatArrayOf(soft.red, soft.green, soft.blue)
        val h = floatArrayOf(hard.red, hard.green, hard.blue)
        val haze = sky[4]
        val ground = below.toArgb()
        for (row in 0 until UP + DOWN) {
            val y = floor - UP + row
            if (y < 0) continue
            // Por debajo de las tarjetas se funde con el fondo.
            val fade = ((row - UP - 4) / 50f).coerceIn(0f, 1f)
            for (x in 0 until width) {
                // Si la pantalla es más ancha se repite en espejo, con el sol también al revés.
                val tile = x % (WIDTH * 2)
                val mirrored = tile >= WIDTH
                val i = row * WIDTH + if (mirrored) WIDTH * 2 - 1 - tile else tile
                val what = kind[i] and 255
                if (what == 0) continue
                val color = base[i]
                var out = when {
                    what >= FACING -> {
                        val bits = lit[i]
                        val a = bits shr (if (mirrored) STEPS - 1 - now else now) and 1
                        val b = bits shr (if (mirrored) STEPS - 1 - next else next) and 1
                        val turn = what - FACING
                        val open = a * (1 - part) + b * part
                        shine(color, s, h, open * facing[if (mirrored) (4 - turn / 5) * 5 + turn % 5 else turn], 1 - SHADE * sun.force * (1 - open))
                    }
                    what <= FAR + 1 -> blend(shine(color, s, h, .3f * sun.force), haze, if (what == FAR) .6f else .3f)
                    what == LAMP -> if (night > .3f) 0xFFFFE898.toInt() else color
                    else -> if (lightsOn(what - WINDOW, hour)) 0xFFFFCB62.toInt() else shine(color, s, h, .25f)
                }
                if (fade > 0f) out = blend(out, ground, fade)
                pixels[y * width + x] = out
            }
        }
        // La farola se apaga cuando pasa la Santa Compaña.
        val fixed = if (night > .3f) List(width / WIDTH + 1) { tile ->
            val x = tile * WIDTH + if (tile % 2 == 0) LAMP_X else WIDTH - 1 - LAMP_X
            Lamp(x, LAMP_UP, 38f, night * 1.1f * (lamps.filter { it.cold }.minOfOrNull { abs(it.x - x) / 45 } ?: 1f).coerceAtMost(1f))
        } else emptyList()
        for (lamp in fixed + lamps) lamp.shine(pixels, width, floor)
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    }

    /** Alumbra lo que tiene cerca según hacia dónde mire. */
    private fun Lamp.shine(pixels: IntArray, width: Int, floor: Int) {
        val top = (floor - up).roundToInt()
        val reach = r.roundToInt()
        for (y in max(0, top - reach)..min(floor + 6, top + reach)) for (x in max(0, x.roundToInt() - reach)..min(width - 1, this.x.roundToInt() + reach)) {
            val row = y - floor + UP
            if (row < 0) continue
            val tile = x % (WIDTH * 2)
            val i = row * WIDTH + if (tile >= WIDTH) WIDTH * 2 - 1 - tile else tile
            val turn = (kind[i] and 255) - FACING
            if (turn < 0) continue
            val dx = this.x - x
            val dy = (y - top).toFloat()
            val far = (dx * dx + dy * dy * 1.3f) / (r * r)
            if (far >= 1) continue
            val nx = (turn / 5 / 2f - 1) * if (tile >= WIDTH) -1 else 1
            val nz = turn % 5 / 2f - 1
            val front = sqrt(max(0f, 1 - nx * nx - nz * nz))
            val facing = (nx * dx + nz * max(6f, dy) + front * 12) / sqrt(dx * dx + max(6f, dy).pow(2) + 144)
            val amount = max(0f, facing) * (1 - far) * (1 - far) * power
            val color = base[i]
            // La fría casi no deja ver los colores.
            val gray = ((color shr 16 and 255) + (color shr 8 and 255) + (color and 255)) / 3f
            fun lit(shift: Int, warm: Float, pale: Float) = min(255, (pixels[y * width + x] shr shift and 255) + ((if (cold) gray * pale else (color shr shift and 255) * warm) * amount).toInt()) shl shift
            pixels[y * width + x] = 0xFF shl 24 or lit(16, 1.25f, .5f) or lit(8, .85f, .95f) or lit(0, .4f, 1.05f)
        }
    }
}

/** Una luz de la noche, [up] filas por encima de las tarjetas. Las de los muertos son frías. */
private class Lamp(val x: Float, val up: Float, val r: Float, val power: Float, val cold: Boolean = false)

private const val White = -1
private const val LAMP_X = 152f
private const val LAMP_UP = 44f
private const val HORIZON = 42
private val CloudRows = listOf(Triple(0, 10, 17), Triple(1, 7, 22), Triple(2, 3, 27), Triple(3, 0, 31), Triple(4, 4, 26))

/** Las ventanas se encienden una a una al anochecer y se apagan cuando cada cual se acuesta. */
private fun lightsOn(window: Int, hour: Float) = hour > 19.4f + window * .3f && hour < 22.4f + window * 5 % 6 * .55f || hour + 24 < 22.4f + window * 5 % 6 * .55f || hour > 5.6f + window * .2f && hour < 7.2f

private class Sun(val day: Boolean, val gone: Float) {
    private val angle = PI.toFloat() * (.06f + .88f * gone)
    val x = -cos(angle)
    val z = max(.2f, sin(angle) * .95f)
    /** Al salir y al ponerse casi no alumbra. */
    val force = (min(gone, 1 - gone) * 12).coerceIn(0f, 1f)

    /** Dónde está en el cielo. Sube deprisa, para que se vea casi siempre. */
    fun column(width: Int) = width * (.04f + .92f * gone)
    fun row(floor: Int) = (floor - HORIZON).let { it + 8 - (it - 4) * sin(gone * PI.toFloat()).coerceAtLeast(0f).pow(.4f) }
}

private fun sunAt(hour: Float) = if (hour in RISE..SET) Sun(true, (hour - RISE) / (SET - RISE)) else Sun(false, (hour + 24 - SET) % 24 / (24 - SET + RISE))

private fun lightAt(hour: Float, seam: Boolean): List<Color> {
    val colors = colorsAt(hour)
    val near = if (seam) (1 - min(hour - RISE, SET - hour) / .6f).coerceIn(0f, 1f) else 0f
    if (near == 0f) return colors
    val dawn = colorsAt(RISE)
    val dusk = colorsAt(SET)
    return colors.mapIndexed { i, it -> lerp(it, lerp(dawn[i], dusk[i], .5f), near) }
}

private fun blend(a: Int, b: Int, amount: Float): Int {
    val k = (amount.coerceIn(0f, 1f) * 256).toInt()
    fun mix(shift: Int) = (a shr shift and 255) + ((b shr shift and 255) - (a shr shift and 255)) * k / 256
    return 0xFF shl 24 or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

private fun shine(color: Int, soft: FloatArray, hard: FloatArray, sun: Float, dim: Float = 1f): Int {
    val r = min(255, ((color shr 16 and 255) * (soft[0] + hard[0] * sun) * dim).toInt())
    val g = min(255, ((color shr 8 and 255) * (soft[1] + hard[1] * sun) * dim).toInt())
    val b = min(255, ((color and 255) * (soft[2] + hard[2] * sun) * dim).toInt())
    return 0xFF shl 24 or (r shl 16) or (g shl 8) or b
}

private var village: Village? = null

/** Lo que lleva abierta la aldea. [still] la deja quieta. */
class VillageClock(private val start: Float, val still: Boolean, clock: Long = 0) {
    var clock by mutableLongStateOf(clock)
    val time get() = clock / 1000f

    /** Con el tema claro no se hace de noche: del atardecer se pasa al amanecer. */
    fun hour(light: Boolean): Float {
        val now = start + time / HOUR
        return if (light) RISE + ((now - RISE) % (SET - RISE) + SET - RISE) % (SET - RISE) else (now + 24) % 24
    }

    companion object {
        val Saver = listSaver<VillageClock, Any>({ listOf(it.start, it.still, it.clock) }, { VillageClock(it[0] as Float, it[1] as Boolean, it[2] as Long) })
    }
}

/** Se empieza más o menos a la hora que es, justo antes de que pase alguien. */
@Composable
fun rememberVillageClock(): VillageClock {
    val still = LocalReducedMotion.current
    return rememberSaveable(still, saver = VillageClock.Saver) {
        val now = Calendar.getInstance().let { it[Calendar.HOUR_OF_DAY] + it[Calendar.MINUTE] / 60f }
        VillageClock(Visit.entries.minBy { abs(it.hour - now).let { far -> min(far, 24 - far) } }.hour - 3 / HOUR, still)
    }
}

/** Lo que mide un píxel de los dibujos. En pantallas anchas no crecen: se ve más aldea. */
private fun Density.artPixel(width: Float) = min(width / WIDTH, 2.dp.toPx()).coerceAtLeast(1f)

/** [floor] es dónde acaba la cabecera, en píxeles de la pantalla: por ahí pasa la gente, y lo demás asoma por detrás de las tarjetas. */
@Composable
fun HomeScene(clock: VillageClock, floor: Int, modifier: Modifier = Modifier) {
    val light = !MaterialTheme.colorScheme.isNight
    val below = MaterialTheme.colorScheme.background
    val sprites = rememberSprites()
    val resources = LocalResources.current
    val density = LocalDensity.current
    var width by remember { mutableIntStateOf(0) }
    var picture by remember { mutableStateOf<ImageBitmap?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(clock, width, floor, light) {
        if (width == 0 || floor == 0) return@LaunchedEffect
        val px = density.artPixel(width.toFloat())
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // El paisaje se repinta fuera del hilo principal y tres veces por segundo, o quince si alguien lleva luz.
            while (true) {
                val time = clock.time
                val hour = clock.hour(light)
                val wide = ceil(width / px).toInt()
                val lamps = lampsAt(hour, wide)
                picture = withContext(Dispatchers.Default) {
                    val scene = village ?: Village(resources.openRawResource(R.raw.aldea).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inScaled = false })!! }).also { village = it }
                    scene.paint(hour, time, wide, (floor / px).roundToInt(), below, light, lamps)
                }
                if (clock.still) break
                repeat(if (lamps.isEmpty()) 5 else 1) {
                    delay(66)
                    clock.clock += 66
                }
            }
        }
    }
    Spacer(
        modifier.fillMaxWidth().height(with(density) { (floor + DOWN * artPixel(width.toFloat())).toDp() }).onSizeChanged { width = it.width }.clipToBounds().drawBehind {
            val px = artPixel(size.width)
            picture?.let { drawImage(it, dstSize = IntSize((it.width * px).roundToInt(), (it.height * px).roundToInt()), filterQuality = FilterQuality.None) }
            if (!clock.still) clipRect(bottom = floor.toFloat()) {
                val hour = clock.hour(light)
                for (one in Visit.entries) one.since(hour)?.let { Walk(this, px, (floor / px).roundToInt(), ceil(size.width / px).toInt(), it, sunAt(hour), lightAt(hour, light), sprites).draw(one) }
            }
        },
    )
}

/** Dónde está quien va de [a] a [b] entre dos momentos. */
private fun walk(t: Float, from: Float, to: Float, a: Float, b: Float) = a + (b - a) * ((t - from) / (to - from)).coerceIn(0f, 1f)

private fun fareiroAt(t: Float, width: Int) = if (t < 14) walk(t, 0f, 10f, -16f, width * .5f) else walk(t, 18f, 28f, width * .5f, width + 40f)
private fun companaAt(t: Float, width: Int) = walk(t, 13f, 46f, width + 25f, -75f)

/** Las luces que lleva quien esté pasando. */
private fun lampsAt(hour: Float, width: Int): List<Lamp> {
    Visit.FAREIRO.since(hour)?.let { t ->
        val x = fareiroAt(t, width) + 9
        // Se para, levanta el farol y va enseñando la aldea de lado a lado.
        val sweep = Lamp(x + sin((t - 10) / 8 * 2 * PI.toFloat()) * width * .42f, 30f, 46f, 1.5f * (min(t - 10, 18 - t)).coerceIn(0f, 1f))
        return if (t in 10f..18f) listOf(Lamp(x, 20f, 44f, 1.1f), sweep) else listOf(Lamp(x, 14f, 44f, 1.1f * min(1f, t / 2)))
    }
    Visit.TRASNO.since(hour)?.let { t -> if (t > 8) return companaAt(t, width).let { x -> List(3) { Lamp(x + 4 + it * 14, LANE + 8, 34f, .9f * min(1f, (t - 8) / 3) * (.9f + .1f * sin(t * 9 + it * 2)), cold = true) } } }
    return emptyList()
}

/** Los dibujos que miran a la izquierda. Los demás, a la derecha. */
private val FaceLeft = setOf("npc.lobishome", "gaivota.1", "gaivota.2")

/** Alguien que cruza desde hace [t] segundos, con la luz que hay y su sombra. */
private class Walk(val scope: DrawScope, val px: Float, val floor: Int, val width: Int, val t: Float, val sun: Sun, light: List<Color>, val sprites: Sprites) {
    private val shade = lerp(light[0], light[1], .55f * sun.force).let { lerp(it, Color.White, .4f) }

    /** [x] y [up] son dónde pisa. Con [size] menor que uno queda más lejos. [hop] es lo que salta y [glow], si lleva luz. [part] pinta solo un trozo, de izquierda a derecha. */
    fun put(name: String, x: Float, up: Float, size: Float, right: Boolean, hop: Float = 0f, shadow: Boolean = true, glow: Color? = null, part: IntRange? = null) {
        val image = sprites.scenery(name)
        val from = part?.first ?: 0
        val wide = (part?.last?.plus(1) ?: image.width) - from
        val dot = px * size
        val left = (x * px - wide * dot / 2).roundToInt().toFloat()
        val foot = ((floor - up) * px).roundToInt()
        val mirrored = right == name in FaceLeft
        fun DrawScope.flip(draw: DrawScope.() -> Unit) = scale(if (mirrored) -1f else 1f, 1f, Offset(left + wide * dot / 2, 0f), draw)
        with(scope) {
            // La que hay siempre justo debajo, más pequeña cuanto más alto salta.
            if (shadow) for (i in 0..1) {
                val long = (wide * size * (.62f - i * .2f) * (1 - hop / 24)).roundToInt() * px
                drawRect(Color(0xFF150C33), Offset(((left + wide * dot / 2 - long / 2) / px).roundToInt() * px, foot + (i - 1) * px), Size(long, px), .5f)
            }
            // Fila a fila, tumbada en el suelo hacia el lado contrario al sol.
            if (shadow && sun.force > 0f) for (row in 0 until image.height step 3) {
                val long = image.height - row
                val dx = (-sun.x / sun.z * long * .8f).roundToInt() * dot
                flip {
                    drawImage(
                        image, IntOffset(from, row), IntSize(wide, 1), IntOffset((left + if (mirrored) -dx else dx).roundToInt(), foot + ((long * .11f / sun.z).roundToInt() * dot).roundToInt()),
                        IntSize((wide * dot).roundToInt(), ceil(dot).toInt()), .17f * sun.force, colorFilter = Shade, filterQuality = FilterQuality.None,
                    )
                }
            }
            flip {
                drawImage(
                    image, IntOffset(from, 0), IntSize(wide, image.height), IntOffset(left.roundToInt(), foot - ((image.height + hop.roundToInt()) * dot).roundToInt()), IntSize((wide * dot).roundToInt(), (image.height * dot).roundToInt()),
                    colorFilter = ColorFilter.tint(glow ?: shade, BlendMode.Modulate), filterQuality = FilterQuality.None,
                )
            }
        }
    }

    private fun dot(x: Float, up: Float, wide: Float, high: Float, color: Color) = scope.drawRect(color, Offset((x * px).roundToInt().toFloat(), ((floor - up) * px).roundToInt().toFloat()), Size(wide * px, high * px))
    private fun step(phase: Float = 0f, speed: Float = 6f) = abs(sin(t * speed + phase)).roundToInt().toFloat()

    /** El polvo que levanta quien corre hacia un lado. */
    private fun dust(x: Float, up: Float, right: Boolean) = repeat(4) { i ->
        val age = (t * 1.6f + i / 4f) % 1
        dot(x + (if (right) -1 else 1) * (5 + age * 14 + i * 2), up + 1 + age * 5, 2f, 2f, Color(0xFFE8D8B0).copy(alpha = .6f * (1 - age)))
    }

    /** Las nubes que deja atrás quien pasa como una bala: [at] es dónde estaba en cada momento. */
    private fun clouds(up: Float, at: (Float) -> Float) {
        for (n in max(0, ((t - 1.5f) / .2f).toInt())..(t / .2f).toInt()) {
            val age = (t - n * .2f) / 1.5f
            if (age !in 0f..1f) continue
            // Cada una sale de un tamaño y a una altura, crece, sube y se deshace.
            val r = (2.4f + n * 2 % 3 + 2.6f * age).roundToInt()
            val x = at(n * .2f)
            val y = up + n * 5 % 4 + age * (6 + n * 3 % 5)
            for (row in -r..r) {
                val half = sqrt((r * r - row * row).toFloat()).roundToInt()
                val color = if (row < -r / 3) Color(0xFFCDA673) else if (row < r / 2) Color(0xFFEFDDB4) else Color(0xFFFFFAEA)
                if (half > 0) dot(x - half, y + row + r, half * 2f, 1f, color.copy(alpha = min(.95f, 1.8f * (1 - age))))
            }
        }
    }

    fun draw(who: Visit) { when (who) {
        Visit.GAIVOTAS -> repeat(7) { i ->
            // Las lejanas van más arriba, más pequeñas y más despacio.
            val near = i * 3 % 7 / 6f
            val size = .24f + near * .24f
            val x = width + 14 + i * 13 - t * (16 + near * 9) * width / WIDTH
            val glide = sin(t * .9f + i * 1.7f) > .35f
            put(if (glide || (t * 5 + i).toInt() % 2 == 0) "gaivota.1" else "gaivota.2", x, 66 - near * 17 + sin(t * .8f + i * 2) * 2.5f, size, false, shadow = false)
        }
        Visit.VACAS, Visit.VOLTA -> {
            val right = who == Visit.VOLTA
            val x = walk(t, 0f, who.seconds, if (right) -45f else width + 45f, if (right) width + 45f else -45f)
            val back = if (right) -1 else 1
            repeat(3) { put("vaca", x + (it * 16 - 25 + sin(t * .4f + it * 2) * 2) * back, LANE, .44f, right, step(it * 1.3f, 4f)) }
            put("ganadero", x + 24 * back, LANE, .44f, right, step(2f, 5f))
        }
        // La que pasa más cerca.
        Visit.ROMEIRA -> put("npc.romeira", walk(t, 0f, who.seconds, -14f, width + 14f), 3f, .85f, true, step(speed = 4f))
        Visit.PELIQUEIRO -> {
            // El peliqueiro huye del toro, con los cencerros y todo.
            // Al final solo quedan las nubes.
            val x = walk(t, 0f, 8f, -14f, width + 85f)
            fun bullAt(t: Float) = walk(t, 0f, 8f, -14f, width + 85f) - 46 - sin(t * 2.2f) * 8
            clouds(ROAD - 2) { bullAt(it) - 16 }
            // Galopa: se estira en el aire y se recoge al pisar.
            val gallop = t * 3.2f % 1
            put(if (gallop < .5f) "touro.1" else "touro.2", bullAt(t), ROAD, .78f, true, if (gallop < .5f) sin(gallop * 2 * PI.toFloat()) * 4 else 0f)
            put("npc.peliqueiro", x, ROAD, .67f, true, abs(sin(t * 9)) * 7)
        }
        Visit.TRACTOR -> {
            // Un amigo de la casa, que de vez en cuando le da un trago a su lata.
            val x = walk(t, 0f, who.seconds, width + 22f, -22f)
            repeat(3) { i ->
                val rise = (t * .9f + i / 3f) % 1
                dot(x - 10 + rise * 7, ROAD + 28 + rise * 11, 1.5f + rise * 2, 1.5f + rise * 2, Color(0xFFB9C2CC).copy(alpha = .8f * (1 - rise)))
            }
            put(if (t % 5 > 3.2f) "calvo.2" else "calvo.1", x, ROAD, .6f, false, ((t * 8).toInt() % 2).toFloat())
        }
        Visit.FAREIRO -> {
            val stops = t in 10f..18f
            put("npc.farero", fareiroAt(t, width), ROAD, .8f, true, if (stops) 0f else step(speed = 5f), glow = Color(0xFFFFE9C4))
        }
        // Va por aquí cerca y vuelve muy a lo lejos, por delante de la luna.
        Visit.MEIGA -> if (t < 10) meiga(walk(t, 0f, 9f, -24f, width + 24f), 14 + cos(t * 1.6f) * 5, .8f, true) else meiga(walk(t, 11f, who.seconds, width + 10f, -10f), floor - sun.row(floor) - 6 + sin(t * 1.1f) * 2, .22f, false)
        Visit.LOBISHOME -> {
            // Se para debajo de la luna a aullar.
            val moon = sun.column(width)
            val howls = t in 3.4f..7.4f
            val x = if (t < 7.4f) walk(t, 0f, 3.4f, width + 20f, moon) else walk(t, 7.4f, who.seconds, moon, -20f)
            if (!howls) dust(x, ROAD, false)
            put("npc.lobishome", x, ROAD, .72f, false, if (howls) (if (t % 2 > .6f) 1f else 0f) else abs(sin(t * 8)) * 5)
            if (howls) repeat(3) { i ->
                val far = (t * .8f + i / 3f) % 1
                val c = Color(0xFFE8E2FF).copy(alpha = .8f * (1 - far))
                val wide = 2 + far * 6
                dot(x - 13 - far * 9, ROAD + 25 + far * 9, 1f, wide, c)
                dot(x - 12 - far * 9, ROAD + 26 + far * 9, wide, 1f, c)
            }
        }
        Visit.TRASNO -> {
            val middle = width * .46f
            when {
                t < 8.5f -> put("npc.trasno", walk(t, 0f, 8.5f, -14f, middle), LANE, .48f, true, abs(sin(t * 3.4f)) * 9)
                t < 10.2f -> {
                    // Ve lo que viene de frente y pega un bote.
                    put("npc.trasno", middle, LANE, .48f, true, max(0f, sin((t - 9) / .6f * PI.toFloat())) * if (t in 9f..9.6f) 14 else 0)
                    if (t > 9) { dot(middle - 1, LANE + 33, 2f, 5f, Oro); dot(middle - 1, LANE + 27, 2f, 2f, Oro) }
                }
                t < 12.5f -> walk(t, 10.2f, 12f, middle, -20f).let { x -> dust(x, LANE, false); put("npc.trasno", x, LANE, .48f, false, step(speed = 22f) * 2) }
            }
            // La Santa Compaña: quien lleva la cruz y las ánimas detrás, de dos en dos.
            if (t > 13) companaAt(t, width).let { x ->
                val pale = Color(0xFFD4F4F4)
                val name = "compana.${1 + (t * 2).toInt() % 2}"
                put(name, x, LANE, .46f, false, shadow = false, glow = pale)
                for (pair in 1..2) put(name, x + 2 + pair * 13, LANE + (t * 2 + pair).toInt() % 2 * .4f, .46f, false, shadow = false, glow = pale, part = 0..25)
            }
        }
    } }

    /** En su escoba, con el palo hacia donde va. */
    private fun meiga(x: Float, up: Float, size: Float, right: Boolean) {
        fun broom(from: Int, to: Int, high: Int, color: Color) = dot(x + (if (right) -to else from) * size, up + high * size, (to - from) * size, 2 * size, color)
        broom(-20, 16, 7, Color(0xFF4A2E2C))
        broom(14, 24, 8, Color(0xFF9A7440))
        broom(16, 26, 6, Color(0xFF7A5A30))
        put("npc.meiga", x, up, size, right, shadow = false)
    }
}

private val Shade = ColorFilter.tint(Color(0xFF150C33))
