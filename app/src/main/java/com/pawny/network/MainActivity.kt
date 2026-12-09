package com.pawny.network

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 48, 32, 32) }
        status = TextView(this).apply { text = "PAWNY X NETWORK ENGINE 2.0\nVPN disconnected"; textSize = 18f }
        val connect = Button(this).apply { text = "Authorize VPN"; setOnClickListener {
            val intent = VpnService.prepare(this@MainActivity)
            if (intent != null) startActivityForResult(intent, 700) else startService(Intent(this@MainActivity, PawnyVpnService::class.java).setAction(PawnyVpnService.ACTION_START))
        } }
        val disconnect = Button(this).apply { text = "Disconnect"; setOnClickListener {
            startService(Intent(this@MainActivity, PawnyVpnService::class.java).setAction(PawnyVpnService.ACTION_STOP))
            status.text = "VPN disconnected"
        } }
        root.addView(status); root.addView(connect); root.addView(disconnect); setContentView(root)
    }
    @Deprecated("Activity result bridge for VPN consent")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 700 && resultCode == RESULT_OK) {
            startService(Intent(this, PawnyVpnService::class.java).setAction(PawnyVpnService.ACTION_START))
            status.text = "VPN service starting — import/configure a WireGuard profile first"
        }
    }
}
