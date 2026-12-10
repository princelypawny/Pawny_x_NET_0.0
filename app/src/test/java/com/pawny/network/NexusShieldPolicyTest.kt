package com.pawny.network

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NexusShieldPolicyTest {
    @Test fun blocksKnownAdAndTrackerHosts() {
        assertTrue(NexusShieldPolicy.shouldBlock("ads.doubleclick.net", true, emptySet()))
        assertTrue(NexusShieldPolicy.shouldBlock("tracker.taboola.com.", true, emptySet()))
    }

    @Test fun doesNotBlockLookalikeDomains() {
        assertFalse(NexusShieldPolicy.shouldBlock("doubleclick.net.attacker.example", true, emptySet()))
        assertFalse(NexusShieldPolicy.shouldBlock("mydoubleclick.net", true, emptySet()))
    }

    @Test fun disabledShieldAndTrustedSiteAreAllowed() {
        assertFalse(NexusShieldPolicy.shouldBlock("ads.doubleclick.net", false, emptySet()))
        assertFalse(NexusShieldPolicy.shouldBlock("ads.doubleclick.net", true, setOf("doubleclick.net")))
        assertFalse(NexusShieldPolicy.shouldBlock("ads.doubleclick.net", true, setOf("net")))
    }
}
