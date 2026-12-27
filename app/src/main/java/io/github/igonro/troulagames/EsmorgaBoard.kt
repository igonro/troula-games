package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
    val people = only.sortedBy { if (gains != null) -gains[it] else if (podium || game.sides.size > 4) game.placeOf(it) else 0 }.map { index ->
        val side = game.sides[index]
        val name = if (game.teams) side.members.joinToString(" + ") { game.names[it] } else game.sideName(index)
        Standing(name, "🐚${side.stars} 🌰${side.coins}", if (podium) game.placeOf(index) else 0, index, gain = gains?.get(index) ?: 0)
    }
    Scores(ScreenBuilder().apply { scores("", people, podium, limit = if (podium) 3 else 4) }.build().getJSONArray("ui").getJSONObject(0), "esmorga")
}

/** Con más bandos, en la cabecera solo caben quien juega y los dos siguientes. */
private const val BAR_SIDES = 4

/**
 * Cómo va cada uno, en la cabecera. Si son muchos, primero quien tiene el turno y después a quiénes les toca, para que estén atentos.
 * Al tocarlo se ven todos.
 */
@Composable
fun RowScope.SideBar(game: Esmorga) {
    var open by remember { mutableStateOf(false) }
    if (open) SidesDialog(game) { open = false }
    val all = game.sides.indices.toList()
    val shown = if (all.size <= BAR_SIDES) all else game.upcoming.take(BAR_SIDES - 1)
    val more = stringResource(R.string.esmorga_see_all)
    Row(Modifier.weight(1f).clip(ChipShape).clickable(onClickLabel = more, role = Role.Button) { open = true }, Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
        shown.forEach { SideChip(game, it, Modifier.weight(1f)) }
        if (shown.size < all.size) {
            Box(Modifier.background(Color(0xFF4A3A8C), ChipShape).size(42.dp, 38.dp).semantics { contentDescription = more }, Alignment.Center) {
                Text("+${all.size - shown.size}", color = Color.White, fontWeight = FontWeight.Bold)
            }
        }
    }
}

private val ChipShape = RoundedCornerShape(11.dp)

@Composable
private fun SideChip(game: Esmorga, index: Int, modifier: Modifier) {
    val side = game.sides[index]
    val says = sideSays(game, index)
    val turn = index == game.current
    Row(
        modifier.clearAndSetSemantics { contentDescription = says }
            .height(38.dp)
            .background(if (turn) Color(0xFF4A3A8C) else Color(0xFF1C1440), ChipShape)
            .then(if (turn) Modifier.border(2.dp, sideColor(index), ChipShape) else Modifier)
            .padding(start = 4.dp),
        Arrangement.spacedBy(3.dp),
        Alignment.CenterVertically,
    ) {
        Face(portraitOf(game.names[side.members.first()]), sideColor(index), 26.dp)
        val size = with(LocalDensity.current) { 12.dp.toSp() }
        Column(Modifier.weight(1f)) {
            listOf("🐚${side.stars}", "🌰${side.coins}").forEach { PixelText(it, color = Color.White, fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.Bold, softWrap = false) }
        }
    }
}

@Composable
private fun sideSays(game: Esmorga, index: Int): String {
    val side = game.sides[index]
    return "${game.placeOf(index)}.º ${game.sideName(index)}, 🐚 ${side.stars}, 🌰 ${side.coins}. " + side.items.map { stringResource(it.title) }.joinToString(", ")
}

/** Todos, en el orden en que les toca, con su puesto, lo que tienen y sus objetos. */
@Composable
private fun SidesDialog(game: Esmorga, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text(stringResource(R.string.esmorga_turn_order)) },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
            game.upcoming.forEachIndexed { order, index ->
                val side = game.sides[index]
                val says = sideSays(game, index)
                Row(
                    Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = says }
                        .background(if (order == 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest, ChipShape)
                        .padding(8.dp, 5.dp),
                    Arrangement.spacedBy(8.dp),
                    Alignment.CenterVertically,
                ) {
                    Face(portraitOf(game.names[side.members.first()]), sideColor(index), 34.dp)
                    Column(Modifier.weight(1f)) {
                        Text(game.sideName(index), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                        PixelText("🐚${side.stars}  🌰${side.coins}  " + side.items.joinToString(" ") { it.icon }, maxLines = 1, style = MaterialTheme.typography.bodyMedium)
                    }
                    Place(game.placeOf(index))
                }
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
)

private val PlaceColors = listOf(Color(0xFFFFCB3D), Color(0xFFD9DEE8), Color(0xFFE8A86B))

@Composable
private fun Place(place: Int) = Box(Modifier.size(34.dp, 28.dp).background(PlaceColors.getOrElse(place - 1) { Color(0x33888888) }, RoundedCornerShape(8.dp)), Alignment.Center) {
    Text("$place.º", color = if (place <= PlaceColors.size) Ink else MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
}
