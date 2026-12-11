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
        val caps = network?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }

        // activeNetwork may describe the app's effective default path or an underlying
        // network depending on VPN configuration. Inspect all visible networks as well.
        val vpnNetworks = runCatching {
            cm.allNetworks.count { candidate ->
                runCatching {
                    cm.getNetworkCapabilities(candidate)
                        ?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
                }.getOrDefault(false)
            }
        }.getOrDefault(0)
        val vpn = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true || vpnNetworks > 0
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cellular = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val transport = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN tunnel"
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
            append("\nVPN transport    ").append(
                if (vpn) "DETECTED • ${vpnNetworks.coerceAtLeast(if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true) 1 else 0)} visible VPN network(s)"
                else "Not detected"
            )
            append("\nPAWNY tunnel     ").append("Reported separately by the WireGuard service")
            append("\n\nSIM INFORMATION")
            append("\nActive SIMs      ").append(sims?.size?.toString() ?: "Permission not granted")
            if (carrierNames.isNotEmpty()) append("\nCarriers         ").append(carrierNames.joinToString())
            append("\n\nNotes: Android VPN transport detection does not identify the VPN app, prove a remote peer handshake, or confirm DNS/IP leak protection. PAWNY's own tunnel state is shown separately.")
        }
    }
}
