package com.daniel.ege100.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val archivedRule = Regex("<!--ege-rule:([0-9]+)-->$")

internal suspend fun SolutionEntity.restoreRule(context: Context): SolutionEntity {
    val marker = archivedRule.find(solutionHtml) ?: return this
    val rule = withContext(Dispatchers.IO) {
        context.assets.open("solution_rules/${marker.groupValues[1]}.html").bufferedReader().use { it.readText() }
    }
    return copy(solutionHtml = solutionHtml.substring(0, marker.range.first) + rule)
}
