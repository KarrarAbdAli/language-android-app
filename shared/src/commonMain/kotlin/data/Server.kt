package com.karrarabdali.languages.data

import com.russhwolf.settings.Settings

/// Where the app reads the course: the website's `site/` folder on a web server.
/// To move to the real server later, change `Platform.standardServer` and nothing else.
/// The Android emulator reaches the Mac at 10.0.2.2, a phone at the Mac's Wi-Fi address.
object Server {
    const val key = "server"

    /// The address typed in the app's server settings wins, for when the Mac's Wi-Fi address changes.
    val root: String
        get() {
            val typed = Settings().getStringOrNull(key)?.trim().orEmpty()
            if (typed.startsWith("http://") || typed.startsWith("https://")) {
                return if (typed.endsWith("/")) typed else "$typed/"
            }
            return Platform.standardServer
        }

    /// The API folder: api/v1/.
    val api: String get() = root + "api/v1/"
}

/// A relative address (`../../`, `assets/x.jpg`) read against a full one, as a browser does.
fun resolveUrl(base: String, relative: String): String {
    if (relative.startsWith("http://") || relative.startsWith("https://")) return relative
    val origin = base.substringBefore("://") + "://" + base.substringAfter("://").substringBefore("/")
    val folder = base.substringAfter("://").substringAfter("/", "").substringBeforeLast("/", "")
    val parts = folder.split("/").filter { it.isNotEmpty() }.toMutableList()
    if (relative.startsWith("/")) parts.clear()
    for (piece in relative.split("/")) when (piece) {
        "", "." -> {}
        ".." -> if (parts.isNotEmpty()) parts.removeAt(parts.size - 1)
        else -> parts.add(piece)
    }
    val path = parts.joinToString("/")
    return "$origin/$path" + if (relative.endsWith("/") && path.isNotEmpty()) "/" else ""
}
