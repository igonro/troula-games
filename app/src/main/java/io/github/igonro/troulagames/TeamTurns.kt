package io.github.igonro.troulagames

import java.io.Serializable

/** Partida por equipos en la que cada turno consiste en acertar cartas a contrarreloj. */
data class TeamTurns(
    val seconds: Int,
    /** O [FREE_ROUNDS], y entonces se para con [finish]. */
    val rounds: Int,
    val scores: List<Int>,
    val turn: Int = 0,
    val phase: Phase = Phase.READY,
    val card: String = "",
    val played: List<Played> = emptyList(),
) : Serializable {
    enum class Phase { READY, PLAY, SUMMARY, END }

    val team get() = turn % scores.size
    val round get() = turn / scores.size + 1
    val isLastTurn get() = turn == rounds * scores.size - 1
    val turnPoints get() = played.sumOf { it.outcome.points }

    fun start(card: String) = copy(phase = Phase.PLAY, card = card, played = emptyList())

    fun resolve(outcome: Outcome, nextCard: String) = copy(card = nextCard, played = played + Played(card, outcome))

    /** La carta que queda a medias entra en el resumen por si se acertó en el último segundo. */
    fun timeUp() = copy(phase = Phase.SUMMARY, played = played + Played(card, Outcome.PASS))

    fun correct(index: Int, outcomes: List<Outcome>) = copy(played = played.change(index, outcomes))

    fun endTurn() = copy(
        scores = scores.mapIndexed { i, score -> if (i == team) score + turnPoints else score },
        turn = if (isLastTurn) turn else turn + 1,
        phase = if (isLastTurn) Phase.END else Phase.READY,
    )

    /** Termina sin límite de rondas, y solo cuando todos los equipos han jugado las mismas. */
    fun finish() = copy(phase = Phase.END)
    val canFinish get() = rounds == FREE_ROUNDS && turn > 0 && team == 0
}
