package com.eversorhn.laun.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.foundation.clickable
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eversorhn.laun.data.AppInfo
import com.eversorhn.laun.data.BACKGROUND_ANIMATIONS
import com.eversorhn.laun.data.MAX_HEX_COUNT
import com.eversorhn.laun.data.LookPreset
import com.eversorhn.laun.data.MIN_MENU_DELAY_MS
import com.eversorhn.laun.data.MAX_MENU_DELAY_MS
import com.eversorhn.laun.data.OLED_BLACK_INDEX
import com.eversorhn.laun.data.REVEAL_ANIMATIONS
import com.eversorhn.laun.data.MAGNIFY_EFFECTS
import com.eversorhn.laun.data.FRAME_RATES
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.MonoFontFamily
import com.eversorhn.laun.ui.theme.TILE_COLOR_PALETTE
import kotlin.math.abs
import kotlin.math.roundToInt

/** Picker previews always animate at this speed, independent of the live ANIMATION SPEED
 *  setting — otherwise a fast/instant configured speed would make the preview impossible to see. */
private const val PREVIEW_ANIMATION_SPEED = 40

/** TILE PLACEMENT choices, index = what [SettingsSheet]'s onPlacementChange receives. */
internal val PLACEMENT_OPTIONS = listOf("GRID", "GRID · SNAP", "GRID · FREE CELLS", "FREEFORM")

/**
 * Settings panel. Built to not overwhelm: a row of one-tap LOOKS on top, then short accordion
 * sections; fine-grained controls (per-edge margins, delays, milliseconds, …) only appear once
 * ADVANCED is switched on at the bottom. Every slider label carries a ⤢ — tapping it shows just
 * that slider over the live grid (the grid opens behind Settings automatically).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    hexSizeDp: Int,
    onHexSizeChange: (Int) -> Unit,
    hexCount: Int,
    onHexCountChange: (Int) -> Unit,
    didShrinkToFit: Boolean,
    placement: Int,
    onPlacementChange: (Int) -> Unit,
    freeformAlign: Boolean = false,
    onFreeformAlignChange: (Boolean) -> Unit = {},
    freeformOverlap: Boolean = false,
    onFreeformOverlapChange: (Boolean) -> Unit = {},
    tileSpacingDp: Int,
    onTileSpacingChange: (Int) -> Unit,
    marginTopDp: Int,
    onMarginTopChange: (Int) -> Unit,
    marginBottomDp: Int,
    onMarginBottomChange: (Int) -> Unit,
    marginStartDp: Int,
    onMarginStartChange: (Int) -> Unit,
    marginEndDp: Int,
    onMarginEndChange: (Int) -> Unit,
    hideEmptyTiles: Boolean,
    onHideEmptyTilesChange: (Boolean) -> Unit,
    emptyTileCount: Int,
    onFillEmptyTiles: () -> Unit,
    layoutLocked: Boolean,
    onLayoutLockedChange: (Boolean) -> Unit,
    colorMenuDelayMs: Int,
    onColorMenuDelayMsChange: (Int) -> Unit,
    mainMenuDelayMs: Int,
    onMainMenuDelayMsChange: (Int) -> Unit,
    hudVisible: Boolean,
    onHudVisibleChange: (Boolean) -> Unit,
    hudShowStatus: Boolean,
    onHudShowStatusChange: (Boolean) -> Unit,
    hudShowClock: Boolean,
    onHudShowClockChange: (Boolean) -> Unit,
    hudShowClockMillis: Boolean,
    onHudShowClockMillisChange: (Boolean) -> Unit,
    hudShowDate: Boolean,
    onHudShowDateChange: (Boolean) -> Unit,
    hudShowBattery: Boolean,
    onHudShowBatteryChange: (Boolean) -> Unit,
    hudShowBatteryPercent: Boolean,
    onHudShowBatteryPercentChange: (Boolean) -> Unit,
    hudShowSignal: Boolean,
    onHudShowSignalChange: (Boolean) -> Unit,
    hudShowWifi: Boolean,
    onHudShowWifiChange: (Boolean) -> Unit,
    hudShowBluetooth: Boolean,
    onHudShowBluetoothChange: (Boolean) -> Unit,
    hudShowCursor: Boolean,
    onHudShowCursorChange: (Boolean) -> Unit,
    hudCustomText: String = "",
    lockScreenLine: Boolean = true,
    onLockScreenLineChange: (Boolean) -> Unit = {},
    launchEffect: Boolean = true,
    onLaunchEffectChange: (Boolean) -> Unit = {},
    uiSound: Int = 0,
    onUiSoundChange: (Int) -> Unit = {},
    nightShift: Boolean = false,
    onNightShiftChange: (Boolean) -> Unit = {},
    notifyTicker: Boolean = true,
    hudColor: String? = null,
    hudScalePercent: Int = 100,
    onHudScaleChange: (Int) -> Unit = {},
    onHudColorChange: (String?) -> Unit = {},
    onNotifyTickerChange: (Boolean) -> Unit = {},
    /** The last change can still be undone (for a few seconds). */
    undoAvailable: Boolean = false,
    onUndo: () -> Unit = {},
    onHudCustomTextChange: (String) -> Unit = {},
    immersiveEnabled: Boolean,
    onImmersiveEnabledChange: (Boolean) -> Unit,
    alwaysShowGrid: Boolean,
    onAlwaysShowGridChange: (Boolean) -> Unit,
    showAppIcons: Boolean,
    onShowAppIconsChange: (Boolean) -> Unit,
    iconSizePercent: Int,
    onIconSizePercentChange: (Int) -> Unit,
    touchMagnifyPercent: Int,
    onTouchMagnifyPercentChange: (Int) -> Unit,
    showTileCodes: Boolean,
    onShowTileCodesChange: (Boolean) -> Unit,
    labelSizePercent: Int,
    onLabelSizePercentChange: (Int) -> Unit,
    magnifyEffect: Int,
    onMagnifyEffectChange: (Int) -> Unit,
    searchAutoOpen: Boolean,
    onSearchAutoOpenChange: (Boolean) -> Unit,
    ownPhoneScreen: Boolean,
    onOwnPhoneScreenChange: (Boolean) -> Unit,
    phoneConfig: PhoneConfig,
    onPhoneConfigChange: (PhoneConfig) -> Unit,
    callUsePhoto: Boolean,
    onCallUsePhotoChange: (Boolean) -> Unit,
    callDefaultEffect: Int,
    onCallDefaultEffectChange: (Int) -> Unit,
    animationFps: Int,
    onAnimationFpsChange: (Int) -> Unit,
    onIconPackClick: () -> Unit,
    revealAnimation: Int,
    onRevealAnimationChange: (Int) -> Unit,
    animationSpeed: Int,
    onAnimationSpeedChange: (Int) -> Unit,
    showWallpaper: Boolean,
    onShowWallpaperChange: (Boolean) -> Unit,
    backgroundAnimation: Int,
    onBackgroundAnimationChange: (Int) -> Unit,
    backgroundOpacity: Int,
    onBackgroundOpacityChange: (Int) -> Unit,
    backgroundIntensity: Int,
    onBackgroundIntensityChange: (Int) -> Unit,
    backgroundEffectSize: Int,
    onBackgroundEffectSizeChange: (Int) -> Unit,
    backgroundColor: String?,
    onBackgroundColorChange: (String?) -> Unit,
    onPreset: (LookPreset) -> Unit,
    advanced: Boolean,
    onAdvancedChange: (Boolean) -> Unit,
    doubleTapLock: Boolean = false,
    onDoubleTapLockChange: (Boolean) -> Unit = {},
    notificationDots: Boolean = false,
    onNotificationDotsChange: (Boolean) -> Unit = {},
    onFillByUsage: () -> Unit = {},
    slots: List<List<AppInfo>>,
    tileColors: Map<String, String>,
    wallpaperBitmap: ImageBitmap?,
    onSetSystemWallpaperBlack: () -> Unit,
    hiddenAppCount: Int,
    onHiddenAppsClick: () -> Unit,
    isDefaultLauncher: Boolean,
    onSetDefaultLauncher: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onFaqClick: () -> Unit,
    onAboutClick: () -> Unit,
    onResetClick: () -> Unit,
    onDismiss: () -> Unit
) {
    // Tapping a slider's label (marked ⤢) switches to a solo view showing just that one control —
    // the sheet then shrinks to a small bar and the live grid stays visible above while dragging.
    var soloControl by remember { mutableStateOf<String?>(null) }
    // Accordion: one section open at a time keeps the sheet short.
    var expandedSection by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    var showAnimationPicker by remember { mutableStateOf(false) }
    var showBackgroundPicker by remember { mutableStateOf(false) }
    var showColorPicker by remember { mutableStateOf(false) }
    var showPlacementPicker by remember { mutableStateOf(false) }
    var showMagnifyPicker by remember { mutableStateOf(false) }
    // Toggling this replays the picker preview's reveal animation on demand.
    var previewOpen by remember { mutableStateOf(true) }
    var previewNonce by remember { mutableStateOf(0) }
    fun replayPreview() { previewOpen = false; previewNonce++ }
    androidx.compose.runtime.LaunchedEffect(previewNonce) {
        if (previewNonce > 0) {
            kotlinx.coroutines.delay(40)
            previewOpen = true
        }
    }
    fun section(name: String) { expandedSection = if (expandedSection == name) null else name }
    // PEEK: held down, the whole sheet turns see-through to look at the home screen behind it.
    var peek by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val listScroll = rememberScrollState()
    val headerY = remember { mutableMapOf<String, Int>() }
    // An opened section scrolls itself to the top, instead of opening somewhere below the fold.
    androidx.compose.runtime.LaunchedEffect(expandedSection) {
        val name = expandedSection ?: return@LaunchedEffect
        kotlinx.coroutines.delay(60)
        headerY[name]?.let { listScroll.animateScrollTo(it) }
    }
    fun onAllMargins(v: Int) { onMarginTopChange(v); onMarginBottomChange(v); onMarginStartChange(v); onMarginEndChange(v) }
    // SPEED reads left = slow, right = fast; storage keeps 0 = instant, 100 = slowest.
    val speedLabel = if (animationSpeed == 0) "INSTANT" else "${100 - animationSpeed}"

    @Composable
    fun SizeSlider() = SettingRow(label = "SIZE", value = "${hexSizeDp}dp", onLabelClick = { soloControl = "size" }) {
        CorpoSlider(value = hexSizeDp.toFloat(), onValueChange = { onHexSizeChange(it.roundToInt()) }, valueRange = 60f..170f)
    }
    @Composable
    fun CountSlider() = SettingRow(label = "COUNT", value = "$hexCount", onLabelClick = { soloControl = "count" }) {
        CorpoSlider(value = hexCount.toFloat(), onValueChange = { onHexCountChange(it.roundToInt()) }, valueRange = 1f..MAX_HEX_COUNT.toFloat())
    }
    @Composable
    fun SpacingSlider() = SettingRow(label = "SPACING", value = "${tileSpacingDp}dp", onLabelClick = { soloControl = "spacing" }) {
        CorpoSlider(value = tileSpacingDp.toFloat(), onValueChange = { onTileSpacingChange(it.roundToInt()) }, valueRange = 0f..60f)
    }
    @Composable
    fun AllMarginsSlider() = MarginRow(label = "MARGINS", valueDp = marginTopDp, onValueChange = ::onAllMargins, onLabelClick = { soloControl = "margins" })
    @Composable
    fun DelaySlider(label: String, ms: Int, onChange: (Int) -> Unit, key: String) =
        SettingRow(label = label, value = "%.1f SEC".format(ms / 1000f), onLabelClick = { soloControl = key }) {
            CorpoSlider(value = ms.toFloat(), onValueChange = { onChange((it / 100f).roundToInt() * 100) }, valueRange = MIN_MENU_DELAY_MS.toFloat()..MAX_MENU_DELAY_MS.toFloat())
        }
    @Composable
    fun ShrinkNote() {
        if (didShrinkToFit) {
            Text(
                text = "TILES SHRUNK A LITTLE TO FIT THIS SCREEN",
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
            )
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(),
        shape = androidx.compose.ui.graphics.RectangleShape,
        containerColor = if (peek) Color.Transparent else LaunColors.bg2,
        contentColor = LaunColors.fg,
        // The grid behind is the live preview — keep it visible instead of dimming it away.
        scrimColor = if (peek) Color.Transparent else Color.Black.copy(alpha = 0.15f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 10.dp, bottom = 6.dp)
                    .width(28.dp)
                    .height(2.dp)
                    .background(LaunColors.border)
            )
        }
    ) {
        HideSystemBarsWhileShown(immersiveEnabled)

        if (soloControl != null) {
            Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                Text(
                    text = "← BACK",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier
                        .padding(bottom = 14.dp)
                        .clickable { soloControl = null }
                        .padding(vertical = 4.dp)
                )
                when (soloControl) {
                    "size" -> SizeSlider()
                    "count" -> CountSlider()
                    "spacing" -> SpacingSlider()
                    "margins" -> AllMarginsSlider()
                    "marginTop" -> MarginRow(label = "MARGIN TOP", valueDp = marginTopDp, onValueChange = onMarginTopChange)
                    "marginBottom" -> MarginRow(label = "MARGIN BOTTOM", valueDp = marginBottomDp, onValueChange = onMarginBottomChange)
                    "marginStart" -> MarginRow(label = "MARGIN LEFT", valueDp = marginStartDp, onValueChange = onMarginStartChange)
                    "marginEnd" -> MarginRow(label = "MARGIN RIGHT", valueDp = marginEndDp, onValueChange = onMarginEndChange)
                    "colorMenuDelay" -> DelaySlider("TILE MENU DELAY", colorMenuDelayMs, onColorMenuDelayMsChange, "colorMenuDelay")
                    "mainMenuDelay" -> DelaySlider("SETTINGS DELAY", mainMenuDelayMs, onMainMenuDelayMsChange, "mainMenuDelay")
                }
                ShrinkNote()
            }
            return@ModalBottomSheet
        }

        // Fixed head: search, PEEK and UNDO stay in reach while the list scrolls.
        Column(modifier = Modifier.padding(horizontal = 20.dp).graphicsLayer { alpha = if (peek) 0.35f else 1f }) {
            // Search + PEEK, and UNDO while the last change can still be taken back.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                Row(modifier = Modifier.weight(1f).border(1.dp, LaunColors.border).padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("⌕", color = LaunColors.dim, fontSize = 12.sp, modifier = Modifier.padding(end = 8.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        if (searchQuery.isEmpty()) Text("SEARCH SETTINGS", color = LaunColors.dim2, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
                        androidx.compose.foundation.text.BasicTextField(
                            value = searchQuery, onValueChange = { searchQuery = it.take(30) }, singleLine = true,
                            textStyle = androidx.compose.ui.text.TextStyle(color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp),
                            cursorBrush = androidx.compose.ui.graphics.SolidColor(LaunColors.fg), modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (searchQuery.isNotEmpty()) Text("✕", color = LaunColors.dim, fontSize = 11.sp, modifier = Modifier.clickable { searchQuery = "" }.padding(start = 6.dp))
                }
                Text(
                    "◐ PEEK", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 10.dp).pointerInput(Unit) {
                        awaitEachGesture { awaitFirstDown(); peek = true; waitForUpOrCancellation(); peek = false }
                    }.padding(vertical = 8.dp, horizontal = 4.dp)
                )
            }
            if (undoAvailable) LinkRow(text = "↶ UNDO LAST CHANGE", onClick = onUndo, topPadding = 8.dp)
        }
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .graphicsLayer { alpha = if (peek) 0f else 1f }
                .verticalScroll(listScroll)
        ) {
            if (searchQuery.isNotBlank()) {
                val q = searchQuery.trim().uppercase()
                val hits = SETTINGS_INDEX.filter { (label, sec) -> label.contains(q) || sec.contains(q) }
                if (hits.isEmpty()) Text("NOTHING FOUND", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 10.dp))
                hits.take(12).forEach { (label, sec) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { searchQuery = ""; expandedSection = sec }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(label, color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.weight(1f))
                        Text(sec + " ▸", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                }
            }

            // ---- TILES: what each tile looks like ----
            SectionHeader(title = "TILES", expanded = expandedSection == "TILES", onClick = { section("TILES") }, onPositioned = { headerY["TILES"] = it })
            if (expandedSection == "TILES") {
                SegmentedRow(
                    label = "TILE SIZE",
                    options = listOf("S", "M", "L", "XL"),
                    selected = TILE_SIZE_STEPS.indexOf(hexSizeDp),
                    onSelect = { onHexSizeChange(TILE_SIZE_STEPS[it]) },
                    hint = "TIP: PINCH THE GRID WITH TWO FINGERS TO RESIZE"
                )
                if (advanced) SizeSlider()
                ShrinkNote()
                SegmentedRow(
                    label = "TEXT SIZE",
                    options = listOf("S", "M", "L", "XL"),
                    selected = TEXT_SIZE_STEPS.indexOf(labelSizePercent),
                    onSelect = { onLabelSizePercentChange(TEXT_SIZE_STEPS[it]) }
                )
                if (advanced) {
                    SettingRow(label = "TEXT SIZE · FINE", value = "$labelSizePercent%") {
                        CorpoSlider(value = labelSizePercent.toFloat(), onValueChange = { onLabelSizePercentChange((it / 5f).roundToInt() * 5) }, valueRange = 70f..160f)
                    }
                }
                ToggleRow(label = "APP ICONS INSTEAD OF NAME", checked = showAppIcons, onCheckedChange = onShowAppIconsChange)
                if (showAppIcons) {
                    SegmentedRow(
                        label = "ICON SIZE",
                        options = listOf("S", "M", "L", "XL"),
                        selected = ICON_SIZE_STEPS.indexOf(iconSizePercent),
                        onSelect = { onIconSizePercentChange(ICON_SIZE_STEPS[it]) }
                    )
                }
                PickerRow(label = "ICON PACK", value = "ALL APPS", onClick = onIconPackClick)
                ToggleRow(label = "TILE CODES", checked = showTileCodes, onCheckedChange = onShowTileCodesChange)
                ToggleRow(label = "HIDE EMPTY TILES", checked = hideEmptyTiles, onCheckedChange = onHideEmptyTilesChange)
            }

            // ---- LAYOUT: where tiles sit ----
            SectionHeader(title = "LAYOUT", expanded = expandedSection == "LAYOUT", onClick = { section("LAYOUT") }, onPositioned = { headerY["LAYOUT"] = it })
            if (expandedSection == "LAYOUT") {
                PickerRow(label = "PLACEMENT", value = PLACEMENT_OPTIONS[placement], onClick = { showPlacementPicker = true })
                ToggleRow(label = "LOCK TILES", checked = layoutLocked, onCheckedChange = onLayoutLockedChange)
                if (layoutLocked) Text("TILES CAN'T BE MOVED, RESIZED OR EDITED · LONG-PRESS A TILE FOR THIS MENU", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.6.sp)
                SegmentedRow(
                    label = "SPACING",
                    options = listOf("NONE", "S", "M", "L"),
                    selected = SPACING_STEPS.indexOf(tileSpacingDp),
                    onSelect = { onTileSpacingChange(SPACING_STEPS[it]) }
                )
                val allSame = marginTopDp == marginBottomDp && marginTopDp == marginStartDp && marginTopDp == marginEndDp
                SegmentedRow(
                    label = "SCREEN EDGE",
                    options = listOf("NONE", "SLIM", "NORMAL", "WIDE"),
                    selected = if (allSame) MARGIN_STEPS.indexOf(marginTopDp) else -1,
                    onSelect = { onAllMargins(MARGIN_STEPS[it]) }
                )
                if (advanced) {
                    SpacingSlider()
                    MarginRow(label = "MARGIN TOP", valueDp = marginTopDp, onValueChange = onMarginTopChange, onLabelClick = { soloControl = "marginTop" })
                    MarginRow(label = "MARGIN BOTTOM", valueDp = marginBottomDp, onValueChange = onMarginBottomChange, onLabelClick = { soloControl = "marginBottom" })
                    MarginRow(label = "MARGIN LEFT", valueDp = marginStartDp, onValueChange = onMarginStartChange, onLabelClick = { soloControl = "marginStart" })
                    MarginRow(label = "MARGIN RIGHT", valueDp = marginEndDp, onValueChange = onMarginEndChange, onLabelClick = { soloControl = "marginEnd" })
                    CountSlider()
                    Text(
                        text = "COUNT = GRID CELLS. TILES THAT HAVE APPS ALWAYS STAY VISIBLE",
                        color = LaunColors.dim,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.sp,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
                if (emptyTileCount > 0) {
                    LinkRow(text = "FILL $emptyTileCount EMPTY TILES WITH APPS", onClick = onFillEmptyTiles, topPadding = 6.dp)
                    LinkRow(text = "FILL BY MOST USED", onClick = onFillByUsage, topPadding = 6.dp)
                }
            }

            // ---- STYLE: background and motion ----
            SectionHeader(title = "STYLE", expanded = expandedSection == "STYLE", onClick = { section("STYLE") }, onPositioned = { headerY["STYLE"] = it })
            if (expandedSection == "STYLE") {
                PickerRow(
                    label = "BACKGROUND",
                    value = when {
                        backgroundAnimation >= 0 -> BACKGROUND_ANIMATIONS[backgroundAnimation]
                        showWallpaper -> "ANDROID WALLPAPER"
                        else -> "NONE"
                    },
                    onClick = { showBackgroundPicker = true }
                )
                if (backgroundAnimation >= 0 && backgroundAnimation != OLED_BLACK_INDEX) {
                    PickerRow(label = "BACKGROUND COLOR", value = backgroundColor ?: "DEFAULT", onClick = { showColorPicker = true })
                }
                if (showWallpaper || backgroundAnimation >= 0) {
                    SegmentedRow(
                        label = "BACKGROUND VISIBILITY",
                        options = listOf("FAINT", "SOFT", "CLEAR", "FULL"),
                        selected = OPACITY_STEPS.indexOf(backgroundOpacity),
                        onSelect = { onBackgroundOpacityChange(OPACITY_STEPS[it]) }
                    )
                }
                if (backgroundAnimation >= 0 && backgroundAnimation != OLED_BLACK_INDEX) {
                    SegmentedRow(
                        label = "BACKGROUND BRIGHTNESS",
                        options = listOf("LOW", "NORMAL", "HIGH", "MAX"),
                        selected = INTENSITY_STEPS.indexOf(backgroundIntensity),
                        onSelect = { onBackgroundIntensityChange(INTENSITY_STEPS[it]) }
                    )
                    if (advanced) {
                        SettingRow(label = "OPACITY · FINE", value = "$backgroundOpacity%", modifier = Modifier.padding(top = 10.dp)) {
                            CorpoSlider(value = backgroundOpacity.toFloat(), onValueChange = { onBackgroundOpacityChange(it.roundToInt()) }, valueRange = 0f..100f)
                        }
                        SettingRow(label = "INTENSITY · FINE", value = "$backgroundIntensity%", modifier = Modifier.padding(top = 10.dp)) {
                            CorpoSlider(value = backgroundIntensity.toFloat(), onValueChange = { onBackgroundIntensityChange(it.roundToInt()) }, valueRange = 50f..200f)
                        }
                        SettingRow(label = "EFFECT SIZE", value = "$backgroundEffectSize%", modifier = Modifier.padding(top = 10.dp)) {
                            CorpoSlider(value = backgroundEffectSize.toFloat(), onValueChange = { onBackgroundEffectSizeChange(it.roundToInt()) }, valueRange = 50f..200f)
                        }
                    }
                }
                PickerRow(
                    label = "TILE REVEAL",
                    value = if (revealAnimation < 0) "NONE" else REVEAL_ANIMATIONS[revealAnimation],
                    onClick = { showAnimationPicker = true }
                )
                SegmentedRow(
                    label = "ANIMATION SPEED",
                    options = listOf("INSTANT", "FAST", "NORMAL", "SLOW"),
                    selected = SPEED_STEPS.indexOf(animationSpeed),
                    onSelect = { onAnimationSpeedChange(SPEED_STEPS[it]) }
                )
                if (advanced) {
                    SettingRow(label = "SPEED · FINE", value = speedLabel, modifier = Modifier.padding(top = 10.dp)) {
                        CorpoSlider(value = (100 - animationSpeed).toFloat(), onValueChange = { onAnimationSpeedChange(100 - it.roundToInt()) }, valueRange = 0f..100f)
                    }
                }
                SegmentedRow(
                    label = "FRAME RATE",
                    options = FRAME_RATES.map { "$it HZ" },
                    selected = FRAME_RATES.indexOf(animationFps),
                    onSelect = { onAnimationFpsChange(FRAME_RATES[it]) },
                    hint = "30 SAVES BATTERY · 90/120 ONLY HELP ON FAST SCREENS"
                )
                ToggleRow(label = "NIGHT SHIFT (COLOR FOLLOWS THE TIME OF DAY)", checked = nightShift, onCheckedChange = onNightShiftChange)
                LockScreenControls(lockScreenLine, onLockScreenLineChange)
            }

            // ---- STATUS BAR: tap an item to show or hide it ----
            SectionHeader(title = "STATUS BAR", expanded = expandedSection == "STATUS BAR", onClick = { section("STATUS BAR") }, onPositioned = { headerY["STATUS BAR"] = it })
            if (expandedSection == "STATUS BAR") {
                ToggleRow(label = "SHOW STATUS BAR", checked = hudVisible, onCheckedChange = onHudVisibleChange)
                if (hudVisible) {
                    val chips = buildList {
                        add(Triple("CLOCK", hudShowClock, onHudShowClockChange))
                        add(Triple("DATE", hudShowDate, onHudShowDateChange))
                        add(Triple("BATTERY", hudShowBattery, onHudShowBatteryChange))
                        add(Triple("BATTERY %", hudShowBatteryPercent && hudShowBattery, { v: Boolean -> if (hudShowBattery) onHudShowBatteryPercentChange(v) }))
                        add(Triple("SIGNAL", hudShowSignal, onHudShowSignalChange))
                        add(Triple("WIFI", hudShowWifi, onHudShowWifiChange))
                        add(Triple("BLUETOOTH", hudShowBluetooth, onHudShowBluetoothChange))
                        add(Triple("STANDBY / ACTIVE", hudShowStatus, onHudShowStatusChange))
                        add(Triple("CURSOR", hudShowCursor, onHudShowCursorChange))
                        add(Triple("MILLISECONDS", hudShowClockMillis && hudShowClock, { v: Boolean -> if (hudShowClock) onHudShowClockMillisChange(v) }))
                    }
                    ChipGrid(items = chips, disabled = buildSet { if (!hudShowBattery) add("BATTERY %"); if (!hudShowClock) add("MILLISECONDS") })
                    StatusTextField(hudCustomText, onHudCustomTextChange)
                    ToggleRow(label = "NOTIFICATIONS AS TICKER", checked = notifyTicker, onCheckedChange = onNotifyTickerChange)
                    SegmentedRow(label = "STATUS BAR SIZE", options = HUD_SCALE_STEPS.map { "$it%" }, selected = HUD_SCALE_STEPS.indexOf(hudScalePercent), onSelect = { onHudScaleChange(HUD_SCALE_STEPS[it]) })
                    Text("STATUS BAR COLOR", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 10.dp))
                    TILE_COLOR_PALETTE.chunked(5).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { col ->
                                val hex = String.format("#%06X", 0xFFFFFF and col.toArgb())
                                val on = hudColor.equals(hex, ignoreCase = true)
                                Box(modifier = Modifier.weight(1f).height(30.dp).background(col).border(if (on) 3.dp else 0.dp, LaunColors.fg).clickable { onHudColorChange(hex) })
                            }
                        }
                    }
                    LinkRow(text = if (hudColor == null) "✓ WHITE (DEFAULT)" else "WHITE (DEFAULT)", onClick = { onHudColorChange(null) }, topPadding = 6.dp)
                }
                Text(
                    text = "TAP AN ITEM TO SHOW OR HIDE IT · ON THE HOME SCREEN, TAP THE CLOCK FOR ALARMS AND THE BATTERY FOR BATTERY SETTINGS",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            // ---- CONTROLS: how touch, search and gestures behave ----
            SectionHeader(title = "CONTROLS", expanded = expandedSection == "CONTROLS", onClick = { section("CONTROLS") }, onPositioned = { headerY["CONTROLS"] = it })
            if (expandedSection == "CONTROLS") {
                SegmentedRow(
                    label = "MAGNIFY UNDER FINGER",
                    options = listOf("OFF", "+20%", "+35%", "+55%"),
                    selected = MAGNIFY_STEPS.indexOf(touchMagnifyPercent),
                    onSelect = { onTouchMagnifyPercentChange(MAGNIFY_STEPS[it]) },
                    hint = "SLIDE OVER THE TILES — THE ONE UNDER YOUR FINGER GROWS. LIFT TO OPEN IT"
                )
                if (touchMagnifyPercent > 0) {
                    PickerRow(label = "MAGNIFY EFFECT", value = MAGNIFY_EFFECTS[magnifyEffect], onClick = { showMagnifyPicker = true })
                    if (advanced) {
                        SettingRow(label = "MAGNIFY · FINE", value = "+$touchMagnifyPercent%", modifier = Modifier.padding(top = 6.dp)) {
                            CorpoSlider(value = touchMagnifyPercent.toFloat(), onValueChange = { onTouchMagnifyPercentChange(it.roundToInt().coerceAtLeast(10)) }, valueRange = 10f..80f)
                        }
                    }
                }
                ToggleRow(label = "SEARCH: OPEN UNIQUE MATCH", checked = searchAutoOpen, onCheckedChange = onSearchAutoOpenChange)
                ToggleRow(label = "DOUBLE TAP TO LOCK", checked = doubleTapLock, onCheckedChange = onDoubleTapLockChange)
                ToggleRow(label = "ALWAYS SHOW GRID", checked = alwaysShowGrid, onCheckedChange = onAlwaysShowGridChange)
                ToggleRow(label = "NOTIFICATION DOTS", checked = notificationDots, onCheckedChange = onNotificationDotsChange)
                ToggleRow(label = "BOOT EFFECT WHEN OPENING AN APP", checked = launchEffect, onCheckedChange = onLaunchEffectChange)
                UiSoundGrid(uiSound, onUiSoundChange)
                if (advanced) {
                    DelaySlider("TILE MENU DELAY", colorMenuDelayMs, onColorMenuDelayMsChange, "colorMenuDelay")
                    DelaySlider("SETTINGS DELAY", mainMenuDelayMs, onMainMenuDelayMsChange, "mainMenuDelay")
                }
            }

            // ---- PHONE: Launcher's own phone screen ----
            SectionHeader(title = "PHONE", expanded = expandedSection == "PHONE", onClick = { section("PHONE") }, onPositioned = { headerY["PHONE"] = it })
            if (expandedSection == "PHONE") {
                ToggleRow(label = "OWN PHONE SCREEN", checked = ownPhoneScreen, onCheckedChange = onOwnPhoneScreenChange)
                if (ownPhoneScreen) PhoneConfigControls(phoneConfig, onPhoneConfigChange)
                if (ownPhoneScreen) CallScreenControls(callUsePhoto, onCallUsePhotoChange, callDefaultEffect, onCallDefaultEffectChange)
            }

            // ---- SYSTEM ----
            SectionHeader(title = "SYSTEM", expanded = expandedSection == "SYSTEM", onClick = { section("SYSTEM") }, onPositioned = { headerY["SYSTEM"] = it })
            if (expandedSection == "SYSTEM") {
                if (!isDefaultLauncher) LinkRow(text = "SET AS DEFAULT LAUNCHER", onClick = onSetDefaultLauncher, topPadding = 0.dp)
                ToggleRow(label = "FULLSCREEN MODE", checked = immersiveEnabled, onCheckedChange = onImmersiveEnabledChange)
                LinkRow(
                    text = if (hiddenAppCount > 0) "HIDDEN APPS ($hiddenAppCount)" else "HIDDEN APPS",
                    topPadding = 10.dp,
                    onClick = onHiddenAppsClick
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    Box(Modifier.weight(1f)) { LinkRow(text = "EXPORT LAYOUT", onClick = onExport) }
                    Box(Modifier.weight(1f)) { LinkRow(text = "IMPORT LAYOUT", onClick = onImport) }
                }
                LinkRow(text = "FAQ", onClick = onFaqClick)
                LinkRow(text = "ABOUT LAUNCHER", onClick = onAboutClick)
                // Kept apart from the harmless links above, and it needs a second tap.
                Spacer(modifier = Modifier.height(18.dp))
                LinkRow(
                    text = if (confirmReset) "TAP AGAIN TO RESET EVERYTHING" else "RESET TO DEFAULTS",
                    onClick = {
                        if (confirmReset) { onResetClick(); confirmReset = false } else confirmReset = true
                    }
                )
            }

            ToggleRow(label = "ADVANCED", checked = advanced, onCheckedChange = onAdvancedChange, modifier = Modifier.padding(top = 18.dp))
        }
    }

    if (showPlacementPicker) {
        OptionPickerSheet(
            title = "TILE PLACEMENT",
            options = PLACEMENT_OPTIONS,
            selectedIndex = placement,
            onSelect = { onPlacementChange(it) },
            onDismiss = { showPlacementPicker = false },
            immersiveEnabled = immersiveEnabled
        ) {
            Text(
                text = when (placement) {
                    1 -> "DROP A TILE ANYWHERE NEAR A CELL — IT SNAPS TO THE CLOSEST ONE"
                    2 -> "DRAG A TILE ONTO ANY OPEN SPOT OF THE GRID, BEYOND YOUR CURRENT TILES"
                    3 -> if (freeformOverlap) "DROP TILES ANYWHERE — NO GRID. TILES MAY OVERLAP; THE BIGGER ONE STAYS ON TOP"
                         else "DROP TILES ANYWHERE — NO GRID. TILES STILL WON'T OVERLAP"
                    else -> "TILES SWAP PLACES ON THE HONEYCOMB"
                },
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(top = 12.dp)
            )
            // FREEFORM sub-options rather than extra placements, so the picker stays 2×2.
            if (placement == 3) {
                ToggleRow(label = "ALLOW OVERLAP", checked = freeformOverlap, onCheckedChange = onFreeformOverlapChange, modifier = Modifier.padding(top = 10.dp))
                ToggleRow(label = "ALIGN ASSIST", checked = freeformAlign, onCheckedChange = onFreeformAlignChange, modifier = Modifier.padding(top = 10.dp))
                Text(
                    text = "TILES SNAP TO THE CENTER LINE, TO THE SAME HEIGHT AS OTHER TILES AND TO MIRRORED SPOTS — FOR SYMMETRIC LAYOUTS",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }

    if (showMagnifyPicker) {
        OptionPickerSheet(
            title = "MAGNIFY EFFECT",
            options = MAGNIFY_EFFECTS,
            selectedIndex = magnifyEffect,
            onSelect = onMagnifyEffectChange,
            onDismiss = { showMagnifyPicker = false },
            immersiveEnabled = immersiveEnabled
        ) {
            MagnifyPreview(slots = slots, tileColors = tileColors, magnifyPercent = touchMagnifyPercent, magnifyEffect = magnifyEffect)
        }
    }

    if (showAnimationPicker) {
        OptionPickerSheet(
            title = "TILE REVEAL ANIMATION",
            options = listOf("NONE") + REVEAL_ANIMATIONS,
            selectedIndex = revealAnimation + 1,
            onSelect = { onRevealAnimationChange(it - 1); replayPreview() },
            onDismiss = { showAnimationPicker = false },
            immersiveEnabled = immersiveEnabled
        ) {
            TilePreviewCluster(
                slots = slots,
                tileColors = tileColors,
                showIcons = showAppIcons,
                iconSizePercent = iconSizePercent,
                revealAnimation = revealAnimation,
                // Fixed, not the live setting — otherwise a fast/instant configured speed would
                // make the preview flash by too quickly (or not animate at all) to see anything.
                animationSpeed = PREVIEW_ANIMATION_SPEED,
                isOpen = previewOpen,
                tileCount = hexCount,
                backgroundAnimationKind = backgroundAnimation,
                showAndroidWallpaper = showWallpaper,
                wallpaperBitmap = wallpaperBitmap,
                backgroundOpacity = backgroundOpacity / 100f,
                backgroundIntensity = backgroundIntensity / 100f,
                backgroundEffectSize = backgroundEffectSize / 100f,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clickable { replayPreview() }
            )
        }
    }

    if (showBackgroundPicker) {
        // Picker rows: NONE, ANDROID WALLPAPER, then every animated concept with OLED BLACK moved
        // to the very end — its persisted index stays where it always was (see OLED_BLACK_INDEX),
        // only the display order differs, mapped through displayOrder both ways.
        val displayOrder = remember {
            val neuro = (com.eversorhn.laun.data.NEURO_VARIANT_FIRST until BG_CYBER_SKYLINE).toList()
            val cyber = (BG_CYBER_SKYLINE until BACKGROUND_ANIMATIONS.size).toList()
            val rest = BACKGROUND_ANIMATIONS.indices.filter { it != 0 && it != OLED_BLACK_INDEX && it !in neuro && it !in cyber }
            listOf(0) + neuro + cyber + rest + OLED_BLACK_INDEX
        }
        val options = listOf("NONE", "ANDROID WALLPAPER") + displayOrder.map { BACKGROUND_ANIMATIONS[it] }
        val selectedIndex = when {
            backgroundAnimation >= 0 -> displayOrder.indexOf(backgroundAnimation) + 2
            showWallpaper -> 1
            else -> 0
        }
        OptionPickerSheet(
            title = "BACKGROUND",
            options = options,
            selectedIndex = selectedIndex,
            onSelect = { index ->
                when (index) {
                    0 -> { onShowWallpaperChange(false); onBackgroundAnimationChange(-1) }
                    1 -> onShowWallpaperChange(true)
                    else -> {
                        val animIndex = displayOrder[index - 2]
                        onBackgroundAnimationChange(animIndex)
                        // Selecting OLED BLACK also sets it as the real system wallpaper — the
                        // whole point of a true-black option is the OS-level power saving, which
                        // only the actual wallpaper (not just our in-app canvas) can deliver.
                        if (animIndex == OLED_BLACK_INDEX) onSetSystemWallpaperBlack()
                    }
                }
            },
            onDismiss = { showBackgroundPicker = false },
            immersiveEnabled = immersiveEnabled,
            sections = run {
                val neuroEnd = 1 + 1 + (BG_CYBER_SKYLINE - com.eversorhn.laun.data.NEURO_VARIANT_FIRST)
                val cyberEnd = neuroEnd + (BACKGROUND_ANIMATIONS.size - BG_CYBER_SKYLINE)
                listOf("BASICS" to 0..1, "NEURO" to 2..neuroEnd, "CYBER" to (neuroEnd + 1)..cyberEnd, "TECH & RETRO" to ((cyberEnd + 1) until options.size - 1), "POWER SAVING" to (options.size - 1)..(options.size - 1))
            },
            // The real background changes live behind the picker — that IS the preview.
            seeThrough = true
        ) {}
    }

    // A compact standalone dialog rather than another row buried in the scrolling list below —
    // all 20 swatches reachable in one tap, nothing to scroll to find.
    if (showColorPicker) {
        Dialog(onDismissRequest = { showColorPicker = false }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            HideSystemBarsWhileShown(immersiveEnabled)
            Column(
                modifier = Modifier
                    .widthIn(max = 260.dp)
                    .background(LaunColors.bg2)
                    .border(1.dp, LaunColors.border)
                    .padding(16.dp)
            ) {
                Text(
                    text = "BACKGROUND COLOR",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(bottom = 10.dp)
                )
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(TILE_COLOR_PALETTE) { color ->
                        val hex = color.toHex()
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(color)
                                .border(1.dp, if (backgroundColor == hex) LaunColors.fg else Color.White.copy(alpha = 0.15f))
                                .clickable {
                                    onBackgroundColorChange(hex)
                                    showColorPicker = false
                                }
                        )
                    }
                }
                Text(
                    text = "RESET",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                        .border(1.dp, LaunColors.border)
                        .clickable {
                            onBackgroundColorChange(null)
                            showColorPicker = false
                        }
                        .padding(vertical = 8.dp)
                )
            }
        }
    }
}

/**
 * Flat, hard-edged slider matching the terminal aesthetic — a thin rectangular track with a
 * bar-shaped thumb, no pill shapes or rounded caps like Material3's default Slider.
 */
@Composable
internal fun CorpoSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int = 0,
    modifier: Modifier = Modifier
) {
    var widthPx by remember { mutableFloatStateOf(0f) }

    fun snap(raw: Float): Float {
        val clamped = raw.coerceIn(valueRange.start, valueRange.endInclusive)
        if (steps <= 0) return clamped
        val segments = steps + 1
        val stepSize = (valueRange.endInclusive - valueRange.start) / segments
        val idx = ((clamped - valueRange.start) / stepSize).roundToInt()
        return (valueRange.start + idx * stepSize).coerceIn(valueRange.start, valueRange.endInclusive)
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(28.dp)
            .onSizeChanged { widthPx = it.width.toFloat() }
            .pointerInput(valueRange, steps) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    fun updateFromX(x: Float) {
                        if (widthPx <= 0f) return
                        val fraction = (x / widthPx).coerceIn(0f, 1f)
                        onValueChange(snap(valueRange.start + fraction * (valueRange.endInclusive - valueRange.start)))
                    }
                    // Don't move the slider on down alone — inside a scrolling menu, a finger
                    // that lands on a slider but is actually scrolling vertically must not snap
                    // the value. Only commit once movement is clearly horizontal (past touch
                    // slop); a genuine tap with no real movement still jumps to that position.
                    val touchSlop = viewConfiguration.touchSlop
                    var dragging = false
                    var scrolling = false
                    var totalDx = 0f
                    var totalDy = 0f
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!dragging && !scrolling) {
                            val delta = change.positionChange()
                            totalDx += delta.x
                            totalDy += delta.y
                            if (abs(totalDx) > touchSlop || abs(totalDy) > touchSlop) {
                                if (abs(totalDx) > abs(totalDy)) dragging = true else scrolling = true
                            }
                        }
                        if (dragging) {
                            change.consume()
                            updateFromX(change.position.x)
                        }
                        if (change.changedToUp()) {
                            if (!dragging && !scrolling) updateFromX(change.position.x)
                            break
                        }
                        if (!change.pressed) break
                    }
                }
            }
    ) {
        val fraction = if (valueRange.endInclusive > valueRange.start) {
            ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
        } else 0f

        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height / 2f
            val trackPx = 2.dp.toPx()
            drawRect(
                color = LaunColors.border,
                topLeft = Offset(0f, cy - trackPx / 2f),
                size = Size(size.width, trackPx)
            )
            drawRect(
                color = LaunColors.fg,
                topLeft = Offset(0f, cy - trackPx / 2f),
                size = Size(size.width * fraction, trackPx)
            )
            if (steps > 0) {
                val tickPx = 1.dp.toPx()
                val tickHeightPx = 8.dp.toPx()
                for (i in 0..(steps + 1)) {
                    val tx = size.width * i / (steps + 1)
                    drawRect(
                        color = LaunColors.bg2,
                        topLeft = Offset((tx - tickPx / 2f).coerceIn(0f, size.width - tickPx), cy - tickHeightPx / 2f),
                        size = Size(tickPx, tickHeightPx)
                    )
                }
            }
            val thumbWidthPx = 3.dp.toPx()
            val thumbHeightPx = 18.dp.toPx()
            val thumbX = (size.width * fraction).coerceIn(thumbWidthPx / 2f, size.width - thumbWidthPx / 2f)
            drawRect(
                color = LaunColors.fg,
                topLeft = Offset(thumbX - thumbWidthPx / 2f, cy - thumbHeightPx / 2f),
                size = Size(thumbWidthPx, thumbHeightPx)
            )
        }
    }
}

/** Flat rectangular toggle — a hard-edged track + sliding block thumb instead of Material3's pill. */
@Composable
private fun CorpoSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    val thumbOffset by animateDpAsState(targetValue = if (checked) 18.dp else 2.dp, label = "switchThumb")
    Box(
        modifier = Modifier
            .width(36.dp)
            .height(16.dp)
            .background(if (checked) LaunColors.fg else Color.Transparent)
            .border(1.dp, if (checked) LaunColors.fg else LaunColors.border, RectangleShape)
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
    ) {
        Box(
            modifier = Modifier
                .padding(start = thumbOffset, top = 2.dp)
                .width(12.dp)
                .height(12.dp)
                .background(if (checked) LaunColors.bg else LaunColors.dim)
        )
    }
}

@Composable
private fun SettingRow(
    label: String,
    value: String,
    onLabelClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier = modifier.padding(bottom = 6.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onLabelClick != null) Modifier.clickable(onClick = onLabelClick) else Modifier)
                .padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                // ⤢ marks "tap for a solo slider over the live grid".
                text = if (onLabelClick != null) "$label  ⤢" else label,
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.sp
            )
            Text(value, color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp)
        }
        content()
    }
}

/** One of the 4 MARGIN sliders — shared by the normal view and its solo-peek counterpart so the
 *  0..200 range only ever lives in one place (it previously drifted out of sync with the 0..300
 *  the settings themselves were stored/clamped to). */
@Composable
private fun MarginRow(
    label: String,
    valueDp: Int,
    onValueChange: (Int) -> Unit,
    onLabelClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    SettingRow(label = label, value = "${valueDp}dp", onLabelClick = onLabelClick, modifier = modifier) {
        CorpoSlider(
            value = valueDp.toFloat(),
            onValueChange = { onValueChange(it.roundToInt()) },
            valueRange = 0f..200f,
        )
    }
}

/** A settings row that opens a dedicated picker sheet instead of holding its own control inline —
 *  used for choices with enough options that a horizontal chip strip stopped being scannable. */
@Composable
private fun PickerRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 6.dp)
            .border(1.dp, LaunColors.border)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(value, color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp)
            Text(
                "  ›",
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp
            )
        }
    }
}

/** Bordered, centered, clickable text row — used for the SYSTEM section's FAQ/About/Reset links. */
@Composable
internal fun LinkRow(text: String, onClick: () -> Unit, topPadding: androidx.compose.ui.unit.Dp = 8.dp) {
    Text(
        text = text,
        color = LaunColors.dim,
        fontFamily = MonoFontFamily,
        fontSize = 10.sp,
        letterSpacing = 1.sp,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = topPadding)
            .border(1.dp, LaunColors.border)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp)
    )
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    // The whole row toggles — not just the small switch on the right.
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
        CorpoSwitch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

/** Groups related settings under a labeled, clickable divider that collapses/expands the section
 *  below it — accordion-style, so the sheet reads as a short list of categories by default instead
 *  of every control in the app at once. */
@Composable
private fun SectionHeader(
    title: String,
    expanded: Boolean,
    onClick: () -> Unit,
    topPadding: androidx.compose.ui.unit.Dp = 18.dp,
    onPositioned: (Int) -> Unit = {}
) {
    Column(modifier = Modifier.onGloballyPositioned { onPositioned(it.positionInParent().y.toInt()) }.padding(top = topPadding, bottom = 10.dp).clickable(onClick = onClick)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = LaunColors.fg,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                letterSpacing = 2.sp
            )
            Text(
                text = if (expanded) "▾" else "▸",
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 11.sp
            )
        }
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .fillMaxWidth()
                .height(1.dp)
                .background(LaunColors.border)
        )
    }
}

/**
 * A row of step buttons (S / M / L, 30 / 60 / 120 Hz …) — one tap picks a value, no slider to aim.
 * [options] are the button labels; [selected] is the active index (-1 = none, e.g. a fine-tuned value).
 */
@Composable
internal fun SegmentedRow(
    label: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null
) {
    Column(modifier = modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEachIndexed { i, text ->
                val on = i == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(40.dp)
                        .background(if (on) LaunColors.fg else LaunColors.bg2)
                        .border(1.dp, if (on) LaunColors.fg else LaunColors.border)
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text,
                        color = if (on) LaunColors.bg else LaunColors.fg,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        maxLines = 1
                    )
                }
            }
        }
        if (hint != null) {
            Text(hint, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/** Step values behind the S/M/L/XL buttons (fine sliders under ADVANCED cover everything else). */
private val TILE_SIZE_STEPS = listOf(66, 84, 100, 120)
private val TEXT_SIZE_STEPS = listOf(85, 100, 120, 145)
private val ICON_SIZE_STEPS = listOf(40, 55, 65, 75)
private val SPACING_STEPS = listOf(0, 4, 10, 18)
private val MARGIN_STEPS = listOf(0, 8, 12, 24)
private val OPACITY_STEPS = listOf(25, 50, 75, 100)
private val INTENSITY_STEPS = listOf(70, 100, 140, 200)
private val SPEED_STEPS = listOf(0, 30, 50, 75)
private val MAGNIFY_STEPS = listOf(0, 20, 35, 55)

/** Toggle chips in rows of two — tap one to switch it on/off (status bar items). */
@Composable
private fun ChipGrid(items: List<Triple<String, Boolean, (Boolean) -> Unit>>, disabled: Set<String> = emptySet(), columns: Int = 2) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                row.forEach { (label, on, change) ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(38.dp)
                            .background(if (on) LaunColors.fg else LaunColors.bg2)
                            .border(1.dp, if (on) LaunColors.fg else LaunColors.border)
                            .alpha(if (label in disabled) 0.3f else 1f)
                            .clickable(enabled = label !in disabled) { change(!on) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (on) LaunColors.bg else LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.8.sp, maxLines = 1)
                    }
                }
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

private val PHONE_KEY_STEPS = listOf(70, 84, 96, 108)

/** A wrapping grid of choice buttons (rows of three) for option lists longer than four. */
@Composable
internal fun ChoiceGrid(label: String, options: List<String>, selected: Int, onSelect: (Int) -> Unit, columns: Int = 3) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Text(label, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
        options.withIndex().chunked(columns).forEach { row ->
            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (i, text) ->
                    val on = i == selected
                    Box(
                        modifier = Modifier.weight(1f).height(40.dp)
                            .background(if (on) LaunColors.fg else LaunColors.bg2)
                            .border(1.dp, if (on) LaunColors.fg else LaunColors.border)
                            .clickable { onSelect(i) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text, color = if (on) LaunColors.bg else LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, maxLines = 1)
                    }
                }
                repeat(columns - row.size) { Spacer(modifier = Modifier.weight(1f)) }
            }
        }
    }
}

/** Every PHONE screen option — shown in Settings → PHONE and behind the gear on the phone screen. */
@Composable
internal fun PhoneConfigControls(phoneConfig: PhoneConfig, onPhoneConfigChange: (PhoneConfig) -> Unit) {
    Text("COLOR", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 6.dp))
    TILE_COLOR_PALETTE.chunked(5).forEach { row ->
        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { col ->
                val hex = String.format("#%06X", 0xFFFFFF and col.toArgb())
                val on = phoneConfig.accentColor.equals(hex, ignoreCase = true)
                Box(modifier = Modifier.weight(1f).height(34.dp).background(col).border(if (on) 3.dp else 0.dp, LaunColors.fg).clickable { onPhoneConfigChange(phoneConfig.copy(accentColor = hex)) })
            }
        }
    }
    LinkRow(text = if (phoneConfig.accentColor == null) "✓ SAME AS PHONE TILE" else "SAME AS PHONE TILE", onClick = { onPhoneConfigChange(phoneConfig.copy(accentColor = null)) }, topPadding = 6.dp)
    ChoiceGrid(label = "KEYPAD", options = PHONE_LAYOUTS, selected = phoneConfig.layout, onSelect = { onPhoneConfigChange(phoneConfig.copy(layout = it)) })
    SegmentedRow(label = "KEY SIZE", options = listOf("S", "M", "L", "XL"), selected = PHONE_KEY_STEPS.indexOf(phoneConfig.keySizeDp), onSelect = { onPhoneConfigChange(phoneConfig.copy(keySizeDp = PHONE_KEY_STEPS[it])) })
    ChoiceGrid(label = "KEY EFFECT", options = PHONE_KEY_EFFECTS, selected = phoneConfig.keyEffect, onSelect = { onPhoneConfigChange(phoneConfig.copy(keyEffect = it)) })
    ChoiceGrid(label = "KEY SOUND", options = PHONE_KEY_SOUNDS, selected = phoneConfig.keySound, onSelect = { onPhoneConfigChange(phoneConfig.copy(keySound = it)) })
    SegmentedRow(label = "OPENS ON", options = PHONE_START_TABS, selected = phoneConfig.startTab, onSelect = { onPhoneConfigChange(phoneConfig.copy(startTab = it)) })
    ToggleRow(label = "LAUNCHER BACKGROUND", checked = phoneConfig.showBackground, onCheckedChange = { onPhoneConfigChange(phoneConfig.copy(showBackground = it)) })
    if (phoneConfig.showBackground) {
        SegmentedRow(label = "BACKGROUND DIM", options = listOf("NONE", "LOW", "MID", "HIGH"), selected = PHONE_DIM_STEPS.indexOf(phoneConfig.dimPercent), onSelect = { onPhoneConfigChange(phoneConfig.copy(dimPercent = PHONE_DIM_STEPS[it])) })
    }
    ToggleRow(label = "LETTERS ON KEYS", checked = phoneConfig.showLetters, onCheckedChange = { onPhoneConfigChange(phoneConfig.copy(showLetters = it)) })
    ToggleRow(label = "VIBRATE ON KEYS", checked = phoneConfig.haptics, onCheckedChange = { onPhoneConfigChange(phoneConfig.copy(haptics = it)) })
    SegmentedRow(label = "QUICK CALL RING (HOLD A DIGIT 2 S)", options = listOf("FILLS UP", "DRAINS"), selected = if (phoneConfig.holdRingDrain) 1 else 0, onSelect = { onPhoneConfigChange(phoneConfig.copy(holdRingDrain = it == 1)) })
    Text("QUICK CALLS: KEY 1–9 CALLS YOUR FAVORITES IN ORDER, OR WHOEVER YOU GIVE THAT KEY (LONG-PRESS A CONTACT). AN EMPTY KEY ASKS FOR A CONTACT.", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 6.dp))
}

private val PHONE_DIM_STEPS = listOf(0, 30, 55, 80)

/** LOCK SCREEN: Launcher's background as Android's live wallpaper (home + lock screen). */
@Composable
private fun LockScreenControls(line: Boolean, onLine: (Boolean) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var active by remember { mutableStateOf(false) }
    fun refresh() { active = runCatching { android.app.WallpaperManager.getInstance(context).wallpaperInfo?.packageName == context.packageName }.getOrDefault(false) }
    androidx.compose.runtime.LaunchedEffect(Unit) { refresh() }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { refresh() }
    Text("LOCK SCREEN", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 12.dp))
    if (active) Text("✓ THE LOCK SCREEN SHOWS THIS BACKGROUND — CHANGES HERE APPLY THERE TOO", color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 6.dp))
    LinkRow(text = if (active) "CHANGE ANDROID WALLPAPER" else "SHOW THIS BACKGROUND ON THE LOCK SCREEN", topPadding = 6.dp, onClick = {
        val intent = if (active) android.content.Intent(android.content.Intent.ACTION_SET_WALLPAPER)
        else android.content.Intent(android.app.WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER).putExtra(
            android.app.WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT,
            android.content.ComponentName(context, com.eversorhn.laun.ui.LauncherLiveWallpaper::class.java)
        )
        runCatching { picker.launch(intent) }.onFailure { runCatching { picker.launch(android.content.Intent(android.app.WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)) } }
    })
    ToggleRow(label = "TERMINAL LINE ON THE LOCK SCREEN", checked = line, onCheckedChange = onLine)
}

/** UI SOUND: the phone key sounds, also for tile taps, folders and the menu — each plays when picked. */
@Composable
private fun UiSoundGrid(selected: Int, onSelect: (Int) -> Unit) {
    val tones = remember { KeyTones() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { tones.release() } }
    ChoiceGrid(label = "UI SOUND (TILES, FOLDERS, MENU)", options = PHONE_KEY_SOUNDS, selected = selected, onSelect = { onSelect(it); tones.play(it, '5') })
}

/** STATUS BAR SIZE steps — 160 % is the most that still fits clock, status and icons in one line. */
private val HUD_SCALE_STEPS = listOf(100, 120, 140, 160)

/** Every searchable setting and the section it lives in. */
private val SETTINGS_INDEX = listOf(
    "TILE SIZE" to "TILES", "TEXT SIZE" to "TILES", "APP ICONS INSTEAD OF NAME" to "TILES", "ICON SIZE" to "TILES", "ICON PACK" to "TILES",
    "TILE CODES" to "TILES", "HIDE EMPTY TILES" to "TILES", "TILE COUNT" to "TILES",
    "PLACEMENT · GRID · SNAP · FREEFORM" to "LAYOUT", "LOCK TILES" to "LAYOUT", "SPACING" to "LAYOUT", "SCREEN EDGE · MARGINS" to "LAYOUT",
    "FILL EMPTY TILES WITH APPS" to "LAYOUT", "FILL BY MOST USED" to "LAYOUT",
    "BACKGROUND · WALLPAPER" to "STYLE", "BACKGROUND COLOR" to "STYLE", "BACKGROUND VISIBILITY" to "STYLE", "BACKGROUND BRIGHTNESS" to "STYLE",
    "TILE REVEAL ANIMATION" to "STYLE", "ANIMATION SPEED" to "STYLE", "FRAME RATE · HZ" to "STYLE", "NIGHT SHIFT" to "STYLE",
    "LOCK SCREEN · LIVE WALLPAPER" to "STYLE",
    "SHOW STATUS BAR" to "STATUS BAR", "CLOCK · DATE · MILLISECONDS" to "STATUS BAR", "BATTERY · BATTERY %" to "STATUS BAR",
    "SIGNAL · WIFI · BLUETOOTH" to "STATUS BAR", "STANDBY / ACTIVE · CURSOR" to "STATUS BAR", "OWN TEXT" to "STATUS BAR",
    "NOTIFICATIONS AS TICKER" to "STATUS BAR", "STATUS BAR COLOR" to "STATUS BAR", "STATUS BAR SIZE" to "STATUS BAR",
    "MAGNIFY UNDER FINGER" to "CONTROLS", "MAGNIFY EFFECT" to "CONTROLS", "SEARCH: OPEN UNIQUE MATCH" to "CONTROLS",
    "DOUBLE TAP TO LOCK" to "CONTROLS", "ALWAYS SHOW GRID" to "CONTROLS", "NOTIFICATION DOTS" to "CONTROLS",
    "BOOT EFFECT WHEN OPENING AN APP" to "CONTROLS", "UI SOUND · CLICK SOUNDS" to "CONTROLS", "TILE MENU DELAY · SETTINGS DELAY" to "CONTROLS",
    "OWN PHONE SCREEN · DIALER" to "PHONE", "PHONE COLOR · KEYPAD · KEY SIZE" to "PHONE", "KEY EFFECT · KEY SOUND" to "PHONE",
    "QUICK CALL RING" to "PHONE", "CALL SCREEN · CALL EFFECT · PHOTO" to "PHONE",
    "SET AS DEFAULT LAUNCHER" to "SYSTEM", "FULLSCREEN MODE · ANDROID STATUS BAR" to "SYSTEM", "EXPORT LAYOUT · BACKUP" to "SYSTEM",
    "IMPORT LAYOUT · RESTORE" to "SYSTEM", "FAQ · ABOUT" to "SYSTEM"
)

/** OWN TEXT: typed into the status bar instead of STANDBY / ACTIVE (types itself out there). */
@Composable
private fun StatusTextField(value: String, onChange: (String) -> Unit) {
    // Seeded once: re-seeding from every stored value while typing could drop fast keystrokes.
    var text by remember { mutableStateOf(value) }
    Text("OWN TEXT (INSTEAD OF STANDBY / ACTIVE)", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 10.dp))
    Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp).border(1.dp, LaunColors.border).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(">", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
        Box(modifier = Modifier.weight(1f)) {
            if (text.isEmpty()) Text("STANDBY / ACTIVE", color = LaunColors.dim2, fontFamily = MonoFontFamily, fontSize = 13.sp)
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { v -> val t = v.replace("\n", " ").take(24); text = t; onChange(t) },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 13.sp, letterSpacing = 1.sp),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(LaunColors.fg),
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (text.isNotEmpty()) Text("✕", color = LaunColors.dim, fontSize = 13.sp, modifier = Modifier.clickable { text = ""; onChange("") }.padding(start = 8.dp))
    }
}

/**
 * OWN CALL SCREEN: Launcher as Android's default phone app (needed for its own in-call screen),
 * plus the call screen's photo / effect defaults.
 */
@Composable
internal fun CallScreenControls(usePhoto: Boolean, onUsePhoto: (Boolean) -> Unit, defaultEffect: Int, onDefaultEffect: (Int) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var isDialer by remember { mutableStateOf(false) }
    fun refresh() {
        isDialer = if (android.os.Build.VERSION.SDK_INT >= 29) context.getSystemService(android.app.role.RoleManager::class.java)?.isRoleHeld(android.app.role.RoleManager.ROLE_DIALER) == true
        else context.getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage == context.packageName
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { refresh() }
    val notifPerm = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {}
    val roleLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) {
        refresh()
        if (isDialer && android.os.Build.VERSION.SDK_INT >= 33) notifPerm.launch(android.Manifest.permission.POST_NOTIFICATIONS)
    }
    Text("CALL SCREEN", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 12.dp))
    if (isDialer) {
        Text("✓ LAUNCHER IS THE PHONE APP — CALLS USE ITS OWN SCREEN", color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 6.dp))
        LinkRow(text = "GIVE PHONE BACK TO THE SYSTEM APP", topPadding = 6.dp, onClick = {
            runCatching { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
        })
    } else {
        LinkRow(text = "USE OWN CALL SCREEN (MAKE LAUNCHER THE PHONE APP)", topPadding = 6.dp, onClick = {
            if (android.os.Build.VERSION.SDK_INT >= 29) {
                context.getSystemService(android.app.role.RoleManager::class.java)?.createRequestRoleIntent(android.app.role.RoleManager.ROLE_DIALER)?.let { roleLauncher.launch(it) }
            } else {
                roleLauncher.launch(android.content.Intent(android.telecom.TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).putExtra(android.telecom.TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName))
            }
        })
        Text("CALLS THEN RUN THROUGH LAUNCHER, INCLUDING INCOMING AND EMERGENCY CALLS. YOU CAN SWITCH BACK ANY TIME.", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.6.sp, modifier = Modifier.padding(top = 6.dp))
    }
    ToggleRow(label = "CONTACT PHOTO WHEN THERE IS ONE", checked = usePhoto, onCheckedChange = onUsePhoto)
    ChoiceGrid(label = "CALL EFFECT (DEFAULT · LONG-PRESS A CONTACT FOR ITS OWN)", options = CALL_EFFECTS, selected = defaultEffect, onSelect = onDefaultEffect, columns = 4)
}
