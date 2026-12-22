package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import java.io.Serializable

private val ArtistaPlayers = Game.ARTISTA.minPlayers..Game.ARTISTA.maxPlayers

/** Temas que se pueden dibujar entre varios. */
val DrawableThemes = setOf("Animales", "Comida", "Objetos", "Lugares", "Transporte")

data class Artista(
    val names: List<String>,
    val fakes: Set<Int>,
    val theme: String,
    val word: String,
    /** Trazos que dibuja cada persona. */
    val laps: Int,
    val phase: Phase = Phase.DEAL,
    val player: Int = 0,
    val revealed: Boolean = false,
    val strokes: List<PenStroke> = emptyList(),
    /** Trazo del turno actual, que todavía se puede repetir. */
    val draft: PenStroke? = null,
    val accused: Int? = null,
    val fakesWin: Boolean = false,
) : Serializable {
    enum class Phase { DEAL, DRAW, VOTE, GUESS, END }

    fun hideAndPass() = if (player == names.lastIndex) {
        copy(revealed = false, player = 0, phase = Phase.DRAW)
    } else {
        copy(revealed = false, player = player + 1)
    }

    fun confirmStroke(): Artista {
        val drawn = strokes + listOfNotNull(draft)
        val done = drawn.size == names.size * laps
        return copy(strokes = drawn, draft = null, player = (player + 1) % names.size, phase = if (done) Phase.VOTE else Phase.DRAW)
    }

    /** Si se acusa a un inocente ganan los falsos. Si no, aún pueden salvarse adivinando el dibujo. */
    fun accuse(player: Int) =
        if (player in fakes) copy(accused = player, phase = Phase.GUESS) else copy(accused = player, phase = Phase.END, fakesWin = true)

    fun guess(right: Boolean) = copy(phase = Phase.END, fakesWin = right)
}

@Composable
fun ArtistaGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Artista?>(null) }
    var laps by rememberSaveable { mutableIntStateOf(2) }
    var chosenFakes by rememberSaveable { mutableIntStateOf(1) }
    val names = playerNames(party.settings, ArtistaPlayers)
    // Con más de un tercio de falsos sería imposible saber qué se está dibujando.
    val fakesRange = 1..(names.size / 3)
    val fakes = chosenFakes.coerceIn(fakesRange)

    fun deal(): Artista {
        val word = party.decks.draw("temas", party.decks.themed(DrawableThemes))
        val theme = party.decks.sections(R.raw.temas).entries.first { word in it.value }.key
        return Artista(names, names.indices.shuffled().take(fakes).toSet(), theme, cardTitle(word), laps)
    }

    val current = state
    PlayScreen(
        Game.ARTISTA,
        playing = current != null && current.phase != Artista.Phase.END,
        onExit,
        step = current?.phase,
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.play), { state = deal() })
                Artista.Phase.DEAL -> if (current.revealed) {
                    BigButton(stringResource(R.string.hide), { state = current.hideAndPass() })
                } else {
                    BigButton(stringResource(R.string.i_am, current.names[current.player]), { state = current.copy(revealed = true) })
                }
                Artista.Phase.DRAW -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton(
                        stringResource(R.string.undo),
                        { state = current.copy(draft = null) },
                        Modifier.weight(1f),
                        enabled = current.draft != null,
                    )
                    BigButton(
                        stringResource(R.string.done),
                        { state = current.confirmStroke() },
                        Modifier.weight(1f),
                        enabled = current.draft != null,
                    )
                }
                Artista.Phase.VOTE -> Unit
                Artista.Phase.GUESS -> {
                    SecondaryButton(stringResource(R.string.impostor_guess_wrong), { state = current.guess(false) })
                    BigButton(stringResource(R.string.impostor_guess_right), { state = current.guess(true) })
                }
                Artista.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                PlayersPanel(party.settings, ArtistaPlayers)
                Panel {
                    if (fakesRange.last > 1) Stepper(stringResource(R.string.artista_fakes), fakes, fakesRange) { chosenFakes = it }
                    Stepper(stringResource(R.string.artista_laps), laps, 1..4) { laps = it }
                }
            }
            Artista.Phase.DEAL -> when {
                !current.revealed -> PassPhone(current.names[current.player])
                current.player in current.fakes -> {
                    WordCard(stringResource(R.string.artista_you), Game.ARTISTA.color) {
                        Text(stringResource(R.string.impostor_hint, current.theme))
                    }
                    Hint(stringResource(R.string.artista_secret_fake))
                }
                else -> {
                    WordCard(current.word, Game.ARTISTA.color) { Text(stringResource(R.string.impostor_hint, current.theme)) }
                    Hint(stringResource(R.string.artista_secret))
                }
            }
            Artista.Phase.DRAW -> {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
                    Box(Modifier.size(24.dp).background(PenColors[current.player], CircleShape))
                    Text(current.names[current.player], style = MaterialTheme.typography.headlineMedium)
                }
                DrawingPad(
                    current.strokes + listOfNotNull(current.draft),
                    pen = current.player,
                    onStroke = if (current.draft == null) ({ state = current.copy(draft = it) }) else null,
                )
                Hint(stringResource(R.string.artista_draw))
            }
            Artista.Phase.VOTE -> {
                Headline(stringResource(R.string.vote_title))
                DrawingPad(current.strokes)
                Hint(stringResource(R.string.vote_hint))
                current.names.forEachIndexed { player, name ->
                    SecondaryButton(name, { state = current.accuse(player) })
                }
            }
            Artista.Phase.GUESS -> {
                Headline(stringResource(R.string.artista_caught, current.names[current.accused!!]))
                Hint(stringResource(R.string.impostor_guess_hint))
                DrawingPad(current.strokes)
            }
            Artista.Phase.END -> {
                val fakeNames = current.fakes.sorted().map { current.names[it] }
                Headline(
                    if (current.fakesWin) {
                        pluralStringResource(R.plurals.artista_fakes_win, fakeNames.size)
                    } else {
                        stringResource(R.string.impostor_group_wins)
                    },
                )
                WordCard(current.word, Game.ARTISTA.color)
                Hint(pluralStringResource(R.plurals.artista_were, fakeNames.size, fakeNames.joinToString(", ")))
                DrawingPad(current.strokes)
            }
        }
    }
}
