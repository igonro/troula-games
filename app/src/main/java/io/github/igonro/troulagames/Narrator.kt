package io.github.igonro.troulagames

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/** Lee textos con la voz del sistema, que funciona sin conexión si el móvil la tiene instalada. */
class Narrator(context: Context) {
    /** Nulo mientras se comprueba si hay voz en español. */
    var available by mutableStateOf<Boolean?>(null)
        private set
    private var pending: String? = null
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext, ::onInit)

    private fun onInit(status: Int) {
        val ready = status == TextToSpeech.SUCCESS && tts.setLanguage(Locale.forLanguageTag("es-ES")) >= TextToSpeech.LANG_AVAILABLE
        available = ready
        if (ready) pending?.let(::say)
        pending = null
    }

    fun say(text: String) {
        when (available) {
            null -> pending = text
            true -> tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "narrator")
            false -> Unit
        }
    }

    fun close() = tts.shutdown()
}

@Composable
fun rememberNarrator(): Narrator {
    val context = LocalContext.current
    val narrator = remember { Narrator(context) }
    DisposableEffect(narrator) { onDispose { narrator.close() } }
    return narrator
}
