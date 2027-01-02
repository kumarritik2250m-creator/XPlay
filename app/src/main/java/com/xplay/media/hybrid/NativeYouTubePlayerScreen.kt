package com.xplay.media.hybrid

import android.app.Activity
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val PlayerSheetBg = Color(0xFF1C1D23)
private val PlayerPillBg = Color(0xA6141418)
private val MiniPlayerBg = Color(0xFF141416)
private val SponsorBarColor = Color(0xFF22C55E)
private val IntroBarColor = Color(0xFF38BDF8)
private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

/**
 * Native Media3 ExoPlayer surface & controls designed to run seamlessly inside:
 * - Docked top 16:9 watch slot above the live m.youtube.com/watch WebView
 * - Landscape fullscreen (brightness, volume, and long-press 2x speed)
 * - Full-bleed system PiP (zero chrome, zero padding, zero pause-loop)
 */
@OptIn(UnstableApi::class)
@Composable
internal fun NativeYouTubePlayerScreen(
    isInPipMode: Boolean,
    isFullscreen: Boolean,
    onMinimize: () -> Unit,
    onToggleFullscreen: () -> Unit,
    onEnterAudioOnly: () -> Unit,
    onDownloadUrl: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val appFont = XPlayThemeValues.tokens.appFontFamily
    val accentColor = XPlayThemeValues.tokens.accent

    val isResolving by NativePlayerBridge.isResolving.collectAsStateWithLifecycle()
    val stream by NativePlayerBridge.activeStream.collectAsStateWithLifecycle()
    val isPlaying by NativePlayerBridge.isPlaying.collectAsStateWithLifecycle()
    val isBuffering by NativePlayerBridge.isBuffering.collectAsStateWithLifecycle()
    val positionMs by NativePlayerBridge.positionMs.collectAsStateWithLifecycle()
    val durationMs by NativePlayerBridge.durationMs.collectAsStateWithLifecycle()
    val selectedQuality by NativePlayerBridge.selectedQuality.collectAsStateWithLifecycle()
    val playbackSpeed by NativePlayerBridge.playbackSpeed.collectAsStateWithLifecycle()
    val sponsorSegments by NativePlayerBridge.sponsorSegments.collectAsStateWithLifecycle()
    val skippedToast by NativePlayerBridge.skippedToast.collectAsStateWithLifecycle()

    var controlsVisible by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var showQualityMenu by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var seekRippleText by remember { mutableStateOf<String?>(null) }

    // Gesture states (fullscreen: brightness, volume, long-press 2x speed)
    var hudVisible by remember { mutableStateOf(false) }
    var hudIsBrightness by remember { mutableStateOf(false) }
    var hudPercent by remember { mutableIntStateOf(50) }
    var lastVolumeStep by remember { mutableIntStateOf(-1) }
    var brightnessFloat by remember { mutableFloatStateOf(0.5f) }
    var isSpeedBoostActive by remember { mutableStateOf(false) }
    var speedBeforeBoost by remember { mutableFloatStateOf(1.0f) }
    var isVerticalDragging by remember { mutableStateOf(false) }
    var dockedDragAccumulator by remember { mutableFloatStateOf(0f) }

    // Manage landscape orientation & immersive system bars strictly during fullscreen
    DisposableEffect(isFullscreen, isInPipMode) {
        if (activity != null && !isInPipMode) {
            val controller = WindowInsetsControllerCompat(activity.window, activity.window.decorView)
            if (isFullscreen) {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                controller.systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
        onDispose { }
    }

    // Restore orientation, system bars & screen brightness when leaving player completely
    DisposableEffect(Unit) {
        val prevBrightness =
            activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        onDispose {
            if (isSpeedBoostActive) {
                NativePlayerBridge.setSpeed(speedBeforeBoost)
            }
            activity?.let { act ->
                if (!act.isInPictureInPictureMode) {
                    act.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    WindowInsetsControllerCompat(act.window, act.window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
                val attrs = act.window.attributes
                attrs.screenBrightness = prevBrightness
                act.window.attributes = attrs
            }
        }
    }

    // Back in fullscreen returns to docked watch view; Back in docked minimizes to feed
    BackHandler(enabled = isFullscreen && !isInPipMode) {
        onToggleFullscreen()
    }

    // Auto-hide controls after 3s of playback with no interaction
    LaunchedEffect(
        controlsVisible,
        isPlaying,
        interactionTick,
        showQualityMenu,
        showSpeedMenu,
        isScrubbing,
        isResolving,
    ) {
        if (!controlsVisible || !isPlaying || showQualityMenu || showSpeedMenu || isScrubbing || isResolving) {
            return@LaunchedEffect
        }
        delay(3_000L)
        controlsVisible = false
    }

    // Auto-clear SponsorBlock toast pill
    LaunchedEffect(skippedToast) {
        if (skippedToast != null) {
            delay(2_200L)
            NativePlayerBridge.clearSkippedToast()
        }
    }

    // Auto-clear double-tap seek indicator
    LaunchedEffect(seekRippleText) {
        if (seekRippleText != null) {
            delay(650L)
            seekRippleText = null
        }
    }

    val effectiveDuration = durationMs.coerceAtLeast(stream?.durationMs ?: 0L)
    val displayPos = if (isScrubbing) scrubPositionMs else positionMs
    val currentChapter = remember(stream, displayPos) {
        stream?.chapters?.lastOrNull { it.startTimeMs <= displayPos }
    }

    Box(
        modifier = modifier
            .background(Color.Black)
            .onSizeChanged { containerSize = it },
    ) {
        // Stable ExoPlayer surface (collect playerFlow reactively so PlayerView binds as soon as service attaches)
        val activePlayer by NativePlayerBridge.playerFlow.collectAsStateWithLifecycle()
        if (activePlayer != null) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT,
                        )
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setShutterBackgroundColor(android.graphics.Color.BLACK)
                        setBackgroundColor(android.graphics.Color.BLACK)
                        player = activePlayer
                    }
                },
                update = { view ->
                    if (view.player !== activePlayer) {
                        view.player = activePlayer
                    }
                },
            )
        }

        // Pure full-bleed video surface in system PiP
        if (isInPipMode) {
            return@Box
        }

        // Gesture layer (tap, double-tap ±10s, fullscreen long-press 2x, fullscreen brightness/volume, docked swipe-down minimize)
        if (!isResolving && stream != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(containerSize.width, isFullscreen) {
                        detectTapGestures(
                            onTap = {
                                if (!isSpeedBoostActive) {
                                    controlsVisible = !controlsVisible
                                    interactionTick++
                                }
                            },
                            onDoubleTap = { offset ->
                                if (isSpeedBoostActive) return@detectTapGestures
                                val w = containerSize.width.coerceAtLeast(1)
                                if (offset.x < w / 2f) {
                                    NativePlayerBridge.seekRelative(-10_000L)
                                    seekRippleText = "-10s"
                                } else {
                                    NativePlayerBridge.seekRelative(10_000L)
                                    seekRippleText = "+10s"
                                }
                                interactionTick++
                            },
                            onLongPress = {
                                if (isFullscreen && !isVerticalDragging) {
                                    speedBeforeBoost = NativePlayerBridge.playbackSpeed.value
                                    isSpeedBoostActive = true
                                    NativePlayerBridge.setSpeed(2.0f)
                                }
                            },
                            onPress = {
                                try {
                                    tryAwaitRelease()
                                } finally {
                                    if (isSpeedBoostActive) {
                                        isSpeedBoostActive = false
                                        NativePlayerBridge.setSpeed(speedBeforeBoost)
                                    }
                                }
                            },
                        )
                    }
                    .pointerInput(containerSize.height, containerSize.width, isFullscreen) {
                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
                                if (isSpeedBoostActive) return@detectVerticalDragGestures
                                isVerticalDragging = true
                                if (isFullscreen) {
                                    val w = containerSize.width.coerceAtLeast(1)
                                    hudIsBrightness = startOffset.x < w / 2f
                                    if (hudIsBrightness) {
                                        val currentAttr = activity?.window?.attributes?.screenBrightness ?: -1f
                                        brightnessFloat = if (currentAttr in 0f..1f) currentAttr else 0.5f
                                        hudPercent = (brightnessFloat * 100f).roundToInt().coerceIn(0, 100)
                                    } else {
                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                        val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                        lastVolumeStep = curVol
                                        hudPercent = ((curVol.toFloat() / maxVol) * 100f).roundToInt().coerceIn(0, 100)
                                    }
                                    hudVisible = true
                                } else {
                                    dockedDragAccumulator = 0f
                                }
                            },
                            onDragEnd = {
                                if (!isFullscreen && dockedDragAccumulator > 140f) {
                                    onMinimize()
                                }
                                dockedDragAccumulator = 0f
                                isVerticalDragging = false
                                hudVisible = false
                            },
                            onDragCancel = {
                                dockedDragAccumulator = 0f
                                isVerticalDragging = false
                                hudVisible = false
                            },
                            onVerticalDrag = { _, dragAmount ->
                                if (isSpeedBoostActive) return@detectVerticalDragGestures
                                if (!isFullscreen) {
                                    dockedDragAccumulator += dragAmount
                                    return@detectVerticalDragGestures
                                }
                                val h = containerSize.height.coerceAtLeast(1).toFloat()
                                val delta = -dragAmount / (h * 0.7f)
                                if (hudIsBrightness) {
                                    val next = (brightnessFloat + delta).coerceIn(0.02f, 1f)
                                    if (kotlin.math.abs(next - brightnessFloat) >= 0.01f) {
                                        brightnessFloat = next
                                        hudPercent = (next * 100f).roundToInt().coerceIn(0, 100)
                                        activity?.window?.let { win ->
                                            val attrs = win.attributes
                                            attrs.screenBrightness = next
                                            win.attributes = attrs
                                        }
                                    }
                                } else {
                                    val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                                    val nextPct = (hudPercent + delta * 100f).roundToInt().coerceIn(0, 100)
                                    hudPercent = nextPct
                                    val targetStep = ((nextPct / 100f) * maxVol).roundToInt().coerceIn(0, maxVol)
                                    if (targetStep != lastVolumeStep) {
                                        lastVolumeStep = targetStep
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetStep, 0)
                                    }
                                }
                            },
                        )
                    },
            )
        }

        // Sleek silent resolving placeholder (zero error banner, zero mode toggle)
        if (isResolving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black),
            ) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize player",
                        tint = Color.White,
                    )
                }
                CircularProgressIndicator(
                    color = accentColor,
                    strokeWidth = 2.5.dp,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(30.dp),
                )
            }
            return@Box
        }

        // Buffering spinner centered over video when controls are hidden
        if (isBuffering && !controlsVisible) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 2.5.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(32.dp),
            )
        }

        // 2x Speed boost indicator (fullscreen long-press)
        AnimatedVisibility(
            visible = isSpeedBoostActive,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = if (isFullscreen) 24.dp else 10.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xD9141418))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = "2×",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = appFont,
                )
            }
        }

        // Double-tap seek feedback badge
        AnimatedVisibility(
            visible = seekRippleText != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xCC141418))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    text = seekRippleText.orEmpty(),
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFont,
                )
            }
        }

        // Fullscreen vertical-drag HUD (Brightness / Volume)
        AnimatedVisibility(
            visible = hudVisible && isFullscreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 56.dp),
        ) {
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xD9141418))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = if (hudIsBrightness) Icons.Rounded.BrightnessMedium else Icons.AutoMirrored.Rounded.VolumeUp,
                    contentDescription = if (hudIsBrightness) "Brightness" else "Volume",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "$hudPercent%",
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFont,
                )
            }
        }

        // Subtle SponsorBlock auto-skip toast pill
        AnimatedVisibility(
            visible = skippedToast != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = if (controlsVisible) 48.dp else 12.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xE0141418))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            ) {
                Text(
                    text = skippedToast.orEmpty(),
                    color = SponsorBarColor,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFont,
                )
            }
        }

        // Auto-hiding Material 3 dark controls overlay (no mode toggle)
        AnimatedVisibility(
            visible = controlsVisible && stream != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.fillMaxSize(),
        ) {
            val active = stream ?: return@AnimatedVisibility
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color(0xBD000000),
                            0.28f to Color.Transparent,
                            0.68f to Color.Transparent,
                            1f to Color(0xCF000000),
                        ),
                    ),
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .then(if (isFullscreen) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(
                        onClick = {
                            if (isFullscreen) onToggleFullscreen() else onMinimize()
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowDown,
                            contentDescription = if (isFullscreen) "Exit fullscreen" else "Minimize player",
                            tint = Color.White,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    if (isFullscreen) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 6.dp),
                        ) {
                            Text(
                                text = active.title,
                                color = PrimaryWhite,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = appFont,
                            )
                            Text(
                                text = active.channel,
                                color = TextSecondary,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = appFont,
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.weight(1f))
                    }

                    // Quality selector pill
                    Box {
                        val shortLabel = if (selectedQuality == "Audio-Only") "Audio" else selectedQuality
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(PlayerPillBg)
                                .clickable {
                                    showQualityMenu = true
                                    interactionTick++
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = shortLabel,
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = appFont,
                            )
                        }
                        DropdownMenu(
                            expanded = showQualityMenu,
                            onDismissRequest = { showQualityMenu = false },
                            modifier = Modifier.background(PlayerSheetBg),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            active.qualityOptions.forEach { opt ->
                                val isSelected = opt.label.equals(selectedQuality, ignoreCase = true)
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = opt.label,
                                            color = if (isSelected) accentColor else PrimaryWhite,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            fontFamily = appFont,
                                        )
                                    },
                                    onClick = {
                                        showQualityMenu = false
                                        interactionTick++
                                        NativePlayerBridge.selectQuality(opt.label)
                                    },
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(5.dp))

                    // Playback speed pill
                    Box {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(7.dp))
                                .background(PlayerPillBg)
                                .clickable {
                                    showSpeedMenu = true
                                    interactionTick++
                                }
                                .padding(horizontal = 7.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = formatSpeed(playbackSpeed),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = appFont,
                            )
                        }
                        DropdownMenu(
                            expanded = showSpeedMenu,
                            onDismissRequest = { showSpeedMenu = false },
                            modifier = Modifier.background(PlayerSheetBg),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            SPEED_OPTIONS.forEach { sp ->
                                val isSelected = kotlin.math.abs(sp - playbackSpeed) < 0.01f
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = formatSpeed(sp),
                                            color = if (isSelected) accentColor else PrimaryWhite,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            fontFamily = appFont,
                                        )
                                    },
                                    onClick = {
                                        showSpeedMenu = false
                                        interactionTick++
                                        NativePlayerBridge.setSpeed(sp)
                                    },
                                )
                            }
                        }
                    }

                    // Audio-Only button (keeps background notification playing)
                    IconButton(
                        onClick = {
                            interactionTick++
                            onEnterAudioOnly()
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = "Audio-Only background mode",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }

                    // Download button
                    IconButton(
                        onClick = {
                            interactionTick++
                            onDownloadUrl(active.originalUrl)
                        },
                        modifier = Modifier.size(34.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download video",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp),
                        )
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(if (isFullscreen) 32.dp else 22.dp),
                ) {
                    IconButton(
                        onClick = {
                            NativePlayerBridge.seekRelative(-10_000L)
                            interactionTick++
                        },
                        modifier = Modifier
                            .size(if (isFullscreen) 48.dp else 40.dp)
                            .clip(CircleShape)
                            .background(Color(0x66141418)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(if (isFullscreen) 28.dp else 24.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(if (isFullscreen) 64.dp else 52.dp)
                            .clip(CircleShape)
                            .background(Color(0x99141418))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                NativePlayerBridge.togglePlayPause()
                                interactionTick++
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (isBuffering) {
                            CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(if (isFullscreen) 30.dp else 24.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(if (isFullscreen) 38.dp else 32.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            NativePlayerBridge.seekRelative(10_000L)
                            interactionTick++
                        },
                        modifier = Modifier
                            .size(if (isFullscreen) 48.dp else 40.dp)
                            .clip(CircleShape)
                            .background(Color(0x66141418)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(if (isFullscreen) 28.dp else 24.dp),
                        )
                    }
                }

                // Bottom Bar: Timestamps + Scrubber + Chapter & SponsorBlock ticks + Fullscreen rotate button
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .then(if (isFullscreen) Modifier.navigationBarsPadding() else Modifier)
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (active.isLive) "LIVE" else "${formatTimeMs(displayPos)} / ${formatTimeMs(effectiveDuration)}",
                            color = if (active.isLive) accentColor else Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = appFont,
                        )
                        if (currentChapter != null && isFullscreen) {
                            Text(
                                text = "· ${currentChapter.title}",
                                color = TextSecondary,
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = appFont,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 8.dp),
                            )
                        } else {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                        IconButton(
                            onClick = {
                                interactionTick++
                                onToggleFullscreen()
                            },
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = if (isFullscreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                contentDescription = if (isFullscreen) "Exit fullscreen" else "Fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }

                    if (!active.isLive && effectiveDuration > 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                                    .height(3.dp),
                            ) {
                                val w = size.width
                                val cy = size.height / 2f
                                val dur = effectiveDuration.toFloat().coerceAtLeast(1f)
                                sponsorSegments.forEach { seg ->
                                    val sx = (seg.startMs / dur).coerceIn(0f, 1f) * w
                                    val ex = (seg.endMs / dur).coerceIn(0f, 1f) * w
                                    val segColor =
                                        if (seg.category.equals("sponsor", true)) SponsorBarColor else IntroBarColor
                                    drawLine(
                                        color = segColor.copy(alpha = 0.85f),
                                        start = Offset(sx, cy),
                                        end = Offset(ex.coerceAtLeast(sx + 2f), cy),
                                        strokeWidth = size.height,
                                    )
                                }
                                active.chapters.forEach { ch ->
                                    if (ch.startTimeMs > 0L) {
                                        val x = (ch.startTimeMs / dur).coerceIn(0f, 1f) * w
                                        drawLine(
                                            color = Color.White.copy(alpha = 0.85f),
                                            start = Offset(x, -3f),
                                            end = Offset(x, size.height + 3f),
                                            strokeWidth = 2f,
                                        )
                                    }
                                }
                            }

                            Slider(
                                value = (displayPos.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f),
                                onValueChange = { fraction ->
                                    isScrubbing = true
                                    scrubPositionMs = (fraction * effectiveDuration).toLong()
                                    interactionTick++
                                },
                                onValueChangeFinished = {
                                    isScrubbing = false
                                    NativePlayerBridge.seekTo(scrubPositionMs)
                                    interactionTick++
                                },
                                colors = SliderDefaults.colors(
                                    thumbColor = accentColor,
                                    activeTrackColor = accentColor,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.25f),
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Compact YouTube-style bottom Miniplayer Bar displayed over the WebView feed
 * when the docked watch player is minimized or switched to Audio-Only mode.
 */
@Composable
internal fun NativeMiniPlayerBar(
    onExpand: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stream by NativePlayerBridge.activeStream.collectAsStateWithLifecycle()
    val isPlaying by NativePlayerBridge.isPlaying.collectAsStateWithLifecycle()
    val positionMs by NativePlayerBridge.positionMs.collectAsStateWithLifecycle()
    val durationMs by NativePlayerBridge.durationMs.collectAsStateWithLifecycle()
    val appFont = XPlayThemeValues.tokens.appFontFamily
    val accentColor = XPlayThemeValues.tokens.accent
    val active = stream ?: return

    val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MiniPlayerBg)
            .clickable { onExpand() },
    ) {
        LinearProgressIndicator(
            progress = { progress },
            color = accentColor,
            trackColor = Color.White.copy(alpha = 0.14f),
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (!active.thumbnailUrl.isNullOrBlank()) {
                AsyncImage(
                    model = active.thumbnailUrl,
                    contentDescription = active.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 64.dp, height = 38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(width = 64.dp, height = 38.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF242428)),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = active.title,
                    color = PrimaryWhite,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = appFont,
                )
                Text(
                    text = active.channel,
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontFamily = appFont,
                )
            }
            IconButton(
                onClick = { NativePlayerBridge.togglePlayPause() },
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    tint = Color.White,
                )
            }
            IconButton(
                onClick = onClose,
                modifier = Modifier.size(36.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close player",
                    tint = TextSecondary,
                )
            }
        }
    }
}

private fun formatSpeed(speed: Float): String {
    val rounded = ((speed * 100f).roundToInt() / 100f)
    return if (rounded % 1f == 0f) {
        "${rounded.toInt()}x"
    } else {
        "${String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')}x"
    }
}

private fun formatTimeMs(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%d:%02d", m, s)
    }
}
