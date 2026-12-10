package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NexusCachePolicyTest {
    @Test fun evictsOldestPageWhenPageCountExceedsLimit() {
        val entries = (1..51).map {
            NexusCacheEntry("/cache/$it.mht", 100L, it.toLong())
        }
        val evictions = NexusCachePolicy.oldestFirstEvictions(entries, maxFiles = 50, maxBytes = 10_000L)
        assertEquals(listOf("/cache/1.mht"), evictions)
    }

    @Test fun evictsOldestPagesUntilByteLimitIsMet() {
        val entries = listOf(
            NexusCacheEntry("old.mht", 60L, 1L),
            NexusCacheEntry("new.mht", 60L, 2L)
        )
        val evictions = NexusCachePolicy.oldestFirstEvictions(entries, maxFiles = 10, maxBytes = 100L)
        assertEquals(listOf("old.mht"), evictions)
    }

    @Test fun newlySavedProtectedPageIsNotSelectedForEviction() {
        val entries = listOf(
            NexusCacheEntry("old.mht", 60L, 1L),
            NexusCacheEntry("new.mht", 60L, 2L)
        )
        val evictions = NexusCachePolicy.oldestFirstEvictions(
            entries, maxFiles = 10, maxBytes = 100L, protectedPath = "new.mht"
        )
        assertEquals(listOf("old.mht"), evictions)
    }

    @Test fun cacheFirstPolicyRespondsToMeteredValidationAndSlowLink() {
        assertTrue(NexusCachePolicy.shouldUseCacheFirst(true, true, 20_000))
        assertTrue(NexusCachePolicy.shouldUseCacheFirst(false, false, 20_000))
        assertTrue(NexusCachePolicy.shouldUseCacheFirst(false, true, 900))
        assertFalse(NexusCachePolicy.shouldUseCacheFirst(false, true, 8_000))
        assertFalse(NexusCachePolicy.shouldUseCacheFirst(false, true, 0))
        assertFalse(NexusCachePolicy.shouldUseCacheFirst(false, true, null))
    }

    @Test fun emptyArchiveIsNotUsable() {
        assertFalse(NexusCachePolicy.isUsableArchive(0L))
        assertTrue(NexusCachePolicy.isUsableArchive(1L))
    }
}
