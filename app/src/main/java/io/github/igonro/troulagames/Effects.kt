package io.github.igonro.troulagames

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.annotation.RawRes
import java.util.concurrent.ConcurrentHashMap

/** Respuesta táctil en Android 10 o posterior. En el navegador se usa [Sound.vibrationMs]. */
internal enum class Haptic { NONE, TICK, CLICK, HEAVY, DOUBLE, FOUL, CELEBRATE, WHISTLE_END, LOST, TIME_UP, BOOM }

enum class Sound(val vibrationMs: Long, @param:RawRes val file: Int, internal val haptic: Haptic = Haptic.NONE) {
    HOP(0, R.raw.fx_hop),
    ROLL(0, R.raw.fx_roll),
    ROLLED(25, R.raw.fx_rolled, Haptic.CLICK),
    COIN(20, R.raw.fx_coin, Haptic.CLICK),
    CHEST(60, R.raw.fx_chest, Haptic.HEAVY),
    STAR(250, R.raw.fx_star, Haptic.CELEBRATE),
    STAR_LOST(400, R.raw.fx_star_lost, Haptic.LOST),
    SPLASH(15, R.raw.fx_splash, Haptic.TICK),
    LOSS(40, R.raw.fx_loss, Haptic.HEAVY),
    BOAT(15, R.raw.fx_boat, Haptic.TICK),
    SLED(15, R.raw.fx_sled, Haptic.TICK),
    ITEM(30, R.raw.fx_item, Haptic.CLICK),
    HIT(40, R.raw.fx_hit, Haptic.HEAVY),
    PASS(20, R.raw.fx_pass, Haptic.CLICK),
    FOUL(120, R.raw.fx_foul, Haptic.FOUL),
    TICK(0, R.raw.fx_tick),
    PEG(6, R.raw.fx_peg, Haptic.TICK),
    TIME_UP(500, R.raw.fx_time_up, Haptic.TIME_UP),
    TURN(70, R.raw.fx_turn, Haptic.DOUBLE),
    BOOM(900, R.raw.fx_boom, Haptic.BOOM),
    WHISTLE(60, R.raw.fx_whistle, Haptic.HEAVY),
    FINAL_WHISTLE(300, R.raw.fx_final_whistle, Haptic.WHISTLE_END),
    ECHO0(0, R.raw.fx_echo0),
    ECHO1(0, R.raw.fx_echo1),
    ECHO2(0, R.raw.fx_echo2),
    ECHO3(0, R.raw.fx_echo3),
    POTATO(20, R.raw.fx_potato, Haptic.CLICK),
    SHRED(120, R.raw.fx_shred, Haptic.FOUL),
    VICTORY(250, R.raw.fx_victory, Haptic.CELEBRATE),
}

class Effects(private val context: Context, private val settings: Settings) {
    private val vibrator = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        context.getSystemService(Vibrator::class.java)
    }
    private val samples = mutableMapOf<Sound, Int>()
    private val loading = ConcurrentHashMap.newKeySet<Int>()
    private var pool: SoundPool? = null

    // Solo se carga lo que se usa. Los saltos y el dado pueden solaparse con los premios.
    private fun createPool() = SoundPool.Builder()
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .setMaxStreams(6)
        .build().also { player ->
            pool = player
            player.setOnLoadCompleteListener { source, id, status ->
                if (loading.remove(id) && status == 0 && settings.sound) start(source, id)
            }
        }

    private fun start(player: SoundPool, id: Int) {
        player.play(id, 1f, 1f, 1, 0, 1f)
    }

    fun silence() {
        pool?.release()
        pool = null
        samples.clear()
        loading.clear()
    }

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
            "potato" -> play(Sound.POTATO)
            "shred" -> play(Sound.SHRED)
            "echo0" -> play(Sound.ECHO0)
            "echo1" -> play(Sound.ECHO1)
            "echo2" -> play(Sound.ECHO2)
            "echo3" -> play(Sound.ECHO3)
            "timeUp" -> timeUp()
        }
    }

    fun play(sound: Sound) {
        if (settings.vibration && sound.haptic != Haptic.NONE) vibrate(sound.haptic)
        if (!settings.sound) return
        val player = pool ?: createPool()
        val id = samples.getOrPut(sound) { player.load(context, sound.file, 1).also(loading::add) }
        if (id !in loading) start(player, id)
    }

    private fun vibrate(haptic: Haptic) {
        val motor = vibrator?.takeIf(Vibrator::hasVibrator) ?: return
        vibrationEffect(haptic, motor.hasAmplitudeControl())?.let(motor::vibrate)
    }
}

internal fun vibrationEffect(haptic: Haptic, amplitudeControl: Boolean): VibrationEffect? {
    fun wave(timings: LongArray, amplitudes: IntArray) =
        if (amplitudeControl) VibrationEffect.createWaveform(timings, amplitudes, -1) else VibrationEffect.createWaveform(timings, -1)

    return when (haptic) {
        Haptic.NONE -> null
        Haptic.TICK -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
        Haptic.CLICK -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
        Haptic.HEAVY -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
        Haptic.DOUBLE -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
        Haptic.FOUL -> wave(longArrayOf(0, 45, 45, 70), intArrayOf(0, 210, 0, 255))
        Haptic.CELEBRATE -> wave(longArrayOf(0, 45, 45, 55, 50, 110), intArrayOf(0, 140, 0, 200, 0, 255))
        Haptic.WHISTLE_END -> wave(longArrayOf(0, 70, 60, 180), intArrayOf(0, 200, 0, 255))
        Haptic.LOST -> wave(longArrayOf(0, 140, 80, 180), intArrayOf(0, 255, 0, 170))
        Haptic.TIME_UP -> wave(longArrayOf(0, 110, 65, 110, 65, 150), intArrayOf(0, 230, 0, 230, 0, 255))
        Haptic.BOOM -> wave(longArrayOf(0, 220, 45, 140, 45, 100, 40, 70), intArrayOf(0, 255, 0, 210, 0, 150, 0, 90))
    }
}
