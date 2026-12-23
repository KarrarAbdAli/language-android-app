package com.karrarabdali.languages.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.karrarabdali.languages.models.Arabic
import com.karrarabdali.languages.models.Localized
import com.karrarabdali.languages.models.UIStrings
import com.karrarabdali.languages.models.UIText

/// The interface text in the learner's base language: the website's ui/en.json and ui/<lang>.json,
/// read the same way learn.js reads them. Write every label in English through `T(...)`; the
/// English is the key. When en.json has the same English under a short key ("Questions" is
/// "ls.questions"), that key's translation is used, so the app and the website say the same thing.
object Interface {
    private class Texts(
        val lang: String = "en",
        val english: UIStrings = emptyMap(),
        val local: UIStrings = emptyMap(),
        /// The English text of each short key, back to the key.
        val shortKeys: Map<String, String> = emptyMap(),
        /// The course's name, for `{lang}` ("Polish") and `{langIn}` ("in Polish").
        val courseName: Localized = Localized(emptyMap()),
        val courseNameIn: Localized = Localized(emptyMap()),
        /// The course's code: a text may have its own wording for one course ("ls.subs.pl@es": "Spanish").
        val course: String = "",
    )

    /// One value, so a screen that shows text redraws when the language or the course changes.
    private var texts by mutableStateOf(Texts())

    /// The base language: the interface is in it, and so are the translations.
    val lang: String get() = texts.lang

    fun use(english: UIStrings, local: UIStrings, lang: String) {
        // "Play the story" is ls.playStory, "{n} words" (a plural's other form) is words. A key
        // that is its own English is no short key.
        val keys = mutableMapOf<String, String>()
        for ((key, value) in english) {
            val text = when (value) {
                is UIText.Plain -> value.text
                is UIText.Plural -> value.forms["other"] ?: ""
            }
            if (key != text && keys[text].let { it == null || key < it }) keys[text] = key
        }
        texts = Texts(lang, english, if (lang == "en") emptyMap() else local, keys, texts.courseName, texts.courseNameIn, texts.course)
    }

    fun course(code: String, name: Localized, nameIn: Localized) {
        val t = texts
        texts = Texts(t.lang, t.english, t.local, t.shortKeys, name, nameIn, code)
    }

    /// The text for `key` in the base language (or in English), or the key itself, with its slots filled.
    fun text(key: String, slots: Map<String, String>, n: Int?, english: Boolean = false): String {
        val t = texts
        val short = t.shortKeys[key]
        val lang = if (english) "en" else t.lang
        // the course's own wording first ("Spanish"), then the general one ("Polish"), like the website
        val own = listOfNotNull(key, short).map { "$it@${t.course}" }
        fun find(keys: List<String>): String? {
            val local = if (english) null else keys.firstNotNullOfOrNull { t.local[it] }
            return local?.text(n ?: 0, lang) ?: keys.firstNotNullOfOrNull { t.english[it] }?.text(n ?: 0, "en")
        }
        var out = find(own) ?: find(listOfNotNull(key, short)) ?: key
        if ('{' !in out) return out
        val all = mutableMapOf("lang" to t.courseName(lang), "langIn" to t.courseNameIn(lang))
        if (n != null) all["n"] = n.toString()
        all.putAll(slots)
        // an Arabic word in an English sentence keeps the marks around it in their places
        val fromRight = Arabic.runsRight(out)
        for ((name, value) in all) out = out.replace("{$name}", if (fromRight) value else Arabic.apart(value))
        return out
    }
}

/// An interface text in the learner's base language. Write the English: `T("Play the story")`,
/// `T("Part {n} of {total}", mapOf("total" to parts), n = part)`. A text with plural forms in
/// ui/en.json is picked by `n`. Every key must be in the website's ui/en.json (or learn.js) and
/// translated in ui/uk.json.
fun T(key: String, slots: Map<String, Any> = emptyMap(), n: Int? = null): String =
    Interface.text(key, slots.mapValues { it.value.toString() }, n)

fun T(key: String, n: Int): String = T(key, emptyMap(), n)

/// A text the app makes for a question (its `t` or `why`), in English and in the base language,
/// like the translations in the course files. `slots` gets the language, for slots that are words
/// in it: `TL("It is {w} ({tr}).") { mapOf("w" to item.w, "tr" to item.t(it)) }`.
fun TL(key: String, n: Int? = null, slots: (String) -> Map<String, Any> = { emptyMap() }): Localized {
    val texts = mutableMapOf("en" to Interface.text(key, slots("en").mapValues { it.value.toString() }, n, english = true))
    val lang = Interface.lang
    if (lang != "en") texts[lang] = Interface.text(key, slots(lang).mapValues { it.value.toString() }, n)
    return Localized(texts)
}
