package dev.appbuntu.runtime.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException

/**
 * The guest agent speaks one newline-terminated request per connection and answers with one line.
 * Works over any [Upstream]: loopback TCP for proot, vsock for AVF.
 */
class AgentClient(private val upstream: Upstream, private val timeoutMs: Long = 5000) {
    /**
     * [timeoutMs] bounds the whole exchange. The socket read gets the same limit, because a coroutine timeout alone
     * cannot interrupt a thread that is blocked in read().
     */
    suspend fun send(cmd: String, timeoutMs: Long = this.timeoutMs): String = withTimeout(timeoutMs + 1000) {
        withContext(Dispatchers.IO) {
            upstream.connect().use { c ->
                c.setReadTimeout(timeoutMs.toInt())
                // No half-close: the agent reads exactly one line, and socat would otherwise start its
                // post-EOF timer before a slow guest has even spawned the handler.
                c.output.write((cmd + "\n").toByteArray()); c.output.flush()
                val line = try { c.input.bufferedReader().readLine() } catch (e: java.net.SocketTimeoutException) {
                    throw IOException("agent did not answer $cmd within ${timeoutMs / 1000} s")
                } ?: throw IOException("agent closed without a reply")
                line.trimEnd()
            }
        }
    }

    /** True when the agent answers PING. Never throws. */
    suspend fun ping(): Boolean = tryPing().isSuccess

    /** PING with the failure kept, so a backend can log why the agent is not reachable yet. */
    suspend fun tryPing(): Result<String> = runCatching {
        val r = send("PING")
        if (r.startsWith("PONG")) r else throw IOException("unexpected reply: $r")
    }
}
