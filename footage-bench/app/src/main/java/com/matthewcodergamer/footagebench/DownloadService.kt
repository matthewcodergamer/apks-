package com.matthewcodergamer.footagebench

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
import androidx.core.content.ContextCompat

/**
 * Keeps the process alive while a long download or edit is running. Without a
 * foreground service Android may freeze or kill the app when the screen turns
 * off, which is what made long jobs unreliable on a 4 GB phone.
 *
 * The media work still lives in Engine; this service exists to hold the
 * process, show progress and keep the CPU awake.
 */
class DownloadService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                running = false
                Engine.cancelDownload()
                Engine.cancelFfmpeg()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                running = false
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                running = true
                val text = intent?.getStringExtra(EXTRA_TEXT) ?: "Preparing download…"
                val percent = intent?.getIntExtra(EXTRA_PERCENT, 0) ?: 0
                startInForeground(text, percent)
                acquireWakeLock()
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * Android 15 caps dataSync foreground services at six hours. Stop cleanly
     * instead of letting the system kill the process: the partial download is
     * kept and the next tap resumes it.
     */
    override fun onTimeout(startId: Int) {
        runCatching { Engine.cancelDownload(keepPartial = true) }
        stopSelf()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        runCatching { Engine.cancelDownload(keepPartial = true) }
        stopSelf()
    }

    override fun onDestroy() {
        running = false
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startInForeground(text: String, percent: Int) {
        val notification = buildNotification(text, percent)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(text: String, percent: Int): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val cancel = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Footage Bench")
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setProgress(100, percent.coerceIn(0, 100), percent <= 0)
            .addAction(0, "Cancel", cancel)
        builder.setStyle(NotificationCompat.BigTextStyle().bigText(text))
        return builder.build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Downloads",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Progress for long downloads"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    @Suppress("WakelockTimeout")
    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        val power = getSystemService(PowerManager::class.java) ?: return
        wakeLock = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FootageBench:download").apply {
            setReferenceCounted(false)
            acquire(6L * 60L * 60L * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching { if (wakeLock?.isHeld == true) wakeLock?.release() }
        wakeLock = null
    }

    companion object {
        private const val CHANNEL_ID = "footage_bench_downloads"
        private const val NOTIFICATION_ID = 41
        private const val ACTION_START = "com.matthewcodergamer.footagebench.START"
        private const val ACTION_UPDATE = "com.matthewcodergamer.footagebench.UPDATE"
        private const val ACTION_STOP = "com.matthewcodergamer.footagebench.STOP"
        private const val ACTION_CANCEL = "com.matthewcodergamer.footagebench.CANCEL"
        private const val EXTRA_TEXT = "text"
        private const val EXTRA_PERCENT = "percent"

        @Volatile
        private var running = false

        fun start(context: Context, text: String = "Preparing download…") {
            running = true
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, DownloadService::class.java)
                        .setAction(ACTION_START)
                        .putExtra(EXTRA_TEXT, text),
                )
            }.onFailure { running = false }
        }

        fun update(context: Context, progress: Float, text: String) {
            // A late progress callback must never restart a finished service.
            if (!running) return
            runCatching {
                context.startService(
                    Intent(context, DownloadService::class.java)
                        .setAction(ACTION_UPDATE)
                        .putExtra(EXTRA_TEXT, text)
                        .putExtra(EXTRA_PERCENT, (progress * 100f).toInt()),
                )
            }
        }

        fun stop(context: Context) {
            running = false
            runCatching {
                context.stopService(Intent(context, DownloadService::class.java))
            }
        }
    }
}
