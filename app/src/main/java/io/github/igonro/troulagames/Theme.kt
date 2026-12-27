package io.github.igonro.troulagames

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily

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

val Lilita = FontFamily(Font(R.font.lilita_one))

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

/** Lo que va sobre papel, como las cartas o el manual de Houston, se ve igual con los dos temas. */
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

/** Fondo de la mesa de un juego: un tapete, un cuadro de mandos, una hoja o el mar. Es igual con los dos temas. */
class Look(val colors: ColorScheme, val backdrop: Brush, val dark: Boolean = true)

private fun onTable(background: Color, soft: Color) = DarkColors.copy(
    primary = Color(0xFFFFD36B),
    onPrimary = Ink,
    tertiaryContainer = lerp(background, Color.White, 0.2f),
    background = background,
    surface = background,
    surfaceContainer = Color(0x47000000),
    surfaceContainerHighest = Color(0x2EFFFFFF),
    onBackground = Color(0xFFF7FBF8),
    onSurface = Color(0xFFF7FBF8),
    onSurfaceVariant = soft,
    outline = Color(0xA6FFFFFF),
    outlineVariant = Color(0x40FFFFFF),
)

/** La mesa de cada juego, para que ninguna de sus pantallas, ni la del final, se quede en blanco. */
fun gameLook(game: Game) = when (game) {
    Game.TOCADO, Game.ABORDAJE -> "sea"
    Game.BINGO -> "hall"
    Game.BOMBA -> "danger"
    Game.CATEGORIAS -> "paper"
    Game.CARRERA, Game.REBANO -> "meadow"
    Game.ALDEA, Game.MALETA, Game.ESMORGA -> "night"
    Game.ORDEN -> "slate"
    Game.HOUSTON, Game.CAOS -> "console"
    Game.DADOS, Game.SUELTALA, Game.DETECTIVE, Game.DIBUJA, Game.TELEFONO, Game.ARTISTA -> "wood"
    Game.TORNEO, Game.MINIS, Game.RULETA, Game.ROSCO, Game.CUANTO, Game.DIEZ, Game.PREGUNTAS, Game.GATILLO, Game.FRENTE, Game.PREFIERES, Game.SINTONIA -> "show"
    else -> if (game.style == Style.MINI) "console" else "felt"
}

fun lookOf(name: String): Look? = when (name) {
    "felt" -> Look(onTable(Color(0xFF1C5A3F), Color(0xFFCFE6D9)), Brush.radialGradient(listOf(Color(0xFF2F7F59), Color(0xFF1C5A3F), Color(0xFF123D2B)), radius = 1600f))
    "sea" -> Look(onTable(Color(0xFF184A73), Color(0xFFCADDF0)), Brush.verticalGradient(listOf(Color(0xFF1D5A8A), Color(0xFF0F2E4D))))
    "console" -> Look(
        DarkColors.copy(
            primary = Color(0xFF7FD4FF), onPrimary = Ink, tertiaryContainer = Color(0xFF4A5563), background = Color(0xFF1B1F25), surface = Color(0xFF1B1F25),
            surfaceContainer = Color(0xFF2A3038), surfaceContainerHighest = Color(0xFF3A414C), onBackground = Color(0xFFEDF2F7),
            onSurface = Color(0xFFEDF2F7), onSurfaceVariant = Color(0xFFB8C2CF), outline = Color(0xFF7C8796), outlineVariant = Color(0xFF3E4652),
        ),
        Brush.verticalGradient(listOf(Color(0xFF242A32), Color(0xFF14181D))),
    )
    "show" -> Look(onTable(Color(0xFF24104F), Color(0xFFD9CCF5)), Brush.radialGradient(listOf(Color(0xFF4F2D96), Color(0xFF24104F), Color(0xFF12082A)), center = Offset(540f, 300f), radius = 1700f))
    "night" -> Look(onTable(Color(0xFF16204A), Color(0xFFC8D2F0)), Brush.verticalGradient(listOf(Color(0xFF26346B), Color(0xFF0B1020))))
    "meadow" -> Look(onTable(Color(0xFF2F6B3A), Color(0xFFD5ECD0)), Brush.verticalGradient(listOf(Color(0xFF4C9A4E), Color(0xFF24572E))))
    // Mesa de madera con sus tablones.
    "wood" -> Look(
        onTable(Color(0xFF53331D), Color(0xFFEBD9C6)),
        Brush.verticalGradient(0f to Color(0xFF3A2212), 0.012f to Color(0xFF3A2212), 0.02f to Color(0xFF6B452A), 0.5f to Color(0xFF5C3A22), 1f to Color(0xFF65412A), endY = 420f, tileMode = TileMode.Repeated),
    )
    "hall" -> Look(onTable(Color(0xFF5E1230), Color(0xFFF3CFDB)), Brush.radialGradient(listOf(Color(0xFF9C2450), Color(0xFF5E1230), Color(0xFF35081A)), center = Offset(540f, 200f), radius = 1700f))
    "slate" -> Look(onTable(Color(0xFF26413A), Color(0xFFC9DDD5)), Brush.radialGradient(listOf(Color(0xFF335A4F), Color(0xFF26413A), Color(0xFF1A2E29)), radius = 1500f))
    "danger" -> Look(onTable(Color(0xFF4A1216), Color(0xFFF4CDC8)), Brush.radialGradient(listOf(Color(0xFF7E2320), Color(0xFF3B0E12), Color(0xFF1B0709)), radius = 1500f))
    "paper" -> Look(PaperColors, Brush.verticalGradient(listOf(Color(0xFFFBF6EA), Color(0xFFF4ECD8))), dark = false)
    else -> null
}

/** Pinta [content] con los colores de [look], o con los de siempre. */
@Composable
fun OnLook(look: Look?, content: @Composable () -> Unit) {
    if (look == null) return content()
    MaterialTheme(look.colors, typography = MaterialTheme.typography) {
        CompositionLocalProvider(LocalContentColor provides look.colors.onSurface, content = content)
    }
}
