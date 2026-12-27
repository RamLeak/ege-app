package com.daniel.ege100.ui.catalog

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.daniel.ege100.data.ProblemEntity
import com.daniel.ege100.data.RussianPassage
import com.daniel.ege100.data.RussianPassages
import com.daniel.ege100.ui.html.HtmlRenderer
import com.daniel.ege100.ui.theme.Label
import com.daniel.ege100.ui.theme.LabelSecondary
import kotlinx.coroutines.launch
import org.jsoup.Jsoup

private val sentenceMarker = Regex("\\(([1-9]\\d{0,2})\\)")
private val essayWord = Regex("[\\p{L}\\p{N}]+(?:[-‑][\\p{L}\\p{N}]+)*")
internal fun essayWordCount(text: String) = essayWord.findAll(text).count()

@Composable
internal fun RussianReading(
    problem: ProblemEntity,
    type: Int,
    passage: RussianPassage?,
    statement: @Composable () -> Unit,
) {
    if (!RussianPassages.required(type)) {
        statement()
        return
    }
    val context = LocalContext.current
    if (passage == null) {
        Text("Исходный текст доступен на странице источника.", color = LabelSecondary)
        TextButton(onClick = {
            context.startActivity(Intent(Intent.ACTION_VIEW,
                Uri.parse("https://rus-ege.sdamgia.ru/problem?id=${problem.sdamgiaId}")))
        }) { Text("Открыть текст и задание") }
        statement()
        return
    }

    var reading by rememberSaveable(problem.id) { mutableStateOf(false) }
    val paragraphs = remember(passage.html) { Jsoup.parseBodyFragment(passage.html).select("p").map { it.outerHtml() } }
    val markers = remember(paragraphs) {
        paragraphs.flatMapIndexed { index, paragraph ->
            sentenceMarker.findAll(paragraph).map { it.groupValues[1].toInt() to index }.toList()
        }.toMap()
    }
    val passageScroll = rememberLazyListState()
    Row {
        TextButton(enabled = !reading, onClick = { reading = true }) { Text("Текст") }
        TextButton(enabled = reading, onClick = { reading = false }) { Text("Задание") }
    }
    if (!reading) {
        statement()
        return
    }
    var number by rememberSaveable(problem.id) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val destination = markers[number.toIntOrNull()]
    if (markers.isNotEmpty()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                number, { number = it.filter(Char::isDigit).take(3) },
                label = { Text("№ предложения") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f),
            )
            TextButton(enabled = destination != null, onClick = {
                destination?.let { scope.launch { passageScroll.scrollToItem(it) } }
            }) { Text("Перейти") }
        }
    }
    SelectionContainer {
        LazyColumn(state = passageScroll, modifier = Modifier.fillMaxWidth().height(300.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(paragraphs) { HtmlRenderer(it, baseFontSizeSp = 17) }
        }
    }
}

private val essayChecklist = listOf(
    "Сформулирована позиция автора по указанной проблеме",
    "Есть два примера из текста с пояснениями и объяснена их смысловая связь",
    "Сформулировано своё отношение, приведён пример-аргумент",
    "Проверены факты, логика, речевые и этические нормы",
    "Проверены орфография, пунктуация и грамматика",
)

@Composable
internal fun RussianEssay(
    text: String,
    checked: Set<Int>,
    onText: (String) -> Unit,
    onChecked: (Int) -> Unit,
) {
    val words = remember(text) { essayWordCount(text) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Черновик сочинения", color = Label)
        OutlinedTextField(
            text, onText, modifier = Modifier.fillMaxWidth(), minLines = 8, maxLines = 16,
            label = { Text("Текст сочинения") },
        )
        Text("Слов · $words / 150    •    Черновик сохраняется автоматически", color = LabelSecondary)
        Text("Самопроверка по критериям ФИПИ", color = Label)
        essayChecklist.forEachIndexed { index, label ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = index in checked, onCheckedChange = { onChecked(index) })
                Text(label, color = Label)
            }
        }
    }
}
