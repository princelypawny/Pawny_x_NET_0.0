package com.pawny.network

/** Data model for compatible, user-authorized SSH/TLS gateway profiles. Not a tunnel engine by itself. */
enum class CustomTransport { SSH, TLS }

data class CustomTunnelProfile(
    val name: String,
    val transport: CustomTransport,
    val host: String,
    val port: Int,
    val username: String? = null,
    val secret: String? = null,
    val tlsServerName: String? = null,
    val httpProxyHost: String? = null,
    val httpProxyPort: Int? = null,
    val connectPath: String? = null
)

object CustomTunnelProfileValidator {
    private val dnsName = Regex("(?i)^(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)(?:\\.(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?))*\\.?$")

    private fun validHost(value: String): Boolean {
        if (value.isBlank() || value.length > 253 || value.any { it.isWhitespace() || it == '/' || it == '\\' }) return false
        if (value.contains(':')) {
            return runCatching { java.net.InetAddress.getByName(value) is java.net.Inet6Address }.getOrDefault(false)
        }
        if (value.matches(Regex("^[0-9.]+$"))) {
            val octets = value.split(".")
            return octets.size == 4 && octets.all { it.toIntOrNull()?.let { octet -> octet in 0..255 } == true }
        }
        return dnsName.matches(value)
    }

    fun validate(profile: CustomTunnelProfile): Result<CustomTunnelProfile> = runCatching {
        require(profile.name.isNotBlank() && profile.name.length <= 64) { "Profile name must be 1–64 characters" }
        require(validHost(profile.host)) { "A valid DNS name or IP address is required for the gateway" }
        require(profile.port in 1..65535) { "Gateway port must be between 1 and 65535" }
        if (profile.transport == CustomTransport.SSH) {
            require(!profile.username.isNullOrBlank()) { "SSH username is required" }
            require(!profile.secret.isNullOrBlank()) { "SSH password or key reference is required" }
        }
        if (profile.transport == CustomTransport.TLS) {
            require(!profile.tlsServerName.isNullOrBlank()) { "TLS server name (SNI) is required" }
            require(profile.tlsServerName.length <= 253 && dnsName.matches(profile.tlsServerName)) {
                "TLS SNI must be a valid DNS host name"
            }
        }
        if (profile.httpProxyHost != null || profile.httpProxyPort != null) {
            require(!profile.httpProxyHost.isNullOrBlank() && validHost(profile.httpProxyHost) &&
                profile.httpProxyPort != null && profile.httpProxyPort in 1..65535) {
                "A valid proxy host and port must be supplied together"
            }
        }
        require(profile.username == null || (profile.username.length <= 256 && profile.username.none { it.isISOControl() })) {
            "SSH username contains invalid characters or is too long"
        }
        require(profile.secret == null || (profile.secret.length <= 4096 && profile.secret.none { it.isISOControl() })) {
            "SSH secret contains invalid characters or is too long"
        }
        require(profile.connectPath == null || (
            profile.connectPath.startsWith("/") && profile.connectPath.length <= 2048 &&
                profile.connectPath.none { it.isISOControl() || it.isWhitespace() || it == '\\' }
        )) {
            "CONNECT path must be an absolute path without whitespace or control characters"
        }
        profile
    }
}
