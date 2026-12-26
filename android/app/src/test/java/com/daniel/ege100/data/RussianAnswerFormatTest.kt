package com.daniel.ege100.data

import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class RussianAnswerFormatTest {
    @Test
    fun publishedGapAssetIncludesEmptyAndMultiletterAnswers() {
        val file = File("src/main/assets/problem_letter_gaps.json")
        val data = Json { ignoreUnknownKeys = true }.decodeFromString<LetterTaskFile>(file.readText())
        assertEquals(541, data.entries.map { it.problemId }.distinct().size)
        assertEquals(setOf(0, 1, 2), data.entries.flatMap { it.gaps }.map { it.length }.toSet())
        for (task in data.entries) {
            assertEquals(task.gaps.map { it.id }.toSet(), task.answers.keys)
            assertTrue(task.rows.all { row ->
                row.gaps.zipWithNext().all { (left, right) -> left.end <= right.start } &&
                    row.gaps.all { gap ->
                        row.text.substring(gap.start, gap.end).all { it in "._…" } &&
                            task.answers.getValue(gap.id).length == gap.length
                    }
            })
        }
    }

    @Test
    fun matchingRequiresCorrectOrderAndNumberedChoicesAllowPermutation() {
        assertTrue(AnswerChecker.isCorrect("42", "24", "number"))
        assertFalse(AnswerChecker.isCorrect("12345", "54321", "number", orderedDigits = true))
        assertTrue(AnswerChecker.isCorrect("54321", "54321", "number", orderedDigits = true))
    }

    @Test
    fun paronymsOfferHighlightedWords() {
        val format = russianAnswerFormat(5, "<p>Замени неверный пароним</p>" +
            "<p>1) Мы ОДЕЛИ пальто.</p><p>2) Мы ВЫБРАЛИ подарок.</p>")
        assertEquals(listOf("ОДЕЛИ", "ВЫБРАЛИ"), format.words)
    }

    @Test
    fun mergingHistoryPreservesBothSidesAndUsesLegacyCountsWhenLarger() {
        val attempt = AttemptLogRecord(6268, "rus", 9, null, true, 2500, 1000, "problem")
        val old = UserStatsSnapshot(typeStats = mapOf("rus" to mapOf(4 to "8:6")), quizWords = setOf("old"))
        val current = UserStatsSnapshot(quizWords = setOf("new"))
        val merged = mergeStats(current, old, setOf(attempt, attempt.copy(isCorrect = false)))
        assertEquals(mapOf(4 to "8:6", 9 to "2:1"), merged.typeStats.getValue("rus"))
        assertEquals(setOf("old", "new"), merged.quizWords)
    }
}
