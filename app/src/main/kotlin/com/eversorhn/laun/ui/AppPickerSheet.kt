package com.eversorhn.laun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eversorhn.laun.data.AppInfo
import com.eversorhn.laun.data.MAX_CUSTOM_APP_NAME_LENGTH
import com.eversorhn.laun.ui.theme.HeadFontFamily
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.MonoFontFamily

/**
 * App picker for a grid slot — tapping an empty tile opens this, as does "EDIT APPS" on an
 * occupied one.
 *
 * Built for the fewest taps: for an empty tile ([singleTapAssigns]) one tap on an app assigns it
 * and closes. A long press starts a selection instead (folder mode) — from then on taps toggle and
 * DONE confirms. Editing an existing tile opens straight in selection mode with its apps checked.
 * The keyboard only comes up when the search field is tapped, so the list isn't half-hidden.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppPickerSheet(
    apps: List<AppInfo>,
    initiallySelected: Set<String>,
    immersiveEnabled: Boolean,
    singleTapAssigns: Boolean = initiallySelected.isEmpty(),
    onConfirm: (List<String>) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf(initiallySelected) }
    val selecting = !singleTapAssigns || selected.isNotEmpty()
    val filtered = remember(apps, query) { rankApps(apps, query) }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)

        Column(
            modifier = Modifier
                .widthIn(max = 340.dp)
                .heightIn(max = 560.dp)
                .background(LaunColors.bg2)
                .border(1.dp, LaunColors.border)
                .padding(vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = when {
                        selected.size > 1 -> "FOLDER (${selected.size})"
                        selecting -> "CHOOSE APPS"
                        else -> "TAP = ADD · HOLD = FOLDER"
                    },
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp
                )
                if (selecting) {
                    Text(
                        text = "DONE",
                        color = LaunColors.fg,
                        fontFamily = MonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        modifier = Modifier.clickable { onConfirm(selected.toList()) }
                    )
                }
            }

            SearchField(query = query, onQueryChange = { query = it }, autoFocus = false, onSubmit = {
                if (!selecting) filtered.firstOrNull()?.let { onConfirm(listOf(it.packageName)) }
            })

            if (filtered.isEmpty()) {
                Text(
                    text = if (apps.isEmpty()) "No more apps available." else "No results.",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(20.dp)
                )
            } else {
                LazyColumn(modifier = Modifier.fillMaxWidth().height(440.dp)) {
                    items(filtered, key = { it.packageName }) { app ->
                        val isSelected = app.packageName in selected
                        fun toggle() {
                            selected = if (isSelected) selected - app.packageName else selected + app.packageName
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = { if (selecting) toggle() else onConfirm(listOf(app.packageName)) },
                                    onLongClick = { toggle() }
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = highlightedLabel(app.label, query),
                                color = if (isSelected || !selecting) LaunColors.fg else LaunColors.dim,
                                fontFamily = HeadFontFamily,
                                fontSize = 13.sp
                            )
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .border(1.dp, LaunColors.fg)
                                        .background(LaunColors.fg)
                                ) {
                                    Text(
                                        text = "✓",
                                        color = LaunColors.bg,
                                        fontSize = 11.sp,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** The terminal-style search box shared by the app picker and app search. [onSubmit] fires on
 *  the keyboard's enter/search key. */
@Composable
internal fun SearchField(query: String, onQueryChange: (String) -> Unit, autoFocus: Boolean, onSubmit: () -> Unit) {
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    if (autoFocus) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .border(1.dp, LaunColors.border)
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        if (query.isEmpty()) {
            Text(text = "SEARCH_", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 12.sp, letterSpacing = 0.6.sp)
        }
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = TextStyle(color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 12.sp, letterSpacing = 0.6.sp),
            cursorBrush = androidx.compose.ui.graphics.SolidColor(LaunColors.fg),
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Go),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { onSubmit() }),
            modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
        )
    }
}

/**
 * Search ranking: name starts with the query, then a word in the name starts with it, then it
 * appears anywhere, then the letters appear in order ("gm" → Gmail). Alphabetical within each.
 */
internal fun rankApps(apps: List<AppInfo>, query: String): List<AppInfo> {
    val q = query.trim()
    if (q.isEmpty()) return apps
    fun score(label: String): Int {
        val l = label.lowercase()
        val ql = q.lowercase()
        return when {
            l.startsWith(ql) -> 0
            l.split(' ', '-', '_', '.').any { it.startsWith(ql) } -> 1
            l.contains(ql) -> 2
            // Letters-in-order only from the first letter on and for short queries ("gm" → Gmail) —
            // longer ones matched unrelated names ("sett" → MorseLightCrypt).
            ql.length <= 4 && l.startsWith(ql.first()) && isSubsequence(ql, l) -> 3
            else -> -1
        }
    }
    return apps.map { it to score(it.label) }.filter { it.second >= 0 }.sortedWith(compareBy({ it.second }, { it.first.label.lowercase() })).map { it.first }
}

private fun isSubsequence(q: String, s: String): Boolean {
    var i = 0
    for (c in s) if (i < q.length && c == q[i]) i++
    return i == q.length
}

/** Small rename dialog — used for single tiles (custom app name) and folders (folder name). */
@Composable
internal fun RenameDialog(
    title: String,
    initial: String,
    immersiveEnabled: Boolean,
    /** null = reset to the default name. */
    onSave: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    var name by remember { mutableStateOf(initial) }
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        keyboard?.show()
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .background(LaunColors.bg2)
                .border(1.dp, LaunColors.border)
                .padding(20.dp)
        ) {
            Text(text = title, color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 10.sp, letterSpacing = 1.sp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .border(1.dp, LaunColors.border)
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                BasicTextField(
                    value = name,
                    onValueChange = { if (it.length <= MAX_CUSTOM_APP_NAME_LENGTH) name = it },
                    singleLine = true,
                    textStyle = TextStyle(color = LaunColors.fg, fontFamily = HeadFontFamily, fontSize = 13.sp),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(LaunColors.fg),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { onSave(name) }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester)
                )
            }
            Text(
                text = "${name.length}/$MAX_CUSTOM_APP_NAME_LENGTH",
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(modifier = Modifier.fillMaxWidth().padding(top = 18.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    text = "RESET",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.clickable { onSave(null) }.padding(6.dp)
                )
                Text(
                    text = "SAVE",
                    color = LaunColors.fg,
                    fontFamily = MonoFontFamily,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.clickable { onSave(name) }.padding(6.dp)
                )
            }
        }
    }
}

/** Highlights the first case-insensitive occurrence of [query] inside [label] in the search-match
 *  red — shared with [AppLaunchSearchSheet]'s result list. */
internal fun highlightedLabel(label: String, query: String): AnnotatedString {
    if (query.isBlank()) return AnnotatedString(label)
    val idx = label.indexOf(query, ignoreCase = true)
    if (idx < 0) return AnnotatedString(label)
    return buildAnnotatedString {
        append(label.substring(0, idx))
        withStyle(SpanStyle(color = LaunColors.searchMatch)) {
            append(label.substring(idx, idx + query.length))
        }
        append(label.substring(idx + query.length))
    }
}
