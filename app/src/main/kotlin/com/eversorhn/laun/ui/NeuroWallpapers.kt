package com.eversorhn.laun.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.eversorhn.laun.ui.theme.MonoFontFamily
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * The NEURO family — nine variants of the neural-net background beyond the original NEURO LINKS
 * (HUB RETICLE). Prototyped in neurolinks-demo.html; each one here is a direct port of its demo
 * counterpart. Same rules as AnimatedWallpaper.kt: dp units via Fx.u, time-based motion, additive
 * glow, scene geometry built once per size change.
 */

internal const val BG_NEURO_SYNAPSE = 18
internal const val BG_NEURO_ROUTER = 19
internal const val BG_NEURO_CORTEX = 20
internal const val BG_NEURO_GLITCH = 21
internal const val BG_NEURO_TRACE = 22
internal const val BG_NEURO_ICE = 23
internal const val BG_NEURO_PARALLAX = 24
internal const val BG_NEURO_PULSE = 25
internal const val BG_NEURO_WIRE = 26

/** One holder for all nine; each scene is created the first time it's drawn. */
internal class NeuroVariantStates {
    val synapse by lazy { SynapseState() }
    val router by lazy { RouterState() }
    val cortex by lazy { CortexState() }
    val glitch by lazy { GlitchState() }
    val trace by lazy { TraceState() }
    val ice by lazy { IceState() }
    val parallax by lazy { ParallaxState() }
    val pulse by lazy { PulseState() }
    val wire by lazy { WireState() }
}

internal fun DrawScope.drawNeuroVariant(kind: Int, st: NeuroVariantStates, fx: Fx, tm: TextMeasurer) {
    when (kind) {
        BG_NEURO_SYNAPSE -> drawSynapse(st.synapse, fx)
        BG_NEURO_ROUTER -> drawRouter(st.router, fx, tm)
        BG_NEURO_CORTEX -> drawCortex(st.cortex, fx, tm)
        BG_NEURO_GLITCH -> drawGlitch(st.glitch, fx, tm)
        BG_NEURO_TRACE -> drawTrace(st.trace, fx, tm)
        BG_NEURO_ICE -> drawIce(st.ice, fx, tm)
        BG_NEURO_PARALLAX -> drawParallax(st.parallax, fx)
        BG_NEURO_PULSE -> drawPulse(st.pulse, fx)
        BG_NEURO_WIRE -> drawWire(st.wire, fx, tm)
    }
}

// ============================================================ SHARED NET ============================================================

internal class NetNode(var x: Float, var y: Float, var z: Float) {
    var vx = 0f
    var vy = 0f
    var flashT = -1e9f
    var flashE = 0f
    var lockT = -1e9f
}

internal class Signal(val a: Int, val b: Int, val start: Float, val dur: Float, val e: Float)

internal class Cascade {
    val signals = ArrayList<Signal>()
    var nextFire = 0f
}

private fun makeNodes(n: Int, w: Float, h: Float, zMin: Float) =
    List(n) { NetNode(Random.nextFloat() * w, Random.nextFloat() * h, zMin + Random.nextFloat() * (1f - zMin)) }

private fun density(fx: Fx, w: Float, h: Float, per: Float, lo: Int, hi: Int) =
    ((w * h) / (fx.u * fx.u) / per).toInt().coerceIn(lo, hi)

/** Curl-noise drift — divergence-free, so nodes swirl without clumping. Wraps well off-screen. */
private fun drift(nodes: List<NetNode>, fx: Fx, w: Float, h: Float, speedDp: Float, seed: Int, margin: Float) {
    val flow = 1f / (260f * fx.u)
    val dtS = fx.dt / 1000f
    val ease = min(1f, dtS * 0.6f)
    val e = 0.05f
    for (n in nodes) {
        val nx = n.x * flow
        val ny = n.y * flow + fx.t * 0.00003f
        val dndx = (valueNoise(nx + e, ny, seed) - valueNoise(nx - e, ny, seed)) / (2f * e)
        val dndy = (valueNoise(nx, ny + e, seed) - valueNoise(nx, ny - e, seed)) / (2f * e)
        val sp = speedDp * fx.u * (0.5f + 0.7f * n.z)
        n.vx += (dndy * sp - n.vx) * ease
        n.vy += (-dndx * sp - n.vy) * ease
        n.x += n.vx * dtS
        n.y += n.vy * dtS
        if (n.x < -margin) n.x += w + 2 * margin else if (n.x > w + margin) n.x -= w + 2 * margin
        if (n.y < -margin) n.y += h + 2 * margin else if (n.y > h + margin) n.y -= h + 2 * margin
    }
}

private fun DrawScope.netLinks(nodes: List<NetNode>, link: Float, fx: Fx, aMul: Float, u: Float = fx.u, boost: ((NetNode, NetNode) -> Float)? = null) {
    val l2 = link * link
    for (a in nodes.indices) {
        val A = nodes[a]
        for (b in a + 1 until nodes.size) {
            val B = nodes[b]
            val dx = A.x - B.x
            val dy = A.y - B.y
            val d2 = dx * dx + dy * dy
            if (d2 >= l2) continue
            val str = 1f - sqrt(d2) / link
            val depth = min(A.z, B.z)
            val extra = boost?.invoke(A, B) ?: 0f
            drawLine(fx.c(str * str * aMul * depth + extra), Offset(A.x, A.y), Offset(B.x, B.y), strokeWidth = (0.4f + 0.6f * depth) * u)
        }
    }
}

/** Flash node k and send packets to its nearest neighbors — [fan0] on the first hop, [fan1] on
 *  the second, none after that. A node that fired recently ignores incoming packets. */
private fun fireNode(
    nodes: List<NetNode>, c: Cascade, k: Int, from: Int, e: Float, t: Float, link2: Float, fx: Fx,
    speedDp: Float, fan0: Int = 4, fan1: Int = 2, maxSig: Int = 14
) {
    val n = nodes[k]
    if (from >= 0 && t - n.flashT < 1500f) return
    n.flashT = t
    n.flashE = e
    val fan = when {
        e >= 0.9f -> fan0
        e >= 0.5f -> fan1
        else -> 0
    }
    if (fan == 0) return
    val near = ArrayList<Pair<Int, Float>>()
    for (j in nodes.indices) {
        if (j == k || j == from) continue
        val dx = n.x - nodes[j].x
        val dy = n.y - nodes[j].y
        val d2 = dx * dx + dy * dy
        if (d2 < link2) near += j to d2
    }
    near.sortBy { it.second }
    for ((j, d2) in near.take(fan)) {
        if (c.signals.size >= maxSig) break
        c.signals += Signal(k, j, t, 150f + sqrt(d2) / (speedDp * fx.u) * 1000f, e * 0.65f)
    }
}

private inline fun stepSignals(
    nodes: List<NetNode>, c: Cascade, t: Float, link2: Float,
    onArrive: (Signal) -> Unit, draw: (Signal, NetNode, NetNode, Float) -> Unit
) {
    var i = c.signals.size - 1
    while (i >= 0) {
        if (i >= c.signals.size) { i--; continue }
        val s = c.signals[i]
        val A = nodes[s.a]
        val B = nodes[s.b]
        val dx = B.x - A.x
        val dy = B.y - A.y
        if (dx * dx + dy * dy > link2 * 1.6f) {
            c.signals.removeAt(i)
        } else {
            val p = (t - s.start) / s.dur
            if (p >= 1f) {
                c.signals.removeAt(i)
                onArrive(s)
            } else draw(s, A, B, p)
        }
        i--
    }
}

private fun DrawScope.packet(fx: Fx, A: NetNode, B: NetNode, p: Float, e: Float) {
    val dx = B.x - A.x
    val dy = B.y - A.y
    val q = max(0f, p - 0.25f)
    drawLine(fx.c(0.3f * e), Offset(A.x, A.y), Offset(B.x, B.y), strokeWidth = 1.1f * fx.u)
    drawLine(fx.c(0.75f * e), Offset(A.x + dx * q, A.y + dy * q), Offset(A.x + dx * p, A.y + dy * p), strokeWidth = 1.7f * fx.u, cap = StrokeCap.Round)
    glow(fx, A.x + dx * p, A.y + dy * p, 14f * fx.u, 0.75f * e)
    drawCircle(fx.c(1f), 1.7f * fx.u, Offset(A.x + dx * p, A.y + dy * p))
}

private fun DrawScope.flashRing(fx: Fx, n: NetNode, t: Float) {
    val age = t - n.flashT
    if (age in 0f..900f) {
        val q = age / 900f
        drawCircle(fx.c((1f - q) * 0.55f * n.flashE), (4f + 20f * q) * fx.u, Offset(n.x, n.y), style = Stroke(fx.u))
    }
}

private fun flashOf(n: NetNode, t: Float, decay: Float = 900f) = n.flashE * exp(-(t - n.flashT) / decay)

private fun DrawScope.brackets(fx: Fx, x: Float, y: Float, r: Float, arm: Float, alpha: Float) {
    if (alpha < 0.01f) return
    val col = fx.c(alpha)
    for (sx in intArrayOf(-1, 1)) for (sy in intArrayOf(-1, 1)) {
        val cx = x + sx * r
        val cy = y + sy * r
        drawLine(col, Offset(cx, cy), Offset(cx - sx * arm, cy), strokeWidth = fx.u)
        drawLine(col, Offset(cx, cy), Offset(cx, cy - sy * arm), strokeWidth = fx.u)
    }
}

private fun DrawScope.node(fx: Fx, n: NetNode, f: Float, u: Float = fx.u, alphaMul: Float = 1f) {
    if (n.z > 0.75f || f > 0.03f) glow(fx, n.x, n.y, (7f * n.z + 18f * f) * u, (0.08f * n.z + 0.7f * f) * alphaMul)
    drawCircle(fx.c((0.2f + 0.5f * n.z) * alphaMul + f), (0.8f + 1.3f * n.z) * u * (1f + 0.6f * f), Offset(n.x, n.y))
}

/** Mono HUD label. Alignment: 0 = left, 1 = center, 2 = right of [x]. */
private fun DrawScope.label(tm: TextMeasurer, fx: Fx, s: String, x: Float, y: Float, alpha: Float, sizeSp: Float = 8f, align: Int = 0) {
    if (alpha < 0.01f) return
    val layout = tm.measure(s, TextStyle(fontFamily = MonoFontFamily, fontSize = (sizeSp * textScale(fx.s)).sp, color = Color.White, textAlign = TextAlign.Start))
    val dx = when (align) {
        1 -> -layout.size.width / 2f
        2 -> -layout.size.width.toFloat()
        else -> 0f
    }
    drawText(layout, color = fx.c(alpha), topLeft = Offset(x + dx, y - layout.size.height))
}

internal class DotGrid {
    var key = ""
    var pts: List<Offset> = emptyList()
}

private fun DrawScope.dotGrid(g: DotGrid, fx: Fx, spacingDp: Float, alpha: Float) {
    val k = "${size.width}x${size.height}x${fx.u}"
    if (g.key != k) {
        g.key = k
        val gs = spacingDp * fx.u
        val w = size.width
        val h = size.height
        g.pts = buildList {
            var y = gs / 2f
            while (y < h) {
                var x = gs / 2f
                while (x < w) { add(Offset(x, y)); x += gs }
                y += gs
            }
        }
    }
    drawPoints(g.pts, PointMode.Points, fx.c(alpha), strokeWidth = 1.3f * fx.u, cap = StrokeCap.Round)
}

private fun hex4() = buildString { repeat(4) { append(HEX_CHARS[Random.nextInt(16)]) } }

// ============================================================ SYNAPSE BLOOM ============================================================
// Organic: cell bodies with dendrites, gently breathing curved axons, slow action potentials with
// a long light trail along the curve.

internal class SynapseState {
    var w = -1f
    var h = -1f
    var s = -1f
    var nodes: List<NetNode> = emptyList()
    /** Per node: [angle, length, curve] × count */
    var dend: List<FloatArray> = emptyList()
    val c = Cascade()
    val seed = Random.nextInt(1 shl 20)
    val path = Path()
}

private fun DrawScope.drawSynapse(st: SynapseState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        st.nodes = makeNodes(density(fx, w, h, 11000f, 20, 44), w, h, 0.35f)
        st.dend = st.nodes.map {
            val k = 4 + Random.nextInt(4)
            FloatArray(k * 3) { i -> when (i % 3) { 0 -> Random.nextFloat() * TWO_PI; 1 -> 8f + Random.nextFloat() * 16f; else -> (Random.nextFloat() - 0.5f) * 0.9f } }
        }
        st.c.signals.clear()
        st.c.nextFire = t + 1200f
    }
    if (fx.rewound) { st.c.signals.clear(); st.c.nextFire = t }
    val nodes = st.nodes
    val link = 150f * fx.u
    val link2 = link * link
    drift(nodes, fx, w, h, 5f, st.seed, link)

    fun ctrlX(A: NetNode, B: NetNode, ia: Int, ib: Int, out: FloatArray) {
        val mx = (A.x + B.x) / 2f
        val my = (A.y + B.y) / 2f
        val dx = B.x - A.x
        val dy = B.y - A.y
        val d = hypot(dx, dy).coerceAtLeast(1f)
        val k = sin(t * 0.00035f + hash(min(ia, ib), max(ia, ib), 3) * 20f) * 0.22f * d
        out[0] = mx - dy / d * k
        out[1] = my + dx / d * k
    }
    val cp = FloatArray(2)
    for (a in nodes.indices) for (b in a + 1 until nodes.size) {
        val A = nodes[a]
        val B = nodes[b]
        val d2 = (A.x - B.x) * (A.x - B.x) + (A.y - B.y) * (A.y - B.y)
        if (d2 >= link2) continue
        val str = 1f - sqrt(d2) / link
        val depth = min(A.z, B.z)
        ctrlX(A, B, a, b, cp)
        st.path.reset()
        st.path.moveTo(A.x, A.y)
        st.path.quadraticTo(cp[0], cp[1], B.x, B.y)
        drawPath(st.path, fx.c(str * str * 0.26f * depth), style = Stroke((0.5f + 0.9f * depth * str) * fx.u))
    }
    if (t >= st.c.nextFire) {
        val cands = nodes.indices.filter { nodes[it].z > 0.6f }
        if (cands.isNotEmpty()) fireNode(nodes, st.c, cands[Random.nextInt(cands.size)], -1, 1f, t, link2, fx, 85f, 3, 1)
        st.c.nextFire = t + 2600f + Random.nextFloat() * 2400f
    }
    stepSignals(nodes, st.c, t, link2, { s -> fireNode(nodes, st.c, s.b, s.a, s.e, t, link2, fx, 85f, 3, 1) }) { s, A, B, p ->
        ctrlX(A, B, s.a, s.b, cp)
        fun bx(q: Float) = (1 - q) * (1 - q) * A.x + 2 * (1 - q) * q * cp[0] + q * q * B.x
        fun by(q: Float) = (1 - q) * (1 - q) * A.y + 2 * (1 - q) * q * cp[1] + q * q * B.y
        var q0 = max(0f, p - 0.4f)
        var px = bx(q0)
        var py = by(q0)
        for (k in 1..12) {
            val q = max(0f, p - 0.4f + 0.4f * k / 12f)
            val x = bx(q)
            val y = by(q)
            val f = k / 12f
            drawLine(fx.c(f * f * 0.8f * s.e), Offset(px, py), Offset(x, y), strokeWidth = (0.8f + 1.2f * f) * fx.u, cap = StrokeCap.Round)
            px = x; py = y; q0 = q
        }
        glow(fx, px, py, 16f * fx.u, 0.8f * s.e)
        drawCircle(fx.c(1f), 1.8f * fx.u, Offset(px, py))
    }
    for ((i, n) in nodes.withIndex()) {
        val f = flashOf(n, t, 1300f)
        glow(fx, n.x, n.y, (14f * n.z + 30f * f) * fx.u, 0.1f * n.z + 0.55f * f)
        val d = st.dend[i]
        val col = fx.c((0.18f + 0.45f * f) * n.z)
        for (k in 0 until d.size / 3) {
            val a = d[k * 3] + sin(t * 0.0006f + d[k * 3] * 3f) * 0.12f
            val l = d[k * 3 + 1] * fx.u * (0.6f + 0.6f * n.z)
            val cc = d[k * 3 + 2]
            st.path.reset()
            st.path.moveTo(n.x, n.y)
            st.path.quadraticTo(n.x + cos(a + cc) * l * 0.6f, n.y + sin(a + cc) * l * 0.6f, n.x + cos(a) * l, n.y + sin(a) * l)
            drawPath(st.path, col, style = Stroke(0.8f * fx.u, cap = StrokeCap.Round))
        }
        drawCircle(fx.c(0.35f + 0.5f * n.z + f), (1.6f + 2.2f * n.z) * fx.u * (1f + 0.5f * f), Offset(n.x, n.y))
        drawCircle(fx.c(0.9f), 0.9f * fx.u, Offset(n.x, n.y))
    }
}

// ============================================================ GRID ROUTER ============================================================
// Netrunner map: routers on a grid, links in 45° PCB routing, packets walking hop by hop.

internal class RouterCell(val x: Float, val y: Float, val c: Int, val r: Int, val core: Boolean, val label: String) {
    var flashT = -1e9f
}

internal class RouterEdge(val pts: List<Offset>, val lens: FloatArray) {
    val len get() = lens.last()
    fun at(d0: Float, fwd: Boolean): Offset {
        val d = (if (fwd) d0 else len - d0).coerceIn(0f, len)
        var k = 1
        while (k < lens.size - 1 && lens[k] < d) k++
        val a = pts[k - 1]
        val b = pts[k]
        val seg = (lens[k] - lens[k - 1]).coerceAtLeast(0.001f)
        val q = (d - lens[k - 1]) / seg
        return Offset(a.x + (b.x - a.x) * q, a.y + (b.y - a.y) * q)
    }
}

internal class Hop(val to: Int, val e: RouterEdge, val fwd: Boolean)

internal class RouterPacket(var node: Int, var hops: Int) {
    var prev = -1
    var hop: Hop? = null
    var d = 0f
}

internal class RouterState {
    var w = -1f
    var h = -1f
    var s = -1f
    var cells: List<RouterCell> = emptyList()
    var adj: List<MutableList<Hop>> = emptyList()
    val edgesPath = Path()
    var gridPts: List<Offset> = emptyList()
    val packets = ArrayList<RouterPacket>()
    var nextSpawn = 0f
}

private fun DrawScope.drawRouter(st: RouterState, fx: Fx, tm: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        val g = 30f * fx.u
        val cols = (w / g).toInt()
        val rows = (h / g).toInt()
        val ox = (w - (cols - 1) * g) / 2f
        val oy = (h - (rows - 1) * g) / 2f
        fun p(c: Int, r: Int) = Offset(ox + c * g, oy + r * g)
        st.gridPts = buildList { for (c in 0 until cols) for (r in 0 until rows) add(p(c, r)) }
        val taken = HashSet<Long>()
        val cells = ArrayList<RouterCell>()
        val target = (cols * rows * 0.07f).toInt()
        var tries = 0
        while (cells.size < target && tries++ < 4000 && cols > 2 && rows > 3) {
            val c = 1 + Random.nextInt(cols - 2)
            val r = 2 + Random.nextInt(rows - 3)
            var ok = true
            for (dc in -1..1) for (dr in -1..1) if (((c + dc).toLong() shl 32 or (r + dr).toLong()) in taken) ok = false
            if (!ok) continue
            taken += (c.toLong() shl 32 or r.toLong())
            val pt = p(c, r)
            cells += RouterCell(pt.x, pt.y, c, r, Random.nextFloat() < 0.22f, "R-" + (cells.size + 1).toString().padStart(2, '0'))
        }
        val adj = List(cells.size) { mutableListOf<Hop>() }
        st.edgesPath.reset()
        cells.forEachIndexed { i, A ->
            cells.indices.filter { it != i }
                .map { j -> j to abs(A.c - cells[j].c) + abs(A.r - cells[j].r) }
                .filter { it.second <= 7 }
                .sortedBy { it.second }
                .take(3)
                .forEach { (j, _) ->
                    if (adj[i].any { it.to == j }) return@forEach
                    val B = cells[j]
                    val dc = B.c - A.c
                    val dr = B.r - A.r
                    val ad = min(abs(dc), abs(dr))
                    val straight = max(abs(dc), abs(dr)) - ad
                    val s1 = straight / 2
                    val sc = dc.sign
                    val sr = dr.sign
                    var c = A.c
                    var r = A.r
                    val gp = arrayListOf(p(c, r))
                    if (abs(dc) > abs(dr)) c += sc * s1 else r += sr * s1
                    gp += p(c, r)
                    c += sc * ad; r += sr * ad
                    gp += p(c, r)
                    gp += p(B.c, B.r)
                    val lens = FloatArray(gp.size)
                    for (k in 1 until gp.size) lens[k] = lens[k - 1] + hypot(gp[k].x - gp[k - 1].x, gp[k].y - gp[k - 1].y)
                    val e = RouterEdge(gp, lens)
                    gp.forEachIndexed { k, o -> if (k == 0) st.edgesPath.moveTo(o.x, o.y) else st.edgesPath.lineTo(o.x, o.y) }
                    adj[i] += Hop(j, e, true)
                    adj[j] += Hop(i, e, false)
                }
        }
        st.cells = cells
        st.adj = adj
        st.packets.clear()
        st.nextSpawn = t + 600f
    }
    if (fx.rewound) { st.packets.clear(); st.nextSpawn = t }
    drawPoints(st.gridPts, PointMode.Points, fx.c(0.05f), strokeWidth = 1.2f * fx.u, cap = StrokeCap.Square)
    drawPath(st.edgesPath, fx.c(0.15f), style = Stroke(fx.u, join = StrokeJoin.Round))
    if (t >= st.nextSpawn && st.packets.size < 4 && st.cells.isNotEmpty()) {
        val start = Random.nextInt(st.cells.size)
        if (st.adj[start].isNotEmpty()) st.packets += RouterPacket(start, 3 + Random.nextInt(3))
        st.nextSpawn = t + 1800f + Random.nextFloat() * 1600f
    }
    val tail = 50f * fx.u
    val it = st.packets.iterator()
    while (it.hasNext()) {
        val pk = it.next()
        if (pk.hop == null) {
            val opts = st.adj[pk.node].filter { o -> o.to != pk.prev }
            if (opts.isEmpty() || pk.hops <= 0) { it.remove(); continue }
            pk.hop = opts[Random.nextInt(opts.size)]
            pk.d = 0f
        }
        val hop = pk.hop!!
        pk.d += 95f * fx.u * fx.dt / 1000f
        if (pk.d >= hop.e.len) {
            pk.prev = pk.node
            pk.node = hop.to
            st.cells[pk.node].flashT = t
            pk.hop = null
            pk.hops--
            continue
        }
        hop.e.pts.forEachIndexed { k, o -> if (k > 0) drawLine(fx.c(0.35f), hop.e.pts[k - 1], o, strokeWidth = 1.3f * fx.u) }
        var prev = hop.e.at(max(0f, pk.d - tail), hop.fwd)
        for (k in 1..8) {
            val cur = hop.e.at(max(0f, pk.d - tail * (1f - k / 8f)), hop.fwd)
            drawLine(fx.c((k / 8f) * (k / 8f) * 0.85f), prev, cur, strokeWidth = 1.8f * fx.u, cap = StrokeCap.Round)
            prev = cur
        }
        glow(fx, prev.x, prev.y, 14f * fx.u, 0.75f)
        drawCircle(fx.c(1f), 1.8f * fx.u, prev)
    }
    for (n in st.cells) {
        val f = exp(-(t - n.flashT) / 800f)
        if (f > 0.02f) {
            glow(fx, n.x, n.y, 18f * fx.u, 0.6f * f)
            brackets(fx, n.x, n.y, 9f * fx.u, 3f * fx.u, 0.8f * f)
        }
        val s = (if (n.core) 3.4f else 2.4f) * fx.u
        drawRect(fx.c(if (n.core) 0.85f else 0.5f), Offset(n.x - s, n.y - s), Size(2 * s, 2 * s))
        if (n.core) {
            rotate(45f + t * 0.0003f / DEG, pivot = Offset(n.x, n.y)) {
                drawRect(fx.c(0.45f), Offset(n.x - 7f * fx.u, n.y - 7f * fx.u), Size(14f * fx.u, 14f * fx.u), style = Stroke(fx.u))
            }
            label(tm, fx, n.label, n.x + 11f * fx.u, n.y - 6f * fx.u, 0.45f + 0.5f * f)
        }
    }
}

// ============================================================ DEPTH CORTEX ============================================================
// A brain-globe in real 3D: the net slowly rotates, back side dim, front bright, pulses through space.

internal class CortexPoint(val x: Float, val y: Float, val z: Float) {
    var sx = 0f
    var sy = 0f
    var sz = 0f
    var s = 1f
    var flashT = -1e9f
    var flashE = 0f
}

internal class CortexSignal(val a: Int, val b: Int, val start: Float, val dur: Float, val e: Float)

internal class CortexState {
    var w = -1f
    var h = -1f
    var s = -1f
    var pts: List<CortexPoint> = emptyList()
    var pairs: List<FloatArray> = emptyList()
    var adj: List<List<Pair<Int, Float>>> = emptyList()
    val sigs = ArrayList<CortexSignal>()
    var nextFire = 0f
    var r = 0f
}

private fun DrawScope.drawCortex(st: CortexState, fx: Fx, tm: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        val R = min(w, h) * 0.36f * fx.s.coerceAtMost(1.25f)
        st.r = R
        st.pts = List(110) {
            var x: Float; var y: Float; var z: Float
            do { x = Random.nextFloat() * 2 - 1; y = Random.nextFloat() * 2 - 1; z = Random.nextFloat() * 2 - 1 } while (x * x + y * y + z * z > 1f)
            val l = sqrt(x * x + y * y + z * z).coerceAtLeast(0.01f)
            val rr = R * (0.55f + 0.45f * Math.pow(Random.nextDouble(), 0.4).toFloat())
            CortexPoint(x / l * rr, y / l * rr * 1.15f, z / l * rr)
        }
        val D = R * 0.34f
        val pairs = ArrayList<FloatArray>()
        val adj = List(st.pts.size) { ArrayList<Pair<Int, Float>>() }
        for (a in st.pts.indices) for (b in a + 1 until st.pts.size) {
            val A = st.pts[a]
            val B = st.pts[b]
            val d = sqrt((A.x - B.x) * (A.x - B.x) + (A.y - B.y) * (A.y - B.y) + (A.z - B.z) * (A.z - B.z))
            if (d < D) {
                pairs += floatArrayOf(a.toFloat(), b.toFloat(), 1f - d / D)
                adj[a] += b to d
                adj[b] += a to d
            }
        }
        adj.forEach { l -> l.sortBy { it.second } }
        st.pairs = pairs
        st.adj = adj
        st.sigs.clear()
        st.nextFire = t + 1200f
    }
    if (fx.rewound) { st.sigs.clear(); st.nextFire = t }
    val R = st.r
    val cx = w / 2f
    val cy = h * 0.48f
    val f = R * 3.2f
    val ry = t * 0.00012f
    val rx = 0.3f + 0.1f * sin(t * 0.00007f)
    val cry = cos(ry); val sry = sin(ry); val crx = cos(rx); val srx = sin(rx)
    val out = FloatArray(4)
    fun proj(x: Float, y: Float, z: Float) {
        val x1 = x * cry + z * sry
        val z1 = -x * sry + z * cry
        val y2 = y * crx - z1 * srx
        val z2 = y * srx + z1 * crx
        val s = f / (f + z2)
        out[0] = cx + x1 * s; out[1] = cy + y2 * s; out[2] = z2; out[3] = s
    }
    for (p in st.pts) { proj(p.x, p.y, p.z); p.sx = out[0]; p.sy = out[1]; p.sz = out[2]; p.s = out[3] }
    fun front(z: Float) = (0.5f - z / (2f * R)).coerceIn(0f, 1f)

    // HUD ring.
    val ringW = R * 1.12f
    drawOval(fx.c(0.12f), Offset(cx - ringW, cy - ringW * 0.3f), Size(ringW * 2, ringW * 0.6f), style = Stroke(fx.u))
    val ring2 = R * 1.2f
    drawOval(
        fx.c(0.3f), Offset(cx - ring2, cy - ring2 * 0.3f), Size(ring2 * 2, ring2 * 0.6f),
        style = Stroke(fx.u, pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * fx.u, 9f * fx.u), -t * 0.01f * fx.u))
    )
    label(tm, fx, "CORTEX // " + "%06.1f".format(t / 1000f), max(14f * fx.u, cx - R * 1.1f), cy + R * 0.42f + 18f * fx.u, 0.35f)

    for (pr in st.pairs) {
        val A = st.pts[pr[0].toInt()]
        val B = st.pts[pr[1].toInt()]
        val fr = front((A.sz + B.sz) / 2f)
        drawLine(fx.c(pr[2] * (0.04f + 0.32f * fr)), Offset(A.sx, A.sy), Offset(B.sx, B.sy), strokeWidth = (0.4f + 0.8f * fr) * fx.u)
    }
    fun fire(k: Int, from: Int, e: Float) {
        val p = st.pts[k]
        if (from >= 0 && t - p.flashT < 1500f) return
        p.flashT = t; p.flashE = e
        val fan = if (e >= 0.9f) 3 else if (e >= 0.5f) 2 else 0
        st.adj[k].filter { it.first != from }.take(fan).forEach { (j, d) ->
            if (st.sigs.size < 16) st.sigs += CortexSignal(k, j, t, 300f + d / (80f * fx.u) * 1000f, e * 0.65f)
        }
    }
    if (t >= st.nextFire) { fire(Random.nextInt(st.pts.size), -1, 1f); st.nextFire = t + 2200f + Random.nextFloat() * 2400f }
    var i = st.sigs.size - 1
    while (i >= 0) {
        if (i >= st.sigs.size) { i--; continue }
        val s = st.sigs[i]
        val p = (t - s.start) / s.dur
        if (p >= 1f) { st.sigs.removeAt(i); fire(s.b, s.a, s.e); i--; continue }
        val A = st.pts[s.a]
        val B = st.pts[s.b]
        proj(A.x + (B.x - A.x) * p, A.y + (B.y - A.y) * p, A.z + (B.z - A.z) * p)
        val fr = front(out[2])
        drawLine(fx.c(0.3f * s.e * (0.3f + 0.7f * fr)), Offset(A.sx, A.sy), Offset(B.sx, B.sy), strokeWidth = 1.1f * fx.u)
        glow(fx, out[0], out[1], 13f * fx.u, 0.8f * s.e * (0.3f + 0.7f * fr))
        drawCircle(fx.c(0.4f + 0.6f * fr), 1.6f * fx.u, Offset(out[0], out[1]))
        i--
    }
    for (p in st.pts) {
        val fr = front(p.sz)
        val fl = p.flashE * exp(-(t - p.flashT) / 900f)
        if (fr > 0.6f || fl > 0.03f) glow(fx, p.sx, p.sy, (6f * fr + 18f * fl) * fx.u, 0.12f * fr + 0.7f * fl)
        drawCircle(fx.c(0.12f + 0.7f * fr + fl), (0.5f + 1.5f * fr) * fx.u * p.s * (1f + fl), Offset(p.sx, p.sy))
        val age = t - p.flashT
        if (age in 0f..900f) drawCircle(fx.c((1f - age / 900f) * 0.5f * p.flashE), (3f + 14f * age / 900f) * fx.u, Offset(p.sx, p.sy), style = Stroke(fx.u))
    }
    glow(fx, cx, cy, R * 0.9f, 0.05f)
}

// ============================================================ GLITCH NET ============================================================
// A calm net that briefly corrupts every few seconds: slice displacement, ghosting, noise blocks.

internal class GlitchState {
    var w = -1f
    var h = -1f
    var s = -1f
    var nodes: List<NetNode> = emptyList()
    val c = Cascade()
    val seed = Random.nextInt(1 shl 20)
    var nextGlitch = 0f
    var glitchUntil = -1f
    var after = false
    var msg = ""
}

private val GLITCH_MSGS = arrayOf("[SIGNAL LOST]", "ERR 0x5F2C", "PARITY FAIL", "// RESYNC")

private fun DrawScope.drawGlitch(st: GlitchState, fx: Fx, tm: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        st.nodes = makeNodes(density(fx, w, h, 7500f, 28, 60), w, h, 0.3f)
        st.c.signals.clear()
        st.c.nextFire = t + 2000f
        st.nextGlitch = t + 2500f
    }
    if (fx.rewound) { st.c.signals.clear(); st.c.nextFire = t; st.nextGlitch = t + 2500f; st.glitchUntil = -1f }
    val nodes = st.nodes
    val link = 140f * fx.u
    val link2 = link * link
    drift(nodes, fx, w, h, 6f, st.seed, link)
    if (t >= st.c.nextFire) {
        fireNode(nodes, st.c, Random.nextInt(nodes.size), -1, 1f, t, link2, fx, 110f, 3, 2)
        st.c.nextFire = t + 3800f + Random.nextFloat() * 2600f
    }
    // Packets advance/arrive once per frame; rendering below may run several times (slices).
    val arrived = ArrayList<Signal>()
    stepSignals(nodes, st.c, t, link2, { arrived += it }) { _, _, _, _ -> }
    arrived.forEach { s -> fireNode(nodes, st.c, s.b, s.a, s.e, t, link2, fx, 110f, 3, 2) }
    val slot = (t / 120f).toInt()
    fun DrawScope.render() {
        netLinks(nodes, link, fx, 0.26f)
        for (s in st.c.signals) {
            val p = (t - s.start) / s.dur
            if (p in 0f..1f) packet(fx, nodes[s.a], nodes[s.b], p, s.e)
        }
        for (n in nodes) {
            val f = flashOf(n, t)
            flashRing(fx, n, t)
            val corrupt = hash((n.x / (64f * fx.u)).toInt(), slot, 9) > 0.985f
            if (corrupt) drawCircle(fx.c(0.05f), (0.8f + 1.4f * n.z) * fx.u, Offset(n.x, n.y)) else node(fx, n, f)
            if (f > 0.05f) brackets(fx, n.x, n.y, 8f * fx.u, 3f * fx.u, f * 0.8f)
        }
    }
    if (t >= st.nextGlitch) {
        st.glitchUntil = t + 120f + Random.nextFloat() * 260f
        st.msg = GLITCH_MSGS[Random.nextInt(GLITCH_MSGS.size)]
        if (!st.after && Random.nextFloat() < 0.5f) {
            st.after = true
            st.nextGlitch = st.glitchUntil + 260f + Random.nextFloat() * 200f
        } else {
            st.after = false
            st.nextGlitch = t + 3500f + Random.nextFloat() * 3500f
        }
    }
    if (t < st.glitchUntil) {
        val gslot = (t / 50f).toInt()
        var y = 0f
        while (y < h) {
            val hgt = (6f + hash(y.toInt(), gslot, 1) * 60f) * fx.u
            val shift = (hash(y.toInt(), gslot, 2) - 0.5f) * 36f * fx.u * (if (hash(y.toInt(), gslot, 3) > 0.45f) 1f else 0f)
            clipRect(top = y, bottom = y + hgt) { translate(left = shift) { render() } }
            y += hgt
        }
        // Ghost copies.
        val i0 = fx.i
        fx.i = i0 * 0.35f
        translate(left = 4f * fx.u) { render() }
        translate(left = -3f * fx.u, top = fx.u) { render() }
        fx.i = i0
        for (k in 0 until 7) {
            drawRect(
                fx.c(0.06f + hash(k, gslot, 5) * 0.22f),
                Offset(hash(k, gslot, 6) * w, hash(k, gslot, 7) * h),
                Size((10f + hash(k, gslot, 8) * 90f) * fx.u, (2f + hash(k, gslot, 9) * 8f) * fx.u)
            )
        }
        label(tm, fx, st.msg, w / 2f, h / 2f, 0.9f, 11f, align = 1)
    } else {
        render()
    }
}

// ============================================================ TRACE ROUTE ============================================================
// Every few seconds a path is traced top-to-bottom through the net, hop by hop, with brackets and
// latency labels — then it fades.

internal class Route(val path: IntArray, val lat: IntArray, val id: String) {
    val hopT = ArrayList<Float>()
}

internal class TraceState {
    var w = -1f
    var h = -1f
    var s = -1f
    var nodes: List<NetNode> = emptyList()
    val seed = Random.nextInt(1 shl 20)
    var route: Route? = null
    var nextRoute = 0f
    val grid = DotGrid()
}

private fun DrawScope.drawTrace(st: TraceState, fx: Fx, tm: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        st.nodes = makeNodes(density(fx, w, h, 8500f, 26, 56), w, h, 0.3f)
        st.route = null
        st.nextRoute = t + 900f
    }
    if (fx.rewound) { st.route = null; st.nextRoute = t }
    val nodes = st.nodes
    val link = 150f * fx.u
    val link2 = link * link
    drift(nodes, fx, w, h, 5f, st.seed, link)
    dotGrid(st.grid, fx, 26f, 0.05f)
    netLinks(nodes, link, fx, 0.2f)

    fun plan(): Route? {
        val tops = nodes.indices.filter { nodes[it].y > h * 0.08f && nodes[it].y < h * 0.3f }
        val bots = nodes.indices.filter { nodes[it].y > h * 0.7f && nodes[it].y < h * 0.92f }
        if (tops.isEmpty() || bots.isEmpty()) return null
        val s = tops[Random.nextInt(tops.size)]
        val g = bots[Random.nextInt(bots.size)]
        val dist = FloatArray(nodes.size) { Float.MAX_VALUE }
        val prev = IntArray(nodes.size) { -1 }
        val done = BooleanArray(nodes.size)
        dist[s] = 0f
        while (true) {
            var u = -1
            for (i in nodes.indices) if (!done[i] && (u < 0 || dist[i] < dist[u])) u = i
            if (u < 0 || dist[u] == Float.MAX_VALUE || u == g) break
            done[u] = true
            for (v in nodes.indices) {
                if (done[v]) continue
                val d2 = (nodes[u].x - nodes[v].x) * (nodes[u].x - nodes[v].x) + (nodes[u].y - nodes[v].y) * (nodes[u].y - nodes[v].y)
                if (d2 < link2) {
                    val nd = dist[u] + sqrt(d2)
                    if (nd < dist[v]) { dist[v] = nd; prev[v] = u }
                }
            }
        }
        if (prev[g] < 0) return null
        val path = ArrayList<Int>()
        var v = g
        while (v >= 0) { path.add(0, v); v = prev[v] }
        return Route(path.toIntArray(), IntArray(path.size) { 4 + Random.nextInt(40) }, "0x${hex4()} → 0x${hex4()}").also { it.hopT += t }
    }
    if (st.route == null && t >= st.nextRoute) {
        st.route = plan()
        if (st.route == null) st.nextRoute = t + 400f
    }
    st.route?.let { route ->
        val P = route.path
        val hop = route.hopT.size - 1
        if (hop < P.size - 1) {
            val A = nodes[P[hop]]
            val B = nodes[P[hop + 1]]
            val dur = hypot(B.x - A.x, B.y - A.y) / (120f * fx.u) * 1000f + 200f
            val p = (t - route.hopT[hop]) / dur
            if (p >= 1f) route.hopT += t else {
                val hx = A.x + (B.x - A.x) * p
                val hy = A.y + (B.y - A.y) * p
                drawLine(fx.c(0.8f), Offset(A.x, A.y), Offset(hx, hy), strokeWidth = 1.6f * fx.u, cap = StrokeCap.Round)
                glow(fx, hx, hy, 14f * fx.u, 0.8f)
            }
        }
        val doneT = if (route.hopT.size == P.size) route.hopT[P.size - 1] else null
        val fade = if (doneT == null) 1f else 1f - ((t - doneT - 1800f) / 1200f).coerceIn(0f, 1f)
        if (doneT != null && fade <= 0f) {
            st.route = null
            st.nextRoute = t + 2500f + Random.nextFloat() * 2000f
        } else {
            for (k in route.hopT.indices) {
                val n = nodes[P[k]]
                val age = t - route.hopT[k]
                if (k > 0) {
                    val m = nodes[P[k - 1]]
                    drawLine(fx.c(0.6f * fade), Offset(m.x, m.y), Offset(n.x, n.y), strokeWidth = 1.4f * fx.u)
                }
                val pop = exp(-age / 500f)
                glow(fx, n.x, n.y, (10f + 14f * pop) * fx.u, (0.3f + 0.5f * pop) * fade)
                brackets(fx, n.x, n.y, (8f + 4f * pop) * fx.u, 3f * fx.u, 0.85f * fade)
                label(tm, fx, "HOP ${k.toString().padStart(2, '0')}  ${route.lat[k]}ms", n.x + 14f * fx.u, n.y + 4f * fx.u, 0.7f * fade * smooth01(age / 250f))
            }
            label(tm, fx, "TRACE " + route.id, 16f * fx.u, h - 22f * fx.u, 0.55f * fade, 8.5f)
        }
    }
    for (n in nodes) node(fx, n, 0f)
}

// ============================================================ ICE BREAKER ============================================================
// Nodes in hexagonal ICE shields. An intruder roams the net, latches on, charges a shield — BREACH,
// shards, and a reboot a few seconds later.

internal class IceNode(x: Float, y: Float, z: Float) {
    val n = NetNode(x, y, z)
    var charge = 0f
    var breachT = -1e9f
    var rot = Random.nextFloat() * TWO_PI
}

internal class Shard(val x: Float, val y: Float, val a: Float, val t0: Float, val r: Float)

internal class IceState {
    var w = -1f
    var h = -1f
    var s = -1f
    var ice: List<IceNode> = emptyList()
    var nodes: List<NetNode> = emptyList()
    val seed = Random.nextInt(1 shl 20)
    val trail = ArrayDeque<Offset>()
    val shards = ArrayList<Shard>()
    val path = Path()
    val grid = DotGrid()
}

private fun Path.hex(x: Float, y: Float, r: Float, rot: Float) {
    reset()
    for (i in 0 until 6) {
        val a = rot + i * PI.toFloat() / 3f - PI.toFloat() / 2f
        val px = x + cos(a) * r
        val py = y + sin(a) * r
        if (i == 0) moveTo(px, py) else lineTo(px, py)
    }
    close()
}

private fun DrawScope.drawIce(st: IceState, fx: Fx, tm: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        st.ice = makeNodes(density(fx, w, h, 17000f, 14, 28), w, h, 0.45f).map { IceNode(it.x, it.y, it.z) }
        st.nodes = st.ice.map { it.n }
        st.trail.clear()
        st.shards.clear()
    }
    if (fx.rewound) st.ice.forEach { it.breachT = -1e9f; it.charge = 0f }
    val link = 170f * fx.u
    drift(st.nodes, fx, w, h, 4f, st.seed, link)
    dotGrid(st.grid, fx, 26f, 0.04f)
    netLinks(st.nodes, link, fx, 0.18f)

    val ix = w * (0.5f + 0.36f * sin(t * 0.00019f) + 0.08f * sin(t * 0.00051f))
    val iy = h * (0.5f + 0.38f * sin(t * 0.00012f + 1f) + 0.06f * sin(t * 0.00047f))
    st.trail.addLast(Offset(ix, iy))
    while (st.trail.size > 40) st.trail.removeFirst()
    var target = -1
    var bd = 175f * fx.u
    st.ice.forEachIndexed { i, n -> val d = hypot(n.n.x - ix, n.n.y - iy); if (d < bd && t - n.breachT > 9000f) { bd = d; target = i } }
    st.ice.forEachIndexed { i, n ->
        if (i == target) n.charge += fx.dt / 2800f else n.charge = max(0f, n.charge - fx.dt / 1500f)
        if (n.charge >= 1f) {
            n.charge = 0f
            n.breachT = t
            for (k in 0 until 6) st.shards += Shard(n.n.x, n.n.y, n.rot + k * PI.toFloat() / 3f, t, (10f + 8f * n.n.z) * fx.u)
        }
    }
    if (target >= 0) {
        val n = st.ice[target].n
        drawLine(
            fx.c(0.55f), Offset(ix, iy), Offset(n.x, n.y), strokeWidth = fx.u,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(3f * fx.u, 4f * fx.u), -t * 0.03f * fx.u)
        )
    }
    st.shards.removeAll { (t - it.t0) / 1000f >= 1f }
    for (s in st.shards) {
        val q = (t - s.t0) / 1000f
        val a1 = s.a - PI.toFloat() / 2f
        val a2 = a1 + PI.toFloat() / 3f
        val od = s.a - PI.toFloat() / 2f + PI.toFloat() / 6f
        val ox = cos(od) * q * 30f * fx.u
        val oy = sin(od) * q * 30f * fx.u
        drawLine(
            fx.c((1f - q) * 0.9f),
            Offset(s.x + cos(a1) * s.r + ox, s.y + sin(a1) * s.r + oy),
            Offset(s.x + cos(a2) * s.r + ox, s.y + sin(a2) * s.r + oy), strokeWidth = 1.3f * fx.u
        )
    }
    for (n in st.ice) {
        n.rot += fx.dt * 0.00012f
        val x = n.n.x
        val y = n.n.y
        val since = t - n.breachT
        val r = (10f + 8f * n.n.z) * fx.u
        val dead = since < 9000f
        val reboot = if (dead) smooth01((since - 7500f) / 1500f) else 1f
        if (!dead || reboot > 0f) {
            st.path.hex(x, y, r * (if (dead) reboot else 1f), n.rot)
            drawPath(st.path, fx.c(0.04f * n.n.z * reboot))
            drawPath(st.path, fx.c((0.22f + 0.35f * n.n.z) * reboot + 0.4f * n.charge), style = Stroke(fx.u))
        }
        if (n.charge > 0.01f) {
            val rr = r + 5f * fx.u
            drawArc(fx.c(0.9f), -90f, n.charge * 360f, false, Offset(x - rr, y - rr), Size(rr * 2, rr * 2), style = Stroke(1.6f * fx.u, cap = StrokeCap.Round))
            glow(fx, x, y, r * 1.8f, 0.25f * n.charge)
            label(tm, fx, "ICE ${(n.charge * 100).toInt()}%", x + r + 9f * fx.u, y - r + 8f * fx.u, 0.75f)
        }
        if (dead && since < 1600f) label(tm, fx, "BREACH", x, y - r - 6f * fx.u, 0.95f * (1f - since / 1600f), 9f, align = 1)
        if (dead && since > 7500f) label(tm, fx, "REBOOT", x, y - r - 6f * fx.u, 0.5f * sin(PI.toFloat() * (since - 7500f) / 1500f), 8f, align = 1)
        drawCircle(fx.c(if (dead) 0.12f else 0.4f + 0.5f * n.n.z), (1.2f + 1.2f * n.n.z) * fx.u, Offset(x, y))
    }
    var prev: Offset? = null
    st.trail.forEachIndexed { k, p ->
        prev?.let { drawLine(fx.c((k.toFloat() / st.trail.size).let { it * it } * 0.5f), it, p, strokeWidth = 1.2f * fx.u, cap = StrokeCap.Round) }
        prev = p
    }
    glow(fx, ix, iy, 16f * fx.u, 0.7f)
    rotate(45f + t * 0.002f / DEG, pivot = Offset(ix, iy)) {
        drawRect(fx.c(1f), Offset(ix - 4f * fx.u, iy - 4f * fx.u), Size(8f * fx.u, 8f * fx.u), style = Stroke(1.2f * fx.u))
    }
}

// ============================================================ PARALLAX DEPTH ============================================================
// Three net layers drifting upward at different speeds: fine dust behind, big bokeh nodes in front.

internal class ParallaxLayer(val scale: Float, val per: Float, val lo: Int, val hi: Int, val alpha: Float, val rise: Float, val linkDp: Float) {
    var nodes: List<NetNode> = emptyList()
    val c = Cascade()
}

internal class ParallaxState {
    var w = -1f
    var h = -1f
    var s = -1f
    val layers = listOf(
        ParallaxLayer(0.6f, 4200f, 40, 90, 0.45f, 5f, 80f),
        ParallaxLayer(1f, 9000f, 20, 45, 0.8f, 10f, 140f),
        ParallaxLayer(1.8f, 40000f, 5, 11, 1f, 20f, 240f)
    )
    val seed = Random.nextInt(1 shl 20)
}

private fun DrawScope.drawParallax(st: ParallaxState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        st.layers.forEach { L -> L.nodes = makeNodes(density(fx, w, h, L.per, L.lo, L.hi), w, h, 0.5f); L.c.signals.clear(); L.c.nextFire = t + 2000f + Random.nextFloat() * 2000f }
    }
    if (fx.rewound) st.layers.forEach { it.c.signals.clear(); it.c.nextFire = t }
    st.layers.forEachIndexed { li, L ->
        val u = fx.u * L.scale
        val link = L.linkDp * fx.u
        val link2 = link * link
        drift(L.nodes, fx, w, h, 3f, st.seed + li, link)
        for (n in L.nodes) {
            n.y -= L.rise * fx.u * fx.dt / 1000f
            if (n.y < -link) { n.y += h + 2 * link; n.x = Random.nextFloat() * w }
        }
        netLinks(L.nodes, link, fx, 0.22f * L.alpha, u)
        if (li == 1) {
            if (t >= L.c.nextFire) { fireNode(L.nodes, L.c, Random.nextInt(L.nodes.size), -1, 1f, t, link2, fx, 110f, 3, 2); L.c.nextFire = t + 3200f + Random.nextFloat() * 2600f }
            stepSignals(L.nodes, L.c, t, link2, { s -> fireNode(L.nodes, L.c, s.b, s.a, s.e, t, link2, fx, 110f, 3, 2) }) { s, A, B, p -> packet(fx, A, B, p, s.e) }
        }
        for (n in L.nodes) {
            if (li == 2) {
                glow(fx, n.x, n.y, 34f * u * n.z, 0.16f)
                drawCircle(fx.c(0.25f), 5f * u, Offset(n.x, n.y), style = Stroke(0.8f * fx.u))
                drawCircle(fx.c(0.55f), 1.6f * u, Offset(n.x, n.y))
            } else {
                val f = if (li == 1) flashOf(n, t) else 0f
                if (li == 1) flashRing(fx, n, t)
                node(fx, n, f, u, L.alpha)
            }
        }
    }
}

// ============================================================ PULSE SYNC ============================================================
// A slow heartbeat: every beat sends a wave from one node across the net, lighting links and
// nodes as the wave front passes.

internal class PulseState {
    var w = -1f
    var h = -1f
    var s = -1f
    var nodes: List<NetNode> = emptyList()
    val seed = Random.nextInt(1 shl 20)
    /** [x, y, t0] */
    val waves = ArrayList<FloatArray>()
    var lastBeat = -1
}

private const val PULSE_BEAT_MS = 1600f

private fun DrawScope.drawPulse(st: PulseState, fx: Fx) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        st.nodes = makeNodes(density(fx, w, h, 7500f, 26, 62), w, h, 0.3f)
        st.waves.clear()
    }
    if (fx.rewound) { st.waves.clear(); st.lastBeat = -1 }
    val link = 140f * fx.u
    drift(st.nodes, fx, w, h, 5f, st.seed, link)
    val beat = (t / PULSE_BEAT_MS).toInt()
    if (beat != st.lastBeat) {
        if (st.lastBeat >= 0) {
            val o = st.nodes[Random.nextInt(st.nodes.size)]
            st.waves += floatArrayOf(o.x, o.y, t)
            o.flashT = t
            o.flashE = 1f
        }
        st.lastBeat = beat
    }
    val maxR = hypot(w, h)
    val speed = 0.26f * fx.u
    st.waves.removeAll { (t - it[2]) * speed > maxR }
    fun waveAt(x: Float, y: Float): Float {
        var b = 0f
        for (wv in st.waves) {
            val r = (t - wv[2]) * speed
            val e = (hypot(x - wv[0], y - wv[1]) - r) / (34f * fx.u)
            b += exp(-e * e) * (1f - r / maxR)
        }
        return min(1f, b)
    }
    netLinks(st.nodes, link, fx, 0.2f) { A, B -> 0.45f * waveAt((A.x + B.x) / 2f, (A.y + B.y) / 2f) }
    for (wv in st.waves) {
        val r = (t - wv[2]) * speed
        drawCircle(fx.c(0.1f * (1f - r / maxR)), r, Offset(wv[0], wv[1]), style = Stroke(fx.u))
    }
    for (n in st.nodes) {
        val b = waveAt(n.x, n.y)
        flashRing(fx, n, t)
        if (n.z > 0.75f || b > 0.05f) glow(fx, n.x, n.y, (7f * n.z + 16f * b) * fx.u, 0.08f * n.z + 0.6f * b)
        drawCircle(fx.c(0.2f + 0.5f * n.z + b), (0.8f + 1.3f * n.z) * fx.u * (1f + 0.6f * b), Offset(n.x, n.y))
    }
}

// ============================================================ MINIMAL WIRE ============================================================
// Corporate-minimal: ~11 nodes, long thin lines, near-standstill. One active link with marching
// dashes, a crosshair and coordinates on its target.

internal class WireState {
    var w = -1f
    var h = -1f
    var s = -1f
    var nodes: List<NetNode> = emptyList()
    var ids: List<String> = emptyList()
    val seed = Random.nextInt(1 shl 20)
    var activeA = -1
    var activeB = -1
    var nextSwitch = 0f
    var sync = 99.8f
}

private fun DrawScope.drawWire(st: WireState, fx: Fx, tm: TextMeasurer) {
    val w = size.width
    val h = size.height
    val t = fx.t
    if (st.w != w || st.h != h || st.s != fx.s) {
        st.w = w; st.h = h; st.s = fx.s
        st.nodes = makeNodes(11, w, h, 0.6f)
        st.ids = List(11) { "N" + (it + 1).toString().padStart(2, '0') }
        st.activeA = -1
    }
    if (fx.rewound) st.nextSwitch = t
    val nodes = st.nodes
    drift(nodes, fx, w, h, 2.5f, st.seed, 60f * fx.u)
    val edges = LinkedHashSet<Long>()
    nodes.forEachIndexed { i, A ->
        nodes.indices.filter { it != i }.sortedBy { j -> hypot(A.x - nodes[j].x, A.y - nodes[j].y) }.take(2).forEach { j ->
            edges += (min(i, j).toLong() shl 32) or max(i, j).toLong()
        }
    }
    for (e in edges) {
        val A = nodes[(e shr 32).toInt()]
        val B = nodes[(e and 0xffffffffL).toInt()]
        drawLine(fx.c(0.16f), Offset(A.x, A.y), Offset(B.x, B.y), strokeWidth = 0.8f * fx.u)
    }
    val activeKey = (min(st.activeA, st.activeB).toLong() shl 32) or max(st.activeA, st.activeB).toLong()
    if (t >= st.nextSwitch || st.activeA < 0 || activeKey !in edges) {
        val e = edges.elementAt(Random.nextInt(edges.size))
        val a = (e shr 32).toInt()
        val b = (e and 0xffffffffL).toInt()
        if (Random.nextBoolean()) { st.activeA = a; st.activeB = b } else { st.activeA = b; st.activeB = a }
        st.nextSwitch = t + 5000f + Random.nextFloat() * 2000f
        st.sync = 99.5f + Random.nextFloat() * 0.49f
    }
    val A = nodes[st.activeA]
    val B = nodes[st.activeB]
    drawLine(
        fx.c(0.75f), Offset(A.x, A.y), Offset(B.x, B.y), strokeWidth = 1.1f * fx.u,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(2f * fx.u, 6f * fx.u), -t * 0.02f * fx.u)
    )
    val p = (t % 2400f) / 2400f
    glow(fx, A.x + (B.x - A.x) * p, A.y + (B.y - A.y) * p, 10f * fx.u, 0.5f)
    drawLine(fx.c(0.07f), Offset(0f, B.y), Offset(w, B.y), strokeWidth = 1f)
    drawLine(fx.c(0.07f), Offset(B.x, 0f), Offset(B.x, h), strokeWidth = 1f)
    val bxs = (B.x / fx.u).toInt().toString().padStart(4, '0')
    val bys = (B.y / fx.u).toInt().toString().padStart(4, '0')
    label(tm, fx, "${st.ids[st.activeB]} · X $bxs Y $bys", B.x + 10f * fx.u, B.y - 6f * fx.u, 0.6f)
    nodes.forEachIndexed { i, n ->
        val act = i == st.activeA || i == st.activeB
        drawCircle(fx.c(if (act) 0.9f else 0.45f), 3.2f * fx.u, Offset(n.x, n.y), style = Stroke(fx.u))
        if (act) {
            drawCircle(fx.c(1f), 1.4f * fx.u, Offset(n.x, n.y))
            glow(fx, n.x, n.y, 12f * fx.u, 0.35f)
        }
    }
    label(tm, fx, "LINK ${st.ids[st.activeA]} → ${st.ids[st.activeB]}", 16f * fx.u, h - 22f * fx.u, 0.5f, 8.5f)
    label(tm, fx, "SYNC " + "%.2f".format(st.sync) + "%", w - 16f * fx.u, h - 22f * fx.u, 0.5f, 8.5f, align = 2)
}
