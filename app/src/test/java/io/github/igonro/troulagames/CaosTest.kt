package io.github.igonro.troulagames

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CaosTest {
    private val players = 3
    private val game = CaosRoom(players) { count -> List(count) { "el mando $it" } }

    private fun view(player: Int = 0) = game.view(player)
    private fun phase() = view().getString("phase")
    private fun ready(player: Int) = game.act(player, JSONObject().put("ready", true))
    private fun next() = repeat(players, ::ready)
    private fun panel(player: Int) = view(player).getJSONArray("panel").objects()

    /** Cumple la orden que lee [reader], esté donde esté el mando. */
    private fun fulfil(reader: Int) {
        val order = view(reader).getJSONObject("order")
        for (owner in 0 until players) {
            val control = panel(owner).indexOfFirst { it.getString("name") == order.getString("name") }
            if (control >= 0) {
                game.act(owner, JSONObject().put("control", control).put("value", order.getInt("value")))
                return
            }
        }
        error("Nadie tiene ${order.getString("name")}")
    }

    private fun expire(level: Int = 1) = repeat((orderMs(level) / game.tickMs).toInt()) { game.tick() }

    @Test
    fun everyoneHasToBeReady() {
        ready(0)
        ready(1)
        ready(0)
        assertEquals("READY", phase())
        assertEquals(listOf(2), game.wait!!.seats)
        ready(2)
        assertEquals("PLAY", phase())
    }

    @Test
    fun ordersAreDifferentAndNotAlreadyFulfilled() = repeat(50) {
        val game = CaosRoom(4) { count -> List(count) { "el mando $it" } }
        repeat(4) { game.act(it, JSONObject().put("ready", true)) }
        val views = List(4) { game.view(it) }
        val orders = views.map { it.getJSONObject("order") }
        assertEquals(4, orders.map { it.getString("name") }.toSet().size)
        val controls = views.flatMap { it.getJSONArray("panel").objects() }.associateBy { it.getString("name") }
        orders.filter { it.getString("kind") != "BUTTON" }.forEach {
            assertNotEquals(controls.getValue(it.getString("name")).getInt("value"), it.getInt("value"))
        }
    }

    @Test
    fun fulfillingEnoughOrdersReachesTheNextLevel() {
        next()
        repeat(14) { fulfil(it % players) }
        assertEquals(14, view().getInt("done"))
        assertEquals(5, view().getInt("fulfilled"))
        fulfil(0)
        assertEquals("READY", phase())
        assertEquals(2, view().getInt("level"))
        next()
        assertEquals(4, panel(0).size)
    }

    @Test
    fun missedOrdersDamageTheHullUntilItExplodes() {
        next()
        val first = view().getJSONObject("order").getInt("id")
        expire()
        assertEquals(70, view().getInt("hull"))
        assertNotEquals(first, view().getJSONObject("order").getInt("id"))
        repeat(3) { expire() }
        assertEquals("END", phase())
        assertEquals(0, view().getInt("hull"))
        assertEquals(0, view().getInt("total"))
    }

    @Test
    fun clearingALevelRepairsTheHull() {
        next()
        expire()
        repeat(15) { fulfil(it % players) }
        assertEquals(90, view().getInt("hull"))
    }

    @Test
    fun ignoresImpossibleActions() {
        next()
        val before = List(players) { view(it).toString() }
        game.act(1, JSONObject().put("control", 99).put("value", 0))
        game.act(1, JSONObject().put("control", 0).put("value", 7))
        game.act(1, JSONObject())
        assertEquals(before, List(players) { view(it).toString() })
    }

    @Test
    fun everyLevelLeavesLessTimeDownToALimit() {
        assertTrue(orderMs(2) < orderMs(1))
        assertEquals(5_000, orderMs(50))
    }
}
