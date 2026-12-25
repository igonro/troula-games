package io.github.igonro.troulagames

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import java.io.Serializable

private val BombaPlayers = Game.BOMBA.minPlayers..Game.BOMBA.maxPlayers

/** Sin las letras por las que empiezan pocas palabras. */
private const val LETTERS = "ABCDEFGILMNOPRSTV"

enum class BombaMode(@param:StringRes val label: Int, @param:StringRes val help: Int) {
    CATEGORIES(R.string.bomba_categories, R.string.bomba_categories_help),
    SYLLABLES(R.string.bomba_syllables, R.string.bomba_syllables_help),
    LETTERS(R.string.bomba_letters, R.string.bomba_letters_help),
}

private enum class Fuse(@param:StringRes val label: Int, val seconds: IntRange) {
    SHORT(R.string.bomba_short, 10..30),
    NORMAL(R.string.bomba_normal, 20..60),
    LONG(R.string.bomba_long, 40..90),
}

data class Bomba(
    val mode: BombaMode,
    val names: List<String>,
    val lives: List<Int>,
    val round: Int = 1,
    val phase: Phase = Phase.READY,
    val prompt: String = "",
    val fuse: Int = 0,
    val usedLetters: String = "",
    /** Vidas con las que se empieza, para pintar las perdidas. */
    val startLives: Int = lives.maxOrNull() ?: 0,
) : Serializable {
    enum class Phase { READY, PLAY, BOOM, END }

    val alive get() = lives.indices.filter { lives[it] > 0 }

    fun light(prompt: String, fuse: Int) = copy(phase = Phase.PLAY, prompt = prompt, fuse = fuse, usedLetters = "")

    /** Cuando se han usado todas las letras, vuelven a estar disponibles. */
    fun useLetter(letter: Char) = copy(usedLetters = (usedLetters + letter).takeIf { it.length < LETTERS.length }.orEmpty())

    fun explode() = copy(phase = Phase.BOOM)

    fun loseLife(player: Int): Bomba {
        val next = copy(lives = lives.mapIndexed { i, it -> if (i == player) it - 1 else it }, round = round + 1)
        return next.copy(phase = if (next.alive.size == 1) Phase.END else Phase.READY)
    }
}

@Composable
fun BombaGame(party: Party, onExit: () -> Unit) {
    var state by rememberSaveable { mutableStateOf<Bomba?>(null) }
    var mode by rememberSaveable { mutableStateOf(BombaMode.CATEGORIES) }
    var fuse by rememberSaveable { mutableStateOf(Fuse.NORMAL) }
    var lives by rememberSaveable { mutableIntStateOf(3) }
    val names = playerNames(party.settings, BombaPlayers)

    fun prompt() = when (mode) {
        BombaMode.SYLLABLES -> party.decks.draw("silabas", party.decks.cards(R.raw.silabas)).uppercase()
        else -> party.decks.draw("categorias", party.decks.cards(R.raw.categorias))
    }

    val current = state
    PlayScreen(
        Game.BOMBA,
        playing = current != null && current.phase != Bomba.Phase.END,
        onExit,
        step = current?.phase,
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.start_match), { state = Bomba(mode, names, List(names.size) { lives }) })
                Bomba.Phase.READY ->
                    BigButton(stringResource(R.string.bomba_light), { state = current.light(prompt(), fuse.seconds.random()) })
                Bomba.Phase.PLAY -> SecondaryButton(
                    stringResource(if (mode == BombaMode.SYLLABLES) R.string.bomba_change_syllable else R.string.bomba_change),
                    { state = current.copy(prompt = prompt(), usedLetters = "") },
                )
                Bomba.Phase.BOOM -> Unit
                Bomba.Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                Panel {
                    Choice(stringResource(R.string.variant), BombaMode.entries, mode, { mode = it }) { stringResource(it.label) }
                    Text(stringResource(mode.help), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Choice(stringResource(R.string.bomba_fuse), Fuse.entries, fuse, { fuse = it }) { stringResource(it.label) }
                    Stepper(stringResource(R.string.bomba_lives), lives, 1..5) { lives = it }
                }
                PlayersPanel(party.settings, BombaPlayers)
            }
            Bomba.Phase.READY -> {
                Headline(stringResource(R.string.round, current.round))
                Hint(stringResource(R.string.bomba_ready))
                Lives(current)
            }
            Bomba.Phase.PLAY -> {
                // Cada segundo suena igual para no dar pistas de cuánto queda.
                val left = rememberTimer(current.round, current.fuse) {
                    party.effects.boom()
                    state = state?.explode()
                }
                LaunchedEffect(left) { party.effects.tick() }
                WordCard(cardTitle(current.prompt), Game.BOMBA.color)
                // Con letras no hay sitio en los móviles pequeños.
                if (current.mode != BombaMode.LETTERS) Bomb(left, Modifier.size(150.dp).align(Alignment.CenterHorizontally))
                if (current.mode == BombaMode.LETTERS) {
                    Letters(current.usedLetters) {
                        party.effects.pass()
                        state = current.useLetter(it)
                    }
                } else {
                    Hint(stringResource(R.string.bomba_play))
                }
            }
            Bomba.Phase.BOOM -> {
                BoomHeadline()
                Hint(stringResource(R.string.bomba_who))
                current.alive.forEach { player ->
                    SecondaryButton(current.names[player], { state = current.loseLife(player) })
                }
            }
            Bomba.Phase.END -> {
                Cheer()
                Headline(stringResource(R.string.winner, current.names[current.alive.single()]))
                Lives(current)
            }
        }
    }
}

fun drawBomba(decks: Decks, syllable: Boolean) =
    if (syllable) decks.draw("silabas", decks.cards(R.raw.silabas)).uppercase() else cardTitle(decks.draw("categorias", decks.cards(R.raw.categorias)))

/** Una sola bomba para el Modo Esmorga: quien la tenga al explotar pierde monedas. */
@Composable
fun BombaMini(mini: MiniPlay) {
    val effects = mini.party.effects
    val decks = mini.party.decks
    val syllable by rememberSaveable { mutableStateOf(listOf(true, false).random()) }

    var prompt by rememberSaveable { mutableStateOf(drawBomba(decks, syllable)) }
    var losers by rememberSaveable { mutableStateOf(emptyList<Int>()) }
    val fuse = rememberSaveable(losers.size) { BoardFuse.random() }
    var boom by rememberSaveable { mutableStateOf(false) }
    MiniScreen(
        Game.BOMBA,
        mini,
        step = boom to losers.size,
        actions = {
            if (!boom) {
                SecondaryButton(stringResource(if (syllable) R.string.bomba_change_syllable else R.string.bomba_change), { prompt = drawBomba(decks, syllable) })
            }
        },
    ) {
        if (boom) {
            BoomHeadline()
            Hint(stringResource(R.string.bomba_who))
            mini.names.forEachIndexed { loser, name ->
                SecondaryButton(name, {
                    losers = losers + loser
                    if (losers.size == BOMBS) {
                        mini.finish(bombCoins(losers, mini.sides)::get)
                    } else {
                        prompt = drawBomba(decks, syllable)
                        boom = false
                    }
                })
            }
            return@MiniScreen
        }
        val left = rememberTimer("bomb${losers.size}", fuse) {
            effects.boom()
            boom = true
        }
        LaunchedEffect(left) { effects.tick() }
        WordCard(prompt, Game.BOMBA.color)
        Bomb(left, Modifier.size(150.dp).align(Alignment.CenterHorizontally))
        Hint(stringResource(if (syllable) R.string.bomba_syllables_help else R.string.bomba_categories_help))
    }
}

@Composable
private fun Letters(used: String, onUse: (Char) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Arrangement.spacedBy(8.dp),
    ) {
        LETTERS.forEach { letter ->
            val enabled = letter !in used
            Keycap("$letter", "$letter", Modifier.size(52.dp), enabled) { onUse(letter) }
        }
    }
}

/** ¡BUM! con su estallido detrás. */
@Composable
fun BoomHeadline() {
    BoxWithConstraints(Modifier.fillMaxWidth(), Alignment.Center) {
        val size = rememberFill(170.dp, minOf(maxWidth, 380.dp))
        Blast(size = size)
        Text(stringResource(R.string.bomba_boom), color = Ink, fontSize = with(LocalDensity.current) { (size / 6).toSp() }, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { heading() })
    }
}

@Composable
private fun Lives(game: Bomba) {
    Panel {
        game.names.forEachIndexed { player, name ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                val lives = game.lives[player]
                val says = if (lives > 0) pluralStringResource(R.plurals.bomba_lives_left, lives, lives) else stringResource(R.string.bomba_out)
                // Corazones: los que quedan, llenos; los perdidos, vacíos.
                Text(
                    if (lives > 0) "❤️".repeat(lives) + "🤍".repeat(game.startLives - lives) else says,
                    Modifier.clearAndSetSemantics { contentDescription = says },
                    color = if (lives > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
