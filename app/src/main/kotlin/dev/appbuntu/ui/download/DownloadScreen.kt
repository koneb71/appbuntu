package dev.appbuntu.ui.download

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appbuntu.assets.AssetStore
import dev.appbuntu.assets.InstallPhase
import dev.appbuntu.runtime.RuntimeController
import kotlinx.coroutines.launch

@Composable
fun DownloadScreen(controller: RuntimeController, assets: AssetStore, onInstalled: () -> Unit, onSkip: () -> Unit, onBack: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    val progress by assets.progress.collectAsStateWithLifecycle()
    val backend = state.selected
    // The install runs in the controller's scope, not this screen's: leaving the screen must not cancel a
    // half-extracted rootfs. This flag only decides whether to move on automatically when it finishes.
    var startedHere by remember { mutableStateOf(false) }
    LaunchedEffect(progress.phase) {
        if (startedHere && progress.phase == InstallPhase.Done) { startedHere = false; onInstalled() }
        if (progress.phase == InstallPhase.Failed) startedHere = false
    }
    // Replacing the root filesystem under a running guest would break it in confusing ways.
    val runtimeActive = state.status.isActive

    Scaffold(topBar = {
        TopAppBar(title = { Text("Ubuntu image") }, navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } })
    }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("The ${backend?.displayName ?: "selected"} backend needs an Ubuntu 24.04 image. It is downloaded once from GitHub Releases, verified, and kept in this app's private storage.",
                style = MaterialTheme.typography.bodyMedium)
            val p = progress
            when (p.phase) {
                InstallPhase.Idle -> {}
                InstallPhase.Done -> { Text("Installed ${p.detail}", style = MaterialTheme.typography.bodyMedium) }
                InstallPhase.Failed -> {
                    Text("Failed: ${p.detail}", color = MaterialTheme.colorScheme.error)
                    if (p.detail.contains("sign", ignoreCase = true)) Text(
                        "The image index could not be verified, so nothing was downloaded. Only images signed with the appbuntu release key are installed; " +
                            "check that the manifest URL in Settings points at an official release.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> {
                    Text("${p.phase}: ${p.detail}", style = MaterialTheme.typography.bodyMedium)
                    val fraction = p.fraction
                    if (fraction != null) LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth())
                    else LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            val busy = p.phase != InstallPhase.Idle && p.phase != InstallPhase.Done && p.phase != InstallPhase.Failed
            if (runtimeActive) Text("Stop Ubuntu before replacing its image.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            Button(enabled = backend != null && !busy && !runtimeActive, modifier = Modifier.fillMaxWidth(), onClick = {
                startedHere = true
                controller.scope.launch { assets.downloadAndInstall(backend!!, controller.settingsStore) }
            }) { Text(if (p.phase == InstallPhase.Failed) "Retry download" else "Download and install") }
            if (p.phase == InstallPhase.Done) Button(onClick = onInstalled, modifier = Modifier.fillMaxWidth()) { Text("Continue") }
            OutlinedButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) { Text("Skip for now") }
            Text("Manifest: ${p.manifestUrl ?: "(from Settings)"}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
