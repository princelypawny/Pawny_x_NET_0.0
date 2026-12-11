package com.pawny.network

import android.content.Context
import android.net.TrafficStats
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Small, app-private network memory. It stores coarse transport quality summaries and
 * observed device traffic totals; it never stores SSIDs, carrier names, IPs or browsing data.
 */
object NetworkMemory {
    private const val PREFS = "pawny_network_memory"
    private const val PROFILES = "profiles"

    fun record(context: Context, transport: String, metered: Boolean, validated: Boolean, downstreamKbps: Int) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val all = runCatching { JSONObject(prefs.getString(PROFILES, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val key = transport.lowercase(Locale.US).replace(Regex("[^a-z0-9_-]"), "_")
        val old = all.optJSONObject(key) ?: JSONObject()
        val samples = old.optInt("samples", 0).coerceAtLeast(0)
        val previousAverage = old.optDouble("averageDownKbps", 0.0)
        val measured = downstreamKbps.coerceAtLeast(0)
        val average = if (measured <= 0) previousAverage else if (samples == 0) measured.toDouble()
            else ((previousAverage * samples) + measured) / (samples + 1)
        all.put(key, JSONObject()
            .put("transport", transport)
            .put("metered", metered)
            .put("validated", validated)
            .put("averageDownKbps", average)
            .put("samples", (samples + 1).coerceAtMost(1000))
            .put("lastSeen", System.currentTimeMillis()))
        prefs.edit().putString(PROFILES, all.toString()).apply()
    }

    /** Called with device-wide counters; gaps between app sessions are included when counters persist. */
    fun sampleDeviceTraffic(context: Context, nowMs: Long = System.currentTimeMillis()) {
        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx < 0L || tx < 0L) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val month = SimpleDateFormat("yyyy-MM", Locale.US).format(Date(nowMs))
        val sameMonth = prefs.getString("budgetMonth", null) == month
        var used = if (sameMonth) prefs.getLong("budgetUsedBytes", 0L) else 0L
        if (sameMonth) {
            val oldRx = prefs.getLong("lastRx", -1L)
            val oldTx = prefs.getLong("lastTx", -1L)
            if (oldRx >= 0L && oldTx >= 0L) {
                used += if (rx >= oldRx) rx - oldRx else rx
                used += if (tx >= oldTx) tx - oldTx else tx
            }
        }
        prefs.edit().putString("budgetMonth", month).putLong("budgetUsedBytes", used)
            .putLong("lastRx", rx).putLong("lastTx", tx).putLong("lastSampleAt", nowMs).apply()
    }

    fun setBudgetMb(context: Context, megabytes: Long) {
        require(megabytes in 100L..100_000L) { "Budget must be between 100 MB and 100,000 MB." }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putLong("budgetCapBytes", megabytes * 1024L * 1024L).apply()
    }

    fun budgetReport(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val used = prefs.getLong("budgetUsedBytes", 0L).coerceAtLeast(0L)
        val cap = prefs.getLong("budgetCapBytes", 1024L * 1024L * 1024L).coerceAtLeast(1L)
        val month = prefs.getString("budgetMonth", SimpleDateFormat("yyyy-MM", Locale.US).format(Date())) ?: "This month"
        val percent = (used.toDouble() * 100.0 / cap).toInt().coerceIn(0, 1000)
        return "PAWNY DATA BUDGET • $month\n\nTracked device traffic: ${AppTrafficMonitor.formatBytes(used)}\nMonthly target: ${AppTrafficMonitor.formatBytes(cap)}\nUsage: $percent%\n\nThis is a local estimate from Android traffic counters, not carrier billing. Sampling occurs while PAWNY is active; reboot resets Android's device counters and can create gaps."
    }

    fun profileReport(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val all = runCatching { JSONObject(prefs.getString(PROFILES, "{}") ?: "{}") }.getOrDefault(JSONObject())
        if (all.length() == 0) return "NETWORK MEMORY\nNo connection profiles learned yet. Keep PAWNY open periodically to record lightweight Wi-Fi/mobile/VPN quality snapshots."
        return buildString {
            append("NETWORK MEMORY • LOCAL PROFILES\n\n")
            val keys = all.keys().asSequence().toList().sorted()
            keys.forEach { key ->
                val item = all.optJSONObject(key) ?: return@forEach
                val rate = item.optDouble("averageDownKbps", 0.0).takeIf { it > 0.0 }
                append(item.optString("transport", key)).append(" • ")
                    .append(if (item.optBoolean("metered", true)) "metered" else "unmetered/unknown")
                    .append(" • ").append(if (item.optBoolean("validated")) "validated" else "not validated")
                    .append("\nAverage Android link estimate: ")
                    .append(rate?.let { "%.0f Kbps".format(Locale.US, it) } ?: "Unavailable")
                    .append(" • ").append(item.optInt("samples")).append(" samples\n\n")
            }
            append("Stored locally. No SSIDs, IP addresses, carrier names or browsing history are recorded.")
        }
    }
}
