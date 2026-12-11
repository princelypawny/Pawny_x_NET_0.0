package com.pawny.network

import android.Manifest
import android.app.AlertDialog
import androidx.core.app.NotificationManagerCompat
import android.content.Intent
import android.net.Uri
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Bundle
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import java.io.ByteArrayInputStream
import java.util.concurrent.Executors

class MainActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val historyHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private val historyRecorder = object : Runnable {
        override fun run() {
            if (isFinishing || isDestroyed) return
            worker.execute { recordNetworkHistory() }
            historyHandler.postDelayed(this, NetworkHistoryPolicy.MIN_INTERVAL_MS)
        }
    }
    private lateinit var status: TextView
    private lateinit var permissionsStatus: TextView
    private lateinit var vpnStatus: TextView
    private lateinit var vault: ProfileVault
    private lateinit var engine: WireGuardEngine
    private lateinit var gaming: GamingModeController
    private lateinit var vpnToggle: Switch
    private var syncingVpnToggle = false
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private val themeMode: String
        get() = getSharedPreferences("pawny_appearance", MODE_PRIVATE).getString("theme", "dark") ?: "dark"
    private val lightTheme: Boolean
        get() = when (themeMode) {
            "light" -> true
            "system" -> (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) != android.content.res.Configuration.UI_MODE_NIGHT_YES
            else -> false
        }
    private val bg: Int get() = if (lightTheme) Color.rgb(242,240,250) else Color.rgb(7,5,13)
    private val panel: Int get() = if (lightTheme) Color.rgb(255,255,255) else Color.rgb(24,16,39)
    private val accent: Int get() = if (lightTheme) Color.rgb(105,64,190) else Color.rgb(166,116,255)
    private val white: Int get() = if (lightTheme) Color.rgb(29,24,43) else Color.rgb(248,244,255)
    private val muted: Int get() = if (lightTheme) Color.rgb(103,91,125) else Color.rgb(177,160,204)
    private val good: Int get() = if (lightTheme) Color.rgb(27,143,126) else Color.rgb(91,216,190)
    private var backdrop: PawnyBackdropView? = null
    private lateinit var pageScroll: ScrollView
    private var selectedSection: String = "home"

    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importProfile(uri)
    }
    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (it.resultCode == RESULT_OK) connectTunnel() else {
            setVpnToggle(false)
            show("VPN permission was not granted.")
        }
    }
    private val phonePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (::permissionsStatus.isInitialized) permissionsStatus.text = permissionSummary()
        show(NetworkMonitor.report(this))
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (::permissionsStatus.isInitialized) permissionsStatus.text = permissionSummary()
        show(if (it) "Notification permission granted." else "Notifications remain disabled. You can enable them in Android Settings.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        window.decorView.systemUiVisibility = if (lightTheme) {
            android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else 0
        vault = ProfileVault(filesDir)
        engine = WireGuardEngine(this)
        gaming = GamingModeController(this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(30))
            setBackgroundColor(Color.TRANSPARENT)
        }
        // Android 15 enforces edge-to-edge for targetSdk 35. Apply system-bar and
        // display-cutout insets so the header and bottom content remain reachable.
        ViewCompat.setOnApplyWindowInsetsListener(root) { view, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(dp(20) + bars.left, dp(18) + bars.top,
                dp(20) + bars.right, dp(30) + bars.bottom)
            insets
        }

        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(android.widget.ImageView(this).apply {
            setImageResource(R.drawable.ic_pawny_crowned_pawn)
            scaleType = android.widget.ImageView.ScaleType.FIT_CENTER
            contentDescription = "PAWNY crowned pawn emblem"
            background = shape(panel,18)
            setPadding(dp(3),dp(3),dp(3),dp(3))
        }, LinearLayout.LayoutParams(dp(58),dp(58)))
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(14),0,0,0) }
        brand.addView(txt("PAWNY X NETWORK",21f,white,true))
        brand.addView(txt("NETWORK INTELLIGENCE  /  THINK AHEAD. MOVE DIFFERENT.",9f,muted,true))
        brand.addView(txt("LIQUID GLASS EDITION",8f,accent,true).apply { setPadding(0, dp(4), 0, 0) })
        header.addView(brand, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(btn("THEME", panel) { showThemePicker() }, LinearLayout.LayoutParams(-2, dp(42)))
        root.addView(header, LinearLayout.LayoutParams(-1,-2).apply { bottomMargin = dp(18) })

        val homeGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val boostGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE }
        val nexusGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE }
        val securityGroup = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = android.view.View.GONE }

        // The crowned-pawn artwork now lives behind the interface as a full-screen scene.
        // Keep the logo in the header; do not repeat the artwork as a small topper card.
        val visualsPrefs = getSharedPreferences("pawny_visuals", MODE_PRIVATE)
        val hero = card(homeGroup).apply { gravity = Gravity.CENTER_HORIZONTAL; setPadding(dp(18),dp(14),dp(18),dp(12)) }
        hero.addView(txt("A PAWN CAN BECOME ANYTHING.",17f,white,true).apply { gravity = Gravity.CENTER })
        hero.addView(txt("ONE PIECE. SIX POSSIBILITIES. YOUR MOVE.",9f,muted,true).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(5))
        })
        lateinit var motionButton: Button
        motionButton = btn(if (visualsPrefs.getBoolean("motion_enabled", true)) "AMBIENT MOTION ON" else "AMBIENT MOTION OFF", panel) {
            val enabled = !visualsPrefs.getBoolean("motion_enabled", true)
            visualsPrefs.edit().putBoolean("motion_enabled", enabled).apply()
            backdrop?.setMotionEnabled(enabled)
            motionButton.text = if (enabled) "AMBIENT MOTION ON" else "AMBIENT MOTION OFF"
        }
        hero.addView(motionButton, LinearLayout.LayoutParams(-2, dp(38)))

        val dashboard = card(homeGroup)
        dashboard.addView(section("NETWORK OVERVIEW", "Live connection state • measured device information"))
        status = txt("Checking your connection…",13f,white,false).apply {
            setPadding(dp(14),dp(14),dp(14),dp(14))
            background = glassShape()
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        dashboard.addView(status, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        val quickActions = listOf(
            btn("Refresh status",accent) { refreshDashboard() },
            btn("Traffic sample · 5 sec",panel) { measureThroughput() },
            btn("Network history",panel) { showNetworkHistory() },
            btn("Network Memory",panel) { show(NetworkMemory.profileReport(this)) },
            btn("Monthly data budget",panel) { showDataBudget() }
        )
        quickActions.chunked(2).forEach { pair ->
            val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEachIndexed { index, action ->
                actionRow.addView(action, LinearLayout.LayoutParams(0, dp(51), 1f).apply {
                    if (index > 0) leftMargin = dp(8)
                })
            }
            dashboard.addView(actionRow, LinearLayout.LayoutParams(-1, -2).apply {
                bottomMargin = dp(2)
            })
        }

        val permissions = card(securityGroup)
        permissions.addView(section("ANDROID PERMISSIONS","You stay in control • grant only what you use"))
        permissionsStatus = txt(permissionSummary(),12f,muted,false).apply { setPadding(0,dp(5),0,dp(8)) }
        permissions.addView(permissionsStatus)
        permissions.addView(btn(if (Build.VERSION.SDK_INT >= 33) "Notification permission" else "App notification settings",accent) { requestNotificationPermission() })
        permissions.addView(btn("Allow SIM and carrier details",panel) {
            if (ContextCompat.checkSelfPermission(this,Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED)
                show("SIM and carrier permission is already granted.\n\n" + NetworkMonitor.report(this))
            else phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
        })
        permissions.addView(btn("Allow Gaming Do Not Disturb",panel) {
            if (gaming.hasNotificationPolicyAccess()) show("Notification Policy access is already granted.")
            else runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                .onFailure { openAppPermissionSettings() }
        })
        permissions.addView(btn("Battery optimization settings",panel) { openBatterySettings() })
        permissions.addView(btn("Open all PAWNY permissions in Settings",panel) { openAppPermissionSettings() })

        val vpn = card(securityGroup)
        vpn.addView(section("SECURE CONNECTION","WireGuard is built into PAWNY"))
        vpn.addView(btn("Free Nigeria server directory",accent) { showNigeriaProviders() })
        vpnStatus = txt("No profile imported",13f,muted,false)
        vpn.addView(vpnStatus)
        vpn.addView(txt("Import a .conf file from your VPN server provider. You do not need the separate WireGuard app.",12f,muted,false).apply { setPadding(0,dp(8),0,dp(10)) })
        vpn.addView(btn("Import WireGuard profile",accent) { picker.launch(arrayOf("text/*","application/octet-stream")) })
        vpn.addView(btn("Manage saved profiles",panel) { manageProfiles() })
        vpnToggle = Switch(this).apply {
            text = "VPN PROTECTION"
            textSize = 14f
            setTextColor(white)
            isChecked = false
            thumbTintList = android.content.res.ColorStateList.valueOf(good)
            trackTintList = android.content.res.ColorStateList.valueOf(Color.rgb(65, 75, 104))
            setPadding(0, dp(8), 0, dp(8))
            setOnCheckedChangeListener { _, enabled ->
                if (syncingVpnToggle) return@setOnCheckedChangeListener
                if (enabled) {
                    val consent = VpnService.prepare(this@MainActivity)
                    if (consent != null) vpnConsent.launch(consent) else connectTunnel()
                } else {
                    worker.execute {
                        runCatching { engine.disconnect() }
                            .onSuccess {
                                setVpnToggle(false)
                                show("VPN disconnected.\n\n" + NetworkMonitor.report(this@MainActivity))
                                showVpnState()
                            }
                            .onFailure {
                                setVpnToggle(true)
                                show("Disconnect failed: " + it.message)
                            }
                    }
                }
            }
        }
        vpn.addView(vpnToggle, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(6)
            bottomMargin = dp(8)
        })

        vpn.addView(btn("Check active VPN egress",panel) { checkVpnEgress() })
        vpn.addView(btn("Reconnect PAWNY WireGuard",panel) { reconnectWireGuard() })

        val game = card(boostGroup)
        game.addView(section("GAMING MODE","Session controls for your game"))
        game.addView(txt("No signal boost or lower-ping guarantee is claimed.",12f,muted,false))
        game.addView(btn("Choose game",accent) { selectGame() })
        game.addView(btn("Start Gaming Mode",accent) { show(gaming.start(this) + "\nSelected game: " + (gaming.selectedLabel ?: "Not selected")) })
        game.addView(btn("Launch selected game",accent) {
            val pkg = gaming.selectedPackage
            if (pkg == null) show("Choose a game first.")
            else {
                val launch = packageManager.getLaunchIntentForPackage(pkg)
                if (launch == null) show("Selected game is no longer installed.")
                else runCatching { startActivity(launch) }.onFailure { show("Unable to launch game: " + it.message) }
            }
        })
        game.addView(btn("Stop Gaming Mode",panel) { show(gaming.stop(this)) })
        game.addView(btn("Optional: Gaming Do Not Disturb",panel) {
            if (gaming.hasNotificationPolicyAccess()) show("Notification Policy access is already granted.")
            else runCatching { startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)) }
                .onFailure { show("Grant Notification Policy access in Android Settings.") }
        })
        game.addView(btn("Gaming network check",panel) {
            worker.execute {
                show("Testing network reachability…")
                val r = runCatching { NetworkProbe.run("1.1.1.1",443,5,2500) }
                val udp = runCatching { UdpDnsProbe.run("1.1.1.1",53,5,1500) }
                show(r.fold({
                    val elapsedSeconds = if (gaming.isActive && gaming.startedAtMillis > 0L)
                        ((System.currentTimeMillis() - gaming.startedAtMillis) / 1000L).coerceAtLeast(0L) else 0L
                    val session = if (gaming.isActive) "%02d:%02d".format(elapsedSeconds / 60L, elapsedSeconds % 60L) else "Gaming Mode inactive"
                    "GAMING SESSION DIAGNOSTICS\nSession elapsed: $session\n\n" + it.asText() +
                        "\n\n" + udp.fold({ result -> result.asText() }, { error -> "UDP DNS response test unavailable: ${error.message}" }) +
                        "\n\nFailed TCP connections and UDP DNS response failures are diagnostic indicators, not pure IP packet-loss measurement or game-server ping."
                }, { "Check failed: " + it.message }))
            }
        })

        val intelligence = card(boostGroup)
        intelligence.addView(section("NEXUS INTELLIGENCE","Adaptive guidance from measured connection quality"))
        intelligence.addView(txt("PAWNY reads TCP and UDP DNS response diagnostics. Autopilot automatically adapts Nexus Smart Browse caching when the connection is metered or unvalidated. It does not change carrier routing, boost signal or throttle other apps.",12f,muted,false))
        intelligence.addView(btn("Run Network Booster & Optimizer",accent) { runNetworkOptimizer() })
        intelligence.addView(btn("Open Android Data Saver settings",panel) { openDataSaverSettings() })
        intelligence.addView(txt("The booster optimizes PAWNY's own browser data use, cache behaviour and tracker filtering using live network conditions. It cannot amplify radio signal, bypass carrier limits or speed up unrelated apps.",10f,muted,false))
        intelligence.addView(btn("Cross-app Boost & App Sessions",accent) { startActivity(Intent(this,CrossAppBoostActivity::class.java)) })
        intelligence.addView(btn("Run Network Autopilot",accent) { showPolicy(NetworkIntent.AUTO) })
        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        modes.addView(btn("Game Mode",panel) { showPolicy(NetworkIntent.GAME) }, LinearLayout.LayoutParams(0,dp(48),1f))
        modes.addView(btn("Stream Mode",panel) { runStreamDiagnostics() }, LinearLayout.LayoutParams(0,dp(48),1f).apply { leftMargin=dp(8) })
        intelligence.addView(modes)

        val smart = card(nexusGroup)
        smart.addView(section("SMART BROWSE  •  NEXUS CACHE","Browse and keep selected pages for offline reading"))
        smart.addView(btn("Open Smart Browse",accent) { startActivity(Intent(this,NexusBrowserActivity::class.java)) })
        smart.addView(btn("Data Saver policy",panel) { showPolicy(NetworkIntent.DATA_SAVER) })
        smart.addView(btn("Open VPN Super",panel) { openVpnSuper() })
        smart.addView(txt("VPN Super remains a separate app. Android allows one active VpnService tunnel at a time; PAWNY can detect VPN transport but cannot read its private Mbps display or control it without an official integration.",10f,muted,false))

        val tools = card(boostGroup)
        tools.addView(section("NETWORK TOOLS","Diagnostics and device information"))
        tools.addView(btn("Universal Link Downloader",accent) { startActivity(Intent(this,UniversalMediaDownloaderActivity::class.java)) })
        tools.addView(btn("QR • File Manager • Image Tools",panel) { startActivity(Intent(this,PawnyToolsActivity::class.java)) })
        tools.addView(btn("Cross-app traffic monitor",panel) { startActivity(Intent(this,CrossAppBoostActivity::class.java)) })
        tools.addView(btn("DNS resolution test",accent) {
            worker.execute {
                show("Resolving DNS using the device's configured resolver…")
                val r = runCatching { DnsProbe.run() }
                show(r.fold({ it.asText() + "\n\n" + NetworkMonitor.report(this) }, { "DNS test failed: " + (it.message ?: it.javaClass.simpleName) }))
            }
        })
        tools.addView(btn("Run network quality test",accent) {
            worker.execute {
                show("Running TCP reachability samples…")
                val r = runCatching { NetworkProbe.run() }
                show(r.fold({ it.asText() + "\n\n" + NetworkMonitor.report(this) }, { "Probe failed: " + (it.message ?: it.javaClass.simpleName) }))
            }
        })
        tools.addView(btn("SIM and network details",panel) {
            if (ContextCompat.checkSelfPermission(this,Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED)
                phonePermission.launch(Manifest.permission.READ_PHONE_STATE)
            else show(NetworkMonitor.report(this))
        })
        tools.addView(btn("Per-app data counters",panel) {
            worker.execute {
                val r = runCatching { AppTrafficMonitor.visibleApps(this).take(12) }
                show(r.fold({ apps ->
                    if (apps.isEmpty()) "No app counters available."
                    else buildString {
                        append("PER-APP TRAFFIC SINCE DEVICE BOOT\nNot carrier billing totals.\n\n")
                        apps.forEach { a ->
                            append(a.label).append("\nRX: ").append(a.receivedBytes?.let(AppTrafficMonitor::formatBytes) ?: "Unavailable")
                            append("   TX: ").append(a.transmittedBytes?.let(AppTrafficMonitor::formatBytes) ?: "Unavailable").append("\n\n")
                        }
                    }
                }, { "Unable to read counters: " + it.message }))
            }
        })
        root.addView(homeGroup)
        root.addView(boostGroup)
        root.addView(nexusGroup)
        root.addView(securityGroup)
        root.addView(txt("PAWNY X NETWORK  •  VERSION 3.1.0\nBuilt for Android 8.0+",10f,muted,false).apply {
            gravity = Gravity.CENTER; setPadding(0,dp(18),0,dp(4))
        })
        pageScroll = ScrollView(this).apply {
            isFillViewport = true
            setBackgroundColor(Color.TRANSPARENT)
            addView(root)
        }
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.TRANSPARENT)
        }
        shell.addView(pageScroll, LinearLayout.LayoutParams(-1, 0, 1f))
        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(7), dp(7), dp(7), dp(7))
            background = glassShape()
            elevation = dp(18).toFloat()
        }
        val navItems = mutableListOf<Pair<TextView, LinearLayout>>()
        fun renderNavigation(selectedGroup: LinearLayout) {
            navItems.forEach { (item, group) ->
                val selected = group === selectedGroup
                item.background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    if (selected) intArrayOf(0xFF8D5BEA.toInt(), 0xFF5B35A7.toInt())
                    else if (lightTheme) intArrayOf(0x22FFFFFF.toInt(), 0x11D9D0F0.toInt())
                    else intArrayOf(0x223E2A60.toInt(), 0x11150D22.toInt())
                ).apply {
                    cornerRadius = dp(17).toFloat()
                    setStroke(dp(1), if (selected) 0x887F5ACB.toInt() else if (lightTheme) 0x224C3A70.toInt() else 0x334F3A72.toInt())
                }
                item.setTextColor(if (selected) Color.WHITE else muted)
                item.alpha = if (selected) 1f else 0.82f
            }
        }
        fun navItem(label: String, selectedGroup: LinearLayout) {
            val item = TextView(this).apply {
                text = label
                textSize = 10f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(dp(2), dp(5), dp(2), dp(5))
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    listOf(homeGroup, boostGroup, nexusGroup, securityGroup).forEach { group ->
                        group.visibility = if (group === selectedGroup) android.view.View.VISIBLE else android.view.View.GONE
                    }
                    selectedSection = when (selectedGroup) { boostGroup -> "boost"; nexusGroup -> "nexus"; securityGroup -> "security"; else -> "home" }
                    getSharedPreferences("pawny_navigation", MODE_PRIVATE).edit().putString("selected_section", selectedSection).apply()
                    renderNavigation(selectedGroup)
                    pageScroll.smoothScrollTo(0, 0)
                }
            }
            navItems.add(item to selectedGroup)
            navigation.addView(item, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                leftMargin = dp(3); rightMargin = dp(3)
            })
        }
        navItem("⌂\nHOME", homeGroup)
        navItem("✦\nBOOST", boostGroup)
        navItem("◈\nNEXUS", nexusGroup)
        navItem("♙\nSECURITY", securityGroup)
        selectedSection = savedInstanceState?.getString("pawny_selected_section")
            ?: getSharedPreferences("pawny_navigation", MODE_PRIVATE).getString("selected_section", "home") ?: "home"
        val restoredGroup = when (selectedSection) { "boost" -> boostGroup; "nexus" -> nexusGroup; "security" -> securityGroup; else -> homeGroup }
        listOf(homeGroup, boostGroup, nexusGroup, securityGroup).forEach { group ->
            group.visibility = if (group === restoredGroup) android.view.View.VISIBLE else android.view.View.GONE
        }
        renderNavigation(restoredGroup)
        shell.addView(navigation, LinearLayout.LayoutParams(-1, -2).apply {
            leftMargin = dp(10); rightMargin = dp(10); bottomMargin = dp(8)
        })
        val scene = android.widget.FrameLayout(this)
        val animatedBackdrop = PawnyBackdropView(this)
        backdrop = animatedBackdrop
        animatedBackdrop.setMotionEnabled(getSharedPreferences("pawny_visuals", MODE_PRIVATE).getBoolean("motion_enabled", true))
        scene.addView(animatedBackdrop, android.widget.FrameLayout.LayoutParams(-1, -1))
        scene.addView(shell, android.widget.FrameLayout.LayoutParams(-1, -1))
        setContentView(scene)
        ViewCompat.requestApplyInsets(root)
        pageScroll.post { pageScroll.scrollTo(0, savedInstanceState?.getInt("pawny_scroll_y", 0) ?: 0) }
        gaming.restoreScreenFlag(this)
        refreshDashboard()
    }



    private fun openDataSaverSettings() {
        runCatching { startActivity(Intent("android.settings.DATA_SAVER_SETTINGS")) }
            .onFailure {
                runCatching { startActivity(Intent(Settings.ACTION_DATA_USAGE_SETTINGS)) }
                    .onFailure { show("Open Android Settings → Network & Internet → Data Saver. Availability depends on your device software.") }
            }
    }

    private fun permissionSummary(): String {
        val notifications = if (Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        } else NotificationManagerCompat.from(this).areNotificationsEnabled()
        val phone = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
        val dnd = runCatching { gaming.hasNotificationPolicyAccess() }.getOrDefault(false)
        val batteryExempt = runCatching {
            (getSystemService(POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(packageName)
        }.getOrDefault(false)
        return "Notifications: ${if (notifications) "Allowed" else "Disabled"}  •  SIM details: ${if (phone) "Allowed" else "Not granted (optional)"}\n" +
            "Gaming DND: ${if (dnd) "Allowed" else "Not granted"}  •  Battery: ${if (batteryExempt) "Unrestricted (user allowed)" else "Optimized (recommended)"}\n" +
            "Downloads: Android Download Manager (no broad storage permission needed on Android 10+)"
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    private fun openNotificationSettings() {
        val appIntent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        runCatching { startActivity(appIntent) }.onFailure { openAppPermissionSettings() }
    }

    private fun openAppPermissionSettings() {
        val appDetails = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        runCatching { startActivity(appDetails) }.onFailure {
            runCatching { startActivity(Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS)) }
                .onFailure { show("Open Android Settings → Apps → PAWNY X NETWORK → Permissions.") }
        }
    }

    private fun openBatterySettings() {
        val power = getSystemService(POWER_SERVICE) as PowerManager
        if (power.isIgnoringBatteryOptimizations(packageName)) {
            show("PAWNY is already unrestricted. No further battery permission is needed.")
            return
        }
        // Explicit user action only: Android 11 can show the package-specific system prompt.
        val request = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
            Uri.parse("package:$packageName"))
        runCatching { startActivity(request) }.onFailure {
            val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            runCatching { startActivity(details) }.onFailure {
                show("Open Android Settings → Apps → PAWNY X NETWORK → Battery. Optimized mode is recommended unless background monitoring is being interrupted.")
            }
        }
    }

    private fun runNetworkOptimizer() = worker.execute {
        show("Checking network quality and current data conditions…")
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.activeNetwork?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val metered = runCatching { cm.isActiveNetworkMetered }.getOrDefault(true)
        val validated = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true
        val downstream = caps?.linkDownstreamBandwidthKbps
        val probe = runCatching { NetworkProbe.run("1.1.1.1", 443, 4, 2200) }.getOrNull()
        val plan = NetworkOptimizer.evaluate(metered, validated, downstream, probe)
        val detail = buildString {
            append("NETWORK BOOSTER & OPTIMIZER\n")
            append("Profile: ").append(plan.profile).append("\n")
            append("Network: ").append(if (validated) "Validated" else "Not validated").append(" • ")
                .append(if (metered) "Metered" else "Unmetered / unknown").append("\n")
            append("Estimated downstream: ").append(downstream?.takeIf { it > 0 }?.let { "$it Kbps" } ?: "Unavailable").append("\n")
            append("TCP reachability: ").append(probe?.averageMs?.let { "$it ms average" } ?: "Unavailable").append("\n\n")
            plan.actions.forEachIndexed { index, action -> append(index + 1).append(". ").append(action).append("\n") }
            append("\nOnly PAWNY browser settings are changed. No signal, carrier route or other-app bandwidth controls are claimed.")
        }
        runOnUiThread {
            AlertDialog.Builder(this)
                .setTitle("PAWNY NETWORK OPTIMIZER")
                .setMessage(detail)
                .setPositiveButton("Apply to Nexus Browser") { _, _ ->
                    getSharedPreferences("nexus_settings", MODE_PRIVATE).edit()
                        .putBoolean("auto_optimizer", true)
                        .putBoolean("images_enabled", plan.loadImages)
                        .putBoolean("ad_blocking_enabled", true)
                        .apply()
                    show("Nexus optimization applied. Cache-first mode will adapt automatically to metered, unvalidated or estimated slow links. Open Smart Browse to use it.")
                }
                .setNeutralButton("Open Smart Browse") { _, _ ->
                    getSharedPreferences("nexus_settings", MODE_PRIVATE).edit()
                        .putBoolean("auto_optimizer", true)
                        .putBoolean("images_enabled", plan.loadImages)
                        .putBoolean("ad_blocking_enabled", true)
                        .apply()
                    startActivity(Intent(this, NexusBrowserActivity::class.java))
                }
                .setNegativeButton("Not now", null)
                .show()
        }
    }

    private fun showThemePicker() {
        val labels = arrayOf("System default", "Light", "Dark")
        val values = arrayOf("system", "light", "dark")
        val selected = values.indexOf(themeMode).coerceAtLeast(0)
        AlertDialog.Builder(this)
            .setTitle("PAWNY APPEARANCE")
            .setSingleChoiceItems(labels, selected) { dialog, which ->
                getSharedPreferences("pawny_appearance", MODE_PRIVATE).edit().putString("theme", values[which]).apply()
                dialog.dismiss()
                recreate()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun importProfile(uri: Uri) {
        val existingCount = runCatching { vault.names().size }.getOrElse {
            show("Profile vault unavailable: ${it.message ?: it.javaClass.simpleName}")
            return
        }
        val nameField = EditText(this).apply {
            hint = "Profile name (e.g. Nigeria WG)"
            setSingleLine(true)
            setText("Profile ${(existingCount + 1).coerceAtMost(20)}")
        }
        AlertDialog.Builder(this)
            .setTitle("SAVE WIREGUARD PROFILE")
            .setMessage("The configuration will be validated and encrypted locally.")
            .setView(nameField)
            .setPositiveButton("Import") { _, _ ->
                val profileName = nameField.text.toString().trim()
                worker.execute {
                    try {
                        val bytes = contentResolver.openInputStream(uri)?.use { input ->
                            val output = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            var total = 0
                            while (true) {
                                val n = input.read(buffer); if (n < 0) break
                                total += n
                                require(total <= 256 * 1024) { "Profile exceeds 256 KiB" }
                                output.write(buffer, 0, n)
                            }
                            output.toByteArray()
                        } ?: error("Unable to read selected profile")
                        require(bytes.isNotEmpty()) { "Selected profile is empty" }
                        Config.parse(ByteArrayInputStream(bytes))
                        vault.save(profileName, bytes)
                        show("PROFILE SAVED\n\n${profileName}\nValidated and encrypted in Android Keystore-backed storage.")
                        showVpnState()
                    } catch (e: Exception) {
                        show("IMPORT FAILED\n\n${e.message ?: e.javaClass.simpleName}")
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun manageProfiles() {
        val names = runCatching { vault.names() }.getOrElse {
            show("Profile vault unavailable: ${it.message ?: it.javaClass.simpleName}")
            return
        }
        if (names.isEmpty()) {
            show("No saved profiles. Import a WireGuard .conf file first.")
            return
        }
        val active = vault.selectedName()
        AlertDialog.Builder(this)
            .setTitle("SAVED WIREGUARD PROFILES")
            .setSingleChoiceItems(names.toTypedArray(), names.indexOf(active)) { dialog, index ->
                val selected = names[index]
                runCatching { vault.select(selected) }
                    .onSuccess { showVpnState(); show("ACTIVE PROFILE\n\n${selected}\nReady to connect.") }
                    .onFailure { show("Unable to select profile: ${it.message}") }
                dialog.dismiss()
            }
            .setNeutralButton("Delete selected") { _, _ ->
                val current = vault.selectedName() ?: return@setNeutralButton
                AlertDialog.Builder(this)
                    .setTitle("Delete ${current}?")
                    .setMessage("This permanently removes the encrypted profile from this device.")
                    .setPositiveButton("Delete") { _, _ ->
                        runCatching { vault.delete(current) }
                            .onSuccess { showVpnState(); show("Profile deleted. Active profile: ${vault.selectedName()}") }
                            .onFailure { show("Delete failed: ${it.message}") }
                    }
                    .setNegativeButton("Cancel", null).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showNigeriaProviders() {
        val options = arrayOf(
            "GrokSSH Nigeria — free .conf, 7 days",
            "VPNmine Lagos — free provider app"
        )
        AlertDialog.Builder(this)
            .setTitle("NIGERIA • STRICT-FREE PROVIDERS")
            .setItems(options) { _, index ->
                when (index) {
                    0 -> {
                        show("GrokSSH advertises a Nigeria WireGuard profile for 7 days. Create a one-device account, download the complete .conf file, then return here and import it. Availability and renewal are controlled by GrokSSH.")
                        openExternal("https://grokssh.com/create/wireguard/nigeria/ng-wg-1/")
                    }
                    1 -> {
                        show("VPNmine advertises a free Lagos WireGuard location through its own app. Its public pages do not document exporting a standard .conf for PAWNY, so use its official app rather than assuming its credentials can be imported here.")
                        openExternal("https://vpnmine.com/locations/nigeria")
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }
    private fun showPolicy(intent: NetworkIntent) = worker.execute {
        show("Measuring connection samples…")
        val probe = runCatching { NetworkProbe.run("1.1.1.1",443,5,2500) }.getOrNull()
        val udpProbe = runCatching { UdpDnsProbe.run("1.1.1.1",53,5,1500) }.getOrNull()
        val metered = runCatching {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            cm.isActiveNetworkMetered
        }.getOrDefault(true)
        val advice = NetworkIntelligence.advise(intent, metered, probe)
        val report = buildString {
            append(advice.title).append("\n").append(advice.condition)
            append("\nLatency: ").append(advice.latencyMs?.let { "$it ms" } ?: "Unavailable")
            append("\nJitter: ").append(advice.jitterMs?.let { "$it ms" } ?: "Unavailable")
            append("\nFailed TCP samples: ").append(advice.failedPercent?.let { "$it%" } ?: "Unavailable")
            append("\nUDP DNS response failures: ").append(udpProbe?.failedResponsePercent?.let { "$it%" } ?: "Unavailable")
            append("\nMetered connection: ").append(if(advice.metered) "Yes" else "No / unknown")
            append("\n\n").append(udpProbe?.asText() ?: "UDP DNS response test unavailable")
            append("\n\nRECOMMENDED MOVES")
            advice.actions.forEachIndexed { index, action -> append("\n").append(index + 1).append(". ").append(action) }
            append("\n\nThese are recommendations, not packet shaping or a guaranteed speed boost.")
        }
        show(report)
    }
    private fun openVpnSuper() {
        val apps = packageManager.getInstalledApplications(PackageManager.GET_META_DATA)
        val match = apps.firstOrNull { app ->
            val label = packageManager.getApplicationLabel(app).toString().lowercase()
            label.contains("vpn super") || app.packageName.lowercase().contains("vpn.super")
        }
        val launch = match?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
        if (launch != null) runCatching { startActivity(launch) }
            .onFailure { show("Could not open VPN Super: " + it.message) }
        else show("VPN Super was not found among launchable apps. Open it manually, connect there, then return to PAWNY.")
    }
    private fun openExternal(url:String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { show("Unable to open provider page: " + (it.message ?: "No browser available")) }
    }
    private fun dp(n:Int) = (n * resources.displayMetrics.density).toInt()
    private fun shape(color:Int,radius:Int) = GradientDrawable().apply { setColor(color); cornerRadius = dp(radius).toFloat() }
    private fun glassShape() = GradientDrawable(
        GradientDrawable.Orientation.TL_BR,
        if (lightTheme) intArrayOf(0xE8FFFFFF.toInt(), 0xD9F7F3FF.toInt(), 0xE0EDE5FF.toInt())
        else intArrayOf(0xD43F2B5D.toInt(), 0xC51B1230.toInt(), 0xD33A235B.toInt())
    ).apply {
        cornerRadius = dp(27).toFloat()
        setStroke(dp(1), if (lightTheme) 0x806B55A0.toInt() else 0x8A9B79D0.toInt())
    }
    private fun txt(s:String,size:Float,color:Int,bold:Boolean) = TextView(this).apply {
        text=s; textSize=size; setTextColor(color); includeFontPadding=true
        if (bold) setTypeface(typeface,Typeface.BOLD)
    }
    private fun card(root:LinearLayout) = LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL
        setPadding(dp(19),dp(19),dp(19),dp(15))
        background=glassShape()
        elevation=dp(11).toFloat()
        clipToOutline=true
        layoutParams=LinearLayout.LayoutParams(-1,-2).apply {
            bottomMargin=dp(17)
            leftMargin=dp(1)
            rightMargin=dp(1)
        }
    }.also { root.addView(it) }
    private fun section(title:String,sub:String) = LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL
        addView(txt(title,13f,accent,true).apply { letterSpacing = 0.075f })
        addView(txt(sub,10f,muted,false).apply {
            letterSpacing = 0.015f
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0,dp(4),0,dp(13))
        })
    }
    private fun btn(s:String,color:Int,action:()->Unit) = Button(this).apply {
        text=s; textSize=13f; isAllCaps=false; typeface=Typeface.create("sans-serif-medium",Typeface.BOLD)
        setTextColor(white)
        // Monochrome liquid-glass control: action importance is conveyed by typography,
        // not a purple fill. Keep the surface translucent over the animated scene.
        background=GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (lightTheme) intArrayOf(0xBFFFFFFF.toInt(),0x88E8EDF5.toInt())
            else intArrayOf(0x66FFFFFF,0x331D2433)
        ).apply {
            cornerRadius=dp(18).toFloat()
            setStroke(dp(1),if(lightTheme) 0x88747B8A.toInt() else 0x66FFFFFF)
        }
        minHeight=dp(50); stateListAnimator=null; elevation=dp(2).toFloat()
        setPadding(dp(14),0,dp(14),0)
        layoutParams=LinearLayout.LayoutParams(-1,dp(51)).apply { bottomMargin=dp(9) }
        setOnTouchListener { view,event ->
            when(event.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> view.alpha=0.72f
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> view.alpha=1f
            }
            false
        }
        setOnClickListener { action() }
    }
    private fun selectGame() {
        val pm=packageManager
        val launchable=pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName)!=null && it.packageName!=packageName }
        val games=launchable.filter { it.category==ApplicationInfo.CATEGORY_GAME }
        val choices=(games.ifEmpty { launchable }).sortedBy { pm.getApplicationLabel(it).toString().lowercase() }
        if(choices.isEmpty()) { show("No launchable apps found. Install a game and try again."); return }
        AlertDialog.Builder(this).setTitle(if(games.isEmpty()) "Select game / app" else "Select game")
            .setItems(choices.map { pm.getApplicationLabel(it).toString() }.toTypedArray()) { _,i ->
                val a=choices[i]; gaming.selectGame(a.packageName,pm.getApplicationLabel(a).toString())
                show("Gaming target selected: " + pm.getApplicationLabel(a))
            }.setNegativeButton("Cancel",null).show()
    }
    private fun connectTunnel() = worker.execute {
        try {
            check(vault.exists()) { "Import a WireGuard .conf profile first." }
            engine.connect(vault.read())
            show(if(engine.state()==Tunnel.State.UP)
                "WireGuard interface is UP. Verify the remote peer handshake and internet traffic before relying on it.\n\n" + NetworkMonitor.report(this)
            else "The backend did not report an active tunnel.")
            setVpnToggle(engine.state() == Tunnel.State.UP)
            showVpnState()
        } catch(e:Exception) {
            setVpnToggle(false)
            show("Connect failed: " + (e.message ?: e.javaClass.simpleName))
        }
    }

    private fun setVpnToggle(checked: Boolean) = runOnUiThread {
        if (!::vpnToggle.isInitialized) return@runOnUiThread
        syncingVpnToggle = true
        vpnToggle.isChecked = checked
        syncingVpnToggle = false
    }

    private fun checkVpnEgress() = worker.execute {
        show("Checking current VPN route, DNS configuration, IPv6 reachability and WireGuard peer counters. Nothing is stored.")
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = active?.let { cm.getNetworkCapabilities(it) }
        val link = active?.let { cm.getLinkProperties(it) }
        val vpnTransport = caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
        val dnsServers = link?.dnsServers.orEmpty().mapNotNull { it.hostAddress }.distinct()
        val ipv6Configured = link?.linkAddresses.orEmpty().any { it.address is java.net.Inet6Address }
        val ipv6DefaultRoute = link?.routes.orEmpty().any {
            it.destination.address is java.net.Inet6Address && it.destination.prefixLength == 0
        }
        fun publicIp(url: String, requireV6: Boolean): String? = runCatching {
            val connection = java.net.URL(url).openConnection() as javax.net.ssl.HttpsURLConnection
            connection.connectTimeout = 4500
            connection.readTimeout = 4500
            connection.requestMethod = "GET"
            connection.useCaches = false
            try {
                val ip = connection.inputStream.bufferedReader().use { it.readText().trim() }
                require(Regex("^[0-9a-fA-F:.]{3,45}$").matches(ip)) { "Unexpected public-IP response" }
                if (requireV6) require(ip.contains(':')) { "Endpoint did not return an IPv6 address" }
                ip
            } finally { connection.disconnect() }
        }.getOrNull()
        val ipv4 = publicIp("https://api.ipify.org", false)
        val ipv6 = if (ipv6Configured || ipv6DefaultRoute) publicIp("https://api6.ipify.org", true) else null
        val peers = runCatching { engine.peerHealth() }.getOrDefault(emptyList())
        val peerReport = if (peers.isEmpty()) {
            "WireGuard peers: no live peer counters available (tunnel down, no configured peers, or backend unavailable)."
        } else buildString {
            append("WIREGUARD PEER HEALTH • ").append(peers.size).append(" peer(s)\n")
            peers.forEachIndexed { index, peer ->
                val age = if (peer.latestHandshakeEpochMillis <= 0L) "Never recorded"
                    else ((System.currentTimeMillis() - peer.latestHandshakeEpochMillis).coerceAtLeast(0L) / 1000L).let { seconds ->
                        when {
                            seconds < 60L -> "${seconds}s ago"
                            seconds < 3600L -> "${seconds / 60L}m ago"
                            else -> "${seconds / 3600L}h ${(seconds % 3600L) / 60L}m ago"
                        }
                    }
                append("Peer ").append(index + 1).append(" • last handshake ").append(age)
                    .append(" • RX ").append(AppTrafficMonitor.formatBytes(peer.receivedBytes))
                    .append(" • TX ").append(AppTrafficMonitor.formatBytes(peer.transmittedBytes)).append("\n")
            }
        }
        val dnsResult = runCatching { DnsProbe.run() }.getOrNull()
        val report = buildString {
            append("ROUTE & VPN SECURITY CHECK\n\n")
            append("Android VPN transport: ").append(if (vpnTransport) "detected" else "not detected").append("\n")
            append("IPv4 public egress: ").append(ipv4 ?: "Unavailable").append("\n")
            append("IPv6 configured: ").append(if (ipv6Configured) "yes" else "no").append("\n")
            append("IPv6 default route: ").append(if (ipv6DefaultRoute) "yes" else "no").append("\n")
            append("IPv6 public egress: ").append(ipv6 ?: if (ipv6Configured || ipv6DefaultRoute) "Unreachable / blocked" else "No active IPv6 route").append("\n")
            append("Configured DNS servers: ").append(dnsServers.takeIf { it.isNotEmpty() }?.joinToString() ?: "Unavailable").append("\n\n")
            append(peerReport).append("\n")
            append(dnsResult?.asText() ?: "System DNS query test unavailable.")
            append("\n\nPublic IPs are transient diagnostics and are not saved. DNS server configuration and a successful DNS query do not prove absence of DNS leaks; compare results with and without the PAWNY tunnel. IPv6 reachability is tested separately and does not by itself prove leak protection.")
        }
        show(report)
    }

    private fun reconnectWireGuard() = worker.execute {
        val consent = VpnService.prepare(this)
        if (consent != null) {
            show("Android VPN permission is not active. Turn on PAWNY WireGuard first and approve Android's VPN prompt.")
            return@execute
        }
        val result = runCatching {
            check(vault.exists()) { "Import a WireGuard profile first." }
            check(engine.state() == Tunnel.State.UP) { "PAWNY WireGuard is not currently active. Connect it before using reconnect." }
            engine.disconnect()
            Thread.sleep(500L)
            engine.connect(vault.read())
            check(engine.state() == Tunnel.State.UP) { "WireGuard backend did not return to UP state." }
            "PAWNY WireGuard reconnect command completed. Now run the VPN egress check; interface UP alone is not proof of peer health."
        }
        show(result.getOrElse { "Reconnect failed: " + (it.message ?: it.javaClass.simpleName) })
        setVpnToggle(result.isSuccess)
        showVpnState()
    }

    private fun showVpnState() = runOnUiThread {
        vpnStatus.text = runCatching {
            if (vault.exists()) "SELECTED  •  ${vault.selectedName()}  •  ${vault.names().size} saved profile(s)  •  encrypted locally"
            else "NO PROFILE IMPORTED  •  Import a WireGuard .conf file"
        }.getOrElse { "PROFILE VAULT ERROR  •  ${it.message ?: it.javaClass.simpleName}" }
    }
    private fun refreshDashboard() = worker.execute {
        recordNetworkHistory()
        val state=runCatching { engine.state().name }.getOrDefault("UNKNOWN")
        setVpnToggle(state == Tunnel.State.UP.name)
        val profileSummary = runCatching {
            if (vault.exists()) "${vault.selectedName()} (${vault.names().size} saved)" else "Not imported"
        }.getOrElse { "Vault unavailable: ${it.message ?: it.javaClass.simpleName}" }
        val dashboard = buildString {
            append("CONNECTION HEALTH")
            append("\nPAWNY WIREGUARD  ").append(state)
            append("\nACTIVE PROFILE   ").append(profileSummary)
            append("\nGAMING MODE      ").append(if (gaming.isActive) "ON" else "OFF")
            append("\nSELECTED GAME    ").append(gaming.selectedLabel ?: "Not selected")
            append("\n\n").append(NetworkMonitor.report(this@MainActivity))
        }
        show(dashboard)
        showVpnState()
    }

    private fun measureThroughput() = worker.execute {
        val beforeRx = android.net.TrafficStats.getTotalRxBytes()
        val beforeTx = android.net.TrafficStats.getTotalTxBytes()
        if (beforeRx < 0L || beforeTx < 0L) {
            show("Device-wide traffic counters are unavailable on this Android build.")
            return@execute
        }
        show("Measuring actual device traffic for 5 seconds… Keep normal network activity running.")
        Thread.sleep(5_000L)
        val afterRx = android.net.TrafficStats.getTotalRxBytes()
        val afterTx = android.net.TrafficStats.getTotalTxBytes()
        if (afterRx < beforeRx || afterTx < beforeTx) {
            show("Traffic counters reset during measurement. Retry the 5-second test.")
            return@execute
        }
        val down = (afterRx - beforeRx) / 5.0
        val up = (afterTx - beforeTx) / 5.0
        fun rate(bytesPerSecond: Double): String {
            val bits = bytesPerSecond * 8.0
            return if (bits >= 1_000_000.0) "%.2f Mbps".format(java.util.Locale.US, bits / 1_000_000.0)
            else "%.0f Kbps".format(java.util.Locale.US, bits / 1_000.0)
        }
        show("LIVE DEVICE TRAFFIC • 5 SECOND SAMPLE\n\nDownload: ${rate(down)}\nUpload: ${rate(up)}\n\nThese are measured device-wide traffic rates during the sample, not maximum line speed or a carrier speed test.")
    }


    private fun recordNetworkHistory() {
        val store = getSharedPreferences("pawny_network_history", MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val last = store.getLong("last_saved_at", 0L)
        if (!NetworkHistoryPolicy.shouldRecord(now, last)) return
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        val active = cm.activeNetwork
        val caps = active?.let { runCatching { cm.getNetworkCapabilities(it) }.getOrNull() }
        val transport = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Mobile"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true -> "VPN"
            active == null -> "Offline"
            else -> "Other"
        }
        NetworkMemory.record(
            this, transport,
            runCatching { cm.isActiveNetworkMetered }.getOrDefault(true),
            caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true,
            caps?.linkDownstreamBandwidthKbps ?: 0
        )
        NetworkMemory.sampleDeviceTraffic(this, now)
        val all = runCatching { org.json.JSONArray(store.getString("entries", "[]") ?: "[]") }
            .getOrDefault(org.json.JSONArray())
        all.put(org.json.JSONObject().put("at", now).put("transport", transport)
            .put("validated", caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true)
            .put("metered", runCatching { cm.isActiveNetworkMetered }.getOrDefault(true))
            .put("downKbps", caps?.linkDownstreamBandwidthKbps ?: 0))
        val bounded = org.json.JSONArray()
        val first = (all.length() - NetworkHistoryPolicy.MAX_ENTRIES).coerceAtLeast(0)
        for (i in first until all.length()) bounded.put(all.getJSONObject(i))
        store.edit().putLong("last_saved_at", now).putString("entries", bounded.toString()).apply()
    }

    private fun showNetworkHistory() {
        val all = runCatching {
            org.json.JSONArray(getSharedPreferences("pawny_network_history", MODE_PRIVATE).getString("entries", "[]") ?: "[]")
        }.getOrDefault(org.json.JSONArray())
        if (all.length() == 0) {
            show("NETWORK HISTORY\nNo snapshots yet. Keep the dashboard active to collect a lightweight snapshot about once per minute.")
            return
        }
        val report = buildString {
            append("NETWORK HISTORY • LAST ").append(all.length()).append(" SNAPSHOTS\n")
            append("Local observations, not carrier billing records.\n\n")
            for (i in all.length() - 1 downTo 0) {
                val item = all.optJSONObject(i) ?: continue
                val stamp = java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault())
                    .format(java.util.Date(item.optLong("at")))
                append(stamp).append(" • ").append(item.optString("transport")).append(" • ")
                append(if (item.optBoolean("validated")) "Internet OK" else "Unvalidated").append(" • ")
                append(if (item.optBoolean("metered")) "Metered" else "Unmetered/unknown")
                val rate = item.optInt("downKbps")
                if (rate > 0) append(" • ~").append(rate).append(" Kbps estimate")
                append("\n")
            }
        }
        show(report)
    }

    private fun showDataBudget() {
        val prefs = getSharedPreferences("pawny_network_memory", MODE_PRIVATE)
        val currentMb = (prefs.getLong("budgetCapBytes", 1024L * 1024L * 1024L) / (1024L * 1024L)).coerceAtLeast(100L)
        val entry = EditText(this).apply {
            hint = "Monthly target in MB (100–100000)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setText(currentMb.toString())
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("MONTHLY DATA BUDGET")
            .setMessage(NetworkMemory.budgetReport(this) + "\n\nSet a local target in MB:")
            .setView(entry)
            .setPositiveButton("Save target") { _, _ ->
                val mb = entry.text.toString().toLongOrNull()
                if (mb == null) show("Enter a valid monthly budget between 100 MB and 100,000 MB.")
                else runCatching { NetworkMemory.setBudgetMb(this, mb) }
                    .onSuccess { show(NetworkMemory.budgetReport(this)) }
                    .onFailure { show(it.message ?: "Unable to save data budget.") }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun runStreamDiagnostics() = worker.execute {
        show("STREAM MODE • checking connection stability. This does not inspect third-party player buffers.")
        val rxBefore = android.net.TrafficStats.getTotalRxBytes()
        val txBefore = android.net.TrafficStats.getTotalTxBytes()
        val tcp = runCatching { NetworkProbe.run("1.1.1.1", 443, 4, 2200) }.getOrNull()
        val dns = runCatching { UdpDnsProbe.run("1.1.1.1", 53, 4, 1500) }.getOrNull()
        Thread.sleep(4_000L)
        val rxAfter = android.net.TrafficStats.getTotalRxBytes()
        val txAfter = android.net.TrafficStats.getTotalTxBytes()
        val report = buildString {
            append("STREAM MODE • CONNECTION DIAGNOSTICS\n\n")
            append(tcp?.asText() ?: "TCP reachability unavailable").append("\n\n")
            append(dns?.asText() ?: "UDP DNS response test unavailable").append("\n\n")
            if (rxBefore >= 0L && txBefore >= 0L && rxAfter >= rxBefore && txAfter >= txBefore) {
                append("Observed device traffic during 4 seconds: RX ")
                    .append(AppTrafficMonitor.formatBytes(rxAfter - rxBefore))
                    .append(" • TX ").append(AppTrafficMonitor.formatBytes(txAfter - txBefore))
            } else append("Observed device traffic counters unavailable.")
            append("\n\nThis is a connection diagnostic, not a streaming-app buffer measurement or pure packet-loss test.")
        }
        show(report)
    }

    private fun show(message:String) = runOnUiThread { status.text=message }

    override fun onStart() {
        super.onStart()
        historyHandler.removeCallbacks(historyRecorder)
        historyHandler.post(historyRecorder)
        backdrop?.setMotionEnabled(getSharedPreferences("pawny_visuals", MODE_PRIVATE).getBoolean("motion_enabled", true))
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        if (networkCallback == null) {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) { refreshDashboard() }
                override fun onLost(network: Network) { refreshDashboard() }
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    refreshDashboard()
                }
            }
            networkCallback = callback
            runCatching { cm.registerDefaultNetworkCallback(callback) }
                .onFailure { show("Live network monitoring unavailable: ${it.message}") }
        }
    }

    override fun onStop() {
        historyHandler.removeCallbacks(historyRecorder)
        backdrop?.setMotionEnabled(false)
        val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
        networkCallback?.let { callback -> runCatching { cm.unregisterNetworkCallback(callback) } }
        networkCallback = null
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pawny_selected_section", selectedSection)
        if (::pageScroll.isInitialized) outState.putInt("pawny_scroll_y", pageScroll.scrollY)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (::gaming.isInitialized) gaming.restoreScreenFlag(this)
        if (::permissionsStatus.isInitialized) permissionsStatus.text = permissionSummary()
        if (::engine.isInitialized) refreshDashboard()
    }
    override fun onDestroy() { historyHandler.removeCallbacks(historyRecorder); backdrop?.setMotionEnabled(false); worker.shutdown(); super.onDestroy() }
}
