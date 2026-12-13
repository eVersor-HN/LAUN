package com.eversorhn.laun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eversorhn.laun.data.AppInfo
import com.eversorhn.laun.ui.theme.HeadFontFamily
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.MonoFontFamily

/**
 * Swipe-up-anywhere search — a lighter, single-purpose cousin of [AppPickerSheet]: search, then
 * tap an app to launch it directly. Also auto-launches on its own the moment the query narrows
 * the list down to exactly one match, so typing enough of a name is enough on its own — no need
 * to also tap it. Long-pressing an entry offers to hide that app from this list (restored from
 * Settings → SYSTEM → HIDDEN APPS).
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun AppLaunchSearchSheet(
    apps: List<AppInfo>,
    immersiveEnabled: Boolean,
    onLaunch: (AppInfo) -> Unit,
    onHideApp: (AppInfo) -> Unit,
    onDismiss: () -> Unit,
    /** AUTO-OPEN: launch as soon as the typed text fits exactly one app. */
    autoOpen: Boolean = true
) {
    var query by remember { mutableStateOf("") }
    var launched by remember { mutableStateOf(false) }
    var hideTarget by remember { mutableStateOf<AppInfo?>(null) }
    val filtered = remember(apps, query) { rankApps(apps, query) }
    // AUTO-OPEN: as soon as exactly one app name contains everything typed so far (case, accents
    // and umlauts ignored), open it. Fuzzy letters-in-order hits don't count, they're guesses.
    LaunchedEffect(query) {
        val q = searchKey(query.trim())
        if (!autoOpen || launched || q.isEmpty()) return@LaunchedEffect
        val hits = apps.filter { searchKey(it.label).contains(q) }
        if (hits.size == 1) { launched = true; onLaunch(hits[0]) }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)

        // More of the screen is free once the keyboard's gone — grow into it instead of leaving
        // dead space, same idea as dismissing the keyboard to see more of a normal search result.
        val imeVisible = WindowInsets.isImeVisible
        val maxHeight = if (imeVisible) 520.dp else 640.dp
        val listHeight = if (imeVisible) 400.dp else 520.dp

        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .heightIn(max = maxHeight)
                .background(LaunColors.bg2)
                .border(1.dp, LaunColors.border)
                .padding(vertical = 16.dp)
        ) {
            Text(
                text = "LAUNCH APP",
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
            )

            SearchField(query = query, onQueryChange = { query = it }, autoFocus = true, onSubmit = { filtered.firstOrNull()?.let(onLaunch) })

            if (filtered.isEmpty()) {
                Text(
                    text = "No results.",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(listHeight)) {
                    items(filtered, key = { it.packageName }) { app ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { onLaunch(app) },
                                    onLongClick = { hideTarget = app }
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.Start
                        ) {
                            Text(
                                text = highlightedLabel(app.label, query),
                                color = LaunColors.fg,
                                fontFamily = HeadFontFamily,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }

    // Long-press confirmation — one deliberate step before an app vanishes from the list, since
    // a long-press that was meant as a slow tap would otherwise silently hide the wrong app.
    hideTarget?.let { app ->
        Dialog(onDismissRequest = { hideTarget = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            HideSystemBarsWhileShown(immersiveEnabled)

            Column(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .background(LaunColors.bg2)
                    .border(1.dp, LaunColors.border)
                    .padding(20.dp)
            ) {
                Text(
                    text = "HIDE FROM SEARCH",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = app.label,
                    color = LaunColors.fg,
                    fontFamily = HeadFontFamily,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Text(
                    text = "RESTORE ANY TIME VIA SETTINGS → SYSTEM → HIDDEN APPS",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.sp,
                    letterSpacing = 0.6.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "CANCEL",
                        color = LaunColors.dim,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.clickable { hideTarget = null }
                    )
                    Text(
                        text = "HIDE",
                        color = LaunColors.fg,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        textAlign = TextAlign.End,
                        modifier = Modifier.clickable {
                            onHideApp(app)
                            hideTarget = null
                        }
                    )
                }
            }
        }
    }
}

/** Lowercase, accents/umlauts folded ("Übersetzer" → "ubersetzer", "ß" → "ss") for matching. */
internal fun searchKey(s: String): String =
    java.text.Normalizer.normalize(s.lowercase().replace("ß", "ss"), java.text.Normalizer.Form.NFD)
        .replace(Regex("\\p{Mn}+"), "")
