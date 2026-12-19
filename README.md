# Launcher

Home screen launcher for Android. Hex grid that opens on tap, app search, folders, phone dialer and call screen, animated backgrounds. Offline, no account, no telemetry. GPL-3.0.

Version 0.8.9 · Android 8.0+ · GPL-3.0 · active

## Download

[Latest release](https://github.com/eVersor-HN/Launcher/releases/latest)

1. Download `Launcher-0.8.9.apk` and install it. Installation from the browser must be allowed once.
2. Select Launcher as home app when Android asks, or in Settings → Apps → Default apps → Home app.
3. Updating: install the new APK over the old one. Layout and settings are kept.

## Verify

```
82e5509d86aea2dda1211a797c3a25a3ee852f0c8bc2f011175f806b1affaf49  Launcher-0.8.9.apk
```

```
Windows: Get-FileHash .\Launcher-0.8.9.apk -Algorithm SHA256
Linux:   sha256sum Launcher-0.8.9.apk
macOS:   shasum -a 256 Launcher-0.8.9.apk
```

The hash must match. Reference: release notes and SHA256SUMS.txt.

## Features

### Grid
- Empty home screen; one tap opens a full-screen hex grid growing from the center.
- Fixed hex lattice: fullscreen, margins, tile size or tile count do not move apps.
- Tile size, count, spacing and per-side margins adjustable. Defaults: 31 tiles at 84 dp.
- Per tile: colour, size, icon, name. Drag to rearrange: grid, snap mode, free cells or free positioning. Layout lock.
- Folders with names. Quick start fills the grid alphabetically. Fill by most used (last 30 days, opt-in).
- App shortcuts in the tile menu. Work profile and Private Space apps with profile badge.
- Notification dots (opt-in; counts apps with notifications, never reads content).
- Press and drag across tiles to preview, release to launch.

### Search
- Swipe up or tap empty space. Launches when the list narrows to one match; Enter launches the top result.
- Ranking: name start, word start, anywhere, letters in order for short queries.
- Hidden apps, restorable one by one.

### Phone
- Dialer with keypad, favourites, recents and contacts; swipe between tabs.
- Keypad layouts: symmetric, honeycomb, tight, hive, right thumb, left thumb. Key size S to XL, six key effects.
- 20 key sounds generated at runtime, no sound files.
- Quick call: hold a digit 1–9 for 2 s. Keys call favourites in order or an assigned contact.
- Paste a number from the clipboard; up to 20 characters.
- Optional own call screen (Launcher becomes the phone app): mute, speaker, keypad, hold, end, answer and decline, full-screen alert on the lock screen, screen off at the ear.

### Look
- 20 tile reveal effects with live preview.
- Animated backgrounds in categories (neuro, cyber, data, retro, OLED black), with opacity, intensity, size and colour controls. The system wallpaper works as background.
- Night shift: background colour follows the time of day.
- Animated background on the lock screen (live wallpaper), optional terminal line.
- 300 built-in monochrome tile glyphs in 10 categories; installed icon packs supported.
- Status readout: clock, date, battery, signal, Wi-Fi, Bluetooth, own text, notification ticker. Colour and size (100–160 %) adjustable.

### Settings
- Search, peek (hold to see the home screen), undo last change for 5 s.
- Export and import of the layout.
- Double tap to lock (opt-in, accessibility service used only for locking).

## Requirements

- Android 8.0 (API 26) or newer.
- No special hardware.

## Privacy

- Network: no `INTERNET` permission. The app cannot open network connections.
- Permissions, each requested only when the matching function is switched on:
  - `READ_CONTACTS`, `READ_CALL_LOG`, `CALL_PHONE` — dialer, favourites, recents, quick call.
  - `BIND_INCALL_SERVICE` — own call screen, only when Launcher is set as phone app.
  - `BIND_NOTIFICATION_LISTENER_SERVICE` — notification dots and ticker.
  - `BIND_ACCESSIBILITY_SERVICE` — double tap to lock; performs no other action.
  - `PACKAGE_USAGE_STATS` — fill by most used.
  - `READ_MEDIA_IMAGES` / `READ_EXTERNAL_STORAGE` — system wallpaper as background.
  - `SET_WALLPAPER`, `BIND_WALLPAPER` — OLED black and lock screen background.
  - `BLUETOOTH_CONNECT`, `ACCESS_NETWORK_STATE` — status readout.
  - `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` — keeps the launcher resident.
- Storage: layout and settings in the app's private storage. Uninstalling removes them.

## Limitations

- Portrait only on phones; tablets rotate.
- App shortcuts are available only while Launcher is the default launcher.
- Releases up to 0.7.7 are debug builds.

## Build

JDK 17, Android SDK (compileSdk 36, minSdk 26).

```
git clone https://github.com/eVersor-HN/Launcher.git
cd Launcher
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease      # signing from ../keys/keystore.properties, outside the repository
```

## Architecture

- Kotlin, Jetpack Compose, Material 3, DataStore preferences, coroutines.
- App list from Android's launcher API (LauncherApps), including work profiles.
- `tools/generate_builtin_icons.py` generates the built-in glyph set.

## License

GPL-3.0. See LICENSE. Third-party components: THIRD_PARTY_NOTICES.md.

Support: Ko-fi ko-fi.com/eversorhn · PayPal paypal.me/FAMarco · Bitcoin bc1qv92c3eyeqvhgfnez7spfd7v2aytkhpshsl65yv
