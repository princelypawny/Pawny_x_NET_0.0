package com.pawny.network

import java.net.URI
import java.util.Locale

/** Maps ordinary downloadable media into Android's public, media-indexed collections. */
object NexusDownloadStoragePolicy {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")
    private val videoExtensions = setOf("mp4", "m4v", "mov", "webm", "mkv", "3gp", "avi", "mpeg", "mpg")
    private val audioExtensions = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "amr")

    fun directoryFor(url: String?, filename: String?, mimeType: String?): String {
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        val knownExtensions = imageExtensions + videoExtensions + audioExtensions
        val ext = sequenceOf(filename, url?.let { runCatching { URI(it).path }.getOrNull() })
            .filterNotNull()
            .map { it.substringAfterLast('/', it).substringAfterLast('.', "").lowercase(Locale.US) }
            .firstOrNull { it in knownExtensions }.orEmpty()
        return when {
            mime.startsWith("image/") || ext in imageExtensions -> "Pictures"
            mime.startsWith("video/") || ext in videoExtensions -> "Movies"
            mime.startsWith("audio/") || ext in audioExtensions -> "Music"
            else -> "Download"
        }
    }
}
