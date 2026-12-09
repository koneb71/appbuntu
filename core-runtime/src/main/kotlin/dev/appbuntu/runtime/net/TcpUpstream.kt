package dev.appbuntu.runtime.net

import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket

/** Loopback TCP connection to a guest service (proot shares the app's network namespace). */
class TcpUpstream(private val port: Int, private val connectTimeoutMs: Int = 2000) : Upstream {
    override fun connect(): UpstreamConnection {
        val s = Socket()
        // Explicit IPv4: InetAddress.getLoopbackAddress() is ::1 on Android, and the guest binds 127.0.0.1 only.
        s.connect(InetSocketAddress(InetAddress.getByAddress(byteArrayOf(127, 0, 0, 1)), port), connectTimeoutMs)
        s.tcpNoDelay = true
        return object : UpstreamConnection {
            override val input: InputStream = s.getInputStream()
            override val output: OutputStream = s.getOutputStream()
            override fun shutdownOutput() { runCatching { s.shutdownOutput() } }
            override fun setReadTimeout(ms: Int) { s.soTimeout = ms }
            override fun close() = s.close()
        }
    }
}
