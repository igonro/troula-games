package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import java.io.Serializable
import kotlin.random.Random

/** Lugares que se enseñan en la partida del espía. Con todos sería imposible repasarlos. */
private const val SHOWN_PLACES = 24
private val SpyClockPhases = setOf(Impostor.Phase.TALK, Impostor.Phase.VOTE, Impostor.Phase.GUESS)
private val ImpostorPlayers = Game.IMPOSTOR.minPlayers..Game.IMPOSTOR.maxPlayers

enum class ImpostorMode(@param:StringRes val label: Int, @param:StringRes val help: Int) {
    CLASSIC(R.string.impostor_classic, R.string.impostor_classic_help),
    UNDERCOVER(R.string.impostor_undercover, R.string.impostor_undercover_help),
    SPY(R.string.impostor_spy, R.string.impostor_spy_help),
}

/** [UNDERCOVER] tiene una palabra parecida a la del grupo y [BLANK] no tiene ninguna. */
enum class ImpostorRole { INNOCENT, UNDERCOVER, BLANK }

/** Los impostores nunca pueden ser mayoría. */
fun maxImpostors(players: Int) = (players - 1) / 2

fun dealImpostorRoles(mode: ImpostorMode, players: Int, impostors: Int, random: Random = Random): List<ImpostorRole> {
    val chosen = (0 until players).shuffled(random).take(impostors)
    val role = if (mode == ImpostorMode.UNDERCOVER) ImpostorRole.UNDERCOVER else ImpostorRole.BLANK
    return List(players) { if (it in chosen) role else ImpostorRole.INNOCENT }
}

data class ImpostorOptions(
    val mode: ImpostorMode = ImpostorMode.CLASSIC,
    val impostors: Int = 1,
    /** El impostor ve el tema de la palabra. */
    val showHint: Boolean = true,
    val minutes: Int = 6,
) : Serializable

data class Impostor(
    val mode: ImpostorMode,
    val names: List<String>,
    val roles: List<ImpostorRole>,
    val word: String,
    /** Palabra parecida que reciben los encubiertos. */
    val decoy: String,
    /** Pista para quien no tiene palabra. Vacía si se juega sin ella. */
    val hint: String,
    val starter: Int,
    val phase: Phase = Phase.DEAL,
    val player: Int = 0,
    val revealed: Boolean = false,
    val out: List<Int> = emptyList(),
    val groupWins: Boolean = false,
    /** Lugares entre los que está el de la partida del espía. */
    val places: List<String> = emptyList(),
    val seconds: Int = 0,
    val timeUp: Boolean = false,
    /** Si se echa a un inocente, el impostor gana sin seguir jugando. */
    val singleVote: Boolean = false,
) : Serializable {
    enum class Phase { DEAL, TALK, VOTE, OUT, GUESS, END }

    val alive get() = names.indices - out.toSet()
    val impostors get() = names.filterIndexed { player, _ -> roles[player] != ImpostorRole.INNOCENT }

    /** El impostor ha ganado porque quedan pocos inocentes, no por adivinar la palabra. */
    val outnumbered get() = !groupWins && mode != ImpostorMode.SPY && out.isNotEmpty() && roles[out.last()] == ImpostorRole.INNOCENT

    /** Lo que gana cada persona. */
    val points: List<Int>
        get() {
            val caught = mode != ImpostorMode.SPY && out.isNotEmpty() && roles[out.last()] == ImpostorRole.BLANK
            return roles.map { hiddenCoins(it != ImpostorRole.INNOCENT, !groupWins, caught) }
        }

    /** Si quien empezaba está eliminado, empieza la siguiente persona. */
    val nextToTalk get() = names.indices.map { (starter + it) % names.size }.first { it in alive }

    /** Lo que ve cada persona, o nada si no conoce la palabra. */
    fun secretOf(player: Int) = when (roles[player]) {
        ImpostorRole.INNOCENT -> word
        ImpostorRole.UNDERCOVER -> decoy
        ImpostorRole.BLANK -> ""
    }

    fun hideAndPass() = copy(
        revealed = false,
        player = player + 1,
        phase = if (player == names.lastIndex) Phase.TALK else Phase.DEAL,
    )

    fun eliminate(player: Int) = copy(out = out + player, phase = Phase.OUT)

    /**
     * Quien no tenía palabra puede salvarse si la adivina al ser descubierto. El espía no: tiene que arriesgarse antes
     * de que le voten, y el grupo solo tiene una votación.
     */
    fun afterElimination() = when {
        mode == ImpostorMode.SPY -> copy(phase = Phase.END, groupWins = roles[out.last()] == ImpostorRole.BLANK)
        roles[out.last()] == ImpostorRole.BLANK -> copy(phase = Phase.GUESS)
        singleVote -> copy(phase = Phase.END, groupWins = roles[out.last()] != ImpostorRole.INNOCENT)
        else -> keepPlaying()
    }

    fun guess(right: Boolean) = when {
        right -> copy(phase = Phase.END, groupWins = false)
        mode == ImpostorMode.SPY || singleVote -> copy(phase = Phase.END, groupWins = true)
        else -> keepPlaying()
    }

    /** Se acaba el tiempo de la partida del espía y hay que votar ya. */
    fun endTalk() = copy(timeUp = true, phase = Phase.VOTE)

    /** Vuelve a la conversación, o a la votación si ya no queda tiempo. */
    fun resume() = copy(phase = if (timeUp) Phase.VOTE else Phase.TALK)

    /** Empate: no sale nadie. Si no se puede votar más, gana el impostor. */
    fun nobodyOut() = if (timeUp || singleVote) copy(phase = Phase.END, groupWins = false) else copy(phase = Phase.TALK)

    private fun keepPlaying(): Impostor {
        val impostors = alive.count { roles[it] != ImpostorRole.INNOCENT }
        return when {
            impostors == 0 -> copy(phase = Phase.END, groupWins = true)
            impostors * 2 >= alive.size -> copy(phase = Phase.END, groupWins = false)
            else -> copy(phase = Phase.TALK)
        }
    }
}

fun dealImpostor(names: List<String>, options: ImpostorOptions, decks: Decks): Impostor {
    val mode = options.mode
    val impostors = if (mode == ImpostorMode.SPY) 1 else options.impostors.coerceAtMost(maxImpostors(names.size))
    val roles = dealImpostorRoles(mode, names.size, impostors)
    val starter = names.indices.random()
    return when (mode) {
        ImpostorMode.CLASSIC -> {
            val card = decks.draw("temas", decks.cards(R.raw.temas))
            val theme = decks.sections(R.raw.temas).entries.first { (_, words) -> words.any { cardTitle(it) == cardTitle(card) } }.key
            Impostor(mode, names, roles, cardTitle(card), "", if (options.showHint) theme else "", starter)
        }
        ImpostorMode.SPY -> {
            val all = decks.cards(R.raw.lugares)
            val place = decks.draw("lugares", all)
            val places = ((all - place).shuffled().take(SHOWN_PLACES - 1) + place).map(::cardTitle).sorted()
            Impostor(mode, names, roles, cardTitle(place), "", "", starter, places = places, seconds = options.minutes * 60)
        }
        ImpostorMode.UNDERCOVER -> {
            val card = decks.draw("parejas", decks.cards(R.raw.parejas))
            val (word, decoy) = listOf(cardTitle(card), cardDetails(card).first()).shuffled()
            Impostor(mode, names, roles, word, decoy, "", starter)
        }
    }
}

@Composable
fun ImpostorSetup(options: ImpostorOptions, players: Int, onChange: (ImpostorOptions) -> Unit) {
    val mode = options.mode
    Panel {
        Choice(stringResource(R.string.variant), ImpostorMode.entries, mode, { onChange(options.copy(mode = it)) }) { stringResource(it.label) }
        Text(stringResource(mode.help), color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (mode == ImpostorMode.SPY) {
            Stepper(stringResource(R.string.impostor_spy_minutes), options.minutes, 3..15) { onChange(options.copy(minutes = it)) }
        } else {
            // En una sala puede que aún no haya entrado nadie más.
            val range = 1..maxImpostors(players).coerceAtLeast(1)
            if (range.last > 1) Stepper(stringResource(R.string.impostors), options.impostors.coerceIn(range), range) { onChange(options.copy(impostors = it)) }
        }
        if (mode == ImpostorMode.CLASSIC) {
            Toggle(stringResource(R.string.impostor_show_hint), options.showHint) { onChange(options.copy(showHint = it)) }
        }
    }
}

/** Con [start] se juega una sola partida ya repartida, que termina en [onEnd]. */
@Composable
fun ImpostorGame(party: Party, onExit: () -> Unit, start: Impostor? = null, onEnd: ((Impostor) -> Unit)? = null) {
    var state by rememberSaveable { mutableStateOf(start) }
    var options by rememberSaveable { mutableStateOf(ImpostorOptions()) }
    val names = playerNames(party.settings, ImpostorPlayers)

    val current = state
    PlayScreen(
        Game.IMPOSTOR,
        playing = onEnd != null || (current != null && current.phase != Impostor.Phase.END),
        onExit,
        step = current?.phase,
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.start_match), { state = dealImpostor(names, options, party.decks) })
                Impostor.Phase.DEAL -> if (current.revealed) {
                    BigButton(stringResource(R.string.hide), { state = current.hideAndPass() })
                } else {
                    BigButton(stringResource(R.string.pass_phone_ready, current.names[current.player]), { state = current.copy(revealed = true) })
                }
                Impostor.Phase.TALK -> {
                    if (current.mode == ImpostorMode.SPY) {
                        SecondaryButton(
                            stringResource(R.string.impostor_spy_guess),
                            { state = current.copy(phase = Impostor.Phase.GUESS) },
                        )
                    }
                    BigButton(stringResource(R.string.vote), { state = current.copy(phase = Impostor.Phase.VOTE) })
                }
                Impostor.Phase.VOTE -> if (current.timeUp) {
                    SecondaryButton(stringResource(R.string.impostor_spy_no_agreement), { state = current.guess(true) })
                } else {
                    SecondaryButton(stringResource(R.string.keep_talking), { state = current.resume() })
                }
                Impostor.Phase.OUT -> BigButton(stringResource(R.string.next), { state = current.afterElimination() })
                Impostor.Phase.GUESS -> {
                    // Por si se ha tocado sin querer.
                    if (current.mode == ImpostorMode.SPY) {
                        TextButton({ state = current.resume() }, Modifier.fillMaxWidth()) { Text(stringResource(R.string.keep_talking)) }
                    }
                    SecondaryButton(stringResource(R.string.impostor_guess_wrong), { state = current.guess(false) })
                    BigButton(stringResource(R.string.impostor_guess_right), { state = current.guess(true) })
                }
                Impostor.Phase.END -> if (onEnd == null) {
                    EndActions({ state = null }, onExit)
                } else {
                    BigButton(stringResource(R.string.next), { onEnd(current) })
                }
            }
        },
    ) {
        if (current?.mode == ImpostorMode.SPY && current.phase in SpyClockPhases) {
            // Se queda en pantalla para no perder la cuenta, pero solo corre mientras se habla.
            CompositionLocalProvider(LocalPaused provides (LocalPaused.current || current.phase != Impostor.Phase.TALK)) {
                Countdown("spy", current.seconds, party.effects, inMinutes = true) { state = state?.endTalk() }
            }
        }
        when (current?.phase) {
            null -> {
                ImpostorSetup(options, names.size) { options = it }
                PlayersPanel(party.settings, ImpostorPlayers)
            }
            Impostor.Phase.DEAL -> if (current.revealed) {
                ImpostorSecret(current.mode, current.secretOf(current.player), current.hint, "${current.player}")
            } else {
                PassPhone(current.names[current.player], current.player)
            }
            Impostor.Phase.TALK -> {
                Headline(stringResource(R.string.starts, current.names[current.nextToTalk]))
                Hint(stringResource(if (current.mode == ImpostorMode.SPY) R.string.impostor_spy_talk else R.string.impostor_talk))
                if (current.mode == ImpostorMode.SPY) {
                    Hint(stringResource(R.string.impostor_spy_phone))
                    ImpostorPlaces(current.places)
                }
            }
            Impostor.Phase.VOTE -> {
                Headline(stringResource(R.string.vote_title))
                Hint(stringResource(if (current.mode == ImpostorMode.SPY) R.string.impostor_spy_vote else R.string.vote_hint))
                current.alive.forEach { player ->
                    SecondaryButton(current.names[player], { state = current.eliminate(player) })
                }
            }
            Impostor.Phase.OUT -> {
                val player = current.out.last()
                ImpostorOut(current.names[player], current.roles[player])
            }
            Impostor.Phase.GUESS -> {
                val spy = current.mode == ImpostorMode.SPY
                Headline(stringResource(if (spy) R.string.impostor_spy_guess_title else R.string.impostor_guess_title))
                Hint(stringResource(if (spy) R.string.impostor_spy_guess_hint else R.string.impostor_guess_hint))
                if (spy) ImpostorPlaces(current.places)
            }
            Impostor.Phase.END -> ImpostorResult(current.mode, current.groupWins, current.outnumbered, current.word, current.decoy, current.impostors)
        }
    }
}

/** Lo que ve una persona al empezar. Sin [word], es quien no la conoce. */
@Composable
fun ImpostorSecret(mode: ImpostorMode, word: String, theme: String, id: String = word) {
    val isBlank = word.isEmpty()
    val shown = when {
        !isBlank -> word
        mode == ImpostorMode.SPY -> stringResource(R.string.impostor_you_spy)
        else -> stringResource(R.string.impostor_you)
    }
    // Se da la vuelta al enseñarla, como al mirar una carta a escondidas.
    FlipCard(id, Game.IMPOSTOR.color) {
        WordCard(shown, Game.IMPOSTOR.color, deal = false) {
            if (isBlank && theme.isNotEmpty()) Text(stringResource(R.string.impostor_hint, theme), textAlign = TextAlign.Center)
        }
    }
    Hint(
        stringResource(
            when (mode) {
                ImpostorMode.CLASSIC -> if (isBlank) R.string.impostor_secret_blank else R.string.impostor_secret_innocent
                ImpostorMode.SPY -> if (isBlank) R.string.impostor_secret_spy else R.string.impostor_secret_place
                ImpostorMode.UNDERCOVER -> R.string.impostor_secret_undercover
            },
        ),
    )
}

@Composable
fun ImpostorPlaces(places: List<String>) {
    Panel {
        Text(stringResource(R.string.impostor_places), style = MaterialTheme.typography.titleLarge)
        Text(places.joinToString(" · "), style = MaterialTheme.typography.bodyLarge)
    }
}

/** Quién era la persona a la que se ha votado. */
@Composable
fun ImpostorOut(name: String, role: ImpostorRole) {
    Headline(name)
    ImpostorOutWhy(role)
}

@Composable
fun ImpostorOutWhy(role: ImpostorRole) {
    Hint(
        stringResource(
            when (role) {
                ImpostorRole.INNOCENT -> R.string.impostor_was_innocent
                ImpostorRole.UNDERCOVER -> R.string.impostor_was_undercover
                ImpostorRole.BLANK -> R.string.impostor_was_blank
            },
        ),
    )
}

@Composable
fun ImpostorResult(mode: ImpostorMode, groupWins: Boolean, outnumbered: Boolean, word: String, decoy: String, impostors: List<String>) {
    Cheer()
    Headline(
        when {
            groupWins -> stringResource(R.string.impostor_group_wins)
            mode == ImpostorMode.SPY -> stringResource(R.string.impostor_spy_wins)
            else -> pluralStringResource(R.plurals.impostor_impostors_win, impostors.size)
        },
    )
    if (outnumbered) Hint(stringResource(R.string.impostor_outnumbered))
    Answer(word)
    if (decoy.isNotEmpty()) Hint(stringResource(R.string.impostor_decoy, decoy))
    Hint(
        if (mode == ImpostorMode.SPY) {
            stringResource(R.string.impostor_spy_was, impostors.single())
        } else {
            pluralStringResource(R.plurals.impostor_were, impostors.size, impostors.joinToString(", "))
        },
    )
}
