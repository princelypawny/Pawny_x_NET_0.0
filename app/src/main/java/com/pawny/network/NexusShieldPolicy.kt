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
        "branch.io",
        "popads.net",
        "popcash.net",
        "propellerads.com",
        "adsterra.com",
        "hilltopads.net",
        "onclickalgo.com",
        "exoclick.com",
        "trafficjunky.net",
        "juicyads.com",
        "richpush.co",
        "push-house.net",
        "pushwelcome.com",
        "adf.ly",
        "linkvertise.com",
        "loot-link.com",
        "lootlinks.co",
        "work.ink",
        "exe.io",
        "ouo.io",
        "shrinkme.io",
        "cuty.io",
        "fc.lc",
        "shortest.link",
        "short.pe",
        "shorte.st",
        "adfoc.us",
        "bc.vc",
        "clk.sh",
        "cut-urls.com",
        "shrinkearn.com",
        "ouo.press",
        "adlinkfly.com",
        "linkjust.com",
        "link-hub.net",
        "link4m.com",
        "get-paid.net",
        "adshort.co",
        "shortzon.com",
        "sub2unlock.io",
        "sub2unlock.com",
        "unlocknow.net"
    )

    private val publicSuffixes = setOf(
        "com", "net", "org", "edu", "gov", "co", "uk", "ng",
        "co.uk", "org.uk", "com.ng", "net.ng", "org.ng", "edu.ng", "gov.ng"
    )

    fun shouldBlock(host: String?, enabled: Boolean, trustedSites: Set<String>): Boolean {
        if (!enabled) return false
        val normalized = host?.trim()?.trimEnd('.')?.lowercase(Locale.US).orEmpty()
        if (normalized.isBlank()) return false
        val trusted = trustedSites.any {
            val domain = it.trim().trimEnd('.').lowercase(Locale.US)
            domain.contains('.') && domain !in publicSuffixes &&
                (normalized == domain || normalized.endsWith(".$domain"))
        }
        if (trusted) return false
        return blockedDomains.any { normalized == it || normalized.endsWith(".$it") }
    }

    /** Blocks known ad/redirect destinations when navigated as pages, not only loaded as assets. */
    fun shouldBlockNavigation(url: String?, enabled: Boolean, trustedSites: Set<String>): Boolean {
        if (!enabled || url.isNullOrBlank()) return false
        val host = runCatching {
            java.net.URI(url).host?.trimEnd('.')?.lowercase(Locale.US)
        }.getOrNull() ?: return false
        return shouldBlock(host, enabled, trustedSites)
    }
}
