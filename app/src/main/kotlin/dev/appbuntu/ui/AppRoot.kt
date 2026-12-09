package dev.appbuntu.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.appbuntu.assets.AssetStore
import dev.appbuntu.runtime.RuntimeController
import dev.appbuntu.ui.download.DownloadScreen
import dev.appbuntu.ui.main.MainScreen
import dev.appbuntu.ui.onboarding.CapabilityScreen

enum class Screen { Capability, Download, Main }

/** Single-activity state machine. No navigation library: three screens, one direction of travel plus "back to setup". */
@Composable
fun AppRoot(controller: RuntimeController, assets: AssetStore) {
    val state by controller.state.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(Screen.Capability) }

    LaunchedEffect(Unit) { controller.refreshCapabilities() }

    when (screen) {
        Screen.Capability -> CapabilityScreen(
            state = state,
            onContinue = { screen = if (state.imageInstalled) Screen.Main else Screen.Download },
            onRefresh = { controller.refreshCapabilities() },
            log = { controller.log.append("shizuku", it) },
        )
        Screen.Download -> DownloadScreen(
            controller = controller, assets = assets,
            onInstalled = { controller.refreshCapabilities(); screen = Screen.Main },
            onSkip = { screen = Screen.Main },
            onBack = { screen = Screen.Capability },
        )
        Screen.Main -> MainScreen(
            controller = controller,
            onSetup = { screen = Screen.Capability },
            onDownload = { screen = Screen.Download },
        )
    }
}
