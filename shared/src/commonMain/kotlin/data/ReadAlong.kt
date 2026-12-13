package com.karrarabdali.languages.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.karrarabdali.languages.models.Sentences
import com.karrarabdali.languages.models.TextRange
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/// Plays texts one after another like a recording: play and pause, back and forward, and start from
/// any word. The cursor (`index`, `offset`) is where Play starts. It follows the voice word by word,
/// so Pause leaves it on the word being said and Play goes on from there.
/// Scene words, reading texts and listening stories all play through it.
class ReadAlong {
    data class Track(
        /// What is said, as the voice says it (`Speaker.spoken`). Offsets count UTF-16 units of it.
        val text: String,
        val pitch: Double = 1.0,
        /// The speaker's cast role (lesson cast), so a recording in their own voice plays; null: the narrator.
        val role: String? = null,
        /// Said before the text: the number of a scene word.
        val lead: String? = null,
        /// Seconds of quiet before the text (after the lead, if there is one), at normal speed: in
        /// "Cover and say" the learner says the word here, before the voice does.
        val gap: Double = 0.0,
        /// Seconds of quiet after the track, at normal speed. A second or more is time to repeat it.
        val pause: Double = 0.3,
    )

    var tracks by mutableStateOf<List<Track>>(emptyList())
        private set
    var isPlaying by mutableStateOf(false)
        private set
    /// The track the cursor is on.
    var index by mutableIntStateOf(0)
        private set
    /// Where Play starts in that track: the first UTF-16 unit of a word.
    var offset by mutableIntStateOf(0)
        private set
    /// The word the voice is saying now, in the current track's text.
    var word by mutableStateOf<TextRange?>(null)
        private set
    /// The quiet time when the learner speaks: after a track, or between its number and its text.
    var yourTurn by mutableStateOf(false)
        private set
    /// True once the learner played or moved the cursor: from then on the cursor is shown.
    var touched by mutableStateOf(false)
        private set
    /// Goes up each time the player reaches the end of the last track.
    var rounds by mutableIntStateOf(0)
        private set
    var voice by mutableStateOf("pl-PL")
        private set
    /// Back and forward while paused say the track they land on (for a word list).
    var sayOnSkip = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var run = 0

    /// Gives the player its tracks. Nothing changes when they are the same as before.
    fun load(tracks: List<Track>, voice: String) {
        if (tracks == this.tracks && voice == this.voice) return
        stop()
        this.tracks = tracks
        this.voice = voice
        index = 0
        offset = 0
        touched = false
    }

    /// How far the cursor is through all the tracks, 0 to 1.
    val fraction: Double
        get() {
            if (tracks.isEmpty()) return 0.0
            val i = minOf(index, tracks.size - 1)
            val length = maxOf(tracks[i].text.length, 1)
            return (i + offset.toDouble() / length) / tracks.size
        }

    fun toggle() {
        if (isPlaying) pause() else play()
    }

    /// Plays from the cursor to the end.
    fun play() {
        if (tracks.isEmpty()) return
        halt()
        Speaker.stop()
        if (index >= tracks.size) { index = 0; offset = 0 }
        isPlaying = true
        touched = true
        val my = run
        job = scope.launch { loop(my) }
    }

    /// Stops and keeps the cursor on the word that was being said.
    fun pause() {
        val was = isPlaying
        halt()
        if (was) Speaker.stop()
    }

    /// Stops and forgets the word being said; for leaving the screen.
    fun stop() {
        halt()
        Speaker.stop()
        word = null
    }

    /// Puts the cursor on a word (or the start of a track). A playing player goes on from there.
    fun seek(track: Int, offset: Int = 0) {
        if (track !in tracks.indices) return
        val was = isPlaying
        if (was) { halt(); Speaker.stop() }
        index = track
        this.offset = offset
        word = null
        touched = true
        if (was) play()
    }

    /// A tap on a word or a track. While playing, the voice goes on from there. While paused, it says
    /// only what was tapped and leaves the cursor on it, so Play starts there.
    fun tap(track: Int, offset: Int = 0, say: String) {
        if (isPlaying) {
            seek(track, offset)
        } else {
            seek(track, offset)
            val known = track in tracks.indices
            val whole = known && tracks[track].text == say
            Speaker.say(say, voice, pitch = if (known) tracks[track].pitch else 1.0, role = if (whole) tracks[track].role else null)
        }
    }

    fun next() = move(minOf(index + 1, maxOf(tracks.size - 1, 0)))

    /// Back to the start of this track, or to the track before when the cursor is already at its start.
    fun previous() = move(if (offset > 0) index else maxOf(index - 1, 0))

    private fun move(track: Int) {
        if (!isPlaying && sayOnSkip && track in tracks.indices) tap(track, say = tracks[track].text) else seek(track)
    }

    /// The new speed counts from the word being said.
    fun speedChanged() {
        if (isPlaying) seek(index, offset)
    }

    /// Stops the loop without touching the voice.
    private fun halt() {
        run += 1
        job?.cancel()
        job = null
        isPlaying = false
        yourTurn = false
    }

    private suspend fun quiet(seconds: Double) = delay((seconds * 1000).toLong())

    private suspend fun loop(my: Int) {
        while (index < tracks.size) {
            val track = tracks[index]
            if (offset == 0 && (track.lead != null || track.gap > 0)) {
                word = null
                if (track.lead != null) {
                    val said = Speaker.speakPlain(track.lead, voice, track.pitch)
                    if (my != run) return
                    if (!said) { halt(); return }
                }
                yourTurn = track.gap >= 1
                quiet(maxOf(track.gap, 0.12) / (if (track.gap >= 1) Speed.current.rawValue else 1.0))
                yourTurn = false
                if (my != run) return
            }
            // Recordings are made line by line or, for a text, sentence by sentence (the website's
            // speech.py), so the voice goes part by part: each part plays its own recording.
            val text = track.text
            var start = if (offset < text.length) offset else 0
            val parts = Sentences.parts(track.text, track.role)
            var k = parts.indexOfFirst { it.end > start }.let { if (it < 0) 0 else it }
            while (k < parts.size) {
                val part = parts[k]
                val whole = text.substring(part.location, part.end)
                // A recording starts mid-way only when it knows where its words are (timing.json):
                // otherwise go back to the start of the part.
                if (start > part.location && !Speaker.canStart(whole, track.role)) start = part.location
                val recorded = Speaker.hasRecording(whole, track.role)
                val from = if (recorded) part.location else maxOf(start, part.location)
                val said = Speaker.speakPlain(
                    text.substring(from, part.end), voice, track.pitch, track.role,
                    at = if (recorded) maxOf(start - part.location, 0) else 0,
                ) { range ->
                    if (my == run) {
                        val at = TextRange(from + range.location, range.length)
                        word = at
                        offset = at.location
                    }
                }
                if (my != run) return
                // another voice took over (a speaker button): stop here
                if (!said) { halt(); word = null; return }
                k += 1
                start = 0
                if (k < parts.size) {
                    delay(250)
                    if (my != run) return
                }
            }
            word = null
            if (track.pause > 0) {
                yourTurn = track.pause >= 1
                quiet(track.pause / Speed.current.rawValue)
                yourTurn = false
                if (my != run) return
            }
            if (index + 1 >= tracks.size) break
            index += 1
            offset = 0
        }
        halt()
        index = 0
        offset = 0
        word = null
        touched = false
        rounds += 1
    }
}

/// The parts the voice says one by one, as UTF-16 ranges of the text: the whole text when it has a
/// recording (a dialogue line, a word), else its sentences (Sentences.split).
fun Sentences.parts(text: String, role: String? = null): List<TextRange> {
    val all = trimmed(TextRange(0, text.length), text)
    if (all.length <= 0) return listOf(TextRange(0, text.length))
    if (Speaker.hasRecording(text.substring(all.location, all.end), role)) return listOf(all)
    return split(text).ifEmpty { listOf(all) }
}
