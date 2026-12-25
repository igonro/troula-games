package io.github.igonro.troulagames

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Casillas de ancho y de alto. Las 24 forman el borde de un rectángulo y el centro queda libre. */
private const val COLUMNS = 6
private const val ROWS = BOARD_SIZE / 2 + 2 - COLUMNS

val Gold = Color(0xFFFFCB3D)

private val SideColors = TeamColors + listOf(
    Color(0xFFB59BFF), Color(0xFFFF94CB), Color(0xFFFFA95C), Color(0xFF5FD0D0), Color(0xFFC9A68A), Color(0xFFB9BFCC),
)

fun sideColor(side: Int) = SideColors[side]

val SideCount = SideColors.size

@Composable
fun Esmorga.sideName(side: Int) = if (teams) teamName(side) else names[sides[side].members.single()]

/** Columna y fila de una casilla, en el sentido de las agujas del reloj desde arriba a la izquierda. */
fun boardCell(square: Int): Pair<Int, Int> {
    val right = COLUMNS - 1
    val bottom = ROWS - 1
    return when {
        square < right -> square to 0
        square < right + bottom -> right to square - right
        square < 2 * right + bottom -> 2 * right + bottom - square to bottom
        else -> 0 to BOARD_SIZE - square
    }
}

/** Tablero con las fichas. [walked] son las casillas que ya ha avanzado en la tirada actual quien tiene el turno y [below], el sitio que se deja debajo. */
@Composable
fun Board(game: Esmorga, walked: Int, below: Dp, center: @Composable ColumnScope.() -> Unit) {
    val description = stringResource(R.string.esmorga_board)
    val tall = ((LocalStage.current.height - below) / ROWS).coerceAtLeast(36.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth / COLUMNS
        val high = minOf(tall, wide * 1.05f)
        Box(Modifier.size(maxWidth, high * ROWS).clearAndSetSemantics { contentDescription = description }) {
            Fair(Modifier.offset(wide * 0.5f, high * 0.5f).size(wide * (COLUMNS - 1), high * (ROWS - 1)))
            game.board.forEachIndexed { index, square ->
                val (column, row) = boardCell(index)
                SquareTile(square, index in game.stars, minOf(wide, high), Modifier.offset(wide * column, high * row).size(wide, high))
            }
            // La ficha de quien juega va encima de las demás.
            (game.sides.indices - game.current + game.current).forEach { index ->
                val side = game.sides[index]
                val square = (side.square + if (index == game.current) walked else 0) % BOARD_SIZE
                // Las fichas que coinciden se reparten por la casilla.
                val place = game.sides.take(index).count { it.square == side.square }
                Piece(game, index, square, place, wide, high)
            }
        }
        Column(
            Modifier.offset(wide, high).size(wide * (COLUMNS - 2), high * (ROWS - 2)).padding(start = 8.dp, end = 8.dp, top = 26.dp, bottom = 8.dp),
            Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
            center,
        )
    }
}

/** La plaza en fiestas, en medio del tablero: suelo iluminado y dos tiras de bombillas. */
@Composable
private fun Fair(modifier: Modifier) {
    val reduced = LocalReducedMotion.current
    val beat = if (reduced) 0f else rememberInfiniteTransition(label = "luces").animateFloat(0f, 1f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "luces").value
    Canvas(modifier) {
        drawRect(Brush.radialGradient(listOf(Color(0xFF6A3FA8), Color(0xFF3A2378), Color(0xFF241552)), Offset(size.width / 2, size.height * 0.45f), size.height * 0.62f))
        // Los haces de los focos.
        listOf(0.12f to 0.42f, 0.88f to 0.58f).forEach { (from, to) ->
            drawPath(
                Path().apply { moveTo(size.width * from, size.height); lineTo(size.width * (to - 0.16f), size.height * 0.1f); lineTo(size.width * (to + 0.16f), size.height * 0.1f); close() },
                Brush.verticalGradient(listOf(Color(0x00FFE9A8), Color(0x2EFFE9A8))),
            )
        }
        val colors = listOf(Color(0xFFFFCB3D), Color(0xFFFF7D6E), Color(0xFF63BDFF), Color(0xFF3FD3A5), Color(0xFFFF94CB))
        val inset = size.width / (COLUMNS - 1) * 0.5f
        val top = size.height / (ROWS - 1) * 0.5f
        repeat(2) { half ->
            val start = Offset(inset + (size.width - inset * 2) * half / 2, top + 3.dp.toPx())
            val span = (size.width - inset * 2) / 2
            val sag = 22.dp.toPx()
            drawPath(Path().apply { moveTo(start.x, start.y); quadraticTo(start.x + span / 2, start.y + sag * 2, start.x + span, start.y) }, Color(0xFF120A2E), style = Stroke(1.5.dp.toPx()))
            repeat(5) { index ->
                val t = (index + 0.5f) / 5
                val at = Offset(start.x + span * t, start.y + sag * 4 * t * (1 - t) + 4.dp.toPx())
                val color = colors[(index + half * 2) % colors.size]
                val glow = if ((index + half) % 2 == 0) beat else 1 - beat
                drawCircle(color.copy(alpha = 0.18f + 0.22f * glow), 9.dp.toPx(), at)
                drawCircle(lerp(color, Color.White, 0.25f), 4.dp.toPx(), at)
            }
        }
    }
}

/** Los colores de las casillas que no son un minijuego. */
private val TileColors = mapOf(
    Tile.COINS to Color(0xFF1F8A5B), Tile.LOSE to Color(0xFF9C2B3B), Tile.SURPRISE to Color(0xFF7A4DE0), Tile.DUEL to Color(0xFF2B2440), Tile.GIFT to Color(0xFFB0357E), Tile.QUIZ to Color(0xFF1F5FB8),
)

@Composable
private fun SquareTile(square: Square, hasStar: Boolean, cell: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val color = square.game?.color ?: TileColors.getValue(square.tile)
    Box(modifier.padding(1.5.dp).background(lerp(color, Color.Black, 0.4f), shape).padding(bottom = 4.dp).background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.22f), color)), shape).then(if (hasStar) Modifier.border(3.dp, Gold, shape) else Modifier)) {
        TileIcon(square, cell * 0.56f, Modifier.align(Alignment.Center))
        if (hasStar) {
            Icon(
                painterResource(R.drawable.ic_star),
                null,
                Modifier.align(Alignment.TopEnd).offset(3.dp, (-3).dp).size(cell * 0.5f).background(Gold, CircleShape).border(1.5.dp, Ink, CircleShape).padding(3.dp),
                tint = Ink,
            )
        }
    }
}

@Composable
fun TileIcon(square: Square, size: Dp, modifier: Modifier = Modifier) {
    val game = square.game
    // Dentro de la casilla la letra no puede crecer con los ajustes del móvil.
    val font = with(LocalDensity.current) { (size * 0.75f).toSp() }
    when (square.tile) {
        Tile.GAME -> if (game != null) Icon(painterResource(game.icon), null, modifier.size(size), tint = Ink)
        Tile.COINS -> Text("+$TILE_COINS", modifier, Color.White, fontSize = font, fontWeight = FontWeight.Bold)
        Tile.LOSE -> Text("−$TILE_COINS", modifier, Color.White, fontSize = font, fontWeight = FontWeight.Bold)
        Tile.SURPRISE -> Text("?", modifier, Color.White, fontSize = font, fontWeight = FontWeight.Bold)
        Tile.DUEL -> Icon(painterResource(R.drawable.ic_duel), null, modifier.size(size), tint = Gold)
        Tile.GIFT -> Icon(painterResource(R.drawable.ic_gift), null, modifier.size(size), tint = Color.White)
        Tile.QUIZ -> Icon(painterResource(R.drawable.game_preguntas), null, modifier.size(size), tint = Color.White)
    }
}

@Composable
private fun Piece(game: Esmorga, side: Int, square: Int, place: Int, wide: Dp, high: Dp) {
    val (column, row) = boardCell(square)
    val cell = minOf(wide, high)
    val size = cell * if (side == game.current) 0.66f else 0.5f
    val x by animateDpAsState(wide * column + 2.dp + cell * 0.24f * (place % 3), label = "x")
    val y by animateDpAsState(high * (row + 1) - 4.dp - cell * 0.24f * (place / 3) - size, label = "y")
    Token(game, side, size, Modifier.offset(x, y).shadow(4.dp, CircleShape))
}

/** Ficha de un bando, con su color y su inicial. */
@Composable
fun Token(game: Esmorga, side: Int, size: Dp, modifier: Modifier = Modifier) {
    val name = game.names[game.sides[side].members.first()]
    // De «Jugador 3» interesa el 3.
    val initial = name.last().takeIf(Char::isDigit) ?: (name.firstOrNull(Char::isLetter) ?: name.first()).uppercaseChar()
    val font = with(LocalDensity.current) { (size * 0.55f).toSp() }
    Box(modifier.size(size).background(sideColor(side), CircleShape).border(1.5.dp, Ink, CircleShape), Alignment.Center) {
        if (!game.teams) Text("$initial", color = Ink, fontSize = font, lineHeight = font, fontWeight = FontWeight.Bold)
    }
}

/** Dado numerado de marfil. Mientras [rolling], cada cara sale algo torcida, como al rodar. */
@Composable
fun Die(value: Int, size: Dp, rolling: Boolean = false) {
    val font = with(LocalDensity.current) { (size * 0.55f).toSp() }
    val shape = RoundedCornerShape(22)
    val tilt = if (rolling) (value * 37 % 50 - 25).toFloat() else 0f
    Box(
        Modifier
            .size(size)
            .graphicsLayer { rotationZ = tilt }
            .shadow(4.dp, shape)
            .background(Color(0xFFD9CFB8), shape)
            .padding(bottom = size * 0.06f)
            .background(Brush.verticalGradient(listOf(Color.White, Color(0xFFF4EEDF))), shape)
            .border(1.dp, Color(0xFFBDB29A), shape),
        Alignment.Center,
    ) {
        Text("$value", color = Ink, fontSize = font, lineHeight = font, fontFamily = Lilita)
    }
}

/** Marcador con la ficha de cada bando. [gains] son las monedas que acaba de ganar o perder cada uno y el regalo, lo que tiene guardado. */
@Composable
fun Standings(game: Esmorga, gains: List<Int>? = null, podium: Boolean = false) {
    fun ahead(side: Int) = game.sides.count { it.stars > game.sides[side].stars || it.stars == game.sides[side].stars && it.coins > game.sides[side].coins }
    val people = game.sides.indices.sortedBy { if (podium || game.sides.size > 4) ahead(it) else 0 }.map { index ->
        val side = game.sides[index]
        val name = if (game.teams) side.members.joinToString(" + ") { game.names[it] } else game.sideName(index)
        Standing(name, "⭐${side.stars} 💰${side.coins}" + if (side.item != null) " 🎁" else "", if (podium) 1 + ahead(index) else 0, index, gain = gains?.get(index) ?: 0)
    }
    Scores(ScreenBuilder().apply { scores("", people, podium, limit = if (podium) 3 else 4) }.build().getJSONArray("ui").getJSONObject(0), "esmorga")
}
