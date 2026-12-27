package com.daniel.ege100.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class RussianPassage(
    val source: String,
    val html: String,
    val problems: List<List<Long>>,
)

internal class RussianPassageIndex(passages: List<RussianPassage>) {
    val byProblem = passages.flatMap { passage ->
        passage.problems.map { it[0] to passage }
    }.toMap()

    // Exact text variants stay separate even if the source groups them under one ID.
    private val byTypes = passages.map { passage ->
        passage.problems.groupBy({ it[1].toInt() }, { it[0] })
    }

    fun block(types: IntRange): Map<Int, Long>? = byTypes.filter { it.keys.containsAll(types.toList()) }
        .randomOrNull()?.let { group -> types.associateWith { group.getValue(it).random() } }
}

internal object RussianPassages {
    private val lock = Mutex()
    private var index: RussianPassageIndex? = null

    fun required(type: Int) = type in 1..3 || type in 23..27

    suspend fun load(context: Context): RussianPassageIndex = lock.withLock {
        index ?: withContext(Dispatchers.IO) {
            val passages = context.assets.open("russian_passages.json").bufferedReader().use {
                Json.decodeFromString<List<RussianPassage>>(it.readText())
            }
            RussianPassageIndex(passages)
        }.also { index = it }
    }
}
