package io.github.igonro.troulagames

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.core.content.edit
import java.util.UUID
import kotlin.time.Duration.Companion.hours

private val RoomCodeLife = 12.hours

enum class ThemeMode(@param:StringRes val label: Int) {
    SYSTEM(R.string.theme_system),
    LIGHT(R.string.theme_light),
    DARK(R.string.theme_dark),
}

/** Cuánto se esmera el móvil en dibujar los mapas y sus efectos. Lo ligero va fluido hasta en los más modestos. */
enum class Quality(@param:StringRes val label: Int) {
    LIGHT(R.string.quality_light),
    NORMAL(R.string.quality_normal),
    PRETTY(R.string.quality_pretty),
}

val LocalSettings = staticCompositionLocalOf<Settings?> { null }
val LocalQuality = staticCompositionLocalOf { Quality.NORMAL }

/** Preferencias guardadas en el móvil. Cada cambio se refleja al momento en la interfaz. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var theme by mutableStateOf(ThemeMode.entries.getOrElse(prefs.getInt("theme", 0)) { ThemeMode.SYSTEM })
        private set
    /** Tamaño de toda la interfaz, en tanto por ciento. */
    var scale by mutableIntStateOf(prefs.getInt("scale", 100))
        private set
    var quality by mutableStateOf(Quality.entries.getOrElse(prefs.getInt("quality", 1)) { Quality.NORMAL })
        private set
    var music by mutableStateOf(prefs.getBoolean("music", prefs.getBoolean("sound", true)))
        private set
    var sound by mutableStateOf(prefs.getBoolean("sound", true))
        private set
    var vibration by mutableStateOf(prefs.getBoolean("vibration", true))
        private set
    var playerName by mutableStateOf(prefs.getString("player_name", null).orEmpty())
        private set

    /** Personaje con el que se juega. La primera vez sale uno al azar. */
    var avatar by mutableStateOf(prefs.getString("avatar", null)?.let(Avatar::parse) ?: Avatar.random().also { prefs.edit { putString("avatar", it.code) } })
        private set

    /** Los personajes predefinidos: los que trae la aplicación y los que se guardan. */
    var characters by mutableStateOf(prefs.getString("characters", null)?.let(::readCharacters) ?: exampleCharacters(context))
        private set

    /** Cuenta de X, sin la arroba, o nada. */
    var handle by mutableStateOf(prefs.getString("x_handle", null).orEmpty())
        private set

    /** Foto de esa cuenta, ya descargada, y si se quiere enseñar en lugar de la cara del personaje. */
    var photo by mutableStateOf(prefs.getString("x_photo", null).orEmpty())
        private set
    var usePhoto by mutableStateOf(prefs.getBoolean("x_photo_shown", false))
        private set

    /** Cómo se ve este móvil en las salas. */
    val profile get() = Profile(cleanName(playerName), avatar, handle, if (usePhoto) photo else "")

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

    fun changeQuality(value: Quality) {
        quality = value
        prefs.edit { putInt("quality", value.ordinal) }
    }

    fun changeMusic(value: Boolean) {
        music = value
        prefs.edit { putBoolean("music", value) }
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

    fun changeAvatar(value: Avatar) {
        avatar = value
        prefs.edit { putString("avatar", value.code) }
    }

    fun changeCharacters(value: List<Character>) {
        characters = value
        prefs.edit { putString("characters", writeCharacters(value)) }
    }

    /** La foto era de la cuenta anterior, así que se olvida. */
    fun changeHandle(value: String) {
        if (value == handle) return
        handle = value
        prefs.edit { putString("x_handle", value) }
        changePhoto("")
        changeUsePhoto(false)
    }

    fun changePhoto(value: String) {
        photo = value
        prefs.edit { putString("x_photo", value) }
    }

    fun changeUsePhoto(value: Boolean) {
        usePhoto = value
        prefs.edit { putBoolean("x_photo_shown", value) }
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

    /** La sala con este código la lleva ahora este móvil. */
    fun adoptRoomCode(code: String) = prefs.edit {
        putString("room_code", code)
        putLong("room_code_time", System.currentTimeMillis())
    }

    /** La próxima sala tendrá otro código, porque este lo conoce ya quien no debe o lo usa otro anfitrión. */
    fun forgetRoomCode() = prefs.edit { remove("room_code") }

    fun changePlayers(value: List<String>) {
        players = value
        prefs.edit { putString("players", value.joinToString("\n")) }
    }
}
