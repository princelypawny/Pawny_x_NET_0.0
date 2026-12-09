package com.pawny.network

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.view.WindowManager

/**
 * Gaming session helper. It does not claim to boost radio signal or reserve carrier bandwidth.
 * It keeps the game screen awake and optionally applies Android's user-authorized Priority DND.
 */
class GamingModeController(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("gaming_mode", Context.MODE_PRIVATE)
    private val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    val isActive: Boolean get() = prefs.getBoolean(KEY_ACTIVE, false)
    val selectedPackage: String? get() = prefs.getString(KEY_PACKAGE, null)
    val selectedLabel: String? get() = prefs.getString(KEY_LABEL, null)
    val startedAtMillis: Long get() = prefs.getLong(KEY_STARTED_AT, 0L)

    fun selectGame(packageName: String, label: String) {
        require(packageName.isNotBlank() && label.isNotBlank())
        prefs.edit().putString(KEY_PACKAGE, packageName).putString(KEY_LABEL, label).apply()
    }

    fun hasNotificationPolicyAccess(): Boolean =
        runCatching { notifications.isNotificationPolicyAccessGranted }.getOrDefault(false)

    @Synchronized
    private fun restorePendingDnd(): Boolean {
        if (!prefs.getBoolean(KEY_DND_CHANGED, false)) return true
        if (!hasNotificationPolicyAccess()) return false
        val previous = prefs.getInt(KEY_PREVIOUS_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
        val restored = runCatching { notifications.setInterruptionFilter(previous) }.isSuccess
        if (restored) {
            prefs.edit().putBoolean(KEY_DND_CHANGED, false).remove(KEY_PREVIOUS_FILTER).apply()
        }
        return restored
    }

    @Synchronized
    fun start(activity: Activity): String {
        if (!isActive) {
            restorePendingDnd()
            prefs.edit()
                .putBoolean(KEY_ACTIVE, true)
                .putLong(KEY_STARTED_AT, System.currentTimeMillis())
                .apply()
        }
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        if (!hasNotificationPolicyAccess()) {
            return "Gaming Mode ON • screen kept awake. Grant Notification Policy access to enable optional Priority Do Not Disturb."
        }
        if (prefs.getBoolean(KEY_DND_CHANGED, false)) {
            return "Gaming Mode ON • screen kept awake. Previous DND setting is awaiting restoration; no new DND change was made."
        }

        val previous = runCatching { notifications.currentInterruptionFilter }.getOrNull()
            ?: return "Gaming Mode ON • screen kept awake. Android did not provide the current DND setting."
        // Persist the recovery snapshot before changing system state. If Android kills the
        // process between these operations, Stop can still restore the user's previous filter.
        val snapshotSaved = prefs.edit()
            .putInt(KEY_PREVIOUS_FILTER, previous)
            .putBoolean(KEY_DND_CHANGED, true)
            .commit()
        if (!snapshotSaved) {
            return "Gaming Mode ON • screen kept awake. Could not save the previous DND setting, so DND was not changed."
        }
        val changed = runCatching {
            notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        }.isSuccess
        if (changed) {
            return "Gaming Mode ON • screen kept awake • Priority Do Not Disturb enabled."
        }
        restorePendingDnd()
        return "Gaming Mode ON • screen kept awake. Android did not allow the DND change."
    }

    @Synchronized
    fun stop(activity: Activity): String {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val hadPendingDnd = prefs.getBoolean(KEY_DND_CHANGED, false)
        val restored = restorePendingDnd()
        prefs.edit().putBoolean(KEY_ACTIVE, false).remove(KEY_STARTED_AT).apply()
        return if (!hadPendingDnd || restored) {
            "Gaming Mode OFF • previous Do Not Disturb setting restored where Android allowed it."
        } else {
            "Gaming Mode OFF • DND restoration is pending. Grant Notification Policy access and press Stop again to restore it."
        }
    }

    fun restoreScreenFlag(activity: Activity) {
        if (isActive) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    companion object {
        private const val KEY_ACTIVE = "active"
        private const val KEY_PACKAGE = "game_package"
        private const val KEY_LABEL = "game_label"
        private const val KEY_STARTED_AT = "started_at"
        private const val KEY_PREVIOUS_FILTER = "previous_filter"
        private const val KEY_DND_CHANGED = "dnd_changed"
    }
}
