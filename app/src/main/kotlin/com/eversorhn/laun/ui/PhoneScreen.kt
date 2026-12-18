package com.eversorhn.laun.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import com.eversorhn.laun.ui.theme.HeadFontFamily
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.MonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PhoneContact(val name: String, val number: String, val starred: Boolean)
private data class RecentCall(val name: String?, val number: String, val type: Int, val date: Long)

private val PHONE_TABS = listOf("KEYPAD", "FAVORITES", "RECENTS", "CONTACTS")
private val KEY_LETTERS = mapOf(
    '1' to "", '2' to "ABC", '3' to "DEF", '4' to "GHI", '5' to "JKL", '6' to "MNO",
    '7' to "PQRS", '8' to "TUV", '9' to "WXYZ", '*' to "", '0' to "+", '#' to ""
)

/**
 * Launcher's own phone screen — opened instead of the system dialer when the PHONE tile is tapped
 * (CONTROLS → OWN PHONE SCREEN). Calls themselves still run through Android's phone app, so the
 * in-call screen, emergency calls and call handling stay the system's.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhoneScreen(
    immersiveEnabled: Boolean,
    accent: Color,
    onOpenSystemPhone: () -> Unit,
    onDismiss: () -> Unit,
    config: PhoneConfig = PhoneConfig(),
    onConfigChange: (PhoneConfig) -> Unit = {},
    /** The launcher's own background (animated scene or wallpaper), drawn behind everything. */
    backdrop: @Composable () -> Unit = {},
    /** Pre-filled number (a "dial" link from another app). */
    initialNumber: String = "",
    callUsePhoto: Boolean = true,
    callDefaultEffect: Int = 0,
    callEffects: Map<String, Int> = emptyMap(),
    onCallUsePhoto: (Boolean) -> Unit = {},
    onCallDefaultEffect: (Int) -> Unit = {},
    onCallEffect: (numberKey: String, effect: Int?) -> Unit = { _, _ -> }
) {
    var effectFor by remember { mutableStateOf<PhoneContact?>(null) }
    val context = LocalContext.current
    var showConfig by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = config.startTab.coerceIn(0, 3)) { PHONE_TABS.size }
    var number by remember { mutableStateOf(initialNumber) }
    var query by remember { mutableStateOf("") }
    var contacts by remember { mutableStateOf<List<PhoneContact>>(emptyList()) }
    var recents by remember { mutableStateOf<List<RecentCall>>(emptyList()) }
    var permsAsked by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }

    fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { reload++ }
    LaunchedEffect(Unit) {
        val missing = listOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE)
            .filterNot { granted(it) }
        if (missing.isNotEmpty() && !permsAsked) { permsAsked = true; permLauncher.launch(missing.toTypedArray()) }
    }
    LaunchedEffect(reload) {
        contacts = if (granted(Manifest.permission.READ_CONTACTS)) loadContacts(context) else emptyList()
        recents = if (granted(Manifest.permission.READ_CALL_LOG)) loadRecents(context) else emptyList()
    }

    fun call(n: String) {
        val clean = n.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (clean.isEmpty()) return
        val uri = Uri.fromParts("tel", clean, null)
        val intent = if (granted(Manifest.permission.CALL_PHONE)) Intent(Intent.ACTION_CALL, uri) else Intent(Intent.ACTION_DIAL, uri)
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        onDismiss()
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)
        Box(modifier = Modifier.fillMaxSize().background(LaunColors.bg)) {
        // Same background as the home screen, darkened so keys and names stay readable.
        if (config.showBackground) {
            backdrop()
            Box(modifier = Modifier.fillMaxSize().background(LaunColors.bg.copy(alpha = config.dimPercent / 100f)))
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Closed with the back gesture / home. Only a quiet gear for the phone screen's options.
            Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("PHONE", color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 11.sp, letterSpacing = 3.sp, modifier = Modifier.weight(1f))
                Text(
                    "⚙", color = LaunColors.dim, fontSize = 16.sp,
                    modifier = Modifier.clickable { showConfig = !showConfig }.padding(horizontal = 6.dp)
                )
            }
            SegmentedRow(label = "", options = PHONE_TABS, selected = pager.currentPage, onSelect = { scope.launch { pager.animateScrollToPage(it) } })

            // Swipe left / right between the four tabs.
            androidx.compose.foundation.pager.HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
            Column(modifier = Modifier.fillMaxSize()) {
            when (page) {
                0 -> KeypadTab(
                    number = number,
                    accent = accent,
                    suggestions = remember(number, contacts) { matchByNumber(contacts, number) },
                    onNumber = { number = it },
                    onCall = { call(number) },
                    onPickSuggestion = { call(it.number) },
                    config = config
                )
                1 -> {
                    val favs = contacts.filter { it.starred }.distinctBy { it.name }
                    if (favs.isEmpty()) Hint(if (contacts.isEmpty()) "ALLOW CONTACTS TO SEE FAVORITES" else "STAR CONTACTS IN YOUR CONTACTS APP TO SEE THEM HERE")
                    LazyVerticalGrid(columns = GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically), modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp)) {
                        items(favs.size, span = { i -> androidx.compose.foundation.lazy.grid.GridItemSpan(if (i == favs.size - 1 && favs.size % 2 == 1) 2 else 1) }) { i ->
                            val c = favs[i]
                            Column(
                                modifier = Modifier.fillMaxWidth().height(86.dp).border(1.dp, accent.copy(alpha = 0.7f)).background(accent.copy(alpha = 0.10f))
                                    .clickable { call(c.number) }.padding(12.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(c.name, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                                Text(c.number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
                2 -> {
                    if (recents.isEmpty()) Hint(if (granted(Manifest.permission.READ_CALL_LOG)) "NO CALLS YET" else "CALL LOG NOT ALLOWED — APP INFO → PERMISSIONS → CALL LOGS")
                    // Centered while short, scrolls once longer — keeps the rows within thumb reach.
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterVertically)) {
                        items(recents) { r ->
                            // Name from the contacts when the call log has none cached.
                            val named = if (r.name != null) r else r.copy(name = contacts.firstOrNull { sameNumber(it.number, r.number) }?.name)
                            CallRow(named, accent) { call(r.number) }
                        }
                    }
                }
                else -> {
                    val shown = remember(query, contacts) {
                        val q = searchKey(query.trim())
                        contacts.filter { q.isEmpty() || searchKey(it.name).contains(q) || it.number.filter(Char::isDigit).contains(q.filter(Char::isDigit).ifEmpty { "\u0000" }) }
                            .distinctBy { it.name + it.number }
                    }
                    if (contacts.isEmpty()) Hint("ALLOW CONTACTS TO SEE THEM HERE")
                    LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(0.dp, Alignment.CenterVertically)) {
                        items(shown) { c ->
                            // Long-press: this contact's own call screen effect.
                            Row(modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { call(c.number) }, onLongClick = { effectFor = c }).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(c.name, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(c.number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp)
                            }
                        }
                    }
                    // Search at the bottom, within thumb reach.
                    SearchField(query = query, onQueryChange = { query = it }, autoFocus = false, onSubmit = {})
                }
            }
            }
            }
        }
        // One contact's call screen effect (long-press in CONTACTS).
        effectFor?.let { c ->
            val key = com.eversorhn.laun.call.callNumberKey(c.number)
            Box(modifier = Modifier.fillMaxSize().background(LaunColors.bg.copy(alpha = 0.6f)).clickable { effectFor = null })
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding()
                    .background(LaunColors.bg2).border(1.dp, LaunColors.border).clickable(enabled = false) {}
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(c.name.uppercase(), color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 2.sp)
                val current = callEffects[key]
                CallEffect(current ?: callDefaultEffect, accent, Modifier.size(150.dp))
                ChoiceGrid(label = "CALL EFFECT", options = CALL_EFFECTS, selected = current ?: -1, onSelect = { onCallEffect(key, it) }, columns = 4)
                LinkRow(text = if (current == null) "✓ USE DEFAULT EFFECT" else "USE DEFAULT EFFECT", onClick = { onCallEffect(key, null) }, topPadding = 6.dp)
                LinkRow(text = "DONE", onClick = { effectFor = null }, topPadding = 6.dp)
            }
        }
        // Options panel behind the gear: every phone-screen setting, applied live.
        if (showConfig) {
            Box(modifier = Modifier.fillMaxSize().background(LaunColors.bg.copy(alpha = 0.6f)).clickable { showConfig = false })
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .background(LaunColors.bg2)
                    .border(1.dp, LaunColors.border)
                    .clickable(enabled = false) {}
                    .padding(horizontal = 20.dp, vertical = 14.dp)
                    .height(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp * 0.62f)
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("PHONE OPTIONS", color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 2.sp, modifier = Modifier.weight(1f))
                    Text("DONE", color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp, modifier = Modifier.clickable { showConfig = false }.padding(6.dp))
                }
                PhoneConfigControls(config, onConfigChange)
                CallScreenControls(callUsePhoto, onCallUsePhoto, callDefaultEffect, onCallDefaultEffect)
            }
        }
        }
    }
}

/** PHONE settings (Settings → PHONE). */
data class PhoneConfig(
    /** 0 = SYMMETRIC (3 centered columns), 1 = HONEYCOMB (every other row shifted). */
    val layout: Int = 0,
    /** Index into [PHONE_KEY_EFFECTS]. */
    val keyEffect: Int = 1,
    /** Key width in dp. */
    val keySizeDp: Int = 84,
    val showLetters: Boolean = true,
    val haptics: Boolean = true,
    /** Index into [PHONE_KEY_SOUNDS]. */
    val keySound: Int = 0,
    /** Tab shown first: KEYPAD, FAVORITES, RECENTS, CONTACTS. */
    val startTab: Int = 0,
    /** Show the launcher's own background behind the phone screen. */
    val showBackground: Boolean = true,
    /** How much it is darkened for readability, percent. */
    val dimPercent: Int = 55,
    /** Phone screen accent (#RRGGBB); null = the phone tile's color. */
    val accentColor: String? = null
)

val PHONE_KEY_EFFECTS = listOf("NONE", "GLOW", "RIPPLE", "PULSE", "SPARKS", "FLASH")
val PHONE_KEY_SOUNDS = listOf(
    "OFF", "DTMF", "BLIP", "GLITCH", "LASER", "SONAR", "CLICK", "KEYBOARD", "BUBBLE", "ZAP", "COIN", "DROP",
    "BELL", "PLUCK", "BASS", "NEON HUM", "DATA", "CHIME", "VOID", "MEOW", "WOOF"
)
val PHONE_LAYOUTS = listOf("SYMMETRIC", "HONEYCOMB")
val PHONE_START_TABS = PHONE_TABS

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadTab(
    number: String,
    accent: Color,
    suggestions: List<PhoneContact>,
    onNumber: (String) -> Unit,
    onCall: () -> Unit,
    onPickSuggestion: (PhoneContact) -> Unit,
    config: PhoneConfig
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val tones = remember { KeyTones() }
    androidx.compose.runtime.DisposableEffect(Unit) { onDispose { tones.release() } }
    fun press(ch: Char) {
        if (config.haptics) haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
        tones.play(config.keySound, ch)
    }
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        // Matching contacts while typing.
        Column(modifier = Modifier.fillMaxWidth().height(64.dp)) {
            suggestions.take(2).forEach { c ->
                Row(modifier = Modifier.fillMaxWidth().clickable { onPickSuggestion(c) }.padding(vertical = 5.dp)) {
                    Text(c.name, color = accent, fontFamily = HeadFontFamily, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp)
                }
            }
        }
        // Number readout with a backspace (long-press clears) — right above the keys, like any dialer.
        Row(modifier = Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(44.dp))
            Text(
                text = number.ifEmpty { "_" },
                color = if (number.isEmpty()) LaunColors.dim else LaunColors.fg,
                fontFamily = MonoFontFamily, fontSize = if (number.length > 13) 22.sp else 30.sp, letterSpacing = 2.sp,
                textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f)
            )
            Box(modifier = Modifier.width(44.dp), contentAlignment = Alignment.Center) {
                if (number.isNotEmpty()) Text(
                    "⌫", color = LaunColors.fg, fontSize = 22.sp,
                    modifier = Modifier.combinedClickable(onClick = { onNumber(number.dropLast(1)) }, onLongClick = { onNumber("") }).padding(10.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.foundation.layout.BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            // Never wider than the screen: the key shrinks if the chosen size wouldn't fit.
            val honey = config.layout == 1
            val maxKey = maxWidth / (if (honey) 3.5f else 3.15f)
            val keyW: Dp = minOf(config.keySizeDp.dp, maxKey)
            val keyH: Dp = keyW * 1.1547f
            val rows = listOf("123", "456", "789", "*0#")
            // SYMMETRIC: three centered columns, rows stacked with a small gap (keys never overlap).
            // HONEYCOMB: interlocking rows, every other one shifted half a key.
            val gapX = if (honey) 0.dp else keyW * 0.06f
            val stepY = if (honey) keyH * 0.75f else keyH + keyW * 0.05f
            val boxW = if (honey) keyW * 3.5f else keyW * 3 + gapX * 2
            Box(modifier = Modifier.width(boxW).height(stepY * 3 + keyH)) {
                rows.forEachIndexed { r, keys ->
                    keys.forEachIndexed { c, ch ->
                        val x = (keyW + gapX) * c + if (honey && r % 2 == 1) keyW / 2 else 0.dp
                        HexKey(
                            modifier = Modifier.offset(x, stepY * r).size(keyW, keyH),
                            label = ch.toString(),
                            sub = if (config.showLetters) KEY_LETTERS[ch].orEmpty() else "",
                            accent = accent,
                            effect = config.keyEffect,
                            onClick = { press(ch); onNumber(number + ch) },
                            onLongClick = if (ch == '0') ({ press('+'); onNumber(number + "+") }) else null
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        // Call button in the phone tile's color.
        Box(
            modifier = Modifier.size(width = 96.dp, height = 96.dp * 1.1547f).clip(HexShape).background(accent.copy(alpha = 0.22f))
                .border(2.dp, accent, HexShape).clickable(enabled = number.isNotEmpty(), onClick = onCall),
            contentAlignment = Alignment.Center
        ) {
            Text("CALL", color = if (number.isEmpty()) LaunColors.dim else LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 13.sp, letterSpacing = 2.sp)
        }
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HexKey(modifier: Modifier, label: String, sub: String, accent: Color, effect: Int, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    // Press effect, ramped off the frame clock (works with system animations switched off).
    val t = remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
    var pressCount by remember { mutableStateOf(0) }
    LaunchedEffect(pressCount) {
        if (pressCount == 0) return@LaunchedEffect
        t.floatValue = 0f
        val start = androidx.compose.runtime.withFrameMillis { it }
        while (t.floatValue < 1f) androidx.compose.runtime.withFrameMillis { now -> t.floatValue = ((now - start) / 380f).coerceAtMost(1f) }
    }
    Box(
        modifier = modifier
            .padding(3.dp)
            .graphicsLayer {
                if (effect == 3) { val s = 1f + 0.12f * kotlin.math.sin(Math.PI.toFloat() * t.floatValue).let { if (t.floatValue >= 1f) 0f else it }; scaleX = s; scaleY = s }
            }
            .drawWithContent {
                drawContent()
                val p = t.floatValue
                if (p >= 1f || effect == 0) return@drawWithContent
                val a = 1f - p
                val path = HexShape.createOutline(size, layoutDirection, this).let { (it as? androidx.compose.ui.graphics.Outline.Generic)?.path }
                when (effect) {
                    1 -> if (path != null) for (k in 0..3) drawPath(path, accent.copy(alpha = a * 0.5f / (k + 1)), style = androidx.compose.ui.graphics.drawscope.Stroke((2f + k * 4f) * density))
                    2 -> if (path != null) {
                        val s = 1f + 0.5f * p
                        scale(s) { drawPath(path, accent.copy(alpha = a), style = androidx.compose.ui.graphics.drawscope.Stroke(2f * density)) }
                    }
                    3 -> if (path != null) drawPath(path, accent.copy(alpha = a), style = androidx.compose.ui.graphics.drawscope.Stroke(2f * density))
                    4 -> for (k in 0 until 10) {
                        val ang = k * 0.628f + 0.3f
                        val r = size.minDimension * (0.42f + 0.35f * p)
                        drawCircle(accent.copy(alpha = a), radius = (2.4f - 1.6f * p) * density, center = center + androidx.compose.ui.geometry.Offset(kotlin.math.cos(ang) * r, kotlin.math.sin(ang) * r))
                    }
                    5 -> if (path != null) drawPath(path, accent.copy(alpha = a * 0.55f))
                }
            }
            .clip(HexShape)
            .background(LaunColors.bg2)
            .border(1.dp, LaunColors.border, HexShape)
            .combinedClickable(onClick = { pressCount++; onClick() }, onLongClick = onLongClick?.let { { pressCount++; it() } }),
        contentAlignment = Alignment.Center
    ) {
        // The digit sits exactly in the key's center; letters hang below it without pushing it up.
        Text(
            label, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 24.sp, textAlign = TextAlign.Center,
            style = androidx.compose.ui.text.TextStyle(
                platformStyle = androidx.compose.ui.text.PlatformTextStyle(includeFontPadding = false),
                lineHeightStyle = androidx.compose.ui.text.style.LineHeightStyle(androidx.compose.ui.text.style.LineHeightStyle.Alignment.Center, androidx.compose.ui.text.style.LineHeightStyle.Trim.Both)
            ),
            modifier = Modifier.align(Alignment.Center)
        )
        if (sub.isNotEmpty()) Text(sub, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 8.sp, letterSpacing = 1.sp, modifier = Modifier.align(Alignment.Center).offset(y = 19.dp))
    }
}

/**
 * Key tones, synthesized on the fly (no sound files): DTMF = the classic dual tone, BLIP = a short
 * square-wave chirp per key, GLITCH = a bit-crushed digital burst. Played at MEDIA volume, so they
 * are heard in silent / vibrate mode too (the user picked them explicitly); media volume 0 mutes them.
 */
private class KeyTones {
    private val rate = 22050
    private val cache = HashMap<String, ShortArray>()
    private var track: android.media.AudioTrack? = null

    fun play(kind: Int, ch: Char) {
        if (kind == 0) return
        val pcm = cache.getOrPut("$kind$ch") { synth(kind, ch) }
        runCatching {
            track?.release()
            track = android.media.AudioTrack.Builder()
                .setAudioAttributes(android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_MEDIA).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                .setAudioFormat(android.media.AudioFormat.Builder().setSampleRate(rate).setEncoding(android.media.AudioFormat.ENCODING_PCM_16BIT).setChannelMask(android.media.AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size * 2)
                .setTransferMode(android.media.AudioTrack.MODE_STATIC)
                .build().also { it.write(pcm, 0, pcm.size); it.play() }
        }
    }

    fun release() { runCatching { track?.release() }; track = null }

    private fun synth(kind: Int, ch: Char): ShortArray {
        val keys = "123456789*0#+"
        val i = keys.indexOf(ch).coerceAtLeast(0)
        val step = 1f + i * 0.045f                       // gentle pitch rise across the keys
        val rnd = java.util.Random(31L * kind + i)
        val ms = when (kind) { 6 -> 20; 7 -> 45; 12, 17, 18 -> 320; 19 -> 380; 20 -> 220; 13 -> 260; 5 -> 240; else -> 110 }
        val n = rate * ms / 1000
        val out = FloatArray(n)
        val tau = (2 * Math.PI).toFloat()
        fun sin(f: Float, t: Float) = kotlin.math.sin(tau * f * t)
        fun sq(f: Float, t: Float) = if (((t * f) % 1f) < 0.5f) 1f else -1f
        fun saw(f: Float, t: Float) = ((t * f) % 1f) * 2f - 1f
        fun noise() = rnd.nextFloat() * 2f - 1f
        var phase = 0f
        // Karplus-Strong buffer for PLUCK.
        val ks = FloatArray((rate / (196f * step)).toInt().coerceAtLeast(2)) { noise() }
        var ksI = 0
        // One-pole low-pass state for noisy sounds.
        var lp = 0f
        for (s in 0 until n) {
            val t = s.toFloat() / rate
            val p = s.toFloat() / n                      // 0..1 through the sound
            val dec = (1f - p).let { it * it }
            out[s] = when (kind) {
                1 -> { val rowF = floatArrayOf(697f, 770f, 852f, 941f); val colF = floatArrayOf(1209f, 1336f, 1477f)
                    (sin(rowF[(i / 3).coerceAtMost(3)], t) + sin(colF[i % 3], t)) * 0.35f * dec }
                2 -> sq(900f * step + 600f * p, t) * 0.25f * dec                                   // BLIP
                3 -> { val f = 420f * step; val hold = rnd.nextFloat() * 2 - 1                   // GLITCH
                    val v = if ((s / 400) % 3 == 0) hold else saw(f, t); (kotlin.math.round(v * 6f) / 6f) * 0.3f * dec }
                4 -> { phase += tau * (2400f * step * (1f - p) + 260f) / rate; kotlin.math.sin(phase) * 0.35f * dec }  // LASER
                5 -> { val f = 1150f * step; (sin(f, t) + 0.4f * sin(f, (t - 0.07f).coerceAtLeast(0f)) * (if (t > 0.07f) 1f else 0f)) * 0.3f * kotlin.math.exp(-p * 5f) } // SONAR
                6 -> { lp += 0.5f * (noise() - lp); lp * 0.8f * (1f - p) }                       // CLICK
                7 -> { lp += 0.35f * (noise() - lp); (if (p < 0.25f) lp * 0.9f else 0f) + sin(150f * step, t) * 0.4f * kotlin.math.exp(-p * 6f) } // KEYBOARD
                8 -> { phase += tau * (300f + 700f * p * p) * step / rate; kotlin.math.sin(phase) * 0.35f * kotlin.math.sin(Math.PI.toFloat() * p) } // BUBBLE
                9 -> (noise() * 0.5f + sq(80f * step, t) * 0.5f) * 0.3f * dec * (if ((s / 220) % 2 == 0) 1f else 0.4f) // ZAP
                10 -> sq(if (p < 0.35f) 988f * step else 1319f * step, t) * 0.22f * (if (p < 0.35f) 1f else dec)    // COIN
                11 -> { phase += tau * (600f + 900f * p) * step / rate; kotlin.math.sin(phase) * 0.4f * kotlin.math.exp(-p * 7f) } // DROP
                12 -> { val f = 520f * step; (sin(f, t) + 0.5f * sin(f * 2.76f, t) + 0.25f * sin(f * 5.4f, t)) * 0.25f * kotlin.math.exp(-p * 4f) } // BELL
                13 -> { val a = ks[ksI]; val b = ks[(ksI + 1) % ks.size]; ks[ksI] = (a + b) * 0.497f; ksI = (ksI + 1) % ks.size; a * 0.5f } // PLUCK
                14 -> (sin(62f * step, t) + 0.35f * sin(124f * step, t)) * 0.55f * dec                // BASS
                15 -> { val f = 120f * step; (saw(f, t) * 0.5f + sin(f * 2, t) * 0.3f) * 0.3f * (0.6f + 0.4f * kotlin.math.sin(tau * 31f * t)) * dec } // NEON HUM
                16 -> sq(800f + 1600f * ((s / (rate / 125)) * 7919 % 97) / 97f, t) * 0.2f * dec      // DATA
                17 -> { val f = 660f * step; (sin(f, t) + 0.7f * sin(f * 1.5f, t)) * 0.25f * kotlin.math.exp(-p * 3.5f) } // CHIME
                18 -> { var v = 0f; for (e in 0..4) { val td = t - e * 0.05f; if (td > 0f) v += sin(200f * step, td) * kotlin.math.exp(-td * 9f) * (0.6f / (e + 1)) }; v * 0.6f } // VOID
                19 -> {                                                                         // MEOW
                    // Pitch rises then falls ("mi-a-u"), vowel formants glide i → a → u.
                    val f0 = (520f + 260f * kotlin.math.sin(Math.PI.toFloat() * p) - 120f * p) * (0.92f + 0.08f * step)
                    phase += tau * f0 / rate
                    val f1 = if (p < 0.5f) 350f + 700f * (p / 0.5f) else 1050f - 700f * ((p - 0.5f) / 0.5f)
                    val f2 = if (p < 0.4f) 2300f - 800f * (p / 0.4f) else 1500f - 700f * ((p - 0.4f) / 0.6f)
                    var v = 0f
                    for (k in 1..14) {
                        val fk = f0 * k
                        val g = kotlin.math.exp(-((fk - f1) / 260f).let { it * it }) + 0.6f * kotlin.math.exp(-((fk - f2) / 340f).let { it * it })
                        v += kotlin.math.sin(phase * k) * g / k * 2f
                    }
                    v * 0.35f * kotlin.math.sin(Math.PI.toFloat() * p).coerceAtLeast(0f).let { kotlin.math.sqrt(it) }
                }
                else -> {                                                                       // WUFF (bark)
                    // Sharp attack, pitch dropping fast, rough throat noise through a ~900 Hz formant.
                    val f0 = (380f - 220f * p) * (0.9f + 0.1f * step)
                    phase += tau * f0 / rate
                    lp += 0.25f * (noise() - lp)
                    var v = 0f
                    for (k in 1..10) { val fk = f0 * k; val g = kotlin.math.exp(-((fk - 900f) / 420f).let { it * it }) + 0.4f; v += kotlin.math.sin(phase * k) * g / k }
                    val env = (if (p < 0.04f) p / 0.04f else kotlin.math.exp(-(p - 0.04f) * 6f)) * (if (p > 0.55f) 0.5f else 1f)
                    (v * 0.45f + lp * 0.5f) * env
                }
            }
        }
        // Soft fade-in/out so nothing clicks, then 16-bit.
        val fade = (rate * 0.003f).toInt()
        return ShortArray(n) { s ->
            val g = minOf(1f, s / fade.toFloat(), (n - 1 - s) / fade.toFloat()).coerceAtLeast(0f)
            (out[s].coerceIn(-1f, 1f) * g * Short.MAX_VALUE).toInt().toShort()
        }
    }
}

@Composable
private fun CallRow(r: RecentCall, accent: Color, onClick: () -> Unit) {
    val (glyph, color) = when (r.type) {
        CallLog.Calls.INCOMING_TYPE -> "↙" to LaunColors.fg
        CallLog.Calls.OUTGOING_TYPE -> "↗" to accent
        CallLog.Calls.MISSED_TYPE, CallLog.Calls.REJECTED_TYPE -> "✕" to Color(0xFFFF2D3C)
        else -> "·" to LaunColors.dim
    }
    Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(glyph, color = color, fontSize = 15.sp, modifier = Modifier.width(26.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(r.name ?: r.number, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (r.name != null) Text(r.number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp)
        }
        Text(SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(Date(r.date)), color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 0.8.sp, modifier = Modifier.padding(top = 14.dp))
}

/** Contacts whose number contains the typed digits, or whose name fits the typed keys (T9). */
private fun matchByNumber(contacts: List<PhoneContact>, typed: String): List<PhoneContact> {
    val digits = typed.filter(Char::isDigit)
    if (digits.length < 2) return emptyList()
    fun t9(name: String) = searchKey(name).map { ch -> KEY_LETTERS.entries.firstOrNull { it.value.contains(ch.uppercaseChar()) }?.key ?: ch }.joinToString("")
    return contacts.filter { it.number.filter(Char::isDigit).contains(digits) || t9(it.name).contains(digits) }.distinctBy { it.name + it.number }
}

private suspend fun loadContacts(context: Context): List<PhoneContact> = withContext(Dispatchers.IO) {
    val out = ArrayList<PhoneContact>()
    runCatching {
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.STARRED),
            null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE NOCASE ASC"
        )?.use { c ->
            while (c.moveToNext()) {
                val name = c.getString(0) ?: continue
                val num = c.getString(1) ?: continue
                out += PhoneContact(name, num, c.getInt(2) == 1)
            }
        }
    }
    out
}

private suspend fun loadRecents(context: Context): List<RecentCall> = withContext(Dispatchers.IO) {
    val out = ArrayList<RecentCall>()
    runCatching {
        context.contentResolver.query(
            CallLog.Calls.CONTENT_URI,
            arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE),
            null, null, CallLog.Calls.DATE + " DESC"
        )?.use { c ->
            while (c.moveToNext() && out.size < 60) {
                out += RecentCall(c.getString(0)?.takeIf { it.isNotBlank() }, c.getString(1) ?: "", c.getInt(2), c.getLong(3))
            }
        }
    }
    out
}

/** Same phone number regardless of spaces, dashes or the country prefix (last 8 digits match). */
private fun sameNumber(a: String, b: String): Boolean {
    val x = a.filter(Char::isDigit)
    val y = b.filter(Char::isDigit)
    if (x.isEmpty() || y.isEmpty()) return false
    return x.takeLast(8) == y.takeLast(8)
}
