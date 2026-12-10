package com.pawny.network

import android.content.Context
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.ByteArrayInputStream

/** WireGuard is a protocol adapter, not the whole PAWNY engine. */
class WireGuardEngine(context: Context) {
    private val backend = GoBackend(context.applicationContext)
    private val tunnel = object : Tunnel {
        override fun getName(): String = "pawny"
        override fun onStateChange(newState: Tunnel.State) = Unit
    }
    fun connect(profile: ByteArray) {
        val config = Config.parse(ByteArrayInputStream(profile))
        backend.setState(tunnel, Tunnel.State.UP, config)
    }
    fun disconnect() {
        backend.setState(tunnel, Tunnel.State.DOWN, null)
    }
    fun state(): Tunnel.State = backend.getState(tunnel)
}
