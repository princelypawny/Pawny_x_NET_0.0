package com.pawny.network

/** Public provider references for Nigeria-first, zero-budget testing. */
data class VpnProvider(
    val name: String,
    val location: String,
    val costLabel: String,
    val configMode: ConfigMode,
    val validity: String,
    val url: String
) {
    enum class ConfigMode { DOWNLOADABLE_WIREGUARD_CONF, PROVIDER_OWN_APP }
}

object NigeriaFreeProviders {
    val all = listOf(
        VpnProvider("GrokSSH", "Nigeria", "Advertised free",
            VpnProvider.ConfigMode.DOWNLOADABLE_WIREGUARD_CONF,
            "7 days per account; provider says renewal is free",
            "https://grokssh.com/create/wireguard/nigeria/ng-wg-1/"),
        VpnProvider("VPNmine", "Lagos, Nigeria", "Advertised free location",
            VpnProvider.ConfigMode.PROVIDER_OWN_APP,
            "Subject to free-plan location availability",
            "https://vpnmine.com/locations/nigeria")
    )

    fun importableProviders() = all.filter {
        it.configMode == VpnProvider.ConfigMode.DOWNLOADABLE_WIREGUARD_CONF
    }
}
