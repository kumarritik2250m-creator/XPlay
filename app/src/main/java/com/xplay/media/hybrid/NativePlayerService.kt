package com.xplay.media.hybrid

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.xplay.media.MainActivity
import com.xplay.media.browser.WebMediaPlaybackService
import com.xplay.media.browser.XPlayWebDebugLog
import com.xplay.media.config.RemoteConfigManager
import com.xplay.media.playback.XPlayRenderersFactory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Coordinates the live ExoPlayer inside [NativePlayerService] with Compose UI and [MainActivity] PiP.
 * Native Media3 owns AudioFocus directly (zero WebView conflict).
 */
object NativePlayerBridge {
    private const val TAG = "XPlayHybrid"

    @Volatile
    private var serviceRef: NativePlayerService? = null

    @Volatile
    var player: ExoPlayer? = null
        private set

    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _isUiVisible = MutableStateFlow(false)
    val isUiVisible: StateFlow<Boolean> = _isUiVisible.asStateFlow()

    private val _isResolving = MutableStateFlow(false)
    val isResolving: StateFlow<Boolean> = _isResolving.asStateFlow()

    private val _resolvingUrl = MutableStateFlow<String?>(null)
    val resolvingUrl: StateFlow<String?> = _resolvingUrl.asStateFlow()

    private val _activeStream = MutableStateFlow<ResolvedYouTubeStream?>(null)
    val activeStream: StateFlow<ResolvedYouTubeStream?> = _activeStream.asStateFlow()

    private val _selectedQuality = MutableStateFlow("Auto")
    val selectedQuality: StateFlow<String> = _selectedQuality.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isBuffering = MutableStateFlow(false)
    val isBuffering: StateFlow<Boolean> = _isBuffering.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _bufferedMs = MutableStateFlow(0L)
    val bufferedMs: StateFlow<Long> = _bufferedMs.asStateFlow()

    private val _videoWidth = MutableStateFlow(16)
    val videoWidth: StateFlow<Int> = _videoWidth.asStateFlow()

    private val _videoHeight = MutableStateFlow(9)
    val videoHeight: StateFlow<Int> = _videoHeight.asStateFlow()

    private val _isAudioOnly = MutableStateFlow(false)
    val isAudioOnly: StateFlow<Boolean> = _isAudioOnly.asStateFlow()

    private val _isInPipMode = MutableStateFlow(false)
    val isInPipMode: StateFlow<Boolean> = _isInPipMode.asStateFlow()

    private val _isFullscreen = MutableStateFlow(false)
    val isFullscreen: StateFlow<Boolean> = _isFullscreen.asStateFlow()

    private val _isMinimized = MutableStateFlow(false)
    val isMinimized: StateFlow<Boolean> = _isMinimized.asStateFlow()

    private val _activeVideoId = MutableStateFlow<String?>(null)
    val activeVideoId: StateFlow<String?> = _activeVideoId.asStateFlow()

    private val _sponsorSegments = MutableStateFlow<List<SponsorSegment>>(emptyList())
    val sponsorSegments: StateFlow<List<SponsorSegment>> = _sponsorSegments.asStateFlow()

    private val _skippedToast = MutableStateFlow<String?>(null)
    val skippedToast: StateFlow<String?> = _skippedToast.asStateFlow()

    private val _fallbackEvent = MutableStateFlow<FallbackRequest?>(null)
    val fallbackEvent: StateFlow<FallbackRequest?> = _fallbackEvent.asStateFlow()

    private var lastSkippedUuids = HashSet<String>()
    private var pendingStartStream: ResolvedYouTubeStream? = null
    private var pendingQualityLabel: String? = null
    private var pendingStartPositionMs: Long = 0L

    data class FallbackRequest(
        val url: String,
        val videoId: String,
        val reason: String,
        val id: Long,
    )

    private var fallbackCounter = 0L

    fun shouldKeepAlive(): Boolean = _isActive.value && (_isInPipMode.value || _isAudioOnly.value || _isPlaying.value)

    fun canEnterPip(): Boolean = _isActive.value && _isUiVisible.value && !_isMinimized.value && !_isAudioOnly.value && _isPlaying.value

    fun setInPipMode(inPip: Boolean) {
        _isInPipMode.value = inPip
    }

    fun setFullscreen(fullscreen: Boolean) {
        _isFullscreen.value = fullscreen
    }

    fun toggleFullscreen() {
        _isFullscreen.value = !_isFullscreen.value
    }

    fun minimizeToMiniplayer() {
        _isFullscreen.value = false
        _isMinimized.value = true
    }

    fun expandFromMiniplayer() {
        if (_activeStream.value != null || _isResolving.value) {
            _isMinimized.value = false
            _isAudioOnly.value = false
            _isUiVisible.value = true
        }
    }

    fun setResolving(url: String?, resolving: Boolean, videoId: String? = null) {
        _resolvingUrl.value = url
        _isResolving.value = resolving
        if (resolving) {
            _activeVideoId.value = videoId ?: YouTubeStreamResolver.extractYouTubeVideoId(url)
            _isMinimized.value = false
            _isAudioOnly.value = false
            _isUiVisible.value = true
        }
    }

    fun consumeFallbackEvent() {
        _fallbackEvent.value = null
    }

    fun clearSkippedToast() {
        _skippedToast.value = null
    }

    fun startStream(
        context: Context,
        stream: ResolvedYouTubeStream,
        qualityLabel: String? = null,
        startPositionMs: Long = 0L,
    ) {
        // Ensure WebView background media service doesn't compete with native ExoPlayer notification
        WebMediaPlaybackService.stop(context.applicationContext)

        lastSkippedUuids.clear()
        _activeStream.value = stream
        _activeVideoId.value = stream.videoId
        val chosen = qualityLabel?.let { stream.findOption(it) } ?: stream.pickDefaultOption()
        _selectedQuality.value = chosen?.label ?: "Auto"
        _isAudioOnly.value = chosen?.isAudioOnly == true
        _isMinimized.value = false
        _durationMs.value = stream.durationMs
        _positionMs.value = startPositionMs.coerceAtLeast(0L)
        _sponsorSegments.value = emptyList()
        _skippedToast.value = null
        _isResolving.value = false
        _resolvingUrl.value = null
        _isActive.value = true
        _isUiVisible.value = true

        val svc = serviceRef
        if (svc != null) {
            svc.loadAndPlay(stream, chosen, startPositionMs)
        } else {
            pendingStartStream = stream
            pendingQualityLabel = chosen?.label
            pendingStartPositionMs = startPositionMs
            val intent = Intent(context.applicationContext, NativePlayerService::class.java).apply {
                action = NativePlayerService.ACTION_START_PLAYBACK
            }
            runCatching {
                ContextCompat.startForegroundService(context.applicationContext, intent)
            }.onFailure { err ->
                Log.w(TAG, "Failed to start NativePlayerService", err)
                XPlayWebDebugLog.log("hybrid: service start failed: ${err.message}")
            }
        }
    }

    fun selectQuality(label: String) {
        val stream = _activeStream.value ?: return
        val option = stream.findOption(label) ?: return
        val pos = player?.currentPosition ?: _positionMs.value
        val keepPlaying = player?.playWhenReady ?: _isPlaying.value
        _selectedQuality.value = option.label
        _isAudioOnly.value = option.isAudioOnly
        XPlayWebDebugLog.log("hybrid: quality -> ${option.label} at ${pos}ms")
        serviceRef?.loadAndPlay(stream, option, pos, playWhenReady = keepPlaying)
    }

    fun setSpeed(speed: Float) {
        val clamped = speed.coerceIn(0.5f, 2.0f)
        _playbackSpeed.value = clamped
        player?.setPlaybackSpeed(clamped)
    }

    fun togglePlayPause() {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
        } else {
            if (p.playbackState == Player.STATE_ENDED) {
                p.seekTo(0L)
            }
            p.play()
        }
    }

    fun play() {
        player?.play()
    }

    fun pause() {
        player?.pause()
    }

    fun seekTo(targetMs: Long) {
        val p = player ?: return
        val dur = p.duration.takeIf { it > 0L && it != C.TIME_UNSET } ?: Long.MAX_VALUE
        val clamped = targetMs.coerceIn(0L, dur)
        p.seekTo(clamped)
        _positionMs.value = clamped
    }

    fun seekRelative(deltaMs: Long) {
        val current = player?.currentPosition ?: _positionMs.value
        seekTo(current + deltaMs)
    }

    fun enterAudioOnlyMode(context: Context) {
        val stream = _activeStream.value ?: return
        val pos = player?.currentPosition ?: _positionMs.value
        val wasPlaying = player?.isPlaying ?: _isPlaying.value
        _isFullscreen.value = false
        _isMinimized.value = true
        _isAudioOnly.value = true
        _isUiVisible.value = false
        _isInPipMode.value = false
        val audioOpt = stream.qualityOptions.firstOrNull { it.isAudioOnly }
        if (audioOpt != null && _selectedQuality.value != audioOpt.label) {
            _selectedQuality.value = audioOpt.label
            serviceRef?.loadAndPlay(stream, audioOpt, pos, playWhenReady = wasPlaying || true)
        } else if (player?.isPlaying != true) {
            player?.play()
        }
        XPlayWebDebugLog.log("hybrid: entered Audio-Only id=${stream.videoId}")
    }

    fun reopenPlayerUi() {
        if (_activeStream.value != null) {
            _isMinimized.value = false
            _isUiVisible.value = true
            _isAudioOnly.value = false
        }
    }

    fun dismissUiOnlyOrStop() {
        if (_isAudioOnly.value) {
            _isFullscreen.value = false
            _isMinimized.value = true
            _isUiVisible.value = false
        } else {
            stopAndRelease()
        }
    }

    fun requestWebViewFallback(reason: String) {
        val stream = _activeStream.value
        val url = stream?.originalUrl ?: _resolvingUrl.value ?: return
        val videoId = stream?.videoId ?: YouTubeStreamResolver.extractYouTubeVideoId(url).orEmpty()
        XPlayWebDebugLog.log("hybrid: silent fallback to WebView id=$videoId reason=${reason.take(100)}")
        stopAndRelease()
        fallbackCounter++
        _fallbackEvent.value = FallbackRequest(
            url = url,
            videoId = videoId,
            reason = reason,
            id = fallbackCounter,
        )
    }

    fun stopAndRelease() {
        _isResolving.value = false
        _resolvingUrl.value = null
        _isUiVisible.value = false
        _isFullscreen.value = false
        _isMinimized.value = false
        _activeVideoId.value = null
        _isActive.value = false
        _isPlaying.value = false
        _isBuffering.value = false
        _isAudioOnly.value = false
        _isInPipMode.value = false
        _activeStream.value = null
        _sponsorSegments.value = emptyList()
        _skippedToast.value = null
        _positionMs.value = 0L
        _durationMs.value = 0L
        _bufferedMs.value = 0L
        lastSkippedUuids.clear()
        pendingStartStream = null
        serviceRef?.stopAndShutdown()
    }

    internal fun attachService(service: NativePlayerService, exoPlayer: ExoPlayer) {
        serviceRef = service
        player = exoPlayer
        val queued = pendingStartStream
        if (queued != null) {
            pendingStartStream = null
            val opt = pendingQualityLabel?.let { queued.findOption(it) } ?: queued.pickDefaultOption()
            val pos = pendingStartPositionMs
            pendingQualityLabel = null
            pendingStartPositionMs = 0L
            service.loadAndPlay(queued, opt, pos)
        }
    }

    internal fun detachService(service: NativePlayerService) {
        if (serviceRef === service) {
            serviceRef = null
            player = null
        }
    }

    internal fun updatePlaybackState(
        playing: Boolean,
        buffering: Boolean,
        position: Long,
        duration: Long,
        buffered: Long,
    ) {
        _isPlaying.value = playing
        _isBuffering.value = buffering
        if (position >= 0L) _positionMs.value = position
        if (duration > 0L && duration != C.TIME_UNSET) _durationMs.value = duration
        if (buffered >= 0L) _bufferedMs.value = buffered
    }

    internal fun updateVideoSize(width: Int, height: Int) {
        if (width > 0 && height > 0) {
            _videoWidth.value = width
            _videoHeight.value = height
        }
    }

    internal fun setSponsorSegments(segments: List<SponsorSegment>) {
        _sponsorSegments.value = segments
    }

    internal fun checkSponsorBlockSkip(positionMs: Long) {
        val segments = _sponsorSegments.value
        if (segments.isEmpty()) return
        val hit = segments.firstOrNull { seg ->
            !lastSkippedUuids.contains(seg.uuid) && positionMs in seg.startMs until (seg.endMs - 400L)
        } ?: return
        lastSkippedUuids.add(hit.uuid)
        player?.seekTo(hit.endMs)
        _positionMs.value = hit.endMs
        _skippedToast.value = hit.label
        XPlayWebDebugLog.log("hybrid: SponsorBlock ${hit.category} ${hit.startMs}->${hit.endMs}ms")
    }
}

/**
 * Dedicated MediaSessionService owning the native YouTube ExoPlayer instance.
 * Provides rock-solid system PiP, lock-screen/notification controls, AudioFocus handling,
 * and automatic SponsorBlock segment skipping.
 */
@OptIn(UnstableApi::class)
class NativePlayerService : MediaSessionService() {

    private var exoPlayer: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressJob: Job? = null
    private var sponsorJob: Job? = null
    private lateinit var httpDataSourceFactory: DefaultHttpDataSource.Factory

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            syncSnapshot()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            syncSnapshot()
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            NativePlayerBridge.updateVideoSize(videoSize.width, videoSize.height)
        }

        override fun onPlayerError(error: PlaybackException) {
            val detail = "${error.errorCodeName}: ${error.message ?: "playback error"}"
            Log.w(TAG, "Native ExoPlayer error: $detail", error)
            XPlayWebDebugLog.log("hybrid: ExoPlayer FAIL $detail")
            val stream = NativePlayerBridge.activeStream.value
            // If adaptive/DASH failed, retry once with first muxed stream before falling back to WebView
            val currentLabel = NativePlayerBridge.selectedQuality.value
            val fallbackMuxed = stream?.qualityOptions?.firstOrNull {
                it.isMuxed && !it.label.equals(currentLabel, ignoreCase = true)
            }
            if (stream != null && fallbackMuxed != null) {
                XPlayWebDebugLog.log("hybrid: retrying muxed fallback ${fallbackMuxed.label}")
                loadAndPlay(stream, fallbackMuxed, exoPlayer?.currentPosition ?: 0L, playWhenReady = true)
            } else {
                NativePlayerBridge.requestWebViewFallback(detail)
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(USER_AGENT)
            .setAllowCrossProtocolRedirects(true)
            .setConnectTimeoutMs(12_000)
            .setReadTimeoutMs(12_000)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()

        val player = ExoPlayer.Builder(this, XPlayRenderersFactory.create(this, "HARDWARE"))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                addListener(playerListener)
                repeatMode = Player.REPEAT_MODE_OFF
            }

        val sessionActivityIntent = PendingIntent.getActivity(
            this,
            201,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val session = MediaSession.Builder(this, player)
            .setId("xplay_native_hybrid_session")
            .setSessionActivity(sessionActivityIntent)
            .build()

        exoPlayer = player
        mediaSession = session
        NativePlayerBridge.attachService(this, player)
        startProgressLoop()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = exoPlayer
        if (player == null || !player.playWhenReady || player.playbackState == Player.STATE_ENDED) {
            stopAndShutdown()
        }
    }

    fun loadAndPlay(
        stream: ResolvedYouTubeStream,
        option: StreamQualityOption?,
        startPositionMs: Long,
        playWhenReady: Boolean = true,
    ) {
        val player = exoPlayer ?: return
        val chosen = option ?: stream.pickDefaultOption() ?: return
        val metadata = MediaMetadata.Builder()
            .setTitle(stream.title)
            .setArtist(stream.channel)
            .setArtworkUri(stream.thumbnailUrl?.let { Uri.parse(it) })
            .build()

        val mediaSource = buildMediaSource(chosen, stream.videoId, metadata)
        player.setMediaSource(mediaSource, startPositionMs.coerceAtLeast(0L))
        player.setPlaybackSpeed(NativePlayerBridge.playbackSpeed.value)
        player.prepare()
        player.playWhenReady = playWhenReady
        syncSnapshot()

        // Fetch SponsorBlock asynchronously without blocking playback startup
        sponsorJob?.cancel()
        if (RemoteConfigManager.activeConfig.browser.sponsorBlockEnabled && !stream.isLive) {
            sponsorJob = serviceScope.launch {
                val segments = SponsorBlockClient.fetchSegments(stream.videoId)
                if (NativePlayerBridge.activeStream.value?.videoId == stream.videoId) {
                    NativePlayerBridge.setSponsorSegments(segments)
                }
            }
        } else {
            NativePlayerBridge.setSponsorSegments(emptyList())
        }
    }

    private fun buildMediaSource(
        option: StreamQualityOption,
        mediaId: String,
        metadata: MediaMetadata,
    ): MediaSource {
        val baseItem = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(option.videoUrl))
            .setMediaMetadata(metadata)
            .apply {
                if (!option.mimeType.isNullOrBlank()) {
                    setMimeType(option.mimeType)
                }
            }
            .build()

        return when {
            option.isHls -> HlsMediaSource.Factory(httpDataSourceFactory).createMediaSource(baseItem)
            option.isDash -> DashMediaSource.Factory(httpDataSourceFactory).createMediaSource(baseItem)
            !option.isMuxed && !option.isAudioOnly && !option.audioUrl.isNullOrBlank() -> {
                val audioItem = MediaItem.Builder()
                    .setMediaId("${mediaId}_audio")
                    .setUri(Uri.parse(option.audioUrl))
                    .build()
                val videoSource = ProgressiveMediaSource.Factory(httpDataSourceFactory).createMediaSource(baseItem)
                val audioSource = ProgressiveMediaSource.Factory(httpDataSourceFactory).createMediaSource(audioItem)
                MergingMediaSource(videoSource, audioSource)
            }
            else -> ProgressiveMediaSource.Factory(httpDataSourceFactory).createMediaSource(baseItem)
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = serviceScope.launch {
            while (isActive) {
                val p = exoPlayer
                if (p != null) {
                    syncSnapshot()
                    if (p.isPlaying && RemoteConfigManager.activeConfig.browser.sponsorBlockEnabled) {
                        NativePlayerBridge.checkSponsorBlockSkip(p.currentPosition)
                    }
                }
                delay(450L)
            }
        }
    }

    private fun syncSnapshot() {
        val p = exoPlayer ?: return
        NativePlayerBridge.updatePlaybackState(
            playing = p.isPlaying,
            buffering = p.playbackState == Player.STATE_BUFFERING,
            position = p.currentPosition,
            duration = p.duration,
            buffered = p.bufferedPosition,
        )
    }

    fun stopAndShutdown() {
        sponsorJob?.cancel()
        progressJob?.cancel()
        runCatching {
            exoPlayer?.stop()
            exoPlayer?.clearMediaItems()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        sponsorJob?.cancel()
        progressJob?.cancel()
        serviceScope.cancel()
        NativePlayerBridge.detachService(this)
        mediaSession?.run {
            runCatching { release() }
        }
        mediaSession = null
        exoPlayer?.run {
            removeListener(playerListener)
            runCatching { release() }
        }
        exoPlayer = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "XPlayHybrid"
        const val ACTION_START_PLAYBACK = "com.xplay.media.hybrid.START"
        private const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
