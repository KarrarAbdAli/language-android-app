package com.karrarabdali.languages.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/// A word list by topic, `<course>/words/<id>.json`. schema/wordlist.schema.json.
/// Every word shows a picture card: the first of `pic`, `img`, `num`, `sw` or `week` it has.
@Serializable
data class WordList(
    val id: String,
    val level: Level,
    /// Topic number in the official word list.
    val kb: String,
    val title: String,
    val t: Localized,
    /// Scenes with words of this topic.
    val scenes: List<String>,
    val groups: List<WordGroup>,
)

@Serializable
data class WordGroup(
    val title: String,
    val t: Localized,
    val items: List<Word>,
)

@Serializable
data class Word(
    val w: String,
    val k: WordClass,
    val t: Localized,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
    /// English: the article said before a noun ("a", "an", "" for none), shown as a tag, never in `w`.
    val a: String? = null,
    /// English: a plural noun (no a or an).
    val plural: Boolean? = null,
    /// English: the American word, where it differs. CourseStore puts it in `w` with the American accent.
    val us: String? = null,
    /// The other country's word, after the swap ("UK: pavement").
    val alt: String? = null,
    /// What to speak, when not `w`.
    val say: String? = null,
    /// Other forms (feminine and neuter of an adjective ...).
    val f: String? = null,
    /// A close-up of a scene word.
    val pic: SceneWordRef? = null,
    /// Its own painting (420 x 420).
    val img: String? = null,
    /// Draw this figure: "12", "1.".
    val num: String? = null,
    /// Draw a colour swatch: #rrggbb or a CSS gradient.
    val sw: String? = null,
    /// Draw a week with this day lit (1 is Monday).
    val week: Int? = null,
    /// A memory hint. Show it only in the learner's own language (`only`), never the English instead.
    val hint: Localized? = null,
) {
    /// The picture card this word shows.
    val card: PictureCard
        get() = when {
            pic != null -> PictureCard.Scene(pic)
            img != null -> PictureCard.Painting(img)
            num != null -> PictureCard.Number(num)
            sw != null -> PictureCard.Swatch(sw)
            week != null -> PictureCard.Week(week)
            else -> PictureCard.None
        }
}

sealed interface PictureCard {
    data class Scene(val ref: SceneWordRef) : PictureCard
    data class Painting(val path: String) : PictureCard
    data class Number(val figure: String) : PictureCard
    data class Swatch(val css: String) : PictureCard
    data class Week(val day: Int) : PictureCard
    data object None : PictureCard
}

/// Word `i` (0-based) of scene `u`.
@Serializable
data class SceneWordRef(
    val u: String,
    val i: Int,
)

/// Noun gender (m f n, p plural) or a noun with no gender (English, noun), verb, adjective, adverb, numeral, pronoun, preposition,
/// conjunction, interjection, particle, phrase.
@Serializable
enum class WordClass(val rawValue: String) {
    @SerialName("m") M("m"),
    @SerialName("f") F("f"),
    @SerialName("n") N("n"),
    @SerialName("p") P("p"),
    @SerialName("v") V("v"),
    @SerialName("adj") Adj("adj"),
    @SerialName("adv") Adv("adv"),
    @SerialName("num") Num("num"),
    @SerialName("pron") Pron("pron"),
    @SerialName("prep") Prep("prep"),
    @SerialName("conj") Conj("conj"),
    @SerialName("int") Int("int"),
    @SerialName("part") Part("part"),
    @SerialName("phr") Phr("phr"),
    @SerialName("noun") Noun("noun");

    val gender: Gender? get() = Gender.from(rawValue)
}

/// With the American accent, a word that differs shows the American word, and the British one after it.
fun WordList.american(): WordList = copy(groups = groups.map { g ->
    g.copy(items = g.items.map { w ->
        if (w.us == null) w
        else w.copy(w = w.us, alt = w.w, us = null, a = if (w.a == "a" || w.a == "an") Article.of(w.us) else w.a)
    })
})

/// a or an before an English word, worked out again for an American word put in place of the British one.
object Article {
    fun of(word: String): String {
        val w = word.lowercase()
        if (listOf("uni", "use", "usu", "euro", "one", "once", "eu", "ur").any { w.startsWith(it) }) return "a"
        if (listOf("hour", "honest", "honour", "heir", "x-ray", "mp").any { w.startsWith(it) }) return "an"
        return if (w.firstOrNull()?.let { it in "aeiou" } == true) "an" else "a"
    }
}
