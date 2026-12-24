package io.github.igonro.troulagames

import androidx.compose.ui.graphics.Color
import kotlin.random.Random
import org.json.JSONObject

private const val MAX_ALARMS = 3
private const val CHOICE_SECONDS = 15
private val Coins = listOf(1, 2, 3, 4, 5, 5, 7, 7, 9, 11, 11, 13, 14, 15, 17)
private const val ALARM = 0
private const val ALARM_CARDS = 8

/** Cada carta reparte monedas entre quienes siguen dentro. A la tercera alarma pierden lo que no hayan puesto a salvo. */
class MaletaRoom(names: List<String>, rounds: Int, private val random: Random = Random) : TableGame(names, rounds) {
    private var deck = emptyList<Int>()
    private var inside = emptySet<Int>()
    private val stays = mutableMapOf<Int, Boolean>()

    /** Lo que lleva encima cada uno en esta ronda. */
    private val bags = IntArray(names.size)

    /** Monedas que no se han podido repartir. Se las quedan quienes salgan. */
    private var floor = 0
    private var alarms = 0
    private var card = 0
    private var turn = 0
    private var ticks = 0
    private var news = ""
    private var done = false
    private val before = IntArray(names.size)

    init {
        deal()
    }

    private fun deal() {
        deck = (Coins + List(ALARM_CARDS) { ALARM }).shuffled(random)
        inside = names.indices.toSet()
        bags.fill(0)
        scores.copyInto(before)
        floor = 0
        alarms = 0
        turn = 0
        done = false
        news = ""
        draw()
    }

    private fun draw() {
        card = deck.first()
        deck = deck.drop(1)
        turn++
        stays.clear()
        ticks = ticksIn(CHOICE_SECONDS)
        if (card == ALARM) {
            alarms++
            if (alarms == MAX_ALARMS) {
                inside.forEach { bags[it] = 0 }
                done = true
            }
        } else {
            inside.forEach { bags[it] += card / inside.size }
            floor += card % inside.size
        }
    }

    override val unit get() = " monedas"
    override val pending get() = if (done) emptyList() else inside.filter { it !in stays }.sorted()
    override val step get() = "$round-$turn-$done"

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
        if (leaving.isNotEmpty()) {
            leaving.forEach {
                bags[it] += floor / leaving.size
                scores[it] += bags[it]
            }
            floor %= leaving.size
            inside = inside - leaving.toSet()
        }
        news = leaving.joinToString(" · ") { "🏃 ${names[it]} se va con ${bags[it]}" }
        if (inside.isEmpty()) {
            done = true
            card = -1
        } else {
            draw()
        }
    }

    override fun ScreenBuilder.show(player: Int) {
        look("felt")
        roundTitle()
        if (news.isNotEmpty()) hint(news)
        val siren = "🚨".repeat(alarms) + "⚪".repeat(MAX_ALARMS - alarms)
        if (done) {
            val caught = alarms == MAX_ALARMS
            sound(if (caught && player in inside) "boom" else "hit", step)
            if (caught) {
                big("🚨 ¡Os han pillado!")
                hint("Tercera alarma. ${inside.sorted().names()} ${if (inside.size == 1) "pierde" else "pierden"} lo que llevaba${if (inside.size == 1) "" else "n"} encima.")
            } else {
                big("No queda nadie dentro")
            }
            ranking(player, "Monedas a salvo", names.indices.map { scores[it] - before[it] })
            between(player, "Siguiente maleta")
            return
        }
        time(secondsIn(ticks))
        if (round == 1 && turn == 1) hint("Si te vas, pones a salvo lo que llevas. A la tercera alarma, quien siga dentro lo pierde todo.")
        val alarm = card == ALARM
        sound(if (alarm) "foul" else "tick", step)
        // La carta que acaba de salir de la maleta, como si se robara del mazo.
        cards(
            listOf(
                Face(
                    if (alarm) "¡Alarma!" else if (card == 1) "+1 moneda" else "+$card monedas",
                    if (alarm) "🚨" else "💰",
                    if (alarm) (if (alarms == MAX_ALARMS - 1) "¡A la próxima perdéis todo!" else "A la tercera os pillan") else if (inside.size == 1) "Todas para ${names[inside.single()]}" else "${card / inside.size} para cada uno de los ${inside.size} de dentro",
                    if (alarm) Color(0xFFFF7D6E) else Color(0xFFFFCB3D),
                    id = step,
                    fresh = true,
                    corner = if (alarm) "🚨" else "$card",
                ),
            ),
            size = 2,
        )
        hint("Alarmas: $siren")
        // Quienes siguen dentro desde el principio llevan lo mismo, así que basta con decir quiénes son.
        panel(
            "",
            listOfNotNull(
                Line("🎒 Llevas encima", "${bags[player]}", true).takeIf { player in inside },
                Line("🏦 Tienes a salvo", "${scores[player]}", player !in inside),
                Line("👣 En el suelo, para quien salga", "$floor").takeIf { floor > 0 },
                Line("Dentro: ${inside.sorted().joinToString(", ") { names[it] + if (it in stays) " ✔" else "" }}"),
            ),
        )
        if (player !in inside) {
            wait("Estás fuera. Mira si pillan a los demás")
        } else if (player in stays) {
            wait(if (stays[player] == true) "Te quedas. Esperando a ${pending.names()}" else "Te vas. Esperando a ${pending.names()}")
        } else {
            you("¿Te quedas o te vas?")
            button("🏃 Me voy con ${bags[player]}", act("stay" to false))
            main("🎒 Me quedo a por más", act("stay" to true))
        }
    }
}
