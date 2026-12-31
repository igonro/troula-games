package io.github.igonro.troulagames

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class DeviceFilter(@param:StringRes val label: Int, val excluded: Devices?) {
    ALL(R.string.filter_all, null),
    ONE(R.string.filter_one, Devices.SEVERAL),
    SEVERAL(R.string.filter_several, Devices.ONE),
}

private val CardGap = 12.dp

/** Lo que asoma la aldea por encima de la primera tarjeta, con los botones. */
private val VillageHeight = 80.dp

/** Del grupo más pequeño al más grande que limita algún juego. */
private val PlayerCounts = 2..20

/** Los juegos en tres bloques. [room] son los nombres de quienes están en la sala, si este móvil tiene una abierta, y [update] la versión nueva, si la hay. */
@Composable
fun HomeScreen(
    room: List<String>?,
    update: String?,
    onUpdate: () -> Unit,
    onGame: (Game) -> Unit,
    onConnect: () -> Unit,
    onProfile: () -> Unit,
    onSettings: () -> Unit,
    clock: VillageClock = rememberVillageClock(),
) {
    var style by rememberSaveable { mutableStateOf<Style?>(null) }
    var devices by rememberSaveable { mutableStateOf(DeviceFilter.ALL) }
    var players by rememberSaveable { mutableStateOf<Int?>(null) }
    val people = room?.size
    val games = remember(style, devices, players, people) {
        Game.entries.filter { game ->
            game.style.label != 0 && (style == null || game.style == style) &&
                // Con una sala abierta ya se sabe cuántos sois y con cuántos móviles.
                (people != null || game.devices != devices.excluded && players.let { it == null || it in game.minPlayers..game.maxPlayers })
        }
    }

    // Con los dibujos en «Ligera» no hay aldea.
    val scenic = LocalQuality.current != Quality.LIGHT
    val list = rememberLazyGridState()
    // La aldea se va hacia arriba con la lista, y cuando no se ve no se pinta.
    val gone by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }
    // La gente pasea justo por encima de la primera tarjeta.
    var header by remember { mutableIntStateOf(0) }
    val above = with(LocalDensity.current) { WindowInsets.safeDrawing.getTop(this) + CardGap.roundToPx() }
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    if (scenic) {
        LightStatusIcons()
        if (!gone) HomeScene(clock, header, Modifier.graphicsLayer { translationY = -list.firstVisibleItemScrollOffset.toFloat() })
    } else Fondo()
    CompositionLocalProvider(LocalOnScene provides true) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(300.dp),
        state = list,
        contentPadding = WindowInsets.safeDrawing
            .add(WindowInsets(16.dp, 0.dp, 16.dp, 16.dp))
            .asPaddingValues(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.onSizeChanged { header = above + it.height }.then(if (scenic) Modifier.height(VillageHeight) else Modifier), Arrangement.spacedBy(8.dp, Alignment.End)) {
                SmallButton(onProfile) { Icon(painterResource(R.drawable.ic_person), stringResource(R.string.profile_title), Modifier.size(22.dp)) }
                SmallButton(onSettings) { Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_title), Modifier.size(22.dp)) }
            }
        }
        if (update != null) item(span = { GridItemSpan(maxLineSpan) }) { UpdateBanner(update, onUpdate) }
        item(span = { GridItemSpan(maxLineSpan) }) { ConnectBanner(room, onConnect) }
        block(R.string.home_competitions, Game.entries.filter { it.style == Style.COMPETITION }, people, onGame)
        block(R.string.home_games, games, people, onGame) {
            FilterRow(R.drawable.ic_style, R.string.filter_style) {
                item { FilterChip(style == null, { style = null }, { Text(stringResource(R.string.filter_all)) }) }
                items(Style.entries.filter { it.label != 0 }) {
                    FilterChip(style == it, { style = it }, { Text(stringResource(it.label)) })
                }
            }
            if (people == null) {
                FilterRow(R.drawable.ic_phone, R.string.filter_devices) {
                    items(DeviceFilter.entries) {
                        FilterChip(devices == it, { devices = it }, { Text(stringResource(it.label)) })
                    }
                }
                FilterRow(R.drawable.ic_group, R.string.filter_players) {
                    item { FilterChip(players == null, { players = null }, { Text(stringResource(R.string.filter_all)) }) }
                    items(PlayerCounts.toList()) { count ->
                        val description = stringResource(R.string.players_description, count.toString())
                        FilterChip(
                            players == count,
                            { players = count },
                            { Text("$count", Modifier.semantics { contentDescription = description }) },
                        )
                    }
                }
            }
            if (games.isEmpty()) Text(stringResource(R.string.home_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        block(R.string.home_minis, listOf(Game.MINIS), people, onGame)
    }
    }
    }
}

/** Con una sala abierta, lo que no se puede jugar con quienes hay va al final y dice por qué. */
private fun LazyGridScope.block(@StringRes title: Int, games: List<Game>, people: Int?, onGame: (Game) -> Unit, filters: @Composable ColumnScope.() -> Unit = {}) {
    item(key = title, span = { GridItemSpan(maxLineSpan) }) {
        Column {
            Text(stringResource(title), Modifier.padding(top = 12.dp).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
            filters()
        }
    }
    items(
        if (people == null) games else games.sortedByDescending { it.isReady(people) },
        key = { it },
        // El Modo Esmorga ocupa todo el ancho y explica de qué va.
        span = { GridItemSpan(if (it == Game.ESMORGA) maxLineSpan else 1) },
        contentType = { it == Game.ESMORGA },
    ) { GameCard(it, onGame, people?.takeUnless(it::isReady)) }
}

private fun Game.isReady(people: Int) = playsInRoom && people in minPlayers..maxPlayers

@Composable
private fun FilterRow(@DrawableRes icon: Int, @StringRes description: Int, chips: LazyListScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), stringResource(description), Modifier.size(20.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), content = chips)
    }
}

@Composable
private fun UpdateBanner(version: String, onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth(), shape = CardShape, color = Oro, contentColor = Ink) {
        Row(Modifier.padding(16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Icon(painterResource(R.drawable.ic_update), null, Modifier.size(32.dp))
            Column {
                Text(stringResource(R.string.update_banner), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.update_banner_action, version), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ConnectBanner(room: List<String>?, onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth(), shape = CardShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.padding(16.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_connect), null, Modifier.size(32.dp))
            Column {
                Text(
                    if (room == null) stringResource(R.string.connect_title) else pluralStringResource(R.plurals.home_room, room.size, room.size),
                    style = MaterialTheme.typography.titleLarge,
                )
                if (room != null) Text(room.joinToString(", "), maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                Text(
                    stringResource(if (room == null) R.string.connect_subtitle else R.string.home_room_open),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** Quienes juegan en el mapa de la tarjeta del Modo Esmorga. */
private val CardPeople = listOf("Sabela", "Brais", "Uxía").map(Avatar::of)

/** Con [people] se explica por qué no se puede jugar siendo esas personas. */
@Composable
private fun GameCard(game: Game, onGame: (Game) -> Unit, people: Int? = null) {
    val colors = MaterialTheme.colorScheme
    @Composable
    fun Words() = CompositionLocalProvider(LocalOnScene provides false, LocalContentColor provides colors.onSurface) {
        Text(stringResource(game.title), style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 21.sp), maxLines = 2)
        if (people != null) Text(if (game.playsInRoom) peopleNeeded(game, people) else stringResource(R.string.home_one_phone_only), style = MaterialTheme.typography.labelLarge)
        else CompositionLocalProvider(LocalContentColor provides colors.onSurfaceVariant) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PlayersFact(game)
                MinutesFact(game)
                DevicesFact(game.devices, short = true)
            }
        }
    }
    Box(Modifier.fillMaxWidth().alpha(if (people == null) 1f else 0.6f).clickable { onGame(game) }.cartel(colors.surfaceContainer, rim = colors.outlineVariant).padding(2.dp).clip(RoundedCornerShape(16.dp))) {
        if (game == Game.ESMORGA) Column {
            Box(Modifier.fillMaxWidth().height(104.dp)) {
                MapPicture(Land.AROUSA, CardPeople, Modifier.fillMaxSize().background(Color(0xFF338AC8)), shown = 0.68f)
                GameIcon(game.icon, Modifier.align(Alignment.CenterEnd).padding(end = 14.dp).size(84.dp))
            }
            Column(Modifier.padding(12.dp, 9.dp), Arrangement.spacedBy(5.dp)) {
                Words()
                Text(stringResource(game.tagline), color = colors.onSurface, style = MaterialTheme.typography.bodyMedium)
            }
        } else Row(Modifier.height(IntrinsicSize.Min).heightIn(min = 70.dp), verticalAlignment = Alignment.CenterVertically) {
            // El color de cada juego, para encontrarlo de un vistazo.
            Box(Modifier.width(78.dp).fillMaxHeight().background(game.color), Alignment.Center) { GameIcon(game.icon, Modifier.size(56.dp)) }
            Column(Modifier.padding(12.dp, 6.dp).weight(1f), Arrangement.spacedBy(4.dp)) { Words() }
        }
    }
}
