package com.pawny.network

import java.net.URI
import java.util.Locale

/** Maps ordinary downloadable media into Android's public, media-indexed collections. */
object NexusDownloadStoragePolicy {
    private val imageExtensions = setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif")
    private val videoExtensions = setOf("mp4", "m4v", "mov", "webm", "mkv", "3gp", "avi", "mpeg", "mpg")
    private val audioExtensions = setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "amr")

    /** Resolve a useful filename before DownloadManager falls back to an unusable .bin name. */
    fun filenameFor(url: String, contentDisposition: String?, mimeType: String?): String {
        val dispositionName = contentDisposition
            ?.let { Regex("""filename\*?\s*=\s*(?:UTF-8''|"?)([^";]+)""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.getOrNull(1) }
            ?.let { runCatching { java.net.URLDecoder.decode(it.trim().trim('"'), "UTF-8") }.getOrDefault(it.trim().trim('"')) }
        val urlName = runCatching { URI(url).path.substringAfterLast('/') }.getOrNull()
        val mime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        val mimeExtension = when (mime) {
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            "video/quicktime" -> "mov"
            "audio/mpeg" -> "mp3"
            "audio/mp4" -> "m4a"
            "audio/aac" -> "aac"
            "audio/ogg" -> "ogg"
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            "application/pdf" -> "pdf"
            else -> ""
        }
        val mimeFallbackName = when {
            mime.startsWith("video/") -> "video"
            mime.startsWith("audio/") -> "audio"
            mime.startsWith("image/") -> "image"
            else -> "download"
        }
        // A Content-Disposition filename is authoritative even without an extension.
        // An opaque URL path such as /media or /file is not a useful filename: use
        // a media-specific fallback instead of producing misleading media.mp4 names.
        val candidate = sequenceOf(dispositionName, urlName?.takeIf {
            it.substringAfterLast('.', "").isNotBlank()
        }).filterNotNull()
            .map { it.substringBefore('?').substringBefore('#').trim() }
            .firstOrNull { it.isNotBlank() && it != "." && it != ".." }
        val raw = candidate ?: mimeFallbackName
        val clean = raw.map { ch ->
            if (ch == '/' || ch == '\\' || ch == ':' || ch == '*' || ch == '?' || ch == '"' || ch == '<' || ch == '>' || ch == '|' || ch.code < 32 || ch.code == 127) '_' else ch
        }.joinToString("").trim().trim('.').take(120).ifBlank { "download" }
        val ext = clean.substringAfterLast('.', "").lowercase(Locale.US)
        val knownMediaExt = ext in imageExtensions || ext in videoExtensions || ext in audioExtensions
        return when {
            knownMediaExt -> clean
            mimeExtension.isNotBlank() && (ext.isBlank() || ext == "bin" || ext == "download") ->
                clean.substringBeforeLast('.', clean).take(110) + "." + mimeExtension
            ext.isBlank() -> clean + if (mimeExtension.isNotBlank()) ".$mimeExtension" else ""
            else -> clean
        }
    }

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
