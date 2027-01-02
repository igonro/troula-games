package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject

private const val BALLS = 30
private const val AT_ONCE = 2
private const val SIDE = 3

/** Las castañas de cada premio. Completar el cartón vale lo mismo que ganar cualquier otro minijuego. */
private const val LINE_COINS = 2
private const val BINGO_COINS = 5

/** Lo que se ve el cartón antes de empezar, lo que tarda cada pareja de bolas y lo que queda para repasar después de la última. */
private const val LOOK_SECONDS = 5
private const val BALLS_SECONDS = 4
private const val LAST_SECONDS = 8

/** Un cartón de 3 × 3: en cada columna, tres números de su decena, de menor a mayor. */
fun flashCard(random: Random = Random): List<Int> {
    val columns = List(SIDE) { column -> (column * 10 + 1..column * 10 + 10).shuffled(random).take(SIDE).sorted() }
    return List(SIDE * SIDE) { columns[it % SIDE][it / SIDE] }
}

/**
 * Bingo de menos de un minuto para el Modo Esmorga: un cartón pequeño por persona, 30 bolas y de dos en dos. Como no se paga nada, lo que se
 * arriesga es seguir jugando: quien canta línea sin tenerla ya no puede cantarla, y quien canta bingo sin tenerlo queda fuera.
 */
class BingoFlashRoom(names: List<String>, random: Random = Random) : TableGame(names) {
    private val cards = names.map { flashCard(random) }
    private val balls = (1..BALLS).shuffled(random)
    private val marks = names.map { mutableSetOf<Int>() }

    /** Los números que no habían salido al cantar mal. Se ven tachados hasta las siguientes bolas. */
    private val wrong = MutableList(names.size) { emptySet<Int>() }

    /** Quienes ya no pueden cantar línea y quienes están fuera. */
    private val noLine = mutableSetOf<Int>()
    private val out = mutableSetOf<Int>()
    private var drawn = 0
    private var ticks = ticksIn(LOOK_SECONDS)
    private var line = -1

    /** Las bolas que habían salido al cantar línea, para anunciarla solo entonces. */
    private var lineAt = -1
    private var bingo = -1
    private var closed = false

    override val pending get() = emptyList<Int>()
    override val secret get() = false
    override val step get() = if (closed) "result" else "draw"
    override val tickMs = MINI_TICK_MS
    override fun standing() = names.indices.map { (if (it == line) LINE_COINS else 0) + if (it == bingo) BINGO_COINS else 0 }
    override val coins get() = if (over) standing() else null
    override fun force() = Unit

    override fun tick() {
        if (over || closed || --ticks > 0) return
        if (drawn == BALLS) {
            closed = true
            return
        }
        drawn += AT_ONCE
        ticks = ticksIn(if (drawn == BALLS) LAST_SECONDS else BALLS_SECONDS)
        names.indices.forEach { if (it !in out) wrong[it] = emptySet() }
    }

    override fun play(player: Int, action: JSONObject) {
        when {
            closed -> if (player == 0 && action.has("next")) finish()
            player in out -> Unit
            action.has("unmark") -> marks[player] -= action.optInt("unmark")
            else -> mark(player, action.optInt("mark"))
        }
    }

    private fun mark(player: Int, number: Int) {
        val card = cards[player]
        if (number !in card) return
        marks[player] += number
        val called = balls.take(drawn).toSet()
        if (marks[player].size == card.size) {
            wrong[player] = marks[player] - called
            if (wrong[player].isEmpty()) bingo = player else out += player
            closed = bingo >= 0 || out.size == names.size
            return
        }
        // Una vez cantada, o si ya no puede cantarla, no se comprueba nada: si no, se sabría gratis qué números están mal.
        if (line >= 0 || player in noLine) return
        val row = card.chunked(SIDE).first { number in it }
        if (!marks[player].containsAll(row)) return
        wrong[player] = row.toSet() - called
        if (wrong[player].isEmpty()) {
            line = player
            lineAt = drawn
        } else {
            noLine += player
            marks[player] -= wrong[player]
        }
    }

    private fun prizes() = "Línea: ${if (line < 0) "$LINE_COINS castañas" else names[line]} · Bingo: $BINGO_COINS castañas"

    private fun ScreenBuilder.card(player: Int, note: String, mine: Boolean) = ticket(
        if (mine) "Tu cartón" else "Cartón de ${names[player]}", note, if (player in out) VoidTicket else TicketColors[player % TicketColors.size], SIDE,
        cards[player].map {
            when (it) {
                in wrong[player] -> Cell("$it", mark = Mark.WRONG, says = "$it, no ha salido")
                in marks[player] -> Cell("$it", act("unmark" to it).takeIf { mine && player !in out }, mark = Mark.RIGHT, says = "$it, marcado")
                else -> Cell("$it", act("mark" to it).takeIf { mine && player !in out })
            }
        },
        stamp = if (player in out) VOID_STAMP else "",
    )

    override fun ScreenBuilder.show(player: Int) {
        if (closed) return result(player)
        val left = SIDE * SIDE - marks[player].size
        val failed = wrong[player].isNotEmpty()
        when {
            player in out -> wait("❌ ¡Bingo falso! Estás fuera")
            failed -> soon("❌ ¡Línea falsa! Ya no puedes cantarla")
            left == 1 -> soon("¡Te falta uno para el bingo!")
            else -> you("Marca lo que salga")
        }
        val last = balls.take(drawn).takeLast(AT_ONCE)
        val shout = lineAt == drawn
        if (failed) sound("foul", wrong[player].hashCode()) else if (shout) sound("hit", "line") else sound("tick", drawn)
        say(if (shout) "¡Línea! ${names[line]}" else last.joinToString(". "))
        if (drawn == 0) {
            big("¡Atentos!")
            hint("Salen dos bolas cada $BALLS_SECONDS segundos.")
        } else {
            balls(last, "Bolas $drawn de $BALLS", Game.FLASH.color)
        }
        hint(prizes())
        card(player, if (player in out) "" else (if (player in noLine && line < 0) "Sin línea · " else "") + if (left == 1) "Falta 1" else "Faltan $left", mine = true)
        if (drawn == BALLS) progress("Han salido todas. ¡Repasa tu cartón!", ticks, ticksIn(LAST_SECONDS))
    }

    private fun ScreenBuilder.result(player: Int) {
        sound(if (player == bingo) "hit" else "timeUp", "end")
        val shout = if (bingo < 0) "Nadie ha cantado bingo" else "¡Bingo! Gana ${names[bingo]}"
        say(shout)
        big(shout)
        if (bingo >= 0) card(bingo, "$BINGO_COINS castañas", mine = false)
        hint(if (line < 0) "Nadie ha cantado línea" else "¡Línea! ${names[line]}: $LINE_COINS castañas")
        if (player == 0) main("Continuar", act("next" to true)) else note("${names[0]} continúa cuando estéis listos.")
    }
}
