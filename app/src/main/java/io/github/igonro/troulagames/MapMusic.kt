package io.github.igonro.troulagames

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private const val RATE = 16000

/** Salir del tablero o silenciar cancela la pista. Cada entrada empieza en el primer compás. */
@Composable
fun MapMusic(land: Land) {
    val assets = LocalContext.current.assets
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(land, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            withContext(Dispatchers.IO) {
                val score = assets.open("music/${land.id}.txt").bufferedReader().use { MapScore(it) }
                val track = try {
                    AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build(),
                        )
                        .setAudioFormat(AudioFormat.Builder().setSampleRate(RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                        .setBufferSizeInBytes(maxOf(4096, AudioTrack.getMinBufferSize(RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)))
                        .build()
                } catch (_: UnsupportedOperationException) {
                    return@withContext
                }
                try {
                    val block = ShortArray(800)
                    track.play()
                    while (isActive) {
                        score.render(block)
                        if (track.write(block, 0, block.size) <= 0) break
                    }
                } finally {
                    track.pause()
                    track.release()
                }
            }
        }
    }
}

/** Primera línea: duración en ms. Cada nota: espera en ms, instrumento, décimas de Hz, ms y volumen por mil. */
internal class MapScore(reader: BufferedReader) {
    private val length = reader.readLine().toInt() * 16
    private val notes = buildList {
        var time = 0
        reader.forEachLine {
            val (delay, voice, frequency, duration, gain) = it.split(' ')
            time += delay.toInt() * 16
            add(Note(time, voice, frequency.toFloat() / 10, duration.toInt() * 16, gain.toFloat() / 1000))
        }
    }
    private var next = 0
    private var position = 0
    private val mix = FloatArray(RATE * 4)
    private var head = 0
    private val random = Random(31)

    // Se mezclan las notas al empezar, incluidas las colas que cruzan el final del bucle.
    fun render(out: ShortArray) {
        for (i in out.indices) {
            while (next < notes.size && notes[next].time <= position) mix(notes[next++])
            val sample = mix[head]
            mix[head] = 0f
            mix[(head + 2160) % mix.size] += sample * .09f
            mix[(head + 5648) % mix.size] += sample * .06f
            out[i] = (sample * 5200).toInt().coerceIn(-32767, 32767).toShort()
            if (++head == mix.size) head = 0
            if (++position == length) {
                position = 0
                next = 0
            }
        }
    }

    private fun mix(note: Note) {
        val (_, voice, hz, size, gain) = note
        val attack = when (voice) {
            "bow" -> 1920
            "air" -> 608
            "pipe", "reed" -> 300
            "wood", "noise" -> 16
            else -> 64
        }
        val release = minOf(size / 4, if (voice == "bow") 4640 else 1920)
        val decay = when (voice) {
            "wood", "noise" -> 6f
            "glass", "harp" -> 4f
            "keys", "bass" -> 3f
            "chip" -> 1.5f
            else -> 0f
        }
        var level = gain
        val fade = 1 - decay / size
        var p = 0f
        val step = hz * 4096 / RATE
        for (i in 0 until size) {
            val wave = when (voice) {
                "air" -> sine(p) + .21f * sine(2*p) + .08f * sine(3*p)
                "pipe" -> sine(p) + .29f * sine(3*p) + .095f * sine(5*p)
                "reed" -> .87f * sine(p) + .41f * sine(2*p) + .16f * sine(4*p)
                "bow" -> .87f * sine(p) + .37f * sine(2*p) + .22f * sine(3*p) + .4f * sine(1.006f*p)
                "chip" -> .82f * sine(p) + .32f * sine(2*p) - .13f * sine(3*p) - .18f * sine(4*p)
                "bass" -> sine(p) + .44f * sine(2*p) + .17f * sine(3*p)
                "glass" -> sine(p) + .25f * sine(2*p) + .29f * sine(3.018f*p)
                "keys" -> sine(p + 580 * sine(2*p) * level / gain) + .22f * sine(1.002f*p)
                "harp" -> sine(p) + .35f * sine(2*p) + .28f * sine(3*p)
                "noise" -> random.nextFloat() * 2 - 1
                else -> sine(p) + .52f * sine(2.73f*p)
            }
            mix[(head + i) % mix.size] += wave * level * minOf(1f, i.toFloat()/attack, (size-i).toFloat()/release)
            level *= fade
            p += step
        }
    }

    private data class Note(val time: Int, val voice: String, val hz: Float, val size: Int, val gain: Float)

    private companion object {
        val table = FloatArray(4096) { sin(it * PI / 2048).toFloat() }
        fun sine(p: Float) = table[p.toInt() and 4095]
    }
}
