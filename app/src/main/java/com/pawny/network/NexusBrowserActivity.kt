package com.pawny.network

import android.app.Activity
import android.os.Bundle
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.view.Gravity
import android.webkit.WebView
import android.webkit.WebViewClient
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
    private var imagesEnabled = true
    private val ink = Color.rgb(8, 7, 19)
    private val violet = Color.rgb(157, 112, 255)
    private val offlineVaultDir by lazy { File(filesDir, "nexus_cache").apply { mkdirs() } }
    private lateinit var connectivity: ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    companion object {
        private const val MAX_CACHE_FILES = 50
        private const val MAX_CACHE_BYTES = 50L * 1024L * 1024L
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
        address = EditText(this).apply {
            hint = "Search or enter a website"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(0xFFAAA2C5.toInt())
            background = glassSurface()
            setPadding(dp(12), dp(8), dp(12), dp(8))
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
        actions.addView(primaryActions)
        actions.addView(utilityActions)
        root.addView(actions)
        note = TextView(this).apply {
            text = "Repeat-visit cache is managed by Android WebView. Offline copies are saved only when you tap SAVE OFFLINE."
            textSize = 11f
            setTextColor(0xFFB8B0D2.toInt())
            setPadding(4, 8, 4, 8)
        }
        root.addView(note)
        web = WebView(this).apply {
            settings.javaScriptEnabled = false
            settings.domStorageEnabled = false
            settings.loadsImagesAutomatically = imagesEnabled
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            webViewClient = object : WebViewClient() {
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
                }
            }
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        address.setText("https://")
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

    private fun loadAddress() {
        val raw = address.text.toString().trim()
        val url = when {
            raw.isBlank() -> return
            raw.startsWith("http://") || raw.startsWith("https://") -> raw
            raw.contains('.') && !raw.contains(' ') -> "https://$raw"
            else -> "https://www.google.com/search?q=" + android.net.Uri.encode(raw)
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
                    if (!saved.isFile || saved.length() <= 0L) {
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
            ?.sortedBy { it.lastModified() }
            ?.toMutableList() ?: return
        var total = files.sumOf { it.length() }
        var count = files.size
        for (file in files) {
            if (count <= MAX_CACHE_FILES && total <= MAX_CACHE_BYTES) break
            if (protected != null && file.absolutePath == protected.absolutePath) continue
            val size = file.length()
            if (file.delete()) {
                total -= size
                count--
            }
        }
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