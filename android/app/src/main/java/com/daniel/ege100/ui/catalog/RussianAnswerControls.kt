package com.daniel.ege100.ui.catalog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daniel.ege100.data.LetterGap
import com.daniel.ege100.data.LetterTask
import com.daniel.ege100.data.RussianAnswerFormat
import com.daniel.ege100.ui.html.HtmlRenderer
import com.daniel.ege100.ui.theme.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RussianAnswerControls(
    format: RussianAnswerFormat,
    answer: String,
    onAnswer: (String) -> Unit,
    enabled: Boolean,
    selectedWord: String? = null,
    onSelectWord: (String) -> Unit = {},
) {
    var selectedColumn by rememberSaveable { mutableIntStateOf(0) }
    val matches = rememberSaveable { mutableStateOf("_____") }
    if (format.words.isNotEmpty()) {
        Text(if (format.removal) "Выбери лишнее слово" else "Выбери слово с ошибкой и впиши исправление", color = Label)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            format.words.forEach { word ->
                FilterChip(if (format.removal) answer == word else selectedWord == word, {
                    if (format.removal) onAnswer(word) else onSelectWord(word)
                }, { Text(word.lowercase()) }, enabled = enabled)
            }
        }
        selectedWord?.let { Text("Исправление для «${it.lowercase()}»", color = LabelSecondary) }
    }
    if (format.matching.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            format.matching.forEachIndexed { index, letter ->
                val value = matches.value[index].takeIf { it != '_' } ?: '–'
                FilterChip(selectedColumn == index, { selectedColumn = index },
                    { Text("$letter · $value") }, enabled = enabled)
            }
        }
        Text("Выбери номер для ${format.matching[selectedColumn]}", color = Label)
    } else if (format.numbers.isNotEmpty()) {
        Text("Выбери номера ответа", color = Label)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        format.numbers.forEach { number ->
            val isMatch = format.matching.isNotEmpty()
            val selected = if (isMatch) matches.value[selectedColumn] == number else number in answer
            FilterChip(selected, {
                if (isMatch) {
                    matches.value = matches.value.replaceRange(selectedColumn, selectedColumn + 1, number.toString())
                    onAnswer(matches.value.takeUnless { '_' in it }.orEmpty())
                    selectedColumn = (selectedColumn + 1).coerceAtMost(format.matching.lastIndex)
                } else {
                    val numbers = answer.filter { it in format.numbers }.toSet()
                    onAnswer(format.numbers.filter { if (it == number) it !in numbers else it in numbers }.joinToString(""))
                }
            }, { Text(number.toString()) }, enabled = enabled)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LetterTaskContent(
    task: LetterTask,
    values: Map<String, String>,
    active: String?,
    onSelect: (String?) -> Unit,
    onValue: (String, String) -> Unit,
    showAnswers: Boolean,
    onToggleAnswers: (() -> Unit)?,
) {
    HtmlRenderer(task.intro, baseFontSizeSp = 17)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        task.rows.forEach { row ->
            var offset = 0
            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("${row.number})", color = Label, modifier = Modifier.padding(vertical = 12.dp))
                row.gaps.forEach { gap ->
                    val before = row.text.substring(offset, gap.start)
                    val afterEnd = row.text.indexOf(' ', gap.end).let { end ->
                        if (end < 0) row.text.length else end
                    }
                    val nextStart = row.gaps.firstOrNull { it.start >= gap.end }?.start ?: row.text.length
                    val end = minOf(afterEnd, nextStart)
                    offset = end
                    val tail = row.text.substring(gap.end, end)
                    val split = before.lastIndexOf(' ')
                    val prefix = if (split < 0) before else before.substring(split + 1)
                    if (split >= 0 && before.take(split).isNotBlank()) {
                        Text(before.take(split).trim(), color = Label, modifier = Modifier.padding(vertical = 12.dp))
                    }
                    val saved = values[gap.id]
                    val expected = task.answers.getValue(gap.id)
                    val display = (if (showAnswers) expected else saved)?.ifEmpty { "∅" } ?: "___"
                    val wrong = showAnswers && saved?.let { if (it == "∅") "" else it } != expected
                    FilterChip(
                        selected = active == gap.id,
                        onClick = { onSelect(gap.id) },
                        enabled = !showAnswers,
                        label = { Text("$prefix$display$tail", fontSize = 15.sp,
                            color = if (wrong) SystemRed else Label) },
                        modifier = Modifier.semantics {
                            contentDescription = "Строка ${row.number}. $prefix, пропуск, $tail" +
                                if (showAnswers) {
                                    if (wrong) ". Правильно: $display" else ". Верно: $display"
                                } else ""
                        },
                    )
                }
                val remaining = row.text.substring(offset).trim()
                if (remaining.isNotEmpty()) Text(remaining, color = Label, modifier = Modifier.padding(vertical = 12.dp))
            }
            val gap = row.gaps.firstOrNull { it.id == active }
            if (gap != null && !showAnswers) {
                val next = { onSelect(task.gaps.getOrNull(task.gaps.indexOf(gap) + 1)?.id) }
                OutlinedTextField(
                    value = values[gap.id]?.takeUnless { it == "∅" }.orEmpty(),
                    onValueChange = { onValue(gap.id, it) },
                    label = { Text("Вставь буквы · ${gap.word}") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                    keyboardActions = KeyboardActions(onNext = { next() }),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { onValue(gap.id, "∅"); next() }) { Text("Без буквы") }
                    TextButton(onClick = next) { Text("Далее") }
                    TextButton(onClick = { onSelect(null) }) { Text("Готово") }
                }
            }
        }
    }
    onToggleAnswers?.let {
        TextButton(onClick = it) { Text(if (showAnswers) "Мои буквы" else "Проверить пропуски") }
    }
}
