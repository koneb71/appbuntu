package dev.appbuntu.service

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.annotation.SuppressLint
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.appbuntu.App
import dev.appbuntu.MainActivity
import dev.appbuntu.R
import dev.appbuntu.runtime.BackendStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Keeps the process in the foreground while the VM / container runs. All logic is in RuntimeController;
 * this only shows the notification, holds a wake lock and stops itself when the runtime stops.
 */
class RuntimeService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var wakeLock: PowerManager.WakeLock? = null
    private var watch: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = App.instance.controller
        when (intent?.action) {
            ACTION_STOP -> {
                controller.stop(graceful = true)
                // Started only to deliver this (nothing is being watched): do not linger as a started service.
                if (watch == null) stopSelf(startId)
                return START_NOT_STICKY
            }
            else -> {
                // The three-argument framework call only exists from API 29; ServiceCompat picks the right one.
                val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification("Starting…"), type)
                acquireWakeLock()
                if (watch == null) watch = scope.launch {
                    var first = true
                    controller.state.map { it.status }.distinctUntilChanged().collect { status ->
                        if (first) {
                            // The value from before this start (Stopped, or the last run's Failed) is not a verdict
                            // on the run being started; RuntimeController always moves the status when it starts.
                            first = false
                            if (status.isActive) updateNotification(status)
                            return@collect
                        }
                        updateNotification(status)
                        if (!status.isActive) finish()
                    }
                }
                if (intent?.action == ACTION_START) controller.start()
            }
        }
        return START_NOT_STICKY
    }

    private fun finish() {
        // Give the UI a moment to read the final status before the service goes away.
        scope.launch {
            kotlinx.coroutines.delay(1500)
            if (App.instance.controller.state.value.status.let { it is BackendStatus.Stopped || it is BackendStatus.Failed }) {
                stopForeground(STOP_FOREGROUND_REMOVE); stopSelf()
            }
        }
    }

    // No timeout on purpose: the lock belongs to a user-visible foreground service and is released in onDestroy.
    @SuppressLint("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val pm = getSystemService(PowerManager::class.java)
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "appbuntu:runtime").apply { setReferenceCounted(false); acquire() }
    }

    private fun updateNotification(status: BackendStatus) {
        val text = when (status) {
            is BackendStatus.Preparing -> "Preparing: ${status.step}"
            is BackendStatus.Booting -> "Booting Ubuntu…"
            is BackendStatus.Running -> if (status.desktop != null) "Ubuntu running (terminal + desktop)" else "Ubuntu running"
            BackendStatus.Stopping -> "Stopping…"
            BackendStatus.Stopped -> "Stopped"
            is BackendStatus.Failed -> "Failed: ${status.reason}"
        }
        getSystemService(android.app.NotificationManager::class.java).notify(NOTIFICATION_ID, notification(text))
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val stop = PendingIntent.getService(this, 1, Intent(this, RuntimeService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Builder(this, App.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("appbuntu")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, "Stop", stop)
            .build()
    }

    override fun onDestroy() {
        watch?.cancel(); scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 1
        const val ACTION_START = "dev.appbuntu.START"
        const val ACTION_STOP = "dev.appbuntu.STOP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, RuntimeService::class.java).setAction(ACTION_START))
        }
        fun stop(context: Context) {
            context.startService(Intent(context, RuntimeService::class.java).setAction(ACTION_STOP))
        }
    }
}
