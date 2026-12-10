package com.pawny.network

/** Evidence-based suggestions only: Android apps cannot reserve carrier bandwidth or shape other apps. */
enum class NetworkIntent { AUTO, GAME, STREAM, BROWSE, DATA_SAVER }

data class NetworkAdvice(
    val title: String,
    val condition: String,
    val actions: List<String>,
    val latencyMs: Long?,
    val jitterMs: Long?,
    val failedPercent: Int?,
    val metered: Boolean
)

object NetworkIntelligence {
    fun advise(intent: NetworkIntent, metered: Boolean, probe: ProbeResult?): NetworkAdvice {
        val latency = probe?.averageMs
        val jitter = probe?.jitterMs
        val failed = probe?.failedSamplePercent
        val weak = failed?.let { it >= 40 } == true ||
            latency?.let { it >= 180 } == true ||
            jitter?.let { it >= 55 } == true
        val title = when {
            intent == NetworkIntent.DATA_SAVER || (intent == NetworkIntent.AUTO && metered) -> "DATA-SAVER POLICY"
            intent == NetworkIntent.GAME -> "LOW-LATENCY SESSION"
            intent == NetworkIntent.STREAM -> "STREAM-STABILITY POLICY"
            intent == NetworkIntent.BROWSE -> "SMART-BROWSE POLICY"
            weak -> "WEAK-LINK RECOVERY POLICY"
            else -> "BALANCED NETWORK POLICY"
        }
        val actions = when (intent) {
            NetworkIntent.GAME -> listOf(
                "Keep Gaming Mode active; use optional DND only with your permission.",
                "Pause downloads you started in PAWNY or other apps manually.",
                "Compare results against the actual game server; this probe is only TCP reachability.",
                "PAWNY cannot shape other apps traffic or reserve carrier bandwidth; Android does not expose that control to ordinary apps."
            )
            NetworkIntent.STREAM -> listOf(
                "Prefer a stable Wi-Fi link when available.",
                "If buffering continues, lower playback quality in the streaming app.",
                "In PAWNY Smart Browse, turn page images off to reduce browser data use.",
                "Pause large background downloads manually; PAWNY cannot shape other apps' traffic."
            )
            NetworkIntent.BROWSE -> listOf(
                "Use Smart Browse's built-in page cache for repeat visits.",
                "Enable Android/Data Saver where supported by your device.",
                "Keep the system DNS resolver unless you deliberately choose a trusted alternative."
            )
            NetworkIntent.DATA_SAVER -> listOf(
                "Keep large downloads and app updates on Wi-Fi.",
                "Use Android Data Saver and app-level background-data controls.",
                "In Smart Browse, turn page images off when you want to reduce browser data use.",
                "Metered connection detected: avoid running repeated speed tests."
            )
            NetworkIntent.AUTO -> if (weak) listOf(
                "Weak or unstable TCP samples detected; retry after moving to a stronger coverage area.",
                "Switch between Wi-Fi and mobile data only when the alternative is validated.",
                "Avoid claiming a signal boost: PAWNY cannot change radio power or carrier routing."
            ) else listOf(
                "Connection samples look usable; keep the balanced policy.",
                "Nexus Smart Browse automatically changes its cache policy on metered or unvalidated networks.",
                "Re-check after a network handover or when apps report buffering.",
                "No cross-app traffic shaping has been applied."
            )
        }
        val condition = when {
            probe == null -> "No measurement yet"
            weak -> "Weak / unstable diagnostic samples"
            else -> "Diagnostic samples within the current advisory range"
        }
        return NetworkAdvice(title, condition, actions, latency, jitter, failed, metered)
    }
}
