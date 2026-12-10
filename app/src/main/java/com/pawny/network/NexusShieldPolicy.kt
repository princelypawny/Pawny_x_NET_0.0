package com.pawny.network

import java.util.Locale

/** Host-only ad/tracker filtering for Nexus WebView requests; not a malware security boundary. */
object NexusShieldPolicy {
    private val blockedDomains = setOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "googletagservices.com",
        "adnxs.com",
        "adsrvr.org",
        "scorecardresearch.com",
        "quantserve.com",
        "amazon-adsystem.com",
        "taboola.com",
        "outbrain.com",
        "criteo.com",
        "moatads.com",
        "adsafeprotected.com",
        "branch.io"
    )

    fun shouldBlock(host: String?, enabled: Boolean, trustedSites: Set<String>): Boolean {
        if (!enabled) return false
        val normalized = host?.trim()?.trimEnd('.')?.lowercase(Locale.US).orEmpty()
        if (normalized.isBlank()) return false
        val trusted = trustedSites.any {
            val domain = it.trim().trimEnd('.').lowercase(Locale.US)
            domain.isNotBlank() && (normalized == domain || normalized.endsWith(".$domain"))
        }
        if (trusted) return false
        return blockedDomains.any { normalized == it || normalized.endsWith(".$it") }
    }
}
