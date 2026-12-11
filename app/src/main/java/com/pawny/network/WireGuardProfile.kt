package com.pawny.network

data class WireGuardProfile(val interfaceName: String, val addresses: List<String>, val dns: List<String>, val peers: Int)

object WireGuardProfileValidator {
    private val key = Regex("^[A-Za-z0-9+/]{43}=$")
    fun validate(text: String): Result<WireGuardProfile> = runCatching {
        require(text.length <= 256 * 1024) { "Profile exceeds 256 KiB" }
        val sections = Regex("^\\s*\\[([^]]+)]\\s*$", RegexOption.MULTILINE).findAll(text).map { it.groupValues[1].lowercase() }.toList()
        require(sections.firstOrNull() == "interface") { "Missing [Interface] section" }
        require(sections.count { it == "peer" } > 0) { "At least one [Peer] is required" }
        val iface = text.substringBefore("[Peer]", text)
        val privateKey = Regex("(?m)^\\s*PrivateKey\\s*=\\s*(\\S+)").find(iface)?.groupValues?.get(1)
        require(privateKey != null && key.matches(privateKey)) { "Invalid or missing Interface PrivateKey" }
        val addresses = Regex("(?m)^\\s*Address\\s*=\\s*(.+)$").find(iface)?.groupValues?.get(1)?.split(",")?.map { it.trim() }.orEmpty()
        require(addresses.isNotEmpty()) { "Missing Interface Address" }
        val dns = Regex("(?m)^\\s*DNS\\s*=\\s*(.+)$").find(iface)?.groupValues?.get(1)?.split(",")?.map { it.trim() }.orEmpty()
        WireGuardProfile("pawny", addresses, dns, sections.count { it == "peer" })
    }
}
