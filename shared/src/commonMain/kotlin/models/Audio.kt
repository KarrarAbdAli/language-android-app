package com.karrarabdali.languages.models

import kotlinx.serialization.Serializable
import okio.ByteString.Companion.encodeUtf8

/// `<course>/audio.json`: which lines have a recording (made by the website's tools/voicegen.py).
/// A recording is `assets/audio/<course>/<key>.mp3`; see `Recordings.key`. schema/audio.schema.json.
@Serializable
data class AudioIndex(
    val v: Int,
    val keys: List<String>,
    /// The default narrator's id.
    val narrator: String? = null,
    /// The narrators that have recordings, for the learner to choose between.
    val narrators: List<Narrator>? = null,
    /// Lines recorded again: key and revision (2, 3 ...). A key not listed is revision 1.
    val rev: Map<String, Int>? = null,
) {
    @Serializable
    data class Narrator(
        val id: String,
        val name: String,
    )
}

/// `<course>/timing.json`: where each word starts in a recording of two words or more (made by the
/// website's tools/wordtimes.py). schema/timing.schema.json.
@Serializable
data class WordTiming(
    val v: Int,
    /// A recording's key and the start of each of its words in hundredths of a second, then the end
    /// of the last word. Words as `TextToken.split` finds them in the recorded text.
    val words: Map<String, List<Int>>,
)

/// The recorded lines the app can play, and where their files are.
data class Recordings(
    val keys: Set<String> = emptySet(),
    val rev: Map<String, Int> = emptyMap(),
    /// Word starts of a recording by its key (`WordTiming.words`); empty until timing.json is in.
    val timing: Map<String, List<Int>> = emptyMap(),
    val narrators: List<AudioIndex.Narrator> = emptyList(),
    /// The default narrator: the one that says a line when the learner has not chosen.
    val standard: String = "",
    /// The folder of the course's recordings on the server, ending in /.
    val base: String? = null,
) {
    constructor(index: AudioIndex, base: String) : this(
        keys = index.keys.toSet(),
        rev = index.rev ?: emptyMap(),
        narrators = index.narrators ?: emptyList(),
        standard = index.narrator ?: index.narrators?.firstOrNull()?.id ?: "",
        base = base,
    )

    /// Where a recorded line is: `<key>.mp3`, with `?r=<rev>` when it was recorded again, so the phone
    /// fetches the new file instead of playing a kept copy (RecordingFiles keeps them apart).
    fun url(key: String): String? {
        val base = base ?: return null
        val file = "$base$key.mp3"
        val r = rev[key] ?: return file
        return if (r > 1) "$file?r=$r" else file
    }

    companion object {
        /// The file name of a line: the first 16 hex digits of SHA-1 of "<voice>|<text>", spaces squeezed
        /// to one. The voice is a cast role or `narrator.<id>`. The website works it out the same way.
        fun key(voice: String, text: String): String {
            val squeezed = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.joinToString(" ")
            return "$voice|$squeezed".encodeUtf8().sha1().hex().take(16)
        }
    }
}

/// The learner's voice: a recorded narrator, or the device's own voice.
object VoiceChoice {
    const val key = "voice.narrator"
    /// The device's own text-to-speech voice, even where a recording exists.
    const val system = "system"
}
