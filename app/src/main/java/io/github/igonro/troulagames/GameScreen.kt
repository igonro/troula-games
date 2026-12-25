package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** Ficha de un juego. [people] son las personas que hay en la sala, si este móvil tiene una abierta. */
@Composable
fun GameScreen(
    game: Game,
    people: Int?,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onConnect: () -> Unit,
    onRoomPlay: () -> Unit,
    onAddBot: (() -> Unit)? = null,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
            CompositionLocalProvider(LocalContentColor provides game.onBackground) { Hero(game, onBack) }
            Column(
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .padding(20.dp),
                Arrangement.spacedBy(16.dp),
            ) {
                Text(
                    stringResource(R.string.game_how_to_play),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineMedium,
                )
                HowToPlay(game)
            }
        }
        Column(
            Modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
                .widthIn(max = 600.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            if (people != null && game.playsInRoom) {
                RoomActions(game, people, onPlay, onConnect, onRoomPlay, onAddBot)
                return@Column
            }
            when (game.devices) {
                Devices.ONE -> BigButton(stringResource(R.string.play), onPlay)
                Devices.SEVERAL -> BigButton(stringResource(R.string.connect_title), onConnect)
                Devices.ONE_OR_MORE -> {
                    SecondaryButton(stringResource(R.string.play_phone_each), onConnect)
                    BigButton(stringResource(R.string.play_one_phone), onPlay)
                }
            }
        }
    }
}

/** Con la sala abierta se empieza para todos, o se explica por qué no se puede. */
@Composable
private fun RoomActions(game: Game, people: Int, onPlay: () -> Unit, onInvite: () -> Unit, onRoomPlay: () -> Unit, onAddBot: (() -> Unit)?) {
    if (people in game.minPlayers..game.maxPlayers) {
        BigButton(stringResource(R.string.play), onRoomPlay)
        return
    }
    Hint(peopleNeeded(game, people))
    if (game.playsOnOnePhone) SecondaryButton(stringResource(R.string.play_one_phone), onPlay)
    if (people < game.minPlayers) {
        // Quien está solo puede completar la mesa con bots para ver cómo es el juego.
        if (onAddBot != null) SecondaryButton("🤖 " + stringResource(R.string.lobby_add_bot), onAddBot)
        BigButton(stringResource(R.string.invite), onInvite)
    }
}

@Composable
private fun Hero(game: Game, onBack: () -> Unit) {
    if (game == Game.ESMORGA) LightStatusIcons()
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .gameBackground(game) {
                val text = Rect(0f, it.height - 168.dp.toPx() * fontScale.coerceAtLeast(1f), it.width, it.height)
                val backButton = Rect(0f, 0f, 60.dp.toPx(), text.top)
                listOf(text, backButton)
            },
    ) {
        GameIcon(
            game.icon,
            // El dado es blanco, como el título, así que no pueden tocarse.
            Modifier.align(Alignment.TopEnd).offset(24.dp, 24.dp).size(if (game == Game.ESMORGA) 144.dp else 176.dp).rotate(-12f),
        )
        Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top))) {
            BackButton(onBack, Modifier.padding(4.dp))
            Column(
                Modifier.padding(start = 20.dp, top = 112.dp, end = 20.dp, bottom = 24.dp),
                Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    stringResource(game.title),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.displaySmall,
                )
                Text(stringResource(game.tagline), style = MaterialTheme.typography.bodyLarge)
                FlowRow(
                    Modifier.padding(top = 4.dp),
                    Arrangement.spacedBy(20.dp),
                    Arrangement.spacedBy(8.dp),
                ) {
                    PlayersFact(game)
                    DevicesFact(game.devices)
                    MinutesFact(game)
                }
            }
        }
    }
}

/** Un apartado de las instrucciones. El primero no tiene título. */
class RulesSection(val title: String, val steps: List<String>)

fun rulesSections(steps: List<String>): List<RulesSection> {
    val sections = mutableListOf<RulesSection>()
    var title = ""
    var pending = mutableListOf<String>()
    for (step in steps + "# ") {
        if (step.startsWith("#")) {
            sections += RulesSection(title, pending)
            title = step.drop(1).trim()
            pending = mutableListOf()
        } else {
            pending += step
        }
    }
    return sections
}

/** Instrucciones del juego, con un apartado por modalidad. */
@Composable
fun HowToPlay(game: Game) = Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    rulesSections(stringArrayResource(game.steps).toList()).forEach { section ->
        if (section.title.isNotEmpty()) {
            Text(section.title, Modifier.padding(top = 8.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        }
        section.steps.forEachIndexed { index, step ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (section.steps.size > 1) {
                    Box(Modifier.size(28.dp).background(game.color, CircleShape), Alignment.Center) {
                        Text("${index + 1}", color = Ink, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(step, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
