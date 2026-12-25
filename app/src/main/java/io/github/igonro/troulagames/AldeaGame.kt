package io.github.igonro.troulagames

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.sp
import io.github.igonro.troulagames.Aldea.Phase

private val AldeaPlayers = Game.ALDEA.minPlayers..Game.ALDEA.maxPlayers
private const val CLOSING_SECONDS = 5
private const val EVERYONE_CLOSING_SECONDS = 9
private const val DEBATE_SECONDS = 300

@Composable
fun roleName(role: AldeaRole) = stringArrayResource(R.array.aldea_roles)[role.ordinal]

/** Dibujo de cada papel en su carta. */
val RoleIcons = listOf("🐺", "🔮", "💊", "🏹", "💰", "📢", "🏡")

/** Carta del papel, que se da la vuelta al mirarla. */
@Composable
fun RoleCard(role: AldeaRole, id: String) = FlipCard(id, Game.ALDEA.color) {
    WordCard(roleName(role), Game.ALDEA.color, deal = false) {
        Text(RoleIcons[role.ordinal], fontSize = 64.sp, modifier = Modifier.clearAndSetSemantics {})
    }
}

@Composable
fun AldeaGame(party: Party, onExit: () -> Unit) {
    val narrator = rememberNarrator()
    var state by rememberSaveable { mutableStateOf<Aldea?>(null) }
    var oneNight by rememberSaveable { mutableStateOf(false) }
    var chosenWolves by rememberSaveable { mutableStateOf<Int?>(null) }
    var doctor by rememberSaveable { mutableStateOf(true) }
    var hunter by rememberSaveable { mutableStateOf(false) }
    val names = playerNames(party.settings, AldeaPlayers)
    val wolvesRange = 1..(names.size - 1) / 3
    val wolves = (chosenWolves ?: recommendedWolves(names.size)).coerceIn(wolvesRange)

    fun deal() = if (oneNight) {
        val cards = oneNightRoles(names.size).shuffled()
        Aldea(names, cards.drop(CENTER_CARDS), cards.take(CENTER_CARDS))
    } else {
        Aldea(names, classicRoles(names.size, wolves, doctor, hunter).shuffled())
    }

    val current = state
    PlayScreen(
        Game.ALDEA,
        playing = current != null && current.phase != Phase.END,
        onExit,
        step = current?.let { listOf(it.phase, it.step, it.player) },
        actions = {
            when (current?.phase) {
                null -> BigButton(stringResource(R.string.start_match), { state = deal() })
                Phase.DEAL -> if (current.revealed) {
                    BigButton(stringResource(R.string.hide), { state = current.hideAndPass() })
                } else {
                    BigButton(stringResource(R.string.pass_phone_ready, current.names[current.player]), { state = current.copy(revealed = true) })
                }
                Phase.NIGHT -> if (!current.closing && current.actors.isNotEmpty()) {
                    BigButton(stringResource(R.string.done), { state = current.act() }, enabled = current.stepDone)
                }
                Phase.DAWN -> BigButton(stringResource(R.string.next), { state = current.afterDawn() })
                Phase.HUNTER -> Unit
                Phase.DAY -> BigButton(stringResource(R.string.vote), { state = current.copy(phase = Phase.VOTE) })
                Phase.VOTE -> SecondaryButton(stringResource(R.string.aldea_nobody), { state = current.vote(null) })
                Phase.OUT -> BigButton(stringResource(R.string.next), { state = current.afterVote() })
                Phase.END -> EndActions({ state = null }, onExit)
            }
        },
    ) {
        when (current?.phase) {
            null -> {
                Panel {
                    Choice(stringResource(R.string.variant), listOf(false, true), oneNight, { oneNight = it }) {
                        stringResource(if (it) R.string.aldea_one_night else R.string.aldea_classic)
                    }
                    Text(
                        stringResource(if (oneNight) R.string.aldea_one_night_help else R.string.aldea_classic_help),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!oneNight) {
                        if (wolvesRange.last > 1) Stepper(stringResource(R.string.aldea_wolves), wolves, wolvesRange) { chosenWolves = it }
                        Toggle(stringResource(R.string.aldea_doctor), doctor) { doctor = it }
                        Toggle(stringResource(R.string.aldea_hunter), hunter) { hunter = it }
                    }
                }
                PlayersPanel(party.settings, AldeaPlayers)
                if (narrator.available == false || !party.settings.sound) Hint(stringResource(R.string.aldea_no_voice))
            }
            Phase.DEAL -> if (current.revealed) {
                val role = current.dealt[current.player]
                RoleCard(role, "${current.player}")
                Hint(stringArrayResource(if (current.oneNight) R.array.aldea_one_night_role_help else R.array.aldea_role_help)[role.ordinal])
            } else {
                PassPhone(current.names[current.player], current.player)
            }
            Phase.NIGHT -> Night(
                current,
                say = { if (party.settings.sound) narrator.say(it) },
                onChoose = { state = current.choose(it) },
                onAct = { state = state?.act() },
                onNext = { state = state?.nextStep() },
            )
            Phase.DAWN -> {
                val text = current.fallen.firstOrNull()?.let { stringResource(R.string.aldea_died, current.names[it]) }
                    ?: stringResource(R.string.aldea_nobody_died)
                val dawn = stringResource(R.string.aldea_dawn)
                LaunchedEffect(current.night) { if (party.settings.sound) narrator.say("$dawn $text") }
                Headline(dawn)
                Hint(text)
                current.fallen.forEach { Hint(stringResource(R.string.aldea_was, roleName(current.roles[it]))) }
            }
            Phase.HUNTER -> {
                Headline(stringResource(R.string.aldea_hunter_title))
                Hint(stringResource(R.string.aldea_hunter_help))
                current.alive.sorted().forEach { player ->
                    SecondaryButton(current.names[player], { state = current.hunt(player) })
                }
            }
            Phase.DAY -> {
                Headline(stringResource(R.string.aldea_day))
                if (current.oneNight) {
                    val wakeUp = stringResource(R.string.aldea_wake_up)
                    LaunchedEffect(Unit) { if (party.settings.sound) narrator.say(wakeUp) }
                    Countdown("debate", DEBATE_SECONDS, party.effects) { state = state?.copy(phase = Phase.VOTE) }
                    Hint(stringResource(R.string.aldea_debate_one_night))
                    Panel {
                        val cards = (current.dealt + current.center).groupingBy { it }.eachCount()
                        cards.toSortedMap().forEach { (role, count) -> Text("$count × ${roleName(role)}") }
                    }
                } else {
                    Hint(stringResource(R.string.aldea_debate))
                    current.fallen.forEach {
                        Hint(stringResource(R.string.aldea_out, current.names[it], roleName(current.roles[it])))
                    }
                    Panel {
                        Text(stringResource(R.string.aldea_alive), style = MaterialTheme.typography.titleLarge)
                        Text(current.alive.sorted().joinToString(", ") { current.names[it] })
                    }
                }
            }
            Phase.VOTE -> {
                Headline(stringResource(R.string.aldea_vote))
                Hint(stringResource(R.string.vote_hint))
                current.alive.sorted().forEach { player ->
                    SecondaryButton(current.names[player], { state = current.vote(player) })
                }
            }
            Phase.OUT -> current.fallen.forEach {
                Headline(current.names[it])
                Hint(stringResource(R.string.aldea_voted_out, roleName(current.roles[it])))
            }
            Phase.END -> {
                Cheer()
                Headline(stringResource(if (current.villageWins) R.string.aldea_village_wins else R.string.aldea_wolves_win))
                if (current.oneNight) {
                    current.fallen.forEach { Hint(stringResource(R.string.aldea_out, current.names[it], roleName(current.roles[it]))) }
                    if (!current.villageWins) Hint(stringResource(R.string.aldea_no_wolf_out))
                } else {
                    Hint(stringResource(if (current.villageWins) R.string.aldea_village_why else R.string.aldea_wolves_why))
                }
                Panel {
                    current.names.forEachIndexed { player, name ->
                        val before = current.dealt[player]
                        val now = current.roles[player]
                        Text(
                            if (before == now) {
                                stringResource(R.string.aldea_role_of, name, roleName(now))
                            } else {
                                stringResource(R.string.aldea_role_changed, name, roleName(before), roleName(now))
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Night(game: Aldea, say: (String) -> Unit, onChoose: (Int) -> Unit, onAct: () -> Unit, onNext: () -> Unit) {
    val step = game.current
    val key = "${game.night} ${game.step}"
    val instructions = stringArrayResource(if (game.oneNight) R.array.aldea_one_night_steps else R.array.aldea_night_steps)[step.ordinal]
    val closing = stringArrayResource(R.array.aldea_close)[step.ordinal]
    val text = if (game.closing) closing else instructions
    LaunchedEffect(key, game.closing) { say(text) }
    Headline(text)

    if (game.closing) {
        rememberTimer("$key closing", CLOSING_SECONDS, onNext)
        return
    }
    if (game.actors.isEmpty()) {
        // Todos con los ojos cerrados, o un papel que ya no está: se espera lo mismo para no delatarlo.
        val seconds = rememberSaveable(key) { if (step == NightStep.CLOSE_EYES) EVERYONE_CLOSING_SECONDS else (8..13).random() }
        rememberTimer(key, seconds, if (step == NightStep.CLOSE_EYES) onNext else onAct)
        return
    }
    NightResult(game)
    game.targets.forEach { player ->
        val chosen = player in game.chosen
        val name = game.names[player]
        if (chosen) BigButton(name, { onChoose(player) }) else SecondaryButton(name, { onChoose(player) }, enabled = game.canChoose)
    }
}

/** Lo que descubre quien está actuando. */
@Composable
private fun NightResult(game: Aldea) {
    val chosen = game.chosen.firstOrNull()
    when (game.current) {
        NightStep.WOLVES -> {
            val wolves = game.actors
            if (wolves.size > 1) {
                Hint(stringResource(R.string.aldea_wolves_are, wolves.joinToString(", ") { game.names[it] }))
            } else if (game.oneNight) {
                Hint(stringResource(R.string.aldea_lone_wolf, roleName(game.center.first())))
            }
        }
        NightStep.SEER -> if (chosen != null) {
            val role = game.roles[chosen]
            val shown = if (game.oneNight || role == AldeaRole.WOLF) roleName(role) else stringResource(R.string.aldea_not_wolf)
            WordCard(stringResource(R.string.aldea_role_of, game.names[chosen], shown), Game.ALDEA.color)
        }
        NightStep.ROBBER -> if (chosen != null) {
            WordCard(stringResource(R.string.aldea_stolen, roleName(game.roles[chosen])), Game.ALDEA.color)
        }
        else -> Unit
    }
}
