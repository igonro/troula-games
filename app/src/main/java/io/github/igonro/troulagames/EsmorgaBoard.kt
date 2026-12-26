package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

val Gold = Color(0xFFFFCB3D)

private val SideColors = TeamColors + listOf(
    Color(0xFFB59BFF), Color(0xFFFF94CB), Color(0xFFFFA95C), Color(0xFF5FD0D0), Color(0xFFC9A68A), Color(0xFFB9BFCC),
)

fun sideColor(side: Int) = SideColors[side]

val SideCount = SideColors.size

@Composable
fun Esmorga.sideName(side: Int) = if (teams) teamName(side) else names[sides[side].members.single()]

/** Marcador con la ficha de los bandos de [only]. [gains] son las monedas que acaba de ganar o perder cada uno, y entonces van por ellas. */
@Composable
fun Standings(game: Esmorga, gains: List<Int>? = null, podium: Boolean = false, only: List<Int> = game.sides.indices.toList()) {
    fun ahead(side: Int) = game.sides.count { it.stars > game.sides[side].stars || it.stars == game.sides[side].stars && it.coins > game.sides[side].coins }
    val people = only.sortedBy { if (gains != null) -gains[it] else if (podium || game.sides.size > 4) ahead(it) else 0 }.map { index ->
        val side = game.sides[index]
        val name = if (game.teams) side.members.joinToString(" + ") { game.names[it] } else game.sideName(index)
        Standing(name, "⭐${side.stars} 💰${side.coins}", if (podium) 1 + ahead(index) else 0, index, gain = gains?.get(index) ?: 0)
    }
    Scores(ScreenBuilder().apply { scores("", people, podium, limit = if (podium) 3 else 4) }.build().getJSONArray("ui").getJSONObject(0), "esmorga")
}

/** Cómo va cada uno, siempre a la vista sobre el mapa: su cara, sus estrellas, sus monedas y sus objetos. */
@Composable
fun SideStrip(game: Esmorga) {
    val few = game.sides.size <= 4
    val columns = if (few) minOf(game.sides.size, 2) else 5
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        game.sides.indices.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { SideChip(game, it, few, Modifier.weight(1f)) }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SideChip(game: Esmorga, index: Int, wide: Boolean, modifier: Modifier) {
    val side = game.sides[index]
    val name = game.sideName(index)
    val says = "$name, ⭐ ${side.stars}, 💰 ${side.coins}. " + side.items.map { stringResource(it.title) }.joinToString(", ")
    val turn = index == game.current
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier.clearAndSetSemantics { contentDescription = says }
            .background(if (turn) Color(0xFF4A3A8C) else Color(0xFF2A2058), shape)
            .then(if (turn) Modifier.border(2.dp, sideColor(index), shape) else Modifier)
            .padding(if (wide) 4.dp else 3.dp),
        Arrangement.spacedBy(if (wide) 5.dp else 3.dp),
        Alignment.CenterVertically,
    ) {
        Face(portraitOf(game.names[side.members.first()]), sideColor(index), if (wide) 34.dp else 20.dp)
        val small = with(LocalDensity.current) { 11.dp.toSp() }
        val normal = with(LocalDensity.current) { 13.dp.toSp() }
        Column(Modifier.weight(1f)) {
            if (wide) {
                Text(name, color = Color.White, fontSize = small, lineHeight = normal, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("⭐${side.stars} 💰${side.coins} " + side.items.joinToString("") { it.icon }, color = Color.White, fontSize = normal, lineHeight = normal * 1.2f, fontWeight = FontWeight.Bold, maxLines = 1)
            } else {
                Text("⭐${side.stars}", color = Color.White, fontSize = small, lineHeight = normal, softWrap = false)
                Text("💰${side.coins}", color = Color.White, fontSize = small, lineHeight = normal, softWrap = false)
            }
        }
    }
}
