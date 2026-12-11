package com.pawny.network

import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.webkit.WebView
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.util.Locale
import java.net.HttpURLConnection
import java.net.URL

/**
 * In-browser floating assistant. It only offers URLs exposed by the current document;
 * it does not decrypt, bypass DRM, or fetch private platform APIs.
 */
class NexusFloatingDownloadAssistant(
    private val activity: Activity,
    private val host: FrameLayout,
    private val onDownload: (String) -> Unit
) {
    private data class Item(val url: String, val label: String, val kind: String, val preview: String?)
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
                    val rawKind = obj.optString("kind", "FILE").uppercase(Locale.ROOT)
                    val kind = when {
                        rawKind.startsWith("VIDEO") || rawKind in setOf("MP4", "WEBM", "QUICKTIME", "VIDEO/MP4", "VIDEO/WEBM") -> "VIDEO"
                        rawKind.startsWith("AUDIO") || rawKind in setOf("MP3", "MPEG", "AUDIO/MPEG", "AUDIO/MP4", "AUDIO/OGG", "AUDIO/WAV") -> "AUDIO"
                        rawKind == "FILE" -> "FILE"
                        else -> rawKind
                    }
                    if (kind == "IMAGE" || kind == "POSTER" || kind == "THUMBNAIL") return@mapNotNull null
                    if (kind !in setOf("VIDEO", "AUDIO", "FILE")) return@mapNotNull null
                    Item(url, obj.optString("label").ifBlank { uri.lastPathSegment ?: "Untitled media" }, kind, obj.optString("preview").takeIf { it.startsWith("https://", true) || it.startsWith("http://", true) })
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
        val scroll = ScrollView(activity)
        val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(6), dp(12), dp(6)) }
        list.addView(TextView(activity).apply {
            text = "${items.size} downloadable media item(s). Artwork is preview-only; protected or segmented streams are excluded."
            textSize = 11f; setTextColor(0xFFB9B1D0.toInt()); setPadding(dp(4), dp(5), dp(4), dp(10))
        })
        items.take(40).forEach { item ->
            val row = LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(6), dp(7), dp(6), dp(7))
                background = GradientDrawable().apply {
                    cornerRadius = dp(13).toFloat()
                    setColor(0xFF211B35.toInt())
                    setStroke(dp(1), 0x553FCEC9)
                }
            }
            val thumb = ImageView(activity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(0xFF35304A.toInt())
                contentDescription = "${item.kind} preview"
            }
            row.addView(thumb, LinearLayout.LayoutParams(dp(76), dp(58)).apply { rightMargin = dp(10) })
            val details = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            details.addView(TextView(activity).apply {
                text = item.label.take(90); textSize = 13f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            })
            details.addView(TextView(activity).apply {
                text = when (item.kind) {
                    "VIDEO" -> "VIDEO  •  Direct media link"
                    "AUDIO" -> "AUDIO  •  Direct media link"
                    else -> "FILE  •  Downloadable document"
                }
                textSize = 10f; setTextColor(0xFFB9B1D0.toInt()); maxLines = 2
            })
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
            row.setOnClickListener { onDownload(item.url) }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(7) })
            val thumbnailUrl = item.preview ?: if (item.kind.equals("IMAGE", true)) item.url else null
            if (!thumbnailUrl.isNullOrBlank()) loadThumbnail(thumbnailUrl, thumb)
        }
        scroll.addView(list)
        AlertDialog.Builder(activity).setTitle("NEXUS • DOWNLOADABLE MEDIA (${items.size})").setView(scroll)
            .setNeutralButton("Download all (${items.size})") { _, _ -> items.forEach { onDownload(it.url) } }
            .setNegativeButton("Close", null).show()
    }

    private fun loadThumbnail(rawUrl: String, target: ImageView) {
        Thread {
            val bitmap = runCatching {
                val connection = URL(rawUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 3500
                connection.readTimeout = 3500
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "PAWNY-NEXUS/2.9")
                connection.connect()
                val length = connection.contentLengthLong
                if (connection.responseCode !in 200..299 || length > 2L * 1024L * 1024L) {
                    connection.disconnect()
                    null
                } else {
                    val decoded = connection.inputStream.use { BitmapFactory.decodeStream(it) }
                    connection.disconnect()
                    decoded
                }
            }.getOrNull()
            if (bitmap != null) activity.runOnUiThread {
                if (!activity.isFinishing && target.isAttachedToWindow) target.setImageBitmap(bitmap)
            }
        }.apply { isDaemon = true; name = "pawny-media-thumbnail" }.start()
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
              const pageName = (document.title || location.hostname || 'Web media').trim().slice(0, 90);
              const textOf = el => ((el && (el.getAttribute('aria-label') || el.getAttribute('title') || el.innerText || el.textContent)) || '').replace(/\s+/g, ' ').trim().slice(0, 90);
              const add = (raw, label, kind, preview) => {
                try {
                  if (!raw) return;
                  const u = new URL(raw, document.baseURI);
                  if (!['http:', 'https:'].includes(u.protocol)) return;
                  if (/^(blob:|data:)/i.test(raw) || /\.m3u8?(?:$|[?#])|\.mpd(?:$|[?#])/i.test(u.href)) return;
                  if (!out.has(u.href)) out.set(u.href, {url:u.href, label:(label || u.pathname.split('/').pop() || pageName), kind, preview:preview || null});
                } catch (_) {}
              };
              document.querySelectorAll('a[href], area[href]').forEach((a, i) => {
                const href = a.href || '';
                const downloadName = a.getAttribute('download') || '';
                const parsed = (() => { try { return new URL(href, location.href); } catch (_) { return null; } })();
                const name = downloadName || textOf(a) || a.querySelector('img')?.alt || parsed?.pathname.split('/').pop() || pageName + ' • file ' + (i + 1);
                const ext = ((parsed?.pathname || '').split('.').pop() || '').toLowerCase();
                const video = /^(mp4|m4v|mov|webm|mkv|avi)$/.test(ext);
                const audio = /^(mp3|m4a|aac|wav|flac|ogg|opus)$/.test(ext);
                const image = /^(jpg|jpeg|png|gif|webp|avif|svg)$/.test(ext);
                const file = /^(pdf|doc|docx|xls|xlsx|ppt|pptx|zip|rar|7z|apk|txt|csv|epub|iso)$/.test(ext);
                if (image) return;
                if (video || audio || file || downloadName) add(href, name, video ? 'VIDEO' : audio ? 'AUDIO' : 'FILE', a.querySelector('img')?.currentSrc || null);
              });
              document.querySelectorAll('video, audio').forEach((el, i) => {
                const label = textOf(el) || textOf(el.closest('[aria-label], [title]')) || pageName + ' • ' + (el.tagName === 'VIDEO' ? 'Video ' : 'Audio ') + (i + 1);
                const poster = el.poster || null;
                add(el.currentSrc || el.src, label, el.tagName, poster);
                el.querySelectorAll('source[src]').forEach((source, j) => {
                  const mime = (source.type || '').toLowerCase();
                  const sourceKind = mime.startsWith('video/') ? 'VIDEO' : mime.startsWith('audio/') ? 'AUDIO' : '';
                  if (sourceKind) add(source.src, label + ' • source ' + (j + 1), sourceKind, poster);
                });
              });
              document.querySelectorAll('meta[property^="og:video"], meta[property^="og:audio"], meta[name="twitter:player:stream"]').forEach(m => {
                const key = (m.getAttribute('property') || m.name || '').toLowerCase();
                const kind = key.includes('video') || key.includes('player:stream') ? 'VIDEO' : key.includes('audio') ? 'AUDIO' : 'IMAGE';
                const poster = document.querySelector('meta[property="og:image"]')?.content || document.querySelector('meta[name="twitter:image"]')?.content || null;
                add(m.content, pageName + ' • ' + kind.toLowerCase(), kind, poster);
              });
              document.querySelectorAll('link[rel="download"][href]').forEach(l => add(l.href, textOf(l) || pageName + ' • download', 'FILE', null));
              return JSON.stringify(Array.from(out.values()).slice(0, 100));
            })();
        """.trimIndent()
    }
}
