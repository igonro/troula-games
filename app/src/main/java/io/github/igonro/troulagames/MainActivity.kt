package io.github.igonro.troulagames

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = Settings(applicationContext)
        setContent {
            val dark = when (settings.theme) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            TroulaTheme(dark) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    TroulaApp(settings)
                }
            }
        }
    }
}

private const val HOME = "home"
private const val CONNECT = "connect"
private const val LOBBY = "lobby"
private const val JOIN = "join"
private const val SETTINGS = "settings"

/** La pila son nombres de pantalla. Cualquier otro valor es el nombre de un [Game]. */
@Composable
private fun TroulaApp(settings: Settings) {
    var stack by rememberSaveable { mutableStateOf(listOf(HOME)) }
    var goingBack by remember { mutableStateOf(false) }
    val savedScreens = rememberSaveableStateHolder()

    fun open(screen: String) {
        // Ignora el segundo toque si se pulsa dos veces mientras cambia la pantalla.
        if (stack.last() == screen) return
        goingBack = false
        stack = stack + screen
    }

    fun back() {
        if (stack.size == 1) return
        goingBack = true
        savedScreens.removeState(stack.last())
        stack = stack.dropLast(1)
    }

    BackHandler(enabled = stack.size > 1, onBack = ::back)

    AnimatedContent(
        targetState = stack.last(),
        transitionSpec = {
            val direction = if (goingBack) -1 else 1
            (fadeIn() + slideInHorizontally { direction * it / 8 }) togetherWith fadeOut()
        },
        label = "screen",
    ) { screen ->
        savedScreens.SaveableStateProvider(screen) {
            when (screen) {
                HOME -> HomeScreen(
                    onGame = { open(it.name) },
                    onConnect = { open(CONNECT) },
                    onSettings = { open(SETTINGS) },
                )
                CONNECT -> ConnectScreen(settings, ::back, onCreate = { open(LOBBY) }, onJoin = { open(JOIN) })
                LOBBY -> LobbyScreen(settings.playerName, ::back)
                JOIN -> JoinScreen(::back)
                SETTINGS -> SettingsScreen(settings, ::back)
                else -> GameScreen(Game.valueOf(screen), ::back, onConnect = { open(CONNECT) })
            }
        }
    }
}
