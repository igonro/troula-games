package io.github.igonro.troulagames

import java.text.Normalizer

private val Accents = Regex("\\p{Mn}+")
private val Symbols = Regex("[^a-z0-9ñ]+")
private val Articles = Regex("^(el|la|los|las|un|una|unos|unas) (?=.)")

/**
 * Forma común para comparar lo que escriben varias personas. No distingue mayúsculas, tildes, signos,
 * artículos iniciales ni, de forma aproximada, singular y plural.
 */
fun normalized(text: String) = plain(text).replace(Articles, "").split(' ').joinToString(" ", transform = ::singular)

/** Sin mayúsculas, tildes ni signos. */
fun plain(text: String) = Normalizer.normalize(text.lowercase().replace('ñ', '\u0001'), Normalizer.Form.NFD)
    .replace(Accents, "")
    .replace('\u0001', 'ñ')
    .replace(Symbols, " ")
    .trim()

private fun singular(word: String) = when {
    word.length > 4 && word.endsWith("es") && word[word.length - 3] !in "aeiou" -> word.dropLast(2)
    word.length > 3 && word.endsWith("s") -> word.dropLast(1)
    // Así «coche» y «coches» coinciden, aunque la regla anterior quite la «e» del plural.
    word.length > 4 && word.endsWith("e") -> word.dropLast(1)
    else -> word
}
