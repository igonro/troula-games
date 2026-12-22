package io.github.igonro.troulagames

import android.content.Context
import androidx.annotation.RawRes
import androidx.core.content.edit

/** Lo que comparten todas las partidas. */
class Party(context: Context, val settings: Settings) {
    val decks = Decks(context)
    val effects = Effects(context, settings)
}

/**
 * Mazos incluidos en la app. Cada archivo tiene una carta por línea y, si hace falta, secciones que empiezan por «# ».
 * Recuerda las cartas que ya han salido para no repetirlas hasta agotar el mazo.
 */
class Decks(private val context: Context) {
    private val seen = context.getSharedPreferences("decks", Context.MODE_PRIVATE)
    private val loaded = HashMap<Int, Map<String, List<String>>>()

    fun sections(@RawRes file: Int): Map<String, List<String>> = loaded.getOrPut(file) {
        context.resources.openRawResource(file).bufferedReader().useLines(::parseDeck)
    }

    /** Todas las cartas del archivo, sin distinguir secciones. */
    fun cards(@RawRes file: Int): List<String> = sections(file).values.flatten()

    /** Palabras de los temas elegidos, o de todos si no hay ninguno. */
    fun themed(themes: Set<String>) = sections(R.raw.temas).filterKeys { themes.isEmpty() || it in themes }.values.flatten()

    /** Saca una carta al azar. [name] identifica el mazo entre partidas. */
    fun draw(name: String, cards: List<String>) = draw(name, cards, 1).first()

    /** Saca varias cartas distintas. */
    fun draw(name: String, cards: List<String>, count: Int): List<String> {
        val used = seen.getStringSet(name, null).orEmpty()
        val (repeated, fresh) = cards.shuffled().partition { cardTitle(it) in used }
        val drawn = (fresh + repeated).take(count)
        val kept = if (fresh.size < count) used - cards.map(::cardTitle).toSet() else used
        seen.edit { putStringSet(name, kept + drawn.map(::cardTitle)) }
        return drawn
    }
}

fun parseDeck(lines: Sequence<String>): Map<String, List<String>> {
    val sections = LinkedHashMap<String, MutableList<String>>()
    var section = ""
    for (line in lines) {
        when {
            line.isBlank() -> Unit
            line.startsWith("# ") -> section = line.drop(2).trim()
            else -> sections.getOrPut(section) { mutableListOf() } += line.trim()
        }
    }
    return sections
}

/** Las cartas con más datos los separan del título con dos puntos. */
fun cardTitle(card: String) = capitalized(card.substringBefore(':'))

fun cardDetails(card: String) = card.substringAfter(':', "").split(',').map(::capitalized).filter(String::isNotEmpty)

private fun capitalized(text: String) = text.trim().replaceFirstChar(Char::uppercase)
