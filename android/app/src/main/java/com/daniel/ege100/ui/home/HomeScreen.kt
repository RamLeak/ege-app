package com.daniel.ege100.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import com.daniel.ege100.ui.common.SmoothLazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import com.daniel.ege100.ui.common.AppleListRow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daniel.ege100.ui.theme.Bg
import com.daniel.ege100.ui.theme.LabelSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Phase 3 Stage B — Главный экран.
 *
 * Структура:
 *   - HomeHeader (приветствие + аватарка + streak/exam)
 *   - QuoteCard
 *   - PredictorCard (math/rus)
 *   - RadarCard (LIST/DONUT/HEATMAP/RADAR_CHART)
 *   - MockExamPreviewCard
 */
@Composable
fun HomeScreen(
    contentPadding: PaddingValues,
    onQuiz: (Int) -> Unit,
    onMistakeQuiz: () -> Unit,
    onPractice: (String, List<Long>) -> Unit,
    onResume: (com.daniel.ege100.data.LastRussianProblem) -> Unit,
    onRules: () -> Unit,
    onRussian: (Long) -> Unit,
    onProfileClick: () -> Unit,
    onSubtypeClick: (subtypeId: Long, typeId: Long) -> Unit,
    onQuickTrainerStart: (problemIds: List<Long>) -> Unit,
    onMockExamCalendar: () -> Unit,
    onStartMockMath: () -> Unit,
    onStartMockRus: () -> Unit,
    onFipiVariants: () -> Unit,
    onSrsReview: () -> Unit,
    vm: HomeViewModel = viewModel(),
) {
    val st by vm.state.collectAsState()
    var details by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(details) { if (details) vm.refresh() }
    val scope = rememberCoroutineScope()

    Scaffold(containerColor = Bg) { inner ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(inner)
                .padding(contentPadding),
        ) {
            SmoothLazyColumn(
                contentPadding = PaddingValues(
                    start = 20.dp, end = 20.dp,
                    top = 16.dp, bottom = 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(20.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item("header") {
                    Spacer(Modifier.height(4.dp))
                    HomeHeader(
                        name = st.profile.name,
                        streak = st.streak.currentStreak,
                        daysUntilExam = st.profile.daysUntilExam(),
                        onAvatarClick = onProfileClick,
                    )
                }
                item("russian") {
                    RussianDashboard(onQuiz, onSrsReview, onTasks = {
                        scope.launch(Dispatchers.Main.immediate) { vm.russianSubjectId()?.let(onRussian) }
                    }, onResume = onResume, onRules = onRules, onMistakeQuiz = onMistakeQuiz, onPractice = onPractice)
                }
                item("mock_rus") {
                    AppleListRow("Пробный ЕГЭ", subtitle = "Задания 1–26 · Можно продолжить позже", onClick = onStartMockRus)
                }
                item("more") {
                    AppleListRow("Прогноз и статистика", subtitle = "Оба предмета, пробники и варианты ФИПИ",
                        trailing = if (details) "−" else "+", onClick = { details = !details })
                }
                if (st.guards.weeklyGuardActive) {
                    item("weekly_guard") {
                        WeeklyGuardCard(weekTotal = st.guards.weeklyAttemptsLastWeek)
                    }
                }
                if (details && st.loading) {
                    item("loading") {
                        Text(
                            text = "Загрузка…",
                            color = LabelSecondary,
                            modifier = Modifier.padding(vertical = 32.dp),
                        )
                    }
                } else if (details) {
                    val totalAttempts = (st.mathResult?.rawScore ?: 0) +
                        (st.rusResult?.rawScore ?: 0) +
                        st.stats.sumOf { it.attempts }
                    if (totalAttempts == 0 && st.stats.all { it.attempts == 0 }) {
                        // Phase 3 Stage FINAL part Е — welcome для новых.
                        item("welcome") { WelcomeCard() }
                    }
                    st.quote?.let { q ->
                        item("quote") { QuoteCard(q) }
                    }
                    if (st.mathResult != null && st.rusResult != null) {
                        item("predictor") {
                            PredictorCard(
                                math = st.mathResult!!,
                                rus = st.rusResult!!,
                                targetScore = st.profile.targetScore,
                            )
                        }
                    }
                    item("radar") {
                        RadarCard(
                            style = st.settings.radarStyle,
                            stats = st.stats,
                            onSubtypeClick = { sid ->
                                val sub = st.stats.firstOrNull { it.subtypeId == sid }
                                if (sub != null) onSubtypeClick(sid, sub.typeId)
                            },
                            onSolveWeakClick = {
                                scope.launch {
                                    val ids = vm.composeWeakMix()
                                    if (ids.isNotEmpty()) onQuickTrainerStart(ids)
                                }
                            },
                            solveWeakEnabled = st.hasWeakMix,
                        )
                    }
                    // Phase 5 Stage E3 — блок «Повторение на сегодня» после Радара.
                    // Если карточек 0 — блок не отображается (Master prompt §1.4).
                    if (st.srsDueCount > 0) {
                        item("srs") {
                            HomeSrsBlock(
                                dueCount = st.srsDueCount,
                                streak = st.srsStreak,
                                onStart = onSrsReview,
                            )
                        }
                    }
                    item("mock") {
                        MockExamPreviewCard(
                            daysUntilNext = st.daysUntilNextMock,
                            onClick = onMockExamCalendar,
                        )
                    }
                    // Phase 4 Stage B3 — QuickActions: пробники + ФИПИ. Тренажёрные
                    // кнопки убраны в P4-D4 (Convention #81), тренажёры через каталог.
                    item("quick_actions") {
                        QuickActionsCard(
                            onStartMockMath = onStartMockMath,
                            onStartMockRus = onStartMockRus,
                            onFipiVariants = onFipiVariants,
                        )
                    }
                }
                item("footer_pad") { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    // Phase 3 Stage FINAL part В — Safety Rule #6 8-week checkpoint модалка.
    if (st.guards.eightWeekGuardActive) {
        EightWeekCheckpointDialog(
            periodTotal = st.guards.eightWeekAttemptsLastPeriod,
            onConfirm = { vm.dismissEightWeekGuard() },
        )
    }
}
