package com.pawny.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkHistoryPolicyTest {
    @Test fun limitsSnapshotsToOnePerMinute() {
        assertFalse(NetworkHistoryPolicy.shouldRecord(159_999L, 100_000L))
        assertTrue(NetworkHistoryPolicy.shouldRecord(160_000L, 100_000L))
    }
    @Test fun rejectsClockRollback() {
        assertFalse(NetworkHistoryPolicy.shouldRecord(90_000L, 100_000L))
    }
}
