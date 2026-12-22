package io.github.igonro.troulagames

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

/** Color del texto y los iconos sobre los colores de los juegos, igual en tema claro y oscuro. */
val Ink = Color(0xFF1B1240)

private val LightColors = lightColorScheme(
    primary = Color(0xFF4B2FBF),
    onPrimary = Color.White,
    secondaryContainer = Color(0xFF2A1B66),
    onSecondaryContainer = Color.White,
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
    background = Color(0xFF130E29),
    onBackground = Color(0xFFF1EDFF),
    surface = Color(0xFF130E29),
    onSurface = Color(0xFFF1EDFF),
    onSurfaceVariant = Color(0xFFB6AED3),
    surfaceContainer = Color(0xFF211A40),
    surfaceContainerHighest = Color(0xFF332A5C),
    outline = Color(0xFF8D85AD),
    outlineVariant = Color(0xFF3F3667),
)

private val Lilita = FontFamily(Font(R.font.lilita_one))

private val TroulaTypography = Typography().run {
    copy(
        displayLarge = displayLarge.copy(fontFamily = Lilita),
        displaySmall = displaySmall.copy(fontFamily = Lilita),
        headlineMedium = headlineMedium.copy(fontFamily = Lilita),
        titleLarge = titleLarge.copy(fontFamily = Lilita),
    )
}

@Composable
fun TroulaTheme(dark: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = TroulaTypography,
        content = content,
    )
}
