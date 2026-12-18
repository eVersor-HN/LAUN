package com.eversorhn.laun.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.eversorhn.laun.data.AppInfo
import com.eversorhn.laun.ui.theme.LaunColors
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The global slot order: every cell of a pointy-top hex lattice around a fixed center cell,
 * sorted by distance from the center (ties clockwise from 12 o'clock). A slot index is a position
 * in this list, so slot i is ALWAYS the same cell relative to the grid's center — independent of
 * screen size, insets, margins or tile size. Coordinates are in units of the horizontal pitch
 * (multiply by pitch to get dp); radius 32 rings covers even a tall screen at the smallest size.
 */
private val LATTICE: List<FloatArray> by lazy {
    val r = 32
    val cells = ArrayList<FloatArray>()
    for (q in -r..r) for (s in -r..r) {
        if (abs(q + s) > r) continue
        val x = q + s / 2f
        val y = s * sqrt(3f) / 2f
        var ang = kotlin.math.atan2(x, -y)
        if (ang < 0f) ang += (2 * Math.PI).toFloat()
        cells += floatArrayOf(x, y, ((x * x + y * y) * 1000f).roundToInt().toFloat(), ang)
    }
    cells.sortedWith(compareBy<FloatArray>({ it[2] }, { it[3] }))
}
private val LATTICE_X: FloatArray by lazy { FloatArray(LATTICE.size) { LATTICE[it][0] } }
private val LATTICE_Y: FloatArray by lazy { FloatArray(LATTICE.size) { LATTICE[it][1] } }

internal data class TileLayout(
    val apps: List<AppInfo>,
    val index: Int,
    val centerXDp: Float,
    val centerYDp: Float,
    val widthDp: Dp,
    val heightDp: Dp,
    val delayMs: Int
)

private data class LayoutResult(
    val tiles: List<TileLayout>,
    /** Cells that fit on screen beyond [tiles]' own COUNT, still empty — only computed (non-empty)
     *  while free tile placement is on; surfaced as drag targets, not rendered otherwise. */
    val extraCells: List<TileLayout>,
    val shrunk: Boolean,
    /** Slot indices of the COUNT grid cells, in rank order. */
    val main: List<Int>,
    /** Every slot index rendered on screen (grid cells + pinned tiles). */
    val rendered: Set<Int>,
    val pitchWDp: Float
)

private const val TILE_RENDER_SCALE = 0.9f
private const val TOP_DEAD_ZONE_DP = 24f
private const val DRAG_SLOP_DP = 12f
/** Hold this long before a press can become a drag (and before the long-press timers start). */
private const val LONG_PRESS_ARM_MS = 400L
/** After a tile is "picked up" (vibration), holding still this much longer opens its menu by
 *  itself. Moving within this window starts a drag instead, so slow drags are never cut off. */
private const val TILE_MENU_AUTO_MS = 650L
/** How far a background press has to travel straight up before release counts as "swipe up to
 *  search" instead of a tap/long-press — deliberately more than a flick so it can't be triggered
 *  by accident while just opening the grid. */
private const val SWIPE_UP_THRESHOLD_DP = 72f
/** How far a press has to travel sideways, dominantly, before it's recognized as a left/right
 *  swipe rather than a tap or the start of a tile drag. This is Android's own edge-swipe-back
 *  gesture passing all the way across our screen (system gesture nav can't be excluded from that
 *  swipe, only its cancel-glitch is fixed elsewhere) — once recognized, tiles it crosses must stop
 *  being selectable so it can never accidentally launch/open whatever it happens to slide over. */
private const val SWIPE_SIDE_THRESHOLD_DP = 24f
/** MAGNIFY UNDER FINGER: a press held longer than this before release is a slide to pick a tile, not a flick. */
private const val MAGNIFY_SLIDE_MS = 350L

/**
 * True point-in-hexagon test against the tile's actual rendered (scaled) shape — not its
 * rectangular bounding box. Without this, the "background" gaps between hexes (and the pointed
 * corners of each tile's bounding box) would wrongly register as hits on the nearest tile,
 * matching a browser's clip-path-aware elementFromPoint(), which the demo relies on.
 */
private fun hexContains(point: Offset, tile: TileLayout, density: Density): Boolean {
    // Plain multiplies — this runs for every tile on every pointer move while a press is being
    // resolved, and boxing four Dp values per tile per event just to call toPx() added up.
    val d = density.density
    val wPx = tile.widthDp.value * d
    val hPx = tile.heightDp.value * d
    val cxPx = tile.centerXDp * d
    val cyPx = tile.centerYDp * d
    val dx = abs(point.x - cxPx) / TILE_RENDER_SCALE
    val dy = abs(point.y - cyPx) / TILE_RENDER_SCALE
    val halfW = wPx / 2f
    if (dx > halfW) return false
    val allowedHalfH = hPx / 2f - (dx / halfW) * (hPx / 4f)
    return dy <= allowedHalfH
}

/**
 * Free-position mode's one remaining constraint: a tile can be dropped anywhere on screen (no
 * grid, no edge margin) but not close enough to overlap another tile. [candidateTopLeft] is
 * pushed away from any [others] entry (also top-left dp) that's closer than [hexW] center-to-
 * center, then re-clamped to stay fully on screen — pushing can walk it back out of bounds, so
 * clamp is re-applied after resolving, in that order, a few times to settle multi-tile crowding.
 */
private fun resolveFreePosition(
    candidateTopLeft: Offset,
    hexW: Float,
    hexH: Float,
    boxWDp: Float,
    boxHDp: Float,
    others: List<Offset>
): Offset {
    var pos = candidateTopLeft
    val maxX = max(0f, boxWDp - hexW)
    val maxY = max(0f, boxHDp - hexH)
    repeat(8) {
        pos = Offset(pos.x.coerceIn(0f, maxX), pos.y.coerceIn(0f, maxY))
        val centerX = pos.x + hexW / 2
        val centerY = pos.y + hexH / 2
        val conflict = others.firstOrNull { other ->
            val ocx = other.x + hexW / 2
            val ocy = other.y + hexH / 2
            hypot((centerX - ocx).toDouble(), (centerY - ocy).toDouble()).toFloat() < hexW
        } ?: return pos
        val ocx = conflict.x + hexW / 2
        val ocy = conflict.y + hexH / 2
        val dx = centerX - ocx
        val dy = centerY - ocy
        val dist = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        val (dirX, dirY) = if (dist < 0.01f) 1f to 0f else dx / dist to dy / dist
        val pushedCenterX = ocx + dirX * hexW
        val pushedCenterY = ocy + dirY * hexH
        pos = Offset(pushedCenterX - hexW / 2, pushedCenterY - hexH / 2)
    }
    return Offset(pos.x.coerceIn(0f, maxX), pos.y.coerceIn(0f, maxY))
}

private class FreeSnap(val topLeft: Offset, val guideX: Float?, val guideY: Float?)

/**
 * ALIGN ASSIST: moves a free-position tile (top-left [candidateTopLeft], dp) onto the nearest
 * alignment within [thresholdDp] on each axis — horizontally the box's center line, another
 * tile's column, or the mirror of another tile across the center line (symmetric pairs);
 * vertically the box's middle or another tile's row (same height). [otherCenters] are the other
 * tiles' centers. Returns the snapped top-left plus the guide line(s) it locked to.
 */
private fun snapFreeform(
    candidateTopLeft: Offset,
    hexW: Float,
    hexH: Float,
    boxWDp: Float,
    boxHDp: Float,
    otherCenters: List<Offset>,
    thresholdDp: Float = 14f
): FreeSnap {
    val cx = candidateTopLeft.x + hexW / 2
    val cy = candidateTopLeft.y + hexH / 2
    val xTargets = listOf(boxWDp / 2) + otherCenters.map { it.x } + otherCenters.map { boxWDp - it.x }
    val yTargets = listOf(boxHDp / 2) + otherCenters.map { it.y }
    val gx = xTargets.minByOrNull { abs(it - cx) }?.takeIf { abs(it - cx) <= thresholdDp }
    val gy = yTargets.minByOrNull { abs(it - cy) }?.takeIf { abs(it - cy) <= thresholdDp }
    return FreeSnap(Offset((gx ?: cx) - hexW / 2, (gy ?: cy) - hexH / 2), gx, gy)
}

/**
 * Symmetric honeycomb (always a complete hex-of-hexes, per RING_COUNTS), auto-shrinking the tile
 * size to fit the available space — a direct port of demo.html's layoutHexes()/hexSpiral(), plus
 * the press-drag-highlight and release-to-launch interaction from the same file.
 *
 * [slots] is always exactly [hexCount]-sized, index-stable: an empty list means the slot is
 * unassigned, one app is a normal tile, more than one is a folder tile.
 */
@Composable
fun HexGrid(
    /** Assigned apps by slot index — a slot index is a fixed cell of [LATTICE], see there. */
    slotContents: Map<Int, List<AppInfo>>,
    /** How many cells make up the grid (COUNT): the first [count] lattice cells that fit. */
    count: Int,
    hexSizeDp: Int,
    tileColors: Map<String, String>,
    showIcons: Boolean,
    iconSizePercent: Int = 55,
    /** MAGNIFY UNDER FINGER: percent the tile under a pressed, sliding finger grows by; 0 = off. */
    touchMagnifyPercent: Int = 0,
    showTileCodes: Boolean = true,
    labelSizePercent: Int = 100,
    magnifyEffect: Int = 1,
    revealAnimation: Int,
    animationSpeed: Int,
    isOpen: Boolean,
    /** When on, a drag drops the tile at the exact pixel released — no grid snapping, no edge
     *  margin — instead of resolving through [onReorderSlots] at all. Tiles still can't end up
     *  close enough to overlap (see [resolveFreePosition]), which is the one constraint kept. */
    freePositionMode: Boolean = false,
    /** ALIGN ASSIST for [freePositionMode]: a dragged tile snaps to the center line, to other
     *  tiles' rows/columns and to mirror positions of other tiles, for symmetric free layouts. */
    freeformAlign: Boolean = false,
    /** FREEFORM without collision resolution — a dropped tile may sit on top of others. */
    freeformOverlap: Boolean = false,
    /** When on (and free position mode is off), a drag can be released anywhere near a slot —
     *  not precisely on its own small hex hitbox — and it snaps to whichever slot's center is
     *  closest, same grid-aligned result as a normal drag, just far more forgiving to aim. */
    snapMode: Boolean = false,
    /** When on, a drag can also target empty cells beyond [slots]' own COUNT — as many as still
     *  physically fit on screen at [hexSizeDp] — and dropping onto one pins the tile there via
     *  [onReorderSlots] without touching any other tile. Off, only the COUNT cells already in
     *  play are ever offered as drag targets, same as a normal drag. */
    freeTilePlacement: Boolean = false,
    /** Tiles pinned beyond [slots]' own COUNT via [freeTilePlacement] — index is the same rank
     *  space as the honeycomb's own cells, just past where [slots] ends. Rendered at a fixed
     *  screen position like any other tile as long as that rank still fits on screen; index and
     *  content are otherwise entirely up to the caller (same storage as [slots], just keyed past
     *  its end). Known limitation of reusing rank-space for this rather than a stable id: raising
     *  COUNT enough can pull a pinned index back inside [slots]' own range, at which point it
     *  silently becomes an ordinary swappable tile wherever that rank now falls — acceptable since
     *  it can only happen by deliberately raising COUNT, but worth knowing before relying on a pin
     *  staying put forever. */
    /** Reports the slot indices of the COUNT grid cells (in rank order) and every slot index
     *  rendered on screen at all (grid cells plus pinned tiles beyond COUNT) — the caller needs
     *  both: an app assigned to a slot that doesn't currently fit isn't reachable, so it mustn't
     *  stay blocked in the app picker. */
    onVisibleSlotsChange: (main: List<Int>, rendered: Set<Int>) -> Unit = { _, _ -> },
    /** LOCK LAYOUT: tiles can't be dragged — protects an arranged home screen from accidental moves. */
    layoutLocked: Boolean = false,
    /** Folder tile names by slot index. */
    folderNames: Map<Int, String> = emptyMap(),
    /** Explicit per-slot (x, y) in dp, top-left origin — only consulted while [freePositionMode]
     *  is on; a slot missing here still renders at its normal honeycomb position until dragged. */
    freeformPositions: Map<Int, Offset> = emptyMap(),
    /** Seconds of holding still on a tile before its color menu auto-opens — 1..60; the arm delay
     *  itself (drag-vs-tap distinction) always stays 500ms regardless, this only controls the
     *  further grace window after that before the menu fires on its own. */
    colorMenuDelayMs: Int = 700,
    /** Seconds of holding still on empty background before the main SETTINGS sheet auto-opens —
     *  1..60, same shape as [colorMenuDelayMs] but for [onLongPressBackground] instead. */
    mainMenuDelayMs: Int = 700,
    /** Per-slot size as a percent of [hexSizeDp] — 50..200. A slot missing here renders at the
     *  shared size. Resizing a tile doesn't move it or its neighbors, so an enlarged tile can
     *  visually overlap adjacent ones in the normal honeycomb — expected, same tradeoff as
     *  free-position mode's own tiles-can-crowd-each-other-loosely nature. */
    tileSizeOverrides: Map<Int, Int> = emptyMap(),
    /** Extra gap between adjacent tile centers, on top of their own size — 0 is edge-to-edge like
     *  the honeycomb always used to be. Grows the honeycomb's own cell pitch, not the tiles
     *  themselves, so it reduces how many fit on screen at a given [hexSizeDp] same as a bigger
     *  tile size would. */
    tileSpacingDp: Int = 0,
    /** Screen margin per edge, dp — independent of each other, unlike the honeycomb's single
     *  edge-to-edge default before this existed. Only shrinks the honeycomb's own available
     *  rectangle and where it's centered; [freePositionMode] tiles ignore it entirely by design
     *  (see [resolveFreePosition]). */
    marginTopDp: Int = 32,
    marginBottomDp: Int = 32,
    marginStartDp: Int = 32,
    marginEndDp: Int = 32,
    /** When on, an unassigned slot isn't drawn at all — no "+" placeholder — while idle. It's
     *  still there and still tappable (same hitbox, same [onTapEmptySlot]) so assigning an app to
     *  a specific position still works; the one exception is the slot currently under the finger
     *  (pressed, long-pressed, or being dragged), which stays visible for feedback even while
     *  otherwise empty. */
    hideEmptyTiles: Boolean = false,
    onOpen: () -> Unit,
    onLongPressSlot: (List<AppInfo>, Int, Offset) -> Unit,
    onLongPressBackground: () -> Unit,
    /** A background press (open or closed stage) that travels straight up past
     *  [SWIPE_UP_THRESHOLD_DP] before release — anywhere on screen, not tied to a tile. */
    onSwipeUpBackground: () -> Unit = {},
    /** A press that travels straight down past the swipe threshold — opens notifications. */
    onSwipeDownBackground: () -> Unit = {},
    /** DOUBLE TAP TO LOCK enabled — background taps then wait ~0.25s for a possible second tap. */
    doubleTapEnabled: Boolean = false,
    onDoubleTapBackground: () -> Unit = {},
    /** Slot apps (by key) that currently have notifications — shown as a dot on their tile. */
    badgedKeys: Set<String> = emptySet(),
    /** Per-app tile effects (index, color) — see TILE_EFFECTS. */
    tileEffects: Map<String, Pair<Int, String?>> = emptyMap(),
    onTapEmptySlot: (Int) -> Unit,
    onLaunch: (AppInfo) -> Unit,
    onOpenFolder: (Int, List<AppInfo>) -> Unit,
    onReorderSlots: (from: Int, to: Int) -> Unit,
    onFreeformPositionChange: (index: Int, position: Offset) -> Unit = { _, _ -> },
    onShrinkToFitChange: (Boolean) -> Unit = {},
    /** PINCH TO RESIZE: two fingers on the open grid change SIZE live (dp). */
    onPinchSize: (Int) -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (count <= 0) return

    BoxWithConstraints(modifier = modifier) {
        val availWDp = max(40f, maxWidth.value - marginStartDp - marginEndDp)
        val availHDp = max(40f, maxHeight.value - marginTopDp - marginBottomDp)
        val boxWDp = maxWidth.value
        val boxHDp = maxHeight.value
        val n = count

        // Read at pinch start without restarting the pinch detector on every size change.
        val currentHexSize = androidx.compose.runtime.rememberUpdatedState(hexSizeDp)
        val pinchScale = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
        val pinchCenter = remember { mutableStateOf(Offset.Zero) }
        val layoutResult = remember(
            slotContents, n, hexSizeDp, availWDp, availHDp, freePositionMode, freeformPositions, boxWDp, boxHDp,
            tileSizeOverrides, freeTilePlacement, tileSpacingDp, marginTopDp, marginStartDp
        ) {
            // Every slot is a fixed cell of the global LATTICE (see there), so an app always keeps
            // its place relative to the grid's center — changing system bars, margins, size or
            // screen only changes which outer cells still fit, never which cell an app is in.
            // The layout used to rank the cells of whatever rectangle fit, which reshuffled every
            // app as soon as the available area changed (e.g. toggling FULLSCREEN MODE).
            val spacing = tileSpacingDp.toFloat()
            fun fitting(pitchW: Float): IntArray {
                val halfW = availWDp / 2f
                val halfH = availHDp / 2f
                val pitchH = pitchW / sqrt(3f) * 2f
                val out = ArrayList<Int>()
                for (i in LATTICE_X.indices) {
                    val x = abs(LATTICE_X[i] * pitchW)
                    val y = abs(LATTICE_Y[i] * pitchW)
                    if (x + pitchW / 2f <= halfW + 0.5f && y + pitchH / 2f <= halfH + 0.5f) out += i
                }
                return out.toIntArray()
            }
            // Shrink until COUNT cells fit AND every tile that has an app is on screen — an app
            // must never silently vanish because the screen got shorter (landscape, bigger SIZE).
            val required = slotContents.filterValues { it.isNotEmpty() }.keys
            fun ok(f: IntArray) = f.size >= n && (required.isEmpty() || f.toHashSet().containsAll(required))
            var hexW = hexSizeDp.toFloat()
            var fit = fitting(hexW + spacing)
            // REFLOW: a layout arranged for another screen shape (portrait arrangement on a landscape
            // tablet, a narrower phone, a foldable's other screen) would have to shrink a lot to keep
            // every tile at its own cell. Instead, if that would cost more than ~15% of SIZE, keep the
            // tiles at full size and lay them out in the same reading order (top row first, left to
            // right) over the cells that do fit — groups stay together, nothing shrinks or vanishes.
            // The stored arrangement itself is untouched and comes back on the original screen.
            var reflow: Map<Int, Int>? = null
            if (!freePositionMode && !ok(fit) && required.size <= fit.size) {
                var probeW = hexW
                var probe = fit
                while (!ok(probe) && probeW > 20f) { probeW -= 1f; probe = fitting(probeW + spacing) }
                if (probeW < hexSizeDp * 0.85f) {
                    val targets = slotReadingOrder(fit.take(required.size))
                    reflow = slotReadingOrder(required.toList()).zip(targets).toMap()
                }
            }
            while (reflow == null && !ok(fit) && hexW > 20f) {
                hexW -= 1f
                fit = fitting(hexW + spacing)
            }
            val pitchW = hexW + spacing
            val pitchH = pitchW / sqrt(3f) * 2f
            val hexH = hexW / sqrt(3f) * 2f
            val main = reflow?.let { r -> slotReadingOrder(r.keys.toList()) } ?: fit.take(n)
            val pinned = if (reflow != null) emptyList() else fit.drop(n).filter { slotContents[it]?.isNotEmpty() == true }
            val shown = main + pinned

            // Center the occupied shape's bounding box in the available area (all cells fit with
            // the lattice anchored at the center, so re-centering keeps them on screen).
            var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
            var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            main.forEach { s ->
                val i = reflow?.get(s) ?: s
                val x = LATTICE_X[i] * pitchW
                val y = LATTICE_Y[i] * pitchW
                minX = min(minX, x - pitchW / 2); maxX = max(maxX, x + pitchW / 2)
                minY = min(minY, y - pitchH / 2); maxY = max(maxY, y + pitchH / 2)
            }
            if (main.isEmpty()) { minX = 0f; maxX = 0f; minY = 0f; maxY = 0f }
            val offsetX = marginStartDp + availWDp / 2 - (minX + maxX) / 2
            val offsetY = marginTopDp + availHDp / 2 - (minY + maxY) / 2
            val maxDist = main.maxOfOrNull { s -> val i = reflow?.get(s) ?: s; hypot(LATTICE_X[i] * pitchW, LATTICE_Y[i] * pitchW) }?.takeIf { it > 0f } ?: 1f

            fun cell(s: Int, apps: List<AppInfo>, delay: Boolean, i: Int = reflow?.get(s) ?: s) = TileLayout(
                apps = apps,
                index = s,
                centerXDp = offsetX + LATTICE_X[i] * pitchW,
                centerYDp = offsetY + LATTICE_Y[i] * pitchW,
                widthDp = hexW.dp,
                heightDp = hexH.dp,
                delayMs = if (delay) ((maxDist - hypot(LATTICE_X[i] * pitchW, LATTICE_Y[i] * pitchW)) / maxDist * 350f).toInt() else 0
            )
            val positionedTiles = main.map { cell(it, slotContents[it].orEmpty(), true) } +
                pinned.map { cell(it, slotContents[it].orEmpty(), false) }

            // Explicit freeform positions override the lattice cell entirely while the mode is on —
            // a tile the user hasn't dragged yet still falls back to its normal position, so
            // switching the mode on doesn't scatter everything to (0,0) first.
            val tileList = if (freePositionMode) {
                positionedTiles.map { tile ->
                    val pos = freeformPositions[tile.index] ?: return@map tile
                    // Re-clamped at render time too, in case the screen changed since the drop.
                    val clampedX = pos.x.coerceIn(0f, max(0f, boxWDp - hexW))
                    val clampedY = pos.y.coerceIn(0f, max(0f, boxHDp - hexH))
                    tile.copy(centerXDp = clampedX + hexW / 2, centerYDp = clampedY + hexH / 2)
                }
            } else positionedTiles

            // A per-tile size override scales around the tile's own already-resolved center.
            val sizedTileList = if (tileSizeOverrides.isEmpty()) tileList else tileList.map { tile ->
                val percent = tileSizeOverrides[tile.index] ?: return@map tile
                val scale = percent.coerceIn(50, 200) / 100f
                tile.copy(widthDp = tile.widthDp * scale, heightDp = tile.heightDp * scale)
            }

            // Genuinely free landing spots beyond COUNT — only surfaced while free tile placement
            // is on, so a plain drag never picks up an invisible target the user can't see.
            val extraCells = if (freeTilePlacement) {
                fit.drop(n).filter { slotContents[it].isNullOrEmpty() }.map { cell(it, emptyList(), false) }
            } else emptyList()

            LayoutResult(sizedTileList, extraCells, shrunk = hexW < hexSizeDp.toFloat() - 0.5f, main = main, rendered = shown.toSet(), pitchWDp = pitchW)
        }
        // In free position mode tiles can visually overlap, and draw order = hit-test priority
        // order (see hitTile below). Occupied tiles always draw on top of empty ones.
        val tiles = if (freePositionMode) {
            layoutResult.tiles.sortedBy { it.apps.isNotEmpty() }
        } else {
            layoutResult.tiles
        }
        val extraCells = layoutResult.extraCells
        LaunchedEffect(layoutResult.shrunk) { onShrinkToFitChange(layoutResult.shrunk) }
        LaunchedEffect(layoutResult.main, layoutResult.rendered) { onVisibleSlotsChange(layoutResult.main, layoutResult.rendered) }

        val density = LocalDensity.current
        // A geometry change while empty tiles are hidden would otherwise be invisible — SPACING
        // or a MARGIN slider has nothing to show for itself if every affected cell is blank and
        // undrawn. Briefly showing them on every such change (not just the first) is what makes
        // dragging one of those sliders from Settings actually readable. Skips the very first
        // time this runs (a fresh app launch/relaunch, which reads as just another key "change"
        // since there's no prior value to compare against) — flashing every hidden slot the
        // instant the grid first appears has nothing to do with a change the user just made, and
        // stacked on top of the tile reveal animation already playing at the same time (also
        // freshest on a first launch), it reads as a glitch rather than the intended callout.
        var revealHiddenEmpty by remember { mutableStateOf(false) }
        val isFirstRevealCheck = remember { mutableStateOf(true) }
        LaunchedEffect(hexSizeDp, count, tileSpacingDp, marginTopDp, marginBottomDp, marginStartDp, marginEndDp, hideEmptyTiles) {
            if (isFirstRevealCheck.value) {
                isFirstRevealCheck.value = false
            } else if (hideEmptyTiles) {
                revealHiddenEmpty = true
                delay(900)
                revealHiddenEmpty = false
            }
        }
        // A hidden empty tile (see revealHiddenEmpty above) is exactly that — hidden — so a fresh
        // tap/press/swipe shouldn't be able to land on one at all; it should pass straight through
        // to whatever's behind it (background). [includeHidden] is the one exception: mid-drag
        // target-seeking (see dragTargetSlot below) still wants every genuinely empty cell as a
        // valid drop zone, and the target it lands on is revealed immediately as feedback anyway.
        val occupiedTiles = remember(tiles) { tiles.filter { it.apps.isNotEmpty() } }
        fun hitTile(point: Offset, includeHidden: Boolean = false): Int? {
            val candidates = if (includeHidden || !hideEmptyTiles || revealHiddenEmpty) tiles else occupiedTiles
            // Where tiles overlap (a per-tile SIZE above 100%, freeform crowding) the one drawn on top
            // wins: bigger tiles draw above smaller ones, occupied above empty.
            candidates.filter { hexContains(point, it, density) }
                .maxWithOrNull(compareBy<TileLayout>({ it.widthDp.value }, { it.apps.isNotEmpty() }, { candidates.indexOf(it) }))
                ?.let { return it.index }
            // A tap in the thin gap between two hexes means the nearer tile, not the background
            // behind it (which opens search) — only within ~half a cell of a tile center, so a tap
            // clearly outside the grid still reaches the background.
            val d = density.density
            val reach = layoutResult.pitchWDp * 0.62f * d
            return candidates.minByOrNull { (point.x - it.centerXDp * d).let { v -> v * v } + (point.y - it.centerYDp * d).let { v -> v * v } }
                ?.takeIf { hypot(point.x - it.centerXDp * d, point.y - it.centerYDp * d) <= reach }?.index
        }
        // Snap mode's whole point is a forgiving target — released anywhere, not just precisely
        // on the target's own small hex hitbox — so this picks whichever of [candidates] center
        // is closest to the point instead of requiring the point to land inside a hex shape at
        // all. Defaults to the honeycomb's own tiles (plain Snap Mode); free tile placement passes
        // tiles + extraCells too, so a release can also land on genuinely empty screen space.
        fun nearestTile(point: Offset, candidates: List<TileLayout> = tiles): Int? {
            val d = density.density
            return candidates.minByOrNull { tile ->
                val dx = point.x - tile.centerXDp * d
                val dy = point.y - tile.centerYDp * d
                dx * dx + dy * dy // squared is enough for argmin, skips a sqrt per tile per event
            }?.index
        }

        var activeSlot by remember { mutableStateOf<Int?>(null) }
        var pressActive by remember { mutableStateOf(false) }
        // Peak straight-up travel reached at any point during the current gesture, not just the
        // distance between the final down/up points — a real swipe that eases back down a little
        // right before the finger lifts (very common) would otherwise measure short and get
        // resolved as a tap on whatever tile happens to be there. Only updated by samples where
        // the motion is actually vertical-dominant, so a mostly-sideways drag can't count toward
        // it. Read by the long-press LaunchedEffect below too, so a slow-but-clearly-upward swipe
        // can't have Settings or a tile's color menu pop open on it while it's still in progress.
        var maxUpDist by remember { mutableStateOf(0f) }
        // Same idea, straight down — a downward swipe anywhere opens the notification shade.
        var maxDownDist by remember { mutableStateOf(0f) }
        // Same idea, sideways — once a press is recognized as a dominantly-horizontal swipe
        // (Android's own edge-swipe-back gesture crossing our screen), activeSlot is frozen/cleared
        // below so no tile it slides over can end up "pressed" and fire on release.
        var maxSideDist by remember { mutableStateOf(0f) }
        // Set once the 500ms hold elapses. A tile press doesn't resolve to anything by itself right
        // here — the gesture loop still needs a short further window to see whether the finger moves
        // (drag) before the color menu auto-fires from the LaunchedEffect below.
        var longPressArmed by remember { mutableStateOf(false) }
        // Guards against firing the color menu twice — once from the auto-fire timer while still
        // held, and again from the release-time fallback below (for a press that got released
        // before the timer's grace window elapsed).
        var longPressSlotFired by remember { mutableStateOf(false) }
        var isDragging by remember { mutableStateOf(false) }
        var dragSlot by remember { mutableStateOf<Int?>(null) }
        var dragTargetSlot by remember { mutableStateOf<Int?>(null) }
        var dragOffsetPx by remember { mutableStateOf(Offset.Zero) }
        // ALIGN ASSIST: the vertical/horizontal guide (dp, in this box) the dragged tile is locked to.
        var alignGuideX by remember { mutableStateOf<Float?>(null) }
        var alignGuideY by remember { mutableStateOf<Float?>(null) }
        var downPos by remember { mutableStateOf(Offset.Zero) }
        var lastPointerPos by remember { mutableStateOf(Offset.Zero) }
        // Farthest the finger got from where it went down during this press — any deliberate motion
        // after the pick-up vibration means "drag", so the menu mustn't pop open under it.
        var pressMaxMove by remember { mutableStateOf(0f) }
        // Whether THIS gesture started on background — fixed for the gesture's whole lifetime,
        // unlike activeSlot (which keeps tracking whatever's under the finger pre-arm, including
        // drifting onto background transiently mid-drag-attempt on a slow/imprecise real drag). If
        // the immediate-fire check below used live activeSlot instead, a press that started ON a
        // tile but happened to hover a gap between hexes for half a second on its way to the drop
        // target could pop Settings open mid-drag — this flag scopes the "background press" fast
        // path to presses that were actually ON background from the start.
        var pressStartedOnBackground by remember { mutableStateOf(false) }
        // MAGNIFY UNDER FINGER: the press has slid off the tile it started on — from then on it is a
        // selection slide, so a pause on a tile must not arm the long-press (menu / drag).
        var slidOffStart by remember { mutableStateOf(false) }

        // awaitPointerEvent() only works inside AwaitPointerEventScope's restricted suspension —
        // it can't be raced against a concurrent delay() from inside awaitEachGesture (launching a
        // child coroutine there to run the timer doesn't compile: "restricted suspending functions
        // can invoke suspend functions only on their restricted scope"). So the long-press timer
        // lives out here instead, in a normal LaunchedEffect, and fires straight through to the
        // callback for a background press — nothing else a background press could become, so
        // there's no reason to make the user lift their finger first to see Settings appear.
        // A tile press gets a further grace window after arming before its color menu auto-fires
        // the same way — long enough that a real drag (which moves almost immediately once armed)
        // has already set isDragging and pre-empts it, short enough that just holding still opens
        // the menu on its own instead of waiting for the finger to lift.
        // Background: hold → Settings opens by itself (nothing else a background press can become).
        // Tile: hold → a short vibration marks it "picked up"; from there, MOVING drags the tile
        // and LIFTING opens its menu (see the release branch below). Holding STILL for a further
        // TILE_MENU_AUTO_MS opens the menu by itself, like the background menu — without that,
        // a long hold showed nothing until release, which felt broken. An earlier auto-open cut
        // slow drags off mid-gesture; this one only fires if the finger hasn't moved past drag
        // slop and no drag has started, and once it fired the tile can't be picked up anymore.
        val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
        LaunchedEffect(activeSlot, pressActive) {
            if (pressActive) {
                val swipeUpPx = with(density) { SWIPE_UP_THRESHOLD_DP.dp.toPx() }
                if (pressStartedOnBackground) {
                    delay(LONG_PRESS_ARM_MS)
                    longPressArmed = true
                    delay((mainMenuDelayMs - LONG_PRESS_ARM_MS).coerceAtLeast(150L))
                    if (pressActive && maxUpDist <= swipeUpPx && maxDownDist <= swipeUpPx) onLongPressBackground()
                } else if (layoutLocked) {
                    // LOCK TILES: no tile menu / drag — a long press on a tile opens the normal menu.
                    delay(mainMenuDelayMs.toLong())
                    if (pressActive && pressMaxMove <= with(density) { DRAG_SLOP_DP.dp.toPx() } && maxUpDist <= swipeUpPx) {
                        longPressArmed = true
                        longPressSlotFired = true
                        onLongPressBackground()
                    }
                } else {
                    delay(colorMenuDelayMs.toLong().coerceAtLeast(LONG_PRESS_ARM_MS))
                    if (pressActive && maxUpDist <= swipeUpPx && activeSlot != null && !(touchMagnifyPercent > 0 && slidOffStart)) {
                        longPressArmed = true
                        haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        delay(TILE_MENU_AUTO_MS)
                        val slot = activeSlot
                        val slopPx = with(density) { DRAG_SLOP_DP.dp.toPx() }
                        if (pressActive && !isDragging && !longPressSlotFired && slot != null &&
                            pressMaxMove <= slopPx * 0.35f && maxUpDist <= swipeUpPx
                        ) {
                            val slotApps = tiles.firstOrNull { it.index == slot }?.apps.orEmpty()
                            if (slotApps.isNotEmpty()) {
                                longPressSlotFired = true
                                onLongPressSlot(slotApps, slot, lastPointerPos)
                            }
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                // freePositionMode is included even though it never changes tiles' own content by
                // itself — the drag-release branch below reads it directly, and pointerInput only
                // gets a fresh closure (with that decision's current value) when one of its keys
                // actually changes, not on every recomposition.
                // hideEmptyTiles/revealHiddenEmpty are here even though `tiles`' own content
                // doesn't depend on them — hitTile()/nearestTile() read them directly, and this
                // whole block only gets a fresh closure over them when one of these keys actually
                // changes, not on every recomposition. Without it, toggling Hide Empty Tiles
                // didn't take effect until something else happened to change `tiles` too — a
                // hidden tile stayed fully tappable, the exact thing the setting promises not to do.
                .pointerInput(isOpen) {
                    if (!isOpen) return@pointerInput
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false)
                        // While the fingers move, the whole grid is only scaled on the GPU (smooth, no
                        // re-layout per frame); the new SIZE is committed once when the fingers lift.
                        var startDist = 0f
                        var startSize = 0
                        try {
                            while (true) {
                                val ev = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                val down = ev.changes.filter { it.pressed }
                                if (down.size < 2) {
                                    if (startDist > 0f) {
                                        onPinchSize((startSize * pinchScale.floatValue).roundToInt().coerceIn(60, 170))
                                        startDist = 0f
                                    }
                                    if (down.isEmpty()) break else continue
                                }
                                val d = (down[0].position - down[1].position).getDistance()
                                if (startDist == 0f) {
                                    startDist = d.coerceAtLeast(1f)
                                    startSize = currentHexSize.value
                                    pinchCenter.value = (down[0].position + down[1].position) / 2f
                                } else {
                                    pinchScale.floatValue = (d / startDist).coerceIn(60f / startSize, 170f / startSize)
                                }
                            }
                        } finally {
                            pinchScale.floatValue = 1f
                        }
                    }
                }
                .pointerInput(tiles, extraCells, isOpen, freePositionMode, freeformAlign, freeformOverlap, snapMode, freeTilePlacement, hideEmptyTiles, revealHiddenEmpty, doubleTapEnabled, layoutLocked, touchMagnifyPercent) {
                    val topDeadZonePx = with(density) { TOP_DEAD_ZONE_DP.dp.toPx() }
                    val dragSlopPx = with(density) { DRAG_SLOP_DP.dp.toPx() }
                    val swipeUpThresholdPx = with(density) { SWIPE_UP_THRESHOLD_DP.dp.toPx() }
                    val swipeSideThresholdPx = with(density) { SWIPE_SIDE_THRESHOLD_DP.dp.toPx() }
                    val edgeZonePx = with(density) { 32.dp.toPx() }
                    awaitEachGesture {
                        // DOUBLE TAP TO LOCK: after a background tap, wait briefly for a second tap at
                        // about the same spot. Only while the option is on — otherwise taps stay instant.
                        suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.isSecondTap(first: Offset): Boolean {
                            pressActive = false
                            val second = withTimeoutOrNull(260L) { awaitFirstDown(requireUnconsumed = false) } ?: return false
                            while (true) {
                                val c = awaitPointerEvent().changes.firstOrNull() ?: break
                                if (c.changedToUp()) break
                            }
                            return hypot(second.position.x - first.x, second.position.y - first.y) <= dragSlopPx * 4
                        }
                        val down = awaitFirstDown(requireUnconsumed = false)

                        // A touch starting right at the top edge is almost always someone pulling
                        // down the Android status bar/notification shade, not tapping the grid —
                        // without this, that swipe both revealed the status bar AND opened the
                        // grid underneath it, so the next tap landed on a tile the user never
                        // meant to press. Leaving the down event unconsumed here lets the system's
                        // own edge-swipe gesture handle it normally.
                        if (down.position.y < topDeadZonePx) return@awaitEachGesture

                        if (!isOpen) {
                            // closed stage: a quick tap reveals the grid; holding past the
                            // long-press threshold opens Settings directly (fired by the
                            // LaunchedEffect above, while still held); swiping straight up opens
                            // search instead — long-press on any non-tile area (open or closed)
                            // always reaches Settings, and swipe-up always reaches search, the
                            // same way regardless of stage.
                            pressActive = true
                            longPressArmed = false
                            activeSlot = null
                            pressStartedOnBackground = true
                            maxUpDist = 0f
                            maxDownDist = 0f
                            val swipeStartPos = down.position
                            var lastPos = down.position
                            var maxMove = 0f
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull() ?: break
                                    lastPos = change.position
                                    maxMove = max(maxMove, hypot(change.position.x - swipeStartPos.x, change.position.y - swipeStartPos.y))
                                    val dyUp = swipeStartPos.y - change.position.y
                                    val dxSide = abs(change.position.x - swipeStartPos.x)
                                    if (dyUp > maxUpDist && dyUp > dxSide) maxUpDist = dyUp
                                    if (-dyUp > maxDownDist && -dyUp > dxSide) maxDownDist = -dyUp
                                    if (change.changedToUp()) break
                                }
                                when {
                                    // Checked before longPressArmed (not just instead of it) — the
                                    // LaunchedEffect above already refrains from firing Settings once
                                    // a clear upward swipe is under way, so falling through to the
                                    // old longPressArmed-blocks-everything behavior here would just
                                    // silently swallow the gesture instead of still recognizing it.
                                    maxUpDist > swipeUpThresholdPx -> onSwipeUpBackground()
                                    maxDownDist > swipeUpThresholdPx -> onSwipeDownBackground()
                                    longPressArmed -> {}
                                    // Only a real tap opens the grid — a sideways swipe (e.g. the system
                                    // back gesture passing over the screen) does nothing.
                                    maxMove <= dragSlopPx ->
                                        if (doubleTapEnabled && isSecondTap(down.position)) onDoubleTapBackground() else onOpen()
                                }
                            } finally {
                                pressActive = false
                            }
                            return@awaitEachGesture
                        }

                        pressActive = true
                        longPressArmed = false
                        longPressSlotFired = false
                        isDragging = false
                        dragSlot = null
                        dragTargetSlot = null
                        dragOffsetPx = Offset.Zero
                        downPos = down.position
                        lastPointerPos = down.position
                        pressMaxMove = 0f
                        maxUpDist = 0f
                        maxSideDist = 0f
                        maxDownDist = 0f
                        activeSlot = hitTile(down.position)
                        pressStartedOnBackground = activeSlot == null
                        slidOffStart = false
                        val downUptime = down.uptimeMillis
                        var lastUptime = down.uptimeMillis

                        // A sheet/popup appearing mid-press (e.g. long-press opening settings)
                        // can cancel this gesture from underneath instead of delivering a normal
                        // "up" — without the finally, pressActive/activeSlot would stay stuck and
                        // every gesture after that one (including the next long-press) would never
                        // fire again until something else happened to force this whole block to
                        // restart.
                        var multiTouch = false
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                // PINCH TO RESIZE owns two-finger gestures: no tap, drag or menu from them.
                                if (event.changes.count { it.pressed } >= 2) { multiTouch = true; pressActive = false; activeSlot = null }
                                if (multiTouch) { if (event.changes.none { it.pressed }) break else continue }
                                val change = event.changes.firstOrNull() ?: break
                                lastPointerPos = change.position
                                lastUptime = change.uptimeMillis
                                pressMaxMove = max(pressMaxMove, hypot(change.position.x - downPos.x, change.position.y - downPos.y))
                                val dyUp = downPos.y - change.position.y
                                val dxSide = abs(change.position.x - downPos.x)
                                if (dyUp > maxUpDist && dyUp > dxSide) maxUpDist = dyUp
                                if (-dyUp > maxDownDist && -dyUp > dxSide) maxDownDist = -dyUp
                                if (dxSide > maxSideDist && dxSide > dyUp) maxSideDist = dxSide
                                // MAGNIFY UNDER FINGER: sliding sideways across tiles is how you pick one, so only a
                                // swipe that began at the left/right screen edge (the system back gesture) counts as a
                                // side swipe then.
                                if (touchMagnifyPercent > 0 && downPos.x > edgeZonePx && downPos.x < size.width - edgeZonePx) maxSideDist = 0f
                                // Recognized as a left/right swipe (Android's own edge-swipe-back
                                // gesture, which still reaches us as normal touch input once system
                                // gesture theft is excluded) — drop whatever tile was under the
                                // finger so it can't end up "pressed" for the rest of the swipe.
                                if (maxSideDist > swipeSideThresholdPx && activeSlot != null && !isDragging) {
                                    activeSlot = null
                                }

                                if (!isDragging) {
                                    val movedPx = hypot(change.position.x - downPos.x, change.position.y - downPos.y)
                                    // Any slot is draggable, empty or occupied — dragging an empty
                                    // one onto an occupied one is just the same swap from the other
                                    // direction, and restricting the source to "occupied only" meant
                                    // a long-press that started a hair off the intended tile (landing
                                    // on its empty neighbor instead) silently refused to drag at all.
                                    // Also gated on maxUpDist/maxSideDist so a long-press that's
                                    // already turned into a clear swipe (armed by an unusually slow
                                    // flick) can't still be picked up as a tile drag once it crosses
                                    // the ordinary drag slop.
                                    if (longPressArmed && !longPressSlotFired && movedPx > dragSlopPx * 0.6f && activeSlot != null && !layoutLocked &&
                                        maxUpDist <= swipeUpThresholdPx && maxSideDist <= swipeSideThresholdPx
                                    ) {
                                        // Held still long enough, then dragged — pick up the tile
                                        // instead of opening the color picker on release.
                                        isDragging = true
                                        dragSlot = activeSlot
                                    } else if (!longPressArmed && !pressStartedOnBackground && maxSideDist <= swipeSideThresholdPx) {
                                        // Only re-hit-tests for a gesture that started ON a tile
                                        // (sliding between adjacent tiles while deciding which one
                                        // to press/drag) — a gesture that started on background,
                                        // like a swipe up to search, never picks up a tile just
                                        // because it happened to pass over one on the way, so
                                        // tiles along a swipe's path don't light up as if pressed.
                                        // Once recognized as a left/right swipe, stop re-hit-testing
                                        // entirely too, or the very next tile under the finger would
                                        // just get re-selected right after the line above clears it.
                                        val hit = hitTile(change.position)
                                        if (hit != activeSlot) { activeSlot = hit; slidOffStart = true }
                                    }
                                }

                                if (isDragging) {
                                    var off = Offset(change.position.x - downPos.x, change.position.y - downPos.y)
                                    // ALIGN ASSIST: pull the dragged tile onto the screen's center
                                    // line, onto the same row/column as another tile, or onto the
                                    // mirror image of another tile — and show the guide it locked to.
                                    val original = if (freePositionMode && freeformAlign) tiles.firstOrNull { it.index == dragSlot } else null
                                    if (original != null) {
                                        val wDp = original.widthDp.value
                                        val hDp = original.heightDp.value
                                        val baseX = original.centerXDp - wDp / 2
                                        val baseY = original.centerYDp - hDp / 2
                                        val snap = snapFreeform(
                                            Offset(baseX + with(density) { off.x.toDp().value }, baseY + with(density) { off.y.toDp().value }),
                                            wDp, hDp, boxWDp, boxHDp,
                                            tiles.filter { it.index != dragSlot && it.apps.isNotEmpty() }.map { Offset(it.centerXDp, it.centerYDp) }
                                        )
                                        off = Offset(
                                            with(density) { (snap.topLeft.x - baseX).dp.toPx() },
                                            with(density) { (snap.topLeft.y - baseY).dp.toPx() }
                                        )
                                        alignGuideX = snap.guideX
                                        alignGuideY = snap.guideY
                                    }
                                    dragOffsetPx = off
                                    // Free-position mode has no discrete drop targets — the tile
                                    // just follows the finger and lands wherever it's released.
                                    dragTargetSlot = when {
                                        freePositionMode -> null
                                        freeTilePlacement -> nearestTile(change.position, tiles + extraCells)
                                        snapMode -> nearestTile(change.position)
                                        else -> hitTile(change.position, includeHidden = true)
                                    }
                                }

                                if (change.changedToUp()) break
                            }
                            if (multiTouch) return@awaitEachGesture

                            if (isDragging) {
                                val from = dragSlot
                                if (from != null && freePositionMode) {
                                    val original = tiles.firstOrNull { it.index == from }
                                    if (original != null) {
                                        val hexWDp = original.widthDp.value
                                        val hexHDp = original.heightDp.value
                                        val deltaXDp = with(density) { dragOffsetPx.x.toDp().value }
                                        val deltaYDp = with(density) { dragOffsetPx.y.toDp().value }
                                        val candidateTopLeft = Offset(
                                            original.centerXDp - hexWDp / 2 + deltaXDp,
                                            original.centerYDp - hexHDp / 2 + deltaYDp
                                        )
                                        val others = tiles.filter { it.index != from && it.apps.isNotEmpty() }
                                            .map { Offset(it.centerXDp - it.widthDp.value / 2, it.centerYDp - it.heightDp.value / 2) }
                                        // ALLOW OVERLAP: land exactly where dropped (only kept on screen);
                                        // otherwise push it clear of the others as before.
                                        val resolved = if (freeformOverlap) Offset(
                                            candidateTopLeft.x.coerceIn(0f, max(0f, boxWDp - hexWDp)),
                                            candidateTopLeft.y.coerceIn(0f, max(0f, boxHDp - hexHDp))
                                        ) else resolveFreePosition(candidateTopLeft, hexWDp, hexHDp, boxWDp, boxHDp, others)
                                        // Stored as the top-left of the tile at its BASE size (that's how it's
                                        // read back) — a resized tile used to jump by half its extra size on drop.
                                        val scale = (tileSizeOverrides[from] ?: 100).coerceIn(50, 200) / 100f
                                        onFreeformPositionChange(from, Offset(resolved.x + (hexWDp - hexWDp / scale) / 2, resolved.y + (hexHDp - hexHDp / scale) / 2))
                                        // Pin every tile that still sits on its grid cell where it is now — otherwise
                                        // it keeps following the grid and slides around (under the placed tiles)
                                        // whenever SIZE, COUNT, SPACING or a margin changes.
                                        tiles.filter { it.index != from && it.apps.isNotEmpty() && freeformPositions[it.index] == null }.forEach { t ->
                                            val ts = (tileSizeOverrides[t.index] ?: 100).coerceIn(50, 200) / 100f
                                            onFreeformPositionChange(t.index, Offset(t.centerXDp - t.widthDp.value / ts / 2, t.centerYDp - t.heightDp.value / ts / 2))
                                        }
                                    }
                                } else {
                                    val to = dragTargetSlot
                                    if (from != null && to != null && from != to) onReorderSlots(from, to)
                                }
                            } else if (longPressArmed && !longPressSlotFired) {
                                // Background long-press, and most tile long-presses, already fired
                                // immediately from the LaunchedEffect above once armed (plus its
                                // grace window) — this only catches a tile press released before
                                // that window elapsed, so the color menu still opens rather than
                                // being lost entirely.
                                val slot = activeSlot
                                if (slot != null) {
                                    val slotApps = tiles.firstOrNull { it.index == slot }?.apps.orEmpty()
                                    if (slotApps.isNotEmpty()) onLongPressSlot(slotApps, slot, lastPointerPos)
                                }
                            } else if (!isDragging && !longPressArmed) {
                                val slot = activeSlot
                                val slotApps = tiles.firstOrNull { it.index == slot }?.apps.orEmpty()
                                when {
                                    // MAGNIFY UNDER FINGER: a slow slide that ends on a tile picks that tile — only a quick
                                    // flick still counts as swipe up / down.
                                    touchMagnifyPercent > 0 && slotApps.isNotEmpty() && lastUptime - downUptime > MAGNIFY_SLIDE_MS &&
                                        (maxUpDist > swipeUpThresholdPx || maxDownDist > swipeUpThresholdPx) ->
                                        if (slotApps.size == 1) onLaunch(slotApps[0]) else onOpenFolder(slot!!, slotApps)
                                    // ... and a slow slide over the tiles that ends off them is simply cancelled.
                                    touchMagnifyPercent > 0 && !pressStartedOnBackground && slotApps.isEmpty() && lastUptime - downUptime > MAGNIFY_SLIDE_MS -> {}
                                    // A genuine swipe-up always reaches search, even if the finger
                                    // happened to land on a tile first — otherwise an accidental
                                    // tile hit while swiping up opens that tile's own app-search
                                    // (to add an app to it), launches the app in it, or just gets
                                    // silently absorbed by an invisible hidden-empty tile, instead
                                    // of reaching the intended global search. Peak travel during
                                    // the gesture, not just the final release point, since easing
                                    // back down a little right before lifting the finger is a
                                    // completely normal way to end a swipe.
                                    maxUpDist > swipeUpThresholdPx -> onSwipeUpBackground()
                                    maxDownDist > swipeUpThresholdPx -> onSwipeDownBackground()
                                    slotApps.size == 1 -> onLaunch(slotApps[0])
                                    slotApps.size > 1 -> onOpenFolder(slot!!, slotApps)
                                    slot != null -> onTapEmptySlot(slot)
                                    // A plain tap on empty background (no tile here at all, not
                                    // even a hidden one) while the grid is already open used to
                                    // just collapse it back to STANDBY — now it reaches search the
                                    // same way swiping up does, giving a second, simpler gesture
                                    // for the same destination. The grid can still be collapsed via
                                    // the system back gesture (see BackHandler in LauncherScreen).
                                    // Only a real tap — a sideways swipe across the background (the system
                                    // back gesture, a mis-aimed drag) must not pop search open.
                                    hypot(lastPointerPos.x - downPos.x, lastPointerPos.y - downPos.y) <= dragSlopPx && maxSideDist <= swipeSideThresholdPx ->
                                        if (doubleTapEnabled && isSecondTap(down.position)) onDoubleTapBackground() else onSwipeUpBackground()
                                }
                            }
                        } finally {
                            pressActive = false
                            activeSlot = null
                            isDragging = false
                            dragSlot = null
                            dragTargetSlot = null
                            dragOffsetPx = Offset.Zero
                            alignGuideX = null
                            alignGuideY = null
                        }
                    }
                }
        ) {
            // ALIGN ASSIST guides — only while a free-position drag is locked onto something.
            if (isDragging && (alignGuideX != null || alignGuideY != null)) {
                androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                    val guide = LaunColors.fg.copy(alpha = 0.35f)
                    val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 6.dp.toPx()))
                    alignGuideX?.let { x ->
                        drawLine(guide, Offset(x.dp.toPx(), 0f), Offset(x.dp.toPx(), size.height), strokeWidth = 1.dp.toPx(), pathEffect = dash)
                    }
                    alignGuideY?.let { y ->
                        drawLine(guide, Offset(0f, y.dp.toPx()), Offset(size.width, y.dp.toPx()), strokeWidth = 1.dp.toPx(), pathEffect = dash)
                    }
                }
            }
            tiles.forEach { tile ->
                val beingDragged = isDragging && tile.index == dragSlot
                // An idle empty slot stays undrawn (still tappable — see onTapEmptySlot below,
                // hit-testing works off geometry, not what's rendered) — except the one currently
                // under the finger (pressed or dragged), the one a drag is currently hovering as
                // its drop target, or right after a layout change, all of which need it visible
                // for feedback (see revealHiddenEmpty above).
                if (hideEmptyTiles && !revealHiddenEmpty && tile.apps.isEmpty() &&
                    tile.index != activeSlot && tile.index != dragTargetSlot && !beingDragged
                ) {
                    return@forEach
                }
                // Keyed by slot, not by position in this loop: with hidden empty tiles, a skipped
                // tile shifted every later tile's composition slot, so their remembered animation
                // state was thrown away and they visibly re-played their reveal on every press.
                key(tile.index) {
                val magnified = touchMagnifyPercent > 0 && pressActive && !isDragging && tile.index == activeSlot && tile.apps.isNotEmpty()
                HexTile(
                    tile = tile,
                    isOpen = isOpen,
                    isActive = tile.index == activeSlot || (isDragging && tile.index == dragTargetSlot),
                    isDragging = beingDragged,
                    folderName = folderNames[tile.index],
                    hasBadge = tile.apps.any { it.packageName in badgedKeys },
                    effect = tile.apps.firstOrNull()?.let { tileEffects[it.packageName]?.first } ?: 0,
                    effectColor = tile.apps.firstOrNull()?.let { tileEffects[it.packageName]?.second }?.let { runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(it)) }.getOrNull() },
                    colorHex = tile.apps.firstOrNull()?.let { tileColors[it.packageName] },
                    showIcon = showIcons,
                    iconSizePercent = iconSizePercent,
                    showTileCode = showTileCodes,
                    labelScale = labelSizePercent / 100f,
                    magnified = magnified,
                    magnifyPercent = touchMagnifyPercent,
                    magnifyEffect = magnifyEffect,
                    revealAnimation = revealAnimation,
                    animationSpeed = animationSpeed,
                    modifier = Modifier
                        .offset(tile.centerXDp.dp - tile.widthDp / 2, tile.centerYDp.dp - tile.heightDp / 2)
                        // Enlarged tiles (per-tile SIZE) draw over their neighbors, not under them.
                        .zIndex(tile.widthDp.value / 1000f + if (tile.apps.isNotEmpty()) 0.5f else 0f)
                        .let {
                            if (beingDragged) {
                                it.offset { IntOffset(dragOffsetPx.x.roundToInt(), dragOffsetPx.y.roundToInt()) }
                                    .zIndex(10f)
                            } else it
                        }
                        .let { if (magnified) it.zIndex(9f) else it }
                        // PINCH TO RESIZE preview: scale around the pinch center on the GPU only.
                        .graphicsLayer {
                            val s = pinchScale.floatValue
                            if (s != 1f) {
                                val c = pinchCenter.value
                                val tx = tile.centerXDp * density.density
                                val ty = tile.centerYDp * density.density
                                scaleX = s; scaleY = s
                                translationX = (tx - c.x) * (s - 1f)
                                translationY = (ty - c.y) * (s - 1f)
                            }
                        }
                )
                }
            }

            // MAGNIFY UNDER FINGER · CALLOUT: the name floats above the finger, so it stays readable
            // even while the finger covers the tile itself.
            if (touchMagnifyPercent > 0 && magnifyEffect == MAG_CALLOUT && pressActive && !isDragging) {
                tiles.firstOrNull { it.index == activeSlot && it.apps.isNotEmpty() }?.let { t ->
                    val name = if (t.apps.size > 1) folderNames[t.index] ?: t.apps.first().label else t.apps.first().label
                    val accent = tileColors[t.apps.first().packageName]?.let { runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: LaunColors.fg
                    val top = (t.centerYDp - t.heightDp.value * (0.5f + touchMagnifyPercent / 200f) - 52f).coerceAtLeast(4f)
                    val left = (t.centerXDp - 100f).coerceIn(4f, max(4f, boxWDp - 204f))
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.zIndex(11f).offset(left.dp, top.dp).width(200.dp),
                        contentAlignment = androidx.compose.ui.Alignment.Center
                    ) {
                        androidx.compose.material3.Text(
                            text = name.uppercase(),
                            color = LaunColors.fg,
                            fontFamily = com.eversorhn.laun.ui.theme.MonoFontFamily,
                            fontSize = 13.sp,
                            letterSpacing = 1.sp,
                            maxLines = 2,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier
                                .background(LaunColors.bg2.copy(alpha = 0.94f))
                                .border(1.dp, accent)
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Genuinely empty landing spots beyond COUNT — only shown while actually dragging in
            // free tile placement mode, so the rest of the time the screen looks exactly like a
            // normal grid. Faint on purpose: they're a drop target, not a real tile. Free position
            // mode overrides free tile placement entirely (see dragTargetSlot's own when-branch
            // order above) — without the same precedence here, these markers would still show up
            // during a free-position drag even though nothing can actually snap to them.
            if (isDragging && freeTilePlacement && !freePositionMode) {
                extraCells.forEach { cell ->
                    HexTile(
                        tile = cell,
                        isOpen = isOpen,
                        isActive = cell.index == dragTargetSlot,
                        colorHex = null,
                        showIcon = false,
                        revealAnimation = -1,
                        animationSpeed = animationSpeed,
                        modifier = Modifier
                            .offset(cell.centerXDp.dp - cell.widthDp / 2, cell.centerYDp.dp - cell.heightDp / 2)
                            .alpha(0.35f)
                    )
                }
            }
        }
    }
}

/** [indices] (slot indices) in reading order — top row first, left to right — so things filled in
 *  that order (AUTO-FILL) read naturally instead of spiraling out from the center. */
internal fun slotReadingOrder(indices: List<Int>): List<Int> =
    indices.sortedWith(compareBy<Int>({ (LATTICE_Y[it] * 1000).roundToInt() }, { LATTICE_X[it] }))
