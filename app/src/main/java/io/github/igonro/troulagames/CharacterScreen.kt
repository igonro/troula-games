package io.github.igonro.troulagames

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val TileShape = RoundedCornerShape(14.dp)

/** Lo que cabe en un archivo de personajes de sobra. */
private const val MAX_FILE = 1_000_000

fun Context.say(@StringRes text: Int, vararg values: Any) = Toast.makeText(this, getString(text, *values), Toast.LENGTH_SHORT).show()

/** Guarda [look] con el nombre [name], si no hay ya uno igual. */
private fun Context.keep(settings: Settings, name: String, look: Avatar) {
    val twin = settings.characters.like(look)
    if (twin != null) return say(R.string.characters_repeated, twin.name)
    settings.changeCharacters(settings.characters + Character(name, look))
    say(R.string.characters_saved, name)
}

/** Editor del personaje, sus predefinidos y lo que se importa de un archivo o de un enlace. */
@Composable
fun AvatarScreen(settings: Settings, onBack: () -> Unit) {
    var presets by rememberSaveable { mutableStateOf(false) }
    var imported by remember { mutableStateOf(emptyList<Character>()) }
    when {
        imported.isNotEmpty() -> ImportScreen(settings, imported) { imported = emptyList() }
        presets -> PresetsScreen(settings, { imported = it }) { presets = false }
        else -> EditorScreen(settings, { presets = true }, onBack)
    }
}

@Composable
private fun Page(title: String, onBack: () -> Unit, action: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { DetailHeader(title, onBack) }
            action()
        }
        content()
    }

@Composable
private fun EditorScreen(settings: Settings, onPresets: () -> Unit, onBack: () -> Unit) {
    // Mientras se arrastra un color se enseña sin guardarlo.
    var draft by remember { mutableStateOf<Avatar?>(null) }
    val avatar = draft ?: settings.avatar
    var group by rememberSaveable { mutableStateOf<FeatureGroup?>(null) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    var naming by rememberSaveable { mutableStateOf(false) }
    BackHandler(group != null) { group = null }
    Page(stringResource(R.string.avatar_title), { if (group != null) group = null else onBack() }) {
        Row(Modifier.widthIn(max = 600.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Stage(avatar, turn, Modifier.weight(1f))
            Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
                StageButton(R.string.avatar_turn, "girar") { turn++ }
                StageButton(R.string.avatar_random, "dado") { settings.changeAvatar(Avatar.random()) }
                StageButton(R.string.avatar_presets, "grupo", onPresets)
                StageButton(R.string.avatar_save, "guardar") { naming = true }
            }
        }
        val area = Modifier.widthIn(max = 600.dp).weight(1f).padding(16.dp, 10.dp)
        when (val chosen = group) {
            null -> Tiles(avatar, area) { group = it }
            else -> Editor(chosen, avatar, settings.avatar, area, { group = it }, { draft = it }) {
                draft = null
                settings.changeAvatar(it)
            }
        }
    }
    if (naming) {
        val context = LocalContext.current
        NameDialog({ naming = false }) { context.keep(settings, it, settings.avatar) }
    }
}

@Composable
private fun Stage(avatar: Avatar, turn: Int, modifier: Modifier, zoom: Int = 1) {
    var hop by remember { mutableStateOf(false) }
    val reduced = LocalReducedMotion.current
    // Da un saltito cada vez que cambia, menos con los colores, que se prueban muchos seguidos.
    LaunchedEffect(Feature.entries.filter { !it.isColor }.map { avatar[it] }) {
        if (reduced) return@LaunchedEffect
        hop = true
        delay(140)
        hop = false
    }
    Box(modifier.height(164.dp).clip(CardShape).background(Meadow), Alignment.BottomCenter) {
        AvatarSprite(
            avatar,
            Modifier.padding(bottom = 12.dp * zoom).size(112.dp * zoom, 142.dp * zoom).graphicsLayer {
                translationY = if (hop) -10.dp.toPx() else 0f
                scaleX = if (turn % 4 == 3) -1f else 1f
            },
            listOf(Facing.DOWN, Facing.SIDE, Facing.UP, Facing.SIDE)[turn % 4],
            if (hop) Pose.JUMP else Pose.STAND,
        )
    }
}

@Composable
private fun StageButton(@StringRes text: Int, icon: String, onClick: () -> Unit) =
    ThickButton(onClick, Modifier.fillMaxWidth().height(38.dp), padding = PaddingValues(horizontal = 12.dp), arrangement = Arrangement.spacedBy(10.dp)) {
        PixelIcon("ui.$icon", 22.dp)
        Text(stringResource(text), maxLines = 1, style = ButtonStyle, fontSize = 16.sp)
    }

/** Un botón por cada cosa que se puede cambiar, con lo que se lleva puesto. */
@Composable
private fun Tiles(avatar: Avatar, modifier: Modifier, onOpen: (FeatureGroup) -> Unit) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val sprites = rememberSprites()
    FeatureGroup.entries.chunked(3).forEach { row ->
        Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
            row.forEach { group ->
                val reason = sprites.blocked(avatar, group.shape)
                Surface({ onOpen(group) }, Modifier.weight(1f).fillMaxSize().alpha(if (reason == null) 1f else 0.5f), reason == null, TileShape, MaterialTheme.colorScheme.surfaceContainer) {
                    Column(Modifier.padding(4.dp, 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        AvatarSprite(avatar, Modifier.weight(1f).fillMaxWidth(), crop = group.closeup)
                        Text(stringResource(group.label), maxLines = 1, style = MaterialTheme.typography.titleSmall)
                        Text(
                            reason?.let { stringResource(it) } ?: position(avatar, group),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 11.sp,
                            lineHeight = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun position(avatar: Avatar, group: FeatureGroup) = "${group.shape.options.indexOf(avatar[group.shape]) + 1}/${group.shape.options.size}"

/** Los colores y las opciones de [group]. [saved] es el personaje sin el color que se está arrastrando, para no volver a pintar todas las opciones. */
@Composable
private fun Editor(
    group: FeatureGroup,
    avatar: Avatar,
    saved: Avatar,
    modifier: Modifier,
    onGroup: (FeatureGroup?) -> Unit,
    onTry: (Avatar) -> Unit,
    onChange: (Avatar) -> Unit,
) = Column(modifier, Arrangement.spacedBy(8.dp)) {
    val sprites = rememberSprites()
    // El siguiente que se pueda cambiar.
    fun next(step: Int): FeatureGroup {
        val all = FeatureGroup.entries
        return generateSequence(group) { all[(it.ordinal + step).mod(all.size)] }.drop(1).first { sprites.blocked(avatar, it.shape) == null }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton({ onGroup(next(-1)) }, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.avatar_previous)) }
        Row(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
            Text(stringResource(group.label), style = MaterialTheme.typography.titleLarge)
            Text(position(avatar, group), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
        IconButton({ onGroup(next(1)) }, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_back), stringResource(R.string.avatar_next), Modifier.graphicsLayer { rotationZ = 180f }) }
        IconButton({ onGroup(null) }, Modifier.size(40.dp)) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close)) }
    }
    key(group) {
        group.colors.forEach { feature ->
            ColorRow(feature, stringResource(R.string.avatar_details).takeIf { feature == Feature.TRIM_COLOR }, avatar, { onTry(avatar.with(feature, it)) }) { onChange(avatar.with(feature, it)) }
        }
        if (group == FeatureGroup.EARRING && avatar[Feature.EARRING] != 0) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Feature.EAR_SIDE.options.forEach { side ->
                val chosen = avatar[Feature.EAR_SIDE] == side
                Option(chosen, stringResource(listOf(R.string.avatar_ear_both, R.string.avatar_ear_left, R.string.avatar_ear_right)[side]), Modifier.weight(1f).height(40.dp), { onChange(avatar.with(Feature.EAR_SIDE, side)) }) {
                    Text(it, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        val grid = rememberLazyGridState(remember { (group.shape.options.indexOf(saved[group.shape]) / COLUMNS - 1).coerceAtLeast(0) * COLUMNS })
        LazyVerticalGrid(
            GridCells.Fixed(COLUMNS),
            Modifier.weight(1f),
            grid,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(group.shape.options, key = { it }) { value ->
                val says = stringResource(R.string.avatar_option, stringResource(group.label), group.shape.options.indexOf(value) + 1)
                val shown = saved.with(group.shape, value)
                Option(saved[group.shape] == value, says, Modifier.fillMaxWidth().aspectRatio(1f), { onChange(avatar.with(group.shape, value)) }) {
                    // El primero de lo que no lleva todo el mundo es no llevarlo.
                    if (value == 0 && group in Optional) Text(stringResource(R.string.avatar_none), style = MaterialTheme.typography.labelLarge)
                    else AvatarSprite(uncovered(shown, group), Modifier.fillMaxSize().padding(4.dp), crop = group.sample)
                }
            }
        }
    }
}

private const val COLUMNS = 4
private val Optional = setOf(FeatureGroup.STREAK, FeatureGroup.MARK, FeatureGroup.BEARD, FeatureGroup.EARRING, FeatureGroup.HAT, FeatureGroup.GLASSES)

/** Sin lo que taparía lo que se está eligiendo. */
private fun uncovered(avatar: Avatar, group: FeatureGroup): Avatar {
    val bare = if (group == FeatureGroup.HAT) avatar else avatar.with(Feature.HAT, 0)
    return if (group == FeatureGroup.EYES) bare.with(Feature.GLASSES, 0) else bare
}

@Composable
private fun Option(chosen: Boolean, says: String, modifier: Modifier, onClick: () -> Unit, content: @Composable (String) -> Unit) = Box(
    modifier.clip(TileShape)
        .background(if (chosen) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
        .then(if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, TileShape) else Modifier)
        .clickable(role = Role.RadioButton, onClick = onClick)
        .semantics { contentDescription = says; selected = chosen },
    Alignment.Center,
) { content(says) }

private val Rainbow = List(7) { Color.hsv(it * 60f, 0.8f, 1f) }

/** Los colores hechos y, si se pide, uno cualquiera. Cuando ese color no se vería, dice por qué. */
@Composable
private fun ColorRow(feature: Feature, label: String?, avatar: Avatar, onTry: (Color) -> Unit, onChange: (Color) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val reason = rememberSprites().blocked(avatar, feature)
    val now = avatar.color(feature)
    val made = swatches(feature)
    var free by rememberSaveable { mutableStateOf(false) }
    val dot = if (label == null) 32.dp else 27.dp
    Row(Modifier.fillMaxWidth().height(36.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        if (label != null) Text(label, style = MaterialTheme.typography.labelLarge)
        if (reason != null) {
            Text(stringResource(reason), Modifier.weight(1f), MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        } else {
            made.forEachIndexed { index, color ->
                Dot(dot, Modifier.background(color), color == now, stringResource(R.string.avatar_color, index + 1)) {
                    free = false
                    onChange(color)
                }
            }
            Dot(dot, Modifier.background(Brush.sweepGradient(Rainbow)), free || now !in made, stringResource(R.string.avatar_any_color)) { free = !free }
        }
    }
    if (free && reason == null) ColorPicker(now, onTry, onChange)
}

@Composable
private fun Dot(size: Dp, modifier: Modifier, chosen: Boolean, says: String, onClick: () -> Unit) = Box(
    Modifier.size(size).clip(CircleShape).then(modifier)
        .border(if (chosen) 4.dp else 1.dp, if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
        .clickable(role = Role.RadioButton, onClick = onClick)
        .semantics { contentDescription = says; selected = chosen },
)

@Composable
private fun ColorPicker(color: Color, onTry: (Color) -> Unit, onChange: (Color) -> Unit) {
    // Se recuerda aparte porque un gris no tiene tono al que volver.
    var hsv by remember { mutableStateOf(hsvOf(color)) }
    if (hsv.color() != color) hsv = hsvOf(color)
    val (hue, saturation, light) = hsv
    @Composable
    fun Bar(@StringRes label: Int, value: Float, colors: List<Color>, change: (Float) -> Triple<Float, Float, Float>) = Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), Modifier.weight(0.3f), style = MaterialTheme.typography.labelLarge)
        ColorSlider(stringResource(label), value, colors, Modifier.weight(0.7f), {
            hsv = change(it)
            onTry(hsv.color())
        }) { onChange(hsv.color()) }
    }
    Column {
        Bar(R.string.avatar_hue, hue / 360, Rainbow) { Triple(it * 360, saturation, light) }
        Bar(R.string.avatar_saturation, saturation, listOf(Color.hsv(hue, 0f, light), Color.hsv(hue, 1f, light))) { Triple(hue, it, light) }
        Bar(R.string.avatar_light, light, listOf(Color.Black, Color.hsv(hue, saturation, 1f))) { Triple(hue, saturation, it) }
    }
}

private fun hsvOf(color: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }.let { Triple(it[0], it[1], it[2]) }
private fun Triple<Float, Float, Float>.color() = Color(Color.hsv(first.coerceIn(0f, 360f), second, third).toArgb())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ColorSlider(says: String, value: Float, colors: List<Color>, modifier: Modifier, onMove: (Float) -> Unit, onEnd: () -> Unit) {
    val state = remember { SliderState(value) }
    state.value = value
    Slider(
        state,
        onMove,
        modifier.height(34.dp).semantics { contentDescription = says },
        onValueChangeFinished = onEnd,
        thumb = { Box(Modifier.size(24.dp).background(Color.White, CircleShape).border(3.dp, Color(0xFF2B2036), CircleShape)) },
        track = { Box(Modifier.fillMaxWidth().height(14.dp).background(Brush.horizontalGradient(colors), CircleShape)) },
    )
}

@Composable
private fun NameDialog(onClose: () -> Unit, onName: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.characters_name)) },
        text = { OutlinedTextField(name, { name = nameLetters(it) }, Modifier.fillMaxWidth(), singleLine = true, shape = CardShape) },
        confirmButton = {
            TextButton({ onClose(); onName(cleanName(name)) }, enabled = cleanName(name).isNotEmpty()) { Text(stringResource(R.string.avatar_save)) }
        },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PasteDialog(onClose: () -> Unit, onLink: (String) -> Unit) {
    var link by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.characters_paste)) },
        text = { OutlinedTextField(link, { link = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.characters_link)) }, singleLine = true, shape = CardShape) },
        confirmButton = { TextButton({ onClose(); onLink(link) }, enabled = link.isNotBlank()) { Text(stringResource(R.string.characters_open)) } },
        dismissButton = { TextButton(onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

private fun Context.share(one: Character) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, getString(R.string.characters_message, one.name, one.link))
    startActivity(Intent.createChooser(send, null))
}

/** Los tres puntos y lo que se despliega. */
@Composable
private fun Dots(says: String, modifier: Modifier = Modifier, icon: Dp = 24.dp, entries: List<Pair<Int, () -> Unit>>) = Box(modifier) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().clip(CircleShape).clickable(role = Role.Button) { open = true }, Alignment.Center) {
        // Con fondo, para que no se pierdan encima de un pelo oscuro.
        Icon(painterResource(R.drawable.ic_more), says, Modifier.background(MaterialTheme.colorScheme.background.copy(alpha = 0.8f), CircleShape).padding(2.dp).size(icon))
    }
    Entries(open, { open = false }, entries)
}

@Composable
private fun Entries(open: Boolean, onClose: () -> Unit, entries: List<Pair<Int, () -> Unit>>) = DropdownMenu(open, onClose) {
    entries.forEach { (text, action) -> DropdownMenuItem({ Text(stringResource(text)) }, { onClose(); action() }) }
}

@Composable
private fun PresetsScreen(settings: Settings, onImport: (List<Character>) -> Unit, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val characters = settings.characters
    var naming by rememberSaveable { mutableStateOf(false) }
    var pasting by rememberSaveable { mutableStateOf(false) }
    var clearing by rememberSaveable { mutableStateOf(false) }
    // Lo que se va a escribir en cuanto se elija dónde.
    var text by rememberSaveable { mutableStateOf("") }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch { context.say(if (writeFile(context, uri, text)) R.string.characters_exported else R.string.characters_failed) }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val found = readFile(context, uri)?.let(::readCharacters)
            if (found.isNullOrEmpty()) context.say(R.string.characters_unreadable) else onImport(found)
        }
    }
    // Hay aparatos sin nada con lo que elegir archivos.
    fun pick(launch: () -> Unit) = try { launch() } catch (_: ActivityNotFoundException) { context.say(R.string.characters_no_files) }
    fun export() {
        text = writeCharacters(characters)
        pick { save.launch("personajes.json") }
    }
    BackHandler(onBack = onBack)
    Page(stringResource(R.string.avatar_presets), onBack, {
        Dots(
            stringResource(R.string.more),
            Modifier.size(48.dp),
            entries = buildList {
                if (characters.isNotEmpty()) add(R.string.characters_export_all to ::export)
                add(R.string.characters_restore_all to {
                    settings.changeCharacters(exampleCharacters(context).let { examples -> examples + characters.filter { examples.like(it.look) == null } })
                    context.say(R.string.characters_restored)
                })
                if (characters.isNotEmpty()) add(R.string.characters_delete_all to { clearing = true })
            },
        )
    }) {
        BoxWithConstraints(Modifier.widthIn(max = 600.dp).weight(1f).padding(horizontal = 16.dp)) {
            // Caben seis filas justas. Si hay más, se desplaza y la barra va por fuera, sin mover nada.
            val cell = ((maxHeight - 8.dp * ROWS) / ROWS).coerceAtLeast(84.dp)
            val grid = rememberLazyGridState()
            val ink = MaterialTheme.colorScheme.outline
            LazyVerticalGrid(
                GridCells.Fixed(COLUMNS),
                Modifier.fillMaxSize().drawWithContent {
                    drawContent()
                    val rows = (characters.size + COLUMNS) / COLUMNS
                    val whole = rows * (cell + 8.dp).toPx()
                    if (whole <= size.height + 1) return@drawWithContent
                    val passed = grid.firstVisibleItemIndex / COLUMNS * (cell + 8.dp).toPx() + grid.firstVisibleItemScrollOffset
                    drawRoundRect(ink, Offset(size.width + 6.dp.toPx(), size.height * passed / whole), Size(4.dp.toPx(), size.height * size.height / whole), CornerRadius(2.dp.toPx()))
                },
                grid,
                contentPadding = PaddingValues(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(characters, key = { it.look.code }) { one ->
                    Box(Modifier.animateItem().height(cell)) {
                        val chosen = one.look.visible == settings.avatar.visible
                        Option(chosen, one.name, Modifier.fillMaxSize(), {
                            settings.changeAvatar(one.look)
                            onBack()
                        }) { Mini(one, Modifier.padding(4.dp)) }
                        Dots(
                            stringResource(R.string.characters_options, one.name),
                            Modifier.size(32.dp).align(Alignment.TopEnd),
                            18.dp,
                            listOf(
                                R.string.characters_share to { context.share(one) },
                                R.string.characters_delete to { settings.changeCharacters(settings.characters - one) },
                            ),
                        )
                    }
                }
                item(key = "add") {
                    var menu by remember { mutableStateOf(false) }
                    Box(Modifier.height(cell)) {
                        Option(false, stringResource(R.string.characters_add), Modifier.fillMaxSize(), { menu = true }) { PixelIcon("ui.mas", 36.dp) }
                        Entries(menu, { menu = false }, listOf(
                            R.string.characters_save_current to { naming = true },
                            R.string.characters_paste to { pasting = true },
                            R.string.characters_import_file to { pick { open.launch(arrayOf("*/*")) } },
                        ))
                    }
                }
            }
        }
    }
    if (naming) NameDialog({ naming = false }) { context.keep(settings, it, settings.avatar) }
    if (pasting) PasteDialog({ pasting = false }) { link ->
        val found = findLinkCode(link)?.let(::readLinkCode)
        if (found == null) context.say(R.string.characters_link_broken) else onImport(listOf(found))
    }
    if (clearing) AlertDialog(
        onDismissRequest = { clearing = false },
        title = { Text(stringResource(R.string.characters_delete_all)) },
        text = { Text(stringResource(R.string.characters_delete_all_ask)) },
        confirmButton = {
            TextButton({
                clearing = false
                settings.changeCharacters(emptyList())
            }) { Text(stringResource(R.string.characters_delete_all)) }
        },
        dismissButton = { TextButton({ clearing = false }) { Text(stringResource(R.string.cancel)) } },
    )
}

private const val ROWS = 6

@Composable
private fun Mini(one: Character, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    AvatarSprite(one.look, Modifier.weight(1f).fillMaxWidth())
    Text(one.name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium)
}

private suspend fun writeFile(context: Context, uri: Uri, text: String) = withContext(Dispatchers.IO) {
    runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }.isSuccess
}

private suspend fun readFile(context: Context, uri: Uri) = withContext(Dispatchers.IO) {
    runCatching {
        context.contentResolver.openInputStream(uri)!!.bufferedReader().use { reader ->
            val letters = CharArray(MAX_FILE)
            var count = 0
            while (count < MAX_FILE) count += reader.read(letters, count, MAX_FILE - count).takeIf { it > 0 } ?: break
            String(letters, 0, count)
        }
    }.getOrNull()
}

/** Un personaje que han pasado, con [code] sacado de un enlace. */
@Composable
fun GiftScreen(settings: Settings, code: String, onBack: () -> Unit) {
    remember(code) { readLinkCode(code) }?.let { OneScreen(settings, it, onBack) }
}

@Composable
private fun OneScreen(settings: Settings, one: Character, onBack: () -> Unit) {
    val twin = settings.characters.like(one.look)
    val worn = one.look.visible == settings.avatar.visible
    var turn by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(onBack = onBack)
    Page(stringResource(R.string.characters_new), onBack) {
        Column(Modifier.widthIn(max = 600.dp).weight(1f).padding(16.dp, 4.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Stage(one.look, turn, Modifier.weight(1f, fill = false).heightIn(max = 330.dp).aspectRatio(0.9f).clickable(onClickLabel = stringResource(R.string.avatar_turn)) { turn++ }, zoom = 2)
            Text(one.name, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
            Text(
                when (twin?.name) {
                    null -> stringResource(R.string.characters_new_help)
                    one.name -> stringResource(R.string.characters_saved, one.name)
                    else -> stringResource(R.string.characters_repeated, twin.name)
                },
                // Con sitio para dos líneas, para que nada se mueva al guardarlo.
                Modifier.heightIn(min = 48.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        Column(Modifier.widthIn(max = 600.dp).padding(16.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
            BigButton(stringResource(if (twin == null) R.string.characters_keep else R.string.characters_kept), { settings.changeCharacters(settings.characters + one) }, enabled = twin == null, icon = "guardar")
            SecondaryButton(stringResource(if (worn) R.string.characters_worn else R.string.characters_wear), { settings.changeAvatar(one.look) }, enabled = !worn)
        }
    }
}

/** Los personajes de un archivo, para elegir cuáles se quedan. */
@Composable
private fun ImportScreen(settings: Settings, found: List<Character>, onBack: () -> Unit) {
    found.singleOrNull()?.let { return OneScreen(settings, it, onBack) }
    val context = LocalContext.current
    val missing = found.filter { settings.characters.like(it.look) == null }
    BackHandler(onBack = onBack)
    Page(stringResource(R.string.characters_import_title), onBack) {
        LazyColumn(Modifier.widthIn(max = 600.dp).weight(1f), contentPadding = PaddingValues(16.dp, 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            found.groupBy { it.group }.forEach { (group, members) ->
                if (group.isNotEmpty()) item { Text(group, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium) }
                items(members) { one ->
                    Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, TileShape).padding(12.dp, 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        AvatarSprite(one.look, Modifier.size(48.dp, 64.dp))
                        Text(one.name, Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
                        val fresh = one in missing
                        ThickButton({ context.keep(settings, one.name, one.look) }, enabled = fresh) {
                            Text(stringResource(if (fresh) R.string.characters_import else R.string.characters_imported), style = ButtonStyle, fontSize = 16.sp)
                        }
                    }
                }
            }
        }
        BigButton(
            stringResource(if (missing.isEmpty()) R.string.characters_imported else R.string.characters_import_all),
            {
                val before = settings.characters
                settings.changeCharacters(before.adding(found))
                val added = settings.characters.size - before.size
                context.say(R.string.characters_import_done, added, found.size - added)
            },
            Modifier.widthIn(max = 600.dp).padding(16.dp, 10.dp),
            missing.isNotEmpty(),
            "abrir",
        )
    }
}
