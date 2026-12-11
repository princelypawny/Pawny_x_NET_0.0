package com.pawny.network

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale

/**
 * In-browser floating assistant. It only offers URLs exposed by the current document;
 * it does not decrypt, bypass DRM, or fetch private platform APIs.
 */
class NexusFloatingDownloadAssistant(
    private val activity: Activity,
    private val host: FrameLayout,
    private val onDownload: (String) -> Unit
) {
    private data class Item(val url: String, val label: String, val kind: String)
    private var page: WebView? = null
    private val chip = Button(activity).apply {
        text = "↓"
        textSize = 21f
        typeface = Typeface.DEFAULT_BOLD
        isAllCaps = false
        setTextColor(Color.WHITE)
        background = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(0xFF8C5BEE.toInt(), 0xFF3BCEC4.toInt())
        ).apply {
            cornerRadius = dp(28).toFloat()
            setStroke(dp(1), 0xAAFFFFFF.toInt())
        }
        elevation = dp(9).toFloat()
        contentDescription = "Scan this page for downloadable media"
        setOnClickListener { refreshPage(true) }
    }
    private var items: List<Item> = emptyList()
    private var dragging = false
    private var downX = 0f
    private var downY = 0f
    private var startX = 0f
    private var startY = 0f

    init {
        val params = FrameLayout.LayoutParams(dp(52), dp(52), Gravity.END or Gravity.CENTER_VERTICAL).apply {
            rightMargin = dp(5)
        }
        host.addView(chip, params)
        chip.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragging = false
                    downX = event.rawX
                    downY = event.rawY
                    startX = view.translationX
                    startY = view.translationY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (kotlin.math.abs(dx) > dp(5) || kotlin.math.abs(dy) > dp(5)) dragging = true
                    if (dragging) {
                        val maxX = (host.width - view.width - dp(5)).coerceAtLeast(0).toFloat()
                        val maxY = (host.height - view.height).coerceAtLeast(0).toFloat()
                        view.translationX = (startX + dx).coerceIn(-maxX, 0f)
                        view.translationY = (startY + dy).coerceIn(-maxY / 2f, maxY / 2f)
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        val maxX = (host.width - view.width - dp(5)).coerceAtLeast(0).toFloat()
                        view.animate().translationX(if (kotlin.math.abs(view.translationX) > maxX / 2f) -maxX else 0f).setDuration(140L).start()
                    } else view.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    fun attach(webView: WebView) {
        page = webView
        if (chip.parent == null) {
            val params = FrameLayout.LayoutParams(dp(52), dp(52), Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = dp(5) }
            host.addView(chip, params)
        }
        chip.bringToFront()
    }

    /** Refresh the page inventory; optionally open the picker once the scan returns. */
    fun refreshPage(showPicker: Boolean) {
        val current = page ?: return
        if (current.url.isNullOrBlank() || current.url == "about:blank") {
            if (showPicker) status("Open a website first.")
            return
        }
        chip.text = "…"
        current.evaluateJavascript(SCAN_SCRIPT) { encoded ->
            val raw = runCatching { JSONTokener(encoded).nextValue() as? String }.getOrNull()
            val found = runCatching {
                val array = JSONArray(raw ?: "[]")
                (0 until array.length()).mapNotNull { index ->
                    val obj = array.optJSONObject(index) ?: return@mapNotNull null
                    val url = obj.optString("url").trim()
                    if (!url.startsWith("https://", true) && !url.startsWith("http://", true)) return@mapNotNull null
                    val uri = android.net.Uri.parse(url)
                    if (uri.host.isNullOrBlank()) return@mapNotNull null
                    Item(url, obj.optString("label").ifBlank { uri.lastPathSegment ?: uri.host.orEmpty() }, obj.optString("kind", "FILE"))
                }.distinctBy { it.url }.take(100)
            }.getOrDefault(emptyList())
            items = found
            chip.text = if (found.isEmpty()) "↓" else "↓\n${found.size}"
            if (showPicker) showItems()
        }
    }

    private fun showItems() {
        if (items.isEmpty()) {
            status("No direct downloadable media was exposed by this page. Try a direct file link or the site's own download control.")
            return
        }
        val labels = items.mapIndexed { index, item ->
            "${index + 1}. [${item.kind}] ${item.label.take(64)}\n${android.net.Uri.parse(item.url).host}"
        }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle("NEXUS • PAGE DOWNLOADS (${items.size})")
            .setItems(labels) { _, which -> items.getOrNull(which)?.let { onDownload(it.url) } }
            .setNeutralButton("Download all") { _, _ -> items.forEach { onDownload(it.url) } }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun status(message: String) {
        val text = TextView(activity).apply {
            this.text = message
            textSize = 14f
            setTextColor(Color.WHITE)
            setPadding(dp(22), dp(18), dp(22), dp(18))
            setBackgroundColor(0xEE211B35.toInt())
        }
        AlertDialog.Builder(activity).setTitle("NEXUS DOWNLOAD ASSISTANT")
            .setView(text).setPositiveButton("OK", null).show()
    }

    private fun dp(value: Int): Int = (value * activity.resources.displayMetrics.density).toInt()

    companion object {
        // Collect visible anchors, HTML media elements, poster images, download attributes,
        // and common OpenGraph/Twitter media declarations. Blob and segmented manifests
        // are intentionally excluded because they are not standalone downloadable files.
        private val SCAN_SCRIPT = """
            (function() {
              const out = new Map();
              const add = (raw, label, kind) => {
                try {
                  if (!raw) return;
                  const u = new URL(raw, document.baseURI);
                  if (!['http:', 'https:'].includes(u.protocol)) return;
                  if (/^(blob:|data:)/i.test(raw) || /\.m3u8?(?:$|[?#])|\.mpd(?:$|[?#])/i.test(u.href)) return;
                  if (u.origin === location.origin && u.pathname.startsWith('/')) {}
                  const key = u.href;
                  if (!out.has(key)) out.set(key, {url:key, label:(label || u.pathname.split('/').pop() || u.hostname), kind});
                } catch (_) {}
              };
              document.querySelectorAll('a[href], area[href]').forEach(a => {
                const href = a.href || '';
                const downloadName = a.getAttribute('download') || '';
                const name = downloadName || a.innerText || a.getAttribute('aria-label') || '';
                const fileLike = /\\.(?:mp4|m4v|mov|webm|mkv|avi|mp3|m4a|aac|wav|flac|ogg|opus|jpg|jpeg|png|gif|webp|avif|svg|pdf|doc|docx|xls|xlsx|ppt|pptx|zip|rar|7z|apk|txt|csv|epub|iso)(?:$|[?#])/i.test(href);
                if (downloadName || fileLike) add(href, name, 'FILE');
              });
              document.querySelectorAll('video, audio').forEach(el => {
                add(el.currentSrc || el.src, el.getAttribute('title') || (el.tagName === 'VIDEO' ? 'Video' : 'Audio'), el.tagName);
                if (el.poster) add(el.poster, 'Video poster', 'IMAGE');
                el.querySelectorAll('source[src]').forEach(s => add(s.src, s.type || 'Media source', 'MEDIA'));
              });
              document.querySelectorAll('img[src], img[srcset], picture source[srcset]').forEach(el => {
                add(el.currentSrc || el.src || (el.srcset || '').split(',')[0]?.trim().split(' ')[0], el.alt || 'Image', 'IMAGE');
              });
              document.querySelectorAll('meta[property="og:video"], meta[property="og:audio"], meta[property="og:image"], meta[name="twitter:image"], meta[name="twitter:player:stream"]').forEach(m => add(m.content, m.getAttribute('property') || m.name || 'Page media', 'META'));
              document.querySelectorAll('link[rel="download"][href]').forEach(l => add(l.href, l.title || 'Download', 'FILE'));
              return JSON.stringify(Array.from(out.values()).slice(0, 100));
            })();
        """.trimIndent()
    }
}
