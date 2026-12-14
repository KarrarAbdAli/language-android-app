package com.karrarabdali.languages.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/// `<course>/exams.json`: every exam of the course, ours and official, with where it comes from.
/// One row per exam, ready for a database table. schema/exam-bank.schema.json.
@Serializable
data class ExamBank(
    val v: Int,
    val official: Official? = null,
    val exams: List<Entry>,
) {
    /// Who publishes the official exams, and whether we may show them.
    @Serializable
    data class Official(
        val publisher: String,
        val site: String,
        val samples: String? = null,
        val past: String? = null,
        val rights: Rights,
        val about: Localized,
        /// A course whose official tests we only link to (IELTS, TOEFL): the test makers' free pages.
        val links: List<Link>? = null,
    )

    /// One test maker's free practice page, for the levels it suits.
    @Serializable
    data class Link(
        val title: Localized,
        val url: String,
        val about: Localized? = null,
        val levels: List<Level>? = null,
    )

    @Serializable
    data class Entry(
        val id: String,
        val level: Level,
        val kind: Kind,
        /// The exam for children and young people (dzieci i młodzież).
        val youth: Boolean? = null,
        val title: Localized,
        /// The official name, in the course language.
        val name: String? = null,
        val year: Int? = null,
        val date: String? = null,
        val source: Source? = null,
        val answers: Answers,
        val rights: Rights,
        /// `exams/<id>.json` exists: the exam can be taken in the app.
        val open: Boolean,
    ) {
        /// The entry the exam screen opens.
        val exam: ExamEntry get() = ExamEntry(id, title, open)
    }

    @Serializable
    enum class Kind { @SerialName("mock") Mock, @SerialName("sample") Sample, @SerialName("past") Past }

    /// Who wrote the answer key.
    @Serializable
    enum class Answers { @SerialName("ours") Ours, @SerialName("official") Official, @SerialName("langjoy") Langjoy, @SerialName("none") None }

    /// ours: our own text. pending: the publisher has not given permission yet. approved: it has.
    @Serializable
    enum class Rights { @SerialName("ours") Ours, @SerialName("pending") Pending, @SerialName("approved") Approved }

    /// The official files: shown as links, and the recording is played from there.
    @Serializable
    data class Source(
        val publisher: String,
        val page: String,
        val paper: String,
        val audio: String? = null,
        val transcript: String? = null,
        val key: String? = null,
    )

    /// The official exams of one level, adults first.
    fun official(level: Level): List<Entry> = exams.filter { it.kind != Kind.Mock && it.level == level }
}
