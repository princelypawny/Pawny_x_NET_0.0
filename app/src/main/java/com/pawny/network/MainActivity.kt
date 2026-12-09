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
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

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
                show("WireGuard profile validated and encrypted locally.\n\n${NetworkMonitor.report(this)}")
            } catch (e: Exception) {
                show("Import failed: ${e.message ?: e.javaClass.simpleName}")
            }
        }
    }

    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == RESULT_OK) connectTunnel() else show("VPN permission not granted.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = EncryptedProfileStore(filesDir)
        engine = WireGuardEngine(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 36, 32, 24)
        }
        root.addView(TextView(this).apply {
            text = "PAWNY X NETWORK"
            textSize = 25f
        })
        root.addView(TextView(this).apply {
            text = "ENGINE 2.2  •  NETWORK / VPN CONTROL"
            textSize = 12f
        })
        status = TextView(this).apply {
            textSize = 15f
            setPadding(0, 24, 0, 20)
            text = "Checking device network…"
        }
        root.addView(status)

        fun add(label: String, action: () -> Unit) {
            root.addView(Button(this).apply {
                text = label
                setOnClickListener { action() }
            })
        }

        add("Import WireGuard profile (.conf)") {
            picker.launch(arrayOf("text/*", "application/octet-stream"))
        }
        add("Connect WireGuard") {
            val consent = VpnService.prepare(this)
            if (consent != null) vpnConsent.launch(consent) else connectTunnel()
        }
        add("Disconnect VPN") {
            worker.execute {
                runCatching { engine.disconnect() }
                    .onSuccess { show("VPN disconnected.\n\n${NetworkMonitor.report(this)}") }
                    .onFailure { show("Disconnect failed: ${it.message}") }
            }
        }
        add("Network quality test") {
            worker.execute {
                show("Running TCP reachability samples…")
                val result = runCatching { NetworkProbe.run() }
                show(result.fold(
                    { "${it.asText()}\n\n${NetworkMonitor.report(this)}" },
                    { "Network probe failed: ${it.message ?: it.javaClass.simpleName}" }
                ))
            }
        }
        add("SIM and network information") {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), REQUEST_PHONE)
            } else {
                show(NetworkMonitor.report(this))
            }
        }
        add("Per-app data counters") {
            worker.execute {
                val rows = runCatching { AppTrafficMonitor.visibleApps(this).take(12) }
                show(rows.fold(
                    { apps ->
                        if (apps.isEmpty()) "No launcher-visible app counters are available."
                        else buildString {
                            append("Per-app traffic counters since device boot\n")
                            append("(Not carrier billing totals.)\n\n")
                            apps.forEach { app ->
                                append(app.label).append("\n")
                                append("RX: ").append(app.receivedBytes?.let(AppTrafficMonitor::formatBytes) ?: "Unavailable")
                                append("  TX: ").append(app.transmittedBytes?.let(AppTrafficMonitor::formatBytes) ?: "Unavailable")
                                append("\n\n")
                            }
                        }
                    },
                    { "Unable to read app counters: ${it.message}" }
                ))
            }
        }
        add("Refresh dashboard") { refreshDashboard() }

        setContentView(root)
        refreshDashboard()
    }

    private fun connectTunnel() = worker.execute {
        try {
            check(store.exists()) { "Import a WireGuard profile first." }
            engine.connect(store.read())
            val active = engine.state() == Tunnel.State.UP
            show(if (active) {
                "WireGuard tunnel interface is UP. The remote peer handshake is not yet verified; confirm server connectivity before relying on it.\n\n${NetworkMonitor.report(this)}"
            } else {
                "The backend did not report an active tunnel."
            })
        } catch (e: Exception) {
            show("Connect failed: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun refreshDashboard() = worker.execute {
        val tunnelState = runCatching { engine.state().name }.getOrDefault("UNKNOWN")
        val profile = if (store.exists()) "Imported profile: yes" else "Imported profile: no"
        show("VPN backend state: $tunnelState\n$profile\n\n${NetworkMonitor.report(this)}")
    }

    @Deprecated("Permission result bridge")
    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PHONE) show(NetworkMonitor.report(this))
    }

    private fun show(message: String) = runOnUiThread { status.text = message }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_PHONE = 55
    }
}
