package dev.appbuntu.runtime

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

data class RuntimeSettings(
    val backendOverride: BackendId? = null,
    val memoryMib: Int = 0,               // 0 = auto (min(4 GiB, RAM/2))
    val diskGib: Int = 8,
    val desktopScale: Float = 0.5f,
    val compatibilityMode: Boolean = false, // proot: PROOT_NO_SECCOMP=1
    val manifestUrl: String = DEFAULT_MANIFEST_URL,
    val wifiOnly: Boolean = true,
    val skipSignatureCheck: Boolean = false, // debug builds only
) {
    companion object {
        const val DEFAULT_MANIFEST_URL = "https://github.com/koneb71/appbuntu/releases/latest/download/latest.json"
    }
}

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "runtime_settings")

class SettingsStore(private val context: Context) {
    private object K {
        val backend = stringPreferencesKey("backend_override")
        val memory = intPreferencesKey("memory_mib")
        val disk = intPreferencesKey("disk_gib")
        val scale = floatPreferencesKey("desktop_scale")
        val compat = booleanPreferencesKey("compat_mode")
        val manifest = stringPreferencesKey("manifest_url")
        val wifi = booleanPreferencesKey("wifi_only")
        val skipSig = booleanPreferencesKey("skip_sig")
    }

    val settings: Flow<RuntimeSettings> = context.settingsDataStore.data.map { p ->
        val d = RuntimeSettings()
        RuntimeSettings(
            backendOverride = p[K.backend]?.let { runCatching { BackendId.valueOf(it) }.getOrNull() },
            memoryMib = p[K.memory] ?: d.memoryMib,
            diskGib = p[K.disk] ?: d.diskGib,
            desktopScale = p[K.scale] ?: d.desktopScale,
            compatibilityMode = p[K.compat] ?: d.compatibilityMode,
            manifestUrl = p[K.manifest] ?: d.manifestUrl,
            wifiOnly = p[K.wifi] ?: d.wifiOnly,
            skipSignatureCheck = p[K.skipSig] ?: d.skipSignatureCheck,
        )
    }

    suspend fun update(block: (RuntimeSettings) -> RuntimeSettings) {
        context.settingsDataStore.edit { p ->
            val cur = RuntimeSettings(
                backendOverride = p[K.backend]?.let { runCatching { BackendId.valueOf(it) }.getOrNull() },
                memoryMib = p[K.memory] ?: 0, diskGib = p[K.disk] ?: 8, desktopScale = p[K.scale] ?: 0.5f,
                compatibilityMode = p[K.compat] ?: false, manifestUrl = p[K.manifest] ?: RuntimeSettings.DEFAULT_MANIFEST_URL,
                wifiOnly = p[K.wifi] ?: true, skipSignatureCheck = p[K.skipSig] ?: false,
            )
            val n = block(cur)
            if (n.backendOverride == null) p.remove(K.backend) else p[K.backend] = n.backendOverride.name
            p[K.memory] = n.memoryMib; p[K.disk] = n.diskGib; p[K.scale] = n.desktopScale
            p[K.compat] = n.compatibilityMode; p[K.manifest] = n.manifestUrl
            p[K.wifi] = n.wifiOnly; p[K.skipSig] = n.skipSignatureCheck
        }
    }
}
