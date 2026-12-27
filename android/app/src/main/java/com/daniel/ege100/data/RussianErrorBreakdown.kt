package com.daniel.ege100.data

internal enum class RussianPracticeSkill(val title: String) {
    NegationParticiple("НЕ с причастиями"),
    NegationGerund("НЕ с деепричастиями"),
    ShortParticiple("Н в кратких причастиях"),
    FullParticiple("НН в полных страдательных причастиях"),
    Introductory("Вводные слова и сочетания"),
}

internal data class RussianRuleExample(val position: Int, val skill: RussianPracticeSkill, val explanation: String)
internal data class RussianPositionFeedback(val position: Int, val omitted: Boolean, val explanation: String?)

internal object RussianErrorBreakdown {
    private val negativeParticiple = RussianPracticeSkill.NegationParticiple
    private val negativeGerund = RussianPracticeSkill.NegationGerund
    private val short = RussianPracticeSkill.ShortParticiple
    private val full = RussianPracticeSkill.FullParticiple
    private val intro = RussianPracticeSkill.Introductory
    private val verified = mapOf(
        6809L to listOf(
            RussianRuleExample(2, negativeGerund, "«Не двигаясь» пишется раздельно. Это деепричастие."),
            RussianRuleExample(3, negativeParticiple, "«Неосвещённая комната» пишется слитно. У причастия нет зависимого слова или противопоставления."),
            RussianRuleExample(4, negativeParticiple, "«Ещё не исследованная местность» пишется раздельно. При причастии есть зависимое слово «ещё»."),
        ),
        6811L to listOf(
            RussianRuleExample(2, negativeGerund, "«Не осознавая сути» пишется раздельно. Это деепричастие."),
        ),
        6812L to listOf(
            RussianRuleExample(4, negativeParticiple, "«Не скрытое облаками» пишется раздельно. «Облаками» зависит от причастия."),
        ),
        6813L to listOf(
            RussianRuleExample(1, negativeGerund, "«Не найдя поддержки» пишется раздельно. Это деепричастие."),
            RussianRuleExample(4, negativeParticiple, "«Не подключён» пишется раздельно. Это краткое причастие."),
        ),
        6814L to listOf(
            RussianRuleExample(2, negativeGerund, "«Не понимая» пишется раздельно. Это деепричастие."),
            RussianRuleExample(5, negativeParticiple, "«Незавершённые работы» пишется слитно. У причастия нет зависимых слов или противопоставления."),
        ),
        6979L to listOf(RussianRuleExample(3, short, "В кратком страдательном причастии «связано» пишется одна Н.")),
        6980L to listOf(
            RussianRuleExample(2, full, "«Пронизанный» — полное страдательное причастие прошедшего времени. Пишется НН."),
            RussianRuleExample(3, full, "«Сотканный» — полное страдательное причастие прошедшего времени. Пишется НН."),
            RussianRuleExample(4, full, "«Наполненный» — полное страдательное причастие прошедшего времени. Пишется НН."),
        ),
        6981L to listOf(
            RussianRuleExample(1, short, "В кратком страдательном причастии «оформлены» пишется одна Н."),
            RussianRuleExample(3, full, "«Украшенный» — полное страдательное причастие прошедшего времени. Пишется НН."),
        ),
        6982L to listOf(
            RussianRuleExample(2, full, "«Затенённые» — полное страдательное причастие прошедшего времени. Пишется НН."),
            RussianRuleExample(3, short, "В кратком страдательном причастии «наполнены» пишется одна Н."),
        ),
        6983L to listOf(
            RussianRuleExample(1, short, "В кратком страдательном причастии «устроены» пишется одна Н."),
            RussianRuleExample(2, short, "В кратком страдательном причастии «расписаны» пишется одна Н."),
        ),
        6984L to listOf(RussianRuleExample(1, short, "В кратком страдательном причастии «проявлены» пишется одна Н.")),
        7842L to listOf(
            RussianRuleExample(1, intro, "Перед вводным словом «видимо» нужна запятая."),
            RussianRuleExample(2, intro, "После вводного слова «видимо» нужна запятая."),
            RussianRuleExample(3, intro, "Перед вводным предложением «как считают лингвисты» нужна запятая."),
            RussianRuleExample(4, intro, "После вводного предложения «как считают лингвисты» нужна запятая."),
        ),
        7843L to listOf(
            RussianRuleExample(1, intro, "Перед вводным сочетанием «по мнению учёных» нужна запятая."),
            RussianRuleExample(2, intro, "После вводного сочетания «по мнению учёных» нужна запятая."),
            RussianRuleExample(3, intro, "Перед вводным сочетанием «на мой взгляд» нужна запятая."),
            RussianRuleExample(4, intro, "После вводного сочетания «на мой взгляд» нужна запятая."),
        ),
        7844L to listOf(
            RussianRuleExample(1, intro, "Перед вводным сочетанием «может быть» нужна запятая."),
            RussianRuleExample(2, intro, "После вводного сочетания «может быть» нужна запятая."),
            RussianRuleExample(3, intro, "Частица «именно» уточняет, о ком идёт речь, и здесь не обособляется."),
            RussianRuleExample(4, intro, "Частица «именно» уточняет, о ком идёт речь, и здесь не обособляется."),
        ),
        7845L to listOf(
            RussianRuleExample(1, intro, "Перед вводным словом «конечно» нужна запятая."),
            RussianRuleExample(2, intro, "После вводного слова «конечно» нужна запятая."),
            RussianRuleExample(3, intro, "Перед вводным сочетанием «по воспоминаниям современников» нужна запятая."),
            RussianRuleExample(4, intro, "После вводного сочетания «по воспоминаниям современников» нужна запятая."),
        ),
    )
    private val idsBySkill = verified.entries.flatMap { (id, entries) -> entries.map { it.skill to id } }
        .groupBy({ it.first }, { it.second }).mapValues { it.value.distinct() }

    fun covers(problemId: Long) = problemId in verified

    fun examples(skill: RussianPracticeSkill) = idsBySkill[skill].orEmpty()

    fun feedback(problemId: Long, given: String, expected: String, format: RussianAnswerFormat): List<RussianPositionFeedback> {
        if (format.matching.isNotEmpty()) return emptyList()
        val known = verified[problemId].orEmpty().associateBy { it.position }
        val allowed = format.extendedNumbers.ifEmpty { format.numbers.map(Char::digitToInt) }
        if (allowed.isEmpty() || given.isBlank()) return emptyList()
        val actual = parsePositions(given, allowed) ?: return emptyList()
        val correct = expected.split('|', ';').mapNotNull { parsePositions(it, allowed) }
            .minByOrNull { (it - actual).size + (actual - it).size } ?: return emptyList()
        return ((correct - actual) + (actual - correct)).sorted().map {
            RussianPositionFeedback(it, it in correct, known[it]?.explanation)
        }
    }

    fun missedSkills(problemId: Long, feedback: List<RussianPositionFeedback>): Set<RussianPracticeSkill> =
        verified[problemId].orEmpty().filter { item -> feedback.any { it.position == item.position } }
            .mapTo(mutableSetOf()) { it.skill }
}
