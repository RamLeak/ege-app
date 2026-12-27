package com.daniel.ege100.data

import org.jsoup.Jsoup

internal data class RussianAnswerFormat(
    val numbers: List<Char> = emptyList(),
    val matching: List<Char> = emptyList(),
    val words: List<String> = emptyList(),
    val wrongWord: String? = null,
    val removal: Boolean = false,
)

private val numberedParagraph = Regex("^([1-9])\\s*[.)]\\s*")
private val inlineNumber = Regex("\\(([1-9])\\)")
private val capitalWord = Regex("[А-ЯЁ]{2,}(?:-[А-ЯЁ]+)*")
private val matchingLabel = Regex("^([АБВГДA])\\s*[.)]")

private val interactiveTypes = setOf(2, 3, 4, 5, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 22, 23, 24)

internal fun russianAnswerFormat(type: Int, html: String): RussianAnswerFormat {
    if (type !in interactiveTypes) return RussianAnswerFormat()
    val document = Jsoup.parseBodyFragment(html)
    val paragraphs = document.select("p").map { it.text().trim() }.filter { it.isNotBlank() }
    val numbered = paragraphs.mapNotNull { numberedParagraph.find(it)?.groupValues?.get(1)?.single() }
    return when (type) {
        5, 7 -> RussianAnswerFormat(words = paragraphs.drop(1)
            .flatMap { capitalWord.findAll(it).map { match -> match.value }.toList() }
            .distinct().takeIf { it.size >= 2 }.orEmpty())
        8, 22 -> {
            val groups = document.select(".col_content")
            val left = groups.getOrNull(0)?.select("p")?.mapNotNull {
                matchingLabel.find(it.text().trim())?.groupValues?.get(1)?.single()?.let { c -> if (c == 'A') 'А' else c }
            }.orEmpty()
            val right = groups.getOrNull(1)?.select("p")?.mapNotNull {
                numberedParagraph.find(it.text().trim())?.groupValues?.get(1)?.single()
            }.orEmpty()
            if (left == "АБВГД".toList() && right.size >= 5 && right == right.distinct()) {
                RussianAnswerFormat(numbers = right, matching = left)
            } else RussianAnswerFormat()
        }
        2, 3, 4, 9, 10, 11, 12, 13, 14, 16, 23, 24 ->
            RussianAnswerFormat(numbers = numbered.takeIf { it.size >= 3 && it == it.distinct() }.orEmpty())
        15, 17, 18, 19, 20, 21 -> RussianAnswerFormat(numbers = inlineNumber.findAll(document.text())
            .map { it.groupValues[1].single() }.distinct().toList().takeIf { it.size >= 2 }.orEmpty())
        else -> RussianAnswerFormat()
    }
}

internal suspend fun answerControls(
    context: android.content.Context,
    problem: ProblemEntity,
    type: Int,
): RussianAnswerFormat {
    val format = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        russianAnswerFormat(type, problem.statementHtml)
    }
    when (type) {
        5 -> {
            val word = ParonymsRepository.load(context).firstOrNull {
                it.problem_id == problem.id && AnswerChecker.isCorrect(it.correct_word, problem.answer, problem.answerFormat)
            }?.wrong_word
            return format.copy(wrongWord = format.words.find { it.equals(word, ignoreCase = true) })
        }
        6 -> {
            val item = PleonasmsRepository.load(context).firstOrNull {
                it.problem_id == problem.id && AnswerChecker.isCorrect(it.extra_word, problem.answer, problem.answerFormat)
            }
            if (item != null) {
                val words = Regex("[А-Яа-яЁё]+(?:-[А-Яа-яЁё]+)*")
                    .findAll(item.sentence.lowercase()).map { it.value }.distinct().toList()
                return RussianAnswerFormat(words = words, removal = true)
            }
        }
        7 -> {
            val word = CollocationsRepository.load(context).firstOrNull {
                it.problem_id == problem.id && it.correct_answers.any { a ->
                    AnswerChecker.isCorrect(a, problem.answer, problem.answerFormat)
                }
            }?.wrong_word_in_phrase
            return format.copy(wrongWord = format.words.find { it.equals(word, ignoreCase = true) })
        }
    }
    return format
}


internal fun isRussianNumberSet(type: Int?, expected: String?): Boolean =
    type != null && (type in 2..4 || type in 9..21 || type in setOf(23, 24, 26)) &&
        !expected.isNullOrBlank() && expected.all { it in "0123456789 |;." }
