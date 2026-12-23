package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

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
    /// A full practice test scored on the real test's scale: "ielts" (bands 1 to 9), "toefl" (1 to 6) or
    /// "siele" (each part 0 to 250 with its own CEFR level; the total has none), or "tcf" (a level a part, no score).
    val scale: String? = null,
    /// The voices of the recordings, by the `who` of each script line.
    val cast: Map<String, ExamVoice>? = null,
    /// The real exam's pass mark, when it is not our usual 60% (DELF, DALF).
    val pass: ExamPass? = null,
) {
    val official: Boolean get() = kind == ExamBank.Kind.Sample || kind == ExamBank.Kind.Past
    /// The top score of an IELTS-style or TOEFL-style test's scale.
    val top: Double get() = if (scale == "toefl") 6.0 else 9.0
    /// The scale when the app knows how to score it; a test on another scale is shown as a mock without
    /// one, each part with its right answers (docs/api.md, Versions).
    val knownScale: String? get() = scale?.takeIf { it in listOf("ielts", "toefl", "siele", "tcf") }
    /// A SIELE-style test: each part scores 0 to 250 and has its own level, from its `cefr` table.
    val siele: Boolean get() = scale == "siele"
    /// A TCF-style test: each part shows a level only, from its share of right answers or of the top rating.
    val tcf: Boolean get() = scale == "tcf"
    /// Every part has a level of its own, from its `cefr` table.
    val leveled: Boolean get() = siele || tcf
    /// The most a part of such a test scores: SIELE's 250 points, or 100 percent.
    val partTop: Int get() = if (tcf) 100 else 250

    /// A score as this test writes it: a band "7.0" or "6.5"; on a SIELE-style test "5" or "4.5".
    fun scoreText(x: Double): String = if (leveled) ExamBands.plain(x) else ExamBands.text(x)
}

/// A pass mark in percent: `total` of all the points, with at least `part` in every part (DELF: 50 of 100
/// points, at least 5 of 25 in each paper).
@Serializable
data class ExamPass(val total: Int, val part: Int)

/// A speaker of an exam's recordings: accent and sex pick a device voice.
@Serializable
data class ExamVoice(
    /// en-GB, en-US ...
    val accent: String,
    /// f or m
    val sex: String,
    /// The cast role for recorded lines, later.
    val voice: String? = null,
)

/// One line of a recording: who says it and what, or a pause of `wait` seconds to read the questions.
@Serializable
data class ExamLine(
    val who: String? = null,
    val say: String? = null,
    val wait: Int? = null,
    /// The exam's own instructions, read by the narrator as on the real recording (played like any line).
    val rubric: Boolean? = null,
    /// On a pause: the short signal a DELF recording gives before each document (`assets/chime.mp3`).
    val sound: Boolean? = null,
)

/// Two-stage adaptive part (TOEFL): with at least `at` of the first stage right, the upper groups follow.
@Serializable
data class ExamRoute(
    val at: Double,
    /// Raw score (first stage plus the second) to the test's score, for each second stage.
    val lower: List<List<Double>>,
    val upper: List<List<Double>>,
)

/// A marking criterion for writing or speaking, with what a few scores look like.
@Serializable
data class ExamCriterion(
    val name: Localized,
    val about: Localized,
    val levels: List<ExamLevel>,
) {
    val lowest: Double get() = levels.minOfOrNull { it.at } ?: 0.0
    /// The top rating, at least 1: a SIELE-style rated task counts its share of it.
    val top: Double get() = maxOf(1.0, levels.maxOfOrNull { it.at } ?: 1.0)
}

@Serializable
data class ExamLevel(
    val at: Double,
    val text: Localized,
)

/// A model answer at one score, with what makes it that score.
@Serializable
data class ExamModel(
    val score: Double,
    val text: String,
    val notes: Localized? = null,
)

/// Score tables and the scales of the full practice tests.
object ExamBands {
    /// The first row whose raw score is reached gives the score.
    fun lookup(table: List<List<Double>>, raw: Double): Double {
        for (row in table) if (row.size == 2 && raw >= row[0]) return row[1]
        return table.lastOrNull()?.lastOrNull() ?: 0.0
    }

    /// To the nearest half band: 7.25 is 7.5, as IELTS rounds (halves go up; kotlin.math.round would
    /// send 7.25 to 7.0).
    fun half(x: Double): Double = (x * 2).roundToInt() / 2.0

    /// 7 is "7.0", 6.5 is "6.5".
    fun text(x: Double): String {
        val tenths = (x * 10).roundToInt()
        return "${tenths / 10}.${tenths % 10}"
    }

    /// 5 is "5", 4.5 is "4.5": a SIELE-style score or rating, as the website writes it.
    fun plain(x: Double): String = if (x == kotlin.math.floor(x)) x.toLong().toString() else x.toString()

    /// A SIELE-style part's score, 0 to 250 (TCF-style: 0 to 100): its marked answers and rated tasks as shares (0 to 1) with
    /// their weights, rounded down as on the website.
    fun siele(bits: List<Pair<Double, Double>>, top: Int): Int {
        val weight = bits.sumOf { it.second }
        if (weight <= 0) return 0
        return kotlin.math.floor(top * bits.sumOf { it.first * it.second } / weight + 1e-9).toInt()
    }

    /// About where a score sits on the CEFR: IELTS from its published guide, TOEFL from its 1 to 6 scale.
    fun cefr(x: Double, scale: String): String {
        if (scale == "toefl") return listOf("A1", "A1", "A2", "B1", "B2", "C1", "C2")[kotlin.math.floor(x).toInt().coerceIn(0, 6)]
        return if (x >= 8.5) "C2" else if (x >= 7) "C1" else if (x >= 5.5) "B2" else if (x >= 4) "B1" else "A2"
    }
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
    /// The recordings play once only, as in the real test (the learner may turn this off).
    val once: Boolean? = null,
    /// Raw score to the test's score.
    val bands: List<List<Double>>? = null,
    /// Two-stage adaptive part: its first stage, then an easier or a harder second stage.
    val route: ExamRoute? = null,
    /// Writing or speaking: the official criteria the learner rates their work on.
    val criteria: List<ExamCriterion>? = null,
    /// Speaking: the cast key whose voice reads each card's question.
    val examiner: String? = null,
    /// A SIELE-style test: the part's score (0 to 250) to its CEFR level, SIELE's own table, highest first
    /// (TCF-style: its share, 0 to 100, our own estimate).
    val cefr: List<ExamCefrRow>? = null,
) {
    /// A SIELE-style part's level for its score: the first row of `cefr` the score reaches; null is below A1.
    fun level(score: Int): Level? = cefr?.firstOrNull { score.toDouble() >= it.at }?.level

    /// The groups that count, once the second stage is known: those with no stage, the first, and
    /// the stage taken.
    fun live(taken: String?): List<ExamGroup> =
        (groups ?: emptyList()).filter { it.stage == null || it.stage == "router" || it.stage == taken }

    /// The groups on screen: the first stage until it is done, then only the second stage taken.
    fun shown(taken: String?): List<ExamGroup> {
        if (route == null) return groups ?: emptyList()
        return (groups ?: emptyList()).filter { it.stage == (taken ?: "router") }
    }
}

/// A row of a SIELE-style part's level table: from `at` points (0 to 250), this level.
@Serializable
data class ExamCefrRow(
    val at: Double,
    val level: Level,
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
    /// Listening: the recording, line by line in the cast's voices.
    val script: List<ExamLine>? = null,
    /// Typed answers: at most this many words; a longer answer is wrong.
    val limit: Int? = null,
    /// Writing: model answers at different scores.
    val models: List<ExamModel>? = null,
    /// Writing: how much this task counts in the part's score (IELTS Task 2 counts twice).
    val weight: Double? = null,
    /// The gaps are missing letters (TOEFL Complete the Words).
    val letters: Boolean? = null,
    /// Two-stage part: router, lower or upper.
    val stage: String? = null,
    /// What the group's picture shows, for TalkBack.
    val alt: Localized? = null,
) {
    /// A writing task the learner rates on the criteria.
    val isWriting: Boolean get() = words != null || prompt != null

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
    /// The source printed under a lettered text (Quelle: ...).
    val src: String? = null,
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
    /// Listening: a line spoken for this item only (TOEFL Listen and Choose a Response).
    val say: String? = null,
    /// Word groups to put in order (TOEFL Build a Sentence); `accept` holds the right sentence.
    val chunks: List<String>? = null,
    /// A row of boxes to tick, as many as fit (ÖSD): `a` lists the right ones with commas, or is
    /// empty when no box is right.
    val tick: Boolean? = null,
    /// The item counts this many times a written answer (ÖSD Zertifikat B2: a row of boxes is 2).
    val weight: Int? = null,
) {
    /// What the paper prints before the item.
    val number: String get() = label ?: n.toString()

    /// How many points-shares the item is worth: one, one per answer to pick, or its weight.
    val slots: Int get() = pick ?: weight ?: 1

    /// Whether an answer is right: the letter, or a typed answer the key accepts (case, spaces and a
    /// final full stop do not count). A number written in groups (07946 552 318) counts as one word
    /// and matches with or without its spaces; with a `limit`, a longer answer is wrong, as in the test.
    fun isRight(answer: String?, limit: Int? = null): Boolean {
        if (tick == true) return tickShare(answer, null) == 1.0
        if (answer == null) return false
        if (pick != null) return hits(answer) == slots
        if (tooLong(answer, limit)) return false
        accept?.let { list ->
            return list.any { norm(it) == norm(answer) || (it.any(Char::isDigit) && norm(glue(it)) == norm(glue(answer))) }
        }
        return a?.let { norm(it) == norm(answer) } ?: false
    }

    /// How many of the item's slots an answer fills rightly.
    fun hits(answer: String?, limit: Int? = null): Int {
        if (pick == null) return if (isRight(answer, limit)) 1 else 0
        val key = picks(a).map(::norm).toSet()
        return picks(answer).map(::norm).toSet().intersect(key).size
    }

    /// A row of boxes: every box right scores in full, one wrong box (ticked or left empty) half, more
    /// wrong boxes nothing, and so do an empty row and a row with every box ticked; a row where the key
    /// ticks no box is right left empty. `options` is how many boxes the row has.
    fun tickShare(answer: String?, options: Int?): Double {
        val got = picks(answer).map(::norm).toSet()
        val want = picks(a).map(::norm).toSet()
        val all = options ?: opts?.size ?: 0
        if (got.isEmpty() && want.isEmpty()) return 1.0
        if (got.isEmpty() || (all > 0 && got.size >= all && want.size < all)) return 0.0
        val wrong = (got - want).size + (want - got).size
        return when (wrong) { 0 -> 1.0; 1 -> 0.5; else -> 0.0 }
    }

    /// What an answer scores, in slots: a model answer scores the learner's own rating of it
    /// (2 right, 1 half right, 0 not right), halved; an empty one scores nothing. `options` is the
    /// number of shared options, for a row of boxes.
    fun score(answer: String?, rating: Int?, limit: Int? = null, options: Int? = null): Double {
        if (tick == true) return tickShare(answer, options) * (weight ?: 1)
        if (model == null) return if (pick == null) (if (isRight(answer, limit)) slots.toDouble() else 0.0) else hits(answer, limit).toDouble()
        if (answer == null || answer.isBlank()) return 0.0
        return (rating ?: 0) / 2.0
    }

    val keyed: Boolean get() = a != null || accept != null || model != null

    companion object {
        /// "1, 4" -> ["1", "4"]
        fun picks(s: String?): List<String> =
            (s ?: "").split(",").map { it.trim() }.filter { it.isNotEmpty() }

        /// Digit groups joined: "07946 552 318" is "07946552318".
        fun glue(s: String): String = s.trim().replace(Regex("(\\d)[\\s-]+(?=\\d)"), "$1")

        fun tooLong(answer: String?, limit: Int?): Boolean {
            if (limit == null || answer == null) return false
            return glue(answer).split(Regex("\\s+")).count { it.isNotEmpty() } > limit
        }

        fun norm(s: String): String {
            // Arabic: no vowel marks, and an alif typed without its hamza counts, as people write it every day
            val bare = if (Arabic.has(s)) Arabic.bare(s).replace(Regex("[أإآ]"), "ا") else s
            var t = bare.split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ").lowercase()
            while (t.isNotEmpty() && t.last() in ".,;:!?؟،؛") t = t.dropLast(1)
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
    /// A chart or picture the task asks the learner to describe (TestDaF: two charts).
    val img: String? = null,
    val alt: Localized? = null,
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
    /// A sentence the learner hears and repeats (TOEFL Listen and Repeat).
    val say: String? = null,
    /// Seconds to prepare before speaking (IELTS Part 2: 60).
    val prep: Int? = null,
    /// Seconds to speak for this card, instead of the part's.
    val seconds: Int? = null,
    /// A model answer to compare with after speaking.
    val model: String? = null,
    /// A heading shown before this card, such as Part 2: Long turn.
    val head: String? = null,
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
    /// Printed after the gap (ca. ___ %).
    val after: String? = null,
    /// The paper's worked example, written in the cell's box (240 € corrected to 250 €).
    val example: String? = null,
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
) {
    /// The meanings by a word's bare letters, for a form whose vowel marks the lexicon does not have (a case ending);
    /// left out when the same letters are words with different meanings.
    private val byLetters: Map<String, Localized> by lazy {
        gloss.entries.filter { Arabic.has(it.key) }.groupBy({ Arabic.bare(it.key) }, { it.value })
            .filter { it.value.distinct().size == 1 }.mapValues { it.value.first() }
    }

    fun meaning(word: String): Localized? = gloss[word.lowercase()] ?: if (Arabic.has(word)) byLetters[Arabic.bare(word)] else null
}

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
