package com.karrarabdali.languages.data

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.karrarabdali.languages.models.*
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/// The progress store of the screen tree, as `.environment(progress)` in the iOS app.
val LocalProgressStore = compositionLocalOf<ProgressStore> { error("No ProgressStore") }

/// The learner's progress, saved on the device in the website's progress model (models/Progress.kt).
/// With accounts it will also be saved on the server.
class ProgressStore(course: String = "pl") {
    private val file = "${Platform.dataDir}/progress-$course.json"

    var progress by mutableStateOf(
        Files.readText(file)?.let { runCatching { CourseJson.decodeFromString(Progress.serializer(), it) }.getOrNull() } ?: Progress()
    )
        private set

    // MARK: Recording

    /// A word of a scene was heard. When every word was, the scene counts as listened to.
    fun heard(unit: String, word: String, of: Int) {
        bump("$unit:$word")
        val heard = progress.words.keys.count { it.startsWith("$unit:") }
        if (heard >= of) updateUnit(unit) { it.copy(listen = true) }
        save()
    }

    fun finishScene(unit: String) {
        updateUnit(unit) { it.copy(listen = true) }
        practised()
        save()
    }

    /// A word answered in a game. Right moves it up a box, wrong puts it back in box 0, so missed
    /// words come back first (spaced repetition, as on the website).
    fun mark(unit: String, word: String, right: Boolean) {
        val key = "$unit:$word"
        val entry = progress.words[key] ?: WordProgress(box = 0, seen = 0)
        val next = entry.copy(seen = entry.seen + 1, box = if (right) minOf(entry.box + 1, 5) else 0, t = now())
        progress = progress.copy(words = progress.words + (key to next))
        practised()
        save()
    }

    /// A whole round of "Cover and say".
    fun finishCover(unit: String) {
        updateUnit(unit) { it.copy(cover = true) }
        practised()
        save()
    }

    /// The best stars of a game of a scene: find, name or spell.
    fun finishGame(game: String, unit: String, stars: Int) {
        updateUnit(unit) {
            val games = it.games ?: emptyMap()
            it.copy(games = games + (game to maxOf(games[game] ?: 0, stars)))
        }
        practised()
        save()
    }

    fun finishGrammar(unit: String) {
        updateUnit(unit) { it.copy(grammar = true) }
        practised()
        save()
    }

    /// A word of a word list was heard.
    fun heard(list: String, word: String) {
        bump("w:$list:$word")
        save()
    }

    fun markList(list: String, words: List<String>) {
        for (word in words) if (progress.words["w:$list:$word"] == null) bump("w:$list:$word")
        save()
    }

    fun finishLesson(id: String, stars: Int) {
        val lesson = progress.lessons[id] ?: LessonProgress(steps = emptyMap())
        val next = lesson.copy(done = true, best = maxOf(lesson.best ?: 0, stars))
        progress = progress.copy(lessons = progress.lessons + (id to next))
        practised()
        save()
    }

    /// `band` and `scale`: a full practice test also keeps its best score on the test's own scale. A
    /// SIELE-style or TCF-style test (scale "siele", "tcf") keeps its share of the points only, as the website does: never a band.
    fun examScore(id: String, score: Double, band: Double? = null, scale: String? = null) {
        val exam = progress.exams[id] ?: ExamProgress(best = 0.0)
        var next = exam.copy(best = maxOf(exam.best, score), last = score, t = now())
        if (scale == "siele" || scale == "tcf") next = next.copy(band = null, scale = null)
        else if (band != null) next = next.copy(band = maxOf(exam.band ?: 0.0, band), scale = scale)
        progress = progress.copy(exams = progress.exams + (id to next))
        practised()
        save()
    }

    fun reset() {
        progress = Progress()
        save()
    }

    // MARK: Reading

    fun sceneDone(id: String): Boolean = progress.units[id]?.listen == true
    fun coverDone(id: String): Boolean = progress.units[id]?.cover == true
    fun gameStars(game: String, unit: String): Int = progress.units[unit]?.games?.get(game) ?: 0
    fun gamesDone(unit: String): Boolean = (progress.units[unit]?.games ?: emptyMap()).values.any { it > 0 }
    fun grammarDone(unit: String): Boolean = progress.units[unit]?.grammar == true
    /// The spaced repetition box of a scene word, or null for a word never practised.
    fun box(unit: String, word: String): Int? = progress.words["$unit:$word"]?.box
    fun heardWords(unit: String): Set<String> =
        progress.words.keys.filter { it.startsWith("$unit:") }.map { it.drop(unit.length + 1) }.toSet()
    fun listSeen(id: String): Int = progress.words.keys.count { it.startsWith("w:$id:") }
    fun listDone(entry: WordListEntry): Boolean = listSeen(entry.id) >= entry.n
    fun lessonDone(id: String): Boolean = progress.lessons[id]?.done == true
    fun stars(id: String): Int = progress.lessons[id]?.best ?: 0
    fun examBest(id: String): Double? = progress.exams[id]?.best
    /// A full practice test's best score on its scale, and the scale. A SIELE-style test has none: its
    /// best is a share, from `examBest`.
    fun examBand(id: String): Pair<Double, String>? {
        val e = progress.exams[id] ?: return null
        if (e.scale == "siele") return null
        return e.band?.let { it to (e.scale ?: "ielts") }
    }
    /// Scene words of these units answered wrong last time: the daily review asks them first.
    fun missed(units: List<String>): Int {
        val prefixes = units.map { "$it:" }
        return progress.words.count { (key, word) -> word.seen > 0 && word.box == 0 && prefixes.any { key.startsWith(it) } }
    }

    // MARK: Streak (as on the website)

    fun practised(on: LocalDate): Boolean = progress.days[dayKey(on)] != null
    val practisedToday: Boolean get() = practised(today())

    /// Days in a row up to today, or up to yesterday while today is still open.
    val streak: Int
        get() {
            var day = if (practisedToday) today() else today().minus(1, DateTimeUnit.DAY)
            var n = 0
            while (practised(day)) {
                n += 1
                day = day.minus(1, DateTimeUnit.DAY)
            }
            return n
        }

    /// How much of a level is done, 0 to 1: its scenes, word lists, grammar lessons, skill lessons and exams.
    fun fraction(level: CourseLevel): Double {
        var total = 0
        var done = 0
        fun count(isDone: Boolean) { total += 1; if (isDone) done += 1 }
        // Each scene counts its steps as on the website: listen, cover and say, a game, its grammar.
        level.vocabulary.filter { it.open }.forEach { unit ->
            count(sceneDone(unit.id))
            if (unit.id != "alphabet") count(coverDone(unit.id))
            count(gamesDone(unit.id))
            if (unit.id != "alphabet") count(grammarDone(unit.id))
        }
        level.words.forEach { count(listDone(it)) }
        level.grammar.filter { it.open && it.lesson == true }.forEach { count(lessonDone(it.id)) }
        (level.listening + level.reading + level.speaking + level.writing).filter { it.open }.forEach { count(lessonDone(it.id)) }
        level.exams.filter { it.open }.forEach { count(examBest(it.id) != null) }
        return if (total == 0) 0.0 else done.toDouble() / total
    }

    // MARK: Saving

    /// Something was practised today: a word answered, a step, lesson or exam finished. Keeps 60 days.
    private fun practised() {
        val key = dayKey(today())
        val days = progress.days.toMutableMap()
        days[key] = (days[key] ?: 0) + 1
        days.keys.sorted().dropLast(60).forEach { days.remove(it) }
        progress = progress.copy(days = days)
    }

    private fun bump(key: String) {
        val word = progress.words[key] ?: WordProgress(box = 0, seen = 0)
        progress = progress.copy(words = progress.words + (key to word.copy(seen = word.seen + 1, t = now())))
    }

    private fun updateUnit(unit: String, change: (UnitProgress) -> UnitProgress) {
        progress = progress.copy(units = progress.units + (unit to change(progress.units[unit] ?: UnitProgress())))
    }

    private fun save() {
        runCatching { Files.writeText(file, CourseJson.encodeToString(Progress.serializer(), progress)) }
    }

    companion object {
        fun today(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

        fun dayKey(date: LocalDate): String = date.toString()

        private fun now(): Long = Clock.System.now().toEpochMilliseconds()
    }
}
