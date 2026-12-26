package com.daniel.ege100.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var today by remember { mutableStateOf<DailyPlan?>(null) }
    var due by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val (history, midnight) = practiceWindow(context)
            today = plan(history, midnight)
            due = SrsRepository.countDueToday(context)
        }
    }
    val done = today?.done?.coerceAtMost(DAILY_GOAL) ?: 0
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
                Text("$done / $DAILY_GOAL", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(DAILY_GOAL) { i ->
                    Spacer(Modifier.weight(1f).height(6.dp).background(
                        if (i < done) Color(0xFF80F5CB) else Color.White.copy(alpha = .24f),
                        RoundedCornerShape(4.dp)))
                }
            }
            Text(when {
                done == DAILY_GOAL -> "План выполнен"
                today?.stressTarget == 3 -> "Акцент на корни"
                today?.stressTarget == 7 -> "Акцент на ударения"
                else -> "Ударения и корни"
            }, fontSize = 25.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Text(when {
                done == DAILY_GOAL -> "Можно закончить на сегодня или собрать ещё один квиз."
                done > 0 -> "№4 и №9 · Осталось ответить на ${DAILY_GOAL - done} из $DAILY_GOAL"
                today == null -> "Подбираем слова…"
                else -> "№4 · ${today?.stressTarget}   /   №9 · ${DAILY_GOAL - (today?.stressTarget ?: 6)}  ·  Сначала ошибки"
            }, color = Color(0xFFE2E6FF), fontSize = 15.sp)
            Button(
                onClick = { onQuiz(if (done == DAILY_GOAL) 4 else 0) },
                enabled = today != null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF303291))
            ) {
                Text(when (done) {
                    0 -> "Начать тренировку"
                    DAILY_GOAL -> "Собрать новый квиз"
                    else -> "Продолжить"
                }, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Shortcut("Задания", "Русский язык", Modifier.weight(1f), onTasks)
            Shortcut("Повторить", due?.let { "Карточек · $it" } ?: "Мои карточки",
                Modifier.weight(1f), onReview)
        }
        Text("Собрать квиз", color = Label, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        TopicRow("04", "Ударения", "По частям речи", SystemBlueTint, SystemBlue) { onQuiz(4) }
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
