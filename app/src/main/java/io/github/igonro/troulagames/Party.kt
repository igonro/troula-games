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

    /** Saca una carta al azar. [name] identifica el mazo entre partidas. */
    fun draw(name: String, cards: List<String>): String {
        val used = seen.getStringSet(name, null).orEmpty()
        val fresh = cards.filter { cardTitle(it) !in used }
        val card = fresh.ifEmpty { cards }.random()
        val kept = if (fresh.isEmpty()) used - cards.map(::cardTitle).toSet() else used
        seen.edit { putStringSet(name, kept + cardTitle(card)) }
        return card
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
