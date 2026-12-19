# Changelog

## 0.8.9 — 2026-12-18

### Added
- PASTE inserts a phone number from the clipboard (button left of the number or long-press on it) and strips "tel:", spaces, dashes and brackets.
- Phone numbers accept up to 20 characters (15 digits after the longest international prefix "0011"); the readout shrinks to stay on one line.
- 12 tile effects: CIRCUIT, DATASTREAM, CORP SEAL, ICE WALL, SONAR, ARC, HOLO, COUNTDOWN, SYNAPSE, OVERCLOCK, FIREWALL, REBOOT (20 in total).
- CYBER backgrounds MEGACITY, NEON RAIN, HOLO GLOBE and CYBER EYE.
- Keypad layouts TIGHT (hairline gaps, largest keys) and HIVE (interlocking, largest keys).
- Keypad layouts RIGHT THUMB and LEFT THUMB place the keys along the thumb arc at the bottom, with CALL in the free corner next to the bottom row.
- STATUS BAR COLOR sets the whole status bar to one of 20 colors.
- STATUS BAR SIZE scales status bar text, icons and height to 100, 120, 140 or 160 %.
- Settings SEARCH opens the section of the selected hit.
- Settings PEEK shows the home screen through the panel while held.
- Settings UNDO LAST CHANGE reverts a change within 5 seconds.
- BOOT effect (CONTROLS, on by default) flashes a hex ring in the tile color with "> EXEC NAME" for 0.28 s before an app opens.
- UI SOUND plays the phone key sound also for tile taps, folders and the menu.
- Status bar battery shows four segments and turns red at 15 % and below.
- NOTIFICATIONS AS TICKER shows each new notification for 7 seconds as "> APP · TITLE" in the status bar (requires notification access).
- NIGHT SHIFT (STYLE) shifts the background color with the time of day (blue, cyan, white, amber, neon pink), also on the lock screen.
- Quick calls: holding a digit 1–9 on the keypad for 2 seconds calls the assigned contact, with a filling or draining ring that counts the seconds.
- Quick call keys map to favorites in order or to a contact set via long-press → QUICK CALL KEY; holding an empty key asks for a contact.
- OWN TEXT replaces STANDBY / ACTIVE in the status bar with custom text that types itself out.
- LOCK SCREEN (STYLE) shows the animated background on the Android lock screen as a live wallpaper, with an optional terminal line.
- Own call screen (PHONE → USE OWN CALL SCREEN) makes Launcher the phone app and shows calls in the launcher style over its background.
- Call screen shows the contact photo or one of 20 effects (default plus per contact via long-press in CONTACTS) and status with timer, hold and end reason.
- Call screen controls MUTE, SPEAKER, KEYPAD with in-call tones, HOLD and END; incoming calls offer ANSWER and DECLINE.
- Incoming calls show a full-screen alert on the lock screen, and the screen switches off at the ear.
- GIVE PHONE BACK restores the system phone app at any time.
- 20 key sounds, generated live: DTMF, BLIP, GLITCH, LASER, SONAR, CLICK, KEYBOARD, BUBBLE, ZAP, COIN, DROP, BELL, PLUCK, BASS, NEON HUM, DATA, CHIME, VOID, MEOW, WOOF.
- Phone color sets any color for the phone screen or keeps the phone tile color.
- PHONE settings: keypad SYMMETRIC (new default) or HONEYCOMB, key size S / M / L / XL, first tab, letters on keys, vibration.
- Key effects NONE, GLOW, RIPPLE, PULSE, SPARKS and FLASH.
- Phone screen shows the launcher background (e.g. NEURO LINKS) with adjustable or disabled dimming.
- Gear button on the phone screen opens all phone options.

### Changed
- Phone screen switches between KEYPAD, FAVORITES, RECENTS and CONTACTS by swiping left or right.
- Number and backspace sit directly above the keys, and keys no longer overlap.
- Digits sit centered in their keys; FAVORITES, RECENTS and CONTACTS are centered and scroll upward when long.
- Contact search moves to the bottom of the phone screen.
- NEURO LINKS shows drifting nodes with faint links and occasional electric impulses, without grid, brackets, codes or cascades.

### Fixed
- Contact suggestions are matched off the main thread, so fast typing stays exact (100 taps at up to ~20 per second, all digits in order, no audio dropouts).
- Home screen main function is split below the JVM 64 KB method limit, which could break builds and cause start-up crashes.
- Fast dialing no longer collapses the number to the last digit (70 of 70 random taps at mixed speed on the device).
- Key tones mix into one continuous audio stream with soft edges instead of crackling and cutting each other off.
- Key sounds play at media volume and are no longer muted by silent mode.
- Quick-call ring and counter appear only after holding a key for 0.5 s; a tap shows only its digit.
- NEURO backgrounds draw round halos instead of square brackets and squares around nodes.
- Fullscreen is restored whenever Launcher regains focus, so the Android status bar no longer returns after dialogs, file picker, keyboard or other apps.
- Moving a tile moves its SIZE, folder name and freeform position with it instead of leaving them on another tile.
- FREEFORM pins all other tiles when one is placed, so they no longer shift when SIZE, COUNT, SPACING or a margin changes.
- FREEFORM no longer makes a resized tile jump after it is dropped.
- An emptied tile clears its folder name and size instead of passing them to the next app.
- HOME closes the phone screen like every other panel.
- Phone screen stays up until the call screen appears, with no flash of the home screen in between.

### Removed
- SYSTEM APP and CLOSE buttons on the phone screen; the back gesture closes it.
- LOOKS row at the top of the settings.

## 0.8.8 — 2026-12-13

### Added
- Own phone screen opens on the phone tile instead of the system dialer: hex keypad with T9 contact search, FAVORITES, RECENTS and CONTACTS with search.
- Calls run through the Android phone app; SYSTEM APP opens that app directly.
- Permissions for contacts, call log and calling are requested once; dialing works without them.
- CONTROLS → OWN PHONE SCREEN toggles the phone screen.

## 0.8.7 — 2026-12-13

### Changed
- App name is Launcher everywhere; the repository is github.com/eVersor-HN/Launcher and old links redirect.
- Layout exports are saved as launcher-layout.json; older layout files still import.
- LOCK LAYOUT is renamed LOCK TILES and blocks moving, resizing, editing and filling tiles; a long press opens the settings menu instead of the tile menu.

### Fixed
- Tile drag works in every placement mode: the tile menu opens 0.65 s (was 0.35 s) after the pick-up vibration, and any deliberate movement starts a drag.
- FREEFORM without ALLOW OVERLAP no longer moves a dropped tile to the top-left corner; hidden empty cells no longer count as obstacles.

## 0.8.6 — 2026-12-13

### Added
- MAGNIFY UNDER FINGER (CONTROLS) enlarges the tile under a sliding finger by +20, +35 or +55 % (exact value under ADVANCED) and opens it on lift.
- 12 magnify effects: INSTANT, SMOOTH, SPRING, GLOW, LOCK-ON, SPARKS, GLITCH, HOLO, RIPPLE, RADAR, ELEVATE, CALLOUT (name floats above the finger).
- Magnify ignores quick flicks and cancels when a slow slide ends off the tiles.
- Two-finger pinch on the open grid scales all tiles smoothly (off while LOCK LAYOUT is on); two-finger touches never open or move a tile.
- SEARCH: OPEN UNIQUE MATCH (CONTROLS) opens an app as soon as only one name contains the query, ignoring case, accents and umlauts.
- FRAME RATE (STYLE) sets 30, 60, 90 or 120 Hz for animated backgrounds.
- TEXT SIZE sets the tile name size; TILE CODES hides the small 0x codes.
- AURORA background, PRISM tile effect, BLOOM reveal and SPARKS magnify effect.

### Changed
- Settings are grouped into TILES, LAYOUT, STYLE, STATUS BAR, CONTROLS and SYSTEM.
- Step buttons (S / M / L / XL …) replace sliders; exact sliders remain under ADVANCED.
- Status bar items toggle as tap chips.
- Scan-line effects are replaced (SCAN by PRISM, HOLO SCANLINE by BLOOM, CRT SCANLINES by AURORA); saved choices carry over.
- NEURO LINKS, SERVER GRID and THREAT PING MAP no longer draw sweeping scan lines.
- Tile names wrap onto up to 3 lines, shrink slightly if needed and hyphenate long words instead of being cut off.
- On tablets, landscape, foldables and smaller phones, tiles keep their size and reflow in order instead of shrinking a lot.
- The original tile arrangement is kept and returns on the original screen.

## 0.8.5 — 2026-12-13

### Added
- GLITCH tile effect draws a calm outline that tears sideways at random moments.
- RADAR WIPE reveal sweeps each tile into view with a radar arm.
- FREEFORM option ALLOW OVERLAP places tiles anywhere, with the larger tile on top.
- FREEFORM option ALIGN ASSIST snaps tiles to the center line, to other tiles' rows and to mirrored positions.

### Changed
- Option pickers fill their rows completely, with no single option left in the last row.

## 0.8.4 — 2026-12-12

### Fixed
- Tile effects (PULSE, ORBIT, SCAN and others) animate on devices with system animations disabled instead of freezing on the first frame.

## 0.8.3 — 2026-12-12

### Changed
- Tile menu opens when holding still past the long-press vibration, without lifting; moving drags the tile, lifting early opens the menu as before.

## 0.8.2 — 2026-12-12

### Added
- Tile effects PULSE, NEON, SCAN, ORBIT, FLICKER and HEARTBEAT (tile menu → EFFECT), each in its own color or the tile color.
- Tile effects apply live, animate only while the grid is open and cost nothing on tiles without an effect.
- Layout files from EXPORT LAYOUT open in Launcher for import from a file manager or via Share.
- Layout import asks once before replacing anything and rejects files that are not Launcher layouts.

## 0.8.1 — 2026-12-12

### Added
- Swipe down anywhere on the home screen opens the notifications.
- App shortcuts (e.g. "New tab", "Incognito tab") appear at the top of the tile menu while Launcher is the default launcher.
- Apps from work profile and Private Space appear with the Android profile badge, launch in their profile and get correct APP INFO / UNINSTALL.
- DOUBLE TAP TO LOCK (opt-in) locks the phone on a double tap on an empty spot, via an accessibility service that only locks.
- NOTIFICATION DOTS (opt-in) mark tiles of apps with non-ongoing notifications; only their presence is read, never their content.
- FILL BY MOST USED (opt-in) fills empty tiles with the most used apps of the last 30 days.

### Changed
- App list comes from the Android launcher API and includes apps the previous list missed.
- Letters-in-order search applies only to short queries with the same first letter ("gm" finds Gmail, "sett" no longer matches MorseLightCrypt).

### Fixed
- The closed grid is no longer exposed to TalkBack and other accessibility services.

## 0.8.0 — 2026-12-11

### Added
- 9 NEURO backgrounds after NEURO LINKS: SYNAPSE BLOOM, GRID ROUTER, DEPTH CORTEX, GLITCH NET, TRACE ROUTE, ICE BREAKER, PARALLAX DEPTH, PULSE SYNC, MINIMAL WIRE.
- QUICK START fills the grid with all apps in alphabetical reading order, also in Settings → GRID for empty tiles.
- An empty home screen explains the gestures.
- Holding an app in the picker builds a folder; folders can be named and tiles renamed (tile menu → RENAME).
- Search launches the top result on Enter and ranks results by name start, word start, anywhere, then letters in order ("gml" finds Gmail).
- LOOKS presets MINIMAL, NEURO, DATA and RETRO in Settings.
- Slider labels marked ⤢ open a single slider over the grid.
- ADVANCED switch hides fine controls (per-edge margins, delays, milliseconds).
- LOCK LAYOUT, ICON PACK for all apps, EXPORT / IMPORT LAYOUT and SET AS DEFAULT LAUNCHER in Settings.
- DATE in the status bar; tapping the clock opens alarms, tapping the battery opens battery settings.
- Background picker in categories, transparent so the real background shows behind it.

### Changed
- NEURO LINKS shows reticle hubs with hex IDs, one slow cascade at a time and a scan line that tags nodes.
- Animated backgrounds use dp sizes, time-based motion (same speed at 60 and 120 Hz), additive glow, depth layers and a vignette.
- Background frame rate is capped near 60 fps on 120/144 Hz panels, and the animation clock stops while Launcher is not visible.
- Assigning an app takes one tap; the keyboard opens only when the search field is tapped.
- Settings open over the live grid.
- TILE PLACEMENT is one choice instead of three toggles.
- Background dims while the grid is open.
- Tiles occupy fixed cells of a hex lattice around the center, so fullscreen, margins, size and COUNT no longer move apps.
- Existing layouts are rearranged once on update.
- Grid shrinks so every tile with an app stays on screen.
- Tile menu opens on lift after a hold marked by a short vibration; moving drags the tile, and the menu no longer opens mid-drag.
- Defaults are 31 tiles at 84 dp; menu delays range 0.4–3 s (was 1–60 s).
- ANIMATION SPEED is renamed SPEED (right = faster).
- Enlarged tiles draw above their neighbors.
- Phones are portrait-only; tablets keep rotation.
- Tile and status bar text grows at most 15 % with the system font size.

### Fixed
- Launcher no longer overwrites the system and lock-screen wallpaper with black on first launch, only when OLED BLACK is selected.
- Back gesture works along the whole edge, and a sideways swipe no longer opens search.
- A tap in the gap between hexes hits the nearest tile instead of opening search.
- Switches toggle from the whole row.
- System bars are transparent, without a tinted navigation bar.
- Hidden empty tiles no longer make other tiles replay their reveal on every press.
- Status bar listeners no longer leak when the HUD is switched off.
- A changed system wallpaper is reloaded.
- Dragging a tile is one atomic write, with no flicker and no lost app on process death.
- An app update triggers one app-list reload instead of three overlapping ones.

## 0.7.7 — 2026-09-13

### Added
- Built-in tile icon set with 300 monochrome glyphs in 10 categories, drawn in the angular style of the hex grid.
- CHOOSE ICON lists LAUNCHER ICONS above installed icon packs, grouped by category and searchable by icon name or category.
- Built-in glyphs take the tile accent color, replace the tile name like icon-pack icons and are cleared with RESET ICON.

## 0.7.6 — 2026-09-13

### Added
- Long-press in the swipe-up search list hides an app after confirmation; Settings → SYSTEM → HIDDEN APPS restores apps individually.
- Hidden apps stay on assigned tiles and in the tile picker; hiding affects only the search list.
- 9 tile reveals (14 in total): HOLO SCANLINE, IRIS APERTURE, WIREFRAME BUILD, PIXEL DECODE, GLITCH SLICE, SHUTTER BLINDS, HEX PULSE, GYRO SPIN, DEPLOY DROP.
- 9 animated backgrounds (17 in total): HEX MESH, RADAR SWEEP, DATA RAIN, CRT SCANLINES, HORIZON GRID, WAVEFORM, DATA STREAM, BINARY NOISE, ORBITAL RINGS.

### Changed
- OLED BLACK is listed last among backgrounds; existing selections are kept.
- NEURO LINKS nodes breathe, and signal pulses travel along the links.
- CIRCUIT TRACE draws solder pads at every corner and a bright tail behind each packet.
- WARP TUNNEL adds outward-rushing rings; SERVER GRID adds a diagnostic sweep down the rack.
- THREAT PING MAP snaps target brackets onto each hit; near stars in STARFIELD DRIFT streak.
- Slider settings use an instant local value and write to storage once ~150 ms after the drag settles, one write per drag instead of dozens.
- Cold start loads the installed-app list (labels and icons) across all CPU cores instead of one app at a time.
- Status bar clock and cursor-blink loops run only while their element is shown (previously up to 30 times per second while invisible).
- QUANTUM FLICKER no longer allocates its keyframe table per frame; CIRCUIT TRACE precomputes paths and segment tables once.
- Tile hit-testing uses squared-distance nearest-tile search, no per-tile boxing and a pre-filtered tile list for HIDE EMPTY TILES.
- Icon-pack picker caches decoded icons.
- FAQ covers hiding apps.

### Fixed
- Tile reveal animations run with the system animator duration scale set to off; ANIMATION SPEED alone sets their pace.
- Selecting an option in the TILE REVEAL picker replays the preview from the start instead of resuming at ~99 %.
- With ANDROID WALLPAPER, a cold start no longer paints the system wallpaper black before the saved setting loads.
- App search, icon-pack picker and hidden-apps list close on the home gesture like every other sheet instead of staying on screen.

## 0.7.5 — 2026-08-28

### Added
- Tapping an empty spot without a tile opens app search, in addition to swiping up.

### Changed
- With the grid open, tapping empty background opens search instead of collapsing the grid; the back gesture still collapses it.
- FAQ covers tap-to-search.

## 0.7.4 — 2026-08-26

### Added
- First run offers to request a battery optimization exemption, since some OEM battery managers kill a backgrounded launcher process.

### Changed
- Apps launch faster: the launch target is cached from the app-list load instead of resolved per tap, and the ~300 ms open-app transition is skipped.

### Fixed
- Left and right edge swipes no longer make tiles flash or disappear; the screen excludes itself via View.systemGestureExclusionRects.
- A recognized sideways swipe no longer highlights or launches the tiles it crosses.
- Swiping up to Home from another app no longer makes tiles jump; fullscreen mode ignores transient system-bar insets.

## 0.7.3 — 2026-08-26

### Changed
- Launcher handles density, font scale, locale and layout direction changes itself, which reduces process restarts.

### Fixed
- A swipe up from empty background no longer highlights the tiles it crosses.
- After a process restart, the grid stays blank until the app list loads instead of showing empty tiles first.
- HIDE EMPTY TILES no longer flashes hidden slots on the first frame after a restart.

## 0.7.2 — 2026-08-26

### Fixed
- Swipe-up search uses the peak upward travel, so easing back before lifting no longer launches or opens the tile below.
- A swipe up that reaches the threshold blocks Settings, the tile color menu and tile drag from firing mid-swipe.
- With HIDE EMPTY TILES on, hidden tiles pass taps and swipes to the background and still light up as drop targets during a drag.
- Edge swipes no longer make tiles flash; the predictive-back preview is disabled and the swipe still closes an open grid.

## 0.7.1 — 2026-08-25

### Changed
- Settings is an accordion of 7 categories (GRID, TILE INTERACTION, APPEARANCE, ANIMATION, BACKGROUND, STATUS BAR, SYSTEM) with one open at a time.
- Each toggle shows its description and conflicts below it at all times.

## 0.7.0 — 2026-08-25

### Added
- FREE TILE PLACEMENT returns as a separate setting: a tile dropped on a free cell beyond COUNT pins there without moving other tiles.
- Free landing spots appear as faint markers during a drag.
- SPACING sets an extra gap between tiles, independent of tile size.
- MARGIN TOP, BOTTOM, LEFT and RIGHT set four independent screen-edge margins instead of a fixed 32 dp.
- HIDE EMPTY TILES keeps unassigned slots invisible but tappable; layout changes reveal them briefly.
- SETTINGS MENU DELAY sets the background long-press delay for the Settings sheet.

### Changed
- Tapping a slider label (SIZE, COUNT, SPACING, any MARGIN, either menu delay) reduces Settings to that control over the visible grid.
- A swipe up always opens search, even when it starts on a tile.
- FAQ covers swipe-to-search, renaming apps and the effect of SNAP MODE and FREE TILE PLACEMENT on moving tiles.

### Fixed
- About Launcher reads the version from the installed app instead of a hardcoded v0.3.0.
- The small tile preview in the TILE REVEAL and BACKGROUND SOURCE pickers no longer renders overlapping text.
- With HIDE EMPTY TILES on, an empty slot becomes visible while a tile is dragged toward it.
- An app pinned via FREE TILE PLACEMENT outside the visible capacity no longer disappears from every app picker.

## 0.6.0 — 2026-08-25

### Added
- Tiles accept icons from any installed icon pack in the standard format (e.g. Delta, Redline, MBE Style, MaterialOS, Skyline).
- A chosen icon overrides the name or app-icon display and can be reset to the app icon.
- SNAP MODE drops a dragged tile into the nearest slot on release.
- Animated backgrounds (Neuro Links, Server Grid, Cipher Scroll and others) accept any tint color in Background → Source.

### Changed
- Wallpaper color picker opens as a compact popup from one row instead of a scrolling swatch grid.

## 0.5.0 — 2026-08-25

### Added
- Swipe up on the background opens app search, with the grid open or closed.
- Search launches an app as soon as only one name matches.
- Matched letters are highlighted in search results and in the tile app picker.
- Results list expands into the free space when the keyboard is closed.

### Changed
- COUNT is a hard limit: dragging no longer increases it, and apps assigned beyond COUNT stay hidden until COUNT rises or the app is reassigned.
- FREE POSITION MODE always operates among exactly COUNT tiles.

### Removed
- FREE TILE PLACEMENT setting.

## 0.4.0 — 2026-08-25

### Added
- FREE POSITION MODE places tiles anywhere without grid snapping or edge margin and pushes tiles apart; it overrides FREE TILE PLACEMENT while on.
- Per-tile SIZE slider and Reset Size in the tile color menu scale a tile from 50 to 200 %, including its text.
- Long-press on an app in the search picker renames it (24 characters, on tiles and in folders); Reset restores the real name.
- Color menu opens after holding a tile for a configurable delay (1–60 s).
- ALWAYS SHOW GRID skips the tap-to-open screen and always shows the tiles.
- OLED BLACK background option.

### Changed
- Android system wallpaper is set to solid black when no wallpaper is shown in-app, so switching apps no longer reveals it behind Launcher.
- Neuro Links brightness and effect size are adjustable.
- Settings section TILE INTERACTION groups FREE TILE PLACEMENT, FREE POSITION MODE and COLOR MENU DELAY.

### Fixed
- Dragging a tile no longer duplicates it.
- Sliders no longer change value when touched while scrolling.
- A tile moved off the hex grid in FREE POSITION MODE no longer renders clipped behind empty neighbors.
- Reset to Defaults covers two newer settings it missed.
- Color picker works for tiles beyond the current tile count.
- Apps assigned to a hidden pinned tile stay reachable from the app picker.

## 0.3.0 — 2026-08-25

### Added
- Folders group multiple apps on one tile.
- Real Android wallpaper as an optional background behind the grid.
- 8 animated backgrounds with individual opacity: Neuro Links, Circuit Trace, Warp Tunnel, Server Grid, Threat Ping Map, Shard Drift, Cipher Scroll, Starfield Drift.
- Long-press picks up a tile to drop it on another tile, an empty tile or a free spot, which extends the grid.
- Status bar options for a millisecond clock, battery percentage and an animated charging indicator.
- About screen, in-app FAQ and first-run hints (set as default launcher, long-press for Settings).
- Optional app icons on tiles with adjustable size, kept inset from the tile edge.
- Reset to defaults.

### Changed
- Default app language is English instead of German.
- Tile reveal animations read state at draw time instead of recomposing every frame and run smoothly at any tile count.
- Status bar layout: clock left, status centered, battery, signal, Wi-Fi and Bluetooth right.
- Tile count accepts any exact count that fits instead of whole ring totals.
- Settings are grouped into GRID, APPEARANCE, ANIMATION, BACKGROUND, STATUS BAR and SYSTEM.
- Picker screens with live preview of the real tiles replace the horizontal scroll strips.

### Fixed
- Color picker popup no longer gets stuck open.
- Tiles no longer clip past the screen edge on small or narrow displays.
- A swipe down no longer triggers both the Android status bar and the grid.
- Long-press on an empty spot opens Settings immediately, with the grid open or closed, without waiting for the finger to lift.

## 0.2.0 — 2026-08-24

### Added
- Android app build alongside the HTML prototype.
- Installed apps with their icons launch directly from the grid.
- Launcher registers as a selectable default Home app.
- Settings (tile size, tile count, HUD visibility, immersive mode) persist across restarts.
- Immersive mode hides the system status and navigation bars independently of the status readout.

### Changed
- Tile count is limited to whole hex rings (1, 7, 19, 37, 61, 91) for a complete, symmetric honeycomb.

## 0.1.0 — 2026-08-24

### Added
- Prototype with a click-to-reveal, full-screen hexagonal grid.
- Honeycomb layout grows outward from the center as tiles are added.
- Outside-in reveal animation when the grid opens.
- Long-press tags a tile with one of 20 accent colors while keeping its label.
- Live controls for tile size and tile count.
