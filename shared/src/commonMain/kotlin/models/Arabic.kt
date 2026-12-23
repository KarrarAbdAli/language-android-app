package com.karrarabdali.languages.models

/// Arabic text, as the website handles it (learn.js; docs/api.md, "Right to left, vowel marks and Latin
/// letters"). The course's texts always carry their vowel marks: the voice needs them. These helpers join
/// letters round a colour, compare words without their marks and read a line as it is said before a pause.
/// Nothing here changes a text with no Arabic letters.
object Arabic {
    /// The zero width joiner: it asks the font for a letter's joined shape.
    const val JOINER = '\u200D'
    private const val SHADDA = '\u0651'
    private const val SUKUN = '\u0652'

    /// Letters that join the letter after them (not ا د ذ ر ز و ة ى ء), with the marks they carry.
    private val joins = Regex("[بتثجحخسشصضطظعغفقكلمنهيئـ][\\u064B-\\u065F\\u0670]*$")
    private val letterFirst = Regex("^[\\u0622-\\u064A\\u0671]")
    private val markup = Regex("""\{(?:[a-z]+:)?|\}|\[[mfnp]:|\]""")

    fun isRtl(c: Char): Boolean = c in '\u0590'..'\u08FF' || c in '\uFB1D'..'\uFDFF' || c in '\uFE70'..'\uFEFC'

    /// A vowel mark or another sign that stands on a letter: it belongs to the word it is in.
    fun isMark(c: Char): Boolean = c in '\u064B'..'\u065F' || c == '\u0670'

    /// Whether the text has a right-to-left letter anywhere.
    fun has(text: String): Boolean = text.any(::isRtl)

    /// Whether the text runs right to left: most of its letters decide, leaving out words set apart (`apart`), so
    /// an English note that starts with an Arabic word ("كِتَاب is a book") still runs the English way.
    fun runsRight(text: String): Boolean {
        if (!has(text)) return false
        var apart = 0
        var right = 0
        var left = 0
        for (c in text) {
            when {
                c in '\u2066'..'\u2068' -> apart += 1
                c == '\u2069' -> apart = maxOf(0, apart - 1)
                !c.isLetter() || apart > 0 -> {}
                isRtl(c) -> right += 1
                else -> left += 1
            }
        }
        // no letters but those set apart: the text is one Arabic word, or a few
        return if (right == 0 && left == 0) true else right > left
    }

    /// A right-to-left word inside a sentence of the interface keeps the marks around it in their places.
    fun apart(text: String): String = if (has(text)) "\u2068$text\u2069" else text

    /// Whether the text's last letter joins the letter after it.
    fun joins(text: String): Boolean = joins.containsMatchIn(text)
    private fun startsWithLetter(text: String): Boolean = letterFirst.containsMatchIn(text)
    /// Whether a letter at the end of `a` joins the first letter of `b`.
    fun join(a: String, b: String): Boolean = joins(a) && startsWithLetter(b)

    /// Marked text (`Markup`) with a joiner on both sides of a colour change inside a joined word: without it
    /// the letters would break apart.
    fun joined(text: String): String {
        if (!has(text)) return text
        val out = StringBuilder()
        // the last text piece, and the marks after it that wait for the next piece
        var before = ""
        val marks = StringBuilder()
        var at = 0
        fun piece(s: String) {
            if (s.isEmpty()) return
            if (marks.isNotEmpty() && join(before, s)) out.append(JOINER).append(marks).append(JOINER) else out.append(marks)
            marks.clear()
            out.append(s)
            before = s
        }
        for (m in markup.findAll(text)) {
            piece(text.substring(at, m.range.first))
            marks.append(m.value)
            at = m.range.last + 1
        }
        piece(text.substring(at))
        out.append(marks)
        return out.toString()
    }

    // MARK: Comparing

    /// Without vowel marks, tatweel and joiners, and with Arabic digits as 0 to 9: neither a missing mark nor
    /// a digit of another kind makes a typed answer wrong.
    fun bare(text: String): String = buildString {
        for (c in text) {
            when {
                c == '\u0640' || isMark(c) || c in '\u200C'..'\u200F' || c in '\u2066'..'\u2069' -> {}
                c in '\u0660'..'\u0669' -> append('0' + (c - '\u0660'))
                else -> append(c)
            }
        }
    }

    /// Two of these texts differ only in their vowel marks (كَتَبَ, كُتِبَ): without them they look the same.
    fun alikeWithoutMarks(texts: List<String>): Boolean {
        val words = texts.filter(::has).toSet()
        return words.map(::bare).toSet().size < words.size
    }

    /// Nearly right letters as one: any alif for أ إ آ, ه for ة, ي for ى, as people type them every day.
    fun plainLetters(text: String): String = buildString {
        for (c in bare(text)) {
            append(
                when (c) {
                    'أ', 'إ', 'آ', 'ٱ' -> 'ا'
                    'ى', 'ئ' -> 'ي'
                    'ؤ' -> 'و'
                    'ة' -> 'ه'
                    else -> c
                },
            )
        }
    }

    // MARK: Saying

    private val keep = setOf("أَنْتَ", "أَنْتِ", "هُوَ", "هِيَ", "نَحْنُ", "أَيْنَ", "كَيْفَ", "مَعَ", "لَهُ", "بِهِ", "هٰذِهِ")
    private val tNoun = Regex("(?:بيت|بنت|أخت|وقت|صوت|زيت|موت|تحت|سبت|كبريت|حوت|توت|فوت|سكوت|بخت|نحت|صمت)$")
    private val taMarbuta = Regex("^(.*\\u0629)\\u0651?[\\u064B-\\u0650]$")
    private val article = Regex("ال|لِل")

    /// A ك with a short vowel at the end is "your" (كِتَابُكَ) and is said, but not in a word with the article
    /// (السَّمَكِ, وَالدِّيكُ, لِلْمَلِكِ; not وَالِدُكَ) nor in هُنَاكَ, ذٰلِكَ.
    private val hasArticle = Regex("^(?:[وف]\\u064E)?(?:(?:[بك][\\u064E\\u0650])?ال|ل\\u0650ل)(?:\\u0652|[\\u0621-\\u064A]|\\u0650ا)|^(?:هُنَا|ذٰلِ|لِذٰلِ|كَذٰلِ)كَ$")
    private val anyPause = Regex("[\\s.!?؟:،؛…,;»)]")
    private val atPause = Regex("[\\u0621-\\u064A][\\u0621-\\u0652\\u0670]*(?=\\s*(?:[.!?؟:،؛…,;»)\\n]|$))")

    /// A word before a full stop, a comma or the end: its last short vowel is not said (كَبِيرٌ is kabīr) and ة is a.
    /// The -an stays, and so do the endings that tell people apart (أَنْتَ, أَنْتِ, كِتَابُكَ, كَتَبْتُ). The same rules
    /// as learn.js pausalWord and tools/content/ar/roman.py.
    fun pausalWord(w: String): String {
        val letters = w.filterNot { it in '\u064B'..'\u0652' || it == '\u0670' }
        if (w in keep || letters.length < 2) return w
        taMarbuta.find(w)?.let { return it.groupValues[1] }
        val v = w.last()
        val before = w[w.length - 2]
        val cut = w.dropLast(1) + if (before == SHADDA) "" else SUKUN
        if (v == '\u064C' || v == '\u064D') return cut
        if (v !in '\u064E'..'\u0650' || (before == '\u0643' && !hasArticle.containsMatchIn(w))) return w
        if (before == '\u062A' && w.length > 2 && w[w.length - 3] == SUKUN && !article.containsMatchIn(w.take(6)) && !tNoun.containsMatchIn(letters)) return w
        return cut
    }

    /// A text as the voice should say it, and where each of its units stands in the text it came from: the
    /// voice reports words in the text it was given, and the screen shows the other one.
    class Said(val text: String, private val from: IntArray) {
        fun shown(r: TextRange): TextRange {
            val a = from[r.location.coerceIn(0, text.length)]
            val b = from[r.end.coerceIn(0, text.length)]
            return TextRange(a, maxOf(0, b - a))
        }
    }

    /// Silences the last short ending before every pause. A word alone, with no full stop, keeps its ending:
    /// كِتَابٌ in a table is kitābun.
    fun pausal(text: String): Said {
        val out = StringBuilder()
        val from = mutableListOf<Int>()
        fun copy(a: Int, b: Int) { for (i in a until b) { out.append(text[i]); from.add(i) } }
        var at = 0
        if (has(text) && anyPause.containsMatchIn(text.trim())) {
            for (m in atPause.findAll(text)) {
                val said = pausalWord(m.value)
                if (said == m.value) continue
                copy(at, m.range.first)
                // a changed word is as long or shorter: only its last marks differ
                said.forEachIndexed { i, c -> out.append(c); from.add(m.range.first + i) }
                at = m.range.last + 1
            }
        }
        copy(at, text.length)
        from.add(text.length)
        return Said(out.toString(), from.toIntArray())
    }

    // MARK: The alphabet

    /// Letters of one shape that differ only in their dots, offered together in the letters game.
    private val alike = listOf("بتثن", "جحخ", "دذ", "رز", "سش", "صض", "طظ", "عغ", "فق")
    fun twins(letter: String): List<String> =
        if (letter.length != 1) emptyList()
        else (alike.firstOrNull { letter in it } ?: "").map { it.toString() }.filter { it != letter }

    /// One shape of a letter: a key of ui/en.json for its place in the word, and the letter asked for in it.
    data class Shape(val key: String, val text: String)

    /// Alone, first, in the middle and last. ا د ذ ر ز و never join the letter after them, so they have two
    /// shapes, and ء has one. Empty for anything but one Arabic letter.
    fun shapes(letter: String): List<Shape> {
        val c = letter.singleOrNull()?.takeIf { it in '\u0621'..'\u064A' } ?: return emptyList()
        val j = JOINER
        return when {
            c == 'ء' -> listOf(Shape("alpha.alone", letter))
            joins(letter) -> listOf(
                Shape("alpha.alone", letter), Shape("alpha.first", "$letter$j"),
                Shape("alpha.middle", "$j$letter$j"), Shape("alpha.last", "$j$letter"),
            )
            else -> listOf(Shape("alpha.alone", letter), Shape("alpha.last", "$j$letter"))
        }
    }

    /// A letter that joins neither side's next letter: ا د ذ ر ز و (ء stands alone and needs no note).
    fun neverJoins(letter: String): Boolean = shapes(letter).size == 2

    /// The example word cut round its letter, with the letters still joined: before, the letter, after.
    /// Null when the word does not have the letter. A sign of two letters is found with marks between them (لا in
    /// فَلَافِل), and a vowel mark with the letter that carries it: a mark alone takes no colour.
    fun around(word: String, letter: String): Triple<String, String, String>? {
        val l = letter.replace("\u0640", "").ifEmpty { return null }
        val marks = "[\\u064B-\\u065F\\u0670]*"
        val carrier = if (l.all(::isMark)) "[\\u0621-\\u064A]$marks?" else ""
        val m = Regex(carrier + l.map { Regex.escape("$it") + marks }.joinToString("")).find(word) ?: return null
        val a = word.substring(0, m.range.first)
        val z = word.substring(m.range.last + 1)
        val j1 = if (join(a, m.value)) "$JOINER" else ""
        val j2 = if (join(m.value, z)) "$JOINER" else ""
        return Triple(a + j1, j1 + m.value + j2, j2 + z)
    }

    // MARK: Questions

    /// The tile of an ending that fills the gap of `sentence`: "-ę", and in Arabic the letter as it looks at that
    /// place in the word (ـم after a joining letter).
    fun tile(sentence: String?, ending: String): String {
        val text = Markup.plain(ending)
        if (sentence == null || !has(sentence)) return "-$ending"
        val a = Markup.plain(sentence.substringBefore("___"))
        val b = Markup.plain(sentence.substringAfter("___", "").substringBefore("___"))
        return (if (joins(a)) "\u0640" else "") + text + (if (join(text, b)) "\u0640" else "")
    }

    /// The ending in its gap once it is answered, joined to the letters on both sides.
    fun filling(sentence: String?, ending: String): String {
        if (sentence == null || !has(sentence)) return ending
        val text = Markup.plain(ending)
        val a = Markup.plain(sentence.substringBefore("___"))
        val b = Markup.plain(sentence.substringAfter("___", ""))
        return (if (joins(a)) "$JOINER" else "") + text + (if (join(text, b)) "$JOINER" else "")
    }

    /// A sentence whose gap is an ending: the letters round the gap keep the shape they have in the word.
    fun stems(sentence: String, ending: String): String {
        if (!has(sentence) || "___" !in sentence) return sentence
        val a = sentence.substringBefore("___")
        val b = sentence.substringAfter("___")
        val text = Markup.plain(ending)
        return a + (if (joins(Markup.plain(a))) "$JOINER" else "") + "___" + (if (join(text, Markup.plain(b))) "$JOINER" else "") + b
    }
}
