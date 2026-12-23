package com.karrarabdali.languages.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.karrarabdali.languages.design.Learner
import com.karrarabdali.languages.models.Arabic
import com.karrarabdali.languages.models.Markup
import com.karrarabdali.languages.models.Recordings
import com.karrarabdali.languages.models.TextRange
import com.karrarabdali.languages.models.TextToken
import com.karrarabdali.languages.models.VoiceChoice
import com.russhwolf.settings.Settings
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/// How fast the voice speaks. The player bar changes it; every voice in the app follows it.
enum class Speed(val rawValue: Double) {
    Fast(1.25),
    Normal(1.0),
    Slower(0.8),
    Slow(0.6);

    val label: String
        get() = when (this) {
            Fast -> "1.25×"
            Normal -> "1×"
            Slower -> "0.8×"
            Slow -> "0.6×"
        }

    /// The next speed when the speed button is tapped: up step by step, then back to the slowest.
    val next: Speed
        get() = when (this) {
            Slow -> Slower
            Slower -> Normal
            Normal -> Fast
            Fast -> Slow
        }

    companion object {
        const val key = "speed"

        var current: Speed
            get() = Settings().getDouble(key, 1.0).let { v -> entries.firstOrNull { it.rawValue == v } } ?: Normal
            set(value) = Settings().putDouble(key, value.rawValue)
    }
}

/// Whether the voice says a scene word's number before the word. On unless the learner turns it off.
object SayNumbers {
    const val key = "scene.numbers"
}

/// Says course-language text: the course's recording of the line in the narrator the learner chose
/// (ElevenLabs, `audio.json`) when there is one, otherwise the device's best voice for the language.
/// Settings > Voice can choose the device's voice for everything.
object Speaker {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /// The recorded lines; the course store fills it in when the course loads.
    var recordings by mutableStateOf(Recordings())

    /// Counts every start and stop, so a late callback from an earlier line cannot end the new one.
    private var turn = 0
    private var waiting: CompletableDeferred<Boolean>? = null
    /// Hears the range of each word of the current line as it is said.
    private var onWord: ((TextRange) -> Unit)? = null
    private var follower: Job? = null

    /// Text as the voice says it: no colour marks, the learner's name for @name, a pause for a gap.
    fun spoken(text: String): String = Learner.fill(Markup.plain(text)).replace("___", "…")

    /// The narrator whose recordings play, or null for the device's own voice.
    val narrator: String?
        get() {
            val chosen = Settings().getString(VoiceChoice.key, "")
            val r = recordings
            if (chosen == VoiceChoice.system || r.keys.isEmpty()) return null
            if (r.narrators.any { it.id == chosen }) return chosen
            return r.standard.ifEmpty { null }
        }

    /// The recording of a line: in its speaker's cast role (`role`, from the lesson's cast) when that
    /// role has its own voice, else said by the chosen narrator or the default one. The website tries
    /// the same voices in the same order (learn.js playRecorded).
    private fun recording(text: String, role: String? = null): String? {
        val narrator = narrator ?: return null
        val voices = mutableListOf<String>()
        if (!role.isNullOrEmpty() && role != "narrator") voices.add(role)
        for (name in listOf(narrator, recordings.standard)) if (name.isNotEmpty()) voices.add("narrator.$name")
        for (v in voices) {
            val key = Recordings.key(v, text)
            if (key in recordings.keys) return recordings.url(key)
        }
        return null
    }

    /// True when the text (as `spoken` gives it) has a recording, or the learner chose the device's
    /// voice, which can say anything.
    fun canSay(text: String, role: String? = null): Boolean = narrator == null || recording(spoken(text), role) != null

    /// True when this exact text, already as the voice says it, has a recording.
    fun hasRecording(plain: String, role: String? = null): Boolean = recording(plain, role) != null

    /// True when this text, already as the voice says it, has a recording that can start at any word
    /// (it has word timings), or no recording at all (the device's voice starts anywhere).
    fun canStart(plain: String, role: String? = null): Boolean {
        val url = recording(plain, role) ?: return true
        return timing(url, plain) != null
    }

    /// The words of a text as the voice says them: their UTF-16 ranges (`TextToken.split`).
    fun wordRanges(text: String): List<TextRange> = TextToken.split(text).filter { it.isWord }.map { it.range }

    /// When each word of a recording starts, in seconds, then the end of the last word: from
    /// timing.json, if it has the recording and counts the same words.
    private fun timing(url: String, text: String): List<Double>? {
        val key = url.substringAfterLast("/").substringBefore(".mp3")
        val starts = recordings.timing[key] ?: return null
        if (starts.size != wordRanges(text).size + 1) return null
        return starts.map { it / 100.0 }
    }

    /// Says the text and returns at once. With `onlyRecorded`, a text with no recording stays quiet
    /// (unless the learner chose the device's voice): for words the website never says aloud.
    fun say(text: String, voice: String, pitch: Double = 1.0, role: String? = null, onlyRecorded: Boolean = false) {
        stop()
        val plain = spoken(text)
        // an empty table cell ("—") has nothing to say
        if (plain.none { it.isLetterOrDigit() }) return
        val url = recording(plain, role)
        if (url != null) {
            play(url, plain, voice, pitch)
        } else if (!onlyRecorded || narrator == null) {
            start(plain, voice, pitch)
        }
    }

    /// Says the text and returns when it has been said (true) or was stopped (false).
    suspend fun speak(text: String, voice: String, pitch: Double = 1.0, role: String? = null): Boolean =
        speakPlain(spoken(text), voice, pitch, role)

    /// Says text exactly as given and returns when it has been said (true) or was stopped (false).
    /// `onWord` hears the range of each word in `text` as the voice reaches it. A recording with word
    /// timings can start at the word at UTF-16 offset `at` (see `canStart`).
    suspend fun speakPlain(
        text: String, voice: String, pitch: Double = 1.0, role: String? = null, at: Int = 0,
        onWord: ((TextRange) -> Unit)? = null,
    ): Boolean {
        stop()
        val url = recording(text, role)
        val done = CompletableDeferred<Boolean>()
        waiting = done
        this.onWord = onWord
        if (url != null) play(url, text, voice, pitch, at) else start(text, voice, pitch)
        return done.await()
    }

    /// Says text in the device's voice for `language` (a speaker of an exam's recording, `ExamCast`;
    /// "en-GB#1" is another voice of that accent) and returns when it has been said (true) or was
    /// stopped (false). Exam recordings are never the course narrator's.
    suspend fun speakAs(text: String, language: String, pitch: Double = 1.0): Boolean {
        stop()
        val plain = spoken(text)
        val done = CompletableDeferred<Boolean>()
        waiting = done
        start(plain, language, pitch)
        return done.await()
    }

    /// Plays a short sound (the signal before a recording) and returns when it has ended (true), or at once
    /// when it cannot be fetched or is stopped (false).
    suspend fun signal(url: String): Boolean {
        stop()
        val mine = turn
        val file = RecordingFiles.local(url) ?: return false
        if (mine != turn) return false
        val done = CompletableDeferred<Boolean>()
        waiting = done
        if (!VoiceOut.play(file, 1.0, 0.0) { said -> if (mine == turn) played(said) }) return false
        return done.await()
    }

    fun stop() {
        turn += 1
        onWord = null
        follower?.cancel()
        follower = null
        VoiceOut.stopPlaying()
        VoiceOut.stopSpeaking()
        finish(false)
    }

    /// Plays a recording, fetched once and then kept. If it cannot be fetched or played, the device's
    /// voice says the text instead.
    private fun play(url: String, text: String, voice: String, pitch: Double, at: Int = 0) {
        val mine = turn
        scope.launch {
            val file = RecordingFiles.local(url)
            if (mine != turn) return@launch
            val words = wordRanges(text)
            val starts = timing(url, text)
            // start at the asked word, a moment before it so its first sound is whole
            var from = 0.0
            if (starts != null && at > 0) {
                val i = words.indexOfFirst { it.end > at }
                if (i > 0) from = maxOf(0.0, starts[i] - 0.06)
            }
            val rate = Speed.current.rawValue
            val playing = file != null && VoiceOut.play(file, rate, from) { said ->
                if (mine == turn) played(said)
            }
            if (!playing) {
                start(text, voice, pitch)
                return@launch
            }
            if (starts != null) {
                follow(mine, words, starts, rate)
            } else {
                // no word timings: the whole line lights up while it plays
                onWord?.invoke(TextRange(0, text.length))
            }
        }
    }

    /// Tells `onWord` which word the recording has reached, about 25 times a second. The word lights
    /// up 0.08 s before its sound, so the eye meets it with the voice.
    private fun follow(mine: Int, words: List<TextRange>, starts: List<Double>, rate: Double) {
        follower = scope.launch {
            var last = -1
            while (mine == turn) {
                val now = VoiceOut.position() ?: break
                val t = now + 0.08 * rate
                val k = (starts.indexOfLast { it <= t }).coerceIn(0, words.size - 1)
                if (k != last) {
                    last = k
                    onWord?.invoke(words[k])
                }
                delay(40)
            }
        }
    }

    private fun played(said: Boolean) {
        follower?.cancel()
        follower = null
        onWord = null
        finish(said)
    }

    private fun start(text: String, voice: String, pitch: Double) {
        val mine = turn
        // Arabic: the last short vowel before a pause is not said; the words are still found in the text on screen
        val spoken = if (voice.startsWith("ar")) Arabic.pausal(text) else null
        VoiceOut.speak(
            spoken?.text ?: text, voice, rate = 0.92 * Speed.current.rawValue, pitch = pitch.coerceIn(0.5, 2.0),
            onRange = { if (mine == turn) onWord?.invoke(spoken?.shown(it) ?: it) },
            done = { said ->
                if (mine == turn) {
                    onWord = null
                    finish(said)
                }
            },
        )
    }

    private fun finish(said: Boolean) {
        waiting?.complete(said)
        waiting = null
    }
}

/// Recorded lines, fetched from the server once and kept in the app's cache folder. A line's file
/// name comes from its text and voice, so a changed line is a new file.
object RecordingFiles {
    private val folder get() = "${Platform.cacheDir}/audio"
    private val lock = Mutex()

    /// The file on this device, or null when it cannot be fetched.
    suspend fun local(url: String): String? = lock.withLock {
        // assets/audio/pl/<key>.mp3 is kept as audio/pl-<key>.mp3, and <key>.mp3?r=2 as audio/pl-<key>-r2.mp3
        val path = url.substringBefore("?")
        val r = url.substringAfter("?r=", "").ifEmpty { null }
        val name = path.substringAfterLast("/").removeSuffix(".mp3") + (r?.let { "-r$it" } ?: "") + ".mp3"
        val course = path.substringBeforeLast("/").substringAfterLast("/")
        val file = "$folder/$course-$name"
        if (Files.exists(file)) return@withLock file
        try {
            val response = Web.client.get(url)
            if (response.status.value != 200) return@withLock null
            val bytes = response.bodyAsBytes()
            if (bytes.isEmpty()) return@withLock null
            withContext(Dispatchers.Default) { Files.writeBytes(file, bytes) }
            file
        } catch (e: Exception) {
            null
        }
    }
}
