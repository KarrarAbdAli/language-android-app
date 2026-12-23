package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable

/// One course, `<course>/course.json`: its levels and what each level holds, in order.
/// schema/course.schema.json.
@Serializable
data class Course(
    val v: Int,
    val code: String,
    val name: Localized,
    /// "in Polish"
    val nameIn: Localized,
    /// The language's own name: Polski.
    val native: String,
    /// BCP 47 tag for speech: pl-PL.
    val voice: String,
    /// "rtl" for a course written from right to left (Arabic); null means left to right.
    val dir: String? = null,
    /// Texts carry vowel marks that the learner may hide (Arabic).
    val marks: Boolean? = null,
    /// German: the article of each gender, {"m": "der", "f": "die", "n": "das", "p": "die"}.
    val art: Map<String, String>? = null,
    /// The accents a learner can choose between (English: en-GB, en-US); the first is `voice`.
    val accents: List<String>? = null,
    /// Letters to offer on a keyboard row.
    val letters: String,
    /// Numbers said in front of scene words, from 1.
    val numbers: List<String>,
    val levels: List<CourseLevel>,
) {
    /// The level to open for a learner who last chose [wanted]: a course still being written may have nothing there yet,
    /// so the nearest level below it that has lessons.
    fun openLevel(wanted: Level): Level {
        val at = levels.indexOfFirst { it.id == wanted }.coerceAtLeast(0)
        return (levels.take(at + 1).lastOrNull { it.started } ?: levels.firstOrNull { it.started })?.id ?: wanted
    }
}

@Serializable
data class CourseLevel(
    val id: Level,
    /// What a learner can do after this level.
    val can: Localized,
    val vocabulary: List<UnitEntry>,
    val grammar: List<GrammarEntry>,
    val exams: List<ExamEntry>,
    val listening: List<LessonEntry>,
    val reading: List<LessonEntry>,
    val speaking: List<LessonEntry>,
    val writing: List<LessonEntry>,
    val words: List<WordListEntry>,
    /// Different words in the lists and on the scenes.
    val wordCount: Int? = null,
) {
    /// Something of the level can be opened (a level still being written only has its plan).
    val started: Boolean get() = words.isNotEmpty() || vocabulary.any { it.open }
}

/// A picture scene or the alphabet. Open means `units/<id>.json` exists; a closed entry is planned.
@Serializable
data class UnitEntry(
    val id: String,
    val open: Boolean,
    val title: String? = null,
    val t: Localized? = null,
)

@Serializable
data class GrammarEntry(
    val id: String,
    val name: Localized,
    /// A short example.
    val ex: String,
    val open: Boolean,
    /// A lesson page (`lessons/<id>.json`).
    val lesson: Boolean? = null,
    /// Else a lab on this scene.
    val unit: String? = null,
)

@Serializable
data class ExamEntry(
    val id: String,
    val title: Localized,
    /// `exams/<id>.json` exists.
    val open: Boolean,
)

@Serializable
data class LessonEntry(
    val id: String,
    val title: String,
    val t: Localized,
    /// `lessons/<id>.json` exists.
    val open: Boolean,
    val about: Localized? = null,
    val thumb: String? = null,
    /// About how many minutes.
    val min: Int? = null,
)

@Serializable
data class WordListEntry(
    val id: String,
    /// Topic number in the official word list.
    val kb: String,
    val title: String,
    val t: Localized,
    /// Words in the list.
    val n: Int,
    /// Words with a picture card.
    val pics: Int,
)
