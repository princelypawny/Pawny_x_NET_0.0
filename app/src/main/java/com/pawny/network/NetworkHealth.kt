package com.pawny.network

data class NetworkHealth(val connected: Boolean, val transport: String, val validatedInternet: Boolean, val metered: Boolean, val message: String)
object NetworkHealthPolicy {
    fun describe(connected: Boolean, wifi: Boolean, cellular: Boolean, validated: Boolean, metered: Boolean): NetworkHealth {
        val transport = when { wifi -> "Wi-Fi"; cellular -> "Mobile"; else -> "Unknown" }
        val message = when { !connected -> "No network"; !validated -> "Network has no validated internet"; else -> "$transport available" }
        return NetworkHealth(connected, transport, validated, metered, message)
    }
}
