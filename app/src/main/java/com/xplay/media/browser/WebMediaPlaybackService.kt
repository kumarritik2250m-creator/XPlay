package com.xplay.media.browser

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
import android.webkit.WebView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.xplay.media.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import java.lang.ref.WeakReference

/**
 * Coordinates the active in-app WebView with [WebMediaPlaybackService]
 * so notification Play/Pause/Close controls act on the live YouTube <video>.
 */
object WebMediaBridge {
    @Volatile
    private var webViewRef: WeakReference<WebView>? = null

    @Volatile
    private var onCloseCallback: (() -> Unit)? = null

    @Volatile
    var isBrowserActive: Boolean = false
        private set

    @Volatile
    var isYouTubeActive: Boolean = false
        private set

    @Volatile
    var isAppInBackground: Boolean = false

    val isPlaying = MutableStateFlow(false)
    val currentTitle = MutableStateFlow("YouTube")

    fun attach(webView: WebView, isYouTube: Boolean, onClose: () -> Unit) {
        webViewRef = WeakReference(webView)
        onCloseCallback = onClose
        isBrowserActive = true
        isYouTubeActive = isYouTube
    }

    fun updateYouTubeFlag(isYouTube: Boolean) {
        isYouTubeActive = isYouTube
    }

    fun detach(webView: WebView) {
        if (webViewRef?.get() === webView) {
            webViewRef = null
            onCloseCallback = null
            isBrowserActive = false
            isYouTubeActive = false
            isPlaying.value = false
            currentTitle.value = "YouTube"
        }
    }

    fun onPlaybackEvent(context: Context, playing: Boolean, title: String?) {
        isPlaying.value = playing
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle != null) {
            currentTitle.value = cleanTitle
        }
        if (!isBrowserActive || !isYouTubeActive) return
        if (playing) {
            WebMediaPlaybackService.startOrUpdate(
                context = context,
                title = currentTitle.value,
                isPlaying = true,
            )
        } else if (isAppInBackground) {
            WebMediaPlaybackService.startOrUpdate(
                context = context,
                title = currentTitle.value,
                isPlaying = false,
            )
        } else {
            WebMediaPlaybackService.stop(context)
        }
    }

    fun togglePlayPause(context: Context) {
        val nextPlaying = !isPlaying.value
        val wv = webViewRef?.get() ?: return
        wv.post {
            val js = if (nextPlaying) {
                "(function(){var v=document.querySelector('video');if(v){v.play().catch(function(){});}})();"
            } else {
                "(function(){var v=document.querySelector('video');if(v){v.pause();}})();"
            }
            wv.evaluateJavascript(js, null)
        }
        isPlaying.value = nextPlaying
        WebMediaPlaybackService.startOrUpdate(
            context = context,
            title = currentTitle.value,
            isPlaying = nextPlaying,
        )
    }

    fun requestClose(context: Context) {
        val wv = webViewRef?.get()
        wv?.post {
            wv.evaluateJavascript(
                "(function(){var v=document.querySelector('video');if(v){v.pause();}})();",
                null,
            )
        }
        isPlaying.value = false
        WebMediaPlaybackService.stop(context)
        onCloseCallback?.invoke()
    }
}

/**
 * Lightweight foreground mediaPlayback service keeping in-app YouTube audio alive
 * when the app is minimized or the screen turns off, with Play/Pause + Close controls.
 */
class WebMediaPlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                WebMediaBridge.togglePlayPause(this)
                return START_NOT_STICKY
            }
            ACTION_CLOSE -> {
                releaseWakeLock()
                WebMediaBridge.requestClose(this)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                releaseWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: WebMediaBridge.currentTitle.value
        val playing = intent?.getBooleanExtra(EXTRA_IS_PLAYING, WebMediaBridge.isPlaying.value)
            ?: WebMediaBridge.isPlaying.value

        if (playing) {
            acquireWakeLock()
        } else {
            releaseWakeLock()
        }

        val notification = buildNotification(title, playing)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (_: Throwable) {
            runCatching {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.notify(NOTIFICATION_ID, notification)
            }
        }
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireWakeLock() {
        if (wakeLock?.isHeld == true) return
        runCatching {
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
            wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "XPlay:WebMediaPlayback").apply {
                setReferenceCounted(false)
                // Safety cap: 2 hours
                acquire(2 * 60 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        }
        wakeLock = null
    }

    private fun buildNotification(title: String, isPlaying: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WebMediaPlaybackService::class.java).apply {
                action = ACTION_TOGGLE_PLAY_PAUSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val closeIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, WebMediaPlaybackService::class.java).apply {
                action = ACTION_CLOSE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (isPlaying) "Pause" else "Play"
        val statusText = if (isPlaying) "Playing in background" else "Paused"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(statusText)
            .setContentIntent(openIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(toggleIcon, toggleLabel, toggleIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Close", closeIntent)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Background Web Playback",
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = "Controls for background YouTube audio playback in XPlay's browser."
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    companion object {
        private const val CHANNEL_ID = "xplay_web_playback"
        private const val NOTIFICATION_ID = 4501

        const val ACTION_START_UPDATE = "com.xplay.media.WEB_MEDIA_START_UPDATE"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.xplay.media.WEB_MEDIA_TOGGLE"
        const val ACTION_CLOSE = "com.xplay.media.WEB_MEDIA_CLOSE"
        const val ACTION_STOP = "com.xplay.media.WEB_MEDIA_STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_IS_PLAYING = "extra_is_playing"

        fun startOrUpdate(context: Context, title: String, isPlaying: Boolean) {
            val intent = Intent(context, WebMediaPlaybackService::class.java).apply {
                action = ACTION_START_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_IS_PLAYING, isPlaying)
            }
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WebMediaPlaybackService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching {
                context.startService(intent)
            }
        }

        fun onHostPaused(context: Context) {
            WebMediaBridge.isAppInBackground = true
            if (WebMediaBridge.isBrowserActive && WebMediaBridge.isYouTubeActive && WebMediaBridge.isPlaying.value) {
                startOrUpdate(
                    context = context,
                    title = WebMediaBridge.currentTitle.value,
                    isPlaying = true,
                )
            }
        }

        fun onHostResumed() {
            WebMediaBridge.isAppInBackground = false
        }
    }
}
