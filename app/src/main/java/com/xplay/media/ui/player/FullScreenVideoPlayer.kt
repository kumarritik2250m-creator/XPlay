package com.xplay.media.ui.player

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.media.AudioManager
import android.net.Uri
import android.util.TypedValue
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AspectRatio
import androidx.compose.material.icons.outlined.BrightnessHigh
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Forward10
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Replay10
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Subtitles
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.xplay.media.data.db.UserPrefsEntity
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.MediaKind
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.repository.MediaRepository
import com.xplay.media.playback.XPlayRenderersFactory
import com.xplay.media.ui.components.GlassCircleButton
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.XPlayThemeValues
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.SurfaceGlassOverlay
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

private enum class ActiveOsd {
    NONE,
    BRIGHTNESS,
    VOLUME,
    SEEK,
}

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
    onPlayNextVideo: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val maxStreamVolume = remember(audioManager) {
        audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
    }
    val ffmpegAvailable = remember { XPlayRenderersFactory.isFfmpegAudioAvailable() }
    val isVaultTemp = remember(video.contentUri) { video.contentUri.startsWith("file:") }

    // Video dimensions for accurate PiP aspect-ratio Rational
    var videoWidth by remember { mutableIntStateOf(video.width.coerceAtLeast(0)) }
    var videoHeight by remember { mutableIntStateOf(video.height.coerceAtLeast(0)) }
    var launchedPipAlready by remember { mutableStateOf(false) }

    // Playback state
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(true) }
    var playbackError by remember { mutableStateOf<String?>(null) }
    var positionMs by remember {
        mutableLongStateOf(
            if (userPrefs.autoResumeEnabled && video.isResumable) video.progressMs else 0L,
        )
    }
    var durationMs by remember { mutableLongStateOf(video.durationMs.coerceAtLeast(0L)) }
    var isSliderDragging by remember { mutableStateOf(false) }
    var sliderDragMs by remember { mutableLongStateOf(0L) }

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
    var currentSpeed by remember { mutableFloatStateOf(userPrefs.defaultPlaybackSpeed.coerceIn(0.5f, 2.0f)) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }

    // Sheets
    var showSpeedSheet by remember { mutableStateOf(false) }
    var showTrackSheet by remember { mutableStateOf(false) }

    // Tracks
    var currentTracks by remember { mutableStateOf(Tracks.EMPTY) }
    var externalSubtitles by remember { mutableStateOf<List<MediaItem.SubtitleConfiguration>>(emptyList()) }

    // Pinch-to-zoom & pan state
    var zoomScale by remember { mutableFloatStateOf(1f) }
    var panX by remember { mutableFloatStateOf(0f) }
    var panY by remember { mutableFloatStateOf(0f) }
    var showZoomBadge by remember { mutableStateOf(false) }

    // Gesture OSD state
    var activeOsd by remember { mutableStateOf(ActiveOsd.NONE) }
    var brightnessLevel by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it > 0f } ?: 0.5f,
        )
    }
    var volumeLevel by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxStreamVolume.toFloat(),
        )
    }
    var seekPreviewMs by remember { mutableLongStateOf(0L) }
    var seekDeltaMs by remember { mutableLongStateOf(0L) }
    var doubleTapCueText by remember { mutableStateOf<String?>(null) }
    var doubleTapCueLeft by remember { mutableStateOf(false) }
    var statusBannerText by remember { mutableStateOf<String?>(null) }

    val doubleTapSkipMs = remember(userPrefs.doubleTapSeekSeconds) {
        userPrefs.doubleTapSeekSeconds.coerceIn(5, 30) * 1_000L
    }

    val exoPlayer = remember(context, userPrefs.decoderMode) {
        ExoPlayer.Builder(
            context,
            XPlayRenderersFactory.create(context, decoderMode = userPrefs.decoderMode),
        )
            .setSeekBackIncrementMs(doubleTapSkipMs)
            .setSeekForwardIncrementMs(doubleTapSkipMs)
            .build()
    }

    // Handle RemoteAction commands from PiP floating window
    LaunchedEffect(pipCommandEvent?.id) {
        val cmd = pipCommandEvent?.command ?: return@LaunchedEffect
        when (cmd) {
            PipCommand.PLAY_PAUSE -> {
                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
            }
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

    // Keep Activity PiP params updated whenever play state or video aspect ratio changes
    LaunchedEffect(isPlaying, videoWidth, videoHeight) {
        onPipStateChanged(isPlaying, videoWidth, videoHeight)
    }

    fun persistProgress(pos: Long, dur: Long) {
        if (isVaultTemp) return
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

    // Load real local video + auto-resume position (honoring Settings autoResumeEnabled)
    LaunchedEffect(video.contentUri) {
        val resumeMs = if (userPrefs.autoResumeEnabled && video.isResumable && video.progressMs > 1_500L) {
            video.progressMs
        } else {
            0L
        }
        val mediaItem = MediaItem.Builder()
            .setUri(Uri.parse(video.contentUri))
            .build()
        exoPlayer.setMediaItem(mediaItem, resumeMs)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true
        if (resumeMs > 0L && !enterPipOnLaunch) {
            showTransientBanner("Resumed at ${MediaFormatters.formatTimestamp(resumeMs)}")
        }
    }

    // External subtitle SAF picker (.srt / .vtt / .ass / .ssa / .ttml)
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
            val mimeType = resolveSubtitleMimeType(context, uri)
            val label = resolveDisplayName(context, uri)
            val subtitleConfig = MediaItem.SubtitleConfiguration.Builder(uri)
                .setMimeType(mimeType)
                .setLanguage("und")
                .setLabel(label)
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()

            val updatedSubs = externalSubtitles + subtitleConfig
            externalSubtitles = updatedSubs
            val keepPosition = exoPlayer.currentPosition.coerceAtLeast(0L)
            val keepPlaying = exoPlayer.playWhenReady
            val updatedItem = MediaItem.Builder()
                .setUri(Uri.parse(video.contentUri))
                .setSubtitleConfigurations(updatedSubs)
                .build()
            exoPlayer.setMediaItem(updatedItem, keepPosition)
            exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                .buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
            exoPlayer.prepare()
            exoPlayer.playWhenReady = keepPlaying
            showTransientBanner("Loaded subtitle: $label")
        }
    }

    // Immersive edge-to-edge bars + keep screen on + cleanup on exit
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

    // Apply orientation mode changes cleanly
    LaunchedEffect(orientationMode, activity) {
        activity?.requestedOrientation = orientationMode.activityOrientation
    }

    // ExoPlayer listener + lifecycle observer + guaranteed exit save
    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                if (!playing) {
                    persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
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
                    if (exoPlayer.duration > 0L) {
                        durationMs = exoPlayer.duration
                    }
                    if (enterPipOnLaunch && !launchedPipAlready) {
                        launchedPipAlready = true
                        onEnterPip(videoWidth, videoHeight, exoPlayer.isPlaying)
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    persistProgress(exoPlayer.duration, exoPlayer.duration)
                    if (userPrefs.continuousPlayEnabled && onPlayNextVideo != null) {
                        onPlayNextVideo()
                    } else {
                        controlsVisible = true
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                playbackError = error.localizedMessage ?: "Unable to decode this video file."
                controlsVisible = true
            }
        }
        exoPlayer.addListener(listener)

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> {
                    persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
                    val inPipNow = isInPipMode || (activity?.isInPictureInPictureMode == true)
                    if (!inPipNow) {
                        exoPlayer.pause()
                    }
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
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Apply speed (normal or press-and-hold boost speed from Settings)
    LaunchedEffect(currentSpeed, isSpeedBoostActive, userPrefs.longPressPlaybackSpeed) {
        val effectiveSpeed = if (isSpeedBoostActive) userPrefs.longPressPlaybackSpeed.coerceIn(1.5f, 3.0f) else currentSpeed
        exoPlayer.playbackParameters = PlaybackParameters(effectiveSpeed)
    }

    // Poll playback position & throttle Room auto-resume saves every 3 seconds
    LaunchedEffect(exoPlayer, isPlaying) {
        var elapsedTicks = 0
        while (true) {
            if (!isSliderDragging) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
            if (exoPlayer.duration > 0L) {
                durationMs = exoPlayer.duration
            }
            if (isPlaying && elapsedTicks >= 6) {
                persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
                elapsedTicks = 0
            } else {
                elapsedTicks++
            }
            delay(500L)
        }
    }

    // Auto-hide chrome while playing
    LaunchedEffect(controlsVisible, isPlaying, isLocked, showSpeedSheet, showTrackSheet, lastInteractionTick) {
        if (controlsVisible && isPlaying && !isLocked && !showSpeedSheet && !showTrackSheet) {
            delay(3_500L)
            controlsVisible = false
        }
    }

    // Auto-hide lock pill hint
    LaunchedEffect(lockHintVisible) {
        if (lockHintVisible) {
            delay(2_600L)
            lockHintVisible = false
        }
    }

    // Auto-hide transient banners & double-tap cue & zoom badge
    LaunchedEffect(statusBannerText) {
        if (statusBannerText != null) {
            delay(2_000L)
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
            showSpeedSheet -> showSpeedSheet = false
            showTrackSheet -> showTrackSheet = false
            isLocked -> lockHintVisible = true
            else -> {
                val finalPos = exoPlayer.currentPosition
                val finalDur = exoPlayer.duration.takeIf { it > 0L } ?: durationMs
                scope.launch {
                    withContext(NonCancellable) {
                        val safeDur = if (finalDur > 0L) finalDur else video.durationMs
                        if (safeDur > 0L && !isVaultTemp) {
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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        // Video surface respecting AspectMode + pinch-to-zoom & pan
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = zoomScale
                    scaleY = zoomScale
                    translationX = panX
                    translationY = panY
                },
            contentAlignment = Alignment.Center,
        ) {
            val fixedRatio = aspectMode.fixedRatio
            val viewModifier = if (fixedRatio != null) {
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(fixedRatio)
            } else {
                Modifier.fillMaxSize()
            }

            val subtitleTextColor = remember(userPrefs.subtitleColorHex) {
                runCatching { AndroidColor.parseColor(userPrefs.subtitleColorHex) }
                    .getOrDefault(AndroidColor.WHITE)
            }

            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        keepScreenOn = true
                        resizeMode = aspectMode.resizeMode
                        player = exoPlayer
                        if (userPrefs.subtitleCustomizationEnabled) {
                            subtitleView?.setFixedTextSize(
                                TypedValue.COMPLEX_UNIT_SP,
                                userPrefs.subtitleFontSizeSp,
                            )
                            subtitleView?.setStyle(
                                CaptionStyleCompat(
                                    subtitleTextColor,
                                    AndroidColor.TRANSPARENT,
                                    AndroidColor.TRANSPARENT,
                                    CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                    AndroidColor.BLACK,
                                    null,
                                ),
                            )
                        } else {
                            subtitleView?.setUserDefaultTextSize()
                            subtitleView?.setUserDefaultStyle()
                        }
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                    }
                },
                update = { view ->
                    if (view.player !== exoPlayer) view.player = exoPlayer
                    if (view.resizeMode != aspectMode.resizeMode) {
                        view.resizeMode = aspectMode.resizeMode
                    }
                    if (userPrefs.subtitleCustomizationEnabled) {
                        view.subtitleView?.setFixedTextSize(
                            TypedValue.COMPLEX_UNIT_SP,
                            userPrefs.subtitleFontSizeSp,
                        )
                        view.subtitleView?.setStyle(
                            CaptionStyleCompat(
                                subtitleTextColor,
                                AndroidColor.TRANSPARENT,
                                AndroidColor.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                                AndroidColor.BLACK,
                                null,
                            ),
                        )
                    } else {
                        view.subtitleView?.setUserDefaultTextSize()
                        view.subtitleView?.setUserDefaultStyle()
                    }
                },
                modifier = viewModifier,
            )
        }

        // Unified single-layer PLAYit Gesture Surface (zero detector conflicts)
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
                        var dragMode = ActiveOsd.NONE
                        val startBrightness = brightnessLevel
                        val startVolume = volumeLevel
                        val startSeekPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        var boostStarted = false

                        val longPressJob = if (!latestIsLocked && latestLongPressEnabled) {
                            scope.launch {
                                delay(380L)
                                if (!isDragging && !isPinching && !latestIsLocked) {
                                    boostStarted = true
                                    isSpeedBoostActive = true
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

                                if (pressedCount >= 2 && !latestIsLocked && latestZoomEnabled) {
                                    longPressJob?.cancel()
                                    if (boostStarted) {
                                        isSpeedBoostActive = false
                                        boostStarted = false
                                    }
                                    isPinching = true
                                    isDragging = true
                                    val zoomDelta = event.calculateZoom()
                                    val panDelta = event.calculatePan()
                                    val nextScale = (zoomScale * zoomDelta).coerceIn(1f, 3.5f)
                                    val maxPanX = ((nextScale - 1f) * widthPx) / 2f
                                    val maxPanY = ((nextScale - 1f) * heightPx) / 2f
                                    zoomScale = nextScale
                                    panX = if (nextScale <= 1.01f) 0f else (panX + panDelta.x).coerceIn(-maxPanX, maxPanX)
                                    panY = if (nextScale <= 1.01f) 0f else (panY + panDelta.y).coerceIn(-maxPanY, maxPanY)
                                    showZoomBadge = true
                                    event.changes.forEach { it.consume() }
                                    continue
                                }

                                val primaryChange = event.changes.firstOrNull { it.id == firstDown.id }
                                    ?: event.changes.firstOrNull()

                                if (primaryChange == null || !primaryChange.pressed) {
                                    break
                                }

                                val stepDx = primaryChange.position.x - primaryChange.previousPosition.x
                                val stepDy = primaryChange.position.y - primaryChange.previousPosition.y
                                cumulativeDx += stepDx
                                cumulativeDy += stepDy

                                if (!latestIsLocked && !isPinching && !boostStarted) {
                                    if (!isDragging && (abs(cumulativeDx) > touchSlop || abs(cumulativeDy) > touchSlop)) {
                                        longPressJob?.cancel()
                                        isDragging = true
                                        dragMode = when {
                                            latestZoomEnabled && zoomScale > 1.05f -> ActiveOsd.NONE // pan when zoomed
                                            !latestGesturesEnabled -> ActiveOsd.NONE
                                            abs(cumulativeDx) > abs(cumulativeDy) * 1.15f -> ActiveOsd.SEEK
                                            startX < widthPx * 0.45f -> ActiveOsd.BRIGHTNESS
                                            startX > widthPx * 0.55f -> ActiveOsd.VOLUME
                                            else -> ActiveOsd.NONE
                                        }
                                        if (dragMode != ActiveOsd.NONE) {
                                            activeOsd = dragMode
                                        }
                                    }

                                    if (isDragging) {
                                        when (dragMode) {
                                            ActiveOsd.NONE -> {
                                                if (zoomScale > 1.05f) {
                                                    val maxPanX = ((zoomScale - 1f) * widthPx) / 2f
                                                    val maxPanY = ((zoomScale - 1f) * heightPx) / 2f
                                                    panX = (panX + stepDx).coerceIn(-maxPanX, maxPanX)
                                                    panY = (panY + stepDy).coerceIn(-maxPanY, maxPanY)
                                                }
                                            }

                                            ActiveOsd.BRIGHTNESS -> {
                                                val delta = -cumulativeDy / (heightPx * 0.65f)
                                                val target = (startBrightness + delta).coerceIn(0.01f, 1.0f)
                                                brightnessLevel = target
                                                activity?.window?.let { win ->
                                                    win.attributes = win.attributes.apply {
                                                        screenBrightness = target
                                                    }
                                                }
                                            }

                                            ActiveOsd.VOLUME -> {
                                                val delta = -cumulativeDy / (heightPx * 0.65f)
                                                val target = (startVolume + delta).coerceIn(0f, 1f)
                                                volumeLevel = target
                                                val stepVol = (target * maxStreamVolume).toInt().coerceIn(0, maxStreamVolume)
                                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, stepVol, 0)
                                            }

                                            ActiveOsd.SEEK -> {
                                                val effectiveDuration = latestDurationMs.coerceAtLeast(1L)
                                                // Full horizontal swipe maps smoothly to 90s (or full duration if shorter)
                                                val seekRangeMs = minOf(effectiveDuration, 90_000L).toFloat()
                                                val rawDelta = ((cumulativeDx / widthPx) * seekRangeMs).toLong()
                                                val target = (startSeekPos + rawDelta).coerceIn(0L, effectiveDuration)
                                                seekPreviewMs = target
                                                seekDeltaMs = target - startSeekPos
                                            }
                                        }
                                        primaryChange.consume()
                                    }
                                }
                            }
                        } finally {
                            longPressJob?.cancel()
                            if (boostStarted) {
                                isSpeedBoostActive = false
                            }
                            if (dragMode == ActiveOsd.SEEK && isDragging) {
                                exoPlayer.seekTo(seekPreviewMs)
                                positionMs = seekPreviewMs
                            }
                            if (dragMode != ActiveOsd.NONE) {
                                activeOsd = ActiveOsd.NONE
                            }
                        }

                        if (!isDragging && !isPinching && !boostStarted) {
                            if (latestIsLocked) {
                                lockHintVisible = !lockHintVisible
                            } else {
                                val now = System.currentTimeMillis()
                                val tappedLeft = startX < widthPx * 0.5f
                                if (latestDoubleTapEnabled && now - lastTapTimeMs < 260L && lastTapOnLeft == tappedLeft) {
                                    pendingSingleTapJob?.cancel()
                                    lastTapTimeMs = 0L
                                    val deltaMs = if (tappedLeft) -(latestDoubleTapSeconds * 1_000L) else (latestDoubleTapSeconds * 1_000L)
                                    val target = (exoPlayer.currentPosition + deltaMs)
                                        .coerceIn(0L, latestDurationMs.coerceAtLeast(0L))
                                    exoPlayer.seekTo(target)
                                    positionMs = target
                                    doubleTapCueLeft = tappedLeft
                                    doubleTapCueText = if (tappedLeft) "−${latestDoubleTapSeconds}s" else "+${latestDoubleTapSeconds}s"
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
                },
        )

        // Buffering spinner
        if (isBuffering && playbackError == null) {
            CircularProgressIndicator(
                color = XPlayThemeValues.tokens.accent,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(44.dp),
            )
        }

        // Live Battery & Time overlay when controls are hidden (07_video_settings.png)
        if (userPrefs.displayBatteryAndTime && !controlsVisible && !isInPipMode) {
            val batteryPercent = remember(positionMs / 30_000L) {
                runCatching {
                    val bm = context.getSystemService(Context.BATTERY_SERVICE) as android.os.BatteryManager
                    bm.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY).coerceIn(0, 100)
                }.getOrDefault(0)
            }
            val clockText = remember(positionMs / 15_000L) {
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
            }
            Row(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 14.dp, end = 18.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.52f))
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
                    .background(SurfaceGlassOverlay)
                    .border(1.dp, BorderGlassControl, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.FastForward,
                    contentDescription = null,
                    tint = XPlayThemeValues.tokens.accent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = String.format(java.util.Locale.US, "%.1f× Speed", userPrefs.longPressPlaybackSpeed.coerceIn(1.5f, 3.0f)),
                    color = PrimaryWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }

        // Transient status banner (e.g., Resumed at 04:12 / Loaded subtitle)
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
                        .background(SurfaceGlassOverlay)
                        .border(1.dp, BorderGlassControl, CircleShape)
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        text = text,
                        color = PrimaryWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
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
                    .background(SurfaceGlassOverlay)
                    .border(1.dp, BorderGlassControl, CircleShape)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Text(
                    text = String.format(java.util.Locale.US, "%.1f×", zoomScale),
                    color = PrimaryWhite,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Double-tap ±10s skip cue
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
                        .background(SurfaceGlassOverlay)
                        .border(1.dp, BorderGlass, CircleShape)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = if (doubleTapCueLeft) Icons.Outlined.Replay10 else Icons.Outlined.Forward10,
                        contentDescription = null,
                        tint = PrimaryWhite,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = cue,
                        color = PrimaryWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }

        // Brightness / Volume vertical minimal OSD
        AnimatedVisibility(
            visible = activeOsd == ActiveOsd.BRIGHTNESS || activeOsd == ActiveOsd.VOLUME,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(if (activeOsd == ActiveOsd.BRIGHTNESS) Alignment.CenterStart else Alignment.CenterEnd)
                .padding(horizontal = 32.dp),
        ) {
            val isBright = activeOsd == ActiveOsd.BRIGHTNESS
            val level = if (isBright) brightnessLevel else volumeLevel
            VerticalLevelOsd(
                icon = when {
                    isBright -> Icons.Outlined.BrightnessHigh
                    level <= 0.01f -> Icons.Outlined.VolumeOff
                    else -> Icons.Outlined.VolumeUp
                },
                fraction = level,
                percentLabel = "${(level * 100).toInt()}%",
            )
        }

        // Horizontal Seek Preview OSD
        AnimatedVisibility(
            visible = activeOsd == ActiveOsd.SEEK,
            enter = fadeIn(tween(100)),
            exit = fadeOut(tween(160)),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceGlassOverlay)
                    .border(1.dp, BorderGlassControl, RoundedCornerShape(16.dp))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = MediaFormatters.formatTimestamp(seekPreviewMs),
                    color = PrimaryWhite,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "${formatSignedDelta(seekDeltaMs)}  ·  ${MediaFormatters.formatTimestamp(durationMs)}",
                    color = XPlayThemeValues.tokens.accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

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
                    .background(SurfaceGlassOverlay)
                    .border(1.dp, BorderGlassControl, CircleShape)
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
                Icon(
                    imageVector = Icons.Outlined.LockOpen,
                    contentDescription = "Unlock screen",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Unlock",
                    color = PrimaryWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }

        // Playback Error Recovery Card (never crashes silently)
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
                Text(
                    text = "Playback error",
                    color = XPlayThemeValues.tokens.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = message,
                    color = PrimaryWhite,
                    fontSize = 14.sp,
                )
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

        // Full Dark Frosted-Glass Chrome Overlay (hidden cleanly in PiP window)
        AnimatedVisibility(
            visible = controlsVisible && !isLocked && !isInPipMode,
            enter = fadeIn(tween(180, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(220, easing = XPlayEaseOutStrong)),
            modifier = Modifier.fillMaxSize(),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Top scrim + bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xC209090B), Color.Transparent),
                            ),
                        )
                        .statusBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    GlassCircleButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        onClick = {
                            persistProgress(exoPlayer.currentPosition, exoPlayer.duration)
                            onDismiss()
                        },
                        visualSize = 40.dp,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = video.title,
                            color = PrimaryWhite,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = buildString {
                                append(video.bucketName)
                                video.resolutionBadge?.let { append(" · $it") }
                                if (ffmpegAvailable) append(" · FFmpeg")
                            },
                            color = TextSecondary,
                            fontSize = 11.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    GlassCircleButton(
                        icon = Icons.Outlined.PictureInPictureAlt,
                        contentDescription = "Enter Picture-in-Picture",
                        onClick = {
                            onEnterPip(videoWidth, videoHeight, exoPlayer.isPlaying)
                        },
                        visualSize = 40.dp,
                        iconSize = 19.dp,
                    )
                    GlassCircleButton(
                        icon = Icons.Outlined.ScreenRotation,
                        contentDescription = "Orientation: ${orientationMode.label}",
                        onClick = {
                            orientationMode = orientationMode.next()
                            showTransientBanner("Orientation: ${orientationMode.label}")
                            lastInteractionTick++
                        },
                        visualSize = 40.dp,
                        iconSize = 19.dp,
                    )
                    GlassCircleButton(
                        icon = Icons.Outlined.Subtitles,
                        contentDescription = "Audio and subtitles",
                        onClick = {
                            showTrackSheet = true
                            lastInteractionTick++
                        },
                        visualSize = 40.dp,
                        iconSize = 19.dp,
                    )
                    GlassCircleButton(
                        icon = Icons.Outlined.Lock,
                        contentDescription = "Lock screen controls",
                        onClick = {
                            isLocked = true
                            controlsVisible = false
                            lockHintVisible = true
                        },
                        visualSize = 40.dp,
                        iconSize = 19.dp,
                    )
                }

                // Center Play / Pause / ±10s controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassCircleButton(
                        icon = Icons.Outlined.Replay10,
                        contentDescription = "Back 10 seconds",
                        onClick = {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            positionMs = target
                            lastInteractionTick++
                        },
                        visualSize = 52.dp,
                        iconSize = 26.dp,
                        containerColor = SurfaceGlassOverlay,
                    )

                    val playInteraction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .pressScale(playInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(PrimaryWhite)
                            .clickable(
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
                            modifier = Modifier.size(34.dp),
                        )
                    }

                    GlassCircleButton(
                        icon = Icons.Outlined.Forward10,
                        contentDescription = "Forward 10 seconds",
                        onClick = {
                            val target = (exoPlayer.currentPosition + 10_000L)
                                .coerceAtMost(durationMs.coerceAtLeast(0L))
                            exoPlayer.seekTo(target)
                            positionMs = target
                            lastInteractionTick++
                        },
                        visualSize = 52.dp,
                        iconSize = 26.dp,
                        containerColor = SurfaceGlassOverlay,
                    )
                }

                // Bottom scrim + seek bar + quick frosted control pills
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color(0xD809090B)),
                            ),
                        )
                        .navigationBarsPadding()
                        .displayCutoutPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val displayedPos = if (isSliderDragging) sliderDragMs else positionMs
                    val safeDuration = durationMs.coerceAtLeast(1L)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = MediaFormatters.formatTimestamp(displayedPos),
                            color = PrimaryWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Slider(
                            value = (displayedPos.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                isSliderDragging = true
                                sliderDragMs = (frac * safeDuration).toLong()
                                lastInteractionTick++
                            },
                            onValueChangeFinished = {
                                isSliderDragging = false
                                exoPlayer.seekTo(sliderDragMs)
                                positionMs = sliderDragMs
                                persistProgress(sliderDragMs, durationMs)
                                lastInteractionTick++
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = PrimaryWhite,
                                activeTrackColor = XPlayThemeValues.tokens.accent,
                                inactiveTrackColor = ProgressTrack,
                            ),
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = MediaFormatters.formatTimestamp(durationMs),
                            color = TextMuted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ControlPillButton(
                            icon = Icons.Outlined.Speed,
                            label = formatSpeedLabel(currentSpeed),
                            onClick = {
                                showSpeedSheet = true
                                lastInteractionTick++
                            },
                        )
                        ControlPillButton(
                            icon = Icons.Outlined.AspectRatio,
                            label = aspectMode.label,
                            onClick = {
                                aspectMode = aspectMode.next()
                                zoomScale = 1f
                                panX = 0f
                                panY = 0f
                                showTransientBanner("Aspect: ${aspectMode.label}")
                                lastInteractionTick++
                            },
                        )
                        ControlPillButton(
                            icon = Icons.Outlined.Subtitles,
                            label = "Tracks",
                            onClick = {
                                showTrackSheet = true
                                lastInteractionTick++
                            },
                        )
                        ControlPillButton(
                            icon = Icons.Outlined.Headphones,
                            label = "Audio",
                            onClick = {
                                val currentPos = exoPlayer.currentPosition.coerceAtLeast(0L)
                                persistProgress(currentPos, exoPlayer.duration)
                                onPlayAsAudio(currentPos)
                            },
                        )
                        Spacer(modifier = Modifier.weight(1f))
                        if (zoomScale > 1.05f) {
                            ControlPillButton(
                                icon = Icons.Outlined.AspectRatio,
                                label = "Reset",
                                onClick = {
                                    zoomScale = 1f
                                    panX = 0f
                                    panY = 0f
                                    lastInteractionTick++
                                },
                            )
                        }
                    }
                }
            }
        }

        // Speed selector modal sheet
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

        // Audio & Subtitle track selector sheet (+ SAF external subtitle import)
        if (showTrackSheet) {
            TrackSelectorSheet(
                audioTracks = audioOptions,
                subtitleTracks = subtitleOptions,
                ffmpegAvailable = ffmpegAvailable,
                onSelectAudio = { option ->
                    val group = option.mediaTrackGroup ?: return@TrackSelectorSheet
                    exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                        .buildUpon()
                        .setOverrideForType(TrackSelectionOverride(group, option.trackIndex))
                        .build()
                    showTransientBanner("Audio: ${option.label}")
                },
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
                        showTransientBanner("Subtitle: ${option.label}")
                    }
                    exoPlayer.trackSelectionParameters = builder.build()
                },
                onImportExternalSubtitle = {
                    subtitlePickerLauncher.launch(arrayOf("*/*"))
                },
                onDismiss = { showTrackSheet = false },
            )
        }
    }
}

@Composable
private fun ControlPillButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .height(38.dp)
            .pressScale(interaction, pressedScale = 0.94f)
            .clip(CircleShape)
            .background(SurfaceGlassOverlay)
            .border(1.dp, BorderGlassControl, CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PrimaryWhite,
            modifier = Modifier.size(16.dp),
        )
        Text(
            text = label,
            color = PrimaryWhite,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

@Composable
private fun VerticalLevelOsd(
    icon: ImageVector,
    fraction: Float,
    percentLabel: String,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceGlassOverlay)
            .border(1.dp, BorderGlassControl, RoundedCornerShape(18.dp))
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = PrimaryWhite,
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
                    .background(PrimaryWhite),
            )
        }
        Text(
            text = percentLabel,
            color = PrimaryWhite,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
