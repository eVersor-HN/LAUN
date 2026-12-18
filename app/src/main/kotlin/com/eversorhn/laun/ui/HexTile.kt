package com.eversorhn.laun.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.material3.Text
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.HeadFontFamily
import com.eversorhn.laun.ui.theme.MonoFontFamily
import com.eversorhn.laun.ui.theme.cappedSp
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.random.Random

private fun lighten(color: Color, amount: Float): Color = Color(
    red = color.red + (1f - color.red) * amount,
    green = color.green + (1f - color.green) * amount,
    blue = color.blue + (1f - color.blue) * amount
)

private fun lerp(from: Float, to: Float, t: Float): Float = from + (to - from) * t

/** Stable per-app id derived from the package name — reads like a system tag, not a list index. */
private fun hexTag(packageName: String): String =
    "0x" + (packageName.hashCode() and 0xFFFF).toString(16).uppercase().padStart(4, '0')

/** REVEAL_ANIMATIONS indices, kept in sync with [com.eversorhn.laun.data.REVEAL_ANIMATIONS]. */
private const val ANIM_VOLTAGE_SURGE = 0
private const val ANIM_SIGNAL_LOCK_ON = 1
private const val ANIM_DATA_PACKET_PING = 2
private const val ANIM_SERVO_LOCK_ROTATE = 3
private const val ANIM_QUANTUM_FLICKER = 4
private const val ANIM_HOLO_SCANLINE = 5
private const val ANIM_IRIS_APERTURE = 6
private const val ANIM_WIREFRAME_BUILD = 7
private const val ANIM_PIXEL_DECODE = 8
private const val ANIM_GLITCH_SLICE = 9
private const val ANIM_SHUTTER_BLINDS = 10
private const val ANIM_HEX_PULSE = 11
private const val ANIM_GYRO_SPIN = 12
private const val ANIM_DEPLOY_DROP = 13
private const val ANIM_RADAR_WIPE = 14

/**
 * Compose scales every tween by the system's "Animator duration scale" (Developer options) — at
 * 0 (a common "make the phone snappy" tweak) each reveal completes on its first frame, so only the
 * per-tile stagger (a plain delay, which isn't scaled) survived: tiles just popped in one after
 * another with no motion at all, regardless of ANIMATION SPEED. Confirmed on-device via logging.
 * The reveal is Launcher's own signature, and Launcher already has its own speed control (including
 * INSTANT), so the reveal animates under a fixed scale of 1 and ANIMATION SPEED alone decides.
 */
private val UnscaledMotion = object : MotionDurationScale {
    override val scaleFactor: Float get() = 1f
}

/** The tile's rendered footprint inside its layout box — same 0.9 as HexGrid's hit-testing. */
private const val RENDER_SCALE = 0.9f

/** Reveals implemented in the draw phase (clipping/overlays around the tile's own content) rather
 *  than purely as a graphicsLayer transform — these get a [Modifier.drawWithContent] on the tile. */
private val DRAW_PHASE_REVEALS = setOf(
    ANIM_HOLO_SCANLINE, ANIM_IRIS_APERTURE, ANIM_WIREFRAME_BUILD, ANIM_PIXEL_DECODE,
    ANIM_GLITCH_SLICE, ANIM_SHUTTER_BLINDS, ANIM_HEX_PULSE, ANIM_RADAR_WIPE
)

/** Pointy-top hexagon, matching demo.html's clip-path: polygon(50% 0%,100% 25%,100% 75%,50% 100%,0% 75%,0% 25%). */
internal val HexShape = GenericShape { size, _ ->
    moveTo(size.width * 0.5f, 0f)
    lineTo(size.width, size.height * 0.25f)
    lineTo(size.width, size.height * 0.75f)
    lineTo(size.width * 0.5f, size.height)
    lineTo(0f, size.height * 0.75f)
    lineTo(0f, size.height * 0.25f)
    close()
}

// The functions below are read from inside Modifier.graphicsLayer { ... } / drawWithContent { ... }
// lambdas instead of the composable body. Those reads happen at layout/draw time and don't
// invalidate composition, so with up to 91 tiles animating at once, per-frame updates no longer
// force 91 recompositions — only the cheap draw-phase transform re-runs. Reading progress.value
// directly in the function body (the previous approach) was the actual jank source, not the
// animation math itself.

/** Quantum Flicker's alpha keyframes (time -> alpha). Top-level so the per-frame graphicsLayer
 *  lambda below reads a shared constant instead of allocating this list on every frame of every
 *  animating tile (up to 91 at once). */
private val QUANTUM_FLICKER_STOPS = listOf(
    0f to 0f, 0.12f to .8f, 0.20f to 0f, 0.34f to .6f, 0.42f to .1f,
    0.58f to 1f, 0.66f to .3f, 0.80f to 1f, 1f to 1f
)

/** Open-easing per reveal animation — allocated once, not per HexTile recomposition. Quantum
 *  Flicker / the draw-phase reveals need raw linear time to key their keyframes off; the others
 *  use an eased "openness" curve directly. */
private val EASING_SIGNAL_LOCK_ON = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val EASING_DATA_PACKET_PING = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)
private val EASING_SERVO_LOCK_ROTATE = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.15f)
private val EASING_VOLTAGE_SURGE = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val EASING_SMOOTH = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
private val EASING_CLOSE = CubicBezierEasing(0.7f, 0f, 0.84f, 0f)

private fun mainAlpha(revealAnimation: Int, isOpen: Boolean, t: Float): Float {
    if (!isOpen) return t
    return when (revealAnimation) {
        ANIM_SIGNAL_LOCK_ON -> if (t < 0.55f) 0f else 1f
        ANIM_QUANTUM_FLICKER -> {
            var alpha = 0f
            for ((time, a) in QUANTUM_FLICKER_STOPS) {
                if (time <= t) alpha = a else break
            }
            alpha
        }
        // Revealed by clipping in the draw phase, so the layer itself is fully opaque throughout.
        ANIM_HOLO_SCANLINE, ANIM_IRIS_APERTURE, ANIM_PIXEL_DECODE, ANIM_SHUTTER_BLINDS, ANIM_RADAR_WIPE -> 1f
        // Outline draws first, the face fades in underneath it during the second half.
        ANIM_WIREFRAME_BUILD -> ((t - 0.4f) / 0.5f).coerceIn(0f, 1f)
        // Slices are visible almost immediately; what animates is their misalignment settling.
        ANIM_GLITCH_SLICE -> (t * 3f).coerceIn(0f, 1f)
        else -> t
    }
}

private fun mainScale(revealAnimation: Int, isOpen: Boolean, t: Float, rawProgress: Float): Float {
    if (!isOpen) return t * RENDER_SCALE
    return when (revealAnimation) {
        ANIM_SIGNAL_LOCK_ON, ANIM_QUANTUM_FLICKER,
        ANIM_HOLO_SCANLINE, ANIM_IRIS_APERTURE, ANIM_WIREFRAME_BUILD,
        ANIM_PIXEL_DECODE, ANIM_GLITCH_SLICE, ANIM_SHUTTER_BLINDS, ANIM_RADAR_WIPE -> RENDER_SCALE
        // Comes in oversized and "lands" — the overshooting easing dips it briefly below rest size
        // right at touchdown, which reads as the impact.
        ANIM_DEPLOY_DROP -> lerp(1.3f, RENDER_SCALE, rawProgress.coerceAtMost(1.15f))
        else -> t * RENDER_SCALE
    }
}

private fun mainRotation(revealAnimation: Int, isOpen: Boolean, rawProgress: Float): Float {
    if (!isOpen) return 0f
    return when (revealAnimation) {
        // Uses the raw (uncoerced) eased value so the overshoot in openEasing carries the rotation
        // slightly past 0deg before it settles — the "mechanical snap" wobble.
        ANIM_SERVO_LOCK_ROTATE -> lerp(160f, 0f, rawProgress.coerceAtMost(1.2f))
        // A full turn while growing in — the servo's bigger sibling.
        ANIM_GYRO_SPIN -> lerp(360f, 0f, rawProgress.coerceAtMost(1.15f))
        else -> 0f
    }
}

private fun mainTranslationY(revealAnimation: Int, isOpen: Boolean, rawProgress: Float, heightPx: Float): Float {
    if (!isOpen || revealAnimation != ANIM_DEPLOY_DROP) return 0f
    // Drops in from above; the overshoot past 1 pushes it a hair below rest before it settles.
    return lerp(-heightPx * 0.7f, 0f, rawProgress.coerceAtMost(1.15f))
}

private fun voltageFlashAlpha(isOpen: Boolean, t: Float): Float {
    if (!isOpen) return 0f
    val p1 = exp(-((t - 0.08f) * 22f).let { it * it })
    val p2 = exp(-((t - 0.40f) * 10f).let { it * it }) * 0.7f
    return (p1 + p2).coerceIn(0f, 1f) * 0.85f
}

private fun reticleAlpha(isOpen: Boolean, t: Float): Float {
    if (!isOpen) return 0f
    return when {
        t < 0.5f -> lerp(0f, 1f, t / 0.5f)
        t < 0.8f -> 1f
        else -> lerp(1f, 0f, (t - 0.8f) / 0.2f)
    }
}

private fun reticleScale(t: Float): Float = when {
    t < 0.5f -> lerp(2.4f, 1.05f, t / 0.5f)
    t < 0.65f -> lerp(1.05f, 1f, (t - 0.5f) / 0.15f)
    else -> lerp(1f, 0.96f, (t - 0.65f) / 0.35f)
}

private fun reticleRotation(t: Float): Float = when {
    t < 0.5f -> lerp(0f, 45f, t / 0.5f)
    t < 0.65f -> lerp(45f, 90f, (t - 0.5f) / 0.15f)
    else -> 90f
}

private fun pingProgress(t: Float): Float = (t / 0.5f).coerceIn(0f, 1f)

private fun pingAlpha(isOpen: Boolean, t: Float): Float =
    if (isOpen) (1f - pingProgress(t)) * 0.9f else 0f

private fun pingScale(t: Float): Float = lerp(0.15f, 1.4f, pingProgress(t))

/** Writes the tile's pointy-top hexagon outline at [scale] around the box center into [path]. */
private fun buildHexPath(path: Path, w: Float, h: Float, scale: Float) {
    path.reset()
    val cx = w / 2f
    val cy = h / 2f
    val hw = cx * scale
    val hh = cy * scale
    path.moveTo(cx, cy - hh)
    path.lineTo(cx + hw, cy - hh / 2f)
    path.lineTo(cx + hw, cy + hh / 2f)
    path.lineTo(cx, cy + hh)
    path.lineTo(cx - hw, cy + hh / 2f)
    path.lineTo(cx - hw, cy - hh / 2f)
    path.close()
}

/** Deterministic 0..1 noise for a grid cell / band of one tile — stable across frames (so a
 *  pixel-decode cell resolves once, not flickering), different per tile (so neighbors don't decode
 *  in lockstep). Plain integer hash, no allocation. */
private fun cellNoise(i: Int, j: Int, seed: Int): Float {
    var x = (i * 73856093) xor (j * 19349663) xor (seed * 83492791)
    x = x xor (x ushr 13)
    x *= -0x7a143595 // 0x85ebca6b
    x = x xor (x ushr 16)
    return (x and 0xFFFF) / 65535f
}

/** Per-tile scratch geometry for the draw-phase reveals — rebuilt only when the tile's pixel size
 *  changes, never per frame. */
private class RevealDrawCache {
    private var w = -1f
    private var h = -1f
    val hex = Path()
    val scratch = Path()
    val measure = PathMeasure()
    var hexLength = 0f
    lateinit var stroke: Stroke
    lateinit var strokeThin: Stroke

    fun ensure(size: Size, density: Float) {
        if (size.width == w && size.height == h) return
        w = size.width
        h = size.height
        buildHexPath(hex, w, h, RENDER_SCALE)
        measure.setPath(hex, forceClosed = true)
        hexLength = measure.length
        stroke = Stroke(width = 1.5f * density)
        strokeThin = Stroke(width = 1f * density)
    }
}

/**
 * The draw-phase reveals. [drawContent] is the fully-composed tile (ring, face, label/icon, the
 * graphicsLayer transform already applied) — each branch decides how much of it is visible at
 * [t] and what to draw on top. Nothing here touches composition: `progress` is read inside the
 * draw lambda that calls this, same as the graphicsLayer reveals.
 */
private fun ContentDrawScope.drawReveal(kind: Int, t: Float, cache: RevealDrawCache, seed: Int) {
    cache.ensure(size, density)
    val w = size.width
    val h = size.height
    val cx = w / 2f
    val cy = h / 2f
    val hw = cx * RENDER_SCALE
    val hh = cy * RENDER_SCALE
    val left = cx - hw
    val right = cx + hw
    val top = cy - hh
    val bottom = cy + hh
    val fg = LaunColors.fg
    // Every bright edge/line fades out over the last stretch, so nothing pops when the reveal
    // ends and this whole function stops being called.
    val endFade = 1f - ((t - 0.85f) / 0.15f).coerceIn(0f, 1f)

    when (kind) {
        ANIM_HOLO_SCANLINE -> {
            // BLOOM (replaced HOLO SCANLINE): the tile flashes in as pure light that cools down into
            // its face, while a soft halo settles from slightly outside onto the edge.
            this@drawReveal.drawContent()
            val flash = (1f - t).let { it * it }
            clipPath(cache.hex) { drawRect(fg.copy(alpha = 0.85f * flash)) }
            val settle = 1f + 0.25f * (1f - t)
            for (k in 0..2) {
                buildHexPath(cache.scratch, size.width, size.height, RENDER_SCALE * (settle + k * 0.04f))
                drawPath(cache.scratch, fg.copy(alpha = (0.5f / (k + 1)) * endFade), style = Stroke(width = (1.5f + k * 2.5f) * density))
            }
        }
        ANIM_IRIS_APERTURE -> {
            // A hex-shaped iris opening from the center — content is visible only inside the
            // aperture, whose bright rim fades as it reaches the tile's own edge.
            val s = lerp(0.05f, RENDER_SCALE, t)
            buildHexPath(cache.scratch, w, h, s)
            clipPath(cache.scratch) { this@drawReveal.drawContent() }
            drawPath(cache.scratch, fg.copy(alpha = 0.9f * (1f - t)), style = cache.stroke)
        }
        ANIM_WIREFRAME_BUILD -> {
            // The outline is traced first (a bright cursor running the hex's perimeter), then the
            // face fades in beneath it (see mainAlpha) and the wire fades away.
            drawContent()
            val outlineT = (t / 0.55f).coerceIn(0f, 1f)
            cache.scratch.reset()
            cache.measure.getSegment(0f, cache.hexLength * outlineT, cache.scratch, startWithMoveTo = true)
            val wireFade = 1f - ((t - 0.7f) / 0.3f).coerceIn(0f, 1f)
            drawPath(cache.scratch, fg.copy(alpha = wireFade), style = cache.stroke)
            if (outlineT < 1f) {
                val head = cache.measure.getPosition(cache.hexLength * outlineT)
                drawCircle(fg, radius = 2.5f * density, center = head)
            }
        }
        ANIM_PIXEL_DECODE -> {
            // Content is there from the start, masked by a grid of black cells that each resolve
            // at their own (stable, per-tile) threshold — the ones resolving right now flash
            // bright, so the decode reads as a front sweeping through noise rather than a fade.
            drawContent()
            val cols = 7
            val cell = (right - left) / cols
            val rows = ceil((bottom - top) / cell).toInt()
            clipPath(cache.hex) {
                for (i in 0 until cols) for (j in 0 until rows) {
                    val n = cellNoise(i, j, seed)
                    val x = left + i * cell
                    val y = top + j * cell
                    when {
                        n > t -> drawRect(LaunColors.bg, Offset(x, y), Size(cell + 0.5f, cell + 0.5f))
                        n > t - 0.06f -> drawRect(
                            fg.copy(alpha = ((n - (t - 0.06f)) / 0.06f) * 0.6f),
                            Offset(x, y), Size(cell + 0.5f, cell + 0.5f)
                        )
                    }
                }
            }
        }
        ANIM_GLITCH_SLICE -> {
            // Horizontal slices of the tile land misaligned and snap into place — displacement
            // decays quadratically, each band jumps direction at its own step rate so the motion
            // is jittery-digital, not a smooth slide. Deterministic per tile, no randomness per frame.
            val bands = 5
            val bh = (bottom - top) / bands
            val decay = (1f - t) * (1f - t)
            val amp = hw * 0.7f * decay
            for (b in 0 until bands) {
                val step = (t * (9 + b * 2)).toInt()
                val dir = if (cellNoise(b, step, seed) > 0.5f) 1f else -1f
                val dx = amp * dir * (0.35f + 0.65f * cellNoise(b, 991, seed))
                translate(left = dx) {
                    clipRect(top = top + b * bh, bottom = top + (b + 1) * bh + 0.5f) { this@drawReveal.drawContent() }
                }
            }
        }
        ANIM_SHUTTER_BLINDS -> {
            // Four vertical louvres, each wiping open left-to-right in a staggered cascade with a
            // bright edge on its leading front.
            val strips = 4
            val sw = (right - left) / strips
            for (k in 0 until strips) {
                val f = ((t - k * 0.12f) / 0.55f).coerceIn(0f, 1f)
                if (f <= 0f) continue
                val x0 = left + k * sw
                clipRect(left = x0, right = x0 + sw * f + 0.5f) { this@drawReveal.drawContent() }
                if (f < 1f) {
                    clipPath(cache.hex) {
                        drawRect(fg.copy(alpha = 0.9f * endFade), Offset(x0 + sw * f - 1f * density, top), Size(2f * density, bottom - top))
                    }
                }
            }
        }
        ANIM_HEX_PULSE -> {
            // DATA PACKET PING's hexagonal sibling: two concentric hex rings expand outward from
            // the tile's center and dissolve — reads as the tile broadcasting its arrival.
            drawContent()
            for (k in 0..1) {
                val p = ((t - k * 0.18f) / 0.6f).coerceIn(0f, 1f)
                if (p <= 0f || p >= 1f) continue
                buildHexPath(cache.scratch, w, h, lerp(0.25f, 1.7f, p))
                drawPath(cache.scratch, fg.copy(alpha = (1f - p) * 0.85f), style = if (k == 0) cache.stroke else cache.strokeThin)
            }
        }
        ANIM_RADAR_WIPE -> {
            // A radar sweep: the tile appears behind a clockwise beam turning once from 12 o'clock
            // around its center, with a bright leading edge and a short fading afterglow.
            val sweep = 360f * t
            val r = maxOf(w, h)
            val oval = androidx.compose.ui.geometry.Rect(cx - r, cy - r, cx + r, cy + r)
            cache.scratch.reset()
            cache.scratch.moveTo(cx, cy)
            cache.scratch.arcTo(oval, -90f, sweep, forceMoveTo = false)
            cache.scratch.close()
            clipPath(cache.scratch) { this@drawReveal.drawContent() }
            val a = Math.toRadians((sweep - 90f).toDouble())
            val edge = Offset(cx + r * kotlin.math.cos(a).toFloat(), cy + r * kotlin.math.sin(a).toFloat())
            clipPath(cache.hex) {
                for (k in 1..3) {
                    val ak = Math.toRadians((sweep - 90f - k * 7f).toDouble())
                    drawLine(fg.copy(alpha = 0.22f / k * endFade), Offset(cx, cy),
                        Offset(cx + r * kotlin.math.cos(ak).toFloat(), cy + r * kotlin.math.sin(ak).toFloat()), strokeWidth = 2f * density)
                }
                drawLine(fg.copy(alpha = 0.95f * endFade), Offset(cx, cy), edge, strokeWidth = 1.5f * density)
            }
        }
        else -> drawContent()
    }
}

@Composable
internal fun HexTile(
    tile: TileLayout,
    isOpen: Boolean,
    isActive: Boolean,
    isDragging: Boolean = false,
    folderName: String? = null,
    /** The app has notifications (NOTIFICATION DOTS). */
    hasBadge: Boolean = false,
    /** Index into TILE_EFFECTS (0 = none) and its color (null = tile color). */
    effect: Int = 0,
    effectColor: Color? = null,
    colorHex: String?,
    showIcon: Boolean,
    iconSizePercent: Int = 55,
    /** TILE CODES: the small 0x tag above the name. */
    showTileCode: Boolean = true,
    /** TEXT SIZE: multiplier on the label size (auto-fit still shrinks it so it always fits). */
    labelScale: Float = 1f,
    /** MAGNIFY UNDER FINGER: this tile is the one under the sliding finger. */
    magnified: Boolean = false,
    magnifyPercent: Int = 0,
    /** Index into MAGNIFY_EFFECTS. */
    magnifyEffect: Int = 1,
    revealAnimation: Int,
    animationSpeed: Int,
    modifier: Modifier = Modifier
) {
    val progress = remember(tile.index) { Animatable(0f) }
    // 0 = instant (no animation), 100 = near-standstill slow motion.
    val speedMultiplier = (animationSpeed.coerceIn(0, 100) / 100f) * 6f
    // Re-rolled fresh on every open (not memoized to the layout), same as the demo re-randomizing
    // on every layoutHexes() call — without it every reopen would play the exact same motion.
    // The jitter is what keeps neighboring tiles from popping in at the exact same instant.
    val flourish = remember(tile.index, isOpen) {
        Random.nextInt(-50, 51) to Random.nextInt(480, 681)
    }
    val openEasing = when (revealAnimation) {
        ANIM_SIGNAL_LOCK_ON, ANIM_GLITCH_SLICE -> EASING_SIGNAL_LOCK_ON
        ANIM_DATA_PACKET_PING, ANIM_HEX_PULSE, ANIM_DEPLOY_DROP -> EASING_DATA_PACKET_PING
        ANIM_SERVO_LOCK_ROTATE, ANIM_GYRO_SPIN -> EASING_SERVO_LOCK_ROTATE
        // Keyframe-driven reveals want an unwarped 0..1 so their own curves stay as authored.
        ANIM_QUANTUM_FLICKER, ANIM_WIREFRAME_BUILD, ANIM_PIXEL_DECODE, ANIM_SHUTTER_BLINDS -> LinearEasing
        ANIM_HOLO_SCANLINE, ANIM_IRIS_APERTURE, ANIM_RADAR_WIPE -> EASING_SMOOTH
        else -> EASING_VOLTAGE_SURGE
    }
    // Whether the previous run of the effect below was an "open" — plain holder, not state, so
    // writing it never invalidates anything.
    val wasOpen = remember { booleanArrayOf(false) }
    LaunchedEffect(isOpen, tile.delayMs, flourish, speedMultiplier, revealAnimation) {
        if (revealAnimation < 0) {
            // NONE — tiles just snap to their final state, no stagger, no tween.
            progress.snapTo(if (isOpen) 1f else 0f)
            wasOpen[0] = isOpen
            return@LaunchedEffect
        }
        if (isOpen) {
            // A fresh open always plays from the start. Without this, an open that interrupts a
            // close (the picker preview's replay flips closed→open within 40ms; a quick re-tap
            // on the home screen does the same) resumed from wherever the close had gotten to —
            // ~0.99 for the preview — so the "replay" showed nothing at all.
            if (!wasOpen[0]) progress.snapTo(0f)
            wasOpen[0] = true
            delay(((tile.delayMs + flourish.first).coerceAtLeast(0) * speedMultiplier).toLong())
            withContext(UnscaledMotion) {
                progress.animateTo(1f, tween((flourish.second * speedMultiplier).toInt(), easing = openEasing))
            }
        } else {
            wasOpen[0] = false
            delay((tile.delayMs / 2 * speedMultiplier).toLong())
            withContext(UnscaledMotion) {
                progress.animateTo(0f, tween((260 * speedMultiplier).toInt(), easing = EASING_CLOSE))
            }
        }
    }

    val tileColor = remember(colorHex) {
        colorHex?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
    }

    // Pressing a colored tile brightens its own color rather than replacing it with plain white —
    // it should still read as "that" tile while held, not flash into a different, unrelated color.
    val ringColor = when {
        isActive && tileColor != null -> lighten(tileColor, 0.45f)
        isActive -> LaunColors.accent
        tileColor != null -> tileColor
        else -> LaunColors.border
    }
    val faceColor = when {
        isActive && tileColor != null -> Color(
            red = (tileColor.red * 0.35f + LaunColors.bg2.red * 0.65f),
            green = (tileColor.green * 0.35f + LaunColors.bg2.green * 0.65f),
            blue = (tileColor.blue * 0.35f + LaunColors.bg2.blue * 0.65f)
        )
        isActive -> Color(0xFF161616)
        tileColor != null -> Color(
            red = (tileColor.red * 0.2f + LaunColors.bg2.red * 0.8f),
            green = (tileColor.green * 0.2f + LaunColors.bg2.green * 0.8f),
            blue = (tileColor.blue * 0.2f + LaunColors.bg2.blue * 0.8f)
        )
        else -> LaunColors.bg2
    }

    // Draw-phase reveals wrap the OUTER box (not the graphicsLayer one), so their clipping and
    // overlays sit on top of the already-transformed tile and aren't themselves faded/scaled by
    // the layer — a wireframe outline must stay crisp while the face underneath fades in.
    val drawCache = remember { RevealDrawCache() }
    // TILE EFFECT (per app, tile menu → EFFECT): an idle animation drawn over the tile while the
    // grid is open. The clock only exists for tiles that have an effect and only while open, so
    // effect-free tiles cost nothing.
    // Driven straight off the frame clock, not rememberInfiniteTransition: with Android's
    // animation scales at 0 (developer options / "remove animations") an infinite transition
    // freezes on its first frame, so every effect showed only a static glow. The user picked the
    // effect explicitly, so it runs regardless — same as the animated wallpapers.
    val effectModifier = if (effect > 0 && isOpen) {
        val phase = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
        LaunchedEffect(Unit) {
            val start = androidx.compose.runtime.withFrameMillis { it }
            while (true) {
                androidx.compose.runtime.withFrameMillis { now -> phase.floatValue = ((now - start) % 4800L) / 4800f }
            }
        }
        val effectCache = remember { RevealDrawCache() }
        val color = effectColor ?: tileColor ?: LaunColors.fg
        Modifier.drawWithContent {
            drawContent()
            drawTileEffect(effect, phase.floatValue, color, progress.value.coerceIn(0f, 1f), effectCache, tile.index)
        }
    } else Modifier
    val revealDrawModifier = if (revealAnimation in DRAW_PHASE_REVEALS) {
        Modifier.drawWithContent {
            val t = progress.value.coerceIn(0f, 1f)
            // Closing (or already fully open) falls back to the plain layer fade — these reveals
            // are one-way "materialize" effects, and at t == 1 there's nothing left to mask.
            if (!isOpen || t >= 1f) drawContent() else drawReveal(revealAnimation, t, drawCache, tile.index)
        }
    } else Modifier

    // MAGNIFY UNDER FINGER — ramped off the frame clock (like the tile effects) so it also
    // animates with system animations switched off; INSTANT skips the ramp entirely.
    val magT = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    val magPhase = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(magnified, magnifyEffect) {
        val target = if (magnified) 1f else 0f
        if (magnifyEffect == MAG_INSTANT) { magT.floatValue = target } else {
            var last = androidx.compose.runtime.withFrameMillis { it }
            while (magT.floatValue != target) {
                androidx.compose.runtime.withFrameMillis { now ->
                    val step = (now - last) / (if (magnifyEffect == MAG_SPRING) 220f else 130f)
                    last = now
                    magT.floatValue = if (target > magT.floatValue) minOf(1f, magT.floatValue + step) else maxOf(0f, magT.floatValue - step)
                }
            }
        }
        if (magnified && magnifyEffect >= MAG_FIRST_OVERLAY) {
            val start = androidx.compose.runtime.withFrameMillis { it }
            while (true) androidx.compose.runtime.withFrameMillis { now -> magPhase.floatValue = ((now - start) % 2400L) / 2400f }
        }
    }
    val magnifyModifier = if (magnifyPercent > 0) {
        val magCache = remember { RevealDrawCache() }
        val magColor = tileColor ?: LaunColors.fg
        Modifier
            .graphicsLayer {
                val m = magT.floatValue
                val curve = when (magnifyEffect) {
                    MAG_INSTANT -> m
                    MAG_SPRING -> if (magnified) easeOutBack(m) else m
                    else -> 1f - (1f - m) * (1f - m) * (1f - m)
                }
                val s = 1f + magnifyPercent / 100f * curve
                scaleX = s; scaleY = s
                if (magnifyEffect == MAG_ELEVATE) {
                    shadowElevation = 18f * density * m
                    shape = HexShape
                    translationY = -6f * density * m
                    rotationX = 8f * m
                }
            }
            .drawWithContent {
                drawContent()
                val m = magT.floatValue
                if (m > 0.01f) drawMagnifyEffect(magnifyEffect, magPhase.floatValue, m, magColor, magCache, tile.index)
            }
    } else Modifier

    Box(
        modifier = modifier.size(width = tile.widthDp, height = tile.heightDp).then(magnifyModifier).then(revealDrawModifier)
            // A closed grid is invisible — keep its tiles out of TalkBack & co. too.
            .then(if (isOpen) Modifier else Modifier.clearAndSetSemantics {})
            .then(effectModifier)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val raw = progress.value
                    val t = raw.coerceIn(0f, 1f)
                    this.alpha = mainAlpha(revealAnimation, isOpen, t)
                    // Lifted slightly above its resting size while dragged — reads as "raised off
                    // the grid."
                    val s = mainScale(revealAnimation, isOpen, t, raw) * if (isDragging) 1.12f else 1f
                    scaleX = s
                    scaleY = s
                    rotationZ = mainRotation(revealAnimation, isOpen, raw)
                    translationY = mainTranslationY(revealAnimation, isOpen, raw, size.height)
                }
                .clip(HexShape)
                .background(ringColor)
        ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(2.dp)
                .clip(HexShape)
                .background(faceColor)
        ) {
            val app = tile.apps.singleOrNull()
            val isFolder = tile.apps.size > 1
            // A chosen icon-pack icon shows regardless of the global toggle — picking one specific
            // icon for this tile is the whole point, it shouldn't stay hidden behind a setting.
            val effectiveShowIcon = showIcon || app?.iconOverridden == true
            // Text was tuned at the default 100dp tile size — scaling it by how far this tile's
            // actual width sits from that baseline keeps the label proportionate whether it's the
            // shared SIZE setting or a per-tile override (see the color menu's own SIZE slider)
            // that made this particular tile bigger or smaller than the rest.
            val textScale = (tile.widthDp / 100.dp).coerceIn(0.4f, 2.5f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                if (effectiveShowIcon && app != null) {
                    // Percent is of tile WIDTH, but a pointy-top hex is narrowest at its top/bottom
                    // points — capping the range itself (rather than trusting the caller) is what
                    // actually guarantees the icon can never crowd or cross the tile's edge,
                    // regardless of what's persisted.
                    val iconSizeDp = tile.widthDp * (iconSizePercent.coerceIn(20, 75) / 100f)
                    Image(
                        bitmap = app.icon,
                        contentDescription = app.label,
                        modifier = Modifier.size(iconSizeDp)
                    )
                } else if (showIcon && isFolder) {
                    // A small 2x2 preview of the folder's first four icons instead of one big one.
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        for (row in 0..1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                for (col in 0..1) {
                                    val member = tile.apps.getOrNull(row * 2 + col)
                                    if (member != null) {
                                        Image(
                                            bitmap = member.icon,
                                            contentDescription = member.label,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    } else {
                                        Spacer(modifier = Modifier.size(12.dp))
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // The app name is the focal, centered element — the small hex tag (a stable
                    // per-app id, not a positional/sequential number) sits above it as a quiet
                    // technical accent instead of competing with it for the tile's center.
                    when {
                        app != null -> FitLabel(app.label, cappedSp(10.5f) * textScale * labelScale, tile.heightDp * 0.48f)
                        isFolder -> FitLabel(folderName ?: tile.apps.first().label, cappedSp(10.5f) * textScale * labelScale, tile.heightDp * 0.48f)
                        else -> Text(
                            text = "+",
                            color = LaunColors.dim,
                            fontFamily = HeadFontFamily,
                            fontSize = cappedSp(15f) * textScale
                        )
                    }
                }
            }
            // Below the SIZE slider's own floor (60dp — see TilePreviewCluster's fixed 40dp
            // preview tiles), the tag's top-padding and the centered label's line-height both
            // stop shrinking proportionally and start overlapping instead of just getting smaller
            // — so it's dropped entirely rather than rendered illegibly.
            if (!effectiveShowIcon && (isFolder || (app != null && showTileCode)) && tile.widthDp >= 60.dp) {
                Text(
                    text = if (isFolder) "FOLDER" else hexTag(app!!.packageName),
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = cappedSp(8f) * textScale,
                    letterSpacing = 0.8.sp,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 22.dp * textScale)
                )
            }
            if (revealAnimation == ANIM_VOLTAGE_SURGE) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(HexShape)
                        .graphicsLayer {
                            alpha = voltageFlashAlpha(isOpen, progress.value.coerceIn(0f, 1f))
                        }
                        .background(LaunColors.fg)
                )
            }
        }
        }

        // NOTIFICATION DOTS: a small dot near the tile's top, in the tile's own color, fading
        // in with the tile.
        if (hasBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = tile.heightDp * 0.16f, start = tile.widthDp * 0.42f)
                    .size(7.dp)
                    .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                    .background(tileColor ?: LaunColors.fg, CircleShape)
            )
        }
        if (revealAnimation == ANIM_DATA_PACKET_PING) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = progress.value.coerceIn(0f, 1f)
                        alpha = pingAlpha(isOpen, t)
                        val s = pingScale(t)
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .border(1.5.dp, LaunColors.fg, CircleShape)
            )
        }

        if (revealAnimation == ANIM_SIGNAL_LOCK_ON) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val t = progress.value.coerceIn(0f, 1f)
                        alpha = reticleAlpha(isOpen, t)
                        val s = reticleScale(t)
                        scaleX = s
                        scaleY = s
                        rotationZ = reticleRotation(t)
                    }
                    .border(1.5.dp, LaunColors.fg)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .align(Alignment.Center)
                        .background(LaunColors.fg)
                )
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                        .align(Alignment.Center)
                        .background(LaunColors.fg)
                )
            }
        }
    }
}

/**
 * The per-tile idle effects (see [com.eversorhn.laun.data.TILE_EFFECTS]). [t] runs 0..1 over 4.8s;
 * [reveal] is the tile's own reveal progress so effects fade in and out with the tile.
 */
private fun ContentDrawScope.drawTileEffect(kind: Int, t: Float, color: Color, reveal: Float, cache: RevealDrawCache, seed: Int) {
    if (reveal <= 0.01f) return
    cache.ensure(size, density)
    val w = size.width
    val h = size.height
    val dp = density
    fun ring(scale: Float, alpha: Float, width: Float) {
        buildHexPath(cache.scratch, w, h, scale)
        drawPath(cache.scratch, color.copy(alpha = (alpha * reveal).coerceIn(0f, 1f)), style = Stroke(width = width))
    }
    fun glow(strength: Float) {
        // Soft neon halo: a few widening, fading strokes around the hex outline.
        for (k in 0..3) ring(RENDER_SCALE, strength * 0.22f / (k + 1), (2f + k * 3.5f) * dp)
        ring(RENDER_SCALE, 0.4f + 0.6f * strength, 1.5f * dp)
    }
    val tau = (2 * Math.PI).toFloat()
    when (kind) {
        1 -> { // PULSE — slow breathing glow (2.4s)
            val a = (kotlin.math.sin(t * 2 * tau) + 1f) / 2f
            glow(0.25f + 0.75f * a)
        }
        2 -> { // NEON — steady glow with a rare tube flicker
            val flick = if (cellNoise((t * 60).toInt(), 7, seed) > 0.97f) 0.35f else 1f
            glow(flick)
        }
        3 -> { // PRISM (replaced SCAN) — the outline slowly cycles through the spectrum, tinted by the color
            val hsv = FloatArray(3)
            android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (color.red * 255).toInt(), (color.green * 255).toInt(), (color.blue * 255).toInt()), hsv)
            for (k in 0..2) {
                val hue = (hsv[0] + t * 360f + k * 40f) % 360f
                val c = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.75f, 1f)))
                buildHexPath(cache.scratch, w, h, RENDER_SCALE * (1f + k * 0.035f))
                drawPath(cache.scratch, c.copy(alpha = (0.75f / (k + 1)) * reveal), style = Stroke(width = (1.6f + k * 2f) * dp))
            }
        }
        4 -> { // ORBIT — a light running along the hex border (2.4s per lap)
            val len = cache.hexLength
            val pos = ((t * 2f) % 1f) * len
            ring(RENDER_SCALE, 0.25f, 1f * dp)
            cache.scratch.reset()
            val tail = len * 0.18f
            if (pos >= tail) cache.measure.getSegment(pos - tail, pos, cache.scratch, true)
            else {
                cache.measure.getSegment(len - (tail - pos), len, cache.scratch, true)
                cache.measure.getSegment(0f, pos, cache.scratch, true)
            }
            drawPath(cache.scratch, color.copy(alpha = 0.8f * reveal), style = Stroke(width = 2f * dp, cap = androidx.compose.ui.graphics.StrokeCap.Round))
            val head = cache.measure.getPosition(pos)
            drawCircle(color.copy(alpha = 0.35f * reveal), radius = 6f * dp, center = head)
            drawCircle(color.copy(alpha = reveal), radius = 2.5f * dp, center = head)
        }
        5 -> { // FLICKER — a faulty sign: mostly dim, random bright bursts
            val slot = (t * 48).toInt()
            val on = cellNoise(slot, 3, seed) > 0.6f
            glow(if (on) 0.9f else 0.15f)
        }
        6 -> { // HEARTBEAT — double beat every 1.6s, each sends a ring outward
            val p = (t * 3f) % 1f
            for (beat in 0..1) {
                val q = (p - beat * 0.18f) / 0.45f
                if (q in 0f..1f) ring(lerp(RENDER_SCALE, 1.35f, q), (1f - q) * 0.8f, (2f - q) * dp)
            }
            val beatGlow = maxOf(0f, 1f - p / 0.12f) + maxOf(0f, 1f - kotlin.math.abs(p - 0.18f) / 0.12f)
            glow(0.3f + 0.7f * beatGlow.coerceAtMost(1f))
        }
        7 -> { // GLITCH — a calm outline that tears at random moments: offset copies jump sideways
            ring(RENDER_SCALE, 0.45f, 1.5f * dp)
            val slot = (t * 40).toInt()
            if (cellNoise(slot, 11, seed) > 0.72f) {
                val dx = (cellNoise(slot, 12, seed) - 0.5f) * 14f * dp
                translate(left = dx) { ring(RENDER_SCALE, 0.9f, 2f * dp) }
                translate(left = -dx * 0.6f) { ring(RENDER_SCALE, 0.5f, 1.5f * dp) }
            }
        }
        8 -> { // CIRCUIT — copper traces route in from three corners to a core, light up, fade
            ring(RENDER_SCALE, 0.3f, 1f * dp)
            val p = (t * 2f) % 1f
            val core = Offset(w / 2f, h / 2f)
            for (k in intArrayOf(0, 2, 4)) {
                val a = vtx(k, w, h, RENDER_SCALE * 0.92f)
                val elbow = Offset(a.x, core.y + (a.y - core.y) * 0.45f)
                val grow = ((p - k * 0.05f) / 0.45f).coerceIn(0f, 1f)
                val fade = if (p > 0.7f) 1f - (p - 0.7f) / 0.3f else 1f
                val col = color.copy(alpha = 0.85f * fade * reveal)
                val l1 = (grow * 2f).coerceAtMost(1f)
                drawLine(col, a, lerpO(a, elbow, l1), 1.4f * dp)
                if (grow > 0.5f) drawLine(col, elbow, lerpO(elbow, core, (grow - 0.5f) * 2f), 1.4f * dp)
                drawCircle(col, 2f * dp, a)
            }
            if (p in 0.45f..0.75f) drawCircle(color.copy(alpha = (1f - kotlin.math.abs(p - 0.6f) / 0.15f) * reveal), 4f * dp, core, style = Stroke(1.5f * dp))
        }
        9 -> { // DATASTREAM — the outline is a dashed data bus that flows around the tile
            val dash = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f * dp, 5f * dp, 2f * dp, 5f * dp), -t * cache.hexLength * 2f)
            drawPath(cache.hex, color.copy(alpha = 0.9f * reveal), style = Stroke(width = 1.8f * dp, pathEffect = dash))
            ring(RENDER_SCALE, 0.12f, 4f * dp)
        }
        10 -> { // CORP SEAL — a slowly turning inner seal with six ticks, like a corporate watermark
            ring(RENDER_SCALE, 0.35f, 1f * dp)
            val c = Offset(w / 2f, h / 2f)
            val r = minOf(w, h) * 0.36f
            rotate(t * 360f, pivot = c) {
                drawCircle(color.copy(alpha = 0.35f * reveal), r, c, style = Stroke(0.8f * dp))
                for (k in 0 until 6) {
                    val ang = k * tau / 6f
                    val o = Offset(c.x + kotlin.math.cos(ang) * r, c.y + kotlin.math.sin(ang) * r)
                    val i = Offset(c.x + kotlin.math.cos(ang) * (r - 6f * dp), c.y + kotlin.math.sin(ang) * (r - 6f * dp))
                    drawLine(color.copy(alpha = 0.7f * reveal), o, i, 1.2f * dp)
                }
            }
        }
        11 -> { // ICE WALL — an outer barrier whose six segments drop out and come back, like intrusion countermeasures
            ring(RENDER_SCALE, 0.5f, 1.2f * dp)
            val slot = (t * 24).toInt()
            for (k in 0 until 6) {
                if (cellNoise(slot, k + 20, seed) < 0.22f) continue
                drawLine(color.copy(alpha = 0.75f * reveal), vtx(k, w, h, 1.05f), vtx((k + 1) % 6, w, h, 1.05f), 2.2f * dp)
            }
        }
        12 -> { // SONAR — round pings rise from the middle and fade at the rim
            ring(RENDER_SCALE, 0.35f, 1f * dp)
            val c = Offset(w / 2f, h / 2f)
            for (k in 0..2) {
                val q = ((t * 3f) + k / 3f) % 1f
                drawCircle(color.copy(alpha = (1f - q) * 0.6f * reveal), minOf(w, h) * 0.45f * q, c, style = Stroke(1.3f * dp))
            }
            drawCircle(color.copy(alpha = 0.8f * reveal), 2f * dp, c)
        }
        13 -> { // ARC — now and then an electric arc jumps between two corners
            ring(RENDER_SCALE, 0.4f, 1.2f * dp)
            val slot = (t * 16).toInt()
            if (cellNoise(slot, 31, seed) > 0.55f) {
                val a = vtx((cellNoise(slot, 32, seed) * 6).toInt() % 6, w, h, RENDER_SCALE)
                val b = vtx(((cellNoise(slot, 33, seed) * 3).toInt() + 2 + (cellNoise(slot, 32, seed) * 6).toInt()) % 6, w, h, RENDER_SCALE)
                val path = Path().apply {
                    moveTo(a.x, a.y)
                    for (j in 1..6) {
                        val f = j / 7f
                        val jit = (cellNoise(slot * 7 + j, 34, seed) - 0.5f) * 16f * dp
                        lineTo(a.x + (b.x - a.x) * f + jit, a.y + (b.y - a.y) * f - jit)
                    }
                    lineTo(b.x, b.y)
                }
                drawPath(path, color.copy(alpha = 0.25f * reveal), style = Stroke(5f * dp))
                drawPath(path, Color.White.copy(alpha = 0.9f * reveal), style = Stroke(1.2f * dp))
            }
        }
        14 -> { // HOLO — a hologram outline split into cyan and magenta, drifting apart and back
            val d = (kotlin.math.sin(t * tau * 2f) * 2.5f + 1f) * dp
            translate(left = -d) { buildHexPath(cache.scratch, w, h, RENDER_SCALE); drawPath(cache.scratch, Color(0xFF00E5FF).copy(alpha = 0.55f * reveal), style = Stroke(1.4f * dp)) }
            translate(left = d) { buildHexPath(cache.scratch, w, h, RENDER_SCALE); drawPath(cache.scratch, Color(0xFFFF2FB0).copy(alpha = 0.55f * reveal), style = Stroke(1.4f * dp)) }
            ring(RENDER_SCALE, 0.8f, 1f * dp)
        }
        15 -> { // COUNTDOWN — the outline drains like a timer ring, then refills in one flash
            val len = cache.hexLength
            val p = (t * 2f) % 1f
            ring(RENDER_SCALE, 0.15f, 2f * dp)
            cache.scratch.reset()
            if (p < 0.9f) cache.measure.getSegment(0f, len * (1f - p / 0.9f), cache.scratch, true)
            else cache.measure.getSegment(0f, len * ((p - 0.9f) / 0.1f), cache.scratch, true)
            drawPath(cache.scratch, color.copy(alpha = 0.9f * reveal), style = Stroke(width = 2.2f * dp, cap = androidx.compose.ui.graphics.StrokeCap.Round))
        }
        16 -> { // SYNAPSE — three inner nodes, signals travel between them
            ring(RENDER_SCALE, 0.3f, 1f * dp)
            val nodes = listOf(Offset(w * 0.5f, h * 0.3f), Offset(w * 0.3f, h * 0.65f), Offset(w * 0.7f, h * 0.65f))
            for (k in 0..2) {
                val a = nodes[k]; val b = nodes[(k + 1) % 3]
                drawLine(color.copy(alpha = 0.22f * reveal), a, b, 0.8f * dp)
                val q = ((t * 3f) + k * 0.33f) % 1f
                drawCircle(color.copy(alpha = 0.9f * reveal), 1.8f * dp, lerpO(a, b, q))
            }
            nodes.forEachIndexed { k, n -> drawCircle(color.copy(alpha = (0.5f + 0.5f * kotlin.math.sin(t * tau * 3f + k * 2f)) * reveal), 2.6f * dp, n) }
        }
        17 -> { // OVERCLOCK — heat builds: pulses get faster and whiter, then a cool-down
            val p = t
            val heat = if (p < 0.8f) p / 0.8f else 1f - (p - 0.8f) / 0.2f
            val beat = (kotlin.math.sin(p * tau * (2f + 10f * heat * heat)) + 1f) / 2f
            val hot = androidx.compose.ui.graphics.lerp(color, Color.White, heat * 0.7f)
            for (k in 0..3) { buildHexPath(cache.scratch, w, h, RENDER_SCALE); drawPath(cache.scratch, hot.copy(alpha = (0.2f + 0.5f * beat * heat) / (k + 1) * reveal), style = Stroke((2f + k * 3.5f) * dp)) }
            ring(RENDER_SCALE, 0.5f + 0.5f * beat, 1.5f * dp)
        }
        18 -> { // FIREWALL — two dashed rings turning against each other
            val l = cache.hexLength
            buildHexPath(cache.scratch, w, h, RENDER_SCALE)
            drawPath(cache.scratch, color.copy(alpha = 0.75f * reveal), style = Stroke(1.6f * dp, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(14f * dp, 8f * dp), t * l)))
            buildHexPath(cache.scratch, w, h, RENDER_SCALE * 0.88f)
            drawPath(cache.scratch, color.copy(alpha = 0.45f * reveal), style = Stroke(1.2f * dp, pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4f * dp, 6f * dp), -t * l)))
        }
        19 -> { // REBOOT — goes dark, then comes back with a short power-on stutter
            val p = t
            val a = when {
                p < 0.6f -> 1f
                p < 0.7f -> 1f - (p - 0.6f) / 0.1f
                p < 0.78f -> 0f
                else -> if (cellNoise((p * 90).toInt(), 41, seed) > 0.4f || p > 0.92f) 1f else 0.1f
            }
            glow(0.7f * a)
        }
    }
}

private fun vtx(k: Int, w: Float, h: Float, scale: Float): Offset {
    val cx = w / 2f; val cy = h / 2f; val hw = cx * scale; val hh = cy * scale
    return when (k % 6) {
        0 -> Offset(cx, cy - hh); 1 -> Offset(cx + hw, cy - hh / 2f); 2 -> Offset(cx + hw, cy + hh / 2f)
        3 -> Offset(cx, cy + hh); 4 -> Offset(cx - hw, cy + hh / 2f); else -> Offset(cx - hw, cy - hh / 2f)
    }
}

private fun lerpO(a: Offset, b: Offset, f: Float) = Offset(a.x + (b.x - a.x) * f, a.y + (b.y - a.y) * f)

/**
 * A tile label that always fits: wraps onto up to [maxLines] lines at word boundaries and, if a
 * name is still too long or a single word too wide, shrinks the text step by step instead of
 * cutting it off with "…". Only at the smallest size may a very long word be hyphenated.
 */
@Composable
private fun FitLabel(text: String, baseSize: androidx.compose.ui.unit.TextUnit, maxHeight: androidx.compose.ui.unit.Dp, maxLines: Int = 3) {
    androidx.compose.foundation.layout.BoxWithConstraints(contentAlignment = Alignment.Center) {
        val measurer = androidx.compose.ui.text.rememberTextMeasurer()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val wPx = constraints.maxWidth
        val hPx = with(density) { maxHeight.roundToPx() }
        val base = androidx.compose.ui.text.TextStyle(
            color = LaunColors.fg,
            fontFamily = HeadFontFamily,
            textAlign = TextAlign.Center,
            lineHeight = 1.15.em,
            hyphens = androidx.compose.ui.text.style.Hyphens.Auto,
            lineBreak = androidx.compose.ui.text.style.LineBreak.Paragraph
        )
        val size = remember(text, baseSize.value, wPx, hPx) {
            fun fits(s: Float, allowSplit: Boolean): Boolean {
                val r = measurer.measure(
                    text, base.copy(fontSize = s.sp),
                    constraints = androidx.compose.ui.unit.Constraints(maxWidth = wPx.coerceAtLeast(1)),
                    maxLines = maxLines
                )
                if (r.hasVisualOverflow || r.size.height > hPx) return false
                // A line break inside a word means the word didn't fit — shrink instead (until
                // that would get too small; then the word is hyphenated across lines).
                if (!allowSplit) for (line in 0 until r.lineCount - 1) {
                    val end = r.getLineEnd(line, visibleEnd = true)
                    if (end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()) return false
                }
                return true
            }
            val base0 = baseSize.value
            var s = base0
            while (s > base0 * 0.72f && !fits(s, false)) s *= 0.94f
            if (!fits(s, false)) {
                s = base0
                while (s > base0 * 0.4f && !fits(s, true)) s *= 0.94f
            }
            s
        }
        Text(text = text, style = base.copy(fontSize = size.sp), maxLines = maxLines, overflow = TextOverflow.Clip)
    }
}

/** MAGNIFY UNDER FINGER effects — same order as [com.eversorhn.laun.data.MAGNIFY_EFFECTS]. */
internal const val MAG_INSTANT = 0
internal const val MAG_SMOOTH = 1
internal const val MAG_SPRING = 2
internal const val MAG_GLOW = 3
private const val MAG_LOCK_ON = 4
private const val MAG_SCAN = 5
private const val MAG_GLITCH = 6
private const val MAG_HOLO = 7
private const val MAG_RIPPLE = 8
private const val MAG_RADAR = 9
internal const val MAG_ELEVATE = 10
internal const val MAG_CALLOUT = 11
/** Effects from here on draw something over the tile and need the running phase clock. */
private const val MAG_FIRST_OVERLAY = MAG_GLOW

private fun easeOutBack(x: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val p = x - 1f
    return 1f + c3 * p * p * p + c1 * p * p
}

/** The overlay part of a magnify effect. [t] loops 0..1 over 2.4s, [m] is the magnify ramp 0..1. */
private fun ContentDrawScope.drawMagnifyEffect(kind: Int, t: Float, m: Float, color: Color, cache: RevealDrawCache, seed: Int) {
    cache.ensure(size, density)
    val w = size.width
    val h = size.height
    val dp = density
    val tau = (2 * Math.PI).toFloat()
    fun ring(scale: Float, alpha: Float, width: Float) {
        buildHexPath(cache.scratch, w, h, scale)
        drawPath(cache.scratch, color.copy(alpha = (alpha * m).coerceIn(0f, 1f)), style = Stroke(width = width))
    }
    when (kind) {
        MAG_GLOW -> { // neon halo that breathes quickly
            val a = 0.75f + 0.25f * kotlin.math.sin(t * 4 * tau)
            for (k in 0..4) ring(RENDER_SCALE, a * 0.28f / (k + 1), (2f + k * 4f) * dp)
            ring(RENDER_SCALE, a, 2f * dp)
        }
        MAG_LOCK_ON -> { // targeting brackets close in on the tile, then hold with a slow spin
            val close = 1.45f - 0.38f * m
            val arm = w * 0.14f
            val half = w / 2f * close
            val c = Offset(w / 2f, h / 2f)
            rotate(degrees = 8f * kotlin.math.sin(t * tau), pivot = c) {
                for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
                    val corner = Offset(c.x + sx * half, c.y + sy * half * 1.05f)
                    drawLine(color.copy(alpha = m), corner, Offset(corner.x - sx * arm, corner.y), strokeWidth = 2f * dp)
                    drawLine(color.copy(alpha = m), corner, Offset(corner.x, corner.y - sy * arm), strokeWidth = 2f * dp)
                }
            }
        }
        MAG_SCAN -> { // SPARKS: bright sparks fly off the outline and fade
            buildHexPath(cache.scratch, w, h, RENDER_SCALE)
            cache.measure.setPath(cache.scratch, forceClosed = true)
            val len = cache.measure.length
            for (k in 0 until 14) {
                val life = (t * 3f + cellNoise(k, 31, seed)) % 1f
                val p = cache.measure.getPosition(len * cellNoise(k, 32, seed))
                val dir = Offset(p.x - w / 2f, p.y - h / 2f).let { it / (it.getDistance().coerceAtLeast(1f)) }
                val d = life * 22f * dp
                drawCircle(color.copy(alpha = (1f - life) * m), radius = (2.2f - 1.4f * life) * dp, center = p + dir * d)
            }
            cache.measure.setPath(cache.hex, forceClosed = true)
            ring(RENDER_SCALE, 0.9f, 2f * dp)
        }
        MAG_GLITCH -> { // RGB-split outline that jitters constantly
            val slot = (t * 120).toInt()
            val dx = (cellNoise(slot, 21, seed) - 0.5f) * 10f * dp
            val dy = (cellNoise(slot, 22, seed) - 0.5f) * 4f * dp
            translate(left = dx, top = dy) { ring(RENDER_SCALE, 0.8f, 2f * dp) }
            translate(left = -dx) {
                buildHexPath(cache.scratch, w, h, RENDER_SCALE)
                drawPath(cache.scratch, Color(0xFFFF2D3C).copy(alpha = 0.6f * m), style = Stroke(width = 1.5f * dp))
            }
            translate(left = dx * 1.6f) {
                buildHexPath(cache.scratch, w, h, RENDER_SCALE)
                drawPath(cache.scratch, Color(0xFF00E5FF).copy(alpha = 0.6f * m), style = Stroke(width = 1.5f * dp))
            }
        }
        MAG_HOLO -> { // hologram: a translucent light veil over the face and a flickering outline
            clipPath(cache.hex) { drawRect(color.copy(alpha = (0.10f + 0.06f * kotlin.math.sin(t * 6 * tau)) * m)) }
            val flick = if (cellNoise((t * 50).toInt(), 23, seed) > 0.8f) 0.4f else 1f
            ring(RENDER_SCALE, flick, 1.8f * dp)
        }
        MAG_RIPPLE -> { // rings rolling outward from the tile
            for (k in 0..2) {
                val p = (t * 2f + k / 3f) % 1f
                ring(RENDER_SCALE * (1f + 0.45f * p), (1f - p) * 0.8f, (2.5f - 1.5f * p) * dp)
            }
            ring(RENDER_SCALE, 1f, 2f * dp)
        }
        MAG_RADAR -> { // a sweep arm turning inside the tile
            clipPath(cache.hex) {
                val c = Offset(w / 2f, h / 2f)
                val r = maxOf(w, h)
                rotate(degrees = t * 720f, pivot = c) {
                    drawArc(
                        androidx.compose.ui.graphics.Brush.sweepGradient(0f to color.copy(alpha = 0f), 0.9f to color.copy(alpha = 0f), 1f to color.copy(alpha = 0.45f * m), center = c),
                        startAngle = 0f, sweepAngle = 360f, useCenter = true,
                        topLeft = Offset(c.x - r, c.y - r), size = Size(2 * r, 2 * r)
                    )
                }
            }
            ring(RENDER_SCALE, 0.9f, 2f * dp)
        }
        MAG_ELEVATE, MAG_CALLOUT -> ring(RENDER_SCALE, 0.9f, 2f * dp)
    }
}
