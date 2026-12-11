package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkIntelligenceTest {
    @Test fun meteredAutoModeChoosesDataSaver() {
        val advice = NetworkIntelligence.advise(NetworkIntent.AUTO, true, null)
        assertEquals("DATA-SAVER POLICY", advice.title)
        assertTrue(advice.metered)
    }

    @Test fun weakLinkIsDetectedFromMeasuredSamples() {
        val probe = ProbeResult("test:443", 5, 2, 80, 220, 400, 70, 60)
        val advice = NetworkIntelligence.advise(NetworkIntent.AUTO, false, probe)
        assertEquals("WEAK-LINK RECOVERY POLICY", advice.title)
        assertEquals(60, advice.failedPercent)
    }

    @Test fun gamePolicyDoesNotClaimTrafficShaping() {
        val advice = NetworkIntelligence.advise(NetworkIntent.GAME, false, null)
        assertTrue(advice.actions.any { it.contains("cannot shape") })
    }

    @Test fun streamPolicySuggestsQualityAdjustmentRatherThanFakeBoost() {
        val advice = NetworkIntelligence.advise(NetworkIntent.STREAM, true, null)
        assertTrue(advice.actions.any { it.contains("lower playback quality") })
    }
}
