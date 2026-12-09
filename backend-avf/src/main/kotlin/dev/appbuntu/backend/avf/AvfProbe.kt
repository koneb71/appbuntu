package dev.appbuntu.backend.avf

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dev.appbuntu.runtime.Capability
import dev.appbuntu.runtime.Requirement

/**
 * Ordered checks; each becomes a row on the capability screen. Uses only public APIs, strings and reflection,
 * never a direct reference to a hidden class.
 */
object AvfProbe {
    const val PKG = "dev.appbuntu"
    const val PERM_MANAGE = "android.permission.MANAGE_VIRTUAL_MACHINE"
    const val PERM_CUSTOM = "android.permission.USE_CUSTOM_VIRTUAL_MACHINE"
    /** Value for `settings put global hidden_api_blacklist_exemptions`; also what HiddenApiGuard exempts in-process. */
    const val HIDDEN_API_EXEMPTION = "Landroid/system/virtualmachine/"
    private const val FEATURE_AVF = "android.software.virtualization_framework" // PackageManager.FEATURE_VIRTUALIZATION_FRAMEWORK
    private const val CUSTOM_IMAGE_CONFIG = "android.system.virtualmachine.VirtualMachineCustomImageConfig"

    /** Requirement titles the capability screen keys its Shizuku buttons on. */
    const val REQ_PERMISSIONS = "VM permissions granted"
    const val REQ_HIDDEN_API = "Hidden VM API reachable"

    val grantCommands = listOf(
        "adb shell pm grant $PKG $PERM_MANAGE",
        "adb shell pm grant $PKG $PERM_CUSTOM",
    )
    val hiddenApiCommands = listOf(
        "adb shell settings put global hidden_api_blacklist_exemptions '$HIDDEN_API_EXEMPTION'",
        "adb shell am force-stop $PKG",
    )

    fun probe(context: Context): Capability {
        val reqs = ArrayList<Requirement>()
        val sdkOk = Build.VERSION.SDK_INT >= 36
        reqs += Requirement("Android 16 or newer", sdkOk, note = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}). Custom VM images need API 36+.")
        if (!sdkOk) return done(reqs)

        val pm = context.packageManager
        val hasFeature = pm.hasSystemFeature(FEATURE_AVF)
        reqs += Requirement(
            "Android Virtualization Framework present", hasFeature,
            note = if (hasFeature) "${Build.MANUFACTURER} ${Build.MODEL}" else
                "This device does not advertise AVF. Developer options > 'Linux development environment' may enable it after a reboot; many Samsung and MediaTek builds lack it entirely.",
        )
        if (!hasFeature) return done(reqs)

        val granted = listOf(PERM_MANAGE, PERM_CUSTOM).all { pm.checkPermission(it, context.packageName) == PackageManager.PERMISSION_GRANTED }
        reqs += Requirement(
            REQ_PERMISSIONS, granted, adbCommands = grantCommands, shizukuAutomatable = true,
            note = "System-only permissions; a one-time grant over adb or Shizuku. Reopen the app afterwards.",
        )
        if (!granted) return done(reqs)

        val hiddenOk = HiddenApiGuard.canSeeClass(CUSTOM_IMAGE_CONFIG)
        reqs += Requirement(
            REQ_HIDDEN_API, hiddenOk, adbCommands = hiddenApiCommands, shizukuAutomatable = true,
            note = if (hiddenOk) "runtime bypass active" else "The in-process bypass failed on this build; the adb exemption is the fallback.",
        )
        if (!hiddenOk) return done(reqs)

        val caps = HiddenApiGuard.nonProtectedVmSupported(context)
        reqs += Requirement(
            "Non-protected VMs supported", caps == true, adbCommands = if (caps == null) grantCommands else emptyList(),
            note = when (caps) { true -> "VirtualMachineManager reports CAPABILITY_NON_PROTECTED_VM"; false -> "This device only runs protected (Microdroid) VMs"; null -> "VirtualMachineManager unavailable or refused (SecurityException)" },
        )
        return done(reqs)
    }

    private fun done(reqs: List<Requirement>): Capability {
        val ok = reqs.all { it.satisfied }
        return Capability(reqs, if (ok) "real Linux kernel in a pKVM VM" else reqs.first { !it.satisfied }.title.lowercase() + " missing")
    }
}
