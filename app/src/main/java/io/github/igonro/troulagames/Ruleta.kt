package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val VOWEL_PRICE = 50
private const val LEAST_PRIZE = 100
private const val BANKRUPT = 0
private const val LOSE_TURN = -1
private const val DOUBLE = 2
/** Los gajos en el orden en que están pintados. Todos son igual de anchos, así que cada uno sale con la misma probabilidad. */
private val Wheel = listOf(200, 25, 100, BANKRUPT, 75, 150, 50, 100, LOSE_TURN, 75, 50, DOUBLE, 100, 150, 75)

/** Lo que tarda en pararse la ruleta. La espera es parte del juego. */
private const val SPIN_MS = 2900

private fun wedgeColor(value: Int) = Color(
    when (value) {
        BANKRUPT -> 0xFF1B1240
        LOSE_TURN -> 0xFFF4EEDC
        DOUBLE -> 0xFFB59BFF
        25 -> 0xFF63BDFF
        50 -> 0xFF3FD3A5
        75 -> 0xFFFFA95C
        100 -> 0xFFFFCB3D
        150 -> 0xFFFF94CB
        else -> 0xFFFF7D6E
    },
)

private fun wedgeLabel(value: Int) = when (value) {
    BANKRUPT -> "QUIEBRA"
    LOSE_TURN -> "PIERDE TURNO"
    DOUBLE -> "×2"
    else -> "$value"
}

private fun wedgeSays(value: Int) = when (value) {
    BANKRUPT -> "Quiebra"
    LOSE_TURN -> "Pierde turno"
    DOUBLE -> "Dobla el dinero"
    else -> "$value euros"
}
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

    /** Gajo en el que está parada la ruleta, cuántas veces se ha girado y el movimiento justo después del último giro. */
    private var slot = 0
    private var spins = 0
    private var spunAt = -1
    private var spinner = 0
    private var before = IntArray(names.size)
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

    /** Turnos seguidos que se han saltado. */
    private var skipped = 0

    override val unit get() = " €"
    override val secret get() = false
    override val pending get() = if (phase == Phase.RESULT) emptyList() else listOf(active)
    override val patience get() = if (phase == Phase.SOLVE) WRITE_SECONDS else TURN_SECONDS
    override val step get() = "$phase$moves"

    /** Con pocas letras por salir ya se adivina el panel. Hasta entonces, se piden letras que probablemente estén. */
    override fun botHint(player: Int): JSONObject? {
        val missing = panel.filter(::hidden).map(::bare)
        return when {
            player != active -> null
            phase == Phase.SPIN -> act((if (missing.size * 3 <= panel.count(Char::isLetter) || !left(CONSONANTS)) "solve" else "spin") to true)
            phase == Phase.SOLVE -> act("answer" to panel)
            phase == Phase.CONSONANT || phase == Phase.VOWEL -> missing.filter { it in if (phase == Phase.CONSONANT) CONSONANTS else VOWELS }.randomOrNull(random)?.let { act("letter" to "$it") }
            else -> null
        }
    }

    override fun play(player: Int, action: JSONObject) {
        if (phase == Phase.RESULT) {
            if (player == 0 && action.has("next") && nextRound()) {
                active = (active + 1) % names.size
                deal()
            }
            return
        }
        if (player != active) return
        skipped = 0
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
        slot = Wheel.indices.filter { Wheel[it] != DOUBLE || money[active] > 0 }.random(random)
        wedge = Wheel[slot]
        spins++
        spinner = active
        before = money.copyOf()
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
        spunAt = moves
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
        if (phase == Phase.RESULT) return
        lose("Se salta a ${names[active]}.")
        // Nadie va a resolverlo.
        if (++skipped >= 2 * names.size) {
            news = "Se han saltado demasiados turnos."
            phase = Phase.RESULT
        }
    }

    /** La ruleta, con el gajo de doblar apagado si quien juega no tiene dinero. Solo se puede girar desde el móvil de quien juega. */
    private fun ScreenBuilder.wheel(player: Int, canSpin: Boolean) = wheel(
        Wheel.map { Cell(wedgeLabel(it), color = wedgeColor(it), dim = it == DOUBLE && money[active] == 0, says = wedgeSays(it)) },
        slot,
        spins,
        if (canSpin && player == active && phase == Phase.SPIN && left(CONSONANTS)) act("spin" to true) else null,
        if (spins == 0) "La ruleta" else "La ruleta está en ${wedgeSays(Wheel[slot]).lowercase()}",
    )

    /** Lo que lleva cada uno en este panel, con su ficha. */
    private fun ScreenBuilder.purses(player: Int, amounts: IntArray) = scores(
        "",
        names.indices.map { Standing(names[it], "${amounts[it]} €", if (amounts[it] > 0 && amounts[it] == amounts.max()) 1 else 0, it, it == if (onePhone) active else player) },
        limit = 3,
    )

    private fun ScreenBuilder.board(words: List<String>) {
        hint(if (rounds == 1) clue else "Panel $round · $clue")
        letters(words.map { word -> word.map { if (hidden(it)) '_' else it }.joinToString("") })
    }

    override fun ScreenBuilder.show(player: Int) {
        val words = panel.split(' ')
        look("show")
        if (phase == Phase.RESULT) {
            sound(if (skipped > 0) "pass" else "hit", moves)
            big(if (skipped > 0) "Nadie resuelve el panel" else "¡${names[active]} resuelve el panel!")
            letters(words)
            hint(news)
            ranking(player, "Dinero", names.indices.map { if (it == active && skipped == 0) money[it] else 0 })
            between(player, "Siguiente panel")
            return
        }
        // Justo después de girar, todos la ven dar vueltas y pararse antes de saber qué ha salido.
        if (spunAt == moves) {
            frame(SPIN_MS) {
                turn(player, orderFrom(spinner))
                sound("spin", spins)
                board(words)
                title(if (spinner == player && !onePhone) "Girando…" else "${names[spinner]} gira la ruleta…")
                wheel(player, canSpin = false)
                purses(player, before)
            }
        }
        if (moves > 0) sound(if (phase == Phase.CONSONANT) "tick" else if (good) "hit" else "foul", moves)
        val plays = player == active
        turn(player, orderFrom(active))
        board(words)
        if (news.isNotEmpty() && phase == Phase.SPIN) hint(news)
        if (!plays) {
            val name = names[active]
            when (phase) {
                Phase.CONSONANT -> title(if (wedge == DOUBLE) "$name puede doblar su dinero" else "$name juega por $wedge € cada letra")
                Phase.VOWEL -> title("$name compra una vocal")
                Phase.SOLVE -> title("$name va a resolver el panel…")
                else -> Unit
            }
            wheel(player, canSpin = false)
            purses(player, money)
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
                val consonants = left(CONSONANTS)
                if (!consonants) hint("Ya no quedan consonantes: las vocales son gratis.")
                wheel(player, canSpin = true)
                purses(player, money)
                if (left(VOWELS)) button("Vocal por $price €", act("vowel" to true), enabled = money[player] >= price)
                button("Sé lo que pone", act("solve" to true))
                if (consonants) main("🎡 Girar la ruleta", act("spin" to true))
            }
        }
    }
}
