package io.github.igonro.troulagames

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pinch
import androidx.compose.ui.test.swipeUp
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
class ZoomGestureTest {
    @get:Rule
    val rule = createComposeRule()

    /** Sin ampliar, un dedo sobre la hoja desliza la pantalla. Ampliada, mueve la hoja. */
    @Test
    fun oneFingerScrollsThePageUntilTheSheetIsMagnified() {
        val zoom = Zoom()
        lateinit var scroll: ScrollState
        rule.setContent {
            scroll = rememberScrollState()
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                Spacer(Modifier.size(300.dp).testTag("sheet").explore(zoom))
                Spacer(Modifier.height(1200.dp))
            }
        }
        val sheet = rule.onNodeWithTag("sheet")
        sheet.performTouchInput { swipeUp(centerY + 50, centerY - 50) }
        rule.runOnIdle { assertTrue(scroll.value > 0) }
        val before = rule.runOnIdle { scroll.value }
        sheet.performTouchInput { pinch(center + Offset(-20f, 0f), center + Offset(-60f, 0f), center + Offset(20f, 0f), center + Offset(60f, 0f)) }
        rule.runOnIdle { assertTrue(zoom.scale > 1.5f) }
        sheet.performTouchInput { swipeUp(centerY + 50, centerY - 50) }
        rule.runOnIdle {
            assertTrue(zoom.offset.y < 0f)
            assertEquals(before, scroll.value)
        }
    }

    @Test
    fun tappingTheMapMagnifiesThatPoint() {
        val zoom = Zoom()
        rule.setContent { Spacer(Modifier.size(300.dp).testTag("map").explore(zoom).mapTaps(zoom)) }
        rule.onNodeWithTag("map").performTouchInput {
            down(Offset(width * .75f, height * .5f))
            up()
        }
        rule.runOnIdle {
            assertEquals(2f, zoom.scale)
            assertTrue(zoom.offset.x < 0f)
        }
    }
}
