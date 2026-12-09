package dev.appbuntu.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appbuntu.runtime.BackendId
import dev.appbuntu.runtime.RuntimeController
import dev.appbuntu.runtime.RuntimeSettings
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(controller: RuntimeController, onDownload: () -> Unit) {
    val settings by controller.settingsStore.settings.collectAsStateWithLifecycle(RuntimeSettings())
    val state by controller.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    // Only the backend override changes what the probes select; re-probing on every slider tick just floods the log.
    fun update(reprobe: Boolean = false, block: (RuntimeSettings) -> RuntimeSettings) {
        scope.launch { controller.settingsStore.update(block); if (reprobe) controller.refreshCapabilities() }
    }
    val stopped = !state.status.isActive
    // The text field keeps its own value: echoing every keystroke through the (asynchronous) settings store makes
    // the cursor jump and drops characters typed quickly.
    var manifestUrlDraft by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmReinstall by remember { mutableStateOf(false) }
    val installed = remember(state.selected, state.imageInstalled) { state.selected?.let { dev.appbuntu.App.instance.assets.installed(it) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Backend", style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = settings.backendOverride == null, onClick = { update(reprobe = true) { it.copy(backendOverride = null) } }, label = { Text("Auto") }, enabled = stopped)
            BackendId.entries.forEach { id ->
                FilterChip(selected = settings.backendOverride == id, onClick = { update(reprobe = true) { it.copy(backendOverride = id) } },
                    label = { Text(id.name) }, enabled = stopped && state.capabilities[id]?.available == true)
            }
        }
        HorizontalDivider()
        Text("Desktop scale: ${"%.2f".format(settings.desktopScale)}", style = MaterialTheme.typography.titleSmall)
        Slider(value = settings.desktopScale, onValueChange = { v -> update { it.copy(desktopScale = (v * 20).toInt() / 20f) } }, valueRange = 0.4f..1.0f, steps = 11)
        Text("Lower values give a larger virtual desktop rendered smaller (sharper on high-DPI phones).", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        Text("Virtual machine (AVF only)", style = MaterialTheme.typography.titleSmall)
        Text("Memory: ${if (settings.memoryMib == 0) "auto" else "${settings.memoryMib} MiB"}")
        Slider(value = settings.memoryMib.toFloat(), onValueChange = { v -> update { it.copy(memoryMib = (v / 256).toInt() * 256) } }, valueRange = 0f..8192f, steps = 31, enabled = stopped)
        Text("Disk: ${settings.diskGib} GiB (grow only)")
        Slider(value = settings.diskGib.toFloat(), onValueChange = { v -> update { it.copy(diskGib = maxOf(settings.diskGib, v.toInt())) } }, valueRange = 4f..64f, steps = 59, enabled = stopped)
        HorizontalDivider()
        ToggleRow("Compatibility mode (proot without seccomp)", settings.compatibilityMode, stopped) { update { s -> s.copy(compatibilityMode = it) } }
        ToggleRow("Download over Wi-Fi only", settings.wifiOnly, true) { update { s -> s.copy(wifiOnly = it) } }
        HorizontalDivider()
        Text("Ubuntu image", style = MaterialTheme.typography.titleSmall)
        Text(installed?.let { "Installed: ${it.version} for ${it.backend.displayName}" } ?: "No image installed for the selected backend.")
        OutlinedButton(enabled = stopped, onClick = { if (installed != null) confirmReinstall = true else onDownload() }) {
            Text(if (installed != null) "Download again or update" else "Download")
        }
        if (!stopped) Text("Stop Ubuntu to replace its image.", style = MaterialTheme.typography.bodySmall)
        HorizontalDivider()
        OutlinedTextField(
            value = manifestUrlDraft ?: settings.manifestUrl,
            onValueChange = { v -> manifestUrlDraft = v; update { it.copy(manifestUrl = v.trim()) } },
            label = { Text("Image manifest URL") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
        )
        Text("Developer: point this at a local server (adb reverse tcp:8000 tcp:8000 → http://127.0.0.1:8000/latest.json).", style = MaterialTheme.typography.bodySmall)
        ToggleRow("Skip signature check (debug builds only)", settings.skipSignatureCheck, dev.appbuntu.BuildConfig.DEBUG) { update { s -> s.copy(skipSignatureCheck = it) } }
    }

    if (confirmReinstall) AlertDialog(
        onDismissRequest = { confirmReinstall = false },
        title = { Text("Replace the Ubuntu system?") },
        text = { Text("Installing an image replaces the whole Ubuntu system: packages you installed and every file inside it, including /root and /home, are deleted. This cannot be undone.") },
        confirmButton = { TextButton(onClick = { confirmReinstall = false; onDownload() }) { Text("Continue") } },
        dismissButton = { TextButton(onClick = { confirmReinstall = false }) { Text("Cancel") } },
    )
}

@Composable
private fun ToggleRow(label: String, value: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = value, onCheckedChange = onChange, enabled = enabled)
    }
}
