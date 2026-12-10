package com.pawny.network

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class CustomTunnelProfileValidatorTest {
    @Test fun acceptsValidSshGatewayProfile() {
        val p = CustomTunnelProfile("My SSH", CustomTransport.SSH, "gateway.example.com", 443, "user", "secret")
        assertTrue(CustomTunnelProfileValidator.validate(p).isSuccess)
    }

    @Test fun rejectsSshWithoutCredentials() {
        val p = CustomTunnelProfile("My SSH", CustomTransport.SSH, "gateway.example.com", 443)
        assertFalse(CustomTunnelProfileValidator.validate(p).isSuccess)
    }

    @Test fun requiresSniForTlsProfile() {
        val p = CustomTunnelProfile("TLS", CustomTransport.TLS, "gateway.example.com", 443)
        assertFalse(CustomTunnelProfileValidator.validate(p).isSuccess)
    }

    @Test fun rejectsInvalidProxyPair() {
        val p = CustomTunnelProfile("TLS", CustomTransport.TLS, "gateway.example.com", 443,
            tlsServerName = "gateway.example.com", httpProxyHost = "proxy.example.com")
        assertFalse(CustomTunnelProfileValidator.validate(p).isSuccess)
    }
    @Test fun rejectsMalformedGatewayHost() {
        val p = CustomTunnelProfile("Bad", CustomTransport.SSH, "bad host", 443, "user", "secret")
        assertFalse(CustomTunnelProfileValidator.validate(p).isSuccess)
    }

    @Test fun rejectsInvalidIpv4ProxyAndControlCharactersInConnectPath() {
        val invalidProxy = CustomTunnelProfile(
            "TLS", CustomTransport.TLS, "gateway.example.com", 443,
            tlsServerName = "gateway.example.com", httpProxyHost = "999.1.1.1", httpProxyPort = 8080
        )
        assertFalse(CustomTunnelProfileValidator.validate(invalidProxy).isSuccess)

        val injectedPath = CustomTunnelProfile(
            "TLS", CustomTransport.TLS, "gateway.example.com", 443,
            tlsServerName = "gateway.example.com", connectPath = "/connect\\r\\nInjected: yes"
        )
        assertFalse(CustomTunnelProfileValidator.validate(injectedPath).isSuccess)
    }

}
