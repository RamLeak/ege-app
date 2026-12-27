package com.daniel.ege100.ui.catalog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import com.daniel.ege100.data.RussianAnswerFormat
import com.daniel.ege100.data.assignMatch
import com.daniel.ege100.data.matchingRowLabel
import com.daniel.ege100.data.numberedSentence
import com.daniel.ege100.data.positionChoiceTypes
import com.daniel.ege100.data.positionMarker
import com.daniel.ege100.data.parsePositions
import com.daniel.ege100.data.positionNumber
import com.daniel.ege100.data.togglePosition
import com.daniel.ege100.data.rowChoiceTypes
import com.daniel.ege100.data.rowNumber
import com.daniel.ege100.data.sentenceNumber
import com.daniel.ege100.data.toggleAnswerNumber
import com.daniel.ege100.ui.html.HtmlChoice
import com.daniel.ege100.ui.html.InteractiveHtmlRenderer

private val statementWord = Regex("[А-Яа-яЁё]+(?:-[А-Яа-яЁё]+)*")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RussianProblemStatement(
    html: String,
    type: Int,
    format: RussianAnswerFormat,
    answer: String,
    onAnswer: (String) -> Unit,
    enabled: Boolean,
    selectedWord: String?,
    onSelectWord: (String) -> Unit,
    matches: String,
    onMatches: (String) -> Unit,
    baseFontSizeSp: Int,
) {
    var matchingRow by rememberSaveable(html) { mutableStateOf<Char?>(null) }

    fun numberChoice(number: Char, label: String) = HtmlChoice(label, number in answer, enabled) {
        onAnswer(toggleAnswerNumber(answer, format.numbers, number))
    }

    val selectedPositions = parsePositions(answer, format.extendedNumbers).orEmpty()

    fun wordOptions(line: String): List<Pair<MatchResult, String>> =
        statementWord.findAll(line).mapNotNull { match ->
            val word = format.words.firstOrNull { it.equals(match.value, ignoreCase = type == 6) }
                ?: return@mapNotNull null
            match to word
        }.toList()

    fun wordChoice(word: String): HtmlChoice {
        val selected = if (format.removal) answer == word else selectedWord == word
        return HtmlChoice(word, selected, enabled) {
            if (format.removal) onAnswer(if (selected) "" else word) else onSelectWord(word)
        }
    }

    InteractiveHtmlRenderer(
        html = html,
        baseFontSizeSp = baseFontSizeSp,
        rowChoice = { line ->
            val number = rowNumber(line)
            val letter = matchingRowLabel(line)
            when {
                letter != null && letter in format.matching -> {
                    val slot = format.matching.indexOf(letter)
                    val value = matches.getOrNull(slot)?.takeIf { it != '_' }
                    HtmlChoice(
                        label = if (value == null) "Сопоставить строку $letter" else "Строка $letter, номер $value",
                        selected = value != null,
                        enabled = enabled,
                    ) { matchingRow = letter }
                }
                type in rowChoiceTypes && number != null && number in format.numbers &&
                    (type != 21 || numberedSentence.findAll(line).take(2).count() == 1) ->
                    numberChoice(number, "Строка $number")
                type in setOf(5, 7) && format.words.isNotEmpty() -> wordOptions(line).singleOrNull()?.second?.let(::wordChoice)
                else -> null
            }
        },
        inlineChoices = { line ->
            when {
                type in positionChoiceTypes -> positionMarker.findAll(line).mapNotNull { marker ->
                    val number = marker.positionNumber()
                    val label = "Позиция $number"
                    val choice = when {
                        number in format.extendedNumbers -> HtmlChoice(label, number in selectedPositions, enabled) {
                            onAnswer(togglePosition(answer, format.extendedNumbers, number))
                        }
                        number < 10 && number.digitToChar() in format.numbers -> numberChoice(number.digitToChar(), label)
                        else -> return@mapNotNull null
                    }
                    marker.range to choice
                }.toList()
                type == 21 -> {
                    val markers = numberedSentence.findAll(line).toList()
                    // In some statements several sentences share one paragraph.
                    if (markers.size < 2) emptyList() else markers.mapIndexedNotNull { index, marker ->
                        val number = marker.sentenceNumber().takeIf { it in format.numbers }
                            ?: return@mapIndexedNotNull null
                        val end = markers.getOrNull(index + 1)?.range?.first ?: line.length
                        (marker.range.first until end) to numberChoice(number, "Предложение $number").copy(emphasize = false)
                    }
                }
                format.words.isNotEmpty() -> {
                    val options = wordOptions(line)
                    if ((type == 5 || type == 7) && options.size == 1) emptyList()
                    else options.map { (match, word) -> match.range to wordChoice(word) }
                }
                else -> emptyList()
            }
        },
    )

    val activeRow = matchingRow?.takeIf { it in format.matching }
    if (activeRow != null && enabled) {
        val slot = format.matching.indexOf(activeRow)
        AlertDialog(
            onDismissRequest = { matchingRow = null },
            title = { Text("Выбери номер для строки $activeRow") },
            text = {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    format.numbers.forEach { number ->
                        FilterChip(
                            selected = matches.getOrNull(slot) == number,
                            onClick = {
                                onMatches(assignMatch(matches, format.matching.size, slot, number))
                                matchingRow = null
                            },
                            label = { Text(number.toString()) },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { matchingRow = null }) { Text("Закрыть") }
            },
            dismissButton = {
                TextButton(
                    enabled = matches.getOrNull(slot) in format.numbers,
                    onClick = {
                        onMatches(assignMatch(matches, format.matching.size, slot, '_'))
                        matchingRow = null
                    },
                ) { Text("Снять выбор") }
            },
        )
    }
}
