package com.karrarabdali.languages.models

/// A stretch of a text in UTF-16 units: where it starts and how long it is (Foundation's NSRange
/// in the iOS app). Kotlin strings count in UTF-16 units too, so offsets match the iOS app's.
data class TextRange(val location: Int, val length: Int) {
    val end: Int get() = location + length

    /// The part both ranges share, empty when they do not meet.
    fun intersection(other: TextRange): TextRange {
        val a = maxOf(location, other.location)
        val b = minOf(end, other.end)
        return if (b > a) TextRange(a, b - a) else TextRange(a, 0)
    }
}

/// The sentences of a text, as UTF-16 ranges. A sentence ends after . ! ? (؟ in Arabic) and a space, but not after a
/// short form (godz., ul., Dr., z. B.), nor after a number with a full stop that goes on (am 3. Mai,
/// im 2. Stock). The website splits the same way (learn.js sentences(), tools/content/speech.py), and
/// records a text sentence by sentence, so each one finds its recording.
object Sentences {
    // Java's \s is only the ASCII spaces; the website's, Python's and Swift's take every Unicode space
    // (a text set out with em spaces must split the same way everywhere)
    private const val SP = """[\s\u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000]"""
    private const val NOT_SP = """[^\s\u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000]"""
    private val sentence = Regex("""$NOT_SP[\s\S]*?(?:[.!?؟]+(?=$SP|$)|$)""")
    private val shortForm = Regex("""(?:^|$SP)(?:godz|ul|np|tel|nr|św|dr|prof|st|str|zi|whg|kü|blk|sof|ca|bzw|hr|fr|mr|mrs|ms|vs|z\.$SP?b|d\.$SP?h|u\.$SP?a)\.$""", RegexOption.IGNORE_CASE)
    private val letter = Regex("""(?:^|$SP)(?:[zdu]|(?:Dr|Prof|Hr|Fr)\.$SP[A-ZÄÖÜ])\.$""")
    private val ordinal = Regex("""(?:^|$SP|\()\d{1,2}\.$""")
    private val goesOn = Regex("""^(?:[a-zäöüß0-9]|(?:Januar|Februar|März|April|Mai|Juni|Juli|August|September|Oktober|November|Dezember|Stock|Klasse|Etage|Mal|Platz|Jahrhundert|Jahrhunderts|OG|Obergeschoss|Woche|Lektion|Kapitel)(?![a-zäöüß]))""")

    fun split(text: String): List<TextRange> {
        val out = mutableListOf<TextRange>()
        for (m in sentence.findAll(text)) {
            val r = trimmed(TextRange(m.range.first, m.range.last + 1 - m.range.first), text)
            if (r.length <= 0) continue
            val last = out.lastOrNull()
            val prev = if (last != null) text.substring(last.location, last.end) else ""
            if (last != null && (shortForm.containsMatchIn(prev) || letter.containsMatchIn(prev) ||
                    (ordinal.containsMatchIn(prev) && goesOn.containsMatchIn(text.substring(r.location, r.end))))) {
                out[out.size - 1] = TextRange(last.location, r.end - last.location)
            } else {
                out.add(r)
            }
        }
        return out
    }

    /// The range without the spaces and line breaks at its ends.
    fun trimmed(r: TextRange, text: String): TextRange {
        var a = r.location
        var b = r.end
        while (a < b && text[a].isWhitespace()) a += 1
        while (b > a && text[b - 1].isWhitespace()) b -= 1
        return TextRange(a, b - a)
    }
}

/// A word of a text, or the spaces and marks between words, and where it starts in UTF-16 units
/// (the units the voice reports words in).
data class TextToken(
    val text: String,
    val isWord: Boolean,
    val start: Int,
) {
    val id: Int get() = start
    val end: Int get() = start + text.length

    /// The word as a dictionary key.
    val key: String get() = text.lowercase()
    val hasLetters: Boolean get() = text.any { it.isLetter() }

    fun contains(offset: Int): Boolean = offset in start until end

    /// Where it is in the text, in UTF-16 units.
    val range: TextRange get() = TextRange(start, end - start)

    companion object {
        /// Cuts plain text into words and the bits between them.
        fun split(text: String): List<TextToken> {
            val out = mutableListOf<TextToken>()
            val piece = StringBuilder()
            var pieceIsWord = false
            var start = 0
            for ((at, c) in text.withIndex()) {
                // a vowel mark stands on the letter before it: it is part of the word (Arabic)
                val isWord = c.isLetterOrDigit() || (Arabic.isMark(c) && pieceIsWord) || ((c == '-' || c == '\'') && pieceIsWord)
                if (piece.isEmpty() || isWord != pieceIsWord || !isWord) {
                    if (piece.isNotEmpty()) out.add(TextToken(piece.toString(), pieceIsWord, start))
                    piece.clear()
                    piece.append(c)
                    pieceIsWord = isWord
                    start = at
                } else {
                    piece.append(c)
                }
            }
            if (piece.isNotEmpty()) out.add(TextToken(piece.toString(), pieceIsWord, start))
            return out
        }
    }
}
