package com.daniel.ege100.ui.quiz

import com.daniel.ege100.data.QuizHistory
import kotlin.random.Random

// Explicit sets avoid matching lookalikes such as гористый and горевать.
internal val spellingTopics = linkedMapOf(
    "Словарные слова" to """
        абажур абитуриент авангард авантюра адвокат академия акварельный аккумулятор
        алюминий амплитуда аннотация анонимный апелляция аплодировать аромат аукцион
        багровый багряный балалайка балерина балкон банкрот барельеф бахрома берлога
        бижутерия биссектриса блокада блондин бордовый брошюра бюллетень вакцина
        велосипед вентилятор вермишель вестибюль винегрет вокзал габариты галерея
        гармония гарнизон гигиена гипотеза гирлянда гримаса делегация деликатес
    """,
    "Раст / ращ / рос" to """
        возраст возрастание возрастной доросли заросли отраслевой отрасль
        подростковый поросль прирастание произрастают выращивать наращение растительность ростовщик росток росточек
    """,
    "Лаг / лож" to """
        безотлагательный благорасположение излагать отложить полагаться предлагать
        предложение предполагать предрасположить располагаться расположение слагаемое
    """,
    "Кас / кос" to "касательная касаться неприкасаемый неприкосновенность соприкасаться соприкоснувшись",
    "Гар / гор" to "возгорание горелый загоравший загорелый изгарь погорельцы пригорать пригоревший пригорелый разгорелся",
    "Скак / скоч" to "вскочить выскочить перескочить подскочить прискакал скакать скачок",
    "Бер / бир" to "пробираться собираться заберу соберу выберешь забирать выбирать",
    "Дер / дир" to "задирать обдирать придерёшься сдирать выдерет выдирать",
    "Тер / тир" to "вытереть вытирать протереть растереть стирать",
    "Стел / стил" to "застелить расстелить расстилать расстилающийся застилать выстелить",
    "Блест / блист" to "блеснувшее блеснуть блестеть блестящий блистательный заблиставший отблиставший",
).mapValues { (_, text) -> text.trim().split(Regex("\\s+")).toSet() }

internal data class QuizWord(
    val word: String,
    val topic: String,
    val category: String,
    val prompt: String,
    val correct: String,
    val options: List<String>,
) {
    val type get() = if (category == "t9") 9 else 4
    val key get() = "rus_quiz:$type:$word"
    val solution get() = if (type == 4) correct else word
    fun display(choice: String) = if (type == 4) choice else prompt.replace("..", choice)
}

internal fun stressOptions(word: String): List<String> =
    word.indices.filter { word[it] in "аоуыэиеёюя" }.map { i ->
        word.replace('ё', 'е').replaceRange(i, i + 1, word[i].uppercase())
    }

internal const val DAILY_GOAL = 10

internal data class DailyPlan(val done: Int = 0, val stressTarget: Int = 6) {
    val remaining get() = (DAILY_GOAL - done).coerceAtLeast(0)
}

internal fun plan(history: List<QuizHistory>, midnight: Long): DailyPlan {
    // Fix today's proportions using previous days only. Two virtual attempts smooth small samples.
    fun errorRate(type: Int): Double {
        val past = history.filter { it.type == type && it.time < midnight }
        return (past.count { !it.correct } + 1.0) / (past.size + 2.0)
    }
    val delta = errorRate(4) - errorRate(9)
    val stress = when {
        delta > 0.1 -> 7
        delta < -0.1 -> 3
        else -> 6
    }
    return DailyPlan(history.count { it.time >= midnight }, stress)
}

internal fun dailyWords(
    bank: List<QuizWord>, history: List<QuizHistory>, midnight: Long,
    mistakes: Set<String>, random: Random = Random.Default,
): List<QuizWord> {
    val target = plan(history, midnight)
    val today = history.filter { it.time >= midnight }
    val latest = history.groupBy { it.source }.mapValues { (_, attempts) -> attempts.maxBy { it.time } }
    val pool = bank.filter { (latest[it.key]?.time ?: Long.MIN_VALUE) < midnight }
    fun priority(q: QuizWord): Int = when (latest[q.key]?.correct) {
        false -> 0
        null -> if (q.key in mistakes) 0 else 1
        true -> 2
    }
    val ranked = pool.shuffled(random).sortedBy(::priority)
    val n = (target.stressTarget - today.count { it.type == 4 }).coerceIn(0, target.remaining)
    val chosen = ranked.filter { it.type == 4 }.take(n) +
        ranked.filter { it.type == 9 }.take(target.remaining - n)
    return (chosen + ranked).distinctBy { it.key }.take(target.remaining).shuffled(random).sortedBy(::priority)
}

internal fun schoolGrade(right: Int, total: Int): Int {
    require(total > 0 && right in 0..total)
    return when (100 * right / total) {
        in 90..100 -> 5
        in 70..89 -> 4
        in 50..69 -> 3
        else -> 2
    }
}

// Give each chosen topic a turn before drawing a second question from it.
internal fun sampleTopics(pool: List<QuizWord>, limit: Int, random: Random = Random.Default): List<QuizWord> {
    val groups = pool.shuffled(random).groupBy { it.topic }.values
    val result = mutableListOf<QuizWord>()
    var index = 0
    while (result.size < minOf(limit, pool.size)) {
        result += groups.mapNotNull { it.getOrNull(index) }.shuffled(random)
        index++
    }
    return result.take(limit).shuffled(random)
}

// Short reminders for the selected school exercises, revealed only after checking.
internal val QuizWord.reminder: String?
    get() = when (topic) {
        "Словарные слова" -> "Запомни написание с «$correct» — $word."
        "Раст / ращ / рос" -> when (word) {
            "росток", "росточек", "ростовщик", "отрасль", "отраслевой" ->
                "Исключение. Запомни написание — $word."
            else -> "В безударном корне перед ст и щ пишем а, перед с без т — о."
        }
        "Лаг / лож" -> "Перед г пишем а, перед ж — о. Сравни «предлагать» и «предложить»."
        "Кас / кос" -> "Если после корня стоит суффикс -а-, пишем кас, иначе — кос."
        "Гар / гор" -> if (word == "изгарь") "И́згарь — исключение. Без ударения пишем а."
            else "В значении горения без ударения обычно пишем гор, под ударением — гар."
        "Скак / скоч" -> if (word == "скачок") "Скачок — исключение. Перед ч пишем а."
            else "В этих словах перед к пишем а, перед ч — о."
        "Бер / бир", "Дер / дир", "Тер / тир", "Стел / стил", "Блест / блист" ->
            "После корня есть суффикс -а- — пишем и. Если его нет, пишем е."
        else -> null
    }
