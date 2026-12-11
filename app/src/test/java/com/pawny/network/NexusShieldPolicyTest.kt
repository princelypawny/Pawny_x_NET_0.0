package com.pawny.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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
        assertTrue(NexusShieldPolicy.shouldBlock("ads.doubleclick.net", true, setOf("net")))
    }

    @Test fun blocksKnownPopupAndClickbaitRedirectNetworks() {
        assertTrue(NexusShieldPolicy.shouldBlockNavigation("https://click.popcash.net/offer", true, emptySet()))
        assertTrue(NexusShieldPolicy.shouldBlockNavigation("https://ads.propellerads.com/redirect", true, emptySet()))
    }

    @Test fun blocksExpandedShortenerAndUnlockRedirectHosts() {
        assertTrue(NexusShieldPolicy.shouldBlockNavigation("https://shortest.link/abc", true, emptySet()))
        assertTrue(NexusShieldPolicy.shouldBlockNavigation("https://sub2unlock.io/abc", true, emptySet()))
        assertTrue(NexusShieldPolicy.shouldBlockNavigation("https://adlinkfly.com/abc", true, emptySet()))
    }

    @Test fun navigationFilterPreservesOrdinarySitesAndTrustedDomains() {
        assertFalse(NexusShieldPolicy.shouldBlockNavigation("https://example.com/article", true, emptySet()))
        assertFalse(NexusShieldPolicy.shouldBlockNavigation("https://ads.taboola.com/story", true, setOf("taboola.com")))
        assertFalse(NexusShieldPolicy.shouldBlockNavigation("https://ads.taboola.com/story", false, emptySet()))
    }
}
