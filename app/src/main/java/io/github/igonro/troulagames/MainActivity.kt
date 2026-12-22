package io.github.igonro.troulagames

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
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
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory

class MainActivity : ComponentActivity() {
    private val party: Party by viewModels { viewModelFactory { initializer { Party(application) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        // El estado de las partidas no sirve si la app se ha actualizado mientras tanto.
        super.onCreate(savedInstanceState?.takeIf { it.getInt(STATE_VERSION) == BuildConfig.VERSION_CODE })
        enableEdgeToEdge()
        val settings = party.settings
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
                    TroulaApp(party)
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_VERSION, BuildConfig.VERSION_CODE)
    }
}

private const val STATE_VERSION = "state_version"

private const val HOME = "home"
private const val CONNECT = "connect"
private const val ROOM = "room"
private const val JOIN = "join"
private const val SETTINGS = "settings"
private const val PLAY = "play:"

/** La pila son nombres de pantalla. Los demás valores son el nombre de un [Game], con [PLAY] delante si es la partida. */
@Composable
private fun TroulaApp(party: Party) {
    val settings = party.settings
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
                CONNECT -> ConnectScreen(
                    settings,
                    ::back,
                    onCreate = {
                        party.createRoom()
                        open(ROOM)
                    },
                    onJoin = { open(JOIN) },
                )
                JOIN -> JoinScreen(::back) { address ->
                    party.joinRoom(address)
                    open(ROOM)
                }
                ROOM -> RoomScreen(party, ::back)
                SETTINGS -> SettingsScreen(settings, ::back)
                else -> if (screen.startsWith(PLAY)) {
                    PlayGame(Game.valueOf(screen.removePrefix(PLAY)), party, ::back)
                } else {
                    val game = Game.valueOf(screen)
                    GameScreen(game, ::back, onPlay = { open(PLAY + screen) }, onConnect = {
                        // La sala se abrirá con este juego ya elegido.
                        party.roomOptions = party.roomOptions.choose(game)
                        open(CONNECT)
                    })
                }
            }
        }
    }
}

@Composable
private fun PlayGame(game: Game, party: Party, onExit: () -> Unit) {
    when (game) {
        Game.ESMORGA -> EsmorgaGame(party, onExit)
        Game.PALABRAS -> PalabrasGame(party, onExit)
        Game.IMPOSTOR -> ImpostorGame(party, onExit)
        Game.RONDAS -> RondasGame(party, onExit)
        Game.FRENTE -> FrenteGame(party, onExit)
        Game.SINTONIA -> SintoniaGame(party, onExit)
        Game.BOMBA -> BombaGame(party, onExit)
        Game.ARTISTA -> ArtistaGame(party, onExit)
        Game.PREGUNTAS -> PreguntasGame(party, onExit)
        Game.PISTA -> PistaGame(party, onExit)
        Game.ALDEA -> AldeaGame(party, onExit)
        Game.CODIGO -> CodigoGame(party, onExit)
        Game.DIBUJA -> DibujaGame(party, onExit)
        Game.PREFIERES -> PrefieresGame(party, onExit)
        else -> error("$game todavía no se puede jugar")
    }
}
