package io.github.igonro.troulagames

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.toColorInt
import org.json.JSONObject

/** Ficha redonda de una persona, con su color y su cara. */
@Composable
fun PlayerToken(name: String, color: Color, size: Dp, modifier: Modifier = Modifier, me: Boolean = false, dim: Boolean = false) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(if (dim) color.copy(alpha = 0.35f) else color, CircleShape)
            .border(if (me) 3.dp else 1.5.dp, if (me) MaterialTheme.colorScheme.primary else Ink.copy(alpha = if (dim) 0.4f else 1f), CircleShape)
            // El borde de color se ve alrededor de una foto.
            .padding(if (me) 3.dp else 2.dp),
        Alignment.Center,
    ) {
        PortraitImage(portraitOf(name), Modifier.fillMaxSize().clip(CircleShape), if (dim) 0.5f else 1f)
    }
}

private class Entry(line: JSONObject) {
    val name: String = line.getString("text")
    val value: String = line.getString("value")
    val place = line.getInt("place")
    val me = line.optBoolean("strong")
    val gain = line.optInt("gain")
    val penalty = line.optBoolean("penalty")
    val color = Color(line.getString("color").toColorInt())
    val says = if (place > 0) "$place.º $name, $value" else "$name, $value"
}

/** Marcador: la ficha de cada uno con lo que lleva. Al final, los primeros suben a un podio. */
@Composable
fun Scores(block: JSONObject, step: String) {
    val entries = block.getJSONArray("lines").objects().map(::Entry)
    val title = block.optString("title")
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
        val podium = block.optBoolean("podium") && entries.size > 1 && entries.any { it.place > 0 }
        if (title.isNotEmpty() && !podium) Text(title, Modifier.semantics { heading() }, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.titleMedium)
        // Sin puntos no hay escalón.
        val top = if (podium) entries.filter { it.place > 0 }.take(3) else emptyList()
        if (podium) Podium(top, step)
        val rest = entries - top.toSet()
        val limit = block.optInt("limit", rest.size)
        if (rest.isNotEmpty()) {
            var open by remember { mutableStateOf(false) }
            // Si no caben todas, solo la ficha propia y las primeras. Las demás, al tocar el botón.
            val fold = LocalStage.current.fold
            val crowded = rest.size > limit
            DisposableEffect(fold, crowded) {
                val count = if (crowded) 1 else 0
                fold.folds += count
                onDispose { fold.folds -= count }
            }
            val folded = crowded && fold.folded
            FlowRow(
                Modifier.fillMaxWidth(),
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                Arrangement.spacedBy(8.dp),
            ) {
                (if (folded) rest.sortedWith(compareBy({ !it.me }, { if (it.place > 0) it.place else Int.MAX_VALUE })).take(limit - 1) else rest).forEach { ScoreChip(it, step) }
                if (folded) FilledTonalButton({ open = true }, contentPadding = PaddingValues(horizontal = 14.dp)) { Text("Ver a los ${entries.size}") }
            }
            if (open) AllScores(entries) { open = false }
        }
    }
}

/** Todos, del primero al último, en una lista. */
@Composable
private fun AllScores(entries: List<Entry>, onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose,
    title = { Text("Cómo vais") },
    text = {
        Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
            entries.sortedBy { if (it.place > 0) it.place else Int.MAX_VALUE }.forEach { entry ->
                Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = entry.says }, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
                    PlayerToken(entry.name, entry.color, 30.dp, me = entry.me)
                    val weight = if (entry.me) FontWeight.Bold else null
                    Text(entry.name, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = weight)
                    PixelText(entry.value, fontWeight = FontWeight.Bold)
                }
            }
        }
    },
    confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
)

@Composable
private fun ScoreChip(entry: Entry, step: String) = Row(
    Modifier
        .cartel(MaterialTheme.colorScheme.surfaceContainer, 14.dp, 3.dp, if (entry.me) Oro else MaterialTheme.colorScheme.outlineVariant)
        .padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)
        .clearAndSetSemantics { contentDescription = entry.says },
    Arrangement.spacedBy(8.dp),
    Alignment.CenterVertically,
) {
    Box {
        PlayerToken(entry.name, entry.color, 34.dp)
        if (entry.place == 1) PixelText("👑", Modifier.align(Alignment.TopCenter).offset(y = (-12).dp), style = MaterialTheme.typography.labelLarge)
    }
    Column {
        Text(entry.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (entry.me) FontWeight.Bold else null, style = MaterialTheme.typography.labelLarge)
        PixelText(entry.value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
    }
    if (entry.gain != 0) GainChip(entry.gain, "$step/${entry.name}", entry.penalty)
}

private val StepHeights = listOf(96.dp, 66.dp, 44.dp)
private val StepColors = listOf(Color(0xFFFFCB3D), Color(0xFFD9DEE8), Color(0xFFE8A86B))

/** Los tres primeros, cada uno en su escalón: el segundo a la izquierda, el primero en medio y el tercero a la derecha. */
@Composable
private fun Podium(top: List<Entry>, step: String) {
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val start = remember(step) { !reduced && seen.first("podium:$step") }
    val grow = remember(step) { Animatable(if (start) 0f else 1f) }
    LaunchedEffect(step) { grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val order = listOfNotNull(top.getOrNull(1), top.first(), top.getOrNull(2))
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.Bottom) {
        order.forEach { entry ->
            val rank = (entry.place - 1).coerceIn(0, 2)
            Column(Modifier.width(104.dp).clearAndSetSemantics { contentDescription = entry.says }, horizontalAlignment = Alignment.CenterHorizontally) {
                if (entry.place == 1) PixelText("👑", style = MaterialTheme.typography.headlineSmall)
                val portrait = portraitOf(entry.name)
                // De cuerpo entero y celebrándolo, como en las plazas del Modo Esmorga. Con foto, su ficha.
                if (portrait.photo == null) AvatarSprite(portrait.avatar, Modifier.size(72.dp, if (entry.place == 1) 84.dp else 72.dp), pose = if (entry.place == 1) Pose.CHEER else Pose.STAND)
                else PlayerToken(entry.name, entry.color, if (entry.place == 1) 64.dp else 52.dp, me = entry.me)
                Text(entry.name, Modifier.padding(top = 4.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                PixelText(entry.value, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                if (entry.gain != 0) GainChip(entry.gain, "$step/${entry.name}", entry.penalty)
                Box(
                    Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .height(StepHeights[rank] * grow.value)
                        .background(Trazo, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp)).padding(start = ArtPixel, end = ArtPixel, top = ArtPixel).background(Brush.verticalGradient(0f to lerp(StepColors[rank], Color.White, .55f), .1f to lerp(StepColors[rank], Color.White, .55f), .101f to StepColors[rank], .7f to StepColors[rank], .701f to lerp(StepColors[rank], Trazo, .18f), 1f to lerp(StepColors[rank], Trazo, .18f)), RoundedCornerShape(topStart = 4.5.dp, topEnd = 4.5.dp)),
                    Alignment.TopCenter,
                ) {
                    if (grow.value > 0.6f) Text("${entry.place}", Modifier.padding(top = 4.dp), color = Ink, style = MaterialTheme.typography.headlineMedium)
                }
            }
        }
    }
}
