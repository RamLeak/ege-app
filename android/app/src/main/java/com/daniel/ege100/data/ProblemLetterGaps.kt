package com.daniel.ege100.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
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

@Serializable
internal data class LetterTaskFile(val version: Int, val entries: List<LetterTask>)

internal object ProblemLetterGaps {
    private val lock = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private var entries: Map<Long, LetterTask>? = null

    suspend fun find(context: Context, problem: ProblemEntity, type: Int): LetterTask? =
        withContext(Dispatchers.IO) {
            lock.withLock {
                if (entries == null) {
                    entries = try {
                        val raw = context.assets.open("problem_letter_gaps.json").bufferedReader().use { it.readText() }
                        val file = json.decodeFromString<LetterTaskFile>(raw)
                        if (file.version == 1) file.entries.associateBy { it.problemId } else emptyMap()
                    } catch (e: Exception) {
                        android.util.Log.w("ProblemLetterGaps", "Could not read the task markup", e)
                        emptyMap()
                    }
                }
                entries?.get(problem.id)
            }?.takeIf { it.type == type && it.matches(problem) }
        }
}
