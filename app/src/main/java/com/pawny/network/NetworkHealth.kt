package com.pawny.network

data class NetworkHealth(
    val connected: Boolean,
    val transport: String,
    val validatedInternet: Boolean,
    val metered: Boolean,
    val message: String
)

object NetworkHealthPolicy {
    fun describe(connected: Boolean, wifi: Boolean, cellular: Boolean, validated: Boolean, metered: Boolean): NetworkHealth {
        val transport = when { wifi -> "Wi-Fi"; cellular -> "Mobile data"; else -> "Other" }
        val message = when {
            !connected -> "Offline — no active network"
            !validated -> "Connected, but internet access is not validated"
            metered -> "$transport connected — metered network"
            else -> "$transport connected — internet validated"
        }
        return NetworkHealth(connected, transport, validated, metered, message)
    }
}
