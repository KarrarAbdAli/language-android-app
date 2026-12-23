package com.karrarabdali.languages

import com.karrarabdali.languages.models.*
import kotlinx.serialization.DeserializationStrategy
import java.io.File
import kotlin.test.Test
import kotlin.test.fail

// Decodes every course file the app reads with the app's own Kotlin models, and checks that what
// the files point at exists. The same check as the iOS app's tools/DecodeCheck. Run it through
// tools/check-models.sh.
class DecodeCheck {
    private val api = File(System.getProperty("courseApi") ?: "../../Languages Website/site/api/v1")
    private val problems = mutableListOf<String>()
    private var decoded = 0

    private fun <T> load(strategy: DeserializationStrategy<T>, path: String): T? = try {
        CourseJson.decodeFromString(strategy, File(api, path).readText()).also { decoded += 1 }
    } catch (e: Exception) {
        problems.add("$path: ${e.message}")
        null
    }

    private fun exists(path: String) = File(api, path).exists()

    private fun files(folder: String): List<String> =
        (File(api, folder).list() ?: emptyArray()).filter { it.endsWith(".json") }.sorted().map { "$folder/$it" }

    /// Text that still holds a mark after Markup.plain means the parser and the data disagree.
    private fun checkPlain(text: String, path: String) {
        val plain = Markup.plain(text)
        if ("{" in plain || "}" in plain || listOf("[m:", "[f:", "[n:", "[p:").any { it in plain }) {
            problems.add("$path: a mark is left in \"$plain\"")
        }
    }

    @Test
    fun everyFileDecodes() {
        if (!api.isDirectory) fail("No course API at ${api.absolutePath}")
        val manifest = load(Manifest.serializer(), "manifest.json")
        val catalog = load(Catalog.serializer(), "catalog.json")
        val roles = load(Roles.serializer(), "roles.json")
        if (manifest == null || catalog == null || roles == null) fail(problems.joinToString("\n"))

        fun asset(path: String, from: String) {
            if (manifest.assets[path] == null) problems.add("$from: $path is not in the manifest")
        }

        for (course in catalog.courses) {
            val code = course.code
            if (!exists("$code/course.json")) continue
            val info = load(Course.serializer(), "$code/course.json") ?: continue
            load(ExamBank.serializer(), "$code/exams.json")?.let { bank ->
                for (e in bank.exams) if (e.open != exists("$code/exams/${e.id}.json")) {
                    problems.add("$code/exams.json: ${e.id} says open is ${e.open}, but its file ${if (e.open) "is missing" else "exists"}")
                }
            }
            if (exists("$code/audio.json")) load(AudioIndex.serializer(), "$code/audio.json")
            if (exists("$code/timing.json")) load(WordTiming.serializer(), "$code/timing.json")

            val scenes = mutableMapOf<String, SceneUnit>()
            for (path in files("$code/units")) {
                when (val unit = load(CourseUnit.serializer(), path) ?: continue) {
                    is SceneUnit -> {
                        scenes[unit.id] = unit
                        asset(unit.img, path)
                        asset(unit.thumb, path)
                        unit.items.forEach { checkPlain(it.w, path) }
                    }
                    is AlphabetUnit -> unit.letters.forEach { checkPlain(it.w, path) }
                }
            }
            for (path in files("$code/words")) {
                val list = load(WordList.serializer(), path) ?: continue
                for (word in list.groups.flatMap { it.items }) {
                    checkPlain(word.w, path)
                    when (val card = word.card) {
                        is PictureCard.Scene -> if ((scenes[card.ref.u]?.items?.size ?: 0) <= card.ref.i) {
                            problems.add("$path: ${word.w} points at ${card.ref.u} word ${card.ref.i}, which does not exist")
                        }
                        is PictureCard.Painting -> asset(card.path, path)
                        PictureCard.None -> problems.add("$path: ${word.w} has no picture card")
                        else -> {}
                    }
                }
            }
            fun checkPic(pic: Pic?, path: String) {
                when (pic) {
                    is PaintedPic -> asset(pic.img, path)
                    is Pic.SceneWord -> if (scenes[pic.unit]?.items?.any { it.w == pic.word } != true) {
                        problems.add("$path: a picture points at ${pic.unit} word ${pic.word}, which does not exist")
                    }
                    else -> {}
                }
            }
            fun checkQuestions(questions: List<Question>, path: String, frames: Int? = null) {
                for (q in questions) when (q) {
                    is ChoiceQuestion -> {
                        checkPic(q.pic, path)
                        if (q.a >= q.options.size) problems.add("$path: a choice answer is out of range")
                    }
                    is GapQuestion -> checkPic(q.pic, path)
                    is FrameQuestion -> if (q.a >= q.options.size || q.options.any { it >= (frames ?: 0) }) {
                        problems.add("$path: a picture question points at a missing frame")
                    }
                    is MatchGame -> q.pairs.forEach { checkPic(it.pic, path) }
                    is SortGame -> {
                        q.items.forEach { checkPic(it.pic, path) }
                        if (q.items.any { it.bin >= q.bins.size }) problems.add("$path: a sort item points at a missing bin")
                    }
                    is HearGame -> {
                        q.options.forEach { checkPic(it, path) }
                        if (q.a >= q.options.size) problems.add("$path: a hear answer is out of range")
                    }
                    else -> {}
                }
            }
            for (path in files("$code/lessons")) {
                when (val lesson = load(Lesson.serializer(), path) ?: continue) {
                    is ListeningLesson -> {
                        lesson.frames.mapNotNull { it.img }.forEach { asset(it, path) }
                        lesson.img?.let { asset(it, path) }
                        checkQuestions(lesson.questions, path, frames = lesson.frames.size)
                    }
                    is ReadingLesson -> {
                        asset(lesson.img, path)
                        lesson.blocks.mapNotNull { it.pic }.forEach { asset(it.img, path) }
                        checkQuestions(lesson.questions, path)
                    }
                    is SpeakingLesson -> asset(lesson.img, path)
                    is WritingLesson -> {
                        asset(lesson.img, path)
                        checkQuestions(lesson.tasks, path)
                    }
                    is GrammarLesson -> {
                        asset(lesson.hero.img, path)
                        lesson.table.pics?.forEach { checkPic(it, path) }
                        lesson.rules.flatMap { it.examples }.forEach { checkPic(it.pic, path) }
                        lesson.lab.a.opts.forEach { checkPic(it.pic, path) }
                        lesson.lab.b?.opts?.forEach { checkPic(it.pic, path) }
                        checkQuestions(lesson.practice, path)
                    }
                }
            }
            for (path in files("$code/exams")) {
                val exam = load(Exam.serializer(), path) ?: continue
                // every picture an exam prints: task pictures, option pictures, cards and their documents
                for (part in exam.parts) {
                    for (card in part.cards ?: emptyList()) {
                        card.img?.let { asset(it, path) }
                        (card.docs ?: emptyList()).flatMap { it.imgs ?: emptyList() }.forEach { asset(it, path) }
                    }
                    for (group in part.groups ?: emptyList()) {
                        group.img?.let { asset(it, path) }
                        ((group.texts ?: emptyList()) + (group.options ?: emptyList())).mapNotNull { it.img }.forEach { asset(it, path) }
                        for (item in group.items ?: emptyList()) {
                            item.img?.let { asset(it, path) }
                            (item.opts ?: emptyList()).mapNotNull { it.img }.forEach { asset(it, path) }
                        }
                    }
                }
            }
            load(Lexicon.serializer(), "$code/lexicon.json")
            load(CourseRules.serializer(), "$code/rules.json")
            if (exists("$code/grammar.json")) load(GrammarData.serializer(), "$code/grammar.json")

            for (level in info.levels) for (entry in level.vocabulary) {
                if (entry.open && !exists("$code/units/${entry.id}.json")) {
                    problems.add("$code/course.json: ${level.id.rawValue} lists units/${entry.id}.json, which is missing")
                }
            }
        }
        // The interface text, one file per base language (ui/en.json, ui/uk.json).
        for (path in files("ui")) load(UIStringsSerializer, path)

        for ((key, role) in roles.roles) {
            val symbol = role.symbol ?: continue
            if (roles.symbols[symbol] == null) problems.add("roles.json: $key names the symbol $symbol, which is missing")
        }

        if (problems.isNotEmpty()) fail(problems.joinToString("\n") { "✗ $it" } + "\n${problems.size} problems")
        println("✓ $decoded files decode with the app's models, and every picture they name is in the manifest.")
    }

    /// The rules for right-to-left text (`Arabic`), on a few words where a slip would be heard or seen.
    @Test
    fun arabicRules() {
        fun same(what: String, got: Any?, want: Any?) { if (got != want) problems.add("$what: $got, not $want") }
        // before a pause the last short ending is not said, and a place in the said text finds the shown one
        val said = Arabic.pausal("هٰذَا بَيْتٌ كَبِيرٌ.")
        same("pausal", said.text, "هٰذَا بَيْتٌ كَبِيرْ.")
        same("pausal, a word alone", Arabic.pausal("كِتَابٌ").text, "كِتَابٌ")
        same("pausal, ة", Arabic.pausal("هِيَ طَالِبَةٌ.").text, "هِيَ طَالِبَة.")
        same("pausal, أَنْتِ", Arabic.pausal("مِنْ أَيْنَ أَنْتِ؟").text, "مِنْ أَيْنَ أَنْتِ؟")
        // "your" keeps its ending, a ك that belongs to the word does not
        same("pausal, كِتَابُكَ", Arabic.pausal("هٰذَا كِتَابُكَ.").text, "هٰذَا كِتَابُكَ.")
        same("pausal, وَالِدُكَ", Arabic.pausal("هٰذَا وَالِدُكَ.").text, "هٰذَا وَالِدُكَ.")
        same("pausal, السَّمَكِ", Arabic.pausal("سُوقُ السَّمَكِ.").text, "سُوقُ السَّمَكْ.")
        same("pausal, هُنَاكَ", Arabic.pausal("هُوَ هُنَاكَ.").text, "هُوَ هُنَاكْ.")
        val pause = Arabic.pausal("هِيَ طَالِبَةٌ. أَهْلًا!")
        val word = pause.text.indexOf("أَهْلًا")
        same("offsets after a cut ending", pause.shown(TextRange(word, 7)).location, "هِيَ طَالِبَةٌ. أَهْلًا!".indexOf("أَهْلًا"))
        same("other languages", Arabic.pausal("To jest kot.").text, "To jest kot.")
        // typing: the marks and the kind of digit do not matter, a wrong letter does
        same("bare", Arabic.bare("أَوْلَادٌ ٣"), "أولاد 3")
        same("plain letters", Arabic.plainLetters("مَدْرَسَةٌ"), Arabic.plainLetters("مدرسه"))
        // direction: most letters decide
        same("an English note", Arabic.runsRight("كِتَاب is a book"), false)
        same("an Arabic line", Arabic.runsRight("اِسْمِي \u2068Anna\u2069."), true)
        // a colour inside a joined word keeps the letters joined
        same("joined", Arabic.joined("بَيْ{case:تٌ}"), "بَيْ\u200D{case:\u200Dتٌ}")
        same("not joined after و", Arabic.joined("يَوْ{case:مٌ}"), "يَوْ{case:مٌ}")
        same("Polish stays", Arabic.joined("kaw{acc:ę}"), "kaw{acc:ę}")
        // the alphabet's example words, cut round their letter
        fun marked(word: String, letter: String) = Arabic.around(word, letter)?.second?.replace("\u200D", "")
        same("ا in a word", marked("سَاعَة", "ا"), "ا")
        same("لا in a word", marked("فَلَافِل", "لا"), "لَا")
        same("a vowel mark", marked("كِتَاب", "ـِ"), "كِ")
        same("a letter that is not there", marked("بَيْت", "ا"), null)
        if (problems.isNotEmpty()) fail(problems.joinToString("\n") { "✗ $it" } + "\n${problems.size} problems")
        println("✓ Right-to-left text follows the website's rules.")
    }
}
