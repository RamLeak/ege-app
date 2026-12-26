package com.daniel.ege100.ui.quiz

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.daniel.ege100.data.*
import com.daniel.ege100.srs.SrsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

internal data class PracticeWindow(val history: List<QuizHistory>, val midnight: Long)

internal suspend fun practiceWindow(context: Context): PracticeWindow {
    val day = LocalDate.now().atStartOfDay(ZoneId.systemDefault())
    val attempts = UserDataDatabase.get(context).attemptLogDao()
        .russianPracticeSince(day.minusDays(14).toInstant().toEpochMilli())
    return PracticeWindow(attempts, day.toInstant().toEpochMilli())
}

internal fun quizBank(categories: List<AccentCategory>, blanks: List<WordBlank>): List<QuizWord> {
    val accents = categories.flatMap { group ->
        group.words.map { item ->
            val w = item.word
            val answer = w.replaceRange(item.stressed_index, item.stressed_index + 1,
                w[item.stressed_index].uppercase())
            QuizWord(w, group.title, group.id, w.replace('ё', 'е'), answer, stressOptions(w))
        }
    }.groupBy { it.word }.values.mapNotNull { variants ->
        // Homographs such as отзыв require a sentence to disambiguate.
        variants.first().takeIf { q ->
            variants.all { it.correct == q.correct } && q.correct in q.options && q.options.size > 1
        }
    }
    val words = blanks.filter { it.answer.length == 1 && it.masked.replace("..", it.answer) == it.full }
        .distinctBy { it.full } // Match the first gap used by SRS review.
        .associateBy { it.full }
    return accents + spellingTopics.flatMap { (topic, allowed) ->
        allowed.mapNotNull { word ->
            val gap = words[word] ?: return@mapNotNull null
            val choices = WordBlankChoices.choicesFor(gap.answer)
            if (choices.size < 2) return@mapNotNull null
            QuizWord(word, topic, "t9", gap.masked, gap.answer, choices)
        }
    }
}

internal data class Mark(val question: QuizWord, val answer: String) {
    val right get() = answer == question.correct
}

internal class QuizViewModel(app: Application) : AndroidViewModel(app) {
    var picked by mutableStateOf<Set<String>>(emptySet())
        private set

    fun pick(keys: Set<String>) {
        if (keys.size > 20) return
        picked = keys
        viewModelScope.launch { UserStatsStore.saveQuizWords(getApplication(), keys) }
    }

    var bank by mutableStateOf<List<QuizWord>>(emptyList())
        private set
    var round by mutableStateOf<List<QuizWord>>(emptyList())
        private set
    var marks by mutableStateOf<List<Mark>>(emptyList())
        private set
    var checked by mutableStateOf(false)
        private set
    var exam by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    val current get() = round.getOrNull(marks.size - if (checked) 1 else 0)
    private var initialized = false
    private var started = 0L

    fun initialize(daily: Boolean) {
        if (initialized) return
        error = null
        initialized = true
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                val words = withContext(Dispatchers.Default) {
                    quizBank(AccentWordsRepository.load(ctx).categories,
                        requireNotNull(WordBlanksRepository.loadType(ctx, 9)).words)
                }
                check(words.isNotEmpty())
                if (daily) {
                    val (history, midnight) = practiceWindow(ctx)
                    val accents = AccentErrorsStore.snapshot(ctx)
                    val gaps = WordBlankErrorsStore.getAll(ctx)[9].orEmpty()
                    val missed = words.filter { it.word in accents || it.prompt in gaps }.map { it.key }.toSet()
                    start(withContext(Dispatchers.Default) { dailyWords(words, history, midnight, missed) }, false)
                }
                picked = UserStatsStore.quizWords(ctx).intersect(words.map { it.key }.toSet())
                bank = words
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Quiz", "Loading words", e)
                error = "Не удалось открыть словари"
                initialized = false
            }
        }
    }

    fun start(questions: List<QuizWord>, control: Boolean) {
        if (saving) return
        error = null
        exam = control
        checked = false
        marks = emptyList()
        round = questions
        started = android.os.SystemClock.elapsedRealtime()
    }

    fun next() {
        checked = false
        started = android.os.SystemClock.elapsedRealtime()
    }

    fun submit(q: QuizWord, answer: String) {
        if (saving || checked || q != current || answer !in q.options) return
        saving = true
        error = null
        val mark = Mark(q, answer)
        val ctx = getApplication<Application>()
        val elapsed = android.os.SystemClock.elapsedRealtime() - started
        viewModelScope.launch {
            try {
                UserDataDatabase.get(ctx).attemptLogDao().insert(AttemptLogEntity(
                    problemId = null, subject = "rus", typeNumber = q.type, subtypeId = null,
                    isCorrect = mark.right, durationMs = elapsed, timestamp = System.currentTimeMillis(),
                    source = q.key,
                ))
                marks = marks + mark
                checked = !exam
                if (!mark.right) {
                    if (q.type == 4) AccentErrorsStore.recordError(ctx, q.word)
                    else WordBlankErrorsStore.recordError(ctx, 9, q.prompt)
                    SrsRepository.addCardOnMistake(ctx, q.word,
                        if (q.type == 4) "accent" else "word_blank", q.category)
                }
                UserStatsStore.recordAttempt(ctx, "rus", q.type, null, mark.right)
                if (mark.right) UserStatsStore.incrementTrainerWordsLearned(ctx)
                StreakStore.onProblemSolved(ctx)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("Quiz", "Saving answer", e)
                error = if (marks.lastOrNull() == mark) "Не все данные статистики сохранены"
                    else "Ответ не сохранён. Попробуй ещё раз."
            } finally {
                saving = false
                if (exam) started = android.os.SystemClock.elapsedRealtime()
            }
        }
    }
}
