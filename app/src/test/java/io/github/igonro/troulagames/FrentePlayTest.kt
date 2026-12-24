package io.github.igonro.troulagames

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.compose.ui.test.performClick
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

class FrentePlayTest : PlayTest() {
    private val sensors = RuntimeEnvironment.getApplication().getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val accelerometer = ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER)

    @Before
    fun addSensor() = shadowOf(sensors).addSensor(accelerometer)

    private fun tilt(z: Float) {
        val event = SensorEventBuilder.newBuilder().setSensor(accelerometer).setValues(floatArrayOf(0f, 0f, z)).build()
        rule.runOnUiThread { shadowOf(sensors).sendSensorEventToListeners(event) }
    }

    @Test
    fun marksCardsByTilting() {
        open("En la frente")
        repeat(2) { tapIcon("Reducir: Rondas") }
        tap("Empezar partida")
        tap("Empezar turno")
        shows("¡Móvil a la frente!")
        wait(5)
        tilt(9f) // Todavía no se lo ha puesto en la frente.
        tilt(0f)
        tilt(-9f)
        shows("¡Acierto!")
        tilt(-9f)
        tilt(0f)
        tilt(9f)
        shows("Pasar")
        wait(61)
        shows("1 punto en este turno")
        tap("Ver resultado")
        shows("1 acierto")
    }

    @Test
    fun marksCardsWithButtons() {
        open("En la frente")
        scrollTo("Inclinar el móvil en vez de usar botones").performClick()
        tap("Empezar partida")
        tap("Empezar turno")
        wait(5)
        repeat(3) { tap("¡Acierto!") }
        tap("Pasar")
        wait(61)
        shows("3 puntos en este turno")
    }
}
