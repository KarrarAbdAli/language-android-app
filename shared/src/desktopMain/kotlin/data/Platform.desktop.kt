package com.karrarabdali.languages.data

import com.karrarabdali.languages.models.TextRange
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.Cache
import java.io.File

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
}

/// The desktop has no voice yet: the Windows app adds one. Until then every line stays quiet.
actual object VoiceOut {
    actual fun play(path: String, rate: Double, startAt: Double, done: (Boolean) -> Unit): Boolean = false
    actual fun position(): Double? = null
    actual fun stopPlaying() {}
    actual fun speak(text: String, language: String, rate: Double, pitch: Double, onRange: (TextRange) -> Unit, done: (Boolean) -> Unit) = done(false)
    actual fun stopSpeaking() {}
}

/// The desktop records nothing yet: the speaking lessons say the microphone is off.
actual object VoiceIn {
    actual suspend fun allowed(): Boolean = false
    actual fun start(path: String): Boolean = false
    actual fun stop() {}
}

actual object StreamOut {
    actual fun play(url: String, done: () -> Unit) { done() }
    actual fun pause() {}
    actual fun stop() {}
    actual fun position(): Double = 0.0
    actual fun duration(): Double? = null
}
