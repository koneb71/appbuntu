package dev.appbuntu.terminal

import android.view.KeyEvent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

private data class Key(val label: String, val code: Int)

private val keys = listOf(
    Key("Esc", KeyEvent.KEYCODE_ESCAPE), Key("Tab", KeyEvent.KEYCODE_TAB),
    Key("←", KeyEvent.KEYCODE_DPAD_LEFT), Key("↓", KeyEvent.KEYCODE_DPAD_DOWN), Key("↑", KeyEvent.KEYCODE_DPAD_UP), Key("→", KeyEvent.KEYCODE_DPAD_RIGHT),
    Key("Home", KeyEvent.KEYCODE_MOVE_HOME), Key("End", KeyEvent.KEYCODE_MOVE_END),
    Key("PgUp", KeyEvent.KEYCODE_PAGE_UP), Key("PgDn", KeyEvent.KEYCODE_PAGE_DOWN),
    Key("-", KeyEvent.KEYCODE_MINUS), Key("/", KeyEvent.KEYCODE_SLASH), Key("|", KeyEvent.KEYCODE_BACKSLASH),
)

@Composable
fun ExtraKeysRow(webView: TerminalWebView?, onKeyboard: () -> Unit) {
    var ctrl by remember { mutableStateOf(false) }
    var alt by remember { mutableStateOf(false) }
    Surface(tonalElevation = 2.dp) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = onKeyboard) { Text("⌨") }
            FilterChip(selected = ctrl, onClick = { ctrl = !ctrl }, label = { Text("Ctrl") })
            FilterChip(selected = alt, onClick = { alt = !alt }, label = { Text("Alt") })
            keys.forEach { k ->
                TextButton(onClick = {
                    var meta = 0
                    if (ctrl) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
                    if (alt) meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
                    val shift = k.label == "|"
                    if (shift) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
                    webView?.pressKey(k.code, meta)
                    ctrl = false; alt = false
                }) { Text(k.label, style = MaterialTheme.typography.labelLarge.copy(fontFamily = FontFamily.Monospace)) }
            }
        }
    }
}
