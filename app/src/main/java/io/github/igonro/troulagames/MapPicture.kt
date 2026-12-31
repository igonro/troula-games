package io.github.igonro.troulagames

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.igonro.troulagames.Esmorga.Phase
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val STARS = 2

private data class Picture(val land: Land, val people: List<Avatar>, val width: Int, val height: Int)

/** El último de cada mapa, para no volver a pintarlo al volver a la pantalla. */
private val pictures = object : LinkedHashMap<Picture, ImageBitmap>() {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Picture, ImageBitmap>) = size > 4
}

/**
 * Un trozo de [land] como si se estuviera jugando: con sus casillas, su personaje, vieiras y [people]. Está quieto, así que se pinta una sola vez,
 * en segundo plano. [shown] es la parte del ancho que queda a la vista, si hay algo encima a la derecha.
 */
@Composable
fun MapPicture(land: Land, people: List<Avatar>, modifier: Modifier, shown: Float = 1f) = BoxWithConstraints(modifier) {
    val sprites = rememberSprites()
    val context = LocalContext.current
    val density = LocalDensity.current
    val key = Picture(land, people, constraints.maxWidth, constraints.maxHeight)
    val image by produceState(pictures[key], key) {
        value = pictures[key] ?: withContext(Dispatchers.Default) {
            paintPicture(key, landImage(context, land) { inSampleSize = 2; inPreferredConfig = Bitmap.Config.RGB_565 }, sprites, density, shown)
        }.also { pictures[key] = it }
    }
    image?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
}

private fun paintPicture(picture: Picture, ground: Bitmap, sprites: Sprites, density: Density, shown: Float): ImageBitmap {
    val (land, people, width, height) = picture
    val map = land.map
    val zoom = width / map.width.toFloat()
    val half = height / 2 / zoom
    // Alrededor del personaje del mapa, que es lo que lo distingue.
    val top = map.spots.minOf { it.y - 40 * it.scale }.coerceAtLeast(0f)
    val bottom = map.spots.maxOf { it.y + 20 * it.scale }.coerceAtMost(map.height.toFloat())
    val middle = (map.spots.firstNotNullOfOrNull { it.person?.get(1) } ?: map.points.getValue("coca")[1]).coerceIn(top + half, bottom - half)
    // Siempre el mismo reparto, con la gente y las vieiras repartidas por las casillas que se ven.
    val start = startEsmorga(people.map { "" }, EsmorgaOptions(land), Random(land.ordinal))
    val free = map.starSpots.filter { map.spots[it].x < map.width * shown && map.spots[it].y in middle - half * 0.7f..middle + half * 0.95f }
    val chosen = List(people.size + STARS) { free[(it * 2 + 1) * free.size / (2 * (people.size + STARS))] }
    val (stars, squares) = chosen.withIndex().partition { it.index % 3 == 1 && it.index / 3 < STARS }
    val game = start.copy(
        sides = people.indices.map { Side(listOf(it), square = squares[it].value) },
        stars = stars.map { it.value },
        phase = Phase.LAND,
        notes = emptyList(),
    )
    val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(image.asImageBitmap()), Size(width.toFloat(), height.toFloat())) {
        val scene = Scene(map, game).apply { still = true }
        MapPainter(drawContext.canvas.nativeCanvas, this, sprites, Tools(), game, scene, Camera(map.width / 2f, middle, zoom), whole = true, people, Quality.PRETTY).paint(ground)
    }
    return image.asImageBitmap()
}
