package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val DEALT = 4
private const val SPARE_FLOATS = 2
private const val SEEN = 3

private enum class Loot(val icon: String, val title: String, val help: String, val color: Color) {
    NAUFRAGIO("🌊", "Naufragio", "Sin salvavidas, te hundes", Color(0xFF3B6FD8)),
    SALVAVIDAS("⭕", "Salvavidas", "Se usa solo si naufragas", Color(0xFFFF7D6E)),
    CATALEJO("🔭", "Catalejo", "Mira las 3 próximas cartas", Color(0xFFFFCB3D)),
    REMOLINO("🌀", "Remolino", "Baraja el mazo", Color(0xFFB59BFF)),
    ESCAQUEO("💤", "Escaqueo", "Termina el turno sin robar", Color(0xFF3FD3A5)),
    ABORDAJE("⚔️", "Al abordaje", "Sin robar, y el siguiente juega dos turnos", Color(0xFFE8857F)),
    GARFIO("🎣", "Garfio", "Quítale una carta a alguien", Color(0xFF63BDFF)),
}

private fun Loot.face(act: JSONObject? = null, dim: Boolean = false, fresh: Boolean = false, corner: String = "") =
    Face(title, icon, help, color, act, dim = dim, fresh = fresh, corner = corner)

/** Lo que aporta cada persona al mazo. */
private val PerPlayer = listOf(Loot.CATALEJO, Loot.CATALEJO, Loot.REMOLINO, Loot.ESCAQUEO, Loot.ESCAQUEO, Loot.ABORDAJE, Loot.ABORDAJE, Loot.GARFIO, Loot.GARFIO)

/** En cada turno se juegan las cartas que se quiera y se roba una. Quien roba un naufragio sin salvavidas queda fuera. */
class AbordajeRoom(names: List<String>, private val random: Random = Random) : TableGame(names) {
    private enum class Phase { TURN, STEAL, HIDE }

    private var phase = Phase.TURN
    private var deck = mutableListOf<Loot>()
    private val hands: List<MutableList<Loot>>
    private val outs = mutableListOf<Int>()
    private var active = names.indices.random(random)

    /** Turnos que le quedan a quien juega. */
    private var turns = 1

    /** Las próximas cartas que conoce cada uno por el catalejo. */
    private val known = List(names.size) { mutableListOf<Loot>() }
    private var drawn: Pair<Int, Loot>? = null

    /** A quién le acaban de quitar una carta, y cuál. */
    private var lost: Pair<Int, Loot>? = null
    private var moves = 0
    private var news = ""
    private var noise = "tick"

    init {
        val cards = names.flatMap { PerPlayer }.shuffled(random)
        hands = names.indices.map { (cards.drop(it * DEALT).take(DEALT) + Loot.SALVAVIDAS).toMutableList() }
        deck = (cards.drop(names.size * DEALT) + List(names.size - 1) { Loot.NAUFRAGIO } + List(SPARE_FLOATS) { Loot.SALVAVIDAS }).shuffled(random).toMutableList()
        news = "Empieza ${names[active]}."
    }

    private val alive get() = names.indices.filter { it !in outs }
    private val next get() = orderFrom(active, alive).first { it != active }

    override val pending get() = listOf(active)
    override val step get() = "$phase$moves"
    override fun standing() = names.indices.map { if (it in outs) outs.indexOf(it) else outs.size }

    override fun play(player: Int, action: JSONObject) {
        if (player != active) return
        val card = action.optString("card").let { name -> Loot.entries.firstOrNull { it.name == name } }
        when (phase) {
            Phase.TURN -> if (action.has("draw")) draw() else if (card != null && card in hands[player]) use(card)
            Phase.STEAL -> {
                val victim = action.optInt("from", -1)
                if (victim in targets) steal(victim) else if (action.has("back")) phase = Phase.TURN
            }
            Phase.HIDE -> {
                val place = action.optInt("place", -1)
                if (place >= 0) hide(place)
            }
        }
    }

    private val targets get() = alive.filter { it != active && hands[it].isNotEmpty() }

    private fun use(card: Loot) {
        val name = names[active]
        if (card == Loot.NAUFRAGIO || card == Loot.SALVAVIDAS) return
        if (card == Loot.GARFIO) {
            if (targets.isNotEmpty()) phase = Phase.STEAL
            return
        }
        hands[active] -= card
        lost = null
        moves++
        noise = "tick"
        drawn = null
        news = "${card.icon} $name usa ${card.title}."
        when (card) {
            Loot.CATALEJO -> known[active].let {
                it.clear()
                it += deck.take(SEEN)
            }
            Loot.REMOLINO -> {
                deck.shuffle(random)
                known.forEach { it.clear() }
            }
            Loot.ESCAQUEO -> endTurn()
            else -> {
                news = "⚔️ ¡$name se lanza al abordaje! ${names[next]} juega dos turnos."
                active = next
                turns = 2
            }
        }
    }

    private fun steal(victim: Int) {
        val loot = hands[victim].random(random)
        hands[active] -= Loot.GARFIO
        hands[victim] -= loot
        hands[active] += loot
        moves++
        noise = "tick"
        news = "🎣 ${names[active]} le quita una carta a ${names[victim]}."
        drawn = active to loot
        lost = victim to loot
        phase = Phase.TURN
    }

    private fun draw() {
        val card = deck.removeAt(0)
        known.forEach { it.removeFirstOrNull() }
        lost = null
        moves++
        noise = "tick"
        when {
            card != Loot.NAUFRAGIO -> {
                hands[active] += card
                drawn = active to card
                news = "${names[active]} roba una carta."
                endTurn()
            }
            Loot.SALVAVIDAS in hands[active] -> {
                hands[active] -= Loot.SALVAVIDAS
                drawn = null
                noise = "foul"
                news = "🌊 ¡Naufragio! ${names[active]} se agarra al salvavidas."
                phase = Phase.HIDE
            }
            else -> {
                drawn = null
                noise = "boom"
                news = "🌊 ¡${names[active]} se hunde!"
                val sunk = active
                active = next
                turns = 1
                outs += sunk
                if (alive.size == 1) finish()
            }
        }
    }

    private fun hide(place: Int) {
        val spot = when (place) {
            in 0 until SEEN -> place
            SEEN -> deck.size / 2
            else -> deck.size
        }.coerceAtMost(deck.size)
        deck.add(spot, Loot.NAUFRAGIO)
        known.forEach { it.clear() }
        moves++
        news = "${names[active]} esconde el naufragio en el mazo."
        phase = Phase.TURN
        endTurn()
    }

    private fun endTurn() {
        if (--turns > 0) return
        active = next
        turns = 1
    }

    override fun force() {
        when (phase) {
            Phase.HIDE -> hide(random.nextInt(SEEN + 2))
            else -> {
                phase = Phase.TURN
                draw()
            }
        }
    }

    override fun ScreenBuilder.show(player: Int) {
        val hand = hands[player]
        val plays = player == active
        look("sea")
        if (moves > 0) sound(noise, moves)
        if (player in outs) wait("Te has hundido. Juega ${names[active]}") else turn(player, orderFrom(active, alive), if (phase == Phase.HIDE) "¡te salvas! Esconde el naufragio" else if (phase == Phase.STEAL) "elige a quién quitarle una carta" else if (turns > 1) "te quedan $turns turnos" else "usa cartas o roba")
        val yours = drawn?.takeIf { it.first == player }?.second
        val taken = lost?.takeIf { it.first == player }?.second
        hint(if (yours != null) "Te llevas ${yours.icon} ${yours.title}." else if (taken != null) "Te han quitado ${taken.icon} ${taken.title}." else news)
        if (plays && phase == Phase.HIDE) {
            title("¿Dónde escondes el naufragio?")
            cards(listOf(Loot.NAUFRAGIO.face()))
            options(listOf("Encima del todo", "El segundo", "El tercero", "Por la mitad", "Debajo del todo").mapIndexed { index, it -> Cell(it, act("place" to index)) }, 2)
            return
        }
        if (plays && phase == Phase.STEAL) {
            title("¿A quién le quitas una carta?")
            seats("boat", targets.map { Place(names[it], it, cards(it), act = act("from" to it)) })
            button("Volver", act("back" to true))
            return
        }
        // El mazo, con lo que se sabe de él, y al lado las próximas cartas si se han mirado con el catalejo.
        val wrecks = deck.count { it == Loot.NAUFRAGIO }
        cards(
            listOf(Face("${deck.size}", sub = "$wrecks 🌊", color = Game.ABORDAJE.color, back = true, says = "Mazo: ${deck.size} cartas, $wrecks ${if (wrecks == 1) "naufragio" else "naufragios"}")) +
                known[player].mapIndexed { index, it -> it.face(corner = "${index + 1}") },
            size = 0,
        )
        if (known[player].isNotEmpty()) hint("Las próximas cartas, de izquierda a derecha.")
        if (player !in outs) {
            val sorted = hand.sortedBy { it.ordinal }
            cards(
                sorted.mapIndexed { index, card ->
                    val usable = plays && card != Loot.SALVAVIDAS && (card != Loot.GARFIO || targets.isNotEmpty())
                    card.face(if (usable) act("card" to card.name) else null, dim = plays && !usable, fresh = index == sorted.lastIndexOf(yours))
                }.ifEmpty { listOf(Face("Sin cartas", slot = true)) },
                hand = "abordaje",
                play = "Usar",
            )
        }
        crew(player)
        if (plays) main("Robar carta y acabar el turno", act("draw" to true))
    }

    /** El barco de cada uno. Los de quienes ya no juegan se van a pique. */
    private fun ScreenBuilder.crew(player: Int) = seats("boat", names.indices.map { Place(names[it], it, if (it in outs) "hundido" else cards(it), hands[it].size, it == player, it == active && !over, it in outs) })

    override fun ScreenBuilder.end(player: Int) {
        val winner = alive.maxBy { hands[it].size }
        sound(if (player == winner) "hit" else noise, "end")
        look("sea")
        cheer("end")
        hint(news)
        big("¡${names[winner]} sigue a flote y gana!")
        crew(player)
        val order = listOf(winner) + outs.reversed()
        scores("", order.mapIndexed { index, it -> Standing(names[it], if (it == winner) "a flote" else "hundido", index + 1, it, it == player) }, podium = true)
    }

    private fun cards(player: Int) = hands[player].size.let { if (it == 1) "1 carta" else "$it cartas" }
}
