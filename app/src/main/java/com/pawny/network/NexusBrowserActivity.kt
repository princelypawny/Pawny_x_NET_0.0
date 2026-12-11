package com.pawny.network

import android.app.Activity
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Environment
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.inputmethod.EditorInfo
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebChromeClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ProgressBar
import android.widget.TextView
import java.io.ByteArrayInputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/** Full in-app browser with its own navigation, tabs, menu, bookmarks, history and downloads. */
class NexusBrowserActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var note: TextView
    private lateinit var webHost: FrameLayout
    private lateinit var browserRoot: LinearLayout
    private var fullScreenView: View? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null
    private var savedSystemUiVisibility: Int = 0
    private lateinit var menuButton: Button
    private lateinit var tabButton: Button
    private lateinit var pageProgress: ProgressBar
    private lateinit var floatingAssistant: NexusFloatingDownloadAssistant
    private val tabs = mutableListOf<WebView>()
    private var imagesEnabled = true
    private var adBlockingEnabled = true
    private var desktopMode = false
    private val blockedRequests = AtomicInteger(0)
    private val offlineVaultDir by lazy { File(filesDir, "nexus_cache").apply { mkdirs() } }
    private lateinit var connectivity: ConnectivityManager
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val prefs by lazy { getSharedPreferences("nexus_settings", MODE_PRIVATE) }
    private val downloadsPrefs by lazy { getSharedPreferences(DOWNLOAD_PREFS, MODE_PRIVATE) }

    private val isLight: Boolean
        get() {
            val mode = getSharedPreferences("pawny_appearance", MODE_PRIVATE).getString("theme", "dark")
            return when (mode) {
                "light" -> true
                "system" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES
                else -> false
            }
        }
    private val ink: Int get() = if (isLight) Color.rgb(242, 240, 250) else Color.rgb(7, 5, 13)
    private val panel: Int get() = if (isLight) Color.WHITE else Color.rgb(24, 16, 39)
    private val primaryTextColor: Int get() = if (isLight) Color.rgb(29, 24, 43) else 0xFFF8F4FF.toInt()
    private val secondary: Int get() = if (isLight) Color.rgb(103, 91, 125) else 0xFFB1A0CC.toInt()

    companion object {
        private const val MAX_CACHE_FILES = 50
        private const val MAX_CACHE_BYTES = 50L * 1024L * 1024L
        private const val DOWNLOAD_PREFS = "nexus_downloads"
        private const val HOME_URL = "https://www.google.com"
        private const val MENU_NEW_TAB = 1
        private const val MENU_TABS = 2
        private const val MENU_DOWNLOADS = 3
        private const val MENU_DOWNLOAD_MEDIA = 4
        private const val MENU_BOOKMARK = 5
        private const val MENU_BOOKMARKS = 6
        private const val MENU_HISTORY = 7
        private const val MENU_SAVE_OFFLINE = 8
        private const val MENU_SAVED = 9
        private const val MENU_IMAGES = 10
        private const val MENU_SHIELD = 11
        private const val MENU_TRUST = 12
        private const val MENU_DESKTOP = 13
        private const val MENU_CACHE = 14
        private const val MENU_RECOVER = 15
        private const val MENU_SHARE = 16
        private const val MENU_CLEAR_DATA = 17
        private const val MENU_UNIVERSAL_DOWNLOADER = 18
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        window.decorView.systemUiVisibility = if (isLight) {
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else 0
        imagesEnabled = prefs.getBoolean("images_enabled", true)
        adBlockingEnabled = prefs.getBoolean("ad_blocking_enabled", true)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            setBackgroundColor(ink)
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(7), dp(7), dp(9))
            background = glassSurface()
            elevation = dp(5).toFloat()
        }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        brand.addView(TextView(this).apply {
            text = "PAWNY  /  NEXUS"
            textSize = 18f
            setTextColor(primaryTextColor)
            typeface = Typeface.DEFAULT_BOLD
        })
        brand.addView(TextView(this).apply {
            text = "SMART BROWSER  •  PRIVATE BY DESIGN"
            textSize = 9f
            setTextColor(secondary)
        })
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        tabButton = action("1 TAB") { showTabs() }
        header.addView(tabButton, LinearLayout.LayoutParams(-2, dp(40)).apply { rightMargin = dp(5) })
        menuButton = action("⋮") { showBrowserMenu() }
        header.addView(menuButton, LinearLayout.LayoutParams(dp(44), dp(40)))
        root.addView(header, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })

        val addressRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        address = EditText(this).apply {
            hint = "Search Google or enter address"
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_GO
            textSize = 14f
            setTextColor(primaryTextColor)
            setHintTextColor(secondary)
            background = glassSurface()
            setPadding(dp(13), dp(7), dp(13), dp(7))
            setSelectAllOnFocus(true)
            setOnEditorActionListener { _, actionId, event ->
                val enter = event?.keyCode == android.view.KeyEvent.KEYCODE_ENTER && event.action == android.view.KeyEvent.ACTION_UP
                if (actionId == EditorInfo.IME_ACTION_GO || actionId == EditorInfo.IME_ACTION_SEARCH ||
                    actionId == EditorInfo.IME_ACTION_DONE || enter) {
                    loadAddress()
                    true
                } else false
            }
        }
        addressRow.addView(address, LinearLayout.LayoutParams(0, dp(48), 1f))
        addressRow.addView(action("GO") { loadAddress() }, LinearLayout.LayoutParams(dp(54), dp(44)).apply { leftMargin = dp(6) })
        root.addView(addressRow, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(6), dp(5), dp(6))
            background = glassSurface()
        }
        nav.addView(action("‹") { if (web.canGoBack()) web.goBack() else note.text = "No previous page in this tab." }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        nav.addView(action("›") { if (web.canGoForward()) web.goForward() else note.text = "No next page in this tab." }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        nav.addView(action("⌂") { web.loadUrl(HOME_URL) }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        nav.addView(action("↻") { web.reload() }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { rightMargin = dp(4) })
        nav.addView(action("↓") { showDownloads() }, LinearLayout.LayoutParams(0, dp(42), 1f))
        root.addView(nav, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(5); bottomMargin = dp(6) })

        note = TextView(this).apply {
            text = "Ready • Open a site or search. Browser tools are inside the ⋮ menu."
            textSize = 10f
            setTextColor(secondary)
            setPadding(dp(5), dp(4), dp(5), dp(7))
        }
        root.addView(note)
        pageProgress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(if (isLight) 0xFF6942B7.toInt() else 0xFFA978FF.toInt())
            visibility = View.GONE
        }
        root.addView(pageProgress, LinearLayout.LayoutParams(-1, dp(3)))
        webHost = FrameLayout(this).apply { setBackgroundColor(panel) }
        root.addView(webHost, LinearLayout.LayoutParams(-1, 0, 1f))
        val bottom = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(7), dp(4), dp(2))
        }
        bottom.addView(TextView(this).apply {
            text = "NEXUS  •  SAFE BROWSING"
            textSize = 9f
            setTextColor(secondary)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        bottom.addView(action("SHARE") { shareCurrentPage() }, LinearLayout.LayoutParams(dp(78), dp(36)))
        root.addView(bottom)
        browserRoot = root
        setContentView(root)

        createTab(null)
        floatingAssistant = NexusFloatingDownloadAssistant(this, webHost) { mediaUrl ->
            enqueueDownload(mediaUrl, web.settings.userAgentString, null, null)
        }
        floatingAssistant.attach(web)
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 7102)
        }
        if (intent?.action == Intent.ACTION_SEND && intent.type == "text/plain") {
            val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
            val sharedUrl = Regex("https?://[^\\s]+", RegexOption.IGNORE_CASE)
                .find(sharedText)?.value?.trimEnd(')', ']', '.', ',')
            if (!sharedUrl.isNullOrBlank()) {
                address.setText(sharedUrl)
                loadAddress()
                note.text = "Shared link opened in Nexus. Downloads are offered only for ordinary public HTTPS files."
            }
        } else if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            address.setText(intent.data.toString())
            loadAddress()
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

    private fun createTab(url: String?) {
        val view = createWebView()
        tabs.add(view)
        switchTab(tabs.lastIndex)
        view.loadUrl(url ?: HOME_URL)
    }

    private fun switchTab(index: Int) {
        if (index !in tabs.indices) return
        if (::web.isInitialized && web !== tabs[index]) runCatching { web.onPause() }
        webHost.removeAllViews()
        web = tabs[index]
        web.onResume()
        webHost.addView(web, FrameLayout.LayoutParams(-1, -1))
        if (::floatingAssistant.isInitialized) floatingAssistant.attach(web)
        address.setText(web.url ?: "")
        tabButton.text = tabs.size.toString() + " TAB" + if (tabs.size == 1) "" else "S"
    }

    private fun createWebView(): WebView {
        return WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            settings.loadsImagesAutomatically = imagesEnabled
            settings.safeBrowsingEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.allowFileAccessFromFileURLs = false
            settings.allowUniversalAccessFromFileURLs = false
            settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            // Explicitly route new-window requests through WebChromeClient so pop-unders can be denied.
            settings.setSupportMultipleWindows(true)
            settings.javaScriptCanOpenWindowsAutomatically = false
            webChromeClient = object : WebChromeClient() {
                override fun onCreateWindow(view: WebView?, isDialog: Boolean, isUserGesture: Boolean, resultMsg: android.os.Message?): Boolean {
                    // Nexus deliberately does not spawn surprise tabs/windows. The current page remains open.
                    runOnUiThread {
                        if (adBlockingEnabled) note.text = "PAWNY Shield • blocked a popup/new-window request."
                    }
                    return false
                }

                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    if (::web.isInitialized && view === web) {
                        pageProgress.progress = newProgress
                        pageProgress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                    }
                }

                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (fullScreenView != null) {
                        callback.onCustomViewHidden()
                        return
                    }
                    fullScreenView = view
                    fullScreenCallback = callback
                    savedSystemUiVisibility = window.decorView.systemUiVisibility
                    browserRoot.visibility = View.GONE
                    (window.decorView as FrameLayout).addView(view, FrameLayout.LayoutParams(-1, -1))
                    window.decorView.systemUiVisibility = (
                        View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    )
                }

                override fun onHideCustomView() {
                    hideFullScreenView()
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    val uri = request.url
                    if (!adBlockingEnabled || !(uri.scheme.equals("https", true) || uri.scheme.equals("http", true))) return null
                    val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return null
                    val allowed = prefs.getStringSet("trusted_sites", emptySet()).orEmpty()
                    if (NexusShieldPolicy.shouldBlock(host, adBlockingEnabled, allowed)) {
                        blockedRequests.incrementAndGet()
                        return WebResourceResponse("text/plain", "utf-8", 204, "Blocked by PAWNY Shield",
                            emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                    return null
                }
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase(Locale.US)
                    if (scheme == "http" || scheme == "https") {
                        val allowed = prefs.getStringSet("trusted_sites", emptySet()).orEmpty()
                        if (NexusShieldPolicy.shouldBlockNavigation(uri.toString(), adBlockingEnabled, allowed)) {
                            blockedRequests.incrementAndGet()
                            if (request.isForMainFrame) {
                                runOnUiThread { note.text = "PAWNY Shield • blocked a known ad, popup or clickbait redirect destination." }
                            }
                            return true
                        }
                        return false
                    }
                    if (scheme == "file") {
                        val path = runCatching { File(uri.path ?: "").canonicalPath }.getOrNull()
                        val vaultPath = runCatching { offlineVaultDir.canonicalPath + File.separator }.getOrNull()
                        return path == null || vaultPath == null || !path.startsWith(vaultPath)
                    }
                    note.text = "This link uses an external or unsupported scheme and was not opened inside Nexus."
                    return true
                }
                override fun onReceivedSslError(view: WebView, handler: android.webkit.SslErrorHandler, error: android.net.http.SslError) {
                    runOnUiThread { note.text = "BLOCKED • The site's TLS certificate could not be trusted. PAWNY cancelled this connection." }
                    handler.cancel()
                }
                override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                    if (::web.isInitialized && view === web) {
                        address.setText(url)
                        note.text = if (adBlockingEnabled) "PAWNY Shield active • " + blockedRequests.get() + " requests filtered this session." else "PAWNY Safe Browsing is active."
                    }
                }
                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    rememberHistory(url)
                    if (url.startsWith("file:", true)) view.settings.allowFileAccess = false
                    if (::web.isInitialized && view === web) {
                        address.setText(url)
                        if (::floatingAssistant.isInitialized) floatingAssistant.refreshPage(false)
                    }
                }
                override fun onRenderProcessGone(
                    view: WebView,
                    detail: android.webkit.RenderProcessGoneDetail
                ): Boolean {
                    val tabIndex = tabs.indexOf(view)
                    val restoreUrl = view.url?.takeIf {
                        it.startsWith("https://", true) || it.startsWith("http://", true)
                    } ?: HOME_URL
                    if (::webHost.isInitialized) webHost.removeView(view)
                    runCatching { view.destroy() }
                    if (tabIndex < 0) return true

                    val replacement = createWebView()
                    tabs[tabIndex] = replacement
                    replacement.loadUrl(restoreUrl)
                    if (::web.isInitialized && web === view) {
                        web = replacement
                        webHost.addView(replacement, FrameLayout.LayoutParams(-1, -1))
                        if (::floatingAssistant.isInitialized) floatingAssistant.attach(replacement)
                        if (::address.isInitialized) address.setText(restoreUrl)
                        if (::note.isInitialized) {
                            note.text = "Nexus recovered this tab after its web renderer stopped. Reloaded the last page."
                        }
                    }
                    return true
                }
            }
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                enqueueDownload(url, userAgent, contentDisposition, mimeType)
            }
        }
    }

    private fun showBrowserMenu() {
        val popup = PopupMenu(this, menuButton)
        popup.menu.add(Menu.NONE, MENU_NEW_TAB, Menu.NONE, "New tab")
        popup.menu.add(Menu.NONE, MENU_TABS, Menu.NONE, "Manage tabs (" + tabs.size + ")")
        popup.menu.add(Menu.NONE, MENU_DOWNLOADS, Menu.NONE, "Downloads")
        popup.menu.add(Menu.NONE, MENU_DOWNLOAD_MEDIA, Menu.NONE, "Scan page for downloads")
        popup.menu.add(Menu.NONE, MENU_UNIVERSAL_DOWNLOADER, Menu.NONE, "Analyse page with Universal Downloader")
        popup.menu.add(Menu.NONE, MENU_BOOKMARK, Menu.NONE, "Add bookmark")
        popup.menu.add(Menu.NONE, MENU_BOOKMARKS, Menu.NONE, "Bookmarks")
        popup.menu.add(Menu.NONE, MENU_HISTORY, Menu.NONE, "History")
        popup.menu.add(Menu.NONE, MENU_SAVE_OFFLINE, Menu.NONE, "Save page offline")
        popup.menu.add(Menu.NONE, MENU_SAVED, Menu.NONE, "Offline vault")
        popup.menu.add(Menu.NONE, MENU_IMAGES, Menu.NONE, if (imagesEnabled) "Images: on" else "Images: off")
        popup.menu.add(Menu.NONE, MENU_SHIELD, Menu.NONE, if (adBlockingEnabled) "Shield: on" else "Shield: off")
        popup.menu.add(Menu.NONE, MENU_TRUST, Menu.NONE, "Trust this site")
        popup.menu.add(Menu.NONE, MENU_DESKTOP, Menu.NONE, if (desktopMode) "Mobile site" else "Desktop site")
        popup.menu.add(Menu.NONE, MENU_CACHE, Menu.NONE, "Cache statistics")
        popup.menu.add(Menu.NONE, MENU_RECOVER, Menu.NONE, "Recover cache")
        popup.menu.add(Menu.NONE, MENU_SHARE, Menu.NONE, "Share page")
        popup.menu.add(Menu.NONE, MENU_CLEAR_DATA, Menu.NONE, "Clear browsing data")
        popup.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                MENU_NEW_TAB -> createTab(null)
                MENU_TABS -> showTabs()
                MENU_DOWNLOADS -> showDownloads()
                MENU_DOWNLOAD_MEDIA -> downloadCurrentMedia()
                MENU_UNIVERSAL_DOWNLOADER -> {
                    val current = web.url
                    if (current.isNullOrBlank() || current == "about:blank") note.text = "Open a page first."
                    else startActivity(Intent(this, UniversalMediaDownloaderActivity::class.java).setAction(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, current))
                }
                MENU_BOOKMARK -> addBookmark()
                MENU_BOOKMARKS -> showBookmarks()
                MENU_HISTORY -> showHistory()
                MENU_SAVE_OFFLINE -> saveOfflineCopy()
                MENU_SAVED -> showSavedPages()
                MENU_IMAGES -> toggleImages()
                MENU_SHIELD -> toggleShield()
                MENU_TRUST -> allowCurrentSite()
                MENU_DESKTOP -> toggleDesktopMode()
                MENU_CACHE -> showCacheStats()
                MENU_RECOVER -> recoverCache()
                MENU_SHARE -> shareCurrentPage()
                MENU_CLEAR_DATA -> clearBrowsingData()
            }
            true
        }
        popup.show()
    }

    private fun showTabs() {
        if (tabs.isEmpty()) { createTab(null); return }
        val labels = tabs.mapIndexed { index, tab ->
            (index + 1).toString() + ". " + (tab.title?.take(48)?.ifBlank { "New tab" } ?: "New tab")
        }.toMutableList()
        labels.add("+  New tab")
        AlertDialog.Builder(this).setTitle("NEXUS TABS")
            .setItems(labels.toTypedArray()) { _, index ->
                if (index == tabs.size) createTab(null) else switchTab(index)
            }
            .setNeutralButton("Close current tab") { _, _ -> closeCurrentTab() }
            .setNegativeButton("Done", null).show()
    }

    private fun closeCurrentTab() {
        if (tabs.size <= 1) { web.loadUrl(HOME_URL); return }
        val index = tabs.indexOf(web)
        web.stopLoading()
        web.loadUrl("about:blank")
        web.destroy()
        tabs.remove(web)
        switchTab((index - 1).coerceAtLeast(0))
    }

    private fun showBookmarks() = showSavedLinks("BOOKMARKS", "bookmarks")
    private fun showHistory() = showSavedLinks("HISTORY", "history")

    private fun showSavedLinks(title: String, key: String) {
        val links = prefs.getStringSet(key, emptySet()).orEmpty().toList().reversed()
        if (links.isEmpty()) { note.text = "No " + title + " entries yet."; return }
        AlertDialog.Builder(this).setTitle(title).setItems(links.toTypedArray()) { _, index ->
            address.setText(links[index])
            loadAddress()
        }.setNegativeButton("Close", null).show()
    }

    private fun addBookmark() {
        val url = web.url
        if (url.isNullOrBlank()) { note.text = "Open a page before bookmarking it."; return }
        val saved = prefs.getStringSet("bookmarks", emptySet()).orEmpty().toMutableSet()
        saved.remove(url)
        saved.add(url)
        prefs.edit().putStringSet("bookmarks", saved).apply()
        note.text = "Bookmark saved."
    }

    private fun rememberHistory(url: String) {
        if (!url.startsWith("http")) return
        val saved = prefs.getStringSet("history", emptySet()).orEmpty().toMutableSet()
        saved.remove(url)
        saved.add(url)
        while (saved.size > 100) saved.remove(saved.first())
        prefs.edit().putStringSet("history", saved).apply()
    }

    private fun toggleImages() {
        imagesEnabled = !imagesEnabled
        prefs.edit().putBoolean("images_enabled", imagesEnabled).apply()
        tabs.forEach { it.settings.loadsImagesAutomatically = imagesEnabled }
        note.text = if (imagesEnabled) "Page images enabled." else "Page images disabled to reduce browser data use."
    }

    private fun toggleShield() {
        adBlockingEnabled = !adBlockingEnabled
        prefs.edit().putBoolean("ad_blocking_enabled", adBlockingEnabled).apply()
        note.text = if (adBlockingEnabled) "PAWNY Shield enabled. Filtering is best-effort, not system-wide." else "PAWNY Shield paused. Safe Browsing remains enabled."
    }

    private fun toggleDesktopMode() {
        desktopMode = !desktopMode
        tabs.forEach { tab ->
            tab.settings.userAgentString = if (desktopMode) {
                tab.settings.userAgentString.replace(" Mobile", "").replace(" Android", " X11; Linux x86_64")
            } else null
            tab.settings.useWideViewPort = desktopMode
            tab.settings.loadWithOverviewMode = desktopMode
            tab.reload()
        }
        note.text = if (desktopMode) "Desktop site requested." else "Mobile site requested."
    }

    private fun downloadCurrentMedia() {
        if (::floatingAssistant.isInitialized) floatingAssistant.refreshPage(true)
        else note.text = "Download assistant is still starting. Try again in a moment."
    }

    private fun shareCurrentPage() {
        val url = web.url ?: return
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, url) }
        startActivity(Intent.createChooser(send, "Share page"))
    }

    private fun clearBrowsingData() {
        AlertDialog.Builder(this)
            .setTitle("CLEAR BROWSING DATA")
            .setMessage("Clear page cache, cookies, form data and browsing history? Bookmarks, downloads and offline pages will remain.")
            .setPositiveButton("Clear data") { _, _ ->
                tabs.forEach { tab ->
                    tab.clearCache(true)
                    tab.clearHistory()
                    tab.clearFormData()
                }
                android.webkit.CookieManager.getInstance().removeAllCookies { }
                android.webkit.CookieManager.getInstance().flush()
                android.webkit.WebStorage.getInstance().deleteAllData()
                prefs.edit().remove("history").apply()
                note.text = "Browsing data cleared. Bookmarks, downloads and offline pages were kept."
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun loadAddress() {
        val raw = address.text.toString().trim()
        if (raw.isBlank()) return
        val url = when {
            raw.startsWith("https://", true) || raw.startsWith("http://", true) -> raw
            raw.contains(' ') || !raw.contains('.') -> "https://www.google.com/search?q=" + Uri.encode(raw)
            else -> "https://" + raw
        }
        web.loadUrl(url)
        address.clearFocus()
    }

    private fun allowCurrentSite() {
        val host = runCatching { Uri.parse(web.url).host?.lowercase(Locale.US) }.getOrNull()
        if (host.isNullOrBlank()) { note.text = "Open a website first before trusting it."; return }
        val trusted = prefs.getStringSet("trusted_sites", emptySet()).orEmpty().toMutableSet()
        trusted.add(host)
        prefs.edit().putStringSet("trusted_sites", trusted).apply()
        note.text = "PAWNY Shield will skip filtering for " + host + ". Safe Browsing remains enabled."
    }

    private fun saveOfflineCopy() {
        if (web.url == null) { note.text = "Open a page first."; return }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(offlineVaultDir, "page_" + stamp + ".mht")
        web.saveWebArchive(file.absolutePath, false) { path ->
            runOnUiThread {
                if (path == null) {
                    note.text = "This page could not be archived. Wait for loading to finish, then retry."
                } else {
                    val saved = File(path)
                    if (!saved.isFile || !NexusCachePolicy.isUsableArchive(saved.length())) {
                        saved.delete()
                        note.text = "Empty offline archive discarded. Retry after the page loads."
                    } else if (saved.length() > MAX_CACHE_BYTES) {
                        saved.delete()
                        note.text = "Page exceeds the 50 MiB offline-cache limit."
                    } else {
                        enforceCacheLimits(saved)
                        note.text = "Saved offline copy • " + saved.name + " • " + formatBytes(saved.length())
                    }
                }
            }
        }
    }

    private fun showSavedPages() {
        val files = offlineVaultDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mht", true) && it.length() > 0L }
            ?.sortedByDescending { it.lastModified() }.orEmpty()
        if (files.isEmpty()) { note.text = "No offline pages saved yet."; return }
        AlertDialog.Builder(this).setTitle("NEXUS OFFLINE VAULT")
            .setItems(files.map { it.name }.toTypedArray()) { _, index ->
                val target = runCatching { files[index].canonicalFile }.getOrNull()
                val vault = runCatching { offlineVaultDir.canonicalFile }.getOrNull()
                if (target != null && vault != null && target.parentFile == vault) {
                    web.settings.allowFileAccess = true
                    web.loadUrl(Uri.fromFile(target).toString())
                } else note.text = "Offline file path failed validation."
            }
            .setNeutralButton("Clear saved pages") { _, _ ->
                files.forEach { it.delete() }
                note.text = "Saved offline pages cleared."
            }.setNegativeButton("Close", null).show()
    }

    private fun enqueueDownload(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        val uri = runCatching { Uri.parse(url) }.getOrNull()
        if (uri == null || uri.scheme != "https" || uri.host.isNullOrBlank()) {
            note.text = "For safety, Nexus downloads only HTTPS links."
            return
        }
        runCatching {
            val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
            val duplicate = downloadsPrefs.all.keys.filter { it.startsWith("url_") }.any { key ->
                if (downloadsPrefs.getString(key, null) != url) false else {
                    val id = key.removePrefix("url_").toLongOrNull() ?: return@any false
                    var active = false
                    runCatching {
                        manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                            if (cursor.moveToFirst()) {
                                val state = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                                active = state == DownloadManager.STATUS_PENDING || state == DownloadManager.STATUS_RUNNING || state == DownloadManager.STATUS_PAUSED
                            }
                        }
                    }
                    active
                }
            }
            if (duplicate) { note.text = "This file is already queued or downloading in Nexus."; return }
            val guessed = NexusDownloadStoragePolicy.filenameFor(url, contentDisposition, mimeType)
                .replace(Regex("[^A-Za-z0-9._ -]"), "_").take(120).ifBlank { "download" }
            val filename = System.currentTimeMillis().toString() + "_" + guessed
            val mediaDirectory = NexusDownloadStoragePolicy.directoryFor(url, filename, mimeType)
            val publicRelativePath = "PAWNY X NETWORK/$filename"
            val request = DownloadManager.Request(uri)
                .setTitle(guessed)
                .setDescription("PAWNY X NETWORK • Nexus download")
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setVisibleInDownloadsUi(true)
                .setAllowedOverMetered(true)
                .setAllowedOverRoaming(false)
                .apply {
                    if (!mimeType.isNullOrBlank()) setMimeType(mimeType)
                    // Android 10+ scoped storage supports public media collections without
                    // broad storage permission. Older Android versions stay app-specific so
                    // downloads never fail because an unrequested legacy storage permission is absent.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        setDestinationInExternalPublicDir(mediaDirectory, publicRelativePath)
                    } else {
                        setDestinationInExternalFilesDir(this@NexusBrowserActivity, Environment.DIRECTORY_DOWNLOADS, filename)
                    }
                }
            if (!userAgent.isNullOrBlank()) request.addRequestHeader("User-Agent", userAgent)
            request.addRequestHeader("Referer", web.url ?: url)
            val cookie = runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            if (!cookie.isNullOrBlank()) request.addRequestHeader("Cookie", cookie)
            val id = manager.enqueue(request)
            downloadsPrefs.edit().putString("url_" + id, url).putString("name_" + id, filename)
                .putString("agent_" + id, userAgent.orEmpty()).apply()
            note.text = "Download queued • " + filename + "\nSaving to " + mediaDirectory + "/PAWNY X NETWORK. Android will index completed media for your apps."
        }.onFailure { note.text = "Could not start download: " + (it.message ?: it.javaClass.simpleName) }
    }

    private data class DownloadRow(val id: Long, val url: String, val name: String, val agent: String, val status: Int, val summary: String)

    private fun showDownloads() {
        val manager = getSystemService(DOWNLOAD_SERVICE) as DownloadManager
        val ids = downloadsPrefs.all.keys.filter { it.startsWith("url_") }
            .mapNotNull { it.removePrefix("url_").toLongOrNull() }.sortedDescending()
        if (ids.isEmpty()) { note.text = "No Nexus downloads have been started."; return }
        val rows = ids.mapNotNull { id ->
            val url = downloadsPrefs.getString("url_" + id, null) ?: return@mapNotNull null
            val name = downloadsPrefs.getString("name_" + id, "Download") ?: "Download"
            val agent = downloadsPrefs.getString("agent_" + id, "") ?: ""
            var status = -1
            var summary = "Status unavailable"
            runCatching {
                manager.query(DownloadManager.Query().setFilterById(id)).use { cursor ->
                    if (cursor.moveToFirst()) {
                        status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        val got = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        val total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                        summary = when (status) {
                            DownloadManager.STATUS_PENDING -> "Queued"
                            DownloadManager.STATUS_RUNNING -> if (total > 0L) "Downloading • " + (got * 100 / total).coerceIn(0L, 100L) + "%" else "Downloading • " + formatBytes(got)
                            DownloadManager.STATUS_PAUSED -> "Paused • waiting for network"
                            DownloadManager.STATUS_SUCCESSFUL -> "Complete • " + formatBytes(got)
                            DownloadManager.STATUS_FAILED -> "Failed • code " + cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON))
                            else -> "Status unavailable"
                        }
                    }
                }
            }
            DownloadRow(id, url, name, agent, status, summary)
        }
        if (rows.isEmpty()) { note.text = "No tracked Nexus downloads remain in Android Download Manager."; return }
        AlertDialog.Builder(this).setTitle("NEXUS DOWNLOADS")
            .setItems(rows.map { it.name + "\n" + it.summary }.toTypedArray()) { _, index ->
                val row = rows[index]
                when (row.status) {
                    DownloadManager.STATUS_FAILED -> AlertDialog.Builder(this)
                        .setTitle("Retry download?")
                        .setMessage("Retry the original public HTTPS file request?")
                        .setPositiveButton("Retry") { _, _ -> enqueueDownload(row.url, row.agent, null, null) }
                        .setNegativeButton("Cancel", null).show()
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val uri = manager.getUriForDownloadedFile(row.id)
                        if (uri != null) {
                            val readable = runCatching {
                                contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
                            }.getOrDefault(false)
                            if (readable) {
                                val mime = contentResolver.getType(uri)
                                    ?: android.webkit.MimeTypeMap.getSingleton()
                                        .getMimeTypeFromExtension(row.name.substringAfterLast('.', "").lowercase(Locale.US))
                                    ?: "*/*"
                                runCatching {
                                    startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                }.onFailure { note.text = "The file exists in Downloads, but Android has no app available to open it. You can still share it from Downloads." }
                            } else {
                                note.text = "Android reported this download as complete, but its file is missing or unreadable. Remove the broken entry and download it again."
                            }
                        } else note.text = "The completed download no longer has a valid file URI. Download it again."
                    }
                    DownloadManager.STATUS_PENDING, DownloadManager.STATUS_RUNNING, DownloadManager.STATUS_PAUSED ->
                        AlertDialog.Builder(this).setTitle("Cancel download?")
                            .setMessage(row.name + "\n" + row.summary)
                            .setPositiveButton("Cancel download") { _, _ ->
                                runCatching { manager.remove(row.id) }
                                downloadsPrefs.edit().remove("url_" + row.id).remove("name_" + row.id).remove("agent_" + row.id).apply()
                                note.text = "Download cancelled."
                            }.setNegativeButton("Keep downloading", null).show()
                    else -> note.text = row.name + ": " + row.summary
                }
            }
            .setNeutralButton("Clear finished history") { _, _ ->
                rows.filter { it.status == DownloadManager.STATUS_SUCCESSFUL || it.status == DownloadManager.STATUS_FAILED }.forEach { row ->
                    if (row.status == DownloadManager.STATUS_FAILED) runCatching { manager.remove(row.id) }
                    downloadsPrefs.edit().remove("url_" + row.id).remove("name_" + row.id).remove("agent_" + row.id).apply()
                }
                note.text = "Finished and failed download history cleared. Active downloads were left untouched."
            }.setNegativeButton("Close", null).show()
    }

    private fun applyAutopilotCachePolicy() {
        if (tabs.isEmpty() || !::connectivity.isInitialized) return
        val network = connectivity.activeNetwork
        val caps = network?.let(connectivity::getNetworkCapabilities)
        val metered = runCatching { connectivity.isActiveNetworkMetered }.getOrDefault(true)
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val downstream = caps?.linkDownstreamBandwidthKbps
        val cacheFirst = NexusCachePolicy.shouldUseCacheFirst(metered, validated, downstream)
        val autoOptimizer = prefs.getBoolean("auto_optimizer", false)
        if (autoOptimizer) {
            imagesEnabled = NetworkOptimizer.shouldLoadImages(metered, validated, downstream, null)
            tabs.forEach { tab -> tab.settings.loadsImagesAutomatically = imagesEnabled }
        }
        tabs.forEach { tab ->
            tab.settings.cacheMode = if (cacheFirst) android.webkit.WebSettings.LOAD_CACHE_ELSE_NETWORK
            else android.webkit.WebSettings.LOAD_DEFAULT
        }
        note.text = if (cacheFirst) "AUTOPILOT • CACHE-FIRST • metered, unvalidated or estimated slow link (" + (downstream ?: 0) + " Kbps)." +
            if (autoOptimizer) " Images: " + if (imagesEnabled) "on." else "off to save data." else ""
        else "AUTOPILOT • BALANCED • validated unmetered link (" + (downstream ?: 0) + " Kbps)." +
            if (autoOptimizer) " Images: " + if (imagesEnabled) "on." else "off." else ""
    }

    private fun showCacheStats() {
        val files = offlineVaultDir.listFiles()?.filter { it.isFile && it.extension.equals("mht", true) }.orEmpty()
        val bytes = files.sumOf { it.length() }
        note.text = "NEXUS CACHE\n" + files.size + " / " + MAX_CACHE_FILES + " pages\n" +
            formatBytes(bytes) + " / " + formatBytes(MAX_CACHE_BYTES) + " used."
    }

    private fun recoverCache() {
        val files = offlineVaultDir.listFiles()?.filter { it.isFile && it.extension.equals("mht", true) }.orEmpty()
        val empty = files.filter { it.length() <= 0L }
        empty.forEach { it.delete() }
        enforceCacheLimits()
        val remaining = offlineVaultDir.listFiles()?.count { it.isFile && it.extension.equals("mht", true) } ?: 0
        note.text = "CACHE RECOVERY • removed " + empty.size + " empty archives; " + remaining + " page(s) remain."
    }

    private fun enforceCacheLimits(protected: File? = null) {
        val files = offlineVaultDir.listFiles()?.filter { it.isFile && it.extension.equals("mht", true) } ?: return
        val entries = files.map { NexusCacheEntry(it.absolutePath, it.length(), it.lastModified()) }
        NexusCachePolicy.oldestFirstEvictions(entries, MAX_CACHE_FILES, MAX_CACHE_BYTES, protected?.absolutePath)
            .forEach { File(it).delete() }
    }

    private fun formatBytes(value: Long): String = when {
        value < 1024L -> value.toString() + " B"
        value < 1024L * 1024L -> "%.1f KiB".format(Locale.US, value / 1024.0)
        else -> "%.1f MiB".format(Locale.US, value / (1024.0 * 1024.0))
    }

    private fun glassSurface() = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
        if (isLight) intArrayOf(0xE8FFFFFF.toInt(), 0xD9F8F4FF.toInt())
        else intArrayOf(0xE03F2B5D.toInt(), 0xCC1B1230.toInt(), 0xE03A235B.toInt())
    ).apply {
        cornerRadius = dp(19).toFloat()
        setStroke(dp(1), if (isLight) 0x665E477F.toInt() else 0x667E5BB5)
    }

    private fun action(label: String, click: () -> Unit) = Button(this).apply {
        text = label
        textSize = if (label.length > 8) 9f else 12f
        isAllCaps = false
        setTextColor(primaryTextColor)
        background = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            if (isLight) intArrayOf(0x99F4F0FC.toInt(), 0x80E5DDF5.toInt())
            else intArrayOf(0xA08058CE.toInt(), 0x803D285F.toInt())
        ).apply {
            cornerRadius = dp(12).toFloat()
            setStroke(dp(1), if (isLight) 0x553F4B65 else 0x665F6688)
        }
        stateListAnimator = null
        setOnClickListener { click() }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun hideFullScreenView() {
        val shown = fullScreenView ?: return
        (shown.parent as? android.view.ViewGroup)?.removeView(shown)
        fullScreenView = null
        fullScreenCallback?.onCustomViewHidden()
        fullScreenCallback = null
        if (::browserRoot.isInitialized) browserRoot.visibility = View.VISIBLE
        window.decorView.systemUiVisibility = savedSystemUiVisibility
    }

    @Deprecated("Deprecated in Android 13; kept for API 26 compatibility")
    override fun onBackPressed() {
        if (fullScreenView != null) {
            hideFullScreenView()
        } else if (::web.isInitialized && web.canGoBack()) web.goBack()
        else if (tabs.size > 1) closeCurrentTab()
        else super.onBackPressed()
    }

    override fun onPause() {
        tabs.forEach { runCatching { it.onPause(); it.pauseTimers() } }
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        tabs.forEach { runCatching { it.onResume(); it.resumeTimers() } }
        if (::web.isInitialized) runCatching { CookieManager.getInstance().setAcceptThirdPartyCookies(web, true) }
    }

    override fun onDestroy() {
        networkCallback?.let { callback -> runCatching { connectivity.unregisterNetworkCallback(callback) } }
        networkCallback = null
        tabs.toList().forEach { tab -> runCatching { tab.stopLoading(); tab.loadUrl("about:blank"); tab.destroy() } }
        tabs.clear()
        super.onDestroy()
    }
}