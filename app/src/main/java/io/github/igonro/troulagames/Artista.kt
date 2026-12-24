package io.github.igonro.troulagames

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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

data class ArtistaOptions(val fakes: Int = 1, val laps: Int = 2) : Serializable

/** Con más de un tercio de falsos sería imposible saber qué se está dibujando. */
private fun maxFakes(players: Int) = (players / 3).coerceAtLeast(1)

data class Artista(
    val names: List<String>,
    val fakes: Set<Int>,
    val theme: String,
    val word: String,
    /** Trazos que dibuja cada persona. */
    val laps: Int,
    val phase: Phase = Phase.DEAL,
    val player: Int = 0,
    /** Turnos de dibujo que ya han pasado. */
    val turn: Int = 0,
    val revealed: Boolean = false,
    val strokes: List<PenStroke> = emptyList(),
    /** Trazo del turno actual, que todavía se puede repetir. */
    val draft: PenStroke? = null,
    val accused: Int? = null,
    val fakesWin: Boolean = false,
) : Serializable {
    enum class Phase { DEAL, DRAW, VOTE, GUESS, END }

    val fakeNames get() = fakes.sorted().map(names::get)

    /** Lo que hay que dibujar, o nada para los falsos artistas. */
    fun secretOf(player: Int) = if (player in fakes) "" else word

    fun hideAndPass() = if (player == names.lastIndex) {
        copy(revealed = false, player = 0, phase = Phase.DRAW)
    } else {
        copy(revealed = false, player = player + 1)
    }

    /** Pasa a la siguiente persona con el trazo del turno, si lo hay. */
    fun confirmStroke() = copy(
        strokes = strokes + listOfNotNull(draft),
        draft = null,
        player = (player + 1) % names.size,
        turn = turn + 1,
        phase = if (turn + 1 == names.size * laps) Phase.VOTE else Phase.DRAW,
    )

    /** Si se acusa a un inocente ganan los falsos. Si no, aún pueden salvarse adivinando el dibujo. */
    fun accuse(player: Int) =
        if (player in fakes) copy(accused = player, phase = Phase.GUESS) else copy(accused = player, phase = Phase.END, fakesWin = true)

    fun guess(right: Boolean) = copy(phase = Phase.END, fakesWin = right)
}

fun dealArtista(names: List<String>, options: ArtistaOptions, decks: Decks): Artista {
    val word = decks.draw("temas", decks.themed(DrawableThemes))
    val theme = decks.sections(R.raw.temas).entries.first { word in it.value }.key
    val fakes = names.indices.shuffled().take(options.fakes.coerceAtMost(maxFakes(names.size)))
    return Artista(names, fakes.toSet(), theme, cardTitle(word), options.laps)
}

@Composable
fun ArtistaSetup(options: ArtistaOptions, players: Int, onChange: (ArtistaOptions) -> Unit) = Panel {
    val range = 1..maxFakes(players)
    if (range.last > 1) {
        Stepper(stringResource(R.string.artista_fakes), options.fakes.coerceIn(range), range) { onChange(options.copy(fakes = it)) }
    }
    Stepper(stringResource(R.string.artista_laps), options.laps, 1..4) { onChange(options.copy(laps = it)) }
}

/** Con [start] se juega una sola partida ya repartida, que termina en [onEnd]. */
@Composable
fun ArtistaGame(party: Party, onExit: () -> Unit, start: Artista? = null, onEnd: ((Artista) -> Unit)? = null) {
    var state by rememberSaveable { mutableStateOf(start) }
    var options by rememberSaveable { mutableStateOf(ArtistaOptions()) }
    val names = playerNames(party.settings, ArtistaPlayers)

    val current = state
    PlayScreen(
        Game.ARTISTA,
        playing = onEnd != null || (current != null && current.phase != Artista.Phase.END),
        onExit,
        step = current?.phase,
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.start_match), { state = dealArtista(names, options, party.decks) })
                Artista.Phase.DEAL -> if (current.revealed) {
                    BigButton(stringResource(R.string.hide), { state = current.hideAndPass() })
                } else {
                    BigButton(stringResource(R.string.pass_phone_ready, current.names[current.player]), { state = current.copy(revealed = true) })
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
                Artista.Phase.END -> if (onEnd == null) {
                    EndActions({ state = null }, onExit)
                } else {
                    BigButton(stringResource(R.string.next), { onEnd(current) })
                }
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                PlayersPanel(party.settings, ArtistaPlayers)
                ArtistaSetup(options, names.size) { options = it }
            }
            Artista.Phase.DEAL -> if (current.revealed) {
                ArtistaSecret(current.secretOf(current.player), current.theme)
            } else {
                PassPhone(current.names[current.player])
            }
            Artista.Phase.DRAW -> {
                ArtistaTurn(current.player, current.names[current.player])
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
                ArtistaNames(current.names) { state = current.accuse(it) }
            }
            Artista.Phase.GUESS -> {
                Headline(stringResource(R.string.artista_caught, current.names[current.accused!!]))
                Hint(stringResource(R.string.impostor_guess_hint))
                DrawingPad(current.strokes)
                ArtistaNames(current.names)
            }
            Artista.Phase.END -> {
                Cheer()
                ArtistaResult(current.fakesWin, current.names[current.accused!!], current.word, current.fakeNames)
                DrawingPad(current.strokes)
                ArtistaNames(current.names)
            }
        }
    }
}

/** Lo que ve una persona al empezar. Sin [word], es quien finge. */
@Composable
fun ArtistaSecret(word: String, theme: String) {
    WordCard(word.ifEmpty { stringResource(R.string.artista_you) }, Game.ARTISTA.color) {
        Text(stringResource(R.string.impostor_hint, theme))
    }
    Hint(stringResource(if (word.isEmpty()) R.string.artista_secret_fake else R.string.artista_secret))
}

/** A quién le toca, con el color de sus trazos. */
@Composable
fun ArtistaTurn(player: Int, name: String) {
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally), Alignment.CenterVertically) {
        PenDot(player)
        Text(name, style = MaterialTheme.typography.headlineMedium)
    }
}

@Composable
private fun PenDot(player: Int) = Box(Modifier.size(24.dp).background(PenColors[player], CircleShape))

/** De quién es cada color. Con [onPick], además se puede elegir a alguien. */
@Composable
fun ArtistaNames(names: List<String>, onPick: ((Int) -> Unit)? = null) {
    names.indices.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            pair.forEach { player ->
                val content: @Composable RowScope.() -> Unit = {
                    PenDot(player)
                    Text(names[player], Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
                if (onPick == null) {
                    Row(Modifier.weight(1f), Arrangement.Center, Alignment.CenterVertically, content)
                } else {
                    OutlinedButton({ onPick(player) }, Modifier.weight(1f).heightIn(min = 56.dp), shape = CardShape, content = content)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun ArtistaResult(fakesWin: Boolean, accused: String, word: String, fakes: List<String>) {
    Headline(
        if (fakesWin) pluralStringResource(R.plurals.artista_fakes_win, fakes.size) else stringResource(R.string.impostor_group_wins),
    )
    Hint(
        when {
            !fakesWin -> stringResource(R.string.artista_missed)
            accused in fakes -> stringResource(R.string.artista_guessed)
            else -> stringResource(R.string.artista_wrong, accused)
        },
    )
    WordCard(word, Game.ARTISTA.color)
    Hint(pluralStringResource(R.plurals.artista_were, fakes.size, fakes.joinToString(", ")))
}
