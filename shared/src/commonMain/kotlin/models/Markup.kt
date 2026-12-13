package com.karrarabdali.languages.models

/// The marks in course-language text (docs/api.md in the website repo):
/// `{acc:ę}` or `{ę}` an ending coloured by its job, `[f:kawa]` a word coloured by gender (it may hold
/// `{...}` marks), `___` a gap, `@name` the learner's name.
object Markup {
    /// A piece of text and the role that colours it: a key of roles.json (`acc`, `v`, `m` ...),
    /// "" for an ending marked without a job, or null for plain text.
    data class Run(val text: String, val role: String?)

    /// The text without marks, to show or speak.
    fun plain(text: String): String = runs(text).joinToString("") { it.text }

    /// The text cut into runs by colour. An ending inside a gendered word takes the ending's colour.
    fun runs(text: String): List<Run> {
        val out = mutableListOf<Run>()
        val genders = mutableListOf<String>()
        val buffer = StringBuilder()
        var inEnding = false
        var endingRole: String? = null

        fun flush() {
            if (buffer.isEmpty()) return
            val role = if (inEnding) (endingRole ?: "") else genders.lastOrNull()
            val last = out.lastOrNull()
            if (last != null && last.role == role) {
                out[out.size - 1] = last.copy(text = last.text + buffer)
            } else {
                out.add(Run(buffer.toString(), role))
            }
            buffer.clear()
        }

        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '{' && !inEnding) {
                flush()
                inEnding = true
                endingRole = null
                val close = text.indexOf('}', i + 1)
                if (close >= 0) {
                    val colon = text.indexOf(':', i + 1)
                    if (colon in (i + 1) until close) {
                        endingRole = text.substring(i + 1, colon)
                        i = colon + 1
                        continue
                    }
                }
            } else if (c == '}' && inEnding) {
                flush()
                inEnding = false
                endingRole = null
            } else if (c == '[' && genderMark(text, i) != null) {
                flush()
                genders.add(genderMark(text, i)!!)
                i += 3
                continue
            } else if (c == ']' && genders.isNotEmpty()) {
                flush()
                genders.removeAt(genders.size - 1)
            } else {
                buffer.append(c)
            }
            i += 1
        }
        flush()
        return out
    }

    /// "m", "f", "n" or "p" when `[g:` starts at `i`.
    private fun genderMark(text: String, i: Int): String? =
        listOf("m", "f", "n", "p").firstOrNull { text.startsWith("[$it:", i) }
}
