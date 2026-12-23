package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/// A vocabulary unit, `<course>/units/<id>.json`: a picture scene with numbered words, or the alphabet.
/// schema/unit.schema.json. (Named CourseUnit because Kotlin already has a `Unit`.)
@Serializable(with = CourseUnitSerializer::class)
sealed interface CourseUnit {
    val id: String
    val level: Level
    /// The unit's name in the course language: "Na targu".
    val title: String
}

object CourseUnitSerializer : TreeSerializer<CourseUnit>("CourseUnit") {
    override fun read(json: Json, tree: JsonElement): CourseUnit =
        when (val kind = tree.jsonObject["kind"]?.jsonPrimitive?.content) {
            "scene" -> json.decodeFromJsonElement(SceneUnit.serializer(), tree)
            "alphabet" -> json.decodeFromJsonElement(AlphabetUnit.serializer(), tree)
            else -> throw SerializationException("Unknown unit kind $kind")
        }
}

/// A painted scene with numbered words.
@Serializable
data class SceneUnit(
    override val id: String,
    val kind: String,
    override val level: Level,
    /// Order in the course.
    val n: Int,
    override val title: String,
    val t: Localized,
    val img: String,
    val thumb: String,
    val alt: Localized,
    /// The grammar lab on this scene: gender, whatis, numbers, hadha (Arabic) ...
    val grammar: String,
    val items: List<SceneItem>,
) : CourseUnit

/// One numbered word on a scene. Its number is its index + 1.
@Serializable
data class SceneItem(
    val w: String,
    val t: Localized,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
    /// English: the article tag ("a", "an", "" for none).
    val a: String? = null,
    /// English: the American word, where it differs; the other country's word after the swap.
    val us: String? = null,
    val alt: String? = null,
    /// Dot position: percent of the picture width.
    val x: Double,
    /// Percent of the picture height.
    val y: Double,
    val g: Gender? = null,
    val plural: Boolean? = null,
    /// Where the label line points, when not at the dot.
    val lx: Double? = null,
    val ly: Double? = null,
    /// How much of the picture a close-up shows (0 to 1), for a word with no `box`.
    val zoom: Double? = null,
    /// The thing under the dot: [left, top, right, bottom] in percent of the picture. A close-up
    /// centres on it and zooms until the whole thing fits (`lens`).
    val box: List<Double>? = null,
    /// A memory hint. Show it only in the learner's own language (`only`), never the English instead.
    val hint: Localized? = null,
)

@Serializable
data class AlphabetUnit(
    override val id: String,
    val kind: String,
    override val level: Level,
    val n: Int,
    override val title: String,
    val t: Localized,
    val intro: Localized,
    val letters: List<Letter>,
    val pairs: List<Letter>,
) : CourseUnit

@Serializable
data class Letter(
    val l: String,
    /// How the letter is said.
    val name: String,
    val w: String,
    val t: Localized,
    val sound: Localized,
    /// The letter's name in Latin letters (Arabic: "bāʾ").
    val rom: String? = null,
    /// A letter English does not have.
    val special: Boolean? = null,
    /// The example word's picture, as a word list shows it.
    val pic: SceneWordRef? = null,
    val img: String? = null,
    val num: String? = null,
    val sw: String? = null,
) {
    val card: PictureCard
        get() = when {
            pic != null -> PictureCard.Scene(pic)
            img != null -> PictureCard.Painting(img)
            num != null -> PictureCard.Number(num)
            sw != null -> PictureCard.Swatch(sw)
            else -> PictureCard.None
        }
}

/// With the American accent: the American word first, as in word lists.
fun SceneUnit.american(): SceneUnit = copy(items = items.map { it ->
    if (it.us == null) it
    else it.copy(w = it.us, alt = it.w, us = null, a = if (it.a == "a" || it.a == "an") Article.of(it.us) else it.a)
})
