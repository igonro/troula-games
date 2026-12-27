package io.github.igonro.troulagames

import android.graphics.Bitmap
import android.graphics.Canvas
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// El dado del Modo Esmorga: un cubo con volumen que gira sobre la cabeza hasta que quien juega salta y le da. En web.html se hace igual.

/** Lo que gira hasta el golpe y lo que se queda quieto para leer el número. */
const val ROLL_MS = 850L
const val ROLLED_MS = 1_050L

/** Lado del dibujo del cubo y cuánto mide, a cada lado del centro, lo que se ve en él. */
private const val SIDE = 64
private const val HALF = 1.42f

/** Radianes que gira cada segundo. */
private const val SPIN = 11f

private typealias Vector = FloatArray

private fun vector(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
private fun dot(a: Vector, b: Vector) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
private fun cross(a: Vector, b: Vector) = vector(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
private fun unit(a: Vector) = sqrt(dot(a, a)).let { vector(a[0] / it, a[1] / it, a[2] / it) }

// X va a la derecha, y hacia quien mira y z hacia arriba. Se mira desde 41 grados de altura.
private val Eye = (41 * PI / 180).let { vector(0f, cos(it).toFloat(), sin(it).toFloat()) }
private val Up = vector(0f, -Eye[2], Eye[1])
private val Light = unit(vector(-0.55f, 0.12f, 0.83f))

private val Tones = intArrayOf(0xA89BB4, 0xCFC6CF, 0xEFE9E0, 0xFFFAF0, 0xFFFFFF)
private const val INK = 0x2B2036

/** Una cara del cubo o uno de sus cantos matados, a [far] del centro. [up] es hacia dónde queda derecho su número. */
private class Facet(normal: Vector, val far: Float, val up: Vector? = null) {
    val normal = unit(normal)
}

/** Primero las cuatro que dan la vuelta, en el orden en que se ven; después, la de arriba y la de abajo, y los cantos. */
private val Facets = buildList {
    val high = vector(0f, 0f, 1f)
    listOf(vector(0f, 1f, 0f), vector(-1f, 0f, 0f), vector(0f, -1f, 0f), vector(1f, 0f, 0f)).forEach { add(Facet(it, 0.8f, high)) }
    add(Facet(high, 0.8f))
    add(Facet(vector(0f, 0f, -1f), 0.8f))
    for (a in listOf(-1f, 1f)) for (b in listOf(-1f, 1f)) {
        listOf(vector(a, b, 0f), vector(a, 0f, b), vector(0f, a, b)).forEach { add(Facet(it, 1.04f)) }
        for (c in listOf(-1f, 1f)) add(Facet(vector(a, b, c), 1.2f))
    }
}

/** Cifras de 5 por 7. */
private val Digits = listOf(
    ".###.#...##..###.#.###..##...#.###.", "..#...##....#....#....#....#...###.", ".###.#...#....#...#...#...#...#####", "####.....#....#.###.....#....#####.", "...#...##..#.#.#..#.#####...#....#.",
    "######....####.....#....##...#.###.", ".###.#....#....####.#...##...#.###.", "#####....#...#...#...#....#....#...", ".###.#...##...#.###.#...##...#.###.", ".###.#...##...#.####....#....#.###.",
)

/** Un número en siete filas. El uno del 10 es más estrecho. */
private val Numbers = List(11) { number ->
    List(7) { y -> "$number".map { digit -> Digits[digit.digitToInt()].substring(y * 5, y * 5 + 5).let { if (number > 9 && digit == '1') it.substring(1, 4) else it } }.joinToString(".") }
}

/** La cara que mira al frente a los [ms] de empezar a girar, contando vueltas. */
fun dieTurn(ms: Float) = floor((ms.coerceAtMost(ROLL_MS.toFloat()) / 1000 * SPIN + PI.toFloat() / 4) / (PI.toFloat() / 2)).toInt()

/** Lo que salta, de 0 a 1, quien le da al dado. */
fun dieJump(ms: Float) = ((ms - ROLL_MS) / 200).let { if (abs(it) < 1) 1 - it * it else 0f }

/** Un dado, con su dibujo reutilizado en cada fotograma. */
class Die(private val seed: Int) {
    private val pixels = IntArray(SIDE * SIDE)
    private val seen = IntArray(SIDE * SIDE)
    private val image = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
    private val box = android.graphics.RectF()

    /** Lo pinta sobre alguien con los pies en [feet]. [value] sale a los [ROLL_MS] del comienzo y [pixel] es lo que mide un píxel de los personajes. */
    fun draw(canvas: Canvas, tools: android.graphics.Paint, value: Int, ms: Float, x: Float, feet: Float, pixel: Float) {
        val after = (ms - ROLL_MS).coerceAtLeast(0f)
        paint(value, ms, after)
        val pop = if (after > 0 && after < 260) sin(after / 260 * PI.toFloat()) else 0f
        val squash = if (after > 0 && after < 110) 0.22f * (1 - after / 110) else 0f
        val float = if (after > 0) 0f else sin(ms / 160) * 1.2f
        // Cerca del borde de arriba baja lo justo para que se vea entero.
        val y = (feet - (50 + pop * 10 + float) * pixel).coerceAtLeast(19 * pixel)
        val half = 23 * pixel
        box.set(x - half * (1 + squash), y - half * (1 - squash), x + half * (1 + squash), y + half * (1 - squash))
        canvas.drawBitmap(image, null, box, tools)
        val spark = after / 280
        if (spark <= 0 || spark >= 1) return
        val old = tools.color
        repeat(10) { i ->
            val angle = i * 0.628f + 0.5f
            val far = (12 + 24 * spark) * pixel
            val size = (1 - spark) * 1.6f * pixel
            val sparkX = x + cos(angle) * far
            val sparkY = y + sin(angle) * far
            tools.color = if (i % 2 == 0) 0xFFFFE267.toInt() else 0xFFFFFFFF.toInt()
            canvas.drawRect(sparkX - size * 2, sparkY - size / 2, sparkX + size * 2, sparkY + size / 2, tools)
            canvas.drawRect(sparkX - size / 2, sparkY - size * 2, sparkX + size / 2, sparkY + size * 2, tools)
        }
        tools.color = old
    }

    /** Una cara tal como queda al girar, lista para saber qué hay en cada punto sin crear objetos. */
    private class Shown(val id: Int, side: Facet, turned: Vector, up: Vector?, val number: Int) {
        val far = side.far
        val x = turned[0]
        val y = dot(turned, Up)
        val z = dot(turned, Eye)
        private val light = dot(turned, Light)
        val base = 1.1f + light * 2.6f + if (side.far > 0.8f) 0.7f else 0f
        val ink = (0.8f + 0.2f * light.coerceAtLeast(0f)).let { k -> tint(INK) { it * k } }
        private val right = up?.let { cross(turned, it) }
        val right0 = right?.get(0) ?: 0f
        val right1 = right?.let { dot(it, Up) } ?: 0f
        val right2 = right?.let { dot(it, Eye) } ?: 0f
        val up0 = up?.get(0) ?: 0f
        val up1 = up?.let { dot(it, Up) } ?: 0f
        val up2 = up?.let { dot(it, Eye) } ?: 0f
    }

    private fun paint(value: Int, ms: Float, after: Float) {
        val spin = if (after > 0) 0f else ms / 1000 * SPIN
        val turn = dieTurn(ms)
        val wobble = if (after > 0) sin(after / 45) * exp(-after / 130) * 0.35f else 0f
        val tilt = 0.3f + 0.33f * (after / 120).coerceAtMost(1f)
        // Primero gira sobre sí mismo, después se tambalea y al final se inclina hacia quien mira.
        fun turned(v: Vector): Vector {
            val x = v[0] * cos(spin) - v[1] * sin(spin)
            val y = v[0] * sin(spin) + v[1] * cos(spin)
            val x2 = x * cos(wobble) + v[2] * sin(wobble)
            val z = -x * sin(wobble) + v[2] * cos(wobble)
            return vector(x2, y * cos(tilt) - z * sin(tilt), y * sin(tilt) + z * cos(tilt))
        }
        // Las caras cambian de número cuando no se ven.
        fun number(face: Int) = if (after > 0) (if (face == 0) value else 1 + (seed + face * 3) % 10) else 1 + Math.floorMod((Math.floorDiv(turn - face + 2, 4) * 4 + face) * 7 + seed, 10)
        val shown = Facets.mapIndexed { i, side -> Shown(i, side, turned(side.normal), side.up?.let(::turned), if (i < 4) number(i) else 0) }
        val front = shown.filter { it.z > 1e-4f }
        val back = shown.filter { it.z <= 1e-4f }
        val step = 2 * HALF / SIDE
        pixels.fill(0)
        seen.fill(-1)
        for (row in 0 until SIDE) for (column in 0 until SIDE) {
            val u = (column + 0.5f) * step - HALF
            val v = HALF - (row + 0.5f) * step
            if (u * u + v * v > 1.9f) continue
            var near = 9f
            var hit = front.first()
            for (it in front) {
                val z = (it.far - it.x * u - it.y * v) / it.z
                if (z < near) {
                    near = z
                    hit = it
                }
            }
            if (back.any { it.x * u + it.y * v + it.z * near > it.far }) continue
            val at = row * SIDE + column
            seen[at] = hit.id
            var color = Tones[(hit.base + ((column * 7 + row * 13) % 11 - 5) * 0.025f).roundToInt().coerceIn(0, 4)]
            if (hit.number > 0) {
                val rows = Numbers[hit.number]
                val x = floor((hit.right0 * u + hit.right1 * v + hit.right2 * near) / DOT + rows[0].length / 2f).toInt()
                val y = floor(-(hit.up0 * u + hit.up1 * v + hit.up2 * near) / DOT + 3.5f).toInt()
                if (rows.getOrNull(y)?.getOrNull(x) == '#') color = hit.ink
            }
            pixels[at] = 0xFF000000.toInt() or color
        }
        // Aristas claras entre las caras y un contorno oscuro alrededor.
        for (y in 1 until SIDE - 1) for (x in 1 until SIDE - 1) {
            val at = y * SIDE + x
            val id = seen[at]
            val right = seen[at + 1]
            val below = seen[at + SIDE]
            if (id >= 0) {
                if (right >= 0 && right != id || below >= 0 && below != id) pixels[at] = 0xFF000000.toInt() or tint(pixels[at]) { (it + 255 * 1.2f) / 2.2f }
            } else if (right >= 0 || below >= 0 || seen[at - 1] >= 0 || seen[at - SIDE] >= 0) pixels[at] = 0xFF000000.toInt() or INK
        }
        image.setPixels(pixels, 0, SIDE, 0, 0, SIDE, SIDE)
    }

    private companion object {
        /** Lo que mide cada punto de las cifras. */
        const val DOT = 0.155f
    }
}

private inline fun tint(color: Int, change: (Float) -> Float) =
    (change((color shr 16 and 255).toFloat()).toInt() shl 16) or (change((color shr 8 and 255).toFloat()).toInt() shl 8) or change((color and 255).toFloat()).toInt()
