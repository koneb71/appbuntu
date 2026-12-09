package dev.appbuntu.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appbuntu.App
import dev.appbuntu.desktop.DesktopScreen
import dev.appbuntu.runtime.BackendStatus
import dev.appbuntu.runtime.RuntimeController
import dev.appbuntu.service.RuntimeService
import dev.appbuntu.terminal.TerminalScreen
import dev.appbuntu.ui.log.StatusLogScreen
import dev.appbuntu.ui.settings.SettingsScreen

private val tabs = listOf("Terminal", "Desktop", "Settings", "Log")

@Composable
fun MainScreen(controller: RuntimeController, onSetup: () -> Unit, onDownload: () -> Unit) {
    val state by controller.state.collectAsStateWithLifecycle()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val context = LocalContext.current
    val running = state.status is BackendStatus.Running
    val active = state.status.isActive

    // Back from the main screen backgrounds the app; the runtime keeps going behind the notification.
    BackHandler(enabled = true) { (context as? android.app.Activity)?.moveTaskToBack(true) }

    Scaffold(topBar = {
        Column {
            TopAppBar(
                title = { Text("appbuntu") },
                actions = {
                    AssistChip(onClick = onSetup, label = { Text(state.activeBackend?.name ?: state.selected?.name ?: "no backend") })
                    if (!state.imageInstalled) IconButton(onClick = onDownload) { Icon(Icons.Default.Download, contentDescription = "Download image") }
                    IconButton(onClick = onSetup) { Icon(Icons.Default.Tune, contentDescription = "Setup") }
                    if (active) IconButton(onClick = { RuntimeService.stop(context) }) { Icon(Icons.Default.Stop, contentDescription = "Stop") }
                    else IconButton(onClick = { RuntimeService.start(context) }, enabled = state.selected != null) { Icon(Icons.Default.PlayArrow, contentDescription = "Start") }
                },
            )
            PrimaryTabRow(selectedTabIndex = tab) {
                tabs.forEachIndexed { i, t -> Tab(selected = tab == i, onClick = { tab = i }, text = { Text(t) }) }
            }
        }
    }) { pad ->
        Box(Modifier.fillMaxSize().padding(pad)) {
            // Terminal and Desktop stay composed so their WebViews (and sessions) survive tab switches.
            TabHost(visible = tab == 0) { TerminalScreen(status = state.status, onStart = { RuntimeService.start(context) }) }
            TabHost(visible = tab == 1) { DesktopScreen(controller = controller, status = state.status, visible = tab == 1) }
            if (tab == 2) SettingsScreen(controller, onDownload = onDownload)
            if (tab == 3) StatusLogScreen(App.instance.controller.log)
        }
    }
}
