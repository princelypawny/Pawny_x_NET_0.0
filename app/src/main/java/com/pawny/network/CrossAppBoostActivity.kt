package com.pawny.network

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.TrafficStats
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.util.concurrent.Executors

/** Cross-app traffic observation and Android settings shortcuts; no unsupported traffic shaping claims. */
class CrossAppBoostActivity : Activity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var apps: List<AppTraffic>
    private lateinit var picker: Spinner
    private lateinit var report: TextView
    private lateinit var selected: AppTraffic
    private val light get() = when (getSharedPreferences("pawny_appearance", MODE_PRIVATE).getString("theme", "dark")) {
        "light" -> true
        "system" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES
        else -> false
    }
    private val bg get() = if (light) Color.rgb(244,241,250) else Color.rgb(9,6,16)
    private val panel get() = if (light) Color.WHITE else Color.rgb(29,20,43)
    private val ink get() = if (light) Color.rgb(33,26,47) else Color.rgb(248,244,255)
    private val muted get() = if (light) Color.rgb(103,91,125) else Color.rgb(185,171,207)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18),dp(16),dp(18),dp(18))
            setBackgroundColor(Color.TRANSPARENT)
        }
        root.addView(text("PAWNY  /  CROSS-APP BOOST",21f,ink,true))
        root.addView(text("APP-AWARE NETWORK MONITOR",10f,muted,true).apply { setPadding(0,dp(4),0,dp(12)) })
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14),dp(14),dp(14),dp(14))
            background = surface()
        }
        card.addView(text("SELECT AN INSTALLED APP",13f,ink,true))
        picker = Spinner(this)
        card.addView(picker,LinearLayout.LayoutParams(-1,dp(50)).apply { topMargin=dp(8) })
        report = text("Loading app counters…",12f,muted,false).apply { setPadding(0,dp(10),0,dp(10)) }
        card.addView(report)
        card.addView(button("REFRESH PER-APP COUNTERS") { refresh() })
        card.addView(button("MEASURE SELECTED APP • 10 SECONDS") { sampleSelected() })
        card.addView(button("OPEN SELECTED APP") { launchSelected() })
        card.addView(button("APP DATA & BATTERY SETTINGS") { openAppSettings() })
        card.addView(button("ANDROID DATA SAVER SETTINGS") {
            runCatching { startActivity(Intent("android.settings.DATA_SAVER_SETTINGS")) }
                .onFailure { startActivity(Intent(Settings.ACTION_DATA_USAGE_SETTINGS)) }
        })
        card.addView(button("APP NETWORK PERMISSIONS") { openAppSettings() })
        root.addView(card)
        root.addView(text(
            "WHAT PAWNY CAN ACTUALLY DO\n• Read Android per-UID traffic counters where the device exposes them.\n• Compare an app's received/sent bytes since device boot and during a short sample.\n• Open the app's own Android battery, background-data and permission controls.\n• Keep Gaming DND and screen-awake controls in Gaming Mode.\n\nAndroid does not expose arbitrary bandwidth priority or signal amplification to ordinary apps. A third-party VPN may own Android's single VPN slot.",
            11f,muted,false
        ).apply { setPadding(dp(4),dp(14),dp(4),dp(8)) })
        val scene = android.widget.FrameLayout(this).apply {
            addView(PawnyBackdropView(this@CrossAppBoostActivity), android.widget.FrameLayout.LayoutParams(-1,-1))
            addView(ScrollView(this@CrossAppBoostActivity).apply { setBackgroundColor(Color.TRANSPARENT); addView(root) }, android.widget.FrameLayout.LayoutParams(-1,-1))
        }
        setContentView(scene)
        refresh()
    }

    private fun refresh() {
        report.text = "Reading Android per-app counters…"
        worker.execute {
            val result = runCatching { AppTrafficMonitor.visibleApps(this@CrossAppBoostActivity) }
            runOnUiThread {
                apps = result.getOrElse {
                    report.text = "App counters unavailable: ${it.message}"
                    emptyList()
                }
                if (apps.isEmpty()) return@runOnUiThread
                picker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, apps.map { it.label + "  ·  " + it.packageName })
                picker.setSelection(apps.indexOfFirst { it.packageName == selectedPackage }.coerceAtLeast(0))
                picker.onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                    override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
                    override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: android.view.View?, position: Int, id: Long) {
                        selected = apps[position]
                        showSelected()
                    }
                }
                selected = apps.first()
                showSelected()
            }
        }
    }

    private val selectedPackage: String? get() = if (::selected.isInitialized) selected.packageName else null

    private fun showSelected() {
        val app = selected
        val rx = app.receivedBytes?.let(AppTrafficMonitor::formatBytes) ?: "Unavailable"
        val tx = app.transmittedBytes?.let(AppTrafficMonitor::formatBytes) ?: "Unavailable"
        report.text = "APP: ${app.label}\nPACKAGE: ${app.packageName}\nUID: ${app.uid}\n\nRECEIVED SINCE BOOT: $rx\nSENT SINCE BOOT: $tx\n\nCounters may be unavailable on some OEM builds. These are Android UID counters, not carrier billing totals."
    }

    private fun sampleSelected() {
        if (!::selected.isInitialized) return
        val app = selected
        val rxStart = TrafficStats.getUidRxBytes(app.uid)
        val txStart = TrafficStats.getUidTxBytes(app.uid)
        if (rxStart < 0L || txStart < 0L) {
            report.text = "Android does not expose traffic counters for ${app.label} on this device."
            return
        }
        report.text = "MEASURING ${app.label} • 10 seconds…\nKeep this screen open while the selected app uses the network."
        Handler(Looper.getMainLooper()).postDelayed({
            if (isFinishing || isDestroyed || !::selected.isInitialized || selected.uid != app.uid) return@postDelayed
            val rxEnd = TrafficStats.getUidRxBytes(app.uid)
            val txEnd = TrafficStats.getUidTxBytes(app.uid)
            if (rxEnd < rxStart || txEnd < txStart) {
                report.text = "Counter reset or unavailable during sample. Repeat the measurement."
            } else {
                val rx = rxEnd - rxStart
                val tx = txEnd - txStart
                val total = rx + tx
                report.text = "10-SECOND APP SESSION • ${app.label}\n\nRECEIVED: ${AppTrafficMonitor.formatBytes(rx)}\nSENT: ${AppTrafficMonitor.formatBytes(tx)}\nTOTAL: ${AppTrafficMonitor.formatBytes(total)}\nAVERAGE OBSERVED RATE: ${"%.1f".format(total / 10.0 / 1024.0)} KiB/s\n\nThis is a per-UID counter delta during the sample, not a controlled throughput test or guaranteed app-only payload measurement."
            }
        }, 10_000L)
    }

    private fun launchSelected() {
        if (!::selected.isInitialized) return
        val intent = packageManager.getLaunchIntentForPackage(selected.packageName)
        if (intent == null) report.text = "This app does not expose a launcher activity."
        else runCatching { startActivity(intent) }.onFailure { report.text = "Unable to launch app: ${it.message}" }
    }

    private fun openAppSettings() {
        if (!::selected.isInitialized) return
        runCatching { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${selected.packageName}"))) }
            .onFailure { report.text = "Open Android Settings → Apps → ${selected.label}." }
    }

    private fun surface() = android.graphics.drawable.GradientDrawable(
        android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
        if (light) intArrayOf(0xE8FFFFFF.toInt(),0xD9F7F3FF.toInt())
        else intArrayOf(0xD43F2B5D.toInt(),0xC51B1230.toInt())
    ).apply { cornerRadius=dp(22).toFloat(); setStroke(dp(1),if(light)0x554E3B70 else 0x667E5BB5) }

    private fun text(value:String,size:Float,color:Int,bold:Boolean)=TextView(this).apply {
        text=value;textSize=size;setTextColor(color);if(bold)typeface=android.graphics.Typeface.DEFAULT_BOLD
    }
    private fun button(label:String,click:()->Unit)=Button(this).apply {
        text=label;textSize=11f;isAllCaps=false;setTextColor(ink)
        background=android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            if(light)intArrayOf(0x88F4F0FC.toInt(),0x70E5DDF5.toInt()) else intArrayOf(0x803D2A58.toInt(),0x68170F28.toInt())
        ).apply{cornerRadius=dp(13).toFloat();setStroke(dp(1),0x557E5BB5)}
        stateListAnimator=null;setOnClickListener{click()}
    }
    private fun dp(value:Int)=(value*resources.displayMetrics.density).toInt()
    override fun onDestroy(){worker.shutdownNow();super.onDestroy()}
}
