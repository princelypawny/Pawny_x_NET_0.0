package com.pawny.network

import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.abs

data class ProbeResult(
    val target: String,
    val samples: Int,
    val successful: Int,
    val minMs: Long?,
    val averageMs: Long?,
    val maxMs: Long?,
    val jitterMs: Long?,
    val failedSamplePercent: Int
) {
    fun asText(): String = buildString {
        append("TCP reachability probe: ").append(target)
        append("\nSamples: ").append(successful).append('/').append(samples)
        append("\nLatency min/avg/max: ")
        append(minMs?.let { "${it} ms" } ?: "—").append(" / ")
        append(averageMs?.let { "${it} ms" } ?: "—").append(" / ")
        append(maxMs?.let { "${it} ms" } ?: "—")
        append("\nJitter (mean delta): ").append(jitterMs?.let { "${it} ms" } ?: "—")
        append("\nFailed probes: ").append(failedSamplePercent).append('%')
        append("\nNote: TCP reachability probe, not an ICMP ping or carrier speed test.")
    }
}

object NetworkProbe {
    fun run(host: String = "1.1.1.1", port: Int = 443, samples: Int = 5, timeoutMs: Int = 2500): ProbeResult {
        require(samples in 1..10) { "Samples must be 1–10" }
        require(port in 1..65535) { "Invalid probe port" }
        require(timeoutMs in 100..15_000) { "Timeout must be 100–15000 ms" }
        require(host.isNotBlank() && host.length <= 253 && host.none { it.isWhitespace() }) { "Invalid probe host" }
        val timings = mutableListOf<Long>()
        repeat(samples) {
            val socket = Socket()
            val start = System.nanoTime()
            try {
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                timings += (System.nanoTime() - start) / 1_000_000
            } catch (_: Exception) {
                // A failed TCP sample is counted; it does not imply the whole network is offline.
            } finally {
                runCatching { socket.close() }
            }
        }
        val sorted = timings.sorted()
        val deltas = timings.zipWithNext { a, b -> abs(b - a) }
        return ProbeResult(
            target = "$host:$port",
            samples = samples,
            successful = timings.size,
            minMs = sorted.firstOrNull(),
            averageMs = timings.takeIf { it.isNotEmpty() }?.average()?.toLong(),
            maxMs = sorted.lastOrNull(),
            jitterMs = deltas.takeIf { it.isNotEmpty() }?.average()?.toLong(),
            failedSamplePercent = ((samples - timings.size) * 100) / samples
        )
    }
}