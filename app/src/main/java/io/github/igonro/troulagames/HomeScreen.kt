package io.github.igonro.troulagames

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class DeviceFilter(@param:StringRes val label: Int, val excluded: Devices?) {
    ALL(R.string.filter_all, null),
    ONE(R.string.filter_one, Devices.SEVERAL),
    SEVERAL(R.string.filter_several, Devices.ONE),
}

/** Del grupo más pequeño al más grande que limita algún juego. */
private val PlayerCounts = 2..20

@Composable
fun HomeScreen(onGame: (Game) -> Unit, onConnect: () -> Unit, onSettings: () -> Unit) {
    var devices by rememberSaveable { mutableStateOf(DeviceFilter.ALL) }
    var players by rememberSaveable { mutableStateOf<Int?>(null) }
    val games = remember(devices, players) {
        Game.entries.filter { game ->
            game.devices != devices.excluded && players.let { it == null || it in game.minPlayers..game.maxPlayers }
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
                IconButton(onSettings) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings_title))
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) { ConnectBanner(onConnect) }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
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
        }
        items(
            games,
            key = { it },
            span = { GridItemSpan(if (it == Game.ESMORGA) maxLineSpan else 1) },
            contentType = { "game" },
        ) { GameCard(it, onGame) }
    }
}

@Composable
private fun FilterRow(@DrawableRes icon: Int, @StringRes description: Int, chips: LazyListScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(icon), stringResource(description), Modifier.size(20.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), content = chips)
    }
}

@Composable
private fun ConnectBanner(onClick: () -> Unit) {
    Surface(onClick, Modifier.fillMaxWidth(), shape = CardShape, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.padding(16.dp),
            Arrangement.spacedBy(16.dp),
            Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_connect), null, Modifier.size(32.dp))
            Column {
                Text(stringResource(R.string.connect_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.connect_subtitle), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun GameCard(game: Game, onGame: (Game) -> Unit) {
    // El Modo Esmorga junta los demás juegos, así que ocupa todo el ancho.
    val wide = game == Game.ESMORGA
    val height = if (wide) Modifier.heightIn(min = 144.dp) else Modifier.height(176.dp * fontScale())
    Surface({ onGame(game) }, Modifier.fillMaxWidth().then(height), shape = CardShape, color = game.color, contentColor = Ink) {
        Box {
            Icon(
                painterResource(game.icon),
                contentDescription = null,
                Modifier.align(Alignment.BottomEnd).offset(10.dp, 10.dp).size(if (wide) 112.dp else 76.dp).rotate(-12f),
            )
            Column(Modifier.padding(12.dp), Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(game.title),
                    // El tamaño justo para que «escacharrado» quepa en un móvil de 320 dp.
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp, lineHeight = 23.sp),
                )
                if (wide) Text(stringResource(game.tagline), Modifier.fillMaxWidth(0.7f), style = MaterialTheme.typography.bodyMedium)
                if (wide) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        PlayersFact(game)
                        DevicesFact(game.devices, short = true)
                    }
                } else {
                    PlayersFact(game)
                    DevicesFact(game.devices, short = true)
                }
            }
        }
    }
}

@Composable
private fun fontScale() = LocalDensity.current.fontScale.coerceAtLeast(1f)
