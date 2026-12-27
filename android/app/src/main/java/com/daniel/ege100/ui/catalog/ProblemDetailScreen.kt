package com.daniel.ege100.ui.catalog

import android.app.Application
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.daniel.ege100.ui.common.SmoothLazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daniel.ege100.data.ProblemDraft
import com.daniel.ege100.data.ProblemDraftStore
import com.daniel.ege100.data.LetterReview
import com.daniel.ege100.data.review
import com.daniel.ege100.data.isRussianNumberSet
import com.daniel.ege100.data.toggleAnswerNumber
import com.daniel.ege100.data.AnswerChecker
import com.daniel.ege100.data.RussianErrorBreakdown
import com.daniel.ege100.data.restoreRule
import com.daniel.ege100.data.RussianPositionFeedback
import com.daniel.ege100.data.AttemptLogEntity
import com.daniel.ege100.data.CatalogDao
import com.daniel.ege100.data.EgeDatabase
import com.daniel.ege100.data.ErrorLogEntity
import com.daniel.ege100.data.FavoritesStore
import com.daniel.ege100.data.ProblemEntity
import com.daniel.ege100.data.ProblemSubtypeEntity
import com.daniel.ege100.data.ProblemTypeEntity
import com.daniel.ege100.data.RuleEntry
import com.daniel.ege100.data.RulesRepository
import com.daniel.ege100.data.SolutionEntity
import com.daniel.ege100.data.StreakStore
import com.daniel.ege100.data.SubjectEntity
import com.daniel.ege100.data.UserDataDatabase
import com.daniel.ege100.data.UserStatsStore
import com.daniel.ege100.ui.common.AppleCard
import com.daniel.ege100.ui.common.IosTextField
import com.daniel.ege100.ui.common.LargeTitleBar
import com.daniel.ege100.ui.common.PrimaryButton
import com.daniel.ege100.ui.common.RuleBottomSheet
import com.daniel.ege100.ui.common.SecondaryButton
import com.daniel.ege100.ui.common.TertiaryButton
import com.daniel.ege100.ui.html.HtmlRenderer
import com.daniel.ege100.ui.theme.Bg
import com.daniel.ege100.ui.theme.BgElevated
import com.daniel.ege100.ui.theme.Label
import com.daniel.ege100.ui.theme.LabelSecondary
import com.daniel.ege100.ui.theme.LabelTertiary
import com.daniel.ege100.ui.theme.SeparatorHairline
import com.daniel.ege100.ui.theme.SystemBlue
import com.daniel.ege100.ui.theme.SystemGreen
import com.daniel.ege100.ui.theme.SystemGreenTint
import com.daniel.ege100.ui.theme.SystemRed
import com.daniel.ege100.ui.theme.SystemRedTint
import androidx.room.withTransaction
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ---------------------- модель + ViewModel ----------------------

sealed class CheckResult {
    data object Idle : CheckResult()
    data object Correct : CheckResult()
    data class Wrong(val expected: String) : CheckResult()
    data object SkippedEmpty : CheckResult()
}

internal data class ProblemUiState(
    val loading: Boolean = true,
    val problem: ProblemEntity? = null,
    val solution: SolutionEntity? = null,
    val type: ProblemTypeEntity? = null,
    val subtype: ProblemSubtypeEntity? = null,
    val subject: SubjectEntity? = null,
    val position: Int = 0,
    val total: Int = 0,
    val hasPrev: Boolean = false,
    val hasNext: Boolean = false,
    val userAnswer: String = "",
    val checkResult: CheckResult = CheckResult.Idle,
    val isSolutionExpanded: Boolean = false,
    val rule: RuleEntry? = null,
    /** Phase 3 Stage C — был открыт из «Ошибки → Перерешать». */
    val fromErrors: Boolean = false,
    /** Phase 3 Stage C — timestamp когда задача стала видимой пользователю (для durationMs). */
    val openedAtMs: Long = 0L,
    val letterTask: com.daniel.ege100.data.LetterTask? = null,
    val answerControls: com.daniel.ege100.data.RussianAnswerFormat = com.daniel.ege100.data.RussianAnswerFormat(),
    val letters: Map<String, String> = emptyMap(),
    val showCorrectLetters: Boolean = false,
    val solved: Boolean = false,
    val selectedWord: String? = null,
    val matches: String = "",
    val letterReview: LetterReview? = null,
    val hasNextUnsolved: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val passage: com.daniel.ege100.data.RussianPassage? = null,
    val essayChecks: Set<Int> = emptySet(),
    val positionFeedback: List<RussianPositionFeedback> = emptyList(),
)

internal class ProblemDetailViewModel(app: Application) : AndroidViewModel(app) {
    private val dao: CatalogDao = EgeDatabase.get(app).catalogDao()
    private val userDb = UserDataDatabase.get(app)
    private val errorLogDao = userDb.errorLogDao()
    private val attemptLogDao = userDb.attemptLogDao()
    private val _state = MutableStateFlow(ProblemUiState())
    val state: StateFlow<ProblemUiState> = _state.asStateFlow()

    private var initialProblemId: Long = -1
    private var typeId: Long = -1
    private var subtypeId: Long? = null
    private var fromErrors: Boolean = false
    private var loadJob: kotlinx.coroutines.Job? = null
    private var ids: List<Long> = emptyList()
    private var solvedIds: Set<Long> = emptySet()
    private var unsolvedOnly: Boolean = false

    fun start(problemId: Long, typeId: Long, subtypeId: Long?, fromErrors: Boolean = false,
        unsolvedOnly: Boolean = false,
    ) {
        if (this.initialProblemId == problemId &&
            this.typeId == typeId &&
            this.subtypeId == subtypeId &&
            this.fromErrors == fromErrors && this.unsolvedOnly == unsolvedOnly &&
            _state.value.problem != null
        ) return
        this.initialProblemId = problemId
        this.typeId = typeId
        this.subtypeId = subtypeId
        this.fromErrors = fromErrors
        this.unsolvedOnly = unsolvedOnly
        ids = emptyList()
        solvedIds = emptySet()
        loadProblem(problemId)
    }

    private fun loadProblem(problemId: Long) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val previous = _state.value
            _state.value = previous.copy(loading = true)
            val problem = dao.getProblem(problemId) ?: run {
                _state.value = ProblemUiState(loading = false)
                return@launch
            }
            val type = previous.type?.takeIf { it.id == problem.typeId } ?: dao.getType(problem.typeId)
            val sid = subtypeId
            val subtype = sid?.let { id -> previous.subtype?.takeIf { it.id == id } ?: dao.getSubtype(id) }
            val subject = previous.subject?.takeIf { it.id == problem.subjectId } ?: dao.getSubject(problem.subjectId)
            if (ids.isEmpty() && !fromErrors) {
                ids = (if (sid == null) dao.getProblemIdsByType(typeId) else dao.getProblemIdsBySubtype(sid)).sorted()
                solvedIds = attemptLogDao.getSolvedIds().toHashSet()
            }
            val position = ids.binarySearch(problemId).takeIf { it >= 0 }
            val visibleIds = if (unsolvedOnly) ids.filter { it == problem.id || it !in solvedIds } else ids
            val index = visibleIds.binarySearch(problem.id)
            val solved = if (fromErrors) attemptLogDao.wasSolved(problem.id) else problem.id in solvedIds
            val draft = if (subject?.slug == "rus") ProblemDraftStore.get(getApplication(), problem.id) else null
            val letterTask = if (subject?.slug == "rus" && type?.number in 9..12)
                com.daniel.ege100.data.ProblemLetterGaps.find(getApplication(), problem, type!!.number)
                else null
            val answerControls = if (subject?.slug == "rus" && type != null) {
                if (letterTask != null) {
                    com.daniel.ege100.data.RussianAnswerFormat(numbers = letterTask.rows.map { it.number.digitToChar() })
                } else com.daniel.ege100.data.answerControls(getApplication(), problem, type.number)
            } else com.daniel.ege100.data.RussianAnswerFormat()
            val rule = if (type != null && subject != null) {
                RulesRepository.getRule(getApplication(), subject.slug, type.number)
            } else null
            _state.value = ProblemUiState(
                loading = false,
                problem = problem,
                type = type,
                subtype = subtype,
                subject = subject,
                position = index + 1,
                total = visibleIds.size,
                hasPrev = index > 0,
                hasNext = index >= 0 && index < visibleIds.lastIndex,
                hasNextUnsolved = position != null && ids.drop(position + 1).any { it !in solvedIds },
                letterTask = letterTask,
                answerControls = answerControls,
                solved = solved,
                userAnswer = draft?.answer.orEmpty(),
                letters = draft?.letters.orEmpty().filterKeys { it in letterTask?.answers.orEmpty() },
                selectedWord = draft?.selectedWord?.takeIf { it in answerControls.words },
                matches = draft?.matches.orEmpty().take(answerControls.matching.size),
                checkResult = CheckResult.Idle,
                isSolutionExpanded = false,
                rule = rule,
                fromErrors = fromErrors,
                openedAtMs = System.currentTimeMillis(),
                essayChecks = draft?.essayChecks.orEmpty(),
                passage = if (subject?.slug == "rus" && type != null &&
                    com.daniel.ege100.data.RussianPassages.required(type.number)
                ) com.daniel.ege100.data.RussianPassages.load(getApplication()).byProblem[problem.id] else null,
            )
            if (subject?.slug == "rus" && !fromErrors) {
                UserStatsStore.rememberRussianProblem(getApplication(),
                    com.daniel.ege100.data.LastRussianProblem(problem.id, problem.typeId, sid, unsolvedOnly))
            }
        }
    }

    fun setAnswer(value: String) {
        val cur = _state.value
        if (cur.loading || cur.saving || cur.checkResult == CheckResult.Correct) return
        val matching = cur.answerControls.matching
        val digits = value.filter { it in cur.answerControls.numbers }
        val matches = if (matching.isNotEmpty()) digits.take(matching.size) else ""
        saveDraft(cur.copy(userAnswer = value, matches = matches))
    }

    fun selectWord(word: String) {
        saveDraft(_state.value.copy(selectedWord = word))
    }

    fun setMatches(value: String) {
        val cur = _state.value
        saveDraft(cur.copy(matches = value, userAnswer = value.takeUnless { '_' in it }.orEmpty()))
    }

    fun toggleEssayCheck(index: Int) {
        val cur = _state.value
        val checks = cur.essayChecks
        saveDraft(cur.copy(essayChecks = if (index in checks) checks - index else checks + index))
    }

    private fun saveDraft(state: ProblemUiState) {
        _state.value = state
        val id = state.problem?.id ?: return
        if (state.subject?.slug == "rus") {
            ProblemDraftStore.save(getApplication(), id, ProblemDraft(
                state.userAnswer, state.letters, state.selectedWord, state.matches, System.currentTimeMillis(),
                state.essayChecks,
            ))
        }
    }

    fun selfAssess(solved: Boolean) {
        val cur = _state.value
        if (!cur.isSolutionExpanded || cur.checkResult != CheckResult.Idle) return
        _state.value = cur.copy(
            solved = cur.solved || solved,
            checkResult = if (solved) CheckResult.Correct else CheckResult.SkippedEmpty,
        )
        recordAttempt(cur, solved)
    }

    fun putLetter(id: String, value: String) {
        val cur = _state.value
        val normalized = if (value == "∅") value else value.lowercase().filter { it in 'а'..'я' || it == 'ё' }.take(3)
        if (id !in cur.letterTask?.answers.orEmpty()) return
        saveDraft(cur.copy(
            letters = if (normalized.isEmpty()) cur.letters - id else cur.letters + (id to normalized),
            letterReview = null,
            showCorrectLetters = false,
        ))
    }

    fun toggleLetters() {
        val cur = _state.value
        if (cur.showCorrectLetters) {
            _state.value = cur.copy(showCorrectLetters = false)
            return
        }
        val task = cur.letterTask ?: return
        if (cur.letters.isEmpty()) return
        val reviewed = task.review(cur.letters)
        _state.value = cur.copy(showCorrectLetters = true, letterReview = reviewed)
        if (reviewed != cur.letterReview) viewModelScope.launch {
            com.daniel.ege100.srs.SrsRepository.addProblemLetterMistakes(getApplication(), task, reviewed.wrongIds)
        }
    }

    fun check() {
        val cur = _state.value
        if (cur.loading || cur.saving || cur.checkResult == CheckResult.Correct) return
        val expected = cur.problem?.answer
        if (expected.isNullOrBlank()) {
            _state.value = cur.copy(checkResult = CheckResult.SkippedEmpty)
            openSolution()
            return
        }
        val typed = cur.userAnswer
        if (typed.isBlank()) {
            _state.value = cur.copy(checkResult = CheckResult.SkippedEmpty)
            openSolution()
            return
        }
        // Phase 3 part В + Г: записываем попытку **только** при первом нажатии
        // «Проверить» (когда checkResult ещё Idle). Повторные клики не идут в
        // статистику — повторные ответы — это та же задача.
        val isFirstCheck = cur.checkResult is CheckResult.Idle
        val wrongWord = cur.answerControls.wrongWord
        val correctionMatches = wrongWord == null || cur.selectedWord == null || wrongWord == cur.selectedWord
        val correct = correctionMatches && AnswerChecker.isCorrect(typed, expected, cur.problem.answerFormat,
            orderedDigits = cur.subject?.slug == "rus" && cur.type?.number in setOf(8, 22),
            numberedChoices = cur.subject?.slug == "rus" && isRussianNumberSet(cur.type?.number, expected),
            choicePositions = cur.answerControls.extendedNumbers)
        // Keep the result of the first attempt and record a subsequent successful correction.
        // Phase 4 Stage P4-D2 part Г (Convention #67) — breadcrumb для crash report.
        com.daniel.ege100.data.BreadcrumbLog.add(
            "ProblemCheck: id=${cur.problem.id}, user='${typed.take(20)}', correct=$correct",
        )
        _state.value = cur.copy(
            checkResult = if (correct) CheckResult.Correct else CheckResult.Wrong(expected),
            solved = cur.solved || correct,
            positionFeedback = if (!correct && cur.subject?.slug == "rus") {
                RussianErrorBreakdown.feedback(cur.problem.id, typed, expected, cur.answerControls)
            } else emptyList(),
        )
        if (!correct) openSolution()
        if (isFirstCheck || (correct && cur.checkResult != CheckResult.Correct)) recordAttempt(cur, correct)
    }

    private fun recordAttempt(cur: ProblemUiState, isCorrect: Boolean) {
        val subject = cur.subject ?: return
        val type = cur.type ?: return
        val problem = cur.problem ?: return
        val key = if (subject.slug == "mathb") "math" else subject.slug
        val now = System.currentTimeMillis()
        val durationMs = if (cur.openedAtMs > 0L) (now - cur.openedAtMs).coerceAtLeast(0L) else 0L
        _state.value = _state.value.copy(saving = true, saveFailed = false)
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            withContext(NonCancellable) {
                try {
                    userDb.withTransaction {
                        attemptLogDao.insert(
                            AttemptLogEntity(
                                problemId = problem.id,
                                subject = key,
                                typeNumber = type.number,
                                subtypeId = problem.subtypeId,
                                isCorrect = isCorrect,
                                durationMs = durationMs,
                                timestamp = now,
                                source = if (cur.fromErrors) "errors_retry" else "problem",
                            ),
                        )
                        val expected = problem.answer.orEmpty()
                        if (isCorrect) {
                            errorLogDao.markAllResolvedFor(problem.id)
                        } else if (expected.isNotBlank()) {
                            errorLogDao.insert(
                                ErrorLogEntity(
                                    problemId = problem.id,
                                    userAnswer = cur.userAnswer.trim(),
                                    correctAnswer = expected,
                                    timestamp = now,
                                ),
                            )
                        }
                    }
                    if (isCorrect) solvedIds = solvedIds + problem.id
                } catch (e: android.database.sqlite.SQLiteException) {
                    android.util.Log.e("ProblemDetail", "Could not save attempt", e)
                    _state.value = _state.value.copy(
                        checkResult = cur.checkResult, solved = cur.solved, saveFailed = true,
                    )
                    return@withContext
                } finally {
                    _state.value = _state.value.copy(saving = false)
                }
                try {
                    UserStatsStore.recordAttempt(
                        context = getApplication(),
                        subject = key,
                        typeNumber = type.number,
                        subtypeId = problem.subtypeId,
                        isCorrect = isCorrect,
                    )
                    StreakStore.onProblemSolved(getApplication())
                    if (cur.letterReview == null && cur.letters.isNotEmpty()) {
                        cur.letterTask?.let { task ->
                            com.daniel.ege100.srs.SrsRepository.addProblemLetterMistakes(
                                getApplication(), task, task.review(cur.letters).wrongIds,
                            )
                        }
                    }
                } catch (e: java.io.IOException) {
                    android.util.Log.w("ProblemDetail", "Could not update practice stats", e)
                } catch (e: android.database.sqlite.SQLiteException) {
                    android.util.Log.w("ProblemDetail", "Could not update review cards", e)
                }
            }
        }
    }

    suspend fun newRuleExamples(id: Long, feedback: List<RussianPositionFeedback>): Pair<String, List<Long>>? {
        val skill = RussianErrorBreakdown.missedSkills(id, feedback).firstOrNull() ?: return null
        val seen = attemptLogDao.attemptedRussianProblemIds().toHashSet()
        val fresh = RussianErrorBreakdown.examples(skill).filter { it != id && it !in seen }.take(2)
        return if (fresh.isEmpty()) null else skill.title to fresh
    }

    fun toggleSolution() {
        if (_state.value.isSolutionExpanded) _state.value = _state.value.copy(isSolutionExpanded = false)
        else openSolution()
    }

    private fun openSolution() {
        val cur = _state.value
        val id = cur.problem?.id ?: return
        _state.value = cur.copy(isSolutionExpanded = true)
        if (cur.solution == null) viewModelScope.launch {
            val solution = dao.getSolution(id)?.restoreRule(getApplication())
            val latest = _state.value
            if (latest.problem?.id == id && !latest.loading) _state.value = latest.copy(solution = solution)
        }
    }

    fun goNext() = goRelative(1)
    fun goPrev() = goRelative(-1)

    fun nextUnsolved() {
        val cur = _state.value
        if (cur.loading || cur.saving || fromErrors) return
        val id = cur.problem?.id ?: return
        ids.firstOrNull { it > id && it !in solvedIds }?.let(::loadProblem)
    }

    private fun goRelative(step: Int) {
        val cur = _state.value
        if (cur.loading || cur.saving || fromErrors) return
        val id = cur.problem?.id ?: return
        val candidates = if (step > 0) ids.asSequence().filter { it > id }
            else ids.asReversed().asSequence().filter { it < id }
        candidates.firstOrNull { !unsolvedOnly || it !in solvedIds }?.let(::loadProblem)
    }
}

// ---------------------- сравнение ответов ----------------------
// Phase 4 Stage P4-C part А — Convention #48: единая логика в AnswerChecker.
// Старая локальная matchesAnswer/normalize удалена, теперь идёт через
// data.AnswerChecker.isCorrect() — корректно дробит alternatives по `|`,
// поддерживает перестановку чисел, обрабатывает multipart как set.

// ---------------------- UI ----------------------

@Composable
internal fun ProblemDetailScreen(
    problemId: Long,
    typeId: Long,
    subtypeId: Long?,
    onBack: () -> Unit,
    contentPadding: PaddingValues,
    fromErrors: Boolean = false,
    unsolvedOnly: Boolean = false,
    onOpenAiSettings: () -> Unit = {},
    onPractice: (String, List<Long>) -> Unit = { _, _ -> },
    vm: ProblemDetailViewModel = viewModel(),
) {
    LaunchedEffect(problemId, typeId, subtypeId, fromErrors, unsolvedOnly) {
        vm.start(problemId, typeId, subtypeId, fromErrors, unsolvedOnly)
    }
    val st by vm.state.collectAsState()
    val haptic = LocalHapticFeedback.current
    var showRule by remember { mutableStateOf(false) }
    var showAi by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentPid = st.problem?.id
    var showBreakdown by remember(currentPid) { mutableStateOf(false) }
    val isFavorite by remember(currentPid) {
        if (currentPid != null) FavoritesStore.isFavorite(context, currentPid)
        else kotlinx.coroutines.flow.flowOf(false)
    }.collectAsState(initial = false)
    val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()

    // Haptic при появлении verdict.
    LaunchedEffect(st.checkResult) {
        when (st.checkResult) {
            is CheckResult.Correct -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            is CheckResult.Wrong -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            else -> Unit
        }
    }

    // Phase 4 Stage P4-C3 part В2 (Convention #63) — onboarding hints.
    val appSettings by com.daniel.ege100.data.AppSettingsStore.settingsFlow(context)
        .collectAsState(initial = com.daniel.ege100.data.AppSettings())
    var hintsLocallyDismissed by remember { mutableStateOf(false) }
    val showHints = !appSettings.swipeHintsShown && !hintsLocallyDismissed

    val pinAnswer = st.subject?.slug == "rus" && st.answerControls.hasNumbers &&
        !st.problem?.answer.isNullOrBlank()
    Scaffold(
        modifier = if (pinAnswer) Modifier.imePadding() else Modifier,
        topBar = {
            LargeTitleBar(
                title = st.type?.let { "№${it.number}" } ?: "Задача",
                subtitle = if (unsolvedOnly) "Только нерешённые" else st.subtype?.title ?: st.type?.title,
                trailingPosition = if (st.total > 0) "${st.position}/${st.total}" else null,
                onBack = onBack,
                rightContent = if (currentPid != null) {
                    {
                        FavoriteStar(
                            isFavorite = isFavorite,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                coroutineScope.launch {
                                    FavoritesStore.toggle(context, currentPid)
                                }
                            },
                        )
                    }
                } else null,
            )
        },
        containerColor = Bg,
        bottomBar = {
            Column {
                if (pinAnswer && !st.loading) {
                    PinnedAnswerBar(
                        st.answerControls, st.userAnswer, st.matches,
                        status = when (st.checkResult) {
                            CheckResult.Correct -> "Верно"
                            is CheckResult.Wrong -> "Ответ — ${(st.checkResult as CheckResult.Wrong).expected}"
                            else -> null
                        },
                    ) {
                        if (st.checkResult is CheckResult.Wrong) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                androidx.compose.foundation.layout.Box(Modifier.weight(1f)) {
                                    ProblemCheckButton(st, vm, pinned = true)
                                }
                                androidx.compose.material3.TextButton(onClick = { showBreakdown = true }) { Text("Разбор") }
                            }
                        } else ProblemCheckButton(st, vm, pinned = true)
                    }
                }
                PrevNextBar(
                    hasPrev = st.hasPrev && !st.saving,
                    hasNext = st.hasNext && !st.saving,
                    onPrev = { vm.goPrev() },
                    onNext = { vm.goNext() },
                    contentPadding = contentPadding,
                )
            }
        },
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner),
        ) {
            when {
                st.loading -> Text(
                    text = "Загрузка…",
                    color = LabelSecondary,
                    modifier = Modifier.align(Alignment.Center),
                )
                st.problem == null -> Text(
                    text = "Задача не найдена",
                    color = SystemRed,
                    modifier = Modifier.align(Alignment.Center),
                )
                else -> ProblemBody(
                    st = st,
                    vm = vm,
                    pinAnswer = pinAnswer,
                    onRuleClick = { showRule = true },
                    onAiClick = { showAi = true },
                )
            }
        }
    }

    if (showBreakdown && currentPid != null) {
        val examples by androidx.compose.runtime.produceState<Pair<String, List<Long>>?>(null, currentPid, st.positionFeedback) {
            value = vm.newRuleExamples(currentPid, st.positionFeedback)
        }
        RussianBreakdownDialog(
            st.positionFeedback, st.solution?.solutionHtml, examples,
            onDismiss = { showBreakdown = false },
            onPractice = { title, ids -> showBreakdown = false; onPractice(title, ids) },
        )
    }

    val rule = st.rule
    if (showRule && rule != null) {
        RuleBottomSheet(rule = rule, onDismiss = { showRule = false })
    }
    if (showAi) {
        val problemPlain = remember(st.problem?.id) {
            stripHtmlForAi(st.problem?.statementHtml.orEmpty())
        }
        val wrongAnswer = when (val r = st.checkResult) {
            is CheckResult.Wrong -> st.userAnswer
            else -> null
        }
        com.daniel.ege100.ui.ai.AskAiBottomSheet(
            problemContext = problemPlain,
            userAnswerForHint = wrongAnswer,
            onDismiss = { showAi = false },
            onOpenSettings = {
                showAi = false
                onOpenAiSettings()
            },
        )
    }

    // Phase 4 Stage P4-C3 part В2 (Convention #63) — onboarding overlay.
    com.daniel.ege100.ui.common.SwipeHintsOverlay(
        visible = showHints,
        onDismiss = {
            hintsLocallyDismissed = true
            coroutineScope.launch {
                com.daniel.ege100.data.AppSettingsStore.markSwipeHintsShown(context)
            }
        },
    )
}

/**
 * Phase 4 Stage A5 + Quick fix #3 (Convention #47): HTML → plain текст для AI.
 *
 * Старая версия резала `<img alt="...">` regex'ом — у sdamgia формулы это
 * `<img class="tex" alt="дробь: ...">`, alt-текст пропадал, AI получал
 * условие без формул и отвечал наугад.
 *
 * Сейчас:
 *  - Jsoup парсит HTML, сохраняем alt из `<img>` через inline TextNode.
 *  - Лимит 4000 символов (Sonnet/Opus легко съедают).
 *  - Обрезаем по концу предложения, чтобы не рвать на середине слова.
 */
private fun stripHtmlForAi(html: String): String {
    if (html.isBlank()) return ""
    val doc = org.jsoup.Jsoup.parse(html)
    doc.select("img[alt]").forEach { img ->
        val alt = img.attr("alt").trim()
        if (alt.isNotEmpty()) img.replaceWith(org.jsoup.nodes.TextNode(" $alt "))
    }
    val text = doc.text().trim()
    if (text.length <= 4000) return text
    val cut = text.take(4000)
    val lastSentence = cut.lastIndexOfAny(charArrayOf('.', '!', '?'))
    return if (lastSentence > 3000) cut.substring(0, lastSentence + 1) else cut.substringBeforeLast(' ', cut)
}

@Composable
private fun ProblemCheckButton(st: ProblemUiState, vm: ProblemDetailViewModel, pinned: Boolean = false) {
    val isCorrect = st.checkResult == CheckResult.Correct
    if (pinned && st.saveFailed) Text("Не удалось сохранить ответ. Попробуй ещё раз.", color = SystemRed)
    PrimaryButton(
        text = when {
            isCorrect && st.hasNextUnsolved -> "Следующее нерешённое"
            isCorrect -> "Готово"
            !pinned && st.userAnswer.isBlank() -> "Показать решение"
            else -> "Проверить"
        },
        onClick = { if (isCorrect) vm.nextUnsolved() else vm.check() },
        enabled = !st.saving && when {
            isCorrect -> st.hasNextUnsolved
            pinned -> st.userAnswer.isNotBlank()
            else -> true
        },
    )
}

@Composable
private fun ProblemBody(
    st: ProblemUiState,
    vm: ProblemDetailViewModel,
    pinAnswer: Boolean,
    onRuleClick: () -> Unit,
    onAiClick: () -> Unit,
) {
    val problem = st.problem ?: return
    val hasAnswer = !problem.answer.isNullOrBlank()
    val keyForReset = problem.id

    // Phase 4 Stage P4-C3 part В2 (Convention #63) — старый pointerInput с
    // detectHorizontalDragGestures на LazyColumn заменён на
    // SwipeableProblemContent (визуальный animatable + резинка на границах).
    com.daniel.ege100.ui.common.SwipeableProblemContent(
        hasPrev = st.hasPrev,
        hasNext = st.hasNext,
        onPrev = { vm.goPrev() },
        onNext = { vm.goNext() },
    ) {
    SmoothLazyColumn(
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // --- Условие ---
        item("statement_$keyForReset") {
            AppleCard {
                val task = st.letterTask
                val enabled = hasAnswer && !st.saving && st.checkResult != CheckResult.Correct
                val type = st.type?.number
                when {
                    task != null -> {
                        var active by remember(problem.id) { mutableStateOf<String?>(null) }
                        LetterTaskContent(task, st.letters, active, { active = it }, vm::putLetter,
                            st.showCorrectLetters, vm::toggleLetters, st.letterReview,
                            selectedRows = st.userAnswer,
                            rowSelectionEnabled = enabled,
                            onToggleRow = { vm.setAnswer(toggleAnswerNumber(st.userAnswer, st.answerControls.numbers, it)) },
                        )
                    }
                    st.subject?.slug == "rus" && type != null -> RussianReading(problem, type, st.passage) {
                        RussianProblemStatement(
                            problem.statementHtml, type, st.answerControls, st.userAnswer, vm::setAnswer,
                            enabled, st.selectedWord, vm::selectWord, st.matches, vm::setMatches, 18,
                        )
                    }
                    else -> HtmlRenderer(html = problem.statementHtml, baseFontSizeSp = 18)
                }
            }
        }

        // --- Поле ввода + кнопка проверки ---
        if (hasAnswer) {
            item("input_$keyForReset") {
                val hasMultiple = AnswerChecker.hasMultipleVariants(
                    problem.answer,
                    problem.answerFormat,
                )
                val isCorrect = st.checkResult is CheckResult.Correct
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (st.solved) Text("Задание уже решено", color = SystemGreen)
                    androidx.compose.runtime.key(problem.id) {
                        RussianAnswerControls(st.answerControls, st.userAnswer, vm::setAnswer, !isCorrect,
                            st.selectedWord, vm::selectWord, st.matches, vm::setMatches)
                    }
                    IosTextField(
                        value = st.userAnswer,
                        onValueChange = vm::setAnswer,
                        placeholder = "Твой ответ",
                    )
                    // Phase 4 Stage P4-C part А5 — подсказка для multi-answer.
                    // Phase 4 Stage P4-D3 (Convention #69) — было
                    // `Modifier.padding(top = (-8).dp)` → Compose стал бросать
                    // `IllegalArgumentException: Padding must be non-negative`
                    // (поймано через CrashRecoveryDialog 2026-05-19).
                    // Семантически правильно — `offset`, он допускает
                    // отрицательные значения и используется именно для
                    // «визуального подтягивания» без изменения layout-границ.
                    if (hasMultiple) {
                        Text(
                            text = "💡 Можно ввести любой из правильных вариантов",
                            fontSize = 12.sp,
                            color = LabelSecondary,
                            modifier = Modifier.offset(y = (-8).dp),
                        )
                    }
                    if (!pinAnswer && st.saveFailed) Text("Не удалось сохранить ответ. Попробуй ещё раз.", color = SystemRed)
                    if (!pinAnswer) ProblemCheckButton(st, vm)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(
                            text = "📋 Правило",
                            onClick = onRuleClick,
                            enabled = st.rule != null,
                            modifier = Modifier.weight(1f),
                        )
                        SecondaryButton(
                            text = "🤖 ИИ",
                            // Phase 4 Stage A5 — кнопка активна ТОЛЬКО после
                            // проверки ответа (Safety Rule #2 «Сначала попробуй»).
                            onClick = onAiClick,
                            enabled = st.checkResult !is CheckResult.Idle,
                            highlight = st.checkResult !is CheckResult.Idle,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        } else if (st.subject?.slug == "rus" && st.type?.number == 27) {
            item("essay_$keyForReset") {
                RussianEssay(st.userAnswer, st.essayChecks, vm::setAnswer, vm::toggleEssayCheck)
                SecondaryButton(
                    text = if (st.isSolutionExpanded) "Скрыть пример" else "Посмотреть пример разбора",
                    onClick = vm::toggleSolution,
                )
            }
        } else {
            item("no_short_answer_$keyForReset") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AppleCard {
                        Text(
                            text = "У этой задачи нет короткого ответа.",
                            fontSize = 15.sp,
                            color = LabelSecondary,
                        )
                    }
                    PrimaryButton(
                        text = if (st.isSolutionExpanded) "Скрыть решение" else "Показать решение",
                        onClick = { vm.toggleSolution() },
                    )
                    if (st.rule != null) {
                        SecondaryButton(
                            text = "📋 Правило",
                            onClick = { onRuleClick() },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // --- Плашка результата ---
        item("verdict_$keyForReset") {
            VerdictBanner(result = st.checkResult)
            if (st.checkResult is CheckResult.Wrong && st.selectedWord != null) {
                st.answerControls.wrongWord?.let { Text("Слово с ошибкой — ${it.lowercase()}", color = Label) }
            }
        }

        // --- Авторское решение ---
        val sol = st.solution
        if (sol == null && !st.isSolutionExpanded && hasAnswer) {
            item("show_solution_$keyForReset") {
                SecondaryButton("Показать решение", vm::toggleSolution)
            }
        }
        if (sol != null) {
            item("solution_$keyForReset") {
                ExpandableSolution(
                    expanded = st.isSolutionExpanded,
                    onToggle = { vm.toggleSolution() },
                    html = sol.solutionHtml,
                )
            }
        }

        if (!hasAnswer && st.isSolutionExpanded && sol != null && st.checkResult == CheckResult.Idle) {
            item("self_assessment_$keyForReset") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Сравни свой ответ с решением", color = Label)
                    PrimaryButton("Отметить решённым", { vm.selfAssess(true) })
                    SecondaryButton("Нужно повторить", { vm.selfAssess(false) })
                }
            }
        }

        // --- Метаданные (Источник / Сложность) ---
        item("meta_$keyForReset") {
            MetaRow(problem = problem)
        }
    }
    }  // end SwipeableProblemContent
}

@Composable
private fun VerdictBanner(result: CheckResult) {
    val visible = result is CheckResult.Correct || result is CheckResult.Wrong
    AnimatedVisibility(
        visible = visible,
        enter = scaleIn(spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium), initialScale = 0.85f) + fadeIn(),
        exit = scaleOut(targetScale = 0.95f) + fadeOut(),
    ) {
        val (bg, accent, title, body) = when (result) {
            is CheckResult.Correct -> Quad(
                SystemGreenTint,
                SystemGreen,
                "Правильно",
                "Можно открыть решение или перейти к следующей задаче",
            )
            is CheckResult.Wrong -> Quad(
                SystemRedTint,
                SystemRed,
                "Неверно",
                "Правильный ответ: ${result.expected}. Решение раскрыто ниже.",
            )
            else -> Quad(Color.Transparent, Color.White, "", "")
        }
        AppleCard(background = bg) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.25f)),
                ) {
                    Text(
                        text = if (result is CheckResult.Correct) "✓" else "✕",
                        fontSize = 22.sp,
                        color = accent,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Column {
                    Text(
                        text = title,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                    )
                    Text(
                        text = body,
                        fontSize = 15.sp,
                        color = LabelSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
private fun ExpandableSolution(
    expanded: Boolean,
    onToggle: () -> Unit,
    html: String,
) {
    val haptic = LocalHapticFeedback.current
    AppleCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle()
                },
        ) {
            Text(
                text = "Авторское решение",
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                color = SystemBlue,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = if (expanded) "▲" else "▼",
                fontSize = 14.sp,
                color = SystemBlue,
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(spring(0.75f, Spring.StiffnessMediumLow)) + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(modifier = Modifier.padding(top = 14.dp)) {
                HtmlRenderer(html = html, baseFontSizeSp = 16)
            }
        }
    }
}

@Composable
private fun MetaRow(problem: ProblemEntity) {
    val rows = buildList {
        problem.source?.let { add("Источник" to it) }
        problem.difficulty?.let { add("Сложность" to it) }
    }
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        rows.forEach { (k, v) ->
            Row {
                Text(
                    text = "$k: ",
                    fontSize = 13.sp,
                    color = LabelTertiary,
                )
                Text(
                    text = v,
                    fontSize = 13.sp,
                    color = LabelSecondary,
                )
            }
        }
    }
}

/**
 * Stage 5 part Д: звезда избранного с bounce при смене состояния.
 */
@Composable
private fun FavoriteStar(
    isFavorite: Boolean,
    onClick: () -> Unit,
) {
    val scale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isFavorite) 1.0f else 0.92f,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "star-scale",
    )
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable { onClick() },
    ) {
        Text(
            text = if (isFavorite) "★" else "☆",
            fontSize = 26.sp,
            color = if (isFavorite) com.daniel.ege100.ui.theme.SystemYellow else SystemBlue,
            modifier = Modifier.scale(scale),
        )
    }
}

@Composable
private fun PrevNextBar(
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Bg),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(SeparatorHairline),
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .padding(bottom = contentPadding.calculateBottomPadding()),
        ) {
            TertiaryButton(
                text = "← Предыдущая",
                onClick = onPrev,
                enabled = hasPrev,
                modifier = Modifier.weight(1f),
            )
            TertiaryButton(
                text = "Далее →",
                onClick = onNext,
                enabled = hasNext,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
