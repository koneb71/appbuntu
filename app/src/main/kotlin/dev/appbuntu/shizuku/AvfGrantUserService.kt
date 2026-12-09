package dev.appbuntu.shizuku

import dev.appbuntu.backend.avf.AvfProbe
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Runs inside a process that Shizuku spawns from this APK with the shell (or root) uid, so the same commands a
 * developer would type after `adb shell` work here. Nothing in this class may touch the app's own singletons.
 *
 * Shizuku instantiates it with the public no-arg constructor and calls [destroy] before killing the process.
 */
class AvfGrantUserService : IAvfGrantService.Stub() {

    override fun destroy() {
        exitProcess(0)
    }

    override fun grantAvf(packageName: String): String = runAll(ShizukuGrantCommands.grant(packageName))

    override fun forceStop(packageName: String) {
        runAll(listOf(ShizukuGrantCommands.forceStop(packageName)))
    }

    private fun runAll(commands: List<List<String>>): String {
        val out = StringBuilder()
        var failed = false
        for (cmd in commands) {
            val (code, text) = exec(cmd)
            out.append("$ ").append(cmd.joinToString(" ")).append('\n')
            if (text.isNotBlank()) out.append(text.trimEnd()).append('\n')
            if (code != 0) { failed = true; out.append("exit $code\n") }
        }
        return (if (failed) "FAILED\n" else "OK\n") + out
    }

    private fun exec(cmd: List<String>): Pair<Int, String> = try {
        val p = ProcessBuilder(cmd).redirectErrorStream(true).directory(File("/")).start()
        val text = p.inputStream.bufferedReader().readText()
        if (!p.waitFor(60, TimeUnit.SECONDS)) { p.destroyForcibly(); -1 to "$text\ntimed out" } else p.exitValue() to text
    } catch (e: Exception) {
        -1 to e.toString()
    }
}

/** The argv form of the adb commands AvfProbe shows; a unit test keeps the two in step. */
object ShizukuGrantCommands {
    fun grant(packageName: String): List<List<String>> = listOf(
        listOf("pm", "grant", packageName, AvfProbe.PERM_MANAGE),
        listOf("pm", "grant", packageName, AvfProbe.PERM_CUSTOM),
        listOf("settings", "put", "global", "hidden_api_blacklist_exemptions", AvfProbe.HIDDEN_API_EXEMPTION),
    )

    fun forceStop(packageName: String): List<String> = listOf("am", "force-stop", packageName)
}
