package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

val Gold = Color(0xFFFFCB3D)

private val SideColors = TeamColors + listOf(
    Color(0xFFB59BFF), Color(0xFFFF94CB), Color(0xFFFFA95C), Color(0xFF5FD0D0), Color(0xFFC9A68A), Color(0xFFB9BFCC),
)

fun sideColor(side: Int) = SideColors[side]

val SideCount = SideColors.size

fun Esmorga.personName(side: Int) = names[sides[side].player]

/** De quién es la bolsa de la ficha [side]: su equipo o, si no hay, la propia persona. */
@Composable
fun Esmorga.sideName(side: Int) = if (teams) teamName(sides[side].team) else personName(side)

/** El color de una ficha. Por equipos, todas las del mismo llevan el suyo. */
private fun Esmorga.seatOf(side: Int) = if (teams) sides[side].team else side
fun Esmorga.colorOf(side: Int) = sideColor(seatOf(side))

/** Marcador de las bolsas de [only]. [gains] son las monedas que acaba de ganar o perder cada uno, y entonces van por ellas. */
@Composable
fun Standings(game: Esmorga, gains: List<Int>? = null, podium: Boolean = false, only: List<Int> = game.heads) {
    val people = only.sortedBy { if (gains != null) -gains[it] else if (podium || game.sides.size > 4) game.placeOf(it) else 0 }.map { index ->
        val side = game.sides[index]
        val name = if (game.teams) game.mates(index).joinToString(" + ") { game.personName(it) } else game.sideName(index)
        Standing(name, "🐚${side.stars} 🌰${side.coins}", if (podium) game.placeOf(index) else 0, game.seatOf(index), gain = gains?.get(index) ?: 0)
    }
    Scores(ScreenBuilder().apply { scores("", people, podium, limit = if (podium) 3 else 4) }.build().getJSONArray("ui").getJSONObject(0), "esmorga")
}

/** Lo que ha hecho cada uno para ganar el premio final [bonus]. Por equipos, la media, con un decimal si hace falta. */
@Composable
fun BonusScores(game: Esmorga, bonus: Bonus) {
    val people = game.heads.sortedByDescending { game.scoreOf(it, bonus) }.map { index ->
        val score = game.scoreOf(index, bonus)
        val rounded = (score * 10).roundToInt()
        val shown = if (rounded % 10 == 0) "${rounded / 10}" else "${rounded / 10},${rounded % 10}"
        val name = if (game.teams) game.mates(index).joinToString(" + ") { game.personName(it) } else game.sideName(index)
        Standing(name, pluralStringResource(bonus.count, if (rounded == 10) 1 else 2, shown), 1 + game.heads.count { game.scoreOf(it, bonus) > score }, game.seatOf(index))
    }
    Scores(ScreenBuilder().apply { scores("", people, limit = 5) }.build().getJSONArray("ui").getJSONObject(0), bonus.name)
}

/**
 * Cómo va cada uno o cada equipo, en la cabecera. Si son muchos, primero quien tiene el turno y después a quiénes les toca, para que estén atentos.
 * Al tocarlo se ven todos.
 */
@Composable
fun RowScope.SideBar(game: Esmorga) {
    var open by remember { mutableStateOf(false) }
    if (open) SidesDialog(game) { open = false }
    val more = stringResource(R.string.esmorga_see_all)
    BoxWithConstraints(Modifier.weight(1f).clip(ChipShape).clickable(onClickLabel = more, role = Role.Button) { open = true }) {
        val scale = LocalDensity.current.fontScale
        val all = game.heads
        // En cada ficha caben la cara, los márgenes y tres cifras junto al icono.
        val compact = maxWidth >= (132 + 126 * scale).dp && all.size >= 3 && all.size != 4
        val columns = if (compact) 3 else 2
        val limit = columns * 2
        val order = if (all.size <= limit) all else game.upcoming.take(limit - 1) + -1
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            order.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(3.dp), Alignment.CenterVertically) {
                    row.forEach { index ->
                        if (index >= 0) SideChip(game, index, Modifier.weight(1f), compact)
                        else Box(Modifier.weight(1f).background(Color(0xFF4A3A8C), ChipShape).height(40.dp).semantics { contentDescription = more }, Alignment.Center) {
                            Text("+${all.size - limit + 1}", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

private val ChipShape = RoundedCornerShape(11.dp)

@Composable
private fun SideChip(game: Esmorga, index: Int, modifier: Modifier, compact: Boolean) {
    val side = game.sides[index]
    val says = sideSays(game, index)
    val turn = side.team == game.side.team
    Row(
        modifier.clearAndSetSemantics { contentDescription = says }
            .padding(vertical = 1.dp)
            .background(if (turn) Color(0xFF4A3A8C) else Color(0xFF1C1440), ChipShape)
            .then(if (turn) Modifier.border(2.dp, game.colorOf(index), ChipShape) else Modifier)
            .padding(start = 4.dp, top = 3.dp, bottom = 3.dp),
        Arrangement.spacedBy(3.dp),
        Alignment.CenterVertically,
    ) {
        // De un equipo sale quien juega o, si no le toca, el siguiente.
        Face(portraitOf(game.personName(if (game.teams) game.upcoming.first { game.sides[it].team == side.team } else index)), game.colorOf(index), if (compact) 30.dp else 36.dp)
        val size = if (compact) 14.sp else 17.sp
        Column(Modifier.weight(1f)) {
            listOf("🐚${side.stars}", "🌰${side.coins}").forEach { PixelText(it, color = Color.White, fontSize = size, lineHeight = size * 1.25f, fontWeight = FontWeight.Bold, softWrap = false) }
        }
    }
}

@Composable
private fun sideSays(game: Esmorga, index: Int): String {
    val side = game.sides[index]
    val name = if (game.teams) game.mates(index).joinToString(", ", "${game.sideName(index)}, ") { game.personName(it) } else game.sideName(index)
    return "${game.placeOf(index)}.º $name, 🐚 ${side.stars}, 🌰 ${side.coins}. " + game.mates(index).flatMap { game.sides[it].items }.map { stringResource(it.title) }.joinToString(", ")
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
                    Face(portraitOf(game.personName(index)), game.colorOf(index), 34.dp)
                    Column(Modifier.weight(1f)) {
                        Text(game.personName(index), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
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
