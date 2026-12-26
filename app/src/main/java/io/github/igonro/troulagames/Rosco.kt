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

    private val reader get() = orderFrom(active + 1).filter { it != active }.let { others -> others.firstOrNull { it !in away && it !in bots } ?: others.firstOrNull { it !in away } ?: others.first() }

    /** Un bot no puede contestar en voz alta, así que no juega su rosco. */
    override var bots = emptySet<Int>()
        set(value) {
            field = value
            if (!closing && active in value) pass()
        }
    private fun hits(player: Int) = roscos[player].marks.count { it == Mark.RIGHT }
    private fun misses(player: Int) = roscos[player].marks.count { it == Mark.WRONG }

    override val secret get() = false
    override val pending get() = if (closing) emptyList() else listOf(reader)

    /** Con el reloj en marcha, quien lee puede estar esperando a que le contesten: no se le quita antes de que se agote. */
    override val patience get() = if (running) roscos[active].ticks / ticksIn(1) + 20 else TURN_SECONDS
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
        val next = orderFrom(active + 1, peopleIn(everyone(), bots)).firstOrNull { !roscos[it].done }
        if (next == null) closing = true else active = next
    }

    override fun ScreenBuilder.show(player: Int) {
        look("show")
        val rosco = roscos[active]
        val reads = player == reader || onePhone
        val name = names[active]
        if (!running) {
            if (moves > 0) sound(if (news.contains("era «")) "foul" else "pass", moves)
            if (news.isNotEmpty()) hint(news)
            if (closing) {
                big("¡Se acabó!")
                others(player)
                between(player)
                return
            }
            when {
                reads -> you(if (onePhone) "${names[reader]} lee y juega $name" else "Vas a leerle las definiciones a $name")
                player == active -> you("Te toca. Te las lee ${names[reader]}")
                else -> wait("Juega $name")
            }
            wheel(rosco, name, if (!reads) "" else if (onePhone) "Que no vea la pantalla: salen las respuestas." else "Tú ves las respuestas y dices si acierta.")
            others(player)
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
        wheel(rosco, if (normalized(answer).startsWith(letter.lowercase())) "Empieza por\u00A0$letter" else "Contiene la\u00A0$letter", definition)
        if (player != active || onePhone) card(answer, color = Game.ROSCO.color)
        if (!reads) return
        button("Mal", act("miss" to true))
        button("Pasapalabra", act("pass" to true))
        main("¡Bien!", act("hit" to true))
    }

    /** El rosco, con lo que toca leer en medio. */
    private fun ScreenBuilder.wheel(rosco: Rosco, title: String, text: String) = ring(
        letters.mapIndexed { index, letter ->
            val mark = if (running && index == rosco.at) Mark.CHOSEN else rosco.marks[index]
            Cell("$letter", mark = mark, says = "$letter" + when (mark) {
                Mark.CHOSEN -> ", ahora"
                Mark.RIGHT -> ", acertada"
                Mark.WRONG -> ", fallada"
                Mark.NONE -> ""
            })
        },
        title,
        text,
    )

    private fun ScreenBuilder.others(player: Int) = scores("", names.indices.map { Standing(names[it], "✅${hits(it)} ❌${misses(it)} ⏱${secondsIn(roscos[it].ticks.coerceAtLeast(0))}", 0, it, it == player && !onePhone) }, limit = 3)

    override fun ScreenBuilder.end(player: Int) {
        val best = standing().max()
        val winners = names.indices.filter { standing()[it] == best }
        sound("hit", "end")
        cheer("end")
        look("show")
        big(if (winners.size > 1) "¡Empate entre ${winners.names()}!" else "Gana ${names[winners.single()]}")
        val standing = standing()
        scores("", names.indices.sortedByDescending { standing[it] }.map { Standing(names[it], "✅${hits(it)} ❌${misses(it)}", standing.count { other -> other > standing[it] } + 1, it, it == player && !onePhone) }, podium = true)
    }
}
