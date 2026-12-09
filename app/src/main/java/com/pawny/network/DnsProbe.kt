package com.pawny.network

import java.net.InetAddress
import java.util.Locale

data class DnsProbeResult(
    val hostname: String,
    val addresses: List<String>,
    val elapsedMs: Long
) {
    fun asText(): String = buildString {
        append("DNS RESOLUTION")
        append("\\nHost: ").append(hostname)
        append("\\nResolver time: ").append(elapsedMs).append(" ms")
        append("\\nAddresses returned: ").append(addresses.size)
        addresses.forEach { append("\\n• ").append(it) }
        append("\\n\\nUses Android's configured DNS path; this is not a DNS leak test.")
    }
}

object DnsProbe {
    private val hostnamePattern = Regex("(?i)^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,63}\\.?$")

    fun isValidHostname(hostname: String): Boolean =
        hostname.length <= 253 && hostnamePattern.matches(hostname)

    fun run(hostname: String = "cloudflare-dns.com"): DnsProbeResult {
        require(isValidHostname(hostname)) { "Enter a valid fully-qualified DNS hostname" }
        val start = System.nanoTime()
        val resolved = InetAddress.getAllByName(hostname)
            .map { it.hostAddress ?: it.toString() }
            .distinct()
        val elapsed = (System.nanoTime() - start) / 1_000_000
        require(resolved.isNotEmpty()) { "The resolver returned no addresses" }
        return DnsProbeResult(hostname.lowercase(Locale.ROOT), resolved, elapsed)
    }
}
