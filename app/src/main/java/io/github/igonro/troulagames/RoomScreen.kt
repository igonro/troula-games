package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject

/** Juegos de sala en los que se elige cuántas rondas se juegan. */
private val GamesWithRounds = setOf(Game.PISTA, Game.RESPUESTAS, Game.CATEGORIAS, Game.DIBUJA)

/** Juego elegido en la sala y cómo se juega. Se conserva para la siguiente partida. */
data class RoomOptions(
    val game: Game? = null,
    val rounds: Int = 5,
    val impostor: ImpostorOptions = ImpostorOptions(),
    val artista: ArtistaOptions = ArtistaOptions(),
    val esmorga: EsmorgaOptions = EsmorgaOptions(),
    val quiz: QuizOptions = QuizOptions(),
) {
    // En Dibuja y adivina, en cada ronda dibujan todas las personas.
    fun choose(game: Game) = copy(game = game, rounds = if (game == Game.DIBUJA) 2 else 5)
}

/** Lo que necesita la pantalla de una partida de varios móviles. */
data class RoomPlay(
    val party: Party,
    val view: JSONObject,
    val you: Int,
    val isHost: Boolean,
    val hostName: String,
    val send: (JSONObject) -> Unit,
    /** Termina la partida para todos. Solo puede hacerlo el anfitrión. */
    val onEnd: () -> Unit,
    /** Empieza otra igual con quienes sigan en la sala. Solo puede hacerlo el anfitrión. */
    val onAgain: () -> Unit,
    val onLeave: () -> Unit,
    /** Si es un minijuego del Modo Esmorga. Al terminar se vuelve al tablero. */
    val onBoard: Boolean = false,
)

@Composable
fun RoomScreen(party: Party, onExit: () -> Unit) {
    val room = party.room
    val state = room?.state
    val message = when (room?.status) {
        null, Room.Status.CLOSED -> R.string.room_closed
        Room.Status.UNREACHABLE -> if (room is HostRoom) R.string.room_failed else R.string.room_unreachable
        Room.Status.OTHER_VERSION -> R.string.room_other_version
        Room.Status.FULL -> R.string.room_full
        else -> null
    }
    // Conserva lo que se estaba escribiendo o dibujando si se pierde la conexión un momento.
    val saved = rememberSaveableStateHolder()
    val leave = {
        party.leaveRoom()
        onExit()
    }
    when {
        message != null -> DetailScreen(stringResource(R.string.lobby_title), leave) {
            Hint(stringResource(message))
            BigButton(stringResource(R.string.back), leave)
        }
        state == null || room.status == Room.Status.RECONNECTING -> LeaveGuard(playing = state != null, leave) { askLeave ->
            DetailScreen(stringResource(R.string.lobby_title), askLeave) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Text(stringResource(if (state == null) R.string.room_connecting else R.string.room_reconnecting))
                }
            }
        }
        state.game == null -> Lobby(party, room, state, leave)
        state.view == null -> LeaveGuard(playing = true, leave) { askLeave ->
            DetailScreen(stringResource(R.string.lobby_title), askLeave) { Hint(stringResource(R.string.room_wait_game)) }
        }
        else -> {
            val play = RoomPlay(
                party,
                state.view,
                state.you,
                isHost = room is HostRoom,
                hostName = state.players.first().name,
                send = room::act,
                onEnd = { (room as? HostRoom)?.endGame() },
                onAgain = {
                    (room as? HostRoom)?.run {
                        endGame()
                        // Si ya no hay gente suficiente, se queda en la sala.
                        if (canPlay(party.roomOptions, room.state)) play(party)
                    }
                },
                onLeave = leave,
            )
            saved.SaveableStateProvider(state.match) { RoomGameScreen(state.game, play) }
        }
    }
}

@Composable
fun RoomGameScreen(game: Game, play: RoomPlay) = when (game) {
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
    Game.FRENTE, Game.SINTONIA -> error("$game no se juega con varios móviles")
}

private fun canPlay(options: RoomOptions, state: RoomState?): Boolean {
    val game = options.game ?: return false
    val players = state?.players?.size ?: return false
    return players in game.minPlayers..game.maxPlayers && (game != Game.ESMORGA || esmorgaGames(RoomMinis, options.esmorga, players).isNotEmpty())
}

private fun HostRoom.play(party: Party) {
    val options = party.roomOptions
    val game = options.game ?: return
    start(game) { names -> createRoomGame(game, names, options, party.decks) }
}

private fun createRoomGame(game: Game, names: List<String>, options: RoomOptions, decks: Decks): RoomGame = when (game) {
    Game.ESMORGA -> {
        val games = esmorgaGames(RoomMinis, options.esmorga, names.size)
        val start = startEsmorga(names, options.esmorga.copy(teams = esmorgaTeams(options.esmorga, names.size)), games)
        EsmorgaRoom(start, games, { StarQuizRoom(names, it.active, it.side.members, drawQuestion(decks)) }) { createRoomMini(it, decks) }
    }
    Game.TELEFONO -> TelefonoRoom(names)
    Game.RESPUESTAS -> RespuestasRoom(names, options.rounds) { decks.draw("curiosidades", decks.cards(R.raw.curiosidades)) }
    Game.REBANO -> RebanoRoom(names) { decks.draw("rebano", decks.cards(R.raw.rebano)) }
    Game.DIBUJA -> DibujaRoom(names, options.rounds) { cardTitle(decks.draw("temas", decks.themed(DrawingThemes))) }
    Game.ALDEA -> AldeaRoom(names, roomRoles(names.size).shuffled())
    Game.PREGUNTAS, Game.GATILLO -> QuizRoom(names, race = game == Game.GATILLO, options.quiz.count, options.quiz.seconds) {
        drawQuestion(decks, options.quiz.categories)
    }
    Game.PISTA -> PistaRoom(names, options.rounds) { cardTitle(decks.draw("temas", decks.themed(SimpleThemes))) }
    Game.CATEGORIAS -> CategoriasRoom(names, options.rounds) { count -> decks.draw("basta", decks.cards(R.raw.basta), count) }
    Game.CAOS -> CaosRoom(names.size) { count -> decks.draw("mandos", decks.cards(R.raw.mandos), count) }
    Game.IMPOSTOR -> ImpostorRoom(dealImpostor(names, options.impostor, decks))
    Game.ARTISTA -> ArtistaRoom(dealArtista(names, options.artista, decks))
    Game.CODIGO -> CodigoRoom(names) { codeWords(decks) }
    else -> error("$game no se juega con varios móviles")
}

@Composable
private fun Lobby(party: Party, room: Room, state: RoomState, onLeave: () -> Unit) = LeaveGuard(playing = true, onLeave) { askLeave ->
    val options = party.roomOptions
    val game = options.game
    DetailScreen(stringResource(R.string.lobby_title), askLeave) {
        Panel {
            Text(stringResource(R.string.lobby_players), style = MaterialTheme.typography.titleLarge)
            state.players.forEachIndexed { index, player ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_phone), null)
                    Text(player.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    if (index == 0) Text(stringResource(R.string.lobby_host), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (room is HostRoom && state.players.size == 1) {
                Text(stringResource(R.string.lobby_waiting), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (room !is HostRoom) {
            Hint(stringResource(R.string.lobby_guest, state.players.first().name))
            return@DetailScreen
        }
        val addresses = remember(state.players.size) { localAddresses() }
        if (addresses.isEmpty()) Hint(stringResource(R.string.lobby_no_network)) else Invitation(addresses)
        Panel {
            Choice(stringResource(R.string.lobby_choose_game), Game.entries.filter { it.playsInRoom }, game, { party.roomOptions = options.choose(it!!) }) {
                it?.let { game -> stringResource(game.title) }.orEmpty()
            }
            if (game == null) return@Panel
            PlayersFact(game)
            if (game in GamesWithRounds) {
                Stepper(stringResource(R.string.rounds), options.rounds, 1..15) { party.roomOptions = options.copy(rounds = it) }
            }
        }
        when (game) {
            Game.IMPOSTOR -> ImpostorSetup(options.impostor, state.players.size) { party.roomOptions = options.copy(impostor = it) }
            Game.ESMORGA -> EsmorgaSetup(options.esmorga, state.players.map { it.name }, RoomMinis) { party.roomOptions = options.copy(esmorga = it) }
            Game.ARTISTA -> ArtistaSetup(options.artista, state.players.size) { party.roomOptions = options.copy(artista = it) }
            Game.PREGUNTAS, Game.GATILLO -> QuizSetup(options.quiz) { party.roomOptions = options.copy(quiz = it) }
            else -> Unit
        }
        if (game != null) RulesButton(game)
        BigButton(stringResource(R.string.play), { room.play(party) }, enabled = canPlay(options, state))
    }
}

/** Cómo entrar desde un iPhone o sin la aplicación, y a mano si la sala no aparece. */
@Composable
private fun Invitation(addresses: List<String>) = Panel {
    val urls = addresses.map { "http://$it:$ROOM_PORT" }
    Text(stringResource(R.string.lobby_web), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.lobby_web_help))
    Box(Modifier.fillMaxWidth(), Alignment.Center) { QrCode(urls.first(), stringResource(R.string.lobby_qr)) }
    urls.forEach {
        SelectionContainer { Text(it, Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium) }
    }
    Text(
        stringResource(R.string.lobby_address, addresses.joinToString(" · ")),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RulesButton(game: Game) {
    var reading by rememberSaveable { mutableStateOf(false) }
    SecondaryButton(stringResource(R.string.game_how_to_play), { reading = true })
    if (reading) RulesDialog(game) { reading = false }
}

/** Ya se ha respondido y faltan otras personas. */
@Composable
fun Waiting(names: List<String>) {
    Headline(stringResource(R.string.room_waiting))
    Hint(names.joinToString(", "))
}

/** Permite al anfitrión seguir si alguien se ha ido o tarda demasiado. */
@Composable
fun ForceButton(play: RoomPlay) {
    if (play.isHost) SecondaryButton(stringResource(R.string.room_force), { play.send(JSONObject().put("force", true)) })
}

@Composable
fun RoomEndActions(play: RoomPlay, onAgain: () -> Unit = play.onAgain) {
    if (play.onBoard) {
        HostNext(play)
    } else if (play.isHost) {
        BigButton(stringResource(R.string.play_again), onAgain)
        SecondaryButton(stringResource(R.string.room_back), play.onEnd)
    } else {
        Hint(stringResource(R.string.host_continues, play.hostName))
    }
}

/** El anfitrión marca el ritmo y los demás esperan. */
@Composable
fun HostNext(play: RoomPlay, label: Int = R.string.next) {
    if (play.isHost) {
        BigButton(stringResource(label), { play.send(JSONObject().put("next", true)) })
    } else {
        Hint(stringResource(R.string.host_continues, play.hostName))
    }
}

/** Se vota en persona y el anfitrión marca el resultado. */
@Composable
fun RoomVoteHint(play: RoomPlay) =
    Hint(if (play.isHost) stringResource(R.string.vote_hint) else stringResource(R.string.room_vote_hint, play.hostName))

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
fun RoomScores(view: JSONObject) = Scoreboard(scoresOf(view))

/** Marcador final con quien gana, o el empate. */
@Composable
fun RoomResult(view: JSONObject) {
    val scores = scoresOf(view)
    val best = scores.maxOf { it.points }
    val winner = scores.singleOrNull { it.points == best }
    Headline(if (winner == null) stringResource(R.string.tie) else stringResource(R.string.winner, winner.name))
    RoomScores(view)
}
