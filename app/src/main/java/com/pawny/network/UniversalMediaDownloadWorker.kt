package com.pawny.network

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.FileInputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible

/** Persistent foreground-notified media job. WorkManager retains work across Activity closure. */
class UniversalMediaDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val notificationId = (id.hashCode() and 0x7fffffff).coerceAtLeast(1)
    private val processId = "pawny-work-$id"

    override suspend fun doWork(): Result {
        val rawUrl = inputData.getString(KEY_URL) ?: return Result.failure(workDataOf("error" to "Missing URL"))
        val url = UniversalMediaPolicy.normalizePublicUrl(rawUrl)
            ?: return Result.failure(workDataOf("error" to "Only valid public HTTP/HTTPS URLs are accepted."))
        val quality = inputData.getInt(KEY_QUALITY, 0)
        val parsed = Uri.parse(url)
        if (parsed.scheme !in listOf("http", "https") || parsed.host.isNullOrBlank()) {
            return Result.failure(workDataOf("error" to "Only public HTTP/HTTPS URLs are accepted."))
        }
        // Each WorkManager job gets an isolated output directory. This prevents
        // an old partial/completed file from being mistaken for this job's result.
        val outputDir = File(
            applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: applicationContext.filesDir,
            "pawny_engine/$id"
        ).apply { check(mkdirs() || isDirectory) { "Could not create the private download workspace." } }
        return try {
            createChannel()
            setForeground(foregroundInfo("Preparing ${parsed.host}", 0, false))
            setProgressAsync(workDataOf("stage" to "preparing", "progress" to 0))
            YoutubeDL.getInstance().init(applicationContext)
            FFmpeg.getInstance().init(applicationContext)
            val request = YoutubeDLRequest(url)
            request.addOption("--newline")
            request.addOption("--continue")
            request.addOption("--no-overwrites")
            request.addOption("--yes-playlist")
            request.addOption("--retries", "5")
            request.addOption("--fragment-retries", "5")
            request.addOption("--socket-timeout", "20")
            request.addOption("--concurrent-fragments", "4")
            request.addOption("-o", File(outputDir, "%(title).160B [%(id)s].%(ext)s").absolutePath)
            UniversalMediaPolicy.qualityOptions(quality).forEach { (option, argument) ->
                if (argument == null) request.addOption(option) else request.addOption(option, argument)
            }
            runInterruptible(Dispatchers.IO) {
                YoutubeDL.getInstance().execute(request, processId) { percent, eta, _ ->
                val value = percent.toInt().coerceIn(0, 100)
                setProgressAsync(workDataOf("stage" to "downloading", "progress" to value, "eta" to eta.coerceAtLeast(0)))
                val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.notify(notificationId, notification("Downloading ${parsed.host}", value, true).build())
                }
            }
            val created = outputDir.listFiles()?.filter { UniversalMediaPolicy.isUsableOutput(it.name, it.isFile, it.length()) }?.sortedByDescending { it.lastModified() }.orEmpty()
            check(created.isNotEmpty()) { "yt-dlp exited without creating a media file. The extractor may have returned metadata only or the download was interrupted." }
            val names = created.map { source ->
                publishToDownloads(source) ?: error("Could not publish ${source.name} to the Android Downloads folder. The file remains in PAWNY's private recovery area.")
            }
            val destination = if (Build.VERSION.SDK_INT >= 29) "Downloads/PAWNY X NETWORK" else "PAWNY app-specific Downloads"
            val summary = "Saved ${names.size} file(s) to $destination:\n" + names.joinToString("\n")
            applicationContext.getSharedPreferences("pawny_universal_downloads", Context.MODE_PRIVATE)
                .edit().putString("last_summary", summary).putLong("last_finished", System.currentTimeMillis()).apply()
            setProgressAsync(workDataOf("progress" to 100))
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.notify(notificationId, notification("Download complete", 100, false).setProgress(0, 0, false).build())
            Result.success(workDataOf("summary" to summary))
        } catch (e: Exception) {
            if (isStopped) {
                Result.failure(workDataOf("error" to "Download cancelled."))
            } else {
                val message = friendlyError(e)
                if (runAttemptCount < MAX_NETWORK_RETRIES && isTransientNetworkError(e)) {
                    setProgressAsync(workDataOf("stage" to "retrying", "progress" to 0, "message" to message))
                    val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(notificationId, notification("Retrying download", 0, true).setContentText(message.take(180)).build())
                    Result.retry()
                } else {
                    val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    manager.notify(notificationId, notification("Download failed", 0, false).setContentText(message.take(180)).build())
                    Result.failure(workDataOf("error" to message))
                }
            }
        } finally {
            runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
        }
    }

    private fun publishToDownloads(source: File): String? {
        if (Build.VERSION.SDK_INT < 29) return source.name
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(source.extension.lowercase(Locale.US))
            ?: "application/octet-stream"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PAWNY X NETWORK")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = applicationContext.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            applicationContext.contentResolver.openOutputStream(uri)?.use { output ->
                FileInputStream(source).use { input -> input.copyTo(output) }
            } ?: error("Unable to open Downloads destination")
            applicationContext.contentResolver.update(uri, ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }, null, null)
            source.delete()
            return source.name
        } catch (e: Exception) {
            applicationContext.contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "PAWNY downloads", NotificationManager.IMPORTANCE_LOW))
        }
    }

    private fun foregroundInfo(title: String, percent: Int, ongoing: Boolean): ForegroundInfo {
        val notification = notification(title, percent, ongoing).build()
        return if (Build.VERSION.SDK_INT >= 29) ForegroundInfo(notificationId, notification, android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        else ForegroundInfo(notificationId, notification)
    }

    private fun notification(title: String, percent: Int, ongoing: Boolean): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            applicationContext, notificationId,
            Intent(applicationContext, UniversalMediaDownloaderActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (ongoing) "$percent% • PAWNY X NETWORK" else "PAWNY X NETWORK")
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)
            .setProgress(100, percent, false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
    }

    private fun isTransientNetworkError(error: Throwable): Boolean {
        val message = generateSequence(error) { it.cause }
            .mapNotNull { it.message }
            .joinToString(" ")
            .lowercase(Locale.US)
        return listOf(
            "timed out", "timeout", "connection reset", "connection refused",
            "unknown host", "temporary failure", "network is unreachable",
            "socketexception", "http error 429", "http error 500",
            "http error 502", "http error 503", "http error 504"
        ).any { it in message }
    }

    private fun friendlyError(error: Throwable): String {
        val raw = (error.message ?: error.javaClass.simpleName).take(700)
        val lower = raw.lowercase(Locale.US)
        return when {
            "private" in lower || "login" in lower || "sign in" in lower || "authentication" in lower ->
                "This media requires account/private access. PAWNY does not bypass sign-in."
            "drm" in lower || "protected" in lower -> "This media is DRM-protected or restricted."
            "impersonat" in lower || "curl_cffi" in lower ->
                "This site requires browser impersonation, but the bundled Android yt-dlp runtime does not provide a compatible curl-cffi target. Updating yt-dlp alone cannot install that native dependency."
            "unable to extract webpage" in lower || "webpage video data" in lower ->
                "The site changed its page/API response and the current Android extractor could not read the media data. Update yt-dlp and retry later; this can remain unsupported until the Android runtime gains the required dependencies."
            "http error 403" in lower || "forbidden" in lower ->
                "The source refused the extractor request. This may be a site-side anti-bot restriction or unavailable browser impersonation; PAWNY will not bypass access controls."
            "geo" in lower || "country" in lower || "region" in lower -> "This media is region-restricted."
            "unsupported url" in lower || "no suitable extractor" in lower -> "This URL is not supported by the current extractor version."
            else -> raw
        }
    }

    companion object {
        const val KEY_URL = "url"
        const val KEY_QUALITY = "quality"
        const val TAG = "pawny-universal-media"
        private const val MAX_NETWORK_RETRIES = 2
        private const val CHANNEL = "pawny_downloads"
    }
}
