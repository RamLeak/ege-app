package com.daniel.ege100.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

@Serializable
internal data class RussianExamDraft(
    val problems: List<Long>,
    val startedAt: Long,
    val index: Int = 0,
    val answers: Map<Long, ProblemDraft> = emptyMap(),
    val flagged: Set<Long> = emptySet(),
    val submittedAt: Long? = null,
)

private val Context.examDraftPreferences by preferencesDataStore("russian_exam_drafts")

internal object RussianExamDraftStore {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    suspend fun load(context: Context, key: String): RussianExamDraft? = lock.withLock {
        val raw = context.examDraftPreferences.data.first()[stringPreferencesKey(key)] ?: return@withLock null
        runCatching { Json.decodeFromString<RussianExamDraft>(raw) }.getOrNull()
    }

    fun enqueue(context: Context, key: String, draft: RussianExamDraft) {
        scope.launch {
            try {
                write(context, key, draft)
            } catch (error: IOException) {
                android.util.Log.e("RussianExamDraft", "Could not save exam draft", error)
            }
        }
    }

    suspend fun write(context: Context, key: String, draft: RussianExamDraft?) = lock.withLock {
        context.examDraftPreferences.edit {
            val preference = stringPreferencesKey(key)
            if (draft == null) it.remove(preference) else it[preference] = Json.encodeToString(draft)
        }
    }
}
