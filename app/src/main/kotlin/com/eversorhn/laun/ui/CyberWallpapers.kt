package com.eversorhn.laun.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** The CYBER family — indices continue after the NEURO block (see BACKGROUND_ANIMATIONS). */
internal const val BG_CYBER_SKYLINE = 27
internal const val BG_CYBER_RAIN = 28
internal const val BG_CYBER_GLOBE = 29
internal const val BG_CYBER_EYE = 30

internal class CyberStates {
    val skyline by lazy { SkylineState() }
    val rain by lazy { NeonRainState() }
    val globe by lazy { GlobeState() }
    val eye by lazy { EyeState() }
}

internal fun DrawScope.drawCyberScene(kind: Int, st: CyberStates, fx: Fx): Boolean {
    when (kind) {
        BG_CYBER_SKYLINE -> drawSkyline(st.skyline, fx)
        BG_CYBER_RAIN -> drawNeonRain(st.rain, fx)
        BG_CYBER_GLOBE -> drawGlobe(st.globe, fx)
        BG_CYBER_EYE -> drawEye(st.eye, fx)
        else -> return false
    }
    return true
}

// ============================================================ MEGACITY ============================================================
// Three depth layers of towers along the bottom; windows switch on and off one by one, red aviation
// lights blink on the tallest roofs, and a slow corporate holo-glow drifts behind the skyline.

internal class SkylineState {
    var w = -1f; var h = -1f
    class Tower(val x: Float, val width: Float, val height: Float, val layer: Int, val seed: Int)
    val towers = ArrayList<Tower>()
}

private fun DrawScope.drawSkyline(st: SkylineState, fx: Fx) {
    val w = size.width; val h = size.height
    if (st.w != w || st.h != h) {
        st.w = w; st.h = h; st.towers.clear()
        val r = Random(42)
        for (layer in 0..2) {
            var x = -20f * fx.u
            while (x < w) {
                val tw = (22f + r.nextFloat() * 46f) * fx.u * (1f - layer * 0.18f)
                val th = h * (0.12f + r.nextFloat() * (0.22f + 0.12f * (2 - layer)))
                st.towers += SkylineState.Tower(x, tw, th, layer, r.nextInt())
                x += tw + (2f + r.nextFloat() * 10f) * fx.u
            }
        }
    }
    val t = fx.t
    // Holo-ad glow drifting slowly behind the city.
    glow(fx, w * (0.5f + 0.35f * sin(t * 0.00005f)), h * 0.62f, w * 0.45f, 0.10f)
    for (layer in 0..2) {
        val depth = 1f - layer * 0.3f
        for (tw in st.towers.filter { it.layer == layer }) {
            val top = h - tw.height * (0.7f + 0.3f * depth)
            drawRect(fx.c(0.05f + 0.06f * depth), Offset(tw.x, top), Size(tw.width, h - top))
            drawLine(fx.c(0.18f * depth), Offset(tw.x, top), Offset(tw.x + tw.width, top), strokeWidth = fx.u)
            // Windows: a sparse grid, each window with its own slow on/off rhythm.
            val cols = (tw.width / (6f * fx.u)).toInt().coerceAtLeast(1)
            val rows = ((h - top) / (9f * fx.u)).toInt()
            for (cx in 0 until cols) for (ry in 0 until rows step 1) {
                val hsh = hash(cx + tw.seed, ry, 7)
                if (hsh < 0.72f) continue
                val phase = ((t * 0.00012f + hsh * 13f) % 1f)
                if (phase < 0.25f) continue
                drawRect(fx.c((0.25f + 0.35f * hsh) * depth), Offset(tw.x + 2f * fx.u + cx * 6f * fx.u, top + 4f * fx.u + ry * 9f * fx.u), Size(2.2f * fx.u, 3f * fx.u))
            }
            if (layer == 0 && tw.height > h * 0.3f) {
                val on = ((t / 1400f + tw.seed % 7) % 1f) < 0.12f
                if (on) {
                    glow(fx, tw.x + tw.width / 2f, top - 3f * fx.u, 10f * fx.u, 0.8f)
                    drawCircle(androidx.compose.ui.graphics.Color(0xFFFF2D3C), 1.6f * fx.u, Offset(tw.x + tw.width / 2f, top - 3f * fx.u))
                }
            }
        }
    }
}

// ============================================================ NEON RAIN ============================================================
// Thin rain streaks falling at a slant in two depths; where they hit the bottom, small neon
// splashes ripple out. No horizontal bands, just drops.

internal class NeonRainState {
    var w = -1f; var h = -1f
    class Drop(var x: Float, var y: Float, val speed: Float, val len: Float, val z: Float)
    val drops = ArrayList<Drop>()
    class Splash(val x: Float, val t0: Float, val z: Float)
    val splashes = ArrayList<Splash>()
    val rnd = Random(9)
}

private fun DrawScope.drawNeonRain(st: NeonRainState, fx: Fx) {
    val w = size.width; val h = size.height
    if (st.w != w || st.h != h) {
        st.w = w; st.h = h; st.drops.clear()
        repeat(90) {
            val z = st.rnd.nextFloat()
            st.drops += NeonRainState.Drop(st.rnd.nextFloat() * w, st.rnd.nextFloat() * h, (0.5f + z) * 0.9f, (10f + 22f * z) * fx.u, z)
        }
    }
    val slant = 0.18f
    for (d in st.drops) {
        d.y += d.speed * fx.dt * fx.u
        d.x += d.speed * fx.dt * fx.u * slant
        if (d.y > h) {
            if (d.z > 0.55f && st.splashes.size < 30) st.splashes += NeonRainState.Splash(d.x, fx.t, d.z)
            d.y = -d.len; d.x = st.rnd.nextFloat() * (w + h * slant) - h * slant
        }
        drawLine(fx.c(0.12f + 0.4f * d.z), Offset(d.x, d.y), Offset(d.x - d.len * slant, d.y - d.len), strokeWidth = (0.6f + 0.8f * d.z) * fx.u, cap = StrokeCap.Round)
    }
    val it = st.splashes.iterator()
    while (it.hasNext()) {
        val s = it.next()
        val q = (fx.t - s.t0) / 600f
        if (q > 1f || q < 0f) { it.remove(); continue }
        drawOval(fx.c((1f - q) * 0.5f * s.z), Offset(s.x - 14f * q * fx.u, h - 6f * fx.u - 3f * q * fx.u), Size(28f * q * fx.u, 6f * q * fx.u), style = Stroke(fx.u))
    }
    glow(fx, w * 0.5f, h * 1.02f, w * 0.6f, 0.12f)
}

// ============================================================ HOLO GLOBE ============================================================
// A dotted wireframe planet turning slowly, with satellites on tilted orbits and the occasional
// data link arcing between two points on its surface.

internal class GlobeState {
    val rnd = Random(5)
    var linkA = Pair(0f, 0f); var linkB = Pair(1f, 0.5f); var linkT = -1e9f
}

private fun DrawScope.drawGlobe(st: GlobeState, fx: Fx) {
    val w = size.width; val h = size.height
    val c = Offset(w / 2f, h * 0.46f)
    val r = minOf(w, h) * 0.34f
    val rot = fx.t * 0.00012f
    fun project(lat: Float, lon: Float): Pair<Offset, Float> {
        val x = cos(lat) * sin(lon + rot); val y = sin(lat); val z = cos(lat) * cos(lon + rot)
        val tilt = 0.35f
        val yy = y * cos(tilt) - z * sin(tilt); val zz = y * sin(tilt) + z * cos(tilt)
        return Offset(c.x + x * r, c.y - yy * r) to zz
    }
    glow(fx, c.x, c.y, r * 1.3f, 0.12f)
    drawCircle(fx.c(0.2f), r, c, style = Stroke(fx.u))
    for (la in -5..5) for (lo in 0 until 36) {
        val (p, z) = project(la * 0.27f, lo * (TWO_PI / 36f))
        if (z < -0.05f) continue
        drawCircle(fx.c(0.12f + 0.45f * z), (0.6f + 0.7f * z) * fx.u, p)
    }
    // Satellites.
    for (k in 0..2) {
        val a = fx.t * (0.0004f + k * 0.00017f) + k * 2f
        val rr = r * (1.25f + k * 0.12f)
        val tilt = 0.5f + k * 0.45f
        val p = Offset(c.x + cos(a) * rr, c.y + sin(a) * rr * cos(tilt) * 0.4f)
        val front = sin(a) > 0
        drawCircle(fx.c(if (front) 0.9f else 0.3f), 1.8f * fx.u, p)
        if (front) glow(fx, p.x, p.y, 8f * fx.u, 0.5f)
    }
    // A data link every few seconds.
    if (fx.t - st.linkT > 4200f || fx.rewound) {
        st.linkT = fx.t
        st.linkA = Pair(st.rnd.nextFloat() * 1.6f - 0.8f, st.rnd.nextFloat() * TWO_PI)
        st.linkB = Pair(st.rnd.nextFloat() * 1.6f - 0.8f, st.rnd.nextFloat() * TWO_PI)
    }
    val q = (fx.t - st.linkT) / 2200f
    if (q in 0f..1f) {
        val (a, za) = project(st.linkA.first, st.linkA.second)
        val (b, zb) = project(st.linkB.first, st.linkB.second)
        if (za > 0f && zb > 0f) {
            val mid = Offset((a.x + b.x) / 2f + (c.x - (a.x + b.x) / 2f) * -0.6f, (a.y + b.y) / 2f + (c.y - (a.y + b.y) / 2f) * -0.6f)
            var prev = a
            val steps = 20
            val shown = (steps * (q * 1.6f).coerceAtMost(1f)).toInt()
            for (s in 1..shown) {
                val f = s / steps.toFloat()
                val p = Offset((1 - f) * (1 - f) * a.x + 2 * (1 - f) * f * mid.x + f * f * b.x, (1 - f) * (1 - f) * a.y + 2 * (1 - f) * f * mid.y + f * f * b.y)
                drawLine(fx.c(0.7f * (1f - q)), prev, p, strokeWidth = 1.2f * fx.u)
                prev = p
            }
            glow(fx, prev.x, prev.y, 10f * fx.u, 0.7f * (1f - q))
        }
    }
}

// ============================================================ CYBER EYE ============================================================
// A huge surveillance iris: segmented rings turning at different speeds, the pupil focusing and
// relaxing, now and then a quick "blink" that closes the rings in.

internal class EyeState

private fun DrawScope.drawEye(@Suppress("UNUSED_PARAMETER") st: EyeState, fx: Fx) {
    val w = size.width; val h = size.height
    val c = Offset(w / 2f, h * 0.45f)
    val base = minOf(w, h) * 0.42f
    val t = fx.t
    val blinkPhase = (t % 9000f) / 9000f
    val blink = if (blinkPhase > 0.94f) sin((blinkPhase - 0.94f) / 0.06f * Math.PI.toFloat()) else 0f
    val focus = 0.5f + 0.5f * sin(t * 0.0006f)
    glow(fx, c.x, c.y, base * 0.8f, 0.10f)
    for (k in 0 until 6) {
        val rr = base * (0.35f + k * 0.12f) * (1f - 0.5f * blink)
        val segs = 12 + k * 6
        val speed = (if (k % 2 == 0) 1f else -1f) * (0.004f + k * 0.0015f)
        val gapFrac = 0.35f + 0.1f * (k % 3)
        val sweep = 360f / segs * (1f - gapFrac)
        val start0 = t * speed
        for (sgm in 0 until segs) {
            if (hash(sgm, k, 3) < 0.18f) continue
            drawArc(
                fx.c(0.12f + 0.08f * (6 - k) * (0.6f + 0.4f * focus)), start0 + sgm * 360f / segs, sweep, false,
                topLeft = Offset(c.x - rr, c.y - rr), size = Size(rr * 2, rr * 2), style = Stroke((1f + (k % 2) * 1.5f) * fx.u)
            )
        }
    }
    // Pupil: focuses (small, bright) and relaxes (wide, dim).
    val pr = base * (0.12f + 0.1f * (1f - focus)) * (1f - 0.6f * blink)
    drawCircle(fx.c(0.5f + 0.4f * focus), pr, c, style = Stroke(1.5f * fx.u))
    glow(fx, c.x, c.y, pr * 1.6f, 0.35f + 0.4f * focus)
    drawCircle(fx.c(0.9f), 2f * fx.u, c)
}
