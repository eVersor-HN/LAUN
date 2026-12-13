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
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var tab by remember { mutableStateOf(0) }
    var number by remember { mutableStateOf("") }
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(LaunColors.bg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("PHONE", color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 11.sp, letterSpacing = 3.sp, modifier = Modifier.weight(1f))
                Text(
                    "SYSTEM APP",
                    color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 1.sp,
                    modifier = Modifier.border(1.dp, LaunColors.border).clickable { onOpenSystemPhone(); onDismiss() }.padding(horizontal = 10.dp, vertical = 6.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "CLOSE",
                    color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 9.sp, letterSpacing = 1.sp,
                    modifier = Modifier.border(1.dp, LaunColors.border).clickable { onDismiss() }.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
            SegmentedRow(label = "", options = PHONE_TABS, selected = tab, onSelect = { tab = it })

            when (tab) {
                0 -> KeypadTab(
                    number = number,
                    accent = accent,
                    suggestions = remember(number, contacts) { matchByNumber(contacts, number) },
                    onNumber = { number = it },
                    onCall = { call(number) },
                    onPickSuggestion = { call(it.number) }
                )
                1 -> {
                    val favs = contacts.filter { it.starred }.distinctBy { it.name }
                    if (favs.isEmpty()) Hint(if (contacts.isEmpty()) "ALLOW CONTACTS TO SEE FAVORITES" else "STAR CONTACTS IN YOUR CONTACTS APP TO SEE THEM HERE")
                    LazyVerticalGrid(columns = GridCells.Fixed(2), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                        items(favs) { c ->
                            Column(
                                modifier = Modifier.fillMaxWidth().height(86.dp).border(1.dp, accent.copy(alpha = 0.7f)).background(accent.copy(alpha = 0.10f))
                                    .clickable { call(c.number) }.padding(12.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(c.name, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(c.number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, maxLines = 1)
                            }
                        }
                    }
                }
                2 -> {
                    if (recents.isEmpty()) Hint(if (granted(Manifest.permission.READ_CALL_LOG)) "NO CALLS YET" else "CALL LOG NOT ALLOWED — APP INFO → PERMISSIONS → CALL LOGS")
                    LazyColumn(modifier = Modifier.padding(top = 8.dp)) {
                        items(recents) { r ->
                            // Name from the contacts when the call log has none cached.
                            val named = if (r.name != null) r else r.copy(name = contacts.firstOrNull { sameNumber(it.number, r.number) }?.name)
                            CallRow(named, accent) { call(r.number) }
                        }
                    }
                }
                else -> {
                    SearchField(query = query, onQueryChange = { query = it }, autoFocus = false, onSubmit = {})
                    val shown = remember(query, contacts) {
                        val q = searchKey(query.trim())
                        contacts.filter { q.isEmpty() || searchKey(it.name).contains(q) || it.number.filter(Char::isDigit).contains(q.filter(Char::isDigit).ifEmpty { "\u0000" }) }
                            .distinctBy { it.name + it.number }
                    }
                    if (contacts.isEmpty()) Hint("ALLOW CONTACTS TO SEE THEM HERE")
                    LazyColumn(modifier = Modifier.padding(top = 8.dp)) {
                        items(shown) { c ->
                            Row(modifier = Modifier.fillMaxWidth().clickable { call(c.number) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(c.name, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 15.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(c.number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeypadTab(
    number: String,
    accent: Color,
    suggestions: List<PhoneContact>,
    onNumber: (String) -> Unit,
    onCall: () -> Unit,
    onPickSuggestion: (PhoneContact) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Number readout with a backspace (long-press clears).
        Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = number.ifEmpty { "_" },
                color = if (number.isEmpty()) LaunColors.dim else LaunColors.fg,
                fontFamily = MonoFontFamily, fontSize = if (number.length > 13) 22.sp else 30.sp, letterSpacing = 2.sp,
                textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f)
            )
            if (number.isNotEmpty()) {
                Text(
                    "⌫", color = LaunColors.fg, fontSize = 22.sp,
                    modifier = Modifier.combinedClickable(onClick = { onNumber(number.dropLast(1)) }, onLongClick = { onNumber("") }).padding(10.dp)
                )
            }
        }
        // Matching contacts while typing.
        Column(modifier = Modifier.fillMaxWidth().height(64.dp)) {
            suggestions.take(2).forEach { c ->
                Row(modifier = Modifier.fillMaxWidth().clickable { onPickSuggestion(c) }.padding(vertical = 5.dp)) {
                    Text(c.name, color = accent, fontFamily = HeadFontFamily, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(c.number, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp)
                }
            }
        }
        Spacer(Modifier.weight(1f))
        // Honeycomb keypad: 4 rows of 3 pointy-top hexes, every other row shifted half a key.
        val keyW: Dp = 84.dp
        val keyH: Dp = keyW * 1.1547f
        val rows = listOf("123", "456", "789", "*0#")
        Box(modifier = Modifier.width(keyW * 3.5f).height(keyH * 0.75f * 3 + keyH)) {
            rows.forEachIndexed { r, keys ->
                keys.forEachIndexed { c, ch ->
                    val x = keyW * c + if (r % 2 == 1) keyW / 2 else 0.dp
                    val y = keyH * 0.75f * r
                    HexKey(
                        modifier = Modifier.offset(x, y).size(keyW, keyH),
                        label = ch.toString(),
                        sub = KEY_LETTERS[ch].orEmpty(),
                        onClick = { onNumber(number + ch) },
                        onLongClick = if (ch == '0') ({ onNumber(number + "+") }) else null
                    )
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
private fun HexKey(modifier: Modifier, label: String, sub: String, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    Box(
        modifier = modifier.padding(3.dp).clip(HexShape).background(LaunColors.bg2).border(1.dp, LaunColors.border, HexShape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 24.sp)
            if (sub.isNotEmpty()) Text(sub, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 8.sp, letterSpacing = 1.sp)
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
