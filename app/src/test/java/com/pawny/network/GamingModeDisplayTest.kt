package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Test

class GamingModeDisplayTest {
    @Test fun sessionDurationIsFormattedWithoutPretendingToMeasureGamePerformance() {
        assertEquals("00:00", formatSessionDuration(0L))
        assertEquals("01:05", formatSessionDuration(65_000L))
        assertEquals("1:01:01", formatSessionDuration(3_661_000L))
    }
}
