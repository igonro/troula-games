package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "es-w360dp-h720dp")
class FillTest {
    @get:Rule
    val rule = createComposeRule()

    /** Al cambiar lo que rodea a la ruleta, en cualquier momento, tiene que quedarse quieta y llenando el hueco. */
    @Test
    fun theMainPieceSettlesWhateverChangesAround() {
        var wheel by mutableStateOf(true)
        var other by mutableIntStateOf(100)
        var size = 0.dp
        var stage = 0.dp
        rule.mainClock.autoAdvance = false
        rule.setContent {
            PlayScreen(Game.RULETA, playing = true, onExit = {}, step = 0, actions = {}) {
                val height = LocalStage.current.height
                SideEffect { stage = height }
                Box(Modifier.fillMaxWidth().height(other.dp))
                if (wheel) {
                    val fill = rememberFill(130.dp, 600.dp)
                    SideEffect { size = fill }
                    Box(Modifier.size(100.dp, fill))
                }
            }
        }
        fun frames(count: Int): List<Dp> = List(count) { rule.mainClock.advanceTimeByFrame(); rule.runOnIdle { size } }
        frames(10)
        // Lo que rodea cambia varias veces seguidas, con distintos fotogramas entre medias.
        for (gap in 1..4) for (change in listOf(40, 220, 90, 300, 100)) {
            other = change
            frames(gap)
            if (change == 300) {
                wheel = false
                frames(gap)
                wheel = true
                frames(gap)
            }
            other = change / 2
            val last = frames(12).takeLast(6)
            assertEquals("No para quieta: $last", 1, last.toSet().size)
            val room = stage - (change / 2).dp
            assertTrue("Con $change ocupa ${last.last()} de $room", last.last() in room - 60.dp..room)
        }
    }
}
