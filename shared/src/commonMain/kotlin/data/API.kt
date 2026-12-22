package com.karrarabdali.languages.data

import com.karrarabdali.languages.models.*
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.serialization.DeserializationStrategy

/// Reads the course files (docs/api.md in the website repo). All course data comes through here,
/// so moving the course behind accounts later changes only this file.
class API(private val client: HttpClient = Web.client) {
    suspend fun manifest(): Manifest = file(Manifest.serializer(), "manifest.json")
    suspend fun catalog(): Catalog = file(Catalog.serializer(), "catalog.json")
    suspend fun roles(): Roles = file(Roles.serializer(), "roles.json")
    suspend fun course(code: String): Course = file(Course.serializer(), "$code/course.json")
    suspend fun unit(code: String, id: String): CourseUnit = file(CourseUnit.serializer(), "$code/units/$id.json")
    suspend fun wordList(code: String, id: String): WordList = file(WordList.serializer(), "$code/words/$id.json")
    suspend fun lesson(code: String, id: String): Lesson = file(Lesson.serializer(), "$code/lessons/$id.json")
    suspend fun exam(code: String, id: String): Exam = file(Exam.serializer(), "$code/exams/$id.json")
    suspend fun lexicon(code: String): Lexicon = file(Lexicon.serializer(), "$code/lexicon.json")
    suspend fun rules(code: String): CourseRules = file(CourseRules.serializer(), "$code/rules.json")
    suspend fun grammarData(code: String): GrammarData = file(GrammarData.serializer(), "$code/grammar.json")
    /// Every exam of the course, ours and official, with where it comes from.
    suspend fun examBank(code: String): ExamBank = file(ExamBank.serializer(), "$code/exams.json")
    /// Which lines have a recording.
    suspend fun audio(code: String): AudioIndex = file(AudioIndex.serializer(), "$code/audio.json")
    /// Where each word starts in the recordings.
    suspend fun timing(code: String): WordTiming = file(WordTiming.serializer(), "$code/timing.json")
    /// The interface text in one base language (the website's too).
    suspend fun ui(lang: String): UIStrings = file(UIStringsSerializer, "ui/$lang.json")

    /// The address of the manifest, which `assetBase` is relative to.
    val manifestURL: String get() = Server.api + "manifest.json"

    private suspend fun <T> file(strategy: DeserializationStrategy<T>, path: String): T {
        val response = load(Server.api + path)
        if (response.status.value != 200) throw APIError.Status(response.status.value, path)
        val text = response.bodyAsText()
        return try {
            CourseJson.decodeFromString(strategy, text)
        } catch (e: Exception) {
            throw APIError.Shape(path, e)
        }
    }

    /// Asks the server whether the file has changed (it answers "not modified" when it has not), so a new
    /// lesson shows at once. With no connection, the copy read before is used.
    private suspend fun load(url: String): HttpResponse = try {
        client.get(url) { header(HttpHeaders.CacheControl, "max-age=0") }
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        val saved = try {
            client.get(url) { header(HttpHeaders.CacheControl, "only-if-cached, max-stale=31536000") }
        } catch (_: Exception) {
            null
        }
        if (saved?.status?.value != 200) throw e
        saved
    }
}

sealed class APIError(message: String) : Exception(message) {
    class Status(val code: Int, val path: String) : APIError("The server answered $code for $path.")
    class Shape(val path: String, val error: Throwable) : APIError("$path does not match the app's model: ${error.message}")
}

/// The one web client of the app (URLSession.shared in the iOS app).
object Web {
    val client: HttpClient by lazy { Platform.httpClient() }
}
