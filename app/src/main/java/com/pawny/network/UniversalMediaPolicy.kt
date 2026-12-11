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

    /** A download is complete only when a real, non-empty output file exists. */
    fun isUsableOutput(isFile: Boolean, byteCount: Long): Boolean = isFile && byteCount > 0L

    /** Quality indexes match the downloader spinner: best, 1080p, 720p, 480p, audio. */
    fun qualityOptions(index: Int): List<Pair<String, String?>> = when (index) {
        1 -> listOf("-f" to "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best", "--merge-output-format" to "mp4")
        2 -> listOf("-f" to "bestvideo[height<=720]+bestaudio/best[height<=720]/best", "--merge-output-format" to "mp4")
        3 -> listOf("-f" to "bestvideo[height<=480]+bestaudio/best[height<=480]/best", "--merge-output-format" to "mp4")
        4 -> listOf("-f" to "bestaudio/best", "-x" to null, "--audio-format" to "mp3")
        else -> listOf("-f" to "bestvideo+bestaudio/best", "--merge-output-format" to "mp4")
    }
}
