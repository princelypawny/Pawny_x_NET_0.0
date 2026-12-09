package com.pawny.network

import android.content.Context
import android.content.pm.PackageManager
import android.net.TrafficStats

data class AppTraffic(
    val label: String,
    val packageName: String,
    val uid: Int,
    val receivedBytes: Long?,
    val transmittedBytes: Long?
) {
    val totalBytes: Long? get() = if (receivedBytes == null || transmittedBytes == null) null else receivedBytes + transmittedBytes
}

object AppTrafficMonitor {
    /** Per-UID counters since device boot where Android exposes them; not carrier billing totals. */
    fun visibleApps(context: Context): List<AppTraffic> {
        val pm = context.packageManager
        return pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null }
            .map { app ->
                val rx = TrafficStats.getUidRxBytes(app.uid).takeUnless { it == TrafficStats.UNSUPPORTED.toLong().toLong() }
                val tx = TrafficStats.getUidTxBytes(app.uid).takeUnless { it == TrafficStats.UNSUPPORTED.toLong() }
                AppTraffic(
                    label = pm.getApplicationLabel(app).toString(),
                    packageName = app.packageName,
                    uid = app.uid,
                    receivedBytes = rx,
                    transmittedBytes = tx
                )
            }
            .sortedByDescending { it.totalBytes ?: -1L }
    }

    fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024L * 1024 -> "${"%.1f".format(bytes / 1024.0)} KiB"
        bytes < 1024L * 1024 * 1024 -> "${"%.1f".format(bytes / (1024.0 * 1024))} MiB"
        else -> "${"%.2f".format(bytes / (1024.0 * 1024 * 1024))} GiB"
    }
}
