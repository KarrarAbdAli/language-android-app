package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable

/// A mock exam, `<course>/exams/<id>.json`: timed parts like the official certificate exam.
/// An official paper (kind sample or past) keeps its printed tasks in each part's `groups`.
/// schema/exam.schema.json.
@Serializable
data class Exam(
    val id: String,
    val level: Level,
    val title: Localized,
    /// About the real exam.
    val facts: List<Localized>,
    val parts: List<ExamPart>,
    /// mock (ours), sample or past (official).
    val kind: ExamBank.Kind? = null,
    val youth: Boolean? = null,
    /// The official name, in the course language.
    val name: String? = null,
    val source: ExamBank.Source? = null,
    val answers: ExamBank.Answers? = null,
    val rights: ExamBank.Rights? = null,
) {
    val official: Boolean get() = kind == ExamBank.Kind.Sample || kind == ExamBank.Kind.Past
}

@Serializable
data class ExamPart(
    /// listening, reading, grammar, writing or speaking
    val id: String,
    /// The part's name in the course language.
    val title: String,
    val name: Localized,
    val intro: Localized,
    val minutes: Int,
    /// Speaking: time per card.
    val seconds: Int? = null,
    /// Reading: the text.
    val text: String? = null,
    val tasks: List<ExamTask>? = null,
    val items: List<ExamWritingItem>? = null,
    val prompt: String? = null,
    val model: String? = null,
    val words: WordRange? = null,
    val checklist: List<Localized>? = null,
    val cards: List<ExamCard>? = null,
    /// Official paper: the part's recording, played as one track as in the exam room.
    val audio: String? = null,
    /// Official paper: our own copy of the recording, relative to the asset base. Played first.
    val copy: String? = null,
    val points: Int? = null,
    /// Official paper: a line printed above the tasks.
    val lead: String? = null,
    /// Official paper: its tasks (zadania) in order.
    val groups: List<ExamGroup>? = null,
)

/// One official task (Zadanie): its instruction as printed, its text or texts, and its numbered items.
@Serializable
data class ExamGroup(
    val n: Int,
    /// The task's number as printed (I, II, 1, a).
    val label: String? = null,
    /// Writing: the set (zestaw) the task belongs to. The learner writes one set.
    val set: String? = null,
    /// The instruction, as printed.
    val task: String,
    /// The printed points; may be a half (2.5 is printed "2,5 p.").
    val points: Double? = null,
    /// A warning printed with the task.
    val note: String? = null,
    /// An extra task (the key's ZADANIA DODATKOWE) with the warning printed above it:
    /// marked, but its points are left out of the score.
    val extra: String? = null,
    /// A picture printed with the task.
    val img: String? = null,
    /// Words in a box to fill the gaps with.
    val bank: List<String>? = null,
    /// The box's words go in the gaps in the right form (uległam from ulec): each item is typed.
    val forms: Boolean? = null,
    /// A table printed with the task (a timetable, a form); its gap cells are filled by the items.
    val grid: ExamGrid? = null,
    /// A text to read, paragraphs separated by a blank line. `[[n]]` is gap n, `[[0:word]]` the example.
    val text: String? = null,
    /// Short texts with letters or numbers, for matching.
    val texts: List<ExamLabelled>? = null,
    /// Answers shared by every item (matching, true/false).
    val options: List<ExamLabelled>? = null,
    /// The worked example (0), as printed.
    val example: String? = null,
    val items: List<ExamItem>? = null,
    /// The source printed under the task's text (Na podstawie: ...).
    val src: String? = null,
    /// Writing: the task to write.
    val prompt: String? = null,
    val words: WordRange? = null,
) {
    /// The number as the paper prints it: "I.", "a." or "Zadanie 1".
    val title: String
        get() {
            val label = label ?: return "Zadanie $n"
            val short = label.length <= 4 && label.all { it.isDigit() || it in "IVXabcdefgh" }
            return if (short) "$label." else label
        }

    /// The items that count: the worked example (0) is shown answered and never marked.
    val marked: List<ExamItem> get() = (items ?: emptyList()).filter { it.example != true }
}

@Serializable
data class ExamLabelled(
    val k: String,
    val title: String? = null,
    val text: String,
    /// A picture option: the letter goes with the picture.
    val img: String? = null,
)

/// One numbered question: a choice from its own `opts` or the group's `options` (`a` is the right
/// letter), or an open answer (`accept` lists every answer the key takes).
@Serializable
data class ExamItem(
    val n: Int,
    /// A heading printed before this item.
    val head: String? = null,
    /// A short text the item asks about.
    val text: String? = null,
    /// A picture the item asks about.
    val img: String? = null,
    val q: String? = null,
    val opts: List<ExamLabelled>? = null,
    val a: String? = null,
    val accept: List<String>? = null,
    /// The paper's worked example (0).
    val example: Boolean? = null,
    /// The printed label when it is not the number (A, B ...); empty for an example printed without one.
    val label: String? = null,
    /// Choose this many answers, in any order: `a` lists them with commas, and each right one scores.
    val pick: Int? = null,
    /// The source printed under the item's text.
    val src: String? = null,
    /// An answer in the learner's own words: the key's way to say it. The learner compares their
    /// answer with it and rates it (right, half right, not right); the rating is the item's score.
    val model: String? = null,
    /// The points the paper prints beside the item (0,5 p.); the task's other items share the rest.
    val points: Double? = null,
) {
    /// What the paper prints before the item.
    val number: String get() = label ?: n.toString()

    /// How many points-shares the item is worth: one, or one per answer to pick.
    val slots: Int get() = pick ?: 1

    /// Whether an answer is right: the letter, or a typed answer the key accepts (case, spaces and a
    /// final full stop do not count).
    fun isRight(answer: String?): Boolean {
        if (answer == null) return false
        if (pick != null) return hits(answer) == slots
        accept?.let { list -> return list.any { norm(it) == norm(answer) } }
        return a?.let { norm(it) == norm(answer) } ?: false
    }

    /// How many of the item's slots an answer fills rightly.
    fun hits(answer: String?): Int {
        if (pick == null) return if (isRight(answer)) 1 else 0
        val key = picks(a).map(::norm).toSet()
        return picks(answer).map(::norm).toSet().intersect(key).size
    }

    /// What an answer scores, in slots: a model answer scores the learner's own rating of it
    /// (2 right, 1 half right, 0 not right), halved; an empty one scores nothing.
    fun score(answer: String?, rating: Int?): Double {
        if (model == null) return hits(answer).toDouble()
        if (answer == null || answer.isBlank()) return 0.0
        return (rating ?: 0) / 2.0
    }

    val keyed: Boolean get() = a != null || accept != null || model != null

    companion object {
        /// "1, 4" -> ["1", "4"]
        fun picks(s: String?): List<String> =
            (s ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }

        fun norm(s: String): String {
            var t = s.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").lowercase()
            while (t.isNotEmpty() && t.last() in ".,;:!?") t = t.dropLast(1)
            return t
        }
    }
}

@Serializable
data class ExamTask(
    val q: String,
    val opts: List<String>,
    /// Index of the right option.
    val a: Int,
    /// Listening: the text that is read out.
    val audio: String? = null,
)

@Serializable
data class ExamWritingItem(
    val title: Localized,
    val prompt: String,
    val model: String,
    val checklist: List<Localized>,
    val words: WordRange? = null,
)

@Serializable
data class WordRange(
    val min: Int,
    val aim: Int,
    val max: Int,
)

@Serializable
data class ExamCard(
    val q: String,
    val help: List<String>,
    val img: String? = null,
    val alt: Localized? = null,
    /// An official paper's credit for the photo, as printed under it.
    val src: String? = null,
    /// Official paper: a text printed on the card to read and talk about (paragraphs split by a blank line).
    val text: String? = null,
    /// Official paper: documents printed with the card to study and present (DOKUMENT 1, 2 ...).
    val docs: List<ExamDoc>? = null,
)

/// A document printed with a speaking card: its title, text, pictures and source.
@Serializable
data class ExamDoc(
    val title: String,
    /// Paragraphs split by a blank line.
    val text: String? = null,
    val imgs: List<String>? = null,
    val src: String? = null,
)

/// A table printed with a task: column heads, then rows of cells.
@Serializable
data class ExamGrid(
    val cols: List<String>,
    val rows: List<List<ExamGridCell>>,
)

/// One cell of a printed table; an empty one prints nothing.
@Serializable
data class ExamGridCell(
    val text: String? = null,
    /// The cell is printed grey.
    val shade: Boolean? = null,
    /// The item whose answer goes in this cell.
    val gap: Int? = null,
)

/// `<course>/lexicon.json`: the meaning of every word in the reading texts (tap to translate).
@Serializable
data class Lexicon(
    val v: Int,
    /// Keyed by the lowercase word form.
    val gloss: Map<String, Localized>,
    /// Word forms to colour as a verb or by gender: v, m, f, n, pl.
    val tags: Map<String, String>,
    /// Word forms the course shows with a coloured ending, the usual job first. `LiveColour` uses
    /// them for the learner's own text.
    val ends: Map<String, List<FormEnding>>? = null,
)

/// Where a form's coloured ending is: its job (a key of roles.json), the letters before it, and
/// how many letters it has.
@Serializable
data class FormEnding(
    val job: String,
    val at: Int,
    val len: Int,
)

/// `<course>/rules.json`: the general rules that the "Why?" notes of grammar examples point to.
@Serializable
data class CourseRules(
    val v: Int,
    val rules: Map<String, CourseRule>,
)

@Serializable
data class CourseRule(
    val title: Localized,
    /// always, pattern or memorize
    val kind: String,
    val text: Localized,
    val symbols: List<String>? = null,
)

/// `<course>/grammar.json`: data for the grammar labs on picture scenes. schema/grammar.schema.json.
@Serializable
data class GrammarData(
    val v: Int,
    /// Things to count at the market, with their forms after 1, after 2 to 4 and after 5 and more.
    val counting: List<CountNoun>,
)

@Serializable
data class CountNoun(
    val t: Localized,
    val g: Gender,
    val one: String,
    val few: String,
    val many: String,
    /// The word after a number in a base language with plural forms: "uk": [помідор, помідори, помідорів]
    /// for one, few and many.
    val forms: Map<String, List<String>>? = null,
)
