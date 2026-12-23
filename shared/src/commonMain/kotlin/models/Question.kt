package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/// One question or picture game (schema/common.schema.json, Question). `type` says which:
/// choice, gap, order, tf (TrueFalseQuestion), pic (FrameQuestion), match, sort, hear.
@Serializable(with = QuestionSerializer::class)
sealed interface Question

object QuestionSerializer : TreeSerializer<Question>("Question") {
    override fun read(json: Json, tree: JsonElement): Question =
        when (val type = tree.jsonObject["type"]?.jsonPrimitive?.content) {
            "choice" -> json.decodeFromJsonElement(ChoiceQuestion.serializer(), tree)
            "gap" -> json.decodeFromJsonElement(GapQuestion.serializer(), tree)
            "order" -> json.decodeFromJsonElement(OrderQuestion.serializer(), tree)
            "tf" -> json.decodeFromJsonElement(TrueFalseQuestion.serializer(), tree)
            "pic" -> json.decodeFromJsonElement(FrameQuestion.serializer(), tree)
            "match" -> json.decodeFromJsonElement(MatchGame.serializer(), tree)
            "sort" -> json.decodeFromJsonElement(SortGame.serializer(), tree)
            "hear" -> json.decodeFromJsonElement(HearGame.serializer(), tree)
            else -> throw SerializationException("Unknown question type $type")
        }
}

/// Choose one option. Has `q` (a question) or `s` (a sentence with a ___ gap the options fill).
@Serializable
data class ChoiceQuestion(
    val t: Localized,
    val options: List<String>,
    /// Index of the right option.
    val a: Int,
    val q: String? = null,
    val s: String? = null,
    /// Listening: lines of the story (0-based, all frames in order) to replay.
    val play: List<Int>? = null,
    val pic: Pic? = null,
    /// The options are endings only: they join the letters before the gap.
    val ending: Boolean? = null,
    val why: Localized? = null,
) : Question

/// Type the missing word.
@Serializable
data class GapQuestion(
    val s: String,
    val t: Localized,
    /// Every accepted answer.
    val a: List<String>,
    val pic: Pic? = null,
    val why: Localized? = null,
) : Question

/// Put the words in order. `words` is the right order; shuffle them to ask. `alt` holds other right
/// orders of the same words, each a whole sentence.
@Serializable
data class OrderQuestion(
    val words: List<String>,
    val alt: List<String> = emptyList(),
    val t: Localized,
    /// The tiles are the letters of one word, written together (the Arabic letters lessons).
    val join: Boolean? = null,
) : Question

@Serializable
data class TrueFalseQuestion(
    val q: String,
    val t: Localized,
    val a: Boolean,
    val play: List<Int>? = null,
    val why: Localized? = null,
) : Question

/// Listening: pick the picture. `options` are frames of the story, from 0.
@Serializable
data class FrameQuestion(
    val q: String,
    val t: Localized,
    val options: List<Int>,
    val a: Int,
    val play: List<Int>? = null,
) : Question

/// Tap a word, then its picture.
@Serializable
data class MatchGame(
    val pairs: List<MatchPair>,
) : Question

@Serializable
data class MatchPair(
    val text: String,
    val t: Localized,
    val pic: Pic,
)

/// Put each picture into its bin.
@Serializable
data class SortGame(
    val bins: List<SortBin>,
    val items: List<SortItem>,
) : Question

@Serializable
data class SortBin(
    val w: String,
    val t: Localized,
    val g: Gender? = null,
)

@Serializable
data class SortItem(
    val text: String,
    val t: Localized,
    val pic: Pic,
    /// Index of the right bin.
    val bin: Int,
)

/// Hear a sentence, tap the right picture.
@Serializable
data class HearGame(
    val say: String,
    val t: Localized,
    val options: List<Pic>,
    val a: Int,
) : Question
