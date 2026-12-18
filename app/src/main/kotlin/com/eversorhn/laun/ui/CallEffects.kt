package com.eversorhn.laun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Call screen "avatar" effects — shown instead of (or without) a contact photo. No scan lines. */
val CALL_EFFECTS = listOf(
    "PULSE", "ORBIT", "RIPPLE", "NEURO", "HEX BLOOM",
    "WAVEFORM", "SPIRAL", "STARBURST", "HEARTBEAT", "PRISM",
    "SPARKS", "LOCK-ON", "IRIS", "PLASMA", "DNA",
    "ECHO", "VORTEX", "CONSTELLATION", "SIGNAL", "GLITCH"
)

/** Animated effect [index] in [color]; runs off the frame clock (works with animations disabled). */
@Composable
fun CallEffect(index: Int, color: Color, modifier: Modifier = Modifier) {
    val t = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameMillis { it }
        while (true) withFrameMillis { now -> t.floatValue = ((now - start) % 600_000L) / 1000f }
    }
    Canvas(modifier) { drawCallEffect(index.coerceIn(0, CALL_EFFECTS.size - 1), t.floatValue, color) }
}

private fun hexPath(c: Offset, r: Float, rot: Float = 0f): Path = Path().apply {
    for (k in 0..5) {
        val a = rot + (PI / 3 * k - PI / 2).toFloat()
        val p = Offset(c.x + cos(a) * r, c.y + sin(a) * r)
        if (k == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
    }
    close()
}

private fun noise(i: Int, j: Int): Float {
    var x = i * 374761393 + j * 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}

private fun DrawScope.drawCallEffect(kind: Int, t: Float, col: Color) {
    val c = center
    val r = size.minDimension / 2f
    val dp = density
    val tau = (2 * PI).toFloat()
    fun ring(rr: Float, a: Float, w: Float = 2f) = drawPath(hexPath(c, rr), col.copy(alpha = a.coerceIn(0f, 1f)), style = Stroke(w * dp))
    when (kind) {
        0 -> { // PULSE — breathing hex with soft halo
            val b = (sin(t * 2.4f) + 1f) / 2f
            for (k in 0..4) ring(r * (0.55f + k * 0.04f) * (0.95f + 0.05f * b), (0.5f - k * 0.1f) * (0.4f + 0.6f * b), 2f + k * 2f)
        }
        1 -> { // ORBIT — three dots circling a ring
            ring(r * 0.55f, 0.35f)
            for (k in 0..2) { val a = t * (1.2f + k * 0.4f) + k * 2.1f; val rr = r * (0.62f + k * 0.1f)
                drawCircle(col, 5f * dp, Offset(c.x + cos(a) * rr, c.y + sin(a) * rr)) }
        }
        2 -> { // RIPPLE — hex rings rolling outward
            for (k in 0..3) { val p = (t * 0.45f + k / 4f) % 1f; ring(r * (0.3f + 0.65f * p), 1f - p, 2.5f - 1.5f * p) }
        }
        3 -> { // NEURO — nodes on a circle linked, impulses jumping
            val n = 9
            val pts = List(n) { k -> val a = k * tau / n + sin(t * 0.3f + k) * 0.2f; val rr = r * (0.45f + 0.25f * noise(k, 1)); Offset(c.x + cos(a) * rr, c.y + sin(a) * rr) }
            for (a in 0 until n) for (b in a + 1 until n) if ((a + b) % 3 == 0) drawLine(col.copy(alpha = 0.18f), pts[a], pts[b], 1f * dp)
            pts.forEach { drawCircle(col.copy(alpha = 0.8f), 3.5f * dp, it) }
            val hop = (t * 1.3f).toInt(); val f = (t * 1.3f) % 1f; val a = hop % n; val b = (hop * 4 + 3) % n
            val p = Offset(pts[a].x + (pts[b].x - pts[a].x) * f, pts[a].y + (pts[b].y - pts[a].y) * f)
            drawCircle(col, 4.5f * dp, p)
        }
        4 -> { // HEX BLOOM — petals of small hexes opening and closing
            val o = (sin(t * 1.5f) + 1f) / 2f
            for (k in 0..5) { val a = k * tau / 6 - tau / 4; val d = r * (0.2f + 0.3f * o)
                drawPath(hexPath(Offset(c.x + cos(a) * d, c.y + sin(a) * d), r * 0.22f), col.copy(alpha = 0.55f), style = Stroke(2f * dp)) }
            drawPath(hexPath(c, r * 0.22f), col.copy(alpha = 0.9f), style = Stroke(2.5f * dp))
        }
        5 -> { // WAVEFORM — voice-like bars
            val bars = 17; val w = r * 1.4f / bars
            for (k in 0 until bars) { val h = r * (0.15f + 0.6f * ((sin(t * 6f + k * 0.7f) + sin(t * 3.7f + k * 1.3f)) / 4f + 0.5f)) * (1f - kotlin.math.abs(k - bars / 2f) / bars)
                val x = c.x - r * 0.7f + k * w + w / 2; drawLine(col, Offset(x, c.y - h / 2), Offset(x, c.y + h / 2), w * 0.55f, StrokeCap.Round) }
        }
        6 -> { // SPIRAL — rotating arms of dots
            for (arm in 0..2) for (k in 0..14) { val a = t * 0.8f + arm * tau / 3 + k * 0.32f; val rr = r * (0.1f + k * 0.055f)
                drawCircle(col.copy(alpha = 1f - k / 15f), (1.5f + k * 0.25f) * dp, Offset(c.x + cos(a) * rr, c.y + sin(a) * rr)) }
        }
        7 -> { // STARBURST — rays flaring
            for (k in 0 until 24) { val a = k * tau / 24 + t * 0.15f; val len = r * (0.35f + 0.4f * ((sin(t * 3f + k * 1.7f) + 1f) / 2f))
                drawLine(col.copy(alpha = 0.6f), Offset(c.x + cos(a) * r * 0.18f, c.y + sin(a) * r * 0.18f), Offset(c.x + cos(a) * len, c.y + sin(a) * len), 2f * dp, StrokeCap.Round) }
        }
        8 -> { // HEARTBEAT — double beat ring + ECG line
            val p = (t * 1.1f) % 1f
            val beat = (kotlin.math.max(0f, 1f - p / 0.12f) + kotlin.math.max(0f, 1f - kotlin.math.abs(p - 0.2f) / 0.1f)).coerceAtMost(1f)
            ring(r * (0.5f + 0.08f * beat), 0.4f + 0.6f * beat, 2.5f)
            val path = Path(); val w = r * 1.2f
            for (s in 0..60) { val x = s / 60f; val y = when { kotlin.math.abs(x - 0.5f) < 0.03f -> -0.6f; kotlin.math.abs(x - 0.55f) < 0.03f -> 0.4f; else -> 0f } * beat
                val px = c.x - w / 2 + x * w; val py = c.y + y * r * 0.3f; if (s == 0) path.moveTo(px, py) else path.lineTo(px, py) }
            drawPath(path, col.copy(alpha = 0.8f), style = Stroke(2f * dp))
        }
        9 -> { // PRISM — hue cycling hex outlines
            val hsv = FloatArray(3); android.graphics.Color.colorToHSV(android.graphics.Color.argb(255, (col.red * 255).toInt(), (col.green * 255).toInt(), (col.blue * 255).toInt()), hsv)
            for (k in 0..3) { val hue = (hsv[0] + t * 50f + k * 35f) % 360f
                drawPath(hexPath(c, r * (0.45f + k * 0.07f), t * 0.2f * (k + 1)), Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.7f, 1f))).copy(alpha = 0.7f - k * 0.12f), style = Stroke(2f * dp)) }
        }
        10 -> { // SPARKS — sparks spraying from a hex
            ring(r * 0.4f, 0.7f)
            for (k in 0 until 28) { val life = (t * 0.9f + noise(k, 2)) % 1f; val a = noise(k, 3) * tau; val d = r * (0.4f + 0.5f * life)
                drawCircle(col.copy(alpha = 1f - life), (2.5f - 1.8f * life) * dp, Offset(c.x + cos(a) * d, c.y + sin(a) * d)) }
        }
        11 -> { // LOCK-ON — brackets closing and rotating
            val close = 0.75f + 0.15f * sin(t * 2f); val arm = r * 0.22f; val h = r * close
            rotate(t * 20f, c) { for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, -1f to 1f, 1f to 1f)) {
                val p = Offset(c.x + sx * h, c.y + sy * h); drawLine(col, p, Offset(p.x - sx * arm, p.y), 2.5f * dp); drawLine(col, p, Offset(p.x, p.y - sy * arm), 2.5f * dp) } }
            drawCircle(col.copy(alpha = 0.6f), 4f * dp, c)
        }
        12 -> { // IRIS — opening aperture blades
            val o = (sin(t * 1.2f) + 1f) / 2f
            for (k in 0..5) { val a = k * tau / 6 + t * 0.3f; val p1 = Offset(c.x + cos(a) * r * 0.7f, c.y + sin(a) * r * 0.7f); val p2 = Offset(c.x + cos(a + 1.6f) * r * (0.1f + 0.4f * o), c.y + sin(a + 1.6f) * r * (0.1f + 0.4f * o))
                drawLine(col.copy(alpha = 0.7f), p1, p2, 2f * dp) }
            ring(r * 0.72f, 0.5f)
        }
        13 -> { // PLASMA — layered soft blobs
            for (k in 0..5) { val a = t * (0.4f + k * 0.13f) + k; val d = r * 0.25f * sin(t * 0.7f + k)
                drawCircle(col.copy(alpha = 0.12f), r * (0.3f + 0.08f * k), Offset(c.x + cos(a) * d, c.y + sin(a) * d)) }
        }
        14 -> { // DNA — double helix
            for (k in 0..22) { val y = c.y - r * 0.75f + k * r * 1.5f / 22; val ph = t * 2f + k * 0.45f; val x1 = c.x + sin(ph) * r * 0.35f; val x2 = c.x - sin(ph) * r * 0.35f
                if (k % 2 == 0) drawLine(col.copy(alpha = 0.25f), Offset(x1, y), Offset(x2, y), 1.5f * dp)
                drawCircle(col.copy(alpha = 0.5f + 0.5f * cos(ph)), 3f * dp, Offset(x1, y)); drawCircle(col.copy(alpha = 0.5f - 0.5f * cos(ph)), 3f * dp, Offset(x2, y)) }
        }
        15 -> { // ECHO — hex echoes trailing a rotation
            for (k in 0..6) drawPath(hexPath(c, r * 0.55f, t * 0.8f - k * 0.12f), col.copy(alpha = 0.7f / (k + 1)), style = Stroke(2f * dp))
        }
        16 -> { // VORTEX — rings tilting into a funnel
            for (k in 0..7) { val rr = r * (0.15f + k * 0.09f); val off = sin(t * 1.4f + k * 0.5f) * r * 0.05f
                drawOval(col.copy(alpha = 0.6f - k * 0.06f), Offset(c.x - rr + off, c.y - rr * 0.45f + k * 2f * dp), Size(rr * 2, rr * 0.9f), style = Stroke(1.8f * dp)) }
        }
        17 -> { // CONSTELLATION — twinkling stars linked
            val n = 12
            val pts = List(n) { k -> Offset(c.x + (noise(k, 5) - 0.5f) * r * 1.5f, c.y + (noise(k, 6) - 0.5f) * r * 1.5f) }
            for (k in 0 until n - 1) drawLine(col.copy(alpha = 0.15f), pts[k], pts[k + 1], 1f * dp)
            pts.forEachIndexed { k, p -> drawCircle(col.copy(alpha = 0.4f + 0.6f * ((sin(t * 2f + k * 1.9f) + 1f) / 2f)), 2.5f * dp, p) }
        }
        18 -> { // SIGNAL — antenna arcs pulsing outward
            drawCircle(col, 5f * dp, c)
            for (k in 0..3) { val p = (t * 0.7f + k / 4f) % 1f; val rr = r * (0.15f + 0.7f * p)
                drawArc(col.copy(alpha = 1f - p), -150f, 120f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(2.5f * dp))
                drawArc(col.copy(alpha = 1f - p), 30f, 120f, false, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), style = Stroke(2.5f * dp)) }
        }
        else -> { // GLITCH — hex tearing with RGB split
            val slot = (t * 12f).toInt(); val tear = noise(slot, 7) > 0.6f; val dx = if (tear) (noise(slot, 8) - 0.5f) * r * 0.25f else 0f
            drawPath(hexPath(Offset(c.x - dx, c.y), r * 0.55f), Color(0xFFFF2D3C).copy(alpha = 0.5f), style = Stroke(2f * dp))
            drawPath(hexPath(Offset(c.x + dx, c.y), r * 0.55f), Color(0xFF00E5FF).copy(alpha = 0.5f), style = Stroke(2f * dp))
            drawPath(hexPath(c, r * 0.55f), col, style = Stroke(2.5f * dp))
        }
    }
}
