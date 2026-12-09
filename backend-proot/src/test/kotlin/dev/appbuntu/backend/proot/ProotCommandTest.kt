package dev.appbuntu.backend.proot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ProotCommandTest {
    private val spec = ProotCommand.Spec(
        proot = File("/lib/libproot.so"), loader = File("/lib/libloader.so"),
        rootfs = File("/data/data/dev.appbuntu/files/proot/rootfs"), tmp = File("/data/data/dev.appbuntu/files/proot/tmp"),
        l2s = File("/data/data/dev.appbuntu/files/proot/rootfs/.l2s"), fakeProc = File("/data/data/dev.appbuntu/files/proot/fakeproc"),
        token = "deadbeefdeadbeefdeadbeefdeadbeef", mode = "terminal",
    )

    @Test fun argvSnapshot() {
        val expected = listOf(
            "/lib/libproot.so", "--kill-on-exit", "--link2symlink", "-L", "--sysvipc", "--ashmem-memfd", "--kernel-release=6.6.0-appbuntu",
            "-0", "-r", "/data/data/dev.appbuntu/files/proot/rootfs", "-w", "/root",
            "-b", "/dev", "-b", "/dev/urandom:/dev/random", "-b", "/proc", "-b", "/sys",
            "-b", "/data/data/dev.appbuntu/files/proot/fakeproc/stat:/proc/stat",
            "-b", "/data/data/dev.appbuntu/files/proot/fakeproc/version:/proc/version",
            "-b", "/data/data/dev.appbuntu/files/proot/fakeproc/loadavg:/proc/loadavg",
            "-b", "/data/data/dev.appbuntu/files/proot/fakeproc/uptime:/proc/uptime",
            "-b", "/data/data/dev.appbuntu/files/proot/fakeproc/vmstat:/proc/vmstat",
            "/usr/bin/env", "-i", "HOME=/root", "TERM=xterm-256color", "LANG=C.UTF-8",
            "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
            "APPBUNTU_BACKEND=proot", "APPBUNTU_TOKEN=deadbeefdeadbeefdeadbeefdeadbeef",
            "/usr/lib/appbuntu/proot/start.sh", "terminal",
        )
        assertEquals(expected, ProotCommand.argv(spec))
    }

    @Test fun hostEnv() {
        val env = ProotCommand.hostEnv(spec)
        assertEquals("/lib/libloader.so", env["PROOT_LOADER"])
        assertEquals("/data/data/dev.appbuntu/files/proot/tmp", env["PROOT_TMP_DIR"])
        assertTrue(env["PROOT_L2S_DIR"]!!.startsWith(spec.rootfs.path))
        assertEquals(null, env["PROOT_NO_SECCOMP"])
        assertEquals("1", ProotCommand.hostEnv(spec.copy(compatibilityMode = true))["PROOT_NO_SECCOMP"])
    }
}
