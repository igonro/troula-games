package io.github.igonro.troulagames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RectF
import android.graphics.Typeface
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// Dibuja la isla del Modo Esmorga en 2,5D: el suelo es una sola imagen de píxeles vista en perspectiva y todo lo demás son dibujos
// planos puestos de pie sobre ella. Así cada fotograma cuesta muy poco. En web.html se hace igual.

/** Píxeles por unidad del suelo. Los dibujos de las casillas ocupan justo dos por cada uno de los suyos. */
private const val TEXELS = 4f
private const val SIGN_PIXEL = 0.5f

/** Unidades del mapa que mide cada píxel de los dibujos. */
private const val PIXEL = 0.34f
private const val TILE_RADIUS = 4.3f

/** Cuánto mapa se ve de cerca, a lo ancho. */
private const val CLOSE_WIDTH = 50f

/** Dónde cae en pantalla el centro de la cámara y lo que ocupa abajo el cartel, en dp, que no puede tapar a quien juega. */
private const val HORIZON = 0.52f
private const val CARD_HEIGHT = 100
private const val ISLAND_WIDTH = 139f
private const val ISLAND_HEIGHT = 168f

/** El dado cambia de cara estas veces, cada vez más despacio. */
private const val ROLL_FACES = 11
private const val ROLL_MS = 1_100L
private const val ROLLED_MS = 700L
const val HOP_MS = 330L
private const val SAIL_MS = 2_000L
private const val ARRIVE_MS = 300L

/** Cuánto oscurecen las sombras, de 0 a 255. */
private const val SHADE = 125

/** Reposo: las estrellas flotan, pero sin gastar batería. */
private const val IDLE_FRAME_MS = 120L

private val Sea = Color(0xFF3E9BD6)
val TileColors = mapOf(
    Tile.COINS to 0xFF3FB36B, Tile.LOSE to 0xFFE5484D, Tile.SURPRISE to 0xFF7B55D9, Tile.DUEL to 0xFF4B3A55, Tile.GIFT to 0xFFF07FB5, Tile.QUIZ to 0xFF3E7BFA,
    Tile.START to 0xFFFFFDF5, Tile.SHOP to 0xFFF7E6C0, Tile.WITCH to 0xFF9BDC6E, Tile.CHEST to 0xFFFFB02E,
).mapValues { it.value.toInt() }

/** Lo que tarda en recorrerse un tramo en pantalla, para que los bots esperen. */
fun walkMs(from: Int, path: List<Int>, rolls: Boolean) =
    (if (rolls) ROLL_MS + ROLLED_MS else 0) + (listOf(from) + path).zipWithNext { a, b -> if (EsmorgaMap.toll(a, b) > 0) SAIL_MS + 2 * HOP_MS else HOP_MS }.sum() + ARRIVE_MS

/** El suelo de la última partida, que es lo único que tarda en pintarse. */
private var lastGround: Pair<List<Tile>, Bitmap>? = null

private fun pathOf(points: List<Pair<Float, Float>>, dy: Float = 0f) = Path().apply {
    points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x, y + dy) else lineTo(x, y + dy) }
    close()
}

/** Pinta la isla vista desde arriba, con sus caminos, sus casillas y las sombras de los decorados. */
private fun paintGround(sprites: Sprites, board: List<Tile>): Bitmap {
    val width = (EsmorgaMap.WIDTH * TEXELS).toInt()
    val height = (EsmorgaMap.HEIGHT * TEXELS).toInt()
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint().apply { isAntiAlias = false }
    fun fill(path: Path, color: Long) {
        paint.style = Paint.Style.FILL
        paint.color = color.toInt()
        canvas.drawPath(path, paint)
    }
    fun line(path: Path, color: Long, size: Float) {
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = size
        paint.color = color.toInt()
        canvas.drawPath(path, paint)
    }
    bitmap.eraseColor(Sea.toArgb())
    canvas.scale(TEXELS, TEXELS)
    canvas.translate(-EsmorgaMap.LEFT, -EsmorgaMap.TOP)
    val shore = pathOf(EsmorgaMap.shore)
    // La espuma y el corte del terreno, que le dan altura.
    paint.strokeJoin = Paint.Join.ROUND
    line(pathOf(EsmorgaMap.shore, 3f), 0xFFBEE6F5, 6f)
    fill(pathOf(EsmorgaMap.shore, 3f), 0xFF7A5A3A)
    fill(pathOf(EsmorgaMap.shore, 1.6f), 0xFF9C7648)
    fill(shore, 0xFF8FCB4E)
    canvas.save()
    canvas.clipPath(shore)
    fill(pathOf(EsmorgaMap.sand), 0xFFF2DDA0)
    fill(pathOf(EsmorgaMap.woods), 0xFF5DAF45)
    fill(pathOf(EsmorgaMap.cliff), 0xFFB9BE8E)
    canvas.restore()

    // Una trama irregular, como de bloques, para que el suelo no sea liso.
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val sea = Sea.toArgb()
    for (y in 0 until height) for (x in 0 until width) {
        val at = y * width + x
        val noise = ((x * 73_856_093) xor (y * 19_349_663)).let { (it ushr 7) and 63 }
        val shade = when {
            pixels[at] == sea -> if (y % 6 == 0 && (x + y * 5) % 19 < 5) 22 else 0
            noise < 7 -> -20
            noise > 58 -> 16
            (x + y) % 2 == 0 -> 4
            else -> 0
        }
        if (shade != 0) pixels[at] = shift(pixels[at], shade)
    }
    bitmap.setPixels(pixels, 0, width, 0, 0, width, height)

    val roads = Path()
    EsmorgaMap.spots.forEachIndexed { index, spot ->
        spot.next.forEach { next ->
            if (EsmorgaMap.toll(index, next) == 0) {
                roads.moveTo(spot.x, spot.y)
                roads.lineTo(EsmorgaMap.spots[next].x, EsmorgaMap.spots[next].y)
            }
        }
    }
    paint.strokeCap = Paint.Cap.ROUND
    line(roads, 0xFF9C7648, 4.6f)
    line(roads, 0xFFE8CB8C, 3.4f)
    // La ruta de la barca.
    repeat(26) { step ->
        val (x, y) = EsmorgaMap.sail((step + 0.5f) / 26)
        paint.style = Paint.Style.FILL
        paint.color = 0xFFE8F6FF.toInt()
        canvas.drawRect(x - 0.5f, y - 0.5f, x + 0.5f, y + 0.5f, paint)
    }

    EsmorgaMap.spots.forEachIndexed { index, spot ->
        val color = TileColors.getValue(board[index])
        val round = { grow: Float, dy: Float, tint: Int ->
            paint.style = Paint.Style.FILL
            paint.color = tint
            canvas.drawCircle(spot.x, spot.y + dy, TILE_RADIUS + grow, paint)
        }
        round(0.7f, 1.3f, 0xFF2B2036.toInt())
        round(0f, 1.1f, shift(color, -60))
        round(0.35f, 0f, 0xFF2B2036.toInt())
        round(0f, 0f, shift(color, 34))
        round(-0.7f, 0.2f, color)
        val icon = sprites.scenery("casilla.${board[index].name}").asAndroidBitmap()
        canvas.drawBitmap(icon, null, RectF(spot.x - icon.width * SIGN_PIXEL / 2, spot.y - icon.height * SIGN_PIXEL / 2, spot.x + icon.width * SIGN_PIXEL / 2, spot.y + icon.height * SIGN_PIXEL / 2), Paint())
    }
    // Las sombras van en una capa, para que no se oscurezcan más donde se juntan.
    val black = Paint().apply { colorFilter = PorterDuffColorFilter(0xFF101830.toInt(), PorterDuff.Mode.SRC_IN) }
    canvas.saveLayerAlpha(null, SHADE)
    EsmorgaMap.decor.forEach {
        val image = sprites.scenery(it.name).asAndroidBitmap()
        canvas.drawBitmap(image, shadowMatrix(image.width, image.height, it.x, it.y, 1f, 1f), black)
    }
    canvas.restore()
    return bitmap
}

private fun shift(color: Int, by: Int): Int {
    fun part(at: Int) = (((color shr at) and 255) + by).coerceIn(0, 255) shl at
    return (0xFF shl 24) or part(16) or part(8) or part(0)
}

/** Hacia dónde cae la sombra de cada unidad de altura: a la derecha y hacia el fondo. */
private const val SHADE_X = 0.55f
private const val SHADE_Y = 0.42f

/** Tumba un dibujo sobre el suelo para que haga de sombra. [x] e [y] son sus pies. */
private fun shadowMatrix(width: Int, height: Int, x: Float, y: Float, scale: Float, tilt: Float) = Matrix().apply {
    val u = PIXEL * scale
    setValues(floatArrayOf(u, -u * SHADE_X, x - u * width / 2 + u * SHADE_X * height, 0f, u * SHADE_Y * tilt, y - u * SHADE_Y * tilt * height, 0f, 0f, 1f))
}

/** Desde dónde se mira: el centro, los píxeles por unidad y cuánto se aplasta el suelo. */
private class Camera(var x: Float, var y: Float, var zoom: Float, var tilt: Float) {
    /** Se acerca a [goal]. Devuelve si ya casi está. */
    fun follow(goal: Camera, amount: Float): Boolean {
        val still = abs(goal.x - x) + abs(goal.y - y) < 0.1f && abs(goal.zoom / zoom - 1) < 0.004f
        x += (goal.x - x) * amount
        y += (goal.y - y) * amount
        zoom += (goal.zoom - zoom) * amount
        tilt += (goal.tilt - tilt) * amount
        return still
    }
}

/** Lo que se mueve en el mapa. Se cambia fuera de Compose y se vuelve a pintar con [frame]. */
private class Scene(sides: List<Side>) {
    var frame by mutableIntStateOf(0)
    var camera: Camera? = null
    var goal: Camera? = null
    var time = 0f

    /** Dónde está el personaje de cada bando. */
    val places = sides.map { place(it.square) }.toMutableList()
    var facing = Facing.DOWN
    var mirrored = false

    /** Altura del salto, dónde está la barca y si lleva a quien juega. */
    var lift = 0f
    var boat = EsmorgaMap.Dock
    var sailing = false

    /** Los pasos que faltan, que se ven sobre la cabeza. */
    var label = ""

    /** Los dados mientras ruedan sobre la cabeza, y cuánto llevan, de 0 a 1. */
    var dice = emptyList<Int>()
    var rolled = 0f

    fun place(square: Int) = EsmorgaMap.spots[square].let { it.x to it.y }

    fun look(dx: Float, dy: Float) {
        facing = if (abs(dx) > abs(dy) * 0.8f) Facing.SIDE else if (dy > 0) Facing.DOWN else Facing.UP
        mirrored = dx > 0
    }
}

/**
 * La isla con todos los personajes. De cerca sigue a quien juega y con [whole] se ve entera. Al tirar, el dado gira sobre su cabeza
 * y va saltando de casilla en casilla. [onArrived] avisa al terminar cada tramo.
 */
@Composable
fun Island(game: Esmorga, whole: Boolean, effects: Effects, modifier: Modifier, onArrived: () -> Unit) {
    val sprites = rememberSprites()
    val reduced = LocalReducedMotion.current
    val portraits = game.sides.map { side -> portraitOf(game.names[if (side == game.side) game.active else side.members.first()]).avatar }
    val ground by produceState(lastGround?.takeIf { it.first == game.board }?.second, game.board) {
        if (value == null) value = withContext(Dispatchers.Default) { paintGround(sprites, game.board) }.also { lastGround = game.board to it }
    }
    val scene = remember { Scene(game.sides) }
    val arrived by rememberUpdatedState(onArrived)

    LaunchedEffect(game.moves, game.phase == Phase.MOVE) {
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
        suspend fun hop(start: Pair<Float, Float>, end: Pair<Float, Float>) {
            scene.look(end.first - start.first, end.second - start.second)
            effects.play(Sound.HOP)
            glide(HOP_MS) { t ->
                scene.places[game.current] = start.first + (end.first - start.first) * t to start.second + (end.second - start.second) * t
                scene.lift = sin(t * PI.toFloat()) * 5f
            }
            scene.lift = 0f
            scene.places[game.current] = end
        }
        scene.boat = EsmorgaMap.Dock
        var missing = game.path.size + game.left
        if (missing == game.dice.sum()) {
            scene.label = ""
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
        scene.label = "$missing"
        (listOf(game.side.square) + game.path).zipWithNext().forEach { (from, to) ->
            if (EsmorgaMap.toll(from, to) > 0) {
                hop(scene.place(from), EsmorgaMap.Dock)
                scene.sailing = true
                scene.look(1f, 0f)
                effects.play(Sound.SPLASH)
                glide(SAIL_MS) { t ->
                    scene.boat = EsmorgaMap.sail(t)
                    scene.places[game.current] = scene.boat
                }
                scene.sailing = false
                scene.boat = EsmorgaMap.Mooring
                hop(EsmorgaMap.Mooring, scene.place(to))
            } else {
                hop(scene.place(from), scene.place(to))
            }
            missing--
            scene.label = if (missing > 0) "$missing" else ""
            scene.frame++
        }
        delay(ARRIVE_MS)
        arrived()
    }

    LaunchedEffect(game, whole, ground) {
        scene.frame++
        if (reduced) return@LaunchedEffect
        var last = 0L
        while (true) {
            val busy = withInfiniteAnimationFrameNanos { now ->
                val passed = if (last == 0L) 0.016f else ((now - last) / 1e9f).coerceAtMost(0.1f)
                last = now
                scene.time += passed
                var still = true
                // Quien no va andando se desliza hasta su sitio, por si una sorpresa lo ha movido.
                game.sides.forEachIndexed { index, side ->
                    if (game.phase == Phase.MOVE && index == game.current) return@forEachIndexed
                    val (x, y) = scene.places[index]
                    val (toX, toY) = scene.place(side.square)
                    val amount = 1 - exp(-passed * 6)
                    if (abs(toX - x) + abs(toY - y) > 0.1f) still = false
                    scene.places[index] = x + (toX - x) * amount to y + (toY - y) * amount
                }
                val goal = scene.goal
                if (goal != null && scene.camera?.follow(goal, 1 - exp(-passed * 4)) != true) still = false
                scene.frame++
                !still || game.phase == Phase.MOVE
            }
            if (!busy) {
                delay(IDLE_FRAME_MS)
                last = 0L
            }
        }
    }

    val description = stringResource(R.string.esmorga_board)
    val tools = remember { Tools() }
    Spacer(
        modifier.semantics { contentDescription = description }.background(Sea).drawBehind {
            scene.frame
            if (reduced) game.sides.forEachIndexed { index, side -> if (game.phase != Phase.MOVE || index != game.current) scene.places[index] = scene.place(side.square) }
            val goal = cameraFor(game, scene, whole)
            scene.goal = goal
            // La primera vez se llega desde lejos. Sin animaciones, se cambia de golpe.
            val camera = if (reduced) goal else scene.camera ?: cameraFor(game, scene, whole = true).also { scene.camera = it }
            drawIntoCanvas { ground?.let { ground -> drawIsland(it.nativeCanvas, ground, sprites, tools, game, scene, camera, whole, portraits) } }
        },
    )
}

private fun DrawScope.cameraFor(game: Esmorga, scene: Scene, whole: Boolean): Camera {
    if (whole) {
        val zoom = size.width / ISLAND_WIDTH * 0.9f
        val tilt = (size.height * 0.94f / (ISLAND_HEIGHT * zoom)).coerceIn(0.6f, 0.95f)
        return Camera(60f, 80f, minOf(zoom, size.height / (ISLAND_HEIGHT * 0.62f)), tilt)
    }
    val (x, y) = scene.places[game.current]
    // En un cruce se aleja un poco para ver a dónde lleva cada camino.
    val shown = if (game.phase == Phase.FORK) CLOSE_WIDTH * 1.5f else CLOSE_WIDTH
    val zoom = size.width / shown
    val feet = minOf(size.height * HORIZON + 3.3f * zoom, size.height - CARD_HEIGHT * density)
    return Camera(x.coerceIn(20f, 102f), y - (feet - size.height * HORIZON) / (zoom * 0.66f), zoom, 0.66f)
}

/** Pinceles que se reutilizan en cada fotograma. */
private class Tools {
    val matrix = Matrix()
    val pixels = Paint().apply { isFilterBitmap = false }
    val shade = Paint().apply { colorFilter = PorterDuffColorFilter(0xFF101830.toInt(), PorterDuff.Mode.SRC_IN) }
    val shape = Paint().apply { isAntiAlias = true }
    val text = Paint().apply { isAntiAlias = true; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    val box = RectF()
    val from = FloatArray(8)
    val to = FloatArray(8)
}

private class Standee(val y: Float, val draw: () -> Unit)

private fun DrawScope.drawIsland(canvas: Canvas, ground: Bitmap, sprites: Sprites, tools: Tools, game: Esmorga, scene: Scene, camera: Camera, whole: Boolean, avatars: List<Avatar>) {
    val middle = size.height * HORIZON
    val far = 1.9f * size.height / camera.zoom
    fun near(y: Float) = far / (far - (y - camera.y) * 0.7f).coerceAtLeast(far * 0.2f)
    fun screenX(x: Float, y: Float) = size.width / 2 + (x - camera.x) * camera.zoom * near(y)
    fun screenY(y: Float) = middle + (y - camera.y) * camera.zoom * camera.tilt * near(y)

    // El suelo entero es una imagen: basta con decir a dónde van cuatro puntos. Se eligen cerca, donde la perspectiva no se dispara.
    val top = maxOf(EsmorgaMap.TOP, camera.y - far)
    val bottom = minOf(EsmorgaMap.TOP + EsmorgaMap.HEIGHT, camera.y + far * 0.8f)
    listOf(EsmorgaMap.LEFT to top, EsmorgaMap.LEFT + EsmorgaMap.WIDTH to top, EsmorgaMap.LEFT + EsmorgaMap.WIDTH to bottom, EsmorgaMap.LEFT to bottom).forEachIndexed { i, (x, y) ->
        tools.from[i * 2] = (x - EsmorgaMap.LEFT) * TEXELS
        tools.from[i * 2 + 1] = (y - EsmorgaMap.TOP) * TEXELS
        tools.to[i * 2] = screenX(x, y)
        tools.to[i * 2 + 1] = screenY(y)
    }
    tools.matrix.setPolyToPoly(tools.from, 0, tools.to, 0, 4)
    canvas.save()
    canvas.clipRect(0f, 0f, size.width, size.height)
    canvas.drawBitmap(ground, tools.matrix, tools.pixels)

    /** Un dibujo de pie en el punto dado, levantado [lift] unidades. */
    fun stand(image: Bitmap, x: Float, y: Float, scale: Float = 1f, lift: Float = 0f, mirrored: Boolean = false, shadow: Boolean = false) {
        val unit = camera.zoom * near(y)
        val pixel = unit * PIXEL * scale
        val left = screenX(x, y) - image.width * pixel / 2
        val feet = screenY(y) + unit * 0.6f
        if (left > size.width || left + image.width * pixel < 0 || feet < 0 || feet - image.height * pixel > size.height) return
        if (shadow) {
            // Al saltar, la sombra se separa de los pies, encoge y se aclara.
            val fade = 1 - lift.coerceAtMost(10f) * 0.05f
            tools.shape.color = 0xFF101830.toInt()
            tools.shape.alpha = (70 * fade).toInt()
            tools.box.set(screenX(x, y) - unit * 2.6f * fade, feet - unit * 1.1f * fade, screenX(x, y) + unit * 2.6f * fade, feet + unit * 0.5f * fade)
            canvas.drawOval(tools.box, tools.shape)
            tools.shade.alpha = (SHADE * fade).toInt()
            canvas.save()
            canvas.translate(screenX(x, y) + unit * SHADE_X * lift, feet - unit * SHADE_Y * camera.tilt * lift)
            canvas.scale(unit, unit)
            canvas.drawBitmap(image, shadowMatrix(image.width, image.height, 0f, 0f, scale * fade, camera.tilt), tools.shade)
            canvas.restore()
        }
        val base = feet - lift * unit
        tools.matrix.setScale(if (mirrored) -pixel else pixel, pixel)
        tools.matrix.postTranslate(if (mirrored) left + image.width * pixel else left, base - image.height * pixel)
        canvas.drawBitmap(image, tools.matrix, tools.pixels)
    }

    val standees = ArrayList<Standee>(64)
    EsmorgaMap.decor.forEach { standees += Standee(it.y) { stand(sprites.scenery(it.name).asAndroidBitmap(), it.x, it.y) } }
    standees += Standee(scene.boat.second) { stand(sprites.scenery("barco").asAndroidBitmap(), scene.boat.first, scene.boat.second + 1f, 0.9f) }
    // La meiga y el cofre están al fondo de su casilla, para que quepa quien caiga en ella.
    EsmorgaMap.spots[EsmorgaMap.WITCH].let { spot ->
        standees += Standee(spot.y - 2.8f) {
            stand(sprites.scenery(if (game.awake) "meiga" else "meiga.dormida").asAndroidBitmap(), spot.x, spot.y - 2.8f, shadow = true)
            if (!game.awake) repeat(3) { i ->
                val rise = (scene.time * 0.35f + i / 3f) % 1f
                val unit = camera.zoom * near(spot.y)
                tools.text.textSize = unit * (1.6f + rise * 1.4f)
                tools.text.color = Color.White.copy(alpha = 1f - rise).toArgb()
                canvas.drawText("z", screenX(spot.x, spot.y) + unit * (4.5f + rise * 3f), screenY(spot.y) - unit * (9f + rise * 6f), tools.text)
            }
        }
    }
    EsmorgaMap.spots[EsmorgaMap.CHEST].let { spot -> standees += Standee(spot.y - 1.8f) { stand(sprites.scenery("cofre").asAndroidBitmap(), spot.x, spot.y - 1.8f, 0.85f, shadow = true) } }
    game.traps.forEach { trap ->
        val spot = EsmorgaMap.spots[trap.spot]
        standees += Standee(spot.y + 0.1f) { stand(sprites.scenery("trampa").asAndroidBitmap(), spot.x, spot.y + 2f, 0.9f) }
    }
    game.stars.forEach { star ->
        val spot = EsmorgaMap.spots[star]
        standees += Standee(spot.y - 0.2f) { stand(sprites.scenery("star").asAndroidBitmap(), spot.x, spot.y - 1f, if (whole) 1.9f else 1.05f, 4f + sin(scene.time * 2.4f + star) * 0.8f, shadow = true) }
    }
    game.sides.indices.forEach { index ->
        val turn = index == game.current
        val (x, y) = scene.places[index]
        // Quienes coinciden en una casilla se ponen en corro, y quien juega se queda en el centro.
        val group = if (turn) emptyList() else game.sides.indices.filter { it != game.current && game.sides[it].square == game.sides[index].square }
        val place = group.indexOf(index)
        val around = if (turn) 0f to 0f else ((place - (group.size - 1) / 2f) * 3.4f) to -2.2f - (place % 2) * 1.2f
        val px = x + around.first
        val py = y + around.second
        standees += Standee(py + if (turn) 0.3f else 0f) {
            val unit = camera.zoom * near(py)
            if (turn && scene.sailing) {
                stand(sprites.avatar(avatars[index], scene.facing).asAndroidBitmap(), px, py, 0.9f, 4f, scene.mirrored)
                return@Standee
            }
            val pose = if (turn && scene.lift > 0.6f) Pose.JUMP else Pose.STAND
            val image = sprites.avatar(avatars[index], if (turn) scene.facing else Facing.DOWN, pose).asAndroidBitmap()
            stand(image, px, py, if (turn) 1.12f else 0.95f, if (turn) scene.lift else 0f, turn && scene.mirrored, shadow = true)
            // El dado, los pasos que quedan o la flecha de quien tiene el turno.
            if (turn) crown(canvas, tools, game, scene, screenX(px, py), screenY(py) - unit * (14.5f + scene.lift), unit)
        }
    }
    standees.sortBy { it.y }
    standees.forEach { it.draw() }

    // En un cruce, cada camino lleva la letra de su botón.
    game.routes.forEachIndexed { index, next ->
        val spot = EsmorgaMap.spots[next]
        val unit = camera.zoom * near(spot.y)
        badge(canvas, tools, "AB"[index].toString(), screenX(spot.x, spot.y), screenY(spot.y) - unit * 5f, unit * 3.4f, 0xFFFFCB3D.toInt())
    }
    canvas.restore()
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
