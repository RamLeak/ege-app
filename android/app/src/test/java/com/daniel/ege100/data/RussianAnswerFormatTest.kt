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
        assertTrue(AnswerChecker.isCorrect("4, 2", "24", "number", numberedChoices = true))
        assertFalse(AnswerChecker.isCorrect("4, 2, 2", "24", "number", numberedChoices = true))
        assertFalse(AnswerChecker.isCorrect("31", "13", "number"))
        assertTrue(AnswerChecker.isCorrect("-1.5", "-1,5", "number"))
        assertFalse(AnswerChecker.isCorrect("12345", "54321", "number", orderedDigits = true))
        assertTrue(AnswerChecker.isCorrect("54321", "54321", "number", orderedDigits = true))
    }

    @Test
    fun paronymsOfferHighlightedWords() {
        val format = russianAnswerFormat(5, "<p>Замени неверный пароним</p>" +
            "<p>1) Мы ОДЕЛИ пальто.</p><p>2) Мы ВЫБРАЛИ подарок для МГУ.</p>")
        assertEquals(listOf("ОДЕЛИ", "ВЫБРАЛИ", "МГУ"), format.words)
    }

    @Test
    fun numberedRowsAndInlinePositionsCanBeSelectedFromTheStatement() {
        val options = "<p>Укажите варианты.</p><p>1) Первый.</p><p>2) Второй.</p><p>3) Третий.</p>"
        for (type in listOf(13, 14, 16)) {
            val buttons = russianAnswerFormat(type, options).numbers
            assertEquals(listOf('1', '2', '3'), buttons)
            assertEquals("12", toggleAnswerNumber("2", buttons, '1'))
            assertEquals("1", toggleAnswerNumber("12", buttons, '2'))
        }
        val text = "<p>Укажите позиции.</p><p>сло(1)во и<sup>2)</sup> конец(З).</p>"
        assertEquals(listOf('1', '2', '3'), russianAnswerFormat(19, text).numbers)
        val sentences = "<p>1)\u202fПервое. (2) Второе. (З) Третье. 4)Четвёртое.</p>"
        assertEquals(listOf('1', '2', '3', '4'), russianAnswerFormat(21, sentences).numbers)
    }

    @Test
    fun lexicalTasksDistinguishReplacingAndRemovingAWord() {
        val example = "<p>Мы завоевали рекорд.</p>"
        val replacement = russianAnswerFormat(6, "<p>Заменив неверное слово.</p>$example")
        val removal = russianAnswerFormat(6, "<p>Исключив лишнее слово.</p>$example")
        assertFalse(replacement.removal)
        assertTrue(removal.removal)
        assertTrue("завоевали" in replacement.words)
        assertEquals(replacement.words, removal.words)
    }

    @Test
    fun reassigningAMatchMovesTheNumberToTheSelectedRow() {
        assertEquals('В', matchingRowLabel("B) Ошибка"))
        assertEquals('Б', matchingRowLabel("Б) Ошибка"))
        assertEquals("_53__", assignMatch("5_3__", 5, 1, '5'))
        assertEquals("__3__", assignMatch("_53__", 5, 1, '_'))
    }

    @Test
    fun russianFirstPartUsesOfficialMatchingPoints() {
        assertEquals(28, (1..26).sumOf(RussianExamScoring::maxPoints))
        assertEquals(0, RussianExamScoring.maxPoints(27))
        assertEquals(2, RussianExamScoring.points(8, "1 2 3 4 5", "12345", "number"))
        assertEquals(1, RussianExamScoring.points(8, "19345", "12345", "number"))
        assertEquals(1, RussianExamScoring.points(22, "21345", "12345", "number"))
        assertEquals(0, RussianExamScoring.points(22, "23145", "12345", "number"))
        assertEquals(0, RussianExamScoring.points(22, "1234", "12345", "number"))
        assertEquals(0, RussianExamScoring.points(9, "", "24", "number"))
        assertEquals(1, RussianExamScoring.points(9, "42", "24", "number"))
    }

    @Test
    fun lettersDistinguishEmptyAnswersMistakesAndUnansweredGaps() {
        val task = LetterTask(6268, 9, "", "supported", answers = mapOf("a" to "о", "b" to "", "c" to "нн", "d" to "и"))
        val result = task.review(mapOf("a" to "а", "b" to "∅", "c" to "нн", "unrelated" to "н"))
        assertEquals(LetterReview(2, setOf("a"), 1), result)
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
