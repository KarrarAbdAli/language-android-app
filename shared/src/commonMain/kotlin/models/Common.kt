package com.karrarabdali.languages.models

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.buildClassSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement

// The shared building blocks of every course file: schema/common.schema.json in the website repo.
// These model files use Kotlin and kotlinx.serialization only, so tools/check-models.sh can test
// them against the data. They mirror the iOS app's LanguageApp/Models, type for type.

/// How the app reads course files: keys the models do not know are left out, as Swift's Codable does.
val CourseJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
}

/// One text in the learner's base languages, keyed by language code: `{"en": "seller", "uk": "продавець"}`.
/// English is always there; show the learner's language and fall back to English.
@Serializable(with = LocalizedSerializer::class)
data class Localized(val texts: Map<String, String>) {
    /// The text in `lang`, or English.
    operator fun invoke(lang: String): String = texts[lang] ?: texts["en"] ?: ""

    /// The text in `lang` only, for texts that make no sense in another language (memory hints).
    fun only(lang: String): String? = texts[lang]
}

object LocalizedSerializer : KSerializer<Localized> {
    private val map = MapSerializer(String.serializer(), String.serializer())

    @OptIn(ExperimentalSerializationApi::class)
    override val descriptor: SerialDescriptor = SerialDescriptor("Localized", map.descriptor)

    override fun deserialize(decoder: Decoder): Localized {
        val texts = map.deserialize(decoder)
        if (texts["en"] == null) throw SerializationException("A translation map has no \"en\".")
        return Localized(texts)
    }

    override fun serialize(encoder: Encoder, value: Localized) = map.serialize(encoder, value.texts)
}

/// A CEFR level.
@Serializable
enum class Level {
    @SerialName("A1") A1,
    @SerialName("A2") A2,
    @SerialName("B1") B1,
    @SerialName("B2") B2,
    @SerialName("C1") C1,
    @SerialName("C2") C2;

    val rawValue: String get() = name

    companion object {
        fun from(raw: String?): Level? = entries.firstOrNull { it.name == raw }
    }
}

/// Grammatical gender: masculine, feminine, neuter, or p for a plural-only word.
@Serializable
enum class Gender(val rawValue: String) {
    @SerialName("m") M("m"),
    @SerialName("f") F("f"),
    @SerialName("n") N("n"),
    @SerialName("p") P("p");

    companion object {
        fun from(raw: String?): Gender? = entries.firstOrNull { it.rawValue == raw }
    }
}

/// The point of a picture to show, and how far to zoom in (1 shows the whole picture).
@Serializable
data class Focus(
    val x: Double,
    val y: Double,
    val z: Double,
)

/// Reads a value from its JSON tree: for the course types that pick their shape by a key (`type`,
/// `kind`) or by which keys they have, as the Swift models' `init(from:)` do. Read only.
abstract class TreeSerializer<T>(name: String) : KSerializer<T> {
    override val descriptor: SerialDescriptor = buildClassSerialDescriptor(name)

    abstract fun read(json: Json, tree: JsonElement): T

    override fun deserialize(decoder: Decoder): T {
        val input = decoder as? JsonDecoder ?: throw SerializationException("${descriptor.serialName} reads JSON only")
        return read(input.json, input.decodeJsonElement())
    }

    override fun serialize(encoder: Encoder, value: T): Unit =
        throw SerializationException("${descriptor.serialName} is read only")
}
