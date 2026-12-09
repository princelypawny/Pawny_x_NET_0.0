package com.pawny.network

import android.Manifest
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.ScrollView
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
    private lateinit var gaming: GamingModeController

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) worker.execute {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { input ->
                    val output = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    var total = 0
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 256 * 1024) { "Profile exceeds 256 KiB" }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                } ?: error("Unable to read selected profile")
                require(bytes.isNotEmpty()) { "Selected profile is empty" }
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

    private val phonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        show(NetworkMonitor.report(this))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = EncryptedProfileStore(filesDir)
        engine = WireGuardEngine(this)
        gaming = GamingModeController(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 36, 32, 24)
        }
        root.addView(TextView(this).apply {
            text = "PAWNY X NETWORK"
            textSize = 25f
        })
        root.addView(TextView(this).apply {
            text = "ENGINE 2.3  •  VPN / NETWORK / GAMING"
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

        add("Select game for Gaming Mode") { selectGame() }
        add("Start Gaming Mode") {
            val result = gaming.start(this)
            show("$result\nSelected game: ${gaming.selectedLabel ?: "Not selected"}")
        }
        add("Stop Gaming Mode") { show(gaming.stop(this)) }
        add("Launch selected game") {
            val pkg = gaming.selectedPackage
            if (pkg == null) show("Select a game first.")
            else {
                val launch = packageManager.getLaunchIntentForPackage(pkg)
                if (launch == null) show("Selected game is no longer installed.")
                else runCatching { startActivity(launch) }
                    .onFailure { show("Unable to launch game: ${it.message}") }
            }
        }
        add("Gaming network check") {
            worker.execute {
                show("Checking network reachability for your gaming session…")
                val result = runCatching { NetworkProbe.run("1.1.1.1", 443, 5, 2500) }
                show(result.fold(
                    { "GAMING NETWORK CHECK\n${it.asText()}\n\nThis is a TCP reachability test, not game-server ping or a latency guarantee." },
                    { "Gaming network check failed: ${it.message}" }
                ))
            }
        }
        add("Enable optional Gaming DND") {
            if (gaming.hasNotificationPolicyAccess()) show("Notification Policy access is already granted.")
            else runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                .onFailure { show("Open Android Settings and grant Do Not Disturb / Notification Policy access manually.") }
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
                phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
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

        setContentView(ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        })
        gaming.restoreScreenFlag(this)
        refreshDashboard()
    }

    private fun selectGame() {
        val pm = packageManager
        val launchable = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
        val games = launchable.filter { it.category == ApplicationInfo.CATEGORY_GAME }
        val choices = (games.ifEmpty { launchable }).sortedBy {
            pm.getApplicationLabel(it).toString().lowercase()
        }
        if (choices.isEmpty()) {
            show("No launchable apps were found. Install a game and try again.")
            return
        }
        val labels = choices.map { pm.getApplicationLabel(it).toString() }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(if (games.isEmpty()) "Select game / app" else "Select game")
            .setItems(labels) { _, which ->
                val selected = choices[which]
                val label = pm.getApplicationLabel(selected).toString()
                gaming.selectGame(selected.packageName, label)
                show("Gaming target selected: $label\nPackage: ${selected.packageName}")
            }
            .setNegativeButton("Cancel", null)
            .show()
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
        val game = gaming.selectedLabel ?: "Not selected"
        val mode = if (gaming.isActive) "ON" else "OFF"
        show("VPN backend state: $tunnelState\n$profile\nGaming Mode: $mode\nSelected game: $game\n\n${NetworkMonitor.report(this)}")
    }

    private fun show(message: String) = runOnUiThread { status.text = message }

    override fun onDestroy() {
        worker.shutdown()
        super.onDestroy()
    }

}
