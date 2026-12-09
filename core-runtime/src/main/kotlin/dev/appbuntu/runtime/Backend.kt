package dev.appbuntu.runtime

import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

enum class BackendId(val displayName: String) {
    AVF("Virtual machine (AVF)"),
    PROOT("proot container"),
}

/** A guest service reachable from this app at `http://127.0.0.1:[port]`, protected by [token]. */
data class LocalEndpoint(val port: Int, val token: String) {
    val httpBase: String get() = "http://127.0.0.1:$port"
    /** ttyd uses HTTP Basic auth with this user and the full token. */
    val basicUser: String get() = BASIC_USER
    /** Xvnc only accepts 8-character VncAuth passwords. */
    val vncPassword: String get() = token.take(8)

    /** Never print the secret: status lines end up in the Log tab and in runtime.log. */
    override fun toString(): String = "LocalEndpoint(port=$port, token=***)"

    companion object { const val BASIC_USER = "appbuntu" }
}

data class Geometry(val width: Int, val height: Int) {
    override fun toString() = "${width}x$height"
}

data class LogLine(val timeMs: Long, val tag: String, val text: String)

/** Something the user can do to fix a failure; rendered with copy buttons. */
data class Remedy(val title: String, val adbCommands: List<String> = emptyList(), val note: String? = null)

sealed interface BackendStatus {
    data object Stopped : BackendStatus
    data class Preparing(val step: String) : BackendStatus
    data class Booting(val sinceMs: Long) : BackendStatus
    data class Running(val shell: LocalEndpoint, val desktop: LocalEndpoint?) : BackendStatus
    data object Stopping : BackendStatus
    data class Failed(val reason: String, val remedy: Remedy? = null) : BackendStatus

    val isActive: Boolean get() = this is Preparing || this is Booting || this is Running || this is Stopping
}

class BackendException(message: String, val remedy: Remedy? = null, cause: Throwable? = null) : Exception(message, cause)

interface Backend {
    val id: BackendId
    val status: StateFlow<BackendStatus>
    /** Guest serial / proot stdout+stderr / backend events, tagged. */
    val console: SharedFlow<LogLine>

    /** Checks that the image is installed and the storage layout is ready. Throws [BackendException] with a remedy. */
    suspend fun prepare(settings: RuntimeSettings)
    /** Returns once the guest agent answers PING, or throws. */
    suspend fun start(settings: RuntimeSettings)
    suspend fun stop(graceful: Boolean)
    /** Idempotent. The terminal endpoint (ttyd). */
    suspend fun openShellPort(): LocalEndpoint
    /** Starts the desktop in the guest if needed and returns the noVNC/websockify endpoint. */
    suspend fun openDesktopPort(geometry: Geometry): LocalEndpoint
    suspend fun closeDesktop()
    /** Raw agent line protocol: PING, STATUS, START_DESKTOP WxH, RESIZE WxH, STOP_DESKTOP, SHUTDOWN. */
    suspend fun ctl(cmd: String): String
}
