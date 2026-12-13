package com.eversorhn.laun.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eversorhn.laun.data.IconPackInfo
import com.eversorhn.laun.data.IconPackRepository
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** True when Launcher is the current HOME app. */
internal fun isDefaultLauncher(context: Context): Boolean {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
    val info = context.packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
    return info?.activityInfo?.packageName == context.packageName
}

/** Opens the system's default-home picker (the role request where available). */
internal fun requestDefaultLauncher(context: Context) {
    val intent = if (android.os.Build.VERSION.SDK_INT >= 29) {
        val rm = context.getSystemService(android.app.role.RoleManager::class.java)
        if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_HOME) && !rm.isRoleHeld(android.app.role.RoleManager.ROLE_HOME)) {
            rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_HOME)
        } else Intent(Settings.ACTION_HOME_SETTINGS)
    } else Intent(Settings.ACTION_HOME_SETTINGS)
    runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

/** Opens the clock app's alarm list; falls back silently if none handles it. */
internal fun openAlarms(context: Context) {
    runCatching { context.startActivity(Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Opens the system battery screen. */
internal fun openBatterySettings(context: Context) {
    runCatching { context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

/**
 * ICON PACK → ALL APPS: one tap applies an installed icon pack to every app it has an icon for.
 * Per-tile choices (CHOOSE ICON in the tile menu) still work on top. [onPick] gets null for
 * "remove pack icons".
 */
@Composable
internal fun GlobalIconPackDialog(immersiveEnabled: Boolean, onPick: (String?) -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var packs by remember { mutableStateOf<List<IconPackInfo>?>(null) }
    LaunchedEffect(Unit) { packs = withContext(Dispatchers.IO) { IconPackRepository(context).listInstalledPacks() } }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(LaunColors.bg2)
                .border(1.dp, LaunColors.border)
                .padding(20.dp)
        ) {
            Text("ICON PACK FOR ALL APPS", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
            val list = packs
            when {
                list == null -> Text("LOADING…", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, modifier = Modifier.padding(top = 14.dp))
                list.isEmpty() -> Text(
                    "NO ICON PACKS INSTALLED — ANY PACK FOR NOVA/LAWNCHAIR WORKS. LAUNCHER'S OWN GLYPHS: TILE MENU → CHOOSE ICON",
                    color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 14.dp)
                )
                else -> list.forEach { p -> DialogRow(p.label) { onPick(p.packageName) } }
            }
            DialogRow("REMOVE PACK ICONS", dim = true) { onPick(null) }
        }
    }
}

@Composable
private fun DialogRow(text: String, dim: Boolean = false, onClick: () -> Unit) {
    Text(
        text = text,
        color = if (dim) LaunColors.dim else LaunColors.fg,
        fontFamily = MonoFontFamily,
        fontSize = 10.sp,
        letterSpacing = 1.sp,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .border(1.dp, LaunColors.border)
            .clickable(onClick = onClick)
            .padding(12.dp)
    )
}

/** Pulls down the notification shade (swipe down on the home screen). Needs EXPAND_STATUS_BAR,
 *  a normal permission granted at install. StatusBarManager.expandNotificationsPanel() isn't in
 *  the public SDK but is the call every launcher uses; failure is silent. */
@android.annotation.SuppressLint("WrongConstant", "PrivateApi")
internal fun expandNotifications(context: Context) {
    runCatching {
        val sb = context.getSystemService("statusbar") ?: return
        Class.forName("android.app.StatusBarManager").getMethod("expandNotificationsPanel").invoke(sb)
    }
}

/** Explains an opt-in permission before sending the user to Android's settings for it. */
@Composable
internal fun PermissionDialog(title: String, text: String, immersiveEnabled: Boolean, onOpenSettings: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(LaunColors.bg2)
                .border(1.dp, LaunColors.border)
                .padding(20.dp)
        ) {
            Text(title, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
            Text(
                text,
                color = LaunColors.fg,
                fontFamily = com.eversorhn.laun.ui.theme.HeadFontFamily,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 10.dp)
            )
            DialogRow("OPEN SETTINGS") { onOpenSettings(); onDismiss() }
            DialogRow("NOT NOW", dim = true, onClick = onDismiss)
        }
    }
}

/** Opens one of Android's settings pages; falls back to the main settings screen. */
internal fun openSettingsPage(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        .onFailure { runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
}

/** Yes/no question in Launcher's dialog style. */
@Composable
internal fun ConfirmDialog(title: String, text: String, confirmLabel: String, immersiveEnabled: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(LaunColors.bg2)
                .border(1.dp, LaunColors.border)
                .padding(20.dp)
        ) {
            Text(title, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
            Text(
                text,
                color = LaunColors.fg,
                fontFamily = com.eversorhn.laun.ui.theme.HeadFontFamily,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp, bottom = 10.dp)
            )
            DialogRow(confirmLabel, onClick = onConfirm)
            DialogRow("CANCEL", dim = true, onClick = onDismiss)
        }
    }
}
