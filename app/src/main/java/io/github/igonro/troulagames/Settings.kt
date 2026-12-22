package io.github.igonro.troulagames

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import java.util.UUID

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
    var sound by mutableStateOf(prefs.getBoolean("sound", true))
        private set
    var vibration by mutableStateOf(prefs.getBoolean("vibration", true))
        private set
    var playerName by mutableStateOf(prefs.getString("player_name", null).orEmpty())
        private set

    /** Identifica este móvil en una sala para que pueda volver si pierde la conexión. */
    val deviceId: String = prefs.getString("device_id", null)
        ?: UUID.randomUUID().toString().also { prefs.edit { putString("device_id", it) } }

    /** Cartas de «Palabras prohibidas» creadas por el usuario, una por línea. */
    var customCards by mutableStateOf(prefs.getString("custom_cards", null).orEmpty())
        private set

    /** Nombres de quienes juegan con este móvil. Los que están en blanco no se han escrito. */
    var players by mutableStateOf(prefs.getString("players", null)?.split('\n') ?: List(4) { "" })
        private set

    fun changeTheme(value: ThemeMode) {
        theme = value
        prefs.edit { putInt("theme", value.ordinal) }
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

    fun changePlayers(value: List<String>) {
        players = value
        prefs.edit { putString("players", value.joinToString("\n")) }
    }

    fun changeCustomCards(value: String) {
        customCards = value
        prefs.edit { putString("custom_cards", value) }
    }
}
