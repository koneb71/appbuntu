package dev.appbuntu.runtime.net

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Loopback TCP listener that pipes every accepted connection to an [Upstream] (a vsock into the VM).
 * Plain threads rather than coroutines: the copies are blocking I/O and there are only a handful of them.
 */
class LocalProxy(private val upstream: Upstream, private val onLog: (String) -> Unit = {}) : AutoCloseable {
    // Explicit IPv4: the WebViews dial http://127.0.0.1 and getLoopbackAddress() is ::1 on Android.
    private val server = ServerSocket(0, 64, InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)))
    private val pool = Executors.newCachedThreadPool { r -> Thread(r, "appbuntu-proxy").apply { isDaemon = true } }
    private val closed = AtomicBoolean(false)
    val port: Int get() = server.localPort

    init {
        pool.execute {
            while (!closed.get()) {
                val client = try { server.accept() } catch (e: IOException) { if (!closed.get()) onLog("accept failed: ${e.message}"); break }
                pool.execute { handle(client) }
            }
        }
    }

    private fun handle(client: Socket) {
        client.tcpNoDelay = true
        val up = try { upstream.connect() } catch (e: Exception) {
            onLog("upstream connect failed: ${e.message}"); client.close(); return
        }
        val a = pool.submit { pipe(client.getInputStream(), up.output) { up.shutdownOutput() } }
        val b = pool.submit { pipe(up.input, client.getOutputStream()) { runCatching { client.shutdownOutput() } } }
        runCatching { a.get() }; runCatching { b.get() }
        runCatching { up.close() }; runCatching { client.close() }
    }

    private fun pipe(from: InputStream, to: OutputStream, onEof: () -> Unit) {
        val buf = ByteArray(64 * 1024)
        try {
            while (true) {
                val n = from.read(buf)
                if (n < 0) break
                to.write(buf, 0, n); to.flush()
            }
            onEof()
        } catch (_: IOException) {
            // peer went away; the other direction will notice on its own
        }
    }

    override fun close() {
        if (closed.compareAndSet(false, true)) {
            runCatching { server.close() }
            pool.shutdownNow()
        }
    }
}
