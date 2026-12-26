package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Hasta dónde se ve un personaje de cerca. */
private const val CLOSE_ROWS = 23

private val Meadow = Brush.verticalGradient(listOf(Color(0xFF9ADBF5), Color(0xFFC9EFC2), Color(0xFF7CC576)))

/** Nombre, cuenta de X y con qué foto se aparece ante los demás. El personaje se cambia en [AvatarScreen]. */
@Composable
fun ProfileScreen(settings: Settings, onBack: () -> Unit, onAvatar: () -> Unit) = DetailScreen(stringResource(R.string.profile_title), onBack) {
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(onAvatar, Modifier.size(128.dp, 132.dp), shape = CardShape) {
            AvatarSprite(settings.avatar, Modifier.background(Meadow).padding(top = 8.dp, bottom = 10.dp))
        }
        TextButton(onAvatar) { Text(stringResource(R.string.profile_edit_avatar)) }
    }
    NameField(settings)
    val scope = rememberCoroutineScope()
    var handle by rememberSaveable { mutableStateOf(settings.handle) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    Panel {
        OutlinedTextField(
            handle,
            {
                handle = it.take(60)
                failed = false
                settings.changeHandle(cleanHandle(handle))
            },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.profile_x)) },
            prefix = { Text("@") },
            isError = handle.isNotBlank() && cleanHandle(handle).isEmpty(),
            singleLine = true,
            shape = CardShape,
        )
        Text(stringResource(R.string.profile_x_help), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        Text(stringResource(R.string.profile_photo), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            PhotoChoice(stringResource(R.string.profile_photo_avatar), Portrait(settings.avatar), !settings.usePhoto, true, Modifier.weight(1f)) { settings.changeUsePhoto(false) }
            val photo = remember(settings.photo) { decodePhoto(settings.photo) }
            PhotoChoice(
                stringResource(if (loading) R.string.profile_photo_loading else R.string.profile_photo_x),
                photo?.let { Portrait(settings.avatar, it) },
                settings.usePhoto,
                settings.handle.isNotEmpty() && !loading,
                Modifier.weight(1f),
            ) {
                loading = true
                failed = false
                val asked = settings.handle
                scope.launch {
                    val found = withContext(Dispatchers.IO) { downloadPhoto(asked) }
                    loading = false
                    // Puede haber cambiado de cuenta mientras tanto.
                    if (asked != settings.handle) return@launch
                    if (found != null) settings.changePhoto(found)
                    failed = found == null
                    settings.changeUsePhoto(settings.photo.isNotEmpty())
                }
            }
        }
        if (failed) Text(stringResource(R.string.profile_photo_failed), color = MaterialTheme.colorScheme.error)
        Text(stringResource(R.string.profile_photo_help), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun NameField(settings: Settings) = OutlinedTextField(
    value = settings.playerName,
    onValueChange = { settings.changePlayerName(it.take(MAX_NAME_LENGTH)) },
    modifier = Modifier.fillMaxWidth(),
    label = { Text(stringResource(R.string.connect_name)) },
    singleLine = true,
    shape = CardShape,
)

@Composable
private fun PhotoChoice(label: String, portrait: Portrait?, chosen: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Surface(
        onClick,
        modifier.semantics { selected = chosen }.graphicsLayer { alpha = if (enabled) 1f else 0.5f },
        enabled,
        CardShape,
        if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
            Box(Modifier.size(72.dp).clip(CircleShape).background(ClothColors[2]), Alignment.Center) {
                if (portrait != null) PortraitImage(portrait, Modifier.fillMaxSize()) else Text("𝕏", color = Ink, style = MaterialTheme.typography.headlineMedium)
            }
            Text(label, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Editor del personaje: arriba se ve entero y debajo, por pestañas, todo lo que se puede cambiar. */
@Composable
fun AvatarScreen(settings: Settings, onBack: () -> Unit) {
    val avatar = settings.avatar
    var group by rememberSaveable { mutableStateOf(FeatureGroup.HAIR) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    var hop by remember { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    // Da un saltito cada vez que cambia.
    LaunchedEffect(avatar) {
        if (reduced) return@LaunchedEffect
        hop = true
        delay(140)
        hop = false
    }
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) { DetailHeader(stringResource(R.string.avatar_title), onBack) }
        Row(Modifier.widthIn(max = 600.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.weight(1f).height(168.dp).clip(CardShape).background(Meadow), Alignment.BottomCenter) {
                val facing = listOf(Facing.DOWN, Facing.SIDE, Facing.UP, Facing.SIDE)[turn % 4]
                AvatarSprite(
                    avatar,
                    Modifier.padding(bottom = 14.dp).size(112.dp, 142.dp).graphicsLayer {
                        translationY = if (hop) -10.dp.toPx() else 0f
                        scaleX = if (turn % 4 == 3) -1f else 1f
                    },
                    facing,
                    if (hop) Pose.JUMP else Pose.STAND,
                )
            }
            Column(Modifier.weight(0.8f), Arrangement.spacedBy(8.dp)) {
                SecondaryButton("↻ " + stringResource(R.string.avatar_turn), { turn++ })
                SecondaryButton("🎲 " + stringResource(R.string.avatar_random), { settings.changeAvatar(Avatar.random()) })
            }
        }
        LazyRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(FeatureGroup.entries) { FilterChip(group == it, { group = it }, { Text(stringResource(it.label)) }) }
        }
        val (palettes, shapes) = group.features.partition { it.colors != null }
        // Cada pestaña empieza desde arriba.
        key(group) {
            LazyVerticalGrid(
                GridCells.Adaptive(68.dp),
                Modifier.widthIn(max = 600.dp).weight(1f),
                contentPadding = PaddingValues(16.dp, 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { palettes.forEach { Swatches(it, avatar) { value -> settings.changeAvatar(avatar.with(it, value)) } } }
                }
                shapes.forEach { feature ->
                    // Los detalles de la cara no se distinguirían de cuerpo entero.
                    val rows = if (feature == Feature.TOP || feature == Feature.LEGS) SPRITE_HEIGHT else CLOSE_ROWS
                    if (feature != shapes.first()) item(span = { GridItemSpan(maxLineSpan) }) { Spacer(Modifier.height(4.dp)) }
                    items(feature.options, key = { "$feature$it" }) { value ->
                        val shown = avatar.with(feature, value)
                        // Sin sombrero se ve mejor el peinado.
                        val sample = if (feature == Feature.HAIR) shown.with(Feature.HAT, 0) else shown
                        val chosen = avatar[feature] == value
                        val says = stringResource(R.string.avatar_option, stringResource(group.label), value + 1)
                        Box(
                            Modifier.height(if (rows == SPRITE_HEIGHT) 84.dp else 72.dp).clip(RoundedCornerShape(14.dp))
                                .background(if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)) else Modifier)
                                .clickable(role = Role.RadioButton) { settings.changeAvatar(shown) }
                                .semantics { contentDescription = says; selected = chosen }
                                .padding(6.dp),
                        ) { AvatarSprite(sample, Modifier.fillMaxSize(), rows = rows) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Swatches(feature: Feature, avatar: Avatar, onChange: (Int) -> Unit) = FlowRow(
    horizontalArrangement = Arrangement.spacedBy(8.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    feature.colors!!.forEachIndexed { index, color ->
        val chosen = avatar[feature] == index
        val says = stringResource(R.string.avatar_color, index + 1)
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(color)
                .border(if (chosen) 4.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                .clickable(role = Role.RadioButton) { onChange(index) }
                .semantics { contentDescription = says; selected = chosen },
        )
    }
}
