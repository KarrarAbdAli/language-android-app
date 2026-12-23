package com.karrarabdali.languages.design

import com.karrarabdali.languages.models.Arabic
import com.karrarabdali.languages.models.FormEnding
import com.karrarabdali.languages.models.TextToken

/// What colours the learner's own text: whole words by gender or as verbs (`tags`), and the forms
/// the course shows with a coloured ending (`ends`). From `CourseStore.textColours()`.
data class TextColours(
    val tags: Map<String, String> = emptyMap(),
    val ends: Map<String, List<FormEnding>> = emptyMap(),
)

/// The learner's own text in the course colours, by the rules in the website's docs/api.md
/// ("Colours in the learner's own text"). The website's `colourText` in learn.js does the same.
object LiveColour {
    data class Piece(
        val text: String,
        /// The role whose colour it takes, or null for plain text.
        val job: String?,
    )

    /// The order of the roles in roles.json, for the key.
    val order = listOf("m", "f", "n", "p", "acc", "gen", "loc", "ins", "dat", "voc", "v", "x")
    private val cases = setOf("acc", "gen", "loc", "ins", "dat", "voc")
    private val genders = setOf("m", "f", "n", "p")
    /// Verbs that take the genitive: szukam brata, słucham muzyki.
    private val genitiveVerbs = listOf("szuka", "potrzebuj", "słucha", "używa", "życz", "boj", "boi", "unika", "pilnuj", "nienawidz")
    /// Each preposition's jobs, in the order to try them.
    private val prepositions: Map<String, List<String>> = buildMap {
        putAll(
            mapOf(
                "w" to listOf("loc", "acc"), "we" to listOf("loc", "acc"), "na" to listOf("loc", "acc"), "o" to listOf("loc", "acc"),
                "po" to listOf("loc", "acc"), "przy" to listOf("loc"), "z" to listOf("ins", "gen"), "ze" to listOf("ins", "gen"),
                "za" to listOf("ins", "acc"), "pod" to listOf("ins", "acc"), "nad" to listOf("ins", "acc"), "przed" to listOf("ins", "acc"),
                "między" to listOf("ins", "acc"), "przez" to listOf("acc"), "k" to listOf("dat"), "ku" to listOf("dat"),
                "dzięki" to listOf("dat"), "przeciw" to listOf("dat"), "przeciwko" to listOf("dat"), "wbrew" to listOf("dat"),
            ),
        )
        val genitive = "do od ode bez dla u obok koło około oprócz zamiast według podczas wśród spod zza znad sprzed naprzeciwko wokół dookoła blisko"
        for (word in genitive.split(" ")) put(word, listOf("gen"))
    }
    private val clauseEnd = ".,!?;:()–—…\n؟،؛".toSet()
    private val sentenceEnd = ".!?…\n؟".toSet()

    data class Result(val pieces: List<Piece>, val used: List<String>)

    /// The text in pieces, each with its colour, and the roles it uses in the order of roles.json.
    fun pieces(text: String, colours: TextColours): Result {
        val tokens = TextToken.split(text)
        val out = mutableListOf<Piece>()
        val used = mutableSetOf<String>()
        for ((i, token) in tokens.withIndex()) {
            if (!token.isWord || !token.hasLetters) {
                out.add(Piece(token.text, null))
                continue
            }
            val low = token.text.lowercase()
            // The words before it in the same clause, nearest first, without się.
            val before = mutableListOf<String>()
            var first = true
            var k = i - 1
            while (k >= 0 && before.size < 3) {
                val t = tokens[k]
                if (t.isWord) {
                    first = false
                    if (t.key != "się") before.add(t.key)
                } else if (t.text.any { it in clauseEnd }) {
                    if (first && t.text.none { it in sentenceEnd }) first = false
                    break
                }
                k -= 1
            }
            // The next word, if it is in the same clause.
            var next: String? = null
            for (t in tokens.drop(i + 1)) {
                if (t.isWord) { next = t.key; break }
                if (t.text.any { it in clauseEnd }) break
            }
            // A capital inside a sentence is a name: z Polski (gen), not polski (m).
            val capital = token.text.firstOrNull()?.isUpperCase() == true && !first
            val found = (if (capital) colours.ends[token.text] else null) ?: colours.ends[low]
            val letters = token.text
            val end = found?.let { pick(it, before, next, colours.tags, colours.ends) }
            if (end != null && end.at + end.len <= letters.length) {
                used.add(end.job)
                if (end.at > 0) out.add(Piece(letters.substring(0, end.at), null))
                out.add(Piece(letters.substring(end.at, end.at + end.len), end.job))
                if (end.at + end.len < letters.length) out.add(Piece(letters.substring(end.at + end.len), null))
            } else {
                // Arabic is typed without its vowel marks
                val tag = colours.tags[low] ?: colours.tags[Arabic.bare(low)]
                if (tag != null) {
                    val job = if (tag == "pl") "p" else tag
                    used.add(job)
                    out.add(Piece(token.text, job))
                } else {
                    out.add(Piece(token.text, null))
                }
            }
        }
        return Result(out, order.filter { it in used })
    }

    /// Which of a form's jobs it does here, from the words around it; null leaves the ending plain.
    fun pick(found: List<FormEnding>, before: List<String>, next: String?, tags: Map<String, String>, ends: Map<String, List<FormEnding>>): FormEnding? {
        if (found.size == 1) return found[0]
        fun has(job: String): FormEnding? = found.firstOrNull { it.job == job }
        val prep = before.take(2).firstOrNull { prepositions[it] != null }
        if (prep != null) return prepositions[prep]?.firstNotNullOfOrNull { has(it) }
        if ("nie" in before.take(3)) has("gen")?.let { return it }
        val verb = before.firstOrNull()
        if (verb != null && genitiveVerbs.any { verb.startsWith(it) }) has("gen")?.let { return it }
        val jobs = found.map { it.job }
        if (jobs.all { it in cases }) return found[0]
        if (next != null && jobs.all { it in genders }) {
            // The next word's gender: its tag, or its own ending when that has one job (białe koty).
            val tag = tags[next]
            if (tag != null) return has(if (tag == "pl") "p" else tag)
            val own = ends[next]
            if (own != null && own.size == 1) return has(own[0].job)
        }
        return null
    }
}
