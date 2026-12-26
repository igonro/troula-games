package io.github.igonro.troulagames

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONObject

/** Servicio gratuito que da la foto de un perfil de X. Solo se le pregunta al elegirla: después se guarda y se envía a la sala. */
private const val PHOTO_SERVICE = "https://unavatar.io/x/"
private const val PHOTO_TIMEOUT_MS = 10_000
private const val PHOTO_SIZE = 96
private const val MAX_PHOTO_BYTES = 2_000_000

/** Lo que ocupa como mucho una foto de [PHOTO_SIZE] en texto. */
const val MAX_PHOTO_LENGTH = 16_000
private const val MAX_PHOTO_SIDE = 256

private val Handle = Regex("[A-Za-z0-9_]{1,15}")

/** Saca el usuario de X de lo que se haya escrito o pegado, o nada si no puede serlo. */
fun cleanHandle(text: String) = text.trim().substringAfter("x.com/").substringAfter("twitter.com/").substringBefore('?').trimEnd('/').removePrefix("@").takeIf(Handle::matches).orEmpty()

/** Lo que vale en un nombre: ni emojis ni caracteres invisibles, que sirven para hacerse pasar por otro o descolocar la pantalla. */
fun nameLetters(text: String) = text.filter { it.category !in OtherSymbols && it !in VariationSelectors }.take(MAX_NAME_LENGTH)

/** Lo mismo, sin espacios de más. */
fun cleanName(text: String) = nameLetters(text.replace(Regex("\\s+"), " ").trim()).replace(Regex(" +"), " ").trim()

/** Los emojis son casi todos parejas de [CharCategory.SURROGATE]. */
private val OtherSymbols = setOf(
    CharCategory.CONTROL, CharCategory.FORMAT, CharCategory.LINE_SEPARATOR, CharCategory.PARAGRAPH_SEPARATOR, CharCategory.PRIVATE_USE, CharCategory.UNASSIGNED,
    CharCategory.SURROGATE, CharCategory.OTHER_SYMBOL, CharCategory.ENCLOSING_MARK,
)
private val VariationSelectors = '\uFE00'..'\uFE0F'

/** Cómo se presenta alguien en una sala. [photo] es un JPEG en Base64, o nada si prefiere la cara de su personaje. */
data class Profile(val name: String, val avatar: Avatar = Avatar.of(name), val handle: String = "", val photo: String = "") {
    fun putIn(json: JSONObject): JSONObject = json.put("name", name).put("avatar", avatar.code).put("x", handle).put("photo", photo)

    companion object {
        /** Lo que llega de otro móvil, limpio: lo que no vale se cambia o se quita. */
        fun from(json: JSONObject): Profile {
            val name = cleanName(json.optString("name")).ifEmpty { "?" }
            val photo = json.optString("photo")
            return Profile(name, Avatar.parse(json.optString("avatar")) ?: Avatar.of(name), cleanHandle(json.optString("x")), photo.takeIf { decodePhoto(it) != null }.orEmpty())
        }
    }
}

/** Nada si no es una imagen pequeña. */
fun decodePhoto(text: String): ImageBitmap? {
    if (text.isEmpty() || text.length > MAX_PHOTO_LENGTH) return null
    val bytes = try {
        Base64.decode(text, Base64.DEFAULT)
    } catch (_: IllegalArgumentException) {
        return null
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth !in 1..MAX_PHOTO_SIDE || bounds.outHeight !in 1..MAX_PHOTO_SIDE) return null
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
}

/** Descarga la foto del perfil de X [handle] y la deja pequeña, o nada si no se puede. Tarda, así que no va en el hilo principal. */
fun downloadPhoto(handle: String): String? {
    val connection = try {
        URL("$PHOTO_SERVICE$handle?fallback=false").openConnection() as HttpURLConnection
    } catch (_: IOException) {
        return null
    }
    return try {
        connection.connectTimeout = PHOTO_TIMEOUT_MS
        connection.readTimeout = PHOTO_TIMEOUT_MS
        connection.setRequestProperty("User-Agent", "TroulaGames")
        val bytes = connection.inputStream.use { input ->
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16 * 1024)
            while (output.size() <= MAX_PHOTO_BYTES) {
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        if (bytes.size > MAX_PHOTO_BYTES) null else BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.let(::smallPhoto)
    } catch (_: IOException) {
        null
    } finally {
        connection.disconnect()
    }
}

private fun smallPhoto(photo: Bitmap): String {
    val side = minOf(photo.width, photo.height)
    val square = Bitmap.createBitmap(photo, (photo.width - side) / 2, (photo.height - side) / 2, side, side)
    val output = ByteArrayOutputStream()
    Bitmap.createScaledBitmap(square, PHOTO_SIZE, PHOTO_SIZE, true).compress(Bitmap.CompressFormat.JPEG, 80, output)
    return Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
}
