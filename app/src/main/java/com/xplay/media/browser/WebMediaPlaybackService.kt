package com.xplay.media.browser

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.webkit.WebView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.media.app.NotificationCompat.MediaStyle
import com.xplay.media.MainActivity
import kotlinx.coroutines.flow.MutableStateFlow
import java.lang.ref.WeakReference

/**
 * Coordinates the active in-app WebView with [WebMediaPlaybackService]
 * so MediaSessionCompat / Notification / PiP controls drive the live YouTube <video>.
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

    @Volatile
    var isInPipMode: Boolean = false

    @Volatile
    var isEnteringPip: Boolean = false

    @Volatile
    var debugLogSink: ((String) -> Unit)? = null

    fun logDiag(msg: String) {
        debugLogSink?.invoke(msg)
    }

    @Volatile
    var isAudioOnlyBackground: Boolean = false
        set(value) {
            field = value
            isAudioOnlyBackgroundFlow.value = value
        }

    @Volatile
    var wasPlayingBeforePip: Boolean = false

    @Volatile
    var userPaused: Boolean = false

    @Volatile
    var pausedByExternalAudio: Boolean = false

    @Volatile
    var shouldResumeAfterCall: Boolean = false

    @Volatile
    private var lastServicePlaying: Boolean? = null

    @Volatile
    private var lastServiceTitle: String = ""

    @Volatile
    private var lastServiceDurationMs: Long = -1L

    @Volatile
    private var lastServicePushAtMs: Long = 0L

    val isBrowserActiveFlow = MutableStateFlow(false)
    val isYouTubeActiveFlow = MutableStateFlow(false)
    val isAudioOnlyBackgroundFlow = MutableStateFlow(false)
    val isPlaying = MutableStateFlow(false)
    val currentTitle = MutableStateFlow("YouTube")
    val currentChannel = MutableStateFlow("YouTube")
    val durationMs = MutableStateFlow(0L)
    val positionMs = MutableStateFlow(0L)

    fun shouldKeepWebAlive(): Boolean = isEnteringPip || isInPipMode || isAudioOnlyBackground

    fun canEnterPip(): Boolean =
        com.xplay.media.config.RemoteConfigManager.activeConfig.browser.enableWebPip &&
            isBrowserActive &&
            isYouTubeActive &&
            !isAudioOnlyBackground &&
            isPlaying.value

    /**
     * Immediately injects or removes `#xplay-pip-style` on the main thread
     * (never waits for Compose recomposition) so PiP snaps cleanly to solid black full-bleed video.
     */
    fun applyPipStyleNow(enter: Boolean, shouldResume: Boolean) {
        val wv = webViewRef?.get() ?: return
        if (!isYouTubeActive) return
        val customPipCss = com.xplay.media.config.RemoteConfigManager.activeConfig.browser.youtubePipCss.trim()
        val quotedCss = org.json.JSONObject.quote(customPipCss)
        val enteringFlag = isEnteringPip
        val js = "(function(){" +
            "window.__xplayEnteringPip=$enteringFlag;" +
            "if($enter && $quotedCss){window.__xplayCustomPipCss=$quotedCss;}" +
            "else if(!$enter){window.__xplayCustomPipCss='';}" +
            "if(window.__xplaySetPip){window.__xplaySetPip($enter, $shouldResume);}" +
            "})();"
        val runEval = Runnable {
            runCatching { wv.evaluateJavascript(js, null) }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            runEval.run()
        } else {
            wv.post(runEval)
        }
    }

    fun captureSourceRectHint(): android.graphics.Rect? {
        val wv = webViewRef?.get() ?: return null
        if (!wv.isAttachedToWindow || wv.width <= 0 || wv.height <= 0) return null
        return runCatching {
            val rect = android.graphics.Rect()
            if (wv.getGlobalVisibleRect(rect) && !rect.isEmpty) {
                // Estimate top 16:9 video box within WebView for smooth PiP shrink animation
                val targetHeight = (rect.width() * 9 / 16).coerceAtLeast(1).coerceAtMost(rect.height())
                android.graphics.Rect(rect.left, rect.top, rect.right, rect.top + targetHeight)
            } else {
                null
            }
        }.getOrNull()
    }

    private fun resetServiceDedupe() {
        lastServicePlaying = null
        lastServiceTitle = ""
        lastServiceDurationMs = -1L
        lastServicePushAtMs = 0L
    }

    fun attach(webView: WebView, isYouTube: Boolean, onClose: () -> Unit) {
        webViewRef = WeakReference(webView)
        onCloseCallback = onClose
        isBrowserActive = true
        isYouTubeActive = isYouTube
        isBrowserActiveFlow.value = true
        isYouTubeActiveFlow.value = isYouTube
        resetServiceDedupe()
        if (!isYouTube) {
            isPlaying.value = false
            wasPlayingBeforePip = false
            isAudioOnlyBackground = false
            userPaused = false
            pausedByExternalAudio = false
            shouldResumeAfterCall = false
        }
    }

    fun updateYouTubeFlag(isYouTube: Boolean) {
        isYouTubeActive = isYouTube
        isYouTubeActiveFlow.value = isYouTube
        if (!isYouTube) {
            isPlaying.value = false
            wasPlayingBeforePip = false
            isAudioOnlyBackground = false
            userPaused = false
            pausedByExternalAudio = false
            shouldResumeAfterCall = false
            durationMs.value = 0L
            positionMs.value = 0L
            resetServiceDedupe()
        }
    }

    fun detach(webView: WebView) {
        if (webViewRef?.get() === webView) {
            webViewRef = null
            onCloseCallback = null
            isBrowserActive = false
            isYouTubeActive = false
            isInPipMode = false
            isEnteringPip = false
            isAudioOnlyBackground = false
            wasPlayingBeforePip = false
            userPaused = false
            pausedByExternalAudio = false
            shouldResumeAfterCall = false
            isBrowserActiveFlow.value = false
            isYouTubeActiveFlow.value = false
            isPlaying.value = false
            currentTitle.value = "YouTube"
            currentChannel.value = "YouTube"
            durationMs.value = 0L
            positionMs.value = 0L
            resetServiceDedupe()
        }
    }

    fun enterAudioOnlyBackground(context: Context) {
        if (!isBrowserActive || !isYouTubeActive) return
        val shouldResume = isPlaying.value || wasPlayingBeforePip || !userPaused
        isAudioOnlyBackground = true
        isAppInBackground = true
        if (shouldResume) {
            userPaused = false
            wasPlayingBeforePip = true
        }
        evalVideoJs(
            "if(window.__xplaySetAudioOnly){window.__xplaySetAudioOnly(true, $shouldResume);}" +
                "else{window.__xplayKeepAlive=true;window.__xplayUserPaused=${!shouldResume};}",
        )
        resetServiceDedupe()
        lastServicePlaying = shouldResume
        lastServiceTitle = currentTitle.value
        lastServiceDurationMs = durationMs.value
        lastServicePushAtMs = System.currentTimeMillis()
        WebMediaPlaybackService.startOrUpdate(
            context = context,
            title = currentTitle.value,
            channel = currentChannel.value,
            durationMs = durationMs.value,
            positionMs = positionMs.value,
            isPlaying = shouldResume,
        )
    }

    fun exitAudioOnlyBackground() {
        if (!isAudioOnlyBackground) return
        isAudioOnlyBackground = false
        evalVideoJs(
            "if(window.__xplaySetAudioOnly){window.__xplaySetAudioOnly(false, false);}",
        )
    }

    fun onMetadataEvent(
        context: Context,
        playing: Boolean,
        title: String?,
        channel: String?,
        durationMsValue: Long,
        positionMsValue: Long,
    ) {
        // State updates coming FROM JS must ONLY update state/MediaSession/PiP icon — NEVER echo play()/pause() back to JS.
        isPlaying.value = playing
        val cleanTitle = title?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanTitle != null) {
            currentTitle.value = cleanTitle
        }
        val cleanChannel = channel?.trim()?.takeIf { it.isNotEmpty() }
        if (cleanChannel != null) {
            currentChannel.value = cleanChannel
        }
        if (durationMsValue >= 0L) {
            durationMs.value = durationMsValue
        }
        if (positionMsValue >= 0L) {
            positionMs.value = positionMsValue
        }

        if (!isBrowserActive || !isYouTubeActive) return
        val now = System.currentTimeMillis()
        val stateChanged = lastServicePlaying != playing ||
            lastServiceTitle != currentTitle.value ||
            lastServiceDurationMs != durationMs.value
        val shouldRefreshPosition = (isAppInBackground || shouldKeepWebAlive()) && (now - lastServicePushAtMs >= 5_000L)

        if (playing) {
            if (stateChanged || shouldRefreshPosition) {
                lastServicePlaying = true
                lastServiceTitle = currentTitle.value
                lastServiceDurationMs = durationMs.value
                lastServicePushAtMs = now
                WebMediaPlaybackService.startOrUpdate(
                    context = context,
                    title = currentTitle.value,
                    channel = currentChannel.value,
                    durationMs = durationMs.value,
                    positionMs = positionMs.value,
                    isPlaying = true,
                )
            }
        } else if (isAppInBackground || shouldKeepWebAlive()) {
            // Keep foreground service & notification alive during PiP / Audio-Only background
            if (stateChanged) {
                lastServicePlaying = false
                lastServiceTitle = currentTitle.value
                lastServiceDurationMs = durationMs.value
                lastServicePushAtMs = now
                WebMediaPlaybackService.startOrUpdate(
                    context = context,
                    title = currentTitle.value,
                    channel = currentChannel.value,
                    durationMs = durationMs.value,
                    positionMs = positionMs.value,
                    isPlaying = false,
                )
            }
        } else {
            resetServiceDedupe()
            WebMediaPlaybackService.stop(context)
        }
    }

    fun onPlaybackEvent(context: Context, playing: Boolean, title: String?) {
        onMetadataEvent(
            context = context,
            playing = playing,
            title = title,
            channel = currentChannel.value,
            durationMsValue = durationMs.value,
            positionMsValue = positionMs.value,
        )
    }

    fun play(context: Context, fromUser: Boolean = true, reason: String = "play") {
        if (fromUser) {
            userPaused = false
            pausedByExternalAudio = false
            shouldResumeAfterCall = false
        }
        logDiag("kt-play reason=$reason fromUser=$fromUser pausedByExt=$pausedByExternalAudio")
        evalVideoJs(
            "(function(){window.__xplayUserPaused=false;window.__xplayPausedByExternalAudio=false;window.__xplayMediaActive=true;if(window.__xplayResetKeepAliveBreaker){window.__xplayResetKeepAliveBreaker();}var mp=document.getElementById('movie_player');if(mp&&mp.playVideo){try{mp.playVideo();}catch(e){}}var v=document.querySelector('video');if(v){v.play().catch(function(){});}})();",
        )
        isPlaying.value = true
        pushUpdate(context, playing = true)
    }

    fun pause(context: Context, fromUser: Boolean = true, reason: String = "pause") {
        if (fromUser) {
            userPaused = true
            shouldResumeAfterCall = false
        } else if (reason == "AUDIOFOCUS_LOSS") {
            pausedByExternalAudio = true
            shouldResumeAfterCall = false
        }
        val extFlag = if (pausedByExternalAudio) "true" else "false"
        logDiag("kt-pause reason=$reason fromUser=$fromUser pausedByExt=$pausedByExternalAudio shouldResume=$shouldResumeAfterCall inPip=$isInPipMode entering=$isEnteringPip audioOnly=$isAudioOnlyBackground")
        val flag = if (fromUser) "true" else "false"
        evalVideoJs(
            "(function(){if($flag){window.__xplayUserPaused=true;window.__xplayMediaActive=false;}window.__xplayPausedByExternalAudio=$extFlag;var mp=document.getElementById('movie_player');if(mp&&mp.pauseVideo){try{mp.pauseVideo();}catch(e){}}var v=document.querySelector('video');if(v){var orig=window.__xplayOrigPause;if(orig){orig.call(v);}else{v.pause();}}})();",
        )
        isPlaying.value = false
        pushUpdate(context, playing = false)
    }

    fun togglePlayPause(context: Context, reason: String = "toggle") {
        if (isPlaying.value) pause(context, fromUser = true, reason = reason) else play(context, fromUser = true, reason = reason)
    }

    fun skipPrevious(context: Context) {
        evalVideoJs(
            """
            (function(){
              var prev=document.querySelector('.ytp-prev-button, button[aria-label*="Previous" i], a[aria-label*="Previous" i]');
              if(prev && !prev.disabled && prev.offsetParent!==null){prev.click();return;}
              var v=document.querySelector('video');
              if(v){v.currentTime=Math.max(0,(v.currentTime||0)-10);}
            })();
            """.trimIndent(),
        )
        positionMs.value = (positionMs.value - 10_000L).coerceAtLeast(0L)
        pushUpdate(context, playing = isPlaying.value)
    }

    fun skipNext(context: Context) {
        evalVideoJs(
            """
            (function(){
              var next=document.querySelector('.ytp-next-button, button[aria-label*="Next" i], a[aria-label*="Next" i]');
              if(next && !next.disabled && next.offsetParent!==null){next.click();return;}
              var v=document.querySelector('video');
              if(v){
                var maxD=isFinite(v.duration)&&v.duration>0?v.duration:(v.currentTime+10);
                v.currentTime=Math.min(maxD,(v.currentTime||0)+10);
              }
            })();
            """.trimIndent(),
        )
        val dur = durationMs.value
        positionMs.value = if (dur > 0L) (positionMs.value + 10_000L).coerceAtMost(dur) else positionMs.value + 10_000L
        pushUpdate(context, playing = isPlaying.value)
    }

    fun seekTo(context: Context, targetMs: Long) {
        val clampedMs = targetMs.coerceAtLeast(0L)
        val sec = clampedMs / 1000.0
        evalVideoJs("(function(){var v=document.querySelector('video');if(v&&isFinite($sec)){v.currentTime=$sec;}})();")
        positionMs.value = clampedMs
        pushUpdate(context, playing = isPlaying.value)
    }

    fun seekRelative(context: Context, deltaMs: Long) {
        seekTo(context, positionMs.value + deltaMs)
    }

    fun requestClose(context: Context) {
        userPaused = true
        shouldResumeAfterCall = false
        isAudioOnlyBackground = false
        isEnteringPip = false
        logDiag("kt-close")
        evalVideoJs("(function(){window.__xplayUserPaused=true;window.__xplayMediaActive=false;window.__xplayKeepAlive=false;window.__xplayEnteringPip=false;var mp=document.getElementById('movie_player');if(mp&&mp.pauseVideo){try{mp.pauseVideo();}catch(e){}}var v=document.querySelector('video');if(v){var orig=window.__xplayOrigPause;if(orig){orig.call(v);}else{v.pause();}}})();")
        isPlaying.value = false
        WebMediaPlaybackService.stop(context)
        onCloseCallback?.invoke()
    }

    private fun pushUpdate(context: Context, playing: Boolean) {
        WebMediaPlaybackService.startOrUpdate(
            context = context,
            title = currentTitle.value,
            channel = currentChannel.value,
            durationMs = durationMs.value,
            positionMs = positionMs.value,
            isPlaying = playing,
        )
    }

    private fun evalVideoJs(js: String) {
        val wv = webViewRef?.get() ?: return
        wv.post {
            runCatching { wv.evaluateJavascript(js, null) }
        }
    }
}

/**
 * Foreground mediaPlayback service backed by [MediaSessionCompat] and [MediaStyle]
 * showing live YouTube video title, channel name, seekbar, and Previous / Play-Pause / Next controls.
 */
class WebMediaPlaybackService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private var mediaSession: MediaSessionCompat? = null
    private var becomingNoisyRegistered = false
    private var audioManager: AudioManager? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var hasAudioFocus = false

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        when (focusChange) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasAudioFocus = false
                WebMediaBridge.pausedByExternalAudio = true
                WebMediaBridge.shouldResumeAfterCall = false
                WebMediaBridge.logDiag("AudioFocus: LOSS (no auto-resume)")
                WebMediaBridge.pause(
                    this@WebMediaPlaybackService,
                    fromUser = false,
                    reason = "AUDIOFOCUS_LOSS",
                )
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                val wasPlaying = WebMediaBridge.isPlaying.value
                val shouldResume = wasPlaying &&
                    !WebMediaBridge.userPaused &&
                    !WebMediaBridge.pausedByExternalAudio
                WebMediaBridge.shouldResumeAfterCall = shouldResume
                hasAudioFocus = false
                WebMediaBridge.logDiag("AudioFocus: LOSS_TRANSIENT wasPlaying=$wasPlaying shouldResume=$shouldResume")
                if (wasPlaying) {
                    WebMediaBridge.pause(
                        this@WebMediaPlaybackService,
                        fromUser = false,
                        reason = "AUDIOFOCUS_LOSS_TRANSIENT",
                    )
                }
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasAudioFocus = true
                val canResume = WebMediaBridge.shouldResumeAfterCall &&
                    !WebMediaBridge.pausedByExternalAudio &&
                    !WebMediaBridge.userPaused
                WebMediaBridge.shouldResumeAfterCall = false
                WebMediaBridge.logDiag(
                    "AudioFocus: GAIN canResume=$canResume pausedByExt=${WebMediaBridge.pausedByExternalAudio} userPaused=${WebMediaBridge.userPaused}",
                )
                if (canResume) {
                    WebMediaBridge.play(
                        this@WebMediaPlaybackService,
                        fromUser = false,
                        reason = "AUDIOFOCUS_GAIN",
                    )
                }
            }
        }
    }

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY &&
                WebMediaBridge.isPlaying.value
            ) {
                WebMediaBridge.pause(this@WebMediaPlaybackService, fromUser = true, reason = "ACTION_AUDIO_BECOMING_NOISY")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener(audioFocusListener, Handler(Looper.getMainLooper()))
            .build()
        runCatching {
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            becomingNoisyRegistered = true
        }
        mediaSession = MediaSessionCompat(this, "XPlayWebMedia").apply {
            setCallback(
                object : MediaSessionCompat.Callback() {
                    override fun onPlay() {
                        WebMediaBridge.play(this@WebMediaPlaybackService, fromUser = true, reason = "MediaSession.onPlay")
                    }

                    override fun onPause() {
                        WebMediaBridge.pause(this@WebMediaPlaybackService, fromUser = true, reason = "MediaSession.onPause")
                    }

                    override fun onSkipToPrevious() {
                        WebMediaBridge.skipPrevious(this@WebMediaPlaybackService)
                    }

                    override fun onSkipToNext() {
                        WebMediaBridge.skipNext(this@WebMediaPlaybackService)
                    }

                    override fun onSeekTo(pos: Long) {
                        WebMediaBridge.seekTo(this@WebMediaPlaybackService, pos)
                    }

                    override fun onStop() {
                        WebMediaBridge.logDiag("MediaSession.onStop")
                        abandonAudioFocusSafely()
                        releaseWakeLock()
                        WebMediaBridge.requestClose(this@WebMediaPlaybackService)
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                },
            )
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_PLAY_PAUSE -> {
                WebMediaBridge.togglePlayPause(this)
                return START_NOT_STICKY
            }
            ACTION_PREV -> {
                WebMediaBridge.skipPrevious(this)
                return START_NOT_STICKY
            }
            ACTION_NEXT -> {
                WebMediaBridge.skipNext(this)
                return START_NOT_STICKY
            }
            ACTION_CLOSE -> {
                abandonAudioFocusSafely()
                releaseWakeLock()
                WebMediaBridge.requestClose(this)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                abandonAudioFocusSafely()
                releaseWakeLock()
                WebMediaBridge.isAudioOnlyBackground = false
                mediaSession?.isActive = false
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }

        val title = intent?.getStringExtra(EXTRA_TITLE)?.takeIf { it.isNotBlank() }
            ?: WebMediaBridge.currentTitle.value
        val channel = intent?.getStringExtra(EXTRA_CHANNEL)?.takeIf { it.isNotBlank() }
            ?: WebMediaBridge.currentChannel.value
        val durationMs = intent?.getLongExtra(EXTRA_DURATION_MS, WebMediaBridge.durationMs.value)
            ?: WebMediaBridge.durationMs.value
        val positionMs = intent?.getLongExtra(EXTRA_POSITION_MS, WebMediaBridge.positionMs.value)
            ?: WebMediaBridge.positionMs.value
        val playing = intent?.getBooleanExtra(EXTRA_IS_PLAYING, WebMediaBridge.isPlaying.value)
            ?: WebMediaBridge.isPlaying.value

        if (playing && WebMediaBridge.isYouTubeActive) {
            requestAudioFocusIfNeeded()
        }

        if (playing && (WebMediaBridge.isAppInBackground || WebMediaBridge.shouldKeepWebAlive())) {
            acquireWakeLock()
        } else {
            releaseWakeLock()
        }

        updateMediaSession(
            title = title,
            channel = channel,
            durationMs = durationMs,
            positionMs = positionMs,
            isPlaying = playing,
        )

        val notification = buildNotification(title, channel, playing)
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
        abandonAudioFocusSafely()
        releaseWakeLock()
        WebMediaBridge.isAudioOnlyBackground = false
        mediaSession?.isActive = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (becomingNoisyRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            becomingNoisyRegistered = false
        }
        abandonAudioFocusSafely()
        releaseWakeLock()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        audioFocusRequest = null
        audioManager = null
        super.onDestroy()
    }

    private fun requestAudioFocusIfNeeded() {
        if (hasAudioFocus) return
        val am = audioManager ?: return
        val req = audioFocusRequest ?: return
        runCatching {
            val result = am.requestAudioFocus(req)
            hasAudioFocus = (result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED)
            WebMediaBridge.logDiag("AudioFocus: request granted=$hasAudioFocus")
        }
    }

    private fun abandonAudioFocusSafely() {
        val am = audioManager
        val req = audioFocusRequest
        if (am != null && req != null) {
            runCatching { am.abandonAudioFocusRequest(req) }
        }
        hasAudioFocus = false
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun updateMediaSession(
        title: String,
        channel: String,
        durationMs: Long,
        positionMs: Long,
        isPlaying: Boolean,
    ) {
        val session = mediaSession ?: return
        session.isActive = true

        val metaBuilder = MediaMetadataCompat.Builder()
            .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, channel)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, title)
            .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, channel)
        if (durationMs > 0L) {
            metaBuilder.putLong(MediaMetadataCompat.METADATA_KEY_DURATION, durationMs)
        }
        session.setMetadata(metaBuilder.build())

        val stateCode = if (isPlaying) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED
        val speed = if (isPlaying) 1f else 0f
        val actions = PlaybackStateCompat.ACTION_PLAY or
            PlaybackStateCompat.ACTION_PAUSE or
            PlaybackStateCompat.ACTION_PLAY_PAUSE or
            PlaybackStateCompat.ACTION_SKIP_TO_PREVIOUS or
            PlaybackStateCompat.ACTION_SKIP_TO_NEXT or
            PlaybackStateCompat.ACTION_SEEK_TO or
            PlaybackStateCompat.ACTION_STOP

        session.setPlaybackState(
            PlaybackStateCompat.Builder()
                .setActions(actions)
                .setState(stateCode, positionMs.coerceAtLeast(0L), speed)
                .build(),
        )
    }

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

    private fun buildNotification(
        title: String,
        channel: String,
        isPlaying: Boolean,
    ): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_RESUME_FROM_AUDIO_ONLY, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val prevIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WebMediaPlaybackService::class.java).apply { action = ACTION_PREV },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, WebMediaPlaybackService::class.java).apply { action = ACTION_TOGGLE_PLAY_PAUSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val nextIntent = PendingIntent.getService(
            this,
            3,
            Intent(this, WebMediaPlaybackService::class.java).apply { action = ACTION_NEXT },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val closeIntent = PendingIntent.getService(
            this,
            4,
            Intent(this, WebMediaPlaybackService::class.java).apply { action = ACTION_CLOSE },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val toggleIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        val toggleLabel = if (isPlaying) "Pause" else "Play"

        val mediaStyle = MediaStyle()
            .setShowActionsInCompactView(0, 1, 2)
        mediaSession?.sessionToken?.let { token ->
            mediaStyle.setMediaSession(token)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText(channel)
            .setContentIntent(openIntent)
            .setDeleteIntent(closeIntent)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setStyle(mediaStyle)
            .addAction(android.R.drawable.ic_media_previous, "Previous", prevIntent)
            .addAction(toggleIcon, toggleLabel, toggleIntent)
            .addAction(android.R.drawable.ic_media_next, "Next", nextIntent)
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
        const val ACTION_PREV = "com.xplay.media.WEB_MEDIA_PREV"
        const val ACTION_TOGGLE_PLAY_PAUSE = "com.xplay.media.WEB_MEDIA_TOGGLE"
        const val ACTION_NEXT = "com.xplay.media.WEB_MEDIA_NEXT"
        const val ACTION_CLOSE = "com.xplay.media.WEB_MEDIA_CLOSE"
        const val ACTION_STOP = "com.xplay.media.WEB_MEDIA_STOP"

        const val EXTRA_TITLE = "extra_title"
        const val EXTRA_CHANNEL = "extra_channel"
        const val EXTRA_DURATION_MS = "extra_duration_ms"
        const val EXTRA_POSITION_MS = "extra_position_ms"
        const val EXTRA_IS_PLAYING = "extra_is_playing"
        const val EXTRA_RESUME_FROM_AUDIO_ONLY = "extra_resume_from_audio_only"

        fun startOrUpdate(
            context: Context,
            title: String,
            channel: String = WebMediaBridge.currentChannel.value,
            durationMs: Long = WebMediaBridge.durationMs.value,
            positionMs: Long = WebMediaBridge.positionMs.value,
            isPlaying: Boolean,
        ) {
            val intent = Intent(context, WebMediaPlaybackService::class.java).apply {
                action = ACTION_START_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_CHANNEL, channel)
                putExtra(EXTRA_DURATION_MS, durationMs)
                putExtra(EXTRA_POSITION_MS, positionMs)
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
            if (WebMediaBridge.isBrowserActive && WebMediaBridge.isYouTubeActive &&
                (WebMediaBridge.isPlaying.value || WebMediaBridge.shouldKeepWebAlive())
            ) {
                startOrUpdate(
                    context = context,
                    title = WebMediaBridge.currentTitle.value,
                    channel = WebMediaBridge.currentChannel.value,
                    durationMs = WebMediaBridge.durationMs.value,
                    positionMs = WebMediaBridge.positionMs.value,
                    isPlaying = WebMediaBridge.isPlaying.value,
                )
            }
        }

        fun onHostResumed() {
            WebMediaBridge.isAppInBackground = false
        }
    }
}
