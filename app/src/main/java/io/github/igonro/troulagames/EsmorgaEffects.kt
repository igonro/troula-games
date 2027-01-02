package io.github.igonro.troulagames

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

// Lo que da vida al mapa del Modo Esmorga: el agua, la noche, la luz del faro, las chispas, las castañas que vuelan… En web.html se hace igual.
// Con los dibujos en «ligera» solo queda lo que hace falta para entender lo que pasa.

/** Cuándo llega el agua, el río o quien sea al acabar la ronda, en segundos. */
const val EVENT_DELAY = 1.3f

/** Cuándo echa a andar la Santa Compaña, ya de noche, y lo que tarda en cada casilla. */
const val GHOST_DELAY = 0.9f
const val GHOST_STEP = 0.7f

/** Cuándo deja de girar el faro. */
private const val BEAM_STOPS = 2.6f

/** Cuándo se acaba de pagar una vieira. */
private const val PAID = 1.4f

/** Los tonos con los que oscurece alrededor de la Santa Compaña. */
private const val NIGHT_STEPS = 5

private const val RED = 0xFFFF8A7A.toInt()
private const val GREEN = 0xFF9BDC6E.toInt()
private const val FOAM = 0xFFEAF7FF.toInt()

/** Un número de 0 a 1 que parece al azar, pero siempre es el mismo. */
private fun hash(i: Int, k: Int): Float {
    val value = sin(i * 12.9898f + k * 78.233f) * 43_758.547f
    return value - floor(value)
}

private fun fraction(x: Float) = x - floor(x)
private fun part(t: Float, from: Float, to: Float) = ((t - from) / (to - from)).coerceIn(0f, 1f)
fun smooth(t: Float) = t * t * (3 - 2 * t)

/** Agua en bandas de cinco tonos, que se repite sin que se note el corte. */
private fun water(tones: IntArray): Shader {
    val width = 48
    val height = 96
    fun noise(x: Int, y: Int, columns: Int, rows: Int, seed: Int): Float {
        val u = x * columns / width.toFloat()
        val v = y * rows / height.toFloat()
        fun corner(dx: Int, dy: Int) = hash((v.toInt() + dy) % rows * columns + (u.toInt() + dx) % columns, seed)
        val a = smooth(u % 1)
        val b = smooth(v % 1)
        return (corner(0, 0) * (1 - a) + corner(1, 0) * a) * (1 - b) + (corner(0, 1) * (1 - a) + corner(1, 1) * a) * b
    }
    val pixels = IntArray(width * height) { at ->
        val n = noise(at % width, at / width, 9, 6, 4) * 0.66f + noise(at % width, at / width, 13, 9, 9) * 0.34f
        tones[if (n > 0.7f) 4 else if (n > 0.6f) 3 else if (n > 0.4f) 2 else if (n > 0.24f) 1 else 0]
    }
    return BitmapShader(Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
}

/** El mar en calma y el agua revuelta de la riada. */
internal class Waters {
    val sea by lazy { water(intArrayOf(0xFF1F5F9E.toInt(), 0xFF2873B4.toInt(), 0xFF338AC8.toInt(), 0xFF4BA6DA.toInt(), 0xFF86CBEA.toInt())) }
    val wild by lazy { water(intArrayOf(0xFF3A7A92.toInt(), 0xFF4F98AA.toInt(), 0xFF74B6C0.toInt(), 0xFFA8D8DC.toInt(), 0xFFFFFFFF.toInt())) }
    val paint = Paint().apply { isFilterBitmap = false }
}

/** Una mota cuadrada, levantada [up] píxeles de los dibujos. [pixel] es lo que miden ahí en la pantalla. */
private fun MapPainter.mote(x: Float, y: Float, up: Float, size: Float, color: Int, pixel: Float, alpha: Float = 1f) {
    if (size <= 0) return
    val half = size * pixel / 2
    val left = screenX(x)
    val top = screenY(y) - up * pixel
    tools.shape.color = color
    tools.shape.alpha = (255 * alpha).toInt().coerceIn(0, 255)
    canvas.drawRect(left - half, top - half, left + half, top + half, tools.shape)
}

/** Un texto con borde sobre el mapa, que se lee también de lejos. */
private fun MapPainter.sign(text: String, x: Float, y: Float, up: Float, color: Int, alpha: Float = 1f, big: Float = 1f) {
    if (alpha <= 0) return
    val pixel = pixelAt(y)
    tools.text.textSize = maxOf(18 * density, 9 * pixel) * big
    val left = screenX(x)
    val top = screenY(y) - up * pixel
    tools.text.style = Paint.Style.STROKE
    tools.text.strokeWidth = tools.text.textSize / 4
    tools.text.strokeJoin = Paint.Join.ROUND
    tools.text.color = 0xFF2B2036.toInt()
    tools.text.alpha = (255 * alpha).toInt()
    canvas.drawText(text, left, top, tools.text)
    tools.text.style = Paint.Style.FILL
    tools.text.color = color
    tools.text.alpha = (255 * alpha).toInt()
    canvas.drawText(text, left, top, tools.text)
    tools.text.alpha = 255
}

/** [count] castañas que saltan de un sitio a otro, una detrás de otra desde el segundo [start]. [up] y [upTo] son los píxeles a los que salen y llegan. */
private fun MapPainter.flow(from: Pair<Float, Float>, to: Pair<Float, Float>, count: Int, start: Float, up: Float, upTo: Float, high: Float = 18f) {
    repeat(count) { i ->
        val t = part(scene.age, start + i * 0.09f, start + 0.6f + i * 0.09f)
        if (t <= 0 || t >= 1) return@repeat
        val e = scene.scaleAt(from.second)
        val sway = sin(t * PI.toFloat()) * (hash(i, 1) - 0.5f) * 40 * e
        stand("ui.castana", from.first + (to.first - from.first) * t + sway, from.second + (to.second - from.second) * t, 0.5f, up + (upTo - up) * t + sin(t * PI.toFloat()) * (high + 10 * hash(i, 2)))
    }
}

/** El número que gana o pierde alguien, que sube desde su cabeza. */
private fun MapPainter.gain(amount: Int, side: Int, start: Float, up: Float = 40f) {
    val t = scene.age - start
    if (t <= 0 || t >= 2) return
    val (x, y) = scene.places[side]
    sign(if (amount < 0) "−${-amount}" else "+$amount", x, y, up + t * 7, if (amount < 0) RED else GREEN, part(t, 0f, 0.15f) * (1 - part(t, 1.6f, 2f)))
}

// ——— Bajo las casillas ———

/** La luz del faro, que da vueltas y se queda en el cabo de esta ronda, y la del fuego de las hogueras. */
internal fun MapPainter.paintLight() {
    if (game.land == Land.COSTADAMORTE) {
        val zone = map.zones["cabo${game.level}"] ?: return
        val (x, y) = map.points["faro"] ?: return
        val settled = if (event) part(scene.age, BEAM_STOPS - 0.2f, BEAM_STOPS + 0.4f) else 1f
        val left = zone.minOf { it.first }
        val top = zone.minOf { it.second }
        val half = (zone.maxOf { it.first } - left) / 2
        val tall = (zone.maxOf { it.second } - top) / 2
        val shine = ((125 + 12 * sin(scene.time * 2)) * settled).toInt() shl 24 or 0xFFE9A8
        canvas.save()
        canvas.scale(1f, tall / half, screenX(left + half), screenY(top + tall))
        glow(left + half, top + tall, half * 1.35f, shine)
        glow(left + half, top + tall, half, shine)
        canvas.restore()
        if (settled < 1) {
            // El mapa se ve inclinado, así que el haz recorre un óvalo. Frena al llegar al cabo.
            val goal = atan2((zone.map { it.second }.average().toFloat() - y) / 0.7f, zone.map { it.first }.average().toFloat() - x)
            val rest = 1 - part(scene.age, 0f, BEAM_STOPS)
            val angle = goal - rest * (1 + rest) / 2 * 4 * PI.toFloat()
            val far = 900 * unit
            fun edge(turn: Float) = screenX(x + cos(angle + turn) * far) to screenY(y + sin(angle + turn) * far * 0.7f)
            val beam = Path().apply { moveTo(screenX(x), screenY(y)); edge(-0.2f).let { lineTo(it.first, it.second) }; edge(0.2f).let { lineTo(it.first, it.second) }; close() }
            tools.shape.shader = RadialGradient(screenX(x), screenY(y), far * 0.75f * camera.zoom, 0xD9FFF3C4.toInt(), 0x00FFF3C4, Shader.TileMode.CLAMP)
            tools.shape.alpha = (255 * (1 - settled)).toInt()
            canvas.drawPath(beam, tools.shape)
            tools.shape.shader = null
        }
        glow(x, y, 46 * unit, 0xCCFFF3C4.toInt())
    }
    if (game.land == Land.RIAZOR && quality != Quality.LIGHT) fires { x, y -> glow(x, y - 12 * unit, (62 + sin(scene.time * 7 + x) * 3) * unit, 0x66FFA040) }
}

/** La marea que sube, la riada y el río que corre. */
internal fun MapPainter.paintWater() {
    val lines = game.notes.map { it.line }
    if (event && (Phrase.TIDE in lines || Phrase.TIDE_EMPTY in lines)) flood("praia", up = true)
    if (event && (Phrase.FLOOD in lines || Phrase.FLOOD_EMPTY in lines)) flood("canon", up = false)
    if (game.land == Land.MINO) river(rushes = event && Phrase.RIVER in lines)
}

private fun MapPainter.flood(zone: String, up: Boolean) {
    val points = map.zones[zone].orEmpty().ifEmpty { return }
    val top = points.minOf { it.second }
    val bottom = points.maxOf { it.second }
    val come = smooth(part(scene.age, 0.2f, EVENT_DELAY))
    val leave = part(scene.age, 3.1f, 4.3f)
    val foam = camera.zoom * unit
    val from = screenY(if (up) bottom + (top - bottom) * come * (1 - leave) else top + (bottom - top) * leave)
    val to = screenY(if (up) bottom + 40 * unit else top + (bottom - top) * come)
    canvas.save()
    canvas.clipRect(0f, from - 8 * foam, wide, to + 8 * foam)
    if (!up) {
        // La espuma de las orillas, a saltos.
        canvas.save()
        canvas.clipRect(0f, from, wide, to)
        tools.shape.color = FOAM
        val now = (scene.time * 7).toInt()
        points.forEachIndexed { i, (x, y) ->
            val (endX, endY) = points[(i + 1) % points.size]
            val count = (hypot(endX - x, endY - y) / (7 * unit)).toInt().coerceAtLeast(1)
            repeat(count) { at ->
                val seed = i * 99 + at
                val half = (4 + 7 * hash(seed, now % 5)) * foam
                val left = screenX(x + (endX - x) * at / count) + (hash(seed, 7) - 0.5f) * 8 * foam
                val middle = screenY(y + (endY - y) * at / count)
                canvas.drawRect(left - half, middle - half, left + half, middle + half, tools.shape)
            }
        }
        canvas.restore()
    }
    if (!up) canvas.clipPath(zonePath(zone))
    // La riada corre hacia abajo muy deprisa y la marea, tumbada, sube despacio.
    val shader = if (up) tools.waters.sea else tools.waters.wild
    val block = 2.4f * foam
    val high = if (up) block * 0.6f else block
    tools.matrix.setScale(if (up) block * 2 else block, high)
    tools.matrix.postTranslate(screenX(0f), screenY(0f) + scene.time * (if (up) -12 else 90) * foam % (96 * high))
    shader.setLocalMatrix(tools.matrix)
    tools.waters.paint.shader = shader
    tools.waters.paint.alpha = 235
    // Por abajo se funde a escalones con el mar del dibujo.
    val fade = 8 * foam
    val solid = if (up) screenY(bottom) else to
    canvas.drawRect(0f, from, wide, solid, tools.waters.paint)
    if (up) repeat(4) { i ->
        tools.waters.paint.alpha = 235 * (4 - i) / 5
        canvas.drawRect(0f, maxOf(from, solid + i * fade), wide, solid + (i + 1) * fade, tools.waters.paint)
    }
    tools.shape.color = FOAM
    // La cresta, a escalones y con ondas.
    val step = 5 * foam
    val crest = if (up) from else to
    var x = 0f
    while (x < wide) {
        val y = crest + sin(x / step * 0.45f + scene.time * 5) * 3 * foam + hash((x / step).toInt(), (scene.time * 6).toInt()) * 3 * foam
        canvas.drawRect(x, y - 4 * foam, x + step, y + 3 * foam, tools.shape)
        if (up) canvas.drawRect(x, y + 7 * foam, x + step * 0.7f, y + 9 * foam, tools.shape)
        x += step
    }
    canvas.restore()
    // Salpicaduras.
    if (quality == Quality.LIGHT || come < 1 || leave > 0.5f) return
    val left = points.minOf { it.first }
    val right = points.maxOf { it.first }
    repeat(26) { i ->
        val t = fraction(scene.time * 1.6f + hash(i, 3))
        val y = if (up) top + 6 * unit else bottom - 12 * unit
        mote(left + (right - left) * (0.1f + 0.8f * hash(i, 1)), y, sin(t * PI.toFloat()) * 16, 1.8f, if (i % 3 > 0) FOAM else 0xFFA8D8DC.toInt(), pixelAt(y))
    }
}

/** Reflejos que bajan con la corriente. Al acabar la ronda va mucho más rápido y salpica a quien arrastra. */
private fun MapPainter.river(rushes: Boolean) {
    if (quality == Quality.LIGHT && !rushes) return
    tools.shape.style = Paint.Style.STROKE
    scene.river.forEachIndexed { index, (from, to) ->
        val dx = to.first - from.first
        val dy = to.second - from.second
        repeat(if (rushes) 6 else 3) { i ->
            val seed = index * 8 + i
            val t = fraction(scene.time * (if (rushes) 1.5f else 0.35f) + hash(seed, 1))
            val aside = (hash(seed, 2) - 0.5f) * 0.32f
            val x = from.first + dx * t - dy * aside
            val y = from.second + dy * t + dx * aside
            val long = if (rushes) 0.2f else 0.1f
            tools.shape.color = if (i % 2 == 0) 0xFFE8F9FF.toInt() else 0xFF8FDCE8.toInt()
            tools.shape.alpha = (200 * sin(t * PI.toFloat())).toInt()
            tools.shape.strokeWidth = 2.4f * unit * camera.zoom
            canvas.drawLine(screenX(x), screenY(y), screenX(x + dx * long), screenY(y + dy * long), tools.shape)
        }
    }
    tools.shape.style = Paint.Style.FILL
}

// ——— Entre las casillas y la gente ———

/** Cae la noche alrededor de la Santa Compaña, a escalones. */
internal fun MapPainter.paintNight() {
    if (!event || game.land != Land.TEIXIDO || game.path.isEmpty()) return
    val dark = part(scene.age, 0f, GHOST_DELAY) * (1 - (eventMs(game) / 1000f).let { part(scene.age, it - 0.6f, it) })
    val (x, y) = scene.ghosts
    // Con anillos lisos, que pesan menos que un degradado con tantos saltos. El último llega hasta donde haga falta.
    tools.shape.color = 0xFF121036.toInt()
    tools.shape.style = Paint.Style.STROKE
    val far = 190 * unit * camera.zoom
    repeat(NIGHT_STEPS) { i ->
        fun edge(step: Int) = if (step == 0) 0f else if (step == NIGHT_STEPS) (wide + tall) * 2 else far * (0.35f + 0.65f * step / NIGHT_STEPS)
        tools.shape.alpha = (255 * dark * (0.12f + 0.56f * i / (NIGHT_STEPS - 1))).toInt()
        tools.shape.strokeWidth = edge(i + 1) - edge(i)
        canvas.drawCircle(screenX(x), screenY(y), (edge(i) + edge(i + 1)) / 2, tools.shape)
    }
    tools.shape.style = Paint.Style.FILL
    if (quality == Quality.LIGHT) return
    repeat(16) { i ->
        val t = fraction(scene.time * 0.5f + hash(i, 2))
        mote(x + (hash(i, 5) - 0.5f) * 60 * unit, y, 4 + t * 26, 1.8f * (1 - t * 0.5f), if (t > 0.6f) 0xFF3A9A9A.toInt() else 0xFF9ADFE8.toInt(), pixelAt(y))
    }
}

// ——— Con la gente, de atrás adelante ———

/** Las llamas que saltan de una hoguera. */
internal fun MapPainter.sparks(x: Float, y: Float) {
    if (quality == Quality.LIGHT) return
    val pixel = pixelAt(y)
    repeat(12) { i ->
        val t = fraction(scene.time * (0.9f + hash(i, 6) * 0.7f) + hash(i, 4))
        val color = if (t < 0.25f) 0xFFFFF6B8 else if (t < 0.5f) 0xFFFFD24A else if (t < 0.75f) 0xFFFF9A28 else 0xFFE2601C
        mote(x + sin(i * 2.4f + scene.time * 6) * (1 - t) * 6 * scene.scaleAt(y), y, 10 + t * 32, 1.9f * (1 - t * 0.65f), color.toInt(), pixel)
    }
}

/** Tres frisonas y su ganadero, que cruzan con toda la calma por delante de quien no puede pasar. Vuelven cada poco. */
internal fun MapPainter.cows(x: Float, y: Float) {
    val e = scene.scaleAt(y)
    val t = scene.age % COWS_CROSS
    repeat(4) { i ->
        val at = x + (95 + i * 38 - t * 42) * e
        val feet = y + (9 + i % 2 * 5) * e
        if (abs(at - x) < 130 * e) stand(if (i < 3) "vaca" else "ganadero", at, feet, if (i < 3) 1f else 0.9f, abs(sin(t * 7 + i)) * 1.6f, shadow = true, mirrored = true)
    }
}

/** Lo que tardan en pasar las vacas y las siguientes en llegar. */
const val COWS_CROSS = 7.5f

/** Lo que levanta quien va en algo: nieve el trineo, espuma la dorna y polvo y humo el tractor. */
internal fun MapPainter.wake(kind: String) {
    if (quality == Quality.LIGHT) return
    val colors = when (kind) {
        "trineo" -> intArrayOf(0xFFFFFFFF.toInt(), 0xFFB8CBE6.toInt())
        "dorna" -> intArrayOf(0xFFE8F9FF.toInt(), 0xFF9BD8EE.toInt())
        else -> intArrayOf(0xFF9C7348.toInt(), 0xFFDFCDA3.toInt())
    }
    scene.trail.forEachIndexed { i, (x, y, born) ->
        val t = (scene.time - born) / TRAIL
        if (t < 1) mote(x + (hash(i, 2) - 0.5f) * 14 * scene.scaleAt(y), y + 2, sin(t * PI.toFloat()) * 11 * hash(i, 3), 2.4f * (1 - t * 0.6f), colors[i % 2], pixelAt(y))
    }
    if (kind != "tractor") return
    val (x, y) = scene.places[game.current]
    repeat(6) { i ->
        val t = fraction(scene.time * 1.5f + hash(i, 1))
        mote(x + (if (scene.mirrored) 9 else -9) * scene.scaleAt(y), y, 34 + t * 24, 1.6f + t * 1.4f, if (t < 0.4f) 0xFF8490A0.toInt() else 0xFFDCDFE6.toInt(), pixelAt(y), 1 - t * 0.6f)
    }
}

/** Los segundos que se ve cada mota de una estela. */
const val TRAIL = 0.7f

/** El dibujo del arca: cerrada, abriéndose, abierta mientras reparte y vacía. */
internal fun MapPainter.chest(): String {
    if (game.phase != Phase.LAND || game.tile != Tile.CHEST || game.notes.none { it.line == Phrase.CHEST }) return if (game.chest) "arca" else "arca.vacia"
    val t = scene.age
    return if (t < 0.5f) "arca" else if (t < 0.8f) "arca.abriendo" else if (t < 2.4f) "arca.abierta" else "arca.vacia"
}

// ——— Por encima de todo ———

/** Lo que gana o pierde la gente: castañas que vuelan y números que suben. */
internal fun MapPainter.paintGains() {
    if (event) game.notes.forEach { note ->
        // A quienes comparten casilla les vale un solo número.
        val signs = note.who.distinctBy { game.sides[it].square }
        when (note.line) {
            Phrase.TIDE, Phrase.FLOOD -> note.who.forEach { side ->
                val (x, y) = scene.places[side]
                repeat(3) { i -> flow(x to y, x + (i - 1) * 30 * unit to y + 26 * unit, 1, EVENT_DELAY + i * 0.1f, 20f, 0f) }
                if (side in signs) gain(-note.amount, side, EVENT_DELAY)
            }
            Phrase.GHOSTS -> note.who.forEach { side ->
                val met = GHOST_DELAY + (game.path.indexOf(game.sides[side].square) + 0.6f) * GHOST_STEP
                flow(scene.places[side], scene.ghosts, 3, met, 22f, 16f)
                if (side in signs) gain(-note.amount, side, met)
            }
            Phrase.APALPADOR -> note.who.forEach { side ->
                val (x, y) = scene.places[side]
                flow(x + 17 * scene.scaleAt(y) to y, x to y, 4, EVENT_DELAY + 0.5f, 20f, 24f)
                if (side in signs) gain(note.amount, side, EVENT_DELAY + 0.8f, 54f)
            }
            else -> Unit
        }
    }
    if (game.phase == Phase.PRIZE) paintPrize()
    // Lo que se saca de un arca, una batea, una poza o un tesoro.
    val found = game.notes.lastOrNull { it.line in Treasures }
    if (game.phase == Phase.LAND && found != null) {
        val me = scene.places[game.current]
        val from = (map.points["tesouro"] ?: map.points["bote"])?.let { it[0] to it[1] } ?: me
        flow(from, me, found.amount.coerceAtMost(12), 0.8f, 16f, 22f, 30f)
        gain(found.amount, game.current, 1.1f)
        if (quality != Quality.LIGHT && scene.age in 0.7f..2.4f) repeat(18) { i ->
            val t = fraction(scene.time + hash(i, 2))
            mote(from.first + (hash(i, 1) - 0.5f) * (20 + t * 30) * scene.scaleAt(from.second), from.second, 14 + t * 40, 1.6f * (1 - t), if (i % 2 == 0) 0xFFFFFDF5.toInt() else 0xFFFFD257.toInt(), pixelAt(from.second))
        }
    }
}

/** Una vieira que alguien consigue: las castañas del pago van a ella, sube dando vueltas y brilla sobre su cabeza. Si se la han traído, no paga. */
private fun MapPainter.paintPrize() {
    val bought = game.notes.lastOrNull()?.line == Phrase.STAR
    val (x, y) = scene.places[game.current]
    val e = scene.scaleAt(y)
    val pixel = pixelAt(y)
    val time = scene.age + if (bought) 0f else PAID - 0.3f
    val won = part(time, PAID, PAID + 0.6f)
    val gone = part(time, PRIZE_MS / 1000f - 0.6f, PRIZE_MS / 1000f)
    val shine = won * (1 - gone)
    val high = 8 + 34 * smooth(part(time, 0f, PAID)) + 8 * won
    val middle = high + 14
    if (shine > 0) {
        // Los rayos salen de la vieira y giran despacio.
        val far = 120 * pixel
        canvas.save()
        canvas.translate(screenX(x), screenY(y) - middle * pixel)
        canvas.rotate(scene.time * 25)
        tools.shape.color = 0xFFFFE48A.toInt()
        tools.shape.alpha = (110 * shine).toInt()
        val ray = Path().apply { lineTo(far, -far * 0.12f); lineTo(far, far * 0.12f); close() }
        repeat(10) {
            canvas.drawPath(ray, tools.shape)
            canvas.rotate(36f)
        }
        canvas.restore()
    }
    if (gone < 1) stand("vieira", x, y, (1 + won * 0.6f) * (1 - gone * 0.8f), (high + gone * 20) / ((1 + won * 0.6f) * (1 - gone * 0.8f)), turn = if (won > 0.8f) 1f else cos(time * 9))
    if (bought) repeat(STAR_PRICE) { i ->
        val t = part(time, 0.1f + i * 0.08f, 0.6f + i * 0.08f)
        if (t > 0 && t < 1) stand("ui.castana", x + (if (i % 2 == 0) -11 else 11) * sin(t * PI.toFloat()) * e, y, 0.45f, (18 + (high - 6) * t) / 0.45f)
    }
    if (shine > 0 && quality != Quality.LIGHT) repeat(24) { i ->
        val t = fraction(scene.time * 0.8f + hash(i, 1))
        val angle = hash(i, 2) * 6.28f
        mote(x + cos(angle) * (12 + t * 36) * e, y, middle + sin(angle) * t * 40, 2.2f * (1 - t), Confetti[i % 4], pixel)
    }
}

private val Confetti = intArrayOf(0xFFFFD257.toInt(), 0xFFFFFDF5.toInt(), 0xFFF07FB5.toInt(), 0xFF6FD3E8.toInt())
