package com.karrarabdali.languages.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.karrarabdali.languages.models.TextRange
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Cache
import java.io.File
import java.util.Locale
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

@SuppressLint("StaticFieldLeak")
actual object Platform {
    /// The application context, set once when the app starts (MainActivity).
    lateinit var context: Context
        private set

    fun start(context: Context) {
        this.context = context.applicationContext
    }

    /// Asks the learner for a permission and hears whether it was given. Set by MainActivity, which
    /// can show the system's question.
    var askPermission: ((String, (Boolean) -> Unit) -> Unit)? = null

    /// The emulator reaches the Mac at 10.0.2.2; a phone reaches it at its Wi-Fi address while the
    /// Mac shares `site/` with the website's tools/serve-phone.py.
    actual val standardServer: String
        get() = if (isEmulator) "http://10.0.2.2:8765/" else "http://192.168.68.51:8765/"

    private val isEmulator: Boolean
        get() = Build.FINGERPRINT.contains("generic") || Build.HARDWARE in setOf("ranchu", "goldfish") ||
            Build.PRODUCT.startsWith("sdk") || Build.MODEL.contains("Emulator")

    actual val dataDir: String get() = context.filesDir.absolutePath
    actual val cacheDir: String get() = context.cacheDir.absolutePath

    actual fun httpClient(): HttpClient = HttpClient(OkHttp) {
        engine {
            config { cache(Cache(File(context.cacheDir, "http"), 1L shl 30)) }
        }
    }

    actual fun voiceTip(): String =
        T("For a clearer system voice on Android: Settings > System > Languages > Text-to-speech output, and install a {lang} voice.")
}

actual object Files {
    actual fun readText(path: String): String? = File(path).takeIf { it.exists() }?.readText()

    actual fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())

    /// Written to a side file first and then moved, so a file is never half written.
    actual fun writeBytes(path: String, bytes: ByteArray) {
        val file = File(path)
        file.parentFile?.mkdirs()
        val side = File(file.path + ".part")
        side.writeBytes(bytes)
        if (!side.renameTo(file)) {
            file.writeBytes(bytes)
            side.delete()
        }
    }

    actual fun exists(path: String): Boolean = File(path).exists()

    actual fun delete(path: String) {
        File(path).takeIf { it.isFile }?.delete()
    }
}

/// Recordings play through MediaPlayer, other text through the device's TextToSpeech voice.
/// Every callback comes back on the main thread, where the Speaker runs.
actual object VoiceOut {
    private val main = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null

    private var tts: TextToSpeech? = null
    /// 0 starting, 1 ready, -1 no voice on this device.
    private var ttsState = 0
    private var pending: (() -> Unit)? = null
    private val lines = mutableMapOf<String, Pair<(TextRange) -> Unit, (Boolean) -> Unit>>()
    private var counter = 0
    private val voices = mutableMapOf<String, Voice?>()

    actual fun play(path: String, rate: Double, startAt: Double, done: (Boolean) -> Unit): Boolean {
        stopPlaying()
        return try {
            val p = MediaPlayer()
            p.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            p.setDataSource(path)
            p.prepare()
            if (startAt > 0) p.seekTo((startAt * 1000).toInt())
            p.setOnCompletionListener {
                if (player === it) {
                    player = null
                    it.release()
                    done(true)
                }
            }
            p.setOnErrorListener { mp, _, _ ->
                if (player === mp) {
                    player = null
                    mp.release()
                    done(false)
                }
                true
            }
            player = p
            p.start()
            if (rate != 1.0) p.playbackParams = p.playbackParams.setSpeed(rate.toFloat())
            true
        } catch (e: Exception) {
            stopPlaying()
            false
        }
    }

    actual fun position(): Double? = player?.let { runCatching { it.currentPosition / 1000.0 }.getOrNull() }

    actual fun stopPlaying() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        p.release()
    }

    actual fun speak(
        text: String, language: String, rate: Double, pitch: Double,
        onRange: (TextRange) -> Unit, done: (Boolean) -> Unit,
    ) {
        val engine = tts ?: TextToSpeech(Platform.context) { status ->
            main.post {
                ttsState = if (status == TextToSpeech.SUCCESS) 1 else -1
                pending?.invoke()
                pending = null
            }
        }.also {
            tts = it
            it.setOnUtteranceProgressListener(listener)
        }
        val go = go@{
            if (ttsState != 1) {
                done(false)
                return@go
            }
            // "en-GB#1": the second voice of that accent, so two speakers of an exam sound apart
            val locale = Locale.forLanguageTag(language.substringBefore('#'))
            val variant = language.substringAfter('#', "").toIntOrNull()
            val voice = voices.getOrPut(language) { if (variant != null) otherVoice(engine, locale, variant) else bestVoice(engine, locale) }
            if (voice != null) engine.voice = voice else engine.language = locale
            engine.setSpeechRate(rate.toFloat())
            engine.setPitch(pitch.toFloat())
            counter += 1
            val id = "line$counter"
            lines.clear()
            lines[id] = onRange to done
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, id)
        }
        if (ttsState == 0) pending = go else go()
    }

    actual fun stopSpeaking() {
        pending = null
        lines.clear()
        tts?.stop()
    }

    /// Latin American Spanish (es-419) is read by a Mexican, US or other Latin American Spanish voice
    /// (learn.js NEAR).
    private val near = mapOf("419" to listOf("MX", "US", "CO", "AR", "CL", "PE"))

    /// The best installed voice for the language: of the accent's own country if there is one, then
    /// highest quality, on the device rather than online.
    private fun bestVoice(engine: TextToSpeech, locale: Locale): Voice? {
        val all = runCatching { engine.voices }.getOrNull().orEmpty()
            .filter { it.locale.language == locale.language }
            .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features }
        val own = (listOf(locale.country) + near[locale.country].orEmpty())
            .firstNotNullOfOrNull { c -> all.filter { it.locale.country == c }.ifEmpty { null } }
        return (own ?: all).maxByOrNull { it.quality * 10 - (if (it.isNetworkConnectionRequired) 5 else 0) }
    }

    /// The k-th voice of exactly this language and country on the device (best first), going round
    /// when there are fewer; the best voice of the language when the country has none.
    private fun otherVoice(engine: TextToSpeech, locale: Locale, k: Int): Voice? {
        val own = runCatching { engine.voices }.getOrNull().orEmpty()
            .filter { it.locale.language == locale.language && it.locale.country == locale.country }
            .filter { TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features && !it.isNetworkConnectionRequired }
            .sortedWith(compareByDescending<Voice> { it.quality }.thenBy { it.name })
        return if (own.isEmpty()) bestVoice(engine, locale) else own[k % own.size]
    }

    private val listener = object : UtteranceProgressListener() {
        override fun onStart(utteranceId: String) {}

        override fun onDone(utteranceId: String) {
            main.post { lines.remove(utteranceId)?.second?.invoke(true) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(utteranceId: String) {
            main.post { lines.remove(utteranceId)?.second?.invoke(false) }
        }

        override fun onError(utteranceId: String, errorCode: Int) {
            main.post { lines.remove(utteranceId)?.second?.invoke(false) }
        }

        override fun onStop(utteranceId: String, interrupted: Boolean) {
            main.post { lines.remove(utteranceId)?.second?.invoke(false) }
        }

        override fun onRangeStart(utteranceId: String, start: Int, end: Int, frame: Int) {
            main.post { lines[utteranceId]?.first?.invoke(TextRange(start, end - start)) }
        }
    }
}

/// Records with MediaRecorder. The microphone permission is asked through the activity
/// (`Platform.askPermission`, set by MainActivity).
actual object VoiceIn {
    actual val fileType = "m4a"
    private var recorder: MediaRecorder? = null

    actual suspend fun allowed(): Boolean {
        val context = Platform.context
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) return true
        val ask = Platform.askPermission ?: return false
        return suspendCancellableCoroutine { done -> ask(Manifest.permission.RECORD_AUDIO) { if (done.isActive) done.resume(it) } }
    }

    actual fun start(path: String): Boolean {
        stop()
        return try {
            File(path).parentFile?.mkdirs()
            @Suppress("DEPRECATION")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(Platform.context) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioSamplingRate(44_100)
            r.setAudioChannels(1)
            r.setAudioEncodingBitRate(96_000)
            r.setOutputFile(path)
            r.prepare()
            r.start()
            recorder = r
            true
        } catch (e: Exception) {
            stop()
            false
        }
    }

    actual fun stop() {
        val r = recorder ?: return
        recorder = null
        runCatching { r.stop() }
        r.release()
    }
}

actual object StreamOut {
    private var player: MediaPlayer? = null
    private var url: String? = null
    private var ready = false
    private var wantPlay = false

    actual fun play(url: String, failed: () -> Unit, done: () -> Unit) {
        val current = player
        if (current != null && this.url == url) {
            wantPlay = true
            if (ready) current.start()
            return
        }
        stop()
        this.url = url
        wantPlay = true
        try {
            val p = MediaPlayer()
            p.setAudioAttributes(
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build(),
            )
            p.setDataSource(url)
            p.setOnPreparedListener {
                if (player !== it) return@setOnPreparedListener
                ready = true
                if (wantPlay) it.start()
            }
            p.setOnCompletionListener { if (player === it) { stop(); done() } }
            p.setOnErrorListener { mp, _, _ -> if (player === mp) { stop(); failed() }; true }
            player = p
            p.prepareAsync()
        } catch (e: Exception) {
            stop()
            failed()
        }
    }

    actual fun pause() {
        wantPlay = false
        if (ready) player?.pause()
    }

    actual fun stop() {
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        url = null
        ready = false
        wantPlay = false
    }

    actual fun position(): Double = if (ready) (player?.currentPosition ?: 0) / 1000.0 else 0.0

    actual fun duration(): Double? = if (ready) player?.duration?.takeIf { it > 0 }?.div(1000.0) else null
}
