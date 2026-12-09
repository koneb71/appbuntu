package dev.appbuntu.backend.proot

import java.io.File

/** Android hides these /proc files from unprivileged readers; glibc tools expect them. Rewritten before every start. */
object FakeProc {
    fun write(dir: File) {
        dir.mkdirs()
        val now = System.currentTimeMillis() / 1000
        File(dir, "version").writeText("Linux version ${ProotCommand.KERNEL_RELEASE} (build@appbuntu) (clang) #1 SMP PREEMPT\n")
        File(dir, "loadavg").writeText("0.12 0.07 0.05 1/420 1\n")
        File(dir, "uptime").writeText("1000.00 2000.00\n")
        File(dir, "stat").writeText(
            "cpu  10132153 290696 3084719 46828483 16683 0 25195 0 175628 0\n" +
                "cpu0 1393280 32966 572056 13343292 6130 0 17875 0 23933 0\n" +
                "intr 1\nctxt 1\nbtime ${now - 1000}\nprocesses 1\nprocs_running 1\nprocs_blocked 0\nsoftirq 1\n",
        )
        File(dir, "vmstat").writeText("nr_free_pages 100000\nnr_zone_inactive_anon 0\nnr_zone_active_anon 0\npgpgin 0\npgpgout 0\n")
    }
}
