package com.pawny.network

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import com.yausername.youtubedl_android.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Multi-site public-media downloader powered by yt-dlp.
 * It does not bypass DRM, private/login walls, paid access, or site restrictions.
 */
class UniversalMediaDownloaderActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val cancelled = AtomicBoolean(false)
    private lateinit var link: EditText
    private lateinit var details: TextView
    private lateinit var progress: ProgressBar
    private lateinit var quality: Spinner
    private lateinit var analyse: Button
    private lateinit var download: Button
    private lateinit var cancel: Button
    private var activeProcessId: String? = null
    private var analysedUrl: String? = null
    private var engineReady = false
    private val prefs by lazy { getSharedPreferences("pawny_universal_downloads", MODE_PRIVATE) }

    private val light: Boolean
        get() = when (getSharedPreferences("pawny_appearance", MODE_PRIVATE).getString("theme", "dark")) {
            "light" -> true
            "system" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES
            else -> false
        }
    private val bg get() = if (light) Color.rgb(244, 241, 250) else Color.rgb(9, 6, 16)
    private val panel get() = if (light) Color.WHITE else Color.rgb(29, 20, 43)
    private val ink get() = if (light) Color.rgb(33, 26, 47) else Color.rgb(248, 244, 255)
    private val muted get() = if (light) Color.rgb(103, 91, 125) else Color.rgb(185, 171, 207)
    private val accent get() = if (light) Color.rgb(105, 64, 190) else Color.rgb(166, 116, 255)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            setBackgroundColor(bg)
        }
        root.addView(text("PAWNY  /  LINK DOWNLOADER", 21f, ink, true))
        root.addView(text("MULTI-SITE MEDIA • PUBLIC LINKS • DOWNLOAD QUEUE", 10f, muted, true).apply {
            setPadding(0, dp(4), 0, dp(16))
        })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(15), dp(15), dp(15))
            background = surface()
        }
        card.addView(text("PASTE OR SHARE A LINK", 13f, ink, true))
        link = EditText(this).apply {
            hint = "https://…"
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 14f
            setTextColor(ink)
            setHintTextColor(muted)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = surface()
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_DONE) {
                    analyseLink(); true
                } else false
            }
        }
        card.addView(link, LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(10) })
        val qualityLabels = listOf("Best available", "1080p maximum", "720p maximum", "480p maximum", "Audio only · MP3")
        quality = Spinner(this).apply {
            adapter = ArrayAdapter(this@UniversalMediaDownloaderActivity, android.R.layout.simple_spinner_dropdown_item, qualityLabels)
        }
        card.addView(quality, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(8) })
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        analyse = button("ANALYSE", accent) { analyseLink() }
        download = button("DOWNLOAD", panel) { startDownload() }.apply { isEnabled = false }
        actions.addView(analyse, LinearLayout.LayoutParams(0, dp(48), 1f).apply { rightMargin = dp(6) })
        actions.addView(download, LinearLayout.LayoutParams(0, dp(48), 1f).apply { leftMargin = dp(6) })
        card.addView(actions, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = android.view.View.GONE
        }
        card.addView(progress, LinearLayout.LayoutParams(-1, dp(5)).apply { topMargin = dp(12) })
        details = text("Ready. Analyse a public URL to inspect the media formats the source makes available.", 12f, muted, false).apply {
            setPadding(0, dp(12), 0, dp(4))
        }
        card.addView(details)
        cancel = button("CANCEL ACTIVE DOWNLOAD", panel) { cancelDownload() }.apply {
            visibility = android.view.View.GONE
        }
        card.addView(cancel, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
        root.addView(card)

        val queue = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(15), dp(14), dp(15), dp(14))
            background = surface()
        }
        queue.addView(text("DOWNLOAD HISTORY", 13f, ink, true))
        queue.addView(text(historyText(), 11f, muted, false).apply { setPadding(0, dp(8), 0, 0) })
        queue.addView(button("REFRESH HISTORY", panel) { showHistory() }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(8) })
        root.addView(queue, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        root.addView(text(
            "SUPPORTED SOURCES DEPEND ON THE EXTRACTOR'S CURRENT SITE SUPPORT. Public TikTok, YouTube, Instagram, Facebook, X, Reddit, Pinterest, Vimeo, Dailymotion, Twitch clips and many other extractors may work when their public media is accessible. Private, login-only, DRM-protected, geo-blocked or unsupported media will return an honest error. No access controls are bypassed.",
            10f, muted, false
        ).apply { setPadding(dp(3), dp(14), dp(3), dp(6)) })
        setContentView(ScrollView(this).apply { addView(root) })

        val shared = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        }
        if (!shared.isNullOrBlank()) {
            val candidate = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE).find(shared)?.value
                ?.trimEnd(')', ']', '.', ',') ?: shared.trim()
            link.setText(candidate)
            analyseLink()
        }
        worker.execute {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)
                engineReady = true
                runOnUiThread { details.text = "Extractor ready. Paste a supported public media link and analyse it." }
            } catch (e: Exception) {
                runOnUiThread { details.text = "Extractor initialisation failed: ${friendlyError(e)}" }
            }
        }
    }

    private fun analyseLink() {
        val raw = link.text.toString().trim()
        val uri = runCatching { Uri.parse(raw) }.getOrNull()
        if (uri == null || uri.scheme !in listOf("http", "https") || uri.host.isNullOrBlank()) {
            details.text = "Enter a complete HTTP or HTTPS URL."
            return
        }
        analysedUrl = uri.toString()
        download.isEnabled = false
        analyse.isEnabled = false
        details.text = "Inspecting public media formats from ${uri.host}…"
        worker.execute {
            try {
                if (!engineReady) {
                    YoutubeDL.getInstance().init(applicationContext)
                    FFmpeg.getInstance().init(applicationContext)
                    engineReady = true
                }
                val info = YoutubeDL.getInstance().getInfo(uri.toString())
                val title = info.title?.takeIf { it.isNotBlank() } ?: uri.host.orEmpty()
                runOnUiThread {
                    details.text = "SOURCE: ${uri.host}\nTITLE: $title\n\nThe extractor found accessible media. Choose a quality and start the download. Playlist or gallery links may produce multiple files."
                    download.isEnabled = true
                    analyse.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    details.text = "ANALYSIS FAILED\n${friendlyError(e)}\n\nIf the source requires sign-in, is private, DRM-protected, geo-restricted or unsupported, PAWNY will not bypass those restrictions."
                    download.isEnabled = false
                    analyse.isEnabled = true
                }
            }
        }
    }

    private fun startDownload() {
        val url = analysedUrl ?: link.text.toString().trim()
        if (url.isBlank()) return
        if (!engineReady) {
            details.text = "The media engine is still starting. Try again in a moment."
            return
        }
        val choice = quality.selectedItemPosition
        val outputDir = File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: filesDir, "pawny_engine").apply { mkdirs() }
        val request = YoutubeDLRequest(url)
        request.addOption("--newline")
        request.addOption("--no-warnings")
        request.addOption("--no-part")
        request.addOption("--yes-playlist")
        request.addOption("--retries", "5")
        request.addOption("--fragment-retries", "5")
        request.addOption("--socket-timeout", "20")
        request.addOption("--concurrent-fragments", "4")
        request.addOption("-o", File(outputDir, "%(title).160B [%(id)s].%(ext)s").absolutePath)
        when (choice) {
            1 -> { request.addOption("-f", "bestvideo[height<=1080]+bestaudio/best[height<=1080]/best"); request.addOption("--merge-output-format", "mp4") }
            2 -> { request.addOption("-f", "bestvideo[height<=720]+bestaudio/best[height<=720]/best"); request.addOption("--merge-output-format", "mp4") }
            3 -> { request.addOption("-f", "bestvideo[height<=480]+bestaudio/best[height<=480]/best"); request.addOption("--merge-output-format", "mp4") }
            4 -> { request.addOption("-f", "bestaudio/best"); request.addOption("-x"); request.addOption("--audio-format", "mp3") }
            else -> { request.addOption("-f", "bestvideo+bestaudio/best"); request.addOption("--merge-output-format", "mp4") }
        }
        cancelled.set(false)
        val processId = "pawny-${System.currentTimeMillis()}"
        activeProcessId = processId
        setBusy(true)
        details.text = "Queued • preparing media download…"
        worker.execute {
            val before = outputDir.listFiles()?.map { it.absolutePath }?.toSet().orEmpty()
            try {
                YoutubeDL.getInstance().execute(request, { percent, eta ->
                    runOnUiThread {
                        progress.progress = percent.toInt().coerceIn(0, 100)
                        details.text = "DOWNLOADING • ${percent.toInt().coerceIn(0, 100)}%\nETA: ${eta.coerceAtLeast(0)} sec\nSource: ${Uri.parse(url).host}"
                    }
                }, processId)
                val created = outputDir.listFiles()?.filter { it.isFile && it.absolutePath !in before }?.sortedByDescending { it.lastModified() }.orEmpty()
                val published = created.mapNotNull { publishToDownloads(it) }
                val names = if (published.isEmpty()) created.map { it.name } else published
                val summary = if (names.isEmpty()) "Download completed; output file could not be located for indexing."
                    else "COMPLETE\n" + names.joinToString("\n") + "\n\nSaved in Downloads/PAWNY X NETWORK where Android MediaStore is available."
                saveHistory("✓ ${Uri.parse(url).host} • ${names.size} file(s)")
                runOnUiThread { details.text = summary; setBusy(false); progress.progress = 100 }
            } catch (e: Exception) {
                val message = if (cancelled.get()) "Download cancelled." else "DOWNLOAD FAILED\n${friendlyError(e)}"
                saveHistory((if (cancelled.get()) "Cancelled • " else "Failed • ") + Uri.parse(url).host)
                runOnUiThread { details.text = message; setBusy(false) }
            } finally {
                activeProcessId = null
            }
        }
    }

    private fun publishToDownloads(source: File): String? {
        if (android.os.Build.VERSION.SDK_INT < 29) return source.name
        val mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(source.extension.lowercase(Locale.US))
            ?: "application/octet-stream"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, source.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/PAWNY X NETWORK")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        try {
            contentResolver.openOutputStream(uri)?.use { output ->
                FileInputStream(source).use { input -> input.copyTo(output) }
            } ?: throw IOException("Unable to open Downloads destination")
            contentResolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            source.delete()
            return source.name
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun cancelDownload() {
        cancelled.set(true)
        activeProcessId?.let { id -> runCatching { YoutubeDL.getInstance().destroyProcessById(id) } }
        details.text = "Cancellation requested…"
    }

    private fun setBusy(busy: Boolean) = runOnUiThread {
        progress.visibility = if (busy) android.view.View.VISIBLE else android.view.View.GONE
        cancel.visibility = if (busy) android.view.View.VISIBLE else android.view.View.GONE
        download.isEnabled = !busy && analysedUrl != null
        analyse.isEnabled = !busy
    }

    private fun saveHistory(entry: String) {
        val old = prefs.getString("history", "").orEmpty().lineSequence().filter { it.isNotBlank() }.toList()
        prefs.edit().putString("history", (listOf("${System.currentTimeMillis()} • $entry") + old).take(40).joinToString("\n")).apply()
    }

    private fun historyText(): String = prefs.getString("history", null)
        ?: "No downloads yet. Completed and failed extractor attempts will appear here."

    private fun showHistory() {
        AlertDialog.Builder(this).setTitle("PAWNY DOWNLOAD HISTORY").setMessage(historyText())
            .setPositiveButton("Close", null).setNeutralButton("Clear history") { _, _ ->
                prefs.edit().remove("history").apply()
            }.show()
    }

    private fun friendlyError(error: Throwable): String {
        val raw = (error.message ?: error.javaClass.simpleName).take(700)
        val lower = raw.lowercase(Locale.US)
        return when {
            "private" in lower || "login" in lower || "sign in" in lower || "authentication" in lower ->
                "This media appears to require an account or private access. Open it in the official service; PAWNY does not bypass sign-in."
            "drm" in lower || "protected" in lower ->
                "The media is protected or DRM-restricted and cannot be downloaded by PAWNY."
            "geo" in lower || "country" in lower || "region" in lower ->
                "The source restricts this media by region."
            "unsupported url" in lower || "no suitable extractor" in lower ->
                "This URL is not supported by the current extractor version."
            else -> raw
        }
    }

    private fun surface() = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
        if (light) intArrayOf(0xEFFFFFFF.toInt(), 0xEDEFE8F8.toInt())
        else intArrayOf(0xE92D1D43.toInt(), 0xE9120D1D.toInt())
    ).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), if (light) 0x554E3B70 else 0x667E5BB5) }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun button(label: String, color: Int, click: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; isAllCaps = false; setTextColor(ink)
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            if (color == accent) intArrayOf(0xFF8D5BEA.toInt(), 0xFF5B35A7.toInt())
            else if (light) intArrayOf(0xFFEDE7F7.toInt(), 0xFFDED4F0.toInt())
            else intArrayOf(0xFF4A326A.toInt(), 0xFF251936.toInt())
        ).apply { cornerRadius = dp(13).toFloat(); setStroke(dp(1), 0x557E5BB5) }
        stateListAnimator = null
        setOnClickListener { click() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        if (activeProcessId != null) cancelDownload()
        worker.shutdown()
        super.onDestroy()
    }
}
