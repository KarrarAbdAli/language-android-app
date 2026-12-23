package com.karrarabdali.languages.data

import com.karrarabdali.languages.models.TextRange
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import javafx.scene.media.Media
import javafx.scene.media.MediaPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Cache
import java.io.File
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.TargetDataLine
import javax.swing.SwingUtilities
import kotlin.math.ln
import kotlin.math.roundToInt
import javafx.application.Platform as PlatformFx
import javafx.util.Duration as FxDuration

actual object Platform {
    /// The desktop app runs on the Mac (or a Windows PC) that serves `site/`.
    actual val standardServer: String = "http://127.0.0.1:8765/"

    /// ~/Library/Application Support/Langjoy on a Mac, %APPDATA%\Langjoy on Windows.
    actual val dataDir: String by lazy {
        val home = System.getProperty("user.home")
        val os = System.getProperty("os.name").lowercase()
        when {
            "mac" in os -> "$home/Library/Application Support/Langjoy"
            "win" in os -> (System.getenv("APPDATA") ?: home) + "\\Langjoy"
            else -> "$home/.local/share/langjoy"
        }
    }

    actual val cacheDir: String by lazy {
        val home = System.getProperty("user.home")
        val os = System.getProperty("os.name").lowercase()
        when {
            "mac" in os -> "$home/Library/Caches/Langjoy"
            "win" in os -> (System.getenv("LOCALAPPDATA") ?: home) + "\\Langjoy\\Cache"
            else -> "$home/.cache/langjoy"
        }
    }

    actual fun httpClient(): HttpClient = HttpClient(OkHttp) {
        engine {
            config { cache(Cache(File(cacheDir, "http"), 1L shl 30)) }
        }
    }

    actual fun voiceTip(): String = when (DesktopOs.current) {
        DesktopOs.Mac -> T("For a clearer system voice on a Mac: System Settings > Accessibility, choose the system voice, and download a {lang} voice such as Zosia (Enhanced).")
        else -> T("For a clearer system voice on Windows: Settings > Time & language > Speech, and add a {lang} voice.")
    }
}

actual object Files {
    actual fun readText(path: String): String? = File(path).takeIf { it.exists() }?.readText()

    actual fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())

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

/// Plays recordings with JavaFX's media player, and says lines with the system's own voice: Windows'
/// speech (through PowerShell, word by word) or the Mac's `say` when the desktop app runs on a Mac.
actual object VoiceOut {
    private var player: MediaPlayer? = null
    private var speech: Process? = null

    actual fun play(path: String, rate: Double, startAt: Double, done: (Boolean) -> Unit): Boolean {
        stopPlaying()
        return try {
            Fx.start()
            val p = MediaPlayer(Media(File(path).toURI().toString()))
            player = p
            p.rate = rate
            p.setOnReady {
                if (startAt > 0) p.seek(FxDuration.seconds(startAt))
                p.play()
            }
            p.setOnEndOfMedia { onUi { if (player === p) { player = null; p.dispose(); done(true) } } }
            p.setOnError { onUi { if (player === p) { player = null; p.dispose(); done(false) } } }
            true
        } catch (e: Throwable) {
            stopPlaying()
            false
        }
    }

    actual fun position(): Double? = player?.let { p -> runCatching { p.currentTime.toSeconds() }.getOrNull()?.takeIf { it.isFinite() } }

    actual fun stopPlaying() {
        val p = player ?: return
        player = null
        runCatching { p.stop() }
        runCatching { p.dispose() }
    }

    actual fun speak(text: String, language: String, rate: Double, pitch: Double, onRange: (TextRange) -> Unit, done: (Boolean) -> Unit) {
        stopSpeaking()
        // "en-GB#1" asks Android for another voice of the accent; here the accent's voice says it
        val lang = language.substringBefore('#')
        val command = when (DesktopOs.current) {
            DesktopOs.Windows -> WindowsVoice.command(text, lang, rate)
            DesktopOs.Mac -> MacVoice.command(text, lang, rate)
            DesktopOs.Other -> null
        }
        if (command == null) return done(false)
        val process = runCatching { ProcessBuilder(command).redirectErrorStream(true).start() }.getOrNull() ?: return done(false)
        speech = process
        Thread {
            // Windows' voice writes "W <start> <length>" for each word it starts
            process.inputStream.bufferedReader(Charsets.UTF_8).forEachLine { line ->
                val parts = line.trim().split(" ")
                if (parts.size == 3 && parts[0] == "W") {
                    val start = parts[1].toIntOrNull()
                    val length = parts[2].toIntOrNull()
                    if (start != null && length != null) onUi { if (speech === process) onRange(TextRange(start, length)) }
                }
            }
            val said = process.waitFor() == 0
            onUi { if (speech === process) { speech = null; done(said) } }
        }.apply { isDaemon = true }.start()
    }

    actual fun stopSpeaking() {
        val process = speech ?: return
        speech = null
        process.destroy()
    }
}

/// Windows' own voices through System.Speech. A small helper is compiled once into the cache folder,
/// so each line only starts PowerShell. The line goes in as Base64 of UTF-16, so any character is safe,
/// and the word positions it writes are UTF-16 offsets, as TextRange wants.
private object WindowsVoice {
    private val helper: File get() = File(Platform.cacheDir, "say-1.dll")

    private const val SOURCE = """
using System; using System.Speech.Synthesis;
public static class LangjoySay {
  public static int Run(string base64, string lang, int rate) {
    string text = System.Text.Encoding.Unicode.GetString(Convert.FromBase64String(base64));
    using (var s = new SpeechSynthesizer()) {
      VoiceInfo pick = null;
      foreach (var v in s.GetInstalledVoices())
        if (v.Enabled && v.VoiceInfo.Culture.Name.StartsWith(lang, StringComparison.OrdinalIgnoreCase)) { pick = v.VoiceInfo; break; }
      if (pick == null) return 2;
      s.SelectVoice(pick.Name);
      s.Rate = rate;
      s.SetOutputToDefaultAudioDevice();
      s.SpeakProgress += (o, e) => { Console.Out.WriteLine("W " + e.CharacterPosition + " " + e.CharacterCount); Console.Out.Flush(); };
      s.Speak(text);
      return 0;
    }
  }
}
"""

    fun command(text: String, language: String, rate: Double): List<String> {
        val base64 = java.util.Base64.getEncoder().encodeToString(text.toByteArray(Charsets.UTF_16LE))
        // 0 is the normal pace; each step of 10 is about three times faster or slower
        val pace = (10 * ln(rate) / ln(3.0)).roundToInt().coerceIn(-10, 10)
        val lang = language.substringBefore("-")
        val path = helper.absolutePath.replace("'", "''")
        val load = if (helper.exists()) "Add-Type -Path '$path'"
        else "New-Item -ItemType Directory -Force -Path '${helper.parent.replace("'", "''")}' | Out-Null\n" +
            "Add-Type -ReferencedAssemblies System.Speech -OutputAssembly '$path' -TypeDefinition @'\n$SOURCE\n'@\nAdd-Type -Path '$path'"
        val script = "Add-Type -AssemblyName System.Speech\n$load\nexit [LangjoySay]::Run('$base64', '$lang', $pace)"
        // the whole script as Base64 of UTF-16, so no quoting on the command line can break it
        val encoded = java.util.Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        return listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded)
    }
}

/// The Mac's `say`, for running the desktop app on a Mac while building. It reports no words.
private object MacVoice {
    fun command(text: String, language: String, rate: Double): List<String> {
        val voice = voiceFor(language) ?: return listOf("say", "-r", "${(175 * rate).roundToInt()}", text)
        return listOf("say", "-v", voice, "-r", "${(175 * rate).roundToInt()}", text)
    }

    private val voices = mutableMapOf<String, String?>()

    /// The first installed voice for the language, from `say -v ?`: "Zosia   pl_PL   # Witaj…". When the
    /// country has none, one of the same language: the Mac's Arabic voice belongs to no country ("ar_001").
    private fun voiceFor(language: String): String? = voices.getOrPut(language) {
        val code = language.replace("-", "_")
        val line = Regex("""^(.+?)\s+([a-z]{2,3}_(?:[A-Z]{2}|\d{3}))\s+#""")
        runCatching {
            val all = ProcessBuilder("say", "-v", "?").start().inputStream.bufferedReader().readLines().mapNotNull { line.find(it) }
            val voice = all.firstOrNull { it.groupValues[2] == code }
                ?: all.firstOrNull { it.groupValues[2].substringBefore("_") == code.substringBefore("_") }
            voice?.groupValues?.get(1)?.trim()
        }.getOrNull()
    }
}

/// Records with Java Sound: 16-bit mono at 44.1 kHz into a wav file.
actual object VoiceIn {
    actual val fileType = "wav"
    private val format = AudioFormat(44_100f, 16, 1, true, false)
    private var line: TargetDataLine? = null
    private var writer: Thread? = null

    actual suspend fun allowed(): Boolean = withContext(Dispatchers.IO) {
        runCatching { AudioSystem.isLineSupported(DataLine.Info(TargetDataLine::class.java, format)) }.getOrDefault(false)
    }

    actual fun start(path: String): Boolean {
        stop()
        return try {
            val file = File(path)
            file.parentFile?.mkdirs()
            val l = AudioSystem.getTargetDataLine(format)
            l.open(format)
            l.start()
            line = l
            // writes until the line closes; the wav header gets its length at the end
            writer = Thread { runCatching { AudioSystem.write(AudioInputStream(l), AudioFileFormat.Type.WAVE, file) } }
                .apply { isDaemon = true; start() }
            true
        } catch (e: Throwable) {
            stop()
            false
        }
    }

    actual fun stop() {
        val l = line ?: return
        line = null
        runCatching { l.stop() }
        runCatching { l.close() }
        writer?.join(2_000)
        writer = null
    }
}

/// An exam recording streamed from the web, with JavaFX's media player.
actual object StreamOut {
    private var player: MediaPlayer? = null
    private var url: String? = null

    actual fun play(url: String, failed: () -> Unit, done: () -> Unit) {
        val current = player
        if (current != null && this.url == url) {
            current.play()
            return
        }
        stop()
        try {
            Fx.start()
            val p = MediaPlayer(Media(url))
            player = p
            this.url = url
            p.setOnEndOfMedia { onUi { if (player === p) { stop(); done() } } }
            p.setOnError { onUi { if (player === p) { stop(); failed() } } }
            p.play()
        } catch (e: Throwable) {
            stop()
            failed()
        }
    }

    actual fun pause() {
        player?.pause()
    }

    actual fun stop() {
        player?.let { runCatching { it.stop() }; runCatching { it.dispose() } }
        player = null
        url = null
    }

    actual fun position(): Double = player?.let { p -> runCatching { p.currentTime.toSeconds() }.getOrNull()?.takeIf { it.isFinite() } } ?: 0.0

    actual fun duration(): Double? = player?.let { p ->
        runCatching { p.media.duration }.getOrNull()?.takeIf { it.isUnknown.not() && it.isIndefinite.not() }?.toSeconds()?.takeIf { it > 0 }
    }
}

/// JavaFX's toolkit, started once for its media player. The app's windows stay Compose's.
private object Fx {
    @Volatile private var started = false

    @Synchronized
    fun start() {
        if (started) return
        started = true
        try {
            PlatformFx.setImplicitExit(false)
            PlatformFx.startup {}
        } catch (e: IllegalStateException) {
            // already running
        }
    }
}

/// Back to the app's own thread (Swing's), where Compose's state lives.
private fun onUi(block: () -> Unit) = SwingUtilities.invokeLater(block)

/// Which desktop system this is.
internal enum class DesktopOs {
    Windows, Mac, Other;

    companion object {
        val current: DesktopOs by lazy {
            val name = System.getProperty("os.name").lowercase()
            when {
                "win" in name -> Windows
                "mac" in name -> Mac
                else -> Other
            }
        }
    }
}
