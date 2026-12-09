package dev.appbuntu.backend.proot

import java.io.File

/** Pure argv/env builder so the exact command line can be unit-tested. */
object ProotCommand {
    const val KERNEL_RELEASE = "6.6.0-appbuntu"
    val fakeProcFiles = listOf("stat", "version", "loadavg", "uptime", "vmstat")
    const val GUEST_PATH = "/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin"
    const val ENTRYPOINT = "/usr/lib/appbuntu/proot/start.sh"

    data class Spec(
        val proot: File,
        val loader: File,
        val rootfs: File,
        val tmp: File,
        val l2s: File,
        val fakeProc: File,
        val token: String,
        val mode: String,            // "terminal" | "desktop"
        val compatibilityMode: Boolean = false,
        val extraBinds: List<Pair<File, String>> = emptyList(),
        val extraEnv: Map<String, String> = emptyMap(),
    )

    fun argv(s: Spec): List<String> = buildList {
        add(s.proot.absolutePath)
        addAll(listOf("--kill-on-exit", "--link2symlink", "-L", "--sysvipc", "--ashmem-memfd", "--kernel-release=$KERNEL_RELEASE"))
        addAll(listOf("-0", "-r", s.rootfs.absolutePath, "-w", "/root"))
        addAll(listOf("-b", "/dev", "-b", "/dev/urandom:/dev/random", "-b", "/proc", "-b", "/sys"))
        for (name in fakeProcFiles) { add("-b"); add("${File(s.fakeProc, name).absolutePath}:/proc/$name") }
        for ((host, guest) in s.extraBinds) { add("-b"); add("${host.absolutePath}:$guest") }
        addAll(listOf("/usr/bin/env", "-i"))
        guestEnv(s).forEach { (k, v) -> add("$k=$v") }
        add(ENTRYPOINT); add(s.mode)
    }

    fun guestEnv(s: Spec): Map<String, String> = linkedMapOf(
        "HOME" to "/root",
        "TERM" to "xterm-256color",
        "LANG" to "C.UTF-8",
        "PATH" to GUEST_PATH,
        "APPBUNTU_BACKEND" to "proot",
        "APPBUNTU_TOKEN" to s.token,
    ) + s.extraEnv

    fun hostEnv(s: Spec): Map<String, String> = buildMap {
        put("PROOT_LOADER", s.loader.absolutePath)
        put("PROOT_TMP_DIR", s.tmp.absolutePath)
        put("PROOT_L2S_DIR", s.l2s.absolutePath)
        if (s.compatibilityMode) put("PROOT_NO_SECCOMP", "1")
    }
}
