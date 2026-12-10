package com.pawny.network

data class NexusCacheEntry(
    val path: String,
    val sizeBytes: Long,
    val modifiedAt: Long
)

/** Pure eviction planner so cache ceilings can be regression-tested without Android WebView. */
object NexusCachePolicy {
    fun oldestFirstEvictions(
        entries: List<NexusCacheEntry>,
        maxFiles: Int = 50,
        maxBytes: Long = 50L * 1024L * 1024L,
        protectedPath: String? = null
    ): List<String> {
        require(maxFiles > 0) { "Maximum file count must be positive" }
        require(maxBytes > 0L) { "Maximum cache size must be positive" }
        var count = entries.size
        var totalBytes = entries.sumOf { it.sizeBytes.coerceAtLeast(0L) }
        val evictions = mutableListOf<String>()
        for (entry in entries.sortedBy { it.modifiedAt }) {
            if (count <= maxFiles && totalBytes <= maxBytes) break
            if (entry.path == protectedPath) continue
            evictions += entry.path
            count--
            totalBytes -= entry.sizeBytes.coerceAtLeast(0L)
        }
        return evictions
    }

    fun isUsableArchive(sizeBytes: Long): Boolean = sizeBytes > 0L
}
