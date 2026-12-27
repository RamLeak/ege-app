package com.daniel.ege100.data

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant

/**
 * Phase 3 Stage A part Д — экспорт/импорт пользовательских данных.
 *
 * JSON-снэпшот всех Store'ов в одном файле. Что бэкапим:
 *   - UserProfile (имя, дата рождения, целевой балл, дата ЕГЭ)
 *   - AppSettings (тема, радар, уведомления)
 *   - TrainerProgress (Map<trainerId, snapshot>)
 *   - Favorites (Set<problemId>)
 *   - AccentErrors (Set<word>)
 *   - WordBlankErrors (Map<typeNumber, Set<masked>>)
 *
 * Чего НЕ бэкапим:
 *   - corpus.db (192 MB, поставляется с APK)
 *   - assets/ (формулы, картинки)
 *
 * Файл размером ~1-50 KB зависит от объёма прогресса. Отправляется через
 * Intent.ACTION_SEND с FileProvider.
 */
@Serializable
data class BackupSnapshot(
    val version: String,
    val exportedAt: String,
    val appVersion: String,
    val profile: UserProfile,
    val settings: AppSettings,
    val trainerProgress: Map<String, TrainerProgress>,
    val favorites: List<Long>,
    val accentErrors: List<String>,
    val wordBlankErrors: Map<Int, List<String>>,
    // Phase 3 Stage B: добавлены stats и streak (v1.1).
    val userStats: UserStatsSnapshot = UserStatsSnapshot(),
    val streak: StreakState = StreakState(),
    // Phase 3 Stage C: добавлен error_log и attempt_log (v1.2).
    val errorLog: List<ErrorLogRecord> = emptyList(),
    val attemptLog: List<AttemptLogRecord> = emptyList(),
    // Phase 3 Stage FINAL: mock_exam_results + install_date + guards (v1.3).
    // Старые бэкапы парсятся OK благодаря default-значениям + ignoreUnknownKeys.
    val mockExamResults: List<MockExamResultRecord> = emptyList(),
    val installDate: String? = null,
    val guardsState: GuardsState = GuardsState(),
    // Phase 4 Stage B3: aiSettings (БЕЗ API ключей — Convention #40).
    // aiResponseCache НЕ в бэкапе — можно восстановить запросами, не критично.
    val aiSettings: AiSettings = AiSettings(),
    // Phase 5 Stage E5: SRS-стейт (карточки + streak). Старые бэкапы v1.0-v1.8
    // парсятся OK благодаря default-значениям + ignoreUnknownKeys.
    val srsStreak: com.daniel.ege100.srs.SrsStreakState = com.daniel.ege100.srs.SrsStreakState(),
    val srsCards: List<com.daniel.ege100.srs.SrsCardRecord> = emptyList(),
    val problemDrafts: Map<Long, ProblemDraft> = emptyMap(),
) {
    companion object {
        // Phase 5 Stage E5 — v1.9. Добавлены поля srsStreak + srsCards.
        // Старые бэкапы v1.0-v1.8 парсятся OK (default + ignoreUnknownKeys).
        const val CURRENT_VERSION = "1.9"
        /** Версии, которые мы можем восстановить (forward-compat). */
        private val SUPPORTED_VERSIONS = setOf(
            "1.0", "1.1", "1.2", "1.3", "1.4", "1.5", "1.6", "1.7", "1.8", "1.9",
        )
        fun isSupported(version: String): Boolean = version in SUPPORTED_VERSIONS
    }
}

sealed class ImportResult {
    data class Success(val exportedAt: String) : ImportResult()
    data class Error(val message: String) : ImportResult()
}

object BackupRepository {
    private val importLock = Mutex()
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    suspend fun exportBackup(context: Context): String =
        withContext(Dispatchers.IO) {
            val userDb = UserDataDatabase.get(context)
            val errorLog = userDb.errorLogDao().getAllForExport().map(ErrorLogRecord::fromEntity)
            val attemptLog = userDb.attemptLogDao().getAllForExport().map(AttemptLogRecord::fromEntity)
            val mockResults = userDb.mockExamResultDao().getAll().map(MockExamResultRecord::fromEntity)
            val installDate = MockExamSchedule.peekInstallDate(context)?.toString()
            val guards = SafetyGuardsStore.snapshot(context)
            val aiSettings = AiSettingsStore.snapshot(context)
            // Phase 5 Stage E5 — SRS снепшоты.
            val srsStreak = com.daniel.ege100.srs.SrsStreakStore.snapshot(context)
            val srsCards = com.daniel.ege100.srs.SrsRepository.snapshot(context)
            val snapshot = BackupSnapshot(
                version = BackupSnapshot.CURRENT_VERSION,
                exportedAt = Instant.now().toString(),
                appVersion = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
                profile = UserProfileStore.snapshot(context),
                settings = AppSettingsStore.snapshot(context),
                trainerProgress = TrainerProgressStore.getAllProgress(context),
                favorites = FavoritesStore.snapshot(context).sorted().toList(),
                accentErrors = AccentErrorsStore.snapshot(context).sorted().toList(),
                wordBlankErrors = WordBlankErrorsStore.getAll(context)
                    .mapValues { it.value.sorted().toList() },
                userStats = UserStatsStore.snapshot(context),
                streak = StreakStore.snapshot(context),
                errorLog = errorLog,
                attemptLog = attemptLog,
                mockExamResults = mockResults,
                installDate = installDate,
                guardsState = guards,
                aiSettings = aiSettings,
                srsStreak = srsStreak,
                srsCards = srsCards,
                problemDrafts = ProblemDraftStore.snapshot(context),
            )
            json.encodeToString(BackupSnapshot.serializer(), snapshot)
        }

    /**
     * Парсит и валидирует JSON-бэкап. **Не применяет** изменения — это делает
     * `applyBackup` после подтверждения пользователем в bottom sheet.
     */
    suspend fun parseBackup(content: String): Result<BackupSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = json.decodeFromString(BackupSnapshot.serializer(), content)
            require(BackupSnapshot.isSupported(parsed.version)) {
                "Неподдерживаемая версия: ${parsed.version}"
            }
            parsed
        }
    }

    suspend fun applyBackup(context: Context, snapshot: BackupSnapshot): ImportResult =
        withContext(Dispatchers.IO) {
            importLock.withLock {
                try {
                    val mergedAttempts = mergeDatabaseProgress(context, snapshot)
                    ProblemDraftStore.merge(context, snapshot.problemDrafts)
                    if (UserProfileStore.snapshot(context) == UserProfile()) {
                        UserProfileStore.restore(context, snapshot.profile)
                    }
                    if (AppSettingsStore.snapshot(context) == AppSettings()) {
                        AppSettingsStore.restore(context, snapshot.settings)
                    }
                    TrainerProgressStore.restoreAll(context,
                        snapshot.trainerProgress + TrainerProgressStore.getAllProgress(context))
                    FavoritesStore.restore(context, FavoritesStore.snapshot(context) + snapshot.favorites)
                    AccentErrorsStore.restore(context, AccentErrorsStore.snapshot(context) + snapshot.accentErrors)
                    val errors = WordBlankErrorsStore.getAll(context)
                    WordBlankErrorsStore.restore(context, (errors.keys + snapshot.wordBlankErrors.keys)
                        .associateWith { errors[it].orEmpty() + snapshot.wordBlankErrors[it].orEmpty() })
                    UserStatsStore.restore(context, mergeStats(
                        UserStatsStore.snapshot(context), snapshot.userStats, mergedAttempts,
                    ))
                    val streak = StreakStore.snapshot(context)
                    val recent = if (snapshot.streak.lastActiveDate.orEmpty() > streak.lastActiveDate.orEmpty())
                        snapshot.streak else streak
                    StreakStore.restore(context, recent.copy(
                        maxStreak = maxOf(streak.maxStreak, snapshot.streak.maxStreak),
                        todaySolvedCount = if (recent.lastActiveDate == LocalDate.now().toString())
                            maxOf(streak.todaySolvedCount, snapshot.streak.todaySolvedCount) else 0,
                    ))
                    val srsStreak = com.daniel.ege100.srs.SrsStreakStore.snapshot(context)
                    val recentSrs = if (snapshot.srsStreak.lastReviewDate.orEmpty() > srsStreak.lastReviewDate.orEmpty())
                        snapshot.srsStreak else srsStreak
                    com.daniel.ege100.srs.SrsStreakStore.restore(context, recentSrs.copy(
                        maxStreak = maxOf(srsStreak.maxStreak, snapshot.srsStreak.maxStreak),
                    ))
                    if (MockExamSchedule.peekInstallDate(context) == null) {
                        snapshot.installDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                            ?.let { MockExamSchedule.restoreInstallDate(context, it) }
                    }
                    ImportResult.Success(snapshot.exportedAt)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ImportResult.Error(e.message ?: "Не удалось импортировать весь прогресс")
                }
            }
        }

    private suspend fun mergeDatabaseProgress(context: Context, snapshot: BackupSnapshot): Set<AttemptLogRecord> {
        val db = UserDataDatabase.get(context)
        return db.withTransaction {
            val attempts = db.attemptLogDao()
            val existing = attempts.getAllForExport().mapTo(hashSetOf(), AttemptLogRecord::fromEntity)
            val added = snapshot.attemptLog.distinct().filter { it !in existing }
            attempts.insertAll(added.map { it.toEntity() })

            val errors = db.errorLogDao()
            val knownErrors = errors.getAllForExport().mapTo(hashSetOf()) {
                ErrorLogRecord.fromEntity(it).copy(isResolved = false)
            }
            val combined = existing + added
            val lastSolved = combined.filter { it.isCorrect && it.problemId != null }
                .groupBy { it.problemId }.mapValues { (_, rows) -> rows.maxOf { it.timestamp } }
            snapshot.errorLog.forEach { row ->
                if (knownErrors.add(row.copy(isResolved = false))) {
                    val solvedLater = (lastSolved[row.problemId] ?: 0L) >= row.timestamp
                    errors.insert(row.copy(isResolved = row.isResolved || solvedLater).toEntity())
                }
            }
            // Existing and imported errors resolved by a later successful attempt stay resolved.
            lastSolved.forEach { (id, time) -> if (id != null) errors.markResolvedThrough(id, time) }
            val exams = db.mockExamResultDao()
            val knownExams = exams.getAll().mapTo(hashSetOf(), MockExamResultRecord::fromEntity)
            snapshot.mockExamResults.filter { it.total > 0 && it.scheduledDate.isNotBlank() }
                .forEach { if (knownExams.add(it)) exams.insert(it.toEntity()) }
            com.daniel.ege100.srs.SrsRepository.mergeBackup(context, snapshot.srsCards)
            combined
        }
    }

    /**
     * Phase 3 Stage A part Д6 + Stage B + Stage C + Stage FINAL — сброс прогресса.
     *
     * Удаляет: тренажёры, избранное, словарные ошибки, статистику попыток,
     * streak, error_log, attempt_log, mock_exam_results, guards.
     * Сохраняет: профиль, настройки, **install_date** (это техническая дата,
     * не пользовательская — расписание пробников считается от неё).
     */
    suspend fun resetProgress(context: Context) = withContext(Dispatchers.IO) {
        TrainerProgressStore.clearAll(context)
        FavoritesStore.clearAll(context)
        AccentErrorsStore.clearAll(context)
        WordBlankErrorsStore.clearAll(context)
        UserStatsStore.clearAll(context)
        ProblemDraftStore.clear(context)
        StreakStore.clearAll(context)
        SafetyGuardsStore.clearAll(context)
        val userDb = UserDataDatabase.get(context)
        userDb.errorLogDao().deleteAll()
        userDb.attemptLogDao().deleteAll()
        userDb.mockExamResultDao().deleteAll()
        userDb.aiResponseCacheDao().deleteAll()
        // Phase 4 B3: aiSettings и SecureKeyStore.
        // aiSettings reset до дефолтов (OpenRouter + deepseek free).
        AiSettingsStore.clearAll(context)
        // API ключи также сбрасываем — пользователь "сбрасывает прогресс",
        // ключи привязаны к нему, не к устройству на новом начале.
        SecureKeyStore(context).clearAll()
        // Phase 5 Stage E5 — SRS-карточки + streak.
        userDb.srsCardDao().deleteAll()
        com.daniel.ege100.srs.SrsStreakStore.reset(context)
    }
}


// Older backups may contain cumulative counters without a complete attempt log.
internal fun mergeStats(
    current: UserStatsSnapshot,
    imported: UserStatsSnapshot,
    attempts: Collection<AttemptLogRecord>,
): UserStatsSnapshot {
    fun <K> combine(a: Map<K, String>, b: Map<K, String>, rows: Map<K, List<AttemptLogRecord>>): Map<K, String> =
        (a.keys + b.keys + rows.keys).associateWith { key ->
            val total = maxOf(a[key]?.substringBefore(':')?.toIntOrNull() ?: 0,
                b[key]?.substringBefore(':')?.toIntOrNull() ?: 0, rows[key]?.size ?: 0)
            val correct = maxOf(a[key]?.substringAfter(':')?.toIntOrNull() ?: 0,
                b[key]?.substringAfter(':')?.toIntOrNull() ?: 0, rows[key]?.count { it.isCorrect } ?: 0)
            "$total:${correct.coerceIn(0, total.coerceAtLeast(0))}"
        }
    val bySubject = attempts.groupBy { it.subject }
    val types = (current.typeStats.keys + imported.typeStats.keys + bySubject.keys).associateWith { subject ->
        combine(current.typeStats[subject].orEmpty(), imported.typeStats[subject].orEmpty(),
            bySubject[subject].orEmpty().groupBy { it.typeNumber })
    }
    return UserStatsSnapshot(
        typeStats = types,
        subtypeStats = combine(current.subtypeStats, imported.subtypeStats,
            attempts.filter { it.subtypeId != null }.groupBy { it.subtypeId!! }),
        trainerWordsLearned = maxOf(current.trainerWordsLearned, imported.trainerWordsLearned),
        trainersCompleted = current.trainersCompleted + imported.trainersCompleted,
        quizWords = (current.quizWords + imported.quizWords).take(50).toSet(),
        quizLists = (current.quizLists.keys + imported.quizLists.keys).associateWith {
            (current.quizLists[it].orEmpty() + imported.quizLists[it].orEmpty()).take(50).toSet()
        },
        lastRussianProblem = current.lastRussianProblem ?: imported.lastRussianProblem,
    )
}
