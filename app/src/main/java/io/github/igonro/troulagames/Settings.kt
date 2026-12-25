package io.github.igonro.troulagames

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.util.UUID
import kotlin.time.Duration.Companion.hours

private val RoomCodeLife = 12.hours

enum class ThemeMode(@param:StringRes val label: Int) {
    SYSTEM(R.string.theme_system),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark),
}

/** Preferencias guardadas en el móvil. Cada cambio se refleja al momento en la interfaz. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme by mutableStateOf(ThemeMode.entries.getOrElse(prefs.getInt("theme", 0)) { ThemeMode.SYSTEM })
        private set
    /** Tamaño de toda la interfaz, en tanto por ciento. */
    var scale by mutableIntStateOf(prefs.getInt("scale", 100))
        private set
    var sound by mutableStateOf(prefs.getBoolean("sound", true))
        private set
    var vibration by mutableStateOf(prefs.getBoolean("vibration", true))
        private set
    var playerName by mutableStateOf(prefs.getString("player_name", null).orEmpty())
        private set

    /** Identifica este móvil en una sala para que pueda volver si pierde la conexión. */
    val deviceId: String = prefs.getString("device_id", null)
        ?: UUID.randomUUID().toString().also { prefs.edit { putString("device_id", it) } }

    /** Página y buzón propios para jugar por internet. Vacíos, se usan los de siempre. */
    var webPage by mutableStateOf(prefs.getString("web_page", null).orEmpty())
        private set
    var mailbox by mutableStateOf(prefs.getString("mailbox", null).orEmpty())
        private set

    /** Nombres de quienes juegan con este móvil. Los que están en blanco no se han escrito. */
    var players by mutableStateOf(prefs.getString("players", null)?.split('\n') ?: List(4) { "" })
        private set

    var unreadNews by mutableStateOf(prefs.getString("news_read", null) != BuildConfig.LATEST_NEWS)
        private set

    fun markNewsRead() {
        unreadNews = false
        prefs.edit { putString("news_read", BuildConfig.LATEST_NEWS) }
    }

    fun changeTheme(value: ThemeMode) {
        theme = value
        prefs.edit { putInt("theme", value.ordinal) }
    }

    fun changeScale(value: Int) {
        scale = value
        prefs.edit { putInt("scale", value) }
    }

    fun changeSound(value: Boolean) {
        sound = value
        prefs.edit { putBoolean("sound", value) }
    }

    fun changeVibration(value: Boolean) {
        vibration = value
        prefs.edit { putBoolean("vibration", value) }
    }

    fun changePlayerName(value: String) {
        playerName = value
        prefs.edit { putString("player_name", value) }
    }

    fun changeServers(newPage: String, newMailbox: String) {
        webPage = newPage
        mailbox = newMailbox
        prefs.edit {
            putString("web_page", newPage)
            putString("mailbox", newMailbox)
        }
    }

    /**
     * Código para las salas de este móvil. Dura una noche: si se cierra la aplicación sin querer, al crear otra sala los invitados
     * vuelven solos y el enlace que ya tienen sigue valiendo.
     */
    fun roomCode(now: Long = System.currentTimeMillis()): String {
        val current = prefs.getString("room_code", null)
        if (current != null && now - prefs.getLong("room_code_time", 0) in 0 until RoomCodeLife.inWholeMilliseconds) return current
        return newRoomCode().also {
            prefs.edit {
                putString("room_code", it)
                putLong("room_code_time", now)
            }
        }
    }

    fun changePlayers(value: List<String>) {
        players = value
        prefs.edit { putString("players", value.joinToString("\n")) }
    }
}
