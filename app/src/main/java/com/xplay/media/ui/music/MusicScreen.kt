@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.xplay.media.ui.music

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.PlaylistAdd
import androidx.compose.material.icons.automirrored.outlined.PlaylistPlay
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Shuffle
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaFormatters
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.playback.AudioPlaybackUiState
import com.xplay.media.playback.SleepTimerOption
import com.xplay.media.playback.SleepTimerState
import com.xplay.media.ui.components.AnimatedEqualizerBars
import com.xplay.media.ui.components.EmbeddedAudioArtRequest
import com.xplay.media.ui.components.FastScrollerLabels
import com.xplay.media.ui.components.GlassBadge
import com.xplay.media.ui.components.GlassCircleButton
import com.xplay.media.ui.components.XPlayEaseOutStrong
import com.xplay.media.ui.components.XPlayFastScroller
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassBadge
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.BorderGlassMiniPlayer
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.MatteSurface
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.OnWhiteMuted
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.SurfaceGlassMiniPlayer
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.SurfaceGlassSubtle
import com.xplay.media.ui.theme.SurfaceTrackActive
import com.xplay.media.ui.theme.TextMetadata
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary
import com.xplay.media.ui.theme.XPlayThemeValues

private enum class MusicSubTab(val label: String) {
    TRACKS("Tracks"),
    ARTISTS("Artists"),
    ALBUMS("Albums"),
}

private data class ArtistGroup(
    val name: String,
    val tracks: List<AudioItem>,
    val artworkAlbumId: Long,
)

private data class AlbumGroup(
    val albumId: Long,
    val name: String,
    val artist: String,
    val tracks: List<AudioItem>,
)

@Immutable
private data class MusicHeaderMeta(
    val hasActiveItem: Boolean = false,
    val mediaId: String = "",
    val isPlaying: Boolean = false,
    val isShuffleEnabled: Boolean = false,
)

/**
 * Redesigned Music Tab strictly matching design_refs/04_music_screen.png.
 * 100% real local MediaStore.Audio & MediaSessionService state — zero mock items.
 */
@Composable
fun MusicScreen(
    scanState: MediaScanState,
    audioStateFlow: StateFlow<AudioPlaybackUiState>,
    sleepTimerState: SleepTimerState,
    onRequestPermission: () -> Unit,
    onPlayTrack: (AudioItem, List<AudioItem>) -> Unit,
    onPlayNext: (AudioItem) -> Unit,
    onAddToPlaylist: (AudioItem) -> Unit,
    onMoveToVault: (AudioItem) -> Unit,
    onMoveToRecycleBin: (AudioItem) -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleShuffle: () -> Unit,
    onEqualizerClick: () -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    isTabActive: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val canvas = XPlayThemeValues.tokens.canvas
    val musicMetaFlow = remember(audioStateFlow) {
        audioStateFlow.map {
            MusicHeaderMeta(
                hasActiveItem = it.hasActiveItem,
                mediaId = it.mediaId,
                isPlaying = it.isPlaying,
                isShuffleEnabled = it.isShuffleEnabled,
            )
        }.distinctUntilChanged()
    }
    val initialMeta = remember(audioStateFlow) {
        val v = audioStateFlow.value
        MusicHeaderMeta(
            hasActiveItem = v.hasActiveItem,
            mediaId = v.mediaId,
            isPlaying = v.isPlaying,
            isShuffleEnabled = v.isShuffleEnabled,
        )
    }
    val audioMeta by musicMetaFlow.collectAsStateWithLifecycle(initialValue = initialMeta)
    val listState = rememberLazyListState()
    var selectedTab by remember { mutableStateOf(MusicSubTab.TRACKS) }
    var selectedFolder by remember { mutableStateOf<String?>(null) } // null = All Audio
    var openedArtistName by remember { mutableStateOf<String?>(null) }
    var openedAlbumKey by remember { mutableStateOf<String?>(null) }
    var showSearchOverlay by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }
    var quickMenuTrack by remember { mutableStateOf<AudioItem?>(null) }
    var infoTrack by remember { mutableStateOf<AudioItem?>(null) }

    // Use precomputed background-thread folders/groups when showing All Audio
    val audioFolders = scanState.audioFolders

    val folderFilteredTracks = remember(scanState.audioTracks, selectedFolder) {
        if (selectedFolder == null) {
            scanState.audioTracks
        } else {
            scanState.audioTracks.filter { it.bucketName == selectedFolder }
        }
    }

    val artistGroups = remember(scanState.audioArtistGroups, folderFilteredTracks, selectedFolder) {
        if (selectedFolder == null) {
            scanState.audioArtistGroups.map {
                ArtistGroup(name = it.name, tracks = it.tracks, artworkAlbumId = it.artworkAlbumId)
            }
        } else {
            folderFilteredTracks
                .groupBy { it.artist }
                .map { (artist, items) ->
                    ArtistGroup(
                        name = artist,
                        tracks = items,
                        artworkAlbumId = items.firstOrNull { it.albumId > 0L }?.albumId ?: 0L,
                    )
                }
                .sortedBy { it.name.lowercase() }
        }
    }

    val albumGroups = remember(scanState.audioAlbumGroups, folderFilteredTracks, selectedFolder) {
        if (selectedFolder == null) {
            scanState.audioAlbumGroups.map {
                AlbumGroup(albumId = it.albumId, name = it.name, artist = it.artist, tracks = it.tracks)
            }
        } else {
            folderFilteredTracks
                .groupBy { "${it.albumId}_${it.album}" }
                .map { (_, items) ->
                    val first = items.first()
                    AlbumGroup(
                        albumId = first.albumId,
                        name = first.album,
                        artist = first.artist,
                        tracks = items,
                    )
                }
                .sortedBy { it.name.lowercase() }
        }
    }

    // Featured track: currently playing/loaded local audio, or most recent real track
    val activeTrack = remember(scanState.audioTracks, audioMeta.mediaId) {
        scanState.audioTracks.firstOrNull { it.mediaKey == audioMeta.mediaId }
    }
    val featuredTrack = activeTrack ?: folderFilteredTracks.firstOrNull() ?: scanState.audioTracks.firstOrNull()
    val isFeaturedActive = featuredTrack != null && audioMeta.mediaId == featuredTrack.mediaKey
    val isFeaturedPlaying = isTabActive && isFeaturedActive && audioMeta.isPlaying

    // Scroll clearance above the docked mini-player & bottom backdrop (Scaffold already clears bottom bar)
    val bottomClearance = if (audioMeta.hasActiveItem) 96.dp else 20.dp

    BackHandler(enabled = isTabActive && !showSearchOverlay && (openedArtistName != null || openedAlbumKey != null)) {
        openedArtistName = null
        openedAlbumKey = null
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(canvas),
    ) {
        val heroHeight = (maxHeight * 0.36f).coerceIn(290.dp, 360.dp)

        if (!scanState.hasAudioPermission) {
            MusicPermissionView(
                onRequestPermission = onRequestPermission,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (scanState.audioTracks.isEmpty() && !scanState.isScanning) {
            MusicEmptyView(
                sleepTimerState = sleepTimerState,
                onOpenSleepTimer = { showSleepTimerSheet = true },
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            val heroOffset = (if (featuredTrack != null) 1 else 0) + 1
            XPlayFastScroller(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                labelProvider = { firstIdx ->
                    val dataIdx = (firstIdx - heroOffset).coerceAtLeast(0)
                    when (selectedTab) {
                        MusicSubTab.TRACKS -> folderFilteredTracks.getOrNull(dataIdx)?.let {
                            FastScrollerLabels.formatMonthYear(it.dateModifiedSec)
                                ?: FastScrollerLabels.firstLetter(it.title)
                        }
                        MusicSubTab.ARTISTS -> {
                            val opened = artistGroups.firstOrNull { it.name == openedArtistName }
                            if (opened != null) {
                                opened.tracks.getOrNull((dataIdx - 1).coerceAtLeast(0))?.let {
                                    FastScrollerLabels.formatMonthYear(it.dateModifiedSec)
                                        ?: FastScrollerLabels.firstLetter(it.title)
                                }
                            } else {
                                artistGroups.getOrNull(dataIdx)?.let {
                                    FastScrollerLabels.firstLetter(it.name)
                                }
                            }
                        }
                        MusicSubTab.ALBUMS -> {
                            val opened = albumGroups.firstOrNull { "${it.albumId}_${it.name}" == openedAlbumKey }
                            if (opened != null) {
                                opened.tracks.getOrNull((dataIdx - 1).coerceAtLeast(0))?.let {
                                    FastScrollerLabels.formatMonthYear(it.dateModifiedSec)
                                        ?: FastScrollerLabels.firstLetter(it.title)
                                }
                            } else {
                                albumGroups.getOrNull(dataIdx)?.let {
                                    FastScrollerLabels.firstLetter(it.name)
                                }
                            }
                        }
                    }
                },
            ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomClearance),
            ) {
                // Featured Hero (~36% height) with embedded top bar
                if (featuredTrack != null) {
                    item(key = "music_hero", contentType = "music_hero") {
                        MusicHeroSection(
                            track = featuredTrack,
                            heroHeight = heroHeight,
                            isActive = isFeaturedActive,
                            isPlaying = isFeaturedPlaying,
                            audioStateFlow = audioStateFlow,
                            isShuffleEnabled = audioMeta.isShuffleEnabled,
                            sleepTimerState = sleepTimerState,
                            onSearchClick = { showSearchOverlay = true },
                            onSleepTimerClick = { showSleepTimerSheet = true },
                            onPrimaryPlayPauseClick = {
                                if (isFeaturedActive) {
                                    onTogglePlayPause()
                                } else {
                                    onPlayTrack(featuredTrack, folderFilteredTracks)
                                }
                            },
                            onShuffleClick = onToggleShuffle,
                            onEqualizerClick = onEqualizerClick,
                        )
                    }
                }

                // 3-Tab bar (Tracks | Artists | Albums) + right-aligned All Audio dropdown pill
                item(key = "music_tabs", contentType = "music_tabs") {
                    MusicTabsAndFilterRow(
                        selectedTab = selectedTab,
                        onSelectTab = { tab ->
                            selectedTab = tab
                            openedArtistName = null
                            openedAlbumKey = null
                        },
                        selectedFolder = selectedFolder,
                        folders = audioFolders,
                        onSelectFolder = { folder ->
                            selectedFolder = folder
                            openedArtistName = null
                            openedAlbumKey = null
                        },
                        modifier = Modifier.padding(top = 8.dp, bottom = 12.dp),
                    )
                }

                // Fully virtualized LazyColumn items per tab (eliminates multi-second switch stalls)
                when (selectedTab) {
                    MusicSubTab.TRACKS -> {
                        if (folderFilteredTracks.isEmpty()) {
                            item(key = "tracks_empty", contentType = "empty_banner") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    EmptyMusicBanner(
                                        title = "No tracks in this folder",
                                        subtitle = "Switch the folder filter above to browse all local audio.",
                                    )
                                }
                            }
                        } else {
                            items(
                                items = folderFilteredTracks,
                                key = { it.mediaKey },
                                contentType = { "music_track_row" },
                            ) { track ->
                                val isCurrent = audioMeta.mediaId == track.mediaKey
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp),
                                ) {
                                    MusicTrackRow(
                                        track = track,
                                        isActive = isCurrent,
                                        isPlaying = isTabActive && isCurrent && audioMeta.isPlaying,
                                        onClick = { onPlayTrack(track, folderFilteredTracks) },
                                        onMoreClick = { quickMenuTrack = track },
                                    )
                                }
                            }
                        }
                    }

                    MusicSubTab.ARTISTS -> {
                        val opened = artistGroups.firstOrNull { it.name == openedArtistName }
                        if (opened != null) {
                            item(key = "artist_header_${opened.name}", contentType = "drill_header") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    DrilldownHeader(
                                        title = opened.name,
                                        subtitle = "${opened.tracks.size} ${if (opened.tracks.size == 1) "track" else "tracks"}",
                                        onBack = { openedArtistName = null },
                                    )
                                }
                            }
                            items(
                                items = opened.tracks,
                                key = { "artist_${it.mediaKey}" },
                                contentType = { "music_track_row" },
                            ) { track ->
                                val isCurrent = audioMeta.mediaId == track.mediaKey
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp),
                                ) {
                                    MusicTrackRow(
                                        track = track,
                                        isActive = isCurrent,
                                        isPlaying = isTabActive && isCurrent && audioMeta.isPlaying,
                                        onClick = { onPlayTrack(track, opened.tracks) },
                                        onMoreClick = { quickMenuTrack = track },
                                    )
                                }
                            }
                        } else if (artistGroups.isEmpty()) {
                            item(key = "artists_empty", contentType = "empty_banner") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    EmptyMusicBanner(
                                        title = "No artists found",
                                        subtitle = "Real MediaStore artists appear here automatically.",
                                    )
                                }
                            }
                        } else {
                            items(
                                items = artistGroups,
                                key = { "artist_group_${it.name}" },
                                contentType = { "music_group_row" },
                            ) { group ->
                                val noun = if (group.tracks.size == 1) "track" else "tracks"
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    GroupBrowserRow(
                                        title = group.name,
                                        subtitle = "${group.tracks.size} $noun",
                                        sampleTrackUri = group.tracks.firstOrNull()?.contentUri,
                                        fallbackIcon = Icons.Outlined.Person,
                                        onClick = { openedArtistName = group.name },
                                    )
                                }
                            }
                        }
                    }

                    MusicSubTab.ALBUMS -> {
                        val opened = albumGroups.firstOrNull { "${it.albumId}_${it.name}" == openedAlbumKey }
                        if (opened != null) {
                            item(key = "album_header_${opened.albumId}_${opened.name}", contentType = "drill_header") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                                    DrilldownHeader(
                                        title = opened.name,
                                        subtitle = "${opened.artist} · ${opened.tracks.size} ${if (opened.tracks.size == 1) "track" else "tracks"}",
                                        onBack = { openedAlbumKey = null },
                                    )
                                }
                            }
                            items(
                                items = opened.tracks,
                                key = { "album_${it.mediaKey}" },
                                contentType = { "music_track_row" },
                            ) { track ->
                                val isCurrent = audioMeta.mediaId == track.mediaKey
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 2.dp),
                                ) {
                                    MusicTrackRow(
                                        track = track,
                                        isActive = isCurrent,
                                        isPlaying = isTabActive && isCurrent && audioMeta.isPlaying,
                                        onClick = { onPlayTrack(track, opened.tracks) },
                                        onMoreClick = { quickMenuTrack = track },
                                    )
                                }
                            }
                        } else if (albumGroups.isEmpty()) {
                            item(key = "albums_empty", contentType = "empty_banner") {
                                Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                                    EmptyMusicBanner(
                                        title = "No albums found",
                                        subtitle = "Real MediaStore albums appear here automatically.",
                                    )
                                }
                            }
                        } else {
                            items(
                                items = albumGroups,
                                key = { "album_group_${it.albumId}_${it.name}" },
                                contentType = { "music_group_row" },
                            ) { group ->
                                val noun = if (group.tracks.size == 1) "track" else "tracks"
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                ) {
                                    GroupBrowserRow(
                                        title = group.name,
                                        subtitle = "${group.artist} · ${group.tracks.size} $noun",
                                        sampleTrackUri = group.tracks.firstOrNull()?.contentUri,
                                        fallbackIcon = Icons.Outlined.Album,
                                        onClick = { openedAlbumKey = "${group.albumId}_${group.name}" },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        // Pinned solid status-bar backdrop so scrolled tracks never bleed behind clock/battery icons
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                .background(Color(0xFF0F0F0F))
                .align(Alignment.TopCenter),
        )

        // Instant local audio search overlay
        AnimatedVisibility(
            visible = showSearchOverlay,
            enter = fadeIn(tween(180, easing = XPlayEaseOutStrong)),
            exit = fadeOut(tween(140, easing = XPlayEaseOutStrong)),
        ) {
            MusicSearchOverlay(
                tracks = scanState.audioTracks,
                activeMediaId = audioMeta.mediaId,
                isPlaying = audioMeta.isPlaying,
                onDismiss = { showSearchOverlay = false },
                onPlayTrack = { track, list ->
                    showSearchOverlay = false
                    onPlayTrack(track, list)
                },
                onMoreClick = { quickMenuTrack = it },
            )
        }
    }

    if (showSleepTimerSheet) {
        SleepTimerSheet(
            currentState = sleepTimerState,
            onSelectOption = { option ->
                onSelectSleepTimer(option)
                showSleepTimerSheet = false
            },
            onDismiss = { showSleepTimerSheet = false },
        )
    }

    quickMenuTrack?.let { track ->
        AudioQuickMenuSheet(
            track = track,
            onDismiss = { quickMenuTrack = null },
            onPlayNext = { onPlayNext(track) },
            onAddToPlaylist = { onAddToPlaylist(track) },
            onMoveToVault = { onMoveToVault(track) },
            onShare = { shareAudio(context, track) },
            onShowInfo = { infoTrack = track },
            onMoveToRecycleBin = { onMoveToRecycleBin(track) },
        )
    }

    infoTrack?.let { track ->
        AudioInfoSheet(
            track = track,
            onDismiss = { infoTrack = null },
        )
    }
}

@Composable
private fun MusicHeroSection(
    track: AudioItem,
    heroHeight: Dp,
    isActive: Boolean,
    isPlaying: Boolean,
    audioStateFlow: StateFlow<AudioPlaybackUiState>,
    isShuffleEnabled: Boolean,
    sleepTimerState: SleepTimerState,
    onSearchClick: () -> Unit,
    onSleepTimerClick: () -> Unit,
    onPrimaryPlayPauseClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onEqualizerClick: () -> Unit,
) {
    val artRequest = remember(track.contentUri) {
        if (track.contentUri.isNotBlank()) EmbeddedAudioArtRequest(track.contentUri) else null
    }
    val playInteraction = remember { MutableInteractionSource() }

    val badges = remember(track) {
        buildList {
            add(track.formatBadge)
            if (track.isLossless) add("Lossless")
            if (track.isExtracted) add("Extracted")
        }
    }

    val statusText = when {
        isActive && isPlaying -> "Now playing"
        isActive -> "Paused"
        else -> "Ready to play"
    }

    val pillTitle = when {
        isActive && isPlaying -> "Playing"
        isActive -> "Resume"
        else -> "Play"
    }

    val compactTimerBadge = remember(sleepTimerState) {
        when {
            !sleepTimerState.isActive -> null
            sleepTimerState.option.endOfTrack -> "End"
            sleepTimerState.remainingSeconds >= 60L -> "${(sleepTimerState.remainingSeconds + 59L) / 60L}m"
            else -> "${sleepTimerState.remainingSeconds}s"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = maxOf(heroHeight, 320.dp)),
    ) {
        // Atmospheric dark gradient fallback always beneath album art
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color(0xFF1D222B),
                        0.55f to Color(0xFF121318),
                        1.0f to XPlayThemeValues.tokens.canvas,
                    ),
                ),
        )

        if (artRequest != null) {
            val ctx = LocalContext.current
            val heroModel = remember(ctx, artRequest) {
                ImageRequest.Builder(ctx)
                    .data(artRequest)
                    .size(640, 400)
                    .memoryCachePolicy(CachePolicy.ENABLED)
                    .diskCachePolicy(CachePolicy.DISABLED)
                    .crossfade(false)
                    .build()
            }
            AsyncImage(
                model = heroModel,
                contentDescription = track.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        }

        // Subtle top scrim for wordmark & circular glass buttons
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(112.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0x9909090B), Color.Transparent),
                    ),
                ),
        )

        // Multi-stop vertical bottom scrim melting seamlessly into canvas
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to Color.Transparent,
                        0.32f to Color(0x3009090B),
                        0.60f to Color(0xBC09090B),
                        0.84f to Color(0xF009090B),
                        1.0f to XPlayThemeValues.tokens.canvas,
                    ),
                ),
        )

        // Top bar (XPlay• + Search + Sleep Timer)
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
                contentDescription = "Search audio tracks",
                onClick = onSearchClick,
                visualSize = 40.dp,
                iconSize = 19.dp,
            )
            Spacer(modifier = Modifier.width(4.dp))
            Box(contentAlignment = Alignment.Center) {
                GlassCircleButton(
                    icon = Icons.Outlined.Bedtime,
                    contentDescription = "Sleep Timer",
                    onClick = onSleepTimerClick,
                    visualSize = 40.dp,
                    iconSize = 19.dp,
                )
                if (compactTimerBadge != null) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .offset(y = 2.dp)
                            .clip(CircleShape)
                            .background(Color(0xE618181C))
                            .border(0.75.dp, BorderGlassControl, CircleShape)
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = compactTimerBadge,
                            color = PrimaryWhite,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // Lower hero metadata & action row with guaranteed clearance below the top bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomStart)
                .statusBarsPadding()
                .padding(top = 72.dp)
                .padding(horizontal = 20.dp)
                .padding(bottom = 12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                AnimatedEqualizerBars(
                    isPlaying = isPlaying,
                    color = XPlayThemeValues.tokens.accent,
                    barWidth = 2.5.dp,
                    maxHeight = 11.dp,
                )
                Text(
                    text = statusText,
                    color = XPlayThemeValues.tokens.accent,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = track.title,
                color = PrimaryWhite,
                fontSize = 28.sp,
                lineHeight = 32.sp,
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
                badges.forEach { badge -> GlassBadge(text = badge) }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "${track.artist} · ${track.formattedDuration} · ${track.bucketName}",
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
                // Wide pure white pill (52.dp height) matching 04_music_screen.png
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
                            onClick = onPrimaryPlayPauseClick,
                        )
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = OnPrimaryBlack,
                        modifier = Modifier.size(22.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(verticalArrangement = Arrangement.Center) {
                        Text(
                            text = pillTitle,
                            color = OnPrimaryBlack,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            lineHeight = 16.sp,
                        )
                        HeroPlayPillSubtitle(
                            audioStateFlow = audioStateFlow,
                            isActive = isActive,
                            fallbackDuration = track.formattedDuration,
                        )
                    }
                }

                // 2 circular dark frosted-glass buttons: Shuffle toggle + Equalizer
                GlassCircleButton(
                    icon = Icons.Outlined.Shuffle,
                    contentDescription = if (isShuffleEnabled) "Shuffle on" else "Shuffle off",
                    onClick = onShuffleClick,
                    visualSize = 46.dp,
                    iconSize = 20.dp,
                    containerColor = if (isShuffleEnabled) SurfaceGlassControl else SurfaceGlassControl,
                    borderColor = if (isShuffleEnabled) PrimaryWhite.copy(alpha = 0.45f) else BorderGlassControl,
                    iconTint = if (isShuffleEnabled) XPlayThemeValues.tokens.accent else PrimaryWhite,
                )
                GlassCircleButton(
                    icon = Icons.Outlined.Tune,
                    contentDescription = "Audio equalizer",
                    onClick = onEqualizerClick,
                    visualSize = 46.dp,
                    iconSize = 20.dp,
                )
            }
        }
    }
}

@Composable
private fun HeroPlayPillSubtitle(
    audioStateFlow: StateFlow<AudioPlaybackUiState>,
    isActive: Boolean,
    fallbackDuration: String,
) {
    val elapsedMsFlow = remember(audioStateFlow, isActive) {
        audioStateFlow.map { if (isActive) it.positionMs else 0L }.distinctUntilChanged()
    }
    val elapsedMs by elapsedMsFlow.collectAsStateWithLifecycle(
        initialValue = if (isActive) audioStateFlow.value.positionMs else 0L,
    )
    val text = if (isActive && elapsedMs > 0L) {
        MediaFormatters.formatTimestamp(elapsedMs)
    } else {
        fallbackDuration
    }
    Text(
        text = text,
        color = OnWhiteMuted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 13.sp,
    )
}

@Composable
private fun MusicTabsAndFilterRow(
    selectedTab: MusicSubTab,
    onSelectTab: (MusicSubTab) -> Unit,
    selectedFolder: String?,
    folders: List<String>,
    onSelectFolder: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val tabPositions = remember { mutableStateMapOf<MusicSubTab, Pair<Dp, Dp>>() }
    val activeMetrics = tabPositions[selectedTab]
    val indicatorOffset by animateDpAsState(
        targetValue = activeMetrics?.first ?: 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "musicTabOffset",
    )
    val indicatorWidth by animateDpAsState(
        targetValue = activeMetrics?.second ?: 44.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "musicTabWidth",
    )
    var dropdownExpanded by remember { mutableStateOf(false) }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MusicSubTab.entries.forEach { tab ->
                        val isSelected = tab == selectedTab
                        val interaction = remember { MutableInteractionSource() }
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
                                    interactionSource = interaction,
                                    indication = null,
                                    onClick = { onSelectTab(tab) },
                                )
                                .padding(top = 6.dp, bottom = 10.dp),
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
                            .background(XPlayThemeValues.tokens.accent),
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Box {
                val pillInteraction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .heightIn(min = 34.dp)
                        .pressScale(pillInteraction, pressedScale = 0.96f)
                        .clip(CircleShape)
                        .background(SurfaceGlassSubtle)
                        .border(1.dp, BorderGlassControl, CircleShape)
                        .clickable(
                            interactionSource = pillInteraction,
                            indication = null,
                            onClick = { dropdownExpanded = true },
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = selectedFolder ?: "All Audio",
                        color = PrimaryWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 100.dp),
                    )
                    Icon(
                        imageVector = Icons.Outlined.KeyboardArrowDown,
                        contentDescription = "Filter audio folder",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                DropdownMenu(
                    expanded = dropdownExpanded,
                    onDismissRequest = { dropdownExpanded = false },
                    modifier = Modifier
                        .background(SurfaceGlassSheet)
                        .border(1.dp, BorderGlass, RoundedCornerShape(12.dp)),
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "All Audio",
                                color = if (selectedFolder == null) XPlayThemeValues.tokens.accent else PrimaryWhite,
                                fontSize = 13.sp,
                                fontWeight = if (selectedFolder == null) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        },
                        trailingIcon = if (selectedFolder == null) {
                            { Icon(Icons.Rounded.Check, null, tint = XPlayThemeValues.tokens.accent, modifier = Modifier.size(16.dp)) }
                        } else {
                            null
                        },
                        onClick = {
                            dropdownExpanded = false
                            onSelectFolder(null)
                        },
                    )
                    if (folders.isNotEmpty()) {
                        HorizontalDivider(color = DividerSubtle)
                    }
                    folders.forEach { folder ->
                        val isSelected = selectedFolder == folder
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = folder,
                                    color = if (isSelected) XPlayThemeValues.tokens.accent else PrimaryWhite,
                                    fontSize = 13.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailingIcon = if (isSelected) {
                                { Icon(Icons.Rounded.Check, null, tint = XPlayThemeValues.tokens.accent, modifier = Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            onClick = {
                                dropdownExpanded = false
                                onSelectFolder(folder)
                            },
                        )
                    }
                }
            }
        }

        HorizontalDivider(color = DividerSubtle, thickness = 1.dp)
    }
}

@Composable
private fun MusicTrackRow(
    track: AudioItem,
    isActive: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onMoreClick: () -> Unit,
) {
    val rowInteraction = remember { MutableInteractionSource() }
    val artRequest = remember(track.contentUri) {
        if (track.contentUri.isNotBlank()) EmbeddedAudioArtRequest(track.contentUri) else null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(rowInteraction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isActive) SurfaceTrackActive else Color.Transparent)
            .then(
                if (isActive) {
                    Modifier.border(0.75.dp, BorderGlass, RoundedCornerShape(14.dp))
                } else {
                    Modifier
                },
            )
            .clickable(
                interactionSource = rowInteraction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = if (isActive) 10.dp else 6.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (isActive) {
            AnimatedEqualizerBars(
                isPlaying = isPlaying,
                color = XPlayThemeValues.tokens.accent,
                barWidth = 2.5.dp,
                maxHeight = 13.dp,
            )
        }

        // Rounded-square album thumbnail (46.dp, 10.dp radius)
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1A20)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(20.dp),
            )
            if (artRequest != null) {
                val ctx = LocalContext.current
                val artModel = remember(ctx, artRequest) {
                    ImageRequest.Builder(ctx)
                        .data(artRequest)
                        .size(138, 138)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = artModel,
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
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${track.artist} · ${track.formattedDuration} · ${track.formatBadge}",
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        GlassCircleButton(
            icon = Icons.Outlined.MoreHoriz,
            contentDescription = "Track options for ${track.title}",
            onClick = onMoreClick,
            visualSize = 36.dp,
            iconSize = 18.dp,
            containerColor = Color.Transparent,
            borderColor = Color.Transparent,
            iconTint = TextSecondary,
        )
    }
}

@Composable
private fun GroupBrowserRow(
    title: String,
    subtitle: String,
    sampleTrackUri: String?,
    fallbackIcon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val artRequest = remember(sampleTrackUri) {
        sampleTrackUri?.takeIf { it.isNotBlank() }?.let { EmbeddedAudioArtRequest(it) }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(14.dp))
            .background(SurfaceGlassSubtle)
            .border(1.dp, BorderGlass, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1A1A20)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = fallbackIcon,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(22.dp),
            )
            if (artRequest != null) {
                val ctx = LocalContext.current
                val groupArtModel = remember(ctx, artRequest) {
                    ImageRequest.Builder(ctx)
                        .data(artRequest)
                        .size(144, 144)
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .crossfade(false)
                        .build()
                }
                AsyncImage(
                    model = groupArtModel,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun DrilldownHeader(
    title: String,
    subtitle: String,
    onBack: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GlassCircleButton(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            contentDescription = "Back",
            onClick = onBack,
            visualSize = 38.dp,
            iconSize = 18.dp,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = PrimaryWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
            )
        }
    }
}

/**
 * Floating opaque Now-Playing Mini-Player Bar:
 * Flat matte #141418 floating pill (16.dp radius, zero bleed-through) matching 15_music_mini_player.png:
 * rounded-square album art with tiny corner disc badge, single-line title over muted artist,
 * Previous / accent-tinted circular Play-Pause / Next controls, and bottom progress track with thumb
 * bound strictly to the dynamic XPlayTheme active accent color.
 */
@Composable
fun FloatingAudioMiniPlayer(
    audioStateFlow: StateFlow<AudioPlaybackUiState>,
    onPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onClickBar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val audioState by audioStateFlow.collectAsStateWithLifecycle()
    val accent = XPlayThemeValues.tokens.accent
    val barInteraction = remember { MutableInteractionSource() }
    val prevInteraction = remember { MutableInteractionSource() }
    val playInteraction = remember { MutableInteractionSource() }
    val nextInteraction = remember { MutableInteractionSource() }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .shadow(
                elevation = 8.dp,
                shape = RoundedCornerShape(16.dp),
                ambientColor = Color.Black.copy(alpha = 0.6f),
                spotColor = Color.Black.copy(alpha = 0.6f),
            )
            .clip(RoundedCornerShape(16.dp))
            .background(MatteSurface)
            .border(1.dp, Color(0xFF26262E), RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = barInteraction,
                indication = null,
                onClick = onClickBar,
            ),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 10.dp, top = 10.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                // Square rounded album art with subtle corner disc badge
                Box(modifier = Modifier.size(46.dp)) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .align(Alignment.CenterStart)
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF1F1F26)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.MusicNote,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(19.dp),
                        )
                        val miniArtModel: Any? = remember(audioState.mediaUri, audioState.artworkUri) {
                            audioState.mediaUri?.takeIf { it.isNotBlank() }?.let {
                                EmbeddedAudioArtRequest(it)
                            } ?: audioState.artworkUri?.let { Uri.parse(it) }
                        }
                        if (miniArtModel != null) {
                            AsyncImage(
                                model = miniArtModel,
                                contentDescription = audioState.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(18.dp)
                            .align(Alignment.BottomEnd)
                            .clip(CircleShape)
                            .background(Color(0xFF22222A))
                            .border(1.5.dp, MatteSurface, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Album,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(11.dp),
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = audioState.title,
                        color = PrimaryWhite,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = audioState.artist.ifBlank { "Playing audio" },
                        color = TextMuted,
                        fontSize = 11.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    // Previous track icon
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .pressScale(prevInteraction, pressedScale = 0.9f)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = prevInteraction,
                                indication = null,
                                onClick = onPrevious,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    // Circular tonal Play/Pause button tinted with dynamic XPlayTheme accent
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pressScale(playInteraction, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .background(accent.copy(alpha = 0.24f))
                            .clickable(
                                interactionSource = playInteraction,
                                indication = null,
                                onClick = onTogglePlayPause,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = if (audioState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (audioState.isPlaying) "Pause" else "Play",
                            tint = PrimaryWhite,
                            modifier = Modifier.size(24.dp),
                        )
                    }

                    // Next track icon
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .pressScale(nextInteraction, pressedScale = 0.9f)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = nextInteraction,
                                indication = null,
                                enabled = audioState.hasNext,
                                onClick = onNext,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next track",
                            tint = if (audioState.hasNext) PrimaryWhite else TextMuted.copy(alpha = 0.45f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // Sleek full-width bottom progress bar + circular thumb in dynamic XPlayTheme accent
            val fraction = audioState.progressFraction.coerceIn(0f, 1f)
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
            ) {
                val trackY = size.height / 2f
                val strokeW = 2.6.dp.toPx()
                val thumbR = 4.2.dp.toPx()
                val usableWidth = (size.width - thumbR * 2f).coerceAtLeast(1f)
                val activeX = thumbR + usableWidth * fraction

                drawLine(
                    color = ProgressTrack,
                    start = Offset(0f, trackY),
                    end = Offset(size.width, trackY),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round,
                )
                if (fraction > 0f) {
                    drawLine(
                        color = accent,
                        start = Offset(0f, trackY),
                        end = Offset(activeX, trackY),
                        strokeWidth = strokeW,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = accent,
                    radius = thumbR,
                    center = Offset(activeX, trackY),
                )
            }
        }
    }
}

@Composable
fun SleepTimerSheet(
    currentState: SleepTimerState,
    onSelectOption: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceGlassSheet,
        contentColor = PrimaryWhite,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(BorderGlassBadge),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Sleep Timer",
                    color = PrimaryWhite,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                )
                if (currentState.isActive) {
                    Text(
                        text = if (currentState.option.endOfTrack) {
                            "Stops at end of track"
                        } else {
                            "${currentState.badgeLabel} left"
                        },
                        color = XPlayThemeValues.tokens.accent,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }

            Text(
                text = "Automatically pauses background audio playback when the timer finishes.",
                color = TextMuted,
                fontSize = 12.5.sp,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                SleepTimerOption.entries.forEach { option ->
                    val isSelected = option == currentState.option
                    val interaction = remember { MutableInteractionSource() }
                    Box(
                        modifier = Modifier
                            .height(44.dp)
                            .pressScale(interaction, pressedScale = 0.94f)
                            .clip(CircleShape)
                            .background(if (isSelected) PrimaryWhite else SurfaceGlassControl)
                            .border(
                                width = 1.dp,
                                color = if (isSelected) PrimaryWhite else BorderGlassControl,
                                shape = CircleShape,
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { onSelectOption(option) },
                            )
                            .padding(horizontal = 18.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = option.label,
                            color = if (isSelected) OnPrimaryBlack else PrimaryWhite,
                            fontSize = 13.5.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioQuickMenuSheet(
    track: AudioItem,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onMoveToVault: () -> Unit,
    onShare: () -> Unit,
    onShowInfo: () -> Unit,
    onMoveToRecycleBin: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceGlassSheet,
        contentColor = PrimaryWhite,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 10.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(BorderGlassBadge),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
        ) {
            Text(
                text = track.title,
                color = PrimaryWhite,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${track.artist} · ${track.formattedDuration} · ${track.formatBadge}",
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = DividerSubtle)
            Spacer(modifier = Modifier.height(6.dp))

            AudioActionRow(Icons.AutoMirrored.Outlined.PlaylistPlay, "Play Next", "Insert right after the current track") {
                onDismiss()
                onPlayNext()
            }
            AudioActionRow(Icons.AutoMirrored.Outlined.PlaylistAdd, "Add to Playlist", "Save to a local Room playlist") {
                onDismiss()
                onAddToPlaylist()
            }
            AudioActionRow(Icons.Outlined.Lock, "Move to Vault", "Encrypt and hide behind your PIN") {
                onDismiss()
                onMoveToVault()
            }
            AudioActionRow(Icons.Outlined.Share, "Share", "Send audio file via Android Share Sheet") {
                onDismiss()
                onShare()
            }
            AudioActionRow(Icons.Outlined.Info, "Track Details", "View format, folder, and file size") {
                onDismiss()
                onShowInfo()
            }
            AudioActionRow(Icons.Outlined.DeleteOutline, "Move to Recycle Bin", "Hide from Music until restored or deleted") {
                onDismiss()
                onMoveToRecycleBin()
            }
        }
    }
}

@Composable
private fun AudioActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(SurfaceGlassControl)
                .border(1.dp, BorderGlass, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = PrimaryWhite, modifier = Modifier.size(19.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, color = PrimaryWhite, fontSize = 14.5.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = TextMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun AudioInfoSheet(
    track: AudioItem,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = SurfaceGlassSheet,
        contentColor = PrimaryWhite,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = track.title, color = PrimaryWhite, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            HorizontalDivider(color = DividerSubtle)
            InfoLine("File", track.displayName)
            InfoLine("Artist", track.artist)
            InfoLine("Album", track.album)
            InfoLine("Folder", track.bucketName)
            InfoLine("Format", "${track.formatBadge} (${track.mimeType})")
            InfoLine("Duration", track.formattedDuration)
            InfoLine("Size", track.formattedSize)
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, color = TextMuted, fontSize = 12.5.sp)
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = PrimaryWhite,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun MusicSearchOverlay(
    tracks: List<AudioItem>,
    activeMediaId: String,
    isPlaying: Boolean,
    onDismiss: () -> Unit,
    onPlayTrack: (AudioItem, List<AudioItem>) -> Unit,
    onMoreClick: (AudioItem) -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var query by remember { mutableStateOf("") }
    val matching = remember(query, tracks) {
        val q = query.trim()
        if (q.isEmpty()) tracks
        else tracks.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true) ||
                it.bucketName.contains(q, ignoreCase = true)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPlayThemeValues.tokens.canvas.copy(alpha = 0.98f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search tracks, artists, albums…", color = TextMuted, fontSize = 14.sp) },
                leadingIcon = { Icon(Icons.Outlined.Search, null, tint = TextSecondary) },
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

        val searchListState = rememberLazyListState()
        XPlayFastScroller(
            state = searchListState,
            modifier = Modifier.fillMaxSize(),
            labelProvider = { idx ->
                matching.getOrNull(idx)?.let {
                    FastScrollerLabels.formatMonthYear(it.dateModifiedSec)
                        ?: FastScrollerLabels.firstLetter(it.title)
                }
            },
        ) {
            LazyColumn(
                state = searchListState,
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                if (matching.isEmpty()) {
                    item {
                        EmptyMusicBanner(
                            title = "No matching tracks",
                            subtitle = "Try another title, artist, album, or folder name.",
                        )
                    }
                } else {
                    items(
                        items = matching,
                        key = { it.mediaKey },
                        contentType = { "music_track_row" },
                    ) { track ->
                        val isCurrent = activeMediaId == track.mediaKey
                        MusicTrackRow(
                            track = track,
                            isActive = isCurrent,
                            isPlaying = isCurrent && isPlaying,
                            onClick = { onPlayTrack(track, matching) },
                            onMoreClick = { onMoreClick(track) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MusicPermissionView(
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(XPlayThemeValues.tokens.canvas)
            .statusBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(top = 12.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        XPlayWordmark()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(SurfaceGlass)
                .border(1.dp, BorderGlass, RoundedCornerShape(18.dp))
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = "Local Audio Access", color = XPlayThemeValues.tokens.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = "Allow audio access to browse your real music",
                color = PrimaryWhite,
                fontSize = 22.sp,
                fontWeight = FontWeight.Bold,
                lineHeight = 27.sp,
            )
            Text(
                text = "XPlay displays only real local MediaStore audio tracks. Zero mock songs or artists.",
                color = TextSecondary,
                fontSize = 13.5.sp,
                lineHeight = 19.sp,
            )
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
                Text("Allow Access", fontWeight = FontWeight.Bold, fontSize = 14.5.sp)
            }
        }
        Spacer(modifier = Modifier.height(1.dp))
    }
}

@Composable
private fun MusicEmptyView(
    sleepTimerState: SleepTimerState,
    onOpenSleepTimer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .background(XPlayThemeValues.tokens.canvas)
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 10.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            XPlayWordmark()
            Spacer(modifier = Modifier.weight(1f))
            GlassCircleButton(
                icon = Icons.Outlined.Bedtime,
                contentDescription = "Sleep Timer",
                onClick = onOpenSleepTimer,
                visualSize = 40.dp,
                iconTint = if (sleepTimerState.isActive) XPlayThemeValues.tokens.accent else PrimaryWhite,
            )
        }
        EmptyMusicBanner(
            title = "No local audio files found",
            subtitle = "Add songs or extract audio from a video to populate Music. Zero mock tracks shown.",
        )
        Spacer(modifier = Modifier.height(1.dp))
    }
}

@Composable
private fun EmptyMusicBanner(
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
            imageVector = Icons.Outlined.MusicNote,
            contentDescription = null,
            tint = TextMuted,
            modifier = Modifier.size(30.dp),
        )
        Text(text = title, color = PrimaryWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Text(text = subtitle, color = TextMuted, fontSize = 12.5.sp)
    }
}

fun shareAudio(context: Context, track: AudioItem) {
    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = track.mimeType.ifBlank { "audio/*" }
        putExtra(Intent.EXTRA_STREAM, Uri.parse(track.contentUri))
        putExtra(Intent.EXTRA_TITLE, track.title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share ${track.title}"))
}
