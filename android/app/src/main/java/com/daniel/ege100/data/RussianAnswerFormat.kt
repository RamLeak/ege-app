package com.daniel.ege100.data

import org.jsoup.Jsoup

internal data class RussianAnswerFormat(
    val numbers: List<Char> = emptyList(),
    val matching: List<Char> = emptyList(),
    val words: List<String> = emptyList(),
    val wrongWord: String? = null,
    val removal: Boolean = false,
    val extendedNumbers: List<Int> = emptyList(),
) {
    val hasNumbers get() = numbers.isNotEmpty() || extendedNumbers.isNotEmpty()
}

private val numberedParagraph = Regex("^\\s*\\(?([1-9З])\\s*[.)]\\s*")
internal val numberedSentence =
    Regex("(?<![\\p{L}\\d])(?:\\(([1-9З])\\)|([1-9З])[.)](?:[\\s\\u00a0\\u202f]+|(?=\\p{Lu})))")
internal val positionMarker = Regex("(?<!\\d)\\(?([1-9][0-9]?|З)[\\s\\u00a0\\u202f]*\\)")
private val matchingLabel = Regex("^\\s*([АБВГДAB])\\s*[.)]")
internal val rowChoiceTypes = setOf(2, 3, 4, 9, 10, 11, 12, 13, 14, 16, 21, 23, 24)
internal val positionChoiceTypes = setOf(15, 17, 18, 19, 20)
private val capitalWord = Regex("[А-ЯЁ]{2,}(?:-[А-ЯЁ]+)*")
private val sentenceWord = Regex("[А-Яа-яЁё]+(?:-[А-Яа-яЁё]+)*")
private val interactiveTypes = rowChoiceTypes + positionChoiceTypes + setOf(5, 6, 7, 8, 22, 26)
private val sentenceRange = Regex("(?:среди|прочитайте) (?:предложений|предложения) (\\d{1,3}) *[–—−-] *(\\d{1,3})")

private fun Char.numberLabel(): Char = if (this == 'З') '3' else this

internal fun MatchResult.positionNumber(): Int = groupValues[1].replace('З', '3').toInt()

internal fun MatchResult.sentenceNumber(): Char =
    groupValues[1].ifEmpty { groupValues[2] }.single().numberLabel()

internal fun rowNumber(text: String): Char? =
    numberedParagraph.find(text)?.groupValues?.get(1)?.single()?.numberLabel()

internal fun matchingRowLabel(text: String): Char? =
    matchingLabel.find(text)?.groupValues?.get(1)?.single()?.let {
        when (it) {
            'A' -> 'А'
            'B' -> 'В'
            else -> it
        }
    }

internal fun russianAnswerFormat(type: Int, html: String): RussianAnswerFormat {
    if (type !in interactiveTypes) return RussianAnswerFormat()
    val document = Jsoup.parseBodyFragment(html.replace("\u00ad", ""))
    val paragraphs = document.select("p, li").map { it.text().trim() }.filter { it.isNotBlank() }
    if (type == 26 || type == 23 && document.text().contains("Укажите номер предложения", ignoreCase = true)) {
        val bounds = sentenceRange.find(document.text().lowercase().replace('\u202f', ' '))
        if (bounds != null) {
            val (from, to) = bounds.destructured
            val positions = (from.toInt()..to.toInt()).toList()
            if (positions.isNotEmpty() && positions.size <= 40) return RussianAnswerFormat(extendedNumbers = positions)
        }
    }
    return when (type) {
        5, 7 -> RussianAnswerFormat(words = paragraphs.drop(1)
            .flatMap { capitalWord.findAll(it).map { match -> match.value }.toList() }
            .distinct().takeIf { it.size >= 2 }.orEmpty())
        6 -> {
            val instruction = paragraphs.firstOrNull().orEmpty().lowercase()
            val active = "слово" in instruction && ("исключив" in instruction || "заменив" in instruction)
            val sentence = paragraphs.drop(1).singleOrNull().orEmpty()
            val words = if (active) sentenceWord.findAll(sentence.lowercase()).map { it.value }.distinct().toList()
                else emptyList()
            RussianAnswerFormat(words = words, removal = "исключив" in instruction)
        }
        8, 22 -> {
            val groups = document.select(".col_content").filter { group ->
                group.parents().none { it.hasClass("col_content") }
            }
            val left = groups.getOrNull(0)?.select("p")?.mapNotNull { matchingRowLabel(it.text()) }.orEmpty()
            val right = groups.getOrNull(1)?.select("p")?.mapNotNull { rowNumber(it.text()) }.orEmpty()
            if (left == "АБВГД".toList() && right.size >= 5 && right == right.distinct()) {
                RussianAnswerFormat(numbers = right, matching = left)
            } else RussianAnswerFormat()
        }
        in rowChoiceTypes -> {
            val rows = if (type == 21) {
                paragraphs.flatMap { numberedSentence.findAll(it).map(MatchResult::sentenceNumber).toList() }
            } else paragraphs.mapNotNull(::rowNumber)
            RussianAnswerFormat(numbers = rows.distinct().sorted().takeIf { it.size >= 2 }.orEmpty())
        }
        in positionChoiceTypes -> {
            val positions = positionMarker.findAll(document.text()).map(MatchResult::positionNumber)
                .distinct().sorted().toList()
            if (positions.any { it > 9 }) RussianAnswerFormat(extendedNumbers = positions)
            else RussianAnswerFormat(numbers = positions.map { it.digitToChar() })
        }
        else -> RussianAnswerFormat()
    }
}

internal fun toggleAnswerNumber(answer: String, options: List<Char>, number: Char): String {
    val selected = answer.filter { it in options }.toSet().toMutableSet()
    if (!selected.add(number)) selected.remove(number)
    return options.filter { it in selected }.joinToString("")
}

internal fun assignMatch(matches: String, count: Int, index: Int, number: Char): String {
    val slots = matches.padEnd(count, '_').toCharArray()
    for (slot in 0 until count) {
        if (slots[slot] == number) slots[slot] = '_'
    }
    slots[index] = number
    return slots.concatToString()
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
                val words = sentenceWord.findAll(item.sentence.lowercase()).map { it.value }.distinct().toList()
                return format.copy(words = words, removal = true)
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
