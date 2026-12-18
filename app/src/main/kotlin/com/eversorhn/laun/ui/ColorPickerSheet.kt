package com.eversorhn.laun.ui

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.verticalScroll
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import com.eversorhn.laun.data.AppInfo
import com.eversorhn.laun.ui.theme.LaunColors
import com.eversorhn.laun.ui.theme.MonoFontFamily
import com.eversorhn.laun.ui.theme.TILE_COLOR_PALETTE

/**
 * Long-press tile-coloring popover — direct port of the 20-swatch color-popover in demo.html,
 * anchored near the press position instead of a full-screen sheet, matching its "small popover
 * that appears where you pressed" feel.
 */
@Composable
fun ColorPickerSheet(
    anchor: Offset,
    slotApps: List<AppInfo>,
    sizePercent: Int,
    onSizeChange: (Int) -> Unit,
    onResetSize: () -> Unit,
    onPick: (String) -> Unit,
    onReset: () -> Unit,
    hasIconOverride: Boolean,
    onChooseIcon: () -> Unit,
    onResetIcon: () -> Unit,
    onEditApps: () -> Unit,
    onRename: () -> Unit,
    /** The app's own shortcuts — Android only provides them while Launcher is the default launcher. */
    shortcuts: List<android.content.pm.ShortcutInfo> = emptyList(),
    onShortcut: (android.content.pm.ShortcutInfo) -> Unit = {},
    onAppInfo: () -> Unit = {},
    /** Current tile effect name (TILE_EFFECTS) and the action opening the effect picker. */
    effectName: String = "NONE",
    onEffectClick: () -> Unit = {},
    onClearTile: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val singleApp = slotApps.singleOrNull()
    Popup(
        popupPositionProvider = object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: androidx.compose.ui.unit.IntRect,
                windowSize: androidx.compose.ui.unit.IntSize,
                layoutDirection: androidx.compose.ui.unit.LayoutDirection,
                popupContentSize: androidx.compose.ui.unit.IntSize
            ): IntOffset {
                var x = anchor.x.toInt()
                var y = anchor.y.toInt()
                if (x + popupContentSize.width > windowSize.width - 8) x = windowSize.width - popupContentSize.width - 8
                if (y + popupContentSize.height > windowSize.height - 8) y = windowSize.height - popupContentSize.height - 8
                if (x < 8) x = 8
                if (y < 8) y = 8
                return IntOffset(x, y)
            }
        },
        onDismissRequest = onDismiss,
        // Default Popup isn't focusable, so it never intercepts the system back button — a back
        // press would instead fall through to the grid's own BackHandler and close the grid while
        // leaving this popover stranded on screen. focusable = true makes it own back-press
        // dismissal like every other sheet in the app (all of which are Dialogs, focusable by default).
        properties = androidx.compose.ui.window.PopupProperties(focusable = true)
    ) {
        Column(
            modifier = Modifier
                .width(216.dp)
                .background(Color(0xF20D0D0D))
                .border(1.dp, LaunColors.border)
                .padding(12.dp)
        ) {
            // Shortcuts first — they're the most direct action this menu offers.
            if (shortcuts.isNotEmpty()) {
                shortcuts.forEach { sc ->
                    Text(
                        text = "› " + (sc.shortLabel ?: sc.longLabel ?: "").toString().uppercase(),
                        color = LaunColors.fg,
                        fontFamily = MonoFontFamily,
                        fontSize = 9.5.sp,
                        letterSpacing = 1.sp,
                        maxLines = 1,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onShortcut(sc); onDismiss() }
                            .padding(vertical = 7.dp)
                    )
                }
                Box(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(1.dp).background(LaunColors.border))
            }
            Text(
                text = "CHOOSE TILE COLOR",
                color = LaunColors.dim,
                fontFamily = MonoFontFamily,
                fontSize = 9.5.sp,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(bottom = 8.dp)
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(TILE_COLOR_PALETTE) { color ->
                    ColorSwatch(color) { onPick(color.toHex()) }
                }
            }
            ActionRow(text = "RESET COLOR", onClick = onReset)
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SIZE",
                    color = LaunColors.dim,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.sp
                )
                Text(
                    text = "$sizePercent%",
                    color = LaunColors.fg,
                    fontFamily = MonoFontFamily,
                    fontSize = 9.5.sp,
                    letterSpacing = 1.sp
                )
            }
            CorpoSlider(
                value = sizePercent.toFloat(),
                onValueChange = { onSizeChange(kotlin.math.round(it).toInt()) },
                valueRange = 50f..200f,
                modifier = Modifier.padding(top = 4.dp)
            )
            ActionRow(text = "RESET SIZE", onClick = onResetSize)
            if (slotApps.isNotEmpty()) ActionRow(text = "EFFECT: $effectName", onClick = onEffectClick)
            if (singleApp != null) {
                ActionRow(text = "CHOOSE ICON", onClick = onChooseIcon)
                if (hasIconOverride) {
                    ActionRow(text = "RESET ICON", onClick = onResetIcon)
                }
                ActionRow(text = "APP INFO", onClick = { onAppInfo(); onDismiss() })
                ActionRow(text = "UNINSTALL", onClick = {
                    val del = Intent(Intent.ACTION_DELETE, Uri.parse("package:${singleApp.realPackage}"))
                    singleApp.user?.let { del.putExtra(Intent.EXTRA_USER, it) }
                    runCatching { context.startActivity(del) }
                    onDismiss()
                })
            }
            ActionRow(text = if (singleApp != null) "RENAME" else "RENAME FOLDER", onClick = onRename)
            ActionRow(text = "EDIT APPS", onClick = onEditApps)
            ActionRow(text = if (singleApp != null) "CLEAR TILE" else "CLEAR FOLDER", onClick = onClearTile)
        }
    }
}

@Composable
private fun ActionRow(text: String, onClick: () -> Unit) {
    Text(
        text = text,
        color = LaunColors.dim,
        fontFamily = MonoFontFamily,
        fontSize = 9.5.sp,
        letterSpacing = 1.sp,
        fontWeight = FontWeight.Normal,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .border(1.dp, LaunColors.border)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        textAlign = androidx.compose.ui.text.style.TextAlign.Center
    )
}

@Composable
internal fun ColorSwatch(color: Color, onClick: () -> Unit) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .background(color)
            .border(1.dp, Color.White.copy(alpha = 0.15f))
            .clickable(onClick = onClick)
    )
}

internal fun Color.toHex(): String =
    "#%02X%02X%02X".format((red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt())

/**
 * Picks a tile's idle effect and its own color (independent of the tile color). Applies live —
 * the screen behind isn't dimmed, so the tile itself is the preview.
 */
@Composable
internal fun TileEffectDialog(
    effect: Int,
    colorHex: String?,
    immersiveEnabled: Boolean,
    onChange: (effect: Int, colorHex: String?) -> Unit,
    onDismiss: () -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        HideSystemBarsWhileShown(immersiveEnabled)
        val view = androidx.compose.ui.platform.LocalView.current
        androidx.compose.runtime.SideEffect { (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window?.setDimAmount(0f) }
        Column(
            modifier = Modifier
                .width(260.dp)
                .then(Modifier.heightIn(max = 460.dp)) // 20 effects: the list scrolls
                .background(Color(0xF20D0D0D))
                .border(1.dp, LaunColors.border)
                .padding(14.dp)
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("TILE EFFECT", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.5.sp, letterSpacing = 1.sp)
                Text("DONE", color = LaunColors.fg, fontFamily = MonoFontFamily, fontSize = 9.5.sp, letterSpacing = 1.sp, modifier = Modifier.clickable(onClick = onDismiss))
            }
            com.eversorhn.laun.data.TILE_EFFECTS.chunked(2).forEachIndexed { row, pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    pair.forEachIndexed { col, name ->
                        val idx = row * 2 + col
                        val selected = idx == effect
                        Text(
                            text = name,
                            color = if (selected) LaunColors.fg else LaunColors.dim,
                            fontFamily = MonoFontFamily,
                            fontSize = 9.5.sp,
                            letterSpacing = 1.sp,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            modifier = Modifier
                                .weight(1f)
                                .border(1.dp, if (selected) LaunColors.fg else LaunColors.border)
                                .clickable { onChange(idx, colorHex) }
                                .padding(vertical = 8.dp)
                        )
                    }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
            Text("EFFECT COLOR", color = LaunColors.dim, fontFamily = MonoFontFamily, fontSize = 9.5.sp, letterSpacing = 1.sp, modifier = Modifier.padding(top = 12.dp, bottom = 8.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(5),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(TILE_COLOR_PALETTE) { color ->
                    val hex = color.toHex()
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .background(color)
                            .border(if (hex == colorHex) 2.dp else 1.dp, if (hex == colorHex) LaunColors.fg else Color.White.copy(alpha = 0.15f))
                            .clickable { onChange(if (effect == 0) 1 else effect, hex) }
                    )
                }
            }
            ActionRow(text = if (colorHex == null) "✓ SAME AS TILE" else "SAME AS TILE", onClick = { onChange(effect, null) })
        }
    }
}
