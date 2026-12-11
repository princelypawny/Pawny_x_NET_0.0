package com.pawny.network

/** Bounded snapshot policy for local, battery-conscious dashboard history. */
object NetworkHistoryPolicy {
    const val MAX_ENTRIES = 48
    const val MIN_INTERVAL_MS = 60_000L

    fun shouldRecord(nowMs: Long, lastRecordedMs: Long): Boolean =
        nowMs >= lastRecordedMs && nowMs - lastRecordedMs >= MIN_INTERVAL_MS
}
