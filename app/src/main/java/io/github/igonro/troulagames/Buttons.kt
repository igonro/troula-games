package io.github.igonro.troulagames

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Lo que en los textos se escribe con un emoji y se ve con uno de nuestros dibujos de píxeles. */
val PixelIcons = mapOf(
    "⭐" to "ui.estrella", "💰" to "ui.moneda", "👑" to "ui.corona", "🎲" to "ui.dado", "🎡" to "ui.ruleta", "🏁" to "ui.meta", "🔎" to "ui.lupa", "🏃" to "ui.marcha", "🎒" to "ui.mochila",
    // Las castañas, las vieiras y los objetos del Modo Esmorga.
    "🌰" to "ui.castana", "🐚" to "ui.vieira", "🥃" to "map.objeto.licorcafe", "🦯" to "map.objeto.bordon", "🐄" to "map.objeto.ganadero", "🕊️" to "map.objeto.gaivota",
    "🌾" to "map.objeto.toxo", "🧄" to "map.objeto.allos", "🚜" to "map.objeto.tractor", "🌶️" to "map.objeto.pementos",
)

/** Colores de los botones según lo que hacen. Los demás llevan el de la mesa. */
val MoveColor = Color(0xFF2F62D6)
val RivalColor = Color(0xFFC93B47)
val AddColor = Color(0xFF26805D)
private val EdgeInk = Color(0xFF1B1240)

val ButtonStyle = TextStyle(fontFamily = Lilita, fontSize = 18.sp, lineHeight = 1.15.em)

private val EDGE = 6.dp
private val CORNER = 16.dp

/** Botón grueso que se hunde al pulsarlo. Todo lo que lleva dentro es de color [ink]. */
@Composable
fun ThickButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    face: Color = MaterialTheme.colorScheme.tertiaryContainer,
    ink: Color = if (face == MaterialTheme.colorScheme.tertiary) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.onTertiaryContainer,
    padding: PaddingValues = PaddingValues(14.dp, 7.dp),
    arrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    content: @Composable RowScope.() -> Unit,
) {
    val shown = if (enabled) face else lerp(face, Color(0xFF3A3358), .72f)
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val sunk by animateDpAsState(if (pressed || !enabled) EDGE - 2.dp else 0.dp, tween(70), label = "sunk")
    Row(
        modifier
            .clickable(touches, null, enabled, role = Role.Button, onClick = onClick)
            .drawBehind {
                val corner = CornerRadius(CORNER.toPx())
                val top = sunk.toPx()
                val height = size.height - EDGE.toPx()
                val shine = 2.5.dp.toPx()
                drawRoundRect(lerp(shown, EdgeInk, 0.5f), Offset(0f, top), Size(size.width, size.height - top), corner)
                drawRoundRect(lerp(shown, Color.White, 0.3f), Offset(0f, top), Size(size.width, height), corner)
                drawRoundRect(shown, Offset(0f, top + shine), Size(size.width, height - shine), corner)
            }
            .offset { IntOffset(0, sunk.roundToPx()) }
            .defaultMinSize(minHeight = 54.dp)
            .padding(bottom = EDGE)
            .padding(padding),
        arrangement,
        Alignment.CenterVertically,
    ) { CompositionLocalProvider(LocalContentColor provides if (enabled) ink else Color(0x99FFFFFF), LocalOnScene provides false) { content() } }
}

/** El botón principal de la pantalla. [icon] es uno de los dibujos «ui». */
@Composable
fun BigButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, icon: String = "") =
    ThickButton(onClick, modifier.fillMaxWidth(), enabled, MaterialTheme.colorScheme.tertiary) { Label(text, icon) }

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    textDecoration: TextDecoration? = null,
    icon: String = "",
    color: Color = MaterialTheme.colorScheme.tertiaryContainer,
) = ThickButton(onClick, modifier.fillMaxWidth(), enabled, color, if (color == MaterialTheme.colorScheme.tertiaryContainer) MaterialTheme.colorScheme.onTertiaryContainer else Color.White) {
    Label(text, icon, textDecoration)
}

@Composable
private fun RowScope.Label(text: String, icon: String, textDecoration: TextDecoration? = null) {
    if (icon.isNotEmpty()) PixelIcon("ui.$icon", 26.dp)
    PixelText(text, Modifier.weight(1f, fill = false), textAlign = TextAlign.Center, textDecoration = textDecoration, style = ButtonStyle)
}

/** Un camino, un objeto… con su dibujo, qué es y lo que cuesta. [ends] son los dibujos de las casillas en las que se puede caer. */
@Composable
fun OfferButton(icon: String, title: String, help: String, price: String, onClick: () -> Unit, enabled: Boolean, color: Color = MaterialTheme.colorScheme.tertiaryContainer, ends: List<String> = emptyList()) =
    ThickButton(onClick, Modifier.fillMaxWidth(), enabled, color, Color.White, PaddingValues(12.dp, 6.dp), Arrangement.spacedBy(10.dp)) {
        if (icon.isNotEmpty()) PixelIcon(PixelIcons[icon] ?: icon, 34.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = ButtonStyle)
            if (help.isNotEmpty()) PixelText(help, style = MaterialTheme.typography.bodySmall)
            // Si son muchas, encogen.
            if (ends.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                ends.forEachIndexed { i, tile ->
                    if (i > 0) Text(stringResource(R.string.esmorga_or), style = MaterialTheme.typography.bodySmall)
                    PixelIcon(tile, 28.dp, Modifier.weight(1f, fill = false).background(Color(0xFFFFCB3D), RoundedCornerShape(5.dp)).padding(2.dp))
                }
            }
        }
        PixelText(price, style = ButtonStyle)
    }

/** Un dibujo de píxeles por su nombre en dibujos.txt. No se lee en voz alta: lo dice el texto que lo acompaña. */
@Composable
fun PixelIcon(name: String, size: Dp, modifier: Modifier = Modifier) =
    Image(rememberSprites().drawing(name), null, modifier.size(size), contentScale = ContentScale.Fit, filterQuality = FilterQuality.None)

/** Un texto en el que los emojis de [PixelIcons] se ven con nuestros dibujos. */
@Composable
fun PixelText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    lineHeight: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    textDecoration: TextDecoration? = null,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = LocalTextStyle.current,
) {
    val used = PixelIcons.keys.filter { it in text }
    if (used.isEmpty()) return Text(text, modifier, color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, textAlign = textAlign, textDecoration = textDecoration, softWrap = softWrap, maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = style)
    val shown = buildAnnotatedString {
        var at = 0
        while (at < text.length) {
            val icon = used.find { text.startsWith(it, at) }
            if (icon == null) append(text[at++]) else {
                appendInlineContent(icon, icon)
                at += icon.length
            }
        }
    }
    val icons = used.associateWith { icon ->
        InlineTextContent(Placeholder(1.2.em, 1.1.em, PlaceholderVerticalAlign.TextCenter)) { PixelIcon(PixelIcons.getValue(icon), 100.dp, Modifier.fillMaxSize()) }
    }
    androidx.compose.material3.Text(shown, modifier, color, fontSize = fontSize, lineHeight = lineHeight, fontWeight = fontWeight, textAlign = textAlign, textDecoration = textDecoration, softWrap = softWrap, maxLines = maxLines, overflow = TextOverflow.Ellipsis, inlineContent = icons, style = style)
}
