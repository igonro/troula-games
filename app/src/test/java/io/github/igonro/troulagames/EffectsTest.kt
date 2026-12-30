package io.github.igonro.troulagames

import android.os.Build
import android.os.Vibrator
import android.os.VibratorManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29, 35])
class EffectsTest {
    @Test
    fun everySoundMatchesItsHapticAndBuildsValidEffects() {
        Sound.entries.forEach { sound ->
            assertEquals(sound.name, sound.vibrationMs > 0, sound.haptic != Haptic.NONE)
        }
        assertNull(vibrationEffect(Haptic.NONE, amplitudeControl = true))
        Haptic.entries.filter { it != Haptic.NONE }.forEach { haptic ->
            assertNotNull(haptic.name, vibrationEffect(haptic, amplitudeControl = true))
            assertNotNull(haptic.name, vibrationEffect(haptic, amplitudeControl = false))
        }
    }

    @Test
    fun playsHapticsOnlyWhenVibrationIsEnabled() {
        val app = RuntimeEnvironment.getApplication()
        val settings = Settings(app).apply {
            changeSound(false)
            changeVibration(true)
        }
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(VibratorManager::class.java)!!.defaultVibrator
        } else {
            app.getSystemService(Vibrator::class.java)!!
        }
        val shadow = shadowOf(vibrator)
        shadow.setHasVibrator(true)

        val effects = Effects(app, settings)
        effects.play(Sound.HOP)
        assertFalse(shadow.isVibrating)

        effects.peg()
        assertTrue(shadow.isVibrating)
        vibrator.cancel()

        effects.boom()
        assertTrue(shadow.isVibrating)
        vibrator.cancel()

        settings.changeVibration(false)
        effects.hit()
        assertFalse(shadow.isVibrating)
    }
}
