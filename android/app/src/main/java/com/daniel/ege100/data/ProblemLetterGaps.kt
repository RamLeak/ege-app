package com.daniel.ege100.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import java.security.MessageDigest

@Serializable
internal data class LetterGap(
    val id: String,
    @SerialName("masked_word") val word: String,
    @SerialName("span_start") val start: Int,
    @SerialName("span_end_exclusive") val end: Int,
    @SerialName("answer_length") val length: Int,
)

@Serializable
internal data class LetterRow(
    @SerialName("row_number") val number: Int,
    @SerialName("source_text") val text: String,
    val gaps: List<LetterGap>,
)

@Serializable
internal data class LetterTask(
    @SerialName("problem_id") val problemId: Long,
    @SerialName("type_number") val type: Int,
    @SerialName("source_fingerprint") val fingerprint: String,
    val status: String,
    @SerialName("intro_html") val intro: String = "",
    val rows: List<LetterRow> = emptyList(),
    @SerialName("expected_answers") val answers: Map<String, String> = emptyMap(),
) {
    val gaps get() = rows.flatMap { it.gaps }

    fun matches(problem: ProblemEntity): Boolean {
        if (status != "supported" || problemId != problem.id || rows.isEmpty()) return false
        val digest = MessageDigest.getInstance("SHA-256")
            .digest((problem.statementHtml + '\u0000' + problem.answer.orEmpty()).toByteArray())
            .joinToString("") { "%02x".format(it) }
        return digest == fingerprint && rows.all { row ->
            row.gaps.isNotEmpty() && row.gaps.zipWithNext().all { (a, b) -> a.end <= b.start } &&
                row.gaps.all { it.start >= 0 && it.end in (it.start + 1)..row.text.length &&
                    answers[it.id]?.length == it.length }
        }
    }
}

internal data class LetterReview(val correct: Int, val wrongIds: Set<String>, val unanswered: Int)

internal fun LetterTask.review(values: Map<String, String>): LetterReview {
    val filled = answers.filterKeys { it in values }
    val wrong = filled.keys.filterTo(linkedSetOf()) { id ->
        val value = values.getValue(id)
        (if (value == "∅") "" else value) != filled[id]
    }
    return LetterReview(filled.size - wrong.size, wrong, answers.size - filled.size)
}

internal const val PROBLEM_LETTER_CARD = "problem_letter"

internal data class LetterCardPrompt(val masked: String, val expected: String, val type: Int)

@Serializable
internal data class LetterTaskFile(val version: Int, val entries: List<LetterTask>)

internal object ProblemLetterGaps {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private var entries: Map<Long, LetterTask>? = null

    suspend fun find(context: Context, problem: ProblemEntity, type: Int): LetterTask? =
        withContext(Dispatchers.IO) {
            load(context)[problem.id]?.takeIf { it.type == type && it.matches(problem) }
        }

    suspend fun cardPrompt(context: Context, key: String): LetterCardPrompt? {
        val parts = key.split(':', limit = 2)
        val problemId = parts.firstOrNull()?.toLongOrNull() ?: return null
        val id = parts.getOrNull(1) ?: return null
        val task = load(context)[problemId]?.takeIf { it.status == "supported" } ?: return null
        val gap = task.gaps.firstOrNull { it.id == id } ?: return null
        val answer = task.answers[id] ?: return null
        return LetterCardPrompt(gap.word, answer.ifEmpty { "∅" }, task.type)
    }

    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    private suspend fun load(context: Context): Map<Long, LetterTask> = withContext(Dispatchers.IO) {
        lock.withLock {
            entries ?: (try {
                context.assets.open("problem_letter_gaps.json").buffered().use { input ->
                    val file = json.decodeFromStream<LetterTaskFile>(input)
                    if (file.version == 1) file.entries.associateBy { it.problemId } else emptyMap()
                }
            } catch (e: java.io.IOException) {
                android.util.Log.w("ProblemLetterGaps", "Could not read the task markup", e)
                emptyMap()
            } catch (e: kotlinx.serialization.SerializationException) {
                android.util.Log.w("ProblemLetterGaps", "Invalid task markup", e)
                emptyMap()
            }).also { entries = it }
        }
    }
}
