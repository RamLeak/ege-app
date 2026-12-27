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
import kotlinx.coroutines.sync.withLock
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

internal object QuizBank {
    private val lock = kotlinx.coroutines.sync.Mutex()
    private var cached: List<QuizWord>? = null

    suspend fun load(context: Context): List<QuizWord> = lock.withLock {
        cached ?: withContext(Dispatchers.Default) {
            val words = quizBank(AccentWordsRepository.load(context).categories,
                requireNotNull(WordBlanksRepository.loadType(context, 9)).words)
            val gaps = (10..12).flatMap { type ->
                WordBlanksRepository.loadType(context, type)?.words.orEmpty().mapNotNull { item ->
                    val options = WordBlankChoices.choicesFor(item.answer)
                    if (options.size < 2 || item.masked.replace("..", item.answer) != item.full) null
                    else QuizWord(item.full, quizTitles.getValue(type), "t$type", item.masked, item.answer, options)
                }
            }
            val paronyms = ParonymsRepository.load(context).filter { it.wrong_word.lowercase() != it.correct_word.lowercase() }
                .map { item ->
                    QuizWord("${item.wrong_word.lowercase()}/${item.correct_word.lowercase()}",
                        "Паронимы", "paronym", item.sentence, item.correct_word,
                        listOf(item.correct_word, item.wrong_word.lowercase()).sorted())
                }
            val pleonasms = PleonasmsRepository.load(context).mapNotNull { item ->
                val options = Regex("[А-Яа-яЁё]+(?:-[А-Яа-яЁё]+)*")
                    .findAll(item.sentence.lowercase()).map { it.value }.distinct().toList()
                if (item.extra_word.lowercase() !in options) null
                else QuizWord(item.extra_word.lowercase(), "Лишнее слово", "pleonasm", item.sentence,
                    item.extra_word.lowercase(), options)
            }
            val forms = CollocationsRepository.load(context).mapNotNull { item ->
                val prompt = item.items.getOrNull(item.wrong_index) ?: return@mapNotNull null
                val correct = item.correct_answers.firstOrNull() ?: return@mapNotNull null
                QuizWord(item.wrong_word_in_phrase.lowercase(), "Формы слов", "grammar_form", prompt,
                    correct, emptyList(), item.correct_answers.toSet())
            }
            (words + paronyms + pleonasms + forms + gaps).distinctBy { it.key }
        }.also { cached = it }
    }
}

internal data class Mark(val question: QuizWord, val answer: String) {
    val right get() = question.answerVariants.any { expected ->
        expected.equals(answer.trim(), ignoreCase = question.type != 4)
    }
}

internal class QuizViewModel(app: Application) : AndroidViewModel(app) {
    var lists by mutableStateOf<Map<String, Set<String>>>(emptyMap())
        private set

    fun saveList(name: String) {
        val title = name.trim().take(40)
        if (title.isBlank() || picked.isEmpty()) return
        val words = picked
        lists = lists + (title to words)
        viewModelScope.launch { UserStatsStore.saveQuizList(getApplication(), title, words) }
    }

    fun openList(name: String) {
        val keys = lists[name] ?: return
        pick(keys.intersect(bank.map { it.key }.toSet()).take(50).toSet())
    }

    var picked by mutableStateOf<Set<String>>(emptySet())
        private set

    fun pick(keys: Set<String>) {
        if (keys.size > 50) return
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
    private var retry = false

    fun initialize(daily: Boolean, mistakeKeys: List<String>? = null) {
        if (initialized) return
        error = null
        initialized = true
        viewModelScope.launch {
            val ctx = getApplication<Application>()
            try {
                val words = QuizBank.load(ctx)
                check(words.isNotEmpty())
                if (mistakeKeys != null) {
                    val byKey = words.associateBy { it.key }
                    start(mistakeKeys.mapNotNull(byKey::get), false, repeatErrors = true)
                } else if (daily) {
                    val (history, midnight) = practiceWindow(ctx)
                    val accents = AccentErrorsStore.snapshot(ctx)
                    val gaps = WordBlankErrorsStore.getAll(ctx)[9].orEmpty()
                    val missed = words.filter { it.word in accents || it.prompt in gaps }.map { it.key }.toSet()
                    val goal = AppSettingsStore.snapshot(ctx).practiceGoal
                    start(withContext(Dispatchers.Default) {
                        dailyWords(words, history, midnight, missed, goal = goal, extraTypes = true)
                    }, false)
                }
                picked = UserStatsStore.quizWords(ctx).intersect(words.map { it.key }.toSet())
                lists = UserStatsStore.savedQuizzes(ctx)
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

    fun start(questions: List<QuizWord>, control: Boolean, repeatErrors: Boolean = false) {
        if (saving) return
        error = null
        exam = control
        retry = repeatErrors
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
        if (saving || checked || q != current || answer.isBlank() || (q.options.isNotEmpty() && answer !in q.options)) return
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
                    source = if (retry) "retry:${q.key}" else q.key,
                ))
                marks = marks + mark
                checked = !exam
                if (!mark.right) {
                    when (q.type) {
                        4 -> {
                            AccentErrorsStore.recordError(ctx, q.word)
                            SrsRepository.addCardOnMistake(ctx, q.word, "accent", q.category)
                        }
                        5 -> SrsRepository.addCardOnMistake(ctx, q.word, "paronym", "paronym")
                        6 -> SrsRepository.addCardOnMistake(ctx, q.word, "pleonasm", "pleonasm")
                        in 9..12 -> {
                            WordBlankErrorsStore.recordError(ctx, q.type, q.prompt)
                            SrsRepository.addCardOnMistake(ctx, q.word, "word_blank", q.category)
                        }
                    }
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
