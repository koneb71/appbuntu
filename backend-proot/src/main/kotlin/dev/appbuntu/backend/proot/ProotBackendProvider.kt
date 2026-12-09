package dev.appbuntu.backend.proot

import android.content.Context
import android.os.Build
import dev.appbuntu.runtime.Backend
import dev.appbuntu.runtime.BackendId
import dev.appbuntu.runtime.BackendProvider
import dev.appbuntu.runtime.Capability
import dev.appbuntu.runtime.Requirement
import dev.appbuntu.runtime.RuntimeDeps
import java.io.File

class ProotBackendProvider : BackendProvider {
    override val id = BackendId.PROOT

    override fun probe(context: Context): Capability {
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val proot = File(nativeDir, "libproot.so")
        val loader = File(nativeDir, "libloader.so")
        val arm64 = Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a")
        val reqs = listOf(
            Requirement("64-bit ARM device", arm64, note = if (arm64) null else "proot and the Ubuntu rootfs are arm64 only"),
            Requirement("Android 8.0 or newer", Build.VERSION.SDK_INT >= 26, note = "Android ${Build.VERSION.RELEASE}"),
            Requirement("proot binaries extracted", proot.canExecute() && loader.canExecute(), note = nativeDir.path),
            Requirement(
                "Background process limit relaxed (optional)", satisfied = false, blocking = false, shizukuAutomatable = true,
                adbCommands = PHANTOM_PROCESS_COMMANDS,
                note = "Android 12+ kills app child processes past 32 or on sustained CPU. The desktop stays under that limit, but these commands remove the risk. Some devices reset it on reboot.",
            ),
        )
        val ok = reqs.filter { it.blocking }.all { it.satisfied }
        return Capability(reqs, if (ok) "no root, any arm64 phone" else "unsupported device")
    }

    override fun create(context: Context, deps: RuntimeDeps): Backend = ProotBackend(context, deps)

    companion object {
        /** Lifts Android 12+'s limits on app child processes; also offered when proot dies with SIGKILL. */
        val PHANTOM_PROCESS_COMMANDS = listOf(
            "adb shell device_config put activity_manager max_phantom_processes 2147483647",
            "adb shell settings put global settings_enable_monitor_phantom_procs false",
        )
    }
}
