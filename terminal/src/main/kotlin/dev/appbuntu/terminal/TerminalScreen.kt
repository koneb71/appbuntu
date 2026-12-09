package dev.appbuntu.terminal

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.appbuntu.runtime.BackendStatus

@Composable
fun TerminalScreen(status: BackendStatus, onStart: () -> Unit) {
    val context = LocalContext.current
    var error by remember { mutableStateOf<String?>(null) }
    val webView = remember { TerminalWebView(context, onLog = { android.util.Log.d("Appbuntu", "[webview] $it") }, onMainFrameError = { error = it }) }

    LaunchedEffect(status) {
        when (status) {
            is BackendStatus.Running -> { error = null; webView.connect(status.shell) }
            BackendStatus.Stopped, is BackendStatus.Failed -> webView.disconnect()
            else -> {}
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AndroidView(factory = { webView }, modifier = Modifier.fillMaxSize())
            when {
                status is BackendStatus.Running && error == null -> {}
                status is BackendStatus.Running -> Overlay("Terminal not reachable: $error") { Button(onClick = { error = null; webView.reload() }) { Text("Reconnect") } }
                status is BackendStatus.Booting || status is BackendStatus.Preparing -> Overlay("Starting Ubuntu…") { CircularProgressIndicator() }
                status is BackendStatus.Stopping -> Overlay("Stopping…") { CircularProgressIndicator() }
                status is BackendStatus.Failed -> Overlay("Failed: ${status.reason}\n${status.remedy?.title ?: ""}") { Button(onClick = onStart) { Text("Try again") } }
                else -> Overlay("Ubuntu is not running.") { Button(onClick = onStart) { Text("Start") } }
            }
        }
        if (status is BackendStatus.Running) ExtraKeysRow(webView) { webView.showKeyboard() }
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
