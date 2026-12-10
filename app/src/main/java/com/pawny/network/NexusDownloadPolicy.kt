package com.pawny.network

import java.net.URI
import java.util.Locale

/** Allows only direct HTTPS media files exposed by the page; never unwraps protected streams. */
object NexusDownloadPolicy {
    private val publicFileExtensions = setOf("mp4", "webm", "mov", "m4v", "mp3", "m4a", "ogg", "wav")

    fun isSupportedPublicMediaUrl(value: String?): Boolean {
        if (value.isNullOrBlank()) return false
        val uri = runCatching { URI(value) }.getOrNull() ?: return false
        if (!uri.scheme.equals("https", ignoreCase = true)) return false
        if (uri.host.isNullOrBlank() || uri.userInfo != null) return false
        val path = uri.path ?: return false
        val extension = path.substringAfterLast('.', "").lowercase(Locale.US)
        return extension in publicFileExtensions
    }
}