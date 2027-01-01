package io.github.igonro.troulagames

import org.junit.Assert.assertEquals
import org.junit.Test

class VillageClockTest {
    @Test
    fun sunsetIsFollowedByNightBeforeSunrise() {
        val village = VillageClock(20f, still = false)
        for (elapsed in 0..24) {
            village.clock = elapsed * 20_000L
            assertEquals((20 + elapsed) % 24f, village.hour, 0.001f)
        }
    }
}
