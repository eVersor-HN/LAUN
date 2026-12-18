package com.eversorhn.laun.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin

/** How long the BOOT flash runs before the app opens — short enough not to feel like a delay. */
const val LAUNCH_FLASH_MS = 280L

/**
 * BOOT launch effect: a hex ring in the tile's color opens out from the middle of the screen while
 * "> EXEC NAME_" types itself, then [onDone] opens the app. Frame-clock driven (runs with system
 * animations off). No scan lines or bands.
 */
@Composable
fun LaunchFlash(name: String, color: Color, onDone: () -> Unit) {
    val t = remember { mutableFloatStateOf(0f) }
    val done = rememberUpdatedState(onDone)
    LaunchedEffect(name) {
        val start = withFrameMillis { it }
        while (t.floatValue < 1f) withFrameMillis { now -> t.floatValue = ((now - start) / LAUNCH_FLASH_MS.toFloat()).coerceAtMost(1f) }
        done.value()
    }
    val label = "> EXEC " + name.uppercase().take(18)
    Canvas(modifier = Modifier.fillMaxSize()) {
        val p = t.floatValue
        val ease = 1f - (1f - p) * (1f - p)
        drawRect(Color.Black.copy(alpha = 0.55f * p))
        val c = center
        val r = size.minDimension * (0.08f + 0.55f * ease)
        val hex = Path().apply {
            for (k in 0..5) {
                val a = Math.toRadians(60.0 * k - 90.0)
                val pt = Offset(c.x + r * cos(a).toFloat(), c.y + r * sin(a).toFloat())
                if (k == 0) moveTo(pt.x, pt.y) else lineTo(pt.x, pt.y)
            }
            close()
        }
        val fade = 1f - p * 0.6f
        for (k in 3 downTo 1) drawPath(hex, color.copy(alpha = 0.10f * fade / k), style = Stroke((3f + k * 7f) * density))
        drawPath(hex, color.copy(alpha = fade), style = Stroke(2.5f * density))
        // Typed command line under the ring's centre.
        val shown = (label.length * (p * 1.6f).coerceAtMost(1f)).toInt()
        val cursor = if ((p * 8).toInt() % 2 == 0) "_" else " "
        drawContext.canvas.nativeCanvas.drawText(
            label.take(shown) + cursor, c.x, c.y + 6f * density,
            android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color.toArgb(); textSize = 14f * density; textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.MONOSPACE; letterSpacing = 0.2f
            }
        )
    }
}
