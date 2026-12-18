package com.eversorhn.laun.call

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.eversorhn.laun.data.LauncherPrefs
import com.eversorhn.laun.data.LauncherSettings
import com.eversorhn.laun.ui.AnimatedWallpaper
import com.eversorhn.laun.ui.PhoneScreen
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.LauncherTheme
import kotlinx.coroutines.launch

/**
 * Launcher's phone screen as a standalone "dial" target — opened by tel: links and dial buttons in
 * other apps while Launcher is the default phone app (Android requires one for that role).
 */
class DialerActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = LauncherPrefs(applicationContext)
        val number = intent?.data?.takeIf { it.scheme == "tel" }?.schemeSpecificPart.orEmpty()
        setContent {
            LauncherTheme {
                val settings by prefs.settings.collectAsState(initial = LauncherSettings())
                val scope = rememberCoroutineScope()
                val accent = (settings.phoneConfig.accentColor ?: settings.tileColors.entries.firstOrNull { it.key.contains("dialer") }?.value)
                    ?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: LaunColors.fg
                PhoneScreen(
                    immersiveEnabled = settings.immersiveEnabled,
                    accent = accent,
                    onOpenSystemPhone = {},
                    onDismiss = { finish() },
                    config = settings.phoneConfig,
                    onConfigChange = { scope.launch { prefs.setPhoneConfig(it) } },
                    backdrop = {
                        if (settings.backgroundAnimation >= 0) AnimatedWallpaper(
                            kind = settings.backgroundAnimation,
                            opacity = settings.backgroundOpacity / 100f,
                            intensity = settings.backgroundIntensity / 100f,
                            sizeScale = settings.backgroundEffectSize / 100f,
                            tint = settings.backgroundColor?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: Color.White,
                            maxFps = settings.animationFps,
                            modifier = Modifier.fillMaxSize()
                        )
                    },
                    initialNumber = number,
                    callUsePhoto = settings.callUsePhoto,
                    callDefaultEffect = settings.callDefaultEffect,
                    callEffects = settings.callEffects,
                    onCallUsePhoto = { scope.launch { prefs.setCallUsePhoto(it) } },
                    onCallDefaultEffect = { scope.launch { prefs.setCallDefaultEffect(it) } },
                    onCallEffect = { k, e -> scope.launch { prefs.setCallEffect(k, e) } }
                )
            }
        }
    }
}
