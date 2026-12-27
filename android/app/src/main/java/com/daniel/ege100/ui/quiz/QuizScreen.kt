package com.daniel.ege100.ui.quiz

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.daniel.ege100.ui.common.AppleCard
import com.daniel.ege100.ui.common.SmallTitleBar
import com.daniel.ege100.ui.theme.*

internal val Indigo = Color(0xFF4146B7)

@Composable
internal fun QuizAction(label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Button(onClick, Modifier.fillMaxWidth().heightIn(min = 54.dp), enabled = enabled,
        shape = RoundedCornerShape(18.dp), colors = ButtonDefaults.buttonColors(
            containerColor = Indigo, contentColor = Color.White,
            disabledContainerColor = BgElevated2, disabledContentColor = LabelSecondary,
        )) {
        Text(label, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
    }
}

@Composable
private fun Option(label: String, selected: Boolean, click: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(15.dp))
        .background(if (selected) Indigo else BgElevated)
        .selectable(selected, role = Role.Checkbox, onClick = click)
        .heightIn(min = 48.dp).padding(horizontal = 15.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) Color.White else Label, fontSize = 15.sp,
            fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Heading(label: String) {
    Text(label, color = Label, fontSize = 19.sp, fontWeight = FontWeight.Bold)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Builder(vm: QuizViewModel, initialType: Int) {
    val bank = vm.bank
    var manual by rememberSaveable { mutableStateOf(false) }
    val topics = remember(bank) { bank.groupBy { it.topic } }
    var selected by rememberSaveable {
        mutableStateOf(ArrayList(bank.filter { it.type == initialType }.map { it.topic }.distinct()))
    }
    var count by rememberSaveable { mutableIntStateOf(10) }
    var control by rememberSaveable { mutableStateOf(true) }
    val pool = remember(selected, bank) { bank.filter { it.topic in selected } }
    val limit = if (manual) vm.picked.size else minOf(count, pool.size)
    val gap = Arrangement.spacedBy(8.dp)
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
            Option("Контрольная", control) { control = true }
            Option("Тренировка", !control) { control = false }
        }
        Text(if (control) "Оценка и разбор в конце." else "Проверка после каждого ответа.",
            color = LabelSecondary, fontSize = 15.sp, modifier = Modifier.padding(vertical = 10.dp))
        Row(horizontalArrangement = gap) {
            Option("По темам", !manual) { manual = false }
            Option("Мой список", manual) { manual = true }
        }
        if (manual) {
            WordPicker(vm, Modifier.weight(1f))
        } else Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Heading("Сколько слов?")
            FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                listOf(5, 10, 15, 20, 30, 50).forEach { n -> Option(n.toString(), count == n) { count = n } }
            }
            quizTitles.keys.sortedByDescending { it == initialType }.forEach { type ->
                val group = topics.filterValues { it.first().type == type }.keys
                val all = selected.containsAll(group)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Heading("№$type · ${quizTitles[type]}") }
                    TextButton(onClick = { selected = ArrayList(selected - group) },
                        enabled = group.any { it in selected }) { Text("Снять все") }
                }
                FlowRow(horizontalArrangement = gap, verticalArrangement = gap) {
                    Option("Все темы", all) {
                        selected = ArrayList(if (all) selected - group else (selected + group).distinct())
                    }
                    group.forEach { topic ->
                        Option(topic, !all && topic in selected) {
                            selected = ArrayList(when {
                                all -> (selected - group) + topic
                                topic in selected -> selected - topic
                                else -> selected + topic
                            })
                        }
                    }
                }
            }
            Text("Доступно слов · ${pool.size}", color = LabelSecondary)
        }
        Box(Modifier.padding(vertical = 10.dp)) {
            QuizAction(if (limit == 0) (if (manual) "Выбери слова" else "Выбери темы") else "Начать квиз · $limit", limit > 0) {
                val questions = if (manual) bank.filter { it.key in vm.picked }.shuffled()
                    else sampleTopics(pool, limit)
                vm.start(questions, control)
            }
        }
    }
}

@Composable
private fun Question(vm: QuizViewModel, q: QuizWord) {
    val index = vm.marks.size - if (vm.checked) 1 else 0
    var choice by rememberSaveable(q.key) { mutableStateOf<String?>(null) }
    val verdict = if (vm.checked) vm.marks.last() else null
    val current = verdict?.answer ?: choice
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("№${q.type} · ${q.topic}", Modifier.weight(1f), color = LabelSecondary)
            Text("${index + 1} / ${vm.round.size}", color = Label, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(progress = { (index + 1f) / vm.round.size },
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp).height(6.dp),
            color = Indigo, trackColor = Separator)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppleCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (q.type) {
                        4 -> "Где ударение?"
                        5 -> "Выбери подходящий пароним"
                        6 -> "Найди лишнее слово"
                        7 -> "Исправь форму выделенного слова"
                        else -> "Какую букву вставить?"
                    },
                        color = LabelSecondary, fontSize = 16.sp)
                    Spacer(Modifier.height(10.dp))
                    Text(if (verdict != null) q.solution else q.prompt.replace("..", "＿"),
                        fontSize = if (q.type in 5..7) 20.sp else 29.sp,
                        lineHeight = if (q.type in 5..7) 28.sp else 36.sp, fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center, color = Label)
                }
            }
            if (verdict != null) {
                Text(if (verdict.right) "Верно!" else "Твой ответ — ${q.display(verdict.answer)}",
                    color = Label, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.fillMaxWidth().background(
                        if (verdict.right) SystemGreenTint else SystemRedTint, RoundedCornerShape(14.dp)
                    ).padding(16.dp))
                q.reminder?.let { Text(it, color = Label, fontSize = 16.sp) }
            }
            if (q.options.isEmpty() && !vm.checked) {
                OutlinedTextField(choice.orEmpty(), { choice = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), label = { Text("Правильная форма слова") })
            }
            q.options.forEach { answer ->
                val active = current == answer
                val correct = verdict != null && answer == q.correct
                val bg = when {
                    correct -> SystemGreenTint
                    verdict != null && active -> SystemRedTint
                    active -> Indigo
                    else -> BgElevated
                }
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg)
                    .selectable(active, enabled = !vm.checked && !vm.saving, role = Role.RadioButton) {
                        choice = answer
                    }.heightIn(min = 56.dp).padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    val text = if (active && verdict == null) Color.White else Label
                    Text(answer, Modifier.weight(1f), color = text, fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold)
                    Text(when {
                        correct -> "✓ Верно"
                        active && verdict != null -> "✕"
                        active -> "●"
                        else -> "○"
                    }, color = text)
                }
            }
        }
        val last = index == vm.round.lastIndex
        Box(Modifier.padding(vertical = 12.dp)) {
            QuizAction(when {
                !vm.checked && !vm.exam -> "Проверить"
                last -> "Посмотреть итог"
                else -> "Дальше"
            }, !current.isNullOrBlank() && !vm.saving) {
                if (verdict != null) vm.next() else choice?.let { vm.submit(q, it) }
            }
        }
    }
}

@Composable
private fun Results(vm: QuizViewModel, exit: () -> Unit) {
    val wrong = vm.marks.filterNot { it.right }
    val total = vm.marks.size
    val right = total - wrong.size
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        AppleCard(modifier = Modifier.fillMaxWidth()) {
            Column {
                Heading(if (vm.exam) "Оценка · ${schoolGrade(right, total)}" else "Квиз завершён")
                Text("$right из $total верно", color = Label, fontWeight = FontWeight.Bold,
                    fontSize = 28.sp, modifier = Modifier.padding(vertical = 8.dp))
                if (vm.exam) Text("5 от 90%  ·  4 от 70%  ·  3 от 50%", color = LabelSecondary)
            }
        }
        if (wrong.isNotEmpty()) {
            QuizAction("Разобрать ошибки · ${wrong.size}", !vm.saving) {
                vm.start(wrong.map { it.question }.shuffled(), false, repeatErrors = true)
            }
        }
        OutlinedButton(onClick = exit, enabled = !vm.saving, modifier = Modifier.fillMaxWidth()) {
            Text("Завершить", color = Label)
        }
        Heading("Разбор ответов")
        vm.marks.sortedBy { it.right }.forEach { m ->
            Column(Modifier.fillMaxWidth().background(BgElevated, RoundedCornerShape(16.dp)).padding(16.dp)) {
                Text((if (m.right) "✓  " else "Верно — ") + m.question.solution, fontSize = 19.sp,
                    fontWeight = FontWeight.SemiBold, color = Label)
                if (!m.right) {
                    Text("Твой ответ — ${m.question.display(m.answer)}", color = LabelSecondary)
                    m.question.reminder?.let { Text(it, color = Label, modifier = Modifier.padding(vertical = 6.dp)) }
                }
                Text(m.question.topic, fontSize = 14.sp, color = LabelSecondary)
            }
        }
    }
}

@Composable
internal fun QuizScreen(
    type: Int,
    padding: PaddingValues,
    exit: () -> Unit,
    vm: QuizViewModel = viewModel(),
    mistakeKeys: List<String>? = null,
) {
    val daily = type == 0
    LaunchedEffect(Unit) { vm.initialize(daily, mistakeKeys) }
    val q = vm.current
    var confirm by remember { mutableStateOf(false) }
    val leave = { if (!vm.saving) { if (q != null) confirm = true else exit() } }
    BackHandler { leave() }
    Scaffold(containerColor = Bg, topBar = {
        SmallTitleBar(title = when {
            q != null && mistakeKeys != null -> "Квиз по ошибкам"
            q != null && daily -> "План на день"
            q != null -> if (vm.exam) "Контрольная" else "Тренировка"
            vm.round.isNotEmpty() -> "Результат"
            else -> "Собрать квиз"
        }, onBack = leave)
    }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(padding).imePadding()) {
            vm.error?.let { Text(it, color = SystemRed, modifier = Modifier.padding(16.dp)) }
            when {
                vm.bank.isEmpty() -> if (vm.error == null) CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
                    else QuizAction("Повторить") { vm.initialize(daily, mistakeKeys) }
                vm.round.isEmpty() && mistakeKeys != null ->
                    Text("Эти слова больше не доступны", color = LabelSecondary, modifier = Modifier.padding(20.dp))
                vm.round.isEmpty() -> Builder(vm, type)
                q != null -> key(q.key) { Question(vm, q) }
                else -> Results(vm, exit)
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Завершить квиз?") },
        text = { Text("Ответы останутся в журнале. Итоговая оценка не выставится.") },
        confirmButton = { TextButton(onClick = exit) { Text("Выйти") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Продолжить") } },
    )
}

@Composable
private fun WordPicker(vm: QuizViewModel, modifier: Modifier) {
    var search by rememberSaveable { mutableStateOf("") }
    var selectedOnly by rememberSaveable { mutableStateOf(false) }
    var listName by rememberSaveable { mutableStateOf("") }
    var nameDialog by rememberSaveable { mutableStateOf(false) }
    var listsMenu by remember { mutableStateOf(false) }
    if (nameDialog) AlertDialog(
        onDismissRequest = { nameDialog = false },
        title = { Text("Сохранить список") },
        text = { OutlinedTextField(listName, { listName = it.take(40) }, singleLine = true,
            label = { Text("Название") }) },
        confirmButton = {
            TextButton(onClick = { vm.saveList(listName); nameDialog = false },
                enabled = listName.isNotBlank() && listName.trim() !in vm.lists) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = { nameDialog = false }) { Text("Отмена") } },
    )
    Column(modifier) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                TextButton(onClick = { listsMenu = true }, enabled = vm.lists.isNotEmpty()) { Text("Списки") }
                DropdownMenu(expanded = listsMenu, onDismissRequest = { listsMenu = false }) {
                    vm.lists.keys.sorted().forEach { name ->
                        DropdownMenuItem(text = { Text(name) }, onClick = {
                            vm.openList(name)
                            listsMenu = false
                            search = ""
                            selectedOnly = true
                        })
                    }
                }
            }
            TextButton(onClick = { listName = ""; nameDialog = true }, enabled = vm.picked.isNotEmpty()) {
                Text("Сохранить список")
            }
        }
        OutlinedTextField(search, { search = it }, singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            placeholder = { Text("Найти слово или тему") })
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { selectedOnly = !selectedOnly }) {
                Text(if (selectedOnly) "Все слова" else "Выбрано · ${vm.picked.size} / 50", color = SystemBlue)
            }
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { vm.pick(emptySet()); selectedOnly = false }) {
                Text("Очистить", color = SystemBlue)
            }
        }
        val words = remember(vm.bank, search, selectedOnly, vm.picked) {
            val query = search.trim().lowercase().replace('ё', 'е')
            vm.bank.filter {
                (!selectedOnly || it.key in vm.picked) &&
                    (query in it.word.replace('ё', 'е') || query in it.topic.lowercase())
            }
        }
        LazyColumn {
            if (words.isEmpty()) item { Text("Нет подходящих слов", color = LabelSecondary) }
            items(words, key = { it.key }) { q ->
                val selected = q.key in vm.picked
                val enabled = selected || vm.picked.size < 50
                Row(Modifier.fillMaxWidth().selectable(selected, enabled = enabled, role = Role.Checkbox) {
                    vm.pick(if (selected) vm.picked - q.key else vm.picked + q.key)
                }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(q.word, color = if (enabled) Label else LabelSecondary, fontSize = 18.sp)
                        Text("№${q.type} · ${q.topic}", color = LabelSecondary, fontSize = 13.sp)
                    }
                    Checkbox(selected, onCheckedChange = null, enabled = enabled)
                }
            }
        }
    }
}
