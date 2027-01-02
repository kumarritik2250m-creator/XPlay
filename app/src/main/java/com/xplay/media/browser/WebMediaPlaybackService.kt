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
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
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
    var enteringAudioOnlyTransition: Boolean = false
        private set

    @Volatile
    private var enteringAudioOnlyAtMs: Long = 0L

    private const val AUDIO_ONLY_TRANSITION_GRACE_MS = 1200L

    @Volatile
    var wasPlayingBeforePip: Boolean = false

    @Volatile
    var userPaused: Boolean = false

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
     * Immediately toggles `html.xplay-pip` on the main thread (never waits for Compose recomposition)
     * so PiP snaps cleanly to solid black full-bleed video without forcing video.play().
     */
    fun syncInPipFlag(inPip: Boolean) {
        val wv = webViewRef?.get() ?: return
        if (!isYouTubeActive) return
        val resetTap = if (inPip) "window.__xplayLastTrustedTapMs=0;" else ""
        val keepAudioOnly = if (!inPip && isAudioOnlyBackground) "window.__xplayAudioOnly=true;" else ""
        val js = "(function(){${resetTap}${keepAudioOnly}window.__xplayInPip=$inPip;})();"
        evalNow(wv, js)
    }

    fun forceResetPageFlags(source: String) {
        val wv = webViewRef?.get() ?: return
        if (!isYouTubeActive) return
        logDiag("force-reset-flags source=$source inPip=$isInPipMode ktAudioOnly=$isAudioOnlyBackground")
        evalNow(
            wv,
            "(function(){window.__xplayInPip=false;window.__xplayAudioOnly=false;if(window.__xplaySetAudioOnly){window.__xplaySetAudioOnly(false);}})();",
        )
    }

    fun clearAudioOnlyBackground(source: String) {
        val wasAudioOnly = isAudioOnlyBackground
        isAudioOnlyBackground = false
        enteringAudioOnlyTransition = false
        enteringAudioOnlyAtMs = 0L
        val wv = webViewRef?.get()
        if (wv != null && (wasAudioOnly || isYouTubeActive)) {
            evalNow(
                wv,
                "(function(){window.__xplayAudioOnly=false;if(window.__xplaySetAudioOnly){window.__xplaySetAudioOnly(false);}})();",
            )
        }
        if (wasAudioOnly) {
            logDiag("audio-only-cleared source=$source")
        }
    }

    fun remainingAudioOnlyTransitionGraceMs(): Long {
        if (!enteringAudioOnlyTransition) return 0L
        val remaining = AUDIO_ONLY_TRANSITION_GRACE_MS - (System.currentTimeMillis() - enteringAudioOnlyAtMs)
        return remaining.coerceAtLeast(0L)
    }

    private fun evalNow(wv: WebView, js: String) {
        val runEval = Runnable {
            runCatching { wv.evaluateJavascript(js, null) }
        }
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
            runEval.run()
        } else {
            wv.post(runEval)
        }
    }

    fun applyPipStyleNow(enter: Boolean) {
        val wv = webViewRef?.get() ?: return
        if (!isYouTubeActive) return
        val customPipCss = com.xplay.media.config.RemoteConfigManager.activeConfig.browser.youtubePipCss.trim()
        val quotedCss = org.json.JSONObject.quote(customPipCss)
        val resetTap = if (enter) "window.__xplayLastTrustedTapMs=0;" else ""
        val clearAudioOnly = if (!enter && !isAudioOnlyBackground) "window.__xplayAudioOnly=false;" else ""
        val js = "(function(){" +
            resetTap +
            clearAudioOnly +
            "window.__xplayInPip=$enter;" +
            "if($enter && $quotedCss){window.__xplayCustomPipCss=$quotedCss;}" +
            "else if(!$enter){window.__xplayCustomPipCss='';}" +
            "if(window.__xplaySetPip){window.__xplaySetPip($enter);}" +
            "})();"
        evalNow(wv, js)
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
            clearAudioOnlyBackground(source = "attach-non-yt")
            userPaused = false
        }
    }

    fun updateYouTubeFlag(isYouTube: Boolean) {
        if (!isYouTube) {
            clearAudioOnlyBackground(source = "leave-yt")
        }
        isYouTubeActive = isYouTube
        isYouTubeActiveFlow.value = isYouTube
        if (!isYouTube) {
            isPlaying.value = false
            wasPlayingBeforePip = false
            userPaused = false
            durationMs.value = 0L
            positionMs.value = 0L
            resetServiceDedupe()
        }
    }

    fun detach(webView: WebView) {
        if (webViewRef?.get() === webView) {
            clearAudioOnlyBackground(source = "detach")
            webViewRef = null
            onCloseCallback = null
            isBrowserActive = false
            isYouTubeActive = false
            isInPipMode = false
            isEnteringPip = false
            wasPlayingBeforePip = false
            userPaused = false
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

    fun onHostStopped() {
        if (enteringAudioOnlyTransition) {
            enteringAudioOnlyTransition = false
            enteringAudioOnlyAtMs = 0L
        }
    }

    fun enterAudioOnlyBackground(context: Context) {
        if (!isBrowserActive || !isYouTubeActive) return
        val currentlyPlaying = isPlaying.value
        val wasInPip = isInPipMode
        enteringAudioOnlyTransition = true
        enteringAudioOnlyAtMs = System.currentTimeMillis()
        // Set audio-only flags BEFORE __xplayInPip becomes false so there is zero gap where both are false
        isAudioOnlyBackground = true
        isAppInBackground = true
        logDiag("audio-only-enter inPip=$wasInPip playing=$currentlyPlaying")
        val wv = webViewRef?.get()
        if (wv != null) {
            evalNow(
                wv,
                "(function(){window.__xplayLastTrustedTapMs=0;window.__xplayAudioOnly=true;if(window.__xplaySetAudioOnly){window.__xplaySetAudioOnly(true);}window.__xplayInPip=false;})();",
            )
        }
        resetServiceDedupe()
        lastServicePlaying = currentlyPlaying
        lastServiceTitle = currentTitle.value
        lastServiceDurationMs = durationMs.value
        lastServicePushAtMs = System.currentTimeMillis()
        WebMediaPlaybackService.startOrUpdate(
            context = context,
            title = currentTitle.value,
            channel = currentChannel.value,
            durationMs = durationMs.value,
            positionMs = positionMs.value,
            isPlaying = currentlyPlaying,
        )
    }

    fun exitAudioOnlyBackground(source: String = "resume", force: Boolean = false) {
        val wasAudioOnly = isAudioOnlyBackground
        if (!force && enteringAudioOnlyTransition) {
            val remaining = remainingAudioOnlyTransitionGraceMs()
            if (remaining > 0L) {
                logDiag("audio-only-exit-skipped-transition source=$source inPip=$isInPipMode ktAudioOnly=$wasAudioOnly remainingMs=$remaining")
                return
            }
            enteringAudioOnlyTransition = false
            enteringAudioOnlyAtMs = 0L
        }
        enteringAudioOnlyTransition = false
        enteringAudioOnlyAtMs = 0L
        isAudioOnlyBackground = false
        if (wasAudioOnly) {
            logDiag("audio-only-exit source=$source force=$force inPip=$isInPipMode ktAudioOnly=$wasAudioOnly")
        }
        // Always reset page flag unconditionally even when Kotlin's isAudioOnlyBackground was already false
        val wv = webViewRef?.get()
        if (wv != null && (wasAudioOnly || isYouTubeActive)) {
            evalNow(
                wv,
                "(function(){window.__xplayAudioOnly=false;if(window.__xplaySetAudioOnly){window.__xplaySetAudioOnly(false);}})();",
            )
        }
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
        }
        val keepAudioOnly = isAudioOnlyBackground
        logDiag("kt-play reason=$reason fromUser=$fromUser inPip=$isInPipMode audioOnly=$keepAudioOnly")
        evalVideoJs(
            "(function(){if(window.__xplayAllowPlayFromNative){window.__xplayAllowPlayFromNative();}window.__xplayUserPaused=false;window.__xplayPausedExternally=false;if($keepAudioOnly){window.__xplayAudioOnly=true;}var mp=document.getElementById('movie_player');if(mp&&mp.playVideo){try{mp.playVideo();}catch(e){}}var v=mp?mp.querySelector('video'):null;if(v){v.play().catch(function(){});}})();",
        )
        isPlaying.value = true
        pushUpdate(context, playing = true)
    }

    fun pause(context: Context, fromUser: Boolean = true, reason: String = "pause") {
        if (fromUser) {
            userPaused = true
        }
        val setExternalLatch = !fromUser || reason == "pip" || reason == "ACTION_PIP_PAUSE"
        logDiag("kt-pause reason=$reason fromUser=$fromUser extLatch=$setExternalLatch inPip=$isInPipMode audioOnly=$isAudioOnlyBackground")
        val userFlag = if (fromUser) "true" else "false"
        val extLatchFlag = if (setExternalLatch) "true" else "false"
        evalVideoJs(
            "(function(){if($userFlag){window.__xplayUserPaused=true;}if($extLatchFlag){if(window.__xplayMarkExternalPause){window.__xplayMarkExternalPause();}else{window.__xplayPausedExternally=true;}}var mp=document.getElementById('movie_player');if(mp&&mp.pauseVideo){try{mp.pauseVideo();}catch(e){}}var v=mp?mp.querySelector('video'):null;if(v){if(window.__xplayOrigPause){window.__xplayOrigPause.call(v);}else{v.pause();}}})();",
        )
        isPlaying.value = false
        pushUpdate(context, playing = false)
    }

    fun togglePlayPause(context: Context, reason: String = "toggle") {
        val wasPlaying = isPlaying.value
        val resolvedReason = when (reason) {
            "ACTION_PIP_PLAY_PAUSE" -> "pip"
            "ACTION_TOGGLE_PLAY_PAUSE" -> "notif"
            else -> reason
        }
        if (wasPlaying) {
            pause(context, fromUser = true, reason = resolvedReason)
        } else {
            play(context, fromUser = true, reason = resolvedReason)
        }
    }

    fun skipPrevious(context: Context) {
        evalVideoJs(
            """
            (function(){
              var mp=document.getElementById('movie_player');
              var prev=mp?mp.querySelector('.ytp-prev-button, button[aria-label*="Previous" i], a[aria-label*="Previous" i]'):null;
              if(prev && !prev.disabled && prev.offsetParent!==null){prev.click();return;}
              var v=mp?mp.querySelector('video'):null;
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
              var mp=document.getElementById('movie_player');
              var next=mp?mp.querySelector('.ytp-next-button, button[aria-label*="Next" i], a[aria-label*="Next" i]'):null;
              if(next && !next.disabled && next.offsetParent!==null){next.click();return;}
              var v=mp?mp.querySelector('video'):null;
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
        evalVideoJs("(function(){var mp=document.getElementById('movie_player');var v=mp?mp.querySelector('video'):null;if(v&&isFinite($sec)){v.currentTime=$sec;}})();")
        positionMs.value = clampedMs
        pushUpdate(context, playing = isPlaying.value)
    }

    fun seekRelative(context: Context, deltaMs: Long) {
        seekTo(context, positionMs.value + deltaMs)
    }

    fun requestClose(context: Context) {
        val wasInPip = isInPipMode
        val wasAudioOnly = isAudioOnlyBackground
        userPaused = true
        isAudioOnlyBackground = false
        enteringAudioOnlyTransition = false
        enteringAudioOnlyAtMs = 0L
        isEnteringPip = false
        isInPipMode = false
        logDiag("kt-pause reason=close inPip=$wasInPip audioOnly=$wasAudioOnly")
        logDiag("kt-close")
        evalVideoJs("(function(){window.__xplayInPip=false;window.__xplayAudioOnly=false;window.__xplayUserPaused=true;var mp=document.getElementById('movie_player');if(mp&&mp.pauseVideo){try{mp.pauseVideo();}catch(e){}}var v=mp?mp.querySelector('video'):null;if(v){if(window.__xplayOrigPause){window.__xplayOrigPause.call(v);}else{v.pause();}}})();")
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
    private var modeChangedListener: Any? = null
    private var pausedForCallMode = false

    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY &&
                WebMediaBridge.isPlaying.value
            ) {
                WebMediaBridge.pause(this@WebMediaPlaybackService, fromUser = true, reason = "noisy")
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val listener = AudioManager.OnModeChangedListener { mode ->
                    if (mode == AudioManager.MODE_RINGTONE ||
                        mode == AudioManager.MODE_IN_CALL ||
                        mode == AudioManager.MODE_IN_COMMUNICATION
                    ) {
                        if (WebMediaBridge.isPlaying.value && WebMediaBridge.isYouTubeActive) {
                            pausedForCallMode = true
                            WebMediaBridge.logDiag("AudioMode=$mode -> AUDIOFOCUS_LOSS_TRANSIENT (no auto-resume)")
                            WebMediaBridge.pause(
                                this@WebMediaPlaybackService,
                                fromUser = false,
                                reason = "audiofocus",
                            )
                        }
                    } else if (mode == AudioManager.MODE_NORMAL && pausedForCallMode) {
                        pausedForCallMode = false
                        // Intentionally NEVER auto-resume on AUDIOFOCUS_GAIN / call end.
                        WebMediaBridge.logDiag("auto-resume-blocked (AUDIOFOCUS_GAIN after call)")
                    }
                }
                audioManager?.addOnModeChangedListener(mainExecutor, listener)
                modeChangedListener = listener
            }
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
            becomingNoisyRegistered = true
        }
        // Do NOT call requestAudioFocus(AUDIOFOCUS_GAIN) here: Chromium manages WebView's audio focus
        // in the same process, so a second GAIN request sends AUDIOFOCUS_LOSS to Chromium and pauses
        // playback at 0:00–0:01. Calls/external apps are handled via OnModeChangedListener (API 31+)
        // and the JS external-pause latch (__xplayPausedExternally), which blocks auto-resume cleanly.
        mediaSession = MediaSessionCompat(this, "XPlayWebMedia").apply {
            setCallback(
                object : MediaSessionCompat.Callback() {
                    override fun onPlay() {
                        WebMediaBridge.play(this@WebMediaPlaybackService, fromUser = true, reason = "notif")
                    }

                    override fun onPause() {
                        WebMediaBridge.pause(this@WebMediaPlaybackService, fromUser = true, reason = "notif")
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
                WebMediaBridge.togglePlayPause(this, reason = "notif")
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
                releaseWakeLock()
                WebMediaBridge.requestClose(this)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                releaseWakeLock()
                WebMediaBridge.clearAudioOnlyBackground(source = "service-stop")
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
        releaseWakeLock()
        WebMediaBridge.clearAudioOnlyBackground(source = "task-removed")
        mediaSession?.isActive = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        if (becomingNoisyRegistered) {
            runCatching { unregisterReceiver(becomingNoisyReceiver) }
            becomingNoisyRegistered = false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val listener = modeChangedListener as? AudioManager.OnModeChangedListener
            if (listener != null) {
                runCatching { audioManager?.removeOnModeChangedListener(listener) }
            }
        }
        modeChangedListener = null
        audioManager = null
        releaseWakeLock()
        runCatching {
            mediaSession?.isActive = false
            mediaSession?.release()
        }
        mediaSession = null
        super.onDestroy()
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
