package io.github.igonro.troulagames

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.sin

private const val SAMPLE_RATE = 22_050

/** Sonidos y vibración de las partidas. Los tonos se generan al vuelo para no incluir archivos de audio. */
class Effects(context: Context, private val settings: Settings) {
    @Suppress("DEPRECATION") // La alternativa exige Android 12.
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator?
    private val player = Executors.newSingleThreadExecutor()

    fun hit() = play(40, 660 to 80, 990 to 140)
    fun pass() = play(20, 440 to 90)
    fun foul() = play(120, 220 to 120, 165 to 220)
    fun tick() = play(0, 880 to 40)

    /** Una clavija de la ruleta pasa por el puntero: un clic corto con un toque suave. */
    fun peg() = play(6, 1500 to 12)
    fun timeUp() = play(500, 520 to 160, 390 to 160, 260 to 380)

    /** Avisa de que hay que hacer algo ya. */
    fun turn() = play(70, 590 to 90, 880 to 130)

    /** El sonido que pide un juego desde el móvil del anfitrión. */
    fun named(name: String) = when (name) {
        "hit" -> hit()
        "foul" -> foul()
        "pass" -> pass()
        "tick" -> tick()
        "boom" -> boom()
        "timeUp" -> timeUp()
        else -> Unit
    }

    fun boom() = play(900, 90 to 120, 60 to 200, 45 to 500)

    private fun play(vibrationMs: Long, vararg notes: Pair<Int, Int>) {
        if (settings.vibration && vibrationMs > 0) vibrate(vibrationMs)
        if (settings.sound) player.execute { playNotes(notes) }
    }

    private fun vibrate(ms: Long) {
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(ms)
        }
    }

    private fun playNotes(notes: Array<out Pair<Int, Int>>) {
        val samples = notes.flatMap { (frequency, ms) -> tone(frequency, ms).asIterable() }.toShortArray()
        val track = try {
            AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(samples.size * 2)
                .build()
        } catch (_: UnsupportedOperationException) {
            return // El móvil se ha quedado sin pistas de audio. Es mejor perder un pitido que la partida.
        }
        if (track.write(samples, 0, samples.size) == samples.size) {
            track.play()
            Thread.sleep(notes.sumOf { it.second } + 60L)
        }
        track.release()
    }

    private fun tone(frequency: Int, ms: Int): ShortArray {
        val size = SAMPLE_RATE * ms / 1000
        return ShortArray(size) { i ->
            // Sube y baja el volumen en los extremos para que no se oigan chasquidos.
            val envelope = minOf(1f, i / 200f, (size - i) / 400f)
            (sin(2 * PI * frequency * i / SAMPLE_RATE) * envelope * 14_000).toInt().toShort()
        }
    }
}
