package com.daniel.ege100.ui.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.daniel.ege100.data.RussianAnswerFormat
import com.daniel.ege100.ui.theme.Bg
import com.daniel.ege100.ui.theme.Label
import com.daniel.ege100.ui.theme.LabelSecondary
import com.daniel.ege100.ui.theme.SeparatorHairline

internal fun selectedNumbers(format: RussianAnswerFormat, answer: String, matches: String): String? {
    if (format.matching.isNotEmpty()) {
        val values = format.matching.mapIndexedNotNull { index, letter ->
            matches.getOrNull(index)?.takeIf { it in format.numbers }?.let { "$letter–$it" }
        }
        if (values.isNotEmpty()) return values.joinToString(", ")
    }
    val typed = answer.trim()
    if (typed.isBlank()) return null
    if (typed.all { it in format.numbers }) return typed.toList().joinToString(", ")
    return typed
}

@Composable
internal fun PinnedAnswerBar(
    format: RussianAnswerFormat,
    answer: String,
    matches: String,
    status: String? = null,
    action: @Composable () -> Unit,
) {
    val selected = selectedNumbers(format, answer, matches)
    Column(Modifier.fillMaxWidth().background(Bg)) {
        HorizontalDivider(color = SeparatorHairline)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val text = selected?.let { "Выбрано — $it" } ?: "Выбери номера в задании"
            Text(
                if (status == null) text else "$status · $text",
                color = if (selected == null) LabelSecondary else Label,
                fontSize = 14.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            action()
        }
    }
}
