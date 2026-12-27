package com.daniel.ege100.data

import android.content.Context
import kotlin.math.roundToInt

object FipiScoreTable {
    const val mathMaxRaw = 32

    private val mathTable = listOf(
        0 to 0, 1 to 5, 2 to 9, 3 to 14, 4 to 18, 5 to 23,
        6 to 27, 7 to 33, 8 to 39, 9 to 45, 10 to 50,
        11 to 56, 12 to 62, 13 to 68, 14 to 70, 15 to 72,
        16 to 74, 17 to 76, 18 to 78, 19 to 80, 20 to 82,
        21 to 84, 22 to 86, 23 to 88, 24 to 90, 25 to 92,
        26 to 94, 27 to 96, 28 to 97, 29 to 98, 30 to 99,
        31 to 100, 32 to 100,
    )

    fun mathTestScore(raw: Int): Int {
        val capped = raw.coerceAtLeast(0)
        // Находим максимальный ключ <= capped.
        var result = 0
        for ((r, t) in mathTable) {
            if (r <= capped) result = t else break
        }
        return result
    }

}

data class PredictorResult(
    val testScore: Int,
    val rawScore: Int,
    val maxRaw: Int,
    val confidence: Float,  // 0..1 — средний coverage
    val weakestTypes: List<TypeAccuracy>,
    val completedMocks: Int = 0,
)

object ScorePredictor {
    private fun mathWeight(typeNumber: Int): Int = when (typeNumber) {
        in 1..12 -> 1
        in 13..15 -> 2
        in 16..17 -> 3
        in 18..19 -> 4
        else -> 1
    }

    suspend fun predictRus(context: Context): PredictorResult {
        val max = RussianExamScoring.partOneMax
        val scores = UserDataDatabase.get(context).mockExamResultDao().getRecentRussianScores(max)
        return PredictorResult(
            testScore = 0,
            rawScore = if (scores.isEmpty()) 0 else scores.average().roundToInt(),
            maxRaw = max,
            confidence = scores.size / 3f,
            weakestTypes = emptyList(),
            completedMocks = scores.size,
        )
    }

    suspend fun predictMath(context: Context): PredictorResult {
        val typeStats = UserStatsStore.getTypeStats(context, "math", 19)

        var expectedRaw = 0.0
        var totalCoverage = 0f
        for (stat in typeStats) {
            val weight = mathWeight(stat.typeNumber)
            val coverage = (stat.attempts.toFloat() / 15f).coerceIn(0f, 1f)

            // Базовая оценка «процента» = функция от accuracy.
            val basePercent = when {
                stat.attempts == 0 -> 0.30  // pessimistic при отсутствии данных
                stat.accuracy >= 0.7f -> 0.85
                stat.accuracy >= 0.5f -> 0.55
                stat.accuracy >= 0.3f -> 0.30
                else -> 0.10
            }

            // При низком coverage смешиваем с pessimistic 30%.
            val mixedPercent = basePercent * coverage + 0.30 * (1 - coverage)
            expectedRaw += weight * mixedPercent
            totalCoverage += coverage
        }

        val avgCoverage = (totalCoverage / 19).coerceIn(0f, 1f)
        val rawInt = expectedRaw.toInt().coerceIn(0, FipiScoreTable.mathMaxRaw)
        val testScore = FipiScoreTable.mathTestScore(rawInt)

        val weakest = typeStats
            .filter { it.attempts >= 5 }
            .sortedBy { it.accuracy }
            .take(3)

        return PredictorResult(
            testScore = testScore,
            rawScore = rawInt,
            maxRaw = FipiScoreTable.mathMaxRaw,
            confidence = avgCoverage,
            weakestTypes = weakest,
        )
    }
}
