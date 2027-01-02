package com.xplay.media.hybrid

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessMedium
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PictureInPictureAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.xplay.media.browser.XPlayWebDebugLog
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

private val PlayerSheetBg = Color(0xFF1C1D23)
private val PlayerPillBg = Color(0x99141418)
private val SponsorBarColor = Color(0xFF22C55E)
private val IntroBarColor = Color(0xFF38BDF8)
private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)

@OptIn(UnstableApi::class)
@Composable
internal fun NativeYouTubePlayerScreen(
    isInPipMode: Boolean,
    onBack: () -> Unit,
    onEnterPip: () -> Unit,
    onEnterAudioOnly: () -> Unit,
    onOpenInWebView: (url: String, videoId: String) -> Unit,
    onDownloadUrl: (String) -> Unit,
) {
    val context = LocalContext.current
    val activity = remember(context) { context as? Activity }
    val clipboard = LocalClipboardManager.current
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }
    val appFont = XPlayThemeValues.tokens.appFontFamily
    val accentColor = XPlayThemeValues.tokens.accent

    val isResolving by NativePlayerBridge.isResolving.collectAsStateWithLifecycle()
    val resolvingUrl by NativePlayerBridge.resolvingUrl.collectAsStateWithLifecycle()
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
    var showOverflowMenu by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var seekRippleText by remember { mutableStateOf<String?>(null) }

    // Leaf gesture HUD states
    var hudVisible by remember { mutableStateOf(false) }
    var hudIsBrightness by remember { mutableStateOf(false) }
    var hudPercent by remember { mutableIntStateOf(50) }
    var lastVolumeStep by remember { mutableIntStateOf(-1) }
    var brightnessFloat by remember { mutableFloatStateOf(0.5f) }

    BackHandler(enabled = !isInPipMode) {
        onBack()
    }

    // Auto-hide controls after 3s of playback with no interaction
    LaunchedEffect(controlsVisible, isPlaying, interactionTick, showQualityMenu, showSpeedMenu, showOverflowMenu, isScrubbing, isResolving) {
        if (!controlsVisible || !isPlaying || showQualityMenu || showSpeedMenu || showOverflowMenu || isScrubbing || isResolving) {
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

    // Restore default screen brightness when leaving player
    DisposableEffect(Unit) {
        val prev = activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        onDispose {
            activity?.window?.let { win ->
                val attrs = win.attributes
                attrs.screenBrightness = prev
                win.attributes = attrs
            }
        }
    }

    val effectiveDuration = durationMs.coerceAtLeast(stream?.durationMs ?: 0L)
    val displayPos = if (isScrubbing) scrubPositionMs else positionMs
    val currentChapter = remember(stream, displayPos) {
        stream?.chapters?.lastOrNull { it.startTimeMs <= displayPos }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it },
    ) {
        // Stable ExoPlayer surface (zero controls, zero padding in PiP)
        val activePlayer = NativePlayerBridge.player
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

        // In PiP mode show ONLY the pure full-bleed video surface
        if (isInPipMode) {
            return@Box
        }

        // Gesture layer (tap to toggle controls, double-tap ±10s, left brightness, right volume)
        if (!isResolving && stream != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(containerSize.width) {
                        detectTapGestures(
                            onTap = {
                                controlsVisible = !controlsVisible
                                interactionTick++
                            },
                            onDoubleTap = { offset ->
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
                        )
                    }
                    .pointerInput(containerSize.height, containerSize.width) {
                        detectVerticalDragGestures(
                            onDragStart = { startOffset ->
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
                            },
                            onDragEnd = { hudVisible = false },
                            onDragCancel = { hudVisible = false },
                            onVerticalDrag = { _, dragAmount ->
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

        // Resolving stream state overlay
        if (isResolving) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0A0A0D))
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                    )
                }
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(36.dp),
                    )
                    Text(
                        text = "Loading native player...",
                        color = PrimaryWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        fontFamily = appFont,
                    )
                    val target = resolvingUrl
                    if (!target.isNullOrBlank()) {
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color(0xFF23252E))
                                .clickable {
                                    val id = YouTubeStreamResolver.extractYouTubeVideoId(target).orEmpty()
                                    onOpenInWebView(target, id)
                                }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                        ) {
                            Text(
                                text = "Open in WebView",
                                color = PrimaryWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                fontFamily = appFont,
                            )
                        }
                    }
                }
            }
            return@Box
        }

        // Buffering spinner centered over video
        if (isBuffering && !controlsVisible) {
            CircularProgressIndicator(
                color = Color.White,
                strokeWidth = 3.dp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(40.dp),
            )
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
                    .padding(horizontal = 18.dp, vertical = 10.dp),
            ) {
                Text(
                    text = seekRippleText.orEmpty(),
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFont,
                )
            }
        }

        // Minimal vertical-drag HUD (Brightness / Volume)
        AnimatedVisibility(
            visible = hudVisible,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 64.dp),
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
                .navigationBarsPadding()
                .padding(bottom = if (controlsVisible) 108.dp else 28.dp),
        ) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xE0141418))
                    .padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    text = skippedToast.orEmpty(),
                    color = SponsorBarColor,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFamily = appFont,
                )
            }
        }

        // Auto-hiding Material 3 dark controls overlay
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
                            0f to Color(0xC8000000),
                            0.24f to Color.Transparent,
                            0.72f to Color.Transparent,
                            1f to Color(0xD8000000),
                        ),
                    ),
            ) {
                // Top Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back to feed",
                            tint = Color.White,
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp),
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
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = appFont,
                        )
                    }

                    // Quality selector pill
                    Box {
                        val shortLabel = if (selectedQuality == "Audio-Only") "Audio" else selectedQuality
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(PlayerPillBg)
                                .clickable {
                                    showQualityMenu = true
                                    interactionTick++
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = shortLabel,
                                color = Color.White,
                                fontSize = 11.5.sp,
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

                    Spacer(modifier = Modifier.width(6.dp))

                    // Speed selector pill
                    Box {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(PlayerPillBg)
                                .clickable {
                                    showSpeedMenu = true
                                    interactionTick++
                                }
                                .padding(horizontal = 8.dp, vertical = 5.dp),
                        ) {
                            Text(
                                text = formatSpeed(playbackSpeed),
                                color = Color.White,
                                fontSize = 11.5.sp,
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

                    // Audio-Only button
                    IconButton(
                        onClick = {
                            interactionTick++
                            onEnterAudioOnly()
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Headphones,
                            contentDescription = "Background Audio-Only",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // PiP button
                    IconButton(
                        onClick = {
                            interactionTick++
                            onEnterPip()
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PictureInPictureAlt,
                            contentDescription = "Picture-in-Picture",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Download button
                    IconButton(
                        onClick = {
                            interactionTick++
                            onDownloadUrl(active.originalUrl)
                        },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Download,
                            contentDescription = "Download video",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }

                    // Overflow menu ("Open in WebView" + "Copy Debug Log")
                    Box {
                        IconButton(
                            onClick = {
                                showOverflowMenu = true
                                interactionTick++
                            },
                            modifier = Modifier.size(36.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false },
                            modifier = Modifier.background(PlayerSheetBg),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Open in WebView",
                                        color = PrimaryWhite,
                                        fontFamily = appFont,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open in WebView",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    onOpenInWebView(active.originalUrl, active.videoId)
                                },
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "Copy Debug Log",
                                        color = PrimaryWhite,
                                        fontFamily = appFont,
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.BugReport,
                                        contentDescription = "Copy debug log",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    clipboard.setText(AnnotatedString(XPlayWebDebugLog.dump()))
                                    Toast.makeText(context, "Debug log copied", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                }

                // Center Transport Controls
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    IconButton(
                        onClick = {
                            NativePlayerBridge.seekRelative(-10_000L)
                            interactionTick++
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x66141418)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(64.dp)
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
                                strokeWidth = 3.dp,
                                modifier = Modifier.size(30.dp),
                            )
                        } else {
                            Icon(
                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (isPlaying) "Pause" else "Play",
                                tint = Color.White,
                                modifier = Modifier.size(38.dp),
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            NativePlayerBridge.seekRelative(10_000L)
                            interactionTick++
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(Color(0x66141418)),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                // Bottom Bar: Timestamps + Active Chapter + Timeline Scrubber with Chapter & SponsorBlock ticks
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = if (active.isLive) "LIVE" else "${formatTimeMs(displayPos)} / ${formatTimeMs(effectiveDuration)}",
                            color = if (active.isLive) accentColor else Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = appFont,
                        )
                        if (currentChapter != null) {
                            Text(
                                text = currentChapter.title,
                                color = TextSecondary,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = appFont,
                                modifier = Modifier.padding(start = 12.dp),
                            )
                        }
                    }

                    if (!active.isLive && effectiveDuration > 0L) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(34.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            // Chapter markers & SponsorBlock segments drawn behind Slider thumb
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp)
                                    .height(4.dp),
                            ) {
                                val w = size.width
                                val cy = size.height / 2f
                                val dur = effectiveDuration.toFloat().coerceAtLeast(1f)
                                sponsorSegments.forEach { seg ->
                                    val sx = (seg.startMs / dur).coerceIn(0f, 1f) * w
                                    val ex = (seg.endMs / dur).coerceIn(0f, 1f) * w
                                    val segColor = if (seg.category.equals("sponsor", true)) SponsorBarColor else IntroBarColor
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
                                            start = Offset(x, -4f),
                                            end = Offset(x, size.height + 4f),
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
