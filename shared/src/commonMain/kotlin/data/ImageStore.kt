package com.karrarabdali.languages.data

import androidx.compose.ui.graphics.ImageBitmap
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsBytes
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/// Downloads pictures once and keeps them in memory; the web client's disk cache keeps them between launches.
object ImageStore {
    /// About 160 pictures; the oldest go first.
    private val cache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 160
    }
    private val running = mutableMapOf<String, CompletableDeferred<ImageBitmap>>()

    fun cached(url: String): ImageBitmap? = cache[url]

    suspend fun image(url: String): ImageBitmap {
        cached(url)?.let { return it }
        running[url]?.let { return it.await() }
        val task = CompletableDeferred<ImageBitmap>()
        running[url] = task
        try {
            val response = Web.client.get(url)
            if (response.status.value != 200) throw APIError.Status(response.status.value, url)
            val bytes = response.bodyAsBytes()
            // decode now, away from the main thread, so scrolling stays smooth
            val image = withContext(Dispatchers.Default) { bytes.decodeToImageBitmap() }
            cache[url] = image
            task.complete(image)
            return image
        } catch (e: Exception) {
            task.completeExceptionally(e)
            throw e
        } finally {
            running.remove(url)
        }
    }
}
