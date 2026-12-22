package io.github.igonro.troulagames

import io.github.igonro.troulagames.Aldea.Phase
import io.github.igonro.troulagames.AldeaRole.DOCTOR
import io.github.igonro.troulagames.AldeaRole.HUNTER
import io.github.igonro.troulagames.AldeaRole.ROBBER
import io.github.igonro.troulagames.AldeaRole.SEER
import io.github.igonro.troulagames.AldeaRole.TROUBLEMAKER
import io.github.igonro.troulagames.AldeaRole.VILLAGER
import io.github.igonro.troulagames.AldeaRole.WOLF
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AldeaTest {
    private fun game(vararg roles: AldeaRole, center: List<AldeaRole> = emptyList()) =
        Aldea(roles.map { it.name }, roles.toList(), center, phase = Phase.NIGHT)

    /** Juega la noche eligiendo a quien indique [choices] para cada papel. */
    private fun Aldea.night(vararg choices: Pair<NightStep, List<Int>>): Aldea {
        var state = this
        val night = state.night
        while (state.phase == Phase.NIGHT && state.night == night) {
            choices.toMap()[state.current]?.forEach { state = state.choose(it) }
            if (state.current != NightStep.CLOSE_EYES) state = state.act()
            state = state.nextStep()
        }
        return state
    }

    @Test
    fun dealsOneRolePerPlayer() {
        for (players in 5..20) {
            val classic = classicRoles(players, recommendedWolves(players), doctor = true, hunter = true)
            assertEquals(players, classic.size)
            assertEquals(recommendedWolves(players), classic.count { it == WOLF })
            assertEquals(players + 3, oneNightRoles(players).size)
        }
    }

    @Test
    fun doctorSavesTheVictimButNotTwiceInARow() {
        val dawn = game(WOLF, SEER, DOCTOR, VILLAGER, VILLAGER).night(NightStep.WOLVES to listOf(3), NightStep.DOCTOR to listOf(3))
        assertEquals(Phase.DAWN, dawn.phase)
        assertEquals(emptyList<Int>(), dawn.fallen)
        val second = dawn.afterDawn().copy(phase = Phase.VOTE).vote(null)
        assertEquals(2, second.night)
        assertFalse(3 in second.copy(step = second.steps.indexOf(NightStep.DOCTOR)).targets)
    }

    @Test
    fun villageWinsWhenTheLastWolfIsVotedOut() {
        val day = game(WOLF, SEER, DOCTOR, VILLAGER, VILLAGER).night(NightStep.WOLVES to listOf(4)).afterDawn()
        assertEquals(Phase.DAY, day.phase)
        val end = day.vote(0).afterVote()
        assertEquals(Phase.END, end.phase)
        assertTrue(end.villageWins)
    }

    @Test
    fun wolvesWinWhenTheyAreHalfOfTheVillage() {
        val day = game(WOLF, SEER, VILLAGER, VILLAGER).night(NightStep.WOLVES to listOf(1)).afterDawn()
        val end = day.vote(2).afterVote()
        assertEquals(Phase.END, end.phase)
        assertFalse(end.villageWins)
    }

    @Test
    fun hunterTakesSomeoneDown() {
        val shot = game(WOLF, HUNTER, SEER, VILLAGER, VILLAGER).night(NightStep.WOLVES to listOf(1)).afterDawn()
        assertEquals(Phase.HUNTER, shot.phase)
        val end = shot.hunt(0)
        assertEquals(Phase.END, end.phase)
        assertTrue(end.villageWins)
    }

    @Test
    fun oneNightRolesCanChangeSides() {
        val game = game(WOLF, ROBBER, TROUBLEMAKER, VILLAGER, VILLAGER, center = listOf(WOLF, SEER, VILLAGER))
        assertEquals(NightStep.entries - NightStep.DOCTOR, game.steps)
        val day = game.night(NightStep.ROBBER to listOf(0), NightStep.TROUBLEMAKER to listOf(1, 4))
        assertEquals(Phase.DAY, day.phase)
        // El ladrón se llevó el lobo y la alborotadora se lo pasó al último aldeano.
        assertEquals(listOf(ROBBER, VILLAGER, TROUBLEMAKER, VILLAGER, WOLF), day.roles)
        assertTrue(day.vote(4).villageWins)
        assertFalse(day.vote(0).villageWins)
        assertFalse(day.vote(null).villageWins)
    }

    @Test
    fun villageCanWinWithoutWolves() {
        val game = game(SEER, ROBBER, VILLAGER, center = listOf(WOLF, WOLF, TROUBLEMAKER))
        assertTrue(game.vote(null).villageWins)
        assertFalse(game.vote(1).villageWins)
    }
}
