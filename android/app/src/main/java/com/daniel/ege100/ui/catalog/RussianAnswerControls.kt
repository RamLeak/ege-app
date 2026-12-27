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
import com.daniel.ege100.data.parsePositions
import com.daniel.ege100.data.togglePosition
import com.daniel.ege100.data.assignMatch
import com.daniel.ege100.data.toggleAnswerNumber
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
    savedMatches: String? = null,
    onMatches: ((String) -> Unit)? = null,
) {
    var selectedColumn by rememberSaveable { mutableIntStateOf(0) }
    val matches = savedMatches.orEmpty().padEnd(format.matching.size, '_')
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
                val value = matches[index].takeIf { it != '_' } ?: '–'
                FilterChip(selectedColumn == index, { selectedColumn = index },
                    { Text("$letter · $value") }, enabled = enabled)
            }
        }
        Text("Выбери номер для ${format.matching[selectedColumn]}", color = Label)
    } else if (format.hasNumbers) {
        Text("Выбери номера ответа", color = Label)
    }
    val selectedPositions = parsePositions(answer, format.extendedNumbers).orEmpty()
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        format.extendedNumbers.forEach { number ->
            FilterChip(number in selectedPositions, { onAnswer(togglePosition(answer, format.extendedNumbers, number)) },
                { Text(number.toString()) }, enabled = enabled)
        }
        format.numbers.forEach { number ->
            val isMatch = format.matching.isNotEmpty()
            val selected = if (isMatch) matches[selectedColumn] == number else number in answer
            FilterChip(selected, {
                if (isMatch) {
                    onMatches?.invoke(assignMatch(matches, format.matching.size, selectedColumn, number))
                    selectedColumn = (selectedColumn + 1).coerceAtMost(format.matching.lastIndex)
                } else {
                    onAnswer(toggleAnswerNumber(answer, format.numbers, number))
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
    letterFeedback: com.daniel.ege100.data.LetterReview? = null,
    selectedRows: String = "",
    rowSelectionEnabled: Boolean = true,
    onToggleRow: ((Char) -> Unit)? = null,
) {
    HtmlRenderer(task.intro, baseFontSizeSp = 17)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        task.rows.forEach { row ->
            var offset = 0
            FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                val number = row.number.digitToChar()
                if (onToggleRow == null) {
                    Text("${row.number})", color = Label, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    FilterChip(
                        selected = number in selectedRows,
                        onClick = { onToggleRow(number) },
                        enabled = rowSelectionEnabled,
                        label = { Text("${row.number})") },
                        modifier = Modifier.semantics { contentDescription = "Строка $number" },
                    )
                }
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
                    val wrong = showAnswers && gap.id in letterFeedback?.wrongIds.orEmpty()
                    val missed = showAnswers && saved == null
                    FilterChip(
                        selected = active == gap.id,
                        onClick = { onSelect(gap.id) },
                        enabled = !showAnswers,
                        label = { Text("$prefix$display$tail", fontSize = 15.sp,
                            color = when {
                                wrong -> SystemRed
                                missed -> LabelSecondary
                                showAnswers -> SystemGreen
                                else -> Label
                            }) },
                        modifier = Modifier.semantics {
                            contentDescription = "Строка ${row.number}. $prefix, пропуск, $tail" +
                                if (showAnswers) {
                                    when {
                                        missed -> ". Пропущено. Правильно: $display"
                                        wrong -> ". Правильно: $display"
                                        else -> ". Верно: $display"
                                    }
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
    if (showAnswers && letterFeedback != null) {
        Text("Пропуски · ${letterFeedback.correct} верно, ${letterFeedback.wrongIds.size} ошибок, " +
            "${letterFeedback.unanswered} без ответа", color = Label)
    }
    onToggleAnswers?.let {
        TextButton(onClick = it, enabled = showAnswers || values.isNotEmpty()) { Text(if (showAnswers) "Мои буквы" else "Проверить пропуски") }
    }
}
