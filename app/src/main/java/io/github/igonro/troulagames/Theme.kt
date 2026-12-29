package io.github.igonro.troulagames

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

/** Color del texto y los iconos sobre los colores de los juegos, igual en tema claro y oscuro. */
val Ink = Color(0xFF1B1240)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4B2FBF),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFF2A1B66),
    onSecondaryContainer = Color.White,
    // Los botones: el principal y los demás.
    tertiary = Color(0xFFFFCB3D),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF6242C2),
    onTertiaryContainer = Color.White,
    background = Color(0xFFF5F2FC),
    onBackground = Ink,
    surface = Color(0xFFF5F2FC),
    onSurface = Ink,
    onSurfaceVariant = Color(0xFF5B5478),
    surfaceContainer = Color.White,
    surfaceContainerHighest = Color(0xFFE4DEF5),
    outline = Color(0xFF7D769A),
    outlineVariant = Color(0xFFD3CCE8),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBFA9FF),
    onPrimary = Ink,
    secondaryContainer = Color(0xFF3B2A85),
    onSecondaryContainer = Color.White,
    tertiary = Color(0xFFFFCB3D),
    onTertiary = Ink,
    tertiaryContainer = Color(0xFF5B3DB8),
    onTertiaryContainer = Color.White,
    background = Color(0xFF1B1142),
    onBackground = Color(0xFFF1EDFF),
    surface = Color(0xFF1B1142),
    onSurface = Color(0xFFF1EDFF),
    onSurfaceVariant = Color(0xFFD0C6F0),
    surfaceContainer = Color(0xFF2A1B66),
    surfaceContainerHighest = Color(0xFF3A2680),
    outline = Color(0xFF8D85AD),
    outlineVariant = Color(0xFF6E52D6),
)

val Lilita = FontFamily(Font(R.font.lilita_one))

private val TroulaTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Lilita),
        displaySmall = displaySmall.copy(fontFamily = Lilita),
        headlineMedium = headlineMedium.copy(fontFamily = Lilita),
        headlineSmall = headlineSmall.copy(fontFamily = Lilita),
        titleLarge = titleLarge.copy(fontFamily = Lilita),
        titleMedium = titleMedium.copy(letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(letterSpacing = 0.sp),
        bodyMedium = bodyMedium.copy(letterSpacing = 0.sp),
        labelLarge = labelLarge.copy(letterSpacing = 0.sp),
    )
}

@Composable
fun TroulaTheme(dark: Boolean, content: @Composable () -> Unit) {
    val colors = if (dark) DarkColors else LightColors
    CompositionLocalProvider(LocalMenuColors provides colors) { MaterialTheme(colors, typography = TroulaTypography, content = content) }
}

/** Los colores del tema elegido, también en mitad de una partida. Son los de los avisos. */
val LocalMenuColors = compositionLocalOf<ColorScheme> { DarkColors }

/** Lo que va sobre una carta se ve igual con los dos temas. */
val PaperColors = LightColors.copy(
    tertiaryContainer = Color(0xFF7A5A3A),
    background = Color(0xFFFBF6EA),
    surface = Color(0xFFFBF6EA),
    surfaceContainer = Color(0xFFF3EBD6),
    surfaceContainerHighest = Color(0xFFE8DDC2),
    onSurfaceVariant = Color(0xFF5E5646),
    outline = Color(0xFF8C8370),
    outlineVariant = Color(0xFFD9CDB0),
)

/** Los colores de las partidas: los mismos en todos los juegos y con los dos temas. */
val NightColors = DarkColors.copy(
    primary = Oro, onPrimary = Ink, tertiaryContainer = Color(0xFF5B3DB8),
    background = NocheHonda, surface = NocheHonda, surfaceContainer = Noche, surfaceContainerHighest = NocheClara,
    onBackground = Color.White, onSurface = Color.White, onSurfaceVariant = Color(0xFFDCD3F7), outline = Color(0xFF8E74E8), outlineVariant = Color(0xFF6E52D6),
)
