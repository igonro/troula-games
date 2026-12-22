package io.github.igonro.troulagames

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DecksTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val decks = Decks(context)

    private fun assertNoRepeats(cards: List<String>) =
        assertEquals(emptyMap<String, Int>(), cards.groupingBy { cardTitle(it) }.eachCount().filterValues { it > 1 })

    @Test
    fun drawsEveryCardBeforeRepeatingEvenAfterRestarting() {
        val cards = List(10) { "carta $it: detalle" }
        val drawn = List(5) { decks.draw("test", cards) } + List(5) { Decks(context).draw("test", cards) }
        assertEquals(cards.toSet(), drawn.toSet())
        assertTrue(decks.draw("test", cards) in cards)
    }

    @Test
    fun drawsDifferentCardsWhenTheDeckRunsOut() {
        val cards = List(10) { "carta $it" }
        repeat(3) { assertEquals(7, decks.draw("test", cards, 7).toSet().size) }
    }

    @Test
    fun palabrasCardsAreComplete() {
        val sections = decks.sections(R.raw.palabras)
        assertEquals(setOf("Clásico", "Difícil"), sections.keys)
        val cards = sections.values.flatten()
        assertNoRepeats(cards)
        cards.forEach { card ->
            val forbidden = cardDetails(card).map { it.removePrefix("!").lowercase() }
            assertEquals(card, 10, forbidden.toSet().size)
            assertTrue(card, cardTitle(card).lowercase() !in forbidden)
        }
    }

    @Test
    fun picksForbiddenWordsAtRandomButAlwaysTheOpposites() {
        val card = "optimismo: !pesimismo, !negativo, vaso, lleno, positivo, bien, esperanza, alegría, medio, futuro"
        val picks = List(50) { cardDetails(pickForbidden(card, 5)) }
        picks.forEach { assertEquals(5, it.toSet().size) }
        assertTrue(picks.all { "Pesimismo" in it && "Negativo" in it })
        assertEquals(10, picks.flatten().toSet().size)
        assertEquals("Optimismo", cardTitle(pickForbidden(card, 8)))
    }

    @Test
    fun themesHaveNoRepeatedWords() {
        assertNoRepeats(decks.cards(R.raw.temas))
        assertNoRepeats(decks.cards(R.raw.lugares))
        assertTrue(decks.cards(R.raw.lugares).size > 100)
        assertNoRepeats(decks.cards(R.raw.categorias))
        assertNoRepeats(decks.cards(R.raw.silabas))
        assertNoRepeats(decks.cards(R.raw.codigo))
        assertNoRepeats(decks.cards(R.raw.frases))
        assertNoRepeats(decks.cards(R.raw.rebano))
        assertNoRepeats(decks.cards(R.raw.basta))
        assertNoRepeats(decks.cards(R.raw.mandos))
        // Ocho personas con seis mandos distintos cada una.
        assertTrue(decks.cards(R.raw.mandos).size >= 48)
    }

    @Test
    fun everyPairHasTwoDifferentWords() = listOf(R.raw.parejas, R.raw.escalas).forEach { deck ->
        val pairs = decks.cards(deck)
        assertNoRepeats(pairs)
        pairs.forEach { assertTrue(it, cardDetails(it).size == 1 && cardDetails(it).first() != cardTitle(it)) }
    }

    @Test
    fun dilemmasAndQuestionsHaveTwoParts() = listOf(R.raw.dilemas, R.raw.curiosidades).forEach { deck ->
        val cards = decks.cards(deck)
        assertNoRepeats(cards)
        cards.forEach { assertEquals(it, 2, it.split(':').filter(String::isNotBlank).size) }
    }
}
