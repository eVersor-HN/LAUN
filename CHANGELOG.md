# What's New in LAUNCHER

Built forward. Tracked clearly. Newest first.

---

## 0.8.9 — 2026-12-18

FIXED

- Very fast typing stays exact: contact suggestions are matched off the main thread. Tested on the
  device with 100 taps at up to ~20 per second: every digit in order, no audio dropouts.
- The home screen's main function had grown past the JVM's 64 KB method limit; it is split now
  (this could break builds and cause odd start-up crashes).
- Fast dialing: digits got lost (the number kept collapsing to the last digit) and key tones crackled.
  Keys now always add to the current number, and tones are mixed into one continuous audio stream
  with soft edges instead of cutting each other off — tested with 70 random taps at mixed speeds
  on the device (70/70 digits, no audio dropouts) plus automated tone tests.
- Quick-call ring and counter only appear after holding a key for half a second; a tap shows nothing
  but its digit.
- NEURO backgrounds: round halos instead of square brackets and squares around nodes.
- Android's status bar came back after some actions (permission or role dialogs, file picker,
  keyboard, other apps) — fullscreen is now restored whenever Launcher gets focus back.
- Moving a tile now moves its own SIZE, folder name and freeform spot with it — they used to stay
  behind on the old place and appear on another tile.
- FREEFORM: placing one tile pins all others where they are, so they no longer slide around when
  SIZE, COUNT, SPACING or a margin changes; a resized tile no longer jumps after being dropped.
- An emptied tile forgets its folder name and size instead of passing them on to the next app.
- HOME closes the phone screen like every other panel.
- Quick-dialed and dialed calls keep the phone screen up until the call screen appears (no flash
  of the home screen in between).

NEW

- PASTE a phone number from the clipboard (left of the number, or long-press the number); "tel:",
  spaces, dashes and brackets are dropped.
- RIGHT THUMB / LEFT THUMB: CALL sits in the free corner next to the bottom row, the keys at the
  very bottom.
- Numbers up to 20 characters — the longest dialable number (15 digits after the longest
  international prefix "0011"); the readout shrinks so it always fits on one line.
- 12 new tile effects: CIRCUIT, DATASTREAM, CORP SEAL, ICE WALL, SONAR, ARC, HOLO, COUNTDOWN,
  SYNAPSE, OVERCLOCK, FIREWALL, REBOOT (20 in total).
- CYBER backgrounds: MEGACITY, NEON RAIN, HOLO GLOBE, CYBER EYE.
- 4 more keypad layouts, packed tight: TIGHT (hairline gaps, biggest keys), HIVE (interlocking,
  biggest keys), RIGHT THUMB and LEFT THUMB (leaning along the thumb's arc, on its side).
- STATUS BAR COLOR: the whole status bar in any of 20 colors.
- STATUS BAR SIZE: 100 / 120 / 140 / 160 % — text, icons and height grow together.
- Settings: SEARCH (type a word, tap the hit, its section opens), PEEK (hold to see the home screen
  through the panel), UNDO LAST CHANGE (for 5 seconds after a change), and an opened section scrolls
  itself to the top.
- BOOT effect: opening an app first flashes a hex ring in the tile's color with "> EXEC NAME"
  (CONTROLS, on by default, 0.28 s).
- UI SOUND: the phone key sounds also for tile taps, folders and the menu — each plays when picked.
- Status bar: battery as four segments, red at 15 % and below; NOTIFICATIONS AS TICKER shows a new
  notification for 7 seconds as "> APP · TITLE" (needs notification access).
- NIGHT SHIFT (STYLE): the background color follows the time of day — blue night, cyan dawn, white
  day, amber and neon pink in the evening. Also on the lock screen.
- Quick calls: hold a digit 1–9 on the keypad for 2 seconds to call — a ring around the key fills up
  (or drains, your choice) and counts the seconds. Keys call your favorites in order, or whoever
  you give the key (long-press a contact → QUICK CALL KEY); holding an empty key asks for a contact.
- OWN TEXT in the status bar: type anything to show instead of STANDBY / ACTIVE; it types itself out.
- LOCK SCREEN (STYLE): show Launcher's animated background on Android's lock screen too (as a live
  wallpaper that follows every background setting), with an optional terminal line.
- Own call screen (PHONE → USE OWN CALL SCREEN, makes Launcher the phone app): calls in the
  launcher style over its background — contact photo or one of 20 effects (a default, plus one per
  contact: long-press it in CONTACTS), status with timer / hold / end reason, MUTE, SPEAKER, KEYPAD
  (tones during the call), HOLD, END; incoming calls with ANSWER / DECLINE, a full-screen alert on
  the lock screen and the screen switching off at the ear. GIVE PHONE BACK switches back anytime.
- 20 key sounds (DTMF, BLIP, GLITCH, LASER, SONAR, CLICK, KEYBOARD, BUBBLE, ZAP, COIN, DROP, BELL,
  PLUCK, BASS, NEON HUM, DATA, CHIME, VOID, MEOW, WOOF), all generated live.
- Phone color: pick any color for the phone screen, or keep the phone tile's.
- PHONE settings: keypad SYMMETRIC (new default) or HONEYCOMB, key size S / M / L / XL, six key
  effects (NONE, GLOW, RIPPLE, PULSE, SPARKS, FLASH), optional key sounds (DTMF, BLIP, GLITCH —
  generated live, no sound files), which tab opens first, letters on keys, vibration.
- The phone screen shows the launcher's own background (e.g. NEURO LINKS), dimmed for
  readability (adjustable or off), and a small gear opens all phone options right there.
- Digits sit exactly in the middle of their keys; FAVORITES, RECENTS and CONTACTS are centered and
  scroll upward when long; the contact search moved to the bottom, within thumb reach.

CHANGED

- Phone screen: swipe left / right between KEYPAD, FAVORITES, RECENTS and CONTACTS. The number
  and backspace sit right above the keys, keys no longer overlap, favorites are centered, and key
  sounds play at media volume (silent mode had muted them). The SYSTEM
  APP and CLOSE buttons are gone — the back gesture closes it.
- NEURO LINKS is now calm: just drifting nodes with faint links, and now and then a small electric
  impulse jumping to a neighbour. No grid, brackets, codes or cascades.
- The LOOKS row at the top of the settings is gone.

## 0.8.8 — 2026-12-13

NEW

- Own phone screen: tapping the phone tile opens a Launcher-styled dialer instead of the system
  app — hex keypad (typing digits also finds contacts by name, T9 style), FAVORITES (your starred
  contacts as tiles), RECENTS (incoming / outgoing / missed) and CONTACTS with search. The call
  itself runs through Android's phone app as before; SYSTEM APP opens that app directly.
  Asks once for contacts, call log and calling; without them it still dials. Switch:
  CONTROLS → OWN PHONE SCREEN.

## 0.8.7 — 2026-12-13

CHANGED

- The app is now called Launcher everywhere (GitHub: github.com/eVersor-HN/Launcher — old links
  still redirect). Layout exports are saved as launcher-layout.json; older layout files still
  import.
- LOCK LAYOUT is now LOCK TILES: tiles can't be moved, resized, edited or filled, and their menu
  stays closed. A long press on a tile opens the normal settings menu instead.

FIXED

- Dragging tiles works reliably again in every placement mode: after the pick-up vibration you
  now have 0.65 s (was 0.35 s) before the tile menu opens by itself, and any deliberate movement
  starts the drag instead.
- FREEFORM without ALLOW OVERLAP no longer throws a dropped tile into the top-left corner — hidden
  empty cells don't count as obstacles any more.

## 0.8.6 — 2026-12-13

NEW

- MAGNIFY UNDER FINGER (CONTROLS): slide over the tiles and the one under your finger grows; lift
  to open it. +20 / +35 / +55% (exact value under ADVANCED) and 12 effects: INSTANT, SMOOTH,
  SPRING, GLOW, LOCK-ON, SPARKS, GLITCH, HOLO, RIPPLE, RADAR, ELEVATE and CALLOUT (the name floats
  above your finger). A quick flick still swipes; a slow slide that ends off the tiles cancels.
- Pinch the open grid with two fingers to make all tiles bigger or smaller, smoothly (off while
  LOCK LAYOUT is on). Two-finger touches never open or move a tile.
- Search opens the app by itself as soon as only one app name contains what you typed (case,
  accents and umlauts ignored). Switch: CONTROLS → SEARCH: OPEN UNIQUE MATCH.
- FRAME RATE (STYLE): 30 / 60 / 90 / 120 Hz for the animated backgrounds. 30 saves battery.
- TEXT SIZE for tile names, and TILE CODES to hide the small 0x codes.
- New AURORA background, PRISM tile effect, BLOOM reveal and SPARKS magnify effect.

CHANGED

- Settings reorganized into TILES, LAYOUT, STYLE, STATUS BAR, CONTROLS and SYSTEM, with one-tap
  step buttons (S / M / L / XL …) instead of sliders. The exact sliders are still there under
  ADVANCED. Status bar items are now tap-to-toggle chips.
- No more scan-line effects anywhere: SCAN became PRISM, HOLO SCANLINE became BLOOM, CRT SCANLINES
  became AURORA, and NEURO LINKS, SERVER GRID and THREAT PING MAP lost their sweeping scan lines.
  Saved choices carry over to the replacements.
- Tile names never get cut off any more: they wrap onto up to 3 lines, shrink a little if needed,
  and very long words are hyphenated.
- Tablets, landscape, foldables and smaller phones: if your layout would have to shrink a lot to
  fit, the tiles keep their size and are laid out in the same order instead. Your arrangement
  stays as it is and comes back on the original screen.

## 0.8.5 — 2026-12-13

NEW

- GLITCH tile effect: a calm outline that tears sideways at random moments.
- RADAR WIPE reveal: a radar arm sweeps each tile into view.
- FREEFORM placement got two switches: ALLOW OVERLAP (drop tiles anywhere, the bigger one stays
  on top) and ALIGN ASSIST (tiles snap to the center line, to other tiles' rows and to mirrored
  spots, for symmetric layouts).

CHANGED

- Every option picker now fills its rows completely; no lone option left in the last row.

## 0.8.4 — 2026-12-12

FIXED

- Tile effects now actually move on phones with system animations turned off (developer options /
  "remove animations"). Before, PULSE, ORBIT, SCAN and the rest froze on their first frame there and
  only showed a static glow.

## 0.8.3 — 2026-12-12

CHANGED

- Tile menu opens by itself: long-press a tile, feel the vibration, keep holding still a moment
  longer and its menu pops up — no need to lift first. Moving after the vibration still drags the
  tile, and lifting early still opens the menu as before.

## 0.8.2 — 2026-12-12

NEW

- Tile effects: long-press a tile, lift, then EFFECT — PULSE, NEON, SCAN, ORBIT, FLICKER or
  HEARTBEAT, each with its own effect color (or the tile's color). Applies live; effects only
  animate while the grid is open and cost nothing on tiles without one.
- Open a layout file to import it: Launcher now opens Launcher layout files (from EXPORT LAYOUT) straight
  from a file manager or via Share — for example to move a home screen from one phone to another.
  It asks once before replacing anything and rejects files that aren't Launcher layouts.

## 0.8.1 — 2026-12-12

NEW

- Swipe down anywhere on the home screen to open your notifications.
- App shortcuts: long-press a tile and the app's own shortcuts ("New tab", "Incognito tab", …)
  sit at the top of its menu. Android only provides them while Launcher is the default launcher.
- Work profile & Private Space: apps from every profile now appear (with Android's profile badge),
  launch in their own profile, and APP INFO / UNINSTALL target the right one. The app list now
  comes from Android's launcher API, which also picked up apps the old list missed.
- Opt-in, each explained first and switched on only by you (Settings → SYSTEM / GRID):
  - DOUBLE TAP TO LOCK — double-tap an empty spot to lock the phone. Uses a tiny accessibility
    service that does nothing but lock.
  - NOTIFICATION DOTS — a dot on tiles of apps with notifications (ongoing ones excluded). Only
    which apps have notifications is counted, never their content.
  - FILL BY MOST USED — fill empty tiles with the apps you used most in the last 30 days.

CHANGED

- Letters-in-order search only kicks in for short queries starting with the same letter ("gm"
  finds Gmail; "sett" no longer matches MorseLightCrypt).

FIXED

- The closed (invisible) grid was still exposed to TalkBack and other accessibility tools.

## 0.8.0 — 2026-12-11

NEW

- 9 new NEURO backgrounds, grouped right after NEURO LINKS: SYNAPSE BLOOM, GRID ROUTER, DEPTH
  CORTEX, GLITCH NET, TRACE ROUTE, ICE BREAKER, PARALLAX DEPTH, PULSE SYNC, MINIMAL WIRE. NEURO
  LINKS itself is now calm and HUD-like: reticle hubs with hex IDs, one slow cascade at a time,
  a scan line that tags nodes. Prototypes: neurolinks-demo.html.
- Every animated background rebuilt: sizes in dp (they were raw pixels and looked tiny on sharp
  screens), time-based motion (same speed at 60 and 120 Hz), additive glow, depth layers and a
  vignette. Frame rate capped near 60 fps on 120/144 Hz panels; the clock stops while Launcher is
  not visible.
- QUICK START: one tap fills the grid with your apps (alphabetical, reading order). Also in
  Settings → GRID for empty tiles. A brand-new, empty home screen explains the gestures.
- Assign an app with ONE tap; hold an app to build a folder. The keyboard only opens when you tap
  the search field. Folders can be named, tiles renamed (tile menu → RENAME).
- Search: Enter launches the top result; results ranked (name start, word start, anywhere, then
  letters in order — "gml" finds Gmail).
- Settings: LOOKS presets (MINIMAL / NEURO / DATA / RETRO), opens over the live grid, every ⤢
  slider label opens a solo slider over the grid, ADVANCED switch hides fine controls (per-edge
  margins, delays, milliseconds), one TILE PLACEMENT choice instead of three toggles, LOCK
  LAYOUT, ICON PACK for all apps, EXPORT / IMPORT LAYOUT, SET AS DEFAULT LAUNCHER, DATE in the
  status bar, tap the clock for alarms and the battery for battery settings.
- Background picker in categories, see-through so the real background previews behind it. The
  background dims while the grid is open.

CHANGED

- Tiles keep their place: every slot is a fixed cell of a hex lattice around the center, so
  fullscreen on/off, margins, size or COUNT never move apps around. (One-time rearrangement of
  existing layouts on update.) The grid shrinks so every tile with an app stays on screen.
- Tile menu opens when you lift the finger after holding (a short vibration marks the hold);
  moving instead drags the tile. The menu no longer pops up mid-drag.
- Defaults fit a typical phone: 31 tiles at 84dp. Menu delays are 0.4–3 s (were 1–60 s).
  ANIMATION SPEED is now SPEED (right = faster). Enlarged tiles draw above their neighbors.
- Portrait-only on phones; tablets keep rotation. Tile and status-bar text grow at most 15% with
  the system font size.

FIXED

- Launcher no longer overwrites your system and lock-screen wallpaper with black on first launch —
  only when OLED BLACK is picked.
- Back gesture works along the whole edge; a sideways swipe never opens search.
- A tap in the gap between hexes hits the nearest tile instead of opening search.
- Switches toggle from the whole row. Transparent system bars (no tinted nav bar).
- Hidden empty tiles no longer make other tiles replay their reveal on every press.
- Status bar: listeners leaked when the HUD was switched off.
- A changed system wallpaper is reloaded again.
- Dragging a tile is one atomic write (no flicker, no lost app on process death).
- One app update no longer triggers three overlapping app-list reloads.

## 0.7.7 — 2026-09-13

NEW

- Launcher now ships its own tile icon set: 300 monochrome glyphs across 10 categories (Communication,
  Social, Games, Files & Storage, Gallery & Photo, Music & Audio, Video & Streaming, Productivity,
  Finance & Shopping, Utilities & System), drawn in the same angular vocabulary as the hex grid.
  Long-press a tile, choose CHOOSE ICON, and Launcher ICONS now sits above your installed icon packs
  as a source. The picker groups the set by category and searches by icon name or category.
- A built-in glyph takes the tile's own accent color, so it follows whatever color that tile is
  tagged with instead of always being white. It replaces the tile's name text the same way an
  icon-pack icon does, and RESET ICON clears it again.

## 0.7.6 — 2026-09-13

NEW

- Hide apps from the swipe-up search list — long-press an entry there and confirm. Hidden apps
  are restored individually from Settings → SYSTEM → HIDDEN APPS (tap one to show it again).
  Hiding only trims the search list: tiles already assigned to a hidden app keep working, and
  the tile picker still offers it.
- 9 new tile reveal animations (Settings → ANIMATION → TILE REVEAL), on top of the existing 5:
  HOLO SCANLINE (materializes behind a sweeping scan line), IRIS APERTURE (a hex-shaped iris
  opens from the center), WIREFRAME BUILD (the outline is traced first, the face fades in under
  it), PIXEL DECODE (a grid of black cells resolves with a bright decode front), GLITCH SLICE
  (horizontal slices land misaligned and snap into place), SHUTTER BLINDS (four louvres wipe
  open in a cascade), HEX PULSE (hexagonal rings broadcast outward), GYRO SPIN (a full turn
  while growing in), DEPLOY DROP (drops in from above with a landing bounce).
- 9 new animated backgrounds (Settings → BACKGROUND → SOURCE), on top of the existing 8: HEX MESH
  (a honeycomb with cells lighting up), RADAR SWEEP (rotating sweep with range rings and decaying
  blips), DATA RAIN (falling hex glyph streams), CRT SCANLINES (raster lines, a rolling refresh
  band, rare tearing, vignette), HORIZON GRID (perspective floor and ceiling rushing toward you),
  WAVEFORM (three oscilloscope traces with a trigger cursor), DATA STREAM (upload streaks rising),
  BINARY NOISE (a sparse field of blinking 0/1s), ORBITAL RINGS (precessing orbits with
  satellites). OLED BLACK is now listed last; existing selections are unaffected.
- Existing backgrounds sharpened: NEURO LINKS nodes breathe and signal pulses travel along the
  links; CIRCUIT TRACE has solder pads at every corner and a bright tail behind each packet;
  WARP TUNNEL gets rings rushing outward for real forward motion; SERVER GRID has a diagnostic
  sweep walking down the rack; THREAT PING MAP snaps target brackets onto each hit; STARFIELD
  DRIFT's near stars streak.

FIXED

- Tile reveal animations never actually animated on devices with the system "Animator duration
  scale" set to off (a common Developer-options tweak): Compose scaled every tween to zero length,
  so tiles just popped in one after another with no motion regardless of ANIMATION SPEED. The
  reveal now runs under a fixed motion scale, and ANIMATION SPEED alone decides its pace (INSTANT
  still means instant).
- Tapping an option in the TILE REVEAL picker didn't replay the preview — the replay interrupted
  the closing fade after 40ms and resumed the reveal from ~99%, so nothing visible happened. A
  fresh open now always plays from the start (this also covers a quick re-tap on the home screen
  mid-collapse).
- With ANDROID WALLPAPER as the background, every cold start briefly ran with the default "no
  wallpaper" setting before the saved one loaded — and that path paints the real system wallpaper
  black, so the wallpaper then loaded... already black. The black-out now waits for the saved
  setting to actually load.
- App search, the icon-pack picker and the hidden-apps list weren't closed by the "came home"
  resets like every other sheet, so a home gesture with one of them open could leave it stuck on
  screen. All overlays now share one reset.

FASTER / LEANER

- Sliders no longer write to disk on every pixel of drag: each slider-driven setting (SIZE, COUNT,
  SPACING, margins, delays, ICON SIZE, ANIMATION SPEED, OPACITY, INTENSITY, EFFECT SIZE, per-tile
  SIZE) reads from an instant local value and commits to storage once the drag settles (~150ms) —
  one file write per drag instead of dozens, and every slider now moves the grid or background in
  lockstep with the finger instead of trailing the write queue.
- Faster cold start: the installed-app list (labels + icons) loads across all CPU cores instead of
  one app at a time. The grid is blocked on exactly this, so it's the bulk of the wait after a
  process restart.
- Less battery while idle: the status bar's clock and cursor-blink loops only run while their
  element is actually shown, instead of ticking (30x/s with milliseconds on) into an invisible
  element.
- Smoother animations: QUANTUM FLICKER no longer allocates its keyframe table on every frame of
  every tile, CIRCUIT TRACE precomputes each trace's path and segment table once instead of
  rebuilding them per frame, and per-tile easing curves are shared constants.
- Snappier tile hit-testing while pressing or dragging (no per-tile unit boxing, squared-distance
  nearest-tile search, pre-filtered occupied-tile list for HIDE EMPTY TILES).
- The icon-pack picker caches decoded icons, so scrolling back over already-seen cells no longer
  re-rasterizes them.
- FAQ updated for hiding apps.

## 0.7.5 — 2026-08-28

- App search can now also be opened by tapping any empty spot on the home screen that has no
  tile on it — swiping up still works exactly as before, but now there are two ways to reach it.
  With the grid open, tapping empty background used to just collapse the grid back to standby;
  that's now search instead (the grid can still be collapsed the usual way, via the system back
  gesture).
- FAQ updated to mention the new tap-to-search option.

## 0.7.4 — 2026-08-26

- Fixed the real cause of the edge-swipe glitch (tiles flashing/disappearing) reported on a
  left/right swipe: confirmed on-device via logcat that Android's own system gesture-navigation
  monitor was stealing the touch sequence away from Launcher mid-swipe to run its own back-gesture
  animation. Launcher's screen now explicitly excludes itself from that interception
  (`View.systemGestureExclusionRects`), so its own swipe handling always gets the whole gesture,
  uninterrupted.
- Fixed: even once the glitch above was gone, a left/right swipe could still highlight — and on
  release, launch/open — whatever tile it happened to slide across. A recognized sideways swipe
  now drops tile selection entirely, the same way an upward swipe-to-search already did.
- Fixed: swiping up to go Home from another app could show every tile briefly jump to the wrong
  position with the Android status bar flashing in, before snapping back. Root cause: the grid's
  own layout was sized from the system status/navigation bars' live inset, and Android's home
  transition briefly shows those bars for a frame or two even in Fullscreen mode, regardless of
  Launcher's own hide() request — reflowing every tile for that instant. Fullscreen mode now ignores
  system-bar insets entirely instead of reacting to their transient state during the transition.
  (The bottom edge itself can't be excluded the way left/right can — Android reserves the
  swipe-up-to-Home gesture so a launcher can never trap the user — so this fixes the visual glitch
  that gesture caused rather than the handoff itself, which is normal.)
- Apps launch faster: removed a redundant PackageManager re-resolve that ran on every single tap
  (the launch target is now cached from the initial app-list load instead), and skipped Android's
  default ~300ms open-app transition animation.
- New: on first run, if Launcher isn't already exempt from battery optimization, offers to request
  the exemption — some OEM battery managers kill a backgrounded launcher's process outright, which
  then has to fully reload the installed-app list next time it's brought back.

## 0.7.3 — 2026-08-26

- Fixed: swiping up from empty background lit up tiles it happened to pass over on the way, as
  if they were being pressed — a swipe that starts on background now never picks up a tile just
  because the finger crossed over it.
- Fixed: on some devices, switching away and back (or even just an edge-swipe back gesture) can
  restart Launcher's process from scratch rather than simply resuming it. When that happens, the
  installed-app list takes a moment to reload, and every tile briefly rendered as empty before
  snapping to its real content once it finished — most visible with HIDE EMPTY TILES on, where it
  looked like every hidden slot flashing on before the real tiles caught up. The grid now stays
  blank for that brief moment instead of showing the wrong content and correcting itself, and the
  HIDE EMPTY TILES reveal-on-change flash no longer fires on that first frame either. Also widened
  the set of configuration changes Launcher handles itself (density, font scale, locale, layout
  direction) so a genuine system-level change is less likely to trigger this kind of restart in
  the first place.

## 0.7.2 — 2026-08-26

- Fixed: swiping up to search only ever counted the straight-line distance between where the
  finger went down and where it lifted — easing back down a little right before lifting (a very
  normal way to end a swipe) could measure short and fall through to launching whatever tile was
  underneath, or opening its picker if it was empty. Now the whole gesture's peak upward travel
  counts, and reaching it early blocks Settings, a tile's color menu, or picking the tile up to
  drag from also firing mid-swipe.
- Fixed: with HIDE EMPTY TILES on, a hidden tile stayed fully tappable — pressing exactly where
  an invisible tile sat still opened its app picker. The toggle's effect wasn't part of the
  grid's touch-handling setup, so switching it never actually took hold there until something
  unrelated happened to refresh it. Hidden tiles now correctly pass taps and swipes straight
  through to the background, while still lighting up as a valid drop target the moment an
  in-progress drag reaches them.
- Fixed: swiping in from the left or right edge could make tiles flash away and snap back — the
  system's predictive-back preview animation, which has nothing meaningful to show behind a
  launcher's own home screen. Turned off; the swipe still closes an open grid instantly, just
  without the animated preview around it.

## 0.7.1 — 2026-08-25

- Settings is now an accordion: each category (GRID, TILE INTERACTION, APPEARANCE, ANIMATION,
  BACKGROUND, STATUS BAR, SYSTEM) collapses to a single line, tap to expand it — only one open
  at a time, so opening Settings shows 7 short headers instead of the full list of every control
  at once.
- A toggle's own description (what it does, and what conflicts with it) is now always shown
  underneath it, not only after switching it on.

## 0.7.0 — 2026-08-25

- FREE TILE PLACEMENT is back as its own setting, alongside Free Position Mode and Snap Mode
  rather than replacing anything: drag a tile onto any open grid cell beyond your current
  COUNT — as much as still fits on screen at the current SIZE — and it pins there without
  swapping or moving any other tile. The empty landing spots only show up as faint markers
  while you're actually dragging.
- SPACING: extra gap between tiles, independent of tile size.
- MARGIN TOP / BOTTOM / LEFT / RIGHT: four independent screen-edge margins, replacing the old
  fixed 32dp on every side.
- HIDE EMPTY TILES: unassigned slots stay invisible until pressed, instead of always showing a
  "+" placeholder — still tappable in place to assign an app. Any layout change (SIZE, COUNT,
  SPACING, a MARGIN) briefly reveals them again so you can see what just changed.
- SETTINGS MENU DELAY: the background long-press that opens the main Settings sheet now has its
  own adjustable delay, matching the existing COLOR MENU DELAY for a tile's own menu.
- Tapping a slider's own label (SIZE, COUNT, SPACING, any MARGIN, either menu delay) now
  collapses Settings down to just that control, so the grid stays visible behind it while you
  drag — previously only SIZE and COUNT had this.
- A swipe up now always opens search, even if it started on a tile — previously an imprecise
  swipe that grazed a tile opened that tile's own app picker instead.
- Fixed: About Launcher's version was hardcoded and stuck at v0.3.0, three releases behind —
  now reads it from the installed app itself.
- Fixed: the small tile preview used by the Tile Reveal and Background Source pickers rendered
  overlapping, illegible text at its fixed miniature size.
- Fixed: with Hide Empty Tiles on, dragging toward an empty slot left it invisible, so you
  couldn't see your own drop target.
- Fixed: an app pinned via Free Tile Placement could fall outside the currently visible
  capacity and get stuck excluded from every app picker with no tile showing it anywhere.
- FAQ updated with swipe-to-search, renaming an app, and Snap Mode / Free Tile Placement's
  effect on moving a tile.

## 0.6.0 — 2026-08-25

- Choose an icon from any icon pack already installed on the phone (Delta, Redline, MBE Style, MaterialOS,
  Skyline, and any other pack that follows the standard icon-pack format) for any tile — same idea as Pie
  Launcher's icon-pack support, no pack-specific code needed. A chosen icon overrides the name/app-icon
  display regardless of the "app icons instead of name" setting, and is fully resettable back to the app's
  own icon.
- SNAP MODE: a new tile-drag mode alongside Free Position Mode — drag a tile anywhere and it snaps to
  whichever slot is closest when released, instead of needing to land precisely on a tile's hitbox.
- Animated wallpapers (Neuro Links, Server Grid, Cipher Scroll, ...) can now be tinted any color from
  Background > Source, not just left white.
- The wallpaper color picker is now a compact popup opened from a single row, instead of a swatch grid
  that required scrolling to reach.

## 0.5.0 — 2026-08-25

- COUNT is now a hard limit: exactly that many tiles are ever on screen, always. Dragging a tile
  can no longer silently grow COUNT, and a tile can no longer stay pinned-but-hidden far off
  beyond it — an app assigned to a slot beyond COUNT simply isn't shown until COUNT is raised or
  the app is reassigned through the picker. FREE TILE PLACEMENT is removed as a setting since its
  entire purpose (dropping beyond COUNT without growing it, or pinning it out of view) no longer
  applies; FREE POSITION MODE stays, now always among exactly COUNT tiles.
- Swipe up anywhere on the home screen (background, not a tile — open or closed) to search and
  launch an app directly, without going through a tile first. Typing enough of a name for only
  one app to still match launches it immediately on its own. The matched letters are highlighted
  in the results list — in this new search and in the existing tile app picker. The list also
  grows to use the freed space once the keyboard is dismissed.

## 0.4.0 — 2026-08-25

- Free Position Mode: drop a tile anywhere on screen, no grid snapping and no edge
  margin — tiles still push apart from each other automatically. Independent of the
  existing Free Tile Placement, and takes over from it while on.
- Per-tile size: a SIZE slider (and Reset Size) in the tile color menu lets any tile
  be scaled 50–200% on its own, with its label/icon text scaling to match.
- Long-press an app in the search picker to rename it (24 characters, shown on the
  tile and in folders) — Reset clears the override back to its real name.
- Color menu now also opens on its own after you hold a tile for a set time, with
  the delay (1–60s) configurable in Settings, instead of only firing on release.
- ALWAYS SHOW GRID: skip the empty tap-to-open screen entirely and always show the
  tiles — pair with Tile Reveal set to None for tiles that are just always there.
- The real Android system wallpaper is now automatically set to solid black
  whenever no wallpaper is shown in-app, so switching to another app never flashes
  the phone's actual wallpaper behind LAUNCHER. OLED BLACK background option added
  alongside the existing animated backgrounds, and Neuro Links' brightness/effect
  size are now adjustable instead of capped too dim.
- Settings reorganized: a new TILE INTERACTION section groups Free Tile Placement,
  Free Position Mode and Color Menu Delay, separate from pure grid geometry.
- Several real bugs fixed: dragging a tile could silently duplicate it; sliders
  could jump to a new value just from touching them while scrolling past; a tile
  moved off the hex grid in Free Position Mode could render clipped behind
  neighboring empty tiles; Reset to Defaults missed two of the newer settings;
  the WhatsApp-style color picker silently did nothing for tiles hidden beyond
  the current tile count; apps assigned to a hidden pinned tile could become
  permanently unreachable from the app picker.

## 0.3.0 — 2026-08-25

- App default language is now English (was hardcoded German throughout).
- Tile reveal animations run smoothly at any tile count — animation state is
  now read only at draw time instead of forcing full recomposition every
  frame, which had been the actual source of jank, not the animations
  themselves.
- Folders: assign more than one app to a tile to group them.
- Optional real Android wallpaper behind the grid, or one of 8 new native
  animated backgrounds (Neuro Links, Circuit Trace, Warp Tunnel, Server
  Grid, Threat Ping Map, Shard Drift, Cipher Scroll, Starfield Drift),
  each with its own opacity control.
- Tiles can be picked up (long-press, then drag) and dropped onto another
  tile — including empty ones, and spots that don't have a tile yet but
  have room for one, which grows the grid to include them.
- Status bar redesigned: clock left, status centered, battery/signal/WiFi/
  Bluetooth flush right, optional millisecond clock and battery percentage,
  animated charging indicator.
- About screen, in-app FAQ, and first-run hints (set as default launcher,
  long-press for Settings) — long-press on any empty spot now always opens
  Settings immediately, whether the grid is open or closed.
- Optional app icons on tiles, with an adjustable size that's always kept
  inset from the tile edge.
- Tile count is no longer restricted to symmetric ring totals — pick any
  exact count that fits, one tile at a time.
- Settings reorganized into GRID / APPEARANCE / ANIMATION / BACKGROUND /
  STATUS BAR / SYSTEM, with dedicated picker screens (live preview using
  your real tiles and colors) replacing the old horizontal scroll strips.
- Reset-to-defaults, and several real bugs fixed: a color-picker popup that
  could get stuck open, tiles clipping past the screen edge on small/narrow
  displays, the Android status bar and the grid both reacting to the same
  swipe-down gesture, and Settings not appearing until the finger lifted.

## 0.2.0 — 2026-08-24

- First real Android app build, alongside the existing HTML prototype.
- Real installed-app list with real icons, launched directly from the grid.
- Registers as a selectable/default Home app.
- Settings (tile size, tile count, HUD visibility, immersive mode) now
  persist across restarts.
- Immersive mode hides the system status and navigation bars independently
  of the app's own status readout.
- Tile count is now restricted to whole hex rings (1, 7, 19, 37, 61, 91) so
  the honeycomb is always a complete, symmetric shape.

## 0.1.0 — 2026-08-24

- First public prototype: click-to-reveal, full-screen hexagonal launcher grid.
- Honeycomb layout grows outward from the center as tiles are added.
- Outside-in reveal motion for the grid opening.
- Long-press a tile to tag it with one of 20 accent colors, without losing the label.
- Live controls for tile size and tile count.
