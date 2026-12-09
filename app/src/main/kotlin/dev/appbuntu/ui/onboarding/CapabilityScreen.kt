package dev.appbuntu.ui.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import dev.appbuntu.runtime.BackendId
import dev.appbuntu.runtime.Capability
import dev.appbuntu.runtime.Requirement
import dev.appbuntu.runtime.UiRuntimeState
import dev.appbuntu.backend.avf.AvfProbe
import dev.appbuntu.shizuku.ShizukuGrant
import dev.appbuntu.shizuku.rememberShizukuStatus
import kotlinx.coroutines.launch

/**
 * [onRefresh] re-probes every backend (RuntimeController.refreshCapabilities); called after a Shizuku grant so the
 * AVF rows flip without leaving the screen. [log] receives the grant transcript for the Log tab.
 */
@Composable
fun CapabilityScreen(state: UiRuntimeState, onContinue: () -> Unit, onRefresh: () -> Unit = {}, log: (String) -> Unit = {}) {
    Scaffold(topBar = { TopAppBar(title = { Text("Choose how Ubuntu runs") }) }) { pad ->
        LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = pad.calculateTopPadding() + 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
            item {
                Text("appbuntu checks what this phone supports. A real virtual machine is preferred; proot works everywhere.",
                    style = MaterialTheme.typography.bodyMedium)
            }
            for (id in listOf(BackendId.AVF, BackendId.PROOT)) {
                val cap = state.capabilities[id]
                item { BackendCard(id, cap, selected = state.selected == id, onRefresh = onRefresh, log = log) }
            }
            item {
                Spacer(Modifier.height(8.dp))
                val sel = state.selected
                Button(onClick = onContinue, enabled = sel != null, modifier = Modifier.fillMaxWidth()) {
                    Text(if (sel != null) "Continue with ${sel.displayName}" else "No backend available on this device")
                }
            }
        }
    }
}

@Composable
private fun BackendCard(id: BackendId, cap: Capability?, selected: Boolean, onRefresh: () -> Unit, log: (String) -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(id.displayName, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                when {
                    cap == null -> AssistChip(onClick = {}, label = { Text("checking…") })
                    cap.available -> AssistChip(onClick = {}, label = { Text(if (selected) "selected" else "available") })
                    else -> AssistChip(onClick = {}, label = { Text("unavailable") })
                }
            }
            if (cap != null) {
                Text(cap.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                cap.requirements.forEach { RequirementRow(it) }
                if (id == BackendId.AVF && !cap.available) ShizukuGrantRow(cap, onRefresh, log)
            }
        }
    }
}

/**
 * "Grant with Shizuku" runs the same commands the rows above show, in a shell-uid process spawned by Shizuku.
 * Enabled only when Shizuku is running, has authorised appbuntu, and there is something left to grant.
 */
@Composable
private fun ShizukuGrantRow(cap: Capability, onRefresh: () -> Unit, log: (String) -> Unit) {
    val shizuku = rememberShizukuStatus()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    // A new Capability arrives on every resume; the user may have authorised us in the Shizuku app meanwhile.
    LaunchedEffect(cap) { shizuku.refresh() }

    val needsGrant = cap.requirements.any { it.shizukuAutomatable && !it.satisfied }
    val needsRestart = cap.requirements.any { it.title == AvfProbe.REQ_HIDDEN_API && !it.satisfied }
    val ready = shizuku.running && shizuku.granted && !shizuku.tooOld

    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                enabled = ready && needsGrant && !busy,
                onClick = {
                    busy = true; result = null
                    scope.launch {
                        val text = runCatching { ShizukuGrant.grantAvf(context) }.getOrElse { "FAILED\n$it" }
                        log("shizuku grant:\n$text")
                        result = text
                        busy = false
                        onRefresh()
                    }
                },
            ) { Text(if (busy) "Granting…" else "Grant with Shizuku") }
            if (shizuku.running && !shizuku.granted && !shizuku.tooOld) {
                TextButton(onClick = { shizuku.requestPermission() }) { Text("Allow in Shizuku") }
            }
            if (ready && needsRestart && !needsGrant) {
                TextButton(onClick = { scope.launch { log("shizuku: force-stop requested"); runCatching { ShizukuGrant.forceStopSelf(context) } } }) { Text("Restart app") }
            }
        }
        val hint = when {
            !needsGrant && needsRestart -> "Exemption written; restart the app so the runtime picks it up."
            !needsGrant -> "Nothing for Shizuku to grant on this device; the rows above need a different fix."
            shizuku.tooOld -> "Shizuku 11 or newer is required."
            !shizuku.running -> "Shizuku is not running. Install it, start it (wireless debugging or root), then come back here. Or run the adb commands above from a computer."
            !shizuku.granted -> "Shizuku is running; allow appbuntu to use it."
            else -> "Runs the adb commands above on the phone, no computer needed."
        }
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        result?.let { Text(it.trimEnd(), style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)) }
    }
}

@Composable
private fun RequirementRow(r: Requirement) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val (icon, tint) = when {
                r.satisfied -> Icons.Default.CheckCircle to MaterialTheme.colorScheme.primary
                !r.blocking -> Icons.Default.Info to MaterialTheme.colorScheme.onSurfaceVariant
                else -> Icons.Default.Cancel to MaterialTheme.colorScheme.error
            }
            Icon(icon, contentDescription = null, tint = tint)
            Spacer(Modifier.width(8.dp))
            Text(r.title, style = MaterialTheme.typography.bodyMedium)
        }
        r.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 32.dp)) }
        if (!r.satisfied) r.adbCommands.forEach { cmd ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 32.dp)) {
                Text(cmd, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.weight(1f))
                IconButton(onClick = { clipboard.setText(AnnotatedString(cmd)) }) { Icon(Icons.Default.ContentCopy, contentDescription = "Copy") }
            }
        }
    }
}
