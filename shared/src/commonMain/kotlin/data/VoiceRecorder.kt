package com.karrarabdali.languages.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/// Records the learner saying a line and plays it back, so they can hear themselves next to the
/// voice. The recording stays on the device, in the cache folder, and is replaced by the next one.
/// An exam answer has its own `file` (played back later, at the rating step) and its own `limit`.
class VoiceRecorder(
    /// The longest recording, in seconds.
    val limit: Double = 8.0,
    private val file: String? = null,
    private val playBack: Boolean = true,
) {
    enum class State { Idle, Recording, Recorded, Denied }

    var state by mutableStateOf(State.Idle)
        private set
    var playing by mutableStateOf(false)
        private set

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var timer: Job? = null
    /// Each take gets its own file of ten, so a new take never writes over one the player may still
    /// hold open (Windows does not let an open file be written).
    private var take = 0
    val path: String get() = file?.let { "${Platform.cacheDir}/$it.${VoiceIn.fileType}" }
        ?: "${Platform.cacheDir}/my-voice-${take % 10}.${VoiceIn.fileType}"

    fun record() {
        scope.launch {
            Speaker.stop()
            stopPlaying()
            if (!VoiceIn.allowed()) {
                state = State.Denied
                return@launch
            }
            take += 1
            if (!VoiceIn.start(path)) {
                state = State.Idle
                return@launch
            }
            state = State.Recording
            timer?.cancel()
            timer = scope.launch {
                delay((limit * 1000).toLong())
                finish()
            }
        }
    }

    /// Stops recording and plays the recording back (unless it is an exam answer).
    fun finish() {
        if (state != State.Recording) return
        timer?.cancel()
        VoiceIn.stop()
        state = State.Recorded
        if (playBack) playMine()
    }

    fun playMine() {
        if (state != State.Recorded || !Files.exists(path)) return
        Speaker.stop()
        playing = VoiceOut.play(path, 1.0, 0.0) { playing = false }
    }

    fun stopPlaying() {
        if (playing) VoiceOut.stopPlaying()
        playing = false
    }

    /// Back to nothing recorded, for the next line.
    fun reset() {
        timer?.cancel()
        if (state == State.Recording) VoiceIn.stop()
        stopPlaying()
        if (state != State.Denied) state = State.Idle
    }
}
