@file:OptIn(ExperimentalMaterial3Api::class)

package com.xplay.media.ui.home

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Headphones
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SwapVert
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import com.xplay.media.data.db.PlaylistEntity
import com.xplay.media.data.db.PlaylistWithItems
import com.xplay.media.data.model.MediaScanState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xplay.media.data.model.VideoFolderSummary
import com.xplay.media.data.model.VideoItem
import com.xplay.media.data.model.VideoSortOrder
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.xplay.media.browser.InAppBrowserOverlay
import com.xplay.media.network.RemoteStreamRegistry
import com.xplay.media.network.YtDlpManager
import com.xplay.media.network.YtDlpMediaInfo
import com.xplay.media.ui.components.FastScrollerLabels
import com.xplay.media.ui.components.FolderMosaicThumbnail
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.components.XPlayFastScroller
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.downloader.M3Base
import com.xplay.media.ui.downloader.M3Card
import com.xplay.media.ui.downloader.M3SurfaceHigh
import com.xplay.media.ui.downloader.accentTonalContainer
import com.xplay.media.ui.downloader.accentTonalText
import com.xplay.media.ui.downloader.onAccentColor
import com.xplay.media.ui.theme.MatteHairline
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.MatteTrack
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.OnWhiteMuted
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues
import kotlinx.coroutines.launch

enum class HomeSubTab(val label: String) {
    VIDEO("Video"),
    FOLDER("Folder"),
    PLAYLIST("Playlist"),
}

private val FolderPillSurface = Color(0xFF18181E)
private val HeroBadgeSurface = Color(0xFF232329)

/**
 * Matte OLED Dark Home (Videos) Screen matching design_refs/00_home_screen.png.
 * ZERO glassmorphism, ZERO blur, ZERO glossy white borders.
 * Sorting and month grouping are pre-computed off the main thread in MediaRepository.
 */
@Composable
fun HomeScreen(
    scanState: MediaScanState,
    playlists: List<PlaylistWithItems>,
    sortOrder: VideoSortOrder,
    isGridLayout: Boolean,
    onSelectSortOrder: (VideoSortOrder) -> Unit,
    onToggleGridLayout: () -> Unit,
    onRequestPermission: () -> Unit,
    onOpenSettingsForPermission: () -> Unit,
    onRescan: () -> Unit,
    onOpenVideoDetail: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
    onHeroPlayClick: (VideoItem) -> Unit,
    onHeroExtractMp3Click: (VideoItem) -> Unit,
    onHeroPipClick: (VideoItem) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (PlaylistEntity) -> Unit,
    onHideFolder: (String) -> Unit = {},
    showVideoName: Boolean = true,
    hideHistory: Boolean = false,
    hasMiniPlayer: Boolean = false,
    ytDlpManager: YtDlpManager? = null,
    onOpenDownloads: () -> Unit = {},
    onPlayRemoteStream: (VideoItem) -> Unit = {},
    onOpenDownloadSheet: (YtDlpMediaInfo) -> Unit = {},
    onShowMessage: (String) -> Unit = {},
    onOpenSearch: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val canvas = XPlayThemeValues.tokens.canvas
    var selectedTab by remember { mutableStateOf(HomeSubTab.VIDEO) }
    var openedFolderId by remember { mutableStateOf<String?>(null) }
    var openedPlaylistId by remember { mutableStateOf<Long?>(null) }
    val fallbackSearchState = remember { YtDlpSearchState() }
    var showSortSheet by remember { mutableStateOf(false) }
    var showCreatePlaylistDialog by remember { mutableStateOf(false) }

    val gridRows = remember(scanState.sortedVideos, isGridLayout) {
        if (isGridLayout) scanState.sortedVideos.chunked(2) else emptyList()
    }

    val openedFolder = remember(openedFolderId, scanState.videoFolders) {
        scanState.videoFolders.firstOrNull { it.bucketId == openedFolderId }
    }
    val openedFolderVideos = remember(openedFolderId, scanState.sortedVideos) {
        if (openedFolderId == null) emptyList()
        else scanState.sortedVideos.filter { it.bucketId == openedFolderId }
    }

    val openedPlaylist = remember(openedPlaylistId, playlists) {
        playlists.firstOrNull { it.playlist.id == openedPlaylistId }
    }
    val openedPlaylistVideos = remember(openedPlaylist, scanState.videos) {
        if (openedPlaylist == null) {
            emptyList()
        } else {
            val map = scanState.videos.associateBy { it.mediaKey }
            openedPlaylist.items.mapNotNull { map[it.mediaKey] }
        }
    }

    BackHandler(enabled = !fallbackSearchState.isOpen && (openedFolderId != null || openedPlaylistId != null)) {
        if (openedFolderId != null) openedFolderId = null
        if (openedPlaylistId != null) openedPlaylistId = null
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(canvas),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Bar on #09090B with crisp 1.dp #1C1C22 bottom hairline
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(canvas)
                    .statusBarsPadding()
                    .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                XPlayWordmark()
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        if (onOpenSearch != null) onOpenSearch() else fallbackSearchState.isOpen = true
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = "Search videos",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(23.dp),
                    )
                }
                IconButton(
                    onClick = {
                        selectedTab = HomeSubTab.FOLDER
                        openedFolderId = null
                        openedPlaylistId = null
                    },
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = "Browse folders",
                        tint = PrimaryWhite,
                        modifier = Modifier.size(23.dp),
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = MatteHairline)

            when {
                !scanState.hasVideoPermission -> {
                    HomePermissionEmptyView(
                        onRequestPermission = onRequestPermission,
                        onOpenSettings = onOpenSettingsForPermission,
                        onRescan = onRescan,
                        isScanning = scanState.isScanning,
                        modifier = Modifier.weight(1f),
                    )
                }

                scanState.videos.isEmpty() && !scanState.isScanning -> {
                    HomeNoVideosView(
                        onRescan = onRescan,
                        modifier = Modifier.weight(1f),
                    )
                }

                else -> {
                    val heroVideo = scanState.lastWatchedVideo ?: scanState.sortedVideos.firstOrNull()
                    val listState = rememberLazyListState()
                    val headerOffset = (if (heroVideo != null) 1 else 0) + 1
                    val monthLabelsByIndex = remember(
                        selectedTab,
                        isGridLayout,
                        gridRows,
                        scanState.sortedVideoMonthGroups,
                        scanState.videoFolders,
                        openedFolderId,
                        openedFolderVideos,
                        openedPlaylistId,
                        openedPlaylistVideos,
                        playlists,
                        headerOffset,
                    ) {
                        val labels = HashMap<Int, String>()
                        var idx = headerOffset
                        when (selectedTab) {
                            HomeSubTab.VIDEO -> {
                                if (isGridLayout) {
                                    gridRows.forEach { row ->
                                        val lbl = FastScrollerLabels.formatMonthYear(row.first().dateModifiedSec)
                                            ?: FastScrollerLabels.firstLetter(row.first().title)
                                        if (lbl != null) labels[idx] = lbl
                                        idx++
                                    }
                                } else {
                                    scanState.sortedVideoMonthGroups.forEach { group ->
                                        labels[idx] = group.label
                                        idx++
                                        group.videos.forEach { video ->
                                            val lbl = FastScrollerLabels.formatMonthYear(video.dateModifiedSec)
                                                ?: group.label
                                            labels[idx] = lbl
                                            idx++
                                        }
                                    }
                                }
                            }
                            HomeSubTab.FOLDER -> {
                                if (openedFolderId != null) {
                                    idx++ // drill header
                                    openedFolderVideos.forEach { video ->
                                        FastScrollerLabels.formatMonthYear(video.dateModifiedSec)?.let { labels[idx] = it }
                                        idx++
                                    }
                                } else {
                                    scanState.videoFolders.forEach { folder ->
                                        FastScrollerLabels.firstLetter(folder.bucketName)?.let { labels[idx] = it }
                                        idx++
                                    }
                                }
                            }
                            HomeSubTab.PLAYLIST -> {
                                if (openedPlaylistId != null) {
                                    idx++ // drill header
                                    openedPlaylistVideos.forEach { video ->
                                        FastScrollerLabels.formatMonthYear(video.dateModifiedSec)?.let { labels[idx] = it }
                                        idx++
                                    }
                                } else {
                                    idx++ // create row
                                    playlists.forEach { pl ->
                                        FastScrollerLabels.firstLetter(pl.playlist.name)?.let { labels[idx] = it }
                                        idx++
                                    }
                                }
                            }
                        }
                        labels
                    }
                    XPlayFastScroller(
                        state = listState,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        labelProvider = { firstIdx -> monthLabelsByIndex[firstIdx] },
                    ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = if (hasMiniPlayer) 86.dp else 20.dp),
                    ) {
                        // Matte OLED Featured Hero Card (#141418, 16.dp radius, #1C1C22 border)
                        if (heroVideo != null) {
                            item(key = "home_hero_card", contentType = "hero_card") {
                                MatteHeroCard(
                                    video = heroVideo,
                                    hideHistory = hideHistory,
                                    onCardClick = { onOpenVideoDetail(heroVideo) },
                                    onPlayClick = { onHeroPlayClick(heroVideo) },
                                    onExtractMp3Click = { onHeroExtractMp3Click(heroVideo) },
                                    onPipClick = { onHeroPipClick(heroVideo) },
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                                )
                            }
                        }

                        // PLAYit-style Tab & Control Strip (Video | Folder | Playlist + Sort + List/Grid)
                        item(key = "home_tab_strip", contentType = "tab_strip") {
                            HomeTabControlStrip(
                                selectedTab = selectedTab,
                                isGridLayout = isGridLayout,
                                onSelectTab = { tab ->
                                    selectedTab = tab
                                    openedFolderId = null
                                    openedPlaylistId = null
                                },
                                onSortClick = { showSortSheet = true },
                                onToggleLayout = onToggleGridLayout,
                            )
                        }

                        when (selectedTab) {
                            HomeSubTab.VIDEO -> {
                                if (isGridLayout) {
                                    items(
                                        items = gridRows,
                                        key = { row -> "grid_${row.first().mediaKey}" },
                                        contentType = { "video_grid_row" },
                                    ) { row ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 8.dp),
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            row.forEach { video ->
                                                HomeVideoGridCard(
                                                    video = video,
                                                    showTitle = showVideoName,
                                                    onClick = { onOpenVideoDetail(video) },
                                                    onQuickMenu = { onQuickMenu(video) },
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            if (row.size == 1) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                } else {
                                    scanState.sortedVideoMonthGroups.forEach { group ->
                                        item(
                                            key = "month_${group.monthKey}",
                                            contentType = "month_header",
                                        ) {
                                            Text(
                                                text = group.label,
                                                color = PrimaryWhite,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
                                            )
                                        }
                                        items(
                                            items = group.videos,
                                            key = { it.mediaKey },
                                            contentType = { "video_open_row" },
                                        ) { video ->
                                            OpenMonthVideoRow(
                                                video = video,
                                                showTitle = showVideoName,
                                                onClick = { onOpenVideoDetail(video) },
                                                onQuickMenu = { onQuickMenu(video) },
                                            )
                                        }
                                    }
                                }
                            }

                            HomeSubTab.FOLDER -> {
                                if (openedFolder != null) {
                                    item(key = "folder_back_header", contentType = "drill_header") {
                                        MatteDrillHeader(
                                            title = openedFolder.bucketName,
                                            subtitle = openedFolder.formattedSummary,
                                            onBack = { openedFolderId = null },
                                        )
                                    }
                                    items(
                                        items = openedFolderVideos,
                                        key = { "fv_${it.mediaKey}" },
                                        contentType = { "video_open_row" },
                                    ) { video ->
                                        OpenMonthVideoRow(
                                            video = video,
                                            showTitle = showVideoName,
                                            onClick = { onOpenVideoDetail(video) },
                                            onQuickMenu = { onQuickMenu(video) },
                                        )
                                    }
                                } else if (scanState.videoFolders.isEmpty()) {
                                    item(key = "folders_empty", contentType = "empty") {
                                        MatteEmptyHint("No local video folders found.")
                                    }
                                } else {
                                    items(
                                        items = scanState.videoFolders,
                                        key = { "fld_${it.bucketId}" },
                                        contentType = { "folder_row" },
                                    ) { folder ->
                                        MatteFolderListRow(
                                            folder = folder,
                                            onClick = { openedFolderId = folder.bucketId },
                                            onHideFolder = { onHideFolder(folder.bucketName) },
                                        )
                                    }
                                }
                            }

                            HomeSubTab.PLAYLIST -> {
                                if (openedPlaylist != null) {
                                    item(key = "pl_back_header", contentType = "drill_header") {
                                        MatteDrillHeader(
                                            title = openedPlaylist.playlist.name,
                                            subtitle = "${openedPlaylistVideos.size} ${if (openedPlaylistVideos.size == 1) "video" else "videos"}",
                                            onBack = { openedPlaylistId = null },
                                        )
                                    }
                                    if (openedPlaylistVideos.isEmpty()) {
                                        item(key = "pl_videos_empty", contentType = "empty") {
                                            MatteEmptyHint("No videos in this playlist yet. Use ⋮ on any video to add it.")
                                        }
                                    } else {
                                        items(
                                            items = openedPlaylistVideos,
                                            key = { "pv_${it.mediaKey}" },
                                            contentType = { "video_open_row" },
                                        ) { video ->
                                            OpenMonthVideoRow(
                                                video = video,
                                                showTitle = showVideoName,
                                                onClick = { onOpenVideoDetail(video) },
                                                onQuickMenu = { onQuickMenu(video) },
                                            )
                                        }
                                    }
                                } else {
                                    item(key = "pl_create_row", contentType = "pl_action") {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { showCreatePlaylistDialog = true }
                                                .padding(horizontal = 16.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(44.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(MatteSurface)
                                                    .border(1.dp, MatteHairline, RoundedCornerShape(10.dp)),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Add,
                                                    contentDescription = null,
                                                    tint = XPlayThemeValues.tokens.accent,
                                                    modifier = Modifier.size(22.dp),
                                                )
                                            }
                                            Column {
                                                Text(
                                                    text = "New Playlist",
                                                    color = PrimaryWhite,
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                )
                                                Text(
                                                    text = "Create a local Room video playlist",
                                                    color = TextMuted,
                                                    fontSize = 12.sp,
                                                )
                                            }
                                        }
                                        HorizontalDivider(
                                            thickness = 1.dp,
                                            color = MatteHairline,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                    if (playlists.isEmpty()) {
                                        item(key = "pl_empty", contentType = "empty") {
                                            MatteEmptyHint("No playlists yet. Create one above to organize local videos.")
                                        }
                                    } else {
                                        items(
                                            items = playlists,
                                            key = { "pl_${it.playlist.id}" },
                                            contentType = { "playlist_row" },
                                        ) { item ->
                                            val count = item.items.size
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable { openedPlaylistId = item.playlist.id }
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .background(MatteSurface),
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.PlaylistPlay,
                                                        contentDescription = null,
                                                        tint = PrimaryWhite,
                                                        modifier = Modifier.size(22.dp),
                                                    )
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = item.playlist.name,
                                                        color = PrimaryWhite,
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = if (count == 1) "1 item" else "$count items",
                                                        color = TextMuted,
                                                        fontSize = 12.sp,
                                                    )
                                                }
                                                IconButton(onClick = { onDeletePlaylist(item.playlist) }) {
                                                    Icon(
                                                        imageVector = Icons.Outlined.DeleteOutline,
                                                        contentDescription = "Delete playlist",
                                                        tint = TextMuted,
                                                        modifier = Modifier.size(20.dp),
                                                    )
                                                }
                                            }
                                            HorizontalDivider(
                                                thickness = 1.dp,
                                                color = MatteHairline,
                                                modifier = Modifier.padding(horizontal = 16.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    }
                }
            }
        }

        // Fallback local search overlay when caller does not hoist YtDlpSearchState
        AnimatedVisibility(
            visible = onOpenSearch == null && fallbackSearchState.isOpen,
            enter = fadeIn(tween(160, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(120, easing = XPlayEaseOutStrong)),
        ) {
            HomeSearchOverlay(
                state = fallbackSearchState,
                videos = scanState.sortedVideos,
                ytDlpManager = ytDlpManager,
                onDismiss = { fallbackSearchState.isOpen = false },
                onVideoClick = { video ->
                    fallbackSearchState.isOpen = false
                    onOpenVideoDetail(video)
                },
                onQuickMenu = onQuickMenu,
                onOpenDownloads = {
                    fallbackSearchState.isOpen = false
                    onOpenDownloads()
                },
                onPlayRemoteStream = { remoteVideo ->
                    onPlayRemoteStream(remoteVideo)
                },
                onOpenDownloadSheet = { info ->
                    onOpenDownloadSheet(info)
                },
                onShowMessage = onShowMessage,
            )
        }
    }

    if (showSortSheet) {
        VideoSortSheet(
            selected = sortOrder,
            onSelect = { order ->
                onSelectSortOrder(order)
                showSortSheet = false
            },
            onDismiss = { showSortSheet = false },
        )
    }

    if (showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onCreate = { name ->
                onCreatePlaylist(name)
                showCreatePlaylistDialog = false
            },
            onDismiss = { showCreatePlaylistDialog = false },
        )
    }
}

@Composable
private fun MatteHeroCard(
    video: VideoItem,
    hideHistory: Boolean,
    onCardClick: () -> Unit,
    onPlayClick: () -> Unit,
    onExtractMp3Click: () -> Unit,
    onPipClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    val cardInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }

    val imageRequest = remember(video.contentUri) {
        ImageRequest.Builder(context)
            .data(Uri.parse(video.contentUri))
            .size(640, 360)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    val badges = remember(video.resolutionBadge, video.formatBadge) {
        buildList {
            video.resolutionBadge?.let { add(it) }
            add(video.formatBadge)
        }
    }
    val metaLine = remember(video.bucketName, video.formattedSize, video.formattedDuration) {
        "${video.bucketName} · ${video.formattedSize} · ${video.formattedDuration}"
    }
    val isResume = !hideHistory && video.isResumable

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MatteSurface)
            .border(1.dp, MatteHairline, RoundedCornerShape(16.dp))
            .pressScale(cardInteraction, pressedScale = 0.99f)
            .clickable(
                interactionSource = cardInteraction,
                indication = null,
                onClick = onCardClick,
            ),
    ) {
        // Upper 16:9 widescreen thumbnail with centered play overlay & bottom-right duration pill
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                .background(Color(0xFF1A1A20)),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Subtle centered translucent play icon overlay
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.42f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Preview video",
                    tint = PrimaryWhite.copy(alpha = 0.92f),
                    modifier = Modifier.size(28.dp),
                )
            }
            // Bottom-right duration pill
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 10.dp, bottom = if (video.progressFraction > 0f) 11.dp else 10.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(horizontal = 7.dp, vertical = 3.dp),
            ) {
                Text(
                    text = video.formattedDuration,
                    color = PrimaryWhite,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
            if (video.progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(Color(0xFF2A2A32)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(video.progressFraction.coerceIn(0.03f, 1f))
                            .background(accent),
                    )
                }
            }
        }

        // Lower solid flat matte #141418 section
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Text(
                text = video.title,
                color = PrimaryWhite,
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(accent),
                )
                Text(
                    text = if (isResume) "Continue watching" else "Recently added",
                    color = accent,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
                badges.forEach { badge ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(HeroBadgeSurface)
                            .padding(horizontal = 7.dp, vertical = 2.5.dp),
                    ) {
                        Text(
                            text = badge,
                            color = PrimaryWhite.copy(alpha = 0.9f),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
                Text(
                    text = metaLine,
                    color = TextMuted,
                    fontSize = 11.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Solid pure white "Play · <duration>" pill on left
                val actionLabel = if (isResume) {
                    "Resume · ${video.formattedResumeAt}"
                } else {
                    "Play · ${video.formattedDuration}"
                }
                Row(
                    modifier = Modifier
                        .height(44.dp)
                        .pressScale(playInteraction, pressedScale = 0.97f)
                        .clip(CircleShape)
                        .background(PrimaryWhite)
                        .clickable(
                            interactionSource = playInteraction,
                            indication = null,
                            onClick = onPlayClick,
                        )
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = OnPrimaryBlack,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = actionLabel,
                        color = OnPrimaryBlack,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                // Matte circular #232329 button: Headphones (Background Audio / Extract MP3)
                MatteCircleActionButton(
                    icon = Icons.Outlined.Headphones,
                    contentDescription = "Extract audio MP3",
                    onClick = onExtractMp3Click,
                )

                // Matte circular #232329 button: Picture-in-Picture
                MatteCircleActionButton(
                    icon = Icons.Outlined.PictureInPictureAlt,
                    contentDescription = "Play in Picture-in-Picture",
                    onClick = onPipClick,
                )
            }
        }
    }
}

@Composable
private fun MatteCircleActionButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(48.dp)
            .pressScale(interaction, pressedScale = 0.93f)
            .clip(CircleShape)
            .background(HeroBadgeSurface)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = PrimaryWhite,
            modifier = Modifier.size(21.dp),
        )
    }
}

@Composable
private fun HomeTabControlStrip(
    selectedTab: HomeSubTab,
    isGridLayout: Boolean,
    onSelectTab: (HomeSubTab) -> Unit,
    onSortClick: () -> Unit,
    onToggleLayout: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val density = LocalDensity.current
    val tabPositions = remember { mutableStateMapOf<HomeSubTab, Pair<Dp, Dp>>() }
    val activeMetrics = tabPositions[selectedTab]
    val indicatorOffset by animateDpAsState(
        targetValue = activeMetrics?.first ?: 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "homeTabOffset",
    )
    val indicatorWidth by animateDpAsState(
        targetValue = activeMetrics?.second ?: 42.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "homeTabWidth",
    )

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    HomeSubTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val interaction = remember { MutableInteractionSource() }
                        Text(
                            text = tab.label,
                            color = if (isSelected) accent else TextSecondary,
                            fontSize = 15.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .onGloballyPositioned { coords ->
                                    val xDp = with(density) { coords.positionInParent().x.toDp() }
                                    val wDp = with(density) { coords.size.width.toDp() }
                                    tabPositions[tab] = xDp to wDp
                                }
                                .clickable(
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { onSelectTab(tab) },
                                )
                                .padding(top = 12.dp, bottom = 12.dp),
                        )
                    }
                }
                if (activeMetrics != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .offset(x = indicatorOffset)
                            .width(indicatorWidth)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(accent),
                    )
                }
            }

            IconButton(onClick = onSortClick) {
                Icon(
                    imageVector = Icons.Outlined.SwapVert,
                    contentDescription = "Sort videos",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(22.dp),
                )
            }
            IconButton(onClick = onToggleLayout) {
                Icon(
                    imageVector = if (isGridLayout) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView,
                    contentDescription = if (isGridLayout) "Switch to list view" else "Switch to grid view",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(21.dp),
                )
            }
        }
        HorizontalDivider(thickness = 1.dp, color = MatteHairline)
    }
}

@Composable
private fun OpenMonthVideoRow(
    video: VideoItem,
    showTitle: Boolean,
    onClick: () -> Unit,
    onQuickMenu: () -> Unit,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    val interaction = remember { MutableInteractionSource() }

    val imageRequest = remember(video.contentUri) {
        ImageRequest.Builder(context)
            .data(Uri.parse(video.contentUri))
            .size(256, 144)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }
    val metaText = remember(video.resolutionBadge, video.formattedSize) {
        listOfNotNull(video.resolutionBadge, video.formattedSize).joinToString(" | ")
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.99f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Large rounded 16:9 thumbnail (~44% width)
        Box(
            modifier = Modifier
                .weight(0.44f)
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MatteSurface),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            // Bottom-right duration pill with tiny play triangle
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 6.dp, bottom = if (video.progressFraction > 0f) 7.dp else 6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xC809090B))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    tint = PrimaryWhite,
                    modifier = Modifier.size(11.dp),
                )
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
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color(0x66FFFFFF)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(video.progressFraction.coerceIn(0.04f, 1f))
                            .background(accent),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        // Right metadata stack directly on #09090B
        Column(
            modifier = Modifier.weight(0.56f),
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (showTitle) {
                Text(
                    text = video.displayName,
                    color = PrimaryWhite,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = metaText,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .clip(RoundedCornerShape(6.dp))
                        .background(FolderPillSurface)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Folder,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = video.bucketName,
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(
                    onClick = onQuickMenu,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "Actions for ${video.title}",
                        tint = TextSecondary,
                        modifier = Modifier.size(19.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeVideoGridCard(
    video: VideoItem,
    showTitle: Boolean,
    onClick: () -> Unit,
    onQuickMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val accent = XPlayThemeValues.tokens.accent
    val interaction = remember { MutableInteractionSource() }
    val imageRequest = remember(video.contentUri) {
        ImageRequest.Builder(context)
            .data(Uri.parse(video.contentUri))
            .size(256, 144)
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .crossfade(false)
            .build()
    }

    Column(
        modifier = modifier
            .pressScale(interaction, pressedScale = 0.98f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .background(MatteSurface),
        ) {
            AsyncImage(
                model = imageRequest,
                contentDescription = video.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 5.dp, bottom = if (video.progressFraction > 0f) 7.dp else 5.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xC809090B))
                    .padding(horizontal = 5.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = PrimaryWhite, modifier = Modifier.size(10.dp))
                Text(video.formattedDuration, color = PrimaryWhite, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            }
            if (video.progressFraction > 0f) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(2.5.dp)
                        .background(Color(0x66FFFFFF)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(video.progressFraction.coerceIn(0.04f, 1f))
                            .background(accent),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                if (showTitle) {
                    Text(
                        text = video.displayName,
                        color = PrimaryWhite,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = listOfNotNull(video.resolutionBadge, video.formattedSize).joinToString(" | "),
                    color = TextMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                )
            }
            IconButton(
                onClick = onQuickMenu,
                modifier = Modifier.size(30.dp),
            ) {
                Icon(Icons.Outlined.MoreVert, "Actions", tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun MatteFolderListRow(
    folder: VideoFolderSummary,
    onClick: () -> Unit,
    onHideFolder: () -> Unit = {},
) {
    var menuExpanded by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        FolderMosaicThumbnail(
            previewUris = folder.previewUris,
            contentDescription = folder.bucketName,
            size = 56.dp,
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
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = folder.formattedSummary,
                color = TextMuted,
                fontSize = 12.5.sp,
                maxLines = 1,
            )
        }
        Box {
            IconButton(onClick = { menuExpanded = true }) {
                Icon(
                    imageVector = Icons.Outlined.MoreVert,
                    contentDescription = "Folder actions for ${folder.bucketName}",
                    tint = TextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }
            DropdownMenu(
                expanded = menuExpanded,
                onDismissRequest = { menuExpanded = false },
                modifier = Modifier.background(Color(0xFF1A1A22)),
            ) {
                DropdownMenuItem(
                    text = {
                        Text(
                            text = "Hide folder",
                            color = PrimaryWhite,
                            fontSize = 13.5.sp,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.VisibilityOff,
                            contentDescription = "Hide folder",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    onClick = {
                        menuExpanded = false
                        onHideFolder()
                    },
                )
            }
        }
    }
    HorizontalDivider(
        thickness = 1.dp,
        color = MatteHairline,
        modifier = Modifier.padding(horizontal = 16.dp),
    )
}

@Composable
private fun MatteDrillHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back", tint = PrimaryWhite)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = TextMuted, fontSize = 12.sp)
        }
    }
    HorizontalDivider(thickness = 1.dp, color = MatteHairline)
}

@Composable
private fun MatteEmptyHint(text: String) {
    Text(
        text = text,
        color = TextMuted,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
    )
}

@Composable
private fun VideoSortSheet(
    selected: VideoSortOrder,
    onSelect: (VideoSortOrder) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF16161B),
        contentColor = PrimaryWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Sort videos by",
                color = PrimaryWhite,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            VideoSortOrder.entries.forEach { order ->
                val isSelected = order == selected
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) MatteTrack else Color.Transparent)
                        .clickable { onSelect(order) }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = order.label,
                        color = if (isSelected) accent else PrimaryWhite,
                        fontSize = 14.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        modifier = Modifier.weight(1f),
                    )
                    if (isSelected) {
                        Icon(Icons.Rounded.Check, null, tint = accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }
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
    val accent = XPlayThemeValues.tokens.accent
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MatteSurface)
                .border(1.dp, MatteHairline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.VideoLibrary, null, tint = accent, modifier = Modifier.size(28.dp))
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text("Allow Local Video Access", color = PrimaryWhite, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Grant storage permission to scan real video files directly from your device MediaStore.",
            color = TextMuted,
            fontSize = 13.5.sp,
            lineHeight = 20.sp,
        )
        Spacer(modifier = Modifier.height(20.dp))
        Button(
            onClick = onRequestPermission,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryWhite, contentColor = OnPrimaryBlack),
            modifier = Modifier.height(48.dp),
        ) {
            Text("Allow Access", fontWeight = FontWeight.Bold)
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = onOpenSettings) {
                Text("Open Settings", color = TextSecondary)
            }
            TextButton(onClick = onRescan, enabled = !isScanning) {
                Text("Rescan", color = TextSecondary)
            }
        }
    }
}

@Composable
private fun HomeNoVideosView(
    onRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(Icons.Outlined.VideoLibrary, null, tint = TextMuted, modifier = Modifier.size(44.dp))
        Spacer(modifier = Modifier.height(12.dp))
        Text("No local videos found on this device", color = PrimaryWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
        Spacer(modifier = Modifier.height(12.dp))
        Button(
            onClick = onRescan,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = PrimaryWhite, contentColor = OnPrimaryBlack),
            modifier = Modifier.height(46.dp),
        ) {
            Icon(Icons.Outlined.Refresh, null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Refresh Scan", fontWeight = FontWeight.Bold)
        }
    }
}

class YtDlpSearchState {
    var isOpen by mutableStateOf(false)
    var query by mutableStateOf("")
    var fetchedInfo by mutableStateOf<YtDlpMediaInfo?>(null)
    var isFetching by mutableStateOf(false)
    var errorMessage by mutableStateOf<String?>(null)
    var lastFetchedUrl by mutableStateOf<String?>(null)
    var isResolvingStream by mutableStateOf(false)
    var pendingAutoFetchUrl by mutableStateOf<String?>(null)

    fun resetQuery() {
        query = ""
        fetchedInfo = null
        isFetching = false
        errorMessage = null
        lastFetchedUrl = null
        isResolvingStream = false
        pendingAutoFetchUrl = null
    }
}

@Composable
internal fun HomeSearchOverlay(
    state: YtDlpSearchState,
    videos: List<VideoItem>,
    ytDlpManager: YtDlpManager?,
    onDismiss: () -> Unit,
    onVideoClick: (VideoItem) -> Unit,
    onQuickMenu: (VideoItem) -> Unit,
    onOpenDownloads: () -> Unit,
    onPlayRemoteStream: (VideoItem) -> Unit,
    onOpenDownloadSheet: (YtDlpMediaInfo) -> Unit,
    onShowMessage: (String) -> Unit,
    isInPipMode: Boolean = false,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val accent = XPlayThemeValues.tokens.accent
    val accentContainer = remember(accent) { accentTonalContainer(accent, M3Base) }
    val accentText = remember(accent) { accentTonalText(accent) }
    val onAccent = remember(accent) { onAccentColor(accent) }
    val appFont = XPlayThemeValues.tokens.appFontFamily

    val prefs = remember(context) {
        context.getSharedPreferences("xplay_ui_prefs", Context.MODE_PRIVATE)
    }
    var recentSearches by remember {
        mutableStateOf(
            prefs.getString("ytdlp_recent_searches", "")
                .orEmpty()
                .lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toList(),
        )
    }
    fun saveRecentSearch(term: String) {
        val clean = term.trim()
        if (clean.isEmpty() || YtDlpManager.isLikelyUrl(clean)) return
        val updated = (listOf(clean) + recentSearches.filterNot { it.equals(clean, ignoreCase = true) }).take(6)
        recentSearches = updated
        prefs.edit().putString("ytdlp_recent_searches", updated.joinToString("\n")).apply()
    }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var activeBrowserUrl by remember { mutableStateOf<String?>(null) }
    var bypassHybridVideoIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var pendingFallbackLoad by remember { mutableStateOf<Pair<String, Long>?>(null) }
    var fallbackSeq by remember { mutableStateOf(0L) }
    var hybridResolveJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val nativeIsActive by com.xplay.media.hybrid.NativePlayerBridge.isActive.collectAsStateWithLifecycle()
    val nativeIsResolving by com.xplay.media.hybrid.NativePlayerBridge.isResolving.collectAsStateWithLifecycle()
    val nativeIsMinimized by com.xplay.media.hybrid.NativePlayerBridge.isMinimized.collectAsStateWithLifecycle()
    val nativeIsAudioOnly by com.xplay.media.hybrid.NativePlayerBridge.isAudioOnly.collectAsStateWithLifecycle()
    val nativeIsFullscreen by com.xplay.media.hybrid.NativePlayerBridge.isFullscreen.collectAsStateWithLifecycle()
    val nativeActiveStream by com.xplay.media.hybrid.NativePlayerBridge.activeStream.collectAsStateWithLifecycle()
    val nativeFallbackEvent by com.xplay.media.hybrid.NativePlayerBridge.fallbackEvent.collectAsStateWithLifecycle()

    // Silent automatic fallback: quietly unhide WebView's own <video> player with zero popup or interruption
    LaunchedEffect(nativeFallbackEvent?.id) {
        val evt = nativeFallbackEvent ?: return@LaunchedEffect
        com.xplay.media.hybrid.NativePlayerBridge.consumeFallbackEvent()
        if (evt.videoId.isNotBlank()) {
            bypassHybridVideoIds = bypassHybridVideoIds + evt.videoId
        }
        // No Toast, no dialog — docked CSS turns off automatically and WebView <video> resumes in place
    }

    val openBrowserUrl = activeBrowserUrl
    val isBrowserYouTube = openBrowserUrl != null && com.xplay.media.browser.isYouTubeUrl(openBrowserUrl)
    if (openBrowserUrl != null || (nativeIsActive && !nativeIsMinimized && !nativeIsAudioOnly)) {
        val screenConfig = androidx.compose.ui.platform.LocalConfiguration.current
        val dockedTopHeightDp = (screenConfig.screenWidthDp * 9f / 16f)
            .coerceAtMost(screenConfig.screenHeightDp * 0.56f)
            .dp

        val showDockedPlayer = isBrowserYouTube &&
            !nativeIsMinimized &&
            !nativeIsAudioOnly &&
            (nativeIsResolving || nativeIsActive)
        val showMiniBar = isBrowserYouTube &&
            (nativeIsMinimized || nativeIsAudioOnly) &&
            nativeActiveStream != null &&
            !nativeIsFullscreen &&
            !isInPipMode

        if (openBrowserUrl != null) {
            InAppBrowserOverlay(
                initialUrl = openBrowserUrl,
                isInPipMode = isInPipMode && !(isBrowserYouTube && nativeIsActive),
                onDismiss = {
                    hybridResolveJob?.cancel()
                    pendingFallbackLoad = null
                    bypassHybridVideoIds = emptySet()
                    com.xplay.media.hybrid.NativePlayerBridge.setResolving(null, false)
                    activeBrowserUrl = null
                },
                onDownloadUrl = { grabbedUrl ->
                    hybridResolveJob?.cancel()
                    pendingFallbackLoad = null
                    bypassHybridVideoIds = emptySet()
                    activeBrowserUrl = null
                    state.query = grabbedUrl
                    state.pendingAutoFetchUrl = grabbedUrl
                },
                onInterceptYouTubeVideo = if (isBrowserYouTube) {
                    { interceptedUrl, videoId ->
                        if (nativeIsActive && nativeActiveStream?.videoId == videoId) {
                            com.xplay.media.hybrid.NativePlayerBridge.expandFromMiniplayer()
                        } else {
                            hybridResolveJob?.cancel()
                            com.xplay.media.hybrid.NativePlayerBridge.setResolving(
                                url = interceptedUrl,
                                resolving = true,
                                videoId = videoId,
                            )
                            val hints = com.xplay.media.config.RemoteConfigManager.activeConfig.browser.hybridClientHints
                            hybridResolveJob = scope.launch {
                                val result = com.xplay.media.hybrid.YouTubeStreamResolver.resolve(
                                    url = interceptedUrl,
                                    clientHints = hints,
                                )
                                result.onSuccess { resolved ->
                                    com.xplay.media.hybrid.NativePlayerBridge.startStream(context, resolved)
                                }.onFailure {
                                    // Silent fallback: mark videoId bypassed so WebView's own <video> plays in place
                                    com.xplay.media.hybrid.NativePlayerBridge.setResolving(null, false)
                                    com.xplay.media.hybrid.NativePlayerBridge.stopAndRelease()
                                    bypassHybridVideoIds = bypassHybridVideoIds + videoId
                                }
                            }
                        }
                    }
                } else {
                    null
                },
                onLeftYouTubeWatch = {
                    if (isInPipMode || com.xplay.media.hybrid.NativePlayerBridge.isInPipMode.value) {
                        return@InAppBrowserOverlay
                    }
                    if (nativeIsActive && !nativeIsMinimized && !nativeIsAudioOnly && !nativeIsFullscreen) {
                        com.xplay.media.hybrid.NativePlayerBridge.minimizeToMiniplayer()
                    } else if (nativeIsResolving) {
                        hybridResolveJob?.cancel()
                        com.xplay.media.hybrid.NativePlayerBridge.setResolving(null, false)
                    }
                },
                bypassHybridVideoIds = bypassHybridVideoIds,
                pendingFallbackLoad = if (isBrowserYouTube) pendingFallbackLoad else null,
                isDockedPlayerVisible = showDockedPlayer || (isBrowserYouTube && isInPipMode && nativeIsActive),
                isNativeFullscreen = (isBrowserYouTube && nativeIsFullscreen) || (isBrowserYouTube && isInPipMode && nativeIsActive),
                isWatchDockedCssActive = showDockedPlayer,
                dockedTopHeightDp = dockedTopHeightDp,
                showBottomMiniBar = showMiniBar,
                dockedTopContent = if (isBrowserYouTube) {
                    { slotModifier ->
                        com.xplay.media.hybrid.NativeYouTubePlayerScreen(
                            isInPipMode = isInPipMode && nativeIsActive,
                            isFullscreen = nativeIsFullscreen,
                            onMinimize = {
                                if (nativeIsResolving) {
                                    hybridResolveJob?.cancel()
                                    com.xplay.media.hybrid.NativePlayerBridge.setResolving(null, false)
                                } else {
                                    com.xplay.media.hybrid.NativePlayerBridge.minimizeToMiniplayer()
                                }
                            },
                            onToggleFullscreen = {
                                com.xplay.media.hybrid.NativePlayerBridge.toggleFullscreen()
                            },
                            onEnterAudioOnly = {
                                com.xplay.media.hybrid.NativePlayerBridge.enterAudioOnlyMode(context)
                            },
                            onDownloadUrl = { dlUrl ->
                                com.xplay.media.hybrid.NativePlayerBridge.stopAndRelease()
                                pendingFallbackLoad = null
                                bypassHybridVideoIds = emptySet()
                                activeBrowserUrl = null
                                state.query = dlUrl
                                state.pendingAutoFetchUrl = dlUrl
                            },
                            modifier = slotModifier,
                        )
                    }
                } else {
                    null
                },
                bottomOverlayContent = if (isBrowserYouTube) {
                    {
                        com.xplay.media.hybrid.NativeMiniPlayerBar(
                            onExpand = {
                                val streamUrl = nativeActiveStream?.originalUrl
                                com.xplay.media.hybrid.NativePlayerBridge.expandFromMiniplayer()
                                if (!streamUrl.isNullOrBlank()) {
                                    fallbackSeq++
                                    pendingFallbackLoad = streamUrl to fallbackSeq
                                }
                            },
                            onClose = {
                                hybridResolveJob?.cancel()
                                pendingFallbackLoad = null
                                com.xplay.media.hybrid.NativePlayerBridge.stopAndRelease()
                            },
                        )
                    }
                } else {
                    null
                },
            )
        } else if (nativeIsActive && !nativeIsMinimized && !nativeIsAudioOnly) {
            // Standalone fallback if browser was dismissed while native player remained active (e.g. from PiP)
            com.xplay.media.hybrid.NativeYouTubePlayerScreen(
                isInPipMode = isInPipMode,
                isFullscreen = nativeIsFullscreen,
                onMinimize = { com.xplay.media.hybrid.NativePlayerBridge.minimizeToMiniplayer() },
                onToggleFullscreen = { com.xplay.media.hybrid.NativePlayerBridge.toggleFullscreen() },
                onEnterAudioOnly = { com.xplay.media.hybrid.NativePlayerBridge.enterAudioOnlyMode(context) },
                onDownloadUrl = { dlUrl ->
                    com.xplay.media.hybrid.NativePlayerBridge.stopAndRelease()
                    pendingFallbackLoad = null
                    bypassHybridVideoIds = emptySet()
                    state.query = dlUrl
                    state.pendingAutoFetchUrl = dlUrl
                },
                modifier = Modifier.fillMaxSize(),
            )
        }
        return
    }

    fun triggerFetchUrl(rawInput: String) {
        val extracted = YtDlpManager.extractSupportedUrl(rawInput)
        if (extracted == null) {
            saveRecentSearch(rawInput)
            return
        }
        val mgr = ytDlpManager
        if (mgr == null) {
            state.errorMessage = "Downloader engine is unavailable."
            return
        }
        state.isFetching = true
        state.errorMessage = null
        state.lastFetchedUrl = extracted
        scope.launch {
            val res = mgr.fetchMediaInfo(extracted)
            state.isFetching = false
            res.onSuccess { info ->
                state.fetchedInfo = info
                state.errorMessage = null
            }.onFailure { err ->
                state.fetchedInfo = null
                state.errorMessage = err.localizedMessage ?: "Could not fetch media details for this link."
            }
        }
    }

    fun pasteFromClipboard() {
        val clip = clipboard.getText()?.text?.trim().orEmpty()
        if (clip.isEmpty()) {
            onShowMessage("Clipboard is empty")
            return
        }
        state.query = clip
        if (YtDlpManager.isLikelyUrl(clip)) {
            triggerFetchUrl(clip)
        }
    }

    // Automatically clear stale preview if user clears or changes away from the fetched URL.
    // Preserves fetchedInfo when re-entering composition after closing FullScreenVideoPlayer.
    LaunchedEffect(state.query) {
        val currentUrl = YtDlpManager.extractSupportedUrl(state.query)
        if (currentUrl == null) {
            state.fetchedInfo = null
            state.errorMessage = null
            state.isFetching = false
            state.lastFetchedUrl = null
        } else if (currentUrl != state.lastFetchedUrl) {
            state.fetchedInfo = null
            state.errorMessage = null
        }
    }

    // Auto-fetch URLs delivered from Android Share Sheet (ACTION_SEND).
    LaunchedEffect(state.pendingAutoFetchUrl) {
        val pending = state.pendingAutoFetchUrl ?: return@LaunchedEffect
        state.pendingAutoFetchUrl = null
        triggerFetchUrl(pending)
    }

    val isUrlInput = remember(state.query) { YtDlpManager.isLikelyUrl(state.query) }
    val localMatches = remember(state.query, videos, isUrlInput) {
        val q = state.query.trim()
        if (q.isEmpty() || isUrlInput) {
            emptyList()
        } else {
            videos.filter {
                it.title.contains(q, ignoreCase = true) ||
                    it.displayName.contains(q, ignoreCase = true) ||
                    it.bucketName.contains(q, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(M3Base)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding(),
    ) {
        // Pure Material 3 borderless pill search bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 14.dp, top = 12.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Close search",
                    tint = PrimaryWhite,
                    modifier = Modifier.size(24.dp),
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .clip(CircleShape)
                    .background(M3SurfaceHigh)
                    .padding(start = 16.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (state.query.isEmpty()) {
                        Text(
                            text = "Search or insert URL",
                            color = TextMuted,
                            fontSize = 15.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            fontFamily = appFont,
                        )
                    }
                    BasicTextField(
                        value = state.query,
                        onValueChange = { newText ->
                            state.query = newText
                            // If a URL was pasted directly into the input field, fetch automatically.
                            if (newText.length > 12 && YtDlpManager.isLikelyUrl(newText) && newText != state.lastFetchedUrl) {
                                triggerFetchUrl(newText)
                            }
                        },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = PrimaryWhite,
                            fontSize = 15.5.sp,
                            fontFamily = appFont,
                        ),
                        cursorBrush = SolidColor(accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(
                            onSearch = {
                                if (YtDlpManager.isLikelyUrl(state.query)) {
                                    triggerFetchUrl(state.query)
                                } else {
                                    saveRecentSearch(state.query)
                                }
                            },
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.query.isNotEmpty()) {
                    IconButton(
                        onClick = { state.resetQuery() },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = TextSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Box {
                    IconButton(
                        onClick = { showOverflowMenu = true },
                        modifier = Modifier.size(36.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MoreVert,
                            contentDescription = "More search actions",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                    DropdownMenu(
                        expanded = showOverflowMenu,
                        onDismissRequest = { showOverflowMenu = false },
                        containerColor = M3SurfaceHigh,
                    ) {
                        DropdownMenuItem(
                            text = { Text("Paste URL", color = PrimaryWhite) },
                            leadingIcon = { Icon(Icons.Rounded.Link, "Paste URL", tint = accent) },
                            onClick = {
                                showOverflowMenu = false
                                pasteFromClipboard()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Downloads", color = PrimaryWhite) },
                            leadingIcon = { Icon(Icons.Rounded.Download, "Downloads", tint = TextSecondary) },
                            onClick = {
                                showOverflowMenu = false
                                onOpenDownloads()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Update yt-dlp", color = PrimaryWhite) },
                            leadingIcon = { Icon(Icons.Outlined.Refresh, "Update yt-dlp", tint = TextSecondary) },
                            onClick = {
                                showOverflowMenu = false
                                val mgr = ytDlpManager
                                if (mgr == null) {
                                    onShowMessage("Downloader engine unavailable")
                                } else {
                                    onShowMessage("Checking for yt-dlp updates…")
                                    scope.launch {
                                        mgr.updateYtDlp()
                                            .onSuccess { msg -> onShowMessage(msg) }
                                            .onFailure { err ->
                                                onShowMessage(err.localizedMessage ?: "yt-dlp update failed.")
                                            }
                                    }
                                }
                            },
                        )
                    }
                }
            }
        }

        val showUrlPreviewSection = state.fetchedInfo != null || state.isFetching || state.errorMessage != null
        val searchListState = rememberLazyListState()

        XPlayFastScroller(
            state = searchListState,
            modifier = Modifier.weight(1f),
            labelProvider = { firstIdx ->
                if (!showUrlPreviewSection && state.query.isNotBlank() && !isUrlInput && localMatches.isNotEmpty()) {
                    // Offset: 0 = search_action_chips, 1 = local_videos_header, 2+ = localMatches
                    val dataIdx = (firstIdx - 2).coerceAtLeast(0)
                    localMatches.getOrNull(dataIdx)?.let {
                        FastScrollerLabels.formatMonthYear(it.dateModifiedSec)
                            ?: FastScrollerLabels.firstLetter(it.title)
                    }
                } else {
                    null
                }
            },
        ) {
        LazyColumn(
            state = searchListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!showUrlPreviewSection) {
                // Two borderless Material 3 tonal action chips directly below search bar
                item(key = "search_action_chips") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(accentContainer)
                                    .clickable { pasteFromClipboard() }
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Link,
                                    contentDescription = null,
                                    tint = accentText,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Paste URL",
                                    color = accentText,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = appFont,
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .height(40.dp)
                                    .clip(CircleShape)
                                    .background(M3SurfaceHigh)
                                    .clickable { onOpenDownloads() }
                                    .padding(horizontal = 16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = null,
                                    tint = PrimaryWhite,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Downloads",
                                    color = PrimaryWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = appFont,
                                )
                            }
                        }

                        // Compact Quick-Browse pills from offline-first Remote Config (fallback: YouTube, Facebook, Instagram)
                        val remoteConfig by (context.applicationContext as? com.xplay.media.XPlayApp)
                            ?.remoteConfigManager?.config
                            ?.collectAsStateWithLifecycle()
                            ?: remember { mutableStateOf(com.xplay.media.config.RemoteAppConfig()) }
                        val quickSites = remember(remoteConfig.ui.quickBrowseSites) {
                            remoteConfig.ui.quickBrowseSites.ifEmpty {
                                com.xplay.media.config.RemoteUiConfig.DEFAULT_QUICK_BROWSE_SITES
                            }
                        }
                        var dismissedBanner by remember(remoteConfig.ui.announcementBannerText) { mutableStateOf(false) }
                        if (remoteConfig.ui.announcementBannerText.isNotBlank() && !dismissedBanner) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(M3SurfaceHigh)
                                    .clickable { dismissedBanner = true }
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = remoteConfig.ui.announcementBannerText,
                                    color = PrimaryWhite,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontFamily = appFont,
                                    modifier = Modifier.weight(1f),
                                )
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Dismiss announcement",
                                    tint = TextMuted,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            quickSites.forEach { site ->
                                val siteKey = "${site.id} ${site.label} ${site.url}".lowercase()
                                val targetUrl = when {
                                    siteKey.contains("facebook") || siteKey.contains("fb.watch") ->
                                        site.url.takeIf { it.contains("facebook.com", ignoreCase = true) }
                                            ?: "https://m.facebook.com/"
                                    siteKey.contains("instagram") ->
                                        site.url.takeIf { it.contains("instagram.com", ignoreCase = true) }
                                            ?: "https://www.instagram.com/"
                                    siteKey.contains("youtube") || siteKey.contains("youtu.be") ->
                                        site.url.takeIf {
                                            it.contains("youtube.com", ignoreCase = true) ||
                                                it.contains("youtu.be", ignoreCase = true)
                                        } ?: "https://m.youtube.com/"
                                    else -> site.url
                                }
                                QuickBrowsePill(
                                    label = site.label,
                                    appFont = appFont,
                                    onClick = {
                                        hybridResolveJob?.cancel()
                                        pendingFallbackLoad = null
                                        bypassHybridVideoIds = emptySet()
                                        com.xplay.media.hybrid.NativePlayerBridge.setResolving(null, false)
                                        if (!com.xplay.media.browser.isYouTubeUrl(targetUrl)) {
                                            com.xplay.media.hybrid.NativePlayerBridge.stopAndRelease()
                                            com.xplay.media.browser.WebMediaPlaybackService.stop(context.applicationContext)
                                        }
                                        activeBrowserUrl = targetUrl
                                    },
                                    modifier = Modifier.weight(1f),
                                    icon = {
                                        when {
                                            siteKey.contains("youtube") || siteKey.contains("youtu.be") ->
                                                YouTubeBrandIcon(modifier = Modifier.size(17.dp))
                                            siteKey.contains("facebook") || siteKey.contains("fb.watch") ->
                                                FacebookBrandIcon(modifier = Modifier.size(16.dp))
                                            siteKey.contains("instagram") ->
                                                InstagramBrandIcon(modifier = Modifier.size(16.dp))
                                            else ->
                                                Icon(
                                                    imageVector = Icons.Rounded.Link,
                                                    contentDescription = null,
                                                    tint = PrimaryWhite,
                                                    modifier = Modifier.size(16.dp),
                                                )
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }

            // Loading state for URL extraction
            if (state.isFetching) {
                item(key = "url_loading") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(M3Card)
                            .padding(20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        CircularProgressIndicator(
                            color = accent,
                            strokeWidth = 3.dp,
                            modifier = Modifier.size(26.dp),
                        )
                        Column {
                            Text(
                                text = "Fetching media info…",
                                color = PrimaryWhite,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = appFont,
                            )
                            Text(
                                text = "Reading available video & audio formats",
                                color = TextMuted,
                                fontSize = 12.5.sp,
                                fontFamily = appFont,
                            )
                        }
                    }
                }
            }

            // Error state for URL extraction
            val err = state.errorMessage
            if (err != null && !state.isFetching) {
                item(key = "url_error") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .background(M3Card)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "Could not load URL",
                            color = PrimaryWhite,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = appFont,
                        )
                        Text(
                            text = err,
                            color = TextMuted,
                            fontSize = 13.sp,
                            fontFamily = appFont,
                        )
                        Button(
                            onClick = { triggerFetchUrl(state.query) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = M3SurfaceHigh,
                                contentColor = PrimaryWhite,
                            ),
                        ) {
                            Text("Retry", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            // URL Result Preview Card + Play & Download buttons
            val info = state.fetchedInfo
            if (info != null && !state.isFetching) {
                item(key = "url_preview_card") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(24.dp))
                            .background(M3Card),
                    ) {
                        if (info.thumbnailUrl.isNotBlank()) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(info.thumbnailUrl)
                                    .size(640, 360)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = info.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colorStops = arrayOf(
                                            0.0f to Color(0xCC0A0A0D),
                                            0.42f to Color(0x330A0A0D),
                                            0.72f to Color(0x220A0A0D),
                                            1.0f to Color(0xB80A0A0D),
                                        ),
                                    ),
                                ),
                        )
                        Column(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                        ) {
                            Text(
                                text = info.title,
                                color = PrimaryWhite,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                lineHeight = 23.sp,
                                fontFamily = appFont,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = info.author,
                                color = Color(0xFFD4D4DC),
                                fontSize = 13.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = appFont,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(14.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color(0xD90E0F12))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                        ) {
                            Text(
                                text = info.formattedDuration,
                                color = PrimaryWhite,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                fontFamily = appFont,
                            )
                        }
                    }
                }

                item(key = "url_action_buttons") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Button(
                            onClick = {
                                if (state.isResolvingStream) return@Button
                                val mgr = ytDlpManager
                                val cachedStream = info.directStreamResult
                                if (cachedStream != null && cachedStream.videoUrl.startsWith("http")) {
                                    RemoteStreamRegistry.put(cachedStream)
                                    onPlayRemoteStream(
                                        VideoItem(
                                            mediaStoreId = -1L,
                                            contentUri = cachedStream.videoUrl,
                                            displayName = info.title,
                                            title = info.title,
                                            bucketId = "online_stream",
                                            bucketName = info.author,
                                            relativePath = "",
                                            sizeBytes = 0L,
                                            durationMs = info.durationMs,
                                            width = info.videoFormats.firstOrNull()?.width ?: 0,
                                            height = info.videoFormats.firstOrNull()?.height ?: 0,
                                            mimeType = cachedStream.mimeType,
                                            dateModifiedSec = System.currentTimeMillis() / 1000L,
                                            dateAddedSec = System.currentTimeMillis() / 1000L,
                                        ),
                                    )
                                } else if (mgr != null) {
                                    state.isResolvingStream = true
                                    scope.launch {
                                        val res = mgr.resolvePlayableStreamResult(info.sourceUrl)
                                        state.isResolvingStream = false
                                        res.onSuccess { stream ->
                                            RemoteStreamRegistry.put(stream)
                                            onPlayRemoteStream(
                                                VideoItem(
                                                    mediaStoreId = -1L,
                                                    contentUri = stream.videoUrl,
                                                    displayName = info.title,
                                                    title = info.title,
                                                    bucketId = "online_stream",
                                                    bucketName = info.author,
                                                    relativePath = "",
                                                    sizeBytes = 0L,
                                                    durationMs = info.durationMs,
                                                    width = info.videoFormats.firstOrNull()?.width ?: 0,
                                                    height = info.videoFormats.firstOrNull()?.height ?: 0,
                                                    mimeType = stream.mimeType,
                                                    dateModifiedSec = System.currentTimeMillis() / 1000L,
                                                    dateAddedSec = System.currentTimeMillis() / 1000L,
                                                ),
                                            )
                                        }.onFailure { e ->
                                            onShowMessage(e.localizedMessage ?: "Unable to stream this link.")
                                        }
                                    }
                                }
                            },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = M3SurfaceHigh,
                                contentColor = PrimaryWhite,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            if (state.isResolvingStream) {
                                CircularProgressIndicator(
                                    color = PrimaryWhite,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp),
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Play stream",
                                    modifier = Modifier.size(21.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Play",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = appFont,
                                )
                            }
                        }
                        Button(
                            onClick = { onOpenDownloadSheet(info) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = accent,
                                contentColor = onAccent,
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Download,
                                contentDescription = "Open download sheet",
                                modifier = Modifier.size(19.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Download",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = appFont,
                            )
                        }
                    }
                }

                item(key = "url_formats_summary") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(M3Card)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = "Available formats",
                            color = TextMuted,
                            fontSize = 12.sp,
                            fontFamily = appFont,
                        )
                        Text(
                            text = info.summaryLine,
                            color = PrimaryWhite,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            fontFamily = appFont,
                        )
                    }
                }
            }

            // Minimal empty-query hint (no Local videos or recent list clutter when query is blank)
            if (!showUrlPreviewSection && state.query.isBlank()) {
                item(key = "empty_search_hint") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 64.dp, start = 24.dp, end = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Link,
                            contentDescription = "Paste link hint",
                            tint = TextMuted,
                            modifier = Modifier.size(30.dp),
                        )
                        Text(
                            text = "Paste a video/audio link above or type to search",
                            color = TextMuted,
                            fontSize = 14.sp,
                            fontFamily = appFont,
                        )
                    }
                }
            }

            // Local videos section (only shown when user types non-URL search text)
            if (!showUrlPreviewSection && state.query.isNotBlank() && !isUrlInput && localMatches.isNotEmpty()) {
                item(key = "local_videos_header") {
                    Text(
                        text = "Local videos",
                        color = TextSecondary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(top = 6.dp),
                        fontFamily = appFont,
                    )
                }
                items(
                    items = localMatches,
                    key = { "sr_${it.mediaKey}" },
                    contentType = { "video_m3_card" },
                ) { video ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(M3Card)
                            .clickable {
                                saveRecentSearch(state.query)
                                onVideoClick(video)
                            }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .width(122.dp)
                                .aspectRatio(16f / 9f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(M3SurfaceHigh),
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(Uri.parse(video.contentUri))
                                    .size(256, 144)
                                    .memoryCachePolicy(CachePolicy.ENABLED)
                                    .diskCachePolicy(CachePolicy.ENABLED)
                                    .crossfade(false)
                                    .build(),
                                contentDescription = video.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(6.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xCC0D0E12))
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = video.formattedDuration,
                                    color = PrimaryWhite,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFamily = appFont,
                                )
                            }
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = video.displayName.ifBlank { video.title },
                                color = PrimaryWhite,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                fontFamily = appFont,
                            )
                            Text(
                                text = "${video.formattedDuration} · ${video.formattedSize}",
                                color = TextMuted,
                                fontSize = 12.5.sp,
                                maxLines = 1,
                                fontFamily = appFont,
                            )
                        }
                        IconButton(
                            onClick = { onQuickMenu(video) },
                            modifier = Modifier.size(32.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options for ${video.title}",
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp),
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
private fun QuickBrowsePill(
    label: String,
    appFont: androidx.compose.ui.text.font.FontFamily,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: @Composable () -> Unit,
) {
    Row(
        modifier = modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(M3SurfaceHigh)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        icon()
        Text(
            text = label,
            color = PrimaryWhite,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            fontFamily = appFont,
        )
    }
}

@Composable
private fun YouTubeBrandIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val rectTop = h * 0.14f
        val rectHeight = h * 0.72f
        drawRoundRect(
            color = Color(0xFFFF0000),
            topLeft = Offset(0f, rectTop),
            size = Size(w, rectHeight),
            cornerRadius = CornerRadius(h * 0.22f, h * 0.22f),
        )
        val tri = Path().apply {
            moveTo(w * 0.40f, h * 0.34f)
            lineTo(w * 0.68f, h * 0.50f)
            lineTo(w * 0.40f, h * 0.66f)
            close()
        }
        drawPath(path = tri, color = Color.White)
    }
}

@Composable
private fun FacebookBrandIcon(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(Color(0xFF1877F2)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "f",
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            lineHeight = 12.sp,
        )
    }
}

@Composable
private fun InstagramBrandIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val gradient = Brush.linearGradient(
            colors = listOf(
                Color(0xFFF58529),
                Color(0xFFDD2A7B),
                Color(0xFF8134AF),
            ),
            start = Offset(0f, h),
            end = Offset(w, 0f),
        )
        drawRoundRect(
            brush = gradient,
            size = Size(w, h),
            cornerRadius = CornerRadius(w * 0.28f, h * 0.28f),
        )
        val inset = w * 0.20f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(inset, inset),
            size = Size(w - inset * 2f, h - inset * 2f),
            cornerRadius = CornerRadius(w * 0.16f, h * 0.16f),
            style = Stroke(width = w * 0.09f),
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.14f,
            center = Offset(w * 0.50f, h * 0.50f),
            style = Stroke(width = w * 0.09f),
        )
        drawCircle(
            color = Color.White,
            radius = w * 0.055f,
            center = Offset(w * 0.68f, h * 0.32f),
        )
    }
}

@Composable
private fun CreatePlaylistDialog(
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val accent = XPlayThemeValues.tokens.accent
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MatteSurface,
        titleContentColor = PrimaryWhite,
        title = { Text("New Playlist", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text("Favorites, Travel…", color = TextMuted) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = PrimaryWhite,
                    unfocusedBorderColor = MatteHairline,
                    focusedTextColor = PrimaryWhite,
                    unfocusedTextColor = PrimaryWhite,
                    cursorColor = accent,
                ),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = { onCreate(name.trim()) },
            ) {
                Text("Create", color = accent, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        },
    )
}
