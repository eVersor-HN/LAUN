package com.eversorhn.laun.data

import android.app.ActivityOptions
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Process
import android.os.UserManager
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** 28dp tile icon at up to xxxhdpi (~4x) plus headroom — plenty for a sharp render. */
private const val ICON_SIZE_PX = 128

/** Debug-only: set by MainActivity's debug_sandbox extra so stress tests can't launch apps. */
@Volatile internal var debugBlockLaunches = false

/**
 * The installed-app list, read through [LauncherApps] — the platform's launcher API. Unlike a
 * plain PackageManager query it covers every profile the user has (work profile, Private Space),
 * gives profile-badged icons, and launches apps across profiles.
 */
class InstalledAppsRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager = context.getSystemService(UserManager::class.java)

    suspend fun loadApps(): List<AppInfo> = withContext(Dispatchers.Default) {
        val me = Process.myUserHandle()
        val entries: List<LauncherActivityInfo> = userManager.userProfiles.flatMap { user ->
            // A locked Private Space / paused work profile simply returns nothing.
            runCatching { launcherApps.getActivityList(null, user) }.getOrDefault(emptyList())
        }.distinctBy { it.componentName.packageName + "@" + it.user.hashCode() }

        // Label + icon loading is the slow part of cold start, and each app is independent, so
        // it's fanned out across Dispatchers.Default's worker threads in chunks.
        val chunkSize = maxOf(8, entries.size / (Runtime.getRuntime().availableProcessors() * 2).coerceAtLeast(1))
        coroutineScope {
            entries.chunked(chunkSize).map { chunk ->
                async {
                    chunk.map { info ->
                        val pkg = info.componentName.packageName
                        val own = info.user == me
                        AppInfo(
                            packageName = if (own) pkg else "$pkg@${userManager.getSerialNumberForUser(info.user)}",
                            label = info.label.toString(),
                            // Other profiles get Android's own profile badge on the icon.
                            icon = (if (own) info.getIcon(0) else info.getBadgedIcon(0))
                                .toBitmap(width = ICON_SIZE_PX, height = ICON_SIZE_PX).asImageBitmap(),
                            activityName = info.componentName.className,
                            realPackage = pkg,
                            user = if (own) null else info.user
                        )
                    }
                }
            }.awaitAll()
        }
            .flatten()
            .sortedBy { it.label.lowercase() }
    }

    /** Starts the app's launcher activity in its own profile, skipping Android's default open
     *  animation (pure added latency between the tap and something useful appearing). */
    fun launch(app: AppInfo) {
        if (debugBlockLaunches) return
        val options = ActivityOptions.makeCustomAnimation(context, 0, 0).toBundle()
        runCatching {
            launcherApps.startMainActivity(
                ComponentName(app.realPackage, app.activityName), app.user ?: Process.myUserHandle(), null, options
            )
        }.onFailure {
            // Fallback for an activity that vanished since the list was loaded.
            context.packageManager.getLaunchIntentForPackage(app.realPackage)?.let { intent ->
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(intent, options) }
            }
        }
    }

    /** Opens Android's app-info page for [app] (in its own profile). */
    fun openAppInfo(app: AppInfo) {
        if (debugBlockLaunches) return
        runCatching {
            launcherApps.startAppDetailsActivity(ComponentName(app.realPackage, app.activityName), app.user ?: Process.myUserHandle(), null, null)
        }
    }

    /** App shortcuts ("New message", "Selfie", …). Android only hands these to the current
     *  default launcher, so this is empty until Launcher is set as home. */
    fun shortcuts(app: AppInfo): List<ShortcutInfo> = runCatching {
        if (!launcherApps.hasShortcutHostPermission()) return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(app.realPackage)
            .setQueryFlags(
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED
            )
        (launcherApps.getShortcuts(query, app.user ?: Process.myUserHandle()) ?: emptyList())
            .filter { it.isEnabled }
            .sortedWith(compareBy({ !it.isDeclaredInManifest }, { it.rank }))
            .take(5)
    }.getOrDefault(emptyList())

    fun startShortcut(shortcut: ShortcutInfo) {
        if (debugBlockLaunches) return
        runCatching { launcherApps.startShortcut(shortcut, null, null) }
    }
}
