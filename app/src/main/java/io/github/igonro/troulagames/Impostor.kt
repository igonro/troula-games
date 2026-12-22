package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import java.io.Serializable
import kotlin.random.Random

private val ImpostorPlayers = Game.IMPOSTOR.minPlayers..Game.IMPOSTOR.maxPlayers

enum class ImpostorMode(@param:StringRes val label: Int, @param:StringRes val help: Int) {
    CLASSIC(R.string.impostor_classic, R.string.impostor_classic_help),
    UNDERCOVER(R.string.impostor_undercover, R.string.impostor_undercover_help),
    MIXED(R.string.impostor_mixed, R.string.impostor_mixed_help),
    SPY(R.string.impostor_spy, R.string.impostor_spy_help),
}

/** [UNDERCOVER] tiene una palabra parecida a la del grupo y [BLANK] no tiene ninguna. */
enum class ImpostorRole { INNOCENT, UNDERCOVER, BLANK }

/** Los impostores nunca pueden ser mayoría. */
fun maxImpostors(players: Int) = (players - 1) / 2

fun dealImpostorRoles(mode: ImpostorMode, players: Int, impostors: Int, random: Random = Random): List<ImpostorRole> {
    val chosen = (0 until players).shuffled(random).take(impostors)
    return List(players) { player ->
        when (val order = chosen.indexOf(player)) {
            -1 -> ImpostorRole.INNOCENT
            else -> when (mode) {
                ImpostorMode.CLASSIC, ImpostorMode.SPY -> ImpostorRole.BLANK
                ImpostorMode.UNDERCOVER -> ImpostorRole.UNDERCOVER
                ImpostorMode.MIXED -> if (order % 2 == 0) ImpostorRole.BLANK else ImpostorRole.UNDERCOVER
            }
        }
    }
}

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
) : Serializable {
    enum class Phase { DEAL, TALK, VOTE, OUT, GUESS, END }

    val alive get() = names.indices - out.toSet()

    fun hideAndPass() = copy(
        revealed = false,
        player = player + 1,
        phase = if (player == names.lastIndex) Phase.TALK else Phase.DEAL,
    )

    fun eliminate(player: Int) = copy(out = out + player, phase = Phase.OUT)

    /** Quien no tenía palabra puede salvarse si la adivina al ser descubierto. */
    fun afterElimination() = if (roles[out.last()] == ImpostorRole.BLANK) copy(phase = Phase.GUESS) else keepPlaying()

    fun guess(right: Boolean) = when {
        right -> copy(phase = Phase.END, groupWins = false)
        mode == ImpostorMode.SPY -> copy(phase = Phase.END, groupWins = true)
        else -> keepPlaying()
    }

    private fun keepPlaying(): Impostor {
        val impostors = alive.count { roles[it] != ImpostorRole.INNOCENT }
        return when {
            impostors == 0 -> copy(phase = Phase.END, groupWins = true)
            impostors * 2 >= alive.size -> copy(phase = Phase.END, groupWins = false)
            else -> copy(phase = Phase.TALK)
        }
    }
}

@Composable
fun ImpostorGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Impostor?>(null) }
    var mode by rememberSaveable { mutableStateOf(ImpostorMode.CLASSIC) }
    var chosenImpostors by rememberSaveable { mutableIntStateOf(1) }
    var showHint by rememberSaveable { mutableStateOf(true) }
    val names = playerNames(party.settings, ImpostorPlayers)
    val impostorRange = (if (mode == ImpostorMode.MIXED) 2 else 1)..maxImpostors(names.size)
    val impostors = if (mode == ImpostorMode.SPY || impostorRange.isEmpty()) 1 else chosenImpostors.coerceIn(impostorRange)

    fun deal(): Impostor {
        val roles = dealImpostorRoles(mode, names.size, impostors)
        val starter = names.indices.random()
        return when (mode) {
            ImpostorMode.CLASSIC -> {
                val themes = party.decks.sections(R.raw.temas)
                val card = party.decks.draw("temas", party.decks.cards(R.raw.temas))
                val theme = themes.entries.first { (_, words) -> words.any { cardTitle(it) == cardTitle(card) } }.key
                Impostor(mode, names, roles, cardTitle(card), "", if (showHint) theme else "", starter)
            }
            ImpostorMode.SPY -> {
                val card = party.decks.draw("lugares", party.decks.cards(R.raw.lugares))
                Impostor(mode, names, roles, cardTitle(card), "", "", starter)
            }
            else -> {
                val card = party.decks.draw("parejas", party.decks.cards(R.raw.parejas))
                val (word, decoy) = listOf(cardTitle(card), cardDetails(card).first()).shuffled()
                Impostor(mode, names, roles, word, decoy, "", starter)
            }
        }
    }

    val current = state
    PlayScreen(
        Game.IMPOSTOR,
        playing = current != null && current.phase != Impostor.Phase.END,
        onExit,
        step = current?.phase,
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.play), { state = deal() }, enabled = !impostorRange.isEmpty())
                Impostor.Phase.DEAL -> if (current.revealed) {
                    BigButton(stringResource(R.string.hide), { state = current.hideAndPass() })
                } else {
                    BigButton(stringResource(R.string.i_am, current.names[current.player]), { state = current.copy(revealed = true) })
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
                Impostor.Phase.VOTE ->
                    SecondaryButton(stringResource(R.string.keep_talking), { state = current.copy(phase = Impostor.Phase.TALK) })
                Impostor.Phase.OUT -> BigButton(stringResource(R.string.next), { state = current.afterElimination() })
                Impostor.Phase.GUESS -> {
                    SecondaryButton(stringResource(R.string.impostor_guess_wrong), { state = current.guess(false) })
                    BigButton(stringResource(R.string.impostor_guess_right), { state = current.guess(true) })
                }
                Impostor.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                Panel {
                    Choice(stringResource(R.string.mode), ImpostorMode.entries, mode, { mode = it }) { stringResource(it.label) }
                    Text(stringResource(mode.help), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    when {
                        mode == ImpostorMode.SPY -> Unit
                        impostorRange.isEmpty() ->
                            Text(stringResource(R.string.impostor_mixed_players), color = MaterialTheme.colorScheme.error)
                        else -> Stepper(stringResource(R.string.impostors), impostors, impostorRange) { chosenImpostors = it }
                    }
                    if (mode == ImpostorMode.CLASSIC) {
                        Toggle(stringResource(R.string.impostor_show_hint), showHint) { showHint = it }
                    }
                }
                PlayersPanel(party.settings, ImpostorPlayers)
            }
            Impostor.Phase.DEAL -> if (current.revealed) SecretWord(current) else PassPhone(current.names[current.player])
            Impostor.Phase.TALK -> {
                Headline(stringResource(R.string.starts, current.names[current.starter.nextAlive(current)]))
                Hint(stringResource(if (current.mode == ImpostorMode.SPY) R.string.impostor_spy_talk else R.string.impostor_talk))
                if (current.mode == ImpostorMode.SPY) {
                    Panel {
                        Text(stringResource(R.string.impostor_places), style = MaterialTheme.typography.titleLarge)
                        Text(party.decks.cards(R.raw.lugares).joinToString(" · ", transform = ::cardTitle))
                    }
                }
            }
            Impostor.Phase.VOTE -> {
                Headline(stringResource(R.string.vote_title))
                Hint(stringResource(R.string.vote_hint))
                current.alive.forEach { player ->
                    SecondaryButton(current.names[player], { state = current.eliminate(player) })
                }
            }
            Impostor.Phase.OUT -> {
                val player = current.out.last()
                Headline(current.names[player])
                Hint(
                    stringResource(
                        when (current.roles[player]) {
                            ImpostorRole.INNOCENT -> R.string.impostor_was_innocent
                            ImpostorRole.UNDERCOVER -> R.string.impostor_was_undercover
                            ImpostorRole.BLANK -> R.string.impostor_was_blank
                        },
                    ),
                )
            }
            Impostor.Phase.GUESS -> {
                Headline(stringResource(R.string.impostor_guess_title))
                Hint(stringResource(R.string.impostor_guess_hint))
            }
            Impostor.Phase.END -> ImpostorResult(current)
        }
    }
}

/** Si quien empezaba está eliminado, empieza la siguiente persona. */
private fun Int.nextAlive(game: Impostor) = (this until this + game.names.size).map { it % game.names.size }.first { it in game.alive }

@Composable
private fun SecretWord(game: Impostor) {
    val color = Game.IMPOSTOR.color
    when (game.roles[game.player]) {
        ImpostorRole.INNOCENT -> WordCard(game.word, color)
        ImpostorRole.UNDERCOVER -> WordCard(game.decoy, color)
        ImpostorRole.BLANK -> WordCard(
            stringResource(if (game.mode == ImpostorMode.SPY) R.string.impostor_you_spy else R.string.impostor_you),
            color,
        ) {
            if (game.hint.isNotEmpty()) Text(stringResource(R.string.impostor_hint, game.hint), textAlign = TextAlign.Center)
        }
    }
    Hint(
        stringResource(
            when {
                game.roles[game.player] == ImpostorRole.BLANK -> R.string.impostor_secret_blank
                game.mode == ImpostorMode.CLASSIC || game.mode == ImpostorMode.SPY -> R.string.impostor_secret_innocent
                else -> R.string.impostor_secret_undercover
            },
        ),
    )
}

@Composable
private fun ImpostorResult(game: Impostor) {
    val impostors = game.names.filterIndexed { player, _ -> game.roles[player] != ImpostorRole.INNOCENT }
    Headline(
        if (game.groupWins) {
            stringResource(R.string.impostor_group_wins)
        } else {
            pluralStringResource(R.plurals.impostor_impostors_win, impostors.size)
        },
    )
    WordCard(game.word, Game.IMPOSTOR.color)
    Panel {
        if (game.decoy.isNotEmpty()) {
            Text(stringResource(R.string.impostor_decoy, game.decoy), style = MaterialTheme.typography.bodyLarge)
        }
        Text(
            pluralStringResource(R.plurals.impostor_were, impostors.size, impostors.joinToString(", ")),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}
