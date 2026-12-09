package dev.appbuntu.backend.avf

import android.content.Context
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.InputStream
import java.io.OutputStream
import java.lang.reflect.Modifier
import java.util.concurrent.Executor

/**
 * Every member declared in :avf-stubs must exist on the device framework with the same signature, otherwise the
 * impl/ classes compiled against the stubs would throw NoSuchMethodError at run time. Skipped (not failed) on
 * devices without the Android Virtualization Framework, where the classes are absent.
 *
 * AVF classes are named by string here, never by class literal: a literal would make the test class itself fail
 * to load on a non-AVF device before the assumption can run.
 */
@RunWith(AndroidJUnit4::class)
class AvfLinkageTest {
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun requireAvf() {
        assumeTrue(
            "device has no $FEATURE_AVF; skipping AVF linkage check",
            context.packageManager.hasSystemFeature(FEATURE_AVF),
        )
        HiddenApiGuard.exempt()
    }

    @Test fun manager() = check(P + "VirtualMachineManager") {
        const("CAPABILITY_PROTECTED_VM", 1)
        const("CAPABILITY_NON_PROTECTED_VM", 2)
        ctor(Context::class.java)
        method("getCapabilities", returns = Int::class.javaPrimitiveType!!)
        method("create", String::class.java, VM_CONFIG, returns = VM)
        method("get", String::class.java, returns = VM)
        method("getOrCreate", String::class.java, VM_CONFIG, returns = VM)
        method("delete", String::class.java)
    }

    @Test fun virtualMachine() = check(VM) {
        const("MANAGE_VIRTUAL_MACHINE_PERMISSION", AvfProbe.PERM_MANAGE)
        const("USE_CUSTOM_VIRTUAL_MACHINE_PERMISSION", AvfProbe.PERM_CUSTOM)
        const("MIN_VSOCK_PORT", 1024L)
        const("MAX_VSOCK_PORT", (1L shl 32) - 1)
        const("STATUS_STOPPED", 0)
        const("STATUS_RUNNING", 1)
        const("STATUS_DELETED", 2)
        assertTrue("$VM must implement AutoCloseable", AutoCloseable::class.java.isAssignableFrom(cls))
        method("getName", returns = String::class.java)
        method("getConfig", returns = VM_CONFIG)
        method("getStatus", returns = Int::class.javaPrimitiveType!!)
        method("setCallback", Executor::class.java, CALLBACK)
        method("clearCallback")
        method("run")
        method("getConsoleOutput", returns = InputStream::class.java)
        method("getConsoleInput", returns = OutputStream::class.java)
        method("getLogOutput", returns = InputStream::class.java)
        method("stop")
        method("close")
        method("connectVsock", Long::class.javaPrimitiveType!!, returns = ParcelFileDescriptor::class.java)
    }

    @Test fun config() = check(VM_CONFIG) {
        const("DEBUG_LEVEL_NONE", 0)
        const("DEBUG_LEVEL_FULL", 1)
        const("CPU_TOPOLOGY_ONE_CPU", 0)
        const("CPU_TOPOLOGY_MATCH_HOST", 1)
        method("getCustomImageConfig", returns = CUSTOM)
        method("getDebugLevel", returns = Int::class.javaPrimitiveType!!)
        method("isProtectedVm", returns = Boolean::class.javaPrimitiveType!!)
        method("getMemoryBytes", returns = Long::class.javaPrimitiveType!!)
        method("getCpuTopology", returns = Int::class.javaPrimitiveType!!)
    }

    @Test fun configBuilder() = check(VM_CONFIG + "\$Builder") {
        ctor(Context::class.java)
        method("build", returns = VM_CONFIG)
        method("setCustomImageConfig", CUSTOM, returns = cls)
        method("setDebugLevel", Int::class.javaPrimitiveType!!, returns = cls)
        method("setProtectedVm", Boolean::class.javaPrimitiveType!!, returns = cls)
        method("setMemoryBytes", Long::class.javaPrimitiveType!!, returns = cls)
        method("setCpuTopology", Int::class.javaPrimitiveType!!, returns = cls)
        method("setConsoleInputDevice", String::class.java, returns = cls)
        method("setVmOutputCaptured", Boolean::class.javaPrimitiveType!!, returns = cls)
        method("setVmConsoleInputSupported", Boolean::class.javaPrimitiveType!!, returns = cls)
        method("setConnectVmConsole", Boolean::class.javaPrimitiveType!!, returns = cls)
    }

    @Test fun customImageConfig() = check(CUSTOM) {
        method("getDisks", returns = arrayClass(DISK))
        method("getInitrdPath", returns = String::class.java)
        method("getKernelPath", returns = String::class.java)
        method("getName", returns = String::class.java)
        method("getParams", returns = Array<String>::class.java)
        method("useNetwork", returns = Boolean::class.javaPrimitiveType!!)
    }

    @Test fun customImageConfigBuilder() = check(CUSTOM + "\$Builder") {
        ctor()
        method("setName", String::class.java, returns = cls)
        method("setKernelPath", String::class.java, returns = cls)
        method("setBootloaderPath", String::class.java, returns = cls)
        method("setInitrdPath", String::class.java, returns = cls)
        method("addDisk", DISK, returns = cls)
        method("addParam", String::class.java, returns = cls)
        method("useNetwork", Boolean::class.javaPrimitiveType!!, returns = cls)
        method("build", returns = CUSTOM)
    }

    @Test fun disk() = check(DISK) {
        method("RWDisk", String::class.java, returns = cls, static = true)
        method("RODisk", String::class.java, returns = cls, static = true)
        method("isWritable", returns = Boolean::class.javaPrimitiveType!!)
        method("getImagePath", returns = String::class.java)
        method("addPartition", PARTITION, returns = cls)
        method("getPartitions", returns = List::class.java)
    }

    @Test fun partition() = check(PARTITION) {
        ctor(String::class.java, String::class.java, Boolean::class.javaPrimitiveType!!, String::class.java)
        field("name", String::class.java)
        field("imagePath", String::class.java)
        field("writable", Boolean::class.javaPrimitiveType!!)
        field("guid", String::class.java)
    }

    @Test fun callback() = check(CALLBACK) {
        assertTrue("$CALLBACK must be an interface", cls.isInterface)
        const("ERROR_UNKNOWN", 0)
        const("ERROR_PAYLOAD_VERIFICATION_FAILED", 1)
        const("ERROR_PAYLOAD_CHANGED", 2)
        const("ERROR_PAYLOAD_INVALID_CONFIG", 3)
        const("STOP_REASON_VIRTUALIZATION_SERVICE_DIED", -1)
        const("STOP_REASON_INFRASTRUCTURE_ERROR", 0)
        const("STOP_REASON_KILLED", 1)
        const("STOP_REASON_UNKNOWN", 2)
        const("STOP_REASON_SHUTDOWN", 3)
        const("STOP_REASON_START_FAILED", 4)
        const("STOP_REASON_REBOOT", 5)
        const("STOP_REASON_CRASH", 6)
        const("STOP_REASON_PVM_FIRMWARE_PUBLIC_KEY_MISMATCH", 7)
        const("STOP_REASON_PVM_FIRMWARE_INSTANCE_IMAGE_CHANGED", 8)
        const("STOP_REASON_BOOTLOADER_PUBLIC_KEY_MISMATCH", 9)
        const("STOP_REASON_BOOTLOADER_INSTANCE_IMAGE_CHANGED", 10)
        const("STOP_REASON_MICRODROID_FAILED_TO_CONNECT_TO_VIRTUALIZATION_SERVICE", 11)
        const("STOP_REASON_MICRODROID_PAYLOAD_HAS_CHANGED", 12)
        const("STOP_REASON_MICRODROID_PAYLOAD_VERIFICATION_FAILED", 13)
        const("STOP_REASON_MICRODROID_INVALID_PAYLOAD_CONFIG", 14)
        const("STOP_REASON_MICRODROID_UNKNOWN_RUNTIME_ERROR", 15)
        const("STOP_REASON_HANGUP", 16)
        method("onPayloadStarted", VM)
        method("onPayloadReady", VM)
        method("onPayloadFinished", VM, Int::class.javaPrimitiveType!!)
        method("onError", VM, Int::class.javaPrimitiveType!!, String::class.java)
        method("onStopped", VM, Int::class.javaPrimitiveType!!)
    }

    @Test fun exception() = check(P + "VirtualMachineException") {
        assertTrue("$name must extend Exception", Exception::class.java.isAssignableFrom(cls))
        ctor(String::class.java, public = false)
        ctor(String::class.java, Throwable::class.java, public = false)
        ctor(Throwable::class.java, public = false)
    }

    @Test fun systemServiceIsTheManager() {
        val vmm = context.getSystemService("virtualmachine")
        assumeTrue("virtualmachine system service not registered on this build", vmm != null)
        assertEquals(P + "VirtualMachineManager", vmm!!.javaClass.name)
    }

    // ---- helpers -------------------------------------------------------------------------------------------

    private fun check(name: String, body: Linkage.() -> Unit) = Linkage(name).body()

    /** Resolves a type given either as a Class or as the name of an AVF class. */
    private fun type(t: Any): Class<*> = when (t) {
        is Class<*> -> t
        is String -> Class.forName(t)
        else -> error("bad type $t")
    }

    private fun arrayClass(name: String): Class<*> = java.lang.reflect.Array.newInstance(Class.forName(name), 0).javaClass

    private inner class Linkage(val name: String) {
        val cls: Class<*> = try { Class.forName(name) } catch (e: Throwable) { throw AssertionError("$name not loadable on this device: $e") }

        fun const(field: String, value: Any) {
            val f = try { cls.getField(field) } catch (e: NoSuchFieldException) { throw AssertionError("$name.$field missing") }
            assertTrue("$name.$field must be static final", Modifier.isStatic(f.modifiers) && Modifier.isFinal(f.modifiers))
            assertEquals("$name.$field value", value, f.get(null))
        }

        fun field(field: String, t: Class<*>) {
            val f = try { cls.getField(field) } catch (e: NoSuchFieldException) { throw AssertionError("$name.$field missing") }
            assertEquals("$name.$field type", t, f.type)
            assertTrue("$name.$field must be public", Modifier.isPublic(f.modifiers))
        }

        fun ctor(vararg params: Any, public: Boolean = true) {
            val p = params.map(::type).toTypedArray()
            val c = try { cls.getDeclaredConstructor(*p) } catch (e: NoSuchMethodException) { throw AssertionError("$name(${p.joinToString { it.simpleName }}) missing") }
            if (public) assertTrue("$name ctor must be public", Modifier.isPublic(c.modifiers))
        }

        fun method(method: String, vararg params: Any, returns: Any = Void.TYPE, static: Boolean = false) {
            val p = params.map(::type).toTypedArray()
            val sig = "$name.$method(${p.joinToString { it.simpleName }})"
            val m = try { cls.getDeclaredMethod(method, *p) } catch (e: NoSuchMethodException) { throw AssertionError("$sig missing") }
            assertEquals("$sig return type", type(returns), m.returnType)
            assertTrue("$sig must be public", Modifier.isPublic(m.modifiers))
            assertEquals("$sig static", static, Modifier.isStatic(m.modifiers))
        }
    }

    private companion object {
        /** PackageManager.FEATURE_VIRTUALIZATION_FRAMEWORK is not in the public SDK; same string AvfProbe checks. */
        const val FEATURE_AVF = "android.software.virtualization_framework"
        const val P = "android.system.virtualmachine."
        const val VM = P + "VirtualMachine"
        const val VM_CONFIG = P + "VirtualMachineConfig"
        const val CUSTOM = P + "VirtualMachineCustomImageConfig"
        const val DISK = CUSTOM + "\$Disk"
        const val PARTITION = CUSTOM + "\$Partition"
        const val CALLBACK = P + "VirtualMachineCallback"
    }
}
