package com.eversorhn.laun

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.eversorhn.laun.data.LauncherPrefs
import com.eversorhn.laun.data.LauncherSettings
import com.eversorhn.laun.ui.LauncherScreen
import com.eversorhn.laun.ui.theme.LauncherTheme

class MainActivity : ComponentActivity() {

    private lateinit var prefs: LauncherPrefs

    // Because MainActivity is launchMode="singleTask" and already resumed whenever the user is
    // sitting on the home screen, a repeated "go home" gesture (swiping up again while a sheet is
    // open) never triggers onStop/onPause — Android just redelivers the HOME intent to this same
    // running instance via onNewIntent. The ON_STOP-based reset in LauncherScreen can't see that,
    // so any open sheet was staying stuck open forever. Bumping this on every onNewIntent gives
    // Compose a signal to reset regardless of which path "coming home" took.
    private var homeResetSignal by mutableIntStateOf(0)

    // A layout file opened with or shared to Launcher (file manager, messenger, adb). Read right away —
    // the read grant only lasts while this intent is being handled — then confirmed in LauncherScreen.
    private var pendingImportJson by mutableStateOf<String?>(null)

    private fun handleIncomingLayout(intent: Intent?) {
        if (intent == null) return
        val uri: android.net.Uri? = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> if (android.os.Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, android.net.Uri::class.java)
                else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            else -> null
        } ?: return
        lifecycleScope.launch {
            val text = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                runCatching { contentResolver.openInputStream(uri ?: return@runCatching null)?.use { it.readBytes().decodeToString() } }.getOrNull()
            }
            if (text != null && (text.contains("\"launcher_backup\"") || text.contains("\"laun_backup\""))) pendingImportJson = text
            else android.widget.Toast.makeText(this@MainActivity, "NOT A LAUNCHER LAYOUT FILE", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Fully transparent system bars — without the explicit dark styles and the contrast flag
        // off, some OEMs (seen on Nubia) paint a tinted scrim behind 3-button navigation.
        enableEdgeToEdge(
            statusBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            window.isNavigationBarContrastEnforced = false
            window.isStatusBarContrastEnforced = false
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // Phones: portrait only. A tall honeycomb turned sideways leaves room for 3 rows, so every tile
        // would shrink to a fraction of its size. Tablets (600dp+) keep free rotation.
        if (resources.configuration.smallestScreenWidthDp < 600) {
            requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        }

        prefs = LauncherPrefs(applicationContext)
        applyDebugExtras(intent)
        handleIncomingLayout(intent)

        setContent {
            LauncherTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    val settings by prefs.settings.collectAsState(initial = LauncherSettings())

                    LaunchedEffect(settings.immersiveEnabled) {
                        applyImmersiveMode(settings.immersiveEnabled)
                    }

                    LauncherScreen(
                        prefs = prefs,
                        onImmersiveEnabledChange = { applyImmersiveMode(it) },
                        resetSignal = homeResetSignal,
                        pendingImport = pendingImportJson,
                        onPendingImportDone = { pendingImportJson = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        applyDebugExtras(intent)
        handleIncomingLayout(intent)
        homeResetSignal++
    }

    /** Debug builds only: lets a device test switch backgrounds without tapping through Settings,
     *  e.g. `adb shell am start -n com.eversorhn.laun/.MainActivity --ei debug_bg 3`. Inert in
     *  release (not debuggable). */
    private fun applyDebugExtras(intent: Intent?) {
        if (intent == null || applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE == 0) return
        if (intent.getBooleanExtra("debug_block_wallpaper", false)) com.eversorhn.laun.ui.debugBlockSystemWallpaper = true
        if (intent.getBooleanExtra("debug_sandbox", false)) { debugSandbox = true; com.eversorhn.laun.ui.debugBlockSystemWallpaper = true; com.eversorhn.laun.data.debugBlockLaunches = true }
        if (!intent.hasExtra("debug_bg")) return
        val bg = intent.getIntExtra("debug_bg", -1)
        lifecycleScope.launch {
            prefs.setHasShownDefaultLauncherHint(true)
            prefs.setHasShownGestureHint(true)
            prefs.setHasShownBatteryHint(true)
            prefs.setBackgroundAnimation(bg)
        }
    }

    /** Debug stress tests: swallow every attempt to open another app or system screen, so random
     *  taps can't launch apps, uninstall dialogs or settings pages on the test device. */
    private var debugSandbox = false

    override fun startActivity(intent: Intent?, options: Bundle?) {
        if (debugSandbox && intent?.component?.packageName != packageName) return
        super.startActivity(intent, options)
    }

    @Deprecated("Deprecated in Java")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        if (debugSandbox) return
        super.startActivityForResult(intent, requestCode, options)
    }

    /** Android drops the hidden-bars state on its own after other windows had focus — a permission
     *  or role dialog, the file picker, the keyboard, another app. The setting is applied again
     *  every time this window gets focus back, so the bars never stay visible against it. */
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && ::prefs.isInitialized) lifecycleScope.launch { applyImmersiveMode(prefs.settings.first().immersiveEnabled) }
    }

    /** Hides/shows the Android system status + navigation bars — separate from LAUNCHER's own HUD. */
    private fun applyImmersiveMode(enabled: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
}
