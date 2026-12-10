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
        val publicSuffixes = setOf(
            "com", "net", "org", "edu", "gov", "co", "uk", "ng",
            "co.uk", "org.uk", "com.ng", "net.ng", "org.ng", "edu.ng", "gov.ng"
        )
        val trusted = trustedSites.any {
            val domain = it.trim().trimEnd('.').lowercase(Locale.US)
            domain.contains('.') && domain !in publicSuffixes &&
                (normalized == domain || normalized.endsWith(".$domain"))
        }
        if (trusted) return false
        return blockedDomains.any { normalized == it || normalized.endsWith(".$it") }
    }
}
