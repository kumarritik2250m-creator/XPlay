package com.xplay.media.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.os.BatteryManager
import android.util.TypedValue
import android.view.LayoutInflater
import android.view.TextureView
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.ContentCut
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.text.CueGroup
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.xplay.media.R
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.repository.MediaRepository
import com.xplay.media.network.PlayableStreamResult
import com.xplay.media.network.RemoteStreamRegistry
import com.xplay.media.network.SmbDataSourceFactory
import com.xplay.media.playback.AudioEqualizerManager
import com.xplay.media.playback.VideoTrimmer
import com.xplay.media.playback.XPlayRenderersFactory
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.components.shareVideo
import com.xplay.media.ui.music.AudioEqualizerSheet
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SmokedDrawerBorder
import com.xplay.media.ui.theme.SmokedGlassFill
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private enum class ActiveOsd {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
}

/**
 * Lightweight state holder read strictly inside the leaf [PlayerGestureHud] composable
 * so vertical volume/brightness drags and horizontal seek previews never recompose
 * the parent player scope or AndroidView / PlayerView.
 */
@Stable
private class GestureHudState {
    var mode by mutableStateOf(ActiveOsd.NONE)
    var levelFraction by mutableFloatStateOf(0f)
    var percentLabel by mutableStateOf("0%")
    var isBoosted by mutableStateOf(false)
    var isMutedIcon by mutableStateOf(false)
    var seekPreviewMs by mutableLongStateOf(0L)
    var seekDeltaMs by mutableLongStateOf(0L)
}

/**
 * Non-Compose IPC cache preventing redundant AudioManager / LoudnessEnhancer / Window
 * brightness binder calls on every pointer delta pixel.
 */
private class PlayerIpcCache(
    var volumeLevel: Float,
    var lastVolumeStep: Int,
    var lastGainMb: Int = -1,
    var lastGainEnabled: Boolean = false,
    var brightnessLevel: Float,
    var lastAppliedBrightness: Float = -1f,
)

enum class PipCommand {
    PLAY_PAUSE,
    REWIND_10,
    FORWARD_10,
}

data class PipCommandEvent(
    val command: PipCommand,
    val id: Long,
)

@OptIn(UnstableApi::class)
@Composable
fun FullScreenVideoPlayer(
    video: VideoItem,
    repository: MediaRepository,
    userPrefs: UserPrefsEntity,
    isInPipMode: Boolean,
    enterPipOnLaunch: Boolean,
    pipCommandEvent: PipCommandEvent?,
    onPipStateChanged: (isPlaying: Boolean, width: Int, height: Int) -> Unit,
    onEnterPip: (width: Int, height: Int, isPlaying: Boolean) -> Unit,
    onPlayAsAudio: (positionMs: Long) -> Unit,
    onDismiss: () -> Unit,
    folderQueue: List<VideoItem> = emptyList(),
    onPlayPrevVideo: (() -> Unit)? = null,
    onPlayNextVideo: (() -> Unit)? = null,
    onSelectQueueVideo: ((VideoItem) -> Unit)? = null,
    isFavorite: Boolean = false,
    onToggleFavorite: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val accent = XPlayThemeValues.tokens.accent
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxStreamVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    val ffmpegAvailable = remember { XPlayRenderersFactory.isFfmpegAudioAvailable() }
    val isEphemeralMedia = remember(video.contentUri, video.mediaStoreId) {
        video.contentUri.startsWith("file:") || video.mediaStoreId < 0L
    }

    val bookmarks by remember(video.mediaKey) {
        repository.observeBookmarks(video.mediaKey)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    // Active decoder state (live HW <-> SW switch resumes at exact millisecond)
    var activeDecoderMode by remember { mutableStateOf(userPrefs.decoderMode) }
    var decoderResumeMs by remember { mutableLongStateOf(-1L) }

    // Video dimensions for PiP aspect-ratio Rational
    var videoWidth by remember { mutableIntStateOf(video.width.coerceAtLeast(0)) }
    var videoHeight by remember { mutableIntStateOf(video.height.coerceAtLeast(0)) }
    var launchedPipAlready by remember { mutableStateOf(false) }

    // Playback state
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember(video.mediaKey) {
        mutableLongStateOf(
            if (userPrefs.autoResumeEnabled && video.isResumable) video.progressMs else 0L,
        )
    }
    var durationMs by remember(video.mediaKey) { mutableLongStateOf(video.durationMs.coerceAtLeast(0L)) }
    var isSliderDragging by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableLongStateOf(0L) }
    var isMuted by remember { mutableStateOf(false) }
    var preMuteVolume by remember { mutableFloatStateOf(0.5f) }
    var isShuffleEnabled by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }

    // Special tool modes
    var isMirrorMode by remember { mutableStateOf(false) }
    var isNightMode by remember { mutableStateOf(false) }
    var isVrMode by remember { mutableStateOf(false) }
    var vrRightFrame by remember { mutableStateOf<ImageBitmap?>(null) }
    var livePlayerViewRef by remember { mutableStateOf<PlayerView?>(null) }
    var abPointAMs by remember(video.mediaKey) { mutableStateOf<Long?>(null) }
    var abPointBMs by remember(video.mediaKey) { mutableStateOf<Long?>(null) }
    var sleepOption by remember { mutableStateOf(VideoSleepOption.OFF) }
    var sleepRemainingSec by remember { mutableLongStateOf(0L) }

    // Controls & chrome state
    var controlsVisible by remember { mutableStateOf(!enterPipOnLaunch) }
    var isLocked by remember { mutableStateOf(false) }
    var lockHintVisible by remember { mutableStateOf(false) }
    var lastInteractionTick by remember { mutableIntStateOf(0) }
    var aspectMode by remember(userPrefs.fixedScreenRatioEnabled, userPrefs.fixedScreenRatioMode) {
        val target = if (userPrefs.fixedScreenRatioEnabled) userPrefs.fixedScreenRatioMode else userPrefs.defaultAspectMode
        mutableStateOf(
            AspectMode.entries.firstOrNull { it.name == target } ?: AspectMode.FIT,
        )
    }
    var orientationMode by remember(userPrefs.videoOrientationMode) {
        val mapped = when (userPrefs.videoOrientationMode) {
            "LANDSCAPE" -> PlayerOrientationMode.LANDSCAPE
            "PORTRAIT" -> PlayerOrientationMode.PORTRAIT
            else -> PlayerOrientationMode.AUTO
        }
        mutableStateOf(mapped)
    }
    var currentSpeed by remember { mutableFloatStateOf(userPrefs.defaultPlaybackSpeed.coerceIn(0.25f, 3.0f)) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }

    // Drawers / sheets
    var showToolsDrawer by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showAudioTrackSheet by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }
    var showEqualizerSheet by remember { mutableStateOf(false) }
    var showTrimSheet by remember { mutableStateOf(false) }
    var isTrimming by remember { mutableStateOf(false) }
    var trimProgress by remember { mutableFloatStateOf(0f) }
    var showBookmarkSheet by remember { mutableStateOf(false) }
    var showAbRepeatSheet by remember { mutableStateOf(false) }
    var showSleepSheet by remember { mutableStateOf(false) }
    var showEditPlayerSheet by remember { mutableStateOf(false) }
    var showTutorialsSheet by remember { mutableStateOf(false) }
    var showFileInfoSheet by remember { mutableStateOf(false) }

    // Tracks & external subtitle sync
    var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var externalSubtitles by remember { mutableStateOf<List<MediaItem.SubtitleConfiguration>>(emptyList()) }
    var activeExternalSubUri by remember(video.mediaKey) { mutableStateOf<Uri?>(null) }
    var activeExternalSubMime by remember(video.mediaKey) { mutableStateOf<String?>(null) }
    var activeExternalSubLabel by remember(video.mediaKey) { mutableStateOf<String?>(null) }
    var subtitleSyncOffsetMs by remember(video.mediaKey) { mutableIntStateOf(0) }
    var lastTempSubFile by remember { mutableStateOf<File?>(null) }
    var delayedEmbeddedCueText by remember { mutableStateOf<String?>(null) }
    var pendingCueJob by remember { mutableStateOf<Job?>(null) }
    var isCapturingScreenshot by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            pendingCueJob?.cancel()
            SubtitleSyncHelper.cleanupTempSubtitle(lastTempSubFile)
        }
    }

    // Tier 2 Batch 1: Session-local Stats for Nerds toggle + isolated scrub thumbnail extractor
    var showStatsOverlay by remember { mutableStateOf(false) }
    val scrubPreviewState = remember { ScrubPreviewState() }
    val scrubExtractor = remember(context, video.contentUri) {
        VideoScrubThumbnailExtractor(context, video.contentUri, video.durationMs)
    }
    val scrubRequestChannel = remember(scrubExtractor) { Channel<Long>(Channel.CONFLATED) }

    DisposableEffect(scrubExtractor) {
        scrubPreviewState.thumbnail = null
        scrubPreviewState.isVisible = false
        scrubPreviewState.isNetworkStream = scrubExtractor.isNetworkStream
        onDispose {
            scrubRequestChannel.close()
            scrubExtractor.release()
        }
    }

    LaunchedEffect(scrubExtractor, scrubRequestChannel) {
        if (scrubExtractor.isNetworkStream) return@LaunchedEffect
        for (requestedPosMs in scrubRequestChannel) {
            val frame = scrubExtractor.getThumbnail(requestedPosMs)
            if (frame != null) {
                scrubPreviewState.thumbnail = frame
            }
            delay(100L)
        }
    }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var showZoomBadge by remember { mutableStateOf(false) }
    var isPanModeActive by remember { mutableStateOf(false) }
    var panTimeoutJob by remember { mutableStateOf<Job?>(null) }

    // Leaf Gesture HUD state & non-Compose IPC cache (prevents parent / PlayerView recomposition during drags)
    val hudState = remember { GestureHudState() }
    val ipcCache = remember(audioManager, maxStreamVolume) {
        val initialStep = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val initialBright = activity?.window?.attributes?.screenBrightness?.takeIf { it > 0f } ?: 0.55f
        PlayerIpcCache(
            volumeLevel = initialStep.toFloat() / maxStreamVolume.toFloat(),
            lastVolumeStep = initialStep,
            brightnessLevel = initialBright,
            lastAppliedBrightness = activity?.window?.attributes?.screenBrightness?.takeIf { it > 0f } ?: -1f,
        )
    }
    var drawerBrightness by remember { mutableFloatStateOf(ipcCache.brightnessLevel) }
    var doubleTapCueText by remember { mutableStateOf<String?>(null) }
    var doubleTapCueLeft by remember { mutableStateOf(false) }
    var statusBannerText by remember { mutableStateOf<String?>(null) }

    val doubleTapSkipMs = remember(userPrefs.doubleTapSeekSeconds) {
        userPrefs.doubleTapSeekSeconds.coerceIn(5, 30) * 1_000L
    }

    val playerEqManager = remember { AudioEqualizerManager() }
    DisposableEffect(Unit) {
        onDispose { playerEqManager.release() }
    }

    // Create / rebuild ExoPlayer when decoder or SMB transport changes cleanly
    val isSmbStream = video.contentUri.startsWith("smb://", ignoreCase = true)
    val exoPlayer = remember(context, activeDecoderMode, isSmbStream) {
        ExoPlayer.Builder(
            context,
            XPlayRenderersFactory.create(context, decoderMode = activeDecoderMode),
        )
            .apply {
                if (isSmbStream) {
                    setMediaSourceFactory(DefaultMediaSourceFactory(SmbDataSourceFactory()))
                }
            }
            .setSeekBackIncrementMs(doubleTapSkipMs)
            .setSeekForwardIncrementMs(doubleTapSkipMs)
            .build()
            .apply {
                pauseAtEndOfMediaItems = true
            }
    }

    // Single coordinated LoudnessEnhancer instance shared by 200% Volume Boost & Night Mode
    var activeAudioSessionId by remember(exoPlayer) { mutableIntStateOf(exoPlayer.audioSessionId) }
    var loudnessEnhancer by remember { mutableStateOf<LoudnessEnhancer?>(null) }

    DisposableEffect(exoPlayer, activeAudioSessionId) {
        val sessionId = activeAudioSessionId
        val created = if (sessionId > 0) {
            runCatching { LoudnessEnhancer(sessionId) }.getOrNull()
        } else {
            null
        }
        ipcCache.lastGainMb = -1
        ipcCache.lastGainEnabled = false
        loudnessEnhancer = created
        onDispose {
            runCatching { created?.release() }
            if (loudnessEnhancer === created) {
                loudnessEnhancer = null
            }
        }
    }

    fun syncLoudnessEnhancer(
        enh: LoudnessEnhancer?,
        level: Float,
        nightMode: Boolean,
        muted: Boolean,
        boostEnabled: Boolean,
        force: Boolean = false,
    ) {
        val activeEnh = enh ?: return
        val boostAllowed = boostEnabled && !nightMode
        val (targetGainMb, targetEnabled) = when {
            muted -> 0 to false
            nightMode -> 250 to true
            boostAllowed && level > 1.005f -> ((level - 1.0f).coerceIn(0f, 1.0f) * 1200f).toInt() to true
            else -> 0 to false
        }
        val gainChangedEnough = abs(targetGainMb - ipcCache.lastGainMb) >= 50
        val enabledChanged = targetEnabled != ipcCache.lastGainEnabled
        if (force || gainChangedEnough || enabledChanged) {
            runCatching {
                if (force || gainChangedEnough) {
                    activeEnh.setTargetGain(targetGainMb)
                    ipcCache.lastGainMb = targetGainMb
                }
                if (force || enabledChanged) {
                    activeEnh.enabled = targetEnabled
                    ipcCache.lastGainEnabled = targetEnabled
                }
            }
        }
    }

    LaunchedEffect(loudnessEnhancer, isNightMode, isMuted, userPrefs.volumeBoostEnabled) {
        if ((!userPrefs.volumeBoostEnabled || isNightMode) && ipcCache.volumeLevel > 1.0f) {
            ipcCache.volumeLevel = 1.0f
        }
        syncLoudnessEnhancer(
            enh = loudnessEnhancer,
            level = ipcCache.volumeLevel,
            nightMode = isNightMode,
            muted = isMuted,
            boostEnabled = userPrefs.volumeBoostEnabled,
            force = true,
        )
    }

    // Throttled window brightness helper (writes WindowManager attrs only on >= 0.01f delta)
    fun applyWindowBrightness(level: Float) {
        val clamped = level.coerceIn(0.05f, 1.0f)
        ipcCache.brightnessLevel = clamped
        if (ipcCache.lastAppliedBrightness < 0f || abs(clamped - ipcCache.lastAppliedBrightness) >= 0.01f) {
            ipcCache.lastAppliedBrightness = clamped
            activity?.window?.let { win ->
                val lp = win.attributes
                lp.screenBrightness = clamped
                win.attributes = lp
            }
        }
    }

    // Sync shuffle/repeat modes into Media3 (keep paused at end unless user explicitly enables Loop)
    LaunchedEffect(exoPlayer, repeatMode, isShuffleEnabled) {
        exoPlayer.repeatMode = repeatMode
        exoPlayer.pauseAtEndOfMediaItems = repeatMode == Player.REPEAT_MODE_OFF
        exoPlayer.shuffleModeEnabled = isShuffleEnabled
    }

    // VR Side-by-Side live right-eye bitmap sync (~24 fps only while VR mode is enabled)
    LaunchedEffect(isVrMode, livePlayerViewRef, isPlaying) {
        if (!isVrMode) {
            vrRightFrame = null
            return@LaunchedEffect
        }
        while (isVrMode) {
            val tv = livePlayerViewRef?.videoSurfaceView as? TextureView
            if (tv != null && tv.isAvailable && tv.width > 0 && tv.height > 0) {
                val bmp = runCatching {
                    val w = (tv.width / 2).coerceIn(160, 640)
                    val h = (tv.height / 2).coerceIn(90, 360)
                    tv.getBitmap(w, h)
                }.getOrNull()
                if (bmp != null) {
                    vrRightFrame = bmp.asImageBitmap()
                }
            }
            delay(42L)
        }
    }

    // Sleep timer countdown
    LaunchedEffect(sleepOption, video.mediaKey) {
        if (sleepOption == VideoSleepOption.OFF) {
            sleepRemainingSec = 0L
            return@LaunchedEffect
        }
        if (sleepOption.endOfVideo) {
            sleepRemainingSec = 0L
            return@LaunchedEffect
        }
        var secs = sleepOption.minutes * 60L
        sleepRemainingSec = secs
        while (secs > 0L) {
            delay(1_000L)
            secs--
            sleepRemainingSec = secs
        }
        exoPlayer.pause()
        sleepOption = VideoSleepOption.OFF
        statusBannerText = "Sleep timer paused playback"
    }

    // Handle RemoteAction commands from PiP floating window
    LaunchedEffect(pipCommandEvent?.id) {
        val cmd = pipCommandEvent?.command ?: return@LaunchedEffect
        when (cmd) {
            PipCommand.PLAY_PAUSE -> if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            PipCommand.REWIND_10 -> {
                val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                exoPlayer.seekTo(target)
                positionMs = target
            }
            PipCommand.FORWARD_10 -> {
                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                exoPlayer.seekTo(target)
                positionMs = target
            }
        }
    }

    LaunchedEffect(isPlaying, videoWidth, videoHeight) {
        onPipStateChanged(isPlaying, videoWidth, videoHeight)
    }

    fun persistProgress(pos: Long, dur: Long) {
        if (isEphemeralMedia) return
        val safeDur = if (dur > 0L) dur else video.durationMs
        if (safeDur <= 0L) return
        scope.launch(NonCancellable) {
            repository.savePlaybackProgress(
                mediaKey = video.mediaKey,
                mediaStoreId = video.mediaStoreId,
                mediaType = MediaKind.VIDEO,
                contentUri = video.contentUri,
                positionMs = pos.coerceIn(0L, safeDur),
                durationMs = safeDur,
            )
        }
    }

    fun showTransientBanner(text: String) {
        statusBannerText = text
    }

    fun buildRemoteHttpMediaSource(
        primaryItem: MediaItem,
        remoteStream: PlayableStreamResult?,
    ): androidx.media3.exoplayer.source.MediaSource {
        val headers = remoteStream?.httpHeaders.orEmpty()
        val httpFactory = DefaultHttpDataSource.Factory()
            .setAllowCrossProtocolRedirects(true)
            .apply {
                val userAgent = headers.entries.firstOrNull {
                    it.key.equals("User-Agent", ignoreCase = true)
                }?.value
                if (!userAgent.isNullOrBlank()) {
                    setUserAgent(userAgent)
                }
                if (headers.isNotEmpty()) {
                    setDefaultRequestProperties(headers)
                }
            }
        val sourceFactory = DefaultMediaSourceFactory(httpFactory)
        val videoSource = sourceFactory.createMediaSource(primaryItem)
        val splitAudioUrl = remoteStream?.audioUrl?.takeIf {
            it.isNotBlank() && it != video.contentUri
        }
        return if (splitAudioUrl != null) {
            val audioSource = sourceFactory.createMediaSource(MediaItem.fromUri(Uri.parse(splitAudioUrl)))
            MergingMediaSource(videoSource, audioSource)
        } else {
            videoSource
        }
    }

    // Load video (honors decoder rebuild exact millisecond resume, auto-resume, split remote streams & headers)
    LaunchedEffect(exoPlayer, video.contentUri) {
        val resumeMs = when {
            decoderResumeMs >= 0L -> decoderResumeMs.also { decoderResumeMs = -1L }
            video.mediaStoreId < 0L && video.progressMs > 1_500L -> video.progressMs
            userPrefs.autoResumeEnabled && video.isResumable && video.progressMs > 1_500L -> video.progressMs
            else -> 0L
        }
        val isHttpStream = video.contentUri.startsWith("http://", ignoreCase = true) ||
            video.contentUri.startsWith("https://", ignoreCase = true)
        val isHlsStream = isHttpStream && (
            video.mimeType.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true) ||
                video.mimeType.equals("application/vnd.apple.mpegurl", ignoreCase = true) ||
                video.contentUri.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
            )
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(video.contentUri))
            .apply {
                if (isHlsStream) setMimeType(MimeTypes.APPLICATION_M3U8)
            }
            .setSubtitleConfigurations(externalSubtitles)
            .build()
        exoPlayer.volume = if (isMuted) 0f else if (isNightMode) 0.72f else 1f
        if (isHttpStream) {
            val remoteStream = RemoteStreamRegistry.get(video.contentUri)
            val source = buildRemoteHttpMediaSource(mediaItem, remoteStream)
            exoPlayer.setMediaSource(source, resumeMs)
        } else {
            exoPlayer.setMediaItem(mediaItem, resumeMs)
        }
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        if (resumeMs > 1_500L && !enterPipOnLaunch) {
            showTransientBanner("Resumed at ${MediaFormatters.formatTimestamp(resumeMs)}")
        }
    }

    // Update player gain on Mute / Night Mode
    LaunchedEffect(exoPlayer, isMuted, isNightMode) {
        exoPlayer.volume = when {
            isMuted -> 0f
            isNightMode -> 0.72f
            else -> 1f
        }
    }

    fun applyExternalSubtitle(uri: Uri, mimeType: String, label: String, offsetMs: Int) {
        scope.launch {
            val result = SubtitleSyncHelper.writeShiftedSubtitleConfig(
                context = context,
                sourceUri = uri,
                mimeType = mimeType,
                label = label,
                offsetMs = offsetMs.toLong(),
                previousTempFile = lastTempSubFile,
            )
            if (result == null) {
                showTransientBanner("Could not read subtitle file")
                return@launch
            }
            val (tempFile, subtitleConfig) = result
            lastTempSubFile = tempFile
            externalSubtitles = listOf(subtitleConfig)
            val keepPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            val keepPlaying = exoPlayer.playWhenReady
            val isHttpStream = video.contentUri.startsWith("http://", ignoreCase = true) ||
                video.contentUri.startsWith("https://", ignoreCase = true)
            val isHlsStream = isHttpStream && (
                video.mimeType.equals(MimeTypes.APPLICATION_M3U8, ignoreCase = true) ||
                    video.mimeType.equals("application/vnd.apple.mpegurl", ignoreCase = true) ||
                    video.contentUri.substringBefore('?').endsWith(".m3u8", ignoreCase = true)
                )
            val updatedItem = MediaItem.Builder()
                .setUri(Uri.parse(video.contentUri))
                .apply {
                    if (isHlsStream) setMimeType(MimeTypes.APPLICATION_M3U8)
                }
                .setSubtitleConfigurations(listOf(subtitleConfig))
                .build()
            if (isHttpStream) {
                val remoteStream = RemoteStreamRegistry.get(video.contentUri)
                exoPlayer.setMediaSource(buildRemoteHttpMediaSource(updatedItem, remoteStream), keepPosition)
            } else {
                exoPlayer.setMediaItem(updatedItem, keepPosition)
            }
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
            exoPlayer.prepare()
            exoPlayer.playWhenReady = keepPlaying
            if (offsetMs == 0) {
                showTransientBanner("Loaded subtitle: $label")
            } else {
                val sign = if (offsetMs > 0) "+" else ""
                showTransientBanner("Subtitle sync: $sign$offsetMs ms")
            }
        }
    }

    fun takeCleanScreenshot() {
        if (isCapturingScreenshot) return
        scope.launch {
            isCapturingScreenshot = true
            val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
            val result = PlayerScreenshotHelper.captureAndSaveCleanFrame(
                context = context,
                playerView = livePlayerViewRef,
                videoUri = video.contentUri,
                positionMs = pos,
            )
            isCapturingScreenshot = false
            showTransientBanner(result.message)
        }
    }

    // External subtitle SAF picker (.srt / .vtt / .ass / .ssa) with extension validation
    val subtitlePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val label = resolveDisplayName(context, uri)
            val detectedMime = context.contentResolver.getType(uri)
            if (!SubtitleSyncHelper.isSupportedSubtitleFile(label, detectedMime)) {
                showTransientBanner("Select a .srt, .vtt, .ass, or .ssa subtitle file")
                return@rememberLauncherForActivityResult
            }
            val mimeType = resolveSubtitleMimeType(context, uri)
            activeExternalSubUri = uri
            activeExternalSubMime = mimeType
            activeExternalSubLabel = label
            applyExternalSubtitle(uri, mimeType, label, subtitleSyncOffsetMs)
        }
    }

    // Immersive edge-to-edge bars + keep screen on + cleanup
    DisposableEffect(activity) {
        val window = activity?.window
        val previousOrientation = activity?.requestedOrientation
        val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        insetsController?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        insetsController?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            window?.attributes = window?.attributes?.apply {
                screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            insetsController?.show(WindowInsetsCompat.Type.systemBars())
            if (previousOrientation != null) {
                activity.requestedOrientation = previousOrientation
            }
        }
    }

    LaunchedEffect(orientationMode, activity) {
        activity?.requestedOrientation = orientationMode.activityOrientation
    }

    // Lightweight Media3 AnalyticsListener state for Stats for Nerds (zero recompositions while hidden)
    val telemetryState = remember(exoPlayer) { PlayerTelemetryState() }
    LaunchedEffect(video.contentUri) {
        telemetryState.reset()
    }

    // ExoPlayer listener + lifecycle observer + guaranteed save
    DisposableEffect(exoPlayer, lifecycleOwner) {
        val statsListener = createStatsAnalyticsListener(telemetryState)
        exoPlayer.addAnalyticsListener(statsListener)
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
                }
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (audioSessionId > 0) {
                    activeAudioSessionId = audioSessionId
                    playerEqManager.attachToSession(audioSessionId)
                }
            }

            override fun onCues(cueGroup: CueGroup) {
                val delayMs = subtitleSyncOffsetMs
                if (activeExternalSubUri == null && delayMs > 0) {
                    val joined = cueGroup.cues
                        .mapNotNull { it.text?.toString()?.trim()?.takeIf { s -> s.isNotEmpty() } }
                        .joinToString("\n")
                    pendingCueJob?.cancel()
                    pendingCueJob = scope.launch {
                        delay(delayMs.toLong())
                        delayedEmbeddedCueText = joined.ifEmpty { null }
                    }
                } else {
                    pendingCueJob?.cancel()
                    delayedEmbeddedCueText = null
                }
            }

            override fun onVideoSizeChanged(size: VideoSize) {
                if (size.width > 0 && size.height > 0) {
                    videoWidth = size.width
                    videoHeight = size.height
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    if (exoPlayer.duration > 0L) durationMs = exoPlayer.duration
                    if (exoPlayer.audioSessionId > 0) {
                        activeAudioSessionId = exoPlayer.audioSessionId
                        playerEqManager.attachToSession(exoPlayer.audioSessionId)
                    }
                    if (enterPipOnLaunch && !launchedPipAlready) {
                        launchedPipAlready = true
                        onEnterPip(videoWidth, videoHeight, exoPlayer.isPlaying)
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    persistProgress(exoPlayer.duration, exoPlayer.duration)
                    exoPlayer.playWhenReady = false
                    exoPlayer.pause()
                    controlsVisible = true
                    if (sleepOption.endOfVideo) {
                        sleepOption = VideoSleepOption.OFF
                        showTransientBanner("Sleep timer paused at end of video")
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
                if (XPlayRenderersFactory.hasOnlyUnsupportedAudioTracks(tracks)) {
                    showTransientBanner("Audio codec not supported on this device")
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                val msg = error.message.orEmpty().lowercase(Locale.US)
                val isAudioCodecIssue = (
                    error.errorCode == PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED
                    ) && (
                    msg.contains("audio") ||
                        msg.contains("ac3") ||
                        msg.contains("eac3") ||
                        msg.contains("dts") ||
                        msg.contains("truehd") ||
                        msg.contains("mlp") ||
                        msg.contains("flac")
                    )
                playbackError = if (isAudioCodecIssue) {
                    "Audio codec not supported on this device"
                } else {
                    error.localizedMessage ?: "Unable to decode this video file."
                }
                controlsVisible = true
            }
        }
        exoPlayer.addListener(listener)

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
                    val inPipNow = isInPipMode || (activity?.isInPictureInPictureMode == true)
                    if (!inPipNow) exoPlayer.pause()
                }
                Lifecycle.Event.ON_STOP -> {
                    persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
                    exoPlayer.pause()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            val finalPos = exoPlayer.currentPosition
            val finalDur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
            persistProgress(finalPos, finalDur)
            lifecycleOwner.lifecycle.removeObserver(observer)
            exoPlayer.removeAnalyticsListener(statsListener)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(currentSpeed, isSpeedBoostActive, userPrefs.longPressPlaybackSpeed) {
        val effectiveSpeed = if (isSpeedBoostActive) userPrefs.longPressPlaybackSpeed.coerceIn(1.5f, 3.0f) else currentSpeed
        exoPlayer.playbackParameters = PlaybackParameters(effectiveSpeed)
    }

    // Poll playback position, enforce A-B repeat loop, throttle Room resume saves
    LaunchedEffect(exoPlayer, isPlaying, abPointAMs, abPointBMs) {
        var elapsedTicks = 0
        while (true) {
            val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
            if (!isSliderDragging) {
                positionMs = cur
            }
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            val a = abPointAMs
            val b = abPointBMs
            if (a != null && b != null && b > a + 500L && cur >= b && !isSliderDragging) {
                exoPlayer.seekTo(a)
                positionMs = a
            }
            if (isPlaying && elapsedTicks >= 6) {
                persistProgress(cur, exoPlayer.duration)
                elapsedTicks = 0
            } else {
                elapsedTicks++
            }
            delay(500L)
        }
    }

    val anyModalOpen = showToolsDrawer || showSpeedSheet || showSubtitleSheet ||
        showAudioTrackSheet || showQueueSheet || showEqualizerSheet || showTrimSheet ||
        showBookmarkSheet || showAbRepeatSheet || showSleepSheet || showEditPlayerSheet ||
        showTutorialsSheet || showFileInfoSheet

    LaunchedEffect(controlsVisible, isPlaying, isLocked, anyModalOpen, lastInteractionTick) {
        if (controlsVisible && isPlaying && !isLocked && !anyModalOpen) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    LaunchedEffect(lockHintVisible) {
        if (lockHintVisible) {
            delay(2_600L)
            lockHintVisible = false
        }
    }
    LaunchedEffect(statusBannerText) {
        if (statusBannerText != null) {
            delay(2_100L)
            statusBannerText = null
        }
    }
    LaunchedEffect(doubleTapCueText) {
        if (doubleTapCueText != null) {
            delay(750L)
            doubleTapCueText = null
        }
    }
    LaunchedEffect(showZoomBadge) {
        if (showZoomBadge) {
            delay(1_100L)
            showZoomBadge = false
        }
    }

    BackHandler {
        when {
            showTrimSheet && !isTrimming -> showTrimSheet = false
            showBookmarkSheet -> showBookmarkSheet = false
            showAbRepeatSheet -> showAbRepeatSheet = false
            showSleepSheet -> showSleepSheet = false
            showEditPlayerSheet -> showEditPlayerSheet = false
            showTutorialsSheet -> showTutorialsSheet = false
            showFileInfoSheet -> showFileInfoSheet = false
            showEqualizerSheet -> showEqualizerSheet = false
            showQueueSheet -> showQueueSheet = false
            showAudioTrackSheet -> showAudioTrackSheet = false
            showSubtitleSheet -> showSubtitleSheet = false
            showSpeedSheet -> showSpeedSheet = false
            showToolsDrawer -> showToolsDrawer = false
            isLocked -> lockHintVisible = true
            else -> {
                val finalPos = exoPlayer.currentPosition
                val finalDur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                scope.launch {
                    withContext(NonCancellable) {
                        val safeDur = if (finalDur > 0L) finalDur else video.durationMs
                        if (safeDur > 0L && !isEphemeralMedia) {
                            repository.savePlaybackProgress(
                                mediaKey = video.mediaKey,
                                mediaStoreId = video.mediaStoreId,
                                mediaType = MediaKind.VIDEO,
                                contentUri = video.contentUri,
                                positionMs = finalPos.coerceIn(0L, safeDur),
                                durationMs = safeDur,
                            )
                        }
                    }
                    onDismiss()
                }
            }
        }
    }

    val audioOptions = remember(currentTracks) {
        extractTrackOptions(currentTracks, C.TRACK_TYPE_AUDIO, includeOffOption = false)
    }
    val subtitleOptions = remember(currentTracks) {
        extractTrackOptions(currentTracks, C.TRACK_TYPE_TEXT, includeOffOption = true)
    }
    val techInfo = remember(currentTracks) {
        var vCodec: String? = null
        var aCodec: String? = null
        var fps: Float? = null
        var totalBitrate = 0
        currentTracks.groups.forEach { group ->
            for (i in 0 until group.length) {
                if (!group.isTrackSelected(i)) continue
                val f = group.getTrackFormat(i)
                if (group.type == C.TRACK_TYPE_VIDEO) {
                    vCodec = f.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
                    if (f.frameRate > 0f) fps = f.frameRate
                    if (f.bitrate > 0) totalBitrate += f.bitrate
                } else if (group.type == C.TRACK_TYPE_AUDIO) {
                    aCodec = f.sampleMimeType?.substringAfter('/')?.uppercase(Locale.US)
                    if (f.bitrate > 0) totalBitrate += f.bitrate
                }
            }
        }
        Triple(vCodec to aCodec, fps, if (totalBitrate > 0) totalBitrate / 1000 else null)
    }

    val sleepBadgeLabel = remember(sleepOption, sleepRemainingSec) {
        when {
            sleepOption == VideoSleepOption.OFF -> null
            sleepOption.endOfVideo -> "End"
            sleepRemainingSec >= 60L -> "${(sleepRemainingSec + 59L) / 60L}m"
            else -> "${sleepRemainingSec}s"
        }
    }

    var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var lastTapOnLeft by remember { mutableStateOf(false) }

    val latestIsLocked by rememberUpdatedState(isLocked)
    val latestDurationMs by rememberUpdatedState(durationMs)
    val latestGesturesEnabled by rememberUpdatedState(userPrefs.gestureOperationEnabled)
    val latestZoomEnabled by rememberUpdatedState(userPrefs.zoomAndPanEnabled)
    val latestDoubleTapEnabled by rememberUpdatedState(userPrefs.doubleTapSeekEnabled)
    val latestDoubleTapSeconds by rememberUpdatedState(userPrefs.doubleTapSeekSeconds.coerceIn(5, 30))
    val latestLongPressEnabled by rememberUpdatedState(userPrefs.longPressSpeedEnabled)
    val latestLongPressVibration by rememberUpdatedState(userPrefs.longPressVibration)
    val latestVrMode by rememberUpdatedState(isVrMode)
    val latestIsMuted by rememberUpdatedState(isMuted)
    val latestIsNightMode by rememberUpdatedState(isNightMode)
    val latestVolumeBoostEnabled by rememberUpdatedState(userPrefs.volumeBoostEnabled)
    val latestVolumeBoostAllowed by rememberUpdatedState(userPrefs.volumeBoostEnabled && !isNightMode)
    val latestLoudnessEnhancer by rememberUpdatedState(loudnessEnhancer)
    val isUsingEmbeddedDelay = activeExternalSubUri == null && subtitleSyncOffsetMs > 0

    val subtitleTextColor = remember(userPrefs.subtitleColorHex) {
        runCatching { AndroidColor.parseColor(userPrefs.subtitleColorHex) }
            .getOrDefault(AndroidColor.WHITE)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Video Surface (TextureView so Mirror Mode & VR SBS work reliably on all devices)
        Row(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .then(
                        if (isVrMode) {
                            Modifier
                                .padding(horizontal = 4.dp, vertical = 12.dp)
                                .clip(RoundedCornerShape(28.dp))
                                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                        } else {
                            Modifier
                        },
                    )
                    .graphicsLayer {
                        scaleX = zoomScale * if (isMirrorMode) -1f else 1f
                        scaleY = zoomScale
                        translationX = panX
                        translationY = panY
                    },
                contentAlignment = Alignment.Center,
            ) {
                val fixedRatio = aspectMode.fixedRatio
                val viewModifier = if (fixedRatio != null && !isVrMode) {
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(fixedRatio)
                } else {
                    Modifier.fillMaxSize()
                }

                AndroidView(
                    factory = { ctx ->
                        val inflated = LayoutInflater.from(ctx)
                            .inflate(R.layout.xplay_player_view, null, false) as PlayerView
                        inflated.apply {
                            useController = false
                            keepScreenOn = true
                            resizeMode = aspectMode.resizeMode
                            player = exoPlayer
                            applySubtitleStyle(this, userPrefs, subtitleTextColor, isUsingEmbeddedDelay)
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            livePlayerViewRef = this
                        }
                    },
                    update = { view ->
                        livePlayerViewRef = view
                        if (view.player !== exoPlayer) view.player = exoPlayer
                        if (view.resizeMode != aspectMode.resizeMode) {
                            view.resizeMode = aspectMode.resizeMode
                        }
                        applySubtitleStyle(view, userPrefs, subtitleTextColor, isUsingEmbeddedDelay)
                    },
                    modifier = viewModifier,
                )
            }

            if (isVrMode) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .padding(horizontal = 4.dp, vertical = 12.dp)
                        .clip(RoundedCornerShape(28.dp))
                        .background(Color.Black)
                        .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(28.dp))
                        .graphicsLayer {
                            scaleX = zoomScale * if (isMirrorMode) -1f else 1f
                            scaleY = zoomScale
                            translationX = panX
                            translationY = panY
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    vrRightFrame?.let { frame ->
                        Image(
                            bitmap = frame,
                            contentDescription = "VR Right Eye",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // Delayed embedded subtitle Compose overlay (used when positive delay > 0ms is set on embedded track)
        if (isUsingEmbeddedDelay && !delayedEmbeddedCueText.isNullOrEmpty() && !isInPipMode) {
            val bgColor = Color.Black.copy(alpha = userPrefs.subtitleBgOpacity.coerceIn(0f, 0.9f))
            val textColor = Color(subtitleTextColor)
            val bottomFraction = userPrefs.subtitleBottomMarginFraction.coerceIn(0.04f, 0.40f)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(bgColor)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = delayedEmbeddedCueText.orEmpty(),
                            color = textColor,
                            fontSize = userPrefs.subtitleFontSizeSp.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(modifier = Modifier.fillMaxHeight(bottomFraction))
                }
            }
        }

        // Night Mode warm low-glare dimming overlay
        if (isNightMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x52180C03)),
            )
        }

        // Unified single-layer PLAYit Gesture Surface
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val widthPx = size.width.toFloat().coerceAtLeast(1f)
                        val heightPx = size.height.toFloat().coerceAtLeast(1f)
                        val touchSlop = viewConfiguration.touchSlop

                        val startX = firstDown.position.x
                        var cumulativeDx = 0f
                        var cumulativeDy = 0f
                        var isDragging = false
                        var isPinching = false
                        var isPanning = false
                        var didPinchOrPan = false
                        var dragMode = ActiveOsd.NONE
                        val startBrightness = ipcCache.brightnessLevel
                        val startVolume = ipcCache.volumeLevel
                        val startSeekPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        var boostStarted = false

                        val longPressJob = if (!latestIsLocked && latestLongPressEnabled && !latestVrMode && !isPanModeActive) {
                            scope.launch {
                                delay(380L)
                                if (!isDragging && !isPinching && !isPanning && !isPanModeActive &&
                                    dragMode == ActiveOsd.NONE && !latestIsLocked
                                ) {
                                    boostStarted = true
                                    isSpeedBoostActive = true
                                    hudState.mode = ActiveOsd.NONE
                                    hudState.seekPreviewMs = 0L
                                    hudState.seekDeltaMs = 0L
                                    if (latestLongPressVibration) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    }
                                }
                            }
                        } else {
                            null
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }

                                if (pressedCount >= 2 && !latestIsLocked && (latestZoomEnabled || latestVrMode)) {
                                    isPinching = true
                                    isPanning = false
                                    isDragging = false
                                    dragMode = ActiveOsd.NONE
                                    boostStarted = false
                                    isSpeedBoostActive = false
                                    longPressJob?.cancel()
                                    hudState.mode = ActiveOsd.NONE
                                    hudState.seekPreviewMs = 0L
                                    hudState.seekDeltaMs = 0L
                                    didPinchOrPan = true
                                    panTimeoutJob?.cancel()
                                    isPanModeActive = true
                                    val zoomChange = event.calculateZoom()
                                    if (abs(zoomChange - 1f) > 0.005f) {
                                        zoomScale = (zoomScale * zoomChange).coerceIn(1f, 3.2f)
                                        if (zoomScale <= 1.01f) {
                                            panX = 0f
                                            panY = 0f
                                        }
                                        showZoomBadge = true
                                    }
                                    event.changes.forEach { it.consume() }
                                    continue
                                }

                                if (boostStarted || isSpeedBoostActive) {
                                    val boostChange = event.changes.firstOrNull { it.id == firstDown.id } ?: break
                                    if (!boostChange.pressed) break
                                    isDragging = false
                                    dragMode = ActiveOsd.NONE
                                    hudState.mode = ActiveOsd.NONE
                                    hudState.seekPreviewMs = 0L
                                    hudState.seekDeltaMs = 0L
                                    event.changes.forEach { it.consume() }
                                    continue
                                }

                                val change = event.changes.firstOrNull { it.id == firstDown.id } ?: break
                                if (!change.pressed) break

                                if (isPinching) {
                                    change.consume()
                                    continue
                                }

                                val dx = change.position.x - change.previousPosition.x
                                val dy = change.position.y - change.previousPosition.y
                                cumulativeDx += dx
                                cumulativeDy += dy

                                if (!latestIsLocked && isPanModeActive &&
                                    (isPanning || abs(cumulativeDx) > touchSlop || abs(cumulativeDy) > touchSlop)
                                ) {
                                    isPanning = true
                                    isDragging = true
                                    dragMode = ActiveOsd.NONE
                                    longPressJob?.cancel()
                                    didPinchOrPan = true
                                    panTimeoutJob?.cancel()
                                    isPanModeActive = true
                                    if (zoomScale > 1.01f) {
                                        val maxPanX = (widthPx * (zoomScale - 1f)) / 2f
                                        val maxPanY = (heightPx * (zoomScale - 1f)) / 2f
                                        panX = (panX + dx).coerceIn(-maxPanX, maxPanX)
                                        panY = (panY + dy).coerceIn(-maxPanY, maxPanY)
                                    }
                                    change.consume()
                                    continue
                                }

                                if (!latestIsLocked && latestGesturesEnabled && !isDragging && !isPanModeActive &&
                                    (abs(cumulativeDx) > touchSlop * 1.4f || abs(cumulativeDy) > touchSlop * 1.4f)
                                ) {
                                    isDragging = true
                                    longPressJob?.cancel()
                                    dragMode = if (abs(cumulativeDx) > abs(cumulativeDy)) {
                                        ActiveOsd.SEEK
                                    } else if (startX < widthPx / 2f) {
                                        ActiveOsd.BRIGHTNESS
                                    } else {
                                        ActiveOsd.VOLUME
                                    }
                                }

                                if (isDragging && !latestIsLocked && !boostStarted && !isSpeedBoostActive && !isPanModeActive) {
                                    when (dragMode) {
                                        ActiveOsd.BRIGHTNESS -> {
                                            val delta = (-cumulativeDy) / (heightPx * 0.65f)
                                            applyWindowBrightness(startBrightness + delta)
                                            val b = ipcCache.brightnessLevel
                                            hudState.levelFraction = b.coerceIn(0f, 1f)
                                            hudState.percentLabel = "${(b * 100f).toInt()}%"
                                            hudState.isBoosted = false
                                            hudState.isMutedIcon = false
                                            hudState.mode = ActiveOsd.BRIGHTNESS
                                        }
                                        ActiveOsd.VOLUME -> {
                                            val maxVol = if (latestVolumeBoostAllowed) 2.0f else 1.0f
                                            val delta = (-cumulativeDy) / (heightPx * 0.55f) * (if (maxVol > 1f) 1.6f else 1.0f)
                                            val next = (startVolume + delta).coerceIn(0f, maxVol)
                                            ipcCache.volumeLevel = next
                                            val unmuting = next > 0.01f && latestIsMuted
                                            if (unmuting) {
                                                isMuted = false
                                            }
                                            val sysFrac = next.coerceIn(0f, 1f)
                                            val step = (sysFrac * maxStreamVolume).toInt().coerceIn(0, maxStreamVolume)
                                            if (step != ipcCache.lastVolumeStep) {
                                                ipcCache.lastVolumeStep = step
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, step, 0)
                                            }
                                            syncLoudnessEnhancer(
                                                enh = latestLoudnessEnhancer,
                                                level = next,
                                                nightMode = latestIsNightMode,
                                                muted = if (unmuting) false else latestIsMuted,
                                                boostEnabled = latestVolumeBoostEnabled,
                                            )
                                            val pct = (next * 100f).toInt()
                                            val boosted = pct > 100
                                            hudState.levelFraction = if (boosted) (next / 2.0f).coerceIn(0f, 1f) else next.coerceIn(0f, 1f)
                                            hudState.percentLabel = if (boosted) "Boost $pct%" else "$pct%"
                                            hudState.isBoosted = boosted
                                            hudState.isMutedIcon = next <= 0.01f
                                            hudState.mode = ActiveOsd.VOLUME
                                        }
                                        ActiveOsd.SEEK -> {
                                            val dur = latestDurationMs.coerceAtLeast(1L)
                                            val rangeMs = minOf(90_000L, dur)
                                            val deltaMs = ((cumulativeDx / widthPx) * rangeMs).toLong()
                                            val target = (startSeekPos + deltaMs).coerceIn(0L, dur)
                                            hudState.seekPreviewMs = target
                                            hudState.seekDeltaMs = target - startSeekPos
                                            hudState.mode = ActiveOsd.SEEK
                                        }
                                        ActiveOsd.NONE -> Unit
                                    }
                                    change.consume()
                                }
                            }
                        } finally {
                            longPressJob?.cancel()
                            if (boostStarted || isSpeedBoostActive) {
                                isSpeedBoostActive = false
                                hudState.mode = ActiveOsd.NONE
                                hudState.seekPreviewMs = 0L
                                hudState.seekDeltaMs = 0L
                                lastInteractionTick++
                            }
                            if (didPinchOrPan) {
                                panTimeoutJob?.cancel()
                                panTimeoutJob = scope.launch {
                                    delay(2_000L)
                                    isPanModeActive = false
                                    isSpeedBoostActive = false
                                    hudState.mode = ActiveOsd.NONE
                                    hudState.seekPreviewMs = 0L
                                    hudState.seekDeltaMs = 0L
                                }
                            }
                            if (dragMode != ActiveOsd.NONE && dragMode != ActiveOsd.SEEK) {
                                hudState.mode = ActiveOsd.NONE
                            }
                        }

                        if (boostStarted) {
                            hudState.mode = ActiveOsd.NONE
                            hudState.seekPreviewMs = 0L
                            hudState.seekDeltaMs = 0L
                            isDragging = false
                            dragMode = ActiveOsd.NONE
                            return@awaitEachGesture
                        }

                        if (!didPinchOrPan && isDragging && dragMode == ActiveOsd.SEEK && !latestIsLocked) {
                            val targetPos = hudState.seekPreviewMs
                            hudState.mode = ActiveOsd.NONE
                            exoPlayer.seekTo(targetPos)
                            positionMs = targetPos
                            persistProgress(targetPos, latestDurationMs)
                        } else if (dragMode != ActiveOsd.NONE) {
                            hudState.mode = ActiveOsd.NONE
                        }
                        if (isDragging || isPinching || isPanning) {
                            lastInteractionTick++
                            return@awaitEachGesture
                        }

                        if (!boostStarted) {
                            if (latestIsLocked) {
                                lockHintVisible = !lockHintVisible
                            } else {
                                val inLeftZone = startX < widthPx * 0.35f
                                val inRightZone = startX > widthPx * 0.65f
                                if (!latestDoubleTapEnabled || (!inLeftZone && !inRightZone)) {
                                    // Instant center-30% tap toggle with zero double-tap delay
                                    pendingSingleTapJob?.cancel()
                                    lastTapTimeMs = 0L
                                    controlsVisible = !controlsVisible
                                    lastInteractionTick++
                                } else {
                                    val now = System.currentTimeMillis()
                                    val tappedLeft = inLeftZone
                                    if (now - lastTapTimeMs < 260L && tappedLeft == lastTapOnLeft) {
                                        pendingSingleTapJob?.cancel()
                                        lastTapTimeMs = 0L
                                        val skipMs = latestDoubleTapSeconds * 1_000L
                                        val delta = if (tappedLeft) -skipMs else skipMs
                                        val target = (exoPlayer.currentPosition + delta)
                                            .coerceIn(0L, latestDurationMs.coerceAtLeast(0L))
                                        exoPlayer.seekTo(target)
                                        positionMs = target
                                        doubleTapCueLeft = tappedLeft
                                        doubleTapCueText = if (tappedLeft) "-${latestDoubleTapSeconds}s" else "+${latestDoubleTapSeconds}s"
                                        lastInteractionTick++
                                    } else {
                                        lastTapTimeMs = now
                                        lastTapOnLeft = tappedLeft
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = scope.launch {
                                            delay(240L)
                                            controlsVisible = !controlsVisible
                                            lastInteractionTick++
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
        )

        // Buffering spinner
        if (isBuffering && playbackError == null) {
            CircularProgressIndicator(
                color = accent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
            )
        }

        // VR quick Reset / Exit pills when active
        if (isVrMode && !isInPipMode) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(top = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SmokedPillButton(
                    label = "Reset VR",
                    onClick = {
                        zoomScale = 1f
                        panX = 0f
                        panY = 0f
                    },
                    height = 34.dp,
                )
                SmokedPillButton(
                    label = "Exit VR",
                    onClick = {
                        isVrMode = false
                        zoomScale = 1f
                        panX = 0f
                        panY = 0f
                    },
                    height = 34.dp,
                )
            }
        }

        // Live Battery & Time overlay when controls are hidden
        if (userPrefs.displayBatteryAndTime && !controlsVisible && !isInPipMode) {
            val batteryPercent = remember(positionMs / 30_000L) {
                runCatching {
                    val bm = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
                    bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
                }.getOrDefault(0)
            }
            val clockText = remember(positionMs / 15_000L) {
                SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 14.dp, end = 18.dp)
                    .clip(CircleShape)
                    .background(SmokedGlassFill)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(clockText, color = PrimaryWhite, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                Text("$batteryPercent%", color = TextSecondary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
            }
        }

        // Top-center Hold Boost speed pill
        AnimatedVisibility(
            visible = isSpeedBoostActive,
            enter = fadeIn(tween(120, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(140, easing = XPlayEaseOutStrong)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(SmokedGlassFill)
                    .border(1.dp, SmokedDrawerBorder, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(Icons.Outlined.FastForward, "Speed boost", tint = accent, modifier = Modifier.size(16.dp))
                Text(
                    text = String.format(Locale.US, "%.1f× Speed", userPrefs.longPressPlaybackSpeed.coerceIn(1.5f, 3.0f)),
                    color = PrimaryWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Transient status banner
        AnimatedVisibility(
            visible = statusBannerText != null && !isSpeedBoostActive,
            enter = fadeIn(tween(160, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(220, easing = XPlayEaseOutStrong)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 72.dp),
        ) {
            statusBannerText?.let { text ->
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SmokedGlassFill)
                        .border(1.dp, SmokedDrawerBorder, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(text = text, color = PrimaryWhite, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
        }

        // Pinch zoom percentage badge
        AnimatedVisibility(
            visible = showZoomBadge,
            enter = fadeIn(tween(120)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 24.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(SmokedGlassFill)
                    .border(1.dp, SmokedDrawerBorder, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = String.format(Locale.US, "%.1f×", zoomScale),
                    color = PrimaryWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Double-tap skip cue
        AnimatedVisibility(
            visible = doubleTapCueText != null,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(260)),
            modifier = Modifier
                .align(if (doubleTapCueLeft) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 44.dp),
        ) {
            doubleTapCueText?.let { cue ->
                Column(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(SmokedGlassFill)
                        .border(1.dp, SmokedDrawerBorder, CircleShape)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = if (doubleTapCueLeft) Icons.Outlined.Replay10 else Icons.Outlined.Forward10,
                        contentDescription = cue,
                        tint = PrimaryWhite,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(cue, color = PrimaryWhite, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Isolated leaf Gesture HUD (Brightness / Volume / Seek Preview) so drags never recompose PlayerView
        PlayerGestureHud(
            hudState = hudState,
            durationMs = durationMs,
            accent = accent,
            modifier = Modifier.fillMaxSize(),
        )

        // Screen Lock Floating Unlock Pill
        AnimatedVisibility(
            visible = isLocked && lockHintVisible,
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(220)),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .displayCutoutPadding()
                .padding(start = 24.dp),
        ) {
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .pressScale(interaction, pressedScale = 0.94f)
                    .clip(CircleShape)
                    .background(SmokedGlassFill)
                    .border(1.dp, SmokedDrawerBorder, CircleShape)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = {
                            isLocked = false
                            controlsVisible = true
                            lastInteractionTick++
                        },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(Icons.Outlined.LockOpen, "Unlock screen", tint = PrimaryWhite, modifier = Modifier.size(18.dp))
                Text("Unlock", color = PrimaryWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Playback Error Recovery Card
        playbackError?.let { message ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SurfaceGlass)
                    .border(1.dp, BorderGlassControl, RoundedCornerShape(18.dp))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Playback error", color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(message, color = PrimaryWhite, fontSize = 14.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            runCatching {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(Uri.parse(video.contentUri), video.mimeType)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "Open externally"))
                            }
                        },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryWhite,
                            contentColor = OnPrimaryBlack,
                        ),
                    ) {
                        Text("Open externally", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    }
                    Button(
                        onClick = onDismiss,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SurfaceGlassControl,
                            contentColor = PrimaryWhite,
                        ),
                    ) {
                        Text("Close", fontSize = 13.sp)
                    }
                }
            }
        }

        // ============================================================
        // Main Smoked-Glass Overlay matching design_refs/08_video_player.png
        // Permanently composed & animated strictly on GPU via graphicsLayer (zero mount/unmount jank).
        // ============================================================
        val overlayTargetVisible = controlsVisible && !isLocked && !isInPipMode
        val controlsAlpha by animateFloatAsState(
            targetValue = if (overlayTargetVisible) 1f else 0f,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
            label = "controlsAlpha",
        )
        val overlayInteractive = overlayTargetVisible && controlsAlpha >= 0.05f
        val density = LocalDensity.current
        val topSlidePx = remember(density) { with(density) { 18.dp.toPx() } }
        val sideSlidePx = remember(density) { with(density) { 14.dp.toPx() } }

        Box(modifier = Modifier.fillMaxSize()) {
            // Top scrim + bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .graphicsLayer {
                        alpha = controlsAlpha
                        translationY = -topSlidePx * (1f - controlsAlpha)
                    }
                    .background(
                        Brush.verticalGradient(listOf(Color(0xD409090B), Color.Transparent)),
                    )
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                SmokedCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    enabled = overlayInteractive,
                    onClick = {
                        persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
                        onDismiss()
                    },
                    visualSize = 42.dp,
                )
                Text(
                    text = video.displayName.ifBlank { video.title },
                    color = PrimaryWhite,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 6.dp),
                )
                if (userPrefs.playerShowSubtitleButton) {
                    SmokedCircleButton(
                        icon = Icons.Outlined.ClosedCaption,
                        contentDescription = "Subtitles",
                        enabled = overlayInteractive,
                        onClick = {
                            showSubtitleSheet = true
                            lastInteractionTick++
                        },
                        visualSize = 42.dp,
                        iconSize = 20.dp,
                    )
                }
                if (userPrefs.playerShowAudioButton) {
                    SmokedCircleButton(
                        icon = Icons.Outlined.Headphones,
                        contentDescription = "Play as background audio",
                        enabled = overlayInteractive,
                        onClick = {
                            val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                            persistProgress(currentPos, exoPlayer.duration)
                            onPlayAsAudio(currentPos)
                        },
                        visualSize = 42.dp,
                        iconSize = 20.dp,
                    )
                }
                if (userPrefs.playerShowQueueButton) {
                    SmokedCircleButton(
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = "Queue",
                        enabled = overlayInteractive,
                        onClick = {
                            showQueueSheet = true
                            lastInteractionTick++
                        },
                        visualSize = 42.dp,
                        iconSize = 22.dp,
                    )
                }
                SmokedCircleButton(
                    icon = Icons.Outlined.MoreVert,
                    contentDescription = "More tools",
                    enabled = overlayInteractive,
                    onClick = {
                        drawerBrightness = ipcCache.brightnessLevel
                        showToolsDrawer = true
                        lastInteractionTick++
                    },
                    visualSize = 42.dp,
                    iconSize = 20.dp,
                )
            }

            // Left vertical edge: Mute + Lock
            if (userPrefs.playerShowMuteButton || userPrefs.playerShowLockButton) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .graphicsLayer {
                            alpha = controlsAlpha
                            translationX = -sideSlidePx * (1f - controlsAlpha)
                        }
                        .displayCutoutPadding()
                        .padding(start = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (userPrefs.playerShowMuteButton) {
                        SmokedCircleButton(
                            icon = if (isMuted) Icons.AutoMirrored.Rounded.VolumeOff else Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = if (isMuted) "Unmute" else "Mute",
                            isActive = isMuted,
                            enabled = overlayInteractive,
                            onClick = {
                                if (!isMuted) {
                                    preMuteVolume = ipcCache.volumeLevel
                                    isMuted = true
                                } else {
                                    isMuted = false
                                    ipcCache.volumeLevel = preMuteVolume
                                }
                                lastInteractionTick++
                            },
                            visualSize = 44.dp,
                            iconSize = 20.dp,
                        )
                    }
                    if (userPrefs.playerShowLockButton) {
                        SmokedCircleButton(
                            icon = Icons.Outlined.Lock,
                            contentDescription = "Lock screen controls",
                            enabled = overlayInteractive,
                            onClick = {
                                isLocked = true
                                controlsVisible = false
                                lockHintVisible = true
                            },
                            visualSize = 44.dp,
                            iconSize = 20.dp,
                        )
                    }
                }
            }

            // Right vertical edge: Cut + Rotate Screen + optional Clean Screenshot
            if (userPrefs.playerShowCutButton || userPrefs.playerShowRotateButton || userPrefs.playerShowScreenshotButton) {
                Column(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .graphicsLayer {
                            alpha = controlsAlpha
                            translationX = sideSlidePx * (1f - controlsAlpha)
                        }
                        .displayCutoutPadding()
                        .padding(end = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (userPrefs.playerShowCutButton) {
                        SmokedCircleButton(
                            icon = Icons.Outlined.ContentCut,
                            contentDescription = "Cut video",
                            enabled = overlayInteractive,
                            onClick = {
                                showTrimSheet = true
                                lastInteractionTick++
                            },
                            visualSize = 44.dp,
                            iconSize = 20.dp,
                        )
                    }
                    if (userPrefs.playerShowRotateButton) {
                        SmokedCircleButton(
                            icon = Icons.Outlined.ScreenRotation,
                            contentDescription = "Rotate screen (${orientationMode.label})",
                            enabled = overlayInteractive,
                            onClick = {
                                orientationMode = orientationMode.next()
                                showTransientBanner("Orientation: ${orientationMode.label}")
                                lastInteractionTick++
                            },
                            visualSize = 44.dp,
                            iconSize = 20.dp,
                        )
                    }
                    if (userPrefs.playerShowScreenshotButton) {
                        SmokedCircleButton(
                            icon = Icons.Outlined.PhotoCamera,
                            contentDescription = "Take clean screenshot",
                            enabled = overlayInteractive,
                            onClick = {
                                takeCleanScreenshot()
                                lastInteractionTick++
                            },
                            visualSize = 44.dp,
                            iconSize = 20.dp,
                        )
                    }
                }
            }

            // Bottom scrim + timeline + main playback controls row
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .graphicsLayer {
                        alpha = controlsAlpha
                        translationY = topSlidePx * (1f - controlsAlpha)
                    }
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xDC09090B))),
                    )
                    .navigationBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val displayedPos = if (isSliderDragging) sliderDragMs else positionMs
                val safeDuration = durationMs.coerceAtLeast(1L)
                val remaining = (durationMs - displayedPos).coerceAtLeast(0L)

                // Isolated leaf 16:9 scrub thumbnail preview (or timestamp-only pill for network streams)
                VideoScrubPreviewOverlay(
                    state = scrubPreviewState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 36.dp),
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = MediaFormatters.formatTimestamp(displayedPos),
                        color = PrimaryWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(28.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Slider(
                            value = (displayedPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                            enabled = overlayInteractive,
                            onValueChange = { frac ->
                                val clampedFrac = frac.coerceIn(0f, 1f)
                                val targetMs = (clampedFrac * safeDuration).toLong()
                                isSliderDragging = true
                                sliderDragMs = targetMs
                                scrubPreviewState.isNetworkStream = scrubExtractor.isNetworkStream
                                scrubPreviewState.fraction = clampedFrac
                                scrubPreviewState.positionMs = targetMs
                                scrubPreviewState.isVisible = true
                                if (!scrubExtractor.isNetworkStream) {
                                    scrubRequestChannel.trySend(targetMs)
                                }
                                lastInteractionTick++
                            },
                            onValueChangeFinished = {
                                scrubPreviewState.isVisible = false
                                isSliderDragging = false
                                exoPlayer.seekTo(sliderDragMs)
                                positionMs = sliderDragMs
                                persistProgress(sliderDragMs, durationMs)
                                lastInteractionTick++
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = PrimaryWhite,
                                activeTrackColor = accent,
                                inactiveTrackColor = ProgressTrack,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        // Subtle Bookmark & A/B Repeat markers on timeline
                        if (durationMs > 0L) {
                            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                                Box(modifier = Modifier.fillMaxWidth().height(10.dp)) {
                                    bookmarks.forEach { bm ->
                                        val frac = (bm.positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .fillMaxWidth(frac.coerceAtLeast(0.001f)),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .size(width = 2.dp, height = 7.dp)
                                                    .background(PrimaryWhite.copy(alpha = 0.85f)),
                                            )
                                        }
                                    }
                                    abPointAMs?.let { a ->
                                        val frac = (a.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .fillMaxWidth(frac.coerceAtLeast(0.001f)),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .size(width = 2.5.dp, height = 9.dp)
                                                    .background(Color(0xFF38BDF8)),
                                            )
                                        }
                                    }
                                    abPointBMs?.let { b ->
                                        val frac = (b.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.CenterStart)
                                                .fillMaxWidth(frac.coerceAtLeast(0.001f)),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.CenterEnd)
                                                    .size(width = 2.5.dp, height = 9.dp)
                                                    .background(Color(0xFFF59E0B)),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = formatRemainingNegative(remaining),
                        color = PrimaryWhite,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }

                // Bottom controls row matching 08_video_player.png: Previous | Play/Pause | Next
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SmokedCircleButton(
                        icon = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous video",
                        enabled = overlayInteractive,
                        onClick = {
                            if (onPlayPrevVideo != null) {
                                onPlayPrevVideo()
                            } else {
                                exoPlayer.seekTo(0L)
                                positionMs = 0L
                            }
                            lastInteractionTick++
                        },
                        visualSize = 44.dp,
                        iconSize = 22.dp,
                    )

                    val playInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(50.dp)
                            .pressScale(playInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(PrimaryWhite)
                            .clickable(
                                enabled = overlayInteractive,
                                interactionSource = playInteraction,
                                indication = null,
                                onClick = {
                                    if (exoPlayer.isPlaying) {
                                        exoPlayer.pause()
                                    } else {
                                        if (exoPlayer.playbackState == Player.STATE_ENDED) {
                                            exoPlayer.seekTo(0L)
                                        }
                                        exoPlayer.play()
                                    }
                                    lastInteractionTick++
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = OnPrimaryBlack,
                            modifier = Modifier.size(26.dp),
                        )
                    }

                    SmokedCircleButton(
                        icon = Icons.Rounded.SkipNext,
                        contentDescription = "Next video",
                        enabled = overlayInteractive,
                        onClick = {
                            if (onPlayNextVideo != null) {
                                onPlayNextVideo()
                            } else {
                                val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(durationMs.coerceAtLeast(0L))
                                exoPlayer.seekTo(target)
                                positionMs = target
                            }
                            lastInteractionTick++
                        },
                        visualSize = 44.dp,
                        iconSize = 22.dp,
                    )

                    Spacer(modifier = Modifier.weight(1f))

                    if (zoomScale > 1.05f) {
                        SmokedPillButton(
                            label = "Reset",
                            enabled = overlayInteractive,
                            onClick = {
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                                lastInteractionTick++
                            },
                            height = 40.dp,
                        )
                    }

                    if (userPrefs.playerShowSpeedPill) {
                        SmokedPillButton(
                            label = "${formatSpeedLabel(currentSpeed)} Speed",
                            enabled = overlayInteractive,
                            onClick = {
                                showSpeedSheet = true
                                lastInteractionTick++
                            },
                            height = 42.dp,
                        )
                    }

                    if (userPrefs.playerShowAspectButton) {
                        SmokedCircleButton(
                            icon = Icons.Outlined.AspectRatio,
                            contentDescription = "Aspect ratio (${aspectMode.label})",
                            enabled = overlayInteractive,
                            onClick = {
                                aspectMode = aspectMode.next()
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                                showTransientBanner("Aspect: ${aspectMode.label}")
                                lastInteractionTick++
                            },
                            visualSize = 42.dp,
                            iconSize = 20.dp,
                        )
                    }

                    if (userPrefs.playerShowPipButton) {
                        SmokedCircleButton(
                            icon = Icons.Outlined.PictureInPictureAlt,
                            contentDescription = "Enter Picture-in-Picture",
                            enabled = overlayInteractive,
                            onClick = {
                                onEnterPip(videoWidth, videoHeight, exoPlayer.isPlaying)
                            },
                            visualSize = 42.dp,
                            iconSize = 20.dp,
                        )
                    }
                }
            }
        }

        // Live Stats for Nerds telemetry card anchored top-left below top title bar
        StatsForNerdsOverlay(
            visible = showStatsOverlay && !isInPipMode,
            player = exoPlayer,
            telemetry = telemetryState,
            accent = accent,
            onClose = { showStatsOverlay = false },
            modifier = Modifier
                .align(Alignment.TopStart)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(top = 66.dp, start = 16.dp),
        )

        // Right-Side Tools Drawer (design_refs/09_video_player_drawer.png)
        PlayerToolsDrawer(
            visible = showToolsDrawer && !isInPipMode,
            isFavorite = isFavorite,
            bookmarkCount = bookmarks.size,
            isVrMode = isVrMode,
            isNightMode = isNightMode,
            isMirrorMode = isMirrorMode,
            abRepeatActive = abPointAMs != null && abPointBMs != null,
            sleepTimerLabel = sleepBadgeLabel,
            isShuffleEnabled = isShuffleEnabled,
            repeatMode = repeatMode,
            brightness = drawerBrightness,
            decoderMode = activeDecoderMode,
            showStatsOverlay = showStatsOverlay,
            onToggleStatsClick = { showStatsOverlay = !showStatsOverlay },
            onDismiss = { showToolsDrawer = false },
            onAudioTrackClick = {
                showToolsDrawer = false
                showAudioTrackSheet = true
            },
            onEqualizerClick = {
                showToolsDrawer = false
                if (playerEqManager.state.value.isSupported) {
                    showEqualizerSheet = true
                } else {
                    runCatching {
                        val intent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                            putExtra(AudioEffect.EXTRA_AUDIO_SESSION, exoPlayer.audioSessionId)
                            putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                            putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MOVIE)
                        }
                        context.startActivity(intent)
                    }.onFailure {
                        showTransientBanner("Equalizer unavailable on this device")
                    }
                }
            },
            onCastClick = {
                showToolsDrawer = false
                if (!openSystemCastSettings(context)) {
                    showTransientBanner("Cast settings unavailable on this device")
                }
            },
            onShareClick = {
                showToolsDrawer = false
                shareVideo(context, video)
            },
            onCutClick = {
                showToolsDrawer = false
                showTrimSheet = true
            },
            onFavoriteClick = {
                onToggleFavorite()
                showTransientBanner(if (!isFavorite) "Added to Favorites" else "Removed from Favorites")
            },
            onBookmarkClick = {
                showToolsDrawer = false
                showBookmarkSheet = true
            },
            onVrClick = {
                isVrMode = !isVrMode
                showToolsDrawer = false
                zoomScale = 1f
                panX = 0f
                panY = 0f
                showTransientBanner(if (isVrMode) "VR Side-by-Side enabled" else "VR disabled")
            },
            onAbRepeatClick = {
                showToolsDrawer = false
                showAbRepeatSheet = true
            },
            onNightModeClick = {
                isNightMode = !isNightMode
                showTransientBanner(if (isNightMode) "Night mode enabled" else "Night mode off")
            },
            onMirrorModeClick = {
                isMirrorMode = !isMirrorMode
                showTransientBanner(if (isMirrorMode) "Mirror mode enabled" else "Mirror mode off")
            },
            onTimerClick = {
                showToolsDrawer = false
                showSleepSheet = true
            },
            onShuffleClick = {
                isShuffleEnabled = !isShuffleEnabled
                showTransientBanner(if (isShuffleEnabled) "Shuffle on" else "Shuffle off")
            },
            onLoopOneClick = {
                isShuffleEnabled = false
                repeatMode = Player.REPEAT_MODE_ONE
                showTransientBanner("Loop one")
            },
            onLoopAllClick = {
                isShuffleEnabled = false
                repeatMode = Player.REPEAT_MODE_ALL
                showTransientBanner("Loop all")
            },
            onLoopOffClick = {
                isShuffleEnabled = false
                repeatMode = Player.REPEAT_MODE_OFF
                showTransientBanner("Loop off")
            },
            onBrightnessChange = {
                val clamped = it.coerceIn(0.05f, 1.0f)
                drawerBrightness = clamped
                applyWindowBrightness(clamped)
            },
            onSelectDecoder = { mode ->
                if (!activeDecoderMode.equals(mode, ignoreCase = true)) {
                    decoderResumeMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                    activeDecoderMode = mode
                    scope.launch { repository.updatePrefs { it.copy(decoderMode = mode) } }
                    showTransientBanner(if (mode == "SOFTWARE") "Switched to SW Decoder" else "Switched to HW Decoder")
                }
            },
            onEditPlayerClick = {
                showToolsDrawer = false
                showEditPlayerSheet = true
            },
            onTutorialsClick = {
                showToolsDrawer = false
                showTutorialsSheet = true
            },
            onFileInfoClick = {
                showToolsDrawer = false
                showFileInfoSheet = true
            },
            onFeedbackClick = {
                showToolsDrawer = false
                sendPlayerFeedbackEmail(context, video.displayName.ifBlank { video.title })
            },
            onScreenshotClick = {
                showToolsDrawer = false
                takeCleanScreenshot()
            },
        )

        // ---------- Supporting Real Sheets ----------

        if (showSpeedSheet) {
            SpeedSelectorSheet(
                currentSpeed = currentSpeed,
                onSelectSpeed = { speed ->
                    currentSpeed = speed
                    lastInteractionTick++
                },
                onDismiss = { showSpeedSheet = false },
            )
        }

        if (showSubtitleSheet) {
            TrackSelectorSheet(
                audioTracks = audioOptions,
                subtitleTracks = subtitleOptions,
                ffmpegAvailable = ffmpegAvailable,
                showAudioSection = false,
                showSubtitleSection = true,
                subtitleFontSizeSp = userPrefs.subtitleFontSizeSp,
                subtitleColorHex = userPrefs.subtitleColorHex,
                subtitleBgOpacity = userPrefs.subtitleBgOpacity,
                subtitleBottomMarginFraction = userPrefs.subtitleBottomMarginFraction,
                subtitleSyncOffsetMs = subtitleSyncOffsetMs,
                hasExternalSubtitle = activeExternalSubUri != null,
                onSubtitleFontSizeChange = { size ->
                    scope.launch {
                        repository.updatePrefs {
                            it.copy(subtitleCustomizationEnabled = true, subtitleFontSizeSp = size)
                        }
                    }
                },
                onSubtitleColorChange = { hex ->
                    scope.launch {
                        repository.updatePrefs {
                            it.copy(subtitleCustomizationEnabled = true, subtitleColorHex = hex)
                        }
                    }
                },
                onSubtitleBgOpacityChange = { alpha ->
                    scope.launch {
                        repository.updatePrefs {
                            it.copy(subtitleCustomizationEnabled = true, subtitleBgOpacity = alpha)
                        }
                    }
                },
                onSubtitleBottomMarginChange = { margin ->
                    scope.launch {
                        repository.updatePrefs {
                            it.copy(subtitleCustomizationEnabled = true, subtitleBottomMarginFraction = margin.coerceIn(0.04f, 0.40f))
                        }
                    }
                },
                onSubtitleSyncOffsetChange = { newOffset ->
                    val clamped = newOffset.coerceIn(-10_000, 10_000)
                    subtitleSyncOffsetMs = clamped
                    val extUri = activeExternalSubUri
                    val extMime = activeExternalSubMime
                    val extLabel = activeExternalSubLabel
                    if (extUri != null && extMime != null && extLabel != null) {
                        applyExternalSubtitle(extUri, extMime, extLabel, clamped)
                    } else if (clamped < 0) {
                        showTransientBanner("Negative delay requires an external .srt/.vtt/.ass file")
                    } else {
                        showTransientBanner(if (clamped == 0) "Subtitle sync reset" else "Subtitle delay: +$clamped ms")
                    }
                },
                onSelectAudio = { },
                onSelectSubtitle = { option ->
                    val builder = exoPlayer.trackSelectionParameters.buildUpon()
                    if (option.isOffOption || option.mediaTrackGroup == null) {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                        showTransientBanner("Subtitles Off")
                    } else {
                        builder.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                            .setOverrideForType(
                                TrackSelectionOverride(option.mediaTrackGroup, option.trackIndex),
                            )
                        // If switching to an embedded track, clear activeExternalSubUri marker
                        if (activeExternalSubUri != null && option.label != activeExternalSubLabel) {
                            activeExternalSubUri = null
                        }
                        showTransientBanner("Subtitle: ${option.label}")
                    }
                    exoPlayer.trackSelectionParameters = builder.build()
                },
                onImportExternalSubtitle = { subtitlePickerLauncher.launch(arrayOf("application/x-subrip", "text/vtt", "text/plain", "*/*")) },
                onDismiss = { showSubtitleSheet = false },
            )
        }

        if (showAudioTrackSheet) {
            TrackSelectorSheet(
                audioTracks = audioOptions,
                subtitleTracks = subtitleOptions,
                ffmpegAvailable = ffmpegAvailable,
                showAudioSection = true,
                showSubtitleSection = false,
                onSelectAudio = { option ->
                    val group = option.mediaTrackGroup ?: return@TrackSelectorSheet
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
                        .build()
                    showTransientBanner("Audio: ${option.label}")
                },
                onSelectSubtitle = { },
                onImportExternalSubtitle = { },
                onDismiss = { showAudioTrackSheet = false },
            )
        }

        if (showQueueSheet) {
            VideoQueueSheet(
                queue = folderQueue,
                currentMediaKey = video.mediaKey,
                onSelectVideo = { target ->
                    onSelectQueueVideo?.invoke(target)
                },
                onDismiss = { showQueueSheet = false },
            )
        }

        if (showEqualizerSheet) {
            AudioEqualizerSheet(
                eqStateFlow = playerEqManager.state,
                onToggleEnabled = { playerEqManager.setEnabled(it) },
                onSelectPreset = { playerEqManager.applyPreset(it) },
                onBandChange = { idx, frac -> playerEqManager.setBandLevel(idx, frac) },
                onBassBoostChange = { playerEqManager.setBassBoost(it) },
                onDismiss = { showEqualizerSheet = false },
            )
        }

        if (showTrimSheet) {
            TrimVideoSheet(
                video = video,
                durationMs = durationMs.coerceAtLeast(video.durationMs),
                isTrimming = isTrimming,
                trimProgress = trimProgress,
                onStartTrim = { startMs, endMs ->
                    scope.launch {
                        isTrimming = true
                        trimProgress = 0f
                        val result = VideoTrimmer.trimVideo(
                            context = context,
                            video = video,
                            startMs = startMs,
                            endMs = endMs,
                            onProgress = { p -> trimProgress = p },
                        )
                        isTrimming = false
                        showTrimSheet = false
                        if (result.success) repository.rescan()
                        showTransientBanner(result.message)
                    }
                },
                onDismiss = { showTrimSheet = false },
            )
        }

        if (showBookmarkSheet) {
            BookmarkSheet(
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                bookmarks = bookmarks,
                onAddBookmark = { label ->
                    val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
                    scope.launch {
                        repository.addBookmark(video.mediaKey, pos, label)
                        showTransientBanner("Bookmarked at ${MediaFormatters.formatTimestamp(pos)}")
                    }
                },
                onSeekTo = { target ->
                    exoPlayer.seekTo(target)
                    positionMs = target
                },
                onDeleteBookmark = { id ->
                    scope.launch { repository.deleteBookmark(id) }
                },
                onDismiss = { showBookmarkSheet = false },
            )
        }

        if (showAbRepeatSheet) {
            AbRepeatSheet(
                currentPositionMs = exoPlayer.currentPosition.coerceAtLeast(0L),
                pointAMs = abPointAMs,
                pointBMs = abPointBMs,
                onSetA = {
                    val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                    abPointAMs = cur
                    if (abPointBMs != null && abPointBMs!! <= cur) abPointBMs = null
                    showTransientBanner("Loop Point A: ${MediaFormatters.formatTimestamp(cur)}")
                },
                onSetB = {
                    val cur = exoPlayer.currentPosition.coerceAtLeast(0L)
                    val a = abPointAMs ?: 0L
                    if (cur > a + 500L) {
                        abPointBMs = cur
                        showTransientBanner("A-B Loop Active")
                    } else {
                        showTransientBanner("Point B must be after Point A")
                    }
                },
                onClear = {
                    abPointAMs = null
                    abPointBMs = null
                    showTransientBanner("A-B Loop Cleared")
                },
                onDismiss = { showAbRepeatSheet = false },
            )
        }

        if (showSleepSheet) {
            VideoSleepTimerSheet(
                activeOption = sleepOption,
                remainingSec = sleepRemainingSec,
                onSelect = { opt ->
                    sleepOption = opt
                    showTransientBanner(if (opt == VideoSleepOption.OFF) "Sleep timer off" else "Timer: ${opt.label}")
                },
                onDismiss = { showSleepSheet = false },
            )
        }

        if (showEditPlayerSheet) {
            EditPlayerSheet(
                prefs = userPrefs,
                onUpdatePrefs = { transform -> scope.launch { repository.updatePrefs(transform) } },
                onDismiss = { showEditPlayerSheet = false },
            )
        }

        if (showTutorialsSheet) {
            TutorialsSheet(onDismiss = { showTutorialsSheet = false })
        }

        if (showFileInfoSheet) {
            FileInfoSheet(
                video = video,
                videoCodec = techInfo.first.first,
                audioCodec = techInfo.first.second,
                fps = techInfo.second,
                bitrateKbps = techInfo.third,
                decoderLabel = if (activeDecoderMode.equals("SOFTWARE", ignoreCase = true)) "SW Decoder" else "HW Decoder",
                onDismiss = { showFileInfoSheet = false },
            )
        }
    }
}

@OptIn(UnstableApi::class)
private fun applySubtitleStyle(
    view: PlayerView,
    userPrefs: UserPrefsEntity,
    subtitleTextColor: Int,
    hideNativeView: Boolean = false,
) {
    val subView = view.subtitleView ?: return
    subView.alpha = if (hideNativeView) 0f else 1f
    subView.setBottomPaddingFraction(userPrefs.subtitleBottomMarginFraction.coerceIn(0.04f, 0.40f))
    if (userPrefs.subtitleCustomizationEnabled) {
        val bgAlpha = (userPrefs.subtitleBgOpacity.coerceIn(0f, 1f) * 255f).toInt()
        val bgColor = AndroidColor.argb(bgAlpha, 0, 0, 0)
        subView.setFixedTextSize(
            TypedValue.COMPLEX_UNIT_SP,
            userPrefs.subtitleFontSizeSp,
        )
        subView.setStyle(
            CaptionStyleCompat(
                subtitleTextColor,
                bgColor,
                AndroidColor.TRANSPARENT,
                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                AndroidColor.BLACK,
                null,
            ),
        )
    } else {
        subView.setUserDefaultTextSize()
        subView.setUserDefaultStyle()
    }
}

@Composable
private fun PlayerGestureHud(
    hudState: GestureHudState,
    durationMs: Long,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val mode = hudState.mode
    Box(modifier = modifier) {
        // Brightness / Volume vertical minimal OSD
        AnimatedVisibility(
            visible = mode == ActiveOsd.BRIGHTNESS || mode == ActiveOsd.VOLUME,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(if (mode == ActiveOsd.BRIGHTNESS) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 32.dp),
        ) {
            val isBright = mode == ActiveOsd.BRIGHTNESS
            val isBoosted = !isBright && hudState.isBoosted
            VerticalLevelOsd(
                icon = when {
                    isBright -> Icons.Outlined.BrightnessHigh
                    hudState.isMutedIcon -> Icons.AutoMirrored.Rounded.VolumeOff
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                },
                fraction = hudState.levelFraction,
                percentLabel = hudState.percentLabel,
                barColor = if (isBoosted) accent else PrimaryWhite,
            )
        }

        // Horizontal Seek Preview OSD
        AnimatedVisibility(
            visible = mode == ActiveOsd.SEEK,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(SmokedGlassFill)
                    .border(1.dp, SmokedDrawerBorder, RoundedCornerShape(16.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = MediaFormatters.formatTimestamp(hudState.seekPreviewMs),
                    color = PrimaryWhite,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${formatSignedDelta(hudState.seekDeltaMs)}  ·  ${MediaFormatters.formatTimestamp(durationMs)}",
                    color = accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun VerticalLevelOsd(
    icon: ImageVector,
    fraction: Float,
    percentLabel: String,
    barColor: Color = PrimaryWhite,
) {
    val isBoosted = percentLabel.startsWith("Boost")
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(SmokedGlassFill)
            .border(1.dp, if (isBoosted) barColor.copy(alpha = 0.55f) else SmokedDrawerBorder, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = percentLabel,
            tint = if (isBoosted) barColor else PrimaryWhite,
            modifier = Modifier.size(20.dp),
        )
        Box(
            modifier = Modifier
                .width(5.dp)
                .height(104.dp)
                .clip(CircleShape)
                .background(ProgressTrack),
        ) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(fraction.coerceIn(0f, 1f))
                    .clip(CircleShape)
                    .background(barColor),
            )
        }
        Text(
            text = percentLabel,
            color = if (isBoosted) barColor else PrimaryWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
