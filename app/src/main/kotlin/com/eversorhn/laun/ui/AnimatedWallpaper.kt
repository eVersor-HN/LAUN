package com.eversorhn.laun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.eversorhn.laun.data.BACKGROUND_ANIMATIONS
import com.eversorhn.laun.data.OLED_BLACK_INDEX
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.MonoFontFamily
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh
import kotlin.random.Random

/** BACKGROUND_ANIMATIONS indices, kept in sync with [com.eversorhn.laun.data.BACKGROUND_ANIMATIONS]. */
private const val BG_NEURO_LINKS = 0
private const val BG_CIRCUIT_TRACE = 1
private const val BG_WARP_TUNNEL = 2
private const val BG_SERVER_GRID = 3
private const val BG_THREAT_MAP = 4
private const val BG_SHARD_DRIFT = 5
private const val BG_CIPHER_SCROLL = 6
private const val BG_STARFIELD = 7
private const val BG_HEX_MESH = 9
private const val BG_RADAR_SWEEP = 10
private const val BG_DATA_RAIN = 11
private const val BG_CRT_SCANLINES = 12
private const val BG_HORIZON_GRID = 13
private const val BG_WAVEFORM = 14
private const val BG_DATA_STREAM = 15
private const val BG_BINARY_NOISE = 16
private const val BG_ORBITAL_RINGS = 17

/** Frames closer together than this are skipped: 60/90 Hz panels render every vsync, 120/144 Hz
 *  panels every second one. A full-screen background redrawn at 144 fps all day on a home screen
 *  is pure battery drain for motion nobody can tell apart from 60-72 fps. */
private const val MIN_FRAME_INTERVAL_NS = 11_000_000L

/** Scene time wraps here (~70 min of on-screen time). A Float millisecond clock that just counts
 *  up loses sub-frame precision after a few hours, and a launcher stays alive for days — motion
 *  turned visibly choppy. Every scene handles the wrap (see [Fx.rewound]). */
private const val TIME_WRAP_MS = 4_194_304.0

/**
 * Selectable animated background rendered behind the hex grid.
 *
 * Rendering rules every concept follows:
 * - Sizes are in dp ([Fx.u] = 1dp × EFFECT SIZE), never raw pixels — the same scene looks the same
 *   on a 2x and a 3.5x display.
 * - Motion is time-based ([Fx.t], [Fx.dt]), never per-frame — identical speed at 60 and 120 Hz,
 *   and no speed-up/slow-down when a frame is skipped.
 * - Light is additive: bright elements get a soft glow sprite blended with [BlendMode.Plus], so
 *   overlapping light adds up like a real emissive display instead of flat circles on black.
 * - Depth: most scenes have near/far layers (size, speed and brightness by depth), and everything
 *   sits under a shared vignette.
 * - Per-frame work is drawing, not allocation: scene geometry is built once per size change.
 *
 * Frame time is read only inside the Canvas draw lambda, never in the composable body, so per-frame
 * redraws never trigger recomposition. The frame clock only runs while the activity is STARTED.
 */
@Composable
fun AnimatedWallpaper(
    kind: Int,
    opacity: Float = 1f,
    /** 0.5..2 — brightness of the effect's own elements, independent of [opacity]'s overall dim. */
    intensity: Float = 1f,
    /** 0.5..2 — visual size of the effect's particles/lines/shards. */
    sizeScale: Float = 1f,
    /** Color of the effect's own elements — white by default; any tile accent color can replace
     *  it. Doesn't apply to OLED BLACK, which is a flat black fill with nothing to tint. */
    tint: Color = Color.White,
    /** FRAME RATE: the most frames per second the scene is redrawn at. */
    maxFps: Int = 60,
    modifier: Modifier = Modifier
) {
    if (kind !in BACKGROUND_ANIMATIONS.indices) return
    // A little under the exact period, so a 60 Hz panel isn't accidentally halved by vsync jitter.
    val minFrameNs = (1_000_000_000L / maxFps.coerceIn(15, 144)) * 9 / 10

    var frameTimeMs by remember { mutableFloatStateOf(0f) }
    // OLED BLACK is a static fill — no frame clock needed, so none is started for it.
    if (kind != OLED_BLACK_INDEX) {
        val lifecycleOwner = LocalLifecycleOwner.current
        LaunchedEffect(lifecycleOwner, minFrameNs) {
            var elapsed = frameTimeMs.toDouble()
            lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                var last = withFrameNanos { it }
                while (isActive) {
                    val now = withFrameNanos { it }
                    val delta = now - last
                    if (delta < minFrameNs) continue
                    last = now
                    // Clamped so coming back from a long pause doesn't fast-forward the scene.
                    elapsed = (elapsed + min(delta, 100_000_000L) / 1_000_000.0) % TIME_WRAP_MS
                    frameTimeMs = elapsed.toFloat()
                }
            }
        }
    }

    val textMeasurer = rememberTextMeasurer()
    val state = remember(kind) { BackgroundState() }

    Canvas(modifier = modifier.fillMaxSize().alpha(opacity.coerceIn(0f, 1f))) {
        drawBackgroundScene(kind, state, frameTimeMs, intensity, sizeScale, tint, textMeasurer)
    }
}

/** NIGHT SHIFT keyframes (hour → color), blended smoothly in between. */
private val NIGHT_SHIFT_KEYS = listOf(
    0f to Color(0xFF3D7DFF), 5f to Color(0xFF3D7DFF), 7f to Color(0xFF00E5FF), 10f to Color.White,
    16f to Color.White, 18.5f to Color(0xFFFFB020), 20.5f to Color(0xFFFF2FB0), 22.5f to Color(0xFFA855F7), 24f to Color(0xFF3D7DFF)
)

/** The background color for this time of day: blue night, cyan dawn, white day, amber → neon pink evening. */
internal fun nightShiftTint(hour: Float): Color {
    val h = ((hour % 24f) + 24f) % 24f
    val i = NIGHT_SHIFT_KEYS.indexOfLast { it.first <= h }.coerceIn(0, NIGHT_SHIFT_KEYS.size - 2)
    val (h0, c0) = NIGHT_SHIFT_KEYS[i]; val (h1, c1) = NIGHT_SHIFT_KEYS[i + 1]
    return androidx.compose.ui.graphics.lerp(c0, c1, ((h - h0) / (h1 - h0)).coerceIn(0f, 1f))
}

internal fun currentHourFraction(): Float {
    val c = java.util.Calendar.getInstance()
    return c.get(java.util.Calendar.HOUR_OF_DAY) + c.get(java.util.Calendar.MINUTE) / 60f
}

/** [nightShiftTint] for now, refreshed every minute. */
@Composable
internal fun rememberNightShiftTint(): Color {
    var tint by remember { androidx.compose.runtime.mutableStateOf(nightShiftTint(currentHourFraction())) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(60_000); tint = nightShiftTint(currentHourFraction()) } }
    return tint
}

/** One frame of background [kind] — shared by the home screen and the live wallpaper (lock screen). */
internal fun DrawScope.drawBackgroundScene(kind: Int, state: BackgroundState, timeMs: Float, intensity: Float, sizeScale: Float, tint: Color, textMeasurer: TextMeasurer) {
        val fx = state.fx
        fx.frame(timeMs, intensity, sizeScale, density, tint)
        when (kind) {
            BG_NEURO_LINKS -> drawNeuroCalm(state.neuroCalm, fx)
            BG_CIRCUIT_TRACE -> drawCircuitTrace(state.circuit, fx)
            BG_WARP_TUNNEL -> drawWarpTunnel(state.warp, fx)
            BG_SERVER_GRID -> drawServerGrid(state.server, fx)
            BG_THREAT_MAP -> drawThreatMap(state.threat, fx)
            BG_SHARD_DRIFT -> drawShardDrift(state.shards, fx)
            BG_CIPHER_SCROLL -> drawCipherScroll(state.cipher, fx, textMeasurer)
            BG_STARFIELD -> drawStarfield(state.stars, fx)
            OLED_BLACK_INDEX -> drawRect(Color.Black, size = size)
            BG_HEX_MESH -> drawHexMesh(state.hexMesh, fx)
            BG_RADAR_SWEEP -> drawRadarSweep(state.radar, fx)
            BG_DATA_RAIN -> drawDataRain(state.rain, fx, textMeasurer)
            BG_CRT_SCANLINES -> drawCrtScanlines(state.crt, fx)
            BG_HORIZON_GRID -> drawHorizonGrid(state.horizon, fx)
            BG_WAVEFORM -> drawWaveform(state.wave, fx)
            BG_DATA_STREAM -> drawDataStream(state.stream, fx)
            BG_BINARY_NOISE -> drawBinaryNoise(state.binary, fx, textMeasurer)
            BG_ORBITAL_RINGS -> drawOrbitalRings(state.orbit, fx)
            else -> if (!drawCyberScene(kind, state.cyber, fx)) drawNeuroVariant(kind, state.neuroVariants, fx, textMeasurer)
        }
        if (kind != OLED_BLACK_INDEX) drawVignette(state.vignette)
}

// ============================================================ SHARED ============================================================

/** Per-frame context shared by every scene: clock, settings and the tint's cached color filter. */
internal class Fx {
    var t = 0f
    /** Milliseconds since the previous drawn frame, 0..100. 0 on the first frame and after a wrap. */
    var dt = 0f
    /** True on the one frame where [t] wrapped back around — scenes reset their timers. */
    var rewound = false
    var i = 1f
    var s = 1f
    var dp = 1f
    /** 1dp scaled by EFFECT SIZE — the unit every element size is expressed in. */
    var u = 1f
    var tint = Color.White
    var tintFilter: ColorFilter = ColorFilter.tint(Color.White, BlendMode.SrcIn)
    private var lastT = -1f

    fun frame(time: Float, intensity: Float, sizeScale: Float, density: Float, color: Color) {
        rewound = lastT >= 0f && time < lastT
        dt = if (lastT < 0f || rewound) 0f else min(time - lastT, 100f)
        lastT = time
        t = time
        i = intensity.coerceIn(0.5f, 2f)
        s = sizeScale.coerceIn(0.5f, 2f)
        dp = density
        u = density * s
        if (color != tint) {
            tint = color
            tintFilter = ColorFilter.tint(color, BlendMode.SrcIn)
        }
    }

    /** Tint at [alpha], scaled by INTENSITY. */
    fun c(alpha: Float): Color = tint.copy(alpha = (alpha * i).coerceIn(0f, 1f))
}

internal class BackgroundState {
    val fx = Fx()
    val vignette = VignetteState()
    val neuro by lazy { NeuroState() }
    val neuroCalm by lazy { NeuroCalmState() }
    val circuit by lazy { CircuitState() }
    val warp by lazy { WarpState() }
    val server by lazy { ServerState() }
    val threat by lazy { ThreatState() }
    val shards by lazy { ShardState() }
    val cipher by lazy { CipherState() }
    val stars by lazy { StarState() }
    val hexMesh by lazy { HexMeshState() }
    val radar by lazy { RadarState() }
    val rain by lazy { RainState() }
    val crt by lazy { CrtState() }
    val horizon by lazy { HorizonState() }
    val wave by lazy { WaveState() }
    val stream by lazy { StreamState() }
    val binary by lazy { BinaryState() }
    val orbit by lazy { OrbitState() }
    val neuroVariants by lazy { NeuroVariantStates() }
    val cyber by lazy { CyberStates() }
}

internal const val TWO_PI = (2.0 * PI).toFloat()
internal const val DEG = (PI / 180.0).toFloat()

internal fun lerpF(a: Float, b: Float, t: Float) = a + (b - a) * t
internal fun smooth01(v: Float): Float {
    val x = v.coerceIn(0f, 1f)
    return x * x * (3f - 2f * x)
}
internal fun posMod(a: Float, m: Float): Float = ((a % m) + m) % m

/** Stable 0..1 hash of an integer lattice point. */
internal fun hash(x: Int, y: Int, seed: Int): Float {
    var h = x * 374761393 + y * 668265263 + seed * 1442695041
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return (h and 0xFFFFFF) / 16777215f
}

internal fun valueNoise(x: Float, y: Float, seed: Int): Float {
    val xi = floor(x).toInt()
    val yi = floor(y).toInt()
    val fx = x - xi
    val fy = y - yi
    val sx = fx * fx * (3f - 2f * fx)
    val sy = fy * fy * (3f - 2f * fy)
    val a = hash(xi, yi, seed)
    val b = hash(xi + 1, yi, seed)
    val c = hash(xi, yi + 1, seed)
    val d = hash(xi + 1, yi + 1, seed)
    return lerpF(lerpF(a, b, sx), lerpF(c, d, sx), sy)
}

private fun fbm(x: Float, y: Float, seed: Int): Float =
    (valueNoise(x, y, seed) * 0.5f +
        valueNoise(x * 2.03f, y * 2.03f, seed + 17) * 0.25f +
        valueNoise(x * 4.11f, y * 4.11f, seed + 31) * 0.125f) / 0.875f

/** White radial falloff, drawn tinted via [Fx.tintFilter] — the glow under every bright element. */
private val GLOW_SPRITE: ImageBitmap by lazy {
    val n = 128
    val bmp = android.graphics.Bitmap.createBitmap(n, n, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    paint.shader = android.graphics.RadialGradient(
        n / 2f, n / 2f, n / 2f,
        intArrayOf(0xFFFFFFFF.toInt(), 0x8CFFFFFF.toInt(), 0x30FFFFFF, 0x0CFFFFFF, 0x00FFFFFF),
        floatArrayOf(0f, 0.1f, 0.32f, 0.62f, 1f),
        android.graphics.Shader.TileMode.CLAMP
    )
    canvas.drawCircle(n / 2f, n / 2f, n / 2f, paint)
    bmp.asImageBitmap()
}
private val GLOW_SRC_SIZE by lazy { IntSize(GLOW_SPRITE.width, GLOW_SPRITE.height) }

/** Additive soft glow of [radius] px around (x, y). */
internal fun DrawScope.glow(fx: Fx, x: Float, y: Float, radius: Float, alpha: Float) {
    val a = (alpha * fx.i).coerceIn(0f, 1f)
    if (a < 0.004f || radius < 1f) return
    val d = (radius * 2f).toInt()
    drawImage(
        GLOW_SPRITE, IntOffset.Zero, GLOW_SRC_SIZE,
        IntOffset((x - radius).toInt(), (y - radius).toInt()), IntSize(d, d),
        alpha = a, colorFilter = fx.tintFilter, blendMode = BlendMode.Plus
    )
}

internal class VignetteState {
    var w = -1f
    var h = -1f
    var brush: Brush? = null
}

private fun DrawScope.drawVignette(v: VignetteState) {
    if (v.brush == null || v.w != size.width || v.h != size.height) {
        v.w = size.width
        v.h = size.height
        v.brush = Brush.radialGradient(
            0f to Color.Transparent, 0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f),
            center = center, radius = hypot(v.w, v.h) / 2f
        )
    }
    drawRect(v.brush!!)
}

/** EFFECT SIZE applied to glyph-based concepts: 0.5..2 maps to 0.86..1.35 — text that scaled
 *  linearly with the slider turned into a billboard at 2x instead of just "bigger rain". */
internal fun textScale(sizeScale: Float): Float = 0.7f + 0.325f * sizeScale

internal const val HEX_CHARS = "0123456789ABCDEF"

// ============================================================ 1. NEURO LINKS ============================================================
// A cyberpunk neural net, deliberately calm: a slow-drifting web over a faint HUD dot grid. A few
// hub nodes carry rotating reticles and hex IDs. Every few seconds ONE hub fires a single slow
// cascade (two hops at most): packets travel the links, lighting each link they ride, and land
// with a ring and lock-on brackets. Now and then a node gets tagged.

private const val NEURO_HUBS = 5

internal class NeuroState {
    var w = -1f
    var h = -1f
    var s = -1f
    var n = 0
    var x = FloatArray(0)
    var y = FloatArray(0)
    var z = FloatArray(0)
    var vx = FloatArray(0)
    var vy = FloatArray(0)
    var flashT = FloatArray(0)
    var flashE = FloatArray(0)
    var lockT = FloatArray(0)
    var labels: List<TextLayoutResult> = emptyList()
    var grid: List<Offset> = emptyList()
    /** [from, to, startMs, durationMs, energy] */
    val signals = ArrayList<FloatArray>()
    var nextFire = 0f
    var lastScanY = 0f
    val seed = Random.nextInt(1 shl 20)
}

private fun DrawScope.drawNeuroLinks(st: NeuroState, fx: Fx, textMeasurer: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        val n = ((w * h) / (fx.dp * fx.dp) / 7500f).toInt().coerceIn(28, 64)
        st.n = n
        st.x = FloatArray(n) { Random.nextFloat() * w }
        st.y = FloatArray(n) { Random.nextFloat() * h }
        st.z = FloatArray(n) { if (it < NEURO_HUBS) 1f else 0.3f + Random.nextFloat() * 0.65f }
        st.vx = FloatArray(n)
        st.vy = FloatArray(n)
        st.flashT = FloatArray(n) { -1e9f }
        st.flashE = FloatArray(n)
        st.lockT = FloatArray(n) { -1e9f }
        val style = TextStyle(fontFamily = MonoFontFamily, fontSize = (8.5f * textScale(fx.s)).sp, color = Color.White)
        st.labels = List(NEURO_HUBS) {
            val id = buildString { repeat(4) { append(HEX_CHARS[Random.nextInt(16)]) } }
            textMeasurer.measure(AnnotatedString("0x$id"), style)
        }
        val gs = 26f * fx.dp
        st.grid = buildList {
            var gy = gs / 2f
            while (gy < h) {
                var gx = gs / 2f
                while (gx < w) { add(Offset(gx, gy)); gx += gs }
                gy += gs
            }
        }
        st.signals.clear()
        st.nextFire = t + 1500f
    }
    if (fx.rewound) {
        st.signals.clear()
        st.flashT.fill(-1e9f)
        st.lockT.fill(-1e9f)
        st.nextFire = t + 1500f
    }
    val n = st.n
    val link = 145f * fx.u
    val link2 = link * link
    val margin = link
    val dtS = fx.dt / 1000f

    // Drift: curl of a noise field — divergence-free, so nodes swirl without bunching.
    val flow = 1f / (260f * fx.dp)
    val ease = min(1f, dtS * 0.6f)
    for (k in 0 until n) {
        val nx = st.x[k] * flow
        val ny = st.y[k] * flow + t * 0.00003f
        val e = 0.05f
        val dndx = (valueNoise(nx + e, ny, st.seed) - valueNoise(nx - e, ny, st.seed)) / (2f * e)
        val dndy = (valueNoise(nx, ny + e, st.seed) - valueNoise(nx, ny - e, st.seed)) / (2f * e)
        val sp = 7f * fx.dp * (0.5f + st.z[k] * 0.7f)
        st.vx[k] += (dndy * sp - st.vx[k]) * ease
        st.vy[k] += (-dndx * sp - st.vy[k]) * ease
        st.x[k] += st.vx[k] * dtS
        st.y[k] += st.vy[k] * dtS
        if (st.x[k] < -margin) st.x[k] += w + 2 * margin else if (st.x[k] > w + margin) st.x[k] -= w + 2 * margin
        if (st.y[k] < -margin) st.y[k] += h + 2 * margin else if (st.y[k] > h + margin) st.y[k] -= h + 2 * margin
    }

    // HUD backdrop.
    drawPoints(st.grid, PointMode.Points, fx.c(0.06f), strokeWidth = 1.3f * fx.dp, cap = StrokeCap.Round)
    // Now and then a near node gets tagged with lock-on brackets (no sweeping scan line).
    val tagSlot = (t / 1400f).toInt()
    if (tagSlot.toFloat() != st.lastScanY) {
        st.lastScanY = tagSlot.toFloat()
        val k = (hash(tagSlot, 7, 3) * n).toInt().coerceIn(0, n - 1)
        if (st.z[k] > 0.55f) st.lockT[k] = t
    }

    // Idle links.
    for (a in 0 until n) {
        val ax = st.x[a]
        val ay = st.y[a]
        for (b in a + 1 until n) {
            val dx = ax - st.x[b]
            val dy = ay - st.y[b]
            val d2 = dx * dx + dy * dy
            if (d2 >= link2) continue
            val str = 1f - sqrt(d2) / link
            val depth = min(st.z[a], st.z[b])
            drawLine(fx.c(str * str * 0.24f * depth), Offset(ax, ay), Offset(st.x[b], st.y[b]), strokeWidth = (0.4f + 0.6f * depth) * fx.u)
        }
    }

    // Cascades: one hub at a time, a few nearest neighbors per hop, two hops max.
    fun fire(k: Int, from: Int, energy: Float) {
        if (from >= 0 && t - st.flashT[k] < 1500f) return
        st.flashT[k] = t
        st.flashE[k] = energy
        val fanOut = when {
            energy >= 0.9f -> 4
            energy >= 0.5f -> 2
            else -> 0
        }
        if (fanOut == 0) return
        val near = (0 until n)
            .filter { it != k && it != from }
            .map { j -> j to ((st.x[k] - st.x[j]).let { it * it } + (st.y[k] - st.y[j]).let { it * it }) }
            .filter { it.second < link2 }
            .sortedBy { it.second }
            .take(fanOut)
        for ((j, d2) in near) {
            if (st.signals.size >= 14) break
            st.signals.add(floatArrayOf(k.toFloat(), j.toFloat(), t, 150f + sqrt(d2) / (120f * fx.u) * 1000f, energy * 0.65f))
        }
    }
    if (t >= st.nextFire) {
        fire(Random.nextInt(NEURO_HUBS.coerceAtMost(n)), -1, 1f)
        st.nextFire = t + 3500f + Random.nextFloat() * 3000f
    }

    var idx = 0
    while (idx < st.signals.size) {
        val sg = st.signals[idx]
        val a = sg[0].toInt()
        val b = sg[1].toInt()
        val p = (t - sg[2]) / sg[3]
        val dx = st.x[b] - st.x[a]
        val dy = st.y[b] - st.y[a]
        if (dx * dx + dy * dy > link2 * 1.6f) {
            st.signals.removeAt(idx)
            continue
        }
        if (p >= 1f) {
            st.signals.removeAt(idx)
            fire(b, a, sg[4])
            continue
        }
        val e = sg[4]
        // The link being ridden lights up for the whole trip.
        drawLine(fx.c(0.3f * e), Offset(st.x[a], st.y[a]), Offset(st.x[b], st.y[b]), strokeWidth = 1.1f * fx.u)
        val px = st.x[a] + dx * p
        val py = st.y[a] + dy * p
        val q = max(0f, p - 0.25f)
        drawLine(fx.c(0.75f * e), Offset(st.x[a] + dx * q, st.y[a] + dy * q), Offset(px, py), strokeWidth = 1.7f * fx.u, cap = StrokeCap.Round)
        glow(fx, px, py, 14f * fx.u, 0.75f * e)
        drawCircle(fx.c(1f), 1.7f * fx.u, Offset(px, py))
        idx++
    }

    // Nodes.
    val bracketArm = 3f * fx.u
    for (k in 0 until n) {
        val x = st.x[k]
        val y = st.y[k]
        val z = st.z[k]
        val age = t - st.flashT[k]
        val f = st.flashE[k] * exp(-age / 900f)
        if (age in 0f..900f) {
            val q = age / 900f
            drawCircle(fx.c((1f - q) * 0.55f * st.flashE[k]), (4f + 20f * q) * fx.u, Offset(x, y), style = Stroke(1f * fx.u))
        }
        // Lock-on brackets: from a cascade hit, or a random tag.
        val lock = max(f, 0.6f * exp(-(t - st.lockT[k]) / 1100f))
        if (lock > 0.03f) {
            val br = (7f + 3f * z) * fx.u
            val col = fx.c(lock * 0.8f)
            for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
                val cx = x + sx * br
                val cy = y + sy * br
                drawLine(col, Offset(cx, cy), Offset(cx - sx * bracketArm, cy), strokeWidth = 1f * fx.u)
                drawLine(col, Offset(cx, cy), Offset(cx, cy - sy * bracketArm), strokeWidth = 1f * fx.u)
            }
        }
        if (k < NEURO_HUBS) {
            glow(fx, x, y, (20f + 22f * f) * fx.u, 0.2f + 0.6f * f)
            drawCircle(fx.c(0.28f + 0.5f * f), 7f * fx.u, Offset(x, y), style = Stroke(1f * fx.u))
            val rot = t * 0.025f * (if (k % 2 == 0) 1f else -1f) + k * 40f
            val r = 11f * fx.u
            for (m in 0 until 3) {
                drawArc(
                    fx.c(0.45f + 0.4f * f), startAngle = rot + m * 120f, sweepAngle = 48f, useCenter = false,
                    topLeft = Offset(x - r, y - r), size = Size(r * 2f, r * 2f), style = Stroke(1.2f * fx.u, cap = StrokeCap.Round)
                )
            }
            drawCircle(fx.c(0.95f), 2.4f * fx.u, Offset(x, y))
            val lx = x + 15f * fx.u
            val ly = y - 15f * fx.u
            drawLine(fx.c(0.3f), Offset(x + 8f * fx.u, y - 8f * fx.u), Offset(lx, ly), strokeWidth = 0.8f * fx.u)
            if (k < st.labels.size) {
                val label = st.labels[k]
                drawLine(fx.c(0.3f), Offset(lx, ly), Offset(lx + label.size.width, ly), strokeWidth = 0.8f * fx.u)
                drawText(label, color = fx.c(0.45f + 0.5f * f), topLeft = Offset(lx, ly - label.size.height))
            }
        } else {
            if (z > 0.75f || f > 0.03f) glow(fx, x, y, (7f * z + 18f * f) * fx.u, 0.08f * z + 0.7f * f)
            drawCircle(fx.c(0.2f + 0.5f * z + f), (0.8f + 1.3f * z) * fx.u * (1f + 0.6f * f), Offset(x, y))
        }
    }
}

// ============================================================ 2. CIRCUIT TRACE ============================================================
// A real-looking PCB: 45°-routed traces, vias, and a couple of chips with pins that traces fan out
// of. Packets run the traces with a glowing head and a fading tail and flash the via they land on.

internal class Trace(val path: Path, val length: Float, val end: Offset) {
    val measure = PathMeasure().also { it.setPath(path, false) }
    var head = 0f
    var speed = 0f
    var waitUntil = 0f
    var arrivedT = -1e9f
}

internal class CircuitState {
    var w = -1f
    var h = -1f
    var s = -1f
    var traces: List<Trace> = emptyList()
    val tracks = Path()
    val vias = Path()
    val chips = Path()
    val pins = Path()
    var padPts: List<Offset> = emptyList()
    val scratch = Path()
}

private val DIRS = arrayOf(
    intArrayOf(1, 0), intArrayOf(1, 1), intArrayOf(0, 1), intArrayOf(-1, 1),
    intArrayOf(-1, 0), intArrayOf(-1, -1), intArrayOf(0, -1), intArrayOf(1, -1)
)

private fun DrawScope.drawCircuitTrace(st: CircuitState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        st.tracks.reset(); st.vias.reset(); st.chips.reset(); st.pins.reset()
        val g = 22f * fx.u
        val cols = (w / g).toInt()
        val rows = (h / g).toInt()
        val ox = (w - cols * g) / 2f
        val oy = (h - rows * g) / 2f
        fun pt(cx: Int, cy: Int) = Offset(ox + cx * g, oy + cy * g)
        val traces = ArrayList<Trace>()
        val pads = ArrayList<Offset>()
        fun route(sx: Int, sy: Int, dir0: Int) {
            var cx = sx
            var cy = sy
            var d = dir0
            val pts = arrayListOf(pt(cx, cy))
            val segs = 3 + Random.nextInt(5)
            for (seg in 0 until segs) {
                val len = 2 + Random.nextInt(5)
                val nx = cx + DIRS[d][0] * len
                val ny = cy + DIRS[d][1] * len
                if (nx < 1 || nx >= cols || ny < 1 || ny >= rows) break
                cx = nx
                cy = ny
                pts += pt(cx, cy)
                d = (d + if (Random.nextBoolean()) 1 else 7) % 8
            }
            if (pts.size < 3) return
            val path = Path()
            pts.forEachIndexed { k, p -> if (k == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            st.tracks.addPath(path)
            val viaR = 3.2f * fx.u
            st.vias.addOval(Rect(pts.last(), viaR))
            pads += pts.first()
            pads += pts.last()
            val tr = Trace(path, PathMeasure().also { it.setPath(path, false) }.length, pts.last())
            tr.speed = (70f + Random.nextFloat() * 90f) * fx.u
            tr.waitUntil = t + Random.nextFloat() * 3000f
            traces += tr
        }
        // Chips, with traces fanning out of a few of their pins.
        repeat(if (cols > 12) 3 else 2) {
            val cw = 3 + Random.nextInt(3)
            val ch = 2 + Random.nextInt(3)
            if (cols - cw - 6 < 4 || rows - ch - 6 < 4) return@repeat
            val c0 = 3 + Random.nextInt(cols - cw - 6)
            val r0 = 3 + Random.nextInt(rows - ch - 6)
            val tl = pt(c0, r0)
            val br = pt(c0 + cw, r0 + ch)
            st.chips.addRect(Rect(tl, br))
            val pinLen = g * 0.45f
            for (cx in c0 + 1 until c0 + cw) {
                val top = pt(cx, r0)
                val bot = pt(cx, r0 + ch)
                st.pins.moveTo(top.x, top.y); st.pins.lineTo(top.x, top.y - pinLen)
                st.pins.moveTo(bot.x, bot.y); st.pins.lineTo(bot.x, bot.y + pinLen)
                if (Random.nextFloat() < 0.5f) route(cx, r0 - 1, 6)
                if (Random.nextFloat() < 0.5f) route(cx, r0 + ch + 1, 2)
            }
            for (cy in r0 + 1 until r0 + ch) {
                val l = pt(c0, cy)
                val r = pt(c0 + cw, cy)
                st.pins.moveTo(l.x, l.y); st.pins.lineTo(l.x - pinLen, l.y)
                st.pins.moveTo(r.x, r.y); st.pins.lineTo(r.x + pinLen, r.y)
                if (Random.nextFloat() < 0.5f) route(c0 - 1, cy, 4)
                if (Random.nextFloat() < 0.5f) route(c0 + cw + 1, cy, 0)
            }
        }
        val extra = (cols * rows / 16).coerceIn(10, 34)
        repeat(extra) { route(1 + Random.nextInt(max(1, cols - 1)), 1 + Random.nextInt(max(1, rows - 1)), Random.nextInt(4) * 2) }
        st.traces = traces
        st.padPts = pads
    }
    if (fx.rewound) st.traces.forEach { it.waitUntil = t; it.arrivedT = -1e9f }

    drawPath(st.tracks, fx.c(0.13f), style = Stroke(1.1f * fx.u, join = StrokeJoin.Round))
    drawPath(st.chips, fx.c(0.05f))
    drawPath(st.chips, fx.c(0.3f), style = Stroke(1f * fx.u))
    drawPath(st.pins, fx.c(0.28f), style = Stroke(1.4f * fx.u))
    drawPath(st.vias, fx.c(0.32f), style = Stroke(1.1f * fx.u))
    drawPoints(st.padPts, PointMode.Points, fx.c(0.4f), strokeWidth = 3f * fx.u, cap = StrokeCap.Square)

    val tail = 84f * fx.u
    for (tr in st.traces) {
        val fA = exp(-(t - tr.arrivedT) / 420f)
        if (fA > 0.02f) {
            glow(fx, tr.end.x, tr.end.y, 18f * fx.u, 0.7f * fA)
            drawCircle(fx.c(0.9f * fA), 2.4f * fx.u, tr.end)
        }
        if (t < tr.waitUntil) continue
        tr.head += tr.speed * fx.dt / 1000f
        if (tr.head >= tr.length) {
            tr.arrivedT = t
            tr.head = 0f
            tr.waitUntil = t + 400f + Random.nextFloat() * 2600f
            continue
        }
        val hd = tr.head
        for (seg in 0 until 3) {
            val a0 = hd - tail * (1f - seg / 3f)
            val a1 = hd - tail * (1f - (seg + 1) / 3f)
            if (a1 <= 0f) continue
            st.scratch.reset()
            tr.measure.getSegment(max(0f, a0), a1, st.scratch, true)
            drawPath(st.scratch, fx.c(0.14f + 0.26f * seg), style = Stroke((1.1f + 0.35f * seg) * fx.u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        val p = tr.measure.getPosition(hd)
        glow(fx, p.x, p.y, 11f * fx.u, 0.6f)
        drawCircle(fx.c(1f), 1.8f * fx.u, p)
    }
}

// ============================================================ 3. WARP TUNNEL ============================================================
// A hexagonal wireframe tunnel in real perspective: rings rush toward the camera, the far end
// bends slowly so the tunnel curves, the whole thing twists, and light streaks fly past.

private const val WARP_RINGS = 24
private const val WARP_SIDES = 6
private const val WARP_NEAR = 0.35f
private const val WARP_SPAN = 9f
private const val WARP_PARTICLES = 90

internal class WarpState {
    val z = FloatArray(WARP_RINGS)
    val order = IntArray(WARP_RINGS)
    val px = Array(WARP_RINGS) { FloatArray(WARP_SIDES) }
    val py = Array(WARP_RINGS) { FloatArray(WARP_SIDES) }
    val alpha = FloatArray(WARP_RINGS)
    var travel = 0f
    val path = Path()
    /** [angle, radiusFrac, z, speedMul] */
    val particles = Array(WARP_PARTICLES) {
        floatArrayOf(Random.nextFloat() * TWO_PI, 0.25f + Random.nextFloat() * 0.7f, WARP_NEAR + Random.nextFloat() * WARP_SPAN, 0.8f + Random.nextFloat() * 0.9f)
    }
}

private fun DrawScope.drawWarpTunnel(st: WarpState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    val dtS = fx.dt / 1000f
    st.travel = posMod(st.travel + dtS * 1.5f, WARP_SPAN)
    val radius = min(w, h) * 0.3f * fx.s
    val bx = sin(t * 0.00021f)
    val by = sin(t * 0.00016f + 1.3f)
    fun cxAt(z: Float): Float { val b = (z - WARP_NEAR) / WARP_SPAN; return w / 2f + w * 0.3f * b * b * bx }
    fun cyAt(z: Float): Float { val b = (z - WARP_NEAR) / WARP_SPAN; return h / 2f + h * 0.17f * b * b * by }
    fun twist(z: Float) = t * 0.00006f + z * 0.09f
    fun fog(z: Float): Float {
        val far = 1f - (z - WARP_NEAR) / WARP_SPAN
        return far.pow(1.6f) * smooth01((z - WARP_NEAR) / 0.45f)
    }

    for (k in 0 until WARP_RINGS) {
        val z = WARP_NEAR + posMod(k * WARP_SPAN / WARP_RINGS - st.travel, WARP_SPAN)
        st.z[k] = z
        st.alpha[k] = fog(z)
        val cx = cxAt(z)
        val cy = cyAt(z)
        val r = radius / z
        val tw = twist(z)
        for (j in 0 until WARP_SIDES) {
            val a = tw + j * TWO_PI / WARP_SIDES
            st.px[k][j] = cx + cos(a) * r
            st.py[k][j] = cy + sin(a) * r
        }
        st.order[k] = k
    }
    // Far to near.
    for (a in 1 until WARP_RINGS) {
        val v = st.order[a]
        var b = a - 1
        while (b >= 0 && st.z[st.order[b]] < st.z[v]) { st.order[b + 1] = st.order[b]; b-- }
        st.order[b + 1] = v
    }

    val vg = WARP_NEAR + WARP_SPAN * 0.55f
    glow(fx, cxAt(vg), cyAt(vg), 110f * fx.u, 0.12f)

    for (oi in 0 until WARP_RINGS) {
        val k = st.order[oi]
        val a = st.alpha[k]
        if (a < 0.01f) continue
        val nearness = 1f - (st.z[k] - WARP_NEAR) / WARP_SPAN
        st.path.reset()
        st.path.moveTo(st.px[k][0], st.py[k][0])
        for (j in 1 until WARP_SIDES) st.path.lineTo(st.px[k][j], st.py[k][j])
        st.path.close()
        drawPath(st.path, fx.c(0.55f * a), style = Stroke((0.5f + 1.4f * nearness) * fx.u, join = StrokeJoin.Round))
        if (oi + 1 < WARP_RINGS) {
            val k2 = st.order[oi + 1]
            if (st.z[k] > st.z[k2]) {
                val la = min(a, st.alpha[k2]) * 0.32f
                for (j in 0 until WARP_SIDES) {
                    drawLine(fx.c(la), Offset(st.px[k][j], st.py[k][j]), Offset(st.px[k2][j], st.py[k2][j]), strokeWidth = (0.5f + nearness) * fx.u)
                }
            }
        }
        // Vertex nodes catch the light on near rings.
        if (nearness > 0.55f) for (j in 0 until WARP_SIDES) drawCircle(fx.c(0.7f * a), (1f + 1.6f * nearness) * fx.u, Offset(st.px[k][j], st.py[k][j]))
    }

    for (p in st.particles) {
        p[2] -= dtS * 2.2f * p[3]
        if (p[2] < WARP_NEAR) {
            p[2] += WARP_SPAN
            p[0] = Random.nextFloat() * TWO_PI
        }
        val z = p[2]
        val z0 = min(WARP_NEAR + WARP_SPAN, z + 0.45f * p[3])
        val r1 = radius * p[1] / z
        val r0 = radius * p[1] / z0
        val a1 = p[0] + twist(z)
        val a0 = p[0] + twist(z0)
        val fa = fog(z)
        if (fa < 0.02f) continue
        val nearness = 1f - (z - WARP_NEAR) / WARP_SPAN
        drawLine(
            fx.c(0.75f * fa),
            Offset(cxAt(z0) + cos(a0) * r0, cyAt(z0) + sin(a0) * r0),
            Offset(cxAt(z) + cos(a1) * r1, cyAt(z) + sin(a1) * r1),
            strokeWidth = (0.6f + 1.6f * nearness) * fx.u, cap = StrokeCap.Round
        )
    }
}

// ============================================================ 4. SERVER GRID ============================================================
// A rack of status LEDs grouped into units: idle LEDs breathe, busy ones flicker in disk-activity
// bursts, a few burn steady, and a diagnostic sweep rolls down the rack lifting every row it passes.

internal class ServerState {
    var w = -1f
    var h = -1f
    var s = -1f
    var xs = FloatArray(0)
    var ys = FloatArray(0)
    var mode = IntArray(0)
    var ph = FloatArray(0)
    var per = FloatArray(0)
    var ledW = 0f
    var ledH = 0f
    val off = Path()
    val dividers = Path()
}

private fun DrawScope.drawServerGrid(st: ServerState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        st.ledW = 16f * fx.u
        st.ledH = 5f * fx.u
        val gx = 7f * fx.u
        val gy = 9f * fx.u
        val unitGap = 14f * fx.u
        val pad = 28f * fx.dp
        val cols = ((w - 2 * pad + gx) / (st.ledW + gx)).toInt().coerceAtLeast(1)
        val x0 = (w - (cols * (st.ledW + gx) - gx)) / 2f
        st.xs = FloatArray(cols) { x0 + it * (st.ledW + gx) }
        val ys = ArrayList<Float>()
        st.dividers.reset()
        var y = pad
        var r = 0
        while (y + st.ledH <= h - pad) {
            ys += y
            y += st.ledH + gy
            r++
            if (r % 4 == 0) {
                st.dividers.moveTo(x0 - 6f * fx.u, y + unitGap / 2f - gy / 2f)
                st.dividers.lineTo(w - x0 + 6f * fx.u, y + unitGap / 2f - gy / 2f)
                y += unitGap
            }
        }
        st.ys = ys.toFloatArray()
        val n = cols * st.ys.size
        st.mode = IntArray(n) {
            val v = Random.nextFloat()
            when {
                v < 0.5f -> 0
                v < 0.72f -> 1
                v < 0.93f -> 2
                else -> 3
            }
        }
        st.ph = FloatArray(n) { Random.nextFloat() * 10000f }
        st.per = FloatArray(n) { 1600f + Random.nextFloat() * 2600f }
        st.off.reset()
        for (ry in st.ys) for (cx in st.xs) st.off.addRect(Rect(cx, ry, cx + st.ledW, ry + st.ledH))
    }
    drawPath(st.off, fx.c(0.07f))
    drawPath(st.dividers, fx.c(0.08f), style = Stroke(1f * fx.dp))

    // A soft activity wave rolls diagonally through the racks now and then (no scan line).
    val wavePhase = t / 5200f
    val cols = st.xs.size
    val slot70 = (t / 70f).toInt()
    for (r in st.ys.indices) {
        val y = st.ys[r]
        for (c in 0 until cols) {
            val idx = r * cols + c
            val lift = (sin((wavePhase - (r * 0.11f + c * 0.07f)) * TWO_PI).coerceAtLeast(0f)).let { it * it * it * it } * 0.4f
            var b = when (st.mode[idx]) {
                1 -> (sin((t + st.ph[idx]) / st.per[idx] * TWO_PI) + 1f) * 0.35f
                2 -> {
                    val window = ((t + st.ph[idx]) / st.per[idx]).toInt()
                    if (hash(idx, window, 7) > 0.45f) (if (hash(idx, slot70, 3) > 0.5f) 1f else 0.15f) else 0.05f
                }
                3 -> 0.85f
                else -> 0f
            }
            b = (b + lift).coerceAtMost(1f)
            if (b < 0.03f) continue
            val x = st.xs[c]
            drawRect(fx.c(0.07f + b * 0.8f), Offset(x, y), Size(st.ledW, st.ledH))
            if (b > 0.8f) glow(fx, x + st.ledW / 2f, y + st.ledH / 2f, 12f * fx.u, (b - 0.6f) * 0.45f)
        }
    }
}

// ============================================================ 5. THREAT PING MAP ============================================================
// A dot-matrix map of procedurally generated land masses. Attacks launch from one point and arc
// across to another with a glowing head and fading trail, ending in an impact ring with target
// brackets — the classic SOC threat map.

internal class Attack(
    val ax: Float, val ay: Float, val cx: Float, val cy: Float, val bx: Float, val by: Float,
    val start: Float, val dur: Float
)

internal class ThreatState {
    var w = -1f
    var h = -1f
    var s = -1f
    var land: List<Offset> = emptyList()
    var sea: List<Offset> = emptyList()
    val attacks = ArrayList<Attack>()
    var nextAttack = 0f
    val seed = Random.nextInt(1 shl 20)
}

private fun DrawScope.drawThreatMap(st: ThreatState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        val sp = 9f * fx.u
        val cols = (w / sp).toInt()
        val rows = (h / sp).toInt()
        val ox = (w - (cols - 1) * sp) / 2f
        val oy = (h - (rows - 1) * sp) / 2f
        val scale = 1f / (150f * fx.dp)
        val values = FloatArray(cols * rows)
        for (r in 0 until rows) for (c in 0 until cols) {
            val x = ox + c * sp
            val y = oy + r * sp
            val edge = min(min(x, w - x), min(y, h - y)) / (60f * fx.dp)
            values[r * cols + c] = fbm(x * scale, y * scale, st.seed) - (1f - smooth01(edge)) * 0.25f
        }
        val threshold = values.sortedArray()[(values.size * 0.6f).toInt().coerceIn(0, values.size - 1)]
        val land = ArrayList<Offset>()
        val sea = ArrayList<Offset>()
        for (r in 0 until rows) for (c in 0 until cols) {
            val p = Offset(ox + c * sp, oy + r * sp)
            if (values[r * cols + c] > threshold) land += p else sea += p
        }
        st.land = land
        st.sea = sea
        st.attacks.clear()
        st.nextAttack = t
    }
    if (fx.rewound) {
        st.attacks.clear()
        st.nextAttack = t
    }
    drawPoints(st.sea, PointMode.Points, fx.c(0.07f), strokeWidth = 1.5f * fx.u, cap = StrokeCap.Round)
    drawPoints(st.land, PointMode.Points, fx.c(0.3f), strokeWidth = 2.1f * fx.u, cap = StrokeCap.Round)


    if (t >= st.nextAttack && st.land.size > 2 && st.attacks.size < 7) {
        val minD = min(w, h) * 0.3f
        repeat(8) {
            val a = st.land[Random.nextInt(st.land.size)]
            val b = st.land[Random.nextInt(st.land.size)]
            val d = hypot(b.x - a.x, b.y - a.y)
            if (d > minD) {
                val mx = (a.x + b.x) / 2f
                val my = (a.y + b.y) / 2f
                var nx = -(b.y - a.y) / d
                var ny = (b.x - a.x) / d
                if (ny > 0f) { nx = -nx; ny = -ny }
                st.attacks += Attack(a.x, a.y, mx + nx * d * 0.32f, my + ny * d * 0.32f, b.x, b.y, t, 900f + d / max(w, h) * 1000f)
                st.nextAttack = t + 450f + Random.nextFloat() * 900f
                return@repeat
            }
        }
        if (t >= st.nextAttack) st.nextAttack = t + 200f
    }

    st.attacks.removeAll { t - it.start > it.dur + 1100f }
    for (at in st.attacks) {
        val age = t - at.start
        val p = min(1f, age / at.dur)
        val fade = if (age <= at.dur) 1f else 1f - (age - at.dur) / 1100f
        fun bx(q: Float) = (1 - q) * (1 - q) * at.ax + 2 * (1 - q) * q * at.cx + q * q * at.bx
        fun by(q: Float) = (1 - q) * (1 - q) * at.ay + 2 * (1 - q) * q * at.cy + q * q * at.by
        // Launch pulse.
        if (age < 600f) {
            val q = age / 600f
            drawCircle(fx.c((1f - q) * 0.6f), (2f + 14f * q) * fx.u, Offset(at.ax, at.ay), style = Stroke(1.2f * fx.u))
        }
        val steps = 28
        var prevX = at.ax
        var prevY = at.ay
        for (k in 1..steps) {
            val q = p * k / steps
            val x = bx(q)
            val y = by(q)
            val trail = smooth01((q - (p - 0.4f)) / 0.4f)
            drawLine(fx.c((0.07f + 0.65f * trail) * fade), Offset(prevX, prevY), Offset(x, y), strokeWidth = (0.8f + 0.9f * trail) * fx.u, cap = StrokeCap.Round)
            prevX = x
            prevY = y
        }
        if (p < 1f) {
            glow(fx, prevX, prevY, 12f * fx.u, 0.7f)
            drawCircle(fx.c(1f), 1.8f * fx.u, Offset(prevX, prevY))
        } else {
            val q = ((age - at.dur) / 1100f).coerceIn(0f, 1f)
            val inv = 1f - q
            glow(fx, at.bx, at.by, 22f * fx.u * inv, 0.75f * inv)
            drawCircle(fx.c(inv * 0.6f), (3f + 42f * q) * fx.u, Offset(at.bx, at.by), style = Stroke(1.4f * fx.u))
            val bracket = inv * 14f * fx.u + 6f * fx.u
            val arm = 4f * fx.u
            val col = fx.c(inv * 0.9f)
            for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
                val cxb = at.bx + sx * bracket
                val cyb = at.by + sy * bracket
                drawLine(col, Offset(cxb, cyb), Offset(cxb - sx * arm, cyb), strokeWidth = 1f * fx.u)
                drawLine(col, Offset(cxb, cyb), Offset(cxb, cyb - sy * arm), strokeWidth = 1f * fx.u)
            }
            drawCircle(fx.c(inv), 2f * fx.u, Offset(at.bx, at.by))
        }
    }
}

// ============================================================ 6. SHARD DRIFT ============================================================
// Hexagonal shards rising through three depth planes, tumbling in 3D (they flatten edge-on and
// catch a glint when they turn face-on), swaying gently.

internal class ShardState {
    var w = -1f
    var h = -1f
    var n = 0
    var xf = FloatArray(0)
    var z = FloatArray(0)
    var sz = FloatArray(0)
    var ph = FloatArray(0)
    var spin = FloatArray(0)
    var tumble = FloatArray(0)
    var order = IntArray(0)
    val path = Path()
}

private fun DrawScope.drawShardDrift(st: ShardState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h) {
        st.w = w
        st.h = h
        val n = ((w * h) / (fx.dp * fx.dp) / 15000f).toInt().coerceIn(14, 32)
        st.n = n
        st.xf = FloatArray(n) { Random.nextFloat() }
        st.z = FloatArray(n) { 0.25f + Random.nextFloat() * 0.75f }
        st.sz = FloatArray(n) { 10f + Random.nextFloat() * 16f }
        st.ph = FloatArray(n) { Random.nextFloat() }
        st.spin = FloatArray(n) { (0.008f + Random.nextFloat() * 0.02f) * (if (Random.nextBoolean()) 1f else -1f) }
        st.tumble = FloatArray(n) { 0.0004f + Random.nextFloat() * 0.0009f }
        st.order = (0 until n).sortedBy { st.z[it] }.toIntArray()
    }
    val margin = 60f * fx.dp
    val travel = h + 2 * margin
    val edge = 90f * fx.dp
    for (k in st.order) {
        val z = st.z[k]
        val speed = (18f + 40f * z) * fx.dp
        val y = h + margin - posMod(t * speed / 1000f + st.ph[k] * travel, travel)
        val x = st.xf[k] * w + sin(t * 0.00035f + st.ph[k] * 11f) * 20f * fx.dp * z
        val fade = smooth01(y / edge) * smooth01((h - y) / edge)
        if (fade <= 0.01f) continue
        val r = st.sz[k] * fx.u * (0.45f + 0.75f * z)
        val tum = cos(t * st.tumble[k] + st.ph[k] * 9f)
        val sx = 0.12f + 0.88f * abs(tum)
        val rot = t * st.spin[k] * DEG + st.ph[k] * TWO_PI
        val cs = cos(rot)
        val sn = sin(rot)
        st.path.reset()
        for (v in 0 until 6) {
            val a = -PI.toFloat() / 2f + v * PI.toFloat() / 3f
            val lx = cos(a) * r * sx
            val ly = sin(a) * r
            val px = x + lx * cs - ly * sn
            val py = y + lx * sn + ly * cs
            if (v == 0) st.path.moveTo(px, py) else st.path.lineTo(px, py)
        }
        st.path.close()
        val face = 0.6f + 0.4f * sx
        drawPath(st.path, fx.c((0.04f + 0.08f * z) * fade * face))
        drawPath(st.path, fx.c((0.16f + 0.5f * z) * fade * face), style = Stroke((0.6f + 0.8f * z) * fx.dp, join = StrokeJoin.Round))
        val glint = ((sx - 0.92f) / 0.08f).coerceIn(0f, 1f)
        if (z > 0.55f && glint > 0f) glow(fx, x, y, r * 2.4f, 0.35f * glint * fade * z)
    }
}

// ============================================================ 7. CIPHER SCROLL ============================================================
// Full-screen rows of hex scrolling at their own speeds and depths. A decode band sweeps down the
// screen brightening what it passes, and random rows flash as they "decrypt".

internal class CipherRow(val layout: TextLayoutResult, val durationMs: Float, val reverse: Boolean, val base: Float) {
    var flashT = -1e9f
}

internal class CipherState {
    var rows: List<CipherRow> = emptyList()
    var w = -1f
    var h = -1f
    var s = -1f
    var nextFlash = 0f
}

private fun randomHexLine(len: Int): String = buildString {
    for (i in 0 until len) {
        append(HEX_CHARS[Random.nextInt(16)])
        if (i % 4 == 3) append(' ')
    }
}

private fun DrawScope.drawCipherScroll(st: CipherState, fx: Fx, textMeasurer: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.rows.isEmpty() || st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        val style = TextStyle(fontFamily = MonoFontFamily, fontSize = (11f * textScale(fx.s)).sp, color = Color.White)
        val lineH = textMeasurer.measure(AnnotatedString("0"), style).size.height.toFloat().coerceAtLeast(1f)
        val rowCount = ceil(h / lineH).toInt() + 1
        val bases = floatArrayOf(0.045f, 0.075f, 0.12f)
        st.rows = List(rowCount) { i ->
            val base = bases[Random.nextInt(3)]
            CipherRow(
                textMeasurer.measure(AnnotatedString(randomHexLine(240)), style),
                // Brighter (nearer) rows move faster.
                (40000f - base * 90000f) * (0.8f + Random.nextFloat() * 0.5f),
                i % 2 == 1, base
            )
        }
    }
    if (fx.rewound) {
        st.nextFlash = t
        st.rows.forEach { it.flashT = -1e9f }
    }
    if (t >= st.nextFlash && st.rows.isNotEmpty()) {
        st.rows[Random.nextInt(st.rows.size)].flashT = t
        st.nextFlash = t + 220f + Random.nextFloat() * 520f
    }
    val bandSpan = h + 300f * fx.dp
    val bandY = (t / 9000f % 1f) * bandSpan - 150f * fx.dp
    val bandW = 46f * fx.dp
    val edge = 70f * fx.dp
    st.rows.forEachIndexed { i, row ->
        val lh = row.layout.size.height.toFloat()
        val y = i * lh
        val textW = row.layout.size.width.toFloat()
        if (textW <= 0f) return@forEachIndexed
        val band = exp(-((y + lh / 2f - bandY) / bandW).let { it * it }) * 0.42f
        val flash = 0.55f * exp(-(t - row.flashT) / 550f)
        val edgeFade = smooth01((y + lh) / edge) * smooth01((h - y) / edge)
        val alpha = ((row.base + band + flash) * fx.i * edgeFade).coerceIn(0f, 1f)
        if (alpha < 0.01f) return@forEachIndexed
        val progress = (t % row.durationMs) / row.durationMs
        val rawX = -(progress * textW)
        var drawX = (if (row.reverse) rawX + textW else rawX) % textW
        if (drawX > 0f) drawX -= textW
        var cursor = drawX
        val color = fx.tint.copy(alpha = alpha)
        while (cursor < w) {
            drawText(row.layout, color = color, topLeft = Offset(cursor, y))
            cursor += textW
        }
    }
    drawLine(fx.c(0.35f), Offset(0f, bandY), Offset(w, bandY), strokeWidth = 1f * fx.dp)
    glow(fx, w / 2f, bandY, w * 0.45f, 0.05f)
}

// ============================================================ 8. STARFIELD DRIFT (fly-through) ============================================================
// A true 3D star flight: stars are points in space projected through a camera that slowly rolls
// and breathes its speed; near stars streak and glow, far ones twinkle.

internal class StarState {
    var w = -1f
    var h = -1f
    var n = 0
    var x = FloatArray(0)
    var y = FloatArray(0)
    var z = FloatArray(0)
    var tw = FloatArray(0)
}

private fun DrawScope.drawStarfield(st: StarState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h) {
        st.w = w
        st.h = h
        val n = ((w * h) / (fx.dp * fx.dp) / 1100f).toInt().coerceIn(180, 420)
        st.n = n
        st.x = FloatArray(n) { Random.nextFloat() * 2f - 1f }
        st.y = FloatArray(n) { Random.nextFloat() * 2f - 1f }
        st.z = FloatArray(n) { 0.03f + Random.nextFloat() * 0.97f }
        st.tw = FloatArray(n) { Random.nextFloat() * TWO_PI }
    }
    val cx = w / 2f
    val cy = h / 2f
    val f = max(w, h) * 0.55f
    val speed = 0.11f * (1f + 0.35f * sin(t * 0.00012f))
    val dz = speed * fx.dt / 1000f
    val roll = sin(t * 0.00004f) * 0.35f
    val cr = cos(roll)
    val sr = sin(roll)
    for (k in 0 until st.n) {
        st.z[k] -= dz
        var sx = st.x[k] / st.z[k] * f
        var sy = st.y[k] / st.z[k] * f
        if (st.z[k] <= 0.02f || abs(sx) > w * 0.6f + 20f || abs(sy) > h * 0.6f + 20f) {
            st.x[k] = Random.nextFloat() * 2f - 1f
            st.y[k] = Random.nextFloat() * 2f - 1f
            st.z[k] = 1f
            continue
        }
        val z0 = min(1f, st.z[k] + speed * 0.12f)
        var px = st.x[k] / z0 * f
        var py = st.y[k] / z0 * f
        val rx = sx * cr - sy * sr
        sy = sx * sr + sy * cr
        sx = rx
        val rpx = px * cr - py * sr
        py = px * sr + py * cr
        px = rpx
        val depth = 1f - st.z[k]
        val alpha = (0.12f + 0.88f * depth.pow(1.3f)) * (0.75f + 0.25f * sin(t * 0.004f + st.tw[k]))
        val r = (0.55f + 2.1f * depth * depth) * fx.u
        if (depth > 0.45f) drawLine(fx.c(alpha * 0.5f), Offset(cx + px, cy + py), Offset(cx + sx, cy + sy), strokeWidth = r * 1.1f, cap = StrokeCap.Round)
        if (depth > 0.8f) glow(fx, cx + sx, cy + sy, r * 5f, alpha * 0.3f)
        drawCircle(fx.c(alpha), r, Offset(cx + sx, cy + sy))
    }
}

// ============================================================ 9. HEX MESH ============================================================
// A honeycomb lit by a slowly wandering light, with activation waves spreading out across the cells
// and a few cells softly breathing on their own.

internal class HexMeshState {
    var w = -1f
    var h = -1f
    var s = -1f
    val mesh = Path()
    val unit = Path()
    var cx = FloatArray(0)
    var cy = FloatArray(0)
    /** [x, y, startMs] */
    val waves = ArrayList<FloatArray>()
    var nextWave = 0f
    /** [cellIndex, phaseMs, durationMs] */
    var blinks: List<FloatArray> = emptyList()
}

private fun hexPath(path: Path, cx: Float, cy: Float, w: Float, h: Float) {
    val hw = w / 2f
    val hh = h / 2f
    path.moveTo(cx, cy - hh)
    path.lineTo(cx + hw, cy - hh / 2f)
    path.lineTo(cx + hw, cy + hh / 2f)
    path.lineTo(cx, cy + hh)
    path.lineTo(cx - hw, cy + hh / 2f)
    path.lineTo(cx - hw, cy - hh / 2f)
    path.close()
}

private fun DrawScope.drawHexMesh(st: HexMeshState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        val cellW = 58f * fx.u
        val cellH = cellW * 2f / sqrt(3f)
        val cols = ceil(w / cellW).toInt() + 2
        val rows = ceil(h / (cellH * 0.75f)).toInt() + 2
        st.mesh.reset()
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        for (r in 0 until rows) for (c in 0 until cols) {
            val x = c * cellW + (if (r % 2 == 1) cellW / 2f else 0f) - cellW / 2f
            val y = r * cellH * 0.75f - cellH / 2f
            xs += x
            ys += y
            hexPath(st.mesh, x, y, cellW * 0.92f, cellH * 0.92f)
        }
        st.cx = xs.toFloatArray()
        st.cy = ys.toFloatArray()
        st.unit.reset()
        hexPath(st.unit, 0f, 0f, cellW * 0.92f, cellH * 0.92f)
        st.waves.clear()
        st.nextWave = t + 600f
        st.blinks = List(8) { floatArrayOf(Random.nextInt(xs.size).toFloat(), Random.nextFloat() * 6000f, 2400f + Random.nextFloat() * 2600f) }
    }
    if (fx.rewound) {
        st.waves.clear()
        st.nextWave = t
    }
    val lx = w * (0.5f + 0.38f * sin(t * 0.00011f))
    val ly = h * (0.5f + 0.38f * sin(t * 0.00007f + 1f))
    drawPath(
        st.mesh,
        Brush.radialGradient(0f to fx.c(0.32f), 0.4f to fx.c(0.11f), 1f to fx.c(0.04f), center = Offset(lx, ly), radius = max(w, h) * 0.75f),
        style = Stroke(1f * fx.u)
    )
    glow(fx, lx, ly, min(w, h) * 0.5f, 0.05f)

    if (t >= st.nextWave) {
        val k = Random.nextInt(st.cx.size)
        st.waves += floatArrayOf(st.cx[k], st.cy[k], t)
        st.nextWave = t + 2200f + Random.nextFloat() * 2400f
    }
    val maxD = hypot(w, h)
    val speed = 170f * fx.dp
    val width = 28f * fx.u
    st.waves.removeAll { (t - it[2]) / 1000f * speed > maxD }
    val stroke = Stroke(1.3f * fx.u)
    for (k in st.cx.indices) {
        var b = 0f
        for (wv in st.waves) {
            val r = (t - wv[2]) / 1000f * speed
            val d = hypot(st.cx[k] - wv[0], st.cy[k] - wv[1])
            val e = (d - r) / width
            b += exp(-e * e) * (1f - r / maxD).pow(1.5f)
        }
        for (bl in st.blinks) if (bl[0].toInt() == k) {
            val local = ((t + bl[1]) / bl[2]) % 1f
            b += sin(local * PI.toFloat()) * 0.8f
        }
        if (b < 0.03f) continue
        b = b.coerceAtMost(1f)
        translate(st.cx[k], st.cy[k]) {
            drawPath(st.unit, fx.c(b * 0.13f))
            drawPath(st.unit, fx.c(b * 0.6f), style = stroke)
        }
    }
    // Blinking cells move on only while dark, so none ever teleports mid-glow.
    for (bl in st.blinks) {
        val local = ((t + bl[1]) / bl[2]) % 1f
        if (local < 0.015f) bl[0] = Random.nextInt(st.cx.size).toFloat()
    }
}

// ============================================================ 10. RADAR SWEEP ============================================================
// A full PPI scope: range rings, bearing ticks, a smooth phosphor wedge trailing the sweep, and
// contacts that light up when the beam crosses them — moving ones leave a fading track and get
// bracketed.

internal class RadarState {
    var w = -1f
    var h = -1f
    var s = -1f
    val static = Path()
    val ticks = Path()
    var bx = FloatArray(0)
    var by = FloatArray(0)
    var vx = FloatArray(0)
    var vy = FloatArray(0)
    var lastHit = FloatArray(0)
    /** Previous 3 hit positions per contact: [x0,y0,x1,y1,x2,y2] */
    var hist = Array(0) { FloatArray(6) }
    var lastSweep = 0f
}

private fun DrawScope.drawRadarSweep(st: RadarState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    val cx = w / 2f
    val cy = h / 2f
    val maxR = hypot(w, h) / 2f
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        st.static.reset()
        st.ticks.reset()
        val step = min(w, h) * 0.2f * fx.s
        var r = step
        while (r < maxR) {
            st.static.addOval(Rect(Offset(cx, cy), r))
            r += step
        }
        st.static.moveTo(0f, cy); st.static.lineTo(w, cy)
        st.static.moveTo(cx, 0f); st.static.lineTo(cx, h)
        val tr = min(w, h) * 0.46f
        for (deg in 0 until 360 step 5) {
            val len = (if (deg % 30 == 0) 10f else 4f) * fx.u
            val a = deg * DEG
            st.ticks.moveTo(cx + cos(a) * tr, cy + sin(a) * tr)
            st.ticks.lineTo(cx + cos(a) * (tr - len), cy + sin(a) * (tr - len))
        }
        val n = ((w * h) / (fx.dp * fx.dp) / 28000f).toInt().coerceIn(9, 18)
        st.bx = FloatArray(n) { Random.nextFloat() * w }
        st.by = FloatArray(n) { Random.nextFloat() * h }
        // A third of the contacts are moving targets.
        st.vx = FloatArray(n) { if (it % 3 == 0) (Random.nextFloat() - 0.5f) * 30f * fx.dp else 0f }
        st.vy = FloatArray(n) { if (it % 3 == 0) (Random.nextFloat() - 0.5f) * 30f * fx.dp else 0f }
        st.lastHit = FloatArray(n) { -1e9f }
        st.hist = Array(n) { FloatArray(6) { -1f } }
    }
    val faint = fx.c(0.1f)
    drawPath(st.static, faint, style = Stroke(1f * fx.u))
    drawPath(st.ticks, fx.c(0.22f), style = Stroke(1f * fx.u))

    val sweep = (t * 0.072f) % 360f
    rotate(sweep, pivot = Offset(cx, cy)) {
        drawCircle(
            Brush.sweepGradient(0f to fx.c(0f), 0.8f to fx.c(0f), 0.97f to fx.c(0.16f), 1f to fx.c(0.3f), center = Offset(cx, cy)),
            radius = maxR, center = Offset(cx, cy)
        )
        drawLine(fx.c(0.14f), Offset(cx, cy), Offset(cx + maxR, cy), strokeWidth = 5f * fx.u)
        drawLine(fx.c(0.9f), Offset(cx, cy), Offset(cx + maxR, cy), strokeWidth = 1.3f * fx.u)
    }
    glow(fx, cx, cy, 16f * fx.u, 0.5f)

    val dtS = fx.dt / 1000f
    val last = st.lastSweep
    for (k in st.bx.indices) {
        st.bx[k] = posMod(st.bx[k] + st.vx[k] * dtS, w)
        st.by[k] = posMod(st.by[k] + st.vy[k] * dtS, h)
        val ang = posMod(atan2(st.by[k] - cy, st.bx[k] - cx) / DEG, 360f)
        val hit = !fx.rewound && fx.dt > 0f && (if (sweep >= last) ang > last && ang <= sweep else ang > last || ang <= sweep)
        if (hit) {
            val hs = st.hist[k]
            hs[4] = hs[2]; hs[5] = hs[3]
            hs[2] = hs[0]; hs[3] = hs[1]
            hs[0] = st.bx[k]; hs[1] = st.by[k]
            st.lastHit[k] = t
        }
        val age = t - st.lastHit[k]
        if (age < 0f || age > 5000f) continue
        val a = exp(-age / 1600f)
        val hs = st.hist[k]
        val x = hs[0]
        val y = hs[1]
        glow(fx, x, y, 12f * fx.u, a * 0.5f)
        drawCircle(fx.c(a * 0.95f), 2.4f * fx.u, Offset(x, y))
        drawCircle(fx.c(a * 0.35f), (3f + (1f - a) * 12f) * fx.u, Offset(x, y), style = Stroke(1f * fx.u))
        if (st.vx[k] != 0f) {
            for (m in 1..2) if (hs[m * 2] >= 0f) drawCircle(fx.c(a * 0.3f / m), 1.6f * fx.u, Offset(hs[m * 2], hs[m * 2 + 1]))
            val br = 9f * fx.u
            val arm = 3.5f * fx.u
            val col = fx.c(a * 0.7f)
            for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
                val bxp = x + sx * br
                val byp = y + sy * br
                drawLine(col, Offset(bxp, byp), Offset(bxp - sx * arm, byp), strokeWidth = 1f * fx.u)
                drawLine(col, Offset(bxp, byp), Offset(bxp, byp - sy * arm), strokeWidth = 1f * fx.u)
            }
        }
    }
    st.lastSweep = sweep
}

// ============================================================ 11. DATA RAIN ============================================================
// Two layers of falling hex — a smaller, dimmer, slower far layer behind the near one — with
// glowing, constantly re-rolling heads and smoothly fading trails.

internal class RainLayer(val scale: Float, val alpha: Float, val speedMul: Float, val glowHeads: Boolean) {
    var glyphs: List<TextLayoutResult> = emptyList()
    var cols = 0
    var rows = 0
    var cellW = 0f
    var cellH = 0f
    var xOff = 0f
    var chars = IntArray(0)
    var speeds = FloatArray(0)
    var phases = FloatArray(0)
    var trails = IntArray(0)
    var gaps = IntArray(0)
}

internal class RainState {
    val layers = arrayOf(RainLayer(0.72f, 0.42f, 0.6f, false), RainLayer(1f, 1f, 1f, true))
    var w = -1f
    var h = -1f
    var s = -1f
}

private fun DrawScope.drawDataRain(st: RainState, fx: Fx, textMeasurer: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        for ((li, l) in st.layers.withIndex()) {
            val style = TextStyle(fontFamily = MonoFontFamily, fontSize = (11f * textScale(fx.s) * l.scale).sp, color = Color.White)
            l.glyphs = HEX_CHARS.map { textMeasurer.measure(AnnotatedString(it.toString()), style) }
            val gw = l.glyphs[0].size.width.toFloat().coerceAtLeast(1f)
            val gh = l.glyphs[0].size.height.toFloat().coerceAtLeast(1f)
            l.cellW = gw * 1.7f
            l.cellH = gh * 0.95f
            l.xOff = if (li == 0) l.cellW / 2f else 0f
            l.cols = ceil(w / l.cellW).toInt()
            l.rows = ceil(h / l.cellH).toInt() + 1
            l.chars = IntArray(l.cols * l.rows) { Random.nextInt(16) }
            l.speeds = FloatArray(l.cols) { (5f + Random.nextFloat() * 9f) * l.speedMul }
            l.phases = FloatArray(l.cols) { Random.nextFloat() * 80f }
            l.trails = IntArray(l.cols) { 8 + Random.nextInt(14) }
            l.gaps = IntArray(l.cols) { Random.nextInt(max(1, l.rows / 3)) }
        }
    }
    for (l in st.layers) {
        // Mutation rate is per time, not per frame.
        repeat(1 + (fx.dt * 0.12f).toInt()) { l.chars[Random.nextInt(l.chars.size)] = Random.nextInt(16) }
        val rows = l.rows
        val slot = (t / 55f).toInt()
        for (c in 0 until l.cols) {
            val trail = l.trails[c]
            val cycle = rows + trail + l.gaps[c]
            val head = ((t / 1000f) * l.speeds[c] + l.phases[c]) % cycle - trail
            val headRow = floor(head).toInt()
            val x = l.xOff + c * l.cellW
            for (k in 0 until trail) {
                val row = headRow - k
                if (row < 0 || row >= rows) continue
                val y = row * l.cellH
                if (k == 0) {
                    val g = l.glyphs[(hash(c, slot, 5) * 16).toInt().coerceIn(0, 15)]
                    if (l.glowHeads) glow(fx, x + g.size.width / 2f, y + g.size.height / 2f, 11f * fx.u, 0.35f)
                    drawText(g, color = fx.c(l.alpha), topLeft = Offset(x, y))
                } else {
                    val fade = (1f - k / trail.toFloat()).pow(1.6f)
                    drawText(l.glyphs[l.chars[c * rows + row]], color = fx.c(fade * 0.6f * l.alpha), topLeft = Offset(x, y))
                }
            }
        }
    }
}

// ============================================================ 12. AURORA ============================================================
// Slow northern-light curtains: three soft ribbons that ripple and drift, brighter at their lower
// edge and fading upward, with a faint star dust behind them. (Replaced CRT SCANLINES.)

internal class CrtState

private fun DrawScope.drawCrtScanlines(@Suppress("UNUSED_PARAMETER") st: CrtState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    for (k in 0 until 40) {
        val sx = hash(k, 3, 91) * w
        val sy = hash(k, 4, 91) * h * 0.7f
        drawCircle(fx.c(0.05f + 0.08f * hash(k, 5, 91)), radius = 1.1f * fx.dp, center = Offset(sx, sy))
    }
    val step = 6f * fx.dp
    val path = Path()
    for (ribbon in 0 until 3) {
        val base = h * (0.32f + ribbon * 0.16f)
        val amp = (36f + ribbon * 14f) * fx.u
        val len = (150f + ribbon * 50f) * fx.u
        val speed = 0.00011f + ribbon * 0.00004f
        val alpha = 0.16f - ribbon * 0.035f
        // One smooth filled curtain per ribbon: lower edge follows the wave, the upper edge is the
        // same wave lifted by a shimmering height, filled with a soft fade upward.
        path.reset()
        val n = (w / step).toInt() + 2
        val ys = FloatArray(n)
        val ls = FloatArray(n)
        for (i in 0 until n) {
            val u = i * step / w
            ys[i] = base + sin(u * 5.3f + t * speed * 6f + ribbon * 1.7f) * amp + sin(u * 11.1f - t * speed * 9f) * amp * 0.35f
            ls[i] = len * (0.75f + 0.45f * valueNoise(u * 4f + ribbon * 3f, t * 0.00025f, 31 + ribbon))
        }
        path.moveTo(0f, ys[0])
        for (i in 1 until n) path.lineTo(i * step, ys[i])
        for (i in n - 1 downTo 0) path.lineTo(i * step, ys[i] - ls[i])
        path.close()
        drawPath(
            path,
            Brush.verticalGradient(0f to fx.c(0f), 0.8f to fx.c(alpha * 0.6f), 1f to fx.c(alpha), startY = base - amp - len * 1.2f, endY = base + amp)
        )
    }
}

// ============================================================ 13. HORIZON GRID ============================================================
// Retro-futurist perspective floor in true projection, a sliced wireframe sun sinking behind a
// drifting mountain ridge, the mirrored ceiling grid fading into the dark above.

internal class HorizonState {
    var w = -1f
    var h = -1f
    var s = -1f
    val floor = Path()
    val ceil = Path()
    var floorBrush: Brush? = null
    var ceilBrush: Brush? = null
    var lastTint = Color.Unspecified
    var lastI = -1f
    val ridge = Path()
    val ridgeFill = Path()
    val sun = Path()
    val seed = Random.nextInt(1 shl 20)
}

private fun DrawScope.drawHorizonGrid(st: HorizonState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    val cx = w / 2f
    val horizonY = h * 0.56f
    val f = h - horizonY
    val fc = horizonY * 0.9f
    if (st.w != w || st.h != h || st.s != fx.s || st.lastTint != fx.tint || st.lastI != fx.i) {
        st.w = w
        st.h = h
        st.s = fx.s
        st.lastTint = fx.tint
        st.lastI = fx.i
        st.floor.reset()
        st.ceil.reset()
        val bottomSpacing = 46f * fx.u
        val n = (w * 4f / bottomSpacing).toInt()
        for (j in -n..n) {
            val xb = cx + j * bottomSpacing
            st.floor.moveTo(xb, h); st.floor.lineTo(cx, horizonY)
            val xt = cx + j * bottomSpacing * fc / f
            st.ceil.moveTo(xt, horizonY - fc); st.ceil.lineTo(cx, horizonY)
        }
        st.floorBrush = Brush.verticalGradient(0f to fx.c(0f), 0.2f to fx.c(0.08f), 1f to fx.c(0.38f), startY = horizonY, endY = h)
        st.ceilBrush = Brush.verticalGradient(0f to fx.c(0.12f), 0.85f to fx.c(0.02f), 1f to fx.c(0f), startY = horizonY - fc, endY = horizonY)
    }
    val stroke = 1f * fx.u
    // Ceiling.
    drawPath(st.ceil, st.ceilBrush!!, style = Stroke(stroke))
    val rungDz = 0.5f
    val off = (t * 0.0011f) % rungDz
    var z = 0.6f + rungDz - off
    while (z < 30f) {
        val depth = 1f / z
        val a = (1f - z / 30f).pow(2f)
        val yc = horizonY - fc * depth
        if (yc > 0f) drawLine(fx.c(0.16f * a), Offset(0f, yc), Offset(w, yc), strokeWidth = stroke * (0.5f + depth))
        z += rungDz
    }
    // Sun: occludes the ceiling, sliced in its lower half.
    val sunR = min(w, h) * 0.27f
    val sunC = Offset(cx, horizonY - sunR * 0.62f)
    clipRect(bottom = horizonY) {
        glow(fx, sunC.x, sunC.y, sunR * 2.4f, 0.12f)
        drawCircle(LaunColors.bg, sunR, sunC)
        drawCircle(fx.c(0.05f), sunR, sunC)
        var sy = sunC.y - sunR * 0.15f
        var gap = 3f * fx.u
        var k = 0
        while (sy < horizonY) {
            val dy = sy - sunC.y
            val hc = sqrt(max(0f, sunR * sunR - dy * dy))
            val thick = (5f + k * 0.4f) * fx.u
            drawLine(fx.c(0.16f), Offset(sunC.x - hc, sy + thick / 2f), Offset(sunC.x + hc, sy + thick / 2f), strokeWidth = thick)
            sy += thick + gap
            gap += 1.4f * fx.u
            k++
        }
        drawCircle(fx.c(0.45f), sunR, sunC, style = Stroke(1.3f * fx.u))
    }
    // Mountain ridge, drifting slowly sideways.
    st.ridge.reset()
    st.ridgeFill.reset()
    val step = 7f * fx.dp
    val drift = t * 0.000012f
    var x = 0f
    st.ridgeFill.moveTo(0f, horizonY)
    while (x <= w + step) {
        val nx = x / (110f * fx.dp) + drift * 40f
        val ridgeH = (fbm(nx, 0.37f, st.seed).pow(1.8f) * 0.075f + 0.008f) * h
        val y = horizonY - ridgeH
        if (x == 0f) st.ridge.moveTo(x, y) else st.ridge.lineTo(x, y)
        st.ridgeFill.lineTo(x, y)
        x += step
    }
    st.ridgeFill.lineTo(w + step, horizonY)
    st.ridgeFill.close()
    drawPath(st.ridgeFill, LaunColors.bg)
    drawPath(st.ridgeFill, fx.c(0.03f))
    drawPath(st.ridge, fx.c(0.42f), style = Stroke(1.1f * fx.u, join = StrokeJoin.Round))
    // Floor.
    drawPath(st.floor, st.floorBrush!!, style = Stroke(stroke))
    z = 1f + rungDz - off
    while (z < 30f) {
        val depth = 1f / z
        val a = (1f - z / 30f).pow(2f)
        val yf = horizonY + f * depth
        drawLine(fx.c(0.5f * a * (0.3f + 0.7f * depth)), Offset(0f, yf), Offset(w, yf), strokeWidth = stroke * (0.5f + depth))
        z += rungDz
    }
    // Horizon glow.
    val glowH = 36f * fx.u
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 0.5f to fx.c(0.2f), 1f to Color.Transparent, startY = horizonY - glowH, endY = horizonY + glowH),
        topLeft = Offset(0f, horizonY - glowH), size = Size(w, glowH * 2f)
    )
    drawLine(fx.c(0.9f), Offset(0f, horizonY), Offset(w, horizonY), strokeWidth = 1.4f * fx.u)
}

// ============================================================ 14. WAVEFORM ============================================================
// A multi-channel oscilloscope with phosphor afterglow: an analog carrier, an AM-modulated channel
// with HF noise riding on it, and a digital bus — over a proper graticule.

internal class WaveState {
    var w = -1f
    var h = -1f
    var s = -1f
    val grat = Path()
    val ticks = Path()
    val paths = List(3) { Path() }
}

private fun DrawScope.drawWaveform(st: WaveState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t * 0.001f
    val cy = h / 2f
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        st.grat.reset()
        st.ticks.reset()
        val div = 52f * fx.u
        var gx = posMod(w / 2f, div)
        while (gx < w) { st.grat.moveTo(gx, 0f); st.grat.lineTo(gx, h); gx += div }
        var gy = posMod(cy, div)
        while (gy < h) { st.grat.moveTo(0f, gy); st.grat.lineTo(w, gy); gy += div }
        val minor = div / 5f
        var tx = posMod(w / 2f, minor)
        while (tx < w) { st.ticks.moveTo(tx, cy - 3f * fx.u); st.ticks.lineTo(tx, cy + 3f * fx.u); tx += minor }
        var ty = posMod(cy, minor)
        while (ty < h) { st.ticks.moveTo(w / 2f - 3f * fx.u, ty); st.ticks.lineTo(w / 2f + 3f * fx.u, ty); ty += minor }
    }
    drawPath(st.grat, fx.c(0.05f), style = Stroke(1f * fx.dp))
    drawPath(st.ticks, fx.c(0.13f), style = Stroke(1f * fx.dp))

    val step = 2.5f * fx.dp
    val k1 = 0.011f / fx.dp
    val amp = h * 0.075f * fx.s.coerceAtMost(1.4f)
    for (ch in 0 until 3) {
        val base = when (ch) { 0 -> cy; 1 -> cy - h * 0.24f; else -> cy + h * 0.24f }
        val path = st.paths[ch]
        path.reset()
        var x = 0f
        while (x <= w + step) {
            val v = when (ch) {
                0 -> (0.55f + 0.45f * sin(x * k1 * 0.21f - t * 0.7f)) * sin(x * k1 + t * 2.6f)
                1 -> sin(x * k1 * 1.7f - t * 1.9f) * (0.6f + 0.4f * sin(x * k1 * 0.3f + t * 0.5f)) * 0.8f +
                    sin(x * k1 * 19f + t * 23f) * 0.06f
                else -> tanh(7f * sin(x * k1 * 0.9f - t * 1.4f) * sin(x * k1 * 0.23f + t * 0.3f + 1f)) * 0.55f
            }
            val y = base + amp * v
            if (x == 0f) path.moveTo(x, y) else path.lineTo(x, y)
            x += step
        }
        val a = if (ch == 0) 0.6f else 0.38f
        drawPath(path, fx.c(a * 0.08f), style = Stroke(7f * fx.u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, fx.c(a * 0.2f), style = Stroke(2.6f * fx.u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, fx.c(a), style = Stroke(1f * fx.u, join = StrokeJoin.Round))
    }
    // Trigger cursor, with a glint where it crosses the main trace.
    val cursorX = ((fx.t * 0.00022f) % 1f) * w
    drawLine(fx.c(0.25f), Offset(cursorX, 0f), Offset(cursorX, h), strokeWidth = 1f * fx.dp)
    val vy = cy + amp * (0.55f + 0.45f * sin(cursorX * k1 * 0.21f - t * 0.7f)) * sin(cursorX * k1 + t * 2.6f)
    glow(fx, cursorX, vy, 14f * fx.u, 0.6f)
    drawCircle(fx.c(1f), 2f * fx.u, Offset(cursorX, vy))
}

// ============================================================ 15. DATA STREAM ============================================================
// Upward data packets in depth: near streaks are wider, faster and brighter with a glowing head;
// far ones are thin and faint. Tails fade smoothly instead of ending in a hard cut.

internal class StreamState {
    var w = -1f
    var h = -1f
    var n = 0
    var xf = FloatArray(0)
    var z = FloatArray(0)
    var len = FloatArray(0)
    var ph = FloatArray(0)
}

private fun DrawScope.drawDataStream(st: StreamState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h) {
        st.w = w
        st.h = h
        val n = ((w * h) / (fx.dp * fx.dp) / 4000f).toInt().coerceIn(50, 110)
        st.n = n
        st.xf = FloatArray(n) { Random.nextFloat() }
        st.z = FloatArray(n) { Random.nextFloat().pow(1.6f) }
        st.len = FloatArray(n) { 40f + Random.nextFloat() * 130f }
        st.ph = FloatArray(n) { Random.nextFloat() }
    }
    for (k in 0 until st.n) {
        val z = st.z[k]
        val len = st.len[k] * fx.u * (0.5f + z)
        val travel = h + len * 2f
        val speed = (70f + 280f * z) * fx.dp
        val yHead = h + len - posMod(t * speed / 1000f + st.ph[k] * travel, travel)
        val x = st.xf[k] * w
        val width = (0.6f + 1.8f * z) * fx.u
        val alpha = 0.12f + 0.55f * z
        for (seg in 0 until 4) {
            val a0 = seg / 4f
            val a1 = (seg + 1) / 4f
            drawLine(fx.c(alpha * (1f - a0) * (1f - a0) * 0.8f), Offset(x, yHead + len * a0), Offset(x, yHead + len * a1), strokeWidth = width)
        }
        if (z > 0.55f) glow(fx, x, yHead, 9f * fx.u * z, 0.5f * z)
        drawCircle(fx.c(alpha * 1.3f), width * 0.9f, Offset(x, yHead))
    }
}

// ============================================================ 16. BINARY NOISE ============================================================
// A sparse field of blinking bits, with a diagonal wave brightening whatever it passes and whole
// bytes occasionally lighting up together as eight bits in a row.

internal class BinaryCell(val x: Float, val y: Float, var bit: Int, val phase: Float, val durationMs: Float)

internal class BinaryState {
    var zero: TextLayoutResult? = null
    var one: TextLayoutResult? = null
    var cells: List<BinaryCell> = emptyList()
    var gw = 0f
    var gh = 0f
    var cols = 0
    var rows = 0
    /** [x, y, startMs, bits] */
    val bytes = ArrayList<FloatArray>()
    var nextByte = 0f
    var w = -1f
    var h = -1f
    var s = -1f
}

private fun DrawScope.drawBinaryNoise(st: BinaryState, fx: Fx, textMeasurer: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.cells.isEmpty() || st.w != w || st.h != h || st.s != fx.s) {
        st.w = w
        st.h = h
        st.s = fx.s
        val style = TextStyle(fontFamily = MonoFontFamily, fontSize = (10f * textScale(fx.s)).sp, color = Color.White)
        val zero = textMeasurer.measure(AnnotatedString("0"), style)
        st.zero = zero
        st.one = textMeasurer.measure(AnnotatedString("1"), style)
        st.gw = zero.size.width.toFloat().coerceAtLeast(1f) * 1.7f
        st.gh = zero.size.height.toFloat().coerceAtLeast(1f) * 1.5f
        st.cols = (w / st.gw).toInt().coerceAtLeast(1)
        st.rows = (h / st.gh).toInt().coerceAtLeast(1)
        val seen = HashSet<Int>()
        val cells = ArrayList<BinaryCell>()
        repeat(min(650, st.cols * st.rows / 2)) {
            val c = Random.nextInt(st.cols)
            val r = Random.nextInt(st.rows)
            if (seen.add(r * st.cols + c)) cells += BinaryCell(c * st.gw, r * st.gh, Random.nextInt(2), Random.nextFloat() * 5000f, 1400f + Random.nextFloat() * 3200f)
        }
        st.cells = cells
        st.bytes.clear()
        st.nextByte = t
    }
    if (fx.rewound) {
        st.bytes.clear()
        st.nextByte = t
    }
    val zero = st.zero ?: return
    val one = st.one ?: return
    val diag = w + h
    val bandPos = ((t * 0.00007f) % 1f) * diag * 1.4f - diag * 0.2f
    val bandW = 110f * fx.dp
    for (c in st.cells) {
        val local = ((t + c.phase) % c.durationMs) / c.durationMs
        if (local < 0.015f) c.bit = Random.nextInt(2)
        val a = sin(local * PI.toFloat())
        val d = (c.x + c.y - bandPos) / bandW
        val boost = exp(-d * d) * 0.5f
        val alpha = a * a * 0.4f + boost * (0.3f + 0.7f * a)
        if (alpha < 0.01f) continue
        drawText(if (c.bit == 0) zero else one, color = fx.c(alpha), topLeft = Offset(c.x, c.y))
    }
    if (t >= st.nextByte && st.cols > 9) {
        val col = Random.nextInt(st.cols - 8)
        st.bytes += floatArrayOf(col * st.gw, Random.nextInt(st.rows) * st.gh, t, Random.nextInt(256).toFloat())
        st.nextByte = t + 500f + Random.nextFloat() * 700f
    }
    st.bytes.removeAll { t - it[2] > 1100f }
    for (b in st.bytes) {
        val p = (t - b[2]) / 1100f
        val env = sin(p * PI.toFloat())
        val bits = b[3].toInt()
        for (k in 0 until 8) {
            val bit = (bits shr (7 - k)) and 1
            // Bits switch on left to right.
            val on = smooth01((p * 8f - k * 0.5f))
            drawText(if (bit == 0) zero else one, color = fx.c(0.95f * env * on), topLeft = Offset(b[0] + k * st.gw, b[1]))
        }
        glow(fx, b[0] + st.gw * 4f, b[1] + st.gh / 2f, st.gw * 5f, 0.12f * env)
    }
}

// ============================================================ 17. ORBITAL RINGS ============================================================
// A glowing core inside a set of real 3D orbits: each ring is inclined and precesses, the far half
// of every orbit is dim and passes behind the core, satellites shrink and fade going around the
// back and trail a short arc behind them.

internal class OrbitState {
    var w = -1f
    var h = -1f
    var rad = FloatArray(0)
    var incl = FloatArray(0)
    var node = FloatArray(0)
    var nodeSpeed = FloatArray(0)
    var satSpeed = FloatArray(0)
    var satPhase = FloatArray(0)
    var satCount = IntArray(0)
    val back = Path()
    val front = Path()
}

private const val ORBIT_TILT = 0.38f

private fun DrawScope.drawOrbitalRings(st: OrbitState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.rad.isEmpty()) {
        st.w = w
        st.h = h
        val n = 6
        st.rad = FloatArray(n) { 0.24f + it * 0.14f }
        st.incl = FloatArray(n) { (25f + Random.nextFloat() * 55f) * DEG }
        st.node = FloatArray(n) { Random.nextFloat() * TWO_PI }
        st.nodeSpeed = FloatArray(n) { (0.00003f + Random.nextFloat() * 0.00006f) * (if (it % 2 == 0) 1f else -1f) }
        st.satSpeed = FloatArray(n) { (0.00025f + Random.nextFloat() * 0.0005f) / (0.5f + it * 0.25f) }
        st.satPhase = FloatArray(n) { Random.nextFloat() * TWO_PI }
        st.satCount = IntArray(n) { 1 + Random.nextInt(3) }
    }
    val cx = w / 2f
    val cy = h / 2f
    val base = min(w, h) * 0.5f * fx.s
    val ct = cos(ORBIT_TILT)
    val stl = sin(ORBIT_TILT)

    // Projects angle [a] on ring [k] into (screenX, screenY, depth -1..1).
    fun project(k: Int, a: Float, out: FloatArray) {
        val r = base * st.rad[k]
        val x0 = cos(a)
        val y0 = sin(a)
        val ci = cos(st.incl[k])
        val si = sin(st.incl[k])
        val y1 = y0 * ci
        val z1 = y0 * si
        val nd = st.node[k] + t * st.nodeSpeed[k]
        val cn = cos(nd)
        val sn = sin(nd)
        val x2 = x0 * cn - y1 * sn
        val y2 = x0 * sn + y1 * cn
        val y3 = y2 * ct - z1 * stl
        val z3 = y2 * stl + z1 * ct
        out[0] = cx + x2 * r
        out[1] = cy + y3 * r
        out[2] = z3
    }

    val p = FloatArray(3)
    val q = FloatArray(3)
    val segs = 96
    st.back.reset()
    st.front.reset()
    for (k in st.rad.indices) {
        project(k, 0f, p)
        var prevFront = p[2] >= 0f
        (if (prevFront) st.front else st.back).moveTo(p[0], p[1])
        for (sgi in 1..segs) {
            project(k, sgi * TWO_PI / segs, q)
            val isFront = (p[2] + q[2]) >= 0f
            val target = if (isFront) st.front else st.back
            if (isFront != prevFront) target.moveTo(p[0], p[1])
            target.lineTo(q[0], q[1])
            prevFront = isFront
            p[0] = q[0]; p[1] = q[1]; p[2] = q[2]
        }
    }

    fun drawSatellites(frontPass: Boolean) {
        for (k in st.rad.indices) {
            val n = st.satCount[k]
            for (m in 0 until n) {
                val a = st.satPhase[k] + t * st.satSpeed[k] + m * TWO_PI / n
                project(k, a, p)
                if ((p[2] >= 0f) != frontPass) continue
                val df = (p[2] + 1f) / 2f
                // Trail.
                var lx = p[0]
                var ly = p[1]
                for (tr in 1..8) {
                    project(k, a - tr * 0.045f, q)
                    drawLine(fx.c((0.4f * df + 0.1f) * (1f - tr / 9f)), Offset(lx, ly), Offset(q[0], q[1]), strokeWidth = (1f + 1.2f * df) * fx.u, cap = StrokeCap.Round)
                    lx = q[0]
                    ly = q[1]
                }
                if (frontPass) glow(fx, p[0], p[1], (8f + 8f * df) * fx.u, 0.55f * df)
                drawCircle(fx.c(0.3f + 0.65f * df), (1.3f + 1.6f * df) * fx.u, Offset(p[0], p[1]))
            }
        }
    }

    drawPath(st.back, fx.c(0.08f), style = Stroke(0.8f * fx.u))
    drawSatellites(false)
    // Core sits between the back and front halves.
    val pulse = 1f + 0.12f * sin(t * 0.0016f)
    glow(fx, cx, cy, 80f * fx.u * pulse, 0.22f)
    glow(fx, cx, cy, 24f * fx.u * pulse, 0.55f)
    drawCircle(fx.c(0.12f), 16f * fx.u, Offset(cx, cy), style = Stroke(1f * fx.u))
    drawCircle(fx.c(0.06f), 32f * fx.u, Offset(cx, cy), style = Stroke(1f * fx.u))
    drawCircle(fx.c(0.95f), 3.5f * fx.u, Offset(cx, cy))
    drawPath(st.front, fx.c(0.3f), style = Stroke(1.1f * fx.u, join = StrokeJoin.Round))
    drawSatellites(true)
}

// ============================================================ 1. NEURO LINKS (calm) ============================================================
// Just the net: nodes drifting slowly in depth, faint links between near neighbours, and now and
// then a single small electric impulse jumping from one node to a neighbour, which lights up.
// No HUD, no labels, no cascades.

internal class NeuroCalmState {
    var w = -1f
    var h = -1f
    var n = 0
    var x = FloatArray(0)
    var y = FloatArray(0)
    var z = FloatArray(0)
    var vx = FloatArray(0)
    var vy = FloatArray(0)
    var lit = FloatArray(0)
    /** [from, to, startMs, seed] */
    val bolts = ArrayList<FloatArray>()
    var nextBolt = 0f
    val path = Path()
}

private fun DrawScope.drawNeuroCalm(st: NeuroCalmState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h) {
        st.w = w; st.h = h
        st.n = ((w * h) / (fx.dp * fx.dp * 15000f)).toInt().coerceIn(14, 34)
        val n = st.n
        st.x = FloatArray(n) { Random.nextFloat() * w }
        st.y = FloatArray(n) { Random.nextFloat() * h }
        st.z = FloatArray(n) { 0.35f + Random.nextFloat() * 0.65f }
        st.vx = FloatArray(n) { (Random.nextFloat() - 0.5f) * 9f * fx.dp }
        st.vy = FloatArray(n) { (Random.nextFloat() - 0.5f) * 9f * fx.dp }
        st.lit = FloatArray(n) { -1e9f }
        st.bolts.clear()
        st.nextBolt = t + 1500f
    }
    if (fx.rewound) { st.bolts.clear(); st.nextBolt = t + 1500f; st.lit.fill(-1e9f) }
    val n = st.n
    val dtS = fx.dt / 1000f
    val margin = 30f * fx.dp
    for (k in 0 until n) {
        // Slow drift; nearer nodes move a touch faster (parallax).
        st.x[k] += st.vx[k] * dtS * (0.6f + st.z[k])
        st.y[k] += st.vy[k] * dtS * (0.6f + st.z[k])
        if (st.x[k] < -margin) st.x[k] += w + 2 * margin else if (st.x[k] > w + margin) st.x[k] -= w + 2 * margin
        if (st.y[k] < -margin) st.y[k] += h + 2 * margin else if (st.y[k] > h + margin) st.y[k] -= h + 2 * margin
    }
    // Faint links between near neighbours.
    val linkD = 150f * fx.u
    for (a in 0 until n) for (b in a + 1 until n) {
        val dx = st.x[a] - st.x[b]
        val dy = st.y[a] - st.y[b]
        val d = kotlin.math.sqrt(dx * dx + dy * dy)
        if (d < linkD) {
            val al = (1f - d / linkD) * 0.10f * minOf(st.z[a], st.z[b]) * fx.i
            drawLine(fx.c(al), Offset(st.x[a], st.y[a]), Offset(st.x[b], st.y[b]), strokeWidth = 1f * fx.dp)
        }
    }
    // Now and then: one impulse to a neighbour. Few at once, long pauses.
    if (t >= st.nextBolt && st.bolts.size < 2) {
        st.nextBolt = t + 2600f + Random.nextFloat() * 3800f
        val a = Random.nextInt(n)
        var best = -1
        var bestD = Float.MAX_VALUE
        for (b in 0 until n) if (b != a) {
            val d = kotlin.math.hypot(st.x[a] - st.x[b], st.y[a] - st.y[b])
            if (d < linkD * 1.3f && d < bestD) { bestD = d; best = b }
        }
        if (best >= 0) { st.bolts += floatArrayOf(a.toFloat(), best.toFloat(), t, Random.nextFloat() * 1000f); st.lit[a] = t }
    }
    val boltMs = 420f
    val it = st.bolts.iterator()
    while (it.hasNext()) {
        val bolt = it.next()
        val a = bolt[0].toInt(); val b = bolt[1].toInt()
        val p = (t - bolt[2]) / boltMs
        if (p >= 1f) { st.lit[b] = t; it.remove(); continue }
        val ax = st.x[a]; val ay = st.y[a]; val bx = st.x[b]; val by = st.y[b]
        // A jagged bolt that grows from A to B; its zigzag re-rolls every 45 ms (crackle).
        val segs = 7
        val roll = ((t / 45f).toInt() + bolt[3].toInt())
        val nx = -(by - ay); val ny = bx - ax
        val nl = kotlin.math.hypot(nx, ny).coerceAtLeast(1f)
        st.path.reset()
        st.path.moveTo(ax, ay)
        val reach = minOf(1f, p * 1.6f)
        val fade = if (p > 0.6f) 1f - (p - 0.6f) / 0.4f else 1f
        for (s in 1..segs) {
            val f = s.toFloat() / segs * reach
            val jitter = if (s == segs && reach >= 1f) 0f else (hash(s, roll, 41) - 0.5f) * 14f * fx.u
            st.path.lineTo(ax + (bx - ax) * f + nx / nl * jitter, ay + (by - ay) * f + ny / nl * jitter)
        }
        drawPath(st.path, fx.c(0.18f * fade * fx.i), style = Stroke(4f * fx.dp, cap = StrokeCap.Round))
        drawPath(st.path, fx.c(0.85f * fade * fx.i), style = Stroke(1.2f * fx.dp, cap = StrokeCap.Round))
    }
    // Nodes, with a short glow after they fire or get hit.
    for (k in 0 until n) {
        val z = st.z[k]
        val since = t - st.lit[k]
        val flash = if (since in 0f..900f) 1f - since / 900f else 0f
        val r = (1.6f + 2.2f * z) * fx.u
        if (flash > 0f) glow(fx, st.x[k], st.y[k], r * 7f, 0.35f * flash * fx.i)
        drawCircle(fx.c((0.25f + 0.45f * z + 0.3f * flash) * fx.i.coerceAtMost(1.2f)), radius = r, center = Offset(st.x[k], st.y[k]))
    }
}
