package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject

/**
 * Del 1 al 10. Cada persona tiene un número secreto e improvisa una respuesta de esa intensidad. El capitán, que no tiene, ordena
 * las respuestas. Puntúan el capitán y quienes han quedado en su sitio.
 */
class DiezRoom(names: List<String>, rounds: Int, private val random: Random = Random, private val draw: () -> String) : TableGame(names, rounds) {
    private enum class Phase { NUMBERS, TALK, RESULT }

    private var phase = Phase.NUMBERS
    private var captain = names.indices.random(random)
    private lateinit var card: String
    private lateinit var numbers: Map<Int, Int>
    private val seen = mutableSetOf<Int>()
    private var changes = 0

    /** Cómo las ha ordenado el capitán, de menos a más. */
    private var guess = emptyList<Int>()
    private var gains = emptyList<Int>()
    private val speakers get() = orderFrom(captain).drop(1)
    private val right get() = speakers.sortedBy(numbers::getValue)

    init {
        deal()
    }

    private fun deal() {
        card = draw()
        numbers = speakers.zip((1..10).shuffled(random)).toMap()
        seen.clear()
        phase = Phase.NUMBERS
    }

    override val pending
        get() = when (phase) {
            // Con un móvil por persona no hay que esperar a nadie para empezar a hablar.
            Phase.NUMBERS -> if (onePhone) speakers - seen else listOf(captain)
            Phase.TALK -> listOf(captain)
            Phase.RESULT -> emptyList()
        }
    override val secret get() = phase == Phase.NUMBERS
    override val step get() = if (onePhone) "$phase$round-${seen.size}-$changes" else if (phase == Phase.RESULT) "result$round" else "talk$round-$changes"

    override fun play(player: Int, action: JSONObject) {
        if (phase == Phase.RESULT) {
            if (player == 0 && action.has("next") && nextRound()) {
                captain = (captain + 1) % names.size
                deal()
            }
            return
        }
        if (action.has("change") && (player == captain || onePhone) && seen.isEmpty()) {
            card = draw()
            changes++
        }
        if (action.has("seen") && player in speakers) seen += player
        if (onePhone && seen.size == speakers.size) phase = Phase.TALK
        val picks = action.optJSONArray("picks")?.ints() ?: return
        // Por orden de mesa, para que la posición no dé pistas.
        if (player == captain && picks.sorted() == speakers.indices.toList()) resolve(picks.map(speakers::get))
    }

    override fun force() {
        if (phase == Phase.NUMBERS && onePhone) phase = Phase.TALK else if (phase != Phase.RESULT) {
        // Sin capitán no hay orden que puntuar.
        guess = emptyList()
        gains = names.map { 0 }
        phase = Phase.RESULT
    }
    }

    private fun resolve(order: List<Int>) {
        guess = order
        val hits = speakers.filter { order.indexOf(it) == right.indexOf(it) }
        // El capitán no puede ganar mucho más que los demás, porque no a todos les toca serlo las mismas veces.
        val captainGain = if (hits.size == speakers.size) 2 else if (hits.size * 2 >= speakers.size) 1 else 0
        gains = names.indices.map { if (it == captain) captainGain else if (it in hits) 1 else 0 }
        gains.forEachIndexed { player, it -> scores[player] += it }
        phase = Phase.RESULT
    }

    override fun ScreenBuilder.show(player: Int) {
        roundTitle()
        val scale = card.substringAfter(':').split('|')
        if (phase == Phase.RESULT) {
            if (guess.isEmpty()) {
                big("${names[captain]} no ha llegado a ordenar")
                hint("Esta ronda no da puntos.")
                ranking(player)
                between(player)
                return
            }
            val hits = guess.indices.count { guess[it] == right[it] }
            sound(if (hits > 0) "hit" else "foul", "result$round")
            big(if (hits == speakers.size) "¡Orden perfecto!" else "$hits de ${speakers.size} en su sitio")
            panel("Así ha ordenado ${names[captain]}", guess.mapIndexed { place, it -> Line("${if (right[place] == it) "✅" else "❌"} ${names[it]}", "tenía un ${numbers[it]}") })
            hint("Cada acierto vale 1 punto. ${names[captain]} suma 2 si acierta todos, y 1 si acierta al menos la mitad.")
            ranking(player, gains = gains)
            between(player)
            return
        }
        card(cardTitle(card), "1 = ${scale.first().trim()}\n10 = ${scale.last().trim()}")
        val number = numbers[player]
        if (phase == Phase.NUMBERS && onePhone) {
            you("${names[player]}, este es tu número")
            cards(listOf(Face("$number", color = Game.DIEZ.color, corner = "$number", fresh = true, id = "diez$round-$player", says = "Tu número: $number")), size = 2)
            hint("Piensa una respuesta que valga un $number. No digas el número.")
            if (seen.isEmpty()) button("Otra situación", act("change" to true))
            main("Ya lo tengo", act("seen" to true))
            return
        }
        if (player == captain || onePhone) {
            you(if (onePhone) "${names[captain]} ordena las respuestas" else "Eres el capitán: escucha y ordena")
            hint("Cada uno improvisa en voz alta, empezando por ${names[speakers.first()]}. Después toca los nombres de menos a más.")
            picker(2, speakers.map { Cell(names[it]) }, speakers.size, numbered = true, flat = true)
            if (!onePhone && seen.isEmpty()) button("Otra situación", act("change" to true))
            return
        }
        you("Improvisa en voz alta una respuesta que valga un $number")
        cards(listOf(Face("$number", sub = "Tu número. No lo digas.", color = Game.DIEZ.color, corner = "$number", fresh = true, id = "diez$round-$player", says = "Tu número: $number. No lo digas.")), size = 2)
        hint("Empieza ${names[speakers.first()]} y seguís por orden. ${names[captain]} tiene que adivinar quién va de menos a más.")
    }
}
