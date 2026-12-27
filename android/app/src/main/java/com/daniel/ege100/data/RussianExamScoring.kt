package com.daniel.ege100.data

/** Оценивание заданий первой части по спецификации ЕГЭ-2027. */
internal object RussianExamScoring {
    const val partOneMax = 28

    fun maxPoints(number: Int): Int = when (number) {
        8, 22 -> 2
        in 1..26 -> 1
        else -> 0
    }

    fun points(number: Int, answer: String, expected: String, format: String?,
        choicePositions: List<Int> = emptyList(),
    ): Int {
        return when (maxPoints(number)) {
            0 -> 0
            2 -> matchingPoints(answer, expected)
            else -> if (AnswerChecker.isCorrect(answer, expected, format,
                    numberedChoices = isRussianNumberSet(number, expected), choicePositions = choicePositions)) 1 else 0
        }
    }

    private val matchingAnswer = Regex("[0-9](?:[ ,;]*[0-9])*")

    private fun matchingPoints(answer: String, expected: String): Int {
        val typed = answer.trim().trimEnd('.')
        if (!matchingAnswer.matches(typed)) return 0
        val digits = typed.filter { it in '0'..'9' }
        return expected.split('|', ';').maxOf { variant ->
            val key = variant.trim().trimEnd('.')
            val correct = key.filter { it in '0'..'9' }
            if (!matchingAnswer.matches(key) || digits.length != correct.length) 0
            else when (digits.zip(correct).count { (a, b) -> a != b }) {
                0 -> 2
                1, 2 -> 1
                else -> 0
            }
        }
    }
}
