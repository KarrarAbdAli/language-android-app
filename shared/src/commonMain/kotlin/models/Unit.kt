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
    val level: Level,
    /// Order in the course.
    val n: Int,
    override val title: String,
    val t: Localized,
    val img: String,
    val thumb: String,
    val alt: Localized,
    /// The grammar lab on this scene: gender, whatis or numbers.
    val grammar: String,
    val items: List<SceneItem>,
) : CourseUnit

/// One numbered word on a scene. Its number is its index + 1.
@Serializable
data class SceneItem(
    val w: String,
    val t: Localized,
    /// Dot position: percent of the picture width.
    val x: Double,
    /// Percent of the picture height.
    val y: Double,
    val g: Gender? = null,
    val plural: Boolean? = null,
    /// Where the label line points, when not at the dot.
    val lx: Double? = null,
    val ly: Double? = null,
    /// How much of the picture a close-up shows (0 to 1).
    val zoom: Double? = null,
    /// A memory hint. Show it only in the learner's own language (`only`), never the English instead.
    val hint: Localized? = null,
)

@Serializable
data class AlphabetUnit(
    override val id: String,
    val kind: String,
    val level: Level,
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
    /// A letter English does not have.
    val special: Boolean? = null,
)
