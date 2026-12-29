package io.github.igonro.troulagames

import androidx.activity.compose.LocalActivity
import androidx.annotation.DrawableRes
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.core.view.WindowCompat

/** El dibujo de un juego, con sus propios colores. */
@Composable
fun GameIcon(@DrawableRes icon: Int, modifier: Modifier) = Icon(painterResource(icon), null, modifier, Color.Unspecified)

/** El fondo es oscuro en los dos temas, así que la hora y la batería van en blanco. */
@Composable
fun LightStatusIcons() {
    val window = LocalActivity.current?.window ?: return
    DisposableEffect(window) {
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        val before = bars.isAppearanceLightStatusBars
        bars.isAppearanceLightStatusBars = false
        onDispose { bars.isAppearanceLightStatusBars = before }
    }
}
