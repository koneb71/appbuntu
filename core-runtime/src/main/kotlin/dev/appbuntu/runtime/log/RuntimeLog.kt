package dev.appbuntu.runtime.log

import android.util.Log
import dev.appbuntu.runtime.LogLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Ring buffer of recent lines for the Log tab plus an append-only file, rotated once at [maxFileBytes]. */
class RuntimeLog(private val file: File?, private val capacity: Int = 5000, private val maxFileBytes: Long = 5L shl 20) {
    private val lock = Any()
    private val buffer = ArrayDeque<LogLine>(capacity)
    private val _lines = MutableStateFlow<List<LogLine>>(emptyList())
    val lines: StateFlow<List<LogLine>> = _lines
    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)

    fun append(tag: String, text: String) {
        val line = LogLine(System.currentTimeMillis(), tag, text)
        synchronized(lock) {
            if (buffer.size >= capacity) buffer.removeFirst()
            buffer.addLast(line)
            _lines.value = buffer.toList()
            writeFile(line)
        }
        Log.i("Appbuntu", "[$tag] $text")
    }

    fun append(line: LogLine) = append(line.tag, line.text)

    fun clear() = synchronized(lock) { buffer.clear(); _lines.value = emptyList() }

    fun export(): String = synchronized(lock) { buffer.joinToString("\n") { format(it) } }

    private fun format(l: LogLine) = "${fmt.format(Date(l.timeMs))} [${l.tag}] ${l.text}"

    private fun writeFile(line: LogLine) {
        val f = file ?: return
        runCatching {
            f.parentFile?.mkdirs()
            if (f.length() > maxFileBytes) {
                val old = File(f.parentFile, f.name + ".1"); old.delete(); f.renameTo(old)
            }
            f.appendText(format(line) + "\n")
        }
    }
}
