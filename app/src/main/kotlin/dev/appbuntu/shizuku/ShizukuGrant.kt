package dev.appbuntu.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.appbuntu.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import rikka.shizuku.Shizuku
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Shizuku availability for the capability screen. Shizuku 11+ only; older versions used a runtime permission. */
class ShizukuStatus internal constructor(running: Boolean, granted: Boolean, tooOld: Boolean) {
    var running by mutableStateOf(running)
        internal set
    var granted by mutableStateOf(granted)
        internal set
    var tooOld by mutableStateOf(tooOld)
        internal set

    /** Re-reads the binder state; cheap. Call when the screen comes back (the user may have authorised us in Shizuku). */
    fun refresh() {
        running = ShizukuGrant.isRunning()
        tooOld = running && Shizuku.isPreV11()
        granted = running && !tooOld && ShizukuGrant.isGranted()
    }

    fun requestPermission() {
        if (running && !tooOld && !granted) runCatching { Shizuku.requestPermission(REQUEST_CODE) }
    }

    companion object { const val REQUEST_CODE = 0x5a5 }
}

@Composable
fun rememberShizukuStatus(): ShizukuStatus {
    val status = remember { ShizukuStatus(false, false, false).also { it.refresh() } }
    DisposableEffect(status) {
        val received = Shizuku.OnBinderReceivedListener { status.refresh() }
        val dead = Shizuku.OnBinderDeadListener { status.refresh() }
        val perm = Shizuku.OnRequestPermissionResultListener { code, result ->
            if (code == ShizukuStatus.REQUEST_CODE) status.granted = result == PackageManager.PERMISSION_GRANTED
        }
        Shizuku.addBinderReceivedListenerSticky(received)
        Shizuku.addBinderDeadListener(dead)
        Shizuku.addRequestPermissionResultListener(perm)
        onDispose {
            Shizuku.removeBinderReceivedListener(received)
            Shizuku.removeBinderDeadListener(dead)
            Shizuku.removeRequestPermissionResultListener(perm)
        }
    }
    return status
}

object ShizukuGrant {
    fun isRunning(): Boolean = runCatching { Shizuku.pingBinder() }.getOrDefault(false)

    fun isGranted(): Boolean = runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    /** Runs the pm grant / settings put commands as the shell uid. Returns the transcript; first line "OK" or "FAILED". */
    suspend fun grantAvf(context: Context): String = withService(context) { svc -> svc.grantAvf(context.packageName) }

    /** `am force-stop` on ourselves: the hidden-API exemption is read at process start. The app dies; the user reopens it. */
    suspend fun forceStopSelf(context: Context) {
        withService(context) { svc -> svc.forceStop(context.packageName) }
    }

    private fun args(context: Context) = Shizuku.UserServiceArgs(ComponentName(context.packageName, AvfGrantUserService::class.java.name))
        .daemon(false)
        .processNameSuffix("avfgrant")
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private suspend fun <T> withService(context: Context, block: (IAvfGrantService) -> T): T {
        if (!isRunning()) throw IllegalStateException("Shizuku is not running")
        if (!isGranted()) throw IllegalStateException("Shizuku permission not granted")
        val args = args(context.applicationContext)
        var conn: ServiceConnection? = null
        try {
            val binder = withTimeout(20_000) {
                suspendCancellableCoroutine<IBinder> { cont ->
                    val c = object : ServiceConnection {
                        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
                            if (!cont.isActive) return
                            if (service == null || !service.pingBinder()) cont.resumeWithException(IllegalStateException("Shizuku user service binder is dead"))
                            else cont.resume(service)
                        }
                        override fun onServiceDisconnected(name: ComponentName?) {
                            if (cont.isActive) cont.resumeWithException(IllegalStateException("Shizuku user service disconnected"))
                        }
                    }
                    conn = c
                    Shizuku.bindUserService(args, c)
                }
            }
            return withContext(Dispatchers.IO) { block(IAvfGrantService.Stub.asInterface(binder)) }
        } finally {
            conn?.let { runCatching { Shizuku.unbindUserService(args, it, true) } }
        }
    }
}
