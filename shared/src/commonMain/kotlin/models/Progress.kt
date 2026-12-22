package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable

/// A learner's progress in one course (schema/progress.schema.json). The same model the website keeps
/// in the browser, so that with accounts the server can keep one copy for the website and every app.
@Serializable
data class Progress(
    /// Keyed by unit id.
    val units: Map<String, UnitProgress> = emptyMap(),
    /// Keyed by `<unit id>:<word>` for scene words and `w:<list id>:<word>` for word lists.
    val words: Map<String, WordProgress> = emptyMap(),
    /// Keyed by lesson id.
    val lessons: Map<String, LessonProgress> = emptyMap(),
    /// Keyed by exam id.
    val exams: Map<String, ExamProgress> = emptyMap(),
    /// The days the learner practised, for the streak: the local date (yyyy-MM-dd) to how many things
    /// were practised that day. The last 60 days only.
    val days: Map<String, Int> = emptyMap(),
)

@Serializable
data class UnitProgress(
    /// Every word of the scene was heard.
    val listen: Boolean? = null,
    val cover: Boolean? = null,
    val grammar: Boolean? = null,
    /// Best stars per game.
    val games: Map<String, Int>? = null,
)

@Serializable
data class WordProgress(
    /// Spaced repetition box: 0 missed or new, 5 known well.
    val box: Int,
    val seen: Int,
    /// Last seen, ms since 1970.
    val t: Long? = null,
)

@Serializable
data class LessonProgress(
    /// Steps done.
    val steps: Map<String, Boolean>,
    val done: Boolean? = null,
    /// Best stars.
    val best: Int? = null,
)

@Serializable
data class ExamProgress(
    val best: Double,
    val last: Double? = null,
    val t: Long? = null,
    /// A full practice test: the best score on its scale (IELTS band 1 to 9, TOEFL 1 to 6). A SIELE-style
    /// test keeps none: its `best` is the share of its points, as on the website.
    val band: Double? = null,
    /// ielts or toefl
    val scale: String? = null,
)
