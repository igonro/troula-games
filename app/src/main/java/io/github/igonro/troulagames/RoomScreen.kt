package io.github.igonro.troulagames

import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

/** Juegos de sala en los que se elige cuántas rondas se juegan. */
private val GamesWithRounds = setOf(Game.RESPUESTAS, Game.CATEGORIAS, Game.DIBUJA)

/** Se resuelven en una sola partida. Para competir se juegan varias. */
private val GamesWithMatches = setOf(Game.IMPOSTOR, Game.ARTISTA, Game.ALDEA, Game.CODIGO)

/** Juegos de sala que tienen algo que elegir antes de empezar. */
val GamesWithSetup = GamesWithRounds + GamesWithMatches + Tables.filterValues { it.hasSetup }.keys + setOf(Game.ESMORGA, Game.PREGUNTAS, Game.PISTA, Game.REBANO)

/** Lo que se espera a que haya internet antes de proponer jugar sin él. */
private const val ONLINE_WAIT_MS = 6_000L
private const val FORCE_WAIT_MS = 8_000L

/** Último juego de la sala y cómo se juega. Se conserva para la siguiente partida. */
data class RoomOptions(
    val game: Game? = null,
    val table: TableOptions = TableOptions(rounds = 5),
    val impostor: ImpostorOptions = ImpostorOptions(),
    val artista: ArtistaOptions = ArtistaOptions(),
    val esmorga: EsmorgaOptions = EsmorgaOptions(),
    val quiz: QuizOptions = QuizOptions(),
) {
    fun choose(game: Game) = if (game == this.game) this else copy(game = game, table = Tables[game]?.defaults ?: TableOptions(defaultRounds(game)))
}

private fun defaultRounds(game: Game) = when (game) {
    // En cada ronda dibujan todos.
    Game.DIBUJA -> 2
    Game.REBANO -> REBANO_GOAL
    in GamesWithMatches -> FREE_ROUNDS
    else -> 5
}

/** Lo que necesita la pantalla de una partida de varios móviles. */
data class RoomPlay(
    val party: Party,
    val view: JSONObject,
    val you: Int,
    val isHost: Boolean,
    val hostName: String,
    val send: (JSONObject) -> Unit,
    /** Empieza otra igual con quienes sigan en la sala. Solo puede hacerlo el anfitrión. */
    val onAgain: () -> Unit,
    /** Sale de la sala o, si es el anfitrión, termina la partida para todos y vuelve a elegir juego. */
    val onLeave: () -> Unit,
    /** Si es un minijuego del Modo Esmorga. Al terminar se vuelve al tablero. */
    val onBoard: Boolean = false,
    /** Con un solo móvil, hace avanzar el tiempo. En una sala ya lo hace el anfitrión. */
    val onTick: (() -> Unit)? = null,
)

/**
 * La sala mientras no se juega y, con [inMatch], la partida. La de los invitados siempre es la misma pantalla, porque
 * pasan de una a otra sin hacer nada.
 */
@Composable
fun RoomScreen(
    party: Party,
    inMatch: Boolean,
    /** Juego desde cuya ficha se ha abierto la sala. */
    chosen: Game?,
    onBack: () -> Unit,
    onHome: () -> Unit,
    onProfile: () -> Unit,
) {
    val context = LocalContext.current
    val room = party.room
    val state = room?.state
    val message = when (room?.status) {
        null, Room.Status.CLOSED -> R.string.room_closed
        Room.Status.UNREACHABLE -> if (room is HostRoom) R.string.room_failed else R.string.room_unreachable
        Room.Status.OTHER_VERSION -> R.string.room_other_version
        Room.Status.FULL -> R.string.room_full
        Room.Status.LOCKED -> R.string.room_locked
        Room.Status.KICKED -> R.string.room_kicked
        else -> null
    }
    // Conserva lo que se estaba escribiendo o dibujando si se pierde la conexión un momento.
    val saved = rememberSaveableStateHolder()
    val leave = {
        party.leaveRoom()
        onHome()
    }
    if (room is GuestRoom && room.offered && state != null) OfferDialog(room, state.players.first().name)
    when {
        message != null -> DetailScreen(stringResource(R.string.lobby_title), leave) {
            BackHandler(onBack = leave)
            val invitation = party.joined.takeIf { room?.status == Room.Status.OTHER_VERSION }
            Hint(stringResource(if (invitation == null) message else R.string.room_other_version_online))
            if (invitation != null) {
                // En el navegador se usa la versión del anfitrión, así que siempre se puede entrar.
                BigButton(stringResource(R.string.room_open_browser), { context.openBrowser(invitation.link()) })
                SecondaryButton(stringResource(R.string.back), leave)
            } else {
                BigButton(stringResource(R.string.back), leave)
            }
        }
        state == null || room.status == Room.Status.RECONNECTING -> LeaveGuard(playing = state != null, leave) { askLeave ->
            BackHandler(enabled = state == null, onBack = leave)
            DetailScreen(stringResource(R.string.lobby_title), askLeave) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(stringResource(if (state == null) R.string.room_connecting else R.string.room_reconnecting))
                }
                if (room?.status == Room.Status.RECONNECTING && party.joined != null) Hint(stringResource(R.string.room_waiting_host))
            }
        }
        // La partida ha terminado y ya se está volviendo al inicio.
        state.game == null && inMatch -> Unit
        state.game == null && room is HostRoom -> HostLobby(party, room, state, chosen, onBack, onClose = leave, onProfile)
        state.game == null -> LeaveGuard(playing = true, leave) { askLeave ->
            DetailScreen(
                stringResource(R.string.lobby_title),
                askLeave,
                actions = { SecondaryButton(stringResource(R.string.web_leave), leave) },
            ) {
                Players(party, state)
                SecondaryButton(stringResource(R.string.profile_change), onProfile)
                Hint(stringResource(R.string.lobby_guest, state.players.first().name))
            }
        }
        state.view == null -> LeaveGuard(playing = true, leave) { askLeave ->
            DetailScreen(stringResource(R.string.lobby_title), askLeave) { Hint(stringResource(R.string.room_wait_game)) }
        }
        else -> {
            val end = {
                (room as? HostRoom)?.endGame()
                onHome()
            }
            val play = RoomPlay(
                party,
                state.view,
                state.you,
                // Mientras juega por un bot, ve lo mismo que vería él.
                isHost = room is HostRoom && state.you == 0,
                hostName = state.players.first().name,
                send = room::act,
                onAgain = {
                    (room as? HostRoom)?.run {
                        endGame()
                        // Si ya no hay gente suficiente, hay que elegir otro.
                        if (canPlay(party.roomOptions, room.state)) play(party) else onHome()
                    }
                },
                onLeave = if (room is HostRoom) end else leave,
            )
            val bots = state.players.withIndex().filter { it.value.bot }.map { it.index to it.value.name }
            val viewAs = if (room is HostRoom && bots.isNotEmpty()) ViewAs(bots, state.you, room::viewAs) else null
            var people by remember { mutableStateOf(false) }
            if (people) PeopleDialog(party, state) { people = false }
            saved.SaveableStateProvider("${state.match}-${state.you}") {
                CompositionLocalProvider(LocalInRoom provides true, LocalViewAs provides viewAs, LocalShowPeople provides { people = true }, LocalPeople provides state.players.map { it.name }, LocalRoomAlarm provides room.alarm?.let { RoomAlarm(it, room::askMore) }) {
                    // Cualquier toque vale para saber que hay alguien delante, aunque solo esté leyendo. No hace falta avisar de todos.
                    Box(
                        Modifier.fillMaxSize().pointerInput(room) {
                            var last = 0L
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                                val now = SystemClock.elapsedRealtime()
                                if (now - last < HERE_MS && room.alarm?.away != true) return@awaitEachGesture
                                last = now
                                room.here()
                            }
                        },
                    ) { RoomGameScreen(state.game, play) }
                }
            }
        }
    }
}

@Composable
fun RoomGameScreen(game: Game, play: RoomPlay) {
    when {
        play.view.has("ui") -> BlocksScreen(game, play)
        play.view.optString("phase") == "SERIES" -> SeriesScreen(play)
        else -> OwnRoomScreen(game, play)
    }
}

/** Cada cuánto se avisa, como mucho, de que se está tocando la pantalla. */
private const val HERE_MS = 5_000L

/** Los juegos que tienen su propia pantalla. */
@Composable
private fun OwnRoomScreen(game: Game, play: RoomPlay) = when (game) {
    Game.ESMORGA -> EsmorgaRoomScreen(play)
    Game.TELEFONO -> TelefonoScreen(play)
    Game.RESPUESTAS -> RespuestasScreen(play)
    Game.REBANO -> RebanoScreen(play)
    Game.PREGUNTAS, Game.GATILLO -> QuizRoomScreen(game, play)
    Game.PISTA -> PistaScreen(play)
    Game.ALDEA -> AldeaScreen(play)
    Game.DIBUJA -> DibujaScreen(play)
    Game.CATEGORIAS -> CategoriasScreen(play)
    Game.CAOS -> CaosScreen(play)
    Game.IMPOSTOR -> ImpostorScreen(play)
    Game.ARTISTA -> ArtistaScreen(play)
    Game.CODIGO -> CodigoScreen(play)
    // Estos solo se juegan con varios móviles dentro del Modo Esmorga.
    Game.PALABRAS, Game.RONDAS -> RaceScreen(game, play)
    Game.BOMBA -> BombaScreen(play)
    Game.PREFIERES -> PrefieresScreen(play)
    Game.FRENTE -> FrenteRoomScreen(play)
    Game.SINTONIA -> SintoniaRoomScreen(play)
    else -> error("$game describe su pantalla con ScreenBuilder")
}

fun canPlay(options: RoomOptions, state: RoomState?): Boolean {
    val game = options.game ?: return false
    val players = state?.players?.size ?: return false
    return players in game.minPlayers..game.maxPlayers && Tables[game]?.canStart(options.table, players, false) != false && (game != Game.ESMORGA || esmorgaGames(RoomMinis, options.esmorga, players).isNotEmpty())
}

/**
 * Con [bots] desde el principio, en el Modo Esmorga y en el Torneo no salen los juegos que no saben jugar, si queda alguno. Si un bot
 * sustituye a alguien que se ha ido a mitad de partida, siguen saliendo todos.
 */
fun RoomOptions.withBots(players: Int, bots: Int): RoomOptions {
    if (bots == 0) return this
    val easier = copy(table = table.copy(excluded = table.excluded + PersonGames), esmorga = esmorga.copy(excluded = esmorga.excluded + PersonGames))
    return when (game) {
        Game.ESMORGA -> if (esmorgaGames(RoomMinis, easier.esmorga, players).isEmpty()) this else easier
        Game.TORNEO -> if (Tables.getValue(Game.TORNEO).canStart(easier.table, players, onePhone = false)) easier else this
        else -> this
    }
}

fun HostRoom.play(party: Party) {
    val players = state?.players.orEmpty()
    val options = party.roomOptions.withBots(players.size, players.count { it.bot })
    val game = options.game ?: return
    start(game) { names -> createRoomGame(game, names, options, party.decks) }
}

/** Con [short] es una prueba de un torneo. */
fun createRoomGame(game: Game, names: List<String>, options: RoomOptions, decks: Decks, short: Boolean = false): RoomGame {
    val rounds = options.table.rounds
    Tables[game]?.let { return it.create(names, options.table, decks, false) }
    if (!short && game in GamesWithMatches && rounds != FREE_ROUNDS) return matches(game, names, rounds, decks) { createOwnRoom(game, names, options, decks, short) }
    return createOwnRoom(game, names, options, decks, short)
}

private fun createOwnRoom(game: Game, names: List<String>, options: RoomOptions, decks: Decks, short: Boolean): RoomGame = when (game) {
    Game.ESMORGA -> {
        val games = esmorgaGames(RoomMinis, options.esmorga, names.size)
        val start = startEsmorga(names, options.esmorga.copy(teams = esmorgaTeams(options.esmorga, names.size)))
        lateinit var room: EsmorgaRoom
        val quiz = { state: Esmorga ->
            val question = drawQuestion(decks)
            // Un bot no responde en voz alta ni juzga lo que dicen los demás.
            val spoken = options.esmorga.voice && state.active !in room.bots && (names.indices - state.side.members.toSet() - room.bots).isNotEmpty()
            StarQuizRoom(names, state.active, state.side.members, question, if (spoken) emptyList() else (question.wrong + question.answer).shuffled())
        }
        room = EsmorgaRoom(start, games, decks.resources, quiz) { state ->
            val mini = state.game!!
            ReadyRoom(names, decks.text(mini.title), decks.text(RoomMinis.getValue(mini).help(state.teams))) { createRoomMini(state, decks, room.bots) }
        }
        room
    }
    Game.TELEFONO -> TelefonoRoom(names)
    Game.RESPUESTAS -> RespuestasRoom(names, options.table.rounds) { decks.draw("curiosidades", decks.cards(R.raw.curiosidades)) }
    Game.REBANO -> {
        val draw = { decks.draw("rebano", decks.cards(R.raw.rebano)) }
        if (options.table.variant == PAIRS) OndaRoom(names, options.table.rounds, draw = draw) else RebanoRoom(names, single = short, goal = options.table.rounds, draw)
    }
    Game.DIBUJA -> DibujaRoom(names, options.table.rounds) { cardTitle(decks.draw("temas", decks.themed(DrawingThemes))) }
    Game.ALDEA -> AldeaRoom(names, roomRoles(names.size).shuffled())
    Game.PREGUNTAS, Game.GATILLO -> QuizRoom(names, race = game == Game.GATILLO || options.quiz.race, options.quiz.count, options.quiz.seconds) {
        drawQuestion(decks, options.quiz.categories)
    }
    Game.PISTA -> PistaRoom(names, options.table.rounds) { cardTitle(decks.draw("temas", decks.themed(SimpleThemes))) }
    Game.CATEGORIAS -> CategoriasRoom(names, options.table.rounds) { count -> decks.draw("basta", decks.cards(R.raw.basta), count) }
    Game.CAOS -> CaosRoom(names.size) { count -> decks.draw("mandos", decks.cards(R.raw.mandos), count) }
    Game.IMPOSTOR -> ImpostorRoom(dealImpostor(names, options.impostor, decks))
    Game.ARTISTA -> ArtistaRoom(dealArtista(names, options.artista, decks))
    Game.CODIGO -> CodigoRoom(names) { codeWords(decks) }
    else -> error("$game no se juega con varios móviles")
}

/** Quién hay en la sala. El anfitrión puede añadir bots. */
@Composable
private fun Players(party: Party, state: RoomState, onAddBot: (() -> Unit)? = null) = Panel {
    var person by rememberSaveable { mutableIntStateOf(-1) }
    Text(stringResource(R.string.lobby_players), style = MaterialTheme.typography.titleLarge)
    PeopleList(state) { person = it }
    if (state.players.size == 1) Text(stringResource(R.string.lobby_waiting), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (person >= 0) PersonDialog(party, state, person) { person = -1 }
    if (onAddBot == null) return@Panel
    if (state.players.none { it.bot }) Text(stringResource(R.string.lobby_bots_help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (state.players.size < MAX_ROOM_PLAYERS) SecondaryButton(stringResource(R.string.lobby_add_bot), onAddBot, icon = "robot", color = AddColor)
}

/** Quién puede entrar en la sala. Se puede cambiar en cualquier momento. */
@Composable
private fun AccessPanel(party: Party, room: HostRoom) = Panel {
    // Quien la ha visto en la lista conserva su código.
    var wasPublic by rememberSaveable { mutableStateOf(false) }
    if (room.access == Access.PUBLIC) wasPublic = true
    Choice(stringResource(R.string.access_title), Access.entries, room.access, party::changeAccess) { stringResource(it.label) }
    Text(stringResource(room.access.help), color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (wasPublic && room.access == Access.PRIVATE) Text(stringResource(R.string.access_was_public), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Quién ha entrado y cómo invitar a los demás. Al volver al inicio, la sala sigue abierta. */
@Composable
private fun HostLobby(party: Party, room: HostRoom, state: RoomState, chosen: Game?, onBack: () -> Unit, onClose: () -> Unit, onProfile: () -> Unit) {
    var closing by rememberSaveable { mutableStateOf(false) }
    val next = if (chosen == null) stringResource(R.string.lobby_choose_game) else stringResource(R.string.lobby_continue, stringResource(chosen.title))
    var step by rememberSaveable { mutableStateOf(InviteStep.ROOM) }
    var waited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(ONLINE_WAIT_MS); waited = true }
    var people by rememberSaveable { mutableStateOf(false) }
    if (people) {
        BackHandler { people = false; step = InviteStep.ROOM }
        DetailScreen(stringResource(R.string.connect_people), { people = false; step = InviteStep.ROOM }) {
            Players(party, state) { room.addBot(party::botWords) }
            AccessPanel(party, room)
            TextButton(onProfile, Modifier.fillMaxWidth()) { Text(stringResource(R.string.profile_change)) }
            TextButton({ closing = true }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.lobby_close)) }
        }
    } else {
        DetailScreen("Sala de ${state.players.first().name}", { if (step == InviteStep.ROOM) onBack() else step = step.previous() }, actions = { BigButton(next, onBack) }) {
            room.offering?.let { Hint(stringResource(R.string.offer_waiting, it)) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                BoxWithConstraints(Modifier.weight(1f)) {
                    val size = 40.dp
                    val capacity = constraints.maxWidth / with(LocalDensity.current) { size.roundToPx() }
                    Row {
                        state.players.take(capacity).forEachIndexed { index, player ->
                            Face(portraitOf(player.name), sideColor(index % SideCount), size)
                        }
                    }
                }
                val count = state.players.size
                TextButton({ people = true }) { Text(if (count == 1) "1 jugador  ›" else "$count jugadores  ›") }
            }
            if (room.access == Access.CLOSED) SecondaryButton(stringResource(R.string.connect_closed), { people = true })
            else InvitePanel(party, step, waited) { step = it }
        }
    }
    if (closing) {
        AlertDialog(
            onDismissRequest = { closing = false },
            title = { Text(stringResource(R.string.lobby_close_title)) },
            text = { Text(stringResource(R.string.lobby_close_text)) },
            confirmButton = { TextButton(onClose, danger = true) { Text(stringResource(R.string.lobby_close)) } },
            host = "map.npc.farero",
            dismissButton = { TextButton({ closing = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private enum class InviteStep {
    ROOM, MORE, LOCAL, INSTALL, WIFI, BROWSER;

    fun previous() = when (this) {
        BROWSER -> WIFI
        INSTALL, LOCAL -> MORE
        else -> ROOM
    }
}

@Composable
private fun InvitePanel(party: Party, step: InviteStep, waited: Boolean, change: (InviteStep) -> Unit) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val wifi = party.wifi
    val ticket = wifi.ticket
    val online = party.online
    val link = online?.link
    val addresses by produceState(emptyList(), context, lifecycle, ticket) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            observeLocalAddresses(context).collect { value = it }
        }
    }
    var vpn by remember { mutableStateOf(false) }
    LifecycleResumeEffect(ticket) {
        vpn = ticket != null && hasActiveVpn(context)
        onPauseOrDispose {}
    }
    var confirm by remember { mutableStateOf(false) }
    LaunchedEffect(ticket) { if (ticket != null || step == InviteStep.WIFI || step == InviteStep.BROWSER) change(InviteStep.ROOM) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (party.room !is HostRoom) return@rememberLauncherForActivityResult
        if ((party.room as? HostRoom)?.offering != null) wifi.error = "Espera a que se resuelva el cambio de anfitrión."
        else if (canUseLocalNetwork(context) && wifiPermissions().all { grants[it] == true }) {
            party.announceLocally()
            wifi.host()
        }
        else wifi.error = "Concede los permisos para crear el wifi o conectaos a la misma red."
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.connect_ask)) },
        text = { Text(stringResource(R.string.connect_explain)) },
        confirmButton = { TextButton({
            confirm = false
            permission.launch(requestedWifiPermissions(context))
        }) { Text(stringResource(R.string.connect_confirm)) } },
        dismissButton = { TextButton({ confirm = false }) { Text(stringResource(R.string.cancel)) } },
    )
    fun back() = change(step.previous())
    BackHandler(step != InviteStep.ROOM, ::back)
    val local = ticket?.address ?: addresses.firstOrNull()?.takeIf { canUseLocalNetwork(context) }
    wifi.error?.let { Hint(it) }
    when {
        wifi.busy -> {
            Hint(stringResource(R.string.connect_preparing))
            SecondaryButton(stringResource(R.string.cancel), wifi::close)
        }
        step == InviteStep.MORE -> {
            if (local != null) SecondaryButton(stringResource(R.string.connect_local), { change(InviteStep.LOCAL) })
            if (ticket == null) SecondaryButton(stringResource(R.string.connect_start), { confirm = true })
            if (ticket != null && link != null) LinkInvitation(link)
            if (link != null) SecondaryButton(stringResource(R.string.connect_install), { change(InviteStep.INSTALL) })
        }
        step == InviteStep.INSTALL -> {
            Text(stringResource(R.string.connect_apk), style = MaterialTheme.typography.titleLarge)
            CenteredQrCode("https://github.com/igonro/troula-games/releases/latest")
            Hint(stringResource(R.string.connect_github))
        }
        ticket != null && step == InviteStep.WIFI -> {
            Text(stringResource(R.string.connect_first), style = MaterialTheme.typography.titleLarge)
            CenteredQrCode(ticket.wifi)
            Hint("${ticket.ssid} · Clave: ${ticket.password}")
            SecondaryButton(stringResource(R.string.connect_show), { change(InviteStep.BROWSER) })
        }
        step == InviteStep.LOCAL || step == InviteStep.BROWSER -> {
            if (step == InviteStep.BROWSER) Text(stringResource(R.string.connect_second), style = MaterialTheme.typography.titleLarge)
            if (local == null) Hint(stringResource(R.string.connect_lost)) else LocalInvitation(listOf(local))
            if (step == InviteStep.BROWSER) Hint(stringResource(R.string.connect_stay))
        }
        ticket != null -> {
            Text(stringResource(R.string.connect_app), style = MaterialTheme.typography.titleLarge)
            if (ticket.invitation.toByteArray().size <= 106) CenteredQrCode(ticket.invitation)
            else Hint(stringResource(R.string.connect_two))
            SecondaryButton(stringResource(R.string.connect_browser), { change(InviteStep.WIFI) })
        }
        link != null -> {
            LinkInvitation(link)
            if (online.ownPageFailed) Hint(stringResource(R.string.lobby_page_failed))
        }
        !waited -> Hint(stringResource(R.string.lobby_preparing))
        local == null -> Panel {
            Text(stringResource(R.string.connect_offline), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.connect_offer))
            BigButton(stringResource(R.string.connect_start), { confirm = true })
        }
        else -> LocalInvitation(addresses)
    }
    if (ticket != null && vpn && step in setOf(InviteStep.ROOM, InviteStep.WIFI, InviteStep.BROWSER)) {
        Hint(stringResource(R.string.connect_vpn))
    }
    if (!wifi.busy && step != InviteStep.ROOM) TextButton(::back, Modifier.fillMaxWidth()) { Text(stringResource(R.string.back)) }
    else if (!wifi.busy && (link != null || ticket != null || local != null)) {
        TextButton({ change(InviteStep.MORE) }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.connect_more)) }
    }
}

@Composable
private fun LinkInvitation(link: String) {
    val context = LocalContext.current
    val message = stringResource(R.string.lobby_message, link)
    CenteredQrCode(link)
    SecondaryButton(stringResource(R.string.lobby_send_link), {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
        context.startActivity(Intent.createChooser(send, null))
    })
}

@Composable
private fun LocalInvitation(addresses: List<String>) {
    CenteredQrCode("http://${addresses.first()}:$ROOM_PORT")
    SelectionContainer { Text(addresses.joinToString("\n") { "http://$it:$ROOM_PORT" }, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) }
}

@Composable
private fun CenteredQrCode(text: String) =
    Box(Modifier.fillMaxWidth(), Alignment.Center) { QrCode(text, stringResource(R.string.lobby_qr)) }

/** Lo que se puede elegir antes de empezar una partida en la sala. */
@Composable
fun RoomSetup(party: Party, game: Game, names: List<String>, onBack: () -> Unit, onStart: () -> Unit) {
    val options = party.roomOptions.choose(game)
    fun change(new: RoomOptions) {
        party.roomOptions = new
    }
    PlayScreen(
        game,
        playing = false,
        onBack,
        step = null,
        actions = {
            // Puede haberse ido alguien mientras tanto. Si falta gente, se puede completar con bots.
            if (names.size !in game.minPlayers..game.maxPlayers) Hint(peopleNeeded(game, names.size))
            val room = party.room as? HostRoom
            if (room != null && names.size < game.minPlayers) SecondaryButton(stringResource(R.string.lobby_add_bot), { room.addBot(party::botWords) })
            BigButton(stringResource(R.string.start_match), {
                change(options)
                onStart()
            }, enabled = canPlay(options, party.room?.state))
        },
    ) {
        if ((game == Game.ESMORGA || game == Game.TORNEO) && party.room?.state?.players.orEmpty().any { it.bot }) Hint(stringResource(R.string.lobby_bots_skip))
        val rounds = options.table.rounds
        fun changeRounds(value: Int) = change(options.copy(table = options.table.copy(rounds = value)))
        if (game in GamesWithRounds) Panel { RoundsChoice(rounds, 1..15, defaultRounds(game), onChange = ::changeRounds) }
        if (game in GamesWithMatches) Panel { RoundsChoice(rounds, 2..15, 5, R.string.matches, ::changeRounds) }
        if (game == Game.REBANO) Panel {
            val variant = options.table.variant
            Choice(stringResource(R.string.variant), listOf(0, PAIRS), variant, { change(options.copy(table = options.table.copy(variant = it))) }) {
                stringResource(if (it == PAIRS) R.string.rebano_pairs else R.string.rebano_herd)
            }
            RoundsChoice(rounds, 3..15, REBANO_GOAL, if (variant == PAIRS) R.string.rounds else R.string.goal_points, ::changeRounds)
        }
        if (game == Game.PISTA) Panel { Stepper(stringResource(R.string.rounds), rounds, 1..15, onChange = ::changeRounds) }
        if (game in Tables) TableSetup(game, options.table, names.size, onePhone = false) { change(options.copy(table = it)) }
        when (game) {
            Game.IMPOSTOR -> ImpostorSetup(options.impostor, names.size) { change(options.copy(impostor = it)) }
            Game.ESMORGA -> EsmorgaSetup(options.esmorga, names, RoomMinis) { change(options.copy(esmorga = it)) }
            Game.ARTISTA -> ArtistaSetup(options.artista, names.size) { change(options.copy(artista = it)) }
            Game.PREGUNTAS -> QuizSetup(options.quiz) { change(options.copy(quiz = it)) }
            else -> Unit
        }
    }
}

/** Por qué no se puede jugar a [game] siendo [people]. */
@Composable
fun peopleNeeded(game: Game, people: Int): String {
    val missing = game.minPlayers - people
    return if (missing > 0) {
        pluralStringResource(R.plurals.people_missing, missing, missing)
    } else {
        stringResource(R.string.people_too_many, game.maxPlayers)
    }
}

/** Quienes están en la sala, en el orden en que se sientan. */
val LocalPeople = compositionLocalOf { emptyList<String>() }

/** Ya se ha respondido y faltan otras personas: la ficha de cada uno, con un tic si ya está y tres puntos si falta. */
@Composable
fun Waiting(names: List<String>) {
    val people = LocalPeople.current.ifEmpty { names }
    val reduced = LocalReducedMotion.current
    val says = stringResource(R.string.room_waiting) + " " + names.joinToString(", ")
    val beat = if (reduced) 0f else rememberInfiniteTransition(label = "wait").animateFloat(0f, 1f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "wait").value
    Text(stringResource(R.string.room_waiting), Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = says }, textAlign = TextAlign.Center, style = MaterialTheme.typography.headlineMedium)
    FlowRow(
        Modifier.fillMaxWidth().clearAndSetSemantics {},
        Arrangement.spacedBy(14.dp, Alignment.CenterHorizontally),
        Arrangement.spacedBy(12.dp),
    ) {
        people.forEachIndexed { index, name ->
            val missing = name in names
            val size = if (people.size > 8) 48.dp else 60.dp
            Column(Modifier.width(size + 16.dp).graphicsLayer { translationY = if (missing) -10f * beat else 0f }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box {
                    PlayerToken(name, sideColor(index % SideCount), size)
                    Text(
                        if (missing) "…" else "✓",
                        Modifier.align(Alignment.TopEnd).offset(6.dp, (-4).dp).background(if (missing) Color.White else GoColor, CircleShape).size(24.dp),
                        color = Ink, textAlign = TextAlign.Center, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium,
                    )
                }
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Sin límite de rondas no se dice cuántas quedan y, si solo hay una, no se dice nada. */
@Composable
fun RoundHint(round: Int, rounds: Int) {
    if (rounds == FREE_ROUNDS) Hint(stringResource(R.string.round, round)) else if (rounds > 1) Hint(stringResource(R.string.round_of, round, rounds))
}

/** Lo que sirve para seguir sin alguien no sale enseguida, porque lo normal es que siga pensando. */
@Composable
fun AfterWait(content: @Composable () -> Unit) {
    var waited by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(FORCE_WAIT_MS)
        waited = true
    }
    if (waited) content()
}

/** Permite al anfitrión seguir si alguien se ha ido o tarda demasiado. */
@Composable
fun ForceButton(play: RoomPlay) {
    if (!play.isHost) return
    val missing = play.view.optJSONArray("waiting")?.strings().orEmpty()
    // Con muchos nombres no cabría en el botón.
    val text = if (missing.size in 1..2) stringResource(R.string.room_force_names, missing.joined()) else stringResource(R.string.room_force)
    AfterWait { SecondaryButton(text, { play.send(JSONObject().put("force", true)) }) }
}

@Composable
fun RoomEndActions(play: RoomPlay, onAgain: () -> Unit = play.onAgain) {
    if (play.onBoard) {
        HostNext(play)
    } else if (play.isHost) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton(stringResource(R.string.room_other_game), play.onLeave, Modifier.weight(1f))
            BigButton(stringResource(R.string.play_again), onAgain, Modifier.weight(1f))
        }
    } else {
        Hint(stringResource(R.string.host_continues, play.hostName))
    }
}

/** El anfitrión marca el ritmo y los demás esperan. */
@Composable
fun HostNext(play: RoomPlay, label: Int = R.string.next, canFinish: Boolean = true) {
    if (play.isHost) {
        // Sin límite de rondas, el final lo decide el anfitrión.
        if (canFinish && play.view.optInt("rounds", 1) == FREE_ROUNDS) SecondaryButton(stringResource(R.string.end_match), { play.send(JSONObject().put("finish", true)) })
        // En el tablero no hay pantalla final: se vuelve directamente a él.
        val shown = if (play.onBoard && label == R.string.see_result) R.string.next else label
        BigButton(stringResource(shown), { play.send(JSONObject().put("next", true)) })
    } else {
        Hint(stringResource(R.string.host_continues, play.hostName))
    }
}

/** Se vota en persona y el anfitrión marca el resultado. */
@Composable
fun RoomVoteHint(play: RoomPlay) =
    Hint(if (play.isHost) stringResource(R.string.room_vote_host) else stringResource(R.string.room_vote_hint, play.hostName))

/** Algo secreto que solo se enseña cuando se pide, porque durante la partida las pantallas están a la vista. */
@Composable
fun Peek(secret: @Composable () -> Unit) {
    var shown by remember { mutableStateOf(false) }
    TextButton({ shown = !shown }, Modifier.fillMaxWidth()) { Text(stringResource(if (shown) R.string.hide else R.string.room_peek)) }
    if (shown) secret()
}

@Composable
fun AnswerField(label: String, value: String, maxLength: Int, onChange: (String) -> Unit) {
    OutlinedTextField(
        value,
        { onChange(it.replace("\n", " ").take(maxLength)) },
        Modifier.fillMaxWidth(),
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        maxLines = 3,
        shape = CardShape,
    )
}

fun scoresToJson(names: List<String>, scores: IntArray) =
    JSONArray(names.mapIndexed { player, name -> JSONObject().put("name", name).put("points", scores[player]) })

private fun scoresOf(view: JSONObject) = view.getJSONArray("scores").objects().map { Score(it.getString("name"), it.getInt("points")) }

@Composable
fun RoomScores(view: JSONObject, podium: Boolean = false) = Scores(roomScores(view, podium), "room")

/** El marcador de una sala con la ficha de cada uno, de más a menos puntos. */
fun roomScores(view: JSONObject, podium: Boolean = false): JSONObject {
    val scores = view.getJSONArray("scores").objects().mapIndexed { seat, it -> Triple(seat, it.getString("name"), it.getInt("points")) }
    val gains = view.optJSONArray("gains")?.ints()
    val people = scores.sortedByDescending { it.third }.map { (seat, name, points) -> Standing(name, "$points", if (points > 0) 1 + scores.count { it.third > points } else 0, seat, seat == view.optInt("me", -1), gains?.getOrNull(seat) ?: 0) }
    return ScreenBuilder().apply { scores("", people, podium, limit = 3) }.build().getJSONArray("ui").getJSONObject(0)
}

/** Marcador final con quien gana, o el empate. */
@Composable
fun RoomResult(view: JSONObject) {
    val scores = scoresOf(view)
    val best = scores.maxOf { it.points }
    val winner = scores.singleOrNull { it.points == best }
    Cheer()
    Headline(if (winner == null) stringResource(R.string.tie) else stringResource(R.string.winner, winner.name))
    RoomScores(view, podium = true)
}
