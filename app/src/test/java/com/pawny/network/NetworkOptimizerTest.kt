package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkOptimizerTest {
    @Test fun meteredLinkSelectsDataSaverAndCacheFirst() {
        val plan = NetworkOptimizer.evaluate(true, true, 12000, null)
        assertEquals("DATA-SAVER", plan.profile)
        assertTrue(plan.cacheFirst)
        assertFalse(plan.loadImages)
    }

    @Test fun healthyUnmeteredLinkKeepsImagesEnabled() {
        val plan = NetworkOptimizer.evaluate(false, true, 12000, null)
        assertEquals("BALANCED", plan.profile)
        assertFalse(plan.cacheFirst)
        assertTrue(plan.loadImages)
    }

    @Test fun slowEstimatedLinkUsesLowBandwidthProfile() {
        val plan = NetworkOptimizer.evaluate(false, true, 900, null)
        assertEquals("LOW-BANDWIDTH", plan.profile)
        assertTrue(plan.cacheFirst)
        assertFalse(plan.loadImages)
    }

    @Test fun failedTcpSamplesSelectWeakLinkProfile() {
        val probe = ProbeResult("test:443", 5, 2, 80, 220, 400, 70, 60)
        val plan = NetworkOptimizer.evaluate(false, true, 8000, probe)
        assertEquals("WEAK-LINK", plan.profile)
        assertTrue(plan.actions.any { it.contains("other apps or carrier") })
    }

    @Test fun unvalidatedNetworkDoesNotEnableAutomaticImages() {
        assertFalse(NetworkOptimizer.shouldLoadImages(false, false, 10000, null))
    }
}
