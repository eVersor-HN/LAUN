package com.eversorhn.laun.data

import android.accessibilityservice.AccessibilityService
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.os.Process
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/*
 * Opt-in system integrations. Each needs a permission the user grants by hand in Android's own
 * settings — Launcher never asks for them up front, only when the matching option is switched on,
 * with an explanation first.
 */

/**
 * DOUBLE TAP TO LOCK. Locking the screen from a normal app needs either device-admin (which also
 * disables fingerprint unlock for that lock) or an accessibility service's GLOBAL_ACTION_LOCK_SCREEN.
 * This service does nothing else: it reads no screen content and listens to no events.
 */
class LockScreenService : AccessibilityService() {
    override fun onServiceConnected() {
        instance = this
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        instance = null
        return super.onUnbind(intent)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    companion object {
        @Volatile private var instance: LockScreenService? = null

        /** Locks the screen; false if the service isn't enabled (or Android < 9). */
        fun lock(): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return false
            return instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
        }

        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val me = ComponentName(context, LockScreenService::class.java).flattenToString()
            return enabled.split(':').any { it.equals(me, ignoreCase = true) }
        }
    }
}

/**
 * NOTIFICATION DOTS. Only the package names of active notifications are kept (as counts) — never
 * their content.
 */
class BadgeListenerService : NotificationListenerService() {
    override fun onListenerConnected() = refresh()
    override fun onListenerDisconnected() { Badges.counts.value = emptyMap() }
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
        // Status bar ticker: the newest real notification as "APP · TITLE".
        if (sbn == null || sbn.isOngoing || sbn.packageName == packageName) return
        if (sbn.notification.flags and android.app.Notification.FLAG_GROUP_SUMMARY != 0) return
        val app = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        val title = sbn.notification.extras?.getCharSequence(android.app.Notification.EXTRA_TITLE)?.toString().orEmpty()
        val line = (if (title.isNotBlank()) "$app · $title" else app).uppercase().replace('\n', ' ')
        Badges.latest.value = (if (line.length > 30) line.take(29) + "…" else line) to System.currentTimeMillis()
    }
    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        Badges.counts.value = active
            .filter { !it.isOngoing && it.packageName != packageName }
            .groupingBy { it.packageName }
            .eachCount()
    }

    companion object {
        fun isEnabled(context: Context): Boolean =
            androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
    }
}

/** Live notification counts by real package name, fed by [BadgeListenerService]. */
object Badges {
    internal val counts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val state: StateFlow<Map<String, Int>> get() = counts
    /** Newest notification line for the status bar ticker, with its time. */
    val latest = MutableStateFlow<Pair<String, Long>?>(null)
}

/** FILL BY MOST USED — usage access (granted by hand in Android settings). */
object AppUsage {
    fun hasAccess(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Foreground time over the last 30 days, by real package name. Empty without access. */
    fun foregroundTime(context: Context): Map<String, Long> = runCatching {
        val usm = context.getSystemService(UsageStatsManager::class.java)
        val end = System.currentTimeMillis()
        usm.queryAndAggregateUsageStats(end - 30L * 24 * 60 * 60 * 1000, end)
            .mapValues { it.value.totalTimeInForeground }
            .filterValues { it > 0 }
    }.getOrDefault(emptyMap())
}
