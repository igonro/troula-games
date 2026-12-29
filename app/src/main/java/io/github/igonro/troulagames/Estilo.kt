package io.github.igonro.troulagames

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.PaintFlagsDrawFilter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sin

/** Un píxel de los dibujos. Los fondos, los personajes y las piezas usan el mismo. */
val ArtPixel = 1.5.dp

// ——— Colores de la interfaz: la noche del Modo Esmorga ———

val Noche = Color(0xFF241552)
val NocheHonda = Color(0xFF150C33)
val NocheClara = Color(0xFF3A2680)
val NocheBorde = Color(0xFF6E52D6)
val Oro = Color(0xFFFFCB3D)
val Trazo = Color(0xFF2B2036)

// ——— Fondos ———

/** El fondo de toda la aplicación: morado noche con el tema oscuro y claro con el claro. Las partidas, siempre de noche y con [land]. */
@Composable
fun BoxScope.Fondo(night: Boolean = false, land: Boolean = night) {
    val colors = MaterialTheme.colorScheme
    Spacer(Modifier.matchParentSize().background(if (night || colors.isNight) NightSky else SolidColor(colors.background)).then(if (land) Modifier.montes() else Modifier))
}

/** Estrellas y montes muy suaves, para que no compitan con el juego. Igual en web.html. */
private fun Modifier.montes() = drawWithCache {
    val px = 2.5.dp.toPx()
    val width = ceil(size.width / px).toInt()
    val height = ceil(size.height / px).toInt()
    if (width < 2 || height < 2) return@drawWithCache onDrawBehind {}
    val pixels = IntArray(width * height)
    for (i in 0 until 46) pixels[(i * 37 + i * i * 3) % (height / 2) * width + (i * 61 + i * i * 7) % width] = (26 + i % 4 * 23 shl 24) or 0xFFFFFF
    HillTones.forEachIndexed { k, tone ->
        for (x in 0 until width) {
            val up = height * (.30f - k * .075f) + sin(x * (.035f + k * .013f) + k * 2.1f) * 9 + sin(x * .11f + k) * 2.5f
            for (y in (height - up.toInt()).coerceIn(0, height) until height) pixels[y * width + x] = tone
        }
    }
    val image = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
    onDrawBehind { drawImage(image, dstSize = IntSize((width * px).roundToInt(), (height * px).roundToInt()), filterQuality = FilterQuality.None) }
}

private val HillTones = intArrayOf(0xFF2B1A63.toInt(), 0xFF201250.toInt(), 0xFF180D3D.toInt())

val androidx.compose.material3.ColorScheme.isNight get() = background.red + background.green + background.blue < 1.5f

val NightSky = Brush.verticalGradient(listOf(NocheClara, Noche, NocheHonda))

/** El mapa de Arousa, para la tarjeta del Modo Esmorga. */
@Composable
fun MapView(modifier: Modifier) {
    val resources = LocalResources.current
    val image = remember { arousa ?: resources.openRawResource(R.raw.mapa_arousa).use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = 2 })!! }.asImageBitmap().also { arousa = it } }
    Spacer(
        modifier.drawBehind {
            val height = (size.height / size.width * image.width).roundToInt().coerceAtMost(image.height)
            drawImage(image, IntOffset(0, (image.height * .16f).roundToInt()), IntSize(image.width, height), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.Low)
        },
    )
}

private var arousa: ImageBitmap? = null

/** Sombra dura hacia abajo, como la de los personajes, en vez de una difuminada. */
fun Modifier.shadow(elevation: Dp, shape: Shape = RectangleShape): Modifier = drawBehind {
    val drop = elevation.toPx().coerceIn(ArtPixel.toPx() * 2, ArtPixel.toPx() * 4)
    translate(0f, drop) { drawOutline(shape.createOutline(size, layoutDirection, this), Color(0x80150C33)) }
}

// ——— Dibujos a píxeles ———

/** Pinta un dibujo pequeño, sin suavizar y con contorno, y lo amplía. Así cualquier dibujo hecho con trazos parece de los mapas. */
class Lienzo {
    private var bitmap: Bitmap? = null
    private var pixels = IntArray(0)
    private val scope = CanvasDrawScope()

    fun draw(target: DrawScope, outline: Boolean, onDraw: DrawScope.() -> Unit) = with(target) {
        val art = ArtPixel.toPx()
        val width = ceil(size.width / art).toInt() + 2
        val height = ceil(size.height / art).toInt() + 2
        if (width <= 2 || height <= 2) return@with
        val sheet = bitmap?.takeIf { it.width == width && it.height == height } ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            bitmap = it
            pixels = IntArray(width * height)
        }
        sheet.eraseColor(0)
        val native = android.graphics.Canvas(sheet)
        native.drawFilter = PaintFlagsDrawFilter(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG, 0)
        native.translate(1f, 1f)
        native.scale(1 / art, 1 / art)
        scope.draw(this, layoutDirection, Canvas(native), size, onDraw)
        crisp(sheet, pixels, outline)
        drawImage(sheet.asImageBitmap(), dstOffset = IntOffset(-art.roundToInt(), -art.roundToInt()), dstSize = IntSize((width * art).roundToInt(), (height * art).roundToInt()), filterQuality = FilterQuality.None)
    }
}

/** Quita los bordes medio transparentes y, con [outline], rodea el dibujo con el trazo oscuro de los personajes. */
private fun crisp(sheet: Bitmap, pixels: IntArray, outline: Boolean) {
    val width = sheet.width
    val height = sheet.height
    sheet.getPixels(pixels, 0, width, 0, 0, width, height)
    for (i in pixels.indices) {
        val alpha = pixels[i] ushr 24
        pixels[i] = if (alpha >= 150) pixels[i] or (0xFF shl 24) else if (alpha < 20) 0 else pixels[i]
    }
    if (outline) {
        val solid = BooleanArray(pixels.size) { pixels[it] ushr 24 == 0xFF }
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            if (solid[i]) continue
            if (x > 0 && solid[i - 1] || x < width - 1 && solid[i + 1] || y > 0 && solid[i - width] || y < height - 1 && solid[i + width]) pixels[i] = 0xFF2B2036.toInt()
        }
    }
    sheet.setPixels(pixels, 0, width, 0, 0, width, height)
}

/** Un dibujo hecho con trazos que sale a píxeles, como los de los mapas. */
@Composable
fun PixelCanvas(modifier: Modifier, onDraw: DrawScope.() -> Unit) {
    val sheet = remember { Lienzo() }
    Spacer(modifier.drawBehind { sheet.draw(this, true, onDraw) })
}

private val glyphs = mutableMapOf<Pair<String, Int>, ImageBitmap>()

/** Un emoji del sistema, a píxeles y con contorno. Para los que no tienen un dibujo nuestro. */
fun pixelEmoji(emoji: String, side: Int): ImageBitmap = glyphs.getOrPut(emoji to side) {
    val sheet = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    // Primero en grande y luego reducido por zonas: a tamaño pequeño el sistema lo emborrona.
    val zoom = 6
    val large = Bitmap.createBitmap(side * zoom, side * zoom, Bitmap.Config.ARGB_8888)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = (side - 2) * zoom * .84f; textAlign = Paint.Align.CENTER }
    val metrics = paint.fontMetrics
    android.graphics.Canvas(large).drawText(emoji, side * zoom / 2f, side * zoom / 2f - (metrics.ascent + metrics.descent) / 2, paint)
    val source = IntArray(large.width * large.height)
    large.getPixels(source, 0, large.width, 0, 0, large.width, large.height)
    val pixels = IntArray(side * side)
    for (y in 0 until side) for (x in 0 until side) {
        var a = 0; var r = 0; var g = 0; var b = 0
        for (j in 0 until zoom) for (i in 0 until zoom) {
            val c = source[(y * zoom + j) * large.width + x * zoom + i]
            val alpha = c ushr 24
            a += alpha; r += (c shr 16 and 255) * alpha; g += (c shr 8 and 255) * alpha; b += (c and 255) * alpha
        }
        if (a > 255 * zoom * zoom * .45f) {
            // Pocos tonos, como en el resto de dibujos.
            fun tone(sum: Int) = ((sum / a) / 28f).roundToInt().times(28).coerceIn(0, 255)
            pixels[y * side + x] = 0xFF shl 24 or (tone(r) shl 16) or (tone(g) shl 8) or tone(b)
        }
    }
    sheet.setPixels(pixels, 0, side, 0, 0, side, side)
    crisp(sheet, pixels, true)
    sheet.asImageBitmap()
}

/** Un emoji del sistema a píxeles, del tamaño de [modifier]. */
@Composable
fun PixelEmoji(text: String, modifier: Modifier) = Spacer(
    modifier.clearAndSetSemantics {}.drawBehind {
        val image = pixelEmoji(text, (size.minDimension / ArtPixel.toPx()).roundToInt().coerceIn(12, 32))
        val wide = size.minDimension.roundToInt()
        drawImage(image, dstOffset = IntOffset(((size.width - wide) / 2).roundToInt(), ((size.height - wide) / 2).roundToInt()), dstSize = IntSize(wide, wide), filterQuality = FilterQuality.None)
    },
)

// ——— Textos ———

/** Sobre el fondo, los títulos claros llevan una sombra dura, como los carteles de los mapas. */
val LocalOnScene = compositionLocalOf { false }

@Composable
private fun TextStyle.onScene(color: Color): TextStyle {
    if (fontFamily != Lilita || !LocalOnScene.current) return this
    val ink = color.takeIf { it != Color.Unspecified } ?: this.color.takeIf { it != Color.Unspecified } ?: LocalContentColor.current
    return if (ink.red + ink.green + ink.blue > 1.8f) copy(shadow = Shadow(Color(0xE6150C33), Offset(0f, 5f), .1f)) else this
}

@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    autoSize: TextAutoSize? = null,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    style: TextStyle = LocalTextStyle.current,
) = androidx.compose.material3.Text(text, modifier, color, autoSize, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration, textAlign, lineHeight, overflow, softWrap, maxLines, minLines, null, style.onScene(color))

@Composable
fun Text(text: AnnotatedString, modifier: Modifier = Modifier, color: Color = Color.Unspecified, textAlign: TextAlign? = null, style: TextStyle = LocalTextStyle.current) =
    androidx.compose.material3.Text(text, modifier, color, textAlign = textAlign, style = style.onScene(color))

// ——— Paneles, avisos y controles ———

private val CantoClaro = Color(0xFFCFC6EA)

/** El cuadro de siempre: morado noche, borde claro y canto grueso, como los botones. Lo claro lleva un canto lila y no casi negro. */
@Composable
fun Modifier.cartel(face: Color = Noche, corner: Dp = 18.dp, edge: Dp = 5.dp, rim: Color = lerp(face, NocheBorde, .55f), side: Color = if (face.luminance() > .7f) CantoClaro else lerp(face, NocheHonda, .75f)): Modifier {
    return drawBehind {
        val round = CornerRadius(corner.toPx())
        val low = edge.toPx()
        val line = 2.dp.toPx()
        drawRoundRect(side, Offset.Zero, size, round)
        drawRoundRect(rim, Offset.Zero, Size(size.width, size.height - low), round)
        drawRoundRect(face, Offset(line, line), Size(size.width - line * 2, size.height - low - line * 2), CornerRadius((corner - 2.dp).toPx()))
    }.padding(bottom = edge)
}

/** El borde que le va a cada color. */
@Composable
private fun rimOf(face: Color) = if (face.red * .3f + face.green * .59f + face.blue * .11f < .3f) lerp(face, NocheBorde, .6f) else lerp(face, Color.White, .4f)

/** Los cuadros con [CardShape] son carteles, y los que se tocan tienen canto de botón. */
@Composable
fun Surface(modifier: Modifier = Modifier, shape: Shape = RectangleShape, color: Color = MaterialTheme.colorScheme.surface, contentColor: Color = androidx.compose.material3.contentColorFor(color), border: BorderStroke? = null, content: @Composable () -> Unit) {
    if (shape !== CardShape || color.alpha < .3f) return androidx.compose.material3.Surface(modifier, shape, color, contentColor, border = border, content = content)
    Box(modifier.cartel(color, rim = rimOf(color), edge = 3.dp), propagateMinConstraints = true) { CompositionLocalProvider(LocalContentColor provides contentColor, LocalOnScene provides false, content = content) }
}

@Composable
fun Surface(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Shape = RectangleShape, color: Color = MaterialTheme.colorScheme.surface, contentColor: Color = androidx.compose.material3.contentColorFor(color), border: BorderStroke? = null, content: @Composable () -> Unit) {
    if (shape !== CardShape || color.alpha < .3f) return androidx.compose.material3.Surface(onClick, modifier, enabled, shape, color, contentColor, border = border, content = content)
    Box(modifier.clickable(enabled, role = Role.Button, onClick = onClick).cartel(color, rim = rimOf(color)), propagateMinConstraints = true) { CompositionLocalProvider(LocalContentColor provides contentColor, LocalOnScene provides false, content = content) }
}

@Composable
fun RadioButton(selected: Boolean, onClick: (() -> Unit)?, modifier: Modifier = Modifier) = Box(
    modifier.size(24.dp).cartel(NocheHonda, 12.dp, 0.dp, if (selected) Oro else NocheBorde), Alignment.Center,
) { if (selected) Box(Modifier.size(12.dp).background(Oro, CircleShape)) }

/** Si un botón de texto está en un aviso, y si es el principal. */
private val LocalDialogButton = compositionLocalOf { "" }

@Composable
fun AlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    properties: DialogProperties = DialogProperties(),
    host: String = "",
) = Dialog(onDismissRequest, properties) {
    val shown = host
    CompositionLocalProvider(LocalOnScene provides false) {
        val colors = LocalMenuColors.current
        MaterialTheme(colors, typography = MaterialTheme.typography) {
            CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
                Column(modifier.widthIn(max = 420.dp).fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    // Quien lo cuenta asoma por encima del cartel.
                    if (shown.isNotEmpty()) PixelIcon(shown, 84.dp, Modifier.offset(y = 9.dp))
                    Column(Modifier.weight(1f, fill = false).fillMaxWidth().cartel(colors.surfaceContainer, 22.dp, 7.dp, colors.outlineVariant).padding(18.dp, 16.dp), Arrangement.spacedBy(12.dp)) {
                        if (title != null) CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.headlineMedium.copy(fontSize = 24.sp, lineHeight = 28.sp, textAlign = TextAlign.Center), LocalContentColor provides if (colors.isNight) Oro else colors.primary) {
                            Box(Modifier.fillMaxWidth().semantics { heading() }, Alignment.Center) { title() }
                        }
                        if (text != null) CompositionLocalProvider(LocalTextStyle provides MaterialTheme.typography.bodyLarge) {
                            Box(Modifier.weight(1f, fill = false).fillMaxWidth()) { text() }
                        }
                        Row(Modifier.fillMaxWidth().padding(top = 2.dp), Arrangement.spacedBy(10.dp)) {
                            if (dismissButton != null) Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { CompositionLocalProvider(LocalDialogButton provides "other") { dismissButton() } }
                            Row(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) { CompositionLocalProvider(LocalDialogButton provides "main") { confirmButton() } }
                        }
                    }
                }
            }
        }
    }
}

/** Un botón de texto. En un aviso es un botón grueso; fuera, uno fino con su canto. */
@Composable
fun TextButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Any? = null, colors: Any? = null, contentPadding: PaddingValues? = null, danger: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val place = LocalDialogButton.current
    val style = ButtonStyle.copy(fontSize = if (place.isEmpty()) 15.sp else 17.sp, textAlign = TextAlign.Center)
    val face = if (danger) RivalColor else if (place == "main") MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.tertiaryContainer
    val ink = if (danger) Color.White else if (place == "main") Ink else MaterialTheme.colorScheme.onTertiaryContainer
    if (place.isEmpty()) return SmallButton(onClick, modifier, enabled, face, ink) { CompositionLocalProvider(LocalTextStyle provides style) { content() } }
    ThickButton(onClick, modifier.fillMaxWidth(), enabled, face, ink, PaddingValues(8.dp, 7.dp)) { CompositionLocalProvider(LocalTextStyle provides style) { content() } }
}

/** La versión baja del botón grueso, para lo que no es lo principal. */
@Composable
fun SmallButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, face: Color = MaterialTheme.colorScheme.tertiaryContainer, ink: Color = Color.White, content: @Composable RowScope.() -> Unit) = Row(
    modifier.alpha(if (enabled) 1f else .45f).clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Button, onClick = onClick)
        .padding(vertical = 4.dp).cartel(face, 13.dp, 4.dp, lerp(face, Color.White, .3f)).defaultMinSize(36.dp, 34.dp).padding(horizontal = 12.dp, vertical = 5.dp),
    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) { CompositionLocalProvider(LocalContentColor provides ink, LocalOnScene provides false) { content() } }

@Composable
fun FilledTonalButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, shape: Any? = null, contentPadding: PaddingValues? = null, content: @Composable RowScope.() -> Unit) =
    SmallButton(onClick, modifier, enabled) { CompositionLocalProvider(LocalTextStyle provides ButtonStyle.copy(fontSize = 15.sp)) { content() } }

@Composable
fun FilledTonalIconButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit) =
    SmallButton(onClick, modifier.defaultMinSize(46.dp, 46.dp), enabled) { content() }

@Composable
fun FilterChip(selected: Boolean, onClick: () -> Unit, label: @Composable () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, leadingIcon: (@Composable () -> Unit)? = null) = Row(
    modifier.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = selected }.clickable(remember { MutableInteractionSource() }, null, enabled, role = Role.Checkbox, onClick = onClick).padding(vertical = 4.dp)
        .cartel(if (selected) Oro else MaterialTheme.colorScheme.surfaceContainerHighest, 12.dp, 3.5.dp, if (selected) Color(0xFFFFE79A) else MaterialTheme.colorScheme.outlineVariant).defaultMinSize(40.dp, 32.dp).padding(horizontal = 12.dp, vertical = 4.dp),
    Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
) {
    CompositionLocalProvider(LocalContentColor provides if (selected) Ink else MaterialTheme.colorScheme.onSurface, LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium), LocalOnScene provides false) {
        leadingIcon?.invoke()
        label()
    }
}

@Composable
fun Switch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) = Box(
    modifier.size(56.dp, 32.dp).cartel(if (checked) Color(0xFFD9AE45) else NocheHonda, 12.dp, 0.dp, if (checked) Color(0xFFF3D98A) else NocheBorde)
        .then(if (onCheckedChange != null) Modifier.clickable(role = Role.Switch) { onCheckedChange(!checked) } else Modifier).padding(4.dp),
    if (checked) Alignment.CenterEnd else Alignment.CenterStart,
) { if (checked) Box(Modifier.size(24.dp).cartel(Color(0xFFFFF6D2), 8.dp, 3.dp, Color.White, Color(0xFF8A6D30))) else Box(Modifier.size(24.dp).cartel(Color(0xFFB6AED3), 8.dp, 3.dp, Color.White)) }

@Composable
fun LinearProgressIndicator(progress: () -> Float, modifier: Modifier = Modifier, color: Color = Oro, trackColor: Color = Color.Unspecified, drawStopIndicator: Any? = null) = Box(
    modifier.requiredHeight(16.dp).background(Trazo, RoundedCornerShape(6.dp)).padding(ArtPixel * 2).background(NocheHonda, RoundedCornerShape(3.dp)),
) {
    val face = if (color == MaterialTheme.colorScheme.error) Color(0xFFFF6B5E) else if (color == MaterialTheme.colorScheme.primary) Oro else color
    // Dos tonos, como las barras de vida de siempre.
    Box(Modifier.fillMaxWidth(progress().coerceIn(.02f, 1f)).fillMaxHeight().background(Brush.verticalGradient(0f to lerp(face, Color.White, .45f), .4f to lerp(face, Color.White, .45f), .401f to face, 1f to face), RoundedCornerShape(3.dp)))
}

@Composable
fun CircularProgressIndicator(modifier: Modifier = Modifier, color: Color = Color.Unspecified, strokeWidth: Dp = 0.dp) = PixelIcon("ui.dado", 40.dp, modifier)

@Composable
fun OutlinedTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    textStyle: TextStyle = LocalTextStyle.current,
    label: (@Composable () -> Unit)? = null,
    placeholder: (@Composable () -> Unit)? = null,
    prefix: (@Composable () -> Unit)? = null,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    supportingText: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    minLines: Int = 1,
    shape: Shape? = null,
) = CompositionLocalProvider(LocalOnScene provides false) {
    val scheme = MaterialTheme.colorScheme
    val light = !scheme.isNight
    val face = if (light) Color.White else NocheHonda
    val accent = if (light) scheme.primary else Oro
    val touches = remember { MutableInteractionSource() }
    val focused by touches.collectIsFocusedAsState()
    val edge = if (isError) scheme.error else if (focused) accent else if (light) scheme.outline else NocheBorde
    BasicTextField(
        value, onValueChange, modifier.semantics(mergeDescendants = true) {}.defaultMinSize(minWidth = 120.dp, minHeight = 58.dp), enabled, readOnly, textStyle.copy(color = scheme.onSurface),
        keyboardOptions, keyboardActions, singleLine, maxLines, minLines, interactionSource = touches, cursorBrush = SolidColor(accent),
    ) { inner ->
        // El nombre va dentro de la caja: sobre el borde se veía recortado su hueco.
        TextFieldDefaults.DecorationBox(
            value, inner, enabled, singleLine, androidx.compose.ui.text.input.VisualTransformation.None, touches, isError, label, placeholder, leadingIcon, trailingIcon, prefix, null, supportingText,
            colors = TextFieldDefaults.colors(focusedLabelColor = accent, unfocusedLabelColor = scheme.onSurfaceVariant),
        ) { Box(Modifier.background(if (light) Color.White else NocheHonda, FieldShape).border(if (focused) 2.dp else 1.5.dp, edge, FieldShape)) }
    }
}

private val FieldShape = RoundedCornerShape(14.dp)
