package io.github.igonro.troulagames

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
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
    me: String,
    onProfile: () -> Unit,
    onSettings: () -> Unit,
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

    LazyVerticalGrid(
        // Con letra grande hay menos columnas en vez de palabras partidas.
        columns = GridCells.Adaptive(136.dp * fontScale()),
        contentPadding = WindowInsets.safeDrawing
            .add(WindowInsets(16.dp, 8.dp, 16.dp, 16.dp))
            .asPaddingValues(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.home_title),
                    Modifier.weight(1f).semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                )
                val says = stringResource(R.string.profile_title)
                IconButton(onProfile, Modifier.semantics { contentDescription = says }) { Face(portraitOf(me), sideColor(0), 40.dp) }
                IconButton(onSettings) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_title))
                }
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

/** Ocupan todo el ancho y explican de qué van. */
private val WideGames = setOf(Game.ESMORGA, Game.MINIS)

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
        span = { GridItemSpan(if (it in WideGames) maxLineSpan else 1) },
        contentType = { it in WideGames },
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
    Surface(onClick, Modifier.fillMaxWidth(), shape = CardShape, color = MaterialTheme.colorScheme.primary) {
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

/** Con [people] se explica por qué no se puede jugar siendo esas personas. */
@Composable
private fun GameCard(game: Game, onGame: (Game) -> Unit, people: Int? = null) {
    val wide = game in WideGames
    val height = if (wide) Modifier.heightIn(min = 144.dp) else Modifier.height(176.dp * fontScale())
    Surface({ onGame(game) }, Modifier.fillMaxWidth().then(height).alpha(if (people == null) 1f else 0.6f), shape = CardShape, color = game.color, contentColor = game.onBackground) {
        Box(
            Modifier.gameBackground(game) {
                // Entre el borde y las letras también cabe confeti.
                val edge = 9.dp.toPx()
                listOf(Rect(0f, edge, it.width * 0.72f, it.height - edge))
            },
        ) {
            GameIcon(
                game.icon,
                Modifier.align(Alignment.BottomEnd).offset(10.dp, 10.dp).size(if (wide) 112.dp else 76.dp).rotate(-12f),
            )
            Column(Modifier.padding(12.dp), Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(game.title),
                    // El tamaño justo para que «escacharrado» quepa en un móvil de 320 dp.
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 23.sp),
                )
                if (wide) Text(stringResource(game.tagline), Modifier.fillMaxWidth(0.7f), style = MaterialTheme.typography.bodyMedium)
                if (people != null) {
                    Text(if (game.playsInRoom) peopleNeeded(game, people) else stringResource(R.string.home_one_phone_only), Modifier.fillMaxWidth(0.8f), style = MaterialTheme.typography.labelLarge)
                } else {
                    // En las anchas van en una línea o, con letra grande, en dos, para no meterse debajo del dibujo.
                    FlowRow(Modifier.fillMaxWidth(0.7f), Arrangement.spacedBy(16.dp), Arrangement.spacedBy(6.dp), maxItemsInEachRow = if (wide) Int.MAX_VALUE else 1) {
                        PlayersFact(game)
                        DevicesFact(game.devices, short = true)
                        MinutesFact(game)
                    }
                }
            }
        }
    }
}

@Composable
private fun fontScale() = LocalDensity.current.fontScale.coerceAtLeast(1f)
