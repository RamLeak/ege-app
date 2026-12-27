package com.daniel.ege100.data

import com.daniel.ege100.ui.catalog.essayWordCount
import org.junit.Assert.*
import org.junit.Test

class RussianPracticeFlowTest {
    @Test fun multiDigitPositionsRemainWhole() {
        val format = russianAnswerFormat(18, "<p>А (2) Б (3) В (4) Г (5) Д (10) Е (11) Ж (12) З</p>")
        assertEquals(listOf(2, 3, 4, 5, 10, 11, 12), format.extendedNumbers)
        fun score(answer: String) = RussianExamScoring.points(18, answer, "23451011", "number", format.extendedNumbers)
        assertEquals(1, score("11, 10, 5, 4, 3, 2"))
        assertEquals(1, score("23451011"))
        assertEquals(0, score("2, 3, 4, 5, 1, 0, 1, 1"))
        assertEquals(0, score("2, 3, 4, 5, 10, 11, 11"))
        assertEquals("2, 10", togglePosition("2", format.extendedNumbers, 10))
    }

    @Test fun sentenceNumbersUseTheRangeInThePrompt() {
        val format = russianAnswerFormat(26, "<p>Среди предложений 24–28 найдите такое(-ие)...</p>")
        assertEquals((24..28).toList(), format.extendedNumbers)
        assertEquals(1, RussianExamScoring.points(26, "27, 26", "2627", "number", format.extendedNumbers))
        assertEquals(0, RussianExamScoring.points(26, "72, 26", "2627", "number", format.extendedNumbers))
    }

    @Test fun passageBlocksRequireTheExactTextVariant() {
        fun passage(id: String, problems: List<List<Long>>) = RussianPassage(id, "Текст", problems)
        val incomplete = RussianPassageIndex(listOf(
            passage("44", listOf(listOf(123L, 1L), listOf(456L, 3L))),
            passage("44", listOf(listOf(567L, 2L))),
        ))
        assertNull(incomplete.block(1..3))
        val complete = RussianPassageIndex(listOf(
            passage("44", listOf(listOf(123L, 1L), listOf(456L, 3L), listOf(567L, 2L))),
        ))
        assertEquals(mapOf(1 to 123L, 2 to 567L, 3 to 456L), complete.block(1..3))
    }

    @Test fun detailedFeedbackUsesOnlyVerifiedPositions() {
        val format = RussianAnswerFormat(numbers = listOf('1', '2', '3', '4'))
        val mistakes = RussianErrorBreakdown.feedback(7842L, "134", "1234", format)
        assertEquals(2, mistakes.single().position)
        assertTrue(mistakes.single().explanation.orEmpty().contains("«видимо»"))
        assertTrue(mistakes.single().omitted)
        assertNull(RussianErrorBreakdown.feedback(1L, "134", "1234", format).single().explanation)
    }

    @Test fun essayCountsHyphenatedWordsAsOne() {
        assertEquals(4, essayWordCount("Во-первых, это был 2027-й."))
    }
}
