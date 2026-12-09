package dev.appbuntu.assets

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class DownloadException(msg: String, cause: Throwable? = null, val httpCode: Int = 0) : IOException(msg, cause)

/** Resumable HTTP download to a `.part` file, then a full sha256 pass. GitHub release assets honour Range. */
class Downloader(private val client: OkHttpClient = defaultClient()) {
    data class Progress(val bytes: Long, val total: Long, val bytesPerSec: Long)

    /**
     * The exact bytes the server sent, never more than [maxBytes] (a chunked response has no Content-Length to check
     * up front, so the limit is enforced while reading). Signatures are verified over these bytes, not over a
     * decoded-and-re-encoded string.
     */
    suspend fun fetchBytes(url: String, maxBytes: Long = 1L shl 20): ByteArray = withContext(Dispatchers.IO) {
        client.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw DownloadException("GET $url → HTTP ${r.code}", httpCode = r.code)
            val body = r.body ?: throw DownloadException("GET $url → empty body")
            if (body.contentLength() > maxBytes) throw DownloadException("$url is too large")
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(16 * 1024)
            body.byteStream().use { input ->
                while (true) {
                    val n = input.read(buf); if (n < 0) break
                    out.write(buf, 0, n)
                    if (out.size() > maxBytes) throw DownloadException("$url is too large")
                }
            }
            out.toByteArray()
        }
    }

    suspend fun fetchText(url: String, maxBytes: Long = 1L shl 20): String = String(fetchBytes(url, maxBytes), Charsets.UTF_8)

    /** Like [fetchText] but null when the server has no such file (HTTP 404); other failures still throw. */
    suspend fun fetchTextOrNull(url: String, maxBytes: Long = 1L shl 20): String? =
        try { fetchText(url, maxBytes) } catch (e: DownloadException) { if (e.httpCode == 404) null else throw e }

    /** Downloads [url] to [part], resuming if it already has bytes. [expectedSize] is only used for progress. */
    suspend fun download(url: String, part: File, expectedSize: Long, onProgress: (Progress) -> Unit) = withContext(Dispatchers.IO) {
        part.parentFile?.mkdirs()
        var attempt = 0
        while (true) {
            attempt++
            try {
                downloadOnce(url, part, expectedSize, onProgress)
                return@withContext
            } catch (e: IOException) {
                // A missing or forbidden file will not appear by asking again; only transient failures are retried.
                if (e is DownloadException && e.httpCode in 400..499 && e.httpCode != 408 && e.httpCode != 429) throw e
                if (attempt >= 5) throw DownloadException("download failed after $attempt attempts: ${e.message}", e)
                delay(1500L * attempt)
            }
        }
    }

    private suspend fun downloadOnce(url: String, part: File, expectedSize: Long, onProgress: (Progress) -> Unit) {
        val have = part.length()
        if (expectedSize > 0 && have >= expectedSize) return
        val req = Request.Builder().url(url).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
        client.newCall(req).execute().use { r ->
            val body = r.body ?: throw IOException("empty body")
            val append = when (r.code) {
                206 -> true
                200 -> false
                416 -> return // server says we already have everything
                else -> throw DownloadException("GET $url → HTTP ${r.code}", httpCode = r.code)
            }
            if (!append && have > 0) part.delete()
            val total = if (expectedSize > 0) expectedSize else (if (append) have + body.contentLength() else body.contentLength())
            RandomAccessFile(part, "rw").use { raf ->
                raf.seek(if (append) have else 0)
                val buf = ByteArray(256 * 1024)
                var done = if (append) have else 0L
                var lastT = System.nanoTime(); var lastB = done
                body.byteStream().use { input ->
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf); if (n < 0) break
                        raf.write(buf, 0, n); done += n
                        val now = System.nanoTime()
                        if (now - lastT > 500_000_000L) {
                            onProgress(Progress(done, total, ((done - lastB) * 1_000_000_000L) / (now - lastT)))
                            lastT = now; lastB = done
                        }
                    }
                }
                onProgress(Progress(done, total, 0))
            }
        }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true).followSslRedirects(true).build()

        fun sha256(file: File, onProgress: (Long) -> Unit = {}): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered(1 shl 20).use { input ->
                val buf = ByteArray(1 shl 20); var done = 0L
                while (true) { val n = input.read(buf); if (n < 0) break; md.update(buf, 0, n); done += n; onProgress(done) }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
