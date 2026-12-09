package dev.appbuntu.assets

import com.github.luben.zstd.ZstdInputStream
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.Paths
import java.nio.file.attribute.PosixFilePermission

/**
 * Unpacks a rootfs tarball the way an unprivileged app can: files, directories and symlinks are written as-is;
 * hard links become copies (not allowed in app storage); device nodes and fifos are skipped; xattrs are dropped.
 * Nothing is written outside [dest]: `..` components and writes through a symlink that leaves the tree abort.
 * The app always keeps rwx on what it wrote so the rootfs can be updated and deleted later.
 */
object TarExtractor {
    class UnsafeEntry(name: String, why: String) : IOException("archive entry $why: $name")

    fun extractTarZst(archive: File, dest: File, onProgress: (entries: Int, bytes: Long) -> Unit = { _, _ -> }): Int =
        archive.inputStream().buffered(1 shl 20).use { extractTar(ZstdInputStream(it), dest, onProgress) }

    fun extractTar(input: InputStream, dest: File, onProgress: (entries: Int, bytes: Long) -> Unit = { _, _ -> }): Int {
        dest.mkdirs()
        val root = dest.canonicalFile
        val tar = TarArchiveInputStream(input)
        val dirModes = ArrayList<Pair<File, Int>>()
        val laterLinks = ArrayList<Pair<File, File>>()
        val safeParents = HashSet<String>()
        var count = 0; var bytes = 0L

        fun place(name: String): File? {
            val parts = name.split('/').filter { it.isNotEmpty() && it != "." }
            if (parts.any { it == ".." }) throw UnsafeEntry(name, "points outside the destination")
            if (parts.isEmpty()) return null
            val target = File(root, parts.joinToString("/"))
            val parent = target.parentFile!!
            if (safeParents.add(parent.path)) {
                parent.mkdirs()
                val real = parent.canonicalPath
                if (real != root.path && !real.startsWith(root.path + File.separator)) throw UnsafeEntry(name, "would be written through a link that leaves the destination")
            }
            return target
        }

        while (true) {
            val e: TarArchiveEntry = tar.nextEntry ?: break
            val target = place(e.name) ?: continue
            val path = target.toPath()
            val existsNow = Files.exists(path, LinkOption.NOFOLLOW_LINKS)
            val isDirNow = Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)
            if (existsNow && !(e.isDirectory && isDirNow)) { if (isDirNow) deleteTree(target) else Files.delete(path) }
            when {
                e.isDirectory -> { target.mkdirs(); dirModes += target to e.mode }
                e.isSymbolicLink -> {
                    Files.createSymbolicLink(path, Paths.get(e.linkName))
                    // A link may have taken the place of a directory that was already checked; every parent has to
                    // be resolved again before anything else is written below it.
                    safeParents.clear()
                }
                e.isLink -> {
                    val source = place(e.linkName) ?: throw UnsafeEntry(e.name, "is a hard link to an entry that was left out")
                    if (source.isFile) copy(source, target) else laterLinks += source to target
                }
                e.isFile -> {
                    target.outputStream().buffered(1 shl 16).use { out -> tar.copyTo(out, 1 shl 16) }
                    setMode(target, e.mode or 0b110_000_000)
                    bytes += e.size
                }
                else -> continue // char/block devices, fifos
            }
            count++
            if (count % 500 == 0) onProgress(count, bytes)
        }
        for ((source, target) in laterLinks) {
            if (!source.isFile) throw IOException("hard link target missing: ${source.path}")
            copy(source, target)
        }
        for ((dir, mode) in dirModes.asReversed()) setMode(dir, mode or 0b111_000_000)
        onProgress(count, bytes)
        return count
    }

    fun deleteTree(dir: File) {
        val path = dir.toPath()
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
        if (!Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) { Files.delete(path); return }
        runCatching { setMode(dir, 0b111_000_000) }
        dir.list()?.forEach { deleteTree(File(dir, it)) }
        Files.delete(path)
    }

    private fun copy(source: File, target: File) {
        source.inputStream().use { i -> target.outputStream().use { i.copyTo(it, 1 shl 16) } }
        setMode(target, if (source.canExecute()) 0b111_101_101 else 0b110_100_100)
    }

    private fun setMode(file: File, mode: Int) {
        val all = PosixFilePermission.values()
        val perms = all.filterIndexed { i, _ -> mode and (1 shl (8 - i)) != 0 }.toSet()
        runCatching { Files.setPosixFilePermissions(file.toPath(), perms) }
    }
}
