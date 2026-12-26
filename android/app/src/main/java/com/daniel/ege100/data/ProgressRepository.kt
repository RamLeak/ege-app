package com.daniel.ege100.data

import android.content.Context

/** A correct attempt completes the problem. Subsequent practice can still be recorded. */
object ProgressRepository {

    data class TypeProgress(
        val typeId: Long,
        val typeNumber: Int,
        val total: Int,
        val solved: Int,
    ) {
        val ratio: Float = if (total > 0) solved.toFloat() / total else 0f
        val isMastered: Boolean = total > 0 && solved == total
    }

    data class SubtypeProgress(
        val subtypeId: Long,
        val total: Int,
        val solved: Int,
    ) {
        val ratio: Float = if (total > 0) solved.toFloat() / total else 0f
        val isMastered: Boolean = total > 0 && solved == total
    }

    /**
     * Прогресс по всем не-supplementary типам предмета. Возвращает map
     * typeId → progress, чтобы UI быстро искал.
     */
    suspend fun getTypeProgress(context: Context, subjectId: Long): Map<Long, TypeProgress> {
        val catalogDao = EgeDatabase.get(context).catalogDao()
        val solvedIds = UserDataDatabase.get(context).attemptLogDao().getSolvedIds().toHashSet()
        val types = catalogDao.getTypesBySubject(subjectId)
        val result = mutableMapOf<Long, TypeProgress>()
        for (t in types) {
            val ids = catalogDao.getProblemIdsByType(t.id)
            val solved = ids.count { it in solvedIds }
            result[t.id] = TypeProgress(
                typeId = t.id,
                typeNumber = t.number,
                total = t.problemCount,
                solved = solved,
            )
        }
        return result
    }

    /** Прогресс по всем подвидам типа. */
    suspend fun getSubtypeProgress(context: Context, typeId: Long): Map<Long, SubtypeProgress> {
        val catalogDao = EgeDatabase.get(context).catalogDao()
        val solvedIds = UserDataDatabase.get(context).attemptLogDao().getSolvedIds().toHashSet()
        val subtypes = catalogDao.getSubtypesByType(typeId)
        val result = mutableMapOf<Long, SubtypeProgress>()
        for (st in subtypes) {
            val ids = catalogDao.getProblemIdsBySubtype(st.id)
            val solved = ids.count { it in solvedIds }
            result[st.id] = SubtypeProgress(
                subtypeId = st.id,
                total = st.problemCount,
                solved = solved,
            )
        }
        return result
    }

    /**
     * Phase 4 Stage P4-D2 part В (Convention #66) — typesCovered по
     * новой метрике: тип «освоен» только если ВСЕ задачи решены правильно.
     *
     * Возвращает количество типов где `total > 0 && solved == total`.
     * Суммируется по обоим предметам (math + rus).
     */
    suspend fun computeTypesCoveredFull(context: Context): Int {
        val catalogDao = EgeDatabase.get(context).catalogDao()
        val mathSubject = catalogDao.getSubjectBySlug("mathb")?.id
        val rusSubject = catalogDao.getSubjectBySlug("rus")?.id
        var count = 0
        if (mathSubject != null) {
            count += getTypeProgress(context, mathSubject).values.count { it.isMastered }
        }
        if (rusSubject != null) {
            count += getTypeProgress(context, rusSubject).values.count { it.isMastered }
        }
        return count
    }
}
