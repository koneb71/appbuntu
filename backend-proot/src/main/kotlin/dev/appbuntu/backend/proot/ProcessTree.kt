package dev.appbuntu.backend.proot

import android.system.Os
import android.system.OsConstants
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Ending proot has to be a real kill, by pid, of the whole tree: proot ignores the polite signal, and a killed proot
 * cannot run its own --kill-on-exit, so its tracees would be set free. The tree is frozen first (so it stops
 * growing), then killed from the leaves' side along with proot itself.
 */
object ProcessTree {
    fun pidOf(process: Process): Int? =
        Regex("pid=(\\d+)").find(process.toString())?.groupValues?.get(1)?.toIntOrNull()
            ?: runCatching { (Process::class.java.getMethod("pid").invoke(process) as Long).toInt() }.getOrNull()

    fun kill(process: Process) {
        val pid = pidOf(process)
        if (pid != null) killTree(pid)
        runCatching { process.destroy() }
        runCatching { process.waitFor(3, TimeUnit.SECONDS) }
    }

    fun killTree(root: Int) {
        var tree = emptySet<Int>()
        repeat(5) {
            val found = descendants(root)
            val fresh = found - tree
            tree = tree + found
            if (fresh.isEmpty()) return@repeat
            fresh.forEach { signal(it, OsConstants.SIGSTOP) }
        }
        tree.forEach { signal(it, OsConstants.SIGKILL) }
        signal(root, OsConstants.SIGKILL)
    }

    /** Pids of our own uid whose argv[0] ends with [exeName]; only this app's processes are visible in /proc. */
    fun findByExe(exeName: String): List<Int> = File("/proc").list().orEmpty().mapNotNull { name ->
        val pid = name.toIntOrNull() ?: return@mapNotNull null
        val cmd = runCatching { File("/proc/$pid/cmdline").readBytes() }.getOrNull() ?: return@mapNotNull null
        val argv0 = String(cmd).substringBefore('\u0000')
        if (argv0.endsWith(exeName)) pid else null
    }

    /** Pids of our uid that are neither this process nor one of its descendants. Only our uid is visible in /proc. */
    fun findForeign(): List<Int> {
        val self = android.os.Process.myPid()
        val mine = descendants(self) + self
        val uid = android.os.Process.myUid()
        return File("/proc").list().orEmpty().mapNotNull { name ->
            val pid = name.toIntOrNull() ?: return@mapNotNull null
            if (pid in mine) return@mapNotNull null
            val status = runCatching { File("/proc/$pid/status").readText() }.getOrNull() ?: return@mapNotNull null
            val puid = status.lineSequence().firstOrNull { it.startsWith("Uid:") }?.split(Regex("\\s+"))?.getOrNull(1)?.toIntOrNull()
            if (puid == uid) pid else null
        }
    }

    private fun signal(pid: Int, sig: Int) { runCatching { Os.kill(pid, sig) } }

    private fun descendants(root: Int): Set<Int> {
        val childrenOf = HashMap<Int, MutableList<Int>>()
        File("/proc").list()?.forEach { name ->
            val pid = name.toIntOrNull() ?: return@forEach
            val parent = runCatching { File("/proc/$pid/stat").readText() }.getOrNull()
                ?.substringAfterLast(')')?.trim()?.split(' ')?.getOrNull(1)?.toIntOrNull() ?: return@forEach
            childrenOf.getOrPut(parent) { ArrayList() }.add(pid)
        }
        val out = LinkedHashSet<Int>()
        val queue = ArrayDeque(listOf(root))
        while (queue.isNotEmpty()) childrenOf[queue.removeFirst()]?.forEach { if (out.add(it)) queue.add(it) }
        return out
    }
}
