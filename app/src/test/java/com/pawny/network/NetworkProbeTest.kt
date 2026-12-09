package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkProbeTest {
    @Test fun failedSamplesAreReportedAsLossWithoutInventingLatency() {
        val result = ProbeResult("example.invalid:443", 5, 0, null, null, null, null, 100)
        assertEquals(100, result.failedSamplePercent)
        assertNull(result.averageMs)
    }

    @Test fun probeResultFormatsItsLimitations() {
        val text = ProbeResult("1.1.1.1:443", 2, 2, 10, 12, 14, 4, 0).asText()
        assertTrue(text.contains("TCP reachability probe"))
        assertTrue(text.contains("Jitter"))
        assertTrue(text.contains("Failed probes"))
    }
}
