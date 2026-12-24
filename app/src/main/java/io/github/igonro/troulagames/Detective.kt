package io.github.igonro.troulagames

import org.json.JSONObject

private const val STARS = 3

/** Una persona cuenta un misterio y sabe la solución. Los demás la descubren con preguntas que se responden con sí o no. */
class DetectiveRoom(names: List<String>, rounds: Int, private val draw: () -> String) : TableGame(names, rounds) {
    private var case = draw().split('|')
    private val title get() = case[0]
    private val story get() = case[1]
    private val solution get() = case[2]
    private val clues get() = case.drop(3)
    private var narrator = 0
    private var shown = 0

    /** Estrellas del caso que se acaba de cerrar. */
    private var won: Int? = null
    private var total = 0
    private var closed = 0

    /** Con un solo móvil, la solución se enseña al pedirla, para que nadie la lea de reojo. */
    private var peeked = false
    private var solved = 0

    override val pending get() = if (won == null) listOf(narrator) else emptyList()
    override val step get() = "$round${won != null}"

    override fun play(player: Int, action: JSONObject) {
        if (won != null) {
            if (player == 0 && action.has("next") && nextRound()) {
                case = draw().split('|')
                narrator = (narrator + 1) % names.size
                shown = 0
                peeked = false
                won = null
            }
            return
        }
        if (player != narrator) return
        when {
            action.optInt("clue") == shown + 1 && shown < clues.size -> shown++
            action.has("peek") -> peeked = true
            action.has("solved") -> close(if (action.getBoolean("solved")) (STARS - shown).coerceAtLeast(1) else 0)
        }
    }

    override fun force() = close(0)

    private fun close(stars: Int) {
        if (won != null) return
        won = stars
        total += stars
        closed++
        if (stars > 0) solved++
    }

    override fun ScreenBuilder.show(player: Int) {
        val stars = won
        look("paper")
        if (rounds != 1) hint(if (rounds == FREE_ROUNDS) "Caso $round" else "Caso $round de $rounds")
        if (stars != null) {
            sound(if (stars > 0) "hit" else "foul", "case$round")
            big(if (stars > 0) "¡Caso resuelto! ${"⭐".repeat(stars)}" else "Caso sin resolver")
            card(title, solution, Game.DETECTIVE.color)
            hint(story)
            between(player, "Siguiente caso")
            return
        }
        val narrates = player == narrator
        if (narrates) {
            you(if (onePhone) "${names[player]}, lee en voz alta y no enseñes el móvil" else "Lee el caso y responde solo sí o no")
        } else {
            you("Haz preguntas a ${names[narrator]}. Solo dirá sí o no")
        }
        card(title, story)
        if (narrates) {
            if (peeked || !onePhone) panel("Solución, solo para ti", listOf(Line(solution))) else button("Ver la solución, solo para ti", act("peek" to true))
        }
        if (shown > 0) panel("Pistas", clues.take(shown).map { Line("🔎 $it") })
        if (!narrates) return
        if (shown < clues.size) options(listOf(Cell("Dar una pista", act("clue" to shown + 1), sub = if (STARS - shown > 1) "Os costará una estrella" else "Es la última y ya no cuesta nada")))
        button("Se rinden", act("solved" to false))
        main("¡Lo han resuelto!", act("solved" to true))
    }

    override fun ScreenBuilder.end(player: Int) {
        sound("hit", "end")
        big(if (closed == 0) "Fin de la partida" else "Habéis resuelto $solved de $closed")
        if (closed > 0) card("⭐ $total de ${closed * STARS}", if (total == closed * STARS) "¡Sherlock Holmes estaría orgulloso!" else "Cada caso da 3 estrellas. Se pierde una por pista, y todas si os rendís.", Game.DETECTIVE.color)
    }
}
