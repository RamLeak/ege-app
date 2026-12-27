package com.daniel.ege100.ui.mock

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.setValue
import android.app.Application
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.daniel.ege100.ui.common.SmoothLazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.withTransaction
import com.daniel.ege100.data.AnswerChecker
import com.daniel.ege100.data.AttemptLogEntity
import com.daniel.ege100.data.CatalogDao
import com.daniel.ege100.data.EgeDatabase
import com.daniel.ege100.data.ErrorLogEntity
import com.daniel.ege100.data.FipiVariantsRepository
import com.daniel.ege100.data.FipiVariant
import com.daniel.ege100.data.FipiTask
import com.daniel.ege100.data.FipiScoreTable
import com.daniel.ege100.data.MockExamPlan
import com.daniel.ege100.data.MockExamResultEntity
import com.daniel.ege100.data.MockExamSchedule
import com.daniel.ege100.data.RussianExamScoring
import com.daniel.ege100.data.toggleAnswerNumber
import com.daniel.ege100.ui.catalog.LetterTaskContent
import com.daniel.ege100.ui.catalog.PinnedAnswerBar
import com.daniel.ege100.ui.catalog.RussianAnswerControls
import com.daniel.ege100.ui.catalog.RussianProblemStatement
import com.daniel.ege100.data.ProblemEntity
import com.daniel.ege100.data.UserDataDatabase
import com.daniel.ege100.data.UserProfileStore
import com.daniel.ege100.ui.common.AppleCard
import com.daniel.ege100.ui.common.AppleProgressBar
import com.daniel.ege100.ui.common.IosTextField
import com.daniel.ege100.ui.common.LargeTitleBar
import com.daniel.ege100.ui.common.PrimaryButton
import com.daniel.ege100.ui.common.SecondaryButton
import com.daniel.ege100.ui.html.HtmlRenderer
import com.daniel.ege100.ui.theme.Bg
import com.daniel.ege100.ui.theme.Label
import com.daniel.ege100.ui.theme.LabelSecondary
import com.daniel.ege100.ui.theme.LabelTertiary
import com.daniel.ege100.ui.theme.SystemGreen
import com.daniel.ege100.ui.theme.SystemGreenTint
import com.daniel.ege100.ui.theme.SystemRed
import com.daniel.ege100.ui.theme.SystemRedTint
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------

/**
 * Phase 4 Stage A1 + B1 — экран прохождения пробника.
 *
 * Источник задач:
 *   - internal с subject="math": 19 задач, по одной из каждого типа 1..19 mathb.
 *   - internal с subject="rus": 26 задач, по одной из каждого типа 1..26 rus.
 *   - fipi с fipiVariantId: задачи из FipiVariantsRepository (resolved problem_id).
 *
 * Сохранение в mock_exam_results с правильными `subject` + `source`. После
 * 16-й задачи (или сколько в варианте) — экран результата с прогнозом
 * ФИПИ-балла.
 */
internal data class MockProblem(
    val problem: ProblemEntity,
    val typeNumber: Int,
    val gaps: com.daniel.ege100.data.LetterTask? = null,
    val controls: com.daniel.ege100.data.RussianAnswerFormat = com.daniel.ege100.data.RussianAnswerFormat(),
)

internal data class ExamAnswer(
    val number: Int,
    val answer: String,
    val expected: String,
    val points: Int,
    val maxPoints: Int,
) {
    val correct get() = maxPoints > 0 && points == maxPoints
}

internal data class MockExamRunnerUi(
    val loading: Boolean = true,
    val plan: MockExamPlan? = null,
    val fipiVariant: FipiVariant? = null,
    val subject: String = "math",  // "math" | "rus"
    val problems: List<MockProblem> = emptyList(),
    val currentIndex: Int = 0,
    val userAnswer: String = "",
    val selectedWord: String? = null,
    val verdict: MockVerdict = MockVerdict.None,
    val correct: Int = 0,
    val total: Int = 0,
    val finished: Boolean = false,
    val durationMs: Long = 0L,
    val displayTitle: String = "Пробник",
    val answers: List<ExamAnswer> = emptyList(),
    val startElapsedMs: Long = 0L,
    val mistakeQuiz: Boolean = false,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
) {
    val partOneScore get() = answers.sumOf { it.points }
    val partOneMax get() = problems.sumOf { RussianExamScoring.maxPoints(it.typeNumber) }
    val mathScore get() = FipiScoreTable.mathTestScore(
        if (total > 0) correct * FipiScoreTable.mathMaxRaw / total else 0,
    )
}

sealed class MockVerdict {
    data object None : MockVerdict()
    data class Correct(val expected: String) : MockVerdict()
    data class Wrong(val expected: String) : MockVerdict()
}

internal class MockExamRunnerViewModel(app: Application) : AndroidViewModel(app) {
    private val catalogDao: CatalogDao = EgeDatabase.get(app).catalogDao()
    private val userDb = UserDataDatabase.get(app)
    private val attemptDao = userDb.attemptLogDao()
    private val resultDao = userDb.mockExamResultDao()
    private val _state = MutableStateFlow(MockExamRunnerUi())
    val state: StateFlow<MockExamRunnerUi> = _state.asStateFlow()

    private var startedAtMs: Long = 0L
    private var planIndex: Int = -2  // sentinel
    private var subjectKey: String = "math"
    private var fipiVariantId: String? = null

    private var practiceIds: List<Long>? = null

    fun start(
        planIndex: Int, subject: String, fipiVariantId: String?,
        practiceIds: List<Long>? = null, practiceTitle: String? = null,
    ) {
        if (this.planIndex == planIndex &&
            this.subjectKey == subject &&
            this.fipiVariantId == fipiVariantId &&
            this.practiceIds == practiceIds &&
            _state.value.problems.isNotEmpty()
        ) return
        this.planIndex = planIndex
        this.subjectKey = subject
        this.fipiVariantId = fipiVariantId
        this.practiceIds = practiceIds
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            val plan = if (planIndex >= 0) {
                MockExamSchedule.getSchedule(ctx, UserProfileStore.snapshot(ctx).examDateParsed)
                    .firstOrNull { it.index == planIndex }
            } else null

            val (problems, variant, title) = if (practiceIds != null) {
                val russian = catalogDao.subjectId("rus")
                val ids = practiceIds.distinct().take(5)
                val problems = catalogDao.getProblemsByIds(ids).associateBy { it.id }
                val round = ids.mapNotNull { id ->
                    val problem = problems[id]?.takeIf { it.subjectId == russian && !it.answer.isNullOrBlank() }
                        ?: return@mapNotNull null
                    val type = catalogDao.getType(problem.typeId)?.number?.takeIf { it in 1..26 }
                        ?: return@mapNotNull null
                    MockProblem(problem, type)
                }
                Triple(round, null, practiceTitle ?: "Квиз по ошибкам")
            } else if (fipiVariantId != null) {
                val v = FipiVariantsRepository.getVariant(ctx, fipiVariantId)
                val tasks = v?.tasks.orEmpty().sortedBy { it.position }
                val resolved = tasks.mapNotNull { resolveFipiTask(it) }
                Triple(resolved, v, v?.title ?: "Вариант ФИПИ")
            } else {
                val composed = if (subject == "math") composeMath() else composeRus()
                val title = if (subject == "math") "Пробник №$planIndex · Математика"
                            else "Пробник №$planIndex · Русский"
                Triple(composed, null, title)
            }
            startedAtMs = System.currentTimeMillis()
            _state.value = MockExamRunnerUi(
                loading = false,
                plan = plan,
                fipiVariant = variant,
                subject = subject,
                problems = if (subject == "rus") problems.map { mock ->
                    val task = if (mock.typeNumber in 9..12)
                        com.daniel.ege100.data.ProblemLetterGaps.find(ctx, mock.problem, mock.typeNumber)
                    else null
                    mock.copy(gaps = task, controls = if (task != null) {
                        com.daniel.ege100.data.RussianAnswerFormat(numbers = task.rows.map { it.number.digitToChar() })
                    } else com.daniel.ege100.data.answerControls(ctx, mock.problem, mock.typeNumber))
                } else problems,
                displayTitle = title,
                startElapsedMs = android.os.SystemClock.elapsedRealtime(),
                mistakeQuiz = practiceIds != null,
            )
        }
    }

    private suspend fun composeMath(): List<MockProblem> = composeBySubject("mathb", 1..19)
    private suspend fun composeRus(): List<MockProblem> = composeBySubject("rus", 1..26)

    private suspend fun composeBySubject(slug: String, typeRange: IntRange): List<MockProblem> {
        val result = mutableListOf<MockProblem>()
        for (typeNumber in typeRange) {
            val candidates = catalogDao.getProblemIdsByTypeNumber(slug, typeNumber)
            if (candidates.isEmpty()) continue
            val pickedId = candidates.random()
            val problem = catalogDao.getProblem(pickedId) ?: continue
            result += MockProblem(problem = problem, typeNumber = typeNumber)
        }
        return result
    }

    private suspend fun resolveFipiTask(task: FipiTask): MockProblem? {
        val pid = task.problemId ?: return null
        val problem = catalogDao.getProblem(pid) ?: return null
        val type = catalogDao.getType(problem.typeId)
        return MockProblem(problem = problem, typeNumber = type?.number ?: task.typeNumber ?: 0)
    }

    fun setAnswer(v: String) {
        if (_state.value.verdict is MockVerdict.None && !_state.value.saving) {
            _state.value = _state.value.copy(userAnswer = v)
        }
    }

    fun selectWord(word: String) {
        val cur = _state.value
        if (cur.verdict == MockVerdict.None && !cur.saving) _state.value = cur.copy(selectedWord = word)
    }

    fun check() {
        val cur = _state.value
        if (cur.verdict !is MockVerdict.None || cur.saving) return
        val current = cur.problems.getOrNull(cur.currentIndex) ?: return
        val typed = cur.userAnswer.trim()
        if (typed.isBlank() && cur.subject != "rus") return
        val expected = current.problem.answer?.trim().orEmpty()
        val format = current.problem.answerFormat
        val number = current.typeNumber
        val result = if (cur.subject == "rus") {
            val target = current.controls.wrongWord
            val wrongSelection = cur.mistakeQuiz && target != null && cur.selectedWord != null && cur.selectedWord != target
            val points = if (wrongSelection) 0 else RussianExamScoring.points(number, typed, expected, format)
            ExamAnswer(number, typed, expected, points, RussianExamScoring.maxPoints(number))
        } else {
            ExamAnswer(number, typed, expected, if (AnswerChecker.isCorrect(typed, expected, format)) 1 else 0, 1)
        }
        advanceWithResult(result, current)
    }

    private fun advanceWithResult(result: ExamAnswer, current: MockProblem) {
        val cur = _state.value
        val isCorrect = result.correct
        val expected = result.expected
        val updated = cur.copy(
            verdict = if (isCorrect) MockVerdict.Correct(expected) else MockVerdict.Wrong(expected),
            correct = cur.correct + if (isCorrect) 1 else 0,
            total = cur.total + 1,
            answers = cur.answers + result,
            saving = false,
            saveFailed = false,
        )
        if (result.answer.isBlank()) {
            _state.value = updated
            return
        }
        val attempt = AttemptLogEntity(
            problemId = current.problem.id,
            subject = cur.subject,
            typeNumber = current.typeNumber,
            subtypeId = current.problem.subtypeId,
            isCorrect = isCorrect,
            durationMs = 0L,
            timestamp = System.currentTimeMillis(),
            source = when {
                cur.mistakeQuiz -> "mistake_quiz"
                fipiVariantId != null -> "fipi_exam"
                else -> "mock_exam"
            },
        )
        if (cur.mistakeQuiz) {
            _state.value = cur.copy(saving = true, saveFailed = false)
            viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
                withContext(NonCancellable) {
                    try {
                        userDb.withTransaction {
                            attemptDao.insert(attempt)
                            val errors = userDb.errorLogDao()
                            if (isCorrect) errors.markAllResolvedFor(current.problem.id)
                            else errors.insert(ErrorLogEntity(
                                problemId = current.problem.id, userAnswer = result.answer,
                                correctAnswer = expected, timestamp = attempt.timestamp,
                            ))
                        }
                        _state.value = updated
                    } catch (e: android.database.sqlite.SQLiteException) {
                        android.util.Log.e("MistakeQuiz", "Failed to save answer", e)
                        _state.value = cur.copy(saving = false, saveFailed = true)
                    }
                }
            }
        } else {
            _state.value = updated
            viewModelScope.launch { attemptDao.insert(attempt) }
        }
    }

    fun next() {
        val cur = _state.value
        if (cur.verdict is MockVerdict.None) return
        val nextIndex = cur.currentIndex + 1
        if (nextIndex >= cur.problems.size) {
            finishMockExam()
        } else {
            _state.value = cur.copy(
                currentIndex = nextIndex,
                userAnswer = "",
                selectedWord = null,
                verdict = MockVerdict.None,
            )
        }
    }

    private fun finishMockExam() {
        val cur = _state.value
        val durationMs = System.currentTimeMillis() - startedAtMs
        val totalAttempted = cur.total
        val isRussian = cur.subject == "rus"
        _state.value = cur.copy(finished = true, durationMs = durationMs)
        if (cur.mistakeQuiz) return
        viewModelScope.launch {
            // Phase 4 B1: для fipi используем variant.id как scheduledDate
            // чтобы группировать прошлые прохождения в FipiVariantsScreen.
            val scheduledDate = fipiVariantId
                ?: cur.plan?.date
                ?: java.time.LocalDate.now().toString()
            resultDao.insert(
                MockExamResultEntity(
                    planIndex = if (fipiVariantId != null) -1 else planIndex,
                    subject = cur.subject,
                    source = if (fipiVariantId != null) "fipi" else "internal",
                    scheduledDate = scheduledDate,
                    completedDate = System.currentTimeMillis(),
                    correct = cur.correct,
                    total = totalAttempted,
                    score = if (isRussian) 0 else cur.mathScore,
                    durationMs = durationMs,
                    primaryScore = if (isRussian) cur.partOneScore else null,
                    primaryMax = if (isRussian) cur.partOneMax else null,
                ),
            )
        }
    }

}

// ---------------------------------------------------------------------------

@Composable
internal fun MockExamRunnerScreen(
    planIndex: Int,
    subject: String,
    fipiVariantId: String?,
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onFinish: () -> Unit,
    vm: MockExamRunnerViewModel = viewModel(),
    practiceIds: List<Long>? = null,
    practiceTitle: String? = null,
) {
    LaunchedEffect(planIndex, subject, fipiVariantId, practiceIds) {
        vm.start(planIndex, subject, fipiVariantId, practiceIds, practiceTitle)
    }
    val st by vm.state.collectAsState()

    if (st.finished) {
        FinishedScreen(st, onClose = onFinish, contentPadding = contentPadding)
        return
    }

    Scaffold(
        modifier = if (st.subject == "rus") Modifier.imePadding() else Modifier,
        topBar = {
            LargeTitleBar(
                title = if (st.mistakeQuiz) "Квиз по ошибкам" else st.displayTitle,
                subtitle = if (st.problems.isNotEmpty()) "${st.currentIndex + 1} из ${st.problems.size}" else null,
                onBack = onBack,
            )
        },
        containerColor = Bg,
    ) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(contentPadding),
        ) {
            when {
                st.loading -> Text("Загрузка задач…", color = LabelSecondary, modifier = Modifier.align(Alignment.Center))
                st.problems.isEmpty() -> Text("Не удалось подобрать задачи", color = SystemRed, modifier = Modifier.align(Alignment.Center))
                else -> RunnerBody(st = st, vm = vm)
            }
        }
    }
}

@Composable
private fun RunnerBody(st: MockExamRunnerUi, vm: MockExamRunnerViewModel) {
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(st.verdict) {
        if (st.subject != "rus") when (st.verdict) {
            is MockVerdict.Correct -> haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            is MockVerdict.Wrong -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            else -> Unit
        }
    }
    Column(modifier = Modifier.fillMaxSize()) {
        if (st.subject == "rus" && !st.mistakeQuiz) {
            val elapsed = androidx.compose.runtime.produceState(0L, st.startElapsedMs) {
                while (true) {
                    value = (android.os.SystemClock.elapsedRealtime() - st.startElapsedMs) / 1000
                    kotlinx.coroutines.delay(1000)
                }
            }
            Text("Время · %d:%02d".format(elapsed.value / 60, elapsed.value % 60),
                color = LabelSecondary, modifier = Modifier.padding(start = 20.dp))
        }
        AppleProgressBar(
            progress = (st.currentIndex + 1).toFloat() / st.problems.size,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
        )
        AnimatedContent(
            targetState = st.currentIndex,
            transitionSpec = {
                val swipeSpring = spring<androidx.compose.ui.unit.IntOffset>(
                    dampingRatio = 0.85f,
                    stiffness = Spring.StiffnessMediumLow,
                )
                (slideInHorizontally(swipeSpring) { it } + fadeIn(tween(280))) togetherWith
                    (slideOutHorizontally(swipeSpring) { -it / 3 } + fadeOut(tween(280)))
            },
            label = "mock-problem",
            modifier = Modifier.weight(1f),
        ) { idx ->
            val mock = st.problems.getOrNull(idx) ?: return@AnimatedContent
            val letters = androidx.compose.runtime.remember(mock.problem.id) {
                androidx.compose.runtime.mutableStateMapOf<String, String>()
            }
            var active by androidx.compose.runtime.remember(mock.problem.id) {
                androidx.compose.runtime.mutableStateOf<String?>(null)
            }
            var matching by rememberSaveable(mock.problem.id) { androidx.compose.runtime.mutableStateOf("") }
            val enabled = st.verdict == MockVerdict.None && !st.saving
            val pinAnswer = st.subject == "rus" && mock.controls.numbers.isNotEmpty()
            val updateMatches: (String) -> Unit = {
                matching = it
                vm.setAnswer(it.takeUnless { '_' in it }.orEmpty())
            }
            Column(Modifier.fillMaxSize()) {
                SmoothLazyColumn(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    item("badge") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${subjectLabel(st.subject)} · №${mock.typeNumber}",
                                fontSize = 13.sp,
                                color = LabelTertiary,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                    }
                    item("statement") {
                        AppleCard {
                            val task = mock.gaps
                            when {
                                task != null -> LetterTaskContent(task, letters, active, { active = it },
                                    { id, value ->
                                        if (enabled) {
                                            letters[id] = value.lowercase().filter { it in 'а'..'я' || it in "ё∅" }.take(3)
                                        }
                                    }, showAnswers = false, onToggleAnswers = null,
                                    selectedRows = st.userAnswer,
                                    rowSelectionEnabled = enabled,
                                    onToggleRow = { vm.setAnswer(toggleAnswerNumber(st.userAnswer, mock.controls.numbers, it)) },
                                )
                                st.subject == "rus" -> RussianProblemStatement(
                                    mock.problem.statementHtml, mock.typeNumber, mock.controls, st.userAnswer,
                                    vm::setAnswer, enabled, st.selectedWord, vm::selectWord, matching, updateMatches, 17,
                                )
                                else -> HtmlRenderer(html = mock.problem.statementHtml, baseFontSizeSp = 17)
                            }
                        }
                    }
                    item("input") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (st.subject == "rus") {
                                RussianAnswerControls(mock.controls, st.userAnswer, vm::setAnswer, enabled,
                                    st.selectedWord, vm::selectWord, matching, updateMatches)
                            }
                            IosTextField(
                                value = st.userAnswer,
                                onValueChange = { typed ->
                                    if (mock.controls.matching.isNotEmpty() && enabled) {
                                        matching = typed.filter { it in mock.controls.numbers }.take(mock.controls.matching.size)
                                    }
                                    vm.setAnswer(typed)
                                },
                                placeholder = "Твой ответ",
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            )
                            if (!pinAnswer) RunnerAnswerAction(st, vm)
                        }
                    }
                }
                if (pinAnswer) {
                    PinnedAnswerBar(mock.controls, st.userAnswer, matching) { RunnerAnswerAction(st, vm) }
                }
            }
        }
    }
}

@Composable
private fun RunnerAnswerAction(st: MockExamRunnerUi, vm: MockExamRunnerViewModel) {
    if (st.saveFailed) Text("Не удалось сохранить ответ. Попробуй ещё раз.", color = SystemRed)
    when (val verdict = st.verdict) {
        MockVerdict.None -> PrimaryButton(
            text = when {
                st.subject == "rus" && st.userAnswer.isBlank() -> "Пропустить"
                st.mistakeQuiz -> "Проверить"
                else -> "Ответить"
            },
            onClick = vm::check,
            enabled = !st.saving && (st.subject == "rus" || st.userAnswer.isNotBlank()),
        )
        else -> {
            val correct = verdict is MockVerdict.Correct
            val expected = when (verdict) {
                is MockVerdict.Correct -> verdict.expected
                is MockVerdict.Wrong -> verdict.expected
                MockVerdict.None -> ""
            }
            if (st.mistakeQuiz) {
                Text(
                    if (correct) "Верно" else "Правильный ответ — $expected",
                    color = if (correct) SystemGreen else SystemRed,
                    fontSize = 14.sp,
                )
            } else if (st.subject == "rus") {
                Text("Ответ сохранён", color = Label)
            } else {
                VerdictBanner(correct, expected)
            }
            PrimaryButton(
                text = if (st.mistakeQuiz && st.currentIndex == st.problems.lastIndex) "Посмотреть итог" else "Далее →",
                onClick = vm::next,
            )
        }
    }
}

private fun subjectLabel(subject: String): String = when (subject) {
    "math" -> "📐 Математика"
    "rus" -> "✍️ Русский"
    else -> subject
}

@Composable
private fun VerdictBanner(correct: Boolean, expected: String) {
    AnimatedVisibility(
        visible = true,
        enter = scaleIn(
            spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMedium),
            initialScale = 0.85f,
        ) + fadeIn(),
        exit = scaleOut() + fadeOut(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(if (correct) SystemGreenTint else SystemRedTint)
                .padding(16.dp),
        ) {
            Column {
                Text(
                    text = if (correct) "✓ Верно" else "✕ Неверно",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (correct) SystemGreen else SystemRed,
                )
                if (!correct) {
                    Spacer(Modifier.size(4.dp))
                    Text(
                        text = "Правильно: $expected",
                        fontSize = 14.sp,
                        color = Label,
                    )
                }
            }
        }
    }
}

@Composable
private fun FinishedScreen(
    st: MockExamRunnerUi,
    onClose: () -> Unit,
    contentPadding: PaddingValues,
) {
    val acc = if (st.total > 0) st.correct.toFloat() / st.total else 0f
    val isRussian = st.subject == "rus"
    val score = if (isRussian) st.partOneScore else st.mathScore
    val progress = if (isRussian && !st.mistakeQuiz && st.partOneMax > 0) score.toFloat() / st.partOneMax else acc

    Scaffold(containerColor = Bg) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(contentPadding)
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally) {
                Text("✓", fontSize = 64.sp, color = SystemGreen, fontWeight = FontWeight.Bold)
                Spacer(Modifier.size(12.dp))
                Text(
                    text = if (st.mistakeQuiz) "Квиз завершён" else "${st.displayTitle} завершён",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Label,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.size(24.dp))
                AppleCard(paddingDp = 22) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                if (st.mistakeQuiz) st.displayTitle else if (isRussian) "Первая часть" else subjectLabel(st.subject),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = Label,
                                modifier = Modifier.weight(1f),
                            )
                            Text(if (st.mistakeQuiz) "${st.correct}" else "$score", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = SystemGreen)
                            Text(if (st.mistakeQuiz) " /${st.total}" else if (isRussian) " /${st.partOneMax} перв." else " /100 · прогноз", fontSize = 13.sp, color = LabelSecondary, modifier = Modifier.padding(bottom = 4.dp))
                        }
                        Spacer(Modifier.height(6.dp))
                        AppleProgressBar(progress = progress)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (isRussian) "${st.correct} из ${st.total} полностью верно"
                            else "${st.correct} из ${st.total} · точность ${(acc * 100).toInt()}%",
                            fontSize = 12.sp,
                            color = LabelTertiary,
                        )
                    }
                }
                Spacer(Modifier.size(24.dp))
                if (st.subject == "rus") {
                    if (!st.mistakeQuiz) Text("Сочинение оценивается отдельно", color = LabelSecondary)
                    st.answers.filter { !it.correct && it.maxPoints > 0 }.forEach { item ->
                        Text("№${item.number} · ${item.points}/${item.maxPoints} · ${item.answer.ifBlank { "Пропущено" }} → ${item.expected}",
                            color = Label, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
                    }
                }
                PrimaryButton(text = "Готово", onClick = onClose)
                Spacer(Modifier.size(10.dp))
                if (!st.mistakeQuiz) SecondaryButton(
                    text = "На главный",
                    onClick = onClose,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
