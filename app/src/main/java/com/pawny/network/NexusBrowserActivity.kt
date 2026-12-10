package com.pawny.network

import android.app.Activity
import android.os.Bundle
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
    private val ink = Color.rgb(8, 7, 19)
    private val violet = Color.rgb(157, 112, 255)
    private val offlineVaultDir by lazy { File(filesDir, "nexus_cache").apply { mkdirs() } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = ink
        window.navigationBarColor = ink
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 14, 14, 14)
            setBackgroundColor(ink)
        }
        root.addView(TextView(this).apply {
            text = "PAWNY • SMART BROWSE"
            textSize = 19f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(4, 6, 4, 12)
        })
        address = EditText(this).apply {
            hint = "Search or enter a website"
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(0xFFAAA2C5.toInt())
            setBackgroundColor(0xFF211A35.toInt())
            setPadding(12, 8, 12, 8)
        }
        root.addView(address)
        val actions = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        actions.addView(action("GO") { loadAddress() })
        actions.addView(action("SAVE OFFLINE") { saveOfflineCopy() })
        actions.addView(action("SAVED") { showSavedPages() })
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
            settings.loadsImagesAutomatically = true
            settings.cacheMode = android.webkit.WebSettings.LOAD_DEFAULT
            webViewClient = WebViewClient()
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        address.setText("https://")
    }

    private fun action(label: String, click: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        setTextColor(Color.WHITE)
        setBackgroundColor(0xFF38265E.toInt())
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
                note.text = if (path != null) "Saved offline copy: ${File(path).name}" else "This page could not be archived."
            }
        }
    }

    private fun showSavedPages() {
        val files = offlineVaultDir.listFiles()
            ?.filter { it.isFile && it.extension.equals("mht", ignoreCase = true) }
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

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }
}