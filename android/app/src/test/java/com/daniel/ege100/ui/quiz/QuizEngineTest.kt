package com.daniel.ege100.ui.quiz

import com.daniel.ege100.data.AccentDictionary
import com.daniel.ege100.data.QuizHistory
import com.daniel.ege100.data.WordBlanksDict
import com.daniel.ege100.data.additionalRoots
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class QuizEngineTest {
    private val bank by lazy {
        val assets = File("src/main/assets")
        val json = Json { ignoreUnknownKeys = true }
        val accents = json.decodeFromString(AccentDictionary.serializer(), assets.resolve("accent_words.json").readText())
        val blanks = json.decodeFromString(WordBlanksDict.serializer(), assets.resolve("word_blanks.json").readText())
        quizBank(accents.categories, blanks.types.getValue("9").words + additionalRoots)
    }

    @Test fun dictionariesYieldUnambiguousQuestions() {
        assertEquals(227, bank.count { it.type == 4 })
        assertFalse(bank.any { it.word == "отзыв" })
        assertEquals("звонИт", bank.single { it.word == "звонит" }.correct)
        assertEquals(bank.size, bank.distinctBy { it.key }.size)
        for (q in bank) {
            assertTrue(q.word, q.options.size > 1)
            assertEquals(1, q.options.count { Mark(q, it).right })
            assertEquals(q.solution, q.display(q.correct))
        }
        spellingTopics.forEach { (topic, words) ->
            val questions = bank.filter { it.topic == topic }
            assertEquals(topic, words, questions.map { it.word }.toSet())
            assertTrue(topic, questions.size >= 5)
            assertTrue(topic, questions.map { it.correct }.distinct().size > 1)
            assertTrue(topic, questions.all { it.reminder != null })
        }
    }

    @Test fun mixedQuizzesRespectSmallTopics() {
        val pool = bank.filter { it.topic == "Кас / кос" || it.category == "verbs" }
        val sample = sampleTopics(pool, 10, Random(0))
        assertEquals(10, sample.distinct().size)
        assertEquals(5, sample.count { it.type == 4 })
        assertEquals(6, sampleTopics(pool.filter { it.type == 9 }, 20).size)
    }

    @Test fun gradesAreBasedOnActualRoundSize() {
        assertEquals(5, schoolGrade(9, 10))
        assertEquals(4, schoolGrade(7, 10))
        assertEquals(3, schoolGrade(3, 6))
        assertEquals(2, schoolGrade(0, 1))
    }

    @Test fun dailyPlanAdaptsToYesterdayAndResumesWithoutRepeats() {
        val prior = List(8) { QuizHistory("problem", 9, false, 1, problemId = it.toLong()) }
        val solved = bank.filter { it.type == 4 }.take(2)
        val history = prior + solved.map { QuizHistory(it.key, it.type, true, 10) }
        assertEquals(DailyPlan(2, 3), plan(history, 10))
        val missed = bank.last()
        val words = dailyWords(bank, history, 10, setOf(missed.key), Random(0))
        assertEquals(8, words.distinct().size)
        assertEquals(7, words.count { it.type == 9 })
        assertEquals(missed, words.first())
        assertTrue(words.none { it in solved })
        assertEquals(7, plan(prior.map { it.copy(type = 4) }, 10).stressTarget)
    }

    @Test fun dailyPlanStopsAtGoalAndHasAColdStart() {
        assertEquals(6, dailyWords(bank, emptyList(), 10, emptySet()).count { it.type == 4 })
        val history = List(10) { QuizHistory("problem", 4, true, 10, problemId = it.toLong()) }
        assertTrue(dailyWords(bank, history, 10, emptySet()).isEmpty())
    }
    @Test fun dailyPlanCountsUniqueItemsAndTracksRetakesSeparately() {
        val attempt = QuizHistory("problem", 9, false, 20, problemId = 6268)
        val quiz = QuizHistory(bank.first { it.type == 4 }.key, 4, false, 20)
        val retry = quiz.copy(source = "retry:${quiz.source}", correct = true)
        val history = listOf(attempt, attempt.copy(correct = true), quiz, quiz, retry, retry)
        assertEquals(2, plan(history, 10).done)
        assertEquals(1, plan(history, 10).reviewed)
    }
    @Test
    fun shortRoundsPrioritizeDistinctMistakesAndUseOnlyAvailableExamples() {
        assertEquals(listOf(3, 5, 1, 2, 4),
            shortMistakeRound(listOf(3, 3, 5), listOf(5, 1, 2, 4, 6)))
        assertEquals(listOf(4, 1), shortMistakeRound(listOf(4), listOf(1)))
        assertEquals(emptyList<Int>(), shortMistakeRound(emptyList(), listOf(1, 2, 3)))
    }
}
