package com.eversorhn.laun.data

import androidx.compose.ui.graphics.ImageBitmap

data class AppInfo(
    /** The app's identity everywhere in Launcher (slots, colors, names, hidden list): the plain
     *  package name for the user's own profile, "package@serial" for an app in another profile
     *  (work profile, Private Space) — the same app can be installed in both. */
    val packageName: String,
    val label: String,
    val icon: ImageBitmap,
    /** The launcher activity's class name, resolved once up front. */
    val activityName: String = "",
    /** True when [icon] came from a chosen icon-pack drawable rather than the app's real icon —
     *  a tile for this app shows that icon regardless of the global "app icons instead of name"
     *  setting, since picking one specific icon is the whole point of overriding it. */
    val iconOverridden: Boolean = false,
    /** The real Android package name (same as [packageName] for the user's own profile). */
    val realPackage: String = packageName,
    /** The profile the app belongs to; null = the user's own profile. */
    val user: android.os.UserHandle? = null
) {
    val isOtherProfile: Boolean get() = user != null
}
