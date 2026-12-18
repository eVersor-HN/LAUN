package com.eversorhn.laun.ui

import android.app.KeyguardManager
import android.os.HandlerThread
import android.service.wallpaper.WallpaperService
import android.view.Choreographer
import android.view.SurfaceHolder
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.eversorhn.laun.data.BACKGROUND_ANIMATIONS
import com.eversorhn.laun.data.LauncherPrefs
import com.eversorhn.laun.data.LauncherSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Launcher's background as Android's (live) wallpaper — so the lock screen shows the same animated
 * scene, color and brightness as the home screen. Settings are read live: changing the background
 * in Launcher changes the lock screen too. On the lock screen it adds a terminal line (the status
 * bar's OWN TEXT, or "LOCKED") when LOCK SCREEN LINE is on.
 *
 * Drawn on its own thread, at most 30 fps on the lock screen and only while visible.
 */
class LauncherLiveWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = SceneEngine()

    private inner class SceneEngine : Engine() {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        @Volatile private var settings = LauncherSettings()
        private val thread = HandlerThread("launcher-wallpaper").apply { start() }
        private var choreographer: Choreographer? = null
        private val state = BackgroundState()
        private val drawScope = CanvasDrawScope()
        private val textMeasurer = TextMeasurer(createFontFamilyResolver(applicationContext), Density(applicationContext), LayoutDirection.Ltr)
        private var visible = false
        private var elapsedMs = 0.0
        private var lastFrameNs = 0L
        private val linePaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            typeface = android.graphics.Typeface.MONOSPACE
            textAlign = android.graphics.Paint.Align.CENTER
            letterSpacing = 0.25f
        }

        private val frame = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                if (!visible) return
                val minNs = 1_000_000_000L / settings.animationFps.coerceIn(15, 30)
                if (lastFrameNs == 0L || frameTimeNanos - lastFrameNs >= minNs * 9 / 10) {
                    if (lastFrameNs != 0L) elapsedMs = (elapsedMs + minOf(frameTimeNanos - lastFrameNs, 100_000_000L) / 1e6) % 4_194_304.0
                    lastFrameNs = frameTimeNanos
                    draw()
                }
                choreographer?.postFrameCallback(this)
            }
        }

        override fun onCreate(surfaceHolder: SurfaceHolder) {
            super.onCreate(surfaceHolder)
            setTouchEventsEnabled(false)
            scope.launch { LauncherPrefs(applicationContext).settings.collect { settings = it } }
            android.os.Handler(thread.looper).post { choreographer = Choreographer.getInstance() }
        }

        override fun onVisibilityChanged(isVisible: Boolean) {
            visible = isVisible
            android.os.Handler(thread.looper).post {
                choreographer?.removeFrameCallback(frame)
                if (isVisible) { lastFrameNs = 0L; choreographer?.postFrameCallback(frame) }
            }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visible = false
            android.os.Handler(thread.looper).post { choreographer?.removeFrameCallback(frame) }
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visible = false
            scope.cancel()
            thread.quitSafely()
            super.onDestroy()
        }

        private fun draw() {
            val holder = surfaceHolder
            val canvas = runCatching { holder.lockHardwareCanvas() }.getOrNull() ?: return
            try {
                val s = settings
                canvas.drawColor(android.graphics.Color.BLACK)
                // NONE / ANDROID WALLPAPER on the home screen: the calm NEURO LINKS scene instead.
                val kind = s.backgroundAnimation.takeIf { it in BACKGROUND_ANIMATIONS.indices } ?: 0
                val tint = s.backgroundColor?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() }
                    ?: if (s.nightShift) nightShiftTint(currentHourFraction()) else Color.White
                val w = holder.surfaceFrame.width().toFloat()
                val h = holder.surfaceFrame.height().toFloat()
                val density = Density(applicationContext)
                canvas.saveLayerAlpha(0f, 0f, w, h, (s.backgroundOpacity.coerceIn(0, 100) * 255 / 100))
                drawScope.draw(density, LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(canvas), Size(w, h)) {
                    drawBackgroundScene(kind, state, elapsedMs.toFloat(), s.backgroundIntensity / 100f, s.backgroundEffectSize / 100f, tint, textMeasurer)
                }
                canvas.restore()
                if (s.lockScreenLine && getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true) {
                    val text = "> " + s.hudCustomText.trim().ifEmpty { "LOCKED" } + if ((elapsedMs / 530).toLong() % 2 == 0L) " █" else "  "
                    linePaint.textSize = 13f * density.density
                    linePaint.color = android.graphics.Color.argb(255, (tint.red * 255).toInt(), (tint.green * 255).toInt(), (tint.blue * 255).toInt())
                    linePaint.alpha = 200
                    canvas.drawText(text, w / 2f, h * 0.62f, linePaint)
                }
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }
    }
}
