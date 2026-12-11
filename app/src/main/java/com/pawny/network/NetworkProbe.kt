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


data class UdpDnsProbeResult(
    val target: String,
    val samples: Int,
    val successful: Int,
    val averageMs: Long?,
    val jitterMs: Long?,
    val failedResponsePercent: Int
) {
    fun asText(): String = buildString {
        append("UDP DNS response test: ").append(target)
        append("\nResponses: ").append(successful).append('/').append(samples)
        append("\nAverage response: ").append(averageMs?.let { "${it} ms" } ?: "Unavailable")
        append("\nResponse timing variation: ").append(jitterMs?.let { "${it} ms" } ?: "Unavailable")
        append("\nFailed responses: ").append(failedResponsePercent).append('%')
        append("\nNote: application-level DNS response failures, not pure IP packet loss; resolver filtering can affect this result.")
    }
}

/** UDP DNS request/response sampling. Failure rate is an application-level loss estimate only. */
object UdpDnsProbe {
    fun run(host: String = "1.1.1.1", port: Int = 53, samples: Int = 5, timeoutMs: Int = 1500): UdpDnsProbeResult {
        require(host.isNotBlank() && host.length <= 253 && host.none { it.isWhitespace() }) { "Invalid DNS host" }
        require(port in 1..65535) { "Invalid DNS port" }
        require(samples in 1..10) { "Samples must be 1–10" }
        require(timeoutMs in 100..10_000) { "Timeout must be 100–10000 ms" }
        val timings = mutableListOf<Long>()
        repeat(samples) { index ->
            val id = (System.nanoTime().toInt() xor index) and 0xffff
            runCatching {
                java.net.DatagramSocket().use { socket ->
                    socket.soTimeout = timeoutMs
                    val query = buildQuery(id)
                    val destination = java.net.InetAddress.getByName(host)
                    socket.connect(destination, port)
                    val started = System.nanoTime()
                    socket.send(java.net.DatagramPacket(query, query.size))
                    val bytes = ByteArray(512)
                    val response = java.net.DatagramPacket(bytes, bytes.size)
                    socket.receive(response)
                    val elapsed = (System.nanoTime() - started) / 1_000_000
                    if (isDnsResponse(bytes, response.length, id)) timings += elapsed
                }
            }
        }
        val deltas = timings.zipWithNext { a, b -> abs(b - a) }
        return UdpDnsProbeResult(
            target = "$host:$port",
            samples = samples,
            successful = timings.size,
            averageMs = timings.takeIf { it.isNotEmpty() }?.average()?.toLong(),
            jitterMs = deltas.takeIf { it.isNotEmpty() }?.average()?.toLong(),
            failedResponsePercent = ((samples - timings.size) * 100) / samples
        )
    }

    internal fun buildQuery(id: Int): ByteArray {
        require(id in 0..0xffff)
        val question = byteArrayOf(
            7, 'e'.code.toByte(), 'x'.code.toByte(), 'a'.code.toByte(), 'm'.code.toByte(),
            'p'.code.toByte(), 'l'.code.toByte(), 'e'.code.toByte(),
            3, 'c'.code.toByte(), 'o'.code.toByte(), 'm'.code.toByte(), 0,
            0, 1, 0, 1
        )
        val header = byteArrayOf(
            (id shr 8).toByte(), id.toByte(), 1, 0,
            0, 1, 0, 0, 0, 0, 0, 0
        )
        return header + question
    }

    internal fun isDnsResponse(packet: ByteArray, length: Int, id: Int): Boolean {
        if (length < 12) return false
        val responseId = ((packet[0].toInt() and 0xff) shl 8) or (packet[1].toInt() and 0xff)
        val isResponse = (packet[2].toInt() and 0x80) != 0
        return responseId == id && isResponse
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