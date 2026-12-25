package io.github.igonro.troulagames

import kotlin.math.abs
import kotlin.random.Random
import org.json.JSONObject

private const val SEA = 8
private val Fleet = listOf(4, 3, 3, 2)

/** Barcos colocados al azar, sin que se toquen ni en diagonal. Cada uno son sus casillas. */
fun randomFleet(random: Random = Random): List<List<Int>> {
    while (true) {
        val ships = mutableListOf<List<Int>>()
        for (size in Fleet) {
            val spots = (0 until SEA * SEA).flatMap { start ->
                val across = if (start % SEA + size <= SEA) List(size) { start + it } else null
                val down = if (start / SEA + size <= SEA) List(size) { start + it * SEA } else null
                listOfNotNull(across, down)
            }.filter { spot -> ships.none { ship -> ship.any { it in around(spot) } } }
            ships += spots.randomOrNull(random) ?: break
        }
        if (ships.size == Fleet.size) return ships
    }
}

/** Las casillas de un barco y todas las que tiene pegadas. */
private fun around(ship: List<Int>) = (0 until SEA * SEA).filter { cell -> ship.any { abs(it % SEA - cell % SEA) <= 1 && abs(it / SEA - cell / SEA) <= 1 } }

/** Hundir la flota entre dos bandos. Si son más de dos, en cada bando disparan por turnos. */
class TocadoRoom(names: List<String>, private val random: Random = Random) : TableGame(names) {
    private enum class Phase { PLACE, SHOOT }
    private class Side(val members: List<Int>, var ships: List<List<Int>>) {
        val shots = mutableSetOf<Int>()
        var ready = false
        var next = 0

        /** El último disparo que ha recibido. */
        var latest = -1
        val sunk get() = ships.filter { shots.containsAll(it) }
        val lost get() = sunk.size == ships.size
    }

    private var phase = Phase.PLACE
    private val sides = names.indices.shuffled(random).let { all -> List(2) { side -> Side(all.filterIndexed { index, _ -> index % 2 == side }.sorted(), randomFleet(random)) } }
    private var active = random.nextInt(2)
    private var moves = 0
    private var news = ""
    private var hit = false
    private val shooter get() = sides[active].let { it.members[it.next % it.members.size] }
    private fun sideOf(player: Int) = sides.indexOfFirst { player in it.members }

    override val pending get() = if (phase == Phase.PLACE) sides.filter { !it.ready }.map { it.members.first() }.sorted() else listOf(shooter)
    override val step get() = "$phase$moves"
    override fun standing() = names.indices.map { if (sides[sideOf(it)].lost) 0 else 1 }

    override fun play(player: Int, action: JSONObject) {
        if (player !in pending) return
        val own = sides[sideOf(player)]
        if (phase == Phase.PLACE) {
            if (action.has("move")) own.ships = randomFleet(random)
            if (action.has("ready")) own.ready = true
            if (pending.isEmpty()) {
                phase = Phase.SHOOT
                news = "¡Empieza la batalla!"
            }
            return
        }
        val cell = action.optInt("cell", -1)
        if (cell in 0 until SEA * SEA) shoot(cell)
    }

    private fun shoot(cell: Int) {
        val enemy = sides[1 - active]
        val name = names[shooter]
        if (!enemy.shots.add(cell)) return
        enemy.latest = cell
        moves++
        val ship = enemy.ships.firstOrNull { cell in it }
        hit = ship != null
        news = when {
            ship == null -> "💧 $name dispara${at(" a", cell)} y… ¡agua!"
            enemy.shots.containsAll(ship) -> "🔥 ¡$name hunde un barco de ${ship.size}!"
            else -> "💥 ¡Tocado${at(" en", cell)}! $name sigue disparando."
        }
        // Alrededor de un barco hundido solo puede haber agua.
        if (ship != null && enemy.shots.containsAll(ship)) enemy.shots += around(ship)
        if (enemy.lost) finish()
        if (hit) return
        sides[active].next++
        active = 1 - active
    }

    override fun force() {
        if (phase == Phase.PLACE) {
            sides.forEach { it.ready = true }
            phase = Phase.SHOOT
        } else {
            shoot((0 until SEA * SEA).filter { it !in sides[1 - active].shots }.random(random))
        }
    }

    /** Por equipos, la casilla se dice por su letra y su número. */
    private fun at(word: String, cell: Int) = if (names.size > 2) "$word ${spot(cell)}" else ""
    private fun spot(cell: Int) = "${"ABCDEFGH"[cell / SEA]}${cell % SEA + 1}"

    /** El mar de un bando. Con [own] se ven sus barcos y, si no, solo los que ya se han hundido. */
    private fun ScreenBuilder.sea(side: Side, own: Boolean, canShoot: Boolean, label: String = "") = sea(
        SEA,
        List(SEA * SEA) { cell ->
            val ship = side.ships.firstOrNull { cell in it }
            when {
                cell in side.shots && ship != null -> Cell("", mark = Mark.WRONG, says = "${spot(cell)}, ${if (side.shots.containsAll(ship)) "hundido" else "tocado"}")
                cell in side.shots -> Cell("", mark = Mark.RIGHT, says = "${spot(cell)}, agua")
                own && ship != null -> Cell("", says = "${spot(cell)}, barco")
                else -> Cell("", if (canShoot) act("cell" to cell) else null, says = spot(cell))
            }
        },
        side.ships.filter { own || it in side.sunk }.map { Boat(it, it in side.sunk) },
        side.latest,
        label,
        if (label.isEmpty()) emptyList() else side.ships.sortedByDescending { it.size }.map { it.size to (it in side.sunk) },
    )

    override fun ScreenBuilder.show(player: Int) {
        look("sea")
        val side = sideOf(player)
        val own = sides[side]
        val enemy = sides[1 - side]
        val mates = own.members - player
        if (phase == Phase.PLACE) {
            val decides = own.members.first()
            when {
                own.ready -> wait("Esperando a ${enemy.members.names()}")
                player == decides -> you("Coloca tus barcos")
                else -> wait("${names[decides]} coloca los barcos")
            }
            hint("Contra ${enemy.members.names()}" + if (mates.isEmpty()) ". No ve tus barcos." else ". Vas con ${mates.names()}.")
            sea(own, own = true, canShoot = false)
            if (player == decides && !own.ready) {
                button("Colocar de otra forma", act("move" to true))
                main("¡Listos para la batalla!", act("ready" to true))
            }
            return
        }
        if (moves > 0) sound(if (hit) "boom" else "tick", moves)
        // Quien acaba de fallar ve dónde ha caído su disparo antes de pasar a su mar.
        if (moves > 0 && !hit && side != active) {
            frame(2000) {
                hint(news)
                sea(enemy, own = false, canShoot = false)
            }
        }
        val shoots = player == shooter
        when {
            shoots -> you("Te toca: dispara")
            side == active -> wait("Dispara ${names[shooter]}, de tu equipo. Dile dónde")
            own.members[own.next % own.members.size] == player -> soon("Dispara ${names[shooter]}. ¡Después vas tú!")
            else -> wait("Dispara ${names[shooter]}")
        }
        hint(news)
        if (side == active) {
            sea(enemy, own = false, canShoot = shoots, label = "Mar enemigo")
        } else {
            sea(own, own = true, canShoot = false, label = if (mates.isEmpty()) "Tu mar" else "Vuestro mar")
        }
    }

    override fun ScreenBuilder.end(player: Int) {
        val side = sideOf(player)
        val winner = sides.first { !it.lost }
        sound(if (player in winner.members) "hit" else "timeUp", "end")
        look("sea")
        if (player in winner.members) cheer("end")
        big(if (winner.members.size == 1) "¡Gana ${names[winner.members.single()]}!" else "¡Ganan ${winner.members.names()}!")
        hint("Así estaba el otro mar")
        sea(sides[1 - side], own = true, canShoot = false)
    }
}
