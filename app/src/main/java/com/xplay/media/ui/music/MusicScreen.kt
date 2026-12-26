package com.xplay.media.ui.music

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.xplay.media.data.model.AudioItem
import com.xplay.media.data.model.MediaScanState
import com.xplay.media.playback.AudioPlaybackUiState
import com.xplay.media.playback.SleepTimerOption
import com.xplay.media.playback.SleepTimerState
import com.xplay.media.ui.components.AnimatedEqualizerBars
import com.xplay.media.ui.components.GlassCircleButton
import com.xplay.media.ui.components.XPlayWordmark
import com.xplay.media.ui.components.pressScale
import com.xplay.media.ui.theme.AccentRed
import com.xplay.media.ui.theme.BorderGlass
import com.xplay.media.ui.theme.BorderGlassBadge
import com.xplay.media.ui.theme.BorderGlassControl
import com.xplay.media.ui.theme.CanvasHome
import com.xplay.media.ui.theme.DividerSubtle
import com.xplay.media.ui.theme.OnPrimaryBlack
import com.xplay.media.ui.theme.PrimaryWhite
import com.xplay.media.ui.theme.ProgressTrack
import com.xplay.media.ui.theme.SurfaceGlass
import com.xplay.media.ui.theme.SurfaceGlassControl
import com.xplay.media.ui.theme.SurfaceGlassDock
import com.xplay.media.ui.theme.SurfaceGlassSheet
import com.xplay.media.ui.theme.SurfaceGlassSubtle
import com.xplay.media.ui.theme.TextMuted
import com.xplay.media.ui.theme.TextSecondary

/**
 * Music tab built on XPlay's #09090B obsidian dark frosted-glass system.
 * Displays real local MediaStore.Audio tracks (ZERO mock items), search,
 * artist/folder filter dropdown, and Sleep Timer controls.
 */
@Composable
fun MusicScreen(
    scanState: MediaScanState,
    audioState: AudioPlaybackUiState,
    sleepTimerState: SleepTimerState,
    onRequestPermission: () -> Unit,
    onRescan: () -> Unit,
    onPlayTrack: (AudioItem, List<AudioItem>) -> Unit,
    onSelectSleepTimer: (SleepTimerOption) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchVisible by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf<String?>(null) } // null = All Audio
    var filterExpanded by remember { mutableStateOf(false) }
    var showSleepTimerSheet by remember { mutableStateOf(false) }

    val filterOptions = remember(scanState.audioTracks) {
        val folders = scanState.audioTracks.map { it.bucketName }.distinct().sorted()
        val artists = scanState.audioTracks
            .map { it.artist }
            .filter { it.isNotBlank() && it != "Unknown artist" }
            .distinct()
            .sorted()
        (folders.map { "Folder: $it" to it } + artists.map { "Artist: $it" to it }).distinctBy { it.first }
    }

    val filteredTracks = remember(scanState.audioTracks, selectedFilter, searchQuery) {
        val byFilter = when {
            selectedFilter == null -> scanState.audioTracks
            selectedFilter!!.startsWith("Folder: ") -> {
                val target = selectedFilter!!.removePrefix("Folder: ")
                scanState.audioTracks.filter { it.bucketName == target }
            }
            selectedFilter!!.startsWith("Artist: ") -> {
                val target = selectedFilter!!.removePrefix("Artist: ")
                scanState.audioTracks.filter { it.artist == target }
            }
            else -> scanState.audioTracks
        }
        val q = searchQuery.trim()
        if (q.isEmpty()) byFilter
        else byFilter.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.artist.contains(q, ignoreCase = true) ||
                it.album.contains(q, ignoreCase = true) ||
                it.bucketName.contains(q, ignoreCase = true)
        }
    }

    // Reserve extra bottom clearance whenever the floating mini-player bar sits above the dock
    val bottomClearance = if (audioState.hasActiveItem) 184.dp else 110.dp

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(CanvasHome)
            .statusBarsPadding()
            .imePadding(),
    ) {
        // Top bar matching Home Screen rhythm
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            XPlayWordmark()
            Spacer(modifier = Modifier.weight(1f))

            // Sleep Timer button with live countdown badge
            Box {
                GlassCircleButton(
                    icon = Icons.Outlined.Bedtime,
                    contentDescription = "Sleep Timer",
                    onClick = { showSleepTimerSheet = true },
                    visualSize = 40.dp,
                    iconSize = 19.dp,
                    iconTint = if (sleepTimerState.isActive) AccentRed else PrimaryWhite,
                )
                if (sleepTimerState.isActive) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .clip(CircleShape)
                            .background(AccentRed)
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = sleepTimerState.badgeLabel,
                            color = PrimaryWhite,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }

            GlassCircleButton(
                icon = if (searchVisible) Icons.Outlined.Close else Icons.Outlined.Search,
                contentDescription = "Search audio",
                onClick = {
                    searchVisible = !searchVisible
                    if (!searchVisible) searchQuery = ""
                },
                visualSize = 40.dp,
                iconSize = 19.dp,
            )

            GlassCircleButton(
                icon = Icons.Outlined.Refresh,
                contentDescription = "Rescan audio",
                onClick = onRescan,
                visualSize = 40.dp,
                iconSize = 19.dp,
            )
        }

        // Expandable instant search field
        AnimatedVisibility(
            visible = searchVisible,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search tracks, artists, folders…", color = TextMuted, fontSize = 13.5.sp) },
                singleLine = true,
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = BorderGlassControl,
                    unfocusedBorderColor = BorderGlass,
                    focusedContainerColor = SurfaceGlassControl,
                    unfocusedContainerColor = SurfaceGlassSubtle,
                    focusedTextColor = PrimaryWhite,
                    unfocusedTextColor = PrimaryWhite,
                    cursorColor = AccentRed,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 10.dp),
            )
        }

        // Section Header + Artist/Folder dropdown filter pill
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Music",
                    color = PrimaryWhite,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                )
                Text(
                    text = if (scanState.hasAudioPermission) {
                        val noun = if (filteredTracks.size == 1) "track" else "tracks"
                        "${filteredTracks.size} local $noun"
                    } else {
                        "Audio permission required"
                    },
                    color = TextMuted,
                    fontSize = 12.sp,
                )
            }

            if (scanState.hasAudioPermission && filterOptions.isNotEmpty()) {
                Box {
                    val label = selectedFilter?.substringAfter(": ") ?: "All Audio"
                    val interaction = remember { MutableInteractionSource() }
                    Row(
                        modifier = Modifier
                            .heightIn(min = 34.dp)
                            .pressScale(interaction, pressedScale = 0.96f)
                            .clip(CircleShape)
                            .background(SurfaceGlassSubtle)
                            .border(1.dp, BorderGlassControl, CircleShape)
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                onClick = { filterExpanded = true },
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = label,
                            color = PrimaryWhite,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 110.dp),
                        )
                        Icon(
                            imageVector = Icons.Outlined.KeyboardArrowDown,
                            contentDescription = "Filter audio",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                    }

                    DropdownMenu(
                        expanded = filterExpanded,
                        onDismissRequest = { filterExpanded = false },
                        modifier = Modifier
                            .background(SurfaceGlassSheet)
                            .border(1.dp, BorderGlass, RoundedCornerShape(12.dp)),
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = "All Audio",
                                    color = if (selectedFilter == null) AccentRed else PrimaryWhite,
                                    fontSize = 13.sp,
                                )
                            },
                            trailingIcon = if (selectedFilter == null) {
                                { Icon(Icons.Rounded.Check, null, tint = AccentRed, modifier = Modifier.size(16.dp)) }
                            } else {
                                null
                            },
                            onClick = {
                                selectedFilter = null
                                filterExpanded = false
                            },
                        )
                        HorizontalDivider(color = DividerSubtle)
                        filterOptions.forEach { (key, display) ->
                            val selected = selectedFilter == key
                            val groupLabel = if (key.startsWith("Folder:")) "Folder" else "Artist"
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(
                                            text = display,
                                            color = if (selected) AccentRed else PrimaryWhite,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(text = groupLabel, color = TextMuted, fontSize = 10.5.sp)
                                    }
                                },
                                trailingIcon = if (selected) {
                                    { Icon(Icons.Rounded.Check, null, tint = AccentRed, modifier = Modifier.size(16.dp)) }
                                } else {
                                    null
                                },
                                onClick = {
                                    selectedFilter = key
                                    filterExpanded = false
                                },
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (!scanState.hasAudioPermission) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SurfaceGlass)
                    .border(1.dp, BorderGlass, RoundedCornerShape(18.dp))
                    .padding(22.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Allow Audio Access",
                        color = PrimaryWhite,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "XPlay displays only real local audio files from MediaStore. Zero mock songs.",
                        color = TextSecondary,
                        fontSize = 13.sp,
                    )
                    Button(
                        onClick = onRequestPermission,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PrimaryWhite,
                            contentColor = OnPrimaryBlack,
                        ),
                    ) {
                        Text("Allow Access", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else if (filteredTracks.isEmpty() && !scanState.isScanning) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(SurfaceGlass)
                    .border(1.dp, BorderGlass, RoundedCornerShape(18.dp))
                    .padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = TextMuted,
                        modifier = Modifier.size(30.dp),
                    )
                    Text(
                        text = "No matching local audio tracks",
                        color = PrimaryWhite,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Add audio files or clear your filter to browse real device tracks.",
                        color = TextMuted,
                        fontSize = 12.5.sp,
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 20.dp,
                    end = 20.dp,
                    top = 4.dp,
                    bottom = bottomClearance,
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    items = filteredTracks,
                    key = { it.mediaKey },
                ) { track ->
                    val isCurrent = audioState.mediaId == track.mediaKey
                    AudioTrackRow(
                        track = track,
                        isCurrent = isCurrent,
                        isPlaying = isCurrent && audioState.isPlaying,
                        onClick = { onPlayTrack(track, filteredTracks) },
                    )
                }
                item {
                    Spacer(modifier = Modifier.navigationBarsPadding())
                }
            }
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
}

@Composable
private fun AudioTrackRow(
    track: AudioItem,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val artworkUri = remember(track.albumId) {
        if (track.albumId > 0L) Uri.parse("content://media/external/audio/albumart/${track.albumId}") else null
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .pressScale(interaction, pressedScale = 0.985f)
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) SurfaceGlassControl else SurfaceGlassSubtle)
            .border(
                width = 1.dp,
                color = if (isCurrent) BorderGlassControl else BorderGlass,
                shape = RoundedCornerShape(14.dp),
            )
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
                imageVector = Icons.Outlined.MusicNote,
                contentDescription = null,
                tint = TextMuted,
                modifier = Modifier.size(20.dp),
            )
            if (artworkUri != null) {
                AsyncImage(
                    model = artworkUri,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            if (isCurrent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x8809090B)),
                    contentAlignment = Alignment.Center,
                ) {
                    AnimatedEqualizerBars(isPlaying = isPlaying, color = AccentRed)
                }
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isCurrent) AccentRed else PrimaryWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "${track.artist} · ${track.bucketName}",
                color = TextMuted,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        Text(
            text = track.formattedDuration,
            color = TextSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * Synced floating Now-Playing Mini-Player bar hovering cleanly above the
 * floating bottom navigation capsule whenever Music or Background Video Audio is active.
 */
@Composable
fun FloatingAudioMiniPlayer(
    audioState: AudioPlaybackUiState,
    sleepTimerState: SleepTimerState,
    onTogglePlayPause: () -> Unit,
    onNext: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onStop: () -> Unit,
    onClickBar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 18.dp)
            .padding(bottom = 86.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceGlassDock)
            .border(1.dp, BorderGlassControl, RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClickBar,
            ),
    ) {
        // Thin #E50914 progress line across top edge
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.5.dp)
                .background(ProgressTrack),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(audioState.progressFraction.coerceIn(0.01f, 1f))
                    .height(2.5.dp)
                    .background(AccentRed),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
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
                audioState.artworkUri?.let { art ->
                    AsyncImage(
                        model = Uri.parse(art),
                        contentDescription = audioState.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = audioState.title,
                    color = PrimaryWhite,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = audioState.artist.ifBlank { "Playing audio" },
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (sleepTimerState.isActive) {
                        Text(
                            text = "· ${sleepTimerState.badgeLabel}",
                            color = AccentRed,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                        )
                    }
                }
            }

            Icon(
                imageVector = Icons.Outlined.Bedtime,
                contentDescription = "Sleep Timer",
                tint = if (sleepTimerState.isActive) AccentRed else TextSecondary,
                modifier = Modifier
                    .size(20.dp)
                    .clickable(onClick = onOpenSleepTimer),
            )

            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(PrimaryWhite)
                    .clickable(onClick = onTogglePlayPause),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (audioState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = if (audioState.isPlaying) "Pause" else "Play",
                    tint = OnPrimaryBlack,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (audioState.hasNext) {
                Icon(
                    imageVector = Icons.Outlined.SkipNext,
                    contentDescription = "Next track",
                    tint = PrimaryWhite,
                    modifier = Modifier
                        .size(22.dp)
                        .clickable(onClick = onNext),
                )
            }

            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = "Stop audio",
                tint = TextMuted,
                modifier = Modifier
                    .size(20.dp)
                    .clickable(onClick = onStop),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
                        color = AccentRed,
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
