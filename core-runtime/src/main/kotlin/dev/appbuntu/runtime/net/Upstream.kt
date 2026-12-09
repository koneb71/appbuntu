package dev.appbuntu.runtime.net

import java.io.InputStream
import java.io.OutputStream

/** One connection to a guest service. [close] must end both streams. */
interface UpstreamConnection : AutoCloseable {
    val input: InputStream
    val output: OutputStream
    /** Half-close: no more bytes will be written. */
    fun shutdownOutput()
    /** Makes a blocked read fail with an IOException after [ms]; 0 waits forever. Optional for transports without it. */
    fun setReadTimeout(ms: Int) {}
}

fun interface Upstream {
    fun connect(): UpstreamConnection
}
