package com.pawny.network

import android.app.Activity
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.VideoView
import android.content.Intent
import android.graphics.Color
import java.util.Locale

/**
 * Local media hub. Uses Android's document picker so the user controls which files
 * PAWNY can access; playback is local and does not imply DRM or streaming support.
 */
class PawnyMediaHubActivity : Activity() {
    private val queue = mutableListOf<Pair<Uri, String>>()
    private var index = -1
    private var audio: MediaPlayer? = null
    private lateinit var status: TextView
    private lateinit var video: VideoView
    private lateinit var queueText: TextView
    private val pickMedia = 8401

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(9, 6, 16)
        window.navigationBarColor = Color.rgb(9, 6, 16)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(20))
            setBackgroundColor(Color.rgb(9, 6, 16))
        }
        root.addView(label("PAWNY  /  MEDIA HUB", 22f, true))
        root.addView(label("YOUR DEVICE • LOCAL MUSIC & VIDEO", 10f, false))
        video = VideoView(this).apply { setBackgroundColor(Color.BLACK) }
        root.addView(video, LinearLayout.LayoutParams(-1, dp(220)).apply { topMargin = dp(14) })
        status = label("Choose local audio or video to start your library queue.", 12f, false)
        root.addView(status)
        root.addView(action("ADD MEDIA TO QUEUE") { chooseMedia() })
        val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        controls.addView(action("PREVIOUS") { playAt((index - 1).coerceAtLeast(0)) }, LinearLayout.LayoutParams(0, dp(44), 1f))
        controls.addView(action("PLAY / PAUSE") { togglePlayback() }, LinearLayout.LayoutParams(0, dp(44), 1f))
        controls.addView(action("NEXT") { playAt((index + 1).coerceAtMost(queue.lastIndex)) }, LinearLayout.LayoutParams(0, dp(44), 1f))
        root.addView(controls)
        root.addView(label("PLAY QUEUE", 13f, true))
        queueText = label("Queue is empty.", 11f, false)
        root.addView(queueText)
        root.addView(label("Local playback uses files you select. Background playback and picture-in-picture are not enabled in this player yet; online sources remain subject to site access and DRM restrictions.", 10f, false))
        setContentView(android.widget.ScrollView(this).apply { addView(root) })
    }

    private fun chooseMedia() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("audio/*", "video/*"))
            putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, pickMedia)
    }

    @Deprecated("Picker result compatibility for Android 8+")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickMedia || resultCode != RESULT_OK || data == null) return
        val selected = mutableListOf<Uri>()
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) selected.add(clip.getItemAt(i).uri) }
        data.data?.let { if (selected.isEmpty()) selected.add(it) }
        selected.forEach { uri ->
            runCatching { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val name = runCatching {
                contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                }
            }.getOrNull() ?: uri.lastPathSegment ?: "Media item"
            if (queue.none { it.first == uri }) queue.add(uri to name)
        }
        refreshQueue()
        if (index < 0 && queue.isNotEmpty()) playAt(0)
    }

    private fun playAt(position: Int) {
        if (position !in queue.indices) return
        stopAudio()
        index = position
        val (uri, name) = queue[index]
        val mime = contentResolver.getType(uri).orEmpty().lowercase(Locale.US)
        val isVideo = mime.startsWith("video/") || name.substringAfterLast('.', "").lowercase(Locale.US) in setOf("mp4", "mkv", "webm", "mov", "3gp")
        if (isVideo) {
            video.visibility = View.VISIBLE
            video.setVideoURI(uri)
            video.setOnPreparedListener { player -> player.isLooping = false; player.start() }
            video.setOnCompletionListener { if (index < queue.lastIndex) playAt(index + 1) }
            status.text = "VIDEO • $name"
        } else {
            video.stopPlayback()
            video.visibility = View.GONE
            runCatching {
                audio = MediaPlayer().apply {
                    setDataSource(this@PawnyMediaHubActivity, uri)
                    setOnPreparedListener { it.start(); status.text = "PLAYING AUDIO • $name" }
                    setOnCompletionListener { if (index < queue.lastIndex) playAt(index + 1) }
                    prepareAsync()
                }
            }.onFailure { status.text = "Unable to play $name: ${it.message}" }
        }
        refreshQueue()
    }

    private fun togglePlayback() {
        if (index < 0) { chooseMedia(); return }
        if (video.visibility == View.VISIBLE) {
            if (video.isPlaying) video.pause() else video.start()
        } else {
            audio?.let { if (it.isPlaying) it.pause() else it.start() }
        }
    }

    private fun stopAudio() { runCatching { audio?.stop() }; runCatching { audio?.release() }; audio = null }
    private fun refreshQueue() {
        queueText.text = if (queue.isEmpty()) "Queue is empty." else queue.mapIndexed { i, item ->
            (if (i == index) "▶ " else "${i + 1}. ") + item.second
        }.joinToString("\n")
    }
    override fun onDestroy() {
        stopAudio()
        runCatching { video.stopPlayback() }
        super.onDestroy()
    }
    private fun label(value: String, size: Float, strong: Boolean) = TextView(this).apply {
        text = value; textSize = size; setTextColor(if (strong) Color.WHITE else 0xFFBFC5CE.toInt())
        setPadding(dp(3), dp(7), dp(3), dp(7))
        if (strong) setTypeface(typeface, android.graphics.Typeface.BOLD)
    }
    private fun action(value: String, click: () -> Unit) = Button(this).apply {
        text = value; textSize = 10f; setTextColor(Color.WHITE); isAllCaps = false
        background = android.graphics.drawable.GradientDrawable().apply {
            cornerRadius = dp(13).toFloat(); setColor(0x302A2D35); setStroke(dp(1), 0x88FFFFFF.toInt())
        }
        setOnClickListener { click() }
    }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
