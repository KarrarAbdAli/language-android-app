package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/// A lesson, `<course>/lessons/<id>.json` (schema/lesson.schema.json). `kind` says which.
@Serializable(with = LessonSerializer::class)
sealed interface Lesson {
    val id: String
    val level: Level
    val title: String

    /// Every question of the lesson, for the checks.
    val questions: List<Question>
}

object LessonSerializer : TreeSerializer<Lesson>("Lesson") {
    override fun read(json: Json, tree: JsonElement): Lesson =
        when (val kind = tree.jsonObject["kind"]?.jsonPrimitive?.content) {
            "listening" -> json.decodeFromJsonElement(ListeningLesson.serializer(), tree)
            "reading" -> json.decodeFromJsonElement(ReadingLesson.serializer(), tree)
            "speaking" -> json.decodeFromJsonElement(SpeakingLesson.serializer(), tree)
            "writing" -> json.decodeFromJsonElement(WritingLesson.serializer(), tree)
            "grammar" -> json.decodeFromJsonElement(GrammarLesson.serializer(), tree)
            else -> throw SerializationException("Unknown lesson kind $kind")
        }
}

// MARK: Listening

/// A story in picture frames, each with spoken lines, then questions.
@Serializable
data class ListeningLesson(
    override val id: String,
    override val level: Level,
    override val title: String,
    val t: Localized,
    val intro: Localized,
    val alt: Localized,
    /// Each speaker's voice.
    val cast: Map<String, String>,
    /// Each speaker's pitch for the device voice (1 is normal).
    val voices: Map<String, Double>,
    val frames: List<StoryFrame>,
    override val questions: List<Question>,
    /// Lines to write down (0-based, all frames in order).
    val dictation: List<Int>,
    val words: List<Gloss>,
    val img: String? = null,
) : Lesson {
    /// All lines in order, as `play` and `dictation` count them.
    val lines: List<StoryLine> get() = frames.flatMap { it.lines }
}

@Serializable
data class StoryFrame(
    val lines: List<StoryLine>,
    /// The frame's own picture; else the lesson's img.
    val img: String? = null,
    val focus: Focus? = null,
)

@Serializable
data class StoryLine(
    /// The speaker, a key of cast.
    val who: String,
    val text: String,
    val t: Localized,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
)

// MARK: Reading

/// A text to read (an article, a sign, a chat ...), then questions.
@Serializable
data class ReadingLesson(
    override val id: String,
    override val level: Level,
    override val title: String,
    val t: Localized,
    val intro: Localized,
    val alt: Localized,
    val img: String,
    val caption: Localized,
    /// How to lay the blocks out: text, signs, form, poster, note, chat, ads, ad, menu, postcard, email, poem.
    val format: String,
    val blocks: List<ReadingBlock>,
    /// The voice (cast role) of each writer of a chat message or comment, by the block's `from`.
    val cast: Map<String, String>? = null,
    /// A newspaper page (some C2 readings): the text is laid out as an article in this paper.
    val paper: Paper? = null,
    override val questions: List<Question>,
    val words: List<Gloss>,
) : Lesson {
    /// The scenes of a text with story pictures (wide paintings on its paragraphs, messages, adverts or
    /// signs); null for any other text.
    fun scenes(): ReadingScenes? = ReadingScenes.of(this)
}

/// A text with story pictures shows them like a listening story: one big scene on top that changes with the
/// text, never pictures inside the text (the website does the same, readView in learn.js).
class ReadingScenes private constructor(
    /// The pictures in order. The lines before the first story picture show the lesson's own picture.
    val frames: List<PaintedPic>,
    /// The scene of each block: its own picture; a heading takes the next block's; anything else keeps the
    /// scene before it.
    val ofBlock: List<Int>,
) {
    companion object {
        fun of(lesson: ReadingLesson): ReadingScenes? {
            val blocks = lesson.blocks
            val first = blocks.indexOfFirst { it.story != null }
            if (lesson.paper != null || first < 0) return null
            val frames = mutableListOf<PaintedPic>()
            if (first > 0) frames += PaintedPic(lesson.img)
            val ofBlock = blocks.mapIndexed { i, block ->
                block.story?.let { frames += it }
                val heads = block.story == null && block.k == "h" && i > first && blocks.getOrNull(i + 1)?.story != null
                if (heads) frames.size else frames.size - 1
            }
            return ReadingScenes(frames, ofBlock)
        }
    }
}

/// The newspaper a reading is printed in: a real article (public domain, with where it comes from) or one
/// written for the course in our own paper.
@Serializable
data class Paper(
    val name: String,
    val motto: String? = null,
    val place: String? = null,
    /// As the paper prints it, in the course language: "Dienstag, 2. August 1927".
    val date: String,
    val issue: String? = null,
    val price: String? = null,
    /// The paper's section: Glosse, Essay, Wissenschaft, Reportage ...
    val section: String,
    val author: String? = null,
    val real: Boolean,
    val year: Int? = null,
    val source: PaperSource? = null,
    /// How the text was shortened or changed, for a real article.
    val note: Localized? = null,
    /// The main picture's caption, in the course language.
    val caption: String? = null,
    /// The picture was painted for Langjoy; the article was not printed with it.
    val ours: Boolean? = null,
)

@Serializable
data class PaperSource(val name: String, val url: String, val license: String)

@Serializable
data class ReadingBlock(
    /// h heading, p paragraph, item list item, sign, msg chat message, addr address; on a newspaper page
    /// also sub (the line under the headline), lead (the first, bold paragraph), quote and fig (a picture
    /// with its caption as the text).
    val k: String,
    val text: String,
    val t: Localized? = null,
    /// Chat: who wrote it.
    val from: String? = null,
    /// "me" or "them"
    val side: String? = null,
    val time: String? = null,
    val price: String? = null,
    val pic: PaintedPic? = null,
) {
    /// A story's wide painting, shown in the scene on top; any other picture stays small beside the line.
    val story: PaintedPic? get() = pic?.takeIf { it.img.startsWith("assets/lessons/") }
}

// MARK: Speaking

/// A conversation: the partner speaks, the learner picks a reply.
@Serializable
data class SpeakingLesson(
    override val id: String,
    override val level: Level,
    override val title: String,
    val t: Localized,
    val intro: Localized,
    val alt: Localized,
    val img: String,
    val task: Localized,
    val partner: Partner,
    val steps: List<SpeakingStep>,
    val end: EndLine,
    val phrases: List<Gloss>,
    val focus: Focus? = null,
    /// Ask the learner's name first; it replaces @name.
    val askName: Boolean? = null,
    /// A party: after the partner's talk, the learner picks whom to talk to on the picture, until they
    /// have talked to everyone.
    val guests: List<Guest>? = null,
) : Lesson {
    override val questions: List<Question> get() = emptyList()

    /// One talk of the lesson: the partner's, or a guest's at a party.
    data class Talk(
        val partner: Partner,
        val steps: List<SpeakingStep>,
        val end: EndLine,
        val focus: Focus?,
    )

    /// The partner's talk (`null`) or guest number `guest`'s.
    fun talk(guest: Int?): Talk {
        val g = guest?.let { guests?.getOrNull(it) }
        if (g != null) return Talk(g.partner, g.steps, g.end, g.focus)
        return Talk(partner, steps, end, focus)
    }

    /// Whether a line of the talk is said in another way to a woman, or by one (Arabic).
    val hasTwoForms: Boolean
        get() = (listOf(talk(null)) + guests.orEmpty().indices.map(::talk)).any { t ->
            t.end.sayF != null || t.steps.any { s -> s.sayF != null || s.options.any { it.textF != null } }
        }
}

/// A guest at a party: a talk of its own, picked by tapping them on the lesson picture at `focus`.
@Serializable
data class Guest(
    val partner: Partner,
    val focus: Focus,
    val steps: List<SpeakingStep>,
    val end: EndLine,
)

@Serializable
data class Partner(
    val name: String,
    val cast: String,
    val pitch: Double,
    val role: Localized,
)

@Serializable
data class SpeakingStep(
    val say: String,
    val t: Localized,
    val options: List<Reply>,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
    /// The same line said to a woman, where the language changes it (Arabic), and its Latin letters.
    val sayF: String? = null,
    val romF: String? = null,
) {
    fun say(woman: Boolean): String = sayF.takeIf { woman } ?: say
    fun rom(woman: Boolean): String? = romF.takeIf { woman } ?: rom
}

@Serializable
data class Reply(
    val text: String,
    val t: Localized,
    /// A good reply.
    val ok: Boolean? = null,
    val why: Localized? = null,
    /// A wrong reply whose only mistake is its form (an ending, a case), so its English reads like
    /// a right one. Hard mode shows only the English and leaves these out.
    val form: Boolean? = null,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
    /// The same reply said by a woman, where the language changes it (Arabic), and its Latin letters.
    val textF: String? = null,
    val romF: String? = null,
) {
    fun text(woman: Boolean): String = textF.takeIf { woman } ?: text
    fun rom(woman: Boolean): String? = romF.takeIf { woman } ?: rom
}

@Serializable
data class EndLine(
    val say: String,
    val t: Localized,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
    /// The same line said to a woman, where the language changes it (Arabic), and its Latin letters.
    val sayF: String? = null,
    val romF: String? = null,
) {
    fun say(woman: Boolean): String = sayF.takeIf { woman } ?: say
    fun rom(woman: Boolean): String? = romF.takeIf { woman } ?: rom
}

// MARK: Writing

/// Small tasks, then a short text the learner writes and checks against a list.
@Serializable
data class WritingLesson(
    override val id: String,
    override val level: Level,
    override val title: String,
    val t: Localized,
    val intro: Localized,
    val alt: Localized,
    val img: String,
    val tasks: List<Question>,
    val prompt: Localized,
    val placeholder: Localized,
    val minWords: Int,
    val check: List<CheckPoint>,
    val bank: List<Gloss>,
    /// A model answer, line by line.
    val model: List<ModelLine>,
) : Lesson {
    override val questions: List<Question> get() = tasks
}

@Serializable
data class CheckPoint(
    val ex: String,
    val t: Localized,
)

@Serializable
data class ModelLine(
    val text: String,
    val t: Localized,
)

// MARK: Grammar

/// A picture, a table, rules with pictured examples, a Try it lab and practice.
@Serializable
data class GrammarLesson(
    override val id: String,
    override val level: Level,
    override val title: String,
    val t: Localized,
    val intro: Localized,
    val alt: Localized,
    val hero: PaintedPic,
    val caption: Caption,
    val table: GrammarTable,
    val rules: List<LessonRule>,
    val tip: Localized,
    val lab: Lab,
    val practice: List<Question>,
) : Lesson {
    override val questions: List<Question> get() = practice
}

@Serializable
data class Caption(
    val text: String,
    val t: Localized,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
)

@Serializable
data class GrammarTable(
    val title: Localized,
    val head: List<TableHead>,
    /// Cells: course-language text, then its meaning.
    val rows: List<List<TableCell>>,
    /// One picture per row.
    val pics: List<Pic>? = null,
)

/// A column title, or the course-language word column.
@Serializable(with = TableHeadSerializer::class)
sealed interface TableHead {
    data object Base : TableHead
    data class Label(val text: Localized) : TableHead
}

object TableHeadSerializer : TreeSerializer<TableHead>("TableHead") {
    override fun read(json: Json, tree: JsonElement): TableHead =
        if (tree is JsonObject && "base" in tree) TableHead.Base
        else TableHead.Label(json.decodeFromJsonElement(Localized.serializer(), tree))
}

/// Course-language text, or its meaning.
@Serializable(with = TableCellSerializer::class)
sealed interface TableCell {
    data class Text(val text: String) : TableCell
    data class Meaning(val text: Localized) : TableCell
}

object TableCellSerializer : TreeSerializer<TableCell>("TableCell") {
    override fun read(json: Json, tree: JsonElement): TableCell =
        if (tree is JsonPrimitive && tree.isString) TableCell.Text(tree.content)
        else TableCell.Meaning(json.decodeFromJsonElement(Localized.serializer(), tree))
}

@Serializable
data class LessonRule(
    val title: Localized,
    val examples: List<GrammarExample>,
    val text: Localized? = null,
)

@Serializable
data class GrammarExample(
    val text: String,
    val t: Localized,
    /// Why the coloured ending is what it is.
    val why: Localized,
    /// General rules behind it: keys of rules.json.
    val notes: List<String>,
    val pic: Pic? = null,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
)

/// Try it: pick from a (and b) and see the sentence.
@Serializable
data class Lab(
    val title: Localized,
    val a: LabAxis,
    /// out[i][j]: the sentence for option i of a and option j of b.
    val out: List<List<LabCell>>,
    val b: LabAxis? = null,
    val how: Localized? = null,
)

@Serializable
data class LabAxis(
    val label: Localized,
    val opts: List<LabOption>,
)

@Serializable
data class LabOption(
    val w: String,
    val g: Gender? = null,
    val pic: Pic? = null,
    val sw: String? = null,
)

@Serializable
data class LabCell(
    val text: String,
    val t: Localized,
    val pic: PaintedPic? = null,
    /// How it sounds in Latin letters, for a course in another alphabet (Arabic: "kitāb").
    val rom: String? = null,
)
