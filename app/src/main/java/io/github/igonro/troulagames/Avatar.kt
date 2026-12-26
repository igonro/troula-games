package io.github.igonro.troulagames

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.annotation.StringRes
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.random.Random

private const val DIGITS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"

val SkinColors = colors("#FFE0C4 #F9CDA5 #EDB588 #D99A6C #B9774A #96592F #6F3F22 #4A2A1A")
val HairColors = colors("#2B2430 #4A2F27 #7A4A2B #B0703A #E0A84B #F6DE8D #C8452F #E8E4EE #8E8A9C #E86FA8 #7B5BE0 #3F8FE0 #35B08A")
val ClothColors = colors("#E5484D #F0803C #FFCB3D #3FB36B #2FA6A0 #3E7BFA #6B4FD8 #E86FA8 #F4F0E6 #8D93A6 #35304A #8A5A3A")
val EyeColors = colors("#3E7BFA #3B8F5A #7A4A2B #2B2430 #8A6FE0 #C8452F")

/** Colores de los dibujos que no dependen del personaje. Cada letra de dibujos.txt es uno. */
val FixedColors = mapOf(
    'K' to "#2B2036", 'W' to "#FFFDF5", 'w' to "#BEE1FF", 'Y' to "#FFD257", 'y' to "#D79A2B", 'R' to "#E5484D", 'r' to "#A92F45", 'Z' to "#B9C2CC", 'z' to "#8490A0",
    'O' to "#4FB45A", 'o' to "#2F8350", 'l' to "#9BDC6E", 'J' to "#A8713F", 'j' to "#7A4C2C", 'F' to "#F7E6C0", 'f' to "#D9BC8A", 'A' to "#E27B45", 'a' to "#B2522F",
    'i' to "#1F5E42", 'N' to "#3E7BFA", 'n' to "#2A53B8", 'V' to "#7B55D9", 'v' to "#53359E", 'Q' to "#F07FB5", 'q' to "#BF4E88", 'B' to "#4B3A55", 'M' to "#B3364A",
).mapValues { colors(it.value).single() }

private fun colors(list: String) = list.split(' ').map { Color(0xFF000000 or it.drop(1).toLong(16)) }

/** Lo que se puede elegir de un personaje. Va en este orden en su código, así que las nuevas van al final. */
enum class Feature(val options: Int, val colors: List<Color>? = null) {
    SKIN(SkinColors),
    HAIR(50),
    HAIR_COLOR(HairColors),
    EYES(10),
    EYE_COLOR(EyeColors),
    MOUTH(7),
    BEARD(6),
    GLASSES(6),
    TOP(18),
    TOP_COLOR(ClothColors),
    LEGS(5),
    LEGS_COLOR(ClothColors),
    HAT(16),
    HAT_COLOR(ClothColors),

    /** Mechas: ninguna, en las puntas, en media melena o en un mechón. */
    STREAK(4),
    STREAK_COLOR(HairColors),
    MARK(7),
    EARRING(5),
    ;

    constructor(colors: List<Color>) : this(colors.size, colors)
}

/** Pestañas del editor, cada una con lo que se elige en ella. */
enum class FeatureGroup(@param:StringRes val label: Int, val features: List<Feature>) {
    HAIR(R.string.avatar_hair, listOf(Feature.HAIR_COLOR, Feature.HAIR)),
    STREAK(R.string.avatar_streak, listOf(Feature.STREAK_COLOR, Feature.STREAK)),
    FACE(R.string.avatar_face, listOf(Feature.SKIN, Feature.EYE_COLOR, Feature.EYES, Feature.MOUTH)),
    MARK(R.string.avatar_mark, listOf(Feature.MARK, Feature.EARRING)),
    BEARD(R.string.avatar_beard, listOf(Feature.HAIR_COLOR, Feature.BEARD)),
    TOP(R.string.avatar_top, listOf(Feature.TOP_COLOR, Feature.TOP)),
    LEGS(R.string.avatar_legs, listOf(Feature.LEGS_COLOR, Feature.LEGS)),
    HAT(R.string.avatar_hat, listOf(Feature.HAT_COLOR, Feature.HAT)),
    GLASSES(R.string.avatar_glasses, listOf(Feature.GLASSES)),
}

/** Personaje. [code] tiene una letra por cada [Feature] y es lo que se guarda y se envía. */
data class Avatar(val code: String) {
    operator fun get(feature: Feature) = DIGITS.indexOf(code[feature.ordinal])
    fun with(feature: Feature, value: Int) = Avatar(code.replaceRange(feature.ordinal, feature.ordinal + 1, "${DIGITS[value]}"))

    companion object {
        /** Al azar, pero sin exagerar: la mayoría no lleva sombrero, gafas ni barba. */
        fun random(random: Random = Random) = Avatar(
            Feature.entries.map { feature ->
                val plain = when (feature) {
                    Feature.HAT, Feature.GLASSES -> random.nextInt(4) > 0
                    Feature.MARK, Feature.EARRING, Feature.STREAK -> random.nextInt(4) > 0
                    Feature.BEARD -> random.nextInt(5) > 0
                    // Los colores de fantasía, de vez en cuando.
                    Feature.HAIR_COLOR -> return@map DIGITS[if (random.nextInt(4) > 0) random.nextInt(7) else random.nextInt(feature.options)]
                    else -> false
                }
                DIGITS[if (plain) 0 else random.nextInt(feature.options)]
            }.joinToString(""),
        )

        /** El de quien no ha elegido ninguno. Con el mismo nombre sale siempre igual. */
        fun of(name: String) = random(Random(name.fold(7) { hash, letter -> hash * 31 + letter.code }))

        /** Lo que llega de fuera puede no tener sentido. */
        fun parse(code: String) = Avatar(code).takeIf { code.length == Feature.entries.size && Feature.entries.all { feature -> it[feature] in 0 until feature.options } }
    }
}

/** Quieto, saltando o con los brazos en alto, que solo se ve de frente. */
enum class Pose { STAND, JUMP, CHEER }

/** Hacia dónde mira. La derecha es el perfil visto en un espejo. */
enum class Facing(val layer: String) { DOWN("down"), SIDE("side"), UP("up") }

const val SPRITE_WIDTH = 24
const val SPRITE_HEIGHT = 32

/** Dónde están los brazos en los dibujos de la ropa vistos de frente. */
private const val ARMS_TOP = 22
private const val ARM_LEFT = 7
private const val ARM_RIGHT = 16

/** Parte del personaje que se ve en su foto. */
private val FaceOffset = IntOffset(2, 1)
private val FaceSize = IntSize(20, 20)

/**
 * Los dibujos de píxeles: las capas de los personajes y lo que hay en el mapa del Modo Esmorga. En dibujos.txt cada línea es
 * «nombre x y filas», con las filas separadas por «/» y cada letra repetida con su número delante.
 */
class Sprites private constructor(text: String) {
    private class Layer(val x: Int, val y: Int, val rows: String)

    private val layers = text.lineSequence().filter(String::isNotEmpty).associate { line ->
        val (name, x, y, rows) = line.split(' ')
        name to Layer(x.toInt(), y.toInt(), rows)
    }
    private val avatars = LruCache<String, ImageBitmap>(400)
    // La isla se pinta en segundo plano.
    private val scenery = java.util.concurrent.ConcurrentHashMap<String, ImageBitmap>()

    private inline fun Layer.paint(put: (x: Int, y: Int, letter: Char) -> Unit) {
        var x = x
        var y = y
        var count = 0
        for (letter in rows) when {
            letter == '/' -> {
                x = this.x
                y++
            }
            letter.isDigit() -> count = count * 10 + letter.digitToInt()
            else -> {
                repeat(count.coerceAtLeast(1)) {
                    if (letter != '.') put(x, y, letter)
                    x++
                }
                count = 0
            }
        }
    }

    fun avatar(avatar: Avatar, facing: Facing = Facing.DOWN, pose: Pose = Pose.STAND): ImageBitmap {
        val key = "${avatar.code}${facing.layer}$pose"
        avatars.get(key)?.let { return it }
        val view = facing.layer
        val hair = avatar[Feature.HAIR]
        val names = listOf(
            // De espaldas no queda pelo por detrás.
            if (facing == Facing.UP) "" else "hair$hair.$view.back",
            (if (pose == Pose.JUMP) "jump" else "legs") + "${avatar[Feature.LEGS]}.$view", "top${avatar[Feature.TOP]}.$view", "head.$view", "mark${avatar[Feature.MARK]}.$view",
            "mouth${avatar[Feature.MOUTH]}.$view", "beard${avatar[Feature.BEARD]}.$view", "eyes${avatar[Feature.EYES]}.$view",
            "glasses${avatar[Feature.GLASSES]}.$view", "hair$hair.$view", "ear${avatar[Feature.EARRING]}.$view", "hat${avatar[Feature.HAT]}.$view",
        )
        val palette = palette(avatar)
        val streaks = palette(avatar.with(Feature.HAIR_COLOR, avatar[Feature.STREAK_COLOR]))
        val pixels = IntArray(SPRITE_WIDTH * SPRITE_HEIGHT)
        val arms = mutableListOf<Pair<Int, Int>>()
        for (name in names) layers[name]?.paint { x, y, letter ->
            val at = y * SPRITE_WIDTH + x
            // Los brazos son los lados de la ropa: se ponen boca abajo, abriéndose, y se dejan para el final.
            if (pose == Pose.CHEER && name.startsWith("top") && y >= ARMS_TOP && (x <= ARM_LEFT || x >= ARM_RIGHT)) {
                val up = y - ARMS_TOP
                val out = (1 + up).coerceAtMost(4)
                val side = (if (x <= ARM_LEFT) x - out else x + out).coerceIn(0, SPRITE_WIDTH - 1)
                // Cada fila va dos veces, para que lleguen por encima de la cabeza.
                repeat(2) { arms += (ARMS_TOP + 1 - 2 * up - it) * SPRITE_WIDTH + side to palette.getValue(letter) }
                if (x != ARM_LEFT && x != ARM_RIGHT || y > ARMS_TOP + 4) return@paint
                pixels[at] = palette.getValue('K')
                return@paint
            }
            val dyed = name.startsWith("hair") && when (avatar[Feature.STREAK]) {
                1 -> y >= 14 || y <= 3
                2 -> if (facing == Facing.UP) x < 12 else x >= 12
                3 -> facing != Facing.UP && x in 7..9
                else -> false
            }
            pixels[at] = when (letter) {
                // El sombrero aplasta el pelo.
                'x' -> 0
                // Un cristal.
                'c' -> lerp(Color(pixels[at]), Color(0xFFC8EBFF), 0.5f).toArgb()
                else -> (if (dyed) streaks else palette).getValue(letter)
            }
        }
        arms.forEach { (at, color) -> pixels[at] = color }
        return image(pixels, SPRITE_WIDTH, SPRITE_HEIGHT).also { avatars.put(key, it) }
    }

    /** Algo del mapa, recortado. */
    fun scenery(name: String): ImageBitmap = scenery.getOrPut(name) {
        val layer = layers.getValue("map.$name")
        var width = 0
        var height = 0
        layer.paint { x, y, _ ->
            width = maxOf(width, x + 1)
            height = maxOf(height, y + 1)
        }
        val pixels = IntArray(width * height)
        layer.paint { x, y, letter -> pixels[y * width + x] = FixedColors.getValue(letter).toArgb() }
        image(pixels, width, height)
    }

    private fun image(pixels: IntArray, width: Int, height: Int) = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

    private fun palette(avatar: Avatar): Map<Char, Int> {
        fun color(feature: Feature) = feature.colors!![avatar[feature]]
        val skin = color(Feature.SKIN)
        val hair = color(Feature.HAIR_COLOR)
        val top = color(Feature.TOP_COLOR)
        val legs = color(Feature.LEGS_COLOR)
        val hat = color(Feature.HAT_COLOR)
        // Los adornos blancos no se verían en una camiseta blanca.
        val trim = if (avatar[Feature.TOP_COLOR] == WHITE_CLOTH) ClothColors[5] else FixedColors.getValue('W')
        return FixedColors.mapValues { it.value.toArgb() } + mapOf(
            'S' to skin, 's' to lerp(skin, Color(0xFF8A3A3A), 0.28f), 'm' to lerp(skin, Color(0xFF7A2A3A), 0.62f),
            'H' to hair, 'h' to lerp(hair, Night, 0.34f), 'L' to lerp(hair, Color.White, 0.4f), 'k' to lerp(lerp(hair, Night, 0.72f), Color(0xFF1B1226), 0.35f),
            'T' to top, 't' to lerp(top, Night, 0.34f), 'U' to trim, 'u' to lerp(trim, Night, 0.22f),
            'P' to legs, 'p' to lerp(legs, Night, 0.34f), 'G' to hat, 'g' to lerp(hat, Night, 0.34f), 'E' to color(Feature.EYE_COLOR),
        ).mapValues { it.value.toArgb() }
    }

    companion object {
        private const val WHITE_CLOTH = 8
        private val Night = Color(0xFF2A1A4A)
        private var loaded: Sprites? = null

        /** Se leen la primera vez que hacen falta. */
        fun get(context: Context) = loaded ?: Sprites(context.resources.openRawResource(R.raw.dibujos).bufferedReader().use { it.readText() }).also { loaded = it }
    }
}

@Composable
fun rememberSprites(): Sprites {
    val context = LocalContext.current
    return remember { Sprites.get(context) }
}

/** El personaje sin suavizar los píxeles. [rows] es hasta dónde se ve: si no se dice nada, de cuerpo entero. */
@Composable
fun AvatarSprite(avatar: Avatar, modifier: Modifier = Modifier, facing: Facing = Facing.DOWN, pose: Pose = Pose.STAND, rows: Int = SPRITE_HEIGHT) {
    val image = rememberSprites().avatar(avatar, facing, pose)
    Canvas(modifier) {
        val scale = minOf(size.width / SPRITE_WIDTH, size.height / rows)
        val shown = IntSize((SPRITE_WIDTH * scale).toInt(), (rows * scale).toInt())
        val place = IntOffset(((size.width - shown.width) / 2).toInt(), (size.height - shown.height).toInt())
        drawImage(image, IntOffset.Zero, IntSize(SPRITE_WIDTH, rows), place, dstSize = shown, filterQuality = FilterQuality.None)
    }
}

/** Cómo se ve a alguien: su personaje y, si lo prefiere, su foto. */
class Portrait(val avatar: Avatar, val photo: ImageBitmap? = null)

/** Las de quienes están en la sala, por su nombre, que no se repite. */
val LocalPortraits = compositionLocalOf { emptyMap<String, Portrait>() }

@Composable
fun portraitOf(name: String): Portrait {
    val portraits = LocalPortraits.current
    // De un equipo, la de la primera persona.
    val known = portraits[name] ?: portraits[name.substringBefore(" + ")]
    return known ?: remember(name) { Portrait(Avatar.of(name)) }
}

/** La foto de alguien o la cara de su personaje, para poner dentro de un círculo. */
@Composable
fun PortraitImage(portrait: Portrait, modifier: Modifier = Modifier, alpha: Float = 1f) {
    val face = if (portrait.photo == null) rememberSprites().avatar(portrait.avatar) else null
    Canvas(modifier) {
        val shown = IntSize(size.width.toInt(), size.height.toInt())
        if (face != null) {
            drawImage(face, FaceOffset, FaceSize, dstSize = shown, alpha = alpha, filterQuality = FilterQuality.None)
        } else if (portrait.photo != null) {
            drawImage(portrait.photo, dstSize = shown, alpha = alpha)
        }
    }
}
