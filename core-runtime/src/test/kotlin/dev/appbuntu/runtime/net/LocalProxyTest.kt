package dev.appbuntu.runtime.net

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import kotlin.concurrent.thread

class LocalProxyTest {
    /** An echo server standing in for the guest; the Upstream opens a TCP socket to it. */
    private class TcpUpstream(private val port: Int) : Upstream {
        override fun connect(): UpstreamConnection {
            val s = Socket(InetAddress.getLoopbackAddress(), port)
            return object : UpstreamConnection {
                override val input: InputStream = s.getInputStream()
                override val output: OutputStream = s.getOutputStream()
                override fun shutdownOutput() = s.shutdownOutput()
                override fun close() = s.close()
            }
        }
    }

    @Test fun pipesBothDirectionsAndPropagatesHalfClose() {
        val echo = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        thread(isDaemon = true) {
            echo.accept().use { c ->
                val data = c.getInputStream().readBytes() // until client half-closes
                c.getOutputStream().write(data.reversedArray()); c.getOutputStream().flush()
            }
        }
        LocalProxy(TcpUpstream(echo.localPort)).use { proxy ->
            Socket(InetAddress.getLoopbackAddress(), proxy.port).use { s ->
                s.getOutputStream().write("hello".toByteArray()); s.getOutputStream().flush()
                s.shutdownOutput()
                assertEquals("olleh", String(s.getInputStream().readBytes()))
            }
        }
    }

    @Test fun closeStopsAccepting() {
        val echo = ServerSocket(0, 1, InetAddress.getLoopbackAddress())
        val proxy = LocalProxy(TcpUpstream(echo.localPort))
        val port = proxy.port
        proxy.close()
        val refused = runCatching { Socket(InetAddress.getLoopbackAddress(), port).close() }.isFailure
        assertEquals(true, refused)
    }
}
