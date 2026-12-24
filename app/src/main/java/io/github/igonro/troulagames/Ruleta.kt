package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject

private const val VOWEL_PRICE = 50
private const val LEAST_PRIZE = 100
private const val BANKRUPT = 0
private const val LOSE_TURN = -1
private const val DOUBLE = 2
private val Wheel = listOf(BANKRUPT, LOSE_TURN, DOUBLE, 25, 50, 50, 75, 75, 75, 100, 100, 100, 150, 150, 200)
private const val VOWELS = "AEIOU"
private const val CONSONANTS = "BCDFGHJKLMNÑPQRSTVWXYZ"

/** Se tira de la ruleta, se piden letras y se adivina el panel. Solo se queda el dinero de la ronda quien lo resuelve. */
class RuletaRoom(names: List<String>, rounds: Int, private val random: Random = Random, private val draw: () -> Pair<String, String>) : TableGame(names, rounds) {
    private enum class Phase { SPIN, CONSONANT, VOWEL, SOLVE, RESULT }

    private var phase = Phase.SPIN
    private var clue = ""
    private var panel = ""
    private val used = mutableSetOf<Char>()
    private val money = IntArray(names.size)
    private var active = names.indices.random(random)
    private var wedge = 0
    private var moves = 0
    private var news = ""
    private var good = true

    init {
        deal()
    }

    private fun deal() {
        draw().let { (category, text) ->
            clue = category
            panel = text.uppercase()
        }
        used.clear()
        money.fill(0)
        news = "Empieza ${names[active]}."
        phase = Phase.SPIN
    }

    /** La letra sin tilde, que es como se pide. */
    private fun bare(letter: Char) = "ÁÉÍÓÚÜ".indexOf(letter).let { if (it < 0) letter else "AEIOUU"[it] }
    private fun hidden(letter: Char) = letter.isLetter() && bare(letter) !in used

    /** Sin consonantes no hay cómo ganar dinero, así que las vocales que falten son gratis. */
    private val price get() = if (left(CONSONANTS)) VOWEL_PRICE else 0
    private fun left(letters: String) = panel.any { hidden(it) && bare(it) in letters }

    override val unit get() = " €"
    override val secret get() = false
    override val pending get() = if (phase == Phase.RESULT) emptyList() else listOf(active)
    override val step get() = "$phase$moves"

    override fun play(player: Int, action: JSONObject) {
        if (phase == Phase.RESULT) {
            if (player == 0 && action.has("next") && nextRound()) {
                active = (active + 1) % names.size
                deal()
            }
            return
        }
        if (player != active) return
        val letter = action.optString("letter").singleOrNull()
        when {
            action.has("back") && phase != Phase.CONSONANT -> phase = Phase.SPIN
            action.has("spin") && phase == Phase.SPIN && left(CONSONANTS) -> spin()
            action.has("vowel") && phase == Phase.SPIN && money[player] >= price && left(VOWELS) -> phase = Phase.VOWEL
            action.has("solve") && phase == Phase.SPIN -> phase = Phase.SOLVE
            letter != null && letter !in used && letter in (if (phase == Phase.CONSONANT) CONSONANTS else if (phase == Phase.VOWEL) VOWELS else "") -> ask(letter)
            action.has("answer") && phase == Phase.SOLVE -> if (plain(action.getString("answer")) == plain(panel)) solve() else lose("«${action.getString("answer").take(60)}» no es.")
        }
    }

    private fun spin() {
        // Sin dinero no hay nada que doblar.
        wedge = Wheel.filter { it != DOUBLE || money[active] > 0 }.random(random)
        when (wedge) {
            BANKRUPT -> {
                money[active] = 0
                lose("💥 ¡Quiebra! ${names[active]} pierde el dinero de este panel.")
            }
            LOSE_TURN -> lose("⛔ ${names[active]} pierde el turno.")
            else -> {
                phase = Phase.CONSONANT
                moves++
            }
        }
    }

    private fun ask(letter: Char) {
        if (phase == Phase.VOWEL) money[active] -= price
        used += letter
        val count = panel.count { bare(it) == letter }
        if (count == 0) {
            lose("No hay ninguna $letter.")
            return
        }
        if (phase == Phase.CONSONANT) money[active] += if (wedge == DOUBLE) money[active] else wedge * count
        good = true
        news = "✅ ${if (count == 1) "Hay 1 $letter" else "Hay $count $letter"}. Sigue ${names[active]}."
        phase = Phase.SPIN
        moves++
        if (!panel.any(::hidden)) solve()
    }

    private fun lose(why: String) {
        active = (active + 1) % names.size
        news = "$why Le toca a ${names[active]}."
        good = false
        phase = Phase.SPIN
        moves++
    }

    private fun solve() {
        news = if (money[active] < LEAST_PRIZE) "Quien resuelve se lleva $LEAST_PRIZE € como mínimo." else "Se queda el dinero que llevaba en este panel."
        money[active] = maxOf(money[active], LEAST_PRIZE)
        scores[active] += money[active]
        phase = Phase.RESULT
        moves++
    }

    override fun force() {
        if (phase != Phase.RESULT) lose("Se salta a ${names[active]}.")
    }

    override fun ScreenBuilder.show(player: Int) {
        val words = panel.split(' ')
        if (phase == Phase.RESULT) {
            sound("hit", moves)
            big("¡${names[active]} resuelve el panel!")
            letters(words)
            hint(news)
            ranking(player, "Dinero", names.indices.map { if (it == active) money[it] else 0 })
            between(player, "Siguiente panel")
            return
        }
        if (moves > 0) sound(if (phase == Phase.CONSONANT) "tick" else if (good) "hit" else "foul", moves)
        val plays = player == active
        turn(player, orderFrom(active))
        hint(if (rounds == 1) clue else "Panel $round · $clue")
        letters(words.map { word -> word.map { if (hidden(it)) '_' else it }.joinToString("") })
        if (news.isNotEmpty() && phase == Phase.SPIN) hint(news)
        if (!plays) {
            val name = names[active]
            when (phase) {
                Phase.CONSONANT -> hint(if (wedge == DOUBLE) "🎡 $name puede doblar su dinero. Pide una consonante." else "🎡 $name juega por $wedge € cada letra. Pide una consonante.")
                Phase.VOWEL -> hint("$name compra una vocal.")
                Phase.SOLVE -> hint("$name va a resolver el panel…")
                else -> Unit
            }
            panel("Dinero de este panel", names.indices.map { Line(names[it], "${money[it]} €", it == active) })
            if (used.isNotEmpty()) hint("Ya han dicho: ${used.sorted().joinToString(" ")}")
            return
        }
        fun keys(letters: String, columns: Int) = grid(columns, letters.map { Cell("$it", if (it in used) null else act("letter" to "$it"), dim = it in used) }, flat = true)
        when (phase) {
            Phase.CONSONANT -> {
                title(if (wedge == DOUBLE) "¡Dobla tu dinero! Pide una consonante" else "$wedge € por letra. Pide una consonante")
                keys(CONSONANTS, 6)
            }
            Phase.VOWEL -> {
                title("Elige una vocal por $price €")
                keys(VOWELS, 5)
                button("Volver", act("back" to true))
            }
            Phase.SOLVE -> {
                field("answer", "¿Qué pone en el panel?", 60)
                hint("Si te equivocas, pierdes el turno.")
                button("Volver", act("back" to true))
                main("Resolver", act(), needs = "answer")
            }
            else -> {
                title("Llevas ${money[player]} € en este panel")
                val consonants = left(CONSONANTS)
                if (!consonants) hint("Ya no quedan consonantes: las vocales son gratis.")
                if (left(VOWELS)) button("Comprar vocal ($price €)", act("vowel" to true), enabled = money[player] >= price)
                button("Sé lo que pone", act("solve" to true))
                if (consonants) main("🎡 Girar la ruleta", act("spin" to true))
            }
        }
    }
}
