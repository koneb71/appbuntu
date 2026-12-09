package dev.appbuntu.desktop

import android.util.DisplayMetrics
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appbuntu.runtime.BackendStatus
import dev.appbuntu.runtime.Geometry
import dev.appbuntu.runtime.RuntimeController
import dev.appbuntu.runtime.RuntimeSettings
import kotlinx.coroutines.launch

@Composable
fun DesktopScreen(controller: RuntimeController, status: BackendStatus, visible: Boolean) {
    val context = LocalContext.current
    val settings by controller.settingsStore.settings.collectAsStateWithLifecycle(RuntimeSettings())
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var vncState by remember { mutableStateOf("idle") }
    val webView = remember {
        DesktopWebView(context, onLog = { android.util.Log.d("Appbuntu", "[novnc] $it") }, onStateChanged = { vncState = it })
    }
    val running = status as? BackendStatus.Running
    val desktop = running?.desktop

    fun geometry(scale: Float): Geometry {
        val dm: DisplayMetrics = context.resources.displayMetrics
        // The guest desktop is sized to the WebView's CSS viewport: physical pixels divided by the initial scale.
        val w = (dm.widthPixels / scale).toInt() / 2 * 2
        val h = ((dm.heightPixels * 0.82f) / scale).toInt() / 2 * 2
        return Geometry(w, h)
    }

    LaunchedEffect(desktop, settings.desktopScale) {
        if (desktop != null) { error = null; webView.connect(desktop, settings.desktopScale) } else webView.disconnect()
    }
    LaunchedEffect(status) { if (status !is BackendStatus.Running) { webView.disconnect(); vncState = "idle" } }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            when {
                running == null -> Overlay(if (status is BackendStatus.Failed) "Failed: ${status.reason}" else "Start Ubuntu from the Terminal tab first.") {}
                desktop == null -> Overlay(error ?: "The XFCE desktop runs inside Ubuntu and is shown over VNC.") {
                    if (busy) CircularProgressIndicator() else Button(onClick = {
                        busy = true; error = null
                        scope.launch {
                            runCatching { controller.openDesktop(geometry(settings.desktopScale)) }
                                .onFailure { error = it.message ?: it.toString() }
                            busy = false
                        }
                    }) { Text("Start desktop") }
                }
            }
        }
        if (desktop != null) Surface(tonalElevation = 2.dp) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { webView.showKeyboard() }) { Text("⌨") }
                TextButton(onClick = {
                    // Ask the guest first: START_DESKTOP is idempotent and brings back a session that was logged out.
                    scope.launch {
                        runCatching { controller.openDesktop(geometry(settings.desktopScale)) }.onFailure { error = it.message ?: it.toString() }
                        (controller.state.value.status as? BackendStatus.Running)?.desktop?.let { webView.connect(it, settings.desktopScale) }
                    }
                }) { Text("Reconnect") }
                TextButton(onClick = { scope.launch { controller.closeDesktop() } }) { Text("Stop desktop") }
                Text(vncState, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}

@Composable
private fun Overlay(text: String, action: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(bottom = 16.dp))
            action()
        }
    }
}
