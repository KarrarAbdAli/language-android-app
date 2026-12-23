package com.karrarabdali.languages.quiz

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.karrarabdali.languages.data.Speaker
import com.karrarabdali.languages.models.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/// Runs a set of questions: one at a time, each judged once, with a score and stars at the end.
class QuizModel(val questions: List<Question>) {
    enum class Result { Right, Wrong }

    var index by mutableStateOf(0)
        private set
    private val results = mutableStateMapOf<Int, Result>()
    /// The shown answer to a wrong question.
    var feedback by mutableStateOf<String?>(null)
        private set
    var finished by mutableStateOf(false)
        private set

    val current: Question? get() = questions.getOrNull(index)
    val result: Result? get() = results[index]
    val right: Int get() = results.values.count { it == Result.Right }
    val fraction: Double get() = if (questions.isEmpty()) 0.0 else results.size.toDouble() / questions.size

    /// Three stars for 90% right, two for 60%, one for finishing.
    val stars: Int
        get() {
            if (questions.isEmpty()) return 3
            val share = right.toDouble() / questions.size
            return if (share >= 0.9) 3 else if (share >= 0.6) 2 else 1
        }

    /// The learner answered the current question.
    fun judge(ok: Boolean, answer: String? = null) {
        if (results[index] != null) return
        results[index] = if (ok) Result.Right else Result.Wrong
        feedback = if (ok) null else answer
    }

    fun next() {
        feedback = null
        if (index + 1 < questions.size) index += 1 else finished = true
    }

    fun restart() {
        index = 0
        results.clear()
        feedback = null
        finished = false
    }
}

/// What a question may need from its lesson: the story's lines and frames to replay or show.
data class QuizContext(
    val lines: List<StoryLine> = emptyList(),
    val frames: List<StoryFrame> = emptyList(),
    val lessonImg: String? = null,
    val pitch: Map<String, Double> = emptyMap(),
    /// Each speaker's cast role, so their own recorded voice plays.
    val cast: Map<String, String> = emptyMap(),
) {
    /// The picture of frame `i`.
    fun frame(i: Int): PaintedPic? {
        val f = frames.getOrNull(i) ?: return null
        val img = f.img ?: lessonImg ?: return null
        return PaintedPic(img, f.focus)
    }
}

/// Says story lines one after another, each in its speaker's voice.
object LinePlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var task: Job? = null

    fun play(
        lines: List<StoryLine>, voice: String, pitch: Map<String, Double>, cast: Map<String, String> = emptyMap(),
        each: ((Int) -> Unit)? = null, done: (() -> Unit)? = null,
    ) {
        stop()
        task = scope.launch {
            for ((i, line) in lines.withIndex()) {
                if (!isActive) return@launch
                each?.invoke(i)
                Speaker.speak(line.text, voice, pitch[line.who] ?: 1.0, cast[line.who])
                if (!isActive) return@launch
                delay(250)
            }
            if (isActive) done?.invoke()
        }
    }

    fun stop() {
        task?.cancel()
        task = null
        Speaker.stop()
    }
}

/// Compares typed answers loosely: case, spaces and the final full stop do not count, nor do the vowel marks
/// of Arabic, which nobody types.
object Answers {
    private const val marks = ".,!?;:…\"'()[]{}-–—«»„”“/¡¿؟،؛"

    fun normalize(s: String): String =
        Arabic.bare(Markup.plain(s))
            .lowercase()
            .trim { it.isWhitespace() || it in marks }
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .joinToString(" ")

    fun same(a: String, b: String): Boolean = normalize(a) == normalize(b)

    /// Arabic written nearly right: another alif for أ إ آ, ه for ة or ي for ى. It counts, and the right
    /// spelling is shown.
    fun near(a: String, b: String): Boolean = Arabic.has(b) && !same(a, b) && Arabic.plainLetters(normalize(a)) == Arabic.plainLetters(normalize(b))
}
