package com.eversorhn.laun.ui

import android.Manifest
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.eversorhn.laun.data.AppInfo
import com.eversorhn.laun.data.BUILTIN_ICONS_BY_ID
import com.eversorhn.laun.data.BUILTIN_ICON_PACK
import com.eversorhn.laun.data.IconPackRepository
import com.eversorhn.laun.data.InstalledAppsRepository
import com.eversorhn.laun.data.LauncherPrefs
import com.eversorhn.laun.ui.theme.LaunColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Render size for a built-in glyph rasterized onto a tile — same as a real app icon's. */
private const val BUILTIN_ICON_BITMAP_PX = 128

/** Reads the current system wallpaper; requires READ_EXTERNAL_STORAGE to be granted first. */
private suspend fun loadWallpaperBitmap(context: Context): ImageBitmap? =
    withContext(Dispatchers.Default) {
        try {
            WallpaperManager.getInstance(context).drawable?.toBitmap()?.asImageBitmap()
        } catch (e: Exception) {
            null
        }
    }

/** Sets the real system (home screen) wallpaper to solid black — for OLED power savings when the
 *  user explicitly picks the OLED BLACK background option, and automatically whenever the real
 *  wallpaper isn't shown in-app, so switching away to another app never flashes the actual system
 *  wallpaper underneath (see the showWallpaper LaunchedEffect below). */
/** Debug-only kill switch (see MainActivity's debug extras) so automated UI stress tests can't
 *  overwrite the test device's real wallpaper by randomly picking OLED BLACK. */
@Volatile internal var debugBlockSystemWallpaper = false

private suspend fun setSystemWallpaperBlack(context: Context) {
    if (debugBlockSystemWallpaper) return
    withContext(Dispatchers.IO) {
        try {
            val bmp = android.graphics.Bitmap.createBitmap(2, 2, android.graphics.Bitmap.Config.ARGB_8888)
            bmp.eraseColor(android.graphics.Color.BLACK)
            WallpaperManager.getInstance(context).setBitmap(bmp)
            bmp.recycle()
        } catch (e: Exception) {
            // Best-effort — the in-app OLED BLACK background still applies even if this fails.
        }
    }
}

/**
 * Root screen — direct port of demo.html's #stage: an empty screen you tap to reveal the
 * honeycomb, plus the status bar, settings and color-picker chrome around it.
 *
 * The grid is a fixed set of slots (exactly [com.eversorhn.laun.data.LauncherSettings.hexCount]
 * of them, index-stable). Each slot is either empty (tap it to assign an app) or occupied
 * (tap to launch, long-press to recolor or clear it).
 */
@Composable
fun LauncherScreen(
    prefs: LauncherPrefs,
    onImmersiveEnabledChange: (Boolean) -> Unit,
    resetSignal: Int = 0,
    /** Layout JSON opened with / shared to Launcher, waiting for the user to confirm the import. */
    pendingImport: String? = null,
    onPendingImportDone: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsState by prefs.settings.collectAsState(initial = null)
    val settings = settingsState ?: com.eversorhn.laun.data.LauncherSettings()

    val repository = remember { InstalledAppsRepository(context) }
    var rawApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    // Guards against opening the grid before the first loadApps() resolves — without it, a tap
    // in the first tens of milliseconds after cold start could momentarily render every assigned
    // tile as empty (appsByPackage still empty) before flashing to its real app once loaded.
    var appsLoaded by remember { mutableStateOf(false) }
    val reloadScope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        rawApps = repository.loadApps()
        appsLoaded = true
    }
    // Icon overrides — either a drawable out of an installed icon pack's catalogue, or one of
    // Launcher's own built-in glyphs — resolve to real bitmaps asynchronously, loaded once here per
    // override set and cached by package name, so every consumer downstream sees the swapped icon
    // the same way it already sees renamed labels.
    //
    // Built-in glyphs are vectors, so they're rasterized here in the tile's own accent color (the
    // set was drawn to take the tile color); that's why this also re-runs when tileColors changes.
    val iconPackRepository = remember { IconPackRepository(context) }
    var iconOverrideBitmaps by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(settings.tileIconOverrides, settings.tileColors) {
        iconOverrideBitmaps = settings.tileIconOverrides.mapNotNull { (pkg, override) ->
            val (iconPackPkg, drawableName) = override
            val bitmap = if (iconPackPkg == BUILTIN_ICON_PACK) {
                BUILTIN_ICONS_BY_ID[drawableName]?.let { icon ->
                    val tint = settings.tileColors[pkg]
                        ?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
                        ?: Color.White
                    withContext(Dispatchers.Default) { buildBuiltinIconBitmap(icon, BUILTIN_ICON_BITMAP_PX, tint) }
                }
            } else {
                iconPackRepository.loadIcon(iconPackPkg, drawableName)
            }
            bitmap?.let { pkg to it }
        }.toMap()
    }
    // Custom names (long-press-to-rename in the app picker) and icon-pack overrides applied once
    // here so every consumer downstream — tiles, folders, the picker list itself — sees both
    // automatically.
    val apps = remember(rawApps, settings.customAppNames, iconOverrideBitmaps) {
        rawApps.map { app ->
            val name = settings.customAppNames[app.packageName]
            val icon = iconOverrideBitmaps[app.packageName]
            if (name == null && icon == null) app
            else app.copy(label = name ?: app.label, icon = icon ?: app.icon, iconOverridden = icon != null)
        }
    }

    // Installing/uninstalling an app while Launcher is running (the normal case — you background the
    // launcher to go install something from the Play Store) must update the app-picker and any
    // slot referencing a now-gone package without needing the launcher process to restart.
    //
    // One app update delivers REMOVED + ADDED + REPLACED back to back — each used to start its own
    // full reload of every app and icon, and whichever finished last won, so an older result
    // could overwrite a newer one. Now a new event cancels the pending reload and waits briefly
    // for the burst to settle, so a burst costs one reload and the result is always the latest.
    var reloadJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    fun scheduleReload() {
        reloadJob?.cancel()
        reloadJob = reloadScope.launch {
            kotlinx.coroutines.delay(400)
            rawApps = repository.loadApps()
        }
    }
    DisposableEffect(Unit) {
        // LauncherApps' callback covers installs/updates/removals in every profile.
        val launcherApps = context.getSystemService(android.content.pm.LauncherApps::class.java)
        val callback = object : android.content.pm.LauncherApps.Callback() {
            override fun onPackageRemoved(packageName: String?, user: android.os.UserHandle?) = scheduleReload()
            override fun onPackageAdded(packageName: String?, user: android.os.UserHandle?) = scheduleReload()
            override fun onPackageChanged(packageName: String?, user: android.os.UserHandle?) = scheduleReload()
            override fun onPackagesAvailable(packageNames: Array<out String>?, user: android.os.UserHandle?, replacing: Boolean) = scheduleReload()
            override fun onPackagesUnavailable(packageNames: Array<out String>?, user: android.os.UserHandle?, replacing: Boolean) = scheduleReload()
        }
        launcherApps.registerCallback(callback, android.os.Handler(android.os.Looper.getMainLooper()))
        // A work profile being paused/resumed or Private Space being locked/unlocked shows or
        // hides a whole set of apps at once.
        val profileReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) = scheduleReload()
        }
        val profileFilter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction("android.intent.action.PROFILE_AVAILABLE")
            addAction("android.intent.action.PROFILE_UNAVAILABLE")
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, profileReceiver, profileFilter, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            launcherApps.unregisterCallback(callback)
            context.unregisterReceiver(profileReceiver)
        }
    }

    // manualOpen tracks the ordinary tap-to-reveal/tap-to-close state; isOpen additionally forces
    // true whenever ALWAYS SHOW GRID is on, so the grid simply never has a closed STANDBY state to
    // fall back to. Every write below still only ever touches manualOpen — harmless no-ops while
    // the setting is on, since isOpen stays true regardless of what manualOpen says.
    var manualOpen by remember { mutableStateOf(false) }
    val isOpen = settings.alwaysShowGrid || manualOpen
    var showSettings by remember { mutableStateOf(false) }
    var colorPickerSlot by remember { mutableStateOf<Int?>(null) }
    var iconPickerPackage by remember { mutableStateOf<String?>(null) }
    // Carried straight from HexGrid's onLongPressSlot instead of re-derived via slots.getOrNull(slot)
    // below — that lookup is bounded to liveHexCount and silently came up empty for any pinned tile
    // beyond it (free placement), so picking a color for one did nothing.
    var colorPickerApps by remember { mutableStateOf<List<AppInfo>>(emptyList()) }
    var colorPickerAnchor by remember { mutableStateOf(Offset.Zero) }
    var appPickerSlot by remember { mutableStateOf<Int?>(null) }
    var renameRequest by remember { mutableStateOf<Pair<Int, List<AppInfo>>?>(null) }
    var showGlobalIconPack by remember { mutableStateOf(false) }
    var permissionPrompt by remember { mutableStateOf<String?>(null) }
    var effectRequest by remember { mutableStateOf<String?>(null) }
    // NOTIFICATION DOTS: tile keys of apps (own profile) that currently have notifications.
    val badgeCounts by com.eversorhn.laun.data.Badges.state.collectAsState()
    val badgedKeys = remember(badgeCounts, rawApps, settings.notificationDots) {
        if (!settings.notificationDots) emptySet() else rawApps.filter { it.user == null && (badgeCounts[it.realPackage] ?: 0) > 0 }.map { it.packageName }.toSet()
    }
    var showAppSearch by remember { mutableStateOf(false) }
    var folderSlot by remember { mutableStateOf<Int?>(null) }
    var showHiddenApps by remember { mutableStateOf(false) }
    var showAbout by remember { mutableStateOf(false) }
    var showFaq by remember { mutableStateOf(false) }
    var showLauncherHint by remember { mutableStateOf(false) }
    var showGestureHint by remember { mutableStateOf(false) }
    var showBatteryHint by remember { mutableStateOf(false) }
    // Every overlay in one place, so the two "we came home" resets below (ON_STOP and the
    // singleTask onNewIntent path) can't drift apart again — they previously each listed a
    // different subset and both missed app search and the icon picker entirely, leaving those
    // stuck open after a home gesture.
    // OWN PHONE SCREEN: the phone app's tile (any app that handles "dial") opens Launcher's own
    // phone screen. Closed with every other overlay — HOME used to leave it open.
    var phoneApp by remember { mutableStateOf<com.eversorhn.laun.data.AppInfo?>(null) }
    fun closeAllOverlays() {
        phoneApp = null
        manualOpen = false
        showSettings = false
        colorPickerSlot = null
        iconPickerPackage = null
        appPickerSlot = null
        showAppSearch = false
        folderSlot = null
        showHiddenApps = false
        showAbout = false
        showFaq = false
        showLauncherHint = false
        showGestureHint = false
        showBatteryHint = false
        renameRequest = null
        showGlobalIconPack = false
        effectRequest = null
    }
    // Gated on settingsState (nullable) rather than settings.hasShownDefaultLauncherHint directly —
    // collectAsState's `initial` default (hasShownDefaultLauncherHint = false) would otherwise make
    // this fire on every cold start before the real, already-persisted value loads from DataStore.
    //
    // hintCheckDone guards against this effect re-running when settingsState re-emits after the
    // write below completes — without it, the gesture hint would auto-appear the instant the
    // default-launcher-hint flag finishes writing (milliseconds later), stacking both dialogs at
    // once instead of showing the gesture hint only once the user actually dismisses the first.
    // Each hint's own entry into the next one is handled in its own onDismiss below; this effect
    // only covers first-ever-load and "already saw an earlier hint, never saw a later one" (e.g.
    // updating from a build before that hint existed).
    var hintCheckDone by remember { mutableStateOf(false) }
    LaunchedEffect(settingsState) {
        val loaded = settingsState ?: return@LaunchedEffect
        if (hintCheckDone) return@LaunchedEffect
        hintCheckDone = true
        when {
            !loaded.hasShownDefaultLauncherHint -> {
                showLauncherHint = true
                prefs.setHasShownDefaultLauncherHint(true)
            }
            !loaded.hasShownGestureHint -> {
                showGestureHint = true
                prefs.setHasShownGestureHint(true)
            }
            !loaded.hasShownBatteryHint -> {
                // Only actually shown if not already exempt — no point nagging someone who's
                // already granted it (an OEM default, or set manually before ever seeing this).
                if (!com.eversorhn.laun.data.BatteryOptimization.isIgnoringBatteryOptimizations(context)) {
                    showBatteryHint = true
                }
                prefs.setHasShownBatteryHint(true)
            }
        }
    }

    // Every slider-driven setting is read from a local live copy and written to DataStore only
    // once the drag settles — see rememberLiveSetting for why (one file write per drag instead of
    // one per pixel, and the grid follows the finger instead of the write queue).
    val (liveHexSizeDp, setLiveHexSizeDp) = rememberLiveSetting(settings.hexSizeDp) { prefs.setHexSize(it) }
    val (liveHexCount, setLiveHexCount) = rememberLiveSetting(settings.hexCount) { prefs.setHexCount(it) }
    val (liveTileSpacingDp, setLiveTileSpacingDp) = rememberLiveSetting(settings.tileSpacingDp) { prefs.setTileSpacing(it) }
    val (liveMarginTopDp, setLiveMarginTopDp) = rememberLiveSetting(settings.marginTopDp) { prefs.setMarginTop(it) }
    val (liveMarginBottomDp, setLiveMarginBottomDp) = rememberLiveSetting(settings.marginBottomDp) { prefs.setMarginBottom(it) }
    val (liveMarginStartDp, setLiveMarginStartDp) = rememberLiveSetting(settings.marginStartDp) { prefs.setMarginStart(it) }
    val (liveMarginEndDp, setLiveMarginEndDp) = rememberLiveSetting(settings.marginEndDp) { prefs.setMarginEnd(it) }
    val (liveColorMenuDelayMs, setLiveColorMenuDelayMs) =
        rememberLiveSetting(settings.colorMenuDelayMs) { prefs.setColorMenuDelayMs(it) }
    val (liveMainMenuDelayMs, setLiveMainMenuDelayMs) =
        rememberLiveSetting(settings.mainMenuDelayMs) { prefs.setMainMenuDelayMs(it) }
    val (liveIconSizePercent, setLiveIconSizePercent) = rememberLiveSetting(settings.iconSizePercent) { prefs.setIconSizePercent(it) }
    // FRAME RATE above 60: ask the display for its fast mode while Launcher is on screen (otherwise
    // the system decides, which on many phones means 60 Hz for a launcher).
    val activityForRate = androidx.compose.ui.platform.LocalContext.current as? android.app.Activity
    LaunchedEffect(settings.animationFps) {
        activityForRate?.window?.let { w ->
            val lp = w.attributes
            lp.preferredRefreshRate = if (settings.animationFps > 60) settings.animationFps.toFloat() else 0f
            w.attributes = lp
        }
    }
    // OWN PHONE SCREEN: the phone app's tile (any app that handles "dial") opens Launcher's own
    // phone screen instead; calls still go through Android's phone app.
    val dialerPackages = remember {
        val pm = context.packageManager
        pm.queryIntentActivities(android.content.Intent(android.content.Intent.ACTION_DIAL, android.net.Uri.parse("tel:1")), 0)
            .map { it.activityInfo.packageName }.toSet()
    }
    // UI SOUND for tile taps / menus, from the same synthesized set as the phone keys.
    val uiTones = remember { KeyTones() }
    DisposableEffect(Unit) { onDispose { uiTones.release() } }
    fun uiClick(ch: Char = '5') { if (settings.uiSound > 0) uiTones.play(settings.uiSound, ch) }
    // BOOT launch effect: the app waiting for its flash to finish.
    var launching by remember { mutableStateOf<Pair<com.eversorhn.laun.data.AppInfo, Color>?>(null) }
    // UNDO in Settings: the state from before the latest burst of changes, offered until 5 s of quiet.
    var undoSnapshot by remember { mutableStateOf<String?>(null) }
    var stableSnapshot by remember { mutableStateOf<String?>(null) }
    fun openApp(app: com.eversorhn.laun.data.AppInfo) {
        uiClick()
        if (settings.ownPhoneScreen && app.realPackage in dialerPackages) phoneApp = app
        else if (settings.launchEffect) {
            val col = settings.tileColors[app.packageName]?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: LaunColors.fg
            launching = app to col
        } else repository.launch(app)
    }
    val (liveTouchMagnify, setLiveTouchMagnify) = rememberLiveSetting(settings.touchMagnifyPercent) { prefs.setTouchMagnifyPercent(it) }
    val (liveLabelSize, setLiveLabelSize) = rememberLiveSetting(settings.labelSizePercent) { prefs.setLabelSizePercent(it) }
    val (liveAnimationSpeed, setLiveAnimationSpeed) = rememberLiveSetting(settings.animationSpeed) { prefs.setAnimationSpeed(it) }
    val (liveBackgroundOpacity, setLiveBackgroundOpacity) = rememberLiveSetting(settings.backgroundOpacity) { prefs.setBackgroundOpacity(it) }
    val (liveBackgroundIntensity, setLiveBackgroundIntensity) = rememberLiveSetting(settings.backgroundIntensity) { prefs.setBackgroundIntensity(it) }
    val (liveBackgroundEffectSize, setLiveBackgroundEffectSize) = rememberLiveSetting(settings.backgroundEffectSize) { prefs.setBackgroundEffectSize(it) }
    // Per-slot SIZE (color menu slider) — the whole map is the live value, but only the slot the
    // user is actually dragging gets written back; the others are untouched by definition.
    var pendingTileSizeSlot by remember { mutableStateOf<Int?>(null) }
    val (liveTileSizeOverrides, setLiveTileSizeOverrides) = rememberLiveSetting(settings.tileSizeOverrides) { map ->
        pendingTileSizeSlot?.let { slot -> prefs.setTileSizeOverride(slot, map[slot]) }
    }

    // Whether the grid actually had to shrink tiles below the requested size to keep every
    // tile on screen — tiles must never leave the screen, so this can happen at any live
    // combination of size/count; SettingsSheet shows a hint whenever it's true.
    var didShrinkToFit by remember { mutableStateOf(false) }

    BackHandler(enabled = isOpen && !settings.alwaysShowGrid) { manualOpen = false }

    // Leaving the foreground for ANY reason (home-swipe while a sheet is open, recents, screen
    // off) must land back on a clean, closed home screen next time — otherwise a sheet that was
    // mid-gesture when the activity stopped can come back stuck, unresponsive to input.
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) closeAllOverlays()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Covers the case ON_STOP misses entirely: MainActivity is singleTask and already resumed
    // while sitting on the home screen, so a repeated "go home" gesture redelivers the HOME
    // intent via onNewIntent instead of stopping/restarting the activity — see MainActivity.
    LaunchedEffect(resetSignal) {
        if (resetSignal > 0) closeAllOverlays()
    }

    val appsByPackage = remember(apps) { apps.associateBy { it.packageName } }
    // Every assigned slot with its still-installed apps, keyed by slot index (a fixed lattice
    // cell — see HexGrid's LATTICE). Which slots form the COUNT grid and which are on screen at
    // all depends on the screen, so HexGrid reports both back.
    val slotContents = remember(appsByPackage, settings.slotApps) {
        settings.slotApps.mapValues { (_, pkgs) -> pkgs.mapNotNull { appsByPackage[it] } }.filterValues { it.isNotEmpty() }
    }
    var mainSlotIndices by remember { mutableStateOf<List<Int>?>(null) }
    var renderedSlotIndices by remember { mutableStateOf<Set<Int>?>(null) }
    val slots = remember(slotContents, mainSlotIndices, liveHexCount) {
        (mainSlotIndices ?: (0 until liveHexCount).toList()).map { slotContents[it].orEmpty() }
    }
    val freeformPositions = remember(settings.freeformPositions) {
        settings.freeformPositions.mapValues { (_, xy) -> Offset(xy.first, xy.second) }
    }

    // EXPORT / IMPORT LAYOUT — the whole configuration as one JSON file the user picks.
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) reloadScope.launch {
            val json = prefs.exportJson()
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) } }.isSuccess }
            android.widget.Toast.makeText(context, if (ok) "LAYOUT EXPORTED" else "EXPORT FAILED", android.widget.Toast.LENGTH_SHORT).show()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) reloadScope.launch {
            val json = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } }.getOrNull() }
            val ok = json != null && prefs.importJson(json)
            android.widget.Toast.makeText(context, if (ok) "LAYOUT IMPORTED" else "NOT A LAUNCHER LAYOUT FILE", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    // Off by default — the whole look is built around pure black, so showing the system
    // wallpaper is an opt-in rather than something that silently changes the aesthetic.
    // WallpaperManager.getDrawable() enforces READ_EXTERNAL_STORAGE regardless of the app being
    // the default launcher (confirmed on-device — the documented launcher exemption doesn't
    // hold here), so turning this on requests it the first time, same as any other permission.
    // Both READ_EXTERNAL_STORAGE and READ_MEDIA_IMAGES are needed together: WallpaperManager's
    // own permission check wants the former, but a separate AppOps-level check underneath it
    // wants the latter — confirmed on-device that either one alone isn't enough.
    var wallpaperBitmap by remember { mutableStateOf<ImageBitmap?>(null) }
    val wallpaperPermissions = remember { arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.READ_MEDIA_IMAGES) }
    val wallpaperPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        if (results.values.all { it }) reloadScope.launch { wallpaperBitmap = loadWallpaperBitmap(context) }
    }
    // Keyed on the *loaded* value (null until DataStore has emitted), not `settings.showWallpaper`
    // — that falls back to the default `false` for the first few ms of every cold start, which
    // used to run the "not showing wallpaper → paint the system wallpaper black" branch below
    // before the user's real `true` arrived. The wallpaper then loaded... already black. Waiting
    // for the real value is the only thing that makes "show Android wallpaper" survive a restart.
    val loadedShowWallpaper = settingsState?.showWallpaper
    val loadedOledBlack = settingsState?.let { it.backgroundAnimation == com.eversorhn.laun.data.OLED_BLACK_INDEX }
    LaunchedEffect(loadedShowWallpaper, loadedOledBlack) {
        if (loadedShowWallpaper == null) return@LaunchedEffect
        if (!loadedShowWallpaper) {
            wallpaperBitmap = null
            // Only when OLED BLACK is explicitly picked. This used to run on every cold start
            // whenever the real wallpaper wasn't shown in-app — silently and irreversibly
            // replacing the user's system AND lock-screen wallpaper the moment the app was
            // first opened, and rewriting it (plus a WALLPAPER_CHANGED broadcast to every app)
            // on every process start after that.
            if (loadedOledBlack == true) setSystemWallpaperBlack(context)
        } else if (wallpaperPermissions.all {
                androidx.core.content.ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
            }
        ) {
            wallpaperBitmap = loadWallpaperBitmap(context)
        } else {
            wallpaperPermissionLauncher.launch(wallpaperPermissions)
        }
    }
    // Read through an updated-state holder: the receiver below is registered once, and reading
    // `settings` directly captured the very first composition's value (the not-yet-loaded
    // default, showWallpaper = false) forever — a changed system wallpaper was never reloaded.
    val showWallpaperNow by rememberUpdatedState(settings.showWallpaper)
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context, intent: Intent) {
                if (showWallpaperNow) {
                    reloadScope.launch { wallpaperBitmap = loadWallpaperBitmap(context) }
                }
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver, IntentFilter(Intent.ACTION_WALLPAPER_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { context.unregisterReceiver(receiver) }
    }

    // No system-gesture exclusion: excluding the whole screen made the back gesture work only in
    // a middle band (Android honors at most 200dp of exclusion per edge) and swallowed it — into
    // our own background tap, opening search — above and below. Back now works edge to edge;
    // HexGrid ignores sideways swipes itself, so a back swipe can't trigger anything here.
    // While the grid is open the background steps back so tiles stay the clear foreground.
    val backgroundDim by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (isOpen && settings.backgroundAnimation >= 0) 0.55f else 1f,
        animationSpec = androidx.compose.animation.core.tween(350),
        label = "backgroundDim"
    )
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LaunColors.bg)
    ) {
        val backgroundOpacityFraction = liveBackgroundOpacity / 100f * backgroundDim
        if (settings.backgroundAnimation >= 0) {
            val wallpaperTint = settings.backgroundColor
                ?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
                ?: if (settings.nightShift) rememberNightShiftTint() else Color.White
            AnimatedWallpaper(
                kind = settings.backgroundAnimation,
                opacity = backgroundOpacityFraction,
                intensity = liveBackgroundIntensity / 100f,
                sizeScale = liveBackgroundEffectSize / 100f,
                tint = wallpaperTint,
                maxFps = settings.animationFps,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            val wallpaper = wallpaperBitmap
            if (wallpaper != null) {
                Image(
                    bitmap = wallpaper,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().alpha(backgroundOpacityFraction)
                )
                // A dark scrim keeps the terminal text/tiles readable over whatever the wallpaper is.
                Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))
            }
        }

        // Guards against a real, visible flash on every cold start (or an OEM-triggered process
        // restart mid-gesture — some launchers get relaunched from scratch on a plain app-switch
        // swipe instead of just resuming) where slotApps is already loaded from disk but the
        // installed-app list itself hasn't finished enumerating yet: every slot would briefly
        // render as empty (appsByPackage has nothing to map slotApps' package names to) before
        // snapping to its real content once loadApps() resolves. Skipping the whole grid until
        // then means that gap is just blank background, not a wrong grid correcting itself.
        if (appsLoaded) {
        HexGrid(
            slotContents = slotContents,
            count = liveHexCount,
            hexSizeDp = liveHexSizeDp,
            onPinchSize = { if (!settings.layoutLocked) setLiveHexSizeDp(it) },
            tileColors = settings.tileColors,
            showIcons = settings.showAppIcons,
            iconSizePercent = liveIconSizePercent,
            touchMagnifyPercent = liveTouchMagnify,
            showTileCodes = settings.showTileCodes,
            labelSizePercent = liveLabelSize,
            magnifyEffect = settings.magnifyEffect,
            revealAnimation = settings.revealAnimation,
            animationSpeed = liveAnimationSpeed,
            isOpen = isOpen,
            freePositionMode = settings.freePositionMode,
            freeformAlign = settings.freeformAlign,
            freeformOverlap = settings.freeformOverlap,
            snapMode = settings.snapMode,
            freeTilePlacement = settings.freeTilePlacement,
            onVisibleSlotsChange = { main, rendered -> mainSlotIndices = main; renderedSlotIndices = rendered },
            layoutLocked = settings.layoutLocked,
            folderNames = settings.folderNames,
            freeformPositions = freeformPositions,
            onFreeformPositionChange = { index, pos -> scope.launch { prefs.setFreeformPosition(index, pos.x, pos.y) } },
            colorMenuDelayMs = liveColorMenuDelayMs,
            mainMenuDelayMs = liveMainMenuDelayMs,
            tileSizeOverrides = liveTileSizeOverrides,
            tileSpacingDp = liveTileSpacingDp,
            marginTopDp = liveMarginTopDp,
            marginBottomDp = liveMarginBottomDp,
            marginStartDp = liveMarginStartDp,
            marginEndDp = liveMarginEndDp,
            hideEmptyTiles = settings.hideEmptyTiles,
            onOpen = { if (appsLoaded) manualOpen = true },
            onLongPressSlot = { apps, slotIndex, pos ->
                colorPickerSlot = slotIndex
                colorPickerApps = apps
                colorPickerAnchor = pos
            },
            // Settings opens over the live grid, so every change is visible as it happens.
            onLongPressBackground = { uiClick('#'); showSettings = true; manualOpen = true },
            onSwipeUpBackground = { showAppSearch = true },
            onSwipeDownBackground = { expandNotifications(context) },
            doubleTapEnabled = settings.doubleTapLock,
            onDoubleTapBackground = { if (!com.eversorhn.laun.data.LockScreenService.lock()) permissionPrompt = "lock" },
            badgedKeys = badgedKeys,
            tileEffects = settings.tileEffects,
            onTapEmptySlot = { slotIndex -> if (!settings.layoutLocked) appPickerSlot = slotIndex },
            onLaunch = { app ->
                // Collapse before leaving, not after coming back — otherwise returning via the
                // back gesture (or task switcher) finds the grid still fully open, and its
                // predictive-back preview flashes the open grid over the launched app.
                manualOpen = false
                openApp(app)
            },
            onOpenFolder = { slotIndex, _ -> uiClick('*'); folderSlot = slotIndex },
            onReorderSlots = { from, to ->
                // `to` is normally within the current COUNT-sized visible grid — a plain swap.
                // With free tile placement on, HexGrid can also offer a cell beyond COUNT as a
                // target; landing on an empty one there just pins the tile (an empty cell, so
                // this is still the same two-way swap, just with nothing on the other side).
                // COUNT itself never changes as a side effect of dragging either way.
                scope.launch { prefs.swapSlots(from, to) }
            },
            onShrinkToFitChange = { didShrinkToFit = it },
            modifier = Modifier
                .fillMaxSize()
                // Only follows the system bars' live inset while they're meant to stay visible.
                // In fullscreen mode they're hidden anyway, but Android's own home/app-switch
                // transition animations still show them for a frame or two regardless of our own
                // hide() request — reacting to that transient inset here reflowed every tile's
                // position for that instant (confirmed on-device: tiles visibly jump, snap back
                // once the transition settles), so fullscreen mode ignores system-bar insets
                // entirely instead of chasing their transient state.
                .then(if (!settings.immersiveEnabled) Modifier.systemBarsPadding() else Modifier)
                .padding(vertical = if (settings.hudVisible) 64.dp else 0.dp)
        )
        }

        // A brand-new home screen is pure black with nothing on it — without this, nothing tells
        // a new user that a tap opens the grid. Shown only while no tile has an app yet.
        if (appsLoaded && !isOpen && slotContents.isEmpty()) {
            androidx.compose.material3.Text(
                text = "TAP · OPEN GRID\nSWIPE UP · SEARCH APPS\nHOLD · SETTINGS",
                color = LaunColors.dim,
                fontFamily = com.eversorhn.laun.ui.theme.MonoFontFamily,
                fontSize = androidx.compose.ui.unit.TextUnit(11f, androidx.compose.ui.unit.TextUnitType.Sp),
                letterSpacing = androidx.compose.ui.unit.TextUnit(1.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                lineHeight = androidx.compose.ui.unit.TextUnit(22f, androidx.compose.ui.unit.TextUnitType.Sp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (settings.hudVisible) {
            StatusBar(
                isOpen = isOpen,
                showStatus = settings.hudShowStatus,
                showClock = settings.hudShowClock,
                showClockMillis = settings.hudShowClockMillis,
                showDate = settings.hudShowDate,
                showBattery = settings.hudShowBattery,
                showBatteryPercent = settings.hudShowBatteryPercent,
                showSignal = settings.hudShowSignal,
                showWifi = settings.hudShowWifi,
                showBluetooth = settings.hudShowBluetooth,
                showCursor = settings.hudShowCursor,
                customText = settings.hudCustomText,
                notifyTicker = settings.notifyTicker,
                scale = settings.hudScalePercent / 100f,
                tint = settings.hudColor?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .fillMaxWidth()
                    .then(if (!settings.immersiveEnabled) Modifier.systemBarsPadding() else Modifier)
                    .padding(horizontal = 20.dp, vertical = 20.dp)
            )
        }
        launching?.let { (app, col) ->
            LaunchFlash(app.label, col) { repository.launch(app); launching = null }
        }
    }

    val searchableApps = remember(apps, settings.hiddenApps) {
        if (settings.hiddenApps.isEmpty()) apps else apps.filterNot { it.packageName in settings.hiddenApps }
    }
    val hiddenAppList = remember(apps, settings.hiddenApps) {
        if (settings.hiddenApps.isEmpty()) emptyList() else apps.filter { it.packageName in settings.hiddenApps }
    }
    // Tile menus, pickers, phone, search, folders.
    Isolated {
    colorPickerSlot?.let { slot ->
        val slotApps = colorPickerApps
        val colorKey = slotApps.firstOrNull()?.packageName
        ColorPickerSheet(
            anchor = colorPickerAnchor,
            slotApps = slotApps,
            sizePercent = liveTileSizeOverrides[slot] ?: 100,
            onSizeChange = { percent ->
                pendingTileSizeSlot = slot
                setLiveTileSizeOverrides(liveTileSizeOverrides + (slot to percent))
            },
            onResetSize = {
                pendingTileSizeSlot = slot
                setLiveTileSizeOverrides(liveTileSizeOverrides - slot)
            },
            onPick = { hex ->
                colorKey?.let { pkg -> scope.launch { prefs.setTileColor(pkg, hex) } }
                colorPickerSlot = null
            },
            onReset = {
                colorKey?.let { pkg -> scope.launch { prefs.setTileColor(pkg, null) } }
                colorPickerSlot = null
            },
            hasIconOverride = colorKey != null && settings.tileIconOverrides.containsKey(colorKey),
            onChooseIcon = {
                iconPickerPackage = colorKey
                colorPickerSlot = null
            },
            onResetIcon = {
                colorKey?.let { pkg -> scope.launch { prefs.setTileIconOverride(pkg, null, null) } }
            },
            onEditApps = {
                appPickerSlot = slot
                colorPickerSlot = null
            },
            onRename = {
                renameRequest = slot to slotApps
                colorPickerSlot = null
            },
            shortcuts = remember(slotApps) { slotApps.singleOrNull()?.let { repository.shortcuts(it) }.orEmpty() },
            onShortcut = { sc -> manualOpen = false; repository.startShortcut(sc) },
            onAppInfo = { slotApps.singleOrNull()?.let { repository.openAppInfo(it) } },
            effectName = com.eversorhn.laun.data.TILE_EFFECTS[colorKey?.let { settings.tileEffects[it]?.first } ?: 0],
            onEffectClick = { effectRequest = colorKey; colorPickerSlot = null },
            onClearTile = {
                scope.launch { prefs.setSlotApps(slot, emptyList()) }
                colorPickerSlot = null
            },
            onDismiss = { colorPickerSlot = null }
        )
    }

    renameRequest?.let { (slot, slotApps) ->
        val single = slotApps.singleOrNull()
        RenameDialog(
            title = if (single != null) "RENAME TILE" else "NAME FOLDER",
            initial = single?.label ?: settings.folderNames[slot].orEmpty(),
            immersiveEnabled = settings.immersiveEnabled,
            onSave = { name ->
                scope.launch { if (single != null) prefs.setCustomAppName(single.packageName, name) else prefs.setFolderName(slot, name) }
                renameRequest = null
            },
            onDismiss = { renameRequest = null }
        )
    }

    iconPickerPackage?.let { pkg ->
        IconPackPickerSheet(
            immersiveEnabled = settings.immersiveEnabled,
            hasOverride = settings.tileIconOverrides.containsKey(pkg),
            currentOverride = settings.tileIconOverrides[pkg],
            onPick = { iconPackPkg, drawableName ->
                scope.launch { prefs.setTileIconOverride(pkg, iconPackPkg, drawableName) }
                iconPickerPackage = null
            },
            onReset = {
                scope.launch { prefs.setTileIconOverride(pkg, null, null) }
                iconPickerPackage = null
            },
            onDismiss = { iconPickerPackage = null }
        )
    }

    appPickerSlot?.let { slot ->
        // The pool excludes apps assigned to OTHER slots that are actually on screen, but keeps this
        // slot's own apps (pre-checked). An app in a slot that doesn't currently fit has no visible
        // tile, so it stays pickable — picking it moves it here (setSlotApps strips the old slot).
        val assignedElsewhere = remember(settings.slotApps, slot, renderedSlotIndices) {
            settings.slotApps
                .filterKeys { it != slot && (renderedSlotIndices?.contains(it) ?: true) }
                .values.flatten().toSet()
        }
        val pickerPool = remember(apps, assignedElsewhere) { apps.filterNot { it.packageName in assignedElsewhere || it.packageName == context.packageName } }
        val currentSelection = remember(settings.slotApps, slot) { (settings.slotApps[slot] ?: emptyList()).toSet() }
        AppPickerSheet(
            apps = pickerPool,
            initiallySelected = currentSelection,
            immersiveEnabled = settings.immersiveEnabled,
            onConfirm = { selected ->
                scope.launch { prefs.setSlotApps(slot, selected) }
                appPickerSlot = null
            },
            onDismiss = { appPickerSlot = null }
        )
    }

    // Hidden apps only leave the search list — a tile already pointing at one keeps launching it,
    // and the tile picker still offers it (hiding is about decluttering search, not disowning the
    // app). Filtered against the live installed set so an uninstalled-but-still-hidden package
    // never shows up as a ghost row in the HIDDEN APPS list either.

    phoneApp?.let { app ->
        PhoneScreen(
            immersiveEnabled = settings.immersiveEnabled,
            accent = (settings.phoneConfig.accentColor ?: settings.tileColors[app.packageName])?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: LaunColors.fg,
            onOpenSystemPhone = { repository.launch(app) },
            onDismiss = { phoneApp = null },
            config = settings.phoneConfig,
            onConfigChange = { scope.launch { prefs.setPhoneConfig(it) } },
            callUsePhoto = settings.callUsePhoto,
            callDefaultEffect = settings.callDefaultEffect,
            callEffects = settings.callEffects,
            onCallUsePhoto = { scope.launch { prefs.setCallUsePhoto(it) } },
            onCallDefaultEffect = { scope.launch { prefs.setCallDefaultEffect(it) } },
            onCallEffect = { k, e -> scope.launch { prefs.setCallEffect(k, e) } },
            backdrop = {
                // The home screen's own background, at full strength (the phone screen dims it itself).
                if (settings.backgroundAnimation >= 0) {
                    AnimatedWallpaper(
                        kind = settings.backgroundAnimation,
                        opacity = liveBackgroundOpacity / 100f,
                        intensity = liveBackgroundIntensity / 100f,
                        sizeScale = liveBackgroundEffectSize / 100f,
                        tint = settings.backgroundColor?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: Color.White,
                        maxFps = settings.animationFps,
                        modifier = Modifier.fillMaxSize()
                    )
                } else wallpaperBitmap?.let { wp ->
                    Image(bitmap = wp, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().alpha(liveBackgroundOpacity / 100f))
                }
            }
        )
    }

    if (showAppSearch) {
        AppLaunchSearchSheet(
            apps = searchableApps,
            immersiveEnabled = settings.immersiveEnabled,
            onLaunch = { app ->
                showAppSearch = false
                openApp(app)
            },
            onHideApp = { app -> scope.launch { prefs.setAppHidden(app.packageName, true) } },
            onDismiss = { showAppSearch = false },
            autoOpen = settings.searchAutoOpen
        )
    }

    if (showHiddenApps) {
        HiddenAppsSheet(
            hiddenApps = hiddenAppList,
            immersiveEnabled = settings.immersiveEnabled,
            onUnhide = { app -> scope.launch { prefs.setAppHidden(app.packageName, false) } },
            onDismiss = { showHiddenApps = false }
        )
    }

    folderSlot?.let { slot ->
        FolderSheet(
            apps = slotContents[slot].orEmpty(),
            immersiveEnabled = settings.immersiveEnabled,
            name = settings.folderNames[slot],
            onLaunch = { app -> openApp(app) },
            onDismiss = { folderSlot = null }
        )
    }

    }
    // AUTO-FILL: every empty grid cell gets the next not-yet-placed app, alphabetically — one
    // tap instead of three per tile. Hidden apps and Launcher itself are skipped.
    fun fillEmptyTiles(byUsage: Boolean = false) {
        val emptyCells = slotReadingOrder((mainSlotIndices ?: (0 until liveHexCount).toList()).filter { slotContents[it].isNullOrEmpty() })
        val taken = settings.slotApps.values.flatten().toSet()
        val candidates = apps.filter { it.packageName !in taken && it.realPackage != context.packageName && it.packageName !in settings.hiddenApps }
        // FILL BY MOST USED: most foreground time first (last 30 days), the rest alphabetically after.
        val free = if (byUsage) {
            val usage = com.eversorhn.laun.data.AppUsage.foregroundTime(context)
            candidates.sortedByDescending { if (it.user == null) usage[it.realPackage] ?: 0L else 0L }
        } else candidates
        scope.launch { prefs.fillSlots(emptyCells.zip(free).associate { (slot, app) -> slot to app.packageName }) }
    }

    // Settings.
    Isolated {
    if (showSettings) {
        LaunchedEffect(Unit) { stableSnapshot = prefs.exportJson(); undoSnapshot = null }
        LaunchedEffect(settings) {
            val stable = stableSnapshot ?: return@LaunchedEffect
            if (undoSnapshot == null && prefs.exportJson() != stable) undoSnapshot = stable
            kotlinx.coroutines.delay(5000)
            stableSnapshot = prefs.exportJson(); undoSnapshot = null
        }
        val emptyMain = (mainSlotIndices ?: (0 until liveHexCount).toList()).filter { slotContents[it].isNullOrEmpty() }
        SettingsSheet(
            hexSizeDp = liveHexSizeDp,
            onHexSizeChange = setLiveHexSizeDp,
            hexCount = liveHexCount,
            onHexCountChange = setLiveHexCount,
            didShrinkToFit = didShrinkToFit,
            placement = when {
                settings.freePositionMode -> 3
                settings.freeTilePlacement -> 2
                settings.snapMode -> 1
                else -> 0
            },
            freeformAlign = settings.freeformAlign,
            onFreeformAlignChange = { scope.launch { prefs.setFreeformAlign(it) } },
            freeformOverlap = settings.freeformOverlap,
            onFreeformOverlapChange = { scope.launch { prefs.setFreeformOverlap(it) } },
            onPlacementChange = { p ->
                scope.launch {
                    prefs.setFreePositionMode(p == 3)
                    prefs.setFreeTilePlacement(p == 2)
                    prefs.setSnapMode(p == 1)
                }
            },
            tileSpacingDp = liveTileSpacingDp,
            onTileSpacingChange = setLiveTileSpacingDp,
            marginTopDp = liveMarginTopDp,
            onMarginTopChange = setLiveMarginTopDp,
            marginBottomDp = liveMarginBottomDp,
            onMarginBottomChange = setLiveMarginBottomDp,
            marginStartDp = liveMarginStartDp,
            onMarginStartChange = setLiveMarginStartDp,
            marginEndDp = liveMarginEndDp,
            onMarginEndChange = setLiveMarginEndDp,
            hideEmptyTiles = settings.hideEmptyTiles,
            onHideEmptyTilesChange = { scope.launch { prefs.setHideEmptyTiles(it) } },
            emptyTileCount = emptyMain.size,
            onFillEmptyTiles = { fillEmptyTiles() },
            layoutLocked = settings.layoutLocked,
            onLayoutLockedChange = { scope.launch { prefs.setLayoutLocked(it) } },
            colorMenuDelayMs = liveColorMenuDelayMs,
            onColorMenuDelayMsChange = setLiveColorMenuDelayMs,
            mainMenuDelayMs = liveMainMenuDelayMs,
            onMainMenuDelayMsChange = setLiveMainMenuDelayMs,
            hudVisible = settings.hudVisible,
            onHudVisibleChange = { scope.launch { prefs.setHudVisible(it) } },
            hudShowStatus = settings.hudShowStatus,
            onHudShowStatusChange = { scope.launch { prefs.setHudShowStatus(it) } },
            hudShowClock = settings.hudShowClock,
            onHudShowClockChange = { scope.launch { prefs.setHudShowClock(it) } },
            hudShowClockMillis = settings.hudShowClockMillis,
            onHudShowClockMillisChange = { scope.launch { prefs.setHudShowClockMillis(it) } },
            hudShowDate = settings.hudShowDate,
            onHudShowDateChange = { scope.launch { prefs.setHudShowDate(it) } },
            hudShowBattery = settings.hudShowBattery,
            onHudShowBatteryChange = { scope.launch { prefs.setHudShowBattery(it) } },
            hudShowBatteryPercent = settings.hudShowBatteryPercent,
            onHudShowBatteryPercentChange = { scope.launch { prefs.setHudShowBatteryPercent(it) } },
            hudShowSignal = settings.hudShowSignal,
            onHudShowSignalChange = { scope.launch { prefs.setHudShowSignal(it) } },
            hudShowWifi = settings.hudShowWifi,
            onHudShowWifiChange = { scope.launch { prefs.setHudShowWifi(it) } },
            hudShowBluetooth = settings.hudShowBluetooth,
            onHudShowBluetoothChange = { scope.launch { prefs.setHudShowBluetooth(it) } },
            hudShowCursor = settings.hudShowCursor,
            onHudShowCursorChange = { scope.launch { prefs.setHudShowCursor(it) } },
            hudCustomText = settings.hudCustomText,
            lockScreenLine = settings.lockScreenLine,
            onLockScreenLineChange = { scope.launch { prefs.setLockScreenLine(it) } },
            launchEffect = settings.launchEffect,
            onLaunchEffectChange = { scope.launch { prefs.setLaunchEffect(it) } },
            uiSound = settings.uiSound,
            onUiSoundChange = { scope.launch { prefs.setUiSound(it) } },
            nightShift = settings.nightShift,
            onNightShiftChange = { scope.launch { prefs.setNightShift(it) } },
            notifyTicker = settings.notifyTicker,
            hudColor = settings.hudColor,
            hudScalePercent = settings.hudScalePercent,
            onHudScaleChange = { scope.launch { prefs.setHudScale(it) } },
            onHudColorChange = { scope.launch { prefs.setHudColor(it) } },
            onNotifyTickerChange = { on ->
                scope.launch { prefs.setNotifyTicker(on) }
                if (on && !com.eversorhn.laun.data.BadgeListenerService.isEnabled(context)) {
                    runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
            },
            undoAvailable = undoSnapshot != null,
            onUndo = {
                val snap = undoSnapshot ?: return@SettingsSheet
                undoSnapshot = null
                scope.launch { prefs.importJson(snap); stableSnapshot = snap }
            },
            onHudCustomTextChange = { scope.launch { prefs.setHudCustomText(it) } },
            immersiveEnabled = settings.immersiveEnabled,
            onImmersiveEnabledChange = {
                scope.launch { prefs.setImmersiveEnabled(it) }
                onImmersiveEnabledChange(it)
            },
            alwaysShowGrid = settings.alwaysShowGrid,
            onAlwaysShowGridChange = { scope.launch { prefs.setAlwaysShowGrid(it) } },
            showAppIcons = settings.showAppIcons,
            onShowAppIconsChange = { scope.launch { prefs.setShowAppIcons(it) } },
            iconSizePercent = liveIconSizePercent,
            onIconSizePercentChange = setLiveIconSizePercent,
            touchMagnifyPercent = liveTouchMagnify,
            onTouchMagnifyPercentChange = setLiveTouchMagnify,
            showTileCodes = settings.showTileCodes,
            onShowTileCodesChange = { scope.launch { prefs.setShowTileCodes(it) } },
            labelSizePercent = liveLabelSize,
            onLabelSizePercentChange = setLiveLabelSize,
            magnifyEffect = settings.magnifyEffect,
            onMagnifyEffectChange = { scope.launch { prefs.setMagnifyEffect(it) } },
            searchAutoOpen = settings.searchAutoOpen,
            onSearchAutoOpenChange = { scope.launch { prefs.setSearchAutoOpen(it) } },
            ownPhoneScreen = settings.ownPhoneScreen,
            onOwnPhoneScreenChange = { scope.launch { prefs.setOwnPhoneScreen(it) } },
            phoneConfig = settings.phoneConfig,
            onPhoneConfigChange = { scope.launch { prefs.setPhoneConfig(it) } },
            callUsePhoto = settings.callUsePhoto,
            onCallUsePhotoChange = { scope.launch { prefs.setCallUsePhoto(it) } },
            callDefaultEffect = settings.callDefaultEffect,
            onCallDefaultEffectChange = { scope.launch { prefs.setCallDefaultEffect(it) } },
            animationFps = settings.animationFps,
            onAnimationFpsChange = { scope.launch { prefs.setAnimationFps(it) } },
            onIconPackClick = { showGlobalIconPack = true },
            revealAnimation = settings.revealAnimation,
            onRevealAnimationChange = { scope.launch { prefs.setRevealAnimation(it) } },
            animationSpeed = liveAnimationSpeed,
            onAnimationSpeedChange = setLiveAnimationSpeed,
            showWallpaper = settings.showWallpaper,
            onShowWallpaperChange = { scope.launch { prefs.setShowWallpaper(it) } },
            backgroundAnimation = settings.backgroundAnimation,
            onBackgroundAnimationChange = { scope.launch { prefs.setBackgroundAnimation(it) } },
            backgroundOpacity = liveBackgroundOpacity,
            onBackgroundOpacityChange = setLiveBackgroundOpacity,
            backgroundIntensity = liveBackgroundIntensity,
            onBackgroundIntensityChange = setLiveBackgroundIntensity,
            backgroundEffectSize = liveBackgroundEffectSize,
            onBackgroundEffectSizeChange = setLiveBackgroundEffectSize,
            backgroundColor = settings.backgroundColor,
            onBackgroundColorChange = { scope.launch { prefs.setBackgroundColor(it) } },
            onPreset = { preset -> scope.launch { prefs.applyPreset(preset) } },
            advanced = settings.advancedSettings,
            onAdvancedChange = { scope.launch { prefs.setAdvancedSettings(it) } },
            doubleTapLock = settings.doubleTapLock,
            onDoubleTapLockChange = { on ->
                scope.launch { prefs.setDoubleTapLock(on) }
                if (on && !com.eversorhn.laun.data.LockScreenService.isEnabled(context)) permissionPrompt = "lock"
            },
            notificationDots = settings.notificationDots,
            onNotificationDotsChange = { on ->
                scope.launch { prefs.setNotificationDots(on) }
                if (on && !com.eversorhn.laun.data.BadgeListenerService.isEnabled(context)) permissionPrompt = "dots"
            },
            onFillByUsage = {
                if (com.eversorhn.laun.data.AppUsage.hasAccess(context)) fillEmptyTiles(byUsage = true) else permissionPrompt = "usage"
            },
            slots = slots,
            tileColors = settings.tileColors,
            wallpaperBitmap = wallpaperBitmap,
            onSetSystemWallpaperBlack = { scope.launch { setSystemWallpaperBlack(context) } },
            hiddenAppCount = hiddenAppList.size,
            onHiddenAppsClick = { showHiddenApps = true },
            isDefaultLauncher = isDefaultLauncher(context),
            onSetDefaultLauncher = { requestDefaultLauncher(context) },
            onExport = { exportLauncher.launch("launcher-layout.json") },
            onImport = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
            onFaqClick = { showFaq = true },
            onAboutClick = { showAbout = true },
            onResetClick = { scope.launch { prefs.resetSettings() } },
            onDismiss = { showSettings = false }
        )
    }

    }
    // Import, effects, permissions, hints.
    Isolated {
    pendingImport?.let { json ->
        ConfirmDialog(
            title = "IMPORT LAYOUT",
            text = "Replace your current home screen and all LAUNCHER settings with this layout file?",
            confirmLabel = "IMPORT",
            immersiveEnabled = settings.immersiveEnabled,
            onConfirm = {
                scope.launch {
                    val ok = prefs.importJson(json)
                    android.widget.Toast.makeText(context, if (ok) "LAYOUT IMPORTED" else "NOT A LAUNCHER LAYOUT FILE", android.widget.Toast.LENGTH_SHORT).show()
                }
                onPendingImportDone()
            },
            onDismiss = onPendingImportDone
        )
    }

    effectRequest?.let { pkg ->
        val current = settings.tileEffects[pkg]
        TileEffectDialog(
            effect = current?.first ?: 0,
            colorHex = current?.second,
            immersiveEnabled = settings.immersiveEnabled,
            onChange = { e, c -> scope.launch { prefs.setTileEffect(pkg, e, c) } },
            onDismiss = { effectRequest = null }
        )
    }

    permissionPrompt?.let { which ->
        val (title, text, action) = when (which) {
            "lock" -> Triple(
                "DOUBLE TAP TO LOCK",
                "Android only lets a launcher lock the screen through an accessibility service. LAUNCHER's service does nothing but lock — it doesn't read your screen or collect anything.\n\nIn the next screen, open \"LAUNCHER · double tap to lock\" and switch it on.",
                android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS
            )
            "dots" -> Triple(
                "NOTIFICATION DOTS",
                "To show a dot on apps with notifications, LAUNCHER needs notification access. It only counts which apps have notifications — never their content — and nothing leaves your phone.",
                "android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"
            )
            else -> Triple(
                "FILL BY MOST USED",
                "To fill your grid with the apps you use most, LAUNCHER needs usage access. It reads how long each app was open in the last 30 days, once, on this phone only.",
                android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS
            )
        }
        PermissionDialog(
            title = title,
            text = text,
            immersiveEnabled = settings.immersiveEnabled,
            onOpenSettings = { openSettingsPage(context, action) },
            onDismiss = { permissionPrompt = null }
        )
    }

    if (showGlobalIconPack) {
        GlobalIconPackDialog(
            immersiveEnabled = settings.immersiveEnabled,
            onPick = { packPkg ->
                showGlobalIconPack = false
                scope.launch {
                    val matches = if (packPkg == null) emptyMap() else iconPackRepository.loadAppFilterMap(packPkg)
                    prefs.applyIconPackToAll(packPkg, apps.mapNotNull { app -> matches[app.realPackage]?.let { app.packageName to it } }.toMap())
                    if (packPkg != null) prefs.setShowAppIcons(true)
                }
            },
            onDismiss = { showGlobalIconPack = false }
        )
    }

    if (showAbout) {
        AboutSheet(immersiveEnabled = settings.immersiveEnabled, onDismiss = { showAbout = false })
    }

    if (showFaq) {
        FaqSheet(immersiveEnabled = settings.immersiveEnabled, onDismiss = { showFaq = false })
    }

    if (showLauncherHint) {
        DefaultLauncherHintSheet(
            immersiveEnabled = settings.immersiveEnabled,
            onDismiss = {
                showLauncherHint = false
                // Redundant with the LaunchedEffect write above, deliberately — dismissing here
                // via a direct user tap is a second, independent chance to persist the flag in
                // case the very first write raced with the activity backgrounding (tapping "set
                // now" immediately navigates to system Settings, pausing this activity).
                scope.launch { prefs.setHasShownDefaultLauncherHint(true) }
                // Chains straight into the gesture hint — but only for a fresh install where this
                // is the very first hint the user is dismissing; a returning user who already saw
                // hint 1 gets hint 2 (if still owed) from the LaunchedEffect above instead, not here.
                if (!settings.hasShownGestureHint) {
                    showGestureHint = true
                    scope.launch { prefs.setHasShownGestureHint(true) }
                }
            }
        )
    }

    if (showGestureHint) {
        val dismissGestureHint: () -> Unit = {
                showGestureHint = false
                scope.launch { prefs.setHasShownGestureHint(true) }
                // Same fresh-install chaining as hint 1 -> hint 2 above, one step further.
                if (!settings.hasShownBatteryHint) {
                    if (!com.eversorhn.laun.data.BatteryOptimization.isIgnoringBatteryOptimizations(context)) {
                        showBatteryHint = true
                    }
                    scope.launch { prefs.setHasShownBatteryHint(true) }
                }
            }
        GestureHintSheet(
            immersiveEnabled = settings.immersiveEnabled,
            onFillGrid = if (slotContents.isEmpty()) ({ fillEmptyTiles(); dismissGestureHint() }) else null,
            onDismiss = dismissGestureHint
        )
    }

    if (showBatteryHint) {
        BatteryHintSheet(
            immersiveEnabled = settings.immersiveEnabled,
            onDismiss = {
                showBatteryHint = false
                scope.launch { prefs.setHasShownBatteryHint(true) }
            }
        )
    }
    }
}

/**
 * Runs [content] as its own composable. LauncherScreen grew past the JVM's 64 KB limit for one
 * method ("Method too large"); every overlay group goes through here so each becomes a separate,
 * smaller method.
 */
@Composable
private fun Isolated(content: @Composable () -> Unit) = content()
