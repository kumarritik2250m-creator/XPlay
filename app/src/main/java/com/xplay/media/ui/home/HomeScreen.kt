package com.xplay.media.ui.home

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewCarousel
import androidx.compose.material.icons.outlined.ViewList
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.xplay.media.data.db.PlaylistEntity
import com.xplay.media.data.db.PlaylistWithItems
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.data.model.VideoFolderSummary
import com.xplay.media.data.model.VideoItem
import com.xplay.media.ui.components.FolderDropdownPill
import com.xplay.media.ui.components.FolderMosaicCard
import com.xplay.media.ui.components.FolderMosaicThumbnail
import com.xplay.media.ui.components.GlassBadge
import com.xplay.media.ui.components.GlassCircleButton
import com.xplay.media.ui.components.VideoCarouselCard
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.OnWhiteMuted
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.SurfaceGlassSubtle
import com.xplay.media.ui.theme.TextMetadata
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues

enum class HomeSubTab(val label: String) {
    RECENT("Recent"),
    FOLDERS("Folders"),
    PLAYLISTS("Playlists"),
}

@Composable
fun HomeScreen(
    scanState: MediaScanState,
    playlists: List<PlaylistWithItems>,
    onRequestPermission: () -> Unit,
    onOpenSettingsForPermission: () -> Unit,
    onRescan: () -> Unit,
    onOpenVideoDetail: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
    onHeroPlayClick: (VideoItem) -> Unit,
    onHeroAudioClick: (VideoItem) -> Unit,
    onHeroPipClick: (VideoItem) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    showVideoName: Boolean = true,
    hideHistory: Boolean = false,
    hasMiniPlayer: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val uiPrefs = remember(context) {
        context.getSharedPreferences("xplay_ui_prefs", android.content.Context.MODE_PRIVATE)
    }
    var selectedTab by remember { mutableStateOf(HomeSubTab.RECENT) }
    var recentLayoutVertical by remember {
        mutableStateOf(uiPrefs.getBoolean("recent_layout_vertical", false))
    }
    var selectedFolderFilterId by remember { mutableStateOf<String?>(null) }
    var openedFolderId by remember { mutableStateOf<String?>(null) }
    var openedPlaylistId by remember { mutableStateOf<Long?>(null) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val selectedFolderLabel = remember(selectedFolderFilterId, scanState.videoFolders) {
        scanState.videoFolders.firstOrNull { it.bucketId == selectedFolderFilterId }?.bucketName
            ?: "All Folders"
    }

    val filteredVideos = remember(scanState.videos, selectedFolderFilterId) {
        if (selectedFolderFilterId == null) {
            scanState.videos
        } else {
            scanState.videos.filter { it.bucketId == selectedFolderFilterId }
        }
    }

    // Back gesture inside drilled folder/playlist returns cleanly to the list
    BackHandler(enabled = !showSearchOverlay && (openedFolderId != null || openedPlaylistId != null)) {
        if (openedFolderId != null) openedFolderId = null
        if (openedPlaylistId != null) openedPlaylistId = null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(XPlayThemeValues.tokens.canvas),
    ) {
        val screenHeight = maxHeight
        val screenWidth = maxWidth
        val heroHeight = (screenHeight * 0.44f).coerceIn(336.dp, 440.dp)
        // ~2.2 visible 16:9 cards horizontally matching 00_home_screen.png
        val carouselCardWidth = ((screenWidth - 44.dp) / 2.18f).coerceIn(156.dp, 212.dp)

        if (!scanState.hasVideoPermission) {
            HomePermissionEmptyView(
                onRequestPermission = onRequestPermission,
                onOpenSettings = onOpenSettingsForPermission,
                onRescan = onRescan,
                isScanning = scanState.isScanning,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (scanState.videos.isEmpty() && !scanState.isScanning) {
            HomeNoVideosView(
                onRescan = onRescan,
                onOpenSearch = { showSearchOverlay = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val heroVideo = scanState.lastWatchedVideo ?: scanState.videos.firstOrNull()

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = if (hasMiniPlayer) 86.dp else 24.dp),
            ) {
                // Hero Section (~44% height) with embedded Top Bar overlay
                if (heroVideo != null) {
                    item(key = "hero") {
                        HomeHeroSection(
                            video = heroVideo,
                            heroHeight = heroHeight,
                            isScanning = scanState.isScanning,
                            hideHistory = hideHistory,
                            onSearchClick = { showSearchOverlay = true },
                            onRescanClick = onRescan,
                            onHeroClick = { onOpenVideoDetail(heroVideo) },
                            onPlayClick = { onHeroPlayClick(heroVideo) },
                            onAudioClick = { onHeroAudioClick(heroVideo) },
                            onPipClick = { onHeroPipClick(heroVideo) },
                        )
                    }
                }

                // Tabs row: Recent | Folders | Playlists + All Folders pill + Horizontal/Vertical toggle
                item(key = "tabs") {
                    HomeTabsAndFilterRow(
                        selectedTab = selectedTab,
                        onSelectTab = { tab ->
                            selectedTab = tab
                            openedFolderId = null
                            openedPlaylistId = null
                        },
                        selectedFolderLabel = selectedFolderLabel,
                        folders = scanState.videoFolders,
                        selectedFolderId = selectedFolderFilterId,
                        onSelectFolder = { folderId ->
                            selectedFolderFilterId = folderId
                            if (selectedTab != HomeSubTab.RECENT) {
                                selectedTab = HomeSubTab.RECENT
                            }
                        },
                        showDropdown = selectedTab == HomeSubTab.RECENT,
                        isVerticalLayout = recentLayoutVertical,
                        onToggleLayout = {
                            val next = !recentLayoutVertical
                            recentLayoutVertical = next
                            uiPrefs.edit().putBoolean("recent_layout_vertical", next).apply()
                        },
                        modifier = Modifier.padding(top = 12.dp, bottom = 14.dp),
                    )
                }

                // Dynamic tab body
                item(key = "tab_content") {
                    AnimatedContent(
                        targetState = selectedTab,
                        transitionSpec = {
                            fadeIn(tween(180, easing = XPlayEaseOutStrong)) togetherWith
                                fadeOut(tween(120, easing = XPlayEaseOutStrong))
                        },
                        label = "homeTabContent",
                    ) { tab ->
                        when (tab) {
                            HomeSubTab.RECENT -> {
                                RecentTabContent(
                                    videos = filteredVideos,
                                    folders = scanState.videoFolders,
                                    carouselCardWidth = carouselCardWidth,
                                    showVideoName = showVideoName,
                                    isVerticalLayout = recentLayoutVertical,
                                    onVideoClick = onOpenVideoDetail,
                                    onQuickMenu = onQuickMenu,
                                    onSeeAllFolders = {
                                        selectedTab = HomeSubTab.FOLDERS
                                        openedFolderId = null
                                    },
                                    onFolderClick = { folder ->
                                        selectedTab = HomeSubTab.FOLDERS
                                        openedFolderId = folder.bucketId
                                    },
                                )
                            }

                            HomeSubTab.FOLDERS -> {
                                FoldersTabContent(
                                    folders = scanState.videoFolders,
                                    allVideos = scanState.videos,
                                    openedFolderId = openedFolderId,
                                    onOpenFolder = { openedFolderId = it },
                                    onCloseFolder = { openedFolderId = null },
                                    onVideoClick = onOpenVideoDetail,
                                    onQuickMenu = onQuickMenu,
                                )
                            }

                            HomeSubTab.PLAYLISTS -> {
                                PlaylistsTabContent(
                                    playlists = playlists,
                                    allVideos = scanState.videos,
                                    openedPlaylistId = openedPlaylistId,
                                    onOpenPlaylist = { openedPlaylistId = it },
                                    onClosePlaylist = { openedPlaylistId = null },
                                    onCreatePlaylistClick = { showCreatePlaylistDialog = true },
                                    onDeletePlaylist = onDeletePlaylist,
                                    onVideoClick = onOpenVideoDetail,
                                    onQuickMenu = onQuickMenu,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Instant Local Search Overlay
        AnimatedVisibility(
            visible = showSearchOverlay,
            enter = fadeIn(tween(180, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(140, easing = XPlayEaseOutStrong)),
        ) {
            LocalSearchOverlay(
                videos = scanState.videos,
                folders = scanState.videoFolders,
                onDismiss = { showSearchOverlay = false },
                onVideoClick = { video ->
                    showSearchOverlay = false
                    onOpenVideoDetail(video)
                },
                onQuickMenu = onQuickMenu,
                onFolderClick = { folder ->
                    showSearchOverlay = false
                    selectedTab = HomeSubTab.FOLDERS
                    openedFolderId = folder.bucketId
                },
            )
        }

        if (showCreatePlaylistDialog) {
            CreatePlaylistDialog(
                onDismiss = { showCreatePlaylistDialog = false },
                onCreate = { name ->
                    showCreatePlaylistDialog = false
                    onCreatePlaylist(name)
                },
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HomeHeroSection(
    video: VideoItem,
    heroHeight: Dp,
    isScanning: Boolean,
    onSearchClick: () -> Unit,
    onRescanClick: () -> Unit,
    onHeroClick: () -> Unit,
    onPlayClick: () -> Unit,
    onAudioClick: () -> Unit,
    onPipClick: () -> Unit,
    hideHistory: Boolean = false,
) {
    val context = LocalContext.current
    val heroInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val infiniteTransition = rememberInfiniteTransition(label = "rescanSpin")
    val spinDegrees by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "spinDegrees",
    )

    val badges = remember(video) {
        buildList {
            video.resolutionBadge?.let { add(it) }
            add(video.formatBadge)
            if (video.hasMultipleAudioTracks) add("Dual Audio")
            if (video.hasSubtitleTracks) add("CC Subtitles")
        }
    }

    val metadataLine = remember(video) {
        val tail = if (video.isResumable) video.formattedTimeLeft else video.formattedDuration
        "${video.bucketName} · ${video.formattedSize} · $tail"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(heroHeight)
            .clickable(
                interactionSource = heroInteraction,
                indication = null,
                onClick = onHeroClick,
            ),
    ) {
        // Full-bleed real local video preview frame
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(Uri.parse(video.contentUri))
                .crossfade(true)
                .build(),
            contentDescription = video.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )

        // Subtle top scrim for wordmark and frosted circles legibility
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(120.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x9909090B), Color.Transparent),
                    ),
                ),
        )

        // Multi-stop bottom gradient scrim fading seamlessly into #09090B
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.32f to Color(0x2809090B),
                        0.60f to Color(0xB809090B),
                        0.84f to Color(0xED09090B),
                        1.0f to XPlayThemeValues.tokens.canvas,
                    ),
                ),
        )

        // Top Bar overlay: XPlay• wordmark + Search & Folder Rescan frosted circles
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 20.dp, vertical = 10.dp)
                .align(Alignment.TopCenter),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            XPlayWordmark()
            Spacer(modifier = Modifier.weight(1f))
            GlassCircleButton(
                icon = Icons.Outlined.Search,
                contentDescription = "Search local media",
                onClick = onSearchClick,
                visualSize = 40.dp,
                iconSize = 19.dp,
            )
            Spacer(modifier = Modifier.width(4.dp))
            GlassCircleButton(
                icon = if (isScanning) Icons.Outlined.Refresh else Icons.Outlined.Folder,
                contentDescription = "Rescan local folders",
                onClick = onRescanClick,
                visualSize = 40.dp,
                iconSize = 19.dp,
                modifier = if (isScanning) {
                    Modifier.graphicsLayer { rotationZ = spinDegrees }
                } else {
                    Modifier
                },
            )
        }

        // Bottom hero metadata & thumb-zone action row
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
        ) {
            Text(
                text = if (!hideHistory && video.isResumable) "Continue watching" else "Recently added",
                color = XPlayThemeValues.tokens.accent,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = video.title,
                color = PrimaryWhite,
                fontSize = 29.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.5).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(9.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                badges.forEach { badge ->
                    GlassBadge(text = badge)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = metadataLine,
                color = TextMetadata,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Wide pure white pill button (Play triangle + stacked Resume over timestamp)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .pressScale(playInteraction, pressedScale = 0.96f)
                        .clip(CircleShape)
                        .background(PrimaryWhite)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = null,
                            onClick = onPlayClick,
                        )
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = OnPrimaryBlack,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(
                            text = if (video.isResumable) "Resume" else "Play",
                            color = OnPrimaryBlack,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp,
                        )
                        Text(
                            text = if (video.isResumable) {
                                video.formattedResumeAt
                            } else {
                                video.formattedDuration
                            },
                            color = OnWhiteMuted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                            lineHeight = 13.sp,
                        )
                    }
                }

                // 2 circular frosted-glass buttons: Headphones (Background Audio) + PiP (Floating Window)
                GlassCircleButton(
                    icon = Icons.Outlined.Headphones,
                    contentDescription = "Play as background audio",
                    onClick = onAudioClick,
                    visualSize = 46.dp,
                    iconSize = 21.dp,
                )
                GlassCircleButton(
                    icon = Icons.Outlined.PictureInPictureAlt,
                    contentDescription = "Play in floating PiP window",
                    onClick = onPipClick,
                    visualSize = 46.dp,
                    iconSize = 21.dp,
                )
            }
        }
    }
}

@Composable
private fun HomeTabsAndFilterRow(
    selectedTab: HomeSubTab,
    onSelectTab: (HomeSubTab) -> Unit,
    selectedFolderLabel: String,
    folders: List<VideoFolderSummary>,
    selectedFolderId: String?,
    onSelectFolder: (String?) -> Unit,
    showDropdown: Boolean,
    isVerticalLayout: Boolean,
    onToggleLayout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val tabPositions = remember { mutableStateMapOf<HomeSubTab, Pair<Dp, Dp>>() }
    val activeMetrics = tabPositions[selectedTab]
    val indicatorOffset by animateDpAsState(
        targetValue = activeMetrics?.first ?: 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tabOffset",
    )
    val indicatorWidth by animateDpAsState(
        targetValue = activeMetrics?.second ?: 44.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "tabWidth",
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeSubTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val interactionSource = remember { MutableInteractionSource() }
                        Text(
                            text = tab.label,
                            color = if (isSelected) PrimaryWhite else TextMuted,
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    val xDp = with(density) { coords.positionInParent().x.toDp() }
                                    val wDp = with(density) { coords.size.width.toDp() }
                                    tabPositions[tab] = xDp to wDp
                                }
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = null,
                                    onClick = { onSelectTab(tab) },
                                )
                                .padding(top = 6.dp, bottom = 10.dp),
                        )
                    }
                }

                // 2.dp accent spring-animated active underline
                if (activeMetrics != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = indicatorOffset)
                            .width(indicatorWidth)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(XPlayThemeValues.tokens.accent),
                    )
                }
            }

            if (showDropdown) {
                Spacer(modifier = Modifier.width(6.dp))
                FolderDropdownPill(
                    selectedLabel = selectedFolderLabel,
                    folders = folders,
                    selectedFolderId = selectedFolderId,
                    onSelectFolder = onSelectFolder,
                )
                Spacer(modifier = Modifier.width(6.dp))
                val toggleInteraction = remember { MutableInteractionSource() }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .pressScale(toggleInteraction, pressedScale = 0.92f)
                        .clip(CircleShape)
                        .background(SurfaceGlassControl)
                        .border(1.dp, BorderGlassControl, CircleShape)
                        .clickable(
                            interactionSource = toggleInteraction,
                            indication = null,
                            onClick = onToggleLayout,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (isVerticalLayout) Icons.Outlined.ViewCarousel else Icons.Outlined.ViewList,
                        contentDescription = if (isVerticalLayout) "Switch to horizontal carousel" else "Switch to vertical list",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }

        HorizontalDivider(color = DividerSubtle, thickness = 1.dp)
    }
}

@Composable
private fun RecentTabContent(
    videos: List<VideoItem>,
    folders: List<VideoFolderSummary>,
    carouselCardWidth: Dp,
    showVideoName: Boolean,
    isVerticalLayout: Boolean,
    onVideoClick: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
    onSeeAllFolders: () -> Unit,
    onFolderClick: (VideoFolderSummary) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        if (videos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 24.dp)
                    .background(SurfaceGlassSubtle, RoundedCornerShape(14.dp))
                    .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
                    .padding(20.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "No videos in this folder.",
                    color = TextMuted,
                    fontSize = 13.sp,
                )
            }
        } else if (isVerticalLayout) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                videos.forEach { video ->
                    RecentVerticalVideoRow(
                        video = video,
                        showTitle = showVideoName,
                        onClick = { onVideoClick(video) },
                        onQuickMenu = { onQuickMenu(video) },
                    )
                }
            }
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(
                    items = videos,
                    key = { it.mediaKey },
                ) { video ->
                    VideoCarouselCard(
                        video = video,
                        cardWidth = carouselCardWidth,
                        insetProgressBar = true,
                        showQuickMenu = true,
                        showTitle = showVideoName,
                        onClick = { onVideoClick(video) },
                        onQuickMenuClick = { onQuickMenu(video) },
                    )
                }
            }
        }

        if (folders.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Folders",
                        color = PrimaryWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "See all",
                        color = TextMuted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onSeeAllFolders)
                            .padding(horizontal = 6.dp, vertical = 4.dp),
                    )
                }

                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = folders,
                        key = { it.bucketId },
                    ) { folder ->
                        FolderMosaicCard(
                            folder = folder,
                            onClick = { onFolderClick(folder) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FoldersTabContent(
    folders: List<VideoFolderSummary>,
    allVideos: List<VideoItem>,
    openedFolderId: String?,
    onOpenFolder: (String) -> Unit,
    onCloseFolder: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
) {
    val activeFolder = folders.firstOrNull { it.bucketId == openedFolderId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (activeFolder != null) {
            val folderVideos = remember(allVideos, activeFolder.bucketId) {
                allVideos.filter { it.bucketId == activeFolder.bucketId }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to folders",
                    onClick = onCloseFolder,
                    visualSize = 38.dp,
                    iconSize = 18.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activeFolder.bucketName,
                        color = PrimaryWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = activeFolder.formattedSummary,
                        color = TextMuted,
                        fontSize = 12.sp,
                    )
                }
            }

            folderVideos.forEach { video ->
                VideoListRow(
                    video = video,
                    onClick = { onVideoClick(video) },
                    onQuickMenu = { onQuickMenu(video) },
                )
            }
        } else if (folders.isEmpty()) {
            EmptyGlassBanner(
                icon = Icons.Outlined.Folder,
                title = "No video folders yet",
                subtitle = "Folders will appear automatically once local videos are found.",
            )
        } else {
            folders.forEach { folder ->
                FolderBrowserRow(
                    folder = folder,
                    onClick = { onOpenFolder(folder.bucketId) },
                )
            }
        }
    }
}

@Composable
private fun FolderBrowserRow(
    folder: VideoFolderSummary,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.98f)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceGlassSubtle)
            .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FolderMosaicThumbnail(
            previewUris = folder.previewUris,
            contentDescription = folder.bucketName,
            size = 60.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.bucketName,
                color = PrimaryWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = folder.formattedSummary,
                color = TextMuted,
                fontSize = 12.5.sp,
            )
        }
    }
}

@Composable
private fun PlaylistsTabContent(
    playlists: List<PlaylistWithItems>,
    allVideos: List<VideoItem>,
    openedPlaylistId: Long?,
    onOpenPlaylist: (Long) -> Unit,
    onClosePlaylist: () -> Unit,
    onCreatePlaylistClick: () -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
) {
    val activePlaylist = playlists.firstOrNull { it.playlist.id == openedPlaylistId }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (activePlaylist != null) {
            val videoByKey = remember(allVideos) { allVideos.associateBy { it.mediaKey } }
            val matchedVideos = remember(activePlaylist, videoByKey) {
                activePlaylist.items.mapNotNull { videoByKey[it.mediaKey] }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                GlassCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to playlists",
                    onClick = onClosePlaylist,
                    visualSize = 38.dp,
                    iconSize = 18.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = activePlaylist.playlist.name,
                        color = PrimaryWhite,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (matchedVideos.size == 1) "1 video" else "${matchedVideos.size} videos",
                        color = TextMuted,
                        fontSize = 12.sp,
                    )
                }
                GlassCircleButton(
                    icon = Icons.Outlined.DeleteOutline,
                    contentDescription = "Delete playlist",
                    onClick = {
                        onDeletePlaylist(activePlaylist.playlist)
                        onClosePlaylist()
                    },
                    visualSize = 38.dp,
                    iconSize = 18.dp,
                )
            }

            if (matchedVideos.isEmpty()) {
                EmptyGlassBanner(
                    icon = Icons.Outlined.PlaylistPlay,
                    title = "Playlist is empty",
                    subtitle = "Tap ••• on any video card to add items here.",
                )
            } else {
                matchedVideos.forEach { video ->
                    VideoListRow(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onQuickMenu = { onQuickMenu(video) },
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Your Playlists",
                    color = PrimaryWhite,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                )
                Button(
                    onClick = onCreatePlaylistClick,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PrimaryWhite,
                        contentColor = OnPrimaryBlack,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                    modifier = Modifier.heightIn(min = 38.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "New",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }

            if (playlists.isEmpty()) {
                EmptyGlassBanner(
                    icon = Icons.Outlined.PlaylistPlay,
                    title = "No playlists yet",
                    subtitle = "Create a real local playlist or add videos via the ••• card menu.",
                )
            } else {
                val videoByKey = remember(allVideos) { allVideos.associateBy { it.mediaKey } }
                playlists.forEach { entry ->
                    val previews = entry.items.mapNotNull { videoByKey[it.mediaKey]?.contentUri }.take(4)
                    val count = entry.items.size
                    val interactionSource = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .pressScale(interactionSource, pressedScale = 0.98f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(SurfaceGlassSubtle)
                            .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = null,
                                onClick = { onOpenPlaylist(entry.playlist.id) },
                            )
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        FolderMosaicThumbnail(
                            previewUris = previews,
                            contentDescription = entry.playlist.name,
                            size = 56.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = entry.playlist.name,
                                color = PrimaryWhite,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = if (count == 1) "1 item" else "$count items",
                                color = TextMuted,
                                fontSize = 12.sp,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoListRow(
    video: VideoItem,
    onClick: () -> Unit,
    onQuickMenu: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceGlassSubtle)
            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(106.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1A1A20)),
        ) {
            AsyncImage(
                model = Uri.parse(video.contentUri),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (video.progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x55FFFFFF)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.progressFraction.coerceAtLeast(0.05f))
                            .height(3.dp)
                            .background(XPlayThemeValues.tokens.accent),
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = video.title,
                color = PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = "${video.formattedSize} · ${video.formattedDuration}",
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }

        GlassCircleButton(
            icon = Icons.Outlined.MoreHoriz,
            contentDescription = "Quick actions",
            onClick = onQuickMenu,
            visualSize = 36.dp,
            iconSize = 18.dp,
            containerColor = Color.Transparent,
            borderColor = Color.Transparent,
            iconTint = TextSecondary,
        )
    }
}

@Composable
private fun RecentVerticalVideoRow(
    video: VideoItem,
    showTitle: Boolean,
    onClick: () -> Unit,
    onQuickMenu: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val metadataText = remember(video) {
        buildList {
            add(video.formattedSize)
            video.resolutionBadge?.let { add(it) }
            add(video.bucketName)
        }.joinToString(" · ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(12.dp))
            .background(SurfaceGlassSubtle)
            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1A1A20)),
        ) {
            AsyncImage(
                model = Uri.parse(video.contentUri),
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Duration badge on thumbnail bottom-right
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = if (video.progressFraction > 0f) 7.dp else 5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xC809090B))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
            ) {
                Text(
                    text = video.formattedDuration,
                    color = PrimaryWhite,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            if (video.progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0x55FFFFFF)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(video.progressFraction.coerceAtLeast(0.05f))
                            .height(3.dp)
                            .background(XPlayThemeValues.tokens.accent),
                    )
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            if (showTitle) {
                Text(
                    text = video.title,
                    color = PrimaryWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 18.sp,
                )
                Spacer(modifier = Modifier.height(4.dp))
            }
            Text(
                text = metadataText,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        GlassCircleButton(
            icon = Icons.Outlined.MoreHoriz,
            contentDescription = "Quick actions for ${video.title}",
            onClick = onQuickMenu,
            visualSize = 34.dp,
            iconSize = 18.dp,
            containerColor = Color.Transparent,
            borderColor = Color.Transparent,
            iconTint = TextSecondary,
        )
    }
}

@Composable
private fun EmptyGlassBanner(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(SurfaceGlass)
            .border(1.dp, BorderGlass, RoundedCornerShape(16.dp))
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(30.dp),
        )
        Text(
            text = title,
            color = PrimaryWhite,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = subtitle,
            color = TextMuted,
            fontSize = 12.5.sp,
        )
    }
}

@Composable
private fun HomePermissionEmptyView(
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
    onRescan: () -> Unit,
    isScanning: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(XPlayThemeValues.tokens.canvas)
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 120.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            XPlayWordmark()
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(SurfaceGlass)
                .border(1.dp, BorderGlass, RoundedCornerShape(18.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Local Media Access",
                color = XPlayThemeValues.tokens.accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Grant access to browse your real videos",
                color = PrimaryWhite,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 27.sp,
            )
            Text(
                text = "XPlay never shows mock or sample files. Allow storage permission to scan local folders directly from MediaStore.",
                color = TextSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Button(
                onClick = onRequestPermission,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryWhite,
                    contentColor = OnPrimaryBlack,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
            ) {
                Text(
                    text = if (isScanning) "Scanning…" else "Allow Access",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                TextButton(onClick = onOpenSettings) {
                    Text("Open Settings", color = TextSecondary, fontSize = 13.sp)
                }
                TextButton(onClick = onRescan) {
                    Text("Retry Scan", color = TextMuted, fontSize = 13.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(1.dp))
    }
}

@Composable
private fun HomeNoVideosView(
    onRescan: () -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(XPlayThemeValues.tokens.canvas)
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 120.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            XPlayWordmark()
            Spacer(modifier = Modifier.weight(1f))
            GlassCircleButton(
                icon = Icons.Outlined.Search,
                contentDescription = "Search",
                onClick = onOpenSearch,
            )
            GlassCircleButton(
                icon = Icons.Outlined.Folder,
                contentDescription = "Rescan",
                onClick = onRescan,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(SurfaceGlass)
                .border(1.dp, BorderGlass, RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.VideoLibrary,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(34.dp),
            )
            Text(
                text = "No local videos found on this device",
                color = PrimaryWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = "Add video files to your phone and tap refresh to scan them into XPlay.",
                color = TextMuted,
                fontSize = 13.sp,
            )
            Button(
                onClick = onRescan,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryWhite,
                    contentColor = OnPrimaryBlack,
                ),
                modifier = Modifier.height(48.dp),
            ) {
                Text(
                    text = "Refresh Scan",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                )
            }
        }

        Spacer(modifier = Modifier.height(1.dp))
    }
}

@Composable
private fun LocalSearchOverlay(
    videos: List<VideoItem>,
    folders: List<VideoFolderSummary>,
    onDismiss: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
    onFolderClick: (VideoFolderSummary) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var query by remember { mutableStateOf("") }

    val matchingVideos = remember(query, videos) {
        val q = query.trim()
        if (q.isEmpty()) videos.take(12)
        else videos.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.displayName.contains(q, ignoreCase = true) ||
                it.bucketName.contains(q, ignoreCase = true)
        }
    }
    val matchingFolders = remember(query, folders) {
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else folders.filter { it.bucketName.contains(q, ignoreCase = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPlayThemeValues.tokens.canvas.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search videos or folders…", color = TextMuted, fontSize = 14.sp) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = null,
                        tint = TextSecondary,
                    )
                },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Clear",
                            tint = TextSecondary,
                            modifier = Modifier.clickable { query = "" },
                        )
                    }
                } else {
                    null
                },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BorderGlassControl,
                    unfocusedBorderColor = BorderGlass,
                    focusedContainerColor = SurfaceGlassControl,
                    unfocusedContainerColor = SurfaceGlassSubtle,
                    focusedTextColor = PrimaryWhite,
                    unfocusedTextColor = PrimaryWhite,
                    cursorColor = XPlayThemeValues.tokens.accent,
                ),
                modifier = Modifier.weight(1f),
            )
            GlassCircleButton(
                icon = Icons.Outlined.Close,
                contentDescription = "Close search",
                onClick = onDismiss,
                visualSize = 42.dp,
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (matchingFolders.isNotEmpty()) {
                item {
                    Text(
                        text = "Folders",
                        color = TextMuted,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                items(matchingFolders, key = { "f_${it.bucketId}" }) { folder ->
                    FolderBrowserRow(
                        folder = folder,
                        onClick = { onFolderClick(folder) },
                    )
                }
            }

            item {
                Text(
                    text = if (query.isBlank()) "Recent Videos" else "Videos (${matchingVideos.size})",
                    color = TextMuted,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            if (matchingVideos.isEmpty()) {
                item {
                    Text(
                        text = "No matching local videos.",
                        color = TextMuted,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            } else {
                items(matchingVideos, key = { it.mediaKey }) { video ->
                    VideoListRow(
                        video = video,
                        onClick = { onVideoClick(video) },
                        onQuickMenu = { onQuickMenu(video) },
                    )
                }
            }
        }
    }
}

@Composable
private fun CreatePlaylistDialog(
    onDismiss: () -> Unit,
    onCreate: (String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceGlassSheet,
        titleContentColor = PrimaryWhite,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = "New Playlist",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
            )
        },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Favorites, Weekend…", color = TextMuted) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryWhite,
                    unfocusedBorderColor = BorderGlassControl,
                    focusedTextColor = PrimaryWhite,
                    unfocusedTextColor = PrimaryWhite,
                    cursorColor = XPlayThemeValues.tokens.accent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name.trim()) },
                enabled = name.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = PrimaryWhite,
                    contentColor = OnPrimaryBlack,
                ),
            ) {
                Text("Create", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}
