package dev.appbuntu.runtime.storage

import android.content.Context
import java.io.File

/**
 * Everything lives under filesDir, never cacheDir. The path is canonicalised on purpose: Android hands out
 * `/data/user/0/<pkg>`, a symlink to `/data/data/<pkg>`; proot resolves its root to the real path and an emulated
 * hard link written with the other spelling no longer looks like it is inside the root.
 */
class AppPaths(context: Context) {
    val files: File = context.filesDir.canonicalFile
    val nativeLibDir: File = File(context.applicationInfo.nativeLibraryDir)

    val installedJson = File(files, "installed.json")
    val downloads = File(files, "downloads")
    val logs = File(files, "logs")
    val runtimeLog = File(logs, "runtime.log")

    val avf = File(files, "avf")
    val avfKernel = File(avf, "Image")
    val avfInitrd = File(avf, "initrd.img")
    val avfRootImg = File(avf, "root.img")

    val proot = File(files, "proot")
    val prootRootfs = File(proot, "rootfs")
    val prootTmp = File(proot, "tmp")
    val prootFakeProc = File(proot, "fakeproc")
    /** proot's store for emulated hard links; must sit inside the rootfs. */
    val prootL2s = File(prootRootfs, ".l2s")

    fun ensure() {
        listOf(downloads, logs, avf, proot, prootTmp, prootFakeProc).forEach { it.mkdirs() }
    }
}
