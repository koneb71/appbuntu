package dev.appbuntu.assets

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files

class TarExtractorTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun tar(build: TarArchiveOutputStream.() -> Unit): ByteArray {
        val bos = ByteArrayOutputStream()
        TarArchiveOutputStream(bos).apply { setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX); build(); finish() }
        return bos.toByteArray()
    }
    private fun TarArchiveOutputStream.file(name: String, content: String, mode: Int = 0b110_100_100) {
        val e = TarArchiveEntry(name); e.size = content.length.toLong(); e.mode = mode
        putArchiveEntry(e); write(content.toByteArray()); closeArchiveEntry()
    }
    private fun TarArchiveOutputStream.dir(name: String) { putArchiveEntry(TarArchiveEntry("$name/")); closeArchiveEntry() }
    private fun TarArchiveOutputStream.symlink(name: String, target: String) {
        val e = TarArchiveEntry(name, TarArchiveEntry.LF_SYMLINK); e.linkName = target; putArchiveEntry(e); closeArchiveEntry()
    }
    private fun TarArchiveOutputStream.hardlink(name: String, target: String) {
        val e = TarArchiveEntry(name, TarArchiveEntry.LF_LINK); e.linkName = target; putArchiveEntry(e); closeArchiveEntry()
    }

    @Test fun extractsFilesDirsSymlinksAndCopiesHardlinks() {
        val data = tar {
            dir("./bin"); file("./bin/sh", "#!/bin/sh\n", 0b111_101_101); symlink("./bin/bash", "sh"); hardlink("./bin/dash", "./bin/sh")
            dir("./etc"); file("./etc/hostname", "ubuntu\n")
        }
        val dest = tmp.newFolder("rootfs")
        val n = TarExtractor.extractTar(ByteArrayInputStream(data), dest)
        assertEquals(6, n)
        assertEquals("ubuntu\n", dest.resolve("etc/hostname").readText())
        assertTrue(dest.resolve("bin/sh").canExecute())
        assertTrue(Files.isSymbolicLink(dest.resolve("bin/bash").toPath()))
        assertEquals("#!/bin/sh\n", dest.resolve("bin/dash").readText())
    }

    @Test fun rejectsPathTraversal() {
        val data = tar { file("../evil", "x") }
        assertThrows(TarExtractor.UnsafeEntry::class.java) { TarExtractor.extractTar(ByteArrayInputStream(data), tmp.newFolder("r")) }
    }

    @Test fun rejectsWriteThroughEscapingSymlink() {
        val outside = tmp.newFolder("outside")
        val data = tar { symlink("./link", outside.absolutePath); file("./link/pwned", "x") }
        assertThrows(TarExtractor.UnsafeEntry::class.java) { TarExtractor.extractTar(ByteArrayInputStream(data), tmp.newFolder("r2")) }
        assertEquals(false, outside.resolve("pwned").exists())
    }

    @Test fun rejectsWriteThroughSymlinkThatReplacedACheckedDirectory() {
        val outside = tmp.newFolder("outside2")
        // "d" is a real directory when its first child is written, then the archive swaps it for a link.
        val data = tar { dir("./d"); file("./d/ok", "x"); symlink("./d", outside.absolutePath); file("./d/pwned", "x") }
        assertThrows(TarExtractor.UnsafeEntry::class.java) { TarExtractor.extractTar(ByteArrayInputStream(data), tmp.newFolder("r3")) }
        assertEquals(false, outside.resolve("pwned").exists())
    }
}
