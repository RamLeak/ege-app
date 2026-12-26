package com.daniel.ege100.ui.catalog

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.daniel.ege100.data.RuleEntry
import com.daniel.ege100.data.RulesRepository
import com.daniel.ege100.ui.common.*
import com.daniel.ege100.ui.theme.*

@Composable
internal fun RussianRulesScreen(padding: PaddingValues, back: () -> Unit) {
    val context = LocalContext.current
    val rules by produceState<List<RuleEntry>?>(null) { value = RulesRepository.russianRules(context) }
    var selected by remember { mutableStateOf<RuleEntry?>(null) }
    var query by remember { mutableStateOf("") }
    Scaffold(containerColor = Bg, topBar = { SmallTitleBar("Правила русского языка", onBack = back) }) { inner ->
        Column(Modifier.fillMaxSize().padding(inner).padding(padding).padding(horizontal = 20.dp)) {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Найти правило или номер задания") })
            val term = query.trim().removePrefix("№").trim()
            val found = remember(rules, term) {
                rules.orEmpty().filter {
                    it.type_number.toString() == term || it.title.contains(term, true) ||
                        it.markdown.contains(term, true)
                }
            }
            if (rules == null) CircularProgressIndicator(Modifier.padding(16.dp))
            else if (found.isEmpty()) Text("Правила не найдены", color = LabelSecondary, modifier = Modifier.padding(vertical = 16.dp))
            else SmoothLazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(vertical = 12.dp),
            ) {
                items(found, key = { it.type_number }) { rule ->
                    AppleListRow(title = rule.title, subtitle = "Задание №${rule.type_number}", onClick = { selected = rule })
                }
            }
        }
    }
    selected?.let { RuleBottomSheet(it) { selected = null } }
}
