package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlin.math.abs

/// ui/<lang>.json: the interface text of the website and the app, in one base language.
/// schema/ui.schema.json. A key is a short name ("ls.questions") or the English text itself
/// ("Play the story"); `{n}`, `{lang}` and other slots are filled in.
typealias UIStrings = Map<String, UIText>

/// One interface text: plain, or forms picked by the number `{n}` (one, few, many, other ...).
@Serializable(with = UITextSerializer::class)
sealed interface UIText {
    data class Plain(val text: String) : UIText
    data class Plural(val forms: Map<String, String>) : UIText

    /// The text for the number `n` in language `lang`.
    fun text(n: Int, lang: String): String = when (this) {
        is Plain -> text
        is Plural -> forms[PluralRule.category(n, lang)] ?: forms["other"] ?: ""
    }
}

object UITextSerializer : TreeSerializer<UIText>("UIText") {
    override fun read(json: Json, tree: JsonElement): UIText {
        if (tree is JsonPrimitive && tree.isString) return UIText.Plain(tree.content)
        val forms = json.decodeFromJsonElement(MapSerializer(String.serializer(), String.serializer()), tree)
        if (forms["other"] == null) throw SerializationException("Plural forms need \"other\".")
        return UIText.Plural(forms)
    }
}

/// The CLDR plural category of a whole number, for the base languages the course has or plans.
object PluralRule {
    fun category(number: Int, lang: String): String {
        val n = abs(number)
        return when (lang) {
            "uk", "ru", "be" -> {
                val m10 = n % 10
                val m100 = n % 100
                when {
                    m10 == 1 && m100 != 11 -> "one"
                    m10 in 2..4 && m100 !in 12..14 -> "few"
                    else -> "many"
                }
            }
            "ar" -> {
                val m100 = n % 100
                when (n) {
                    0 -> "zero"
                    1 -> "one"
                    2 -> "two"
                    else -> if (m100 in 3..10) "few" else if (m100 in 11..99) "many" else "other"
                }
            }
            // 0 and 1 take the singular
            "fr", "hi", "bn", "pt" -> if (n <= 1) "one" else "other"
            else -> if (n == 1) "one" else "other"
        }
    }
}

/// Reads a whole ui/<lang>.json.
val UIStringsSerializer = MapSerializer(String.serializer(), UIText.serializer())
