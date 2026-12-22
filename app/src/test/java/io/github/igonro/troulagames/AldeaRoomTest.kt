package io.github.igonro.troulagames

import io.github.igonro.troulagames.AldeaRole.DOCTOR
import io.github.igonro.troulagames.AldeaRole.HUNTER
import io.github.igonro.troulagames.AldeaRole.SEER
import io.github.igonro.troulagames.AldeaRole.VILLAGER
import io.github.igonro.troulagames.AldeaRole.WOLF
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AldeaRoomTest {
    // 0 y 1 lobos, 2 vidente, 3 médico, 4 cazador y el resto, aldeanos.
    private val roles = listOf(WOLF, WOLF, SEER, DOCTOR, HUNTER, VILLAGER, VILLAGER, VILLAGER)
    private val game = AldeaRoom(List(roles.size) { "J$it" }, roles)

    private fun send(player: Int, key: String, value: Any = true) = game.act(player, JSONObject().put(key, value))
    private fun phase() = game.view(0).getString("phase")
    private fun names(key: String) = game.view(0).getJSONArray(key).objects().map { it.getString("name") }
    private fun start() = roles.indices.forEach { send(it, "done") }

    /** Noche en la que los lobos van a por [victim] y el médico protege a [saved]. */
    private fun night(victim: Int, saved: Int) {
        listOf(0, 1).forEach { send(it, "target", victim) }
        send(3, "target", saved)
        send(2, "target", 0)
        send(2, "done")
        listOf(4, 5, 6, 7).forEach { send(it, "target", 0) }
    }

    private fun voteOut(player: Int) = roles.indices.forEach { send(it, "target", player) }

    @Test
    fun startsWhenEveryoneHasSeenTheirRole() {
        (0..6).forEach { send(it, "done") }
        assertEquals("DEAL", phase())
        send(7, "done")
        assertEquals("NIGHT", phase())
    }

    @Test
    fun rolesAreOnlySentToTheirOwners() {
        assertEquals(listOf("J1"), game.view(0).getJSONArray("wolves").strings())
        (2..7).forEach { assertEquals(0, game.view(it).getJSONArray("wolves").length()) }
        start()
        send(2, "target", 0)
        assertTrue(game.view(2).getJSONObject("seen").getBoolean("wolf"))
        (roles.indices - 2).forEach { assertFalse(game.view(it).has("seen")) }
        send(0, "target", 5)
        val seenBy = { player: Int -> game.view(player).getJSONArray("targets").objects().sumOf { it.getJSONArray("by").length() } }
        assertEquals(1, seenBy(1))
        assertEquals(0, seenBy(6))
    }

    @Test
    fun wolvesHaveToAgree() {
        start()
        night(victim = 5, saved = 3)
        assertEquals("DAWN", phase())
        assertEquals(listOf("J5"), names("fallen"))
    }

    @Test
    fun theNightWaitsWhileWolvesDisagree() {
        start()
        send(0, "target", 5)
        send(1, "target", 6)
        send(2, "target", 0)
        send(2, "done")
        (3..7).forEach { send(it, "target", 0) }
        assertEquals("NIGHT", phase())
        send(1, "target", 5)
        assertEquals("DAWN", phase())
    }

    @Test
    fun theDoctorSavesButCannotRepeat() {
        start()
        night(victim = 5, saved = 5)
        assertEquals(emptyList<String>(), names("fallen"))
        send(0, "next")
        roles.indices.forEach { send(it, "target", -1) }
        assertEquals("OUT", phase())
        assertEquals(emptyList<String>(), names("fallen"))
        send(0, "next")
        assertEquals("NIGHT", phase())
        assertFalse(5 in game.view(3).getJSONArray("targets").objects().map { it.getInt("id") })
    }

    @Test
    fun aTieSavesEveryone() {
        start()
        night(victim = 5, saved = 5)
        send(0, "next")
        roles.indices.forEach { send(it, "target", if (it < 4) 0 else 6) }
        assertEquals(emptyList<String>(), names("fallen"))
        assertEquals(8, game.view(0).getJSONArray("votes").length())
    }

    @Test
    fun theHunterShootsAndEveryoneKnows() {
        start()
        night(victim = 4, saved = 5)
        send(0, "next")
        assertEquals("HUNTER", phase())
        send(6, "target", 0) // Solo dispara el cazador.
        assertEquals("HUNTER", phase())
        send(4, "target", 0)
        assertEquals("DAY", phase())
        assertEquals(listOf("J0"), names("shot"))
    }

    @Test
    fun theGameGoesOnIfTheHunterLeaves() {
        start()
        night(victim = 4, saved = 5)
        send(0, "next")
        send(0, "force")
        assertEquals("DAY", phase())
    }

    @Test
    fun deadPlayersCannotAct() {
        start()
        night(victim = 5, saved = 3)
        send(0, "next")
        send(5, "target", 0)
        assertTrue("J0" in game.view(0).getJSONArray("waiting").strings())
        assertFalse("J5" in game.view(0).getJSONArray("waiting").strings())
        (roles.indices - 5).forEach { send(it, "target", 0) }
        assertEquals(7, game.view(0).getJSONArray("votes").length())
    }

    @Test
    fun theVillageWinsWithoutWolves() {
        start()
        night(victim = 5, saved = 3)
        send(0, "next")
        voteOut(0)
        send(0, "next")
        // El lobo que queda y los demás. El anfitrión ha caído, pero sigue marcando el ritmo.
        send(1, "target", 6)
        send(2, "target", 1)
        send(2, "done")
        send(3, "target", 6)
        listOf(4, 6, 7).forEach { send(it, "target", 1) }
        assertEquals("DAWN", phase())
        send(0, "next")
        voteOut(1)
        send(0, "next")
        assertEquals("END", phase())
        assertTrue(game.view(0).getBoolean("villageWins"))
    }
}
