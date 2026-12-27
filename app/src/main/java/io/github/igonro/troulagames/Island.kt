package io.github.igonro.troulagames

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Dibuja el mapa del Modo Esmorga: el paisaje es una imagen ya pintada, con su relieve y sus sombras, y encima van las casillas y todo
// lo que se mueve, que son dibujos pequeños de píxeles. Así cada fotograma cuesta muy poco. En web.html se hace igual.

/** Qué parte del mapa se ve de cerca, a lo ancho. En un cruce se ve más, para saber a dónde lleva cada camino. */
private const val CLOSE_WIDTH = 0.44f
private const val FORK_WIDTH = 0.64f

/** El dado cambia de cara estas veces, cada vez más despacio. */
private const val ROLL_FACES = 11
private const val ROLL_MS = 1_100L
private const val ROLLED_MS = 700L
const val HOP_MS = 330L

/** Un viaje en dorna o en trineo, y un salto de los grandes. */
private const val RIDE_MS = 1_900L
private const val LEAP_MS = 1_000L
private const val ARRIVE_MS = 300L

/** Lo que tarda en llegar el agua, el río o quien sea al acabar la ronda. */
private const val EVENT_DELAY = 1.3f
private const val GHOST_STEP = 0.7f

/** Cuánto oscurecen las sombras, de 0 a 255, y hacia dónde caen por cada unidad de altura. */
private const val SHADE = 95
private const val SHADE_X = 0.55f
private const val SHADE_Y = 0.3f

/** Reposo: las vieiras flotan, pero sin gastar batería. */
private const val IDLE_FRAME_MS = 120L

private val Edge = Color(0xFF241552)

/** Lo que tarda en recorrerse un tramo en pantalla, para que los bots esperen. */
fun walkMs(game: Esmorga) =
    (if (game.rolling) ROLL_MS + ROLLED_MS else 0) + ARRIVE_MS + (listOf(game.side.square) + game.path).zipWithNext { from, to ->
        if (game.map.ride(from, to) != null) RIDE_MS else if (game.leap) LEAP_MS else HOP_MS
    }.sum()

/** El último paisaje que se ha leído, para no volver a hacerlo en cada pantalla. */
private var lastLand: Pair<Land, Bitmap>? = null

fun landImage(context: Context, land: Land, options: BitmapFactory.Options.() -> Unit = {}): Bitmap =
    BitmapFactory.decodeResource(context.resources, land.image, BitmapFactory.Options().apply { inScaled = false; options() })

/** Desde dónde se mira: el centro, en puntos de la imagen, y los píxeles de la pantalla que mide cada uno. */
private class Camera(var x: Float, var y: Float, var zoom: Float) {
    /** Se acerca a [goal]. Devuelve si ya casi está. */
    fun follow(goal: Camera, amount: Float): Boolean {
        val still = abs(goal.x - x) + abs(goal.y - y) < 0.4f && abs(goal.zoom / zoom - 1) < 0.004f
        x += (goal.x - x) * amount
        y += (goal.y - y) * amount
        zoom += (goal.zoom - zoom) * amount
        return still
    }
}

/** Lo que se mueve en el mapa. Se cambia fuera de Compose y se vuelve a pintar con [frame]. */
private class Scene(val map: EsmorgaMap, game: Esmorga) {
    var frame by mutableIntStateOf(0)
    var camera: Camera? = null
    var goal: Camera? = null
    var time = 0f

    /** Desde cuándo se ve lo que está pasando ahora. */
    var began = 0f
    val age get() = time - began

    /** Dónde está el personaje de cada bando. */
    val places = game.sides.map { place(it.square) }.toMutableList()
    var facing = Facing.DOWN
    var mirrored = false

    /** Altura del salto, en píxeles de los dibujos, y en qué viaja quien juega: «dorna», «trineo» o nada. */
    var lift = 0f
    var vehicle = ""

    /** Los pasos que faltan, que se ven sobre la cabeza. */
    var label = ""

    /** Los dados mientras ruedan sobre la cabeza, y cuánto llevan, de 0 a 1. */
    var dice = emptyList<Int>()
    var rolled = 0f

    /** Dónde está la Santa Compaña. */
    var ghosts = map.spots[game.level.coerceIn(map.spots.indices)].let { it.x to it.y }

    fun place(square: Int) = map.spots[square].let { it.x to it.y }

    fun look(dx: Float, dy: Float) {
        facing = if (abs(dx) > abs(dy) * 0.8f) Facing.SIDE else if (dy > 0) Facing.DOWN else Facing.UP
        mirrored = dx > 0
    }

    /** Los píxeles crecen hacia abajo, que es lo cercano: entre dos casillas, el tamaño cambia poco a poco. */
    fun scaleAt(y: Float): Float {
        var above = map.spots.first()
        var below = above
        for (spot in map.spots) {
            if (spot.y <= y && (above.y > y || spot.y > above.y)) above = spot
            if (spot.y >= y && (below.y < y || spot.y < below.y)) below = spot
        }
        if (above.y > y) return below.scale
        if (below.y < y) return above.scale
        return if (below.y == above.y) above.scale else above.scale + (below.scale - above.scale) * (y - above.y) / (below.y - above.y)
    }
}

private fun mix(from: Pair<Float, Float>, to: Pair<Float, Float>, t: Float) = from.first + (to.first - from.first) * t to from.second + (to.second - from.second) * t

/** Un sitio de un recorrido de varios puntos. [t] va de 0 a 1. */
private fun along(points: List<Pair<Float, Float>>, t: Float): Pair<Float, Float> {
    val lengths = points.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }
    var left = lengths.sum() * t
    lengths.forEachIndexed { i, length ->
        if (left <= length) return mix(points[i], points[i + 1], if (length > 0) left / length else 1f)
        left -= length
    }
    return points.last()
}

/**
 * El mapa con todos los personajes. De cerca sigue a quien juega y con [whole] se ve entero. Al tirar, el dado gira sobre su cabeza
 * y va saltando de casilla en casilla. [covered] son los píxeles que tapa abajo el cartel. [onArrived] avisa al terminar cada tramo y lo que hace el mapa al acabar la ronda.
 */
@Composable
fun Island(game: Esmorga, whole: Boolean, covered: Int, effects: Effects, modifier: Modifier, onArrived: () -> Unit) {
    val sprites = rememberSprites()
    val context = LocalContext.current
    val reduced = LocalReducedMotion.current
    val quality = LocalQuality.current
    val portraits = game.sides.map { side -> portraitOf(game.names[if (side == game.side) game.active else side.members.first()]).avatar }
    val ground by produceState(lastLand?.takeIf { it.first == game.land }?.second, game.land) {
        if (value == null) value = withContext(Dispatchers.IO) { landImage(context, game.land) { if (quality == Quality.LIGHT) inPreferredConfig = Bitmap.Config.RGB_565 } }.also { lastLand = game.land to it }
    }
    val scene = remember(game.land) { Scene(game.map, game) }
    val arrived by rememberUpdatedState(onArrived)

    LaunchedEffect(game.moves, game.phase == Phase.MOVE, game.phase == Phase.EVENT) {
        scene.began = scene.time
        if (game.phase == Phase.EVENT) {
            if (game.notes.any { it.line == Phrase.TIDE || it.line == Phrase.RIVER || it.line == Phrase.FLOOD }) effects.play(Sound.SPLASH)
            delay(EVENT_MS)
            return@LaunchedEffect arrived()
        }
        if (game.phase != Phase.MOVE) {
            scene.label = ""
            scene.dice = emptyList()
            scene.facing = Facing.DOWN
            return@LaunchedEffect
        }
        suspend fun glide(lasts: Long, move: (Float) -> Unit) {
            if (reduced) return delay(lasts)
            val began = withFrameNanos { it }
            do {
                val t = withFrameNanos { ((it - began) / 1_000_000f / lasts).coerceIn(0f, 1f) }
                move(t)
                scene.frame++
            } while (t < 1f)
        }
        suspend fun hop(end: Pair<Float, Float>, lasts: Long, height: Float) {
            val start = scene.places[game.current]
            scene.look(end.first - start.first, end.second - start.second)
            effects.play(Sound.HOP)
            glide(lasts) { t ->
                scene.places[game.current] = mix(start, end, t)
                scene.lift = sin(t * PI.toFloat()) * height
            }
            scene.lift = 0f
            scene.places[game.current] = end
        }
        suspend fun ride(vehicle: String, points: List<Pair<Float, Float>>) {
            scene.vehicle = vehicle
            effects.play(Sound.SPLASH)
            glide(RIDE_MS) { t ->
                val now = along(points, t)
                scene.places[game.current].let { if (abs(now.first - it.first) > 0.1f) scene.look(now.first - it.first, 0f) }
                scene.places[game.current] = now
            }
            scene.vehicle = ""
            scene.places[game.current] = points.last()
        }
        var missing = game.left + if (game.leap) 0 else game.path.size
        scene.label = ""
        if (game.rolling) {
            scene.dice = game.dice
            // Sin animaciones, el dado sale ya quieto.
            var face = -1
            glide(if (reduced) 0 else ROLL_MS) { t ->
                scene.rolled = t
                val now = (ROLL_FACES * (1 - (1 - t) * (1 - t))).toInt()
                if (now != face && t < 1f) {
                    face = now
                    scene.dice = game.dice.map { DieFaces.random() }
                    effects.play(Sound.ROLL)
                }
            }
            scene.rolled = 1f
            scene.dice = game.dice
            scene.frame++
            effects.play(Sound.ROLLED)
            delay(ROLLED_MS)
            scene.dice = emptyList()
        }
        scene.label = if (missing > 0) "$missing" else ""
        (listOf(game.side.square) + game.path).zipWithNext().forEach { (from, to) ->
            val trip = game.map.ride(from, to)
            when {
                trip != null -> ride(if (trip.sled) "trineo" else "dorna", listOf(scene.place(from)) + trip.points + scene.place(to))
                game.leap && game.notes.lastOrNull()?.line == Phrase.CROSSED -> ride("dorna", listOf(scene.place(from), scene.place(to)))
                game.leap -> hop(scene.place(to), LEAP_MS, 40f)
                else -> hop(scene.place(to), HOP_MS, 14f)
            }
            if (!game.leap) missing--
            scene.label = if (missing > 0) "$missing" else ""
            scene.frame++
        }
        delay(ARRIVE_MS)
        arrived()
    }

    LaunchedEffect(game, whole, covered, ground, quality) {
        scene.frame++
        if (reduced) return@LaunchedEffect
        var last = 0L
        while (true) {
            val busy = withInfiniteAnimationFrameNanos { now ->
                val passed = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.15f)
                last = now
                scene.time += passed
                var still = quality != Quality.PRETTY
                // Quien no va andando se desliza hasta su sitio, por si lo ha movido alguien o el propio mapa.
                val waits = game.phase == Phase.EVENT && scene.age < EVENT_DELAY
                game.sides.forEachIndexed { index, side ->
                    if (waits || game.phase == Phase.MOVE && index == game.current) return@forEachIndexed
                    val (x, y) = scene.places[index]
                    val (toX, toY) = scene.place(side.square)
                    if (abs(toX - x) + abs(toY - y) > 0.4f) still = false
                    scene.places[index] = mix(x to y, toX to toY, 1 - exp(-passed * 4))
                }
                if (game.land == Land.TEIXIDO) scene.ghosts = if (game.phase == Phase.EVENT && game.path.isNotEmpty()) {
                    val steps = listOf(game.map.back(game.path.first(), 1)) + game.path
                    along(steps.map(scene::place), (scene.age / (GHOST_STEP * game.path.size)).coerceIn(0f, 1f))
                } else scene.place(game.level)
                val goal = scene.goal
                if (goal != null && scene.camera?.follow(goal, 1 - exp(-passed * 4)) != true) still = false
                scene.frame++
                !still || game.phase == Phase.MOVE || game.phase == Phase.EVENT || scene.age < 1.5f
            }
            if (!busy) {
                delay(if (quality == Quality.LIGHT) IDLE_FRAME_MS * 3 else IDLE_FRAME_MS)
                last = 0L
                scene.time += IDLE_FRAME_MS / 1000f
            }
        }
    }

    val description = stringResource(R.string.esmorga_board)
    val tools = remember { Tools() }
    Spacer(
        modifier.semantics { contentDescription = description }.background(Edge).drawBehind {
            scene.frame
            if (reduced) {
                game.sides.forEachIndexed { index, side -> if (game.phase != Phase.MOVE || index != game.current) scene.places[index] = scene.place(side.square) }
                if (game.land == Land.TEIXIDO) scene.ghosts = scene.place(game.level)
            }
            val goal = if (whole) cameraFor(game, scene, whole = true, covered = 0) else cameraFor(game, scene, game.phase == Phase.EVENT, covered)
            scene.goal = goal
            // La primera vez se llega desde lejos. Sin animaciones, se cambia de golpe.
            val camera = if (reduced) goal else scene.camera ?: cameraFor(game, scene, whole = true, covered = 0).also { scene.camera = it }
            drawIntoCanvas { ground?.let { ground -> Painter(it.nativeCanvas, this, sprites, tools, game, scene, camera, whole, portraits, quality).paint(ground) } }
        },
    )
}

private fun DrawScope.cameraFor(game: Esmorga, scene: Scene, whole: Boolean, covered: Int): Camera {
    val width = game.map.width.toFloat()
    val height = game.map.height.toFloat()
    val free = size.height - covered
    val inside = minOf(size.width / width, free / height)
    val over = maxOf(size.width / width, free / height)
    // Entero, por encima del cartel si lo hay. Para que no queden bordes se recorta un poco, pero nunca lo bastante como para que se pierda una casilla.
    if (whole) {
        val left = game.map.spots.minOf { it.x - 15 * it.scale }
        val right = game.map.spots.maxOf { it.x + 15 * it.scale }
        val zoom = minOf(over, maxOf(inside, size.width / (right - left)))
        val half = size.width / 2 / zoom
        return Camera(if (half * 2 >= width) width / 2 else ((left + right) / 2).coerceIn(half, width - half), height / 2 + covered / 2 / zoom, zoom)
    }
    // En un cruce se ven quien juega y a dónde lleva cada camino. Si no, solo quien juega.
    val points = listOf(scene.places[game.current]) + game.routes.map(scene::place)
    val left = points.minOf { it.first }
    val right = points.maxOf { it.first }
    val top = points.minOf { it.second - 34 * scene.scaleAt(it.second) }
    val bottom = points.maxOf { it.second + 12 * scene.scaleAt(it.second) }
    val close = size.width / (width * if (game.phase == Phase.FORK) FORK_WIDTH else CLOSE_WIDTH)
    val zoom = maxOf(over, minOf(close, free * 0.8f / (bottom - top), size.width * 0.8f / (right - left + 1)))
    // Quedan en el centro de lo que deja libre el cartel. Solo se ve algo de fuera del mapa si hace falta para que no los tape.
    val halfWidth = size.width / 2 / zoom
    val halfHeight = size.height / 2 / zoom
    val middle = ((top + bottom) / 2 + covered / 2 / zoom).coerceIn(halfHeight, (height - halfHeight).coerceAtLeast(halfHeight))
    return Camera(((left + right) / 2).coerceIn(halfWidth, (width - halfWidth).coerceAtLeast(halfWidth)), middle.coerceAtLeast(bottom + covered / zoom - halfHeight), zoom)
}

/** Pinceles que se reutilizan en cada fotograma. */
private class Tools {
    val matrix = Matrix()
    val pixels = Paint().apply { isFilterBitmap = false }
    val land = Paint().apply { isFilterBitmap = true }
    val shade = Paint().apply { colorFilter = PorterDuffColorFilter(0xFF101830.toInt(), PorterDuff.Mode.SRC_IN) }
    val shape = Paint().apply { isAntiAlias = true }
    val text = Paint().apply { isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    val box = RectF()
}

private class Standee(val y: Float, val draw: () -> Unit)

/** Pinta un fotograma. Las medidas van en puntos de la imagen salvo que se diga otra cosa. */
private class Painter(
    private val canvas: Canvas,
    private val scope: DrawScope,
    private val sprites: Sprites,
    private val tools: Tools,
    private val game: Esmorga,
    private val scene: Scene,
    private val camera: Camera,
    private val whole: Boolean,
    private val avatars: List<Avatar>,
    private val quality: Quality,
) {
    private val map = game.map
    private val wide = scope.size.width
    private val tall = scope.size.height
    private val event = game.phase == Phase.EVENT

    /** Para las medidas que no dependen de la distancia: el ancho del mapa son 720. */
    private val unit = map.width / 720f
    private fun screenX(x: Float) = wide / 2 + (x - camera.x) * camera.zoom
    private fun screenY(y: Float) = tall / 2 + (y - camera.y) * camera.zoom

    fun paint(ground: Bitmap) {
        canvas.save()
        canvas.clipRect(0f, 0f, wide, tall)
        val zoom = camera.zoom * map.width / ground.width
        tools.matrix.setScale(zoom, zoom)
        tools.matrix.postTranslate(screenX(0f), screenY(0f))
        canvas.drawBitmap(ground, tools.matrix, if (zoom < 1) tools.land else tools.pixels)
        paintLight()
        paintWater()
        paintTiles()
        standees().sortedBy { it.y }.forEach { it.draw() }
        paintSigns()
        canvas.restore()
    }

    /** Un dibujo con los pies en el punto dado, levantado [lift] píxeles. Los fotogramas de una misma pieza se colocan con el sitio del primero, [base]. */
    private fun stand(name: String, x: Float, y: Float, scale: Float = 1f, lift: Float = 0f, mirrored: Boolean = false, shadow: Boolean = false, base: String = name, alpha: Int = 255) {
        val first = sprites.scenery(base)
        stand(sprites.scenery(name).asAndroidBitmap(), x, y, scale, lift, mirrored, shadow, first.width, first.height, alpha)
    }

    private fun stand(image: Bitmap, x: Float, y: Float, scale: Float, lift: Float, mirrored: Boolean, shadow: Boolean, width: Int = image.width, height: Int = image.height, alpha: Int = 255) {
        val pixel = camera.zoom * scene.scaleAt(y) * scale
        val middle = screenX(x)
        val feet = screenY(y)
        val left = middle - width * pixel / 2
        if (left > wide || left + width * pixel < 0 || feet < 0 || feet - (height + lift) * pixel > tall) return
        if (shadow) {
            // Al saltar, la sombra se separa de los pies, encoge y se aclara.
            val fade = 1 - lift.coerceAtMost(40f) * 0.013f
            val half = width.coerceAtMost(30) * 0.34f * pixel * fade
            tools.shape.color = 0xFF101830.toInt()
            tools.shape.alpha = (90 * fade).toInt()
            tools.box.set(middle - half, feet - half * 0.42f, middle + half, feet + half * 0.36f)
            canvas.drawOval(tools.box, tools.shape)
            if (quality != Quality.LIGHT) {
                tools.shade.alpha = (SHADE * fade).toInt()
                val u = pixel * fade
                tools.matrix.setValues(floatArrayOf(u, -u * SHADE_X, left + u * SHADE_X * height, 0f, u * SHADE_Y, feet - u * SHADE_Y * height, 0f, 0f, 1f))
                tools.matrix.postTranslate(pixel * SHADE_X * lift, -pixel * SHADE_Y * lift)
                canvas.drawBitmap(image, tools.matrix, tools.shade)
            }
        }
        tools.matrix.setScale(if (mirrored) -pixel else pixel, pixel)
        tools.matrix.postTranslate(if (mirrored) left + width * pixel else left, feet - (height + lift) * pixel)
        tools.pixels.alpha = alpha
        canvas.drawBitmap(image, tools.matrix, tools.pixels)
        tools.pixels.alpha = 255
    }

    private fun zonePath(name: String) = Path().apply {
        map.zones[name].orEmpty().forEachIndexed { i, (x, y) -> if (i == 0) moveTo(screenX(x), screenY(y)) else lineTo(screenX(x), screenY(y)) }
        close()
    }

    private fun glow(x: Float, y: Float, radius: Float, color: Int) {
        tools.shape.shader = RadialGradient(screenX(x), screenY(y), radius * camera.zoom, color, color and 0xFFFFFF, Shader.TileMode.CLAMP)
        tools.shape.alpha = 255
        canvas.drawCircle(screenX(x), screenY(y), radius * camera.zoom, tools.shape)
        tools.shape.shader = null
    }

    /** La luz del faro sobre el cabo de esta ronda y la del fuego de las hogueras. */
    private fun paintLight() {
        if (game.land == Land.COSTADAMORTE) {
            val zone = map.zones["cabo${game.level}"] ?: return
            val shine = if (event) (scene.age / EVENT_DELAY).coerceIn(0f, 1f) else 1f
            tools.shape.color = 0xFFFFE9A8.toInt()
            tools.shape.alpha = (70 * shine).toInt()
            canvas.drawPath(zonePath("cabo${game.level}"), tools.shape)
            map.points["faro"]?.let { (x, y) ->
                // El haz va del faro al cabo y tiembla un poco.
                val sway = sin(scene.time * 0.8f) * 6 * unit
                val top = zone.minBy { it.second }
                val low = zone.maxBy { it.second }
                tools.shape.alpha = (55 * shine).toInt()
                canvas.drawPath(Path().apply { moveTo(screenX(x), screenY(y)); lineTo(screenX(top.first + sway), screenY(top.second)); lineTo(screenX(low.first + sway), screenY(low.second)); close() }, tools.shape)
                glow(x, y, 46 * unit, 0xCCFFF3C4.toInt())
            }
        }
        if (game.land == Land.RIAZOR && quality != Quality.LIGHT) fires { x, y -> glow(x, y - 12 * unit, (62 + sin(scene.time * 7 + x) * 3) * unit, 0x66FFA040) }
    }

    private fun fires(draw: (Float, Float) -> Unit) = map.points.forEach { (name, point) -> if (name.startsWith("hoguera")) draw(point[0], point[1]) }

    /** La marea que sube, la riada y las casillas en las que se corre peligro. */
    private fun paintWater() {
        val lines = game.notes.map { it.line }
        if (event && (Phrase.TIDE in lines || Phrase.TIDE_EMPTY in lines)) flood("praia", up = true)
        if (event && (Phrase.FLOOD in lines || Phrase.FLOOD_EMPTY in lines)) flood("canon", up = false)
    }

    private fun flood(zone: String, up: Boolean) {
        val points = map.zones[zone].orEmpty().ifEmpty { return }
        val top = points.minOf { it.second }
        val bottom = points.maxOf { it.second }
        val come = (scene.age / EVENT_DELAY).coerceIn(0f, 1f)
        val leave = ((scene.age - 3f) / 1.2f).coerceIn(0f, 1f)
        val front = if (up) bottom + (top - bottom) * come * (1 - leave) else top + (bottom - top) * come
        canvas.save()
        canvas.clipPath(zonePath(zone))
        tools.shape.color = 0xFF2C86C9.toInt()
        tools.shape.alpha = (205 * if (up) 1f else 1 - leave).toInt()
        val from = screenY(if (up) front else top + (bottom - top) * leave)
        val to = screenY(if (up) bottom + 40 * unit else front)
        canvas.drawRect(0f, from, wide, to, tools.shape)
        // La espuma, con ondas.
        tools.shape.color = 0xFFEAF7FF.toInt()
        val crest = if (up) from else to
        val foam = camera.zoom * unit
        val step = 12 * foam
        var x = 0f
        while (x < wide) {
            val y = crest + sin(x / step + scene.time * 5) * 4 * foam
            canvas.drawRect(x, y - 4 * foam, x + step / 2, y + 3 * foam, tools.shape)
            x += step / 2
        }
        canvas.restore()
    }

    private fun paintTiles() {
        val signs = game.signs
        val danger = game.danger
        map.spots.indices.sortedBy { map.spots[it].y }.forEach { index ->
            val spot = map.spots[index]
            val pixel = spot.scale * camera.zoom
            val left = screenX(spot.x) - 14 * pixel
            val top = screenY(spot.y) - 8.5f * pixel
            if (left > wide || left + 28 * pixel < 0 || top > tall || top + 20 * pixel < 0) return@forEach
            tools.matrix.setScale(pixel, pixel)
            tools.matrix.postTranslate(left, top)
            canvas.drawBitmap(sprites.scenery("casilla.${signs[index]}").asAndroidBitmap(), tools.matrix, tools.pixels)
            if (index in danger) {
                tools.shape.style = Paint.Style.STROKE
                tools.shape.strokeWidth = 1.6f * pixel
                tools.shape.color = 0xFFFF4B4B.toInt()
                tools.shape.alpha = (150 + 100 * sin(scene.time * 4)).toInt()
                val grow = 1.5f * pixel
                tools.box.set(left - grow, top - grow, left + 28 * pixel + grow, top + 18 * pixel + grow)
                canvas.drawOval(tools.box, tools.shape)
                tools.shape.style = Paint.Style.FILL
            }
        }
    }

    private fun standees() = buildList {
        val time = scene.time
        val frame = (time * 6).toInt()
        fun thing(y: Float, draw: () -> Unit) = add(Standee(y, draw))
        map.spots.forEachIndexed { index, spot ->
            val e = spot.scale
            if (spot.tile == Tile.DEAL) spot.person?.let { (x, y) -> game.land.deal?.let { deal -> thing(y) { stand("npc.${deal.name.lowercase()}", x, y, shadow = true) } } }
            // El arca y las vieiras van un poco atrás, para que se vea la casilla.
            if (spot.tile == Tile.CHEST) thing(spot.y - 4 * e) { stand(if (game.chest) "arca" else "arca.vacia", spot.x, spot.y - 4 * e, 0.8f, shadow = true, base = "arca") }
            if (index in game.stars) thing(spot.y - 2 * e) {
                val turn = listOf("vieira", "vieira.2", "vieira.3", "vieira.2")[if (quality == Quality.LIGHT) 0 else (time * 5).toInt().let { if (it % 16 < 4) it % 4 else 0 }]
                stand(turn, spot.x, spot.y - 2 * e, if (whole) 1.35f else 0.85f, 7 + sin(time * 2.4f + index) * 1.6f, shadow = true, base = "vieira")
            }
        }
        game.traps.forEach { trap -> map.spots[trap.spot].let { spot -> thing(spot.y + 0.2f) { stand("toxo", spot.x, spot.y + 5 * spot.scale) } } }
        fires { x, y -> thing(y) { stand("hoguera.${1 + frame % 3}", x, y, base = "hoguera.1") } }
        map.points["coca"]?.let { (x, y) -> thing(y) { stand(if (game.level == 1) "coca" else "coca.dormida", x, y, shadow = true, base = "coca") } }
        map.points["tesouro"]?.let { (x, y) -> thing(y) { stand(if (game.pots.first() > 0) "tesouro" else "tesouro.vacio", x, y, 0.8f, shadow = true, base = "tesouro") } }
        if (game.land == Land.TEIXIDO) scene.ghosts.let { (x, y) ->
            val e = scene.scaleAt(y)
            thing(y - 3 * e) { stand("compana.${1 + frame / 2 % 2}", x, y - 3 * e, lift = 1 + sin(time * 2), shadow = true, base = "compana.1", alpha = 235) }
        }
        // La dorna espera en el puerto.
        if (game.land == Land.ISLA && scene.vehicle.isEmpty()) map.places.firstOrNull()?.let { port -> map.next(port).firstNotNullOfOrNull { map.ride(port, it) }?.points?.firstOrNull()?.let { (x, y) -> thing(y) { stand("dorna", x, y, 0.9f, sin(time * 1.6f)) } } }
        game.sides.indices.forEach { person(it) { y, draw -> thing(y, draw) } }
        // O Apalpador, junto a quien ayuda, y el trasno, junto a quien se lo encuentra.
        fun visitor(name: String, side: Int, dx: Float) = scene.places[side].let { (x, y) -> scene.scaleAt(y).let { e -> thing(y + 4 * e) { stand(name, x + dx * e, y + 4 * e, 0.9f, shadow = true) } } }
        if (event && scene.age > EVENT_DELAY) game.notes.find { it.line == Phrase.APALPADOR }?.who?.forEach { visitor("npc.apalpador", it, 17f) }
        if (game.phase == Phase.LAND && game.tile == Tile.SURPRISE) visitor("npc.trasno", game.current, -17f)
        if (quality != Quality.LIGHT) gull()?.let(::add)
    }

    private fun person(index: Int, thing: (Float, () -> Unit) -> Unit) {
        val side = game.sides[index]
        val turn = index == game.current && !event
        val (placeX, placeY) = scene.places[index]
        val e = scene.scaleAt(placeY)
        // Quienes coinciden en una casilla se ponen en corro, y quien juega se queda en el centro.
        val group = if (turn) emptyList() else game.sides.indices.filter { (event || it != game.current) && game.sides[it].square == side.square }
        val order = group.indexOf(index)
        val x = placeX + if (turn) 0f else (order - (group.size - 1) / 2f) * 10 * e
        val y = placeY + if (turn) 3 * e else (if (group.size > 1) -5 - order % 2 * 4 else if (side.square == game.side.square) -7 else 2) * e
        thing(y) {
            val riding = turn && scene.vehicle.isNotEmpty()
            // Las sorpresas y los objetos que llevan en tractor.
            val (goalX, goalY) = scene.place(side.square)
            val driving = turn && game.phase != Phase.MOVE && abs(goalX - placeX) + abs(goalY - placeY) > 6 && (game.surprise == Surprise.TRACTOR || game.notes.lastOrNull()?.line == Phrase.TRACTOR)
            val pose = if (turn && scene.lift > 1.5f) Pose.JUMP else Pose.STAND
            val image = sprites.avatar(avatars[index], if (turn) scene.facing else Facing.DOWN, pose).asAndroidBitmap()
            when {
                riding && scene.vehicle == "dorna" -> {
                    stand(image, x + (if (scene.mirrored) -8 else 8) * e, y, 0.85f, 9f, scene.mirrored, false)
                    stand("dorna", x, y, mirrored = !scene.mirrored)
                }
                riding -> {
                    stand("trineo", x, y, mirrored = !scene.mirrored, shadow = true)
                    stand(image, x, y - e, 0.9f, 5f, scene.mirrored, false)
                }
                driving -> stand("tractor", x, y, 1.2f, mirrored = goalX < placeX, shadow = true)
                else -> stand(image, x, y, if (turn) 1f else 0.88f, if (turn) scene.lift else 0f, turn && scene.mirrored, true)
            }
            if (side.limit in 1..3) stand("vaca", x + 14 * e, y + 3 * e, 0.8f, shadow = true)
            // El dado, los pasos que quedan o la flecha de quien tiene el turno.
            if (turn) crown(canvas, tools, game, scene, screenX(x), screenY(y) - (39 + scene.lift) * e * camera.zoom, 2.9f * e * camera.zoom)
        }
    }

    /** La gaviota que roba castañas vuela de una persona a otra. Con el mapa bonito, además, pasa alguna de vez en cuando. */
    private fun gull(): Standee? {
        val flap = "gaivota.${1 + (scene.time * 5).toInt() % 2}"
        val robbed = game.notes.lastOrNull()?.takeIf { it.line == Phrase.ROBBED && game.phase == Phase.TURN && it.who.isNotEmpty() }
        if (robbed != null && scene.age < 1.6f) {
            val (x, y) = mix(scene.places[robbed.who.first()], scene.places[game.current], scene.age / 1.6f)
            return Standee(Float.MAX_VALUE) { stand(flap, x, y, lift = 26f, mirrored = scene.places[game.current].first > x, base = "gaivota.1") }
        }
        if (quality != Quality.PRETTY) return null
        val t = scene.time % 14f / 5f
        if (t > 1) return null
        val height = map.height * (0.25f + 0.5f * ((scene.time / 14).toInt() * 0.37f % 1f))
        return Standee(Float.MAX_VALUE) { stand(flap, map.width * (1.1f - 1.2f * t), height + sin(t * 9) * 12 * unit, lift = 60f, shadow = true, base = "gaivota.1") }
    }

    /** Los números y las letras, siempre a un tamaño que se lea. */
    private fun paintSigns() {
        val size = maxOf(10 * scope.density, 7 * unit * camera.zoom)
        // Las castañas que guarda cada casilla del mapa.
        if (game.land == Land.AROUSA || game.land == Land.COCA || game.land == Land.BURATO) map.places.forEachIndexed { i, spot ->
            val point = map.points[if (game.land == Land.COCA) "tesouro" else "bote"]
            val x = point?.get(0) ?: map.spots[spot].x
            val y = point?.get(1) ?: map.spots[spot].y
            badge(canvas, tools, "${game.pots[i]}", screenX(x), screenY(y) + (if (point == null) 15 else 5) * map.spots[spot].scale * camera.zoom, size * 0.85f, 0xFFFFE7B0.toInt())
        }
        // En un cruce, cada camino lleva la letra de su botón.
        game.routes.forEachIndexed { index, next -> map.spots[next].let { spot -> badge(canvas, tools, "ABC"[index].toString(), screenX(spot.x), screenY(spot.y) - 11 * spot.scale * camera.zoom, size * 1.15f, 0xFFFFCB3D.toInt()) } }
    }
}

private fun crown(canvas: Canvas, tools: Tools, game: Esmorga, scene: Scene, x: Float, y: Float, unit: Float) {
    if (scene.dice.isNotEmpty()) return scene.dice.forEachIndexed { i, face -> die(canvas, tools, "$face", x + (i - (scene.dice.size - 1) / 2f) * unit * 8f, y - unit, unit * 3f, scene.rolled, i) }
    if (scene.label.isNotEmpty()) return badge(canvas, tools, scene.label, x, y, unit * 3.4f, 0xFFFFCB3D.toInt())
    if (game.phase != Phase.TURN) return
    val drop = sin(scene.time * 5f) * unit * 0.5f
    tools.shape.color = sideColor(game.current).toArgb()
    val arrow = Path().apply { moveTo(x - unit * 1.8f, y + drop); lineTo(x + unit * 1.8f, y + drop); lineTo(x, y + unit * 2.2f + drop); close() }
    canvas.drawPath(arrow, tools.shape)
}

/** Un dado de canto que cae dando vueltas y botes. [t] es cuánto lleva rodando, de 0 a 1. [size] es la mitad de su lado. */
private fun die(canvas: Canvas, tools: Tools, face: String, x: Float, y: Float, size: Float, t: Float, index: Int) {
    val left = 1 - t
    val pop = if (t < 1f) 1f else 1.15f
    canvas.save()
    canvas.translate(x + left * left * size * (if (index == 0) -3 else 3), y - left * abs(cos(t * PI.toFloat() * 3.5f)) * size * 3.4f)
    canvas.rotate(left * left * (if (index == 0) 900f else -900f))
    canvas.scale(pop, pop)
    fun side(grow: Float, dx: Float, dy: Float, color: Int) {
        tools.shape.color = color
        tools.box.set(dx - size - grow, dy - size - grow, dx + size + grow, dy + size + grow)
        canvas.drawRoundRect(tools.box, size * 0.35f, size * 0.35f, tools.shape)
    }
    // El canto le da volumen.
    side(size * 0.14f, 0f, size * 0.22f, 0xFF2B2036.toInt())
    side(size * 0.14f, 0f, 0f, 0xFF2B2036.toInt())
    side(0f, 0f, size * 0.22f, 0xFFD9BC8A.toInt())
    side(0f, 0f, 0f, 0xFFFFFDF5.toInt())
    tools.text.textSize = size * 1.35f
    tools.text.color = if (t < 1f) 0xFF2B2036.toInt() else 0xFFE5484D.toInt()
    canvas.drawText(face, 0f, size * 0.48f, tools.text)
    canvas.restore()
}

/** Un cartelito redondeado con un número o una letra. */
private fun badge(canvas: Canvas, tools: Tools, text: String, x: Float, y: Float, size: Float, color: Int) {
    tools.text.textSize = size * 1.15f
    val half = maxOf(size * 0.85f, tools.text.measureText(text) / 2 + size * 0.35f)
    tools.shape.color = 0xFF2B2036.toInt()
    tools.box.set(x - half - size * 0.12f, y - size * 0.97f, x + half + size * 0.12f, y + size * 0.97f)
    canvas.drawRoundRect(tools.box, size * 0.4f, size * 0.4f, tools.shape)
    tools.shape.color = color
    tools.box.set(x - half, y - size * 0.85f, x + half, y + size * 0.85f)
    canvas.drawRoundRect(tools.box, size * 0.32f, size * 0.32f, tools.shape)
    tools.text.color = 0xFF2B2036.toInt()
    canvas.drawText(text, x, y + size * 0.42f, tools.text)
}
