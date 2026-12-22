package io.github.igonro.troulagames

import java.io.Serializable

enum class AldeaRole { WOLF, SEER, DOCTOR, HUNTER, ROBBER, TROUBLEMAKER, VILLAGER }

/** Turnos de la noche. Se llama a todos los papeles, aunque hayan muerto, para no dar pistas. */
enum class NightStep(val role: AldeaRole?) {
    CLOSE_EYES(null),
    WOLVES(AldeaRole.WOLF),
    SEER(AldeaRole.SEER),
    DOCTOR(AldeaRole.DOCTOR),
    ROBBER(AldeaRole.ROBBER),
    TROUBLEMAKER(AldeaRole.TROUBLEMAKER),
}

/** Lobos que equilibran una partida clásica. */
fun recommendedWolves(players: Int) = when {
    players < 7 -> 1
    players < 12 -> 2
    players < 17 -> 3
    else -> 4
}

fun classicRoles(players: Int, wolves: Int, doctor: Boolean, hunter: Boolean): List<AldeaRole> {
    val special = List(wolves) { AldeaRole.WOLF } + listOfNotNull(
        AldeaRole.SEER,
        AldeaRole.DOCTOR.takeIf { doctor },
        AldeaRole.HUNTER.takeIf { hunter },
    )
    return special + List(players - special.size) { AldeaRole.VILLAGER }
}

const val CENTER_CARDS = 3

/** En la partida de una noche hay tres cartas de más, que se quedan en el centro. */
fun oneNightRoles(players: Int): List<AldeaRole> {
    val special = List(if (players < 9) 2 else 3) { AldeaRole.WOLF } + listOf(AldeaRole.SEER, AldeaRole.ROBBER, AldeaRole.TROUBLEMAKER)
    return special + List(players + CENTER_CARDS - special.size) { AldeaRole.VILLAGER }
}

data class Aldea(
    val names: List<String>,
    /** Papeles repartidos al principio. Deciden a quién se llama por la noche. */
    val dealt: List<AldeaRole>,
    /** Cartas del centro. Solo hay en la partida de una noche. */
    val center: List<AldeaRole> = emptyList(),
    /** Papeles actuales, que cambian si actúan el ladrón o la alborotadora. */
    val roles: List<AldeaRole> = dealt,
    val alive: Set<Int> = dealt.indices.toSet(),
    val phase: Phase = Phase.DEAL,
    val player: Int = 0,
    val revealed: Boolean = false,
    val night: Int = 1,
    val step: Int = 0,
    /** El papel actual ya ha terminado y está cerrando los ojos. */
    val closing: Boolean = false,
    val chosen: List<Int> = emptyList(),
    val victim: Int? = null,
    val protected: Int? = null,
    /** Personas que acaban de quedar eliminadas, para anunciarlas. */
    val fallen: List<Int> = emptyList(),
    val hunterNext: Phase = Phase.DAY,
    val villageWins: Boolean = false,
) : Serializable {
    enum class Phase { DEAL, NIGHT, DAWN, HUNTER, DAY, VOTE, OUT, END }

    val oneNight get() = center.isNotEmpty()

    val steps
        get() = NightStep.entries.filter {
            it.role == null || it.role in dealt || it.role in center
        }
    val current get() = steps[step]

    /** Quienes tienen que actuar ahora. Vacío si el papel está muerto o en el centro. */
    val actors get() = alive.filter { dealt[it] == current.role }.sorted()

    /** A quién se puede elegir en el turno actual de la noche. */
    val targets
        get() = when (current) {
            NightStep.CLOSE_EYES -> emptyList()
            NightStep.WOLVES -> if (oneNight) emptyList() else (alive - actors.toSet()).sorted()
            NightStep.DOCTOR -> (alive - setOfNotNull(protected)).sorted()
            else -> (alive - actors.toSet()).sorted()
        }
    private val picks get() = if (current == NightStep.TROUBLEMAKER) 2 else 1

    /** La vidente y el ladrón ven el resultado en cuanto eligen, así que no pueden cambiar de idea. */
    private val picksAreFinal get() = current == NightStep.SEER || current == NightStep.ROBBER
    val canChoose get() = !(picksAreFinal && chosen.isNotEmpty())
    val stepDone get() = targets.isEmpty() || chosen.size == picks

    fun hideAndPass() = if (player == names.lastIndex) {
        copy(revealed = false, phase = Phase.NIGHT)
    } else {
        copy(revealed = false, player = player + 1)
    }

    fun choose(target: Int) = when {
        !canChoose -> this
        target in chosen -> copy(chosen = chosen - target)
        else -> copy(chosen = (chosen + target).takeLast(picks))
    }

    /** Aplica la acción del papel actual y le pide que cierre los ojos. */
    fun act(): Aldea {
        val done = copy(closing = true, chosen = emptyList())
        if (actors.isEmpty() || chosen.isEmpty()) {
            return if (current == NightStep.DOCTOR) done.copy(protected = null) else done
        }
        return when (current) {
            NightStep.WOLVES -> done.copy(victim = chosen.first())
            NightStep.DOCTOR -> done.copy(protected = chosen.first())
            NightStep.ROBBER -> done.copy(roles = roles.swapped(actors.first(), chosen.first()))
            NightStep.TROUBLEMAKER -> done.copy(roles = roles.swapped(chosen[0], chosen[1]))
            else -> done
        }
    }

    fun nextStep(): Aldea {
        if (step < steps.lastIndex) return copy(step = step + 1, closing = false, chosen = emptyList())
        if (oneNight) return copy(phase = Phase.DAY)
        val dead = listOfNotNull(victim.takeIf { it != protected })
        return copy(phase = Phase.DAWN, alive = alive - dead.toSet(), fallen = dead)
    }

    /** Tras anunciar las muertes de la noche. */
    fun afterDawn() = afterDeaths(Phase.DAY)

    fun vote(player: Int?): Aldea = when {
        oneNight -> {
            val wolves = roles.count { it == AldeaRole.WOLF }
            val wins = if (player == null) wolves == 0 else roles[player] == AldeaRole.WOLF
            copy(phase = Phase.END, fallen = listOfNotNull(player), villageWins = wins)
        }
        player == null -> startNight()
        else -> copy(phase = Phase.OUT, alive = alive - player, fallen = listOf(player))
    }

    fun afterVote() = afterDeaths(Phase.NIGHT)

    /** El cazador se lleva a alguien por delante al morir. */
    fun hunt(target: Int) = copy(alive = alive - target, fallen = listOf(target)).continueTo(hunterNext)

    /** Si el cazador se ha ido de la partida y no puede elegir. */
    fun skipHunt() = copy(fallen = emptyList()).continueTo(hunterNext)

    private fun afterDeaths(next: Phase) =
        if (fallen.any { roles[it] == AldeaRole.HUNTER }) copy(phase = Phase.HUNTER, hunterNext = next) else continueTo(next)

    private fun continueTo(next: Phase): Aldea {
        val wolves = alive.count { roles[it] == AldeaRole.WOLF }
        return when {
            wolves == 0 -> copy(phase = Phase.END, villageWins = true)
            wolves * 2 >= alive.size -> copy(phase = Phase.END, villageWins = false)
            next == Phase.NIGHT -> startNight()
            else -> copy(phase = next)
        }
    }

    private fun startNight() =
        copy(phase = Phase.NIGHT, night = night + 1, step = 0, closing = false, chosen = emptyList(), victim = null, fallen = emptyList())
}

private fun List<AldeaRole>.swapped(a: Int, b: Int) = mapIndexed { i, role ->
    when (i) {
        a -> this[b]
        b -> this[a]
        else -> role
    }
}
