package dev.appbuntu.backend.avf

import android.content.Context
import org.lsposed.hiddenapibypass.HiddenApiBypass

/** Reflection-only access to the hidden android.system.virtualmachine API, used by the probe. */
object HiddenApiGuard {
    private var exempted = false

    @Synchronized
    fun exempt() {
        if (exempted) return
        runCatching { HiddenApiBypass.addHiddenApiExemptions(AvfProbe.HIDDEN_API_EXEMPTION) }
        exempted = true
    }

    fun canSeeClass(name: String): Boolean {
        exempt()
        return runCatching {
            val c = Class.forName(name)
            // Hidden members throw at lookup time if the exemption is ineffective.
            c.getDeclaredMethods().isNotEmpty()
        }.getOrDefault(false)
    }

    /** true/false from getCapabilities(); null when the service is missing or refuses us. */
    fun nonProtectedVmSupported(context: Context): Boolean? = runCatching {
        exempt()
        val vmm = context.getSystemService("virtualmachine") ?: return null
        val cls = Class.forName("android.system.virtualmachine.VirtualMachineManager")
        val caps = cls.getMethod("getCapabilities").invoke(vmm) as Int
        val bit = cls.getField("CAPABILITY_NON_PROTECTED_VM").getInt(null)
        caps and bit != 0
    }.getOrNull()
}
