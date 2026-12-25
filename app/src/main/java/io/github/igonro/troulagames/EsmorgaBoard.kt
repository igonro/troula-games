package io.github.igonro.troulagames

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Casillas por lado. Las 24 forman el borde de un cuadrado y el centro queda libre. */
private const val EDGE = BOARD_SIZE / 4 + 1

/** Las que no son de minijuego se distinguen por el fondo oscuro. */
private val SpecialColor = Color(0xFF3B2A85)
val Gold = Color(0xFFFFCB3D)
val QuizColor = Color(0xFF7FE3C3)

private val SideColors = TeamColors + listOf(
    Color(0xFFB59BFF), Color(0xFFFF94CB), Color(0xFFFFA95C), Color(0xFF5FD0D0), Color(0xFFC9A68A), Color(0xFFB9BFCC),
)

fun sideColor(side: Int) = SideColors[side]

val SideCount = SideColors.size

@Composable
fun Esmorga.sideName(side: Int) = if (teams) teamName(side) else names[sides[side].members.single()]

/** Columna y fila de una casilla, en el sentido de las agujas del reloj desde arriba a la izquierda. */
fun boardCell(square: Int): Pair<Int, Int> {
    val last = EDGE - 1
    val along = square % last
    return when (square / last) {
        0 -> along to 0
        1 -> last to along
        2 -> last - along to last
        else -> 0 to last - along
    }
}

/** Tablero con las fichas. [walked] son las casillas que ya ha avanzado en la tirada actual quien tiene el turno. */
@Composable
fun Board(game: Esmorga, walked: Int, center: @Composable ColumnScope.() -> Unit) {
    val description = stringResource(R.string.esmorga_board)
    BoxWithConstraints(Modifier.fillMaxWidth().aspectRatio(1f)) {
        val cell = maxWidth / EDGE
        Box(Modifier.clearAndSetSemantics { contentDescription = description }) {
            game.board.forEachIndexed { index, square ->
                val (column, row) = boardCell(index)
                SquareTile(square, index in game.stars, cell, Modifier.offset(cell * column, cell * row))
            }
            // La ficha de quien juega va encima de las demás.
            (game.sides.indices - game.current + game.current).forEach { index ->
                val side = game.sides[index]
                val square = (side.square + if (index == game.current) walked else 0) % BOARD_SIZE
                // Las fichas que coinciden se reparten por la casilla.
                val place = game.sides.take(index).count { it.square == side.square }
                Piece(game, index, square, place, cell)
            }
        }
        Column(
            Modifier.align(Alignment.Center).size(cell * (EDGE - 2)).padding(8.dp),
            Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
            center,
        )
    }
}

@Composable
private fun SquareTile(square: Square, hasStar: Boolean, cell: Dp, modifier: Modifier) {
    val shape = RoundedCornerShape(10.dp)
    val color = square.game?.color ?: SpecialColor
    Box(modifier.size(cell).padding(2.dp).background(color, shape).then(if (hasStar) Modifier.border(3.dp, Gold, shape) else Modifier)) {
        TileIcon(square, cell * 0.55f, Modifier.align(Alignment.Center))
        if (hasStar) {
            Icon(
                painterResource(R.drawable.ic_star),
                null,
                Modifier.align(Alignment.TopEnd).size(cell * 0.5f).background(Gold, CircleShape).padding(2.dp),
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
        Tile.COINS -> Text("+$TILE_COINS", modifier, Gold, fontSize = font, fontWeight = FontWeight.Bold)
        Tile.LOSE -> Text("−$TILE_COINS", modifier, TeamRed, fontSize = font, fontWeight = FontWeight.Bold)
        Tile.SURPRISE -> Text("?", modifier, Color.White, fontSize = font, fontWeight = FontWeight.Bold)
        Tile.DUEL -> Icon(painterResource(R.drawable.ic_duel), null, modifier.size(size), tint = Gold)
        Tile.GIFT -> Icon(painterResource(R.drawable.ic_gift), null, modifier.size(size), tint = Color(0xFFFF94CB))
        Tile.QUIZ -> Icon(painterResource(R.drawable.game_preguntas), null, modifier.size(size), tint = QuizColor)
    }
}

@Composable
private fun Piece(game: Esmorga, side: Int, square: Int, place: Int, cell: Dp) {
    val (column, row) = boardCell(square)
    val size = cell * if (side == game.current) 0.58f else 0.46f
    val x by animateDpAsState(cell * (column + 0.04f + 0.23f * (place % 3)), label = "x")
    val y by animateDpAsState(cell * (row + 0.96f - 0.24f * (place / 3)) - size, label = "y")
    Token(game, side, size, Modifier.offset(x, y))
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

/** Marcador. [gains] son las monedas que acaba de ganar o perder cada uno. */
@Composable
fun Standings(game: Esmorga, order: List<Int> = game.sides.indices.toList(), gains: List<Int>? = null) = Panel {
    order.forEach { index ->
        val side = game.sides[index]
        val description = stringResource(R.string.esmorga_stars_coins, side.stars, side.coins)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Token(game, index, 28.dp)
            Column(Modifier.weight(1f)) {
                Text(game.sideName(index), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                val details = listOfNotNull(
                    side.members.joinToString(", ") { game.names[it] }.takeIf { game.teams },
                    side.item?.let { stringResource(it.title) },
                )
                if (details.isNotEmpty()) {
                    Text(details.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            val gain = gains?.get(index)
            if (gain != null) {
                Text(
                    if (gain < 0) "−${-gain}" else "+$gain",
                    color = if (gain < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            Row(
                Modifier.clearAndSetSemantics { contentDescription = description },
                Arrangement.spacedBy(4.dp),
                Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_star), null, Modifier.size(20.dp))
                Text("${side.stars}", style = MaterialTheme.typography.titleLarge)
                Icon(painterResource(R.drawable.ic_coin), null, Modifier.padding(start = 4.dp).size(18.dp))
                Text("${side.coins}", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}
