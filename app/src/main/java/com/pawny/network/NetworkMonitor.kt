package com.pawny.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat

object NetworkMonitor {
    fun report(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork
        val caps = network?.let(cm::getNetworkCapabilities)
        val transport = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Mobile data"
            else -> "Other / offline"
        }
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val metered = cm.isActiveNetworkMetered
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val sims = if (allowed) runCatching {
            SubscriptionManager.from(context).activeSubscriptionInfoList.orEmpty()
        }.getOrDefault(emptyList()) else null
        val carrierNames = sims?.mapNotNull { it.carrierName?.toString() }?.distinct().orEmpty()
        return buildString {
            append("Network: ").append(if (network == null) "offline" else "online")
            append("\nTransport: ").append(transport)
            append("\nValidated internet: ").append(if (validated) "yes" else "not confirmed")
            append("\nMetered: ").append(if (metered) "yes" else "no")
            append("\nActive SIMs: ").append(sims?.size?.toString() ?: "permission needed")
            if (carrierNames.isNotEmpty()) append("\nCarriers: ").append(carrierNames.joinToString())
        }
    }
}
