package io.github.igonro.troulagames

import android.graphics.Bitmap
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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
            Hero(game, onBack)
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
        if (onAddBot != null) SecondaryButton(stringResource(R.string.lobby_add_bot), onAddBot)
        BigButton(stringResource(R.string.invite), onInvite)
    }
}

/** Lo que mide el círculo que hay detrás del dibujo del juego y dónde está su centro. */
private val Disc = 74.dp
private val DiscTop = 88.dp

/** La cabecera: el dibujo del juego en medio, delante de una luna de su color. */
@Composable
private fun Hero(game: Game, onBack: () -> Unit) {
    val base = MaterialTheme.colorScheme.background
    LightStatusIcons()
    val insets = WindowInsets.safeDrawing
    Box(Modifier.fillMaxWidth().heroSheet(game.color, base, insets)) {
        CompositionLocalProvider(LocalOnScene provides true) {
            Column(Modifier.fillMaxWidth().windowInsetsPadding(insets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top)), horizontalAlignment = Alignment.CenterHorizontally) {
                // Con el tema claro los montes se ven mucho y el título va por debajo.
                Box(Modifier.fillMaxWidth().height(DiscTop + Disc + if (MaterialTheme.colorScheme.isNight) 34.dp else 62.dp)) {
                    CompositionLocalProvider(LocalContentColor provides Color.White) { BackButton(onBack, Modifier.padding(4.dp)) }
                    GameIcon(game.icon, Modifier.align(Alignment.TopCenter).padding(top = DiscTop - 54.dp).size(104.dp))
                }
                Column(Modifier.padding(20.dp, 0.dp, 20.dp, 12.dp), Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally) {
                    Text(stringResource(game.title), Modifier.semantics { heading() }, textAlign = TextAlign.Center, style = MaterialTheme.typography.displaySmall)
                    Text(stringResource(game.tagline), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                    FlowRow(Modifier.padding(top = 4.dp), Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally), Arrangement.spacedBy(8.dp)) {
                        PlayersFact(game)
                        DevicesFact(game.devices)
                        MinutesFact(game)
                    }
                }
            }
        }
    }
}

/** El fondo de la cabecera, a píxeles: la misma noche que las partidas y un círculo del color del juego, como una luna. */
private fun Modifier.heroSheet(color: Color, base: Color, insets: WindowInsets) = drawWithCache {
    val px = 2.5.dp.toPx()
    val width = ceil(size.width / px).toInt()
    val height = ceil(size.height / px).toInt()
    val top = (insets.getTop(this) + DiscTop.toPx()) / px
    val r = Disc.toPx() / px
    val pixels = IntArray(width * height)
    val end = top + r + 6
    val pale = lerp(color, Color.White, .28f)
    for (y in 0 until height) for (x in 0 until width) {
        val dx = x + .5f - width / 2f
        val dy = y + .5f - top
        val far = sqrt(dx * dx + dy * dy)
        val dots = Bayer[y % 4 * 4 + x % 4] / 16f
        val hill1 = end + 6 + sin(x * .06f + 1) * 5 + sin(x * .13f) * 2
        val hill2 = end + 12 + sin(x * .045f + 3) * 4 + sin(x * .17f) * 1.5f
        pixels[y * width + x] = when {
            y > hill2 -> base
            y > hill1 -> Color(0xFF201250)
            far < r - 4 -> if (dy + dots * 8 < -r * .25f) pale else color
            far < r -> lerp(color, Color.White, .6f)
            far < r + 12 && (far - r) / 12f < dots * .8f -> lerp(lerp(NocheClara, Noche, y / end), color, .22f)
            else -> lerp(NocheClara, Noche, (y / end + dots * .15f).coerceIn(0f, 1f))
        }.toArgb()
    }
    for (i in 0 until 40) {
        val x = (i * 61 + i * i * 7) % width
        val y = (i * 37 + i * i * 3) % (end - 18).toInt()
        if (sqrt((x - width / 2f) * (x - width / 2f) + (y - top) * (y - top)) > r + 4) pixels[y * width + x] = lerp(Noche, Color.White, .3f + i % 4 * .15f).toArgb()
    }
    val image = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    onDrawBehind { drawImage(image, dstSize = IntSize((width * px).roundToInt(), (height * px).roundToInt()), filterQuality = FilterQuality.None) }
}

private val Bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)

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
                    Box(Modifier.size(28.dp).background(Trazo, CircleShape).padding(ArtPixel).background(game.color, CircleShape), Alignment.Center) {
                        Text("${index + 1}", color = Ink, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Text(step, Modifier.padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}
