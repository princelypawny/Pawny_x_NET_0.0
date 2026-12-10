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
        val vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val transport = when {
            vpn -> "VPN tunnel"
            wifi -> "Wi-Fi"
            cellular -> "Mobile data"
            network == null -> "Offline"
            else -> "Other network"
        }
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val internet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val captive = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_CAPTIVE_PORTAL) == true
        val metered = runCatching { cm.isActiveNetworkMetered }.getOrDefault(true)
        val allowed = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val sims = if (allowed) runCatching {
            SubscriptionManager.from(context).activeSubscriptionInfoList.orEmpty()
        }.getOrDefault(emptyList()) else null
        val carrierNames = sims?.mapNotNull { it.carrierName?.toString() }?.distinct().orEmpty()
        return buildString {
            append("NETWORK OVERVIEW")
            append("\nConnection       ").append(if (network == null) "OFFLINE" else "ONLINE")
            append("\nTransport        ").append(transport)
            append("\nInternet         ").append(when {
                validated -> "Validated"
                captive -> "Captive portal"
                internet -> "Available, not validated"
                else -> "Not confirmed"
            })
            append("\nMetered          ").append(if (metered) "Yes — data charges may apply" else "No / unknown")
            append("\nVPN transport    ").append(if (vpn) "Active network is routed through a VPN" else "Not detected on active network")
            append("\n\nSIM INFORMATION")
            append("\nActive SIMs      ").append(sims?.size?.toString() ?: "Permission not granted")
            if (carrierNames.isNotEmpty()) append("\nCarriers         ").append(carrierNames.joinToString())
            append("\n\nNotes: Android validation is not a speed test. VPN transport detection does not prove a peer handshake or absence of DNS/IP leaks.")
        }
    }
}
