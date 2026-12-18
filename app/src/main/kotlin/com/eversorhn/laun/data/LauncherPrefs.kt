package com.eversorhn.laun.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "launcher_prefs")

/** Sane upper bound on tile count — a full 5-ring hex-of-hexes, more than fits any phone screen. */
const val MAX_HEX_COUNT = 91

data class LauncherSettings(
    val hexSizeDp: Int = 84,
    /** Exact tile count, not snapped to symmetric ring totals — how many actually fit at the
     *  current size is the user's call; HexGrid's own capacity math + auto-shrink is the only
     *  backstop against a combination that doesn't fit the screen. */
    val hexCount: Int = 31,
    val hudVisible: Boolean = true,
    val hudShowStatus: Boolean = true,
    val hudShowClock: Boolean = true,
    val hudShowClockMillis: Boolean = false,
    val hudShowBattery: Boolean = true,
    val hudShowBatteryPercent: Boolean = false,
    val hudShowSignal: Boolean = true,
    val hudShowWifi: Boolean = false,
    val hudShowBluetooth: Boolean = false,
    val hudShowCursor: Boolean = true,
    val immersiveEnabled: Boolean = true,
    val showAppIcons: Boolean = false,
    /** Icon size as a percent of tile width — clamped to 20..75 wherever it's actually drawn, so
     *  there's always a margin inside the tile the icon can't cross. */
    val iconSizePercent: Int = 55,
    /** MAGNIFY UNDER FINGER: how much bigger (percent) the tile under a sliding finger gets; 0 = off. */
    val touchMagnifyPercent: Int = 0,
    /** TILE CODES: show the small 0x tag above each app name. */
    val showTileCodes: Boolean = true,
    /** TEXT SIZE of tile labels, percent of normal (labels still auto-shrink to fit). */
    val labelSizePercent: Int = 100,
    /** MAGNIFY UNDER FINGER effect, index into [MAGNIFY_EFFECTS]. */
    val magnifyEffect: Int = 1,
    /** Search: open the app as soon as the typed text fits only one. */
    val searchAutoOpen: Boolean = true,
    /** OWN PHONE SCREEN: the phone tile opens Launcher's own dial pad / favorites / recents. */
    val ownPhoneScreen: Boolean = true,
    /** PHONE screen look & feel (Settings → PHONE). */
    val phoneConfig: com.eversorhn.laun.ui.PhoneConfig = com.eversorhn.laun.ui.PhoneConfig(),
    /** Call screen: show the contact photo when there is one (otherwise the effect). */
    val callUsePhoto: Boolean = true,
    /** Call screen effect for everyone without their own, index into CALL_EFFECTS. */
    val callDefaultEffect: Int = 0,
    /** Per-contact call screen effect, keyed by the last 8 digits of the number. */
    val callEffects: Map<String, Int> = emptyMap(),
    /** FRAME RATE for animations: one of [FRAME_RATES]. */
    val animationFps: Int = 60,
    /** -1 = no reveal animation (tiles snap instantly); otherwise an index into [REVEAL_ANIMATIONS]. */
    val revealAnimation: Int = 0,
    val animationSpeed: Int = 50,
    val showWallpaper: Boolean = false,
    /** -1 = no animated background; otherwise an index into [BACKGROUND_ANIMATIONS]. Mutually
     *  exclusive with [showWallpaper] — LauncherScreen prefers this over the real wallpaper. */
    val backgroundAnimation: Int = -1,
    /** 0..100 — applies to whichever background is active (animated concept or real wallpaper). */
    val backgroundOpacity: Int = 100,
    /** 50..200% — brightness of the animated background's own elements (lines/nodes/particles),
     *  independent of [backgroundOpacity]'s overall dimming. Only applies to animated backgrounds. */
    val backgroundIntensity: Int = 100,
    /** 50..200% — visual size of the animated background's elements (particles/lines/shards).
     *  Only applies to animated backgrounds. */
    val backgroundEffectSize: Int = 100,
    /** #RRGGBB, one of the same 20 tile accent colors — tints the animated background's own
     *  elements (nodes/lines/particles/text). Null means the default white. Doesn't apply to
     *  OLED BLACK (a flat black fill with nothing to tint) or the real wallpaper. */
    val backgroundColor: String? = null,
    val hasShownDefaultLauncherHint: Boolean = false,
    val hasShownGestureHint: Boolean = false,
    val hasShownBatteryHint: Boolean = false,
    val tileColors: Map<String, String> = emptyMap(),
    /** One or more packages per slot — one is a normal tile, more than one is a folder tile. */
    val slotApps: Map<Int, List<String>> = emptyMap(),
    /** Per-app display name overrides, set via long-press-to-rename in the app picker — the tile,
     *  the picker list, and folders all show this instead of the app's real label once set. */
    val customAppNames: Map<String, String> = emptyMap(),
    /** When on, dragging a tile drops it at the exact pixel position released — no snapping to the
     *  honeycomb grid, no inset from the screen edge. Tiles still can't be dropped close enough to
     *  overlap each other (see HexGrid's free-position collision resolution) — that's the one thing
     *  that stays enforced even in this mode. Always among exactly the current COUNT tiles, same as
     *  the normal honeycomb — this only changes how they're arranged, never how many there are. */
    val freePositionMode: Boolean = false,
    /** ALIGN ASSIST inside FREEFORM: dragged tiles snap to the center line, to other tiles' rows/columns and to mirror positions — for symmetric free layouts. */
    val freeformAlign: Boolean = false,
    /** FREEFORM without the no-overlap rule: tiles land exactly where dropped, even on top of each other. */
    val freeformOverlap: Boolean = false,
    /** Explicit (x, y) in dp, top-left origin — only consulted while [freePositionMode] is on;
     *  a slot with no entry here still renders at its normal honeycomb position until dragged. */
    val freeformPositions: Map<Int, Pair<Float, Float>> = emptyMap(),
    /** When on (and [freePositionMode] is off), a drag can be released anywhere near a slot, not
     *  precisely on its own small hex hitbox, and it snaps to whichever slot is closest — the
     *  freedom of dragging anywhere, but always landing grid-aligned like a normal drag. */
    val snapMode: Boolean = false,
    /** When on, a drag can also target empty grid cells beyond the current [hexCount] tiles —
     *  as many as still physically fit on screen at the current tile size — instead of only the
     *  cells already in play. Dropping onto one of those pins the tile there directly, without
     *  touching any other tile or growing COUNT; dropping onto an already-occupied cell (in range
     *  or beyond it) still swaps, same as a normal drag. */
    val freeTilePlacement: Boolean = false,
    /** Seconds of holding still on a tile before its color menu opens by itself — 1..60. */
    val colorMenuDelayMs: Int = 700,
    /** Seconds of holding still on empty background before the main SETTINGS sheet opens by
     *  itself — 1..60, same shape as [colorMenuAutoOpenSeconds] but for the background long-press
     *  instead of a tile's own long-press. */
    val mainMenuDelayMs: Int = 700,
    /** Per-slot size override as a percent of the global SIZE setting — 50..200. A slot with no
     *  entry here renders at the normal, shared tile size. Set via the tile color menu's own SIZE
     *  slider, independent of position — resizing doesn't move the tile or its neighbors. */
    val tileSizeOverrides: Map<Int, Int> = emptyMap(),
    /** When on, the hex grid is shown immediately on launch/resume instead of the empty STANDBY
     *  screen that normally needs a tap to reveal it — the grid simply never collapses. Combine
     *  with [revealAnimation] = -1 for tiles that are just always there, no tap and no animation. */
    val alwaysShowGrid: Boolean = false,
    /** Per-app package name -> (icon pack package name, drawable name), set via an installed icon
     *  pack's own catalogue instead of the app's real icon or its name text. Overrides both the
     *  label and the icon everywhere that app's tile is drawn; resettable independently per app. */
    val tileIconOverrides: Map<String, Pair<String, String>> = emptyMap(),
    /** Extra gap between adjacent tile centers, dp — 0 is edge-to-edge, the honeycomb's original
     *  look. Shrinks how many tiles fit on screen at the current SIZE, same as a bigger SIZE would. */
    val tileSpacingDp: Int = 0,
    /** Screen margin per edge, dp, independent of the other three. */
    val marginTopDp: Int = 32,
    val marginBottomDp: Int = 32,
    val marginStartDp: Int = 32,
    val marginEndDp: Int = 32,
    /** When on, an unassigned slot isn't drawn while idle — no "+" placeholder — though it's still
     *  there and still tappable to assign an app; see HexGrid's own doc for the one exception
     *  (whichever empty slot is currently under the finger). */
    val hideEmptyTiles: Boolean = false,
    /** Package names hidden from the swipe-up app search list (long-press an entry there to hide
     *  it). Tiles already assigned to a hidden app keep working — this only trims the search list.
     *  Restored individually from Settings → SYSTEM → HIDDEN APPS. */
    val hiddenApps: Set<String> = emptySet(),
    /** LOCK LAYOUT — tiles can't be dragged around. */
    val layoutLocked: Boolean = false,
    /** Shows the fine-grained controls (per-edge margins, delays, milliseconds, …) in Settings. */
    val advancedSettings: Boolean = false,
    val hudShowDate: Boolean = false,
    /** Own text in the HUD's center instead of ACTIVE / STANDBY; empty = the default. */
    val hudCustomText: String = "",
    /** Live wallpaper: a terminal line (OWN TEXT or LOCKED) on the lock screen. */
    val lockScreenLine: Boolean = true,
    /** BOOT: a short "> EXEC APP" flash before an app opens. */
    val launchEffect: Boolean = true,
    /** Index into PHONE_KEY_SOUNDS for tile taps and menus; 0 = OFF. */
    val uiSound: Int = 0,
    /** NIGHT SHIFT: the background's color follows the time of day (only without an own color). */
    val nightShift: Boolean = false,
    /** New notifications run through the status bar as a terminal line (needs notification access). */
    val notifyTicker: Boolean = true,
    /** Status bar color (#RRGGBB); null = white. */
    val hudColor: String? = null,
    /** Status bar size in percent: 100 (default) up to 160. */
    val hudScalePercent: Int = 100,
    /** Folder tile names by slot index. A folder without one shows "FOLDER" + its first app. */
    val folderNames: Map<Int, String> = emptyMap(),
    /** Double-tap empty home screen to lock — opt-in, needs Launcher's accessibility service. */
    val doubleTapLock: Boolean = false,
    /** Dots on tiles of apps with notifications — opt-in, needs notification access. */
    val notificationDots: Boolean = false,
    /** Per-app tile effect: package -> (index into [TILE_EFFECTS], effect color #RRGGBB or null =
     *  the tile's own color). Keyed by package like tile colors, so it moves with the app. */
    val tileEffects: Map<String, Pair<Int, String?>> = emptyMap()
)

/** Idle effects a single tile can carry while the grid is open — index is what's persisted, so
 *  new entries are only ever appended. 0 = none. */
val TILE_EFFECTS = listOf(
    "NONE", "PULSE", "NEON", "PRISM", "ORBIT", "FLICKER", "HEARTBEAT", "GLITCH",
    "CIRCUIT", "DATASTREAM", "CORP SEAL", "ICE WALL", "SONAR", "ARC", "HOLO", "COUNTDOWN",
    "SYNAPSE", "OVERCLOCK", "FIREWALL", "REBOOT"
)

/** FRAME RATE choices (Hz). 30 saves battery; above 60 only helps on 90/120 Hz screens. */
val FRAME_RATES = listOf(30, 60, 90, 120)

/** MAGNIFY UNDER FINGER effects (2-column picker: keep the count even). */
val MAGNIFY_EFFECTS = listOf(
    "INSTANT", "SMOOTH", "SPRING", "GLOW", "LOCK-ON", "SPARKS",
    "GLITCH", "HOLO", "RIPPLE", "RADAR", "ELEVATE", "CALLOUT"
)

/** Long-press delays (press-down to menu), ms. */
const val MIN_MENU_DELAY_MS = 400
const val MAX_MENU_DELAY_MS = 3000

/** Rename is meant to shorten a label for a tile, not hold a paragraph — also keeps the picker
 *  list and folder rows from wrapping awkwardly. */
const val MAX_CUSTOM_APP_NAME_LENGTH = 24

/** Selectable tile reveal/close animations — index into this list is what's persisted, so new
 *  entries are only ever appended (HexTile's ANIM_* constants mirror these positions). */
val REVEAL_ANIMATIONS = listOf(
    "VOLTAGE SURGE", "SIGNAL LOCK-ON", "DATA PACKET PING", "SERVO LOCK ROTATE", "QUANTUM FLICKER",
    "BLOOM", "IRIS APERTURE", "WIREFRAME BUILD", "PIXEL DECODE", "GLITCH SLICE",
    "SHUTTER BLINDS", "HEX PULSE", "GYRO SPIN", "DEPLOY DROP", "RADAR WIPE"
)

/** Selectable animated backgrounds, rendered behind the grid — index into this list is persisted,
 *  so new entries are only ever appended; OLED BLACK keeps its original slot ([OLED_BLACK_INDEX])
 *  even though the picker shows it last. */
val BACKGROUND_ANIMATIONS = listOf(
    "NEURO LINKS", "CIRCUIT TRACE", "WARP TUNNEL", "SERVER GRID",
    "THREAT PING MAP", "SHARD DRIFT", "CIPHER SCROLL", "STARFIELD DRIFT", "OLED BLACK",
    "HEX MESH", "RADAR SWEEP", "DATA RAIN", "AURORA", "HORIZON GRID",
    "WAVEFORM", "DATA STREAM", "BINARY NOISE", "ORBITAL RINGS",
    // The NEURO family (see NeuroWallpapers.kt) — shown grouped right after NEURO LINKS in the picker.
    "NEURO · SYNAPSE BLOOM", "NEURO · GRID ROUTER", "NEURO · DEPTH CORTEX", "NEURO · GLITCH NET",
    "NEURO · TRACE ROUTE", "NEURO · ICE BREAKER", "NEURO · PARALLAX DEPTH", "NEURO · PULSE SYNC",
    "NEURO · MINIMAL WIRE",
    // The CYBER family (see CyberWallpapers.kt).
    "MEGACITY", "NEON RAIN", "HOLO GLOBE", "CYBER EYE"
)

/** First index of the NEURO family block — the picker lists these directly after NEURO LINKS. */
const val NEURO_VARIANT_FIRST = 18

/** The flat-black "background" — no elements to tint/size, and picking it also paints the real
 *  system wallpaper black. Not the list's lastIndex anymore, hence a named constant. */
const val OLED_BLACK_INDEX = 8

/**
 * Persists everything that was reset on every page reload in the demo.html prototype:
 * tile size/count, HUD/immersive toggles, per-app tile colors (keyed by package name, not
 * index — an index isn't a stable identity once the app list is the real installed set), and
 * which app (if any) is assigned to each grid slot (keyed by slot index — slots are fixed
 * positions in the honeycomb, independent of which app currently occupies them).
 */
class LauncherPrefs(private val context: Context) {

    private object Keys {
        val HEX_SIZE = intPreferencesKey("hex_size_dp")
        val HEX_COUNT = intPreferencesKey("hex_count")
        val HUD_VISIBLE = booleanPreferencesKey("hud_visible")
        val HUD_SHOW_STATUS = booleanPreferencesKey("hud_show_status")
        val HUD_SHOW_CLOCK = booleanPreferencesKey("hud_show_clock")
        val HUD_SHOW_CLOCK_MILLIS = booleanPreferencesKey("hud_show_clock_millis")
        val HUD_SHOW_BATTERY = booleanPreferencesKey("hud_show_battery")
        val HUD_SHOW_BATTERY_PERCENT = booleanPreferencesKey("hud_show_battery_percent")
        val HUD_SHOW_SIGNAL = booleanPreferencesKey("hud_show_signal")
        val HUD_SHOW_WIFI = booleanPreferencesKey("hud_show_wifi")
        val HUD_SHOW_BLUETOOTH = booleanPreferencesKey("hud_show_bluetooth")
        val HUD_SHOW_CURSOR = booleanPreferencesKey("hud_show_cursor")
        val IMMERSIVE_ENABLED = booleanPreferencesKey("immersive_enabled")
        val SHOW_APP_ICONS = booleanPreferencesKey("show_app_icons")
        val ICON_SIZE_PERCENT = intPreferencesKey("icon_size_percent")
        val TOUCH_MAGNIFY_PERCENT = intPreferencesKey("touch_magnify_percent")
        val SHOW_TILE_CODES = booleanPreferencesKey("show_tile_codes")
        val LABEL_SIZE_PERCENT = intPreferencesKey("label_size_percent")
        val MAGNIFY_EFFECT = intPreferencesKey("magnify_effect")
        val SEARCH_AUTO_OPEN = booleanPreferencesKey("search_auto_open")
        val OWN_PHONE_SCREEN = booleanPreferencesKey("own_phone_screen")
        val PHONE_LAYOUT = intPreferencesKey("phone_layout")
        val PHONE_KEY_EFFECT = intPreferencesKey("phone_key_effect")
        val PHONE_KEY_SIZE = intPreferencesKey("phone_key_size")
        val PHONE_LETTERS = booleanPreferencesKey("phone_letters")
        val PHONE_HAPTICS = booleanPreferencesKey("phone_haptics")
        val PHONE_KEY_SOUND = intPreferencesKey("phone_key_sound")
        val PHONE_START_TAB = intPreferencesKey("phone_start_tab")
        val PHONE_BACKGROUND = booleanPreferencesKey("phone_background")
        val PHONE_DIM = intPreferencesKey("phone_dim")
        val PHONE_ACCENT = stringPreferencesKey("phone_accent")
        val PHONE_QUICK_CALLS = stringSetPreferencesKey("phone_quick_calls")
        val HUD_CUSTOM_TEXT = stringPreferencesKey("hud_custom_text")
        val PHONE_HOLD_RING_DRAIN = booleanPreferencesKey("phone_hold_ring_drain")
        val LOCK_SCREEN_LINE = booleanPreferencesKey("lock_screen_line")
        val LAUNCH_EFFECT = booleanPreferencesKey("launch_effect")
        val UI_SOUND = intPreferencesKey("ui_sound")
        val NIGHT_SHIFT = booleanPreferencesKey("night_shift")
        val NOTIFY_TICKER = booleanPreferencesKey("notify_ticker")
        val HUD_COLOR = stringPreferencesKey("hud_color")
        val HUD_SCALE = intPreferencesKey("hud_scale")
        val CALL_USE_PHOTO = booleanPreferencesKey("call_use_photo")
        val CALL_DEFAULT_EFFECT = intPreferencesKey("call_default_effect")
        val CALL_EFFECTS = stringSetPreferencesKey("call_effects")
        val ANIMATION_FPS = intPreferencesKey("animation_fps")
        val REVEAL_ANIMATION = intPreferencesKey("reveal_animation")
        val ANIMATION_SPEED = intPreferencesKey("animation_speed")
        val SHOW_WALLPAPER = booleanPreferencesKey("show_wallpaper")
        val BACKGROUND_ANIMATION = intPreferencesKey("background_animation")
        val BACKGROUND_OPACITY = intPreferencesKey("background_opacity")
        val BACKGROUND_INTENSITY = intPreferencesKey("background_intensity")
        val BACKGROUND_EFFECT_SIZE = intPreferencesKey("background_effect_size")
        val BACKGROUND_COLOR = stringPreferencesKey("background_color")
        val HAS_SHOWN_DEFAULT_LAUNCHER_HINT = booleanPreferencesKey("has_shown_default_launcher_hint")
        val HAS_SHOWN_GESTURE_HINT = booleanPreferencesKey("has_shown_gesture_hint")
        val HAS_SHOWN_BATTERY_HINT = booleanPreferencesKey("has_shown_battery_hint")
        val TILE_COLORS = stringSetPreferencesKey("tile_colors")
        val SLOT_APPS = stringSetPreferencesKey("slot_apps")
        val CUSTOM_APP_NAMES = stringSetPreferencesKey("custom_app_names")
        val FREE_POSITION_MODE = booleanPreferencesKey("free_position_mode")
        val FREEFORM_ALIGN = booleanPreferencesKey("freeform_align")
        val FREEFORM_OVERLAP = booleanPreferencesKey("freeform_overlap")
        val SNAP_MODE = booleanPreferencesKey("snap_mode")
        val FREE_TILE_PLACEMENT = booleanPreferencesKey("free_tile_placement")
        val FREEFORM_POSITIONS = stringSetPreferencesKey("freeform_positions")
        val COLOR_MENU_DELAY_MS = intPreferencesKey("color_menu_delay_ms")
        val MAIN_MENU_DELAY_MS = intPreferencesKey("main_menu_delay_ms")
        val LAYOUT_LOCKED = booleanPreferencesKey("layout_locked")
        val ADVANCED_SETTINGS = booleanPreferencesKey("advanced_settings")
        val HUD_SHOW_DATE = booleanPreferencesKey("hud_show_date")
        val FOLDER_NAMES = stringSetPreferencesKey("folder_names")
        val DOUBLE_TAP_LOCK = booleanPreferencesKey("double_tap_lock")
        val NOTIFICATION_DOTS = booleanPreferencesKey("notification_dots")
        val TILE_EFFECTS = stringSetPreferencesKey("tile_effects")
        val TILE_SIZE_OVERRIDES = stringSetPreferencesKey("tile_size_overrides")
        val TILE_ICON_OVERRIDES = stringSetPreferencesKey("tile_icon_overrides")
        val ALWAYS_SHOW_GRID = booleanPreferencesKey("always_show_grid")
        val TILE_SPACING = intPreferencesKey("tile_spacing_dp")
        val MARGIN_TOP = intPreferencesKey("margin_top_dp")
        val MARGIN_BOTTOM = intPreferencesKey("margin_bottom_dp")
        val MARGIN_START = intPreferencesKey("margin_start_dp")
        val MARGIN_END = intPreferencesKey("margin_end_dp")
        val HIDE_EMPTY_TILES = booleanPreferencesKey("hide_empty_tiles")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
    }

    val settings: Flow<LauncherSettings> = context.dataStore.data.map { prefs ->
        LauncherSettings(
            hexSizeDp = prefs[Keys.HEX_SIZE] ?: 84,
            hexCount = (prefs[Keys.HEX_COUNT] ?: 31).coerceIn(1, MAX_HEX_COUNT),
            hudVisible = prefs[Keys.HUD_VISIBLE] ?: true,
            hudShowStatus = prefs[Keys.HUD_SHOW_STATUS] ?: true,
            hudShowClock = prefs[Keys.HUD_SHOW_CLOCK] ?: true,
            hudShowClockMillis = prefs[Keys.HUD_SHOW_CLOCK_MILLIS] ?: false,
            hudShowBattery = prefs[Keys.HUD_SHOW_BATTERY] ?: true,
            hudShowBatteryPercent = prefs[Keys.HUD_SHOW_BATTERY_PERCENT] ?: false,
            hudShowSignal = prefs[Keys.HUD_SHOW_SIGNAL] ?: true,
            hudShowWifi = prefs[Keys.HUD_SHOW_WIFI] ?: false,
            hudShowBluetooth = prefs[Keys.HUD_SHOW_BLUETOOTH] ?: false,
            hudShowCursor = prefs[Keys.HUD_SHOW_CURSOR] ?: true,
            immersiveEnabled = prefs[Keys.IMMERSIVE_ENABLED] ?: true,
            showAppIcons = prefs[Keys.SHOW_APP_ICONS] ?: false,
            iconSizePercent = (prefs[Keys.ICON_SIZE_PERCENT] ?: 55).coerceIn(20, 75),
            touchMagnifyPercent = (prefs[Keys.TOUCH_MAGNIFY_PERCENT] ?: 0).coerceIn(0, 80),
            showTileCodes = prefs[Keys.SHOW_TILE_CODES] ?: true,
            labelSizePercent = (prefs[Keys.LABEL_SIZE_PERCENT] ?: 100).coerceIn(70, 160),
            magnifyEffect = (prefs[Keys.MAGNIFY_EFFECT] ?: 1).let { if (it in MAGNIFY_EFFECTS.indices) it else 1 },
            searchAutoOpen = prefs[Keys.SEARCH_AUTO_OPEN] ?: true,
            ownPhoneScreen = prefs[Keys.OWN_PHONE_SCREEN] ?: true,
            callUsePhoto = prefs[Keys.CALL_USE_PHOTO] ?: true,
            callDefaultEffect = prefs[Keys.CALL_DEFAULT_EFFECT] ?: 0,
            callEffects = (prefs[Keys.CALL_EFFECTS] ?: emptySet()).mapNotNull { e -> e.split('|').takeIf { it.size == 2 }?.let { (k, v) -> v.toIntOrNull()?.let { k to it } } }.toMap(),
            phoneConfig = com.eversorhn.laun.ui.PhoneConfig(
                layout = (prefs[Keys.PHONE_LAYOUT] ?: 0).coerceIn(0, com.eversorhn.laun.ui.PHONE_LAYOUTS.size - 1),
                keyEffect = (prefs[Keys.PHONE_KEY_EFFECT] ?: 1).coerceIn(0, com.eversorhn.laun.ui.PHONE_KEY_EFFECTS.size - 1),
                keySizeDp = (prefs[Keys.PHONE_KEY_SIZE] ?: 84).coerceIn(56, 120),
                showLetters = prefs[Keys.PHONE_LETTERS] ?: true,
                haptics = prefs[Keys.PHONE_HAPTICS] ?: true,
                keySound = (prefs[Keys.PHONE_KEY_SOUND] ?: 0).coerceIn(0, com.eversorhn.laun.ui.PHONE_KEY_SOUNDS.size - 1),
                startTab = (prefs[Keys.PHONE_START_TAB] ?: 0).coerceIn(0, 3),
                showBackground = prefs[Keys.PHONE_BACKGROUND] ?: true,
                dimPercent = (prefs[Keys.PHONE_DIM] ?: 55).coerceIn(0, 90),
                accentColor = prefs[Keys.PHONE_ACCENT]?.takeIf { it.startsWith("#") },
                quickCalls = (prefs[Keys.PHONE_QUICK_CALLS] ?: emptySet()).mapNotNull { e -> e.split("|", limit = 2).takeIf { it.size == 2 }?.let { (d, n) -> d.toIntOrNull()?.takeIf { it in 1..9 }?.let { it to n } } }.toMap(),
                holdRingDrain = prefs[Keys.PHONE_HOLD_RING_DRAIN] ?: false
            ),
            animationFps = (prefs[Keys.ANIMATION_FPS] ?: 60).let { if (it in FRAME_RATES) it else 60 },
            revealAnimation = (prefs[Keys.REVEAL_ANIMATION] ?: 0).let {
                if (it == -1 || it in REVEAL_ANIMATIONS.indices) it else 0
            },
            animationSpeed = (prefs[Keys.ANIMATION_SPEED] ?: 50).coerceIn(0, 100),
            showWallpaper = prefs[Keys.SHOW_WALLPAPER] ?: false,
            backgroundAnimation = (prefs[Keys.BACKGROUND_ANIMATION] ?: -1).let {
                if (it in BACKGROUND_ANIMATIONS.indices) it else -1
            },
            backgroundOpacity = (prefs[Keys.BACKGROUND_OPACITY] ?: 100).coerceIn(0, 100),
            backgroundIntensity = (prefs[Keys.BACKGROUND_INTENSITY] ?: 100).coerceIn(50, 200),
            backgroundEffectSize = (prefs[Keys.BACKGROUND_EFFECT_SIZE] ?: 100).coerceIn(50, 200),
            backgroundColor = prefs[Keys.BACKGROUND_COLOR],
            hasShownDefaultLauncherHint = prefs[Keys.HAS_SHOWN_DEFAULT_LAUNCHER_HINT] ?: false,
            hasShownGestureHint = prefs[Keys.HAS_SHOWN_GESTURE_HINT] ?: false,
            hasShownBatteryHint = prefs[Keys.HAS_SHOWN_BATTERY_HINT] ?: false,
            tileColors = (prefs[Keys.TILE_COLORS] ?: emptySet())
                .mapNotNull { entry ->
                    val i = entry.indexOf('|')
                    if (i < 0) null else entry.substring(0, i) to entry.substring(i + 1)
                }
                .toMap(),
            // Multiple entries sharing the same slot index naturally become that slot's folder —
            // no separate storage format needed for "more than one app in a slot".
            slotApps = (prefs[Keys.SLOT_APPS] ?: emptySet())
                .mapNotNull { entry ->
                    val i = entry.indexOf('|')
                    if (i < 0) null else entry.substring(0, i).toIntOrNull()?.let { it to entry.substring(i + 1) }
                }
                .groupBy({ it.first }, { it.second }),
            customAppNames = (prefs[Keys.CUSTOM_APP_NAMES] ?: emptySet())
                .mapNotNull { entry ->
                    val i = entry.indexOf('|')
                    if (i < 0) null else entry.substring(0, i) to entry.substring(i + 1)
                }
                .toMap(),
            freePositionMode = prefs[Keys.FREE_POSITION_MODE] ?: false,
            freeformAlign = prefs[Keys.FREEFORM_ALIGN] ?: false,
            freeformOverlap = prefs[Keys.FREEFORM_OVERLAP] ?: false,
            snapMode = prefs[Keys.SNAP_MODE] ?: false,
            freeTilePlacement = prefs[Keys.FREE_TILE_PLACEMENT] ?: false,
            freeformPositions = (prefs[Keys.FREEFORM_POSITIONS] ?: emptySet())
                .mapNotNull { entry ->
                    val parts = entry.split('|')
                    if (parts.size != 3) return@mapNotNull null
                    val idx = parts[0].toIntOrNull() ?: return@mapNotNull null
                    val x = parts[1].toFloatOrNull() ?: return@mapNotNull null
                    val y = parts[2].toFloatOrNull() ?: return@mapNotNull null
                    idx to (x to y)
                }
                .toMap(),
            colorMenuDelayMs = (prefs[Keys.COLOR_MENU_DELAY_MS] ?: 700).coerceIn(MIN_MENU_DELAY_MS, MAX_MENU_DELAY_MS),
            mainMenuDelayMs = (prefs[Keys.MAIN_MENU_DELAY_MS] ?: 700).coerceIn(MIN_MENU_DELAY_MS, MAX_MENU_DELAY_MS),
            tileSizeOverrides = (prefs[Keys.TILE_SIZE_OVERRIDES] ?: emptySet())
                .mapNotNull { entry ->
                    val i = entry.indexOf('|')
                    if (i < 0) return@mapNotNull null
                    val idx = entry.substring(0, i).toIntOrNull() ?: return@mapNotNull null
                    val percent = entry.substring(i + 1).toIntOrNull() ?: return@mapNotNull null
                    idx to percent.coerceIn(50, 200)
                }
                .toMap(),
            alwaysShowGrid = prefs[Keys.ALWAYS_SHOW_GRID] ?: false,
            tileIconOverrides = (prefs[Keys.TILE_ICON_OVERRIDES] ?: emptySet())
                .mapNotNull { entry ->
                    val parts = entry.split('|', limit = 3)
                    if (parts.size != 3) return@mapNotNull null
                    parts[0] to (parts[1] to parts[2])
                }
                .toMap(),
            tileSpacingDp = (prefs[Keys.TILE_SPACING] ?: 0).coerceIn(0, 100),
            marginTopDp = (prefs[Keys.MARGIN_TOP] ?: 32).coerceIn(0, 200),
            marginBottomDp = (prefs[Keys.MARGIN_BOTTOM] ?: 32).coerceIn(0, 200),
            marginStartDp = (prefs[Keys.MARGIN_START] ?: 32).coerceIn(0, 200),
            marginEndDp = (prefs[Keys.MARGIN_END] ?: 32).coerceIn(0, 200),
            hideEmptyTiles = prefs[Keys.HIDE_EMPTY_TILES] ?: false,
            hiddenApps = prefs[Keys.HIDDEN_APPS] ?: emptySet(),
            layoutLocked = prefs[Keys.LAYOUT_LOCKED] ?: false,
            advancedSettings = prefs[Keys.ADVANCED_SETTINGS] ?: false,
            hudShowDate = prefs[Keys.HUD_SHOW_DATE] ?: false,
            hudCustomText = prefs[Keys.HUD_CUSTOM_TEXT].orEmpty(),
            lockScreenLine = prefs[Keys.LOCK_SCREEN_LINE] ?: true,
            launchEffect = prefs[Keys.LAUNCH_EFFECT] ?: true,
            uiSound = (prefs[Keys.UI_SOUND] ?: 0).coerceIn(0, com.eversorhn.laun.ui.PHONE_KEY_SOUNDS.size - 1),
            nightShift = prefs[Keys.NIGHT_SHIFT] ?: false,
            notifyTicker = prefs[Keys.NOTIFY_TICKER] ?: true,
            hudColor = prefs[Keys.HUD_COLOR]?.takeIf { it.startsWith("#") },
            hudScalePercent = (prefs[Keys.HUD_SCALE] ?: 100).coerceIn(100, 160),
            doubleTapLock = prefs[Keys.DOUBLE_TAP_LOCK] ?: false,
            notificationDots = prefs[Keys.NOTIFICATION_DOTS] ?: false,
            tileEffects = (prefs[Keys.TILE_EFFECTS] ?: emptySet())
                .mapNotNull { entry ->
                    val parts = entry.split('|')
                    if (parts.size < 2) return@mapNotNull null
                    val idx = parts[1].toIntOrNull()?.takeIf { it in TILE_EFFECTS.indices } ?: return@mapNotNull null
                    parts[0] to (idx to parts.getOrNull(2)?.takeIf { it.startsWith("#") })
                }
                .toMap(),
            folderNames = (prefs[Keys.FOLDER_NAMES] ?: emptySet())
                .mapNotNull { entry ->
                    val i = entry.indexOf('|')
                    if (i < 0) null else entry.substring(0, i).toIntOrNull()?.let { it to entry.substring(i + 1) }
                }
                .toMap()
        )
    }

    suspend fun setHexSize(dp: Int) {
        context.dataStore.edit { it[Keys.HEX_SIZE] = dp }
    }

    suspend fun setHexCount(count: Int) {
        context.dataStore.edit { it[Keys.HEX_COUNT] = count.coerceIn(1, MAX_HEX_COUNT) }
    }

    suspend fun setHudVisible(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_VISIBLE] = visible }
    }

    suspend fun setHudShowStatus(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_STATUS] = visible }
    }

    suspend fun setHudShowClock(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_CLOCK] = visible }
    }

    suspend fun setHudShowClockMillis(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_CLOCK_MILLIS] = visible }
    }

    suspend fun setHudShowBattery(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_BATTERY] = visible }
    }

    suspend fun setHudShowBatteryPercent(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_BATTERY_PERCENT] = visible }
    }

    suspend fun setHudShowSignal(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_SIGNAL] = visible }
    }

    suspend fun setHudShowWifi(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_WIFI] = visible }
    }

    suspend fun setHudShowBluetooth(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_BLUETOOTH] = visible }
    }

    suspend fun setHudShowCursor(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_CURSOR] = visible }
    }

    suspend fun setImmersiveEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.IMMERSIVE_ENABLED] = enabled }
    }

    suspend fun setShowAppIcons(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_APP_ICONS] = show }
    }

    suspend fun setIconSizePercent(percent: Int) {
        context.dataStore.edit { it[Keys.ICON_SIZE_PERCENT] = percent.coerceIn(20, 75) }
    }

    suspend fun setTouchMagnifyPercent(percent: Int) {
        context.dataStore.edit { it[Keys.TOUCH_MAGNIFY_PERCENT] = percent.coerceIn(0, 80) }
    }

    suspend fun setShowTileCodes(show: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_TILE_CODES] = show }
    }

    suspend fun setLabelSizePercent(percent: Int) {
        context.dataStore.edit { it[Keys.LABEL_SIZE_PERCENT] = percent.coerceIn(70, 160) }
    }

    suspend fun setMagnifyEffect(index: Int) {
        context.dataStore.edit { it[Keys.MAGNIFY_EFFECT] = index }
    }

    suspend fun setSearchAutoOpen(on: Boolean) {
        context.dataStore.edit { it[Keys.SEARCH_AUTO_OPEN] = on }
    }

    suspend fun setOwnPhoneScreen(on: Boolean) {
        context.dataStore.edit { it[Keys.OWN_PHONE_SCREEN] = on }
    }

    suspend fun setCallUsePhoto(on: Boolean) { context.dataStore.edit { it[Keys.CALL_USE_PHOTO] = on } }

    suspend fun setCallDefaultEffect(index: Int) { context.dataStore.edit { it[Keys.CALL_DEFAULT_EFFECT] = index } }

    /** [index] null = back to the default effect. */
    suspend fun setCallEffect(numberKey: String, index: Int?) {
        context.dataStore.edit { prefs ->
            val rest = (prefs[Keys.CALL_EFFECTS] ?: emptySet()).filterNot { it.startsWith("$numberKey|") }.toMutableSet()
            if (index != null) rest += "$numberKey|$index"
            prefs[Keys.CALL_EFFECTS] = rest
        }
    }

    suspend fun setPhoneConfig(c: com.eversorhn.laun.ui.PhoneConfig) {
        context.dataStore.edit {
            it[Keys.PHONE_LAYOUT] = c.layout
            it[Keys.PHONE_KEY_EFFECT] = c.keyEffect
            it[Keys.PHONE_KEY_SIZE] = c.keySizeDp
            it[Keys.PHONE_LETTERS] = c.showLetters
            it[Keys.PHONE_HAPTICS] = c.haptics
            it[Keys.PHONE_KEY_SOUND] = c.keySound
            it[Keys.PHONE_START_TAB] = c.startTab
            it[Keys.PHONE_BACKGROUND] = c.showBackground
            it[Keys.PHONE_DIM] = c.dimPercent
            if (c.accentColor != null) it[Keys.PHONE_ACCENT] = c.accentColor else it.remove(Keys.PHONE_ACCENT)
            it[Keys.PHONE_HOLD_RING_DRAIN] = c.holdRingDrain
            it[Keys.PHONE_QUICK_CALLS] = c.quickCalls.map { (d, n) -> "$d|$n" }.toSet()
        }
    }

    suspend fun setLaunchEffect(on: Boolean) { context.dataStore.edit { it[Keys.LAUNCH_EFFECT] = on } }
    suspend fun setUiSound(index: Int) { context.dataStore.edit { it[Keys.UI_SOUND] = index } }
    suspend fun setNightShift(on: Boolean) { context.dataStore.edit { it[Keys.NIGHT_SHIFT] = on } }
    suspend fun setHudScale(percent: Int) { context.dataStore.edit { it[Keys.HUD_SCALE] = percent.coerceIn(100, 160) } }
    suspend fun setHudColor(hex: String?) { context.dataStore.edit { if (hex == null) it.remove(Keys.HUD_COLOR) else it[Keys.HUD_COLOR] = hex } }
    suspend fun setNotifyTicker(on: Boolean) { context.dataStore.edit { it[Keys.NOTIFY_TICKER] = on } }

    suspend fun setLockScreenLine(on: Boolean) { context.dataStore.edit { it[Keys.LOCK_SCREEN_LINE] = on } }

    suspend fun setHudCustomText(text: String) {
        context.dataStore.edit { if (text.isBlank()) it.remove(Keys.HUD_CUSTOM_TEXT) else it[Keys.HUD_CUSTOM_TEXT] = text.take(24) }
    }

    suspend fun setAnimationFps(fps: Int) {
        context.dataStore.edit { it[Keys.ANIMATION_FPS] = fps }
    }

    suspend fun setRevealAnimation(index: Int) {
        context.dataStore.edit { it[Keys.REVEAL_ANIMATION] = index.coerceIn(-1, REVEAL_ANIMATIONS.size - 1) }
    }

    suspend fun setAnimationSpeed(speed: Int) {
        context.dataStore.edit { it[Keys.ANIMATION_SPEED] = speed.coerceIn(0, 100) }
    }

    suspend fun setShowWallpaper(show: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SHOW_WALLPAPER] = show
            if (show) prefs[Keys.BACKGROUND_ANIMATION] = -1
        }
    }

    /** -1 clears the animated background; also turns off the real wallpaper (mutually exclusive). */
    suspend fun setBackgroundAnimation(index: Int) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_ANIMATION] = index.coerceIn(-1, BACKGROUND_ANIMATIONS.size - 1)
            if (index >= 0) prefs[Keys.SHOW_WALLPAPER] = false
        }
    }

    suspend fun setBackgroundOpacity(percent: Int) {
        context.dataStore.edit { it[Keys.BACKGROUND_OPACITY] = percent.coerceIn(0, 100) }
    }

    suspend fun setBackgroundIntensity(percent: Int) {
        context.dataStore.edit { it[Keys.BACKGROUND_INTENSITY] = percent.coerceIn(50, 200) }
    }

    /** Null clears the override, back to the default white. */
    suspend fun setBackgroundColor(colorHex: String?) {
        context.dataStore.edit { prefs ->
            if (colorHex != null) prefs[Keys.BACKGROUND_COLOR] = colorHex else prefs.remove(Keys.BACKGROUND_COLOR)
        }
    }

    suspend fun setBackgroundEffectSize(percent: Int) {
        context.dataStore.edit { it[Keys.BACKGROUND_EFFECT_SIZE] = percent.coerceIn(50, 200) }
    }

    suspend fun setHasShownDefaultLauncherHint(shown: Boolean) {
        context.dataStore.edit { it[Keys.HAS_SHOWN_DEFAULT_LAUNCHER_HINT] = shown }
    }

    suspend fun setHasShownGestureHint(shown: Boolean) {
        context.dataStore.edit { it[Keys.HAS_SHOWN_GESTURE_HINT] = shown }
    }

    suspend fun setHasShownBatteryHint(shown: Boolean) {
        context.dataStore.edit { it[Keys.HAS_SHOWN_BATTERY_HINT] = shown }
    }

    /**
     * Resets the settings-panel controls (grid, appearance, animation, HUD, system toggles) back
     * to their defaults. Deliberately leaves slotApps/tileColors/onboarding-hint flags alone —
     * this is "undo my settings fiddling," not "wipe my home screen."
     */
    suspend fun resetSettings() {
        val d = LauncherSettings()
        context.dataStore.edit { prefs ->
            prefs[Keys.HEX_SIZE] = d.hexSizeDp
            prefs[Keys.HEX_COUNT] = d.hexCount
            prefs[Keys.HUD_VISIBLE] = d.hudVisible
            prefs[Keys.HUD_SHOW_STATUS] = d.hudShowStatus
            prefs[Keys.HUD_SHOW_CLOCK] = d.hudShowClock
            prefs[Keys.HUD_SHOW_CLOCK_MILLIS] = d.hudShowClockMillis
            prefs[Keys.HUD_SHOW_BATTERY] = d.hudShowBattery
            prefs[Keys.HUD_SHOW_BATTERY_PERCENT] = d.hudShowBatteryPercent
            prefs[Keys.HUD_SHOW_SIGNAL] = d.hudShowSignal
            prefs[Keys.HUD_SHOW_WIFI] = d.hudShowWifi
            prefs[Keys.HUD_SHOW_BLUETOOTH] = d.hudShowBluetooth
            prefs[Keys.HUD_SHOW_CURSOR] = d.hudShowCursor
            prefs[Keys.IMMERSIVE_ENABLED] = d.immersiveEnabled
            prefs[Keys.SHOW_APP_ICONS] = d.showAppIcons
            prefs[Keys.ICON_SIZE_PERCENT] = d.iconSizePercent
            prefs[Keys.TOUCH_MAGNIFY_PERCENT] = d.touchMagnifyPercent
            prefs[Keys.SHOW_TILE_CODES] = d.showTileCodes
            prefs[Keys.LABEL_SIZE_PERCENT] = d.labelSizePercent
            prefs[Keys.MAGNIFY_EFFECT] = d.magnifyEffect
            prefs[Keys.SEARCH_AUTO_OPEN] = d.searchAutoOpen
            prefs[Keys.OWN_PHONE_SCREEN] = d.ownPhoneScreen
            prefs[Keys.ANIMATION_FPS] = d.animationFps
            prefs[Keys.REVEAL_ANIMATION] = d.revealAnimation
            prefs[Keys.ANIMATION_SPEED] = d.animationSpeed
            prefs[Keys.SHOW_WALLPAPER] = d.showWallpaper
            prefs[Keys.BACKGROUND_ANIMATION] = d.backgroundAnimation
            prefs[Keys.BACKGROUND_OPACITY] = d.backgroundOpacity
            prefs[Keys.BACKGROUND_INTENSITY] = d.backgroundIntensity
            prefs[Keys.BACKGROUND_EFFECT_SIZE] = d.backgroundEffectSize
            prefs.remove(Keys.BACKGROUND_COLOR)
            prefs[Keys.FREE_POSITION_MODE] = d.freePositionMode
            prefs[Keys.FREEFORM_ALIGN] = d.freeformAlign
            prefs[Keys.FREEFORM_OVERLAP] = d.freeformOverlap
            prefs[Keys.SNAP_MODE] = d.snapMode
            prefs[Keys.FREE_TILE_PLACEMENT] = d.freeTilePlacement
            prefs[Keys.COLOR_MENU_DELAY_MS] = d.colorMenuDelayMs
            prefs[Keys.MAIN_MENU_DELAY_MS] = d.mainMenuDelayMs
            prefs[Keys.HUD_SHOW_DATE] = d.hudShowDate
            prefs[Keys.ALWAYS_SHOW_GRID] = d.alwaysShowGrid
            prefs[Keys.TILE_SPACING] = d.tileSpacingDp
            prefs[Keys.MARGIN_TOP] = d.marginTopDp
            prefs[Keys.MARGIN_BOTTOM] = d.marginBottomDp
            prefs[Keys.MARGIN_START] = d.marginStartDp
            prefs[Keys.MARGIN_END] = d.marginEndDp
            prefs[Keys.HIDE_EMPTY_TILES] = d.hideEmptyTiles
        }
    }

    suspend fun setTileColor(packageName: String, colorHex: String?) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.TILE_COLORS] ?: emptySet())
                .filterNot { it.startsWith("$packageName|") }
                .toMutableSet()
            if (colorHex != null) current += "$packageName|$colorHex"
            prefs[Keys.TILE_COLORS] = current
        }
    }

    /** Blank or null clears the override, reverting to the app's real label. */
    suspend fun setCustomAppName(packageName: String, name: String?) {
        val trimmed = name?.trim()?.take(MAX_CUSTOM_APP_NAME_LENGTH)
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_APP_NAMES] ?: emptySet())
                .filterNot { it.startsWith("$packageName|") }
                .toMutableSet()
            if (!trimmed.isNullOrEmpty()) current += "$packageName|$trimmed"
            prefs[Keys.CUSTOM_APP_NAMES] = current
        }
    }

    suspend fun setColorMenuDelayMs(ms: Int) {
        context.dataStore.edit { it[Keys.COLOR_MENU_DELAY_MS] = ms.coerceIn(MIN_MENU_DELAY_MS, MAX_MENU_DELAY_MS) }
    }

    suspend fun setMainMenuDelayMs(ms: Int) {
        context.dataStore.edit { it[Keys.MAIN_MENU_DELAY_MS] = ms.coerceIn(MIN_MENU_DELAY_MS, MAX_MENU_DELAY_MS) }
    }

    /** null clears the override, reverting the slot to the shared SIZE setting. */
    suspend fun setTileSizeOverride(index: Int, percent: Int?) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.TILE_SIZE_OVERRIDES] ?: emptySet())
                .filterNot { it.startsWith("$index|") }
                .toMutableSet()
            if (percent != null) current += "$index|${percent.coerceIn(50, 200)}"
            prefs[Keys.TILE_SIZE_OVERRIDES] = current
        }
    }

    /** Both null clears the override, reverting the tile to its real icon and name. */
    suspend fun setTileIconOverride(packageName: String, iconPackPackage: String?, drawableName: String?) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.TILE_ICON_OVERRIDES] ?: emptySet())
                .filterNot { it.startsWith("$packageName|") }
                .toMutableSet()
            if (iconPackPackage != null && drawableName != null) {
                current += "$packageName|$iconPackPackage|$drawableName"
            }
            prefs[Keys.TILE_ICON_OVERRIDES] = current
        }
    }

    suspend fun setFreeformOverlap(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FREEFORM_OVERLAP] = enabled }
    }

    suspend fun setFreeformAlign(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FREEFORM_ALIGN] = enabled }
    }

    suspend fun setFreePositionMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FREE_POSITION_MODE] = enabled }
    }

    suspend fun setSnapMode(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SNAP_MODE] = enabled }
    }

    suspend fun setFreeTilePlacement(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FREE_TILE_PLACEMENT] = enabled }
    }

    suspend fun setTileSpacing(dp: Int) {
        context.dataStore.edit { it[Keys.TILE_SPACING] = dp.coerceIn(0, 100) }
    }

    suspend fun setMarginTop(dp: Int) {
        context.dataStore.edit { it[Keys.MARGIN_TOP] = dp.coerceIn(0, 200) }
    }

    suspend fun setMarginBottom(dp: Int) {
        context.dataStore.edit { it[Keys.MARGIN_BOTTOM] = dp.coerceIn(0, 200) }
    }

    suspend fun setMarginStart(dp: Int) {
        context.dataStore.edit { it[Keys.MARGIN_START] = dp.coerceIn(0, 200) }
    }

    suspend fun setMarginEnd(dp: Int) {
        context.dataStore.edit { it[Keys.MARGIN_END] = dp.coerceIn(0, 200) }
    }

    suspend fun setHideEmptyTiles(enabled: Boolean) {
        context.dataStore.edit { it[Keys.HIDE_EMPTY_TILES] = enabled }
    }

    /** Hides/unhides one app in the swipe-up search list. Deliberately not part of [resetSettings]
     *  — like slotApps and tileColors, it's home-screen content, not a settings-panel knob. */
    suspend fun setAppHidden(packageName: String, hidden: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.HIDDEN_APPS] ?: emptySet()
            prefs[Keys.HIDDEN_APPS] = if (hidden) current + packageName else current - packageName
        }
    }

    suspend fun setAlwaysShowGrid(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ALWAYS_SHOW_GRID] = enabled }
    }

    suspend fun setFreeformPosition(index: Int, x: Float, y: Float) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.FREEFORM_POSITIONS] ?: emptySet())
                .filterNot { it.startsWith("$index|") }
                .toMutableSet()
            current += "$index|$x|$y"
            prefs[Keys.FREEFORM_POSITIONS] = current
        }
    }

    /**
     * Swaps the contents of two slots in ONE DataStore edit. Doing it as two [setSlotApps] calls
     * meant two writes and two emissions — in between, the moved app was missing from the grid
     * (a visible flicker), and a process death between the two writes lost it from both slots.
     */
    suspend fun swapSlots(from: Int, to: Int) {
        if (from == to) return
        context.dataStore.edit { prefs ->
            // Everything stored per slot moves with the tile: its apps, folder name and own SIZE.
            // (Before, only the apps moved — a resized tile or a folder name stayed behind on the
            // old spot and seemed to jump to another tile.)
            for (key in listOf(Keys.SLOT_APPS, Keys.FOLDER_NAMES, Keys.TILE_SIZE_OVERRIDES, Keys.FREEFORM_POSITIONS)) {
                val current = prefs[key] ?: continue
                prefs[key] = current.mapTo(LinkedHashSet()) { entry ->
                    val i = entry.indexOf('|')
                    when (if (i < 0) null else entry.substring(0, i).toIntOrNull()) {
                        from -> "$to${entry.substring(i)}"
                        to -> "$from${entry.substring(i)}"
                        else -> entry
                    }
                }
            }
        }
    }

    /**
     * Replaces the full set of apps occupying a grid slot — an empty list clears it.
     * Also strips [packageNames] out of every OTHER slot first, since an app can only
     * live in one slot at a time — otherwise a re-assigned app stays dangling in its old
     * (possibly hidden/pinned) slot and renders as a duplicate tile.
     */
    suspend fun setSlotApps(slotIndex: Int, packageNames: List<String>) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.SLOT_APPS] ?: emptySet())
                .filterNot { entry ->
                    entry.startsWith("$slotIndex|") || entry.substringAfter("|") in packageNames
                }
                .toMutableSet()
            packageNames.forEach { pkg -> current += "$slotIndex|$pkg" }
            prefs[Keys.SLOT_APPS] = current
            // An emptied slot forgets its folder name and own size — the next app placed there
            // starts clean instead of inheriting them.
            if (packageNames.isEmpty()) {
                prefs[Keys.FOLDER_NAMES]?.let { set -> prefs[Keys.FOLDER_NAMES] = set.filterNot { it.startsWith("$slotIndex|") }.toSet() }
                prefs[Keys.TILE_SIZE_OVERRIDES]?.let { set -> prefs[Keys.TILE_SIZE_OVERRIDES] = set.filterNot { it.startsWith("$slotIndex|") }.toSet() }
            }
        }
    }

    suspend fun setDoubleTapLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.DOUBLE_TAP_LOCK] = enabled }
    }

    /** effect 0 (NONE) clears it. */
    suspend fun setTileEffect(packageName: String, effect: Int, colorHex: String?) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.TILE_EFFECTS] ?: emptySet()).filterNot { it.startsWith("$packageName|") }.toMutableSet()
            if (effect > 0) current += "$packageName|$effect" + (colorHex?.let { "|$it" } ?: "")
            prefs[Keys.TILE_EFFECTS] = current
        }
    }

    suspend fun setNotificationDots(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATION_DOTS] = enabled }
    }

    suspend fun setLayoutLocked(locked: Boolean) {
        context.dataStore.edit { it[Keys.LAYOUT_LOCKED] = locked }
    }

    suspend fun setAdvancedSettings(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ADVANCED_SETTINGS] = enabled }
    }

    suspend fun setHudShowDate(visible: Boolean) {
        context.dataStore.edit { it[Keys.HUD_SHOW_DATE] = visible }
    }

    /** Blank or null clears the name. */
    suspend fun setFolderName(slotIndex: Int, name: String?) {
        val trimmed = name?.trim()?.take(MAX_CUSTOM_APP_NAME_LENGTH)
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.FOLDER_NAMES] ?: emptySet()).filterNot { it.startsWith("$slotIndex|") }.toMutableSet()
            if (!trimmed.isNullOrEmpty()) current += "$slotIndex|$trimmed"
            prefs[Keys.FOLDER_NAMES] = current
        }
    }

    /** AUTO-FILL: puts one app into each given empty slot, in one write. */
    suspend fun fillSlots(assignments: Map<Int, String>) {
        if (assignments.isEmpty()) return
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.SLOT_APPS] ?: emptySet()).toMutableSet()
            val taken = current.map { it.substringAfter('|') }.toSet()
            val occupied = current.mapNotNull { it.substringBefore('|').toIntOrNull() }.toSet()
            assignments.forEach { (slot, pkg) -> if (slot !in occupied && pkg !in taken) current += "$slot|$pkg" }
            prefs[Keys.SLOT_APPS] = current
        }
    }

    /** Applies an icon pack to every app it has an icon for (null pack = remove all pack icons,
     *  keeping Launcher's own built-in glyph choices). One write for the whole set. */
    suspend fun applyIconPackToAll(iconPackPackage: String?, matches: Map<String, String>) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.TILE_ICON_OVERRIDES] ?: emptySet())
                .filter { entry -> entry.split('|', limit = 3).getOrNull(1) == BUILTIN_ICON_PACK }
                .toMutableSet()
            if (iconPackPackage != null) {
                val builtinPkgs = current.map { it.substringBefore('|') }.toSet()
                matches.forEach { (pkg, drawable) -> if (pkg !in builtinPkgs) current += "$pkg|$iconPackPackage|$drawable" }
            }
            prefs[Keys.TILE_ICON_OVERRIDES] = current
        }
    }

    /** One-tap looks: sets background, reveal animation and HUD together. */
    suspend fun applyPreset(preset: LookPreset) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_ANIMATION] = preset.background
            prefs[Keys.SHOW_WALLPAPER] = false
            prefs[Keys.REVEAL_ANIMATION] = preset.reveal
            prefs[Keys.ANIMATION_SPEED] = preset.speed
            prefs[Keys.BACKGROUND_OPACITY] = 100
            prefs[Keys.BACKGROUND_INTENSITY] = preset.intensity
            prefs[Keys.BACKGROUND_EFFECT_SIZE] = 100
            if (preset.color != null) prefs[Keys.BACKGROUND_COLOR] = preset.color else prefs.remove(Keys.BACKGROUND_COLOR)
            prefs[Keys.HUD_VISIBLE] = true
            prefs[Keys.HUD_SHOW_CLOCK_MILLIS] = preset.millis
            prefs[Keys.HUD_SHOW_CURSOR] = preset.cursor
            prefs[Keys.SHOW_APP_ICONS] = preset.icons
        }
    }

    /** Everything — settings and home-screen layout — as JSON, for EXPORT/IMPORT. */
    suspend fun exportJson(): String {
        val prefs = context.dataStore.data.first()
        val root = org.json.JSONObject()
        root.put("launcher_backup", 1)
        val values = org.json.JSONObject()
        prefs.asMap().forEach { (key, v) ->
            val o = org.json.JSONObject()
            when (v) {
                is Boolean -> { o.put("t", "b"); o.put("v", v) }
                is Int -> { o.put("t", "i"); o.put("v", v) }
                is String -> { o.put("t", "s"); o.put("v", v) }
                is Set<*> -> { o.put("t", "ss"); o.put("v", org.json.JSONArray(v.map { it.toString() })) }
                else -> return@forEach
            }
            values.put(key.name, o)
        }
        root.put("values", values)
        return root.toString(2)
    }

    /** Replaces everything with a backup made by [exportJson]. Returns false for a bad file. */
    suspend fun importJson(json: String): Boolean {
        val values = runCatching { org.json.JSONObject(json).takeIf { it.has("launcher_backup") || it.has("laun_backup") }?.getJSONObject("values") }.getOrNull() ?: return false
        context.dataStore.edit { prefs ->
            prefs.clear()
            values.keys().forEach { name ->
                val o = values.getJSONObject(name)
                when (o.getString("t")) {
                    "b" -> prefs[booleanPreferencesKey(name)] = o.getBoolean("v")
                    "i" -> prefs[intPreferencesKey(name)] = o.getInt("v")
                    "s" -> prefs[stringPreferencesKey(name)] = o.getString("v")
                    "ss" -> { val a = o.getJSONArray("v"); prefs[stringSetPreferencesKey(name)] = (0 until a.length()).map { a.getString(it) }.toSet() }
                }
            }
        }
        return true
    }
}

/** Quick looks offered at the top of Settings. */
enum class LookPreset(
    val label: String, val background: Int, val reveal: Int, val speed: Int, val intensity: Int,
    val color: String?, val millis: Boolean, val cursor: Boolean, val icons: Boolean
) {
    MINIMAL("MINIMAL", -1, 1, 35, 100, null, false, false, false),
    NEURO("NEURO", 0, 0, 50, 110, null, false, true, false),
    DATA("DATA", 11, 8, 50, 100, "#00E5FF", true, true, false),
    RETRO("RETRO", 13, 9, 50, 100, "#FF2FB0", false, true, true)
}
