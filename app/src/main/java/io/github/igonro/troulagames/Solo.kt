package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.random.Random
import org.json.JSONObject

/** Una prueba corta. [judge] da el resultado de lo que se ha hecho: milisegundos (negativos si uno se queda corto) o, en La trituradora, monedas. */
private class Challenge(val judge: (JSONObject) -> Int, val show: ScreenBuilder.() -> Unit)

private const val MISS_MS = 2_000
private const val MAX_MS = 60_000

/**
 * Minijuego que cada persona hace en su pantalla, con las mismas pruebas para todos.
 * Con [aim] cuenta lo que se ha desviado cada uno, así que no hay aciertos ni fallos.
 */
private class SoloSpec(val count: Int, val prize: Boolean = false, val aim: Boolean = false, val make: (index: Int, random: Random) -> Challenge)

private fun JSONObject.ms() = optInt("ms").coerceIn(0, MAX_MS)

private val Inks = listOf("ROJO" to Color(0xFFFF7D6E), "AZUL" to Color(0xFF63BDFF), "VERDE" to Color(0xFF3FD3A5), "AMARILLO" to Color(0xFFFFCB3D))
private val Opposites = listOf("ARRIBA" to "ABAJO", "IZQUIERDA" to "DERECHA", "SÍ" to "NO", "FRÍO" to "CALOR", "DÍA" to "NOCHE", "BLANCO" to "NEGRO", "ABIERTO" to "CERRADO", "RÁPIDO" to "LENTO")

// Se parecen, pero se distinguen también en pantallas pequeñas. Todos existen en Android 10 (Emoji 12.0) y en los navegadores actuales.
internal val SoloTwins = listOf(
    "😀" to "😎", "🐶" to "🐻", "🌝" to "🌞", "🐱" to "🐯", "🍎" to "🍅", "⚽" to "🏀", "🐭" to "🐹", "🌲" to "🌵", "🚗" to "🚕", "🍩" to "🍪", "🐸" to "🐲", "🎈" to "🍒",
    "🦕" to "🦖", "🦊" to "🦝", "🦜" to "🦚", "🦩" to "🦢", "🦓" to "🦒", "🦞" to "🦀", "🥐" to "🥨", "🧇" to "🥞", "🥑" to "🍐", "🧁" to "🎂", "🛸" to "🪐", "🪁" to "🪂",
)
internal val SoloThings = listOf(
    "🍕", "🐱", "⚽", "🌵", "🚗", "🎈", "🍌", "👻", "🐟", "🎁",
    "🦊", "🦉", "🦖", "🦩", "🦞", "🥑", "🥨", "🧁", "🛸", "🧲", "🧭", "🪁",
)

private val Solos = mapOf(
    Game.SALIDA to SoloSpec(3) { _, random ->
        val wait = random.nextInt(1500, 4500)
        Challenge({ if (it.has("early")) MISS_MS else it.ms() }) {
            frame(wait) { signal(false, act("early" to true)) }
            signal(true, act("go" to true))
        }
    },
    Game.TRAMPOSOS to SoloSpec(8) { index, random ->
        if (index % 2 == 0) {
            val (a, b) = Opposites.random(random).let { if (random.nextBoolean()) it else it.second to it.first }
            val cells = listOf(Cell(a, act("right" to false)), Cell(b, act("right" to true))).shuffled(random)
            Challenge({ it.ms() + if (it.optBoolean("right")) 0 else MISS_MS }) {
                hint("Toca lo CONTRARIO de…")
                card(a)
                options(cells, 2)
            }
        } else {
            val (word, ink) = Inks.shuffled(random).let { it[0].first to it[1] }
            Challenge({ it.ms() + if (it.optBoolean("right")) 0 else MISS_MS }) {
                hint("¿De qué COLOR es la tarjeta? No leas lo que pone")
                card(word, color = ink.second, filled = true)
                options(Inks.map { Cell(it.first, act("right" to (it == ink))) }, 2)
            }
        }
    },
    Game.DIFERENTE to SoloSpec(6) { index, random ->
        val (many, one) = SoloTwins.random(random)
        val side = 4 + index / 2
        val place = random.nextInt(side * side)
        Challenge({ it.ms() + if (it.optBoolean("right")) 0 else MISS_MS }) {
            hint("Toca el que no es como los demás")
            grid(side, List(side * side) { Cell(if (it == place) one else many, act("right" to (it == place))) })
        }
    },
    Game.CUENTA to SoloSpec(4) { index, random ->
        val things = SoloThings.shuffled(random).take(3)
        val count = random.nextInt(3, 7 + index)
        val cells = (List(count) { things[0] } + List(20 - count) { things.drop(1).random(random) }).shuffled(random)
        val answers = (listOf(count) + (count - 3..count + 3).filter { it != count && it > 0 }.shuffled(random).take(3)).sorted()
        Challenge({ it.ms() + if (it.optBoolean("right")) 0 else 2 * MISS_MS }) {
            frame(4000) {
                hint("¡Memoriza! Te preguntaremos cuántos había de uno.")
                grid(5, cells.map { Cell(it) })
            }
            big("¿Cuántos ${things[0]} había?")
            options(answers.map { Cell("$it", act("right" to (it == count))) }, 2)
        }
    },
    Game.EXPRES to SoloSpec(2) { index, random ->
        val values = if (index == 0) (1..12).map { "$it" } else ('A'..'L').map { "$it" }
        val cells = values.shuffled(random)
        Challenge({ it.ms() + it.optInt("errors") * MISS_MS / 2 }) {
            hint(if (index == 0) "Toca los números en orden, del 1 al 12" else "Ahora las letras, de la A a la L")
            picker(3, cells.map { Cell(it) }, values.size, order = values.map(cells::indexOf), flat = true)
        }
    },
    Game.MEMORIA to SoloSpec(3) { index, random ->
        val count = 4 + index
        val lit = (0 until 16).shuffled(random).take(count).toSet()
        Challenge({ it.ms() + (it.getJSONArray("picks").ints() - lit).size * MISS_MS }) {
            frame(2200) {
                hint("Memoriza las casillas iluminadas")
                grid(4, List(16) { Cell("", color = if (it in lit) Inks[3].second else Color(0xFF3A3550), dim = it !in lit) }, look = "pads")
            }
            hint("Toca las $count casillas que se han iluminado")
            picker(4, List(16) { Cell("", says = "Casilla ${it + 1}") }, count)
        }
    },
    Game.ECO to SoloSpec(3) { index, random ->
        val melody = List(3 + index) { random.nextInt(4) }
        fun pads(lit: Int) = Inks.mapIndexed { i, (name, color) -> Cell("", color = color, dim = i != lit, says = if (i == lit) "${name.lowercase()}, encendido" else name.lowercase()) }
        Challenge({ sent ->
            val picks = sent.getJSONArray("picks").ints()
            sent.ms() + melody.indices.count { picks.getOrNull(it) != melody[it] } * MISS_MS
        }) {
            melody.forEachIndexed { step, it ->
                frame(350) {
                    hint("Mira el orden de los colores")
                    grid(2, pads(-1), look = "pads")
                }
                frame(650) {
                    hint("Mira el orden de los colores")
                    sound("echo$it", step)
                    grid(2, pads(it), look = "pads")
                }
            }
            hint("Repite los ${melody.size} colores en el mismo orden")
            picker(2, Inks.map { (name, color) -> Cell("", color = color, says = name.lowercase()) }, melody.size, repeats = true, look = "pads")
        }
    },
    Game.CRONO to SoloSpec(3, aim = true) { index, random ->
        val target = listOf(5, 7, 9)[index] + random.nextInt(2)
        val seen = 3
        Challenge({ it.ms() + seen * 1000 - target * 1000 }) {
            repeat(seen) { second ->
                frame(1000) {
                    hint("Para el reloj justo en el segundo $target")
                    stopwatch(second, target)
                }
            }
            hint("Sigue contando mentalmente y párate en el $target")
            stopwatch(-1, target, act("stop" to true))
            main("¡Parar!", act("stop" to true))
        }
    },
    Game.TRITURADORA to SoloSpec(3, prize = true) { _, random ->
        val steps = random.nextInt(6, 40)
        Challenge({ it.optInt("cash").coerceIn(0, steps * 5) }) {
            for (value in 1..steps) {
                frame(280) {
                    hint("El premio sube hasta que la máquina lo tritura")
                    shredder("${value * 5}", value, false)
                    main("¡Cobrar ya!", act("cash" to value * 5))
                }
            }
            frame(1200) {
                sound("shred", steps)
                big("💥 ¡Triturado!")
                shredder("", steps, true)
            }
            auto(act("cash" to 0))
        }
    },
)

/** Todos hacen las mismas pruebas, cada uno en su pantalla y a su ritmo. Gana quien menos tiempo sume, con lo que cuestan los fallos. */
class SoloRoom(names: List<String>, game: Game, random: Random = Random) : TableGame(names) {
    private val spec = Solos.getValue(game)
    private val challenges = List(spec.count) { spec.make(it, random) }
    private val results = List(names.size) { mutableListOf<Int>() }

    /** Quienes han fallado en su última prueba. */
    private val missed = mutableSetOf<Int>()

    /** Con un solo móvil, quienes ya han visto cómo les ha ido. */
    private val seen = mutableSetOf<Int>()
    private var closed = false

    override val pending get() = if (closed) emptyList() else names.indices.filter { results[it].size < challenges.size || onePhone && it !in seen }
    override val step get() = "solo"

    /** Es lo que se da para cada una de las pruebas. */
    override val patience get() = 40

    /** Cada prueba empieza de cero en la pantalla de quien la hace. */
    override fun stepFor(player: Int) = "$step${results[player].size}$closed"
    override fun standing() = results.map { if (spec.prize) it.sum() else if (it.size < challenges.size) Int.MIN_VALUE + it.size else -total(it) }

    private fun total(results: List<Int>) = results.sumOf(::abs)

    override fun play(player: Int, action: JSONObject) {
        if (pending.isEmpty()) {
            if (player == 0 && action.has("next")) finish()
            return
        }
        if (player !in pending) return
        if (results[player].size == challenges.size) {
            if (action.has("seen")) seen += player
            return
        }
        val result = challenges[results[player].size].judge(action)
        results[player] += result
        // Los fallos suman tiempo al que se ha tardado.
        if (action.has("early") || !spec.prize && !spec.aim && result > action.ms()) missed += player else missed -= player
    }

    override fun force() {
        closed = true
    }

    private fun shown(value: Int) = if (spec.prize) "$value monedas" else "%.2f s".format(abs(value) / 1000f).replace('.', ',')

    private fun failed(player: Int) = player in missed || spec.prize && results[player].lastOrNull() == 0

    private fun lastRound(player: Int): String {
        val last = results[player].last()
        val how = if (!spec.aim) (if (failed(player)) "❌" else "✅") else if (last < 0) "te has quedado corto" else "te has pasado"
        return "Tu última ronda: $how ${shown(last)}"
    }

    private fun ScreenBuilder.results(player: Int) {
        val standing = standing()
        val winners = names.indices.filter { standing[it] == standing.max() }
        big(if (winners.size == 1) "Gana ${winners.names()}" else "Ganan ${winners.names()}")
        scores(
            "Resultados",
            names.indices.sortedByDescending { standing[it] }.map { Standing(names[it], if (results[it].size < challenges.size && !spec.prize) "sin acabar" else shown(total(results[it])), standing.count { other -> other > standing[it] } + 1, it, !onePhone && it == player) },
            podium = true,
        )
    }

    override fun ScreenBuilder.end(player: Int) {
        sound("hit", "end")
        cheer("end")
        results(player)
    }

    override fun ScreenBuilder.show(player: Int) {
        val mine = results[player]
        if (pending.isEmpty()) {
            val best = standing().max()
            results(player)
            if (!onePhone && mine.size == challenges.size) hint(lastRound(player))
            if (!spec.prize) hint(if (spec.aim) "Es lo que se ha desviado cada uno en total." else "Gana el tiempo más corto. Cada fallo suma segundos.")
            sound(if (standing()[player] == best) "hit" else "pass", "solo")
            if (player == 0) main("Continuar", act("next" to true)) else note("${names[0]} continúa cuando estéis listos.")
            return
        }
        together(player, if (mine.size == challenges.size) "Resultado" else "Ronda ${mine.size + 1} de ${challenges.size}")
        val failed = failed(player)
        if (mine.size == challenges.size) {
            hint(lastRound(player))
            result(shown(total(mine)), if (spec.prize) "Tu resultado" else if (spec.aim) "Lo que te has desviado en total" else "Tu tiempo, con lo que suman los fallos")
            if (onePhone) main("Listo", act("seen" to true))
            return
        }
        if (mine.isEmpty()) {
            listOf("3", "2", "1").forEach { frame(700) { big(it) } }
        } else {
            // Antes de la siguiente prueba, para que nadie se quede sin saber cómo le ha ido.
            frame(if (spec.aim) 1500 else 900) {
                sound(if (failed) "foul" else "hit", "${mine.size}")
                hint("Ronda ${mine.size}${if (!spec.aim) "" else if (mine.last() < 0) ": te has quedado corto" else ": te has pasado"}")
                big(if (spec.aim) shown(mine.last()) else "${if (failed) "❌" else "✅"} ${shown(mine.last())}")
            }
        }
        challenges[mine.size].show(this)
    }
}

/** La patata va de mano en mano. Para soltarla hay que encontrar algo, y pierde quien la tenga cuando quema. */
class PatataRoom(names: List<String>, private val random: Random = Random) : TableGame(names) {
    private var holder = names.indices.random(random)
    private var burns = 0
    private var ticks = fuse()
    private var passes = 0
    private var missed = false
    private lateinit var cells: List<String>
    private lateinit var target: String
    private val burnt get() = ticks <= 0

    init {
        deal()
    }

    private fun fuse() = ticksIn(random.nextInt(12, 32))
    private fun deal() {
        cells = (SoloThings + SoloTwins.map { it.first }).distinct().shuffled(random).take(16)
        target = cells.random(random)
    }

    override val pending get() = if (burnt) emptyList() else listOf(holder)

    /** Más de lo que tarda en quemar. Solo se le quita a quien está ausente. */
    override val patience get() = 40
    override val ownClock get() = true
    override val secret get() = false
    override val step get() = "$burns-$passes-$burnt"
    override fun standing() = scores.map { it }

    override val tickMs = MINI_TICK_MS

    override fun tick() {
        if (over || burnt) return
        ticks--
        if (burnt) scores[holder]--
    }

    override fun play(player: Int, action: JSONObject) {
        if (burnt) {
            if (player != 0 || !action.has("next")) return
            if (++burns == BURNS) {
                finish()
            } else {
                ticks = fuse()
                holder = names.indices.random(random)
                missed = false
                passes++
                deal()
            }
            return
        }
        if (player != holder || !action.has("right")) return
        missed = !action.optBoolean("right")
        if (!missed) holder = (names.indices - holder).random(random)
        passes++
        deal()
    }

    override fun force() {
        missed = false
        holder = (holder + 1) % names.size
        passes++
        deal()
    }

    override fun ScreenBuilder.show(player: Int) {
        if (burnt) {
            sound("boom", burns)
            big("🔥 ¡Quema!")
            hint("La tenía ${names[holder]}")
            // Cada uno con sus quemaduras, y marcado el que se acaba de quemar.
            corro(names.indices.map { Standing(names[it], if (scores[it] < 0) "🔥${-scores[it]}" else "", 0, it, it == player && !onePhone) }, "💥", holder)
            if (player == 0) main(if (burns + 1 == BURNS) "Ver resultado" else "Patata ${burns + 2} de $BURNS", act("next" to true)) else note("${names[0]} continúa cuando estéis listos.")
            return
        }
        if (player != holder) {
            wait("${names[holder]} tiene la patata")
            corro(names.indices.map { Standing(names[it], if (it == holder) "🥔" else "", 0, it, it == player && !onePhone) }, "🔥", holder)
            hint("Puede tocarte en cualquier momento. ¡Atentos!")
            return
        }
        you(if (onePhone) "¡${names[holder]} tiene la patata!" else "¡Tienes la patata!")
        sound(if (missed) "foul" else if (passes > 0) "potato" else "tick", passes)
        big("Busca $target y pásala")
        if (missed) hint("¡Ese no era! Ahora busca este.")
        grid(4, cells.map { Cell(it, act("right" to (it == target))) })
    }

    private companion object {
        const val BURNS = 3
    }
}
