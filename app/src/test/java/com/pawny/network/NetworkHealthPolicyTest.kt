package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkHealthPolicyTest {
    @Test fun offlineStateDoesNotClaimInternet() {
        val result = NetworkHealthPolicy.describe(false, false, false, false, true)
        assertFalse(result.connected)
        assertFalse(result.validatedInternet)
        assertTrue(result.message.startsWith("Offline"))
    }

    @Test fun unvalidatedMobileNetworkIsNotReportedAsHealthy() {
        val result = NetworkHealthPolicy.describe(true, false, true, false, true)
        assertEquals("Mobile data", result.transport)
        assertFalse(result.validatedInternet)
        assertTrue(result.message.contains("not validated"))
    }

    @Test fun validatedMeteredWifiIsClearlyIdentified() {
        val result = NetworkHealthPolicy.describe(true, true, false, true, true)
        assertEquals("Wi-Fi", result.transport)
        assertTrue(result.message.contains("metered"))
    }
}
