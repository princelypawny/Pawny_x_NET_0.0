package com.pawny.network

import androidx.activity.ComponentActivity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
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
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.Executors
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Multi-site public-media downloader powered by yt-dlp.
 * It does not bypass DRM, private/login walls, paid access, or site restrictions.
 */
class UniversalMediaDownloaderActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var link: EditText
    private lateinit var details: TextView
    private lateinit var progress: ProgressBar
    private lateinit var quality: Spinner
    private lateinit var analyse: Button
    private lateinit var download: Button
    private lateinit var cancel: Button
    private lateinit var updateEngine: Button
    private var activeWorkId: UUID? = null
    private var analysedUrl: String? = null
    private var analysisGeneration: Long = 0L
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
            setBackgroundColor(Color.TRANSPARENT)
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
        link.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                val current = UniversalMediaPolicy.normalizePublicUrl(s?.toString().orEmpty())
                if (current != analysedUrl) { analysisGeneration++; analysedUrl = null; download.isEnabled = false }
            }
        })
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
        updateEngine = button("UPDATE EXTRACTOR", panel) { updateExtractor() }
        card.addView(updateEngine, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(7) })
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
        cancel = button("PAUSE / STOP DOWNLOAD", panel) { cancelDownload() }.apply {
            visibility = android.view.View.GONE
        }
        card.addView(cancel, LinearLayout.LayoutParams(-1, dp(44)).apply { topMargin = dp(8) })
        root.addView(card)

        root.addView(button("OPEN-SOURCE LICENCES", panel) { showLicences() }, LinearLayout.LayoutParams(-1, dp(42)).apply { topMargin = dp(10) })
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
        val scene = android.widget.FrameLayout(this).apply {
            addView(PawnyBackdropView(this@UniversalMediaDownloaderActivity), android.widget.FrameLayout.LayoutParams(-1,-1))
            addView(ScrollView(this@UniversalMediaDownloaderActivity).apply { setBackgroundColor(Color.TRANSPARENT); addView(root) }, android.widget.FrameLayout.LayoutParams(-1,-1))
        }
        setContentView(scene)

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
                val version = YoutubeDL.versionName(applicationContext) ?: YoutubeDL.version(applicationContext) ?: "unavailable"
                runOnUiThread { details.text = "Extractor ready • yt-dlp $version. TikTok browser impersonation may still be unavailable in this Android build." }
            } catch (e: Exception) {
                runOnUiThread { details.text = "Extractor initialisation failed: ${friendlyError(e)}" }
            }
        }
    }

    private fun analyseLink() {
        val raw = link.text.toString().trim()
        val normalized = UniversalMediaPolicy.normalizePublicUrl(raw)
        val uri = normalized?.let(Uri::parse)
        if (uri == null) {
            details.text = "Enter a complete HTTP or HTTPS URL."
            return
        }
        val generation = ++analysisGeneration
        analysedUrl = null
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
                    if (generation == analysisGeneration && UniversalMediaPolicy.normalizePublicUrl(link.text.toString()) == normalized) {
                        details.text = "SOURCE: ${uri.host}\nTITLE: $title\n\nThe extractor found accessible media. Choose a quality and start the download."
                        analysedUrl = normalized
                        download.isEnabled = true
                    }
                    if (generation == analysisGeneration) analyse.isEnabled = true
                }
            } catch (e: Exception) {
                runOnUiThread {
                    if (generation == analysisGeneration && UniversalMediaPolicy.normalizePublicUrl(link.text.toString()) == normalized) {
                        details.text = "ANALYSIS FAILED\n${friendlyError(e)}\n\nIf the source requires sign-in, is private, DRM-protected, geo-restricted or unsupported, PAWNY will not bypass those restrictions."
                        download.isEnabled = false
                    }
                    if (generation == analysisGeneration) analyse.isEnabled = true
                }
            }
        }
    }

    private fun startDownload() {
        val url = analysedUrl ?: return
        if (UniversalMediaPolicy.normalizePublicUrl(link.text.toString()) != url) {
            analysedUrl = null; download.isEnabled = false
            details.text = "The link changed after analysis. Analyse the current link before downloading."
            return
        }
        val request = OneTimeWorkRequestBuilder<UniversalMediaDownloadWorker>()
            .setInputData(workDataOf(
                UniversalMediaDownloadWorker.KEY_URL to url,
                UniversalMediaDownloadWorker.KEY_QUALITY to quality.selectedItemPosition
            ))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 20, TimeUnit.SECONDS)
            .addTag(UniversalMediaDownloadWorker.TAG)
            .build()
        activeWorkId = request.id
        setBusy(true)
        details.text = "Queued in Android's persistent download worker. You can leave this screen while the notification tracks progress."
        WorkManager.getInstance(applicationContext)
            .beginUniqueWork("pawny-media-queue", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
            .enqueue()
        WorkManager.getInstance(this).getWorkInfoByIdLiveData(request.id).observe(this) { info ->
            if (info == null || isFinishing || isDestroyed) return@observe
            when (info.state) {
                WorkInfo.State.ENQUEUED -> {
                    val stage = info.progress.getString("stage") ?: "queued"
                    details.text = if (stage == "retrying")
                        "RETRYING • temporary network failure. PAWNY will try again automatically."
                    else
                        "QUEUED • waiting for the download worker."
                }
                WorkInfo.State.RUNNING -> {
                    val stage = info.progress.getString("stage") ?: "preparing"
                    val value = info.progress.getInt("progress", 0)
                    progress.progress = value
                    details.text = if (stage == "downloading")
                        "DOWNLOADING • $value%\nThe download continues through Android WorkManager if you leave this screen."
                    else
                        "PREPARING • resolving the media and preparing the output file. Download progress will appear when bytes start transferring."
                }
                WorkInfo.State.SUCCEEDED -> {
                    val summary = info.outputData.getString("summary") ?: "Download complete."
                    details.text = summary
                    saveHistory("✓ $summary")
                    setBusy(false)
                    progress.progress = 100
                }
                WorkInfo.State.FAILED -> {
                    val error = info.outputData.getString("error") ?: "The media job failed."
                    details.text = "DOWNLOAD FAILED\n$error"
                    saveHistory("Failed • ${Uri.parse(url).host} • $error")
                    setBusy(false)
                }
                WorkInfo.State.CANCELLED -> {
                    details.text = "Download cancelled."
                    saveHistory("Cancelled • ${Uri.parse(url).host}")
                    setBusy(false)
                }
                WorkInfo.State.BLOCKED -> details.text = "Download queued behind another PAWNY media job."
            }
        }
    }

    private fun updateExtractor() {
        if (!engineReady) { details.text = "The extractor is still initializing. Try again shortly."; return }
        updateEngine.isEnabled = false
        analyse.isEnabled = false
        download.isEnabled = false
        details.text = "Checking the official stable yt-dlp release…"
        worker.execute {
            try {
                val before = YoutubeDL.versionName(applicationContext) ?: YoutubeDL.version(applicationContext) ?: "unknown"
                var status: YoutubeDL.UpdateStatus? = null
                var lastFailure: Exception? = null
                // Retry once for transient GitHub API/network failures. The library
                // restores its bundled extractor if installation itself fails.
                repeat(2) { attempt ->
                    if (status == null && lastFailure == null) {
                        try {
                            status = YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
                        } catch (e: Exception) {
                            lastFailure = e
                            if (attempt == 0) {
                                Thread.sleep(1200L)
                                lastFailure = null
                            }
                        }
                    }
                }
                if (lastFailure != null) throw lastFailure!!
                val after = YoutubeDL.versionName(applicationContext) ?: YoutubeDL.version(applicationContext) ?: "unknown"
                val verifiedUpdate = status == YoutubeDL.UpdateStatus.DONE && after != before
                runOnUiThread {
                    details.text = when {
                        status == YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE ->
                            "Extractor is already current • yt-dlp $after.\\n\\nThis Android runtime does not bundle curl-cffi browser impersonation, so TikTok may still fail when the site requires it."
                        verifiedUpdate ->
                            "Extractor updated and verified • $before → $after.\\n\\nThis update does not install curl-cffi; TikTok impersonation remains unavailable in this Android runtime."
                        else ->
                            "EXTRACTOR UPDATE NOT VERIFIED\\nThe updater returned status $status, but the installed version did not confirm a change ($before → $after). The existing extractor was retained. Try again on a stable connection."
                    }
                    updateEngine.isEnabled = true
                    analyse.isEnabled = true
                    analysedUrl = null
                    download.isEnabled = false
                }
            } catch (e: Exception) {
                runOnUiThread {
                    details.text = "EXTRACTOR UPDATE FAILED\\n${friendlyError(e)}\\n\\nYour existing extractor remains installed."
                    updateEngine.isEnabled = true
                    analyse.isEnabled = true
                    analysedUrl = null
                    download.isEnabled = false
                }
            }
        }
    }

    private fun cancelDownload() {
        activeWorkId?.let { WorkManager.getInstance(applicationContext).cancelWorkById(it) }
        details.text = "Stopping this job. If yt-dlp leaves a partial file, start the same link and quality again to resume where the source supports it."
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

    private fun showLicences() {
        val licence = runCatching { assets.open("GPL-3.0.txt").bufferedReader().use { it.readText() } }
            .getOrElse { "GPL-3.0 license text is available in the PAWNY source repository at COPYING.GPL-3.0." }
        val notice = "PAWNY includes the yt-dlp Android wrapper and FFmpeg module under GPL-3.0. The bundled yt-dlp project is Unlicensed. Distribution of the combined app may require GPLv3 source and notice compliance. See THIRD_PARTY_NOTICES.md in the source repository.\n\n"
        val body = TextView(this).apply { text = notice + licence; textSize = 10f; setTextColor(ink); setPadding(dp(12), dp(10), dp(12), dp(10)) }
        val scroll = ScrollView(this).apply { addView(body) }
        AlertDialog.Builder(this).setTitle("OPEN-SOURCE SOFTWARE • GPLv3").setView(scroll)
            .setPositiveButton("Close", null).show()
    }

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
            "impersonat" in lower || "curl_cffi" in lower ->
                "TikTok or this site requires browser impersonation, but the bundled Android runtime does not include a compatible curl-cffi target. A yt-dlp script update cannot add this native dependency."
            "unable to extract webpage" in lower || "webpage video data" in lower ->
                "The site changed its webpage/API response and the current Android extractor could not read the media data. Try again after an extractor update; this may need a runtime dependency update."
            "http error 403" in lower || "forbidden" in lower ->
                "The source refused the extractor request. This may be an anti-bot restriction or missing browser impersonation support."
            "unsupported url" in lower || "no suitable extractor" in lower ->
                "This URL is not supported by the current extractor version."
            else -> raw
        }
    }

    private fun surface() = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
        if (light) intArrayOf(0xE8FFFFFF.toInt(), 0xD9F7F3FF.toInt())
        else intArrayOf(0xD43F2B5D.toInt(), 0xC51B1230.toInt())
    ).apply { cornerRadius = dp(22).toFloat(); setStroke(dp(1), if (light) 0x554E3B70 else 0x667E5BB5) }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color)
        if (bold) typeface = android.graphics.Typeface.DEFAULT_BOLD
    }

    private fun button(label: String, color: Int, click: () -> Unit) = Button(this).apply {
        text = label; textSize = 11f; isAllCaps = false; setTextColor(ink)
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            if (light) intArrayOf(0xBFFFFFFF.toInt(), 0x88E8EDF5.toInt())
            else intArrayOf(0x66FFFFFF, 0x331D2433)
        ).apply {
            cornerRadius = dp(13).toFloat()
            setStroke(dp(1), if (light) 0x88747B8A.toInt() else 0x66FFFFFF)
        }
        stateListAnimator = null; elevation = dp(2).toFloat()
        setOnTouchListener { view, event ->
            when (event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> view.alpha = 0.72f
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.alpha = 1f
            }
            false
        }
        setOnClickListener { click() }
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }
}
