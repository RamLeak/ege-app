package com.daniel.ege100.ui.quiz

import android.content.Context
import com.daniel.ege100.data.EgeDatabase
import com.daniel.ege100.data.RussianErrorBreakdown
import com.daniel.ege100.data.RussianPracticeSkill
import com.daniel.ege100.data.UserDataDatabase
import com.daniel.ege100.data.russianAnswerFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.random.Random

internal data class RussianPracticePlan(
    val problems: List<Long>,
    val title: String,
    val freshToday: Int,
    val freshCorrectToday: Int,
    val repeatsToday: Int,
    val scheduledSkill: RussianPracticeSkill?,
    val wordPracticeToday: Int,
)

internal suspend fun russianPracticePlan(context: Context, midnight: Long): RussianPracticePlan = withContext(Dispatchers.IO) {
    val user = UserDataDatabase.get(context)
    val attempts = user.attemptLogDao().russianPracticeHistory()
    val key = { attempt: com.daniel.ege100.data.QuizHistory ->
        attempt.problemId?.let { "problem:$it" } ?: attempt.source.removePrefix("retry:")
    }
    val first = attempts.distinctBy(key)
    val fresh = first.filter { it.time >= midnight }
    val repeats = attempts.filter { it.time >= midnight }.distinctBy(key).size - fresh.size
    val focused = attempts.filter { it.type in 13..21 && it.problemId != null }
    val latest = focused.asReversed().distinctBy { it.problemId }
    val today = focused.filter { it.time >= midnight }.mapTo(hashSetOf()) { it.problemId }
    val seen = attempts.mapNotNullTo(hashSetOf()) { it.problemId }
    val mistakes = latest.filter { !it.correct && it.problemId !in today }
    val catalog = EgeDatabase.get(context).catalogDao()
    val oldErrors = user.errorLogDao().getAllForExport().filter {
        it.timestamp < midnight && RussianErrorBreakdown.covers(it.problemId)
    }.distinctBy { it.problemId }
    val mostRecent = latest.associateBy { it.problemId }

    val scheduled = oldErrors.mapNotNull { mistake ->
        val recent = mostRecent[mistake.problemId]?.takeIf { it.correct &&
            it.time >= mistake.timestamp && it.time < midnight } ?: return@mapNotNull null
        val row = catalog.getProblem(mistake.problemId) ?: return@mapNotNull null
        val feedback = RussianErrorBreakdown.feedback(row.id, mistake.userAnswer, row.answer.orEmpty(),
            russianAnswerFormat(recent.type, row.statementHtml))
        RussianErrorBreakdown.missedSkills(row.id, feedback).firstOrNull { skill ->
            val sameRule = RussianErrorBreakdown.examples(skill)
            sameRule.any { it !in seen } && latest.none { it.problemId != row.id && it.problemId in sameRule &&
                it.correct && it.time > recent.time }
        }
    }.firstOrNull()
    val newSameRule = scheduled?.let(RussianErrorBreakdown::examples).orEmpty().firstOrNull { it !in seen }
    val firstByType = first.filter { it.type in 13..21 }.groupBy { it.type }
    val rotation = (midnight / 86_400_000).toInt().mod(9)
    val priorities = (13..21).sortedWith(compareByDescending<Int> { type ->
        val sample = firstByType[type].orEmpty().takeLast(20)
        (sample.count { !it.correct } + 1.0) / (sample.size + 2.0)
    }.thenBy { (it - 13 - rotation).mod(9) })
    val weak = mistakes.firstOrNull()?.type ?: priorities.first()
    val freshIds = (listOf(weak) + priorities).take(4).mapNotNull { type ->
        val eligible = catalog.getProblemIdsByTypeNumber("rus", type).filterNot { it in seen }
        eligible.randomOrNull(Random(midnight xor (type.toLong() shl 16) xor fresh.size.toLong()))
    }
    val review = mistakes.take(2).mapNotNull { it.problemId }
    RussianPracticePlan(
        (listOfNotNull(newSameRule) + review + freshIds).distinct().take(5),
        scheduled?.title ?: "Орфография и пунктуация · №$weak",
        fresh.size, fresh.count { it.correct }, repeats, scheduled,
        fresh.count { it.type == 4 || it.type == 9 },
    )
}
