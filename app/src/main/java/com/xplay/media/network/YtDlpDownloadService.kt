package com.xplay.media.network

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
import androidx.core.app.NotificationCompat
import com.xplay.media.MainActivity
import com.xplay.media.XPlayApp

/**
 * Foreground dataSync service keeping active yt-dlp downloads alive in the background
 * with live progress, ETA, and one-tap cancel notification controls.
 */
class YtDlpDownloadService : Service() {

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                val downloadId = intent.getStringExtra(EXTRA_DOWNLOAD_ID)
                if (!downloadId.isNullOrBlank()) {
                    (application as? XPlayApp)?.ytDlpDownloadManager?.cancelDownload(downloadId)
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "Downloading media" }
        val statusText = intent?.getStringExtra(EXTRA_STATUS).orEmpty().ifBlank { "Starting…" }
        val progress = intent?.getIntExtra(EXTRA_PROGRESS, -1) ?: -1
        val downloadId = intent?.getStringExtra(EXTRA_DOWNLOAD_ID)

        val notification = buildNotification(title, statusText, progress, downloadId)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            // Best-effort notification if foreground launch is restricted on Android 14+
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, notification)
            }
        }
        return START_NOT_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun buildNotification(
        title: String,
        statusText: String,
        progress: Int,
        downloadId: String?,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, progress.coerceIn(0, 100), progress < 0)

        if (!downloadId.isNullOrBlank()) {
            val cancelIntent = PendingIntent.getService(
                this,
                downloadId.hashCode(),
                Intent(this, YtDlpDownloadService::class.java).apply {
                    action = ACTION_CANCEL
                    putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(android.R.drawable.ic_menu_close_clear_cancel, "Cancel", cancelIntent)
        }
        return builder.build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "XPlay Downloads",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Progress notifications for yt-dlp video and audio downloads."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "xplay_ytdlp_downloads"
        private const val NOTIFICATION_ID = 4401

        const val ACTION_UPDATE = "com.xplay.media.YTDLP_UPDATE"
        const val ACTION_CANCEL = "com.xplay.media.YTDLP_CANCEL"
        const val ACTION_STOP = "com.xplay.media.YTDLP_STOP"

        const val EXTRA_DOWNLOAD_ID = "download_id"
        const val EXTRA_TITLE = "title"
        const val EXTRA_STATUS = "status"
        const val EXTRA_PROGRESS = "progress"

        fun updateNotification(
            context: Context,
            downloadId: String,
            title: String,
            statusText: String,
            progress: Int,
        ) {
            val intent = Intent(context, YtDlpDownloadService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_STATUS, statusText)
                putExtra(EXTRA_PROGRESS, progress)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Throwable) {
                // Never stall or crash the download coroutine if FGS start is blocked by OS
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, YtDlpDownloadService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.stopService(intent) }
        }
    }
}
