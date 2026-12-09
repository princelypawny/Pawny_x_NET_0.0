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

    fun hasNotificationPolicyAccess(): Boolean = notifications.isNotificationPolicyAccessGranted

    fun start(activity: Activity): String {
        if (!isActive) {
            val edit = prefs.edit().putBoolean(KEY_ACTIVE, true).putLong(KEY_STARTED_AT, System.currentTimeMillis())
            if (hasNotificationPolicyAccess()) {
                edit.putInt(KEY_PREVIOUS_FILTER, notifications.currentInterruptionFilter)
            }
            edit.apply()
        }
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (hasNotificationPolicyAccess()) {
            runCatching { notifications.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY) }
            return "Gaming Mode ON • screen kept awake • Priority Do Not Disturb enabled."
        }
        return "Gaming Mode ON • screen kept awake. Grant Notification Policy access to enable optional Priority Do Not Disturb."
    }

    fun stop(activity: Activity): String {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (isActive && hasNotificationPolicyAccess()) {
            val previous = prefs.getInt(KEY_PREVIOUS_FILTER, NotificationManager.INTERRUPTION_FILTER_ALL)
            runCatching { notifications.setInterruptionFilter(previous) }
        }
        prefs.edit().putBoolean(KEY_ACTIVE, false).remove(KEY_STARTED_AT).remove(KEY_PREVIOUS_FILTER).apply()
        return "Gaming Mode OFF • previous Do Not Disturb setting restored where Android allowed it."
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
    }
}
