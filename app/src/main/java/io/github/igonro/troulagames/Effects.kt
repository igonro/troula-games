package io.github.igonro.troulagames

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.annotation.RawRes

enum class Sound(val vibrationMs: Long, @param:RawRes val file: Int) {
    HOP(0, R.raw.fx_hop),
    ROLL(0, R.raw.fx_roll),
    ROLLED(25, R.raw.fx_rolled),
    COIN(20, R.raw.fx_coin),
    CHEST(60, R.raw.fx_chest),
    STAR(250, R.raw.fx_star),
    STAR_LOST(400, R.raw.fx_star_lost),
    SPLASH(15, R.raw.fx_splash),
    LOSS(40, R.raw.fx_loss),
    BOAT(15, R.raw.fx_boat),
    SLED(15, R.raw.fx_sled),
    ITEM(30, R.raw.fx_item),
    HIT(40, R.raw.fx_hit),
    PASS(20, R.raw.fx_pass),
    FOUL(120, R.raw.fx_foul),
    TICK(0, R.raw.fx_tick),
    PEG(6, R.raw.fx_peg),
    TIME_UP(500, R.raw.fx_time_up),
    TURN(70, R.raw.fx_turn),
    BOOM(900, R.raw.fx_boom),
    WHISTLE(60, R.raw.fx_whistle),
    FINAL_WHISTLE(300, R.raw.fx_final_whistle),
    ECHO0(0, R.raw.fx_echo0),
    ECHO1(0, R.raw.fx_echo1),
    ECHO2(0, R.raw.fx_echo2),
    ECHO3(0, R.raw.fx_echo3),
    POTATO(20, R.raw.fx_potato),
    SHRED(120, R.raw.fx_shred),
    VICTORY(250, R.raw.fx_victory),
}

class Effects(private val context: Context, private val settings: Settings) {
    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator?
    private val samples = mutableMapOf<Sound, Int>()
    private val loading = mutableSetOf<Int>()
    private var pool: SoundPool? = null

    // Solo se carga lo que se usa. Los saltos y el dado pueden solaparse con los premios.
    private fun createPool() = SoundPool.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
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
        if (settings.vibration && sound.vibrationMs > 0) vibrate(sound.vibrationMs)
        if (!settings.sound) return
        val player = pool ?: createPool()
        val id = samples.getOrPut(sound) { player.load(context, sound.file, 1).also(loading::add) }
        if (id !in loading) start(player, id)
    }

    private fun vibrate(ms: Long) {
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(ms)
        }
    }
}
