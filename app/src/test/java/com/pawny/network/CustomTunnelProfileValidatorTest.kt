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
}
