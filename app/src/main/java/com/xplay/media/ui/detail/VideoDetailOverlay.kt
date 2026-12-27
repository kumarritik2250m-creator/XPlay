@file:OptIn(ExperimentalLayoutApi::class)

package com.xplay.media.ui.detail

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.VideoFolderSummary
import com.xplay.media.data.model.VideoItem
import com.xplay.media.ui.components.AnimatedEqualizerBars
import com.xplay.media.ui.components.BlurredBackdropImage
import com.xplay.media.ui.components.FolderDropdownPill
import com.xplay.media.ui.components.GlassBadge
import com.xplay.media.ui.components.GlassCircleButton
import com.xplay.media.ui.components.VideoCarouselCard
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.components.shareVideo
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.CanvasDetail
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.OnWhiteMuted
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.SurfaceGlassSubtle
import com.xplay.media.ui.theme.TextMetadata
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DetailSheetTab(val label: String) {
    VIDEOS("Videos"),
    MUSIC("Music"),
    VAULT("Vault"),
}

/**
 * Video Preview Reel (design_refs/01_hero_reel.png) seamlessly morphing via
 * velocity-aware drag/spring into the Swipe-Up Blurred Mini-Player Detail Sheet
 * (design_refs/02_swipe_blur_sheet.png & 03_horizontal_row.png).
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun VideoDetailOverlay(
    initialVideo: VideoItem,
    allVideos: List<VideoItem>,
    allAudio: List<AudioItem>,
    folders: List<VideoFolderSummary>,
    onDismiss: () -> Unit,
    onPlayVideo: (VideoItem) -> Unit,
    onExtractMp3: (VideoItem) -> Unit,
    onMoveToVault: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
    vaultCount: Int = 0,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit = { _, _ -> },
    onOpenMusicTab: () -> Unit = {},
    onOpenVaultTab: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    var activeVideo by remember(initialVideo.mediaKey) { mutableStateOf(initialVideo) }
    var selectedTab by remember { mutableStateOf(DetailSheetTab.VIDEOS) }
    var selectedFolderId by remember(initialVideo.bucketId) { mutableStateOf<String?>(initialVideo.bucketId) }

    // 0f = State 1 (Hero Preview Reel), 1f = State 2 (Expanded Blurred Mini-Player Sheet)
    val expansion = remember { Animatable(0f) }
    val snapSpring = remember {
        spring<Float>(
            dampingRatio = 0.85f,
            stiffness = 360f,
        )
    }
    val dragDistancePx = remember(density) { with(density) { 280.dp.toPx() } }

    // Muted inline Media3 ExoPlayer preview
    var isPreviewPlaying by remember { mutableStateOf(false) }
    var hasRenderedFirstFrame by remember { mutableStateOf(false) }
    var previewProgress by remember { mutableFloatStateOf(0f) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = true
        }
    }

    LaunchedEffect(activeVideo.contentUri) {
        hasRenderedFirstFrame = false
        previewProgress = activeVideo.progressFraction
        try {
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.parse(activeVideo.contentUri)))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        } catch (_: Throwable) {
            isPreviewPlaying = false
        }
    }

    DisposableEffect(exoPlayer, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                isPreviewPlaying = isPlaying
            }

            override fun onRenderedFirstFrame() {
                hasRenderedFirstFrame = true
            }
        }
        exoPlayer.addListener(listener)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> exoPlayer.pause()
                Lifecycle.Event.ON_RESUME -> exoPlayer.play()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    // Update mini-player progress bar smoothly only while actively playing
    LaunchedEffect(exoPlayer, isPreviewPlaying) {
        while (isPreviewPlaying) {
            val dur = exoPlayer.duration
            if (dur > 0L) {
                previewProgress = (exoPlayer.currentPosition.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            delay(250L)
        }
    }

    // System / predictive Back collapses expanded sheet -> Hero Preview -> exits to Home
    BackHandler {
        if (expansion.value > 0.35f) {
            scope.launch { expansion.animateTo(0f, snapSpring) }
        } else {
            onDismiss()
        }
    }

    val expansionValue = expansion.value.coerceIn(0f, 1f)
    val reelAlpha = (1f - expansionValue * 1.45f).coerceIn(0f, 1f)
    val sheetAlpha = ((expansionValue - 0.12f) / 0.88f).coerceIn(0f, 1f)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasDetail),
    ) {
        // ============================================================
        // STATE 1: Full-Bleed Hero Preview Reel (01_hero_reel.png)
        // ============================================================
        if (reelAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(dragDistancePx) {
                        val tracker = VelocityTracker()
                        detectVerticalDragGestures(
                            onDragStart = { tracker.resetTracking() },
                            onVerticalDrag = { change, dragAmount ->
                                change.consume()
                                tracker.addPosition(change.uptimeMillis, change.position)
                                val delta = -dragAmount / dragDistancePx
                                val rawTarget = expansion.value + delta
                                // Subtle damping beyond natural bounds (emil-design-eng)
                                val next = when {
                                    rawTarget < 0f -> rawTarget * 0.18f
                                    rawTarget > 1f -> 1f + (rawTarget - 1f) * 0.18f
                                    else -> rawTarget
                                }
                                scope.launch { expansion.snapTo(next) }
                            },
                            onDragEnd = {
                                val velocityY = tracker.calculateVelocity().y
                                val target = when {
                                    velocityY < -650f -> 1f // quick flick up expands
                                    velocityY > 650f -> 0f  // quick flick down collapses
                                    expansion.value >= 0.35f -> 1f
                                    else -> 0f
                                }
                                scope.launch { expansion.animateTo(target, snapSpring) }
                            },
                            onDragCancel = {
                                val target = if (expansion.value >= 0.5f) 1f else 0f
                                scope.launch { expansion.animateTo(target, snapSpring) }
                            },
                        )
                    }
                    .graphicsLayer {
                        alpha = reelAlpha
                        val s = 1f - expansionValue * 0.06f
                        scaleX = s
                        scaleY = s
                        translationY = -expansionValue * 48f
                    },
            ) {
                // Full-bleed preview thumbnail fallback + live muted Media3 preview above
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.66f)
                        .align(Alignment.TopCenter),
                ) {
                    AsyncImage(
                        model = Uri.parse(activeVideo.contentUri),
                        contentDescription = activeVideo.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )

                    if (expansionValue < 0.5f) {
                        AndroidView(
                            factory = { ctx ->
                                PlayerView(ctx).apply {
                                    useController = false
                                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    player = exoPlayer
                                    layoutParams = FrameLayout.LayoutParams(
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                        ViewGroup.LayoutParams.MATCH_PARENT,
                                    )
                                }
                            },
                            update = { view ->
                                if (view.player !== exoPlayer) {
                                    view.player = exoPlayer
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = if (hasRenderedFirstFrame) 1f else 0f
                                },
                        )
                    }
                }

                // Multi-stop bottom gradient scrim fading seamlessly into #0A0A0C
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0x660A0A0C),
                                0.24f to Color.Transparent,
                                0.44f to Color(0x550A0A0C),
                                0.62f to Color(0xEC0A0A0C),
                                0.72f to CanvasDetail,
                                1.0f to CanvasDetail,
                            ),
                        ),
                )

                // Top-left Close + top-right Share inside Preview Reel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 10.dp)
                        .align(Alignment.TopCenter),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassCircleButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Close preview",
                        onClick = onDismiss,
                        visualSize = 40.dp,
                    )
                    GlassCircleButton(
                        icon = Icons.Outlined.Send,
                        contentDescription = "Share video",
                        onClick = { shareVideo(context, activeVideo) },
                        visualSize = 40.dp,
                        iconSize = 18.dp,
                    )
                }

                // Bottom metadata & thumb-zone action row matching 01_hero_reel.png
                ReelMetadataFooter(
                    video = activeVideo,
                    onPlay = { onPlayVideo(activeVideo) },
                    onExtractMp3 = { onExtractMp3(activeVideo) },
                    onMoveToVault = { onMoveToVault(activeVideo) },
                    onExpandDetails = {
                        scope.launch { expansion.animateTo(1f, snapSpring) }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                )
            }
        }

        // ============================================================
        // STATE 2: Swipe-Up Blurred Mini-Player Sheet (02_swipe_blur_sheet.png)
        // ============================================================
        if (sheetAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = sheetAlpha
                        translationY = (1f - expansionValue) * 90f
                    },
            ) {
                // Dynamic blurred video frame backdrop across top half
                BlurredBackdropImage(
                    contentUri = activeVideo.contentUri,
                    modifier = Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.62f)
                        .align(Alignment.TopCenter),
                )

                // Dark vignette melting blurred backdrop smoothly into #0A0A0C
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                0.0f to Color(0x880A0A0C),
                                0.25f to Color(0x450A0A0C),
                                0.50f to Color(0xDB0A0A0C),
                                0.64f to CanvasDetail,
                                1.0f to CanvasDetail,
                            ),
                        ),
                )

                val scrollState = rememberScrollState()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                        .verticalScroll(scrollState)
                        .navigationBarsPadding()
                        .padding(bottom = 28.dp),
                ) {
                    // Top header zone supports swipe-down to collapse smoothly back to State 1
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pointerInput(dragDistancePx) {
                                val tracker = VelocityTracker()
                                detectVerticalDragGestures(
                                    onDragStart = { tracker.resetTracking() },
                                    onVerticalDrag = { change, dragAmount ->
                                        if (scrollState.value == 0 && (dragAmount > 0f || expansion.value < 1f)) {
                                            change.consume()
                                            tracker.addPosition(change.uptimeMillis, change.position)
                                            val next = (expansion.value - dragAmount / dragDistancePx)
                                                .coerceIn(0f, 1.05f)
                                            scope.launch { expansion.snapTo(next) }
                                        }
                                    },
                                    onDragEnd = {
                                        val velocityY = tracker.calculateVelocity().y
                                        val target = when {
                                            velocityY > 650f -> 0f
                                            expansion.value < 0.65f -> 0f
                                            else -> 1f
                                        }
                                        scope.launch { expansion.animateTo(target, snapSpring) }
                                    },
                                    onDragCancel = {
                                        scope.launch { expansion.animateTo(1f, snapSpring) }
                                    },
                                )
                            },
                    ) {
                        // Top Bar: top-left X close + top-right Share circle
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GlassCircleButton(
                                icon = Icons.Outlined.Close,
                                contentDescription = "Collapse details",
                                onClick = {
                                    scope.launch { expansion.animateTo(0f, snapSpring) }
                                },
                                visualSize = 40.dp,
                            )
                            GlassCircleButton(
                                icon = Icons.Outlined.Send,
                                contentDescription = "Share video",
                                onClick = { shareVideo(context, activeVideo) },
                                visualSize = 40.dp,
                                iconSize = 18.dp,
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // Mini-player + Animated red equalizer status + Title + Badges
                        ExpandedMiniPlayerHeader(
                            video = activeVideo,
                            exoPlayer = exoPlayer,
                            useLiveVideo = expansionValue >= 0.5f,
                            hasRenderedFirstFrame = hasRenderedFirstFrame,
                            isPlaying = isPreviewPlaying,
                            previewProgress = previewProgress,
                            modifier = Modifier.padding(horizontal = 20.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    // Full-width Action Row: wide white Play pill + 2 circular glass buttons
                    DetailActionRow(
                        video = activeVideo,
                        onPlay = { onPlayVideo(activeVideo) },
                        onExtractMp3 = { onExtractMp3(activeVideo) },
                        onMoveToVault = { onMoveToVault(activeVideo) },
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // ONE Consolidated Dark Glass Metadata Card (1px rgba(255,255,255,0.12) border)
                    ConsolidatedGlassMetadataCard(
                        video = activeVideo,
                        modifier = Modifier.padding(horizontal = 20.dp),
                    )

                    Spacer(modifier = Modifier.height(18.dp))

                    // 3 Red-Underline Tabs: Videos | Music | Vault
                    DetailTabsBar(
                        selectedTab = selectedTab,
                        onSelectTab = { selectedTab = it },
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    // Section Header + Right-side Folder Dropdown Pill + Horizontal 16:9 Carousel
                    val selectedFolderLabel = remember(selectedFolderId, folders) {
                        folders.firstOrNull { it.bucketId == selectedFolderId }?.bucketName
                            ?: "All Folders"
                    }

                    val relatedVideos = remember(allVideos, selectedFolderId) {
                        if (selectedFolderId == null) allVideos
                        else allVideos.filter { it.bucketId == selectedFolderId }
                    }

                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            fadeIn(tween(180, easing = XPlayEaseOutStrong)) togetherWith
                                fadeOut(tween(120, easing = XPlayEaseOutStrong))
                        },
                        label = "detailTabBody",
                    ) { tab ->
                        when (tab) {
                            DetailSheetTab.VIDEOS -> {
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = "Videos",
                                            color = PrimaryWhite,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                        FolderDropdownPill(
                                            selectedLabel = selectedFolderLabel,
                                            folders = folders,
                                            selectedFolderId = selectedFolderId,
                                            onSelectFolder = { selectedFolderId = it },
                                        )
                                    }

                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        items(
                                            items = relatedVideos,
                                            key = { it.mediaKey },
                                        ) { item ->
                                            VideoCarouselCard(
                                                video = item,
                                                cardWidth = 166.dp,
                                                insetProgressBar = false,
                                                showQuickMenu = true,
                                                onClick = { activeVideo = item },
                                                onQuickMenuClick = { onQuickMenu(item) },
                                            )
                                        }
                                    }
                                }
                            }

                            DetailSheetTab.MUSIC -> {
                                DetailAudioSection(
                                    audioTracks = allAudio,
                                    onPlayAudio = onPlayAudio,
                                    onOpenMusicTab = onOpenMusicTab,
                                )
                            }

                            DetailSheetTab.VAULT -> {
                                DetailVaultSection(
                                    vaultCount = vaultCount,
                                    videoTitle = activeVideo.title,
                                    onLockCurrentVideo = { onMoveToVault(activeVideo) },
                                    onOpenVaultTab = onOpenVaultTab,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReelMetadataFooter(
    video: VideoItem,
    onPlay: () -> Unit,
    onExtractMp3: () -> Unit,
    onMoveToVault: () -> Unit,
    onExpandDetails: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val badges = remember(video) {
        buildList {
            video.resolutionBadge?.let { add(it) }
            add(video.formatBadge)
            if (video.hasMultipleAudioTracks) add("Dual Audio")
            if (video.hasSubtitleTracks) add("CC Subtitles")
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(
            text = video.bucketName,
            color = XPlayThemeValues.tokens.accent,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )

        Text(
            text = video.title,
            color = PrimaryWhite,
            fontSize = 30.sp,
            lineHeight = 35.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.6).sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            badges.forEach { badge ->
                GlassBadge(text = badge)
            }
        }

        val summary = remember(video) {
            val resPart = if (video.width > 0 && video.height > 0) "${video.width}×${video.height} · " else ""
            val timePart = if (video.isResumable) "${video.formattedTimeLeft} of ${video.formattedDuration}" else video.formattedDuration
            "${resPart}${video.formattedSize} · $timePart\n${video.displayName}"
        }
        Text(
            text = summary,
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 18.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(4.dp))

        DetailActionRow(
            video = video,
            onPlay = onPlay,
            onExtractMp3 = onExtractMp3,
            onMoveToVault = onMoveToVault,
            showSecondaryHint = true,
        )

        // Subtle swipe-up affordance cue
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .clickable(onClick = onExpandDetails)
                .padding(top = 6.dp, bottom = 2.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.KeyboardArrowUp,
                contentDescription = "Swipe up for details",
                tint = TextMuted,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "Swipe up for details",
                color = TextMuted,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun ExpandedMiniPlayerHeader(
    video: VideoItem,
    exoPlayer: ExoPlayer,
    useLiveVideo: Boolean,
    hasRenderedFirstFrame: Boolean,
    isPlaying: Boolean,
    previewProgress: Float,
    modifier: Modifier = Modifier,
) {
    val badges = remember(video) {
        buildList {
            video.resolutionBadge?.let { add(it) }
            add(video.formatBadge)
            if (video.hasSubtitleTracks) add("CC Subtitles")
        }
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Top-left rounded mini-player with slim white bottom progress bar
        Box(
            modifier = Modifier
                .size(width = 98.dp, height = 118.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF141418))
                .border(1.dp, BorderGlass, RoundedCornerShape(12.dp)),
        ) {
            AsyncImage(
                model = Uri.parse(video.contentUri),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            if (useLiveVideo) {
                AndroidView(
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                            player = exoPlayer
                            layoutParams = FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                        }
                    },
                    update = { view ->
                        if (view.player !== exoPlayer) view.player = exoPlayer
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            alpha = if (hasRenderedFirstFrame) 1f else 0f
                        },
                )
            }

            // Bottom subtle shadow + slim white progress bar
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(24.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color.Transparent, Color(0xAA000000))),
                    ),
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 7.dp)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(ProgressTrack),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(previewProgress.coerceIn(0.05f, 1f))
                        .clip(CircleShape)
                        .background(PrimaryWhite),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedEqualizerBars(isPlaying = isPlaying, color = XPlayThemeValues.tokens.accent)
                Text(
                    text = if (isPlaying) "Preview playing" else "Preview ready",
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
            }

            Text(
                text = video.title,
                color = PrimaryWhite,
                fontSize = 22.sp,
                lineHeight = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                badges.forEach { GlassBadge(text = it) }
            }
        }
    }
}

@Composable
private fun DetailActionRow(
    video: VideoItem,
    onPlay: () -> Unit,
    onExtractMp3: () -> Unit,
    onMoveToVault: () -> Unit,
    modifier: Modifier = Modifier,
    showSecondaryHint: Boolean = false,
) {
    val playInteraction = remember { MutableInteractionSource() }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .height(50.dp)
                .pressScale(playInteraction, pressedScale = 0.96f)
                .clip(CircleShape)
                .background(PrimaryWhite)
                .clickable(
                    interactionSource = playInteraction,
                    indication = null,
                    onClick = onPlay,
                )
                .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.PlayArrow,
                contentDescription = null,
                tint = OnPrimaryBlack,
                modifier = Modifier.size(22.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (video.isResumable) "Resume" else "Play",
                color = OnPrimaryBlack,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
            if (showSecondaryHint) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (video.isResumable) video.formattedTimeLeft else video.formattedDuration,
                    color = OnWhiteMuted,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        GlassCircleButton(
            icon = Icons.Outlined.AudioFile,
            contentDescription = "Extract audio to MP3",
            onClick = onExtractMp3,
            visualSize = 46.dp,
            iconSize = 20.dp,
        )
        GlassCircleButton(
            icon = Icons.Outlined.Lock,
            contentDescription = "Move to Private Vault",
            onClick = onMoveToVault,
            visualSize = 46.dp,
            iconSize = 20.dp,
        )
    }
}

/**
 * EXACTLY ONE consolidated dark glass metadata card (1px rgba(255,255,255,0.12) border)
 * mirroring design_refs/02_swipe_blur_sheet.png with real local technical metadata.
 */
@Composable
private fun ConsolidatedGlassMetadataCard(
    video: VideoItem,
    modifier: Modifier = Modifier,
) {
    val dateFormat = remember { SimpleDateFormat("MMM d, yyyy", Locale.getDefault()) }
    val modifiedDate = remember(video.dateModifiedSec) {
        if (video.dateModifiedSec > 0L) dateFormat.format(Date(video.dateModifiedSec * 1000L)) else "Unknown"
    }
    val lastPlayed = remember(video.lastPlayedAtMs) {
        if (video.lastPlayedAtMs > 0L) dateFormat.format(Date(video.lastPlayedAtMs)) else "Not played yet"
    }
    val resolutionText = if (video.width > 0 && video.height > 0) {
        "${video.width} × ${video.height} (${video.resolutionBadge ?: "SD"})"
    } else {
        "Local video"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceGlass)
            .border(1.dp, BorderGlass, RoundedCornerShape(16.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "${video.displayName}\n${video.relativePath.ifBlank { video.bucketName }} · Modified $modifiedDate",
            color = TextSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "Details",
                    color = TextMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "$resolutionText\n${video.formatBadge} · ${video.formattedSize} · ${video.formattedDuration}",
                    color = PrimaryWhite,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "Folder & History",
                    color = TextMuted,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = "${video.bucketName}\n$lastPlayed",
                    color = PrimaryWhite,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

@Composable
private fun DetailTabsBar(
    selectedTab: DetailSheetTab,
    onSelectTab: (DetailSheetTab) -> Unit,
) {
    val density = LocalDensity.current
    val tabPositions = remember { mutableStateMapOf<DetailSheetTab, Pair<Dp, Dp>>() }
    val active = tabPositions[selectedTab]
    val offsetX by animateDpAsState(
        targetValue = active?.first ?: 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "detailTabOffset",
    )
    val indicatorW by animateDpAsState(
        targetValue = active?.second ?: 44.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "detailTabWidth",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DetailSheetTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    Text(
                        text = tab.label,
                        color = if (isSelected) PrimaryWhite else TextMuted,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        modifier = Modifier
                            .onGloballyPositioned { coords ->
                                tabPositions[tab] =
                                    with(density) { coords.positionInParent().x.toDp() } to
                                    with(density) { coords.size.width.toDp() }
                            }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                onClick = { onSelectTab(tab) },
                            )
                            .padding(top = 6.dp, bottom = 10.dp),
                    )
                }
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = offsetX)
                    .width(indicatorW)
                    .height(2.5.dp)
                    .clip(CircleShape)
                    .background(XPlayThemeValues.tokens.accent),
            )
        }
        HorizontalDivider(color = DividerSubtle)
    }
}

@Composable
private fun DetailAudioSection(
    audioTracks: List<AudioItem>,
    onPlayAudio: (AudioItem, List<AudioItem>) -> Unit,
    onOpenMusicTab: () -> Unit,
) {
    val previewTracks = remember(audioTracks) { audioTracks.take(8) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Local Music (${audioTracks.size})",
                color = PrimaryWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Open Music",
                color = XPlayThemeValues.tokens.accent,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(SurfaceGlassSubtle)
                    .border(1.dp, BorderGlass, CircleShape)
                    .clickable(onClick = onOpenMusicTab)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }

        if (previewTracks.isEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(SurfaceGlassSubtle)
                    .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.MusicNote,
                    contentDescription = null,
                    tint = TextMetadata,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "No local audio files found yet. Extract audio from any video or scan your device.",
                    color = TextMuted,
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp,
                )
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                previewTracks.forEach { track ->
                    val artworkUri = remember(track.albumId) {
                        if (track.albumId > 0L) Uri.parse("content://media/external/audio/albumart/${track.albumId}") else null
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(SurfaceGlassSubtle)
                            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
                            .clickable { onPlayAudio(track, audioTracks) }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xFF1A1A20)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.MusicNote,
                                contentDescription = null,
                                tint = TextMuted,
                                modifier = Modifier.size(18.dp),
                            )
                            if (artworkUri != null) {
                                AsyncImage(
                                    model = artworkUri,
                                    contentDescription = track.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = PrimaryWhite,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${track.artist} · ${track.formattedDuration}",
                                color = TextMuted,
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.PlayArrow,
                            contentDescription = "Play ${track.title}",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailVaultSection(
    vaultCount: Int,
    videoTitle: String,
    onLockCurrentVideo: () -> Unit,
    onOpenVaultTab: () -> Unit,
) {
    val countLabel = if (vaultCount == 1) "1 encrypted file" else "$vaultCount encrypted files"
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceGlassSubtle)
            .border(1.dp, BorderGlass, RoundedCornerShape(16.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232329)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = XPlayThemeValues.tokens.accent,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Private Vault",
                    color = PrimaryWhite,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "AES-256 encrypted · $countLabel",
                    color = TextMuted,
                    fontSize = 12.sp,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(PrimaryWhite)
                    .clickable(onClick = onLockCurrentVideo),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Lock This Video",
                    color = OnPrimaryBlack,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232329))
                    .border(1.dp, BorderGlass, CircleShape)
                    .clickable(onClick = onOpenVaultTab),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "Open Vault",
                    color = PrimaryWhite,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }

        Text(
            text = "Encrypts \"$videoTitle\" into app-private storage hidden from MediaStore.",
            color = TextMetadata,
            fontSize = 11.5.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
