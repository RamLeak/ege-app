package com.daniel.ege100.ui.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.daniel.ege100.data.RussianPositionFeedback
import com.daniel.ege100.ui.html.HtmlRenderer
import com.daniel.ege100.ui.theme.Label
import com.daniel.ege100.ui.theme.LabelSecondary

@Composable
internal fun RussianBreakdownDialog(
    feedback: List<RussianPositionFeedback>,
    solution: String?,
    examples: Pair<String, List<Long>>?,
    onDismiss: () -> Unit,
    onPractice: (String, List<Long>) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Разбор ответа") },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                feedback.forEach { mistake ->
                    Text("№${mistake.position} · ${if (mistake.omitted) "Пропущено" else "Лишний выбор"}", color = Label)
                    mistake.explanation?.let { Text(it, color = LabelSecondary) }
                }
                if (solution != null) HtmlRenderer(solution.substringBefore("Правило:"), baseFontSizeSp = 16)
                else Text("Загружаем пояснение…", color = LabelSecondary)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
        dismissButton = examples?.let { (title, ids) ->
            { TextButton(onClick = { onPractice(title, ids) }) { Text("Похожее задание") } }
        },
    )
}
