package com.karrarabdali.languages.data

import com.karrarabdali.languages.models.TextRange
import io.ktor.client.HttpClient

/// What differs between Android and the desktop (Windows later): where files live, the server
/// address while building, the web client and the sound. Each platform has its `actual` in
/// androidMain or desktopMain, in a file of the same name.
expect object Platform {
    /// The course server this device reaches while building (see Server).
    val standardServer: String
    /// A folder kept between launches (the learner's progress).
    val dataDir: String
    /// A folder the system may empty (kept recordings and downloads).
    val cacheDir: String
    /// The web client, with a disk cache of 1 GB so course files and pictures stay between launches.
    fun httpClient(): HttpClient
    /// Where to get a better system voice on this kind of device, for Settings.
    fun voiceTip(): String
}

/// Small file helpers on the platform's file system.
expect object Files {
    fun readText(path: String): String?
    fun writeText(path: String, text: String)
    fun writeBytes(path: String, bytes: ByteArray)
    fun exists(path: String): Boolean
    /// Removes one file, if it is there.
    fun delete(path: String)
}

/// The platform's sound: recordings played from a file, and the device's own voice.
/// The Speaker decides what to say and with which voice; this only plays and speaks.
expect object VoiceOut {
    /// Plays a local mp3 at `rate` from `startAt` seconds. `done` hears true at the end, false when it
    /// fails. Returns false when the file cannot be played at all.
    fun play(path: String, rate: Double, startAt: Double, done: (Boolean) -> Unit): Boolean
    /// Seconds into the playing recording, or null when none plays.
    fun position(): Double?
    fun stopPlaying()

    /// Says text with the device's best voice for `language` (pl-PL). `onRange` hears the UTF-16
    /// range of each word as it is said; `done` hears true when all was said, false when stopped.
    fun speak(text: String, language: String, rate: Double, pitch: Double, onRange: (TextRange) -> Unit, done: (Boolean) -> Unit)
    fun stopSpeaking()
}

/// The platform's microphone: the learner records a line to hear it next to the voice.
expect object VoiceIn {
    /// The kind of file a recording is: m4a (AAC in MPEG-4) on Android, wav on the desktop.
    val fileType: String
    /// Asks for the microphone if needed; true when it may be used.
    suspend fun allowed(): Boolean
    /// Starts recording to `path`, a file of `fileType`. False when it cannot start.
    fun start(path: String): Boolean
    fun stop()
}

/// A long recording streamed from the web (an official exam part), played as one track.
expect object StreamOut {
    /// Starts or resumes `url`. `failed` hears that it cannot be played, `done` that it ended.
    fun play(url: String, failed: () -> Unit, done: () -> Unit)
    fun pause()
    fun stop()
    /// Seconds played, and the whole length once known.
    fun position(): Double
    fun duration(): Double?
}
