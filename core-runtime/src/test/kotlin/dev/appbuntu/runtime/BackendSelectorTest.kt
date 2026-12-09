package dev.appbuntu.runtime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackendSelectorTest {
    private fun cap(ok: Boolean) = Capability(listOf(Requirement("r", ok)), if (ok) "ok" else "no")

    @Test fun prefersAvfWhenBothAvailable() {
        val caps = mapOf(BackendId.AVF to cap(true), BackendId.PROOT to cap(true))
        assertEquals(BackendId.AVF, BackendSelector.select(caps, null))
    }

    @Test fun fallsBackToProot() {
        val caps = mapOf(BackendId.AVF to cap(false), BackendId.PROOT to cap(true))
        assertEquals(BackendId.PROOT, BackendSelector.select(caps, null))
    }

    @Test fun overrideWinsOnlyWhenAvailable() {
        val caps = mapOf(BackendId.AVF to cap(true), BackendId.PROOT to cap(true))
        assertEquals(BackendId.PROOT, BackendSelector.select(caps, BackendId.PROOT))
        val noProot = mapOf(BackendId.AVF to cap(true), BackendId.PROOT to cap(false))
        assertEquals(BackendId.AVF, BackendSelector.select(noProot, BackendId.PROOT))
    }

    @Test fun informationalRequirementsDoNotBlock() {
        val c = Capability(listOf(Requirement("info", false, blocking = false), Requirement("hard", true)), "x")
        assertEquals(true, c.available)
    }

    @Test fun nothingAvailable() {
        assertNull(BackendSelector.select(mapOf(BackendId.AVF to cap(false), BackendId.PROOT to cap(false)), null))
    }
}
