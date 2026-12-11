package com.pawny.network

import java.net.URI
import java.util.Locale

/** Pure validation/format policy shared by UI and background downloader. */
object UniversalMediaPolicy {
    fun normalizePublicUrl(raw: String): String? = runCatching {
        val value = raw.trim()
        require(value.isNotEmpty())
        val uri = URI(value)
        val scheme = uri.scheme?.lowercase(Locale.US)
        require(scheme == "http" || scheme == "https")
        require(!uri.host.isNullOrBlank())
        require(uri.userInfo == null) { "Credentials embedded in URLs are not accepted." }
        uri.toASCIIString()
    }.getOrNull()

    /** A download is complete only when a non-empty media file exists (not a thumbnail/sidecar). */
    fun isUsableOutput(fileName: String, isFile: Boolean, byteCount: Long): Boolean {
        val extension = fileName.substringAfterLast('.', "").lowercase(Locale.US)
        return isFile && byteCount > 0L && extension in MEDIA_OUTPUT_EXTENSIONS
    }

    private val MEDIA_OUTPUT_EXTENSIONS = setOf(
        "mp4", "m4v", "mkv", "webm", "mov", "avi", "flv", "mpeg", "mpg", "3gp", "ts",
        "mp3", "m4a", "aac", "opus", "ogg", "oga", "wav", "flac", "aiff", "wma"
    )

    /**
     * Normalizes browser-discovered media labels. Artwork and unknown resource types
     * are deliberately rejected so poster images never appear as downloadable video.
     */
    fun pageMediaKind(rawKind: String?, mimeType: String? = null, url: String? = null): String? {
        val kind = rawKind.orEmpty().trim().uppercase(Locale.US)
        val mime = mimeType.orEmpty().substringBefore(';').trim().lowercase(Locale.US)
        val path = runCatching { URI(url.orEmpty()).path.orEmpty() }.getOrDefault("")
        val extension = path.substringAfterLast('.', "").lowercase(Locale.US)
        return when {
            kind in setOf("IMAGE", "POSTER", "THUMBNAIL") || mime.startsWith("image/") -> null
            kind.startsWith("VIDEO") || mime.startsWith("video/") ||
                extension in setOf("mp4", "m4v", "mov", "webm", "mkv", "avi", "flv", "mpeg", "mpg", "3gp", "ts") -> "VIDEO"
            kind.startsWith("AUDIO") || mime.startsWith("audio/") ||
                extension in setOf("mp3", "m4a", "aac", "wav", "flac", "ogg", "opus", "oga", "wma", "aiff") -> "AUDIO"
            kind == "FILE" || extension in setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip", "rar", "7z", "apk", "txt", "csv", "epub", "iso") -> "FILE"
            else -> null
        }
    }

    /** Quality indexes match the downloader spinner: best, 1080p, 720p, 480p, audio. */
    fun qualityOptions(index: Int): List<Pair<String, String?>> = when (index) {
        1 -> listOf("-f" to "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best", "--merge-output-format" to "mp4")
        2 -> listOf("-f" to "bestvideo[height<=720]+bestaudio/best[height<=720]/best", "--merge-output-format" to "mp4")
        3 -> listOf("-f" to "bestvideo[height<=480]+bestaudio/best[height<=480]/best", "--merge-output-format" to "mp4")
        4 -> listOf("-f" to "bestaudio/best", "-x" to null, "--audio-format" to "mp3")
        else -> listOf("-f" to "bestvideo+bestaudio/best", "--merge-output-format" to "mp4")
    }
}
