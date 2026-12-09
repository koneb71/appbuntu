package dev.appbuntu.shizuku

import dev.appbuntu.backend.avf.AvfProbe
import org.junit.Assert.assertEquals
import org.junit.Test

/** The Shizuku service must run exactly what the capability screen tells the user to type after `adb shell`. */
class ShizukuGrantCommandsTest {
    private fun adbToArgv(cmd: String): List<String> =
        cmd.removePrefix("adb shell ").split(' ').map { it.trim('\'') }

    @Test fun grantMatchesAdbCommands() {
        val expected = (AvfProbe.grantCommands + AvfProbe.hiddenApiCommands.first()).map(::adbToArgv)
        assertEquals(expected, ShizukuGrantCommands.grant(AvfProbe.PKG))
    }

    @Test fun forceStopMatchesAdbCommand() {
        assertEquals(adbToArgv(AvfProbe.hiddenApiCommands.last()), ShizukuGrantCommands.forceStop(AvfProbe.PKG))
    }
}
