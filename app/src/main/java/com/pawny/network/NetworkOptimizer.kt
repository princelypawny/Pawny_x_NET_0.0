package com.pawny.network

/**
 * Safe, app-scoped network optimization. Android does not expose cellular radio
 * amplification, carrier routing or cross-app traffic shaping to ordinary apps.
 */
data class NetworkOptimizationPlan(
    val profile: String,
    val cacheFirst: Boolean,
    val loadImages: Boolean,
    val actions: List<String>
)

object NetworkOptimizer {
    fun evaluate(
        metered: Boolean,
        validated: Boolean,
        downstreamKbps: Int?,
        probe: ProbeResult?
    ): NetworkOptimizationPlan {
        val weak = probe?.let {
            it.failedSamplePercent >= 40 ||
                (it.averageMs ?: 0L) >= 180L ||
                (it.jitterMs ?: 0L) >= 55L
        } ?: false
        val estimatedSlow = downstreamKbps?.let { it in 1..1500 } == true
        val cacheFirst = metered || !validated || weak || estimatedSlow
        val loadImages = validated && !metered && !weak && !estimatedSlow
        val profile = when {
            !validated -> "RECOVERY / LIMITED CONNECTIVITY"
            metered -> "DATA-SAVER"
            weak -> "WEAK-LINK"
            estimatedSlow -> "LOW-BANDWIDTH"
            else -> "BALANCED"
        }
        val actions = buildList {
            if (cacheFirst) add("Prefer Nexus cache-first loading to reduce repeat network transfers.")
            if (!loadImages) add("Disable automatic page images in Nexus until the link is unmetered and healthy.")
            if (loadImages) add("Keep page images enabled on this validated, unmetered connection.")
            add("Enable PAWNY Shield's best-effort browser ad and tracker filtering.")
            if (weak) add("Recheck after moving to stronger coverage or changing to another validated network.")
            if (metered) add("Avoid repeated tests and defer large downloads until Wi-Fi is available.")
            add("This profile affects Nexus Browser only; it does not alter other apps or carrier service.")
        }
        return NetworkOptimizationPlan(profile, cacheFirst, loadImages, actions)
    }

    fun shouldLoadImages(
        metered: Boolean,
        validated: Boolean,
        downstreamKbps: Int?,
        probe: ProbeResult?
    ): Boolean = evaluate(metered, validated, downstreamKbps, probe).loadImages
}
