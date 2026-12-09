package dev.appbuntu

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.appbuntu.ui.AppRoot
import dev.appbuntu.ui.theme.AppbuntuTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppbuntuTheme { AppRoot(App.instance.controller, App.instance.assets) } }
    }

    override fun onResume() {
        super.onResume()
        // adb grants and developer-option changes take effect without a reinstall.
        App.instance.controller.refreshCapabilities()
    }
}
