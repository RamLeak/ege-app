package com.daniel.ege100.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daniel.ege100.srs.SrsRepository
import com.daniel.ege100.ui.common.AppleCard
import com.daniel.ege100.ui.quiz.*
import com.daniel.ege100.ui.theme.*

@Composable
internal fun RussianDashboard(
    onQuiz: (Int) -> Unit, onReview: () -> Unit, onTasks: () -> Unit,
    onResume: (com.daniel.ege100.data.LastRussianProblem) -> Unit,
    onRules: () -> Unit,
    onMistakeQuiz: () -> Unit,
    onPractice: (String, List<Long>) -> Unit,
) {
    val context = LocalContext.current
    val lastProblem by remember(context) { com.daniel.ege100.data.UserStatsStore.lastRussianProblemFlow(context) }
        .collectAsState(initial = null)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val settings by remember(context) { com.daniel.ege100.data.AppSettingsStore.settingsFlow(context) }
        .collectAsState(initial = com.daniel.ege100.data.AppSettings())
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    val goal = settings.practiceGoal
    var practice by remember { mutableStateOf<RussianPracticePlan?>(null) }
    var due by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(lifecycle, goal) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val midnight = java.time.LocalDate.now().atStartOfDay(java.time.ZoneId.systemDefault())
                .toInstant().toEpochMilli()
            due = SrsRepository.countDueToday(context)
            practice = russianPracticePlan(context, midnight)
        }
    }
    val done = practice?.freshToday?.coerceAtMost(goal) ?: 0
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Column(
            Modifier.fillMaxWidth().background(
                Brush.linearGradient(listOf(Color(0xFF282C78), Indigo, Color(0xFF5549BC))),
                RoundedCornerShape(26.dp)
            ).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("РУССКИЙ  /  СЕГОДНЯ", Modifier.weight(1f), color = Color(0xFFCCDAFF),
                    fontWeight = FontWeight.Bold, fontSize = 12.sp, letterSpacing = 1.sp)
                Box {
                    TextButton(onClick = { menu = true }) {
                        Text("$done / $goal ▾", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        listOf(5, 10, 20, 30, 50).forEach { size ->
                            DropdownMenuItem(text = { Text("$size ответов в день") }, onClick = {
                                menu = false
                                scope.launch { com.daniel.ege100.data.AppSettingsStore.setPracticeGoal(context, size) }
                            })
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(10) { i ->
                    Spacer(Modifier.weight(1f).height(6.dp).background(
                        if (i < (done * 10 / goal)) Color(0xFF80F5CB) else Color.White.copy(alpha = .24f),
                        RoundedCornerShape(4.dp)))
                }
            }
            Text(when {
                done == goal -> "План выполнен"
                practice?.scheduledSkill != null -> "Проверка правила"
                else -> "Подготовка на сегодня"
            }, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(when {
                done == goal -> "Можно закончить на сегодня или собрать ещё один квиз."
                done > 0 -> "Осталось ответить на ${goal - done} из $goal"
                practice == null -> "Подбираем тренировку…"
                else -> practice?.title.orEmpty()
            }, color = Color(0xFFE2E6FF), fontSize = 15.sp)
            practice?.let {
                Text("С первой попытки · ${it.freshCorrectToday}/${it.freshToday}    Повторено · ${it.repeatsToday}",
                    color = Color(0xFFE2E6FF), fontSize = 14.sp)
            }
            Button(
                onClick = {
                    val session = practice
                    if (session == null) return@Button
                    val focusOnWords = session.scheduledSkill == null && session.freshToday > 0 &&
                        session.wordPracticeToday * 2 < session.freshToday
                    if (!focusOnWords && session.problems.isNotEmpty()) onPractice(session.title, session.problems)
                    else onQuiz(0)
                },
                enabled = practice != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF303291))
            ) {
                Text(when (done) {
                    0 -> if (practice?.scheduledSkill != null) "Проверить правило" else "Начать тренировку"
                    goal -> "Собрать новый квиз"
                    else -> "Продолжить"
                }, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Shortcut("Задания", "Русский язык", Modifier.weight(1f), onTasks)
            Shortcut("Повторить", due?.let { "Карточек · $it" } ?: "Мои карточки",
                Modifier.weight(1f), onReview)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            lastProblem?.let { problem ->
                Shortcut("Продолжить", "Последнее задание", Modifier.weight(1f)) { onResume(problem) }
            }
            Shortcut("Правила", "Справочник по русскому", Modifier.weight(1f), onRules)
        }
        com.daniel.ege100.ui.common.AppleListRow(
            title = "Квизы по ошибкам",
            subtitle = "До 5 заданий по одной теме",
            onClick = onMistakeQuiz,
        )
        com.daniel.ege100.ui.common.AppleListRow(
            title = "Тренировка слов",
            subtitle = "Ударения, словарные слова и корни",
            onClick = { onQuiz(0) },
        )
        Text("Собрать квиз", color = Label, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        TopicRow("04", "Ударения", "По частям речи", SystemBlueTint, SystemBlue) { onQuiz(4) }
        TopicRow("05", "Паронимы", "Задание №5", SystemBlueTint, SystemBlue) { onQuiz(5) }
        TopicRow("09", "Корни и словарные слова", "Выбрать группы корней", SystemGreenTint, Label) { onQuiz(9) }
    }
}

@Composable
private fun Shortcut(title: String, subtitle: String, modifier: Modifier, click: () -> Unit) {
    AppleCard(onClick = click, modifier = modifier, paddingDp = 15, cornerRadiusDp = 20) {
        Column(Modifier.fillMaxWidth()) {
            Text(title, fontSize = 17.sp, color = Label, fontWeight = FontWeight.Bold)
            Text(subtitle, fontSize = 14.sp, color = LabelSecondary, modifier = Modifier.padding(top = 5.dp))
        }
    }
}

@Composable
private fun TopicRow(number: String, title: String, subtitle: String, tint: Color, ink: Color, click: () -> Unit) {
    AppleCard(onClick = click, paddingDp = 15, cornerRadiusDp = 20) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(48.dp).background(tint, RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) {
                Text(number, fontWeight = FontWeight.Bold, color = ink, fontSize = 19.sp)
            }
            Column(Modifier.weight(1f)) {
                Text(title, color = Label, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
                Text(subtitle, color = LabelSecondary, fontSize = 14.sp)
            }
            Text("›", color = LabelSecondary, fontSize = 25.sp)
        }
    }
}
