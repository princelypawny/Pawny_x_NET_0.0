package com.pawny.network

import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import android.util.Log

/** Android-owned VPN lifecycle. No active-tunnel claim is made until backend integration is verified. */
class PawnyVpnService : VpnService() {
    private var tunnelInterface: ParcelFileDescriptor? = null
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> Log.i(TAG, "VPN start requested; WireGuard backend is not yet connected")
            ACTION_STOP -> stopTunnel()
        }
        return START_NOT_STICKY
    }
    private fun stopTunnel() {
        runCatching { tunnelInterface?.close() }
        tunnelInterface = null
        stopSelf()
    }
    override fun onDestroy() { stopTunnel(); super.onDestroy() }
    companion object {
        const val ACTION_START = "com.pawny.network.START"
        const val ACTION_STOP = "com.pawny.network.STOP"
        private const val TAG = "PawnyVpnService"
    }
}
