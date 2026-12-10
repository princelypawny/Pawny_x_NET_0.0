package com.pawny.network

import android.app.Activity
import android.app.DownloadManager
import android.content.Intent
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import android.os.Environment
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.view.Gravity
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import java.io.ByteArrayInputStream
import java.util.concurrent.atomic.AtomicInteger
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A lightweight in-app browser. WebView's HTTP cache is best-effort; saved archives are user-triggered. */
class NexusBrowserActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var note: TextView
    private lateinit var imagesButton: Button
    private lateinit var protectionButton: Button
    private var imagesEnabled = true
    private var adBlockingEnabled = true
    private val blockedRequests = AtomicInteger(0)
    private val ink = Color.rgb(8, 7, 19)
    private val violet = Color.rgb(157, 112, 255)
    private val offlineVaultDir by lazy { File(filesDir, "nexus_cache").apply { mkdirs() } }
    private lateinit var connectivity: ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    companion object {
        private const val MAX_CACHE_FILES = 50
        private const val MAX_CACHE_BYTES = 50L * 1024L * 1024L
        private const val DOWNLOAD_PREFS = "nexus_downloads"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            setBackgroundColor(ink)
        }
        root.addView(TextView(this).apply {
            text = "PAWNY • SMART BROWSE"
            textSize = 19f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = glassSurface()
            elevation = dp(5).toFloat()
        })
        imagesEnabled = getSharedPreferences("nexus_settings", MODE_PRIVATE).getBoolean("images_enabled", true)
        adBlockingEnabled = getSharedPreferences("nexus_settings", MODE_PRIVATE).getBoolean("ad_blocking_enabled", true)
        address = EditText(this).apply {
            hint = "Search or enter a website"
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            setTextColor(Color.WHITE)
            setHintTextColor(0xFFAAA2C5.toInt())
            background = glassSurface()
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setOnEditorActionListener { _, actionId, event ->
                val keyboardEnter = event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER &&
                    event.action == android.view.KeyEvent.ACTION_UP
                if (actionId == EditorInfo.IME_ACTION_GO ||
                    actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_DONE || keyboardEnter) {
                    loadAddress()
                    true
                } else false
            }
        }
        root.addView(address)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val primaryActions = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        primaryActions.addView(action("GO") { loadAddress() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        primaryActions.addView(action("SAVE OFFLINE") { saveOfflineCopy() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(6) })
        primaryActions.addView(action("SAVED") { showSavedPages() }, LinearLayout.LayoutParams(0, dp(44), 1f).apply { leftMargin = dp(6) })
        val utilityActions = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        imagesButton = action(if (imagesEnabled) "IMAGES: ON" else "IMAGES: OFF") {
            imagesEnabled = !imagesEnabled
            getSharedPreferences("nexus_settings", MODE_PRIVATE).edit().putBoolean("images_enabled", imagesEnabled).apply()
            if (::web.isInitialized) web.settings.loadsImagesAutomatically = imagesEnabled
            imagesButton.text = if (imagesEnabled) "IMAGES: ON" else "IMAGES: OFF"
            note.text = if (imagesEnabled) "Page images enabled. Turn them off to reduce image data use." else "Page images disabled. Text and page navigation remain available where supported."
        }
        utilityActions.addView(imagesButton, LinearLayout.LayoutParams(0, dp(40), 1f))
        utilityActions.addView(action("CACHE INFO") { showCacheStats() }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(6) })
        utilityActions.addView(action("RECOVER") { recoverCache() }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(6) })
        val protectionActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        protectionButton = action(if (adBlockingEnabled) "SHIELD: ON" else "SHIELD: OFF") {
            adBlockingEnabled = !adBlockingEnabled
            getSharedPreferences("nexus_settings", MODE_PRIVATE).edit().putBoolean("ad_blocking_enabled", adBlockingEnabled).apply()
            protectionButton.text = if (adBlockingEnabled) "SHIELD: ON" else "SHIELD: OFF"
            note.text = if (adBlockingEnabled) "Ad and tracker domain filtering is enabled in Nexus Browse." else "Ad and tracker filtering is paused. Android Safe Browsing remains enabled."
        }
        protectionActions.addView(protectionButton, LinearLayout.LayoutParams(0, dp(40), 1f))
        protectionActions.addView(action("TRUST THIS SITE") { allowCurrentSite() }, LinearLayout.LayoutParams(0, dp(40), 1f).apply { leftMargin = dp(6) })
        actions.addView(protectionActions)
        val downloadActions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        downloadActions.addView(action("DOWNLOADS • RETRY FAILED") { showDownloads() }, LinearLayout.LayoutParams(-1, dp(40)))
        actions.addView(primaryActions)
        actions.addView(utilityActions)
        actions.addView(downloadActions)
        root.addView(actions)
        note = TextView(this).apply {
            text = "Repeat-visit cache is managed by Android WebView. Offline copies are saved only when you tap SAVE OFFLINE."
            textSize = 11f
            setTextColor(0xFFB8B0D2.toInt())
            setPadding(4, 8, 4, 8)
        }
        root.addView(note)
        web = WebView(this).apply {
            // Keep active content disabled by default for a safer, lighter browser.
            // Safe Browsing is independent of the optional ad/tracker request filter.
            settings.javaScriptEnabled = false
            settings.domStorageEnabled = false
            settings.loadsImagesAutomatically = imagesEnabled
            settings.safeBrowsingEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val uri = request.url
                    if (!adBlockingEnabled || !uri.scheme.equals("https", true)) return null
                    val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
                    val allowed = getSharedPreferences("nexus_settings", MODE_PRIVATE)
                        .getStringSet("trusted_sites", emptySet()).orEmpty()
                    if (allowed.any { host == it || host.endsWith(".$it") }) return null
                    if (isBlockedAdOrTrackerHost(host)) {
                        blockedRequests.incrementAndGet()
                        return WebResourceResponse(
                            "text/plain", "utf-8", 204, "Blocked by PAWNY Shield",
                            emptyMap(), ByteArrayInputStream(ByteArray(0))
                        )
                    }
                    return null
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: android.webkit.WebResourceRequest): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase(Locale.US)
                    if (scheme == "http" || scheme == "https") return false
                    if (scheme == "file") {
                        val path = runCatching { File(uri.path ?: "").canonicalPath }.getOrNull()
                        val vaultPath = runCatching { offlineVaultDir.canonicalPath + File.separator }.getOrNull()
                        return path == null || vaultPath == null || !path.startsWith(vaultPath)
                    }
                    return true
                }
                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    address.setText(url)
                    note.text = if (adBlockingEnabled) "PAWNY Shield active • ${blockedRequests.get()} ad/tracker requests filtered this session. Some sites may need TRUST THIS SITE." else "PAWNY Safe Browsing is active • ad/tracker filtering is paused."
                }
                override fun onSafeBrowsingHit(
                    view: WebView,
                    request: WebResourceRequest,
                    threatType: Int,
                    callback: android.webkit.SafeBrowsingResponse
                ) {
                    runOnUiThread { note.text = "BLOCKED • Android Safe Browsing identified a potentially harmful page. Navigation was stopped." }
                    callback.backToSafety(true)
                }
            }
        }
        web.setDownloadListener { url, userAgent, contentDisposition, mimeType, contentLength ->
            enqueueDownload(url, userAgent, contentDisposition, mimeType)
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        address.setText("https://")
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            if (sharedText.startsWith("https://", true) || sharedText.startsWith("http://", true)) {
                address.setText(sharedText)
                loadAddress()
                note.text = "Shared link opened in Nexus. Platform-protected or non-public media may not be downloadable; only normal public download responses are saved."
            }
        }
        connectivity = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        applyAutopilotCachePolicy()
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { runOnUiThread { applyAutopilotCachePolicy() } }
            override fun onLost(network: Network) { runOnUiThread { applyAutopilotCachePolicy() } }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                runOnUiThread { applyAutopilotCachePolicy() }
            }
        }
        networkCallback = callback
        runCatching { connectivity.registerDefaultNetworkCallback(callback) }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun glassSurface() = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
        intArrayOf(0xEE30204F.toInt(), 0xE610172C.toInt(), 0xE9231A40.toInt())
    ).apply {
        cornerRadius = dp(18).toFloat()
        setStroke(dp(1), 0x8865E8E0.toInt())
    }

    private fun action(label: String, click: () -> Unit) = Button(this).apply {
        text = label
        textSize = 10f
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF6745A0.toInt(), 0xFF32244F.toInt())
        ).apply {
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), 0x665F6688)
        }
        stateListAnimator = null
        setOnClickListener { click() }
    }

    private fun isBlockedAdOrTrackerHost(host: String): Boolean {
        val blocked = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "googletagmanager.com", "googletagservices.com",
            "adnxs.com", "adsrvr.org", "scorecardresearch.com", "quantserve.com",
            "amazon-adsystem.com", "taboola.com", "outbrain.com", "criteo.com",
            "moatads.com", "adsafeprotected.com", "branch.io"
        )
        return blocked.any { domain -> domain.isNotBlank() && (host == domain || host.endsWith(".$domain")) }
    }

    private fun allowCurrentSite() {
        val host = runCatching { android.net.Uri.parse(web.url).host?.lowercase(Locale.US) }.getOrNull()
        if (host.isNullOrBlank()) {
            note.text = "Open a website first before trusting it."
            return
        }
        val prefs = getSharedPreferences("nexus_settings", MODE_PRIVATE)
        val trusted = prefs.getStringSet("trusted_sites", emptySet()).orEmpty().toMutableSet()
        trusted.add(host)
        prefs.edit().putStringSet("trusted_sites", trusted).apply()
        note.text = "PAWNY Shield will skip ad/tracker filtering for $host. Android Safe Browsing remains enabled."
    }

    private fun loadAddress() {
        val raw = address.text.toString().trim()
        if (raw.isBlank()) return
        val url = when {
            raw.startsWith("https://", ignoreCase = true) ||
                raw.startsWith("http://", ignoreCase = true) -> raw
            raw.contains(' ') || !raw.contains('.') -> "https://www.google.com/search?q=" + android.net.Uri.encode(raw)
            else -> "https://$raw"
        }
        web.loadUrl(url)
    }

    private fun saveOfflineCopy() {
        if (web.url == null) { note.text = "Open a page first."; return }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(offlineVaultDir, "page_$stamp.mht")
        web.saveWebArchive(file.absolutePath, false) { path ->
            runOnUiThread {
                if (path == null) {
                    note.text = "This page could not be archived. Check that the page finished loading, then retry."
                } else {
                    val saved = File(path)
                    if (!saved.isFile || !NexusCachePolicy.isUsableArchive(saved.length())) {
                        saved.delete()
                        note.text = "Archive recovery: the browser returned an empty file; it was discarded. Retry after the page loads."
                    } else if (saved.length() > MAX_CACHE_BYTES) {
                        saved.delete()
                        note.text = "Page exceeds the 50 MiB offline-cache limit and was not kept."
                    } else {
                        enforceCacheLimits(saved)
                        note.text = "Saved offline copy: ${saved.name} • ${formatBytes(saved.length())}. " +
                            "Oldest saved pages are removed automatically when the 50-page / 50 MiB limit is reached."
                    }
                }
            }
        }
    }

    private fun showSavedPages() {
        val files = offlineVaultDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mht", ignoreCase = true) && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        if (files.isEmpty()) { note.text = "No offline pages saved yet."; return }
        val names = files.map { it.name }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("NEXUS OFFLINE VAULT")
            .setItems(names) { _, index ->
                val file = files[index]
                web.settings.allowFileAccess = true
                web.loadUrl(android.net.Uri.fromFile(file).toString())
                note.text = "Offline archive: ${file.name}"
            }
            .setNeutralButton("Clear saved pages") { _, _ ->
                files.forEach { it.delete() }
                note.text = "Saved offline pages cleared."
            }
            .setNegativeButton("Close", null)
            .show()
    }




    private fun enqueueDownload(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        val uri = runCatching { android.net.Uri.parse(url) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
            note.text = "For safety, Nexus downloads only HTTPS links."
            return
        }
        runCatching {
            val guessedName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                .replace(Regex("[^A-Za-z0-9._ -]"), "_")
                .take(96)
                .ifBlank { "pawny_download" }
            val filename = "${System.currentTimeMillis()}_${guessedName}"
            val request = DownloadManager.Request(uri)
                .setTitle(filename)
                .setDescription("PAWNY X NETWORK • Nexus download")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, filename)
            if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
            val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            if (!cookie.isNullOrBlank()) request.addRequestHeader("Cookie", cookie)
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            val id = manager.enqueue(request)
            getSharedPreferences(DOWNLOAD_PREFS, MODE_PRIVATE).edit()
                .putString("url_$id", url)
                .putString("name_$id", filename)
                .putString("agent_$id", userAgent.orEmpty())
                .apply()
            note.text = "Download queued: $filename. Android Download Manager handles background progress and network recovery. Open DOWNLOADS to inspect or retry failures."
        }.onFailure {
            note.text = "Could not start download: ${it.message ?: it.javaClass.simpleName}"
        }
    }

    private data class DownloadRow(
        val id: Long,
        val url: String,
        val name: String,
        val userAgent: String,
        val status: Int,
        val summary: String
    )

    private fun showDownloads() {
        val prefs = getSharedPreferences(DOWNLOAD_PREFS, MODE_PRIVATE)
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val ids = prefs.all.keys
            .filter { it.startsWith("url_") }
            .mapNotNull { it.removePrefix("url_").toLongOrNull() }
            .sortedDescending()
        if (ids.isEmpty()) {
            note.text = "No Nexus downloads have been started."
            return
        }
        val rows = ids.mapNotNull { id ->
            val url = prefs.getString("url_$id", null) ?: return@mapNotNull null
            val name = prefs.getString("name_$id", "Download") ?: "Download"
            val agent = prefs.getString("agent_$id", "") ?: ""
            var status = -1
            var summary = "Status unavailable"
            runCatching {
                manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                    if (cursor.moveToFirst()) {
                        status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val downloaded = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        summary = when (status) {
                            DownloadManager.STATUS_PENDING -> "Queued"
                            DownloadManager.STATUS_RUNNING -> if (total > 0L) "Downloading • ${(downloaded * 100 / total).coerceIn(0L,100L)}%" else "Downloading"
                            DownloadManager.STATUS_PAUSED -> "Paused • waiting for network"
                            DownloadManager.STATUS_SUCCESSFUL -> "Complete • ${formatBytes(downloaded)}"
                            DownloadManager.STATUS_FAILED -> {
                                val reason = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                                "Failed • code $reason • tap to retry"
                            }
                            else -> "Status unavailable"
                        }
                    }
                }
            }
            DownloadRow(id, url, name, agent, status, summary)
        }
        if (rows.isEmpty()) {
            note.text = "No tracked Nexus downloads remain in Android Download Manager."
            return
        }
        val labels = rows.map { "${it.name}\n${it.summary}" }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("NEXUS DOWNLOADS")
            .setItems(labels) { _, index ->
                val row = rows[index]
                if (row.status == DownloadManager.STATUS_FAILED) {
                    android.app.AlertDialog.Builder(this)
                        .setTitle("Retry ${row.name}?")
                        .setMessage("Android reported a failed download. Nexus will enqueue the original HTTPS link again.")
                        .setPositiveButton("Retry") { _, _ ->
                            enqueueDownload(row.url, row.userAgent, null, null)
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                } else if (row.status == DownloadManager.STATUS_SUCCESSFUL) {
                    val uri = manager.getUriForDownloadedFile(row.id)
                    note.text = if (uri != null) "Download complete: ${row.name}. File is in PAWNY's app-specific Downloads folder." else "Download complete: ${row.name}."
                } else {
                    note.text = "${row.name}: ${row.summary}"
                }
            }
            .setNeutralButton("Clear history") { _, _ ->
                rows.filter { it.status == DownloadManager.STATUS_SUCCESSFUL || it.status == DownloadManager.STATUS_FAILED }
                    .forEach { row ->
                        if (row.status == DownloadManager.STATUS_FAILED) runCatching { manager.remove(row.id) }
                        prefs.edit().remove("url_${row.id}").remove("name_${row.id}").remove("agent_${row.id}").apply()
                    }
                note.text = "Completed and failed download history cleared. Active downloads were left untouched."
            }
            .setNegativeButton("Close", null)
            .show()
    }

    /** Autopilot adapts PAWNY's own WebView cache policy; it does not alter carrier or other apps. */
    private fun applyAutopilotCachePolicy() {
        if (!::web.isInitialized || !::connectivity.isInitialized) return
        val network = connectivity.activeNetwork
        val caps = network?.let(connectivity::getNetworkCapabilities)
        val metered = runCatching { connectivity.isActiveNetworkMetered }.getOrDefault(true)
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val cacheFirst = metered || !validated
        web.settings.cacheMode = if (cacheFirst) {
            android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK
        } else {
            android.webkit.WebSettings.LOAD_DEFAULT
        }
        note.text = if (cacheFirst) {
            "AUTOPILOT: CACHE-FIRST • metered or unvalidated connection. PAWNY prioritizes locally cached page resources."
        } else {
            "AUTOPILOT: BALANCED • validated unmetered connection. WebView uses its normal cache policy."
        }
    }

    private fun showCacheStats() {
        val files = offlineVaultDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mht", ignoreCase = true) }
            .orEmpty()
        val bytes = files.sumOf { it.length() }
        note.text = "NEXUS CACHE\n${files.size} / $MAX_CACHE_FILES saved pages\n" +
            "${formatBytes(bytes)} / ${formatBytes(MAX_CACHE_BYTES)} used\n" +
            "Private app storage • archives are saved only when you tap SAVE OFFLINE."
    }

    private fun recoverCache() {
        val files = offlineVaultDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mht", ignoreCase = true) }
            .orEmpty()
        val empty = files.filter { it.length() <= 0L }
        empty.forEach { it.delete() }
        enforceCacheLimits()
        val remaining = offlineVaultDir.listFiles()
            ?.count { it.isFile && it.extension.equals("mht", ignoreCase = true) } ?: 0
        note.text = "CACHE RECOVERY COMPLETE\nRemoved ${empty.size} empty archive(s).\n" +
            "$remaining saved page(s) remain. Use CACHE INFO to inspect storage."
    }

    private fun enforceCacheLimits(protected: File? = null) {
        val files = offlineVaultDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mht", ignoreCase = true) }
            ?: return
        val entries = files.map { file ->
            NexusCacheEntry(file.absolutePath, file.length(), file.lastModified())
        }
        NexusCachePolicy.oldestFirstEvictions(
            entries,
            maxFiles = MAX_CACHE_FILES,
            maxBytes = MAX_CACHE_BYTES,
            protectedPath = protected?.absolutePath
        ).forEach { path -> File(path).delete() }
    }

    private fun formatBytes(value: Long): String = when {
        value < 1024L -> "$value B"
        value < 1024L * 1024L -> "%.1f KiB".format(Locale.US, value / 1024.0)
        else -> "%.1f MiB".format(Locale.US, value / (1024.0 * 1024.0))
    }

    override fun onDestroy() {
        networkCallback?.let { callback -> runCatching { connectivity.unregisterNetworkCallback(callback) } }
        networkCallback = null
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}