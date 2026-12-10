package com.pawny.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NigeriaFreeProvidersTest {
    @Test fun directoryIsNigeriaFirst() {
        assertTrue(NigeriaFreeProviders.all.isNotEmpty())
        assertTrue(NigeriaFreeProviders.all.all { it.location.contains("Nigeria") })
    }

    @Test fun onlyDownloadableConfigProviderIsMarkedImportable() {
        val providers = NigeriaFreeProviders.importableProviders()
        assertEquals(listOf("GrokSSH"), providers.map { it.name })
        assertTrue(providers.all {
            it.configMode == VpnProvider.ConfigMode.DOWNLOADABLE_WIREGUARD_CONF
        })
    }

    @Test fun providerUrlsAreHttps() {
        assertTrue(NigeriaFreeProviders.all.all { it.url.startsWith("https://") })
    }
}
