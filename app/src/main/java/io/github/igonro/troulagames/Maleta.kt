package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject

private const val CHOICE_SECONDS = 20

/** La alarma está entre la segunda carta y esta, con la misma probabilidad en todas. */
private const val CARDS = 10

/** Lo que vale la maleta para quien salga solo. */
private const val CASE_PRIZE = 8

/**
 * Pistas ciertas y distintas sobre la carta en la que está la [alarm]. Hay al menos ocho, una para cada persona, y ninguna la
 * descubre del todo.
 */
fun maletaTips(alarm: Int, random: Random): List<String> {
    val others = (2..CARDS).filter { it != alarm }
    val safe = generateSequence { others.shuffled(random).take(3).sorted() }.distinct().take(6).map { (a, b, c) -> "No está en las cartas $a, $b ni $c" }
    return (
        safe + listOfNotNull(
            "Está en una carta ${if (alarm % 2 == 0) "par" else "impar"}",
            if (alarm > 3) "No está antes de la carta ${random.nextInt(3, minOf(alarm, CARDS - 1) + 1)}" else null,
            if (alarm < CARDS - 1) "No está después de la carta ${random.nextInt(alarm + 1, CARDS)}" else null,
        )
        ).toList().shuffled(random)
}

/**
 * Cada carta reparte monedas entre quienes siguen dentro, hasta que sale la única alarma. Cada uno sabe algo sobre dónde está, y la
 * maleta solo se la lleva quien sale sin nadie más.
 */
class MaletaRoom(names: List<String>, rounds: Int, private val random: Random = Random) : TableGame(names, rounds) {
    /** Cartas en las que salen la alarma y la maleta. */
    private var alarm = 0
    private var caseTurn = 0
    private var caseHere = false
    private var tips = emptyList<String>()
    private var inside = emptySet<Int>()
    private val stays = mutableMapOf<Int, Boolean>()

    /** Lo que lleva encima cada uno en esta ronda. */
    private val bags = IntArray(names.size)

    /** Monedas que no se han podido repartir. Se las quedan quienes salgan. */
    private var floor = 0
    /** Monedas de la carta de ahora. */
    private var found = 0
    private var turn = 0
    private var ticks = 0
    private var news = ""
    private var done = false
    private val before = IntArray(names.size)

    init {
        deal()
    }

    private fun deal() {
        alarm = random.nextInt(2, CARDS + 1)
        caseTurn = random.nextInt(3, 6)
        caseHere = false
        val some = maletaTips(alarm, random)
        tips = names.indices.map { some[it % some.size] }
        inside = names.indices.toSet()
        bags.fill(0)
        scores.copyInto(before)
        floor = 0
        turn = 0
        done = false
        news = ""
        draw()
    }

    private val caught get() = turn == alarm

    private fun draw() {
        turn++
        stays.clear()
        ticks = ticksIn(CHOICE_SECONDS)
        if (caught) {
            inside.forEach { bags[it] = 0 }
            done = true
            return
        }
        if (turn == caseTurn) caseHere = true
        // Al principio sale a unas pocas por cabeza, y cada vez a más.
        found = names.size * (random.nextInt(1, 4) + turn / 4)
        inside.forEach { bags[it] += found / inside.size }
        floor += found % inside.size
    }

    override val unit get() = " monedas"
    override val pending get() = if (done) emptyList() else inside.filter { it !in stays }.sorted()
    override val step get() = "$round-$turn-$done"

    override val patience get() = CHOICE_SECONDS
    override val ownClock get() = true
    override val tickMs = MINI_TICK_MS

    override fun tick() {
        // Quien no decide a tiempo se queda.
        if (!over && !done && --ticks <= 0) resolve()
    }

    override fun play(player: Int, action: JSONObject) {
        if (done) {
            if (player == 0 && action.has("next") && nextRound()) deal()
            return
        }
        if (player in inside && player !in stays && action.has("stay")) stays[player] = action.getBoolean("stay")
        if (pending.isEmpty()) resolve()
    }

    override fun force() {
        if (!done) resolve()
    }

    private fun resolve() {
        val leaving = inside.filter { stays[it] == false }.sorted()
        val takesCase = caseHere && leaving.size == 1
        if (leaving.isNotEmpty()) {
            leaving.forEach {
                bags[it] += floor / leaving.size + if (takesCase) CASE_PRIZE else 0
                scores[it] += bags[it]
            }
            floor %= leaving.size
            inside = inside - leaving.toSet()
        }
        news = when {
            takesCase -> "💼 ¡${names[leaving.single()]} sale solo y se lleva la maleta! En total, ${bags[leaving.single()]}."
            leaving.isEmpty() -> ""
            else -> leaving.joinToString(" · ") { "🏃 ${names[it]} se va con ${bags[it]}" } + if (caseHere) ". Han salido a la vez y la maleta sigue ahí." else ""
        }
        if (takesCase) caseHere = false
        if (inside.isEmpty()) done = true else draw()
    }

    /** La fila de cartas: boca arriba las que han salido y boca abajo las que quedan. Al acabar se ve dónde estaba la alarma. */
    private fun ScreenBuilder.track() = grid(CARDS, (1..CARDS).map {
        when {
            it == alarm && (done || it == turn) -> Cell("🚨", mark = if (caught) Mark.WRONG else Mark.NONE, sub = "$it", says = "Carta $it, la alarma")
            it < turn -> Cell("💰", sub = "$it", says = "Carta $it, ya ha salido")
            it == turn -> Cell("💰", mark = Mark.CHOSEN, sub = "$it", says = "Carta $it, la de ahora")
            else -> Cell("", sub = "$it", says = "Carta $it, boca abajo")
        }
    }, flat = true, look = "deck")

    override fun ScreenBuilder.show(player: Int) {
        look("night")
        roundTitle()
        if (news.isNotEmpty()) hint(news)
        if (done) {
            sound(if (caught && player in inside) "boom" else "hit", step)
            if (caught) {
                siren()
                big("🚨 ¡Os han pillado!")
                hint("${inside.sorted().names()} ${if (inside.size == 1) "pierde" else "pierden"} lo que llevaba${if (inside.size == 1) "" else "n"} encima. La alarma era la carta $alarm.")
            } else {
                big("No queda nadie dentro")
                hint("La alarma era la carta $alarm.")
            }
            track()
            ranking(player, "Monedas a salvo", names.indices.map { scores[it] - before[it] }, limit = 3)
            secret(names.indices.joinToString("\n") { "${names[it]}: ${tips[it]}" }, "Lo que sabía cada uno")
            between(player, "Siguiente maleta")
            return
        }
        time(secondsIn(ticks))
        sound("tick", step)
        track()
        title(if (found == 1) "💰 +1 moneda" else "💰 +$found monedas")
        hint(if (inside.size == 1) "Todas para ${names[inside.single()]}" else "${found / inside.size} para cada uno de los ${inside.size} de dentro")
        if (caseHere) suitcase("¡$CASE_PRIZE monedas más para quien salga solo!")
        // Dónde puede estar la alarma ya lo dicen las cartas que siguen boca abajo.
        if (turn == CARDS - 1) {
            hint("¡La siguiente es la alarma, seguro!")
        } else if (round == 1 && turn == 1) {
            hint("La alarma está entre la 2 y la $CARDS. Quien siga dentro cuando salga lo pierde todo.")
        }
        secret(tips[player])
        if (round == 1 && turn == 1) hint("Tu chivatazo es verdad. Puedes contarlo, callártelo o mentir.")
        // Quién sigue dentro, quién ya ha decidido y quién se ha ido. Lo que lleva cada uno solo lo ve él.
        scores("", names.indices.map {
            val mine = it == player && !onePhone
            val value = when {
                it !in inside -> if (mine) "🏦 ${scores[it]} a salvo" else "🏃 fuera"
                mine -> "🎒 llevas ${bags[it]}"
                else -> "dentro"
            }
            Standing(names[it], value + if (it in stays) " ✔" else "", 0, it, mine)
        })
        if (floor > 0) hint("👣 En el suelo hay $floor para quien salga.")
        if (player !in inside) {
            wait("Estás fuera. Mira si pillan a los demás")
        } else if (player in stays) {
            wait(if (stays[player] == true) "Te quedas. Esperando a ${pending.names()}" else "Te vas. Esperando a ${pending.names()}")
        } else {
            you("¿Te quedas o te vas?")
            button("🏃 Me voy con ${bags[player]}", act("stay" to false))
            main("🎒 Me quedo", act("stay" to true))
        }
    }
}
