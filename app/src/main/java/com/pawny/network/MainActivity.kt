package com.pawny.network

import android.Manifest
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors
import com.wireguard.config.Config
import java.io.ByteArrayInputStream

class MainActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private lateinit var status: TextView
    private lateinit var store: EncryptedProfileStore
    private lateinit var engine: WireGuardEngine

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) worker.execute {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("Unable to read selected profile")
                require(bytes.size <= 256 * 1024) { "Profile exceeds 256 KiB" }
                Config.parse(ByteArrayInputStream(bytes))
                store.save(bytes)
                show("Profile validated and encrypted in app storage.")
            } catch (e: Exception) { show("Import failed: ${e.message}") }
        }
    }
    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) connectTunnel() else show("VPN permission not granted.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = EncryptedProfileStore(filesDir)
        engine = WireGuardEngine(this)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 44, 32, 24) }
        root.addView(TextView(this).apply { text = "PAWNY X NETWORK ENGINE 2.1"; textSize = 22f })
        status = TextView(this).apply { textSize = 16f; text = NetworkMonitor.report(this@MainActivity) }
        root.addView(status)
        fun add(label: String, action: () -> Unit) {
            root.addView(Button(this).apply { text = label; setOnClickListener { action() } })
        }
        add("Import VPN profile (.conf)") { picker.launch(arrayOf("text/*", "application/octet-stream")) }
        add("Connect") {
            val consent = VpnService.prepare(this)
            if (consent != null) vpnConsent.launch(consent) else connectTunnel()
        }
        add("Disconnect") { worker.execute {
            runCatching { engine.disconnect() }
                .onSuccess { show("Tunnel stopped.") }
                .onFailure { show("Disconnect failed: ${it.message}") }
        } }
        add("Analyze network / SIMs") {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 55)
            else show(NetworkMonitor.report(this))
        }
        add("Refresh status") { show(NetworkMonitor.report(this)) }
        setContentView(root)
    }

    private fun connectTunnel() = worker.execute {
        try {
            check(store.exists()) { "Import a WireGuard profile first." }
            engine.connect(store.read())
            show("WireGuard backend start accepted. Confirm handshake and traffic before relying on the tunnel.")
        } catch (e: Exception) { show("Connect failed: ${e.message ?: e.javaClass.simpleName}") }
    }

    @Deprecated("Permission result bridge")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 55) show(NetworkMonitor.report(this))
    }
    private fun show(message: String) = runOnUiThread { status.text = message }
    override fun onDestroy() { worker.shutdown(); super.onDestroy() }
}
