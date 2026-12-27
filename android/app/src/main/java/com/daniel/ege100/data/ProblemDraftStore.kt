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

@Serializable
data class ProblemDraft(
    val answer: String = "",
    val letters: Map<String, String> = emptyMap(),
    val selectedWord: String? = null,
    val matches: String = "",
    val updatedAt: Long = 0,
    val essayChecks: Set<Int> = emptySet(),
)

private val Context.problemDrafts by preferencesDataStore("problem_drafts")

internal object ProblemDraftStore {
    private val json = Json { ignoreUnknownKeys = true }
    private val writes = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private fun key(id: Long) = stringPreferencesKey(id.toString())
    private fun decode(raw: String?): ProblemDraft? = raw?.let {
        runCatching { json.decodeFromString<ProblemDraft>(it) }.getOrNull()
    }

    suspend fun get(context: Context, id: Long): ProblemDraft? = writes.withLock {
        decode(context.problemDrafts.data.first()[key(id)])
    }

    // Writes belong to the application so leaving an exercise can’t cancel the latest edit.
    fun save(context: Context, id: Long, draft: ProblemDraft) {
        val app = context.applicationContext
        scope.launch {
            writes.withLock {
                try {
                    app.problemDrafts.edit { it[key(id)] = json.encodeToString(draft) }
                } catch (e: java.io.IOException) {
                    android.util.Log.w("ProblemDraftStore", "Could not save draft", e)
                }
            }
        }
    }

    suspend fun snapshot(context: Context): Map<Long, ProblemDraft> = writes.withLock {
        context.problemDrafts.data.first().asMap().mapNotNull { (k, raw) ->
            val id = k.name.toLongOrNull() ?: return@mapNotNull null
            val draft = decode(raw as? String) ?: return@mapNotNull null
            id to draft
        }.toMap()
    }

    suspend fun merge(context: Context, drafts: Map<Long, ProblemDraft>) = writes.withLock {
        context.problemDrafts.edit { prefs ->
            for ((id, draft) in drafts) {
                val key = key(id)
                if (draft.updatedAt > (decode(prefs[key])?.updatedAt ?: -1)) {
                    prefs[key] = json.encodeToString(draft)
                }
            }
        }
    }

    suspend fun clear(context: Context) = writes.withLock {
        context.problemDrafts.edit { it.clear() }
    }
}
