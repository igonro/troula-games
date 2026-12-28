package io.github.igonro.troulagames

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MapMusicTest {
    @Test
    fun eachBoardHasItsOwnMusicAndRestartsFromTheFirstNote() {
        val assets = RuntimeEnvironment.getApplication().assets
        val beginnings = Land.entries.map { land ->
            val text = assets.open("music/${land.id}.txt").bufferedReader().use { it.readText() }
            assertTrue(text.substringBefore('\n').toInt() in 115000..125000)
            fun score() = MapScore(text.reader().buffered())
            val playing = score()
            val first = ShortArray(16000).also(playing::render)
            assertTrue(first.any { it != 0.toShort() })
            repeat(3) { playing.render(ShortArray(16000)) }
            assertArrayEquals(first, ShortArray(16000).also(score()::render))
            first.contentHashCode()
        }
        assertEquals(Land.entries.size, beginnings.distinct().size)
    }
}
