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
    override val patience get() = TALK_SECONDS
    override val talks get() = true

    /** Un bot no puede contestar a las preguntas. */
    override var bots = emptySet<Int>()
        set(value) {
            field = value
            if (won == null) narrator = orderFrom(narrator, peopleIn(everyone(), value)).first()
        }
    override val step get() = "$round${won != null}"

    override fun play(player: Int, action: JSONObject) {
        if (won != null) {
            if (player == 0 && action.has("next") && nextRound()) {
                case = draw().split('|')
                narrator = orderFrom(narrator + 1, peopleIn(everyone(), bots)).first()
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

    private val number get() = if (rounds == FREE_ROUNDS || rounds == 1) "CASO Nº $round" else "CASO Nº $round DE $rounds"

    override fun ScreenBuilder.show(player: Int) {
        val stars = won
        look("wood")
        if (stars != null) {
            sound(if (stars > 0) "hit" else "foul", "case$round")
            if (stars > 0) cheer("case$round")
            case(number, title, story, solution = solution, stamp = if (stars > 0) "RESUELTO" else "SIN RESOLVER", good = stars > 0, stars = stars)
            between(player, "Siguiente caso")
            return
        }
        val narrates = player == narrator
        if (narrates) {
            you(if (onePhone) "${names[player]}, lee en voz alta y no enseñes el móvil" else "Lee el caso y responde solo sí o no")
        } else {
            you("Haz preguntas a ${names[narrator]}. Solo dirá sí o no")
        }
        case(number, title, story, clues.take(shown), if (narrates && (peeked || !onePhone)) solution else "")
        if (!narrates) return
        if (!peeked && onePhone) button("Ver solución (solo tú)", act("peek" to true))
        if (shown < clues.size) button(if (STARS - shown > 1) "🔎 Dar una pista: −1 ⭐" else "🔎 Dar otra pista, gratis", act("clue" to shown + 1))
        button("Se rinden", act("solved" to false))
        main("Lo han resuelto", act("solved" to true))
    }

    override fun ScreenBuilder.end(player: Int) {
        sound("hit", "end")
        look("wood")
        if (solved > 0) cheer("end")
        case(
            "ARCHIVO", if (closed == 0) "Fin de la partida" else "Habéis resuelto $solved de $closed",
            if (closed == 0) "" else "⭐ $total de ${closed * STARS}\n" + if (total == closed * STARS) "¡Sherlock Holmes estaría orgulloso!" else "Cada caso da 3 estrellas. Se pierde una por pista, y todas si os rendís.",
            stamp = "CERRADO", good = solved > 0,
        )
    }
}
