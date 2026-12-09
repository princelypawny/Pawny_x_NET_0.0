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
    fun validate(profile: CustomTunnelProfile): Result<CustomTunnelProfile> = runCatching {
        require(profile.name.isNotBlank() && profile.name.length <= 64) { "Profile name must be 1–64 characters" }
        require(profile.host.isNotBlank() && profile.host.length <= 253) { "A valid gateway host is required" }
        require(profile.host.none { it.isWhitespace() || it == '/' || it == '\\' }) { "Gateway host must not contain a path or spaces" }
        require(profile.port in 1..65535) { "Gateway port must be between 1 and 65535" }
        if (profile.transport == CustomTransport.SSH) {
            require(!profile.username.isNullOrBlank()) { "SSH username is required" }
            require(!profile.secret.isNullOrBlank()) { "SSH password or key reference is required" }
        }
        if (profile.transport == CustomTransport.TLS) {
            require(!profile.tlsServerName.isNullOrBlank()) { "TLS server name (SNI) is required" }
            require(profile.tlsServerName.length <= 253 && profile.tlsServerName.none { it.isWhitespace() || it == '/' }) {
                "Invalid TLS server name"
            }
        }
        if (profile.httpProxyHost != null || profile.httpProxyPort != null) {
            require(!profile.httpProxyHost.isNullOrBlank() && profile.httpProxyPort != null && profile.httpProxyPort in 1..65535) {
                "Proxy host and valid proxy port must be supplied together"
            }
        }
        require(profile.connectPath == null || (profile.connectPath.startsWith("/") && profile.connectPath.length <= 2048)) {
            "CONNECT path must be an absolute path"
        }
        profile
    }
}
