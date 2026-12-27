package com.daniel.ege100.data

/**
 * Phase 4 Stage P4-C part А (Convention #48) — корректность ответов.
 *
 * Реальные форматы в corpus.db (по результатам SELECT 200):
 *  - `number`     — `"14"`, `"0,5"`, `"-1,5"`, `"59321"`.
 *  - `string`     — `"красящими"`, `"если"`.
 *  - `alternatives` — `"красивая|красива"`, `"235|253|325|352|523|532"`.
 *    Разделитель `|` (точкой с запятой в БД не встречается — но
 *    добавляю `;` defensively на случай если sdamgia добавит).
 *  - `multipart`  — пробельные группы (`"16 27"`, `"12345678."`).
 *  - `null`        — обращаемся как со `string`.
 *
 * До Convention #48 `matchesAnswer` / `matches` в ProblemDetailScreen
 * и MockExamRunnerScreen раскалывали `alternatives` по **пробелу** —
 * `красивая|красива` не дробился на варианты, и пользователь не мог
 * ответить ни «красивая», ни «красива». Это критический баг.
 *
 * Последовательности номеров проверяются явно с учётом правил задания.
 */
object AnswerChecker {
    private val numberedAnswer = Regex("[0-9](?:[ ,;]*[0-9])*")

    /**
     * Возвращает true если ответ пользователя считается верным.
     *
     * @param userAnswer Что ввёл пользователь (любой регистр, пробелы).
     * @param correctAnswer Ответ из БД (`problems.answer`).
     * @param answerFormat `problems.answer_format` — number / string /
     *                    alternatives / multipart / null.
     */
    fun isCorrect(
        userAnswer: String,
        correctAnswer: String?,
        answerFormat: String?,
        orderedDigits: Boolean = false,
        numberedChoices: Boolean = false,
    ): Boolean {
        // Phase 4 Stage P4-C2 part Г (Convention #55) — defensive guards.
        // Сигнатура расширена до `String?` — некоторые вызывающие места
        // могут когда-нибудь передать null (Kotlin не помешает если
        // другая ветка кода в будущем уберёт `.orEmpty()`). Кроме того
        // оборачиваем всю логику в try/catch с fallback на простое
        // case-insensitive equals — это даёт хоть какое-то поведение
        // при неожиданном вводе вместо краша приложения.
        if (correctAnswer.isNullOrBlank()) return false
        if (userAnswer.isBlank()) return false
        return try {
            checkImpl(userAnswer, correctAnswer, answerFormat, orderedDigits, numberedChoices)
        } catch (e: Throwable) {
            android.util.Log.e(
                "AnswerChecker",
                "isCorrect crash for user='${userAnswer.take(50)}' correct='${correctAnswer.take(50)}'",
                e,
            )
            userAnswer.trim().equals(correctAnswer.trim(), ignoreCase = true)
        }
    }

    private fun checkImpl(
        userAnswer: String, correctAnswer: String, answerFormat: String?, orderedDigits: Boolean, numberedChoices: Boolean,
    ): Boolean {
        if (numberedChoices || orderedDigits) {
            val answer = userAnswer.trim().trimEnd('.')
            if (!numberedAnswer.matches(answer)) return false
            val digits = answer.filter { it in '0'..'9' }
            return splitVariants(correctAnswer).any { variant ->
                val key = variant.trimEnd('.')
                if (!numberedAnswer.matches(key)) return@any false
                val expected = key.filter { it in '0'..'9' }
                if (orderedDigits) digits == expected
                else digits.toList().sorted() == expected.toList().sorted()
            }
        }
        val nt = normalize(userAnswer)
        if (nt.isEmpty()) return false
        val variants = splitVariants(correctAnswer).map { normalize(it) }.filter { it.isNotEmpty() }
        if (variants.isEmpty()) return false

        // Прямое совпадение с любым вариантом — самый частый кейс.
        if (variants.any { it == nt }) return true

        // multipart: «12345678.» / «16 27» — токены без учёта порядка.
        if (answerFormat == "multipart") {
            val userTokens = nt.split(' ').filter { it.isNotEmpty() }.toSet()
            if (variants.any { it.split(' ').filter { t -> t.isNotEmpty() }.toSet() == userTokens }) {
                return true
            }
        }

        // Fallback: чисто цифровой ответ — допускаем перестановку.
        // Покрывает случай если БД не перечислила все варианты.
        if (answerFormat != "number" && nt.all { it.isDigit() }) {
            val ntSorted = nt.toCharArray().sortedArray().concatToString()
            if (variants.any { v -> v.all { it.isDigit() } && v.toCharArray().sortedArray().concatToString() == ntSorted }) {
                return true
            }
        }

        return false
    }

    /**
     * Подсказка под полем ввода: есть ли у задачи несколько правильных
     * вариантов или это multipart-ответ (несколько чисел/слов).
     */
    fun hasMultipleVariants(correctAnswer: String?, answerFormat: String?): Boolean {
        if (correctAnswer.isNullOrBlank()) return false
        if (correctAnswer.contains('|') || correctAnswer.contains(';')) return true
        if (answerFormat == "alternatives" || answerFormat == "multipart") return true
        return false
    }

    private fun normalize(s: String): String =
        s.trim()
            .lowercase()
            .replace(',', '.')
            .replace(Regex("\\s+"), " ")
            // Точка в конце ответа sdamgia — иногда есть, иногда нет (#18 «12345678.»).
            // Снимаем чтобы «12345678» и «12345678.» считались одинаковыми.
            .trimEnd('.')

    private fun splitVariants(answer: String): List<String> =
        answer.split('|', ';').map { it.trim() }
}
