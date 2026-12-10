package com.pawny.network

import org.junit.Assert.*
import org.junit.Test

class DnsProbeTest {
    @Test fun acceptsNormalDnsNames() {
        assertTrue(DnsProbe.isValidHostname("cloudflare-dns.com"))
        assertTrue(DnsProbe.isValidHostname("vpn.example.ng"))
    }

    @Test fun rejectsMalformedDnsNames() {
        assertFalse(DnsProbe.isValidHostname(""))
        assertFalse(DnsProbe.isValidHostname("not a host"))
        assertFalse(DnsProbe.isValidHostname("-bad.example"))
        assertFalse(DnsProbe.isValidHostname("bad..example"))
        assertFalse(DnsProbe.isValidHostname("https://example.com"))
    }

    @Test fun formatsResolutionWithoutClaimingLeakDetection() {
        val text = DnsProbeResult("example.com", listOf("192.0.2.1"), 12).asText()
        assertTrue(text.contains("12 ms"))
        assertTrue(text.contains("not a DNS leak test"))
    }
}
