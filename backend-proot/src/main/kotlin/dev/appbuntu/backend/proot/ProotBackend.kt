package dev.appbuntu.backend.proot

import android.content.Context
import dev.appbuntu.runtime.Backend
import dev.appbuntu.runtime.BackendException
import dev.appbuntu.runtime.BackendId
import dev.appbuntu.runtime.BackendStatus
import dev.appbuntu.runtime.Geometry
import dev.appbuntu.runtime.GuestPorts
import dev.appbuntu.runtime.LocalEndpoint
import dev.appbuntu.runtime.LogLine
import dev.appbuntu.runtime.Remedy
import dev.appbuntu.runtime.RuntimeDeps
import dev.appbuntu.runtime.RuntimeSettings
import dev.appbuntu.runtime.net.AgentClient
import dev.appbuntu.runtime.net.TcpUpstream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.security.SecureRandom

class ProotBackend(context: Context, private val deps: RuntimeDeps) : Backend {
    override val id = BackendId.PROOT
    private val _status = MutableStateFlow<BackendStatus>(BackendStatus.Stopped)
    override val status: StateFlow<BackendStatus> = _status
    private val _console = MutableSharedFlow<LogLine>(extraBufferCapacity = 512)
    override val console: SharedFlow<LogLine> = _console

    private val paths = deps.paths
    private val nativeDir = File(context.applicationInfo.nativeLibraryDir)
    private val agent = AgentClient(TcpUpstream(GuestPorts.AGENT))
    private var process: Process? = null
    private var pumps: List<Job> = emptyList()
    private var token: String = ""
    private var desktop: LocalEndpoint? = null

    private fun log(tag: String, text: String) { _console.tryEmit(LogLine(System.currentTimeMillis(), tag, text)) }

    override suspend fun prepare(settings: RuntimeSettings) {
        _status.value = BackendStatus.Preparing("checking rootfs")
        val entry = File(paths.prootRootfs, ProotCommand.ENTRYPOINT.trimStart('/'))
        if (!entry.isFile) throw BackendException(
            "Ubuntu image is not installed",
            Remedy("Download the Ubuntu image from the Download screen", note = "expected ${entry.path}"),
        )
        for (f in listOf(File(nativeDir, "libproot.so"), File(nativeDir, "libloader.so"))) {
            if (!f.canExecute()) throw BackendException("${f.name} is missing or not executable in ${nativeDir.path}")
        }
        paths.prootTmp.mkdirs(); paths.prootL2s.mkdirs()
        FakeProc.write(paths.prootFakeProc)
        killStale()
    }

    override suspend fun start(settings: RuntimeSettings) {
        _status.value = BackendStatus.Booting(System.currentTimeMillis())
        token = newToken()
        val spec = ProotCommand.Spec(
            proot = File(nativeDir, "libproot.so"), loader = File(nativeDir, "libloader.so"),
            rootfs = paths.prootRootfs, tmp = paths.prootTmp, l2s = paths.prootL2s, fakeProc = paths.prootFakeProc,
            token = token, mode = "terminal", compatibilityMode = settings.compatibilityMode,
        )
        val argv = ProotCommand.argv(spec)
        log("proot", "exec: " + argv.joinToString(" ") { if (it.startsWith("APPBUNTU_TOKEN=")) "APPBUNTU_TOKEN=***" else it })
        val pb = ProcessBuilder(argv).directory(paths.files)
        pb.environment().putAll(ProotCommand.hostEnv(spec))
        val p = withContext(Dispatchers.IO) { pb.start() }
        process = p
        pumps = listOf(
            // runCatching: killing proot closes these streams from another thread (InterruptedIOException).
            deps.scope.launch(Dispatchers.IO) { runCatching { p.inputStream.bufferedReader().forEachLine { log("guest", it) } } },
            deps.scope.launch(Dispatchers.IO) { runCatching { p.errorStream.bufferedReader().forEachLine { log("stderr", it) } } },
        )
        var lastPingError: String? = null
        val ready = withTimeoutOrNull(30_000) {
            while (true) {
                if (!p.isAlive) return@withTimeoutOrNull false
                val r = agent.tryPing()
                if (r.isSuccess) return@withTimeoutOrNull true
                val e = r.exceptionOrNull()
                if (e != null && e.javaClass.simpleName != lastPingError) {
                    lastPingError = e.javaClass.simpleName; log("proot", "agent not ready: ${e.javaClass.simpleName}: ${e.message}")
                }
                delay(300)
            }
            @Suppress("UNREACHABLE_CODE") false
        }
        if (ready != true) {
            val alive = p.isAlive
            ProcessTree.kill(p); process = null
            throw BackendException(
                if (alive) "guest agent did not answer within 30 s" else "proot exited with code ${runCatching { p.exitValue() }.getOrNull()}",
                Remedy(
                    "Check the Log tab for proot output",
                    note = "If you see 'ptrace' or 'Operation not permitted', enable Compatibility mode in Settings.",
                ),
            )
        }
        _status.value = BackendStatus.Running(LocalEndpoint(GuestPorts.TTYD, token), null)
        deps.scope.launch(Dispatchers.IO) {
            p.waitFor()
            if (process === p) {
                val code = p.exitValue()
                log("proot", "exited with code $code")
                process = null
                desktop = null
                // A proot that was killed from outside never ran --kill-on-exit: its tracees live on and hold the ports.
                killStale()
                if (_status.value is BackendStatus.Running || _status.value is BackendStatus.Booting) {
                    _status.value = BackendStatus.Failed(
                        "proot exited unexpectedly (code $code)",
                        if (code == 137) Remedy(
                            "Android killed the container. Start it again; if this repeats, relax the background process limit (Setup screen).",
                            adbCommands = ProotBackendProvider.PHANTOM_PROCESS_COMMANDS,
                        ) else Remedy("Start Ubuntu again; the Log tab has proot's last output."),
                    )
                }
            }
        }
    }

    override suspend fun stop(graceful: Boolean) {
        val p = process ?: return
        _status.value = BackendStatus.Stopping
        if (graceful) {
            runCatching { agent.send("SHUTDOWN") }
            withTimeoutOrNull(5_000) { while (p.isAlive) delay(100) }
        }
        if (p.isAlive) ProcessTree.kill(p)
        process = null
        pumps.forEach { it.cancel() }; pumps = emptyList()
        desktop = null
        _status.value = BackendStatus.Stopped
    }

    override suspend fun openShellPort(): LocalEndpoint {
        val s = _status.value as? BackendStatus.Running ?: throw BackendException("not running")
        return s.shell
    }

    override suspend fun openDesktopPort(geometry: Geometry): LocalEndpoint {
        val s = _status.value as? BackendStatus.Running ?: throw BackendException("not running")
        // Always asked, never answered from a cached endpoint: the guest call is idempotent and also brings back a
        // session that ended inside the guest (Log Out in XFCE). Xvnc and XFCE under ptrace can need far longer
        // than the agent's default timeout on a slow phone.
        val reply = try { agent.send("START_DESKTOP $geometry", timeoutMs = 60_000) } catch (e: java.io.IOException) {
            throw BackendException("desktop failed to start: ${e.message}")
        }
        if (!reply.startsWith("OK")) {
            desktop = null
            _status.value = s.copy(desktop = null)
            throw BackendException("desktop failed to start: $reply")
        }
        val ep = desktop ?: LocalEndpoint(GuestPorts.NOVNC, token)
        desktop = ep
        _status.value = s.copy(desktop = ep)
        return ep
    }

    override suspend fun closeDesktop() {
        if (desktop == null) return
        runCatching { agent.send("STOP_DESKTOP", timeoutMs = 20_000) }
        desktop = null
        (_status.value as? BackendStatus.Running)?.let { _status.value = it.copy(desktop = null) }
    }

    override suspend fun ctl(cmd: String): String = agent.send(cmd)

    /**
     * Anything of our uid that is not this process or one of its children is a leftover guest (a proot that was
     * SIGKILLed cannot run --kill-on-exit, so its ttyd/socat/Xvnc live on and keep the ports). Kill it all.
     */
    private fun killStale() {
        val stale = ProcessTree.findForeign()
        if (stale.isNotEmpty()) {
            log("proot", "killing stale processes of this app: $stale")
            stale.forEach { ProcessTree.killTree(it) }
        }
    }

    /**
     * 32 characters of [A-Za-z0-9]: safe in an environment variable and in HTTP Basic auth, and it keeps the VNC
     * password (the first 8 characters, all that VncAuth accepts) at about 47 bits instead of the 32 a hex token gives.
     */
    private fun newToken(): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789"
        val rnd = SecureRandom()
        return String(CharArray(32) { alphabet[rnd.nextInt(alphabet.length)] })
    }
}
