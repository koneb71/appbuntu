package dev.appbuntu

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import dev.appbuntu.assets.AssetStore
import dev.appbuntu.backend.avf.AvfBackendProvider
import dev.appbuntu.backend.proot.ProotBackendProvider
import dev.appbuntu.runtime.RuntimeController
import dev.appbuntu.runtime.SettingsStore
import dev.appbuntu.runtime.log.RuntimeLog
import dev.appbuntu.runtime.storage.AppPaths

class App : Application() {
    lateinit var controller: RuntimeController
        private set
    lateinit var assets: AssetStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notification_channel), NotificationManager.IMPORTANCE_LOW))

        // Debug builds: chrome://inspect and `adb forward tcp:9222 localabstract:webview_devtools_remote_<pid>`.
        if (BuildConfig.DEBUG) android.webkit.WebView.setWebContentsDebuggingEnabled(true)
        val paths = AppPaths(this)
        val log = RuntimeLog(paths.runtimeLog)
        // Release builds verify every image index and manifest signature; only debug builds may skip (dev loop).
        val connectivity = getSystemService(android.net.ConnectivityManager::class.java)
        assets = AssetStore(
            paths, log, allowSkipSignature = BuildConfig.DEBUG, appVersionCode = BuildConfig.VERSION_CODE,
            isMetered = { runCatching { connectivity.isActiveNetworkMetered }.getOrDefault(false) },
        )
        controller = RuntimeController(
            context = this,
            providers = listOf(AvfBackendProvider(), ProotBackendProvider()),
            settingsStore = SettingsStore(this),
            paths = paths,
            log = log,
            imageStore = assets,
        )
    }

    companion object {
        const val CHANNEL = "runtime"
        lateinit var instance: App
            private set
    }
}
