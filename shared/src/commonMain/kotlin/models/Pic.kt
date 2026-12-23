package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/// A picture in a lesson (schema/common.schema.json, Pic): a painting, the part of a scene around one
/// of its words, a striped flag, or a colour swatch.
@Serializable(with = PicSerializer::class)
sealed interface Pic {
    data class SceneWord(val unit: String, val word: String) : Pic
    data class Flag(val colors: List<String>, val vertical: Boolean) : Pic
    data class Color(val hex: String) : Pic
}

object PicSerializer : TreeSerializer<Pic>("Pic") {
    override fun read(json: Json, tree: JsonElement): Pic {
        val c = tree.jsonObject
        return when {
            "img" in c -> json.decodeFromJsonElement(PaintedPic.serializer(), tree)
            "u" in c -> Pic.SceneWord(c.getValue("u").jsonPrimitive.content, c.getValue("w").jsonPrimitive.content)
            "flag" in c -> Pic.Flag(
                json.decodeFromJsonElement(ListSerializer(String.serializer()), c.getValue("flag")),
                c["v"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
            "color" in c -> Pic.Color(c.getValue("color").jsonPrimitive.content)
            else -> throw SerializationException("A picture with no img, u, flag or color")
        }
    }
}

/// A painted picture, optionally zoomed to one point.
@Serializable
data class PaintedPic(
    val img: String,
    val focus: Focus? = null,
) : Pic

/// A word or phrase and its meaning.
@Serializable
data class Gloss(
    val w: String,
    val t: Localized,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
)
