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
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import kotlin.random.Random

val SkinColors = colors("#FFE0C4 #F9CDA5 #EDB588 #D99A6C #B9774A #96592F #6F3F22 #4A2A1A")
val HairColors = colors("#2B2430 #4A2F27 #7A4A2B #B0703A #E0A84B #F6DE8D #C8452F #E8E4EE #8E8A9C #E86FA8 #7B5BE0 #3F8FE0 #35B08A")
val ClothColors = colors("#E5484D #F0803C #FFCB3D #3FB36B #2FA6A0 #3E7BFA #6B4FD8 #E86FA8 #F4F0E6 #8D93A6 #35304A #8A5A3A")
val EyeColors = colors("#3E7BFA #3B8F5A #7A4A2B #2B2430 #8A6FE0 #C8452F #E0962A #7F8A99")
private val TrimColors = colors("#FFFDF5 #FFCB3D #E5484D #3E7BFA #3FB36B #E86FA8 #8D93A6 #35304A")

/** Colores de los dibujos que no dependen del personaje. Cada letra de dibujos.txt es uno. */
val FixedColors = mapOf(
    'K' to "#2B2036", 'W' to "#FFFDF5", 'w' to "#BEE1FF", 'Y' to "#FFD257", 'y' to "#D79A2B", 'R' to "#E5484D", 'r' to "#A92F45", 'Z' to "#B9C2CC", 'z' to "#8490A0",
    'O' to "#4FB45A", 'o' to "#2F8350", 'l' to "#9BDC6E", 'J' to "#A8713F", 'j' to "#7A4C2C", 'F' to "#F7E6C0", 'f' to "#D9BC8A", 'A' to "#E27B45", 'a' to "#B2522F",
    'i' to "#1F5E42", 'N' to "#3E7BFA", 'n' to "#2A53B8", 'V' to "#7B55D9", 'v' to "#53359E", 'Q' to "#F07FB5", 'q' to "#BF4E88", 'B' to "#4B3A55", 'M' to "#B3364A",
    'D' to "#F9CDA5", 'd' to "#D99A7A", 'C' to "#9C4A2A", 'b' to "#662C22", 'X' to "#6FD3E8", 'I' to "#54507E", '+' to "#199998", '*' to "#175E70",
).mapValues { colors(it.value).single() }

private fun colors(list: String) = list.split(' ').map { Color(0xFF000000 or it.drop(1).toLong(16)) }

/**
 * Lo que se puede elegir de un personaje. Va en este orden en su código, así que lo nuevo va al final. [order] es en qué orden se enseñan
 * las opciones, con las parecidas juntas; lo que no lo tiene es un color cualquiera.
 */
enum class Feature(order: String = "") {
    SKIN("0 1 2 3 4 5 6 7"),
    HAIR("50 49 0 56 11 1 2 3 5 53 70 68 76 8 9 40 57 86 10 74 6 87 7 55 60 51 52 41 73 78 84 12 59 13 14 80 4 77 16 17 65 85 88 18 19 20 43 21 22 61 69 37 45 42 58 23 24 25 26 27 28 44 63 72 82 48 15 75 29 30 31 32 54 33 62 66 34 81 35 36 64 71 79 83 38 39 67 47 46"),
    HAIR_COLOR,
    EYES("0 1 8 10 18 12 14 5 13 9 16 3 19 4 7 11 15 17 2 6 22 20 21 23"),
    EYE_COLOR,
    MOUTH("0 1 4 5 6 7 2 8 3 10 9 11 12"),
    BEARD("0 1 2 3 4 5 6"),
    BEARD_COLOR,
    GLASSES("0 1 7 2 5 3 8 4 9 6 10"),
    TOP("0 3 4 6 1 18 20 8 36 7 35 11 5 26 28 2 22 41 23 30 42 13 31 24 12 34 39 9 15 19 29 43 33 27 32 38 17 37 10 40 16 21 14 25 44 45 46"),
    TOP_COLOR,

    /** Los detalles de la ropa: ribetes, botones, dibujos… */
    TRIM_COLOR,
    LEGS("0 3 8 1 5 6 2 4 7"),
    LEGS_COLOR,
    HAT("0 1 2 4 3 26 6 25 11 22 5 13 19 24 18 20 12 7 8 9 14 17 10 15 16 21 23"),
    HAT_COLOR,

    /** Mechas: puntas, mitad, un mechón, rayas, la nuca o las patillas. */
    STREAK("0 3 2 4 6 5 1"),
    STREAK_COLOR,
    MARK("0 3 16 19 20 1 9 10 13 14 7 4 15 5 11 21 23 2 12 8 17 18 22 6"),
    EARRING("0 1 4 9 5 11 12 2 6 8 10 3 7"),

    /** En qué oreja: las dos, la izquierda del personaje o la derecha. */
    EAR_SIDE("0 1 2"),
    ;

    val options = if (order.isEmpty()) emptyList() else order.split(' ').map(String::toInt)
    val isColor get() = options.isEmpty()
    val length get() = if (isColor) 6 else 2

    /** Dónde empieza en el código. */
    val start by lazy { entries.take(ordinal).sumOf { it.length } }
}

/**
 * Cada botón del editor: lo que se elige con él y sus colores. [closeup] es el trozo del personaje que se enseña en el botón, y [sample],
 * el de cada opción.
 */
enum class FeatureGroup(@param:StringRes val label: Int, val shape: Feature, val closeup: IntRect, val sample: IntRect, vararg val colors: Feature) {
    HAIR(R.string.avatar_hair, Feature.HAIR, part(2, 0, 20, 20), part(0, 0, 24, 24), Feature.HAIR_COLOR),
    STREAK(R.string.avatar_streak, Feature.STREAK, part(2, 2, 20, 11), part(2, 0, 20, 20), Feature.STREAK_COLOR),
    SKIN(R.string.avatar_skin, Feature.SKIN, part(6, 11, 12, 9), part(6, 11, 12, 9)),
    EYES(R.string.avatar_eyes, Feature.EYES, part(5, 12, 14, 7), part(4, 9, 16, 12), Feature.EYE_COLOR),
    MOUTH(R.string.avatar_mouth, Feature.MOUTH, part(6, 15, 12, 7), part(4, 9, 16, 12)),
    MARK(R.string.avatar_mark, Feature.MARK, part(4, 10, 16, 10), part(4, 9, 16, 12)),
    BEARD(R.string.avatar_beard, Feature.BEARD, part(4, 13, 16, 9), part(2, 9, 20, 15), Feature.BEARD_COLOR),
    TOP(R.string.avatar_top, Feature.TOP, part(3, 18, 18, 11), part(2, 15, 20, 17), Feature.TOP_COLOR, Feature.TRIM_COLOR),
    LEGS(R.string.avatar_legs, Feature.LEGS, part(5, 24, 14, 8), part(4, 20, 16, 12), Feature.LEGS_COLOR),
    EARRING(R.string.avatar_earring, Feature.EARRING, part(2, 12, 20, 10), part(2, 10, 20, 13)),
    HAT(R.string.avatar_hat, Feature.HAT, part(0, 0, 24, 14), part(0, 0, 24, 21), Feature.HAT_COLOR),
    GLASSES(R.string.avatar_glasses, Feature.GLASSES, part(4, 11, 16, 8), part(4, 9, 16, 12)),
}

private fun part(x: Int, y: Int, width: Int, height: Int) = IntRect(x, y, x + width, y + height)

/** Los ocho colores que se ofrecen hechos. Se puede poner cualquier otro. */
fun swatches(feature: Feature) = when (feature) {
    Feature.EYE_COLOR -> EyeColors
    Feature.HAIR_COLOR, Feature.BEARD_COLOR, Feature.STREAK_COLOR -> listOf(0, 1, 3, 4, 6, 7, 9, 11).map(HairColors::get)
    Feature.TRIM_COLOR -> TrimColors
    else -> listOf(0, 1, 2, 3, 5, 6, 8, 10).map(ClothColors::get)
}

/** Por qué no se puede cambiar algo ahora mismo, o nada. */
@StringRes
fun Sprites.blocked(avatar: Avatar, feature: Feature): Int? {
    fun none(shape: Feature, reason: Int) = reason.takeIf { avatar[shape] == 0 }
    return when (feature) {
        Feature.HAIR_COLOR -> R.string.avatar_no_hair_color.takeIf { avatar.bald }
        Feature.STREAK -> R.string.avatar_no_hair.takeIf { avatar.bald }
        Feature.STREAK_COLOR -> none(Feature.STREAK, R.string.avatar_no_streak)
        Feature.EYE_COLOR -> R.string.avatar_no_iris.takeIf { !uses("eyes${avatar[Feature.EYES]}", "Ee") }
        Feature.BEARD_COLOR -> none(Feature.BEARD, R.string.avatar_no_beard)
        Feature.TRIM_COLOR -> R.string.avatar_no_trim.takeIf { !uses("top${avatar[Feature.TOP]}", "Uu") }
        Feature.LEGS, Feature.LEGS_COLOR -> R.string.avatar_no_legs.takeIf { avatar.coversLegs }
        Feature.HAT_COLOR -> none(Feature.HAT, R.string.avatar_no_hat) ?: R.string.avatar_no_hat_color.takeIf { !uses("hat${avatar[Feature.HAT]}", "Gg") }
        else -> null
    }
}

private const val BALD = 50

/** Ropa que tapa el pantalón. */
val OnePiece = setOf(10, 16, 19, 29, 33, 39, 40, 44, 46)

/** Personaje. [code] tiene dos cifras por cada opción y seis por cada color, y es lo que se guarda y se envía. */
data class Avatar(val code: String) {
    operator fun get(feature: Feature) = code.substring(feature.start, feature.start + feature.length).toInt(if (feature.isColor) 16 else 36)
    fun color(feature: Feature) = Color(0xFF000000 or this[feature].toLong())
    fun with(feature: Feature, value: Int) = Avatar(code.replaceRange(feature.start, feature.start + feature.length, value.toString(if (feature.isColor) 16 else 36).padStart(feature.length, '0')))
    fun with(feature: Feature, color: Color) = with(feature, color.toArgb() and 0xFFFFFF)

    val bald get() = this[Feature.HAIR] == BALD
    val coversLegs get() = this[Feature.TOP] in OnePiece

    /** Sin lo que no se ve, para saber si dos son iguales. */
    val visible: Avatar
        get() {
            val hidden = buildList {
                if (bald) addAll(listOf(Feature.HAIR_COLOR, Feature.STREAK, Feature.STREAK_COLOR))
                if (this@Avatar[Feature.STREAK] == 0) add(Feature.STREAK_COLOR)
                if (this@Avatar[Feature.BEARD] == 0) add(Feature.BEARD_COLOR)
                if (this@Avatar[Feature.HAT] == 0) add(Feature.HAT_COLOR)
                if (this@Avatar[Feature.EARRING] == 0) add(Feature.EAR_SIDE)
                if (coversLegs) addAll(listOf(Feature.LEGS, Feature.LEGS_COLOR))
            }
            return hidden.fold(this) { look, feature -> look.with(feature, 0) }
        }

    companion object {
        private val length = Feature.entries.sumOf { it.length }

        /** Lo que no lleva todo el mundo. */
        private val Extras = setOf(Feature.HAT, Feature.GLASSES, Feature.MARK, Feature.EARRING, Feature.STREAK, Feature.BEARD)

        /** Al azar, pero sin exagerar: la mayoría no lleva gorro, gafas ni barba, y el pelo suele ser de un color corriente. */
        fun random(random: Random = Random) = Feature.entries.fold(Avatar("0".repeat(length))) { look, feature ->
            when {
                feature == Feature.HAIR_COLOR -> look.with(feature, HairColors[random.nextInt(if (random.nextInt(4) > 0) PLAIN_HAIR else HairColors.size)])
                feature == Feature.BEARD_COLOR -> look.with(feature, look[Feature.HAIR_COLOR])
                feature.isColor -> look.with(feature, swatches(feature).random(random))
                feature in Extras && random.nextInt(4) > 0 -> look
                else -> look.with(feature, feature.options.random(random))
            }
        }

        /** El de quien no ha elegido ninguno. Con el mismo nombre sale siempre igual. */
        fun of(name: String) = random(Random(name.fold(7) { hash, letter -> hash * 31 + letter.code }))

        /** Lo que llega de fuera puede no tener sentido. */
        fun parse(code: String): Avatar? {
            if (code.length == OLD_LENGTH) return old(code)
            if (code.length != length || code.any { it !in '0'..'9' && it !in 'a'..'z' }) return null
            return runCatching { Avatar(code).takeIf { look -> Feature.entries.all { it.isColor && look[it] >= 0 || look[it] in it.options } } }.getOrNull()
        }

        /** Hasta la 0.43 había una letra por rasgo, y los colores eran de una lista. */
        private fun old(code: String): Avatar? {
            val digits = ('0'..'9') + ('a'..'z') + ('A'..'Z')
            val order = Feature.entries - setOf(Feature.BEARD_COLOR, Feature.TRIM_COLOR, Feature.EAR_SIDE)
            var look = Avatar("0".repeat(length))
            order.forEachIndexed { index, feature ->
                val value = digits.indexOf(code[index])
                look = if (feature.isColor) {
                    val colors = if (feature == Feature.EYE_COLOR) EyeColors.take(6) else if (feature == Feature.HAIR_COLOR || feature == Feature.STREAK_COLOR) HairColors else ClothColors
                    look.with(feature, colors.getOrNull(value) ?: return null)
                } else {
                    look.with(feature, value.takeIf { it in feature.options } ?: return null)
                }
            }
            // La barba era del color del pelo, y los detalles, blancos salvo en una prenda blanca.
            return look.with(Feature.BEARD_COLOR, look[Feature.HAIR_COLOR])
                .with(Feature.TRIM_COLOR, if (look.color(Feature.TOP_COLOR) == ClothColors[WHITE_CLOTH]) ClothColors[5] else TrimColors.first())
        }

        private const val OLD_LENGTH = 18
        private const val WHITE_CLOTH = 8

        /** Los primeros de [HairColors] son los colores de pelo de siempre. */
        private const val PLAIN_HAIR = 7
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
            (if (pose == Pose.JUMP) "jump" else "legs") + "${if (avatar.coversLegs) 0 else avatar[Feature.LEGS]}.$view", "top${avatar[Feature.TOP]}.$view", "head.$view", "mark${avatar[Feature.MARK]}.$view",
            "mouth${avatar[Feature.MOUTH]}.$view", "beard${avatar[Feature.BEARD]}.$view", "eyes${avatar[Feature.EYES]}.$view",
            // Las gafas, por debajo del flequillo.
            "glasses${avatar[Feature.GLASSES]}.$view", "hair$hair.$view", "ear${avatar[Feature.EARRING]}.$view", "hat${avatar[Feature.HAT]}.$view",
        )
        val palette = palette(avatar, Feature.HAIR_COLOR)
        val streaks = palette(avatar, Feature.STREAK_COLOR)
        val beard = palette(avatar, Feature.BEARD_COLOR)
        val streak = avatar[Feature.STREAK]
        val side = avatar[Feature.EAR_SIDE]
        val pixels = IntArray(SPRITE_WIDTH * SPRITE_HEIGHT)
        val arms = mutableListOf<Pair<Int, Int>>()
        for (name in names) layers[name]?.paint { x, y, letter ->
            val at = y * SPRITE_WIDTH + x
            // De perfil se ve su oreja izquierda.
            if (side > 0 && name.startsWith("ear") && if (facing == Facing.SIDE) side == 2 else (side == 1) != (if (facing == Facing.UP) x < 12 else x >= 12)) return@paint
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
            val dyed = name.startsWith("hair") && when (streak) {
                1 -> y >= 14 || y <= 3
                2 -> if (facing == Facing.UP) x < 12 else x >= 12
                3 -> facing != Facing.UP && x in 7..9
                4 -> ((if (facing == Facing.UP) 23 - x else x) + y / 5) % 6 < 2
                5 -> name.endsWith("back") || facing != Facing.DOWN && y >= 15
                6 -> if (facing == Facing.DOWN) x <= 6 || x >= 17 else facing == Facing.SIDE && x <= 12 && y >= 10
                else -> false
            }
            pixels[at] = when (letter) {
                // El sombrero aplasta el pelo.
                'x' -> 0
                // Un cristal.
                'c' -> lerp(Color(pixels[at]), Color(0xFFC8EBFF), 0.5f).toArgb()
                else -> (if (dyed) streaks else if (name.startsWith("beard")) beard else palette).getValue(letter)
            }
        }
        arms.forEach { (at, color) -> pixels[at] = color }
        return image(pixels, SPRITE_WIDTH, SPRITE_HEIGHT).also { avatars.put(key, it) }
    }

    /** Algo del mapa, recortado, o un icono de los botones. */
    fun scenery(name: String) = drawing(if (name.startsWith("ui.")) name else "map.$name")

    fun drawing(name: String): ImageBitmap = scenery.getOrPut(name) {
        val layer = layers.getValue(name)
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

    /** Si alguna vista de [name] se pinta con una de las [letters], que son las de un color. */
    fun uses(name: String, letters: String) = Facing.entries.any { view -> layers["$name.${view.layer}"]?.rows?.any { it in letters } == true }

    private fun palette(avatar: Avatar, hairColor: Feature): Map<Char, Int> {
        val skin = SkinColors[avatar[Feature.SKIN]]
        val shade = lerp(skin, Color(0xFF8A3A3A), 0.28f)
        val hair = avatar.color(hairColor)
        val top = avatar.color(Feature.TOP_COLOR)
        val trim = avatar.color(Feature.TRIM_COLOR)
        val legs = avatar.color(Feature.LEGS_COLOR)
        val hat = avatar.color(Feature.HAT_COLOR)
        val eyes = avatar.color(Feature.EYE_COLOR)
        return FixedColors.mapValues { it.value.toArgb() } + mapOf(
            'S' to skin, 's' to shade, 'm' to lerp(skin, Color(0xFF7A2A3A), 0.62f),
            'H' to hair, 'h' to lerp(hair, Color(0xFF322458), 0.3f), 'L' to lerp(hair, Color.White, 0.32f), 'k' to lerp(hair, Color(0xFF241831), 0.84f),
            'T' to top, 't' to lerp(top, Night, 0.34f), 'U' to trim, 'u' to lerp(trim, Night, 0.22f),
            // Con una prenda de una pieza se ven las piernas.
            'P' to (if (avatar.coversLegs) skin else legs), 'p' to (if (avatar.coversLegs) shade else lerp(legs, Night, 0.34f)),
            'G' to hat, 'g' to lerp(hat, Night, 0.34f), 'E' to eyes, 'e' to lerp(eyes, Color.White, 0.5f),
        ).mapValues { it.value.toArgb() }
    }

    companion object {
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

private val WholeBody = part(0, 0, SPRITE_WIDTH, SPRITE_HEIGHT)

/** El personaje, o el trozo que se diga, sin suavizar los píxeles y todos del mismo tamaño. De cuerpo entero se apoya abajo. */
@Composable
fun AvatarSprite(avatar: Avatar, modifier: Modifier = Modifier, facing: Facing = Facing.DOWN, pose: Pose = Pose.STAND, crop: IntRect = WholeBody) {
    val image = rememberSprites().avatar(avatar, facing, pose)
    Canvas(modifier) {
        val scale = minOf(size.width / crop.width, size.height / crop.height).toInt().coerceAtLeast(1)
        val shown = crop.size * scale
        val place = IntOffset(((size.width - shown.width) / 2).toInt(), ((size.height - shown.height) / if (crop == WholeBody) 1 else 2).toInt())
        drawImage(image, crop.topLeft, crop.size, place, dstSize = shown, filterQuality = FilterQuality.None)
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
