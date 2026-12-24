package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject

private const val LETTERS = "ABCDEFGHIJLMNÑOPQRSTUVXYZ"
private const val SHORT_LETTERS = 12
private const val SHORT_SECONDS = 60
private const val LONG_SECONDS = 130

/**
 * Cada uno tiene su rosco y su tiempo. Otra persona lee las definiciones, porque ve las respuestas, y decide si acierta. Al fallar o
 * pasar palabra le toca al siguiente.
 */
class RoscoRoom(
    names: List<String>,
    short: Boolean,
    random: Random = Random,
    /** Definiciones distintas de una letra, cada una con su respuesta. */
    draw: (letter: String, count: Int) -> List<String>,
) : TableGame(names) {
    private class Rosco(val cards: List<List<String>>, var ticks: Int) {
        val marks = MutableList(cards.size) { Mark.NONE }
        var at = 0
        val done get() = ticks <= 0 || Mark.NONE !in marks

        /** Pasa a la siguiente letra sin contestar, dando la vuelta si hace falta. */
        fun advance() {
            at = (1..cards.size).map { (at + it) % cards.size }.firstOrNull { marks[it] == Mark.NONE } ?: at
        }
    }

    private val letters = if (short) LETTERS.toList().shuffled(random).take(SHORT_LETTERS).sortedBy(LETTERS::indexOf) else LETTERS.toList()
    private val roscos: List<Rosco>
    private var active = names.indices.random(random)
    private var running = false

    /** Ya no queda nada que leer, pero falta ver la última respuesta. */
    private var closing = false
    private var moves = 0
    private var news = ""

    /** Quienes tenían que leer y se han ido. */
    private val away = mutableSetOf<Int>()

    init {
        val cards = letters.map { draw("$it", names.size) }
        roscos = names.indices.map { player -> Rosco(cards.map { it[player % it.size].split('|') }, ticksIn(if (short) SHORT_SECONDS else LONG_SECONDS)) }
    }

    private val reader get() = orderFrom(active + 1).filter { it != active }.let { others -> others.firstOrNull { it !in away } ?: others.first() }
    private fun hits(player: Int) = roscos[player].marks.count { it == Mark.RIGHT }
    private fun misses(player: Int) = roscos[player].marks.count { it == Mark.WRONG }

    override val secret get() = false
    override val pending get() = if (closing) emptyList() else listOf(reader)
    override val step get() = "$active-$running-${roscos[active].at}-$closing"
    override fun standing() = names.indices.map { hits(it) * 100 - misses(it) }

    override val tickMs = MINI_TICK_MS

    override fun tick() {
        if (over || !running) return
        val rosco = roscos[active]
        if (--rosco.ticks <= 0) {
            news = "Se acabó el tiempo de ${names[active]}: era «${rosco.cards[rosco.at][1]}»."
            pass()
        }
    }

    override fun play(player: Int, action: JSONObject) {
        if (closing) {
            if (player == 0 && action.has("next")) finish()
            return
        }
        // Con un solo móvil siempre lo tiene quien lee.
        if (player != reader) return
        val rosco = roscos[active]
        val (definition, answer) = rosco.cards[rosco.at]
        when {
            !running -> running = action.has("start")
            action.has("hit") -> {
                rosco.marks[rosco.at] = Mark.RIGHT
                rosco.advance()
                moves++
                news = ""
                if (rosco.done) {
                    news = "${names[active]} ha terminado su rosco."
                    pass()
                }
            }
            action.has("miss") -> {
                rosco.marks[rosco.at] = Mark.WRONG
                news = "$definition: era «$answer»."
                rosco.advance()
                pass()
            }
            action.has("pass") -> {
                news = "${names[active]} pasa palabra."
                rosco.advance()
                pass()
            }
        }
    }

    override fun force() {
        away += reader
        running = false
        if (names.indices.any { it != active && it !in away }) news = "Ahora lee ${names[reader]}." else closing = true
    }

    private fun pass() {
        running = false
        moves++
        val next = orderFrom(active + 1).firstOrNull { !roscos[it].done }
        if (next == null) closing = true else active = next
    }

    override fun ScreenBuilder.show(player: Int) {
        val rosco = roscos[active]
        val reads = player == reader || onePhone
        val name = names[active]
        if (!running) {
            if (moves > 0) sound(if (news.contains("era «")) "foul" else "pass", moves)
            if (news.isNotEmpty()) hint(news)
            if (closing) {
                big("¡Se acabó!")
                others()
                between(player)
                return
            }
            when {
                reads -> you(if (onePhone) "${names[reader]} lee y juega $name" else "Vas a leerle las definiciones a $name")
                player == active -> you("Te toca. Te las lee ${names[reader]}")
                else -> wait("Juega $name")
            }
            title("Rosco de $name")
            wheel(rosco)
            if (reads) hint(if (onePhone) "Que no vea la pantalla: salen las respuestas." else "Tú ves las respuestas y dices si acierta.")
            others()
            if (reads) main("Empezar a leer", act("start" to true))
            return
        }
        val (definition, answer) = rosco.cards[rosco.at]
        val letter = letters[rosco.at]
        time(secondsIn(rosco.ticks))
        when {
            reads -> you("Léele a $name")
            player == active -> you("Responde o di «pasapalabra»")
            else -> wait("Juega $name")
        }
        if (moves > 0 && news.isEmpty()) sound("hit", moves)
        if (player != active || onePhone) title("Respuesta: $answer")
        card("$letter", (if (normalized(answer).startsWith(letter.lowercase())) "Empieza por $letter" else "Contiene la $letter") + "\n$definition", Game.ROSCO.color)
        wheel(rosco)
        if (!reads) return
        button("Mal", act("miss" to true))
        button("Pasapalabra", act("pass" to true))
        main("¡Bien!", act("hit" to true))
    }

    private fun ScreenBuilder.wheel(rosco: Rosco) = ring(
        letters.mapIndexed { index, letter ->
            val mark = if (running && index == rosco.at) Mark.CHOSEN else rosco.marks[index]
            Cell("$letter", mark = mark, says = "$letter" + when (mark) {
                Mark.CHOSEN -> ", ahora"
                Mark.RIGHT -> ", acertada"
                Mark.WRONG -> ", fallada"
                Mark.NONE -> ""
            })
        },
    )

    private fun ScreenBuilder.others() = panel("", names.indices.map { Line(names[it], "✅ ${hits(it)}   ❌ ${misses(it)}   ⏱ ${secondsIn(roscos[it].ticks.coerceAtLeast(0))}", it == active) })

    override fun ScreenBuilder.end(player: Int) {
        val best = standing().max()
        val winners = names.indices.filter { standing()[it] == best }
        sound("hit", "end")
        big(if (winners.size > 1) "¡Empate entre ${winners.names()}!" else "Gana ${names[winners.single()]}")
        panel("Clasificación", names.indices.sortedByDescending { standing()[it] }.map { Line(names[it], "✅ ${hits(it)}   ❌ ${misses(it)}", it == player && !onePhone) })
    }
}
