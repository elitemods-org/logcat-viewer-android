package com.logcatviewer.mobile.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.logcatviewer.mobile.MainActivity
import com.logcatviewer.mobile.R
import com.logcatviewer.mobile.data.AppPrefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Keeps the logcat process and the optional recording alive when the app is
 * in the background. The notification is the user-visible "Stream" switch.
 */
class LogcatService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var updater: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            LogSession.stop(userInitiated = true)
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val restore = intent == null
        val wasLive = AppPrefs(this).wasLive
        startInForeground(buildNotification(LogSession.stats(), starting = true))
        if (restore && !wasLive) {
            stopSelf()
            return START_NOT_STICKY
        }

        acquireWakeLock()
        LogSession.start(applicationContext)
        startUpdater()
        return START_STICKY
    }

    override fun onDestroy() {
        updater?.cancel()
        updater = null
        releaseWakeLock()
        LogSession.stop(userInitiated = false)
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startUpdater() {
        updater?.cancel()
        updater = scope.launch {
            while (isActive) {
                val stats = LogSession.stats()
                if (stats.state == LogSession.State.IDLE) {
                    stopSelf()
                    return@launch
                }
                val notification = buildNotification(stats, starting = false)
                try {
                    NotificationManagerCompat.from(this@LogcatService)
                        .notify(NOTIFICATION_ID, notification)
                } catch (_: SecurityException) {
                    // Notification permission was denied; the service still runs.
                }
                delay(1_000)
            }
        }
    }

    private fun startInForeground(notification: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            // If Android refuses the foreground start, stop instead of running
            // invisibly in the background.
            stopSelf()
        }
    }

    private fun buildNotification(
        stats: LogSession.Stats,
        starting: Boolean,
    ): Notification {
        val stateLabel = when {
            starting -> "Starting…"
            stats.state == LogSession.State.LIVE -> "Live"
            stats.state == LogSession.State.PAUSED -> "Paused"
            stats.state == LogSession.State.RECONNECTING -> "Reconnecting…"
            stats.state == LogSession.State.ERROR -> "Error"
            stats.state == LogSession.State.STARTING -> "Starting…"
            else -> "Idle"
        }
        val recording = if (stats.recording) " · REC ${stats.recordLines} lines" else ""
        val text = "$stateLabel · ${stats.total} lines · ${stats.rate}/s · " +
            stats.backend.shortLabel + recording

        val openIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopPending = PendingIntent.getService(
            this,
            1,
            Intent(this, LogcatService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_logcat)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openPending)
            .addAction(0, getString(R.string.notification_stop), stopPending)
            .build()
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    @Suppress("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock != null) return
        val power = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "LogCatViewer:stream").apply {
            setReferenceCounted(false)
            acquire()
        }
    }

    private fun releaseWakeLock() {
        wakeLock?.let { runCatching { if (it.isHeld) it.release() } }
        wakeLock = null
    }

    companion object {
        const val ACTION_START = "com.logcatviewer.mobile.action.START_STREAM"
        const val ACTION_STOP = "com.logcatviewer.mobile.action.STOP_STREAM"
        private const val CHANNEL_ID = "logcat_stream"
        private const val NOTIFICATION_ID = 1001

        fun start(context: Context) {
            try {
                val intent = Intent(context, LogcatService::class.java).setAction(ACTION_START)
                ContextCompat.startForegroundService(context, intent)
            } catch (_: Exception) {
                // The activity will show the error through LogSession state.
            }
        }

        fun stop(context: Context) {
            try {
                context.startService(
                    Intent(context, LogcatService::class.java).setAction(ACTION_STOP),
                )
            } catch (_: Exception) {
                LogSession.stop(userInitiated = true)
            }
        }
    }
}
