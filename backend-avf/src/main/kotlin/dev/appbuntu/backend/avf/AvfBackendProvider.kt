package dev.appbuntu.backend.avf

import android.content.Context
import dev.appbuntu.runtime.Backend
import dev.appbuntu.runtime.BackendException
import dev.appbuntu.runtime.BackendId
import dev.appbuntu.runtime.BackendProvider
import dev.appbuntu.runtime.Capability
import dev.appbuntu.runtime.RuntimeDeps

/**
 * The only AVF type the app references. It holds no direct reference to android.system.virtualmachine.*;
 * everything that does lives in [dev.appbuntu.backend.avf.impl] and is loaded only after the probe passes.
 */
class AvfBackendProvider : BackendProvider {
    override val id = BackendId.AVF

    override fun probe(context: Context): Capability = AvfProbe.probe(context)

    override fun create(context: Context, deps: RuntimeDeps): Backend {
        // Loaded by name so that a device without AVF never links the impl classes.
        val cls = runCatching { Class.forName("dev.appbuntu.backend.avf.impl.AvfBackend") }.getOrNull()
            ?: throw BackendException("AVF backend is not built into this version yet (milestone M4)")
        val ctor = cls.getConstructor(Context::class.java, RuntimeDeps::class.java)
        return ctor.newInstance(context, deps) as Backend
    }
}
