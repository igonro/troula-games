package io.github.igonro.troulagames

import android.app.Application
import android.content.Context
import android.content.res.Resources
import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import androidx.lifecycle.ViewModel
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Lo que comparten todas las partidas. Sobrevive a los cambios de configuración, como el tema o el idioma. */
class Party(private val application: Application) : ViewModel() {
    val settings = Settings(application)
    val decks = Decks(application)
    val effects = Effects(application, settings)
    val updater = Updater(application, viewModelScope)
    val wifi = RoomWifi(application, viewModelScope)

    /** Sala de varios móviles en la que está este. */
    var room by mutableStateOf<Room?>(null)
        private set
    var roomOptions by mutableStateOf(RoomOptions())

    /** Palabras que escriben los bots. Se leen la primera vez que hacen falta. */
    private val spareWords by lazy { decks.themed(emptySet()).map(::cardTitle).distinct() }
    private val defaultCharacters by lazy { exampleCharacters(application) }
    fun botWords() = spareWords

    /** Partida que se juega pasando este móvil, si es de uno de los juegos de [Tables]. */
    var table by mutableStateOf<OnePhoneTable?>(null)
    private var announcement: RoomAnnouncement? = null
    private var advert: Job? = null

    /** Entrada por internet a la sala de este móvil. */
    var online by mutableStateOf<OnlineRoom?>(null)
        private set

    /** Invitación con la que se ha entrado en la sala, si ha sido por internet. */
    var joined: Invitation? = null
        private set

    /** Invitación que se ha abierto y a la que aún no se ha respondido. */
    var invited by mutableStateOf<Invitation?>(null)

    /** El [linkCode] de un personaje cuyo enlace se acaba de abrir. */
    var gift by mutableStateOf<String?>(null)

    init {
        // La versión de desarrollo se instala aparte y no se puede actualizar desde GitHub.
        if (!BuildConfig.DEBUG) updater.checkIfDue()
    }

    /** El código de una sala pública lo ve cualquiera, así que solo vale para ella. */
    fun createRoom(access: Access = Access.PRIVATE) =
        openRoom(Handover(access, emptyList(), 0, Invitation(if (access == Access.PUBLIC) newRoomCode() else settings.roomCode(), settings.mailbox.ifEmpty { pageMailbox(settings.webPage) })))

    /** Entre desconocidos, lo normal es que no se oigan. Se puede cambiar al preparar la partida. */
    private fun expectVoice(access: Access) {
        roomOptions = roomOptions.copy(esmorga = roomOptions.esmorga.copy(voice = access != Access.PUBLIC))
    }

    private fun openRoom(handover: Handover) {
        leaveRoom()
        expectVoice(handover.access)
        val host = HostRoom(settings.profile, handover = handover, botCharacters = defaultCharacters) { webFile(application, it) }
        host.onHandedOver = ::follow
        room = host
        announceLocally()
        val invitation = handover.invitation ?: return createRoom(handover.access)
        val entrance = OnlineRoom(application, host, invitation, settings.webPage) { onlinePage(application) }
        online = entrance
        advert = viewModelScope.launch { snapshotFlow { advertOf(host, invitation) }.collect(entrance::announce) }
        RoomService.start(application)
    }

    fun announceLocally() {
        if (room is HostRoom && announcement == null && canUseLocalNetwork(application)) {
            announcement = RoomAnnouncement(application, settings.profile.name)
        }
    }

    private fun advertOf(room: HostRoom, invitation: Invitation): PublicRoom? {
        if (room.access != Access.PUBLIC) return null
        val state = room.state ?: return null
        // Los bots dejan su sitio a quien entre.
        return PublicRoom(invitation, state.players.first().name, state.players.first().avatar, state.players.count { !it.bot }, MAX_ROOM_PLAYERS, state.game?.let { application.getString(it.title) }.orEmpty())
    }

    fun changeAccess(access: Access) {
        (room as? HostRoom)?.access = access
        if (access == Access.PUBLIC) settings.forgetRoomCode()
        expectVoice(access)
    }

    fun offerHost(player: Int) {
        (room as? HostRoom)?.offerHost(player, online?.takeIf { it.link != null }?.invitation)
    }

    /** La sala la lleva ya otro móvil: este entra en ella como los demás. El código ya no es suyo. */
    private fun follow(address: String?) {
        val invitation = online?.invitation
        settings.forgetRoomCode()
        if (address != null) join(LocalDialer(address, patient = true)) else if (invitation != null) joinRoom(invitation)
    }

    /** Ahora la sala la lleva este móvil. Con el mismo código, los demás vuelven solos. */
    private fun promoted(handover: Handover) {
        handover.invitation?.takeIf { handover.access != Access.PUBLIC }?.let { settings.adoptRoomCode(it.code) }
        openRoom(handover)
    }

    /** Por internet se llega igual que antes, porque el código es el mismo. Por la red local ha cambiado la dirección. */
    private fun moved(handover: Handover, address: String): Dialer? = when {
        joined != null -> null
        address.isNotEmpty() -> LocalDialer(address, patient = true)
        else -> handover.invitation?.let { OnlineDialer(application, it) }
    }

    fun joinRoom(address: String) = join(LocalDialer(address))

    fun joinWifi(info: WifiTicket) {
        leaveRoom()
        wifi.connect(info) {
            room = GuestRoom(LocalDialer(info.address, wifi = wifi), settings.profile, settings.deviceId, ::moved, ::promoted)
        }
    }

    fun joinRoom(invitation: Invitation) {
        join(OnlineDialer(application, invitation))
        joined = invitation
    }

    private fun join(dialer: Dialer) {
        leaveRoom()
        room = GuestRoom(dialer, settings.profile, settings.deviceId, ::moved, ::promoted)
    }

    /** Si [invitation] es de la sala en la que ya está este móvil. */
    fun isIn(invitation: Invitation) = room != null && invitation.code == (online?.invitation ?: joined)?.code

    fun leaveRoom() {
        wifi.close()
        advert?.cancel()
        advert = null
        announcement?.stop()
        announcement = null
        room?.close()
        room = null
        online?.close()
        online = null
        joined = null
        RoomService.stop(application)
    }

    override fun onCleared() {
        effects.silence()
        leaveRoom()
    }
}

/**
 * Mazos incluidos en la app. Cada archivo tiene una carta por línea y, si hace falta, secciones que empiezan por «# ».
 * Recuerda las cartas que ya han salido para no repetirlas hasta agotar el mazo.
 */
class Decks(private val context: Context) {
    private val seen = context.getSharedPreferences("decks", Context.MODE_PRIVATE)
    private val loaded = HashMap<Int, Map<String, List<String>>>()

    val resources: Resources get() = context.resources
    fun text(@StringRes id: Int) = context.getString(id)

    /** Las instrucciones básicas, sin los apartados de cada modalidad. */
    fun steps(game: Game) = rulesSections(context.resources.getStringArray(game.steps).toList()).first().steps

    fun sections(@RawRes file: Int): Map<String, List<String>> = loaded.getOrPut(file) {
        context.resources.openRawResource(file).bufferedReader().useLines(::parseDeck)
    }

    /** Todas las cartas del archivo, sin distinguir secciones. */
    fun cards(@RawRes file: Int): List<String> = sections(file).values.flatten()

    /** Palabras de los temas elegidos, o de todos si no hay ninguno. */
    fun themed(themes: Set<String>) = sections(R.raw.temas).filterKeys { themes.isEmpty() || it in themes }.values.flatten()

    /** Saca una carta al azar. [name] identifica el mazo entre partidas. */
    fun draw(name: String, cards: List<String>) = draw(name, cards, 1).first()

    /** Saca varias cartas distintas. [key] es lo que se guarda para recordar cada una. */
    fun draw(name: String, cards: List<String>, count: Int, key: (String) -> String = ::cardTitle): List<String> {
        val used = seen.getStringSet(name, null).orEmpty()
        // Las versiones anteriores guardaban algunas cartas enteras.
        val (repeated, fresh) = cards.shuffled().partition { key(it) in used || it in used }
        val drawn = (fresh + repeated).take(count)
        val kept = if (fresh.size < count) used - cards.map(key).toSet() - cards.toSet() else used
        seen.edit { putStringSet(name, kept + drawn.map(key)) }
        return drawn
    }
}

fun parseDeck(lines: Sequence<String>): Map<String, List<String>> {
    val sections = LinkedHashMap<String, MutableList<String>>()
    var section = ""
    for (line in lines) {
        when {
            line.isBlank() -> Unit
            line.startsWith("# ") -> section = line.drop(2).trim()
            else -> sections.getOrPut(section) { mutableListOf() } += line.trim()
        }
    }
    return sections
}

/** Las cartas con más datos los separan del título con dos puntos. */
fun cardTitle(card: String) = capitalized(card.substringBefore(':'))

fun cardDetails(card: String) = card.substringAfter(':', "").split(',').map(::capitalized).filter(String::isNotEmpty)

private fun capitalized(text: String) = text.trim().replaceFirstChar(Char::uppercase)
