package io.github.igonro.troulagames

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val party: Party by viewModels { viewModelFactory { initializer { Party(application) } } }

    override fun onCreate(savedInstanceState: Bundle?) {
        // El estado de las partidas no sirve si la app se ha actualizado mientras tanto.
        super.onCreate(savedInstanceState?.takeIf { it.getInt(STATE_VERSION) == BuildConfig.VERSION_CODE })
        enableEdgeToEdge()
        // Al recrear la pantalla, la invitación ya se ha atendido.
        if (savedInstanceState == null) openInvitation(intent)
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
            // Se mira cada vez que se vuelve a la app, por si se han quitado las animaciones en los ajustes de Android.
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            var reduced by remember { mutableStateOf(reducedMotion(this)) }
            LaunchedEffect(lifecycle) { lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { reduced = reducedMotion(this@MainActivity) } }
            TroulaTheme(dark) {
                val density = LocalDensity.current
                val scaled = Density(density.density * settings.scale / 100, density.fontScale)
                LaunchedEffect(settings.sound) { if (!settings.sound) party.effects.silence() }
                CompositionLocalProvider(LocalSettings provides settings, LocalReducedMotion provides reduced, LocalQuality provides settings.quality, LocalDensity provides scaled) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        TroulaApp(party)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openInvitation(intent)
    }

    private fun openInvitation(intent: Intent) {
        // Al volver desde la lista de aplicaciones recientes, Android repite el enlace con el que se abrió.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        val link = intent.dataString ?: return
        val character = findLinkCode(link)
        if (character != null) party.gift = character else party.invited = parseInvitation(link) ?: return
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(STATE_VERSION, BuildConfig.VERSION_CODE)
    }
}

/** Lo que se espera a que se termine de escribir el nombre antes de contárselo a la sala. */
private const val PROFILE_DELAY_MS = 600L
private const val STATE_VERSION = "state_version"

private const val HOME = "home"
private const val CONNECT = "connect"
private const val ROOM = "room"
private const val MATCH = "match"
private const val FINDER = "finder"
private const val PROFILE = "profile"
private const val AVATAR = "avatar"
private const val GIFT = "gift:"
private const val SETTINGS = "settings"
private const val NEWS = "news"
private const val ABOUT = "about"
private const val PLAY = "play:"
private const val SETUP = "setup:"

/**
 * La pila son nombres de pantalla o de [License], o [GIFT] con el personaje que han pasado. Los demás valores son el nombre de un [Game], con [PLAY] delante si es la partida en este
 * móvil y con [SETUP] si se prepara para la sala.
 */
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
        // Al volver sin entrar, se rechaza la invitación.
        if (stack.last() == CONNECT) party.invited = null
        goingBack = true
        savedScreens.removeState(stack.last())
        stack = stack.dropLast(1)
    }

    /** Cambia la pantalla actual por otra, para que al volver no se pase por ella. */
    fun replace(screen: String) {
        goingBack = false
        savedScreens.removeState(stack.last())
        stack = stack.dropLast(1) + screen
    }

    fun home() {
        goingBack = true
        stack.drop(1).forEach(savedScreens::removeState)
        stack = listOf(HOME)
    }

    // La sala de este móvil sigue abierta mientras se elige juego.
    val room = (party.room as? HostRoom)?.takeIf { it.status == Room.Status.CONNECTING || it.status == Room.Status.CONNECTED }
    val people = room?.state?.players?.map { it.name }

    fun startInRoom(game: Game) {
        party.roomOptions = party.roomOptions.choose(game)
        if (room == null || !canPlay(party.roomOptions, room.state)) return
        room.play(party)
        open(MATCH)
    }

    val activity = LocalActivity.current
    BackHandler(enabled = stack.size > 1 || party.room != null) {
        // En los Android antiguos, salir desde el inicio cierra la aplicación, y con ella la sala.
        if (stack.size > 1) back() else activity?.moveTaskToBack(true)
    }

    fun accept(invitation: Invitation) {
        party.invited = null
        party.table = null
        if (!party.isIn(invitation)) party.joinRoom(invitation)
        home()
        open(ROOM)
    }

    val invited = party.invited
    LaunchedEffect(invited) {
        when {
            invited == null -> Unit
            // Si ya está en otra sala, antes de dejarla se pregunta.
            party.isIn(invited) || party.room == null && settings.playerName.isNotBlank() -> accept(invited)
            else -> open(CONNECT)
        }
    }
    val gift = party.gift
    val context = LocalContext.current
    LaunchedEffect(gift) {
        if (gift == null) return@LaunchedEffect
        party.gift = null
        if (readLinkCode(gift) == null) context.say(R.string.characters_link_broken) else open(GIFT + gift)
    }
    UpdateDialog(party.updater)

    // Al dejar de ser el anfitrión se puede estar en cualquier pantalla, y ahora la sala es una sola.
    val guest = party.room as? GuestRoom
    LaunchedEffect(guest) {
        if (guest != null && ROOM !in stack) {
            home()
            open(ROOM)
        }
    }
    val profile = settings.profile
    LaunchedEffect(profile) {
        // Mientras se escribe el nombre no hace falta contar cada letra.
        delay(PROFILE_DELAY_MS)
        party.room?.introduce(profile)
    }
    val portraits = party.room?.portraits() ?: remember(profile) { mapOf(profile.name to Portrait(profile.avatar, decodePhoto(profile.photo))) }

    CompositionLocalProvider(LocalPortraits provides portraits) {
    AnimatedContent(
        targetState = stack.last(),
        // Si se apaga la pantalla, se corta la conexión con los demás.
        modifier = if (party.room != null || stack.last().startsWith(PLAY)) Modifier.keepScreenOn() else Modifier,
        transitionSpec = {
            val direction = if (goingBack) -1 else 1
            (fadeIn() + slideInHorizontally { direction * it / 8 }) togetherWith fadeOut()
        },
        label = "screen",
    ) { screen ->
        savedScreens.SaveableStateProvider(screen) {
            when (screen) {
                HOME -> HomeScreen(
                    people,
                    // Actualizar cierra la aplicación, y con ella la sala.
                    update = party.updater.available.takeIf { party.room == null },
                    onUpdate = party.updater::ask,
                    onGame = { open(it.name) },
                    onConnect = { open(if (room == null) CONNECT else ROOM) },
                    onProfile = { open(PROFILE) },
                    onSettings = { open(SETTINGS) },
                )
                CONNECT -> ConnectScreen(
                    party,
                    invited != null,
                    inRoom = party.room != null,
                    ::back,
                    onCreate = {
                        party.createRoom()
                        replace(ROOM)
                    },
                    onRoom = { open(ROOM) },
                    onInvitation = ::accept,
                    onFind = { open(FINDER) },
                    onProfile = { open(PROFILE) },
                    onAccept = { invited?.let(::accept) },
                )
                FINDER -> FinderScreen(settings, ::back, ::accept) {
                    party.createRoom(Access.PUBLIC)
                    home()
                    open(ROOM)
                }
                PROFILE -> ProfileScreen(settings, ::back) { open(AVATAR) }
                AVATAR -> AvatarScreen(settings, ::back)
                ROOM, MATCH -> RoomScreen(
                    party,
                    inMatch = screen == MATCH,
                    chosen = remember { stack.getOrNull(stack.lastIndex - 1)?.let { previous -> Game.entries.find { it.name == previous } } },
                    ::back,
                    ::home,
                    onProfile = { open(PROFILE) },
                )
                SETTINGS -> SettingsScreen(settings, party.updater, roomOpen = party.room != null, ::back, onNews = { open(NEWS) }, onAbout = { open(ABOUT) })
                NEWS -> NewsScreen(settings, ::back)
                ABOUT -> AboutScreen(::back) { open(it.name) }
                in License.entries.map { it.name } -> LicenseScreen(License.valueOf(screen), ::back)
                else -> if (screen.startsWith(GIFT)) GiftScreen(settings, screen.removePrefix(GIFT), ::back) else {
                    val game = Game.valueOf(screen.substringAfter(':'))
                    when {
                        screen.startsWith(PLAY) -> PlayGame(game, party, ::back)
                        screen.startsWith(SETUP) -> RoomSetup(party, game, people.orEmpty(), ::back, onStart = { startInRoom(game) })
                        else -> GameScreen(
                            game,
                            people?.size,
                            ::back,
                            onPlay = { open(PLAY + screen) },
                            onConnect = { open(if (room == null) CONNECT else ROOM) },
                            onRoomPlay = { if (game in GamesWithSetup) open(SETUP + screen) else startInRoom(game) },
                            onAddBot = room?.let { { it.addBot(party::botWords) } },
                        )
                    }
                }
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
        else -> OnePhoneGame(game, party, onExit)
    }
}
