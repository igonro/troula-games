package io.github.igonro.troulagames

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.io.Serializable
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** Los temporizadores se detienen mientras se pregunta si salir de la partida. */
val LocalPaused = compositionLocalOf { false }

/** En una sala los demás siguen jugando, así que ahí no se detiene nada. */
val LocalInRoom = compositionLocalOf { false }

/** Con bots en la sala, el anfitrión puede mirar la pantalla de uno y jugar por él. [current] es quién se ve: 0, la suya. */
class ViewAs(val bots: List<Pair<Int, String>>, val current: Int, val onChange: (Int) -> Unit)

val LocalViewAs = compositionLocalOf<ViewAs?> { null }

/** Enseña quién juega. En una partida de un solo móvil no hace falta. */
val LocalShowPeople = compositionLocalOf<(() -> Unit)?> { null }

@Composable
fun isPaused() = LocalPaused.current && !LocalInRoom.current

/** Con [playing], pide confirmación antes de salir. [content] recibe cómo salir. */
@Composable
fun LeaveGuard(playing: Boolean, onExit: () -> Unit, content: @Composable (leave: () -> Unit) -> Unit) {
    var leaving by rememberSaveable { mutableStateOf(false) }
    BackHandler { if (playing) leaving = true else onExit() }
    CompositionLocalProvider(LocalPaused provides leaving) {
        content { if (playing) leaving = true else onExit() }
    }
    if (leaving) {
        AlertDialog(
            onDismissRequest = { leaving = false },
            title = { Text(stringResource(R.string.leave_title)) },
            text = { Text(stringResource(R.string.leave_text)) },
            confirmButton = { TextButton(onExit, danger = true) { Text(stringResource(R.string.leave_confirm)) } },
            host = "map.npc.romeira",
            dismissButton = { TextButton({ leaving = false }) { Text(stringResource(R.string.leave_cancel)) } },
        )
    }
}

/** Marco de las partidas: cabecera del juego, contenido que se desplaza y botones siempre a la vista. */
@Composable
fun PlayScreen(
    game: Game,
    playing: Boolean,
    onExit: () -> Unit,
    /** Fase de la partida. Al cambiar, el contenido vuelve arriba. */
    step: Any?,
    /** Equipo al que le toca, que se ve debajo de la cabecera. */
    team: Int? = null,
    /** De quién es el turno, en el mismo sitio. */
    turn: Turn? = null,
    /** Lo que sigue a la vista aunque se deslice el resto. */
    pinned: (@Composable ColumnScope.() -> Unit)? = null,
    /** Con un texto, cae confeti una vez. Cada texto distinto, otra vez. */
    cheer: String = "",
    /** Lo que va en la cabecera en lugar del nombre del juego. Lo demás se queda en un menú. */
    bar: (@Composable RowScope.() -> Unit)? = null,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) = LeaveGuard(playing, onExit) { leave ->
    var reading by rememberSaveable { mutableStateOf(false) }
    if (reading) RulesDialog(game) { reading = false }
    val reduced = LocalReducedMotion.current
    // El confeti sale una vez por cada celebración, aunque se vuelva a pintar la pantalla.
    var asked by remember { mutableStateOf("") }
    var done by rememberSaveable { mutableStateOf("") }
    val party = cheer.ifEmpty { asked }
    val clock = remember { mutableStateOf<ClockFace?>(null) }
    // Leer las instrucciones también detiene el tiempo.
    CompositionLocalProvider(LocalPaused provides (LocalPaused.current || reading), LocalCheer provides { asked = it }, LocalClock provides clock) {
        Box(Modifier.fillMaxSize()) {
            PlayFrame(game, closes = playing || step != null, step, team, turn, pinned, night = playing || step != null, leave, onHelp = { reading = true }, bar, actions, content)
            if (party.isNotEmpty() && party != done && !reduced) Confetti(party) { done = party }
        }
    }
}

/** Para no olvidar que se está jugando por un bot. */
@Composable
private fun ViewAsStrip(viewAs: ViewAs) = Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.view_as_bot, viewAs.bots.find { it.first == viewAs.current }?.second.orEmpty()), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        TextButton({ viewAs.onChange(0) }) { Text(stringResource(R.string.view_as_back)) }
    }
}

/** Lo que avisa la sala de las esperas. [onVote] vota seguir sin esperar más. */
class RoomAlarm(val alarm: Alarm, val onVote: () -> Unit) {
    /** Solo lleva la cuenta: no pide nada ni falta nadie. */
    val calm get() = !alarm.away && !alarm.asks && alarm.needed == 0 && alarm.idles == 0
}

val LocalRoomAlarm = compositionLocalOf<RoomAlarm?> { null }

/** Para avisar de que hay alguien cuando no se toca la pantalla de la partida: al escribir con el teclado o dentro de una ventana. */
val LocalHere = staticCompositionLocalOf { {} }

/** Avisa de cada toque, sin quitárselo a lo que haya debajo. */
fun Modifier.onTouch(block: () -> Unit) = pointerInput(block) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        block()
    }
}

/**
 * Cuántos han acabado, cuántos siguen pensando y quiénes no responden, o el botón de votar para seguir sin esperar.
 * Mide siempre lo mismo y va donde no mueve nada: aparece en mitad de un trazo o justo cuando se va a pulsar un botón.
 */
@Composable
private fun AlarmTag(room: RoomAlarm, modifier: Modifier = Modifier, floats: Boolean = false) {
    val alarm = room.alarm
    val fits = TextAutoSize.StepBased(11.sp, 15.sp, .5.sp)
    // Al lado del reloj solo cabe lo imprescindible.
    val brief = !floats && LocalClock.current.value != null
    val few = alarm.idle.size in 1..2
    val news = Modifier.semantics { liveRegion = LiveRegionMode.Polite }

    @Composable
    fun Sign(text: String, color: Color, ink: Color, modifier: Modifier = Modifier) =
        Box(modifier.fillMaxSize().padding(vertical = 2.dp).cartel(color, 12.dp, 3.dp, lerp(color, Color.White, .3f)).padding(horizontal = 8.dp, vertical = 1.dp), Alignment.Center) {
            Text(text, news, ink, fits, lineHeight = 1.05.em, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }

    Box(modifier.heightIn(AlarmHeight, AlarmHeight).padding(horizontal = 4.dp), Alignment.CenterStart) {
        when {
            alarm.away -> Sign(stringResource(if (brief) R.string.alarm_away_brief else R.string.alarm_away), SoonColor, Ink)
            alarm.asks -> Sign(stringResource(if (brief) R.string.alarm_asks_brief else R.string.alarm_asks), SoonColor, Ink)
            alarm.needed > 0 -> {
                val go = if (brief || alarm.voted) stringResource(R.string.alarm_go_brief) else if (few) stringResource(R.string.alarm_vote, alarm.idle.joined()) else stringResource(R.string.alarm_go)
                val text = (if (alarm.voted) "✓ " else "") + go + if (alarm.needed > 1) " ${alarm.votes}/${alarm.needed}" else ""
                Sign(text, if (alarm.voted) Noche else SoonColor, if (alarm.voted) Color.White else Ink, Modifier.clickable(enabled = !alarm.voted, role = Role.Button, onClick = room.onVote))
            }
            else -> Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                val says = stringResource(R.string.alarm_counts, alarm.ready, alarm.thinking, alarm.idles)
                if (!floats) Row(Modifier.clearAndSetSemantics { contentDescription = says }, Arrangement.spacedBy(if (brief) 2.dp else 4.dp)) {
                    // Si hay que decir quién falta, las demás cuentas le dejan el sitio.
                    if (alarm.ready >= 0 && (brief || alarm.idles == 0)) {
                        CountTag("✓", alarm.ready, GoColor, brief)
                        if (alarm.thinking > 0 && !(brief && alarm.idles > 0)) CountTag("…", alarm.thinking, Color.White, brief)
                    }
                    if (alarm.idles > 0) CountTag("Zz", alarm.idles, Color(0xFFB9BFCC), brief)
                }
                if (alarm.idles > 0 && !brief) Text(
                    if (few) pluralStringResource(R.plurals.alarm_idle, alarm.idle.size, alarm.idle.joined()) else pluralStringResource(R.plurals.alarm_idles, alarm.idles, alarm.idles),
                    if (floats) news.background(Noche, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 5.dp) else news.weight(1f),
                    autoSize = fits, lineHeight = 1.1.em, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val AlarmHeight = 42.dp

/** Con [small], siempre del mismo tamaño, sin crecer con la letra, para que quepa al lado del reloj. */
@Composable
private fun CountTag(icon: String, count: Int, color: Color, small: Boolean) = PixelText(
    "$icon $count", Modifier.background(color, CircleShape).padding(horizontal = if (small) 5.dp else 9.dp, vertical = 2.dp), color = Ink, fontWeight = FontWeight.Bold,
    style = MaterialTheme.typography.bodyMedium.let { if (small) it.copy(fontSize = with(LocalDensity.current) { 12.dp.toSp() }) else it },
)

private val LocalCheer = staticCompositionLocalOf<(String) -> Unit> { {} }

/** Echa confeti una vez al aparecer, para celebrar el final de una partida. Con otro [id], otra vez. */
@Composable
fun Cheer(id: String = "end") {
    val cheer = LocalCheer.current
    LaunchedEffect(id) { cheer(id) }
}

/** Alto del hueco de la partida, cuánto se ha encogido lo que hay en él para que quepa y lo que ocupa en él todo menos lo principal, para que lo principal llene el resto. */
class Stage(val height: Dp, val fill: Fill, val zoom: Float = 1f, val fold: Fold = Fold())

/** Un marcador largo se ve entero si cabe. Si no, antes de encoger la pantalla se pliega: [folds] es cuántos hay que puedan hacerlo. */
class Fold {
    var folds = 0
    var folded by mutableStateOf(false)
}

/**
 * [size] es lo que mide lo principal en la última composición y [others], lo que ocupa el resto medido con ese mismo tamaño.
 * Así el hueco no depende de cuándo llegue cada medida: si se sumara lo que sobra, una medida atrasada haría crecer y encoger sin fin.
 */
class Fill {
    var size: Dp? = null
    var min = 0.dp
    var others by mutableStateOf<Dp?>(null)
}

val LocalStage = compositionLocalOf { Stage(600.dp, Fill()) }

/**
 * Tamaño de lo principal de la pantalla: crece con lo que sobra y encoge si no cabe, entre [min] y [max]. Solo una pieza por
 * pantalla, porque se lleva todo el hueco. Si es tan ancho como alto, [max] no debe pasar del ancho que hay: al crecer sin que se
 * note, luego no sabría encoger.
 */
@Composable
fun rememberFill(min: Dp, max: Dp): Dp {
    val stage = LocalStage.current
    val fill = stage.fill
    // Empieza con el tamaño de la pantalla anterior, que suele ser el bueno, para no dar un salto.
    var size by remember { mutableStateOf(lastFill[min to max] ?: min) }
    val others = fill.others
    LaunchedEffect(stage.height, stage.zoom, others, min, max) {
        if (others == null) return@LaunchedEffect
        val room = (stage.height / stage.zoom - others).coerceAtLeast(min).coerceAtMost(max)
        // Por un pelo no crece, pero si no cabe sí encoge.
        if (room < size || room > size + 2.dp) size = room
        lastFill[min to max] = size
    }
    SideEffect {
        fill.size = size
        fill.min = min
    }
    DisposableEffect(fill) {
        onDispose {
            fill.size = null
            fill.others = null
        }
    }
    return size
}

/** De noche, los colores de las partidas. Si no, los del tema elegido. */
@Composable
private fun GameColors(night: Boolean, content: @Composable () -> Unit) {
    if (!night) return content()
    MaterialTheme(NightColors, typography = MaterialTheme.typography) { CompositionLocalProvider(LocalContentColor provides Color.White, content = content) }
}

/** Más pequeño no se leería bien: a partir de ahí, se desliza. */
private const val MIN_SCALE = 0.7f

private val lastFill = mutableMapOf<Pair<Dp, Dp>, Dp>()

@Composable
private fun PlayFrame(
    game: Game,
    /** Si el primer botón cierra la partida. Si no, vuelve a la ficha del juego. */
    closes: Boolean,
    step: Any?,
    team: Int?,
    turn: Turn?,
    pinned: (@Composable ColumnScope.() -> Unit)?,
    /** En la partida, de noche. Al prepararla, con el tema elegido. */
    night: Boolean,
    leave: () -> Unit,
    onHelp: () -> Unit,
    bar: (@Composable RowScope.() -> Unit)?,
    actions: @Composable ColumnScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // La mesa llega a todos los bordes: la cabecera y los botones están sobre ella.
    if (night) LightStatusIcons()
    Box(Modifier.fillMaxSize()) {
        val map = game == Game.ESMORGA && bar != null
        if (map) Box(Modifier.fillMaxSize().background(NocheHonda)) else Fondo(night)
        CompositionLocalProvider(LocalOnScene provides true) {
        GameColors(night) {
            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                // El color del juego se queda en su icono, para no competir con lo que importa en cada momento.
                Surface(Modifier.fillMaxWidth(), color = Color.Transparent, contentColor = LocalContentColor.current) {
                    Row(
                        Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))
                            .padding(horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // Un poco más pequeños que los de otras pantallas: aquí el sitio es para el juego.
                        val slim = Modifier.size(42.dp)
                        if (closes) IconButton(leave, slim) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.leave_confirm)) } else BackButton(leave, slim)
                        if (bar != null) {
                            bar()
                            MoreMenu(onHelp, slim)
                            return@Row
                        }
                        val alarm = LocalRoomAlarm.current
                        // Con el reloj en marcha, el icono le deja el sitio.
                        if (LocalClock.current.value == null && (alarm == null || alarm.calm)) Box(Modifier.padding(start = 4.dp).size(28.dp).background(game.color, CircleShape), Alignment.Center) {
                            GameIcon(game.icon, Modifier.size(19.dp))
                        }
                        if (alarm != null) AlarmTag(alarm, Modifier.weight(1f)) else Text(
                            stringResource(game.title),
                            Modifier.weight(1f).padding(start = 10.dp, end = 6.dp).semantics { heading() },
                            autoSize = TextAutoSize.StepBased(13.sp, 19.sp, 1.sp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleLarge,
                        )
                        ClockPill()
                        LocalShowPeople.current?.let { IconButton(it, slim) { Icon(painterResource(R.drawable.ic_group), stringResource(R.string.lobby_players)) } }
                        MoreMenu(onHelp, slim)
                    }
                }
                LocalViewAs.current?.takeIf { it.current != 0 }?.let { ViewAsStrip(it) }
                if (team != null) TeamBar(team)
                if (turn != null) TurnStrip(turn)
                if (pinned != null) Column(Modifier.widthIn(max = 600.dp).padding(16.dp, 8.dp), Arrangement.spacedBy(8.dp), content = pinned)
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) {
                    val stage = maxHeight
                    // En las pantallas bajas se aprietan los huecos para que quepa todo.
                    val low = stage < 540.dp
                    val fill = remember { Fill() }
                    val keyboard = WindowInsets.ime
                    var zoom by remember(step) { mutableFloatStateOf(1f) }
                    val settled = remember(step) { BooleanArray(1) }
                    val fold = remember(step) { Fold() }
                    // Lo que ocupa sin encoger. Lo que crece a la vez que el ancho, como un dibujo, se deja con el ancho de siempre.
                    val plain = remember(step) { FloatArray(1) }
                    var widen by remember(step) { mutableStateOf(true) }
                    Column(
                        Modifier
                            .fillMaxSize()
                            .verticalScroll(key(step) { rememberScrollState() })
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Si sobra sitio, lo que hay se queda en el centro en lugar de pegado arriba.
                        Box(Modifier.heightIn(min = stage), Alignment.Center) {
                            CompositionLocalProvider(LocalStage provides Stage(stage, fill, zoom, fold)) {
                                Column(
                                    Modifier
                                        // Durante la partida, lo que no cabe se ve más pequeño para no tener que deslizar. Al encoger caben
                                        // más cosas a lo ancho, así que se vuelve a medir. En cada pantalla solo puede ir a menos: así no baila.
                                        .layout { measurable, constraints ->
                                            val all = measurable.measure(constraints.copy(minWidth = 0, maxWidth = if (widen) (constraints.maxWidth / zoom).toInt() else constraints.maxWidth))
                                            val height = all.height.toDp()
                                            fill.size?.let { fill.others = height - it }
                                            // Lo principal todavía puede ceder sitio.
                                            val least = height - (fill.size?.let { it - fill.min } ?: 0.dp)
                                            // Al escribir, el teclado deja muy poco sitio: entonces sí se desliza.
                                            val free = !night || keyboard.getBottom(this) > 0
                                            // Lo principal manda: si hay algo que llena la pantalla, los marcadores largos siempre van plegados.
                                            if (fold.folds > 0 && !fold.folded && (least > stage || fill.size != null)) {
                                                fold.folded = true
                                                return@layout layout(all.width, minOf(all.height, stage.roundToPx())) { all.placeWithLayer(0, 0) { alpha = 0f } }
                                            }
                                            if (zoom == 1f) plain[0] = least.value
                                            val useless = widen && zoom < 1f && least.value > plain[0]
                                            if (useless) {
                                                widen = false
                                                zoom = (stage.value / plain[0]).coerceIn(MIN_SCALE, 1f)
                                            }
                                            val scale = if (free || useless) zoom else (stage / least).coerceAtMost(zoom).coerceAtLeast(MIN_SCALE)
                                            val tight = zoom - scale > 0.005f
                                            if (tight) zoom = if (zoom == 1f && widen) sqrt(scale) else scale else if (!useless) settled[0] = true
                                            val width = (all.width * scale).toInt()
                                            layout(width, (all.height * scale).toInt()) {
                                                if (scale == 1f) all.place(0, 0) else all.placeWithLayer((width - all.width) / 2, 0) {
                                                    scaleX = scale
                                                    scaleY = scale
                                                    transformOrigin = TransformOrigin(0.5f, 0f)
                                                    // Mientras se ajusta, uno o dos fotogramas, no se ve el salto.
                                                    alpha = if (settled[0]) 1f else 0f
                                                }
                                            }
                                        }
                                        // El mapa llega a los bordes.
                                        .widthIn(max = if (map) Dp.Unspecified else 600.dp)
                                        .fillMaxWidth()
                                        .padding(horizontal = if (map) 0.dp else 16.dp, vertical = if (map) 0.dp else if (low) 8.dp else 16.dp),
                                    Arrangement.spacedBy(if (low) 10.dp else 16.dp),
                                    content = content,
                                )
                            }
                        }
                    }
                    // En el mapa, la cabecera es de los jugadores: flota por encima, sin tapar sus botones, y solo si falta alguien.
                    LocalRoomAlarm.current?.takeIf { bar != null && !it.calm }?.let { AlarmTag(it, Modifier.padding(start = 16.dp, top = 50.dp, end = 16.dp).widthIn(max = 320.dp).fillMaxWidth(), floats = true) }
                }
                Column(
                    Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                        .widthIn(max = 600.dp)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    Arrangement.spacedBy(8.dp),
                    content = actions,
                )
            }
        }
        }
    }
}

/** Las opciones de audio mantienen el menú abierto para poder probar ambas seguidas. */
@Composable
private fun MoreMenu(onHelp: () -> Unit, modifier: Modifier) = Box {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }, modifier) { Icon(painterResource(R.drawable.ic_more), stringResource(R.string.more)) }
    DropdownMenu(open, { open = false }, shape = CardShape, containerColor = Color(0xFF3B2A85)) {
        @Composable
        fun Entry(text: Int, icon: Int, active: Boolean? = null, onClick: () -> Unit) {
            DropdownMenuItem(
                text = { Text(stringResource(text)) },
                onClick = {
                    if (active == null) open = false
                    onClick()
                },
                modifier = if (active == null) Modifier else Modifier.alpha(if (active) 1f else .68f).semantics {
                    role = Role.Switch
                    toggleableState = ToggleableState(active)
                },
                leadingIcon = { Icon(painterResource(icon), null) },
                trailingIcon = if (active == null) null else {
                    { Text(stringResource(if (active) R.string.menu_yes else R.string.menu_no), Modifier.clearAndSetSemantics {}) }
                },
                colors = MenuDefaults.itemColors(textColor = Color.White, leadingIconColor = Color.White, trailingIconColor = Color.White),
            )
        }
        LocalShowPeople.current?.let { Entry(R.string.lobby_players, R.drawable.ic_group, onClick = it) }
        Entry(R.string.game_how_to_play, R.drawable.ic_help, onClick = onHelp)
        LocalSettings.current?.let { settings ->
            Entry(R.string.menu_music, if (settings.music) R.drawable.ic_music else R.drawable.ic_music_off, settings.music) {
                settings.changeMusic(!settings.music)
            }
            Entry(R.string.menu_effects, if (settings.sound) R.drawable.ic_speaker else R.drawable.ic_speaker_off, settings.sound) {
                settings.changeSound(!settings.sound)
            }
        }
    }
}

@Composable
fun RulesDialog(game: Game, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        host = "map.npc.avoa",
        title = { Text(stringResource(R.string.game_how_to_play)) },
        text = { Box(Modifier.verticalScroll(rememberScrollState())) { HowToPlay(game) } },
        confirmButton = { TextButton(onClose) { Text(stringResource(R.string.close)) } },
    )
}

/** Segundos que quedan. Se reinicia al cambiar [key] y se detiene si la app pasa a segundo plano. */
@Composable
fun rememberTimer(key: Any, seconds: Int, onEnd: () -> Unit): Int {
    var left by rememberSaveable(key) { mutableIntStateOf(seconds) }
    val paused = isPaused()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val currentOnEnd by rememberUpdatedState(onEnd)
    LaunchedEffect(key, paused) {
        if (paused) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (left > 0) {
                delay(1000)
                left--
            }
            currentOnEnd()
        }
    }
    return left
}

/** Cuenta atrás visible, con avisos en los últimos segundos. */
@Composable
fun Countdown(key: Any, seconds: Int, effects: Effects, endSound: Boolean = true, inMinutes: Boolean = false, onEnd: () -> Unit) {
    val left = rememberTimer(key, seconds) {
        if (endSound) effects.timeUp()
        onEnd()
    }
    Clock(left, effects, inMinutes)
}

/** Lo que marca el reloj de la cabecera. */
class ClockFace(val text: String, val says: String, val low: Boolean)

val LocalClock = compositionLocalOf<MutableState<ClockFace?>> { mutableStateOf(null) }

/** Segundos que quedan, con avisos en los últimos. Se ven en la cabecera, siempre a la vista y sin quitarle sitio a la mesa. */
@Composable
fun Clock(left: Int, effects: Effects, inMinutes: Boolean = false) {
    LaunchedEffect(left) { if (left in 1..5) effects.tick() }
    val says = pluralStringResource(R.plurals.seconds_left, left, left)
    val slot = LocalClock.current
    SideEffect { slot.value = ClockFace(if (inMinutes) "%d:%02d".format(left / 60, left % 60) else "$left", says, left <= 5) }
    DisposableEffect(slot) { onDispose { slot.value = null } }
}

@Composable
fun ClockPill() {
    val clock = LocalClock.current.value ?: return
    Row(
        Modifier
            .background(if (clock.low) Color(0xFFFF6B5E) else SoonColor, RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clearAndSetSemantics { contentDescription = clock.says },
        Arrangement.spacedBy(6.dp),
        Alignment.CenterVertically,
    ) {
        Text("⏳", color = Ink, style = MaterialTheme.typography.titleMedium)
        // Siempre el ancho de lo más largo que puede marcar, con la cifra más ancha, para que no baile al cambiar.
        val style = MaterialTheme.typography.titleLarge.copy(fontSize = 24.sp)
        Box(contentAlignment = Alignment.Center) {
            Text(if (':' in clock.text) "00:00" else "000", Modifier.alpha(0f), style = style)
            Text(clock.text, color = Ink, style = style)
        }
    }
}

/** Lo que era: la palabra o el dibujo que se buscaba, en dorado. */
@Composable
fun Answer(text: String) = Text(text, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, color = SoonColor, style = MaterialTheme.typography.headlineMedium)

/** Texto principal de una pantalla de la partida. Con [pop], salta una vez al aparecer, por ejemplo al ganar puntos. */
@Composable
fun Headline(text: String, pop: String = "") {
    val reduced = LocalReducedMotion.current
    val seen = LocalSeen.current
    val scale = remember(pop) { Animatable(if (pop.isNotEmpty() && !reduced && seen.first("pop:$pop")) 0.6f else 1f) }
    LaunchedEffect(pop) { scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f)) }
    PixelText(
        text,
        Modifier.fillMaxWidth().padding(top = 8.dp).graphicsLayer { scaleX = scale.value; scaleY = scale.value }.semantics { heading() },
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.displaySmall,
    )
}

@Composable
fun Hint(text: String) {
    PixelText(
        text,
        Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
    )
}

val GoColor = Color(0xFF3FD3A5)
val WaitColor = Color(0xFFE8857F)
private val SoonColor = Color(0xFFFFCB3D)

/** Cómo se ve una opción. Solo tienen color la elegida y, al resolver, la correcta y la fallada. */
enum class Mark { NONE, CHOSEN, RIGHT, WRONG }

@Composable
fun OptionCard(
    mark: Mark,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** Atenuada, cuando ya se ha elegido otra. */
    dimmed: Boolean = false,
    /** Con poco sitio para el texto, por ejemplo en dos columnas. */
    narrow: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val (color, contentColor) = when (mark) {
        Mark.NONE -> colors.surfaceContainerHighest to colors.onSurface
        Mark.CHOSEN -> colors.primary to colors.onPrimary
        Mark.RIGHT -> GoColor to Ink
        Mark.WRONG -> WaitColor to Ink
    }
    // Con canto si se puede tocar, como los botones.
    val press = if (enabled) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier
    Box(Modifier.fillMaxWidth().alpha(if (dimmed) 0.6f else 1f).then(press).cartel(color, 16.dp, if (enabled) 5.dp else 3.dp, if (mark == Mark.NONE) colors.outlineVariant else lerp(color, Color.White, .4f))) {
        CompositionLocalProvider(LocalContentColor provides contentColor, LocalOnScene provides false) {
        Box(modifier, Alignment.Center) {
            // Con el mismo hueco a los dos lados, para que el texto no se mueva al salir el icono.
            Column(Modifier.fillMaxWidth().padding(horizontal = if (narrow) 0.dp else 32.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
            if (mark == Mark.RIGHT || mark == Mark.WRONG) {
                val right = mark == Mark.RIGHT
                Icon(
                    painterResource(if (right) R.drawable.ic_check else R.drawable.ic_close),
                    stringResource(if (right) R.string.mark_right else R.string.mark_wrong),
                    Modifier.align(Alignment.CenterStart).size(28.dp),
                )
            }
        }
        }
    }
}

/** Carta con una palabra grande, que encoge si no cabe. */
@Composable
fun WordCard(word: String, color: Color, @Suppress("UNUSED_PARAMETER") contentColor: Color = Ink, deal: Boolean = true, small: Boolean = false, paper: Color = CardPaper, details: @Composable ColumnScope.() -> Unit = {}) {
    // Una carta de papel con el marco del color del juego, igual con los dos temas. Cada carta nueva llega a la mesa.
    Box(Modifier.dealt("word:$word", deal).fillMaxWidth().shadow(4.dp, RoundedCornerShape(9.dp)).background(Trazo, RoundedCornerShape(9.dp)).padding(ArtPixel).background(color, RoundedCornerShape(7.5.dp)).padding(ArtPixel * 4).background(paper, RoundedCornerShape(4.5.dp))) {
        MaterialTheme(PaperColors, typography = MaterialTheme.typography) {
            CompositionLocalProvider(LocalContentColor provides Ink, LocalOnScene provides false) {
                Column(Modifier.fillMaxWidth().padding(if (small) 8.dp else 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    // Las preguntas largas, en más líneas y no en letra diminuta.
                    val long = word.length > 40
                    Text(
                        word,
                        Modifier.padding(vertical = if (small) 0.dp else 8.dp),
                        autoSize = TextAutoSize.StepBased(minFontSize = 16.sp, maxFontSize = when { small -> 22.sp; long -> 26.sp; word.length > 24 -> 32.sp; else -> 40.sp }, stepSize = 2.sp),
                        textAlign = TextAlign.Center,
                        maxLines = if (long) 6 else if (' ' in word) 3 else 1,
                        // Sin la altura de línea del estilo, que es fija y no encoge con la letra.
                        style = MaterialTheme.typography.displaySmall.copy(lineHeight = 1.15.em),
                    )
                    details()
                }
            }
        }
    }
}

/** Botones del final de una partida. */
@Composable
fun EndActions(onAgain: () -> Unit, onExit: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(stringResource(R.string.finish), onExit, Modifier.weight(1f))
        BigButton(stringResource(R.string.play_again), onAgain, Modifier.weight(1f))
    }
}

/** Cuántos equipos juegan. Con uno, si [range] lo permite, se juega sin rivales. */
@Composable
fun TeamsStepper(teams: Int, range: IntRange = TeamCounts, onChange: (Int) -> Unit) {
    Stepper(stringResource(R.string.teams), teams, range, onChange = onChange)
    Text(
        if (teams == 1) stringResource(R.string.cooperative) else stringResource(R.string.teams_need, teams * 2),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, step: Int = 1, unit: String = "", onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        StepButton("−", stringResource(R.string.decrease, label), value > range.first) { onChange(value - step) }
        Text(
            "$value$unit",
            Modifier.widthIn(min = 36.dp),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleLarge,
        )
        StepButton("+", stringResource(R.string.increase, label), value < range.last) { onChange(value + step) }
    }
}

@Composable
fun StepButton(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(onClick, Modifier.semantics { contentDescription = description }, enabled) {
        Text(sign, style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
fun <T> Choice(label: String, options: List<T>, selected: T, onSelect: (T) -> Unit, name: @Composable (T) -> String) {
    Column {
        Text(label, style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { FilterChip(it == selected, { onSelect(it) }, { Text(name(it)) }) }
        }
    }
}

/** Segundos que puede durar un turno. */
val TurnSeconds = 5..300
private val UsualSeconds = listOf(30, 60, 90)

/** Tiempo por turno, con los más habituales a mano. Mientras se escribe otro puede quedar fuera de [TurnSeconds]. */
@Composable
fun SecondsChoice(selected: Int, onSelect: (Int) -> Unit) {
    var custom by rememberSaveable { mutableStateOf(selected !in UsualSeconds) }
    val label = stringResource(R.string.turn_time)
    Choice(label, UsualSeconds + null, selected.takeUnless { custom }, {
        custom = it == null
        if (it != null) onSelect(it)
    }) {
        if (it == null) stringResource(R.string.seconds_custom) else stringResource(R.string.seconds, it)
    }
    if (custom) {
        OutlinedTextField(
            if (selected == 0) "" else "$selected",
            { value -> onSelect(value.filter(Char::isDigit).take(3).toIntOrNull() ?: 0) },
            Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.seconds_label)) },
            supportingText = { Text(stringResource(R.string.seconds_help, TurnSeconds.first, TurnSeconds.last)) },
            isError = selected !in TurnSeconds,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            singleLine = true,
            shape = CardShape,
        )
    }
}

val TeamBlue = Color(0xFF7AA5E6)
val TeamRed = Color(0xFFE8857F)

/** Los equipos se distinguen por su color, así no hay que escribir nombres. */
val TeamColors = listOf(TeamBlue, TeamRed, Color(0xFF97D3A2), Color(0xFFF2D479))
val TeamCounts = 2..TeamColors.size

@Composable
private fun TeamBar(team: Int) = TurnBar(teamName(team), TeamColors[team])

/** De quién es el turno. */
@Composable
fun TurnBar(name: String, color: Color) {
    TurnSign(name, color, Ink)
}

/** Verde si hay que hacer algo ya, amarilla si queda poco y morada si solo hay que esperar. */
@Composable
private fun TurnStrip(turn: Turn) {
    val (color, content) = when (turn.kind) {
        "YOU" -> GoColor to Ink
        "SOON" -> SoonColor to Ink
        else -> Noche to Color.White
    }
    TurnSign(turn.text, color, content, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
}

/** Un cartel pequeño con el canto grueso, siempre en el mismo sitio. */
@Composable
private fun TurnSign(text: String, color: Color, content: Color, modifier: Modifier = Modifier) = CompositionLocalProvider(LocalOnScene provides false) {
    @Suppress("NAME_SHADOWING") val text = text.replace("✅", "✓") // En verde sobre verde no se vería.
    Text(
        text,
        modifier.padding(horizontal = 16.dp, vertical = 2.dp).cartel(color, 14.dp, 4.dp, if (color == Noche) NocheBorde else lerp(color, Color.White, .4f)).padding(horizontal = 16.dp, vertical = 5.dp),
        content, textAlign = TextAlign.Center, style = ButtonStyle.copy(fontSize = 17.sp),
    )
}

@Composable
fun teamName(team: Int) = stringArrayResource(R.array.team_names)[team]

/** Para usarlo en mitad de una frase, detrás de un artículo. */
@Composable
fun teamInText(team: Int) = teamName(team).replaceFirstChar(Char::lowercase)

/** Anuncia de qué equipo es el siguiente turno. */
@Composable
fun NextTeam(team: Int) = WordCard(teamName(team), TeamColors[team])

@Composable
fun TeamScores(scores: List<Int>) {
    val names = stringArrayResource(R.array.team_names)
    Scoreboard(scores.mapIndexed { team, score -> Score(names[team], score, TeamColors[team]) })
}

/** Quién ha ganado, o que hay empate. */
@Composable
fun TeamResult(scores: List<Int>) {
    val best = scores.max()
    val winner = scores.indexOf(best)
    Cheer()
    Headline(if (scores.count { it == best } > 1) stringResource(R.string.tie) else stringResource(R.string.team_winner, teamInText(winner)))
    TeamScores(scores)
}

class Score(val name: String, val points: Int, val color: Color? = null)

@Composable
fun Scoreboard(scores: List<Score>) {
    Panel {
        scores.sortedByDescending { it.points }.forEach {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                if (it.color != null) Box(Modifier.size(16.dp).background(it.color, CircleShape))
                Text(it.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("${it.points}", style = MaterialTheme.typography.titleLarge)
            }
        }
    }
}

private fun Settings.playersIn(range: IntRange) = List(players.size.coerceIn(range)) { players.getOrElse(it) { "" } }

/** Nombres para la partida. Quien no lo haya escrito es «Jugador N». */
@Composable
fun playerNames(settings: Settings, range: IntRange) =
    settings.playersIn(range).mapIndexed { index, name -> cleanName(name).ifEmpty { stringResource(R.string.player_number, index + 1) } }

/** Cuántas personas juegan y, si se quiere, cómo se llaman. Se recuerda entre juegos. */
@Composable
fun PlayersPanel(settings: Settings, range: IntRange) {
    val names = settings.playersIn(range)
    var editing by rememberSaveable { mutableStateOf(false) }
    Panel {
        Stepper(stringResource(R.string.players), names.size, range) { count ->
            settings.changePlayers(List(count) { names.getOrElse(it) { "" } })
        }
        if (editing) {
            names.forEachIndexed { index, name ->
                OutlinedTextField(
                    name,
                    { value ->
                        val clean = nameLetters(value)
                        settings.changePlayers(names.mapIndexed { i, old -> if (i == index) clean else old })
                    },
                    Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.player_number, index + 1)) },
                    keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    singleLine = true,
                    shape = CardShape,
                )
            }
        } else {
            Text(playerNames(settings, range).joinToString(", "), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton({ editing = true }) { Text(stringResource(R.string.edit_names)) }
        }
    }
}

/** Pide pasar el móvil antes de enseñar algo secreto. */
@Composable
fun PassPhone(name: String, seat: Int) {
    val color = sideColor(seat % SideCount)
    // Un móvil con la ficha de quien tiene que cogerlo.
    Box(Modifier.fillMaxWidth(), Alignment.Center) {
        Box(
            Modifier.padding(vertical = 12.dp).size(104.dp, 172.dp).graphicsLayer { rotationZ = -8f }.shadow(10.dp, RoundedCornerShape(18.dp)).background(Ink, RoundedCornerShape(18.dp))
                .padding(horizontal = 5.dp, vertical = 12.dp).background(Brush.verticalGradient(listOf(lerp(color, Color.White, 0.65f), color)), RoundedCornerShape(8.dp)),
            Alignment.Center,
        ) { PlayerToken(name, Color.White, 60.dp) }
    }
    Hint(stringResource(R.string.pass_phone))
    Headline(name)
    Hint(stringResource(R.string.pass_phone_secret))
}

enum class Outcome(@param:StringRes val label: Int, val points: Int) {
    HIT(R.string.outcome_hit, 1),
    PASS(R.string.outcome_pass, 0),
    FOUL(R.string.foul, -1),
}

/** Carta que ha salido en un turno. */
data class Played(val card: String, val outcome: Outcome) : Serializable

/** Cambia el resultado de una carta por el siguiente de [outcomes]. */
fun List<Played>.change(index: Int, outcomes: List<Outcome>) = mapIndexed { i, it ->
    if (i == index) it.copy(outcome = outcomes[(outcomes.indexOf(it.outcome) + 1) % outcomes.size]) else it
}

/** Cartas del turno. Al tocar una cambia su resultado, por si hubo un error al marcarla. */
@Composable
fun PlayedCards(played: List<Played>, onChange: (Int) -> Unit) {
    played.forEachIndexed { index, it ->
        Surface(
            { onChange(index) },
            Modifier.fillMaxWidth(),
            shape = CardShape,
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(cardTitle(it.card), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(it.outcome.label),
                    color = when (it.outcome) {
                        Outcome.HIT -> MaterialTheme.colorScheme.primary
                        Outcome.PASS -> MaterialTheme.colorScheme.onSurfaceVariant
                        Outcome.FOUL -> MaterialTheme.colorScheme.error
                    },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/** Temas de los que salen las palabras. Sin ninguno elegido, valen todos. */
@Composable
fun ThemesChoice(decks: Decks, selected: Set<String>, onChange: (Set<String>) -> Unit) {
    Column {
        Text(stringResource(R.string.themes), style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected.isEmpty(), { onChange(emptySet()) }, { Text(stringResource(R.string.filter_all)) })
            decks.sections(R.raw.temas).keys.forEach { theme ->
                FilterChip(theme in selected, { onChange(if (theme in selected) selected - theme else selected + theme) }, { Text(theme) })
            }
        }
    }
}

