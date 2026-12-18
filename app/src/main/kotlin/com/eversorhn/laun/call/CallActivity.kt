package com.eversorhn.laun.call

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.VideoProfile
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eversorhn.laun.data.LauncherPrefs
import com.eversorhn.laun.data.LauncherSettings
import com.eversorhn.laun.ui.AnimatedWallpaper
import com.eversorhn.laun.ui.CallEffect
import com.eversorhn.laun.ui.HexShape
import com.eversorhn.laun.ui.theme.HeadFontFamily
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.LauncherTheme
import com.eversorhn.laun.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Launcher-styled in-call screen. Shown by [LauncherInCallService] while Launcher is the phone app. */
class CallActivity : ComponentActivity() {
    private var proximity: PowerManager.WakeLock? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val prefs = LauncherPrefs(applicationContext)
        setContent {
            LauncherTheme {
                val settings by prefs.settings.collectAsState(initial = LauncherSettings())
                val calls by CallManager.calls.collectAsState()
                val version by CallManager.version.collectAsState()
                val audio by CallManager.audio.collectAsState()
                val call = remember(calls, version) { CallManager.primary() ?: CallManager.lastEnded.value }
                // Gone once every call ended — after a short moment so "ENDED" can be read.
                LaunchedEffect(calls.isEmpty()) { if (calls.isEmpty()) { delay(1800); finish() } }
                @Suppress("DEPRECATION")
                val state = if (calls.isEmpty()) Call.STATE_DISCONNECTED else (call?.state ?: Call.STATE_DISCONNECTED)
                // Answered (here or elsewhere): the incoming-call notification has done its job.
                LaunchedEffect(state) { if (state != Call.STATE_RINGING) getSystemService(android.app.NotificationManager::class.java)?.cancel(LauncherInCallService.NOTIFICATION_ID) }
                // Screen off at the ear during a call on the earpiece.
                LaunchedEffect(state, audio?.route) {
                    val ear = state == Call.STATE_ACTIVE || state == Call.STATE_DIALING
                    setProximity(ear && audio?.route != CallAudioState.ROUTE_SPEAKER)
                }
                CallScreen(call, state, audio, settings)
            }
        }
    }

    private fun setProximity(on: Boolean) {
        val pm = getSystemService(PowerManager::class.java) ?: return
        if (on) {
            if (proximity == null && pm.isWakeLockLevelSupported(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK)) {
                proximity = pm.newWakeLock(PowerManager.PROXIMITY_SCREEN_OFF_WAKE_LOCK, "launcher:call").apply { acquire(3 * 60 * 60 * 1000L) }
            }
        } else {
            proximity?.let { if (it.isHeld) it.release() }
            proximity = null
        }
    }

    // The heads-up "incoming call" notification only while this screen is NOT showing.
    override fun onResume() {
        super.onResume()
        getSystemService(android.app.NotificationManager::class.java)?.cancel(LauncherInCallService.NOTIFICATION_ID)
    }

    @Suppress("DEPRECATION")
    override fun onPause() {
        super.onPause()
        val ringing = CallManager.calls.value.firstOrNull { it.state == Call.STATE_RINGING }
        if (ringing != null && !isFinishing) (CallManager.service as? LauncherInCallService)?.showIncomingNotification(ringing)
    }

    override fun onDestroy() { setProximity(false); super.onDestroy() }
}

private data class CallerInfo(val name: String?, val photo: ImageBitmap?)

private suspend fun lookupCaller(context: Context, number: String): CallerInfo = withContext(Dispatchers.IO) {
    runCatching {
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME, ContactsContract.PhoneLookup.PHOTO_URI), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val name = c.getString(0)
                val photo = c.getString(1)?.let { p -> context.contentResolver.openInputStream(Uri.parse(p))?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }
                CallerInfo(name, photo)
            } else null
        }
            // Fallback: the same number written differently (with / without +country): last 8 digits.
            ?: context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.PHOTO_URI),
                null, null, null
            )?.use { c ->
                val key = callNumberKey(number)
                var found: CallerInfo? = null
                while (found == null && c.moveToNext()) {
                    if (key.length >= 6 && callNumberKey(c.getString(1) ?: "") == key) {
                        val photo = c.getString(2)?.let { p -> context.contentResolver.openInputStream(Uri.parse(p))?.use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }
                        found = CallerInfo(c.getString(0), photo)
                    }
                }
                found
            }
    }.getOrNull() ?: CallerInfo(null, null)
}

/** Last 8 digits — how per-contact call effects are keyed. */
fun callNumberKey(number: String): String = number.filter(Char::isDigit).takeLast(8)

@Composable
private fun CallScreen(call: Call?, state: Int, audio: CallAudioState?, settings: LauncherSettings) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val number = call?.details?.handle?.schemeSpecificPart.orEmpty()
    val caller by produceState(CallerInfo(null, null), number) { value = if (number.isEmpty()) CallerInfo(null, null) else lookupCaller(context, number) }
    val accent = (settings.phoneConfig.accentColor ?: settings.tileColors.entries.firstOrNull { it.key.contains("dialer") }?.value)
        ?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: LaunColors.fg
    val effect = settings.callEffects[callNumberKey(number)] ?: settings.callDefaultEffect
    var showKeys by remember { mutableStateOf(false) }

    // Timer from the moment the call became active.
    val connectedAt = remember(call) { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(state) { if (state == Call.STATE_ACTIVE && connectedAt.longValue == 0L) connectedAt.longValue = call?.details?.connectTimeMillis?.takeIf { it > 0 } ?: System.currentTimeMillis() }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(500) } }

    val status = when (state) {
        Call.STATE_RINGING -> "INCOMING CALL"
        Call.STATE_DIALING, Call.STATE_CONNECTING, Call.STATE_NEW, Call.STATE_SELECT_PHONE_ACCOUNT -> "CALLING…"
        Call.STATE_ACTIVE -> ((now - connectedAt.longValue).coerceAtLeast(0) / 1000).let { "%02d:%02d".format(it / 60, it % 60) }
        Call.STATE_HOLDING -> "ON HOLD"
        Call.STATE_DISCONNECTING -> "ENDING…"
        else -> call?.details?.disconnectCause?.let { dc ->
            when (dc.code) {
                DisconnectCause.ERROR -> dc.label?.toString()?.uppercase()?.takeIf { it.isNotBlank() } ?: "CALL FAILED"
                DisconnectCause.BUSY -> "BUSY"
                DisconnectCause.REJECTED, DisconnectCause.REMOTE -> "CALL ENDED"
                DisconnectCause.MISSED -> "MISSED"
                else -> dc.label?.toString()?.uppercase()?.takeIf { it.isNotBlank() } ?: "CALL ENDED"
            }
        } ?: "CALL ENDED"
    }

    Box(modifier = Modifier.fillMaxSize().background(LaunColors.bg)) {
        if (settings.phoneConfig.showBackground && settings.backgroundAnimation >= 0) {
            AnimatedWallpaper(
                kind = settings.backgroundAnimation,
                opacity = settings.backgroundOpacity / 100f,
                intensity = settings.backgroundIntensity / 100f,
                sizeScale = settings.backgroundEffectSize / 100f,
                tint = settings.backgroundColor?.let { runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull() } ?: Color.White,
                maxFps = settings.animationFps,
                modifier = Modifier.fillMaxSize()
            )
            Box(Modifier.fillMaxSize().background(LaunColors.bg.copy(alpha = settings.phoneConfig.dimPercent / 100f)))
        }
        Column(
            modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(status, color = if (state == Call.STATE_DISCONNECTED) Color(0xFFFF2D3C) else accent, fontFamily = MonoFontFamily, fontSize = 13.sp, letterSpacing = 3.sp, modifier = Modifier.padding(top = 24.dp))
            Spacer(Modifier.weight(0.6f))
            // Photo (when allowed and present) or the contact's / default effect — hidden while the in-call keypad is open.
            if (!(showKeys && state == Call.STATE_ACTIVE)) Box(modifier = Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                val photo = caller.photo
                if (settings.callUsePhoto && photo != null) {
                    Image(photo, null, contentScale = ContentScale.Crop, modifier = Modifier.size(180.dp, 207.dp).clip(HexShape).border(2.dp, accent, HexShape))
                } else {
                    CallEffect(effect, accent, Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(22.dp))
            Text(caller.name ?: number.ifEmpty { "UNKNOWN" }, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 30.sp, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (caller.name != null) Text(number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 13.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.weight(1f))

            if (showKeys && state == Call.STATE_ACTIVE) {
                // In-call keypad: tones go to the other side (menus, PINs).
                listOf("123", "456", "789", "*0#").forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        row.forEach { ch ->
                            HexButton(ch.toString(), LaunColors.fg, size = 64) { call?.playDtmfTone(ch); call?.stopDtmfTone() }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            when (state) {
                Call.STATE_RINGING -> Row(horizontalArrangement = Arrangement.spacedBy(48.dp)) {
                    HexButton("DECLINE", Color(0xFFFF2D3C), size = 96) { call?.reject(false, null) }
                    HexButton("ANSWER", Color(0xFF34D399), size = 96) { call?.answer(VideoProfile.STATE_AUDIO_ONLY) }
                }
                Call.STATE_DISCONNECTED -> Spacer(Modifier.height(96.dp))
                else -> {
                    val muted = audio?.isMuted == true
                    val speaker = audio?.route == CallAudioState.ROUTE_SPEAKER
                    val held = state == Call.STATE_HOLDING
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 22.dp)) {
                        HexButton("MUTE", if (muted) accent else LaunColors.dim, size = 72, filled = muted) { CallManager.setMuted(!muted) }
                        HexButton("SPEAKER", if (speaker) accent else LaunColors.dim, size = 72, filled = speaker) { CallManager.setSpeaker(!speaker) }
                        HexButton("KEYPAD", if (showKeys) accent else LaunColors.dim, size = 72, filled = showKeys) { showKeys = !showKeys }
                        HexButton("HOLD", if (held) accent else LaunColors.dim, size = 72, filled = held) { if (held) call?.unhold() else call?.hold() }
                    }
                    HexButton("END", Color(0xFFFF2D3C), size = 96, filled = true) { call?.disconnect() }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HexButton(label: String, color: Color, size: Int, filled: Boolean = false, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(size.dp, (size * 1.1547f).dp).clip(HexShape)
            .background(if (filled) color.copy(alpha = 0.28f) else LaunColors.bg2.copy(alpha = 0.85f))
            .border(2.dp, color, HexShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = if (label.length > 3) 9.sp else 18.sp, letterSpacing = 1.sp, maxLines = 1)
    }
}
