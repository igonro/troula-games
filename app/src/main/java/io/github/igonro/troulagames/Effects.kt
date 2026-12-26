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
import kotlin.math.exp
import kotlin.math.sin

private const val SAMPLE_RATE = 22_050

/** Cómo suena una nota: una campanita, un muelle, un golpe seco o un silbato. */
enum class Voice { BELL, SPRING, KNOCK, WHISTLE }

/** Una nota que va de [from] a [to] hercios. Con [from] a cero, es un silencio. */
class Tone(val from: Int, val ms: Int, val to: Int = from, val voice: Voice = Voice.BELL)

/** Todos los sonidos, con lo que vibra el móvil. La página recibe esta misma lista y los genera igual que [synthesize]. */
enum class Sound(val vibrationMs: Long, vararg val tones: Tone) {
    HIT(40, Tone(660, 80), Tone(990, 220)),
    PASS(20, Tone(440, 110)),
    FOUL(120, Tone(220, 120), Tone(165, 260)),
    TICK(0, Tone(880, 60)),

    /** Una clavija de la ruleta pasa por el puntero. */
    PEG(6, Tone(1500, 16, voice = Voice.KNOCK)),
    TIME_UP(500, Tone(520, 160), Tone(390, 160), Tone(260, 420)),

    /** Avisa de que hay que hacer algo ya. */
    TURN(70, Tone(590, 90), Tone(880, 180)),
    BOOM(900, Tone(110, 900, 30, Voice.KNOCK)),

    /** Un salto en el mapa: ¡boing! */
    HOP(0, Tone(170, 210, 430, Voice.SPRING)),

    /** El dado rueda, golpe a golpe, y se para. */
    ROLL(0, Tone(620, 55, 420, Voice.KNOCK)),
    ROLLED(25, Tone(380, 110, 220, Voice.KNOCK), Tone(780, 90), Tone(1170, 240)),
    COIN(20, Tone(990, 70), Tone(1320, 260)),
    CHEST(60, Tone(330, 90, 200, Voice.KNOCK), Tone(660, 70), Tone(830, 70), Tone(990, 70), Tone(1320, 80), Tone(1660, 380)),
    SPLASH(15, Tone(300, 260, 90, Voice.KNOCK)),
    WHISTLE(60, Tone(2350, 420, voice = Voice.WHISTLE)),

    /** El final de un partido: dos pitidos cortos y uno largo. */
    FINAL_WHISTLE(300, Tone(2350, 230, voice = Voice.WHISTLE), Tone(0, 110), Tone(2350, 230, voice = Voice.WHISTLE), Tone(0, 110), Tone(2350, 850, voice = Voice.WHISTLE)),
    STAR(250, Tone(523, 130), Tone(659, 130), Tone(784, 130), Tone(1047, 260), Tone(880, 130), Tone(1047, 130), Tone(1319, 900)),
    STAR_LOST(400, Tone(440, 200), Tone(415, 200), Tone(392, 200), Tone(370, 700, 262)),
}

/** Los tonos se generan al vuelo para no incluir archivos de audio. */
fun synthesize(tones: Array<out Tone>): ShortArray {
    val noise = java.util.Random(7)
    return tones.flatMap { tone ->
        val size = SAMPLE_RATE * tone.ms / 1000
        var phase = 0.0
        List(size) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val p = i.toDouble() / size
            val glide = tone.from + (tone.to - tone.from) * p
            phase += 2 * PI * when (tone.voice) {
                Voice.SPRING -> glide * (1 + 0.25 * sin(2 * PI * 19 * t) * (1 - p))
                Voice.WHISTLE -> glide * (1 + 0.025 * sin(2 * PI * 34 * t))
                else -> glide
            } / SAMPLE_RATE
            val wave = when (tone.voice) {
                Voice.BELL -> (sin(phase) + 0.3 * sin(2 * phase) + 0.12 * sin(4 * phase)) * exp(-3.2 * p)
                Voice.SPRING -> (sin(phase) + 0.35 * sin(3 * phase)) * (1 - p)
                Voice.KNOCK -> (0.7 * noise.nextGaussian().coerceIn(-1.0, 1.0) * exp(-9 * p) + sin(phase) * exp(-5 * p))
                Voice.WHISTLE -> (sin(phase) + 0.12 * noise.nextGaussian().coerceIn(-1.0, 1.0)) * (0.6 + 0.2 * sin(2 * PI * 34 * t))
            }
            // Sube y baja el volumen en los extremos para que no se oigan chasquidos.
            val edge = if (tone.from == 0) 0.0 else minOf(1.0, i / 60.0, (size - i) / 200.0)
            (wave * edge * 11_000).toInt().coerceIn(-32_000, 32_000).toShort()
        }
    }.toShortArray()
}

/** Sonidos y vibración de las partidas. */
class Effects(context: Context, private val settings: Settings) {
    @Suppress("DEPRECATION") // La alternativa exige Android 12.
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator?
    private val player = Executors.newSingleThreadExecutor()

    /** Los que ya han sonado, para no volver a calcularlos. */
    private val ready = HashMap<Sound, ShortArray>()

    fun hit() = play(Sound.HIT)
    fun pass() = play(Sound.PASS)
    fun foul() = play(Sound.FOUL)
    fun tick() = play(Sound.TICK)
    fun peg() = play(Sound.PEG)
    fun timeUp() = play(Sound.TIME_UP)
    fun turn() = play(Sound.TURN)
    fun boom() = play(Sound.BOOM)

    /** El sonido que pide un juego desde el móvil del anfitrión. */
    fun named(name: String) {
        when (name) {
            "hit" -> hit()
            "foul" -> foul()
            "pass" -> pass()
            "tick" -> tick()
            "boom" -> boom()
            "timeUp" -> timeUp()
        }
    }

    fun play(sound: Sound) {
        if (settings.vibration && sound.vibrationMs > 0) vibrate(sound.vibrationMs)
        if (settings.sound) player.execute { playSamples(ready.getOrPut(sound) { synthesize(sound.tones) }) }
    }

    private fun vibrate(ms: Long) {
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(ms)
        }
    }

    private fun playSamples(samples: ShortArray) {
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
            Thread.sleep(samples.size * 1000L / SAMPLE_RATE + 40)
        }
        track.release()
    }
}
