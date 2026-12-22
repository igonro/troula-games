package io.github.igonro.troulagames

import kotlin.random.Random
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class PreguntasTest {
    private val names = listOf("Ana", "Leo", "Sol")
    private val decks = Decks(RuntimeEnvironment.getApplication())
    private val question = Question(QuizCategory.GEOGRAPHY, "¿Capital de Australia?", "Canberra", listOf("Sídney", "Perth", "Melbourne"))

    private fun quiz(race: Boolean, count: Int = 2) = QuizRoom(names, race, count, 10, Random(1)) { question }
    private fun QuizRoom.phase() = view(0).getString("phase")
    private fun QuizRoom.answer(player: Int, text: String, ms: Int, round: Int = view(0).getInt("round")) =
        act(player, JSONObject().put("round", round).put("choice", view(0).getJSONArray("choices").strings().indexOf(text)).put("ms", ms))
    private fun QuizRoom.next(player: Int = 0) = act(player, JSONObject().put("next", true))
    private fun QuizRoom.points() = view(0).getJSONArray("scores").objects().map { it.getInt("points") }

    @Test
    fun answeringSoonerGivesMorePoints() {
        val quiz = quiz(race = false)
        quiz.answer(0, "Canberra", 5000)
        // Solo vale la primera respuesta, y hasta el final no se sabe si es la buena.
        quiz.answer(0, "Perth", 100)
        assertFalse(quiz.view(1).has("answer"))
        assertFalse(quiz.view(0).has("failed"))
        assertEquals("[\"Leo\",\"Sol\"]", quiz.view(1).getJSONArray("waiting").toString())
        quiz.answer(1, "Canberra", 0)
        quiz.answer(2, "Perth", 0)
        assertEquals("RESULT", quiz.phase())
        assertEquals(listOf(750, 1000, 0), quiz.points())
        quiz.next(player = 1)
        assertEquals("RESULT", quiz.phase())
        quiz.next()
        // Una respuesta que llega tarde no cuenta para la pregunta siguiente.
        quiz.answer(2, "Canberra", 0, round = 1)
        assertEquals(-1, quiz.view(2).getInt("yours"))
        quiz.answer(2, "Canberra", 10_000)
        repeat(40) { quiz.tick() }
        assertEquals(listOf(750, 1000, 500), quiz.points())
        assertNull(quiz.coins)
        quiz.next()
        assertEquals(listOf(3, 5, 1), quiz.coins)
    }

    @Test
    fun onlyTheFastestRightAnswerWinsTheRace() {
        val race = quiz(race = true)
        race.answer(0, "Perth", 200)
        // Quien falla lo sabe en el momento, pero no cuál era la buena.
        assertTrue(race.view(0).getBoolean("failed"))
        assertFalse(race.view(0).has("answer"))
        assertFalse(race.view(1).has("failed"))
        race.answer(1, "Canberra", 1500)
        // Sol ha acertado antes, aunque su respuesta llega después por la conexión.
        race.tick()
        assertEquals("ASK", race.phase())
        race.answer(2, "Canberra", 1400)
        assertEquals(listOf(0, 0, 1), race.points())
        assertEquals("[\"Sol\"]", race.view(0).getJSONArray("winners").toString())
        race.next()
        // No hace falta esperar a quien no responde cuando alguien ya ha acertado.
        race.answer(1, "Canberra", 1500)
        repeat(3) { race.tick() }
        assertEquals("RESULT", race.phase())
        race.next()
        assertEquals(listOf(0, 3, 3), race.coins)
    }

    @Test
    fun nobodyScoresIfNobodyKnows() {
        val race = quiz(race = true, count = 1)
        names.indices.forEach { race.answer(it, "Perth", 100) }
        assertEquals(0, race.view(0).getJSONArray("winners").length())
        race.next()
        assertEquals(listOf(0, 0, 0), race.coins)
        val quiz = quiz(race = false, count = 1)
        repeat(60) { quiz.tick() }
        assertEquals("RESULT", quiz.phase())
        quiz.next()
        assertEquals(listOf(0, 0, 0), quiz.coins)
    }

    @Test
    fun rivalsJudgeTheStarQuestion() {
        fun room() = StarQuizRoom(names, 1, listOf(0, 1), question)
        val room = room()
        // Ni quien responde ni su equipo ven la solución.
        assertEquals(listOf(false, false, true), names.indices.map { room.view(it).has("answer") })
        listOf(0, 1).forEach { room.act(it, JSONObject().put("hit", true)) }
        assertNull(room.coins)
        room.act(2, JSONObject().put("hit", true))
        assertEquals(listOf(0, 1, 0), room.coins)
        val late = room()
        repeat(60) { late.tick() }
        assertEquals(0, late.view(1).getInt("left"))
        assertTrue(late.view(1).has("answer"))
        // Si no queda ningún rival conectado, decide el anfitrión.
        late.act(0, JSONObject().put("hit", false))
        assertEquals(listOf(0, 0, 0), late.coins)
    }

    @Test
    fun drawsFromTheChosenCategoriesWithoutRepeating() {
        val drawn = List(500) { drawQuestion(decks, setOf(QuizCategory.ARTS)) }
        assertTrue(drawn.all { it.category == QuizCategory.ARTS })
        assertEquals(500, drawn.map { it.text }.toSet().size)
        assertEquals(QuizCategory.entries.toSet(), List(200) { drawQuestion(decks).category }.toSet())
    }

    @Test
    fun questionsAreComplete() {
        val all = QuizCategory.entries.flatMap { category -> decks.cards(category.file).map { category to it } }
        assertEquals(QuizCategory.entries.associateWith { 500 }, all.groupingBy { it.first }.eachCount())
        assertEquals(emptyList<String>(), all.groupBy { it.second.substringBefore('|').lowercase() }.filterValues { it.size > 1 }.keys.toList())
        val broken = all.filter { (category, line) ->
            val parts = line.split('|')
            val question = parseQuestion(category, line)
            parts.size != 5 || parts.any { it.isBlank() || it != it.trim() } || parts.drop(1).map { it.lowercase() }.toSet().size != 4 ||
                !question.text.endsWith("?") || question.text.length > 130 || parts.drop(1).any { it.length > 45 }
        }
        assertEquals(emptyList<String>(), broken.map { it.second })
    }
}
