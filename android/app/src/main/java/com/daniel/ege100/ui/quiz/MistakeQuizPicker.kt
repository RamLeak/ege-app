package com.daniel.ege100.ui.quiz

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.daniel.ege100.data.EgeDatabase
import com.daniel.ege100.data.RussianPassages
import com.daniel.ege100.data.UserDataDatabase
import com.daniel.ege100.ui.common.AppleListRow
import com.daniel.ege100.ui.common.SmallTitleBar
import com.daniel.ege100.ui.common.SmoothLazyColumn
import com.daniel.ege100.ui.theme.Bg
import com.daniel.ege100.ui.theme.LabelSecondary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ROUND_SIZE = 5

internal fun <T> shortMistakeRound(errors: List<T>, newExamples: List<T>): List<T> =
    if (errors.isEmpty()) emptyList() else (errors + newExamples).distinct().take(ROUND_SIZE)

private data class MistakeRound(
    val title: String,
    val type: Int,
    val mistakeCount: Int,
    val problemIds: List<Long> = emptyList(),
    val wordKeys: List<String> = emptyList(),
) {
    val size get() = problemIds.size + wordKeys.size
}

private suspend fun loadMistakeRounds(context: Context): List<MistakeRound> = withContext(Dispatchers.IO) {
    val catalog = EgeDatabase.get(context).catalogDao()
    val attempts = UserDataDatabase.get(context).attemptLogDao()
    val russian = catalog.subjectId("rus") ?: return@withContext emptyList()
    val passages = RussianPassages.load(context).byProblem
    val missedIds = attempts.recentMistakeProblemIds()
    val byId = missedIds.chunked(400).flatMap { catalog.getReviewableProblemTypes(russian, it) }.associateBy { it.id }
    val types = catalog.getTypesBySubject(russian).filter { it.number in 1..26 }.associateBy { it.id }
    val seen = (attempts.attemptedRussianProblemIds() + missedIds).toHashSet()
    val problems = missedIds.mapNotNull(byId::get).groupBy { it.typeId }.mapNotNull { (id, mistakes) ->
        val type = types[id] ?: return@mapNotNull null
        val needsText = RussianPassages.required(type.number)
        val missed = mistakes.map { it.id }.filter { !needsText || it in passages }
        if (missed.isEmpty()) return@mapNotNull null
        val fresh = if (missed.size < ROUND_SIZE) catalog.getReviewableProblemIds(id).filter { it !in seen && (!needsText || it in passages) }.shuffled()
            else emptyList()
        val chosen = shortMistakeRound(missed, fresh)
        MistakeRound(type.title, type.number, minOf(missed.size, chosen.size), problemIds = chosen)
    }

    val latest = attempts.russianWordQuizHistory().distinctBy { it.source.removePrefix("retry:") }
    val missedWords = latest.filterNot { it.correct }.map { it.source.removePrefix("retry:") }
    val words = if (missedWords.isEmpty()) emptyList() else {
        val bank = QuizBank.load(context)
        val byKey = bank.associateBy { it.key }
        val seenKeys = latest.mapTo(hashSetOf()) { it.source.removePrefix("retry:") }
        val topicBank = bank.groupBy { it.type to it.topic }
        missedWords.mapNotNull(byKey::get).groupBy { it.type to it.topic }.map { (topic, mistakes) ->
            val fresh = topicBank[topic].orEmpty().filterNot { it.key in seenKeys }.shuffled()
            val chosen = shortMistakeRound(mistakes, fresh)
            MistakeRound(topic.second, topic.first, minOf(mistakes.size, chosen.size), wordKeys = chosen.map { it.key })
        }
    }
    (problems + words).sortedByDescending { it.mistakeCount }
}

@Composable
internal fun MistakeQuizPicker(
    contentPadding: PaddingValues,
    onBack: () -> Unit,
    onProblems: (String, List<Long>) -> Unit,
    onWords: (Int, List<String>) -> Unit,
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var reload by remember { mutableIntStateOf(0) }
    val state by produceState<Result<List<MistakeRound>>?>(null, lifecycle, reload) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = try {
                Result.success(loadMistakeRounds(context))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("MistakeQuiz", "Failed to load rounds", e)
                Result.failure(e)
            }
        }
    }

    Scaffold(containerColor = Bg, topBar = { SmallTitleBar("Квизы по ошибкам", onBack = onBack) }) { inner ->
        Box(Modifier.fillMaxSize().padding(inner).padding(contentPadding)) {
            val current = state
            val rounds = current?.getOrNull()
            when {
                current == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                rounds == null -> Box(Modifier.padding(20.dp)) {
                    QuizAction("Повторить загрузку") { reload++ }
                }
                rounds.isEmpty() -> Text("Квизы появятся, когда будут ошибки для повторения.",
                    color = LabelSecondary, modifier = Modifier.padding(20.dp))
                else -> SmoothLazyColumn(
                    contentPadding = PaddingValues(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(rounds) { round ->
                        AppleListRow(
                            title = "№${round.type} · ${round.title}",
                            subtitle = "В квизе ${round.size} · Из ошибок ${round.mistakeCount}",
                            onClick = {
                                if (round.problemIds.isNotEmpty()) onProblems(round.title, round.problemIds)
                                else onWords(round.type, round.wordKeys)
                            },
                        )
                    }
                }
            }
        }
    }
}
