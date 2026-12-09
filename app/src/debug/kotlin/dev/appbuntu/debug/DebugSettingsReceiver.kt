package dev.appbuntu.debug

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.appbuntu.App
import kotlinx.coroutines.runBlocking

/** Debug-only: lets the developer loop (tools/dev/serve-images.sh) point the app at a local manifest. */
class DebugSettingsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val store = App.instance.controller.settingsStore
        runBlocking {
            store.update { s ->
                var n = s
                intent.getStringExtra("manifest_url")?.let { n = n.copy(manifestUrl = it) }
                if (intent.hasExtra("skip_sig")) n = n.copy(skipSignatureCheck = intent.getBooleanExtra("skip_sig", false))
                if (intent.hasExtra("wifi_only")) n = n.copy(wifiOnly = intent.getBooleanExtra("wifi_only", true))
                if (intent.hasExtra("compat")) n = n.copy(compatibilityMode = intent.getBooleanExtra("compat", false))
                n
            }
        }
        Log.i("Appbuntu", "debug settings applied: ${intent.extras}")
    }
}
