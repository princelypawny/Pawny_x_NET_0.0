package com.pawny.network
import org.junit.Assert.*
import org.junit.Test
class WireGuardProfileValidatorTest {
    private val valid = """[Interface]
PrivateKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
Address = 10.0.0.2/32
DNS = 1.1.1.1
[Peer]
PublicKey = AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=
AllowedIPs = 0.0.0.0/0, ::/0
Endpoint = example.com:51820
"""
    @Test fun acceptsBasicProfile() { assertTrue(WireGuardProfileValidator.validate(valid).isSuccess) }
    @Test fun rejectsMissingPeer() { assertTrue(WireGuardProfileValidator.validate(valid.substringBefore("[Peer]")).isFailure) }
    @Test fun rejectsMissingPrivateKey() { assertTrue(WireGuardProfileValidator.validate(valid.replace(Regex("PrivateKey = .*\\n"), "")).isFailure) }
    @Test fun rejectsOversizedProfile() { assertTrue(WireGuardProfileValidator.validate("x".repeat(300_000)).isFailure) }
}
