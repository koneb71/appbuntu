package dev.appbuntu.runtime

import android.content.Context
import dev.appbuntu.runtime.log.RuntimeLog
import dev.appbuntu.runtime.storage.AppPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class UiRuntimeState(
    val capabilities: Map<BackendId, Capability> = emptyMap(),
    val selected: BackendId? = null,
    val status: BackendStatus = BackendStatus.Stopped,
    val activeBackend: BackendId? = null,
    val imageInstalled: Boolean = false,
)

/**
 * Process singleton that owns the backend. The foreground Service only keeps the process alive; all logic is here
 * so screens and tests never need a Service.
 */
class RuntimeController(
    private val context: Context,
    private val providers: List<BackendProvider>,
    val settingsStore: SettingsStore,
    val paths: AppPaths,
    val log: RuntimeLog,
    private val imageStore: ImageStore?,
) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(UiRuntimeState())
    val state: StateFlow<UiRuntimeState> = _state
    private val mutex = Mutex()
    private var backend: Backend? = null
    private var statusJob: Job? = null
    private var consoleJob: Job? = null

    init {
        paths.ensure()
        log.append("app", "RuntimeController ready; filesDir=${paths.files}")
    }

    /** Cheap. Call on every Activity resume: adb grants take effect without reinstall. */
    fun refreshCapabilities() {
        scope.launch {
            val settings = settingsStore.settings.first()
            val caps = providers.associate { p ->
                p.id to runCatching { p.probe(context) }.getOrElse { e ->
                    log.append("probe", "${p.id} probe crashed: $e")
                    Capability(listOf(Requirement("Probe failed: ${e.message}", false)), "probe failed")
                }
            }
            val selected = BackendSelector.select(caps, settings.backendOverride)
            val installed = selected?.let { imageStore?.installed(it) != null } ?: false
            _state.update { it.copy(capabilities = caps, selected = selected, imageInstalled = installed) }
            caps.forEach { (id, c) -> log.append("probe", "$id: ${if (c.available) "available" else "unavailable"} (${c.summary})") }
        }
    }

    fun start() { scope.launch { startSuspending() } }
    fun stop(graceful: Boolean = true) { scope.launch { stopSuspending(graceful) } }

    suspend fun startSuspending() = mutex.withLock {
        backend?.let { old ->
            if (_state.value.status.isActive) { log.append("app", "start ignored: already running"); return@withLock }
            // The backend ended on its own (proot killed by the system, VM crashed) and reported Failed. Clear it
            // away, otherwise every later Start would be ignored until the app is force-stopped.
            log.append("app", "clearing the previous ${old.id} backend (${_state.value.status})")
            teardown(old, graceful = false)
        }
        // Always a visible transition, so observers (the foreground service) can tell a new run from the old verdict.
        setStatus(BackendStatus.Preparing("starting"))
        val settings = settingsStore.settings.first()
        val id = _state.value.selected ?: BackendSelector.select(_state.value.capabilities, settings.backendOverride)
        if (id == null) { setStatus(BackendStatus.Failed("No backend available on this device")); return@withLock }
        log.append("app", "starting backend $id")
        var b: Backend? = null
        try {
            val created = providers.first { it.id == id }.create(context, RuntimeDeps(log, paths, scope))
            b = created
            backend = created
            _state.update { it.copy(activeBackend = id) }
            // A fresh backend reports Stopped until prepare() runs; that is not news.
            statusJob = scope.launch { created.status.dropWhile { it is BackendStatus.Stopped }.collect { setStatus(it) } }
            consoleJob = scope.launch { created.console.collect { log.append(it) } }
            created.prepare(settings)
            created.start(settings)
        } catch (e: CancellationException) {
            throw e
        } catch (e: BackendException) {
            log.append("app", "start failed: ${e.message}")
            b?.let { teardown(it, graceful = false) }
            setStatus(BackendStatus.Failed(e.message ?: "start failed", e.remedy))
        } catch (e: Exception) {
            log.append("app", "start crashed: $e")
            b?.let { teardown(it, graceful = false) }
            setStatus(BackendStatus.Failed(e.toString()))
        }
    }

    suspend fun stopSuspending(graceful: Boolean) = mutex.withLock {
        val b = backend ?: return@withLock
        log.append("app", "stopping backend ${b.id} (graceful=$graceful)")
        teardown(b, graceful)
        setStatus(BackendStatus.Stopped)
    }

    suspend fun openDesktop(geometry: Geometry): LocalEndpoint? = backend?.openDesktopPort(geometry)
    suspend fun closeDesktop() { backend?.closeDesktop() }
    suspend fun ctl(cmd: String): String = backend?.ctl(cmd) ?: "ERR not running"

    /** Stops listening to the backend first, so a late status from it can never overwrite the controller's verdict. */
    private suspend fun teardown(b: Backend, graceful: Boolean) {
        statusJob?.cancel(); consoleJob?.cancel()
        statusJob = null; consoleJob = null
        runCatching { withContext(Dispatchers.IO) { b.stop(graceful) } }.onFailure { log.append("app", "stop failed: $it") }
        backend = null
        _state.update { it.copy(activeBackend = null) }
    }

    private fun setStatus(s: BackendStatus) {
        var changed = false
        _state.update { cur -> if (cur.status == s) cur else { changed = true; cur.copy(status = s) } }
        if (changed) log.append("status", s.toString())
    }
}
