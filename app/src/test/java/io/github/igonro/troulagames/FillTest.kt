package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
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

    /** Lo que no cabe se encoge lo justo para que no haya que deslizar. */
    @Test
    fun aCrowdedTableShrinksInsteadOfScrolling() {
        rule.setContent {
            PlayScreen(Game.BINGO, playing = true, onExit = {}, step = 0, actions = {}) {
                repeat(8) { Box(Modifier.fillMaxWidth().height(80.dp)) }
                Text("El último")
            }
        }
        rule.onNodeWithText("El último").assertIsDisplayed()
        rule.onNode(hasScrollAction()).assert(SemanticsMatcher("no se desliza") { it.config[SemanticsProperties.VerticalScrollAxisRange].maxValue() == 0f })
    }

    @Test
    fun aLongScoreboardFitsAndShowsEveryoneOnDemand() {
        val people = List(12) { Standing("Persona ${it + 1}", "${20 - it}", it + 1, it, me = it == 8) }
        val block = ScreenBuilder().apply { scores("", people, limit = 3) }.build().getJSONArray("ui").getJSONObject(0)
        var other by mutableStateOf(0.dp)
        rule.setContent {
            PlayScreen(Game.BINGO, playing = true, onExit = {}, step = other, actions = {}) {
                Box(Modifier.height(other))
                Scores(block, "fase")
            }
        }
        // Si caben, se ven todas.
        rule.onNodeWithContentDescription("12.º Persona 12, 9").assertIsDisplayed()
        rule.onNodeWithText("Ver a los 12").assertDoesNotExist()
        other = rule.onRoot().getUnclippedBoundsInRoot().height * 0.6f
        // Se ven la propia y la primera.
        rule.onNodeWithContentDescription("9.º Persona 9, 12").assertExists()
        rule.onNodeWithContentDescription("1.º Persona 1, 20").assertExists()
        rule.onNodeWithContentDescription("2.º Persona 2, 19").assertDoesNotExist()
        rule.onNodeWithText("Ver a los 12").performClick()
        rule.onNodeWithContentDescription("12.º Persona 12, 9").assertExists()
        rule.onNodeWithText("Cerrar").performClick()
        rule.onNodeWithContentDescription("12.º Persona 12, 9").assertDoesNotExist()
    }

    /** El reloj ocupa lo mismo con una cifra que con tres, para que la cabecera no baile. */
    @Test
    fun theClockNeverChangesItsWidth() {
        val clock = mutableStateOf<ClockFace?>(ClockFace("", "reloj", false))
        rule.setContent { CompositionLocalProvider(LocalClock provides clock) { ClockPill() } }
        fun widths(vararg texts: String) = texts.map { text ->
            clock.value = ClockFace(text, "reloj", false)
            rule.waitForIdle()
            rule.onNodeWithContentDescription("reloj").getUnclippedBoundsInRoot().width
        }.toSet().size
        assertEquals(1, widths("1", "9", "10", "44", "60", "100", "400"))
        assertEquals(1, widths("0:09", "9:59", "10:00", "15:00"))
    }
}
