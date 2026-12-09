package dev.appbuntu.runtime

import android.content.Context
import dev.appbuntu.runtime.log.RuntimeLog
import dev.appbuntu.runtime.storage.AppPaths
import kotlinx.coroutines.CoroutineScope

/**
 * One thing a backend needs from the device or the user. Shown as a row on the capability screen.
 * [blocking] = false means informational (e.g. the phantom-process developer option for proot).
 */
data class Requirement(
    val title: String,
    val satisfied: Boolean,
    val adbCommands: List<String> = emptyList(),
    val shizukuAutomatable: Boolean = false,
    val note: String? = null,
    val blocking: Boolean = true,
)

data class Capability(val requirements: List<Requirement>, val summary: String) {
    val available: Boolean get() = requirements.filter { it.blocking }.all { it.satisfied }
}

class RuntimeDeps(val log: RuntimeLog, val paths: AppPaths, val scope: CoroutineScope)

interface BackendProvider {
    val id: BackendId
    /** Must be cheap and MUST NOT load any hidden or system class. Re-run on every resume. */
    fun probe(context: Context): Capability
    /** Only called after [probe] reported available. */
    fun create(context: Context, deps: RuntimeDeps): Backend
}
